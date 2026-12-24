// Courbe remplie en trame de pixels, d'après « Dither Growth Chart » de 21st.dev (su2491251). Adapté : une vraie série réalisée et une
// série prévue (au lieu de données générées), même moteur canvas que px-bars (dessine seulement quand c'est utile, au lieu d'une boucle
// sans fin), sans motion ni lucide. Gardé : le remplissage en pixels qui se lève au chargement et le curseur avec son étiquette.
import * as React from 'react'
import { clamp, easeOutCubic, rgba } from './px-select-utils/math'
import { readColor } from './px-select-utils/color'
import { prefersReducedMotion } from './px-select-utils/motion'
import { usePixelCanvas } from './px-select-utils/pixel-canvas'

const AXIS = 34, CELL = 3
const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5] // trame ordonnée 4 × 4

export function DitherArea({ labels, values, planned, max, step, unit, label, height = 236 }: {
  labels: string[]; values: number[]; planned?: number[] /* sans elle : une seule série, l'étiquette ne parle pas de prévu */; max: number; step: number; unit: string; label: string; height?: number
}) {
  const hovered = React.useRef(-1)
  const start = React.useRef(0)
  const tip = React.useRef<HTMLSpanElement>(null)
  const last = values.length - 1
  const say = (i: number) => `${labels[i]} : ${values[i].toLocaleString('fr-FR')}${unit}${planned ? ` réalisé, ${planned[i].toLocaleString('fr-FR')}${unit} prévu` : ''}`

  const { ref, redraw } = usePixelCanvas((f) => {
    const { context: g, palette, canvas, width: w, height: h, time } = f
    const series = readColor(canvas, '--series'), spark = readColor(canvas, '--spark'), ink = palette.foreground
    if (!start.current) start.current = time
    const grow = prefersReducedMotion() ? 1 : easeOutCubic((time - start.current) / 0.9)
    const top = 14, bottom = h - 26, right = w - 14
    const px = (i: number) => AXIS + ((right - AXIS) * i) / last
    const py = (v: number) => bottom - (v / max) * (bottom - top)
    const at = (arr: number[], x: number) => { const e = clamp(((x - AXIS) / (right - AXIS)) * last, 0, last), i = Math.min(Math.floor(e), last - 1); return arr[i] + (arr[i + 1] - arr[i]) * (e - i) }
    f.clear()
    g.font = `12px ${getComputedStyle(canvas).fontFamily}`
    g.textBaseline = 'middle'
    for (let v = 0; v <= max; v += step) {
      for (let x = AXIS; x < w; x += 6) f.dot(x, py(v), ink, 0.14, 1.6)
      g.globalAlpha = 1; g.textAlign = 'right'; g.fillStyle = rgba(palette.muted)
      g.fillText((+v.toFixed(2)).toLocaleString('fr-FR'), AXIS - 8, py(v))
    }
    // remplissage : trame de plus en plus claire vers le bas, crête pleine
    for (let x = AXIS, c = 0; x <= right - CELL + 1; x += CELL, c++) {
      const y0 = py(at(values, x + CELL / 2) * grow)
      for (let y = bottom - CELL, r = 0; y > y0 - CELL; y -= CELL, r++) {
        const depth = (y - y0) / Math.max(1, bottom - y0) // 0 en haut, 1 en bas
        if (y > y0 && (1 - depth * 0.82) * 12 > BAYER[(r % 4) * 4 + (c % 4)]) f.dot(x, y, series, 0.7, CELL)
      }
    }
    // la crête : un trait lisse (v5), les pixels restent dans le remplissage
    g.globalAlpha = 1; g.strokeStyle = rgba(series); g.lineWidth = 2.5; g.lineJoin = 'round'
    g.beginPath(); values.forEach((v, i) => g.lineTo(px(i), py(v * grow))); g.stroke()
    // prévu : pointillé carré dans l'encre
    if (planned) for (let x = AXIS; x <= right; x += 8) f.dot(x, py(at(planned, x)) - 1.5, ink, 0.85 * grow, 3)
    g.globalAlpha = 1; g.fillStyle = rgba(palette.muted)
    const every = Math.ceil(labels.length / 8) // longue série : une étiquette sur `every`, et toujours la dernière
    labels.forEach((l, i) => { if (i !== last && (i % every || last - i < every)) return; g.textAlign = i === 0 ? 'left' : i === last ? 'right' : 'center'; g.fillText(l, i === last ? right + 6 : px(i), h - 9) })
    // curseur : au survol, sinon posé sur le dernier point
    const i = hovered.current < 0 ? last : hovered.current
    const x = px(i), y = py(values[i] * grow)
    if (hovered.current >= 0) { g.fillStyle = rgba(ink); g.globalAlpha = 0.5; g.fillRect(Math.round(x), top, 1, bottom - top) }
    g.globalAlpha = 1
    g.fillStyle = rgba(palette.card); g.fillRect(x - 7, y - 7, 14, 14)
    g.fillStyle = rgba(ink); g.fillRect(x - 6, y - 6, 12, 12)
    g.fillStyle = rgba(spark); g.fillRect(x - 4, y - 4, 8, 8)
    const el = tip.current
    if (el) {
      el.hidden = false
      el.textContent = say(i)
      const half = el.offsetWidth / 2
      el.style.left = `${clamp(x, AXIS + half, w - half)}px`
      el.style.top = `${Math.max(24, py((planned ?? values)[i]) - (planned ? 10 : 16))}px`
    }
    return grow < 1
  })
  React.useEffect(redraw, [values, planned, redraw])
  const set = (i: number) => { hovered.current = i; redraw() }
  return (
    <div className="px-chart">
      <canvas
        ref={ref} tabIndex={0} role="img" style={{ height }}
        aria-label={`${label}. ${labels.map((_, i) => say(i)).join(' ; ')}`}
        onPointerMove={(e) => { const r = e.currentTarget.getBoundingClientRect(); set(clamp(Math.round(((e.clientX - r.left - AXIS) / (r.width - AXIS - 14)) * last), 0, last)) }}
        onPointerLeave={() => set(-1)} onBlur={() => set(-1)}
        onKeyDown={(e) => {
          const s = { ArrowRight: 1, ArrowLeft: -1 }[e.key]
          if (!s) return
          e.preventDefault()
          set(clamp((hovered.current < 0 ? last : hovered.current) + s, 0, last))
        }}
      />
      <span ref={tip} hidden className="px-tip" />
    </div>
  )
}
