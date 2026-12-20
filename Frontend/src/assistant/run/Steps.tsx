// The way to the answer: one row per step, an orb each, threaded on a dotted line.
import { Pill } from '@/ui/kit'
import type { Step, StepKind, Turn } from '../contract'
import { Orb, type OrbLook } from '../orb/thinking-orbs'
import { Calm, useBatch } from './calm'
import type { Words } from './words'

/**
 * Which orb shows which kind of step. Reasoning wanders like a thought; Background hands off (fewer, larger dots); Searching's lens
 * reads what is there, Lighthouse sweeps outward for the web; Working's ring passes over like a change being applied; Waiting's
 * comet circles until someone answers; Retrying rewinds; Fuse packs everything found into one answer.
 */
export const LOOK = {
  thinking: { state: 'reasoning' },
  delegating: { state: 'background' },
  reading: { state: 'searching' },
  searching: { state: 'searching', variant: 'lighthouse' },
  changing: { state: 'working' },
  waiting: { state: 'waiting' },
  retrying: { state: 'retrying' },
  answering: { state: 'compacting', variant: 'fuse' },
} satisfies Record<StepKind, OrbLook>

/**
 * The one step that stands for the moment, when several are active. A change comes first, since it touches the user's data;
 * otherwise the one begun last, which is the newest thing to say.
 */
export const currentStep = (turn?: Turn) => {
  const active = turn?.steps.filter((s) => s.status === 'active') ?? []
  return active.filter((s) => s.kind === 'changing').at(-1) ?? active.at(-1)
}

type Row = Step & { label: string; count: number }
const LATEST = 4

/** Consecutive steps of one agent that read the same become one row. A failed one stays apart, so that it is seen. */
function rowsOf(steps: Step[], w: Words) {
  const rows: Row[] = []
  for (const s of steps) {
    const label = w.step(s), last = rows.at(-1)
    if (last && last.label === label && last.agent === s.agent && (last.status === 'failed') === (s.status === 'failed'))
      Object.assign(last, { count: last.count + 1, ms: (last.ms ?? 0) + (s.ms ?? 0), status: last.status === 'active' ? 'active' : s.status })
    else rows.push({ ...s, label, count: 1 })
  }
  return rows
}

export function Steps({ turn, w }: { turn: Turn; w: Words }) {
  const { gt } = w, rows = rowsOf(turn.steps, w), done = turn.status === 'done'
  const batch = useBatch(rows.map((r) => r.id))
  // While it works: the latest few and whatever is still active, the rest behind one line. A finished turn is one line, so the
  // answer comes first; a failed one keeps its last steps, to show where it stopped.
  const short = rows.length <= LATEST + 1
  const shown = done ? [] : rows.filter((r, i) => short || r.status === 'active' || i >= rows.length - LATEST)
  const folded = rows.filter((r) => !shown.includes(r))
  const count = w.num(folded.reduce((n, r) => n + r.count, 0))
  const total = w.secs(folded.reduce((n, r) => n + (r.ms ?? 0), 0))
  return (
    <Calm>
      {folded.length > 0 && (
        <details className="ai-run-fold">
          <summary className="ai-run-sum">
            <Orb size={20} dotSize={1.5} paused />
            <span className="ai-run-sum-text">{done ? gt('Steps: {count}', { count }) : gt('Earlier steps: {count}', { count })}</span>
            {total && <span className="ai-run-time">{total}</span>}
          </summary>
          <Rows rows={folded} batch={batch} label={done ? gt('Steps') : gt('Earlier steps')} w={w} />
        </details>
      )}
      {shown.length > 0 && <Rows rows={shown} batch={batch} label={gt('Steps')} w={w} />}
    </Calm>
  )
}

function Rows({ rows, batch, label, w }: { rows: Row[]; batch: Map<string, number>; label: string; w: Words }) {
  return (
    <ol className="ai-run-steps" aria-label={label}>
      {rows.map((r, i) => {
        // Who works is named where it takes over, not on every row; the first rows are the assistant's own, which needs no name.
        const taken = i ? r.agent !== rows[i - 1].agent : !!r.agent
        const time = r.status !== 'active' && r.ms !== undefined && w.secs(r.ms), at = batch.get(r.id) ?? -1
        return (
          <li key={r.id} className="ai-run-step" data-kind={r.kind} data-status={r.status} data-new={at >= 0 || undefined} style={{ '--i': at } as object}>
            {/* Only a step in progress moves; the label beside it says the same thing, so the orb stays hidden from screen readers. */}
            <Orb {...LOOK[r.kind]} size={20} dotSize={1.5} paused={r.status !== 'active'} />
            <span className="ai-run-step-label">
              {r.label}
              {r.count > 1 && <span className="ai-run-step-n"> ×{w.num(r.count)}</span>}
            </span>
            {(taken || time) && (
              <span className="ai-run-step-meta">
                {taken && <Pill tone="muted">{w.agent(r.agent)}</Pill>}
                {time && <span className="ai-run-time">{time}</span>}
              </span>
            )}
          </li>
        )
      })}
    </ol>
  )
}
