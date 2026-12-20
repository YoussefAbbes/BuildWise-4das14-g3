// Barres en pixels, d'après « Pixel Bar Chart » de 21st.dev (LumeSec, px-bars : même auteur et mêmes utilitaires que le Pixel Select).
// Adapté : paires prévu / réel (au lieu d'une seule série), dépassement dans la couleur d'étincelle avec son écart écrit au-dessus,
// couleurs des jetons de la maquette, police de la page. Gardé : croissance cellule par cellule, ressort, survol, flèches du clavier.
// v5 : grain deux fois plus fin, sans joints ; la barre est pleine en haut et se dissout vers le bas, comme l'aire d'à côté.
import * as React from 'react'
import { clamp, mixRgb, rgba } from './px-select-utils/math'
import { readColor } from './px-select-utils/color'
import { prefersReducedMotion, springEuler } from './px-select-utils/motion'
import { usePixelCanvas } from './px-select-utils/pixel-canvas'

export interface PxPair { label: string; planned: number; actual: number; over?: string }
const AXIS = 34, CELL = 3
const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5] // trame ordonnée 4 × 4

export function PxBars({ data, max, ticks = 4, label, format, height = 236 }: {
  data: readonly PxPair[]; max: number; ticks?: number; label: string; format: (v: number) => string; height?: number
}) {
  const hovered = React.useRef(-1)
  const bars = React.useRef<{ position: number; velocity: number }[]>([])
  const start = React.useRef(0)
  const tip = React.useRef<HTMLSpanElement>(null)

  const { ref, redraw } = usePixelCanvas((f) => {
    const { context: g, palette, canvas, width: w, height: h, time, delta } = f
    const ghost = readColor(canvas, '--bar-ghost'), series = readColor(canvas, '--series'), spark = readColor(canvas, '--spark')
    const col = (w - AXIS) / data.length
    const font = getComputedStyle(canvas).fontFamily
    g.font = `12px ${font}`
    // écran étroit : un nom plus large que sa colonne passe sur deux lignes (coupé à un espace) au lieu de déborder sur ses voisins
    const two = (label: string) => { const at = label.lastIndexOf(' ', Math.ceil(label.length / 2) + 2); return at > 0 ? [label.slice(0, at), label.slice(at + 1)] : [label] }
    const tight = data.some((d) => g.measureText(d.label).width > col - 6)
    const top = 22, bottom = h - (tight ? 40 : 26)
    const cells = Math.floor((bottom - top) / CELL)
    const hover = hovered.current
    let moving = false
    f.clear()
    g.textBaseline = 'middle'
    g.textAlign = 'right'
    for (let q = 0; q <= ticks; q++) {
      const y = bottom - (cells * CELL * q) / ticks
      for (let x = AXIS; x < w; x += 6) f.dot(x, y, palette.foreground, 0.14, 1.6)
      g.globalAlpha = 1
      g.fillStyle = rgba(palette.muted)
      g.fillText(String((max * q) / ticks), AXIS - 8, y)
    }
    if (bars.current.length === 0) start.current = time
    g.textAlign = 'center'
    data.forEach((d, i) => {
      const on = i === hover
      const dim = hover >= 0 && !on ? 0.4 : 1
      const columns = Math.max(4, Math.min(12, Math.floor((col * 0.3) / CELL)))
      const x0 = AXIS + (i + 0.5) * col - columns * CELL - 2
      ;[d.planned, d.actual].forEach((v, k) => {
        const n = i * 2 + k
        const target = (v / max) * cells
        const b = (bars.current[n] ??= { position: 0, velocity: 0 })
        if (prefersReducedMotion()) b.position = target
        else if (time > start.current + n * 0.04) springEuler(b, target, delta, 160, 0.65)
        if (Math.abs(target - b.position) > 0.02 || Math.abs(b.velocity) > 0.05) moving = true
        const base = k === 0 ? ghost : d.over ? spark : series
        const filled = Math.max(0, b.position), full = Math.floor(filled)
        const x1 = x0 + k * (columns * CELL + 5), tone = on ? mixRgb(base, palette.foreground, 0.18) : base
        g.globalAlpha = 0.22 * dim
        g.fillStyle = rgba(tone)
        g.fillRect(x1, bottom - filled * CELL, columns * CELL, filled * CELL)
        for (let c = 0; c < columns; c++)
          for (let r = 0; r <= full; r++) {
            const depth = 1 - r / Math.max(1, filled) // 0 en haut, 1 au pied
            if (depth < 0.06 || r > filled - 2 || (1.12 - depth * 0.85) * 16 > BAYER[(r % 4) * 4 + (c % 4)]) f.dot(x1 + c * CELL, bottom - (r + 1) * CELL, tone, (r === full ? filled - full : 1) * dim, CELL)
          }
        if (k === 1 && d.over) {
          g.globalAlpha = dim
          g.fillStyle = rgba(palette.foreground)
          g.font = `700 12px ${font}`
          g.fillText(d.over, x0 + columns * CELL * 1.5 + 4, bottom - Math.ceil(filled) * CELL - 11)
          g.font = `12px ${font}`
        }
      })
      g.globalAlpha = 1
      g.fillStyle = rgba(on ? palette.foreground : palette.muted)
      if (tight) two(d.label).forEach((line, k, all) => g.fillText(line, AXIS + (i + 0.5) * col, h - (all.length > 1 ? 23 - k * 14 : 16)))
      else g.fillText(d.label, AXIS + (i + 0.5) * col, h - 9)
    })
    const el = tip.current, d = data[hover]
    if (el && d) {
      el.hidden = false
      el.textContent = `${d.label} : ${format(d.actual)} pour ${format(d.planned)} prévus`
      el.style.left = `${clamp(AXIS + (hover + 0.5) * col, 92, w - 92)}px`
      el.style.top = `${Math.max(26, bottom - Math.max(d.planned, d.actual) / max * cells * CELL - 22)}px`
    }
    return moving
  })
  React.useEffect(redraw, [data, max, redraw])

  const set = (i: number) => { hovered.current = i; if (i < 0 && tip.current) tip.current.hidden = true; redraw() }
  return (
    <div className="px-chart">
      <canvas
        ref={ref} tabIndex={0} role="img" style={{ height }}
        aria-label={`${label}. ${data.map((d) => `${d.label} : ${format(d.actual)} pour ${format(d.planned)} prévus${d.over ? `, ${d.over}` : ''}`).join(' ; ')}`}
        onPointerMove={(e) => {
          const r = e.currentTarget.getBoundingClientRect()
          const i = Math.floor((e.clientX - r.left - AXIS) / ((r.width - AXIS) / data.length))
          set(i >= 0 && i < data.length ? i : -1)
        }}
        onPointerLeave={() => set(-1)} onBlur={() => set(-1)}
        onKeyDown={(e) => {
          const step = { ArrowRight: 1, ArrowLeft: -1 }[e.key]
          if (!step) return
          e.preventDefault()
          set(hovered.current < 0 ? 0 : (hovered.current + step + data.length) % data.length)
        }}
      />
      <span ref={tip} hidden className="px-tip" />
    </div>
  )
}
