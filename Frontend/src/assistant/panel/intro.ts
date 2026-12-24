// The welcome intro: the BuildWise wordmark, as the app's small square pixels, flies into the base orb and becomes it.
// It is an OrbRender, so the orb file stays as it is: the orb tells us every frame where each dot lands on the spinning
// sphere, and we draw that dot somewhere between its wordmark pixel and that spot. At the end each dot is exactly the
// plain orb's dot, still spinning, so nothing jumps when the intro is over.
import { BW_LOGO } from '@panel/pixel-logo/logo-data'
import type { OrbRender } from '../orb/thinking-orbs'

/** One lit pixel of the word: its centre in px from the word's centre, and whether it belongs to "Wise" (the orange letters). */
type Px = { x: number; y: number; wise: boolean }

// The name in logo units (cap height 700): "uild" and "ise" are already in place, the W moves right by wShift (raster.ts).
const END = BW_LOGO.wordEnd, TOP = -100, BOTTOM = 710

function raster(unit: number) {
  const cols = Math.ceil(END / unit) + 1, rows = Math.ceil((BOTTOM - TOP) / unit) + 1
  const c = Object.assign(document.createElement('canvas'), { width: cols, height: rows }).getContext('2d', { willReadFrequently: true })!
  c.setTransform(1 / unit, 0, 0, 1 / unit, 0, -TOP / unit)
  c.fillStyle = '#f00'
  for (const d of [BW_LOGO.b.d, ...BW_LOGO.uild]) c.fill(new Path2D(d))
  c.fillStyle = '#00f'
  for (const d of BW_LOGO.ise) c.fill(new Path2D(d))
  c.translate(BW_LOGO.wShift, 0)
  c.fill(new Path2D(BW_LOGO.w.d))
  const data = c.getImageData(0, 0, cols, rows).data, out: { col: number; row: number; wise: boolean }[] = []
  for (let row = 0; row < rows; row++)
    for (let col = 0; col < cols; col++) {
      const k = (row * cols + col) * 4
      if (data[k + 3] >= 128) out.push({ col, row, wise: data[k + 2] > data[k] })
    }
  return out
}

/** The word `width` px wide on the finest grid that gives at most `max` pixels: as sharp as the orb's dots allow. */
function wordPixels(width: number, max: number) {
  let lo = 4, hi = 600
  for (let k = 0; k < 18; k++) {
    const mid = (lo + hi) / 2
    if (raster(mid).length > max) lo = mid
    else hi = mid
  }
  const scale = width / END
  const px: Px[] = raster(hi).map(({ col, row, wise }) => ({
    x: ((col + 0.5) * hi - END / 2) * scale,
    // centred on the capitals (0..700), so the word sits on the orb's middle
    y: ((row + 0.5) * hi + TOP - 350) * scale,
    wise,
  }))
  return { px, cell: hi * scale }
}

/** cubic-bezier(x1, y1, x2, y2) as a function of x, by bisection: the app's easings for what is drawn frame by frame. */
export function bezier(x1: number, y1: number, x2: number, y2: number) {
  const f = (a: number, b: number, t: number) => 3 * a * t * (1 - t) ** 2 + 3 * b * t * t * (1 - t) + t ** 3
  return (x: number) => {
    let lo = 0, hi = 1
    for (let k = 0; k < 16; k++) {
      const m = (lo + hi) / 2
      if (f(x1, x2, m) < x) lo = m
      else hi = m
    }
    return f(y1, y2, (lo + hi) / 2)
  }
}
const ease = bezier(0.16, 1, 0.3, 1) // --ease (kit.css)
const clamp = (v: number) => Math.min(1, Math.max(0, v))
const hash = (n: number) => { const s = Math.sin(n * 127.1) * 43758.5453; return s - Math.floor(s) }

/** Timings in ms from the panel opening. The word holds long enough to be read, then leaves letter by letter, left first. */
export const HOLD = 520, SPREAD = 560, JITTER = 140, FLY = 1300

/**
 * Pairs each pixel with a dot so the word folds into the sphere without crossing itself: both sets are cut into the same
 * number of vertical slices by rank of x, and paired by rank of y inside each slice. The dots taken are the ones most in
 * front, so the pixels land where they stay visible.
 */
