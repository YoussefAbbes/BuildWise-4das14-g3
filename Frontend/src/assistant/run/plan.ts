// What the plan card says, worked out from a turn. Pure and free of React, so checks/run.mjs asserts it directly in node.
import type { AgentId, MadeChange, PlanLine, Turn } from '../contract'

/** 'dropped': lines were drafted but the request ended without asking for an approval. 'done': the approved plan is over, well or not. */
export type PlanState = 'drafting' | 'waiting' | 'running' | 'done' | 'refused' | 'expired' | 'dropped'
export type Outcome =
  | 'planned' | 'current' | 'done' | 'failed'
  | 'different' // made, but on another record than the plan said
  | 'unconfirmed' // over, and nobody knows: never made, or made without an answer
/** Why a change has no good end: refused in the record's present state, no right, no answer, any other error. */
export type Reason = 'state' | 'right' | 'silent' | 'error'

export type Line = {
  key: string
  tool: string
  danger: boolean
  name?: string
  /** Empty for a change made outside the plan: the service reports no values for it. */
  args: Record<string, unknown>
  outcome: Outcome
  reason?: Reason
  /** Set when the change that claims this line touched another record; its name can be unknown. */
  actual?: { name?: string }
}

export type PlanData = {
  state: PlanState
  /** Which list the user decides on: the lines recorded by code, or (when those are incomplete) the model's sentences. */
  mode: 'coded' | 'announced'
  /** The recorded lines, one part per agent. */
  parts: { agent: AgentId; lines: Line[] }[]
  announced: string[]
  /** Coded mode: changes made outside the plan. Announced mode: every change made. */
  made: Line[]
  /** Announced mode, at the end: recorded lines nobody confirmed. */
  open: Line[]
  total: number
  /** How the plan's own changes went (announced mode: all that were made). What was made outside the plan is not among them. */
  counts: Record<'done' | 'failed' | 'different' | 'unconfirmed', number>
  /** An agent is making changes right now. */
  busy: boolean
  /** Nothing to look at again: an approved plan that went entirely well, or a plan that never ran. */
  clean: boolean
}

/** An item the plan itself creates has no id yet: the agents write "new: <name>" in its place (assistant.mjs, isNew). */
export const newItem = (value: unknown) => (typeof value === 'string' ? /^\s*new:\s*(.*)/i.exec(value)?.[1] : undefined)

const samePath = (planned: string, made: string) => {
  const a = planned.split('/'), b = made.split('/')
  return a.length === b.length && a.every((part, i) => part === b[i] || newItem(part) !== undefined)
}
const sameRecord = (line: PlanLine, made: MadeChange) => samePath(line.path, made.path) && (!line.name || !made.name || line.name === made.name)
const reasonOf = (status: number): Reason => (status === 0 ? 'silent' : status === 409 ? 'state' : status === 403 ? 'right' : 'error')

