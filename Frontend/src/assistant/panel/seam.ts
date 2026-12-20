// The pixel edge between the app and the assistant, and the sweep that carries it from one layout to the other.
// One number drives everything: `cut`, the place along the window (px from the inline start) where the assistant's ground begins.
//   closed: just past the far edge     docked: the column's edge     full: just before the near edge, so the edge is out of sight
// The ground always covers the window and is clipped at `cut`; the canvas above both draws the navy front that hides the clip's
// straight line. The squares sit on a fixed grid and are taken or given back as the front passes, with the login's own formulas, and drift
// at rest as they do there.
import { lift, taken } from '@/ui/dissolve-math'
import { drift, driftTime } from '../pixels'
import { bezier } from './intro'

export type Place = 'closed' | 'docked' | 'full'

/** At rest, in px: the solid foot (it sways by SLANT along the height), then the squares that thin out into the tint. */
const FOOT = 1, SLANT = 4, TAIL = 30
/** Added while it travels: a thicker foot, a longer tail, and squares thrown ahead over the app. */
const FOOT_UP = 12, TAIL_UP = 120, AHEAD = 110
const SQUARE = 3
const ease = bezier(0.3, 0.9, 0.3, 1) // --fold (shell/v4.css): the app's own curve for its sidebar, the other thing that changes width

export function mountSeam(frame: HTMLElement, ground: HTMLElement, main: HTMLElement, foot: HTMLElement, canvas: HTMLCanvasElement) {
  const g = canvas.getContext('2d')!
  let place: Place = 'closed', raf = 0
  let W = 0, H = 0, square = SQUARE, origin = 0 // of the grid, so that a square starts exactly on the docked edge
  let cut = 0, swell = 0 // where the front is, and how far it is swollen by its speed (0 at rest, 1 at most)
  let column = 0, shift = 0 // where the conversation starts in the layout, and how far it is moved from there

  const rtl = () => getComputedStyle(frame).direction === 'rtl'
  const restOf = (p: Place) => (p === 'closed' ? W + 24 : p === 'full' ? -(FOOT + SLANT + TAIL) : W - main.offsetWidth)

  function measure() {
    W = frame.clientWidth
    H = frame.clientHeight
    const dpr = devicePixelRatio || 1
    square = Math.round(SQUARE * dpr) / dpr
    const r = foot.getBoundingClientRect()
    column = (rtl() ? W - r.right : r.left) + parseFloat(getComputedStyle(foot).paddingInlineStart) // the composer's edge, and the text's
    origin = place === 'docked' ? (restOf('docked') % square) - square : 0
    const cols = Math.ceil((W - origin) / square), rows = Math.ceil(H / square)
    if (canvas.width !== cols || canvas.height !== rows) { canvas.width = cols; canvas.height = rows }
    canvas.style.width = `${cols * square}px`
    canvas.style.height = `${rows * square}px`
    canvas.style.insetInlineStart = `${origin}px`
  }

  function paint() {
    const side = rtl()
    ground.style.clipPath = cut <= 0 ? '' : `inset(0 ${side ? cut : 0}px 0 ${side ? 0 : cut}px)`
    main.style.translate = shift ? `${side ? -shift : shift}px` : ''
    g.clearRect(0, 0, canvas.width, canvas.height)
    if (place === 'closed' && !raf) return
    g.fillStyle = getComputedStyle(canvas).color
    const time = driftTime(), rows = canvas.height, tail = TAIL + TAIL_UP * swell, ahead = AHEAD * swell
    const at = (x: number) => Math.round((x - origin) / square), edge = at(cut)
    for (let row = 0; row < rows; row++) {
      const foot = cut + FOOT + FOOT_UP * swell + SLANT * (1 + 3 * swell) * lift(row / rows, time), solid = at(foot)
      g.fillRect(edge, row, Math.max(1, solid - edge), 1)
      const end = at(foot + tail)
      for (let col = Math.max(0, solid); col < end; col++) if (taken(row, col, ((col + 0.5) * square + origin - foot) / tail, time)) g.fillRect(col, row, 1, 1)
      if (ahead < square) continue
      for (let col = Math.max(0, at(cut - ahead)); col < edge; col++) if (taken(row, col, (cut - (col + 0.5) * square - origin) / ahead, time)) g.fillRect(col, row, 1, 1)
    }
  }

  function settle() {
    cancelAnimationFrame(raf)
    raf = 0
    shift = swell = 0
    main.style.translate = ''
    measure()
    cut = restOf(place)
    delete frame.dataset.moving
    paint()
  }

  /** Call it once the new layout is in the page (a layout effect): it starts from what is on screen now. */
  function go(to: Place, still: boolean) {
    const from = place, seen = column + shift, swell0 = swell
    place = to
    if (still || from === to) return settle()
    main.style.translate = ''
    measure()
    const a = from === 'closed' && !raf ? restOf('closed') : cut, b = restOf(to)
    // Opening and closing, the column travels with its edge; between docked and full it glides from its old place to the new one.
    const s0 = from === 'closed' ? a - b : seen - column, s1 = to === 'closed' ? s0 + b - a : 0
    const ms = from === 'closed' || to === 'closed' ? 520 : 680
    cut = a
    shift = s0
    frame.dataset.moving = ''
    let t0 = 0
    cancelAnimationFrame(raf)
    raf = requestAnimationFrame(function step(now) {
      t0 ||= now
      const t = Math.min(1, (now - t0) / ms), e = ease(t), k = Math.min(1, t * 8)
      if (t === 1) return settle()
      cut = a + (b - a) * e
      shift = s0 + (s1 - s0) * e
      swell = swell0 * (1 - k) + Math.sin(Math.PI * e) * k
      raf = requestAnimationFrame(step)
      paint()
    })
    paint()
  }

  // The window changes size, or the theme its colours: redraw in place. A sweep under way ends there, in the right layout.
  const sized = new ResizeObserver(() => { if (frame.clientWidth !== W || frame.clientHeight !== H) settle() })
  sized.observe(frame)
  const themed = new MutationObserver(() => { if (!raf) paint() })
  themed.observe(document.documentElement, { attributeFilter: ['data-theme', 'data-palette'] })
  const rest = drift(canvas, () => { if (!raf && place === 'docked') paint() })
  settle()
  return {
    go,
    destroy() {
      rest()
      cancelAnimationFrame(raf)
      sized.disconnect()
      themed.disconnect()
    },
  }
}
