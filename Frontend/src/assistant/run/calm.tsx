// Two small things that keep a growing conversation quiet.
import { useLayoutEffect, useRef, useState, type ReactNode } from 'react'

/** A box whose height follows its content with the app's ease instead of jumping. Closed, it has no height and is inert. */
export function Calm({ open = true, children }: { open?: boolean; children: ReactNode }) {
  const outer = useRef<HTMLDivElement>(null), inner = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    // The first size replaces `auto`, which does not transition: content that is there from the start does not unfold.
    const seen = new ResizeObserver(([e]) => { outer.current!.style.blockSize = `${e.borderBoxSize[0].blockSize}px` })
    seen.observe(inner.current!)
    return () => seen.disconnect()
  }, [])
  return <div ref={outer} className="ai-run-calm" inert={!open}><div ref={inner}>{children}</div></div>
}

/**
 * The place of each key in the batch it arrived with, to stagger things that land together: the service is polled, so five can
 * come at once. Keys there at mount get -1 (nothing to animate), unless `live`.
 */
export function useBatch(keys: string[], live = false) {
  const [seen, setSeen] = useState(() => new Map(live ? [] : keys.map((k) => [k, -1])))
  const fresh = keys.filter((k) => !seen.has(k))
  if (!fresh.length) return seen
  const next = new Map([...seen, ...fresh.map((k, i) => [k, i] as const)])
  setSeen(next) // while rendering, so the first paint of a new row already has its place
  return next
}
