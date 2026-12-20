// The conversation inside the assistant: each question, the steps on the way, the plan (when there is one), then the answer or the
// failure.
import { useEffect, useRef, useState } from 'react'
import { Icon } from '@/screens/Icons'
import type { Turn } from '../contract'
import { glue } from '../i18n'
import { Answer } from './Answer'
import { PlanCard } from './PlanCard'
import { planOf } from './plan'
import { currentStep, Steps } from './Steps'
import { useWords, type Words } from './words'
import './strings'
import './run.css'

type Props = { turns: Turn[]; onDecide: (allow: boolean) => void }

export function RunView({ turns, onDecide }: Props) {
  const w = useWords(), { gt } = w
  const last = turns.at(-1), active = currentStep(last), plan = last && planOf(last)
  const say =
    !last ? ''
    : last.status === 'approval' && last.approval ? gt('Approval needed: {summary}', { summary: last.approval.summary })
    : last.status === 'done' ? (plan?.state === 'done' && !plan.clean ? gt('The answer is ready. Some changes of the plan need checking.') : gt('The answer is ready.'))
    : last.status === 'failed' ? w.failure(last.reason)
    : active ? w.step(active) : ''
  // The region is rendered empty first and filled after, or screen readers may not announce it.
  const [live, setLive] = useState('')
  useEffect(() => { setLive(say) }, [say])
  return (
    <div className="ai-run">
      <p className="sr-only" role="status" aria-live="polite">{live}</p>
      {turns.map((t) => <TurnView key={t.id} turn={t} onDecide={onDecide} w={w} />)}
    </div>
  )
}

function TurnView({ turn, onDecide, w }: { turn: Turn; onDecide: Props['onDecide']; w: Words }) {
  const card = useRef<HTMLElement>(null), before = useRef(turn.status)
  // The input locks when an approval is asked, so the reader is brought here, but only when it happens before their eyes: opening a
  // conversation that already waits leaves the focus where the user put it. The frame does the scrolling.
  useEffect(() => {
    if (turn.status === 'approval' && before.current !== 'approval') card.current?.focus({ preventScroll: true })
    before.current = turn.status
  }, [turn.status])
  return (
    <article className="ai-run-turn" data-turn={turn.id}>
      <h3 className="sr-only">{w.gt('You asked')}</h3>
      {/* Texts written by the user or the model take their own direction (dir="auto"): French data in an Arabic panel stays readable. */}
      <p className="ai-run-q" dir="auto">{glue(turn.question)}</p>
      <Steps turn={turn} w={w} />
      <PlanCard turn={turn} onDecide={onDecide} w={w} card={card} />
      {turn.status === 'done' && turn.text && <Answer text={turn.text} />}
      {turn.status === 'failed' && <p className="form-err ai-run-err"><Icon name="alert" size={17} />{w.failure(turn.reason)}</p>}
    </article>
  )
}
