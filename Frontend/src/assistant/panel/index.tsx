// The assistant's frame: the launcher in the app's sidebar, the column beside the page or the whole window, the pixel edge
// between the two, and the welcome. What happens inside a conversation is src/run's; its state lives in Assistant.tsx.
import { createContext, useContext, useEffect, useLayoutEffect, useRef, useState, useSyncExternalStore, type DragEvent, type KeyboardEvent, type ReactNode, type RefObject } from 'react'
import type { Session, View } from '../contract'
import { Btn } from '@/ui/kit'
import { Icon } from '@/screens/Icons'
import { Orb, type OrbLook } from '../orb/thinking-orbs'
import { useGT, useLocale, useLocaleDirection } from '../i18n'
import { introRender } from './intro'
import { mountSeam, type Place } from './seam'
import { SessionBar, SessionSelect, canSettle } from './Sessions'
import './strings'
import './panel.css'

/** The frame's id, for the launcher's aria-controls: there is one assistant in the page. */
const ID = 'assistant'

/** The welcome orb: its size in px and dot density, and the width of the word it is born from. */
const ORB = 96, DENSITY = 2, WORD = 260
const INTRO = introRender(WORD)

// Measured on the app's screens (see checks/panel.mjs). Under DOCKS the page beside the column would have less than 760 px
// even with its sidebar folded, so the assistant takes the whole window. Under BARS the app itself has no sidebar either.
const DOCKS = '(min-width: 1240px)', BARS = '(min-width: 861px)'

function useMedia(query: string) {
  return useSyncExternalStore((changed) => {
    const m = matchMedia(query)
    m.addEventListener('change', changed)
    return () => m.removeEventListener('change', changed)
  }, () => matchMedia(query).matches)
}

const reduced = () => matchMedia('(prefers-reduced-motion: reduce)').matches

export function Launcher({ variant, open, onToggle }: { variant: 'row' | 'icon'; open: boolean; onToggle: () => void }) {
  const gt = useGT(), label = gt('Assistant')
  // The orb holds still at rest, like the icons beside it, and turns while the row is pointed at or focused.
  const [live, setLive] = useState(false)
  const on = () => setLive(true), off = () => setLive(false)
  const props = {
    type: 'button', title: label, 'aria-expanded': open, 'aria-controls': ID,
    onClick: onToggle, onPointerEnter: on, onPointerLeave: off, onFocus: on, onBlur: off,
  } as const
  // Fewer, bolder dots than the orb's own tuning: at icon size its fine haze looked faint beside the duotone icons.
  const mark = <Orb size={variant === 'row' ? 21 : 20} density={0.55} dotSize={2} paused={!live} className="icon ai-mark" />
  if (variant === 'row') return <button {...props}>{mark}<span className="nav-text">{label}</span></button>
  return <button {...props} className="icon-btn ai-launch" aria-label={label}>{mark}</button>
}

/** How many times the assistant has opened: the welcome replays its intro on each. Going between docked and full is not one. */
const Opens = createContext(0)

export type FrameProps = {
  view: View
  onView: (view: View) => void
  sessions: Session[]
  current: string | null
  onOpen: (id: string) => void
  onSettle: (id: string, settled: boolean) => void
  onFresh: () => void
  look: OrbLook
  /** No message yet: the welcome is shown. */
  empty: boolean
  /** The scrolling element of the conversation, also given to the message scroller. */
  scroll: RefObject<HTMLDivElement | null>
  /** The message scroller, placed by the frame. */
  rail: ReactNode
  composer: ReactNode
  children: ReactNode
}

const keepFile = (e: DragEvent) => { if (e.dataTransfer.types.includes('Files')) e.preventDefault() }

