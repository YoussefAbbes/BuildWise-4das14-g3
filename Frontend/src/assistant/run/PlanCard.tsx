// The plan of a turn, one card through all its states: lines arrive while the agents plan, the user refuses or approves, the lines
// get their outcome, and a plan that went well folds to one line. Behaviour from the bookmarked "Plan" (21st.dev, chatcn), our look.
// What it says is decided in plan.ts.
import { useEffect, useId, useRef, useState, type ReactNode, type RefObject } from 'react'
import { Btn } from '@/ui/kit'
import { Icon, type IconName } from '@/screens/Icons'
import type { Approval, Turn } from '../contract'
import { glue } from '../i18n'
import { Orb } from '../orb/thinking-orbs'
import { Calm, useBatch } from './calm'
import { planOf, type Line, type PlanData } from './plan'
import { LOOK } from './Steps'
import type { Words } from './words'

type Shared = { onDecide: (allow: boolean) => void; w: Words; card: RefObject<HTMLElement | null> }

export function PlanCard({ turn, ...rest }: { turn: Turn } & Shared) {
  const plan = planOf(turn)
  return plan && <Card plan={plan} approval={turn.approval} {...rest} />
}

function Card({ plan, approval, onDecide, w, card }: { plan: PlanData; approval?: Approval } & Shared) {
  const { gt } = w, { state, mode, counts, announced } = plan, id = useId()
  const over = state !== 'drafting' && state !== 'waiting' && state !== 'running'
  // What the user chose; until then a plan with nothing to look at again is folded.
  const [chosen, setChosen] = useState<boolean>()
  const open = !over || (chosen ?? !plan.clean)

  const title = {
    drafting: gt('Plan'), waiting: gt('Plan'), running: gt('Plan'), done: gt('Plan approved'), refused: gt('Plan refused'),
    expired: gt('Plan expired'), dropped: gt('Plan not submitted'),
  }[state]
  const groups: { key: string; title?: string; lines: Line[] }[] = [
    ...(mode === 'coded' ? plan.parts.map((p) => ({ key: p.agent, title: plan.parts.length > 1 ? w.agent(p.agent) : undefined, lines: p.lines })) : []),
    { key: 'made', title: mode === 'coded' ? gt('Not in the plan') : gt('Changes made'), lines: plan.made },
    { key: 'open', title: gt('Planned, not confirmed'), lines: plan.open },
  ].filter((g) => g.lines.length)
  const lines = groups.flatMap((g) => g.lines), current = lines.some((l) => l.outcome === 'current')
  const arrived = useBatch([...lines.map((l) => l.key), ...(mode === 'announced' ? announced : []).map((_, i) => `said-${i}`)], state === 'drafting')
  const ended = useBatch(lines.filter((l) => l.outcome !== 'planned' && l.outcome !== 'current').map((l) => l.key + l.outcome))
  // Before and without a run the lines are numbered, as in the original; a run replaces the numbers by marks.
  const numbered = state !== 'running' && state !== 'done'
  // One sign of work at a time: the line in progress has it, else the card's head.
  const alive = state === 'drafting' || (plan.busy && !current)
  const starting = state === 'running' && !plan.busy && lines.every((l) => l.outcome === 'planned')

  // A line without name or values does not say which record it is about: before deciding, the sentences are open beside it.
  const blind = lines.some((l) => !l.name && !w.values(l).length)

  let n = 0
  const row = (l: Line) => (
    <Row key={l.key} line={l} n={numbered ? ++n : undefined} arrived={arrived.get(l.key) ?? -1} ended={ended.get(l.key + l.outcome) ?? -1} w={w} />
  )
  const head = (
    <>
      <span id={`${id}t`} className="ai-run-plan-title">{title}</span>
      <span className="ai-run-plan-state" data-state={state}>
        {alive && <Orb {...LOOK[state === 'drafting' ? 'thinking' : 'changing']} size={18} dotSize={1.5} />}
        {state === 'drafting' && gt('Being drafted')}
        {state === 'waiting' && <><Icon name="clock" size={15} />{gt('Waiting for you')}</>}
        {state === 'running' && gt('Running')}
        {state === 'done' && !plan.clean && <><Icon name="warning" size={15} />{gt('To check')}</>}
      </span>
      <span className="ai-run-plan-counts">
        <span>{gt('Changes: {count}', { count: w.num(plan.total) })}</span>
        {counts.done > 0 && <span>{gt('Done: {count}', { count: w.num(counts.done) })}</span>}
        {counts.failed > 0 && <span>{gt('Failed: {count}', { count: w.num(counts.failed) })}</span>}
        {counts.different > 0 && <span>{gt('Different: {count}', { count: w.num(counts.different) })}</span>}
        {counts.unconfirmed > 0 && <span>{gt('Not confirmed: {count}', { count: w.num(counts.unconfirmed) })}</span>}
        {mode === 'coded' && plan.made.length > 0 && <span>{gt('Not in the plan: {count}', { count: w.num(plan.made.length) })}</span>}
      </span>
    </>
  )
  return (
    <section ref={card} tabIndex={-1} className="ai-run-plan" data-state={state} data-mode={mode} aria-labelledby={`${id}t`} aria-describedby={approval && `${id}s`}>
      <h3>
        {over
          ? <button type="button" className="ai-run-plan-head" aria-expanded={open} aria-controls={`${id}b`} onClick={() => setChosen(!open)}>{head}</button>
          : <span className="ai-run-plan-head">{head}</span>}
      </h3>
      <Calm open={open}>
        <div id={`${id}b`} className="ai-run-plan-body">
          {approval && <p id={`${id}s`} className="ai-run-plan-sum" dir="auto">{glue(approval.summary)}</p>}
          {state === 'refused' && plan.clean && <Note icon="close">{gt('You refused this plan. Nothing was changed.')}</Note>}
          {state === 'expired' && plan.clean && <Note icon="clock">{gt('Nobody answered in time. Nothing was changed.')}</Note>}
          {state === 'dropped' && plan.clean && <Note icon="close">{gt('The assistant stopped before asking for your approval. Nothing was changed.')}</Note>}
          {state === 'done' && mode === 'announced' && plan.made.length !== announced.length && (
            <Note icon="warning" tone="warn">{gt('The number of changes made is not the number announced. Compare the two lists.')}</Note>
          )}
          {state === 'waiting' && !lines.length && !announced.length && (
            <Note icon="warning" tone="warn">{gt('The assistant did not say which changes it wants to make.')}</Note>
          )}
          <List focus={state === 'running' ? 'current' : state === 'done' ? 'trouble' : undefined} w={w}>
            {mode === 'announced' && (
              <ol className="ai-run-said" aria-label={gt('Changes announced')}>
                {announced.map((c, i) => {
                  const at = arrived.get(`said-${i}`) ?? -1
                  return (
                    <li key={i} data-new={at >= 0 || undefined} style={{ '--i': at } as object}>
                      <span className="ai-run-mark" aria-hidden="true">{w.num(i + 1)}</span>
                      <span dir="auto">{glue(c)}</span>
                    </li>
                  )
                })}
              </ol>
            )}
            {groups.map((g) => (
              <div key={g.key} data-part={g.key}>
                {g.title && <h4>{g.title}</h4>}
                <ol aria-label={g.title ?? gt('Changes of the plan')}>{g.lines.map(row)}</ol>
              </div>
            ))}
          </List>
          {mode === 'coded' && announced.length > 0 && (
            <details className="ai-run-words" open={state === 'waiting' && blind}>
              <summary>{gt("In the assistant's words")}</summary>
              <ul>{announced.map((c, i) => <li key={i} dir="auto">{glue(c)}</li>)}</ul>
            </details>
          )}
          {approval && (state === 'waiting' || starting) && (
            <Decision
              key={approval.id} given={starting} before={plan.made.length > 0} w={w}
              onDecide={(allow) => {
                card.current?.focus({ preventScroll: true }) // the buttons go away under the focus
                onDecide(allow)
              }}
            />
          )}
        </div>
      </Calm>
    </section>
  )
}

