// Graphique SVG sans bibliothèque, repris tel quel du tableau de bord de Frontend.
import { useId, useState } from 'react'
import { Icon } from '../screens/Icons'
import './chart.css'

export interface Series {
  labels: string[]
  values: number[]
  max: number
  step: number
  unit: string
  low?: number[]     // bande autour de la courbe
  high?: number[]
  planned?: number[] // courbe prévue (DitherArea)
  targets?: number[] // objectif, reste hachuré au-dessus de la barre
}

// Courbe lissée (Catmull-Rom vers Bézier) dans un repère 0..100.
function smooth(pts: number[][]) {
  return pts.map(([x, y], i) => {
    if (i === 0) return `M${x},${y}`
    const [x0, y0] = pts[i - 1], [xp, yp] = pts[i - 2] ?? pts[i - 1], [xn, yn] = pts[i + 1] ?? pts[i]
    return `C${x0 + (x - xp) / 6},${y0 + (y - yp) / 6} ${x - (xn - x0) / 6},${y - (yn - y0) / 6} ${x},${y}`
  }).join('')
}

// Graphique SVG sans bibliothèque : x en %, y en px (hauteur fixe), donc le texte ne se déforme jamais.
const H = 252, TOP = 36, BOTTOM = 204, L = 9, R = 98

export function Chart({ title, data, initial }: { title: string; data: Series; initial: 'line' | 'bars' }) {
  const [type, setType] = useState(initial)
  const [active, setActive] = useState<number | null>(null)
  const id = useId()
  const n = data.labels.length
  const bars = type === 'bars'
  const slot = (R - L) / n
  const x = (i: number) => (bars ? L + slot * (i + 0.5) : L + ((R - L) * i) / (n - 1))
  const y = (v: number) => BOTTOM - (v / data.max) * (BOTTOM - TOP)
  const unit = (i: number) => [i * 100 / (n - 1), 100 - (data.values[i] / data.max) * 100]
  const local = (arr: number[]) => arr.map((v, i) => [i * 100 / (n - 1), 100 - (v / data.max) * 100])
  const ticks = Array.from({ length: data.max / data.step + 1 }, (_, i) => i * data.step)
  const tip = (i: number) => (bars && data.targets ? `${data.values[i]} / ${data.targets[i]}` : `${data.values[i]}${data.unit}`)
  const top = (i: number) => y(bars && data.targets ? Math.max(data.values[i], data.targets[i]) : data.values[i])

  return (
    <section className="block">
      <header className="block-head">
        <h2>{title}</h2>
        <div className="tools">
          <div className="toggle" role="group" aria-label="Type de graphique">
            <button type="button" aria-pressed={!bars} aria-label="Courbe" onClick={() => setType('line')}><Icon name="chartLine" size={16} /></button>
            <button type="button" aria-pressed={bars} aria-label="Barres" onClick={() => setType('bars')}><Icon name="chartBars" size={16} /></button>
          </div>
          <button type="button" className="icon-btn" aria-label="Télécharger le graphique" title="Bientôt disponible"><Icon name="download" size={16} /></button>
        </div>
      </header>

      <div className="chart" data-type={type}>
        <svg width="100%" height={H} role="group" aria-label={`${title}, données de démonstration`}>
          <defs>
            <pattern id={id} width="7" height="7" patternUnits="userSpaceOnUse" patternTransform="rotate(45)">
              <rect className="hatch-bg" width="7" height="7" />
              <line className="hatch-line" y2="7" />
            </pattern>
          </defs>

          {ticks.map((t) => (
            <g key={t}>
              <line className={t ? 'grid' : 'grid base'} x1={`${L}%`} x2={`${R}%`} y1={y(t)} y2={y(t)} />
              <text x={`${L - 1.5}%`} y={y(t)} textAnchor="end" dominantBaseline="middle">{t}</text>
            </g>
          ))}
          {data.labels.map((label, i) => {
            const [first, ...rest] = label.split(' ')
            const on = i === active ? ' on' : ''
            const anchor = !bars && i === n - 1 ? 'end' : 'middle' // la dernière étiquette d'une courbe reste dans la carte
            return rest.length === 0 ? (
              <text key={label} className={on} x={`${x(i)}%`} y={BOTTOM + 22} textAnchor={anchor}>{label}</text>
            ) : (
              // Deux variantes : une ligne si la carte est large, deux lignes si elle est étroite (voir le CSS)
              <g key={label} className={on}>
                <text className="lbl-wide" x={`${x(i)}%`} y={BOTTOM + 22} textAnchor={anchor}>{label}</text>
                <text className="lbl-narrow" y={BOTTOM + 22} textAnchor="middle" aria-hidden="true">
                  <tspan x={`${x(i)}%`}>{first}</tspan>
                  <tspan x={`${x(i)}%`} dy="15">{rest.join(' ')}</tspan>
                </text>
              </g>
            )
          })}

          {!bars && (
            <svg x={`${L}%`} y={TOP} width={`${R - L}%`} height={BOTTOM - TOP} viewBox="0 0 100 100" preserveAspectRatio="none" overflow="visible">
              {data.low && data.high && (
                <path className="band" d={`${smooth(local(data.high))}${smooth(local(data.low).reverse()).replace('M', 'L')}Z`} />
              )}
              <path className="curve" vectorEffect="non-scaling-stroke" d={smooth(data.values.map((_, i) => unit(i)))} />
            </svg>
          )}

          {data.values.map((v, i) => (
            <g
              key={i} className="pt" tabIndex={0} role="img"
              aria-label={`${data.labels[i]} : ${v}${data.unit}${bars && data.targets ? `, objectif ${data.targets[i]}` : ''}`}
              onMouseEnter={() => setActive(i)} onMouseLeave={() => setActive(null)}
              onFocus={() => setActive(i)} onBlur={() => setActive(null)}
            >
              {bars ? (
                <>
                  {data.targets && (
                    <rect fill={`url(#${id})`} x={`${x(i) - slot * 0.3}%`} width={`${slot * 0.6}%`} y={y(data.targets[i])} height={BOTTOM - y(data.targets[i])} rx="6" />
                  )}
                  <rect className="bar" x={`${x(i) - slot * 0.3}%`} width={`${slot * 0.6}%`} y={y(v)} height={BOTTOM - y(v)} rx="6" />
                </>
              ) : (
                <svg x={`${x(i)}%`} y={y(v)} width="1" height="1" overflow="visible">
                  <circle className="hit" r="18" />
                  <circle className="dot" r="3.5" />
                </svg>
              )}
            </g>
          ))}

          {active !== null && (
            <svg className="tip" x={`${x(active)}%`} y={top(active)} width="1" height="1" overflow="visible" aria-hidden="true">
              {!bars && <line y1="5" y2={BOTTOM - top(active)} />}
              <rect x={-(tip(active).length * 7.5 + 16) / 2} y="-31" width={tip(active).length * 7.5 + 16} height="23" rx="6" />
              <text y="-19" textAnchor="middle" dominantBaseline="middle">{tip(active)}</text>
            </svg>
          )}
        </svg>
      </div>

      {bars && data.targets && (
        <p className="legend">
          <span className="key key-bar" />Réalisé
          <svg className="key" width="12" height="12" aria-hidden="true"><rect width="12" height="12" rx="3" fill={`url(#${id})`} /></svg>Objectif
        </p>
      )}
    </section>
  )
}