export function AssistantFrame({ view, onView, sessions, current, onOpen, onSettle, onFresh, look, empty, scroll, rail, composer, children }: FrameProps) {
  const gt = useGT(), dir = useLocaleDirection(), lang = useLocale()
  const docks = useMedia(DOCKS), bars = useMedia(BARS)
  const open = view !== 'closed'
  // What the window allows: `view` keeps the user's choice, so a window made narrow then wide again comes back as it was.
  const place: Place = view === 'docked' && !docks ? 'full' : view
  // While closed the frame keeps its last layout: it is still on screen during the closing sweep.
  const [layout, setLayout] = useState<'docked' | 'full'>('docked')
  if (place !== 'closed' && place !== layout) setLayout(place)
  // Counted while rendering, so the welcome remounts in the same commit that shows it (no frame of the old orb).
  const [opens, setOpens] = useState(open ? 1 : 0), [was, setWas] = useState(open)
  if (open !== was) {
    setWas(open)
    if (open) setOpens(opens + 1)
  }
  const bar = layout === 'full' && bars
  const frame = useRef<HTMLElement>(null), ground = useRef<HTMLDivElement>(null), main = useRef<HTMLDivElement>(null), foot = useRef<HTMLElement>(null), canvas = useRef<HTMLCanvasElement>(null)
  const swap = useRef<HTMLButtonElement>(null)

  // The page makes room (panel.css) and is out of reach while it is covered. Before the sweep, which measures the result.
  useLayoutEffect(() => {
    const root = document.documentElement, app = document.querySelector<HTMLElement>('.shell')
    if (open && docks) root.dataset.aiDock = dir
    if (place === 'full') {
      root.dataset.aiFull = ''
      if (app) app.inert = true
    }
    return () => {
      delete root.dataset.aiDock
      delete root.dataset.aiFull
      if (app) app.inert = false
    }
  }, [open, docks, dir, place])

  const seam = useRef<ReturnType<typeof mountSeam>>(null)
  useLayoutEffect(() => {
    const s = (seam.current = mountSeam(frame.current!, ground.current!, main.current!, foot.current!, canvas.current!))
    return s.destroy
  }, [])
  // The sweep answers the user; a window resized across a threshold just changes over.
  const asked = useRef(view)
  useLayoutEffect(() => {
    seam.current!.go(place, reduced() || view === asked.current)
    asked.current = view
  }, [place]) // eslint-disable-line react-hooks/exhaustive-deps

  // Opening puts the cursor in the composer (or on the frame while the composer is locked); closing gives focus back to the launcher.
  // preventScroll: at that moment the column is still outside the window, and the browser would scroll it into view.
  const opened = useRef(false)
  useEffect(() => {
    if (open === opened.current) return
    opened.current = open
    const field = frame.current!.querySelector<HTMLElement>('.ai-foot :is(textarea, [contenteditable]):not(:disabled)')
    if (open) return (field ?? ground.current!).focus({ preventScroll: true })
    const at = document.activeElement
    if (at && at !== document.body && !frame.current!.contains(at)) return // the user is already elsewhere, in the page
    ;[...document.querySelectorAll<HTMLElement>(`[aria-controls="${ID}"]`)].find((b) => b.checkVisibility())?.focus({ preventScroll: true })
  }, [open])

  const expand = () => {
    onView(layout === 'full' ? 'docked' : 'full')
    swap.current!.focus({ preventScroll: true }) // the handle on the edge goes away: its twin in the header takes over
  }
  // Escape goes one step back, unless something inside used it first (an open popover closes by itself).
  const escape = (e: KeyboardEvent) => {
    if (e.key !== 'Escape' || e.defaultPrevented || e.nativeEvent.isComposing || frame.current!.querySelector(':popover-open')) return
    e.preventDefault()
    onView(layout === 'full' && docks ? 'docked' : 'closed')
  }

  const { follow, behind, toEnd, ...reading } = useReading(scroll, children, current)
  const list = { sessions, current, onOpen, onSettle }, here = sessions.find((s) => s.id === current)
  return (
    <aside
      id={ID} ref={frame} className="ai-frame" dir={dir} lang={lang} aria-label={gt('Assistant')} inert={!open} onKeyDown={escape}
      onDragOver={keepFile} onDrop={keepFile} // the composer takes files; dropped beside it, the browser would leave the app to show them
      data-open={open || undefined} data-layout={layout} data-bar={bar || undefined} data-empty={empty || undefined}
    >
      <div ref={ground} className="ai-ground" tabIndex={-1}>
        {bar && <SessionBar {...list} />}
        <div ref={main} className="ai-main">
          <header className="ai-head">
            <Orb {...look} size={20} dotSize={1.5} paused={!open} className="ai-head-orb" />
            {bar ? <h2>{gt('Assistant')}</h2> : <SessionSelect {...list} />}
            {here && canSettle(here) && (
              <button type="button" className="icon-btn" aria-label={gt('Settle this conversation')} title={gt('Settle this conversation')} onClick={() => {
                onSettle(here.id, true)
                frame.current!.querySelector<HTMLElement>('.ai-foot textarea')?.focus()
              }}>
                <Icon name="check" />
              </button>
            )}
            {!empty && (
              <button type="button" className="icon-btn" aria-label={gt('New conversation')} title={gt('New conversation')} onClick={() => {
                onFresh()
                frame.current!.querySelector<HTMLElement>('.ai-foot :is(textarea, [contenteditable])')?.focus()
              }}>
                <Icon name="plus" />
              </button>
            )}
            {docks && (
              <button ref={swap} type="button" className="icon-btn" onClick={expand}
                {...(layout === 'full' ? { title: gt('Put beside the page'), 'aria-label': gt('Put beside the page') } : { title: gt('Fill the window'), 'aria-label': gt('Fill the window') })}>
                <Swap out={layout === 'docked'} />
              </button>
            )}
            <button type="button" className="icon-btn" aria-label={gt('Close')} title={gt('Close')} onClick={() => onView('closed')}><Icon name="close" /></button>
          </header>
          <div className="ai-stage">
            <div className="ai-body" ref={scroll} {...reading}>
              <div className="ai-flow" ref={follow}><Opens.Provider value={opens}>{children}</Opens.Provider></div>
            </div>
            {!empty && <div className="ai-rail">{rail}</div>}
            {behind && (
              <div className="ai-latest"><Btn small onClick={toEnd}><Icon name="arrowRight" size={15} />{gt('Latest messages')}</Btn></div>
            )}
          </div>
          <footer ref={foot} className="ai-foot">{composer}</footer>
        </div>
      </div>
      <canvas ref={canvas} className="ai-seam" aria-hidden="true" />
      {docks && layout === 'docked' && (
        <button type="button" className="ai-handle" aria-label={gt('Fill the window')} title={gt('Fill the window')} onClick={expand}><Diamond /></button>
      )}
    </aside>
  )
}

