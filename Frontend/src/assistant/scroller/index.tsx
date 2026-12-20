// A minimap of the conversation: one line per question, dark for those on screen. Lines grow in a wave around the pointer, the
// question is previewed, a click goes to it. The "Message Scroller" of 21st.dev 36527, with the app's square ends.
//
// Contract with the frame: it stands in a slim wrapper (about 30 px, the height of the visible conversation, its outer side on an edge) that says on which side
// of the conversation it is: `--ai-sc-side: start` (also when unset) or `end`. scroller.css reads it with a container style query.
import { useEffect, useRef, useState, type CSSProperties, type KeyboardEvent, type RefObject } from 'react'
import { useGT } from '../i18n'
import './strings'
import './scroller.css'

export type ScrollerProps = {
  /** The questions, in order. Each has an element with data-turn="<id>" inside `scroll`. */
  turns: { id: string; question: string }[]
  scroll: RefObject<HTMLDivElement | null>
}

/** Widths in px: at rest, and around the pointer by distance (the original's 2.8, 2.15, 1.55 and 1.2 times). */
const REST = 16, WAVE = [45, 34, 25, 19]
/** A bar never gets less than this many px of height; beyond that only every second, third… question has one. */
const MIN_ROW = 8
/** Space left above a question that was jumped to. */
const ABOVE = 16

type Seen = { shown: boolean; room: number; current?: string; ids: string }

export function MessageScroller({ turns, scroll }: ScrollerProps) {
  const gt = useGT()
  const rail = useRef<HTMLElement>(null), preview = useRef<HTMLDivElement>(null)
  const picked = useRef<{ id: string; top: number }>(null) // the last jump, and where it ends
  const [host, setHost] = useState<HTMLDivElement | null>(null)
  const [seen, setSeen] = useState<Seen>({ shown: false, room: 0, ids: '' })
  const [hot, setHot] = useState<string>(), [over, setOver] = useState(false) // `hot` outlives `over`, for the preview's way out
  const all = turns.map((t) => t.id).join(' ')

  // The frame can swap its scrolling element (docked, full): look again after every render.
  useEffect(() => setHost(scroll.current))

  useEffect(() => {
    if (!host) return
    let frame = 0
    const measure = () => {
      const box = host.getBoundingClientRect(), tall = host.clientHeight, left = host.scrollHeight - tall - host.scrollTop
      // What is being read is the last question above a line near the top. Over the last screen the line slides to the bottom:
      // the last questions cannot reach the top and would never be the current one.
      const line = Math.max(80, tall - left)
      const ids: string[] = []
      let current: string | undefined
      for (const el of host.querySelectorAll<HTMLElement>('[data-turn]')) {
        const r = el.getBoundingClientRect(), top = r.top - box.top, id = el.dataset.turn!
        if (top < tall && r.bottom > box.top) ids.push(id)
        if (!current || top <= line) current = id
      }
      if (picked.current && Math.abs(host.scrollTop - picked.current.top) < 2) current = picked.current.id
      const next: Seen = { shown: turns.length >= 2 && host.scrollHeight - tall > 8, room: rail.current?.clientHeight || tall, current, ids: ids.join(' ') }
      setSeen((was) => (JSON.stringify(was) === JSON.stringify(next) ? was : next))
    }
    const soon = () => { cancelAnimationFrame(frame); frame = requestAnimationFrame(measure) }
    const sizes = new ResizeObserver(soon)
    for (const el of [host, ...host.children]) sizes.observe(el)
    if (rail.current) sizes.observe(rail.current)
    host.addEventListener('scroll', soon, { passive: true })
    soon()
    return () => { cancelAnimationFrame(frame); sizes.disconnect(); host.removeEventListener('scroll', soon) }
  }, [host, all, turns.length, seen.shown])

  useEffect(() => {
    if (seen.shown) preview.current!.togglePopover(over)
  }, [over, seen.shown])

  if (!seen.shown) return null

  const step = Math.ceil(turns.length / Math.max(1, Math.floor(seen.room / MIN_ROW) - 1))
  const bars = turns.filter((t, i) => i % step === 0 || t.id === seen.current)
  const at = over ? bars.findIndex((t) => t.id === hot) : -1
  const stop = at >= 0 ? hot : seen.current
  const visible = new Set(seen.ids.split(' '))

  const show = (id: string) => { setHot(id); setOver(true) }
  const jump = (id: string) => {
    const el = host && [...host.querySelectorAll<HTMLElement>('[data-turn]')].find((e) => e.dataset.turn === id)
    if (!el) return
    const top = el.getBoundingClientRect().top - host.getBoundingClientRect().top + host.scrollTop - ABOVE
    picked.current = { id, top: Math.max(0, Math.min(top, host.scrollHeight - host.clientHeight)) }
    if (Math.abs(host.scrollTop - picked.current.top) < 2) setSeen({ ...seen, current: id }) // already there: no scroll event will say so
    host.scrollTo({ top: picked.current.top, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
    // Reading goes on from there: the next Tab or arrow key starts at the question, not at the rail.
    if (!el.hasAttribute('tabindex')) {
      el.tabIndex = -1
      el.addEventListener('blur', () => el.removeAttribute('tabindex'), { once: true })
    }
    el.focus({ preventScroll: true })
  }
  const onKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    const items = [...e.currentTarget.querySelectorAll('button')], i = items.indexOf(e.target as HTMLButtonElement)
    const to = { ArrowDown: i + 1, ArrowUp: i - 1, Home: 0, End: items.length - 1 }[e.key]
    if (to !== undefined) { e.preventDefault(); items[Math.max(0, Math.min(to, items.length - 1))].focus() }
    else if (e.key === 'Escape' && over) { e.preventDefault(); e.stopPropagation(); setOver(false) } // the preview only, not the assistant
  }
  return (
    <nav ref={rail} className="ai-sc" aria-label={gt('Questions in this conversation')} onPointerLeave={() => setOver(false)} onKeyDown={onKeyDown}>
      {bars.map((t, i) => {
        const read = t.id === seen.current, inView = visible.has(t.id)
        const wide = (at >= 0 && WAVE[Math.abs(i - at)]) || REST
        return (
          <button
            key={t.id} type="button" aria-label={t.question} aria-current={read || undefined} tabIndex={t.id === stop ? 0 : -1}
            style={t.id === hot ? ({ anchorName: '--ai-sc-hot' } as CSSProperties) : undefined}
            onClick={() => jump(t.id)} onPointerEnter={() => show(t.id)} onFocus={() => show(t.id)} onBlur={() => setOver(false)}
          >
            <span data-dark={inView || read || i === at || undefined} data-hot={i === at || undefined} style={{ inlineSize: wide }} />
          </button>
        )
      })}
      {/* In the top layer, so the slim wrapper cannot clip it; hidden from screen readers, which get the question from its bar.
          `hint`: Escape puts it away wherever the focus is, and it leaves other popovers open. */}
      <div ref={preview} popover="hint" className="ai-sc-tip" aria-hidden onToggle={(e) => { if (e.newState === 'closed') setOver(false) }}><p dir="auto">{turns.find((t) => t.id === hot)?.question}</p></div>
    </nav>
  )
}
