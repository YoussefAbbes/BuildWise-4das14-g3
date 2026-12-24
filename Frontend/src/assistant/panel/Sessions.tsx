// The user's conversations: one list, shown in the bar of the full layout and in the select of the docked one.
import { useId, useRef, useState, type KeyboardEvent } from 'react'
import { AnimatePresence, MotionConfig, motion } from 'motion/react'
import { Icon } from '@/screens/Icons'
import type { Session } from '../contract'
import { Orb } from '../orb/thinking-orbs'
import { glue, useGT, useLocale } from '../i18n'

// `current`: null while the conversation is new.
type Props = { sessions: Session[]; current: string | null; onOpen: (id: string) => void; onSettle: (id: string, settled: boolean) => void }

/** One that works, or waits for the user, is not done with. */
export const canSettle = (s: Session) => !s.settled && (s.status === 'done' || s.status === 'failed')

/** "3 hours ago" for the last week, then the date. */
function useWhen() {
  const locale = useLocale(), ago = new Intl.RelativeTimeFormat(locale, { numeric: 'auto' })
  return (iso: string) => {
    const then = new Date(iso), s = (then.getTime() - Date.now()) / 1000, past = Math.abs(s)
    if (past < 60) return ago.format(0, 'second')
    if (past < 3600) return ago.format(Math.round(s / 60), 'minute')
    if (past < 86400) return ago.format(Math.round(s / 3600), 'hour')
    if (past < 7 * 86400) return ago.format(Math.round(s / 86400), 'day')
    return new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'long', year: 'numeric' }).format(then)
  }
}

/** The conversations in use, and below them the settled ones, folded away behind their number. */
function SessionList({ sessions, current, onOpen, onSettle }: Props) {
  const gt = useGT(), when = useWhen(), locale = useLocale()
  const root = useRef<HTMLDivElement>(null)
  const [said, setSaid] = useState('')
  const live = sessions.filter((s) => !s.settled), settled = sessions.filter((s) => s.settled)
  // The arrows move between the conversations, like in the app's own lists; Tab goes through them too, and through their buttons.
  const keys = (e: KeyboardEvent<HTMLElement>) => {
    const all = [...e.currentTarget.querySelectorAll<HTMLElement>('.ai-s-open, summary')].filter((b) => b.checkVisibility())
    const at = all.indexOf((document.activeElement as HTMLElement).closest('li')?.querySelector<HTMLElement>('.ai-s-open') ?? (document.activeElement as HTMLElement))
    const to = { ArrowDown: at + 1, ArrowUp: at - 1, Home: 0, End: all.length - 1 }[e.key]
    if (to === undefined) return
    e.preventDefault()
    all[Math.min(all.length - 1, Math.max(0, to))]?.focus()
  }
  const settle = (s: Session, li: Element, put: boolean) => {
    // the row goes away under the focus: the next one takes it, or the one before, or the settled group
    const near = [li.nextElementSibling, li.previousElementSibling].map((e) => e?.querySelector<HTMLElement>('.ai-s-open')).find(Boolean)
    ;(near ?? root.current!.querySelector('summary'))?.focus()
    onSettle(s.id, put)
    setSaid(put ? gt('Settled: {title}', { title: s.title }) : gt('Back in the list: {title}', { title: s.title }))
  }
  const row = (s: Session) => (
    <motion.li
      key={s.id} layout="position" initial={{ opacity: 0, height: 0 }} animate={{ opacity: 1, height: 'auto' }} exit={{ opacity: 0, height: 0 }}
      transition={{ duration: 0.22, ease: [0.16, 1, 0.3, 1] }}
    >
      <button type="button" className="ai-s-open" aria-current={s.id === current ? 'true' : undefined} onClick={() => onOpen(s.id)}>
        <span className="ai-s-title" dir="auto">{glue(s.title)}</span>
        <span className="ai-s-meta">
          <time dateTime={s.updatedAt}>{when(s.updatedAt)}</time>
          {s.status === 'approval' && <span className="ai-s-state" data-state="approval">{gt('Needs your approval')}</span>}
          {s.status === 'working' && <span className="ai-s-state"><Orb state="working" size={14} density={0.4} dotSize={1.6} />{gt('Working')}</span>}
          {s.status === 'failed' && <span className="ai-s-state" data-state="failed"><Icon name="alert" size={14} />{gt('Failed')}</span>}
        </span>
      </button>
      {(s.settled || canSettle(s)) && (
        <button
          type="button" className="ai-s-settle" title={s.settled ? gt('Bring back') : gt('Settle')}
          aria-label={s.settled ? gt('Bring back: {title}', { title: s.title }) : gt('Settle: {title}', { title: s.title })}
          onClick={(e) => settle(s, e.currentTarget.closest('li')!, !s.settled)}
        >{s.settled ? <Back /> : <Icon name="check" size={16} weight="bold" />}</button>
      )}
    </motion.li>
  )
  return (
    <MotionConfig reducedMotion="user">
      <div ref={root} className="ai-sessions" onKeyDown={keys}>
        <p className="sr-only" role="status">{said}</p>
        {!live.length && <p className="ai-none">{sessions.length ? gt('All your conversations are settled.') : gt('Your conversations will appear here.')}</p>}
        <ul><AnimatePresence initial={false}>{live.map(row)}</AnimatePresence></ul>
        {settled.length > 0 && (
          <details open={settled.some((s) => s.id === current) || undefined}>
            <summary>{gt('Settled')}<span>{new Intl.NumberFormat(locale).format(settled.length)}</span></summary>
            <ul><AnimatePresence initial={false}>{settled.map(row)}</AnimatePresence></ul>
          </details>
        )}
      </div>
    </MotionConfig>
  )
}

/** An arrow turning back: the app's Icon map has none (in the app: one more name there). */
const Back = () => (
  <svg className="icon" width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
    <path d="M5.5 2.5 2.5 5.5l3 3M2.5 5.5h7a4 4 0 0 1 0 8h-3" />
  </svg>
)

/** The full layout's side bar. */
export function SessionBar(props: Props) {
  const gt = useGT(), id = useId()
  return (
    <nav className="ai-bar" aria-labelledby={id}>
      <h2 id={id}>{gt('Conversations')}</h2>
      <div className="ai-bar-list"><SessionList {...props} /></div>
    </nav>
  )
}

/** Docked and on small screens: the open conversation's title, which opens the list. */
export function SessionSelect(props: Props) {
  const gt = useGT(), id = useId(), list = useRef<HTMLDivElement>(null)
  const title = props.sessions.find((s) => s.id === props.current)?.title ?? gt('New conversation')
  return (
    <>
      <button type="button" className="ai-select" popoverTarget={id} aria-label={gt('Conversation: {title}', { title })} title={title}>
        <span className="ai-select-title" dir="auto">{title}</span>
        <Icon name="updown" size={15} />
      </button>
      <div
        id={id} ref={list} popover="auto" role="group" className="ai-pop" aria-label={gt('Conversations')}
        onToggle={(e) => {
          if (e.newState !== 'open') return
          const el = list.current!
          ;(el.querySelector<HTMLElement>('[aria-current]') ?? el.querySelector('button'))?.focus()
        }}
      >
        {/* closing gives focus back to the select */}
        <SessionList {...props} onOpen={(id) => { props.onOpen(id); list.current!.hidePopover() }} />
      </div>
    </>
  )
}