/** Refuse or approve, once. The service takes a moment to take the answer in, so the click is answered here. */
function Decision({ given, before, onDecide, w }: { given: boolean; before: boolean; onDecide: (allow: boolean) => void; w: Words }) {
  const { gt } = w
  const [sent, setSent] = useState<boolean>()
  const answer = given || sent
  const decide = (allow: boolean) => {
    if (sent !== undefined) return
    setSent(allow)
    onDecide(allow)
  }
  return (
    <div className="ai-run-plan-foot">
      {answer === undefined ? (
        <>
          <p>{before ? gt('Nothing more is changed until you approve.') : gt('Nothing is changed until you approve.')}</p>
          <span className="ai-run-plan-btns">
            <Btn icon="close" onClick={() => decide(false)}>{gt('Refuse')}</Btn>
            <Btn kind="primary" icon="check" onClick={() => decide(true)}>{gt('Approve')}</Btn>
          </span>
        </>
      ) : (
        <p className="ai-run-plan-sent" data-yes={answer}>
          <Icon name={answer ? 'check' : 'close'} size={17} />
          {answer ? gt('Approved. The assistant is starting.') : gt('Refused. The assistant is being told.')}
        </p>
      )}
    </div>
  )
}

const Note = ({ icon, tone, children }: { icon: IconName; tone?: 'warn' | 'danger'; children: ReactNode }) => (
  <p className="ai-run-note" data-tone={tone}><Icon name={icon} size={15} /><span>{children}</span></p>
)

