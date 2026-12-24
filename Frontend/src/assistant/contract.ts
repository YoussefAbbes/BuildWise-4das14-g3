// What the assistant's parts pass to each other, and the shapes the service sends (assistant/server.mjs, commit 804ce0e).
// Shared by every part (src/panel, src/composer, src/scroller, src/run): change it only together with all of them.
import type { OrbLook } from './orb/thinking-orbs'

/** One thing the assistant does on the way to an answer. Several can be active at once: agents make calls in parallel. */
export type StepKind =
  | 'thinking' // the orchestrator or an agent is reasoning
  | 'delegating' // the orchestrator hands the job to an agent
  | 'reading' // an agent reads BuildWise data
  | 'searching' // a web lookup: the service never sends it today
  | 'changing' // an agent changes something in BuildWise
  | 'waiting' // waiting for the user to approve a plan
  | 'retrying' // a model failed, the next one takes over
  | 'answering' // writing the answer: only set once it is written, so never seen active

export type AgentId = 'planning' | 'materials' | 'workforce' | 'budget' | 'evaluation'

export type Step = {
  id: string
  kind: StepKind
  agent?: AgentId
  /** The tool's name as the service knows it, e.g. list_tasks, create_task. The label shown to the user is the UI's. */
  tool?: string
  status: 'active' | 'done' | 'failed'
  /** How long it took, once it is over. */
  ms?: number
}

type Call = { tool: string; method: string; path: string; /** The record's name, when the service saw it. Can be absent. */ name?: string }

/** One change of the plan, recorded by the service's code (not written by the model). Its status moves once the plan runs. */
export type PlanLine = Call & {
  id: string
  /** At the end, 'planned' means NOT CONFIRMED: never made, or made without an answer from the backend. */
  status: 'planned' | 'done' | 'failed'
  args: Record<string, unknown>
  recordId?: string
}

/** One change really sent to the backend. `status` is the HTTP status (0: no answer); no `planId`: it was not in the plan. */
export type MadeChange = Call & { status: number; /** The record's id. */ id?: string; planId?: string }

/** What one agent plans. `changes` can be EMPTY although the agent will change something: see `Approval.changes`. */
export type PlanGroup = { agent: AgentId; /** The agent's own words, for the orchestrator: not shown. */ text: string; changes: PlanLine[] }

/** One agent's part of a request. While a plan is drafted, its lines appear here first (kind 'plan'). */
export type WorkStep = { agent: AgentId; task: string; status: 'running' | 'done' | 'failed' | 'refused' } & (
  | { kind: 'plan'; changes: PlanLine[] }
  | { kind: 'do'; changes: MadeChange[] }
)

/** A plan the assistant wants approved before it goes on. Both texts are written by the model, in the user's language. */
export type Approval = {
  id: string
  /** 'orchestrator': one approval for a plan that can cover several agents. */
  agent: AgentId | 'orchestrator'
  summary: string
  /** Every change as the model announces it: complete, readable, but free text. */
  changes: string[]
  /** The user's answer, once given. The turn keeps its approval afterwards, as the record of what was decided. */
  decision?: 'allowed' | 'refused'
  /** Nobody answered in time; `decision` is then 'refused'. */
  expired?: boolean
}

export type FailureReason =
  | 'no_agent_for_role' | 'spend_limit' | 'not_found' | 'busy' | 'model_error' | 'no_model' | 'turn_limit'
  | 'file_not_stored' | 'no_file_store' | 'disabled' | 'provider_unavailable' | 'unknown'

export type TurnStatus = 'working' | 'approval' | 'done' | 'failed'

/** One question and everything that followed it. */
export type Turn = {
  id: string
  question: string
  status: TurnStatus
  steps: Step[]
  work?: WorkStep[]
  approval?: Approval // from status 'approval' on
  plan?: PlanGroup[] // with the approval; empty or missing when an agent asked by itself
  text?: string // the answer, in Markdown (bold, lists, tables), when status is 'done'
  reason?: FailureReason // when status is 'failed'
}

/** A conversation in the user's list. */
export type Session = { id: string; /** The first question, cut short by the service. */ title: string; /** ISO */ updatedAt: string; status: TurnStatus
  /** Put away by the user: done with, out of the way, still there. Asking something in it brings it back. NOT in the service yet. */
  settled?: boolean
}

/** auto: small changes run without asking. manual: nothing changes without an approved plan. */
export type Mode = 'auto' | 'manual'

export type Ask = { text: string; mode: Mode; files: File[] }

/** What the service accepts as attachments (assistant/files.mjs, server.mjs). Larger photos are refused by the models. */
export const FILES = { accept: '.pdf,.xlsx,.csv,image/png,image/jpeg,image/webp', max: 4, maxBytes: 10 * 1024 * 1024, maxImageBytes: 3.75 * 1024 * 1024 }

/** Everything the interface knows and can do. The workbench has a fake one (src/run); the app will have the service behind it. */
export type AssistantData = {
  sessions: Session[]
  /** The open conversation, null while it is new. */
  current: string | null
  turns: Turn[]
  status: TurnStatus | 'idle'
  /** The orb look that sums up what is happening now, for the header. */
  look: OrbLook
  ask: (ask: Ask) => void
  decide: (allow: boolean) => void
  open: (id: string) => void
  /** Put a conversation away, or bring it back. Not for one that works or waits for the user. */
  settle: (id: string, settled: boolean) => void
  fresh: () => void
}

/** Where the assistant is: beside the page (which stays usable), or over the whole window. */
export type View = 'closed' | 'docked' | 'full'