/**
 * The reader's place in the conversation. It follows new content down while they are at the end; once they scroll up it leaves
 * them there, and when the column changes width it keeps the same line at the top.
 */
function useReading(scroll: RefObject<HTMLDivElement | null>, content: ReactNode, current: string | null) {
  const follow = useRef<HTMLDivElement>(null), stuck = useRef(true), top = useRef(0)
  const line = useRef<{ el: Element; top: number } | null>(null)
  const [behind, setBehind] = useState(false)
  const toEnd = () => { const b = scroll.current; if (b) b.scrollTop = b.scrollHeight } // gone when the session ends: the observer below can still fire once

  // A question just asked, or another conversation opened: go to its end, wherever the reader was.
  const turns = useRef(0), shown = useRef(current)
  useLayoutEffect(() => {
    const n = follow.current!.querySelectorAll('[data-turn]').length
    if (n > turns.current || current !== shown.current) {
      stuck.current = true
      toEnd()
    }
    turns.current = n
    shown.current = current
  }, [content, current]) // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    const b = scroll.current!, f = follow.current!
    let width = b.clientWidth, height = f.clientHeight, text = ''
    const seen = new ResizeObserver(() => {
      if (stuck.current) toEnd()
      else if (b.clientWidth !== width && line.current?.el.isConnected) b.scrollTop += line.current.el.getBoundingClientRect().top - line.current.top
      // Taller with the same words is a list the reader unfolded, not news.
      const now = f.textContent!
      if (!stuck.current && f.clientHeight > height && now.length > text.length) setBehind(true)
      width = b.clientWidth
      height = f.clientHeight
      text = now
    })
    seen.observe(b)
    seen.observe(f)
    return () => seen.disconnect()
  }, []) // eslint-disable-line react-hooks/exhaustive-deps

  return {
    follow, behind, toEnd,
    onScroll: () => {
      const b = scroll.current!, r = b.getBoundingClientRect()
      // Only moving up is leaving the end: content that grows with an animation (the plan card) also fires scroll events, with the
      // end already further down, and that must not stop the following (the approval buttons ended below the fold).
      if (b.scrollHeight - b.scrollTop - b.clientHeight < 8) stuck.current = true
      else if (b.scrollTop < top.current) stuck.current = false
      top.current = b.scrollTop
      if (stuck.current) setBehind(false)
      const el = document.elementFromPoint(r.left + r.width / 2, r.top + 4)
      line.current = el && el !== b && el !== follow.current && b.contains(el) ? { el, top: el.getBoundingClientRect().top } : null
    },
    // Unfolding something at the end is reading, not following: what was clicked must stay where it is.
    onClick: (e: { target: EventTarget }) => { if ((e.target as Element).closest('summary, [aria-expanded]')) stuck.current = false },
  }
}