/**
 * The lines, capped so that the head and the two buttons stay on screen with them: past the cap the list scrolls inside and says
 * so. `focus` brings into view the line in progress, or the first one with a problem.
 */
function List({ focus, children, w }: { focus?: 'current' | 'trouble'; children: ReactNode; w: Words }) {
  const box = useRef<HTMLDivElement>(null), inner = useRef<HTMLDivElement>(null), at = useRef<Element>(null)
  const [room, setRoom] = useState({ scrolls: false, more: false })
  const measure = () => {
    const b = box.current
    if (!b) return // replaced by another list: the observer can still fire once
    const scrolls = b.scrollHeight - b.clientHeight > 1, more = b.scrollHeight - b.scrollTop - b.clientHeight > 12
    setRoom((r) => (r.scrolls === scrolls && r.more === more ? r : { scrolls, more }))
  }
  useEffect(() => {
    const seen = new ResizeObserver(measure)
    seen.observe(box.current!)
    seen.observe(inner.current!)
    return () => seen.disconnect()
  }, [])
  // Runs after every render, acts only when the line to show is another one: the reader may scroll freely in between.
  useEffect(() => {
    const b = box.current!, to = focus ? b.querySelector(`[data-show="${focus}"]`) : null
    if (to === at.current) return
    at.current = to
    if (!to) return
    const r = to.getBoundingClientRect(), v = b.getBoundingClientRect()
    if (r.top < v.top || r.bottom > v.bottom) b.scrollBy({ top: r.top - v.top - 40, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
  })
  return (
    <div className="ai-run-list">
      <div ref={box} onScroll={measure} {...(room.scrolls && { tabIndex: 0, role: 'region', 'aria-label': w.gt('Changes of the plan') })}>
        <div ref={inner}>{children}</div>
      </div>
      {/* only for the eye: a screen reader gets the whole list */}
      <span className="ai-run-more" aria-hidden="true" hidden={!room.more}>{w.gt('More below')}</span>
    </div>
  )
}

/** `n`: its number, while nothing runs. `arrived`, `ended`: its place in the batch it came with, or ended with (-1: no animation). */
function Row({ line, n, arrived, ended, w }: { line: Line; n?: number; arrived: number; ended: number; w: Words }) {
  const { gt } = w, { outcome, reason, actual } = line, values = w.values(line)
  return (
    <li
      className="ai-run-line" data-outcome={outcome} aria-current={outcome === 'current' ? 'step' : undefined}
      data-show={outcome === 'current' ? 'current' : outcome !== 'planned' && outcome !== 'done' ? 'trouble' : undefined}
      data-new={arrived >= 0 || undefined} data-ended={ended >= 0 || undefined} style={{ '--i': arrived, '--e': ended } as object}
    >
      <span className="ai-run-mark" aria-hidden="true">
        {outcome === 'planned' ? (n ? w.num(n) : <i />)
          : outcome === 'current' ? <Orb {...LOOK.changing} size={18} dotSize={1.5} />
          : outcome === 'done' ? <svg width="16" height="16" viewBox="0 0 16 16"><path d="M2.5 8.5 6.2 12 13.5 4" pathLength="1" /></svg>
          : <Icon name={outcome === 'failed' ? 'close' : outcome === 'different' ? 'warning' : 'help'} size={16} weight="bold" />}
      </span>
      <p className="ai-run-line-what">
        <strong data-danger={line.danger || undefined}>{line.danger && <Icon name="trash" size={15} />}{w.change(line)}</strong>
        {line.name ? <span dir="auto">{line.name}</span> : <span className="ai-run-line-anon">{gt('name not known')}</span>}
      </p>
      {outcome !== 'planned' && <span className="ai-run-line-end">{w.outcome(outcome)}</span>}
      {values.length > 0 && <dl>{values.map(([label, value]) => <div key={label}><dt>{label}</dt><dd dir="auto">{value}</dd></div>)}</dl>}
      {actual && (
        <Note icon="warning" tone="warn">
          {actual.name ? <>{gt('The record really concerned is another one:')} <strong dir="auto">{actual.name}</strong></> : gt('The record really concerned is not the one planned.')}
        </Note>
      )}
      {reason && <Note icon="alert" tone={outcome === 'failed' ? 'danger' : 'warn'}>{w.why(reason)}</Note>}
      {outcome === 'unconfirmed' && !reason && <Note icon="alert" tone="warn">{gt('This change may or may not have been made. Check it in BuildWise.')}</Note>}
    </li>
  )
}