function pair(px: Px[], dots: Float32Array, n: number) {
  const front = [...Array(n).keys()].sort((a, b) => dots[b * 4 + 3] - dots[a * 4 + 3]).slice(0, px.length)
  const words = [...px.keys()].sort((a, b) => px[a].x - px[b].x)
  front.sort((a, b) => dots[a * 4] - dots[b * 4])
  const to = new Int32Array(n).fill(-1), slices = 14
  for (let s = 0; s < slices; s++) {
    const from = Math.floor((s * px.length) / slices), end = Math.floor(((s + 1) * px.length) / slices)
    const w = words.slice(from, end).sort((a, b) => px[a].y - px[b].y)
    const d = front.slice(from, end).sort((a, b) => dots[a * 4 + 1] - dots[b * 4 + 1])
    d.forEach((dot, k) => (to[dot] = w[k]))
  }
  return to
}

/** Depth layers of the landed orb. */
const LAYERS = 12

/** The intro as an orb render; `width` is the word's width in px. The svg needs `overflow: visible`, the word is wider than the orb. */
export function introRender(width: number): OrbRender {
  return {
    mount({ make, pts, size }) {
      const n = pts.length, c = size / 2, t0 = performance.now()
      const { px, cell } = wordPixels(width, n)
      const els = pts.map(() => make('rect')), live = new Float32Array(n * 4), tint = new Int8Array(n).fill(-1)
      // Each pixel leaves when its turn comes: left to right, with a little scatter so the letters do not move as blocks.
      const left = Math.min(...px.map((p) => p.x)), right = Math.max(...px.map((p) => p.x))
      const start = px.map((p, j) => HOLD + ((p.x - left) / (right - left || 1)) * SPREAD + hash(j) * JITTER)
      const landed = Math.max(HOLD + SPREAD, ...start) + FLY
      let to: Int32Array | null = null, layers: SVGElement[] | null = null
      return {
        dot(i, x, y, r, a) {
          live.set([x, y, Math.max(0.45, r), a], i * 4)
        },
        frame() {
          to ??= pair(px, live, n)
          const t = performance.now() - t0
          if (t > landed + 100) {
            // Landed: from here it is the plain orb, and it turns for as long as the welcome is open beside someone's work. A dot's
            // size and strength both come from its depth alone, so a few layers hold them all: a dozen paths to redraw, not 768 dots.
            if (!layers) {
              els.forEach((el) => el.remove())
              layers = Array.from({ length: LAYERS }, () => make('path'))
              layers.forEach((l) => { l.setAttribute('stroke', 'currentColor'); l.setAttribute('stroke-linecap', 'round') })
            }
            const d = layers.map(() => ''), thick = new Float32Array(LAYERS), many = new Int32Array(LAYERS)
            for (let i = 0; i < n; i++) {
              const a = live[i * 4 + 3]
              if (a < 0.01) continue
              const l = Math.min(LAYERS - 1, Math.floor(a * LAYERS))
              d[l] += `M${live[i * 4].toFixed(1)} ${live[i * 4 + 1].toFixed(1)}h0`
              thick[l] += live[i * 4 + 2]
              many[l]++
            }
            layers.forEach((el, l) => {
              el.setAttribute('d', d[l])
              el.setAttribute('stroke-width', (many[l] ? (2 * thick[l]) / many[l] : 0).toFixed(2))
              el.setAttribute('stroke-opacity', ((l + 0.5) / LAYERS).toFixed(2))
            })
            return
          }
          // Dots with no pixel are the ones behind: they come in with the last of the flight.
          const rest = clamp((t - HOLD - SPREAD) / FLY)
          for (let i = 0; i < n; i++) {
            const [lx, ly, lr, la] = live.subarray(i * 4, i * 4 + 4), j = to[i], el = els[i]
            let x = lx, y = ly, h = lr, round = 1, o = la * rest, mix = 0
            if (j >= 0) {
              const p = px[j], e = ease(clamp((t - start[j]) / FLY))
              x = c + p.x + (lx - c - p.x) * e
              y = c + p.y + (ly - c - p.y) * e
              h = cell * 0.42 + (lr - cell * 0.42) * e // a square of 84% of the cell: the app's pixel with its gap
              round = clamp(e * 1.4) // squares round into dots on the way
              o = 1 + (la - 1) * e
              if (p.wise) mix = Math.round((1 - e) * 20) // the orange of "Wise" settles into the orb's ink
            }
            el.setAttribute('x', (x - h).toFixed(2))
            el.setAttribute('y', (y - h).toFixed(2))
            el.setAttribute('width', (2 * h).toFixed(2))
            el.setAttribute('height', (2 * h).toFixed(2))
            el.setAttribute('rx', (h * round).toFixed(2))
            el.setAttribute('fill-opacity', o.toFixed(2))
            if (mix !== tint[i]) {
              tint[i] = mix
              if (mix) el.setAttribute('style', `fill: color-mix(in srgb, var(--logo-w) ${mix * 5}%, currentColor)`)
              else el.removeAttribute('style')
            }
          }
        },
      }
    },
  }
}