export function planOf(turn: Turn): PlanData | null {
  const work = turn.work ?? [], approval = turn.approval
  const groups = turn.plan?.length ? turn.plan : work.filter((s) => s.kind === 'plan')
  const lines = groups.flatMap((g) => g.changes)
  if (!approval && !lines.length) return null

  const over = turn.status === 'done' || turn.status === 'failed'
  const state: PlanState =
    approval?.decision === 'refused' ? (approval.expired ? 'expired' : 'refused')
    : approval?.decision === 'allowed' ? (over ? 'done' : 'running')
    : over ? 'dropped'
    : approval ? 'waiting' : 'drafting'
  // The recorded lines are the truth: after the yes the service runs those and refuses any other. The sentences are only for a request
  // that recorded fewer than it announced (the service no longer asks for one; saved conversations can hold one).
  const announced = approval?.changes ?? []
  const coded = !approval || (lines.length > 0 && lines.length >= announced.length)

  const did = work.flatMap((s, i) => (s.kind === 'do' ? s.changes.map((c, j) => ({ c, key: `made-${i}-${j}` })) : []))
  const byLine = new Map(did.map(({ c }) => [c.planId, c])) // the last one wins: a retry says how it ended
  const planned = (l: PlanLine): Line => {
    const made = byLine.get(l.id), differs = !!made && !sameRecord(l, made)
    const outcome: Outcome =
      made?.status === 0 ? 'unconfirmed'
      : l.status === 'failed' ? 'failed'
      : l.status === 'done' ? (differs ? 'different' : 'done')
      : state === 'done' ? 'unconfirmed' : 'planned'
    return {
      key: l.id, tool: l.tool, danger: l.method === 'DELETE', name: l.name, args: l.args, outcome,
      ...(made && (made.status === 0 || outcome === 'failed') && { reason: reasonOf(made.status) }),
      ...(differs && { actual: { name: made.name } }),
    }
  }
  const really = ({ c, key }: { c: MadeChange; key: string }): Line => {
    const line = lines.find((l) => l.id === c.planId)
    const outcome: Outcome = c.status === 0 ? 'unconfirmed' : c.status >= 400 ? 'failed' : 'done'
    return {
      key, tool: c.tool, danger: c.method === 'DELETE', name: c.name, outcome,
      args: line && sameRecord(line, c) ? line.args : {}, // what was planned says what was made only for the same record
      ...(outcome !== 'done' && { reason: reasonOf(c.status) }),
    }
  }

  // One part per agent, even when it was asked twice.
  const parts: PlanData['parts'] = []
  for (const g of groups) {
    const part = parts.find((p) => p.agent === g.agent)
    if (part) part.lines.push(...g.changes.map(planned))
    else parts.push({ agent: g.agent, lines: g.changes.map(planned) })
  }
  const running = state === 'running' ? work.filter((s) => s.kind === 'do' && s.status === 'running').map((s) => s.agent) : []
  for (const p of parts) {
    const now = running.includes(p.agent) && p.lines.find((l) => l.outcome === 'planned')
    if (now) now.outcome = 'current'
  }

  const all = parts.flatMap((p) => p.lines), ids = new Set(lines.map((l) => l.id))
  const made = did.filter(({ c }) => !coded || !c.planId || !ids.has(c.planId)).map(really)
  const open = coded ? [] : all.filter((l) => l.outcome === 'unconfirmed' && l.reason !== 'silent') // a silent one is in `made`
  const counted = coded ? all : [...made, ...open]
  const count = (o: Outcome) => counted.filter((l) => l.outcome === o).length
  const counts = { done: count('done'), failed: count('failed'), different: count('different'), unconfirmed: count('unconfirmed') }
  return {
    state, mode: coded ? 'coded' : 'announced', parts, announced, made, open, counts,
    total: coded ? all.length : announced.length,
    busy: running.length > 0,
    clean:
      state === 'done'
        ? turn.status === 'done' && counts.done === counted.length && (coded ? !made.length : made.length === announced.length)
        : (state === 'refused' || state === 'expired' || state === 'dropped') && !did.length,
  }
}

/** What a tool is about, from its name without the verb: the step labels are per subject, not per tool. */
const AREA = {
  projects: 'sites', project: 'sites', stock_sites: 'sites', sites: 'sites', budget_sites: 'sites', project_progress: 'progress',
  phases: 'phases', phase: 'phases', tasks: 'tasks', task: 'tasks', site_tasks: 'tasks', task_progress: 'tasks',
  materials: 'materials', material: 'materials', site_stock: 'stock', material_stock: 'stock', orders: 'orders', order: 'orders',
  shortages: 'shortages', shortage: 'shortages', delivery_notes: 'notes', delivery_note: 'notes', delivery_note_url: 'notes',
  workers: 'team', worker: 'team', assignments: 'assignments', assignment: 'assignments', timesheets: 'timesheets', timesheet: 'timesheets',
  certifications: 'certifications', certification: 'certifications', certification_url: 'certifications',
  site_progress: 'progress', budget: 'budget', budget_lines: 'budget', budget_line: 'budget', costs: 'costs', cost: 'costs', site_costs: 'costs',
  invoices: 'invoices', invoice: 'invoices', invoice_url: 'invoices', ratings: 'reviews', rating: 'reviews', reviews: 'reviews', review: 'reviews',
} as const
export type Area = (typeof AREA)[keyof typeof AREA]
export const areaOf = (tool = ''): Area | undefined => AREA[tool.replace(/^(list|get|find|create|update|set|delete)_/, '') as keyof typeof AREA]
