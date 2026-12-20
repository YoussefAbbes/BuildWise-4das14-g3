// The login's pixel dissolve around the composer: squares on a fixed grid, taken or not by the login's own formula, drifting at the
// login's own pace. The big edge beside the page is src/panel/seam.ts and runs on the same clock.
import { useEffect, useRef, type CSSProperties } from 'react'
import { taken } from '@/ui/dissolve-math'
import { hash } from '@panel/pixel-logo/maths.ts'
import './pixels.css'

const SQUARE = 3
const BEAT = 1000 / 12 // the login redraws its drifting squares twelve times a second (pixel-logo/mount.ts)

const still = matchMedia('(prefers-reduced-motion: reduce)')
const beats = new Set<() => void>()
let time = 0, last = 0, raf = 0
/** Seconds of drift so far: one clock, so every edge moves together. */
export const driftTime = () => time
function run(now: number) {
  raf = beats.size && !still.matches ? requestAnimationFrame(run) : 0
  if (now - last < BEAT) return
  time += Math.min(now - last, 100) / 1000 // a tab that was asleep carries on from where it was
  last = now
  beats.forEach((draw) => draw())
}
const wake = () => { if (!raf && beats.size && !still.matches) raf = requestAnimationFrame(run) }
still.addEventListener('change', wake)

/** Calls `draw` at every beat while `el` is on screen. Under reduced motion nothing moves. Returns the way to stop it. */
export function drift(el: Element, draw: () => void) {
  const seen = new IntersectionObserver((es) => {
    if (es.at(-1)!.isIntersecting) { beats.add(draw); wake() } else beats.delete(draw)
  })
  seen.observe(el)
  return () => { seen.disconnect(); beats.delete(draw) }
}

/** Redraws when the box changes size or the theme its colours. */
function follow(el: Element, redraw: () => void) {
  const sized = new ResizeObserver(redraw), themed = new MutationObserver(redraw)
  sized.observe(el)
  themed.observe(document.documentElement, { attributeFilter: ['data-theme', 'data-palette'] })
  return () => { sized.disconnect(); themed.disconnect() }
}

/** Sizes a canvas to its box, one canvas pixel per square. */
function grid(canvas: HTMLCanvasElement, w: number, h: number) {
  const cols = Math.ceil(w / SQUARE), rows = Math.ceil(h / SQUARE)
  if (canvas.width !== cols || canvas.height !== rows) { canvas.width = cols; canvas.height = rows }
  else canvas.getContext('2d')!.clearRect(0, 0, cols, rows)
  canvas.style.inlineSize = `${cols * SQUARE}px`
  canvas.style.blockSize = `${rows * SQUARE}px`
  return { g: canvas.getContext('2d')!, cols, rows }
}

/** How far the squares reach around the composer, in px: below, at the sides, above. Below most, as a shadow would fall. */
const REACH = { below: 26, beside: 14, above: 9 }
const MARGIN = 36 // the canvas around the box; pixels.css has the same number

/**
 * The squares around a rounded box (its parent), in place of a shadow: sparse and pale, a shadow rather than a frame (Malek: "lower the effect on
 * the composer"), thinning outward.
 * `level` is how far they reach (0 to 1); each new `burst` throws them out once and lets them fall back.
 */
export function PixelHalo({ level, burst }: { level: number; burst: number }) {
  const ref = useRef<HTMLCanvasElement>(null)
  const to = useRef(level), go = useRef<(throwOut: boolean) => void>(undefined)
  useEffect(() => {
    const canvas = ref.current!, box = canvas.parentElement!
    let now = to.current, frame = 0
    const draw = () => {
      const w = box.offsetWidth, h = box.offsetHeight
      const { g, cols, rows } = grid(canvas, w + 2 * MARGIN, h + 2 * MARGIN)
      const style = getComputedStyle(canvas), r = Math.min(parseFloat(getComputedStyle(box).borderRadius) || 0, h / 2, w / 2)
      const tones = [style.color, style.getPropertyValue('--px-second')]
      for (let row = 0; row < rows; row++) for (let col = 0; col < cols; col++) {
        // the distance from the square to the box, rounded corners included
        const x = (col + 0.5) * SQUARE - MARGIN - w / 2, y = (row + 0.5) * SQUARE - MARGIN - h / 2
        const dx = Math.abs(x) - w / 2 + r, dy = Math.abs(y) - h / 2 + r
        const out = Math.hypot(Math.max(dx, 0), Math.max(dy, 0)) + Math.min(Math.max(dx, dy), 0) - r
        if (out < -SQUARE) continue // under the box
        const down = y / (Math.abs(x - Math.max(-w / 2 + r, Math.min(w / 2 - r, x))) + Math.abs(y) + 0.01) // 1 straight below, -1 straight above
        const reach = (REACH.beside + (down > 0 ? REACH.below - REACH.beside : REACH.beside - REACH.above) * down) * now
        const up = out / Math.max(1, reach)
        if (up >= 1 || !taken(col, row, 0.52 + Math.max(0, up) * 0.48, time)) continue
        g.fillStyle = tones[hash(col + 5, row + 3) < 0.1 + up * 0.75 ? 1 : 0] // the further out, the paler
        g.fillRect(col, row, 1, 1)
      }
    }
    const step = () => {
      const left = to.current - now
      now = Math.abs(left) < 0.01 ? to.current : now + left * 0.14
      frame = now === to.current ? 0 : requestAnimationFrame(step)
      draw()
    }
    go.current = (throwOut) => {
      if (still.matches) { now = to.current; draw(); return }
      if (throwOut) now = 1.5
      if (!frame) frame = requestAnimationFrame(step)
    }
    const stops = [follow(box, draw), drift(box, () => { if (!frame) draw() })]
    return () => { stops.forEach((stop) => stop()); cancelAnimationFrame(frame) }
  }, [])
  useEffect(() => { to.current = level; go.current!(false) }, [level])
  useEffect(() => { if (burst) go.current!(true) }, [burst])
  return <canvas ref={ref} className="px-halo" aria-hidden style={{ '--px-margin': `${MARGIN}px` } as CSSProperties} />
}