/** Phosphor's ArrowsOutSimple and ArrowsInSimple, which the app's Icon map does not have (in the app: two more names there). */
function Swap({ out }: { out: boolean }) {
  return (
    <svg className="icon ai-swap" width="18" height="18" viewBox="0 0 256 256" fill="currentColor" aria-hidden="true">
      <path d={out
        ? 'M216,48V96a8,8,0,0,1-16,0V67.31l-50.34,50.35a8,8,0,0,1-11.32-11.32L188.69,56H160a8,8,0,0,1,0-16h48A8,8,0,0,1,216,48ZM106.34,138.34,56,188.69V160a8,8,0,0,0-16,0v48a8,8,0,0,0,8,8H96a8,8,0,0,0,0-16H67.31l50.35-50.34a8,8,0,0,0-11.32-11.32Z'
        : 'M213.66,53.66,163.31,104H192a8,8,0,0,1,0,16H144a8,8,0,0,1-8-8V64a8,8,0,0,1,16,0V92.69l50.34-50.35a8,8,0,0,1,11.32,11.32ZM112,136H64a8,8,0,0,0,0,16H92.69L42.34,202.34a8,8,0,0,0,11.32,11.32L104,163.31V192a8,8,0,0,0,16,0V144A8,8,0,0,0,112,136Z'} />
    </svg>
  )
}

/** The handle on the edge: a stepped diamond cut out of the squares around it, and in it an arrow to where the assistant will grow. */
function Diamond() {
  return (
    <svg width="33" height="45" viewBox="-1 -1 11 15" shapeRendering="crispEdges" aria-hidden="true">
      <path className="ai-dia-cut" d="M3-1h3v1h1v2h1v1h1v2h1v3h-1v2h-1v1h-1v2h-1v1h-3v-1h-1v-2h-1v-1h-1v-2h-1v-3h1v-2h1v-1h1v-2h1z" />
      <path className="ai-dia" d="M4 0h1v1h1v2h1v1h1v2h1v1h-1v2h-1v1h-1v2h-1v1h-1v-1h-1v-2h-1v-1h-1v-2h-1v-1h1v-2h1v-1h1v-2h1z" />
      <path className="ai-dia-arrow" d="M5 4v1h-1v1h-1v1h1v1h1v1h-1v-1h-1v-1h-1v-1h1v-1h1v-1z" />
    </svg>
  )
}

export function Welcome({ name }: { name: string }) {
  const gt = useGT(), opens = useContext(Opens)
  if (!opens) return null // nobody has opened it yet
  // Reduced motion: no flight, the orb (which then holds still) and the greeting are there at once.
  return (
    <div className="ai-welcome" key={opens}>
      <Orb size={ORB} density={DENSITY} render={reduced() ? undefined : INTRO} className="ai-orb" />
      <h2 className="ai-hi">{gt('Hi {name}, how can I help you?', { name })}</h2>
    </div>
  )
}
