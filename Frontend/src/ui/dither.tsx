// Graphiques de la v5 : des formes de graphique ordinaires (contours lisses, SVG ou HTML) dont seul le remplissage est en pixels, par une
// trame ordonnée 4 × 4. Formes choisies sur 21st.dev : radar « Chart Radar Dither », anneau « Dither Donut Chart », entonnoir « Funnel
// Chart », carte proportionnelle « Treemap », calendrier de chaleur « Calendar Heatmap », un carré par unité « Waffle ». Réécrites ici : les
// originaux tournent en boucle ou demandent motion, d3 et @tanstack/charts. Aucune dépendance, une animation à l'apparition, aucune boucle.
// Partout : survol et clavier donnent la valeur, et le texte du graphique existe aussi pour un lecteur d'écran.
import { useEffect, useId, useRef, useState, type CSSProperties, type ReactNode } from 'react'
import { Avatar } from './kit'
import './dither.css'

const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5]
const CELL = 3, TILE = CELL * 4
export const fr = (n: number, d = 1) => n.toLocaleString('fr-FR', { maximumFractionDigits: d })

/** Trame en motif SVG. `level` : 0 vide … 16 plein. */
function Dither({ id, tone, level }: { id: string; tone: string; level: number }) {
  return (
    <pattern id={id} width={TILE} height={TILE} patternUnits="userSpaceOnUse">
      <rect width={TILE} height={TILE} style={{ fill: tone }} opacity="0.13" />
      {BAYER.map((b, i) => b < level && <rect key={i} x={(i % 4) * CELL} y={Math.floor(i / 4) * CELL} width={CELL} height={CELL} style={{ fill: tone }} shapeRendering="crispEdges" />)}
    </pattern>
  )
}
/** La même trame en masque CSS, pour les formes HTML. */
const masks = new Map<number, string>()
export function mask(level: number): CSSProperties {
  let m = masks.get(level)
  if (!m) {
    const d = BAYER.map((b, i) => (b < level ? `M${(i % 4) * CELL} ${Math.floor(i / 4) * CELL}h${CELL}v${CELL}h-${CELL}z` : '')).join('')
    masks.set(level, (m = `url("data:image/svg+xml,${encodeURIComponent(`<svg xmlns='http://www.w3.org/2000/svg' width='${TILE}' height='${TILE}' shape-rendering='crispEdges'><path d='${d}'/></svg>`)}")`))
  }
  return { maskImage: m, maskSize: `${TILE}px ${TILE}px` }
}
/** Cinq remplissages distincts par la densité autant que par la couleur : l'orange et le rouge restent réservés à ce qui demande attention. */
export const fills: [tone: string, level: number][] = [['var(--ink)', 16], ['var(--series)', 16], ['var(--series)', 9], ['var(--series)', 4], ['var(--ink)', 2]]
const Swatch = ({ n }: { n: number }) => <i className="swatch" style={{ ['--t' as string]: fills[n][0] }}><b style={mask(fills[n][1])} /></i>

interface More { enter?: () => void; leave?: () => void }
type On = { currentTarget: Element }
/** Cadre commun : largeur mesurée (un pixel de trame reste un pixel), départ de l'animation à l'écran, étiquette au survol et au focus. */
function usePlot() {
  const ref = useRef<HTMLDivElement>(null)
  const [w, setW] = useState(0)
  const [seen, setSeen] = useState(false)
  const [tip, setTip] = useState<{ x: number; y: number; text: string } | null>(null)
  useEffect(() => {
    const el = ref.current!
    const size = new ResizeObserver(() => setW(Math.floor(el.clientWidth)))
    const view = new IntersectionObserver(([e]) => { if (e.isIntersecting) { setSeen(true); view.disconnect() } }, { threshold: 0.15 })
    size.observe(el); view.observe(el)
    return () => { size.disconnect(); view.disconnect() }
  }, [])
  const show = (el: Element, text: string) => {
    const a = el.getBoundingClientRect(), b = ref.current!.getBoundingClientRect(), half = Math.min(b.width / 2, text.length * 3.5 + 12)
    setTip({ x: Math.min(b.width - half, Math.max(half, a.left + a.width / 2 - b.left)), y: a.top - b.top - 7, text })
  }
  const on = (text: string, more?: More) => {
    const enter = (e: On) => { show(e.currentTarget, text); more?.enter?.() }, leave = () => { setTip(null); more?.leave?.() }
    return { onPointerEnter: enter, onPointerLeave: leave, onFocus: enter, onBlur: leave }
  }
  /** la même chose, pour une marque qui n'est ni un lien ni un bouton */
  const mark = (text: string, more?: More) => ({ ...on(text, more), tabIndex: 0, role: 'img', 'aria-label': text })
  const wrap = (className: string, children: ReactNode) => (
    <div ref={ref} className={`dz ${className}${seen ? ' is-in' : ''}`}>{children}{tip && <span className="px-tip" style={{ left: tip.x, top: tip.y }}>{tip.text}</span>}</div>
  )
  return { w, on, mark, wrap }
}

const polar = (cx: number, cy: number, r: number, a: number) => [cx + r * Math.cos(a), cy + r * Math.sin(a)]
const at = (p: number[]) => `${p[0].toFixed(2)},${p[1].toFixed(2)}`
/** Secteur d'anneau, de `a` à `b` en tours (0 = midi). */
function arc(c: number, r0: number, r1: number, a: number, b: number) {
  const A = (a - 0.25) * Math.PI * 2, B = (Math.min(b, a + 0.9999) - 0.25) * Math.PI * 2, big = b - a > 0.5 ? 1 : 0
  return `M${at(polar(c, c, r1, A))}A${r1} ${r1} 0 ${big} 1 ${at(polar(c, c, r1, B))}L${at(polar(c, c, r0, B))}A${r0} ${r0} 0 ${big} 0 ${at(polar(c, c, r0, A))}Z`
}
/** Courbe lissée qui passe par les points sans les dépasser (tangente nulle à chaque sommet et chaque creux). */
function curve(p: number[][]) {
  const slope = (i: number) => {
    const a = p[i - 1], b = p[i], c = p[i + 1]
    return a && c && (b[1] - a[1]) * (c[1] - b[1]) > 0 ? (c[1] - a[1]) / (c[0] - a[0]) : 0
  }
  return p.map(([x, y], i) => {
    if (!i) return `M${x},${y}`
    const [x0, y0] = p[i - 1], m = (x - x0) / 3
    return `C${x0 + m},${y0 + slope(i - 1) * m} ${x - m},${y - slope(i) * m} ${x},${y}`
  }).join('')
}

// ---------- Jauge ronde ----------
export function Ring({ value, size = 52, thick = 7, tone = 'var(--series)', children, label }: { value: number; size?: number; thick?: number; tone?: string; children?: ReactNode; label?: string }) {
  const id = useId(), c = size / 2, v = Math.min(1, Math.max(0, value))
  const { wrap } = usePlot()
  return wrap('gauge', (
    <div className="ring-in" style={{ width: size, height: size }} role={label ? 'img' : undefined} aria-label={label}>
      <svg width={size} height={size} aria-hidden="true">
        <defs>
          <Dither id={`${id}t`} tone={tone} level={2} /><Dither id={`${id}v`} tone={tone} level={13} />
          <mask id={`${id}m`}><circle className="sweep" cx={c} cy={c} r={c - thick / 2} pathLength={1} strokeWidth={thick + 2} style={{ ['--to' as string]: v }} transform={`rotate(-90 ${c} ${c})`} /></mask>
        </defs>
        <path d={arc(c, c - thick, c, 0, 1)} fill={`url(#${id}t)`} />
        {v > 0 && <g mask={`url(#${id}m)`}><path d={arc(c, c - thick, c, 0, 1)} style={{ fill: tone }} opacity="0.35" /><path d={arc(c, c - thick, c, 0, 1)} fill={`url(#${id}v)`} /></g>}
      </svg>
      {children && <span className="ring-c">{children}</span>}
    </div>
  ))
}

// ---------- Anneau et sa légende : la part de chaque poste ----------
export function Donut({ items, format, total }: { items: { label: string; value: number }[]; format: (v: number) => string; total: string }) {
  const id = useId(), [hot, setHot] = useState(-1), { wrap } = usePlot()
  const S = 196, c = S / 2, sum = items.reduce((a, b) => a + b.value, 0) || 1
  let acc = 0
  const parts = items.map((d, i) => { const a = acc; acc += d.value / sum; return { ...d, i, a, b: acc, pct: Math.round((d.value / sum) * 100) } })
  const set = (i: number) => ({ onPointerEnter: () => setHot(i), onPointerLeave: () => setHot(-1) })
  return wrap('donut', (
    <>
      <div className="donut-pie">
        <svg width={S + 12} height={S + 12} viewBox={`-6 -6 ${S + 12} ${S + 12}`} role="img" aria-label={parts.map((p) => `${p.label} : ${p.pct} %`).join(', ')}>
          <defs>
            {fills.map(([t, l], i) => <Dither key={i} id={`${id}${i}`} tone={t} level={l} />)}
            <mask id={`${id}m`} maskUnits="userSpaceOnUse" x="-6" y="-6" width={S + 12} height={S + 12}><circle className="sweep" cx={c} cy={c} r={c - 18} pathLength={1} strokeWidth="60" style={{ ['--to' as string]: 1 }} transform={`rotate(-90 ${c} ${c})`} /></mask>
          </defs>
          <g mask={`url(#${id}m)`}>
            {parts.filter((p) => p.value > 0).map((p) => {
              const mid = ((p.a + p.b) / 2 - 0.25) * Math.PI * 2, gap = parts.length > 1 ? 0.004 : 0
              return <path key={p.label} {...set(p.i)} className={hot >= 0 && hot !== p.i ? 'dim' : undefined} d={arc(c, c - 36, c, p.a + gap, Math.max(p.a + gap + 0.002, p.b - gap))} fill={`url(#${id}${p.i % 5})`} style={{ translate: hot === p.i ? `${Math.cos(mid) * 5}px ${Math.sin(mid) * 5}px` : undefined }} />
            })}
          </g>
        </svg>
        <p aria-hidden="true"><strong>{hot >= 0 ? `${parts[hot].pct} %` : total}</strong><small>{hot >= 0 ? parts[hot].label : 'au total'}</small></p>
      </div>
      <ul className="donut-keys">{parts.map((p) => <li key={p.label} {...set(p.i)} className={hot === p.i ? 'on' : undefined}><Swatch n={p.i % 5} /><span>{p.label}</span><strong>{format(p.value)}</strong><small>{p.pct} %</small></li>)}</ul>
    </>
  ))
}

// ---------- Radar : forces et faiblesses, comparées à l'équipe ----------
export function Radar({ axes, values, compare, max = 5, compareLabel }: { axes: string[]; values: number[]; compare: number[]; max?: number; compareLabel: string }) {
  const id = useId(), { wrap, mark } = usePlot()
  const W = 380, H = 296, cx = W / 2, cy = 158, R = 104, n = axes.length
  const a = (i: number) => (i / n - 0.25) * Math.PI * 2
  const poly = (f: (i: number) => number) => axes.map((_, i) => at(polar(cx, cy, R * f(i), a(i)))).join(' ')
  const low = Math.min(...values), high = Math.max(...values)
  return wrap('radar', (
    <>
      <svg viewBox={`0 0 ${W} ${H}`} width={W} height={H} role="group" aria-label="Forces et faiblesses">
        <defs><Dither id={id} tone="var(--series)" level={7} /></defs>
        {[1, 2, 3, 4, 5].map((k) => <polygon key={k} className="web" points={poly(() => k / 5)} />)}
        {axes.map((l, i) => { const p = polar(cx, cy, R, a(i)); return <line key={l} className="web" x1={cx} y1={cy} x2={p[0]} y2={p[1]} /> })}
        <g className="bloom" key={values.join()} style={{ transformOrigin: `${cx}px ${cy}px` }}><polygon points={poly((i) => values[i] / max)} fill={`url(#${id})`} className="shape" /></g>
        <polygon points={poly((i) => compare[i] / max)} className="versus" />
        {axes.map((l, i) => {
          const p = polar(cx, cy, (R * values[i]) / max, a(i)), q = polar(cx, cy, R + 16, a(i)), c = Math.cos(a(i)), anchor = c > 0.3 ? 'start' : c < -0.3 ? 'end' : 'middle'
          return (
            <g key={l} className="axis" {...mark(`${l} : ${fr(values[i])} sur ${max}, ${compareLabel.toLowerCase()} ${fr(compare[i])}`)}>
              <circle cx={p[0]} cy={p[1]} r="18" fill="transparent" />
              <rect className={values[i] === low ? 'v low' : 'v'} x={p[0] - 5} y={p[1] - 5} width="10" height="10" />
              <text x={q[0]} y={q[1] + (i === 0 ? -14 : 2)} textAnchor={anchor}>{l}<tspan x={q[0]} dy="16" className="n">{fr(values[i])}</tspan></text>
            </g>
          )
        })}
      </svg>
      <ul className="radar-read">
        <li><i className="k-up" />Point fort<strong>{axes[values.indexOf(high)]}</strong></li>
        <li><i className="k-low" />À renforcer<strong>{axes[values.indexOf(low)]}</strong></li>
        <li><i className="k-vs" />{compareLabel}</li>
      </ul>
    </>
  ))
}

// ---------- Avance et retard : une barre (travail fait), un trait (où en est le calendrier), l'écart en pixels entre les deux ----------
const span = (days: number) => (days < 14 ? `${days} jour${days > 1 ? 's' : ''}` : `${Math.round(days / 7)} semaines`)
export function Pace({ rows }: { rows: { id: string; label: string; done: number; time: number; days: number /* écart, en jours */ }[] }) {
  const { wrap, on } = usePlot()
  return wrap('bell-rows', (
    <>
      <ul>
        {rows.map((r, i) => {
          const gap = r.done - r.time, late = gap < 0, word = late ? 'En retard' : gap > 0 ? 'En avance' : 'Dans les temps'
          return (
            <li key={r.id} style={{ ['--i' as string]: i }}>
              <a href={`#/chantiers/${r.id}`} {...on(`${r.label} : ${r.done} % du travail fait alors que ${r.time} % du temps prévu est passé`)}>
                <span className="bell-name"><b>{r.label}</b><small>{r.done} % fait, {r.time} % du temps passé</small></span>
                <span className="bell-track">
                  <span className="bell-fill" style={{ width: `${Math.min(r.done, r.time)}%` }} />
                  <span className={`bell-link${late ? ' late' : ''}`} style={{ left: `${Math.min(r.done, r.time)}%`, width: `${Math.abs(gap)}%` }}><b style={mask(9)} /></span>
                  <i className="bell-time" style={{ left: `${r.time}%` }} />
                </span>
                <span className={late ? 'bell-say hot' : 'bell-say'}><strong>{word}</strong>{gap !== 0 && <small>environ {span(r.days)}</small>}</span>
              </a>
            </li>
          )
        })}
      </ul>
      <p className="bell-axis" aria-hidden="true"><span>0 %</span><span>50 %</span><span>100 %</span></p>
    </>
  ))
}

// ---------- Nuage d'ouvriers : un visage par point ----------
export interface Face { id: string; name: string; x: number; y: number; text: string }
interface Scale { min: number; max: number; step: number; unit?: string }
export function Faces({ points, x, y, xName, yName, height = 260, zone, avg, picked, onPick }: {
  points: Face[]; x: Scale; y?: Scale; xName: string; yName?: string; height?: number; zone?: { x: number; y: number }; avg?: number; picked?: string; onPick: (id: string) => void
}) {
  const id = useId(), { w, wrap, on } = usePlot()
  const L = y ? 38 : 22, R = w - 22, T = 22, B = height - 42, size = !y ? 38 : w < 500 ? 24 : 30
  const px = (v: number) => L + ((v - x.min) / (x.max - x.min)) * (R - L)
  const up = (v: number) => (y ? B - ((v - y.min) / (y.max - y.min)) * (B - T) : B)
  const ticks = (a: Scale) => Array.from({ length: Math.round((a.max - a.min) / a.step) + 1 }, (_, i) => a.min + i * a.step)
  // sans axe vertical : les visages s'écartent du milieu, dessus puis dessous, pour ne pas se couvrir
  const ends: number[] = []
  const top = (p: Face) => {
    if (y) return up(p.y)
    let k = 0
    while (ends[k] !== undefined && px(p.x) - ends[k] < size + 2) k++
    ends[k] = px(p.x)
    return (T + B) / 2 + (k % 2 ? -1 : 1) * Math.ceil(k / 2) * (size + 4)
  }
  return wrap('faces', w > 0 && (
    <div style={{ height }}>
      <svg width={w} height={height} aria-hidden="true">
        <defs><Dither id={id} tone="var(--series)" level={3} /></defs>
        {zone && <rect x={L} y={T} width={px(zone.x) - L} height={up(zone.y) - T} fill={`url(#${id})`} className="zone" />}
        {y && ticks(y).map((v) => <g key={v}><line className="grid" x1={L} x2={R} y1={up(v)} y2={up(v)} /><text x={L - 9} y={up(v) + 4} textAnchor="end">{fr(v)}</text></g>)}
        <line className="base" x1={L} x2={R} y1={B} y2={B} />
        {avg !== undefined && <g className="avg"><line x1={px(avg)} x2={px(avg)} y1={T + 6} y2={B} /><text x={px(avg)} y={T - 4} textAnchor="middle" className="strong">Moyenne {fr(avg)}</text></g>}
        {ticks(x).map((v) => <text key={v} x={px(v)} y={B + 18} textAnchor="middle">{fr(v)}{x.unit}</text>)}
        <text x={R} y={height - 5} textAnchor="end" className="axis-name">{xName}</text>{yName && <text x={0} y={11} className="axis-name">{yName}</text>}
      </svg>
      {[...points].sort((a, b) => a.x - b.x).map((p, i) => (
        <button key={p.id} type="button" className="face" aria-label={p.text} aria-pressed={picked === undefined ? undefined : picked === p.id} onClick={() => onPick(p.id)} {...on(p.text)} style={{ left: px(p.x), top: top(p), ['--i' as string]: i }}><Avatar name={p.name} size={size} /></button>
      ))}
    </div>
  ))
}

// ---------- Calendrier de chaleur : ouvrier × jour ----------
export function Heat({ rows, days, limit }: {
  rows: { id: string; name: string; hours: number[] }[]; days: { key: string; top: string; n: string; off?: boolean; today?: boolean }[]; limit: number
}) {
  const { wrap, on } = usePlot()
  return wrap('heat', (
    <div className="heat-scroll" tabIndex={0} role="region" aria-label="Heures par ouvrier et par jour, faire défiler">
      <table>
        <thead><tr><th scope="col">Ouvrier</th>{days.map((d) => <th key={d.key} scope="col" className={d.today ? 'is-today' : d.off ? 'is-off' : undefined}><span>{d.top}</span>{d.n}</th>)}<th scope="col">Total</th></tr></thead>
        <tbody>
          {rows.map((r, i) => (
            <tr key={r.id}>
              <th scope="row"><a href={`#/equipe/ouvriers/${r.id}`}>{r.name}</a></th>
              {r.hours.map((h, j) => (
                <td key={j}>
                  {h > 0 ? (
                    <span className={`heat-cell${h > limit ? ' over' : ''}`} style={{ ['--i' as string]: i + j }} {...on(`${r.name}, ${days[j].top.toLowerCase()} ${days[j].n} : ${fr(h)} h${h > limit ? `, dont ${fr(h - limit)} h en plus` : ''}`)}>
                      <b style={mask(Math.max(3, Math.round((Math.min(h, limit) / limit) ** 2 * 16)))} /><span className="sr-only">{fr(h)} h</span>
                    </span>
                  ) : <span className="heat-none" />}
                </td>
              ))}
              <td className="heat-sum">{fr(r.hours.reduce((a, b) => a + b, 0))} h</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  ))
}

// ---------- Charge : nombre de tâches en même temps, jour après jour ----------
export function Load({ rows, weeks }: { rows: { id: string; name: string; days: number[]; text: string }[]; weeks: string[] }) {
  const { wrap, on } = usePlot()
  return wrap('load', (
    <>
      <p className="load-head" aria-hidden="true"><span />{weeks.map((w) => <span key={w}>{w}</span>)}</p>
      <ul>
        {rows.map((r, i) => {
          // jours d'affilée avec la même charge : une seule forme, pour que la trame ne se coupe pas à chaque jour
          const runs: { n: number; at: number; len: number }[] = []
          r.days.forEach((n, j) => { const last = runs[runs.length - 1]; if (last && last.n === n) last.len++; else runs.push({ n, at: j, len: 1 }) })
          return (
            <li key={r.id} style={{ ['--i' as string]: i }}>
              <a href={`#/equipe/ouvriers/${r.id}`} {...on(r.text)}>
                <span className="who"><Avatar name={r.name} size={26} /><span>{r.name}</span></span>
                <span className="load-days" style={{ ['--n' as string]: r.days.length }}>{runs.filter((x) => x.n).map((x) => <i key={x.at} className={x.n > 1 ? 'over' : undefined} style={{ gridColumn: `${x.at + 1} / span ${x.len}`, gridRow: 1, height: `${Math.min(2, x.n) * 50}%` }}><b style={mask(x.n > 1 ? 13 : 8)} /></i>)}</span>
              </a>
            </li>
          )
        })}
      </ul>
    </>
  ))
}

// ---------- Carte proportionnelle : la surface est la valeur ----------
interface Tile { id: string; label: string; value: number; note: string; hot?: boolean }
/** Découpe « squarified » (Bruls, Huizing, van Wijk) : des rangées, tant que la pire proportion s'améliore. */
export function squarify<T extends { value: number }>(items: T[], W: number, H: number) {
  const k = (W * H) / items.reduce((a, b) => a + b.value, 0), out: (T & { x: number; y: number; w: number; h: number })[] = []
  let rest = [...items].sort((a, b) => b.value - a.value), x = 0, y = 0, w = W, h = H
  const area = (row: T[]) => row.reduce((a, b) => a + b.value * k, 0)
  const worst = (row: T[], side: number) => { const s = area(row); return Math.max(...row.map((r) => { const q = (side * side * r.value * k) / (s * s); return Math.max(q, 1 / q) })) }
  while (rest.length) {
    const side = Math.min(w, h), wide = w >= h
    let n = 1
    while (n < rest.length && worst(rest.slice(0, n + 1), side) <= worst(rest.slice(0, n), side)) n++
    const row = rest.slice(0, n), thick = area(row) / side
    let o = 0
    for (const r of row) {
      const len = (r.value * k) / thick
      out.push(wide ? { ...r, x, y: y + o, w: thick, h: len } : { ...r, x: x + o, y, w: len, h: thick })
      o += len
    }
    if (wide) { x += thick; w -= thick } else { y += thick; h -= thick }
    rest = rest.slice(n)
  }
  return out
}
export function Treemap({ items, format, height = 250 }: { items: Tile[]; format: (v: number) => string; height?: number }) {
  const { w, wrap, on } = usePlot()
  const H = w < 500 ? 400 : height
  // plancher de surface : une valeur minuscule à côté d'une très grande donnerait une case de moins d'un pixel (et, avant ce plancher,
  // une hauteur négative que le navigateur ignorait : la case débordait du bloc). La valeur affichée reste la vraie.
  const floor = items.reduce((a, b) => a + b.value, 0) * 0.03
  return wrap('tree', w > 0 && (
    <ul style={{ height: H }}>
      {squarify(items.map((t) => ({ ...t, real: t.value, value: Math.max(t.value, floor) })), w, H).map(({ real, ...t }, i) => ({ ...t, value: real })).map((t, i) => (
        <li key={t.id} className={`tile${t.hot ? ' hot' : ''}${t.w < 150 || t.h < 104 ? ' small' : ''}${t.h < 84 && t.w < 110 ? ' tiny' : ''}`} style={{ left: t.x, top: t.y, width: Math.max(0, t.w - 4), height: Math.max(0, t.h - 4), ['--i' as string]: i }} tabIndex={0} {...on(`${t.label} : ${format(t.value)}, ${t.note}`)}>
          <b style={mask(6)} /><strong>{t.label}</strong><span>{format(t.value)}</span><small>{t.note}</small>
        </li>
      ))}
    </ul>
  ))
}

// ---------- Cuves : la quantité contre son seuil ----------
export function Tanks({ items }: { items: { id: string; label: string; place: string; qty: number; threshold: number; unit: string }[] }) {
  const { wrap, mark } = usePlot()
  return wrap('tanks', (
    <ul style={{ ['--n' as string]: items.length }}>
      {items.map((s, i) => {
        const r = s.qty / s.threshold
        return (
          <li key={s.id} style={{ ['--i' as string]: i }}>
            <span className={`tank${r < 1 ? ' low' : ''}`} {...mark(`${s.label}, ${s.place} : ${fr(s.qty)} ${s.unit} pour un seuil de ${fr(s.threshold)}`)}>
              <span className="liquid" style={{ height: `${Math.min(96, r * 50)}%` }}>{[3, 7, 11].map((l) => <b key={l} style={mask(l)} />)}<b className="rest" /></span>
              <i className="mark" />
            </span>
            <strong>{fr(s.qty)}<small> / {fr(s.threshold)}</small></strong>
            <span className="tank-name">{s.label}<small>{s.place}</small></span>
          </li>
        )
      })}
    </ul>
  ))
}

// ---------- Entonnoir : ce qui reste à chaque étape ----------
export function Funnel({ stages }: { stages: { label: string; value: number; note: string }[] }) {
  const id = useId(), { w, wrap, mark } = usePlot()
  const H = 132, n = stages.length, sw = w / n, h = (v: number) => Math.max(0.06, v / stages[0].value) * (H / 2 - 4)
  return wrap('funnel', w > 0 && (
    <>
      <svg width={w} height={H} role="group" aria-label="Étapes des commandes">
        <defs>{[16, 12, 8, 5].map((l, i) => <Dither key={l} id={`${id}${i}`} tone={i ? 'var(--series)' : 'var(--ink)'} level={l} />)}</defs>
        {stages.map((s, i) => {
          const x = i * sw, a = h(s.value), b = h((stages[i + 1] ?? s).value), m = H / 2, c = sw * 0.5, x1 = x + sw - 3
          return <path key={s.label} className="stage" style={{ ['--i' as string]: i, transformOrigin: `${x}px ${m}px` }} fill={`url(#${id}${i % 4})`} d={`M${x} ${m - a}C${x + c} ${m - a} ${x1 - c} ${m - b} ${x1} ${m - b}V${m + b}C${x1 - c} ${m + b} ${x + c} ${m + a} ${x} ${m + a}Z`} {...mark(`${s.label} : ${s.value}, ${s.note}`)} />
        })}
      </svg>
      <ol style={{ ['--n' as string]: n }}>{stages.map((s) => <li key={s.label}><strong>{s.value}</strong><span>{s.label}</span><small>{s.note}</small></li>)}</ol>
    </>
  ))
}

// ---------- Aires empilées : les alertes ouvertes, semaine après semaine ----------
export function Stack({ labels, series, height = 230 }: { labels: string[]; series: { label: string; tone: string; level: number; values: number[] }[]; height?: number }) {
  const id = useId(), { w, wrap, mark } = usePlot()
  const n = labels.length, L = 26, R = w - 12, T = 14, B = height - 28, step = (R - L) / (n - 1)
  const tops = series.map((_, k) => labels.map((_, i) => series.slice(0, k + 1).reduce((a, s) => a + s.values[i], 0)))
  const total = tops[tops.length - 1], max = Math.ceil(Math.max(...total) / 2) * 2
  const px = (i: number) => L + step * i, py = (v: number) => B - (v / max) * (B - T)
  return wrap('areas', w > 0 && (
    <svg width={w} height={height} role="group" aria-label="Alertes ouvertes par semaine">
      <defs>{series.map((s, k) => <Dither key={k} id={`${id}${k}`} tone={s.tone} level={s.level} />)}</defs>
      {Array.from({ length: max / 2 + 1 }, (_, i) => i * 2).map((v) => <g key={v}><line className="grid" x1={L} x2={R} y1={py(v)} y2={py(v)} /><text x={L - 9} y={py(v) + 4} textAnchor="end">{v}</text></g>)}
      <g className="wipe">
        {series.map((s, k) => {
          const top = labels.map((_, i) => [px(i), py(tops[k][i])]), under = labels.map((_, i) => [px(i), py(k ? tops[k - 1][i] : 0)]).reverse()
          return <g key={s.label}><path d={`${curve(top)}${curve(under).replace('M', 'L')}Z`} fill={`url(#${id}${k})`} /><path d={curve(top)} className="edge" style={{ stroke: s.tone }} /></g>
        })}
      </g>
      {labels.map((l, i) => (
        <g key={l} className="col" {...mark(`Semaine du ${l} : ${series.map((s) => `${s.values[i]} ${s.label.toLowerCase()}${s.values[i] > 1 ? 's' : ''}`).join(', ')}`)}>
          <rect x={Math.max(L, px(i) - step / 2)} y={T} width={i && i < n - 1 ? step : step / 2} height={B - T} fill="transparent" /><line x1={px(i)} x2={px(i)} y1={py(total[i])} y2={B} />
          {(w > 560 || i % 2 === 1) && <text x={px(i)} y={height - 8} textAnchor={i === n - 1 ? 'end' : i ? 'middle' : 'start'}>{l}</text>}
        </g>
      ))}
    </svg>
  ))
}

// ---------- Dépense cumulée, budget et projection ----------
export function CostLine({ labels, spent, budget, projection, format, height = 250 }: { labels: string[]; spent: number[]; budget: number; projection: number; format: (v: number) => string; height?: number }) {
  const id = useId(), { w, wrap, mark } = usePlot()
  const n = labels.length, now = spent.length - 1, L = 12, R = w - 12, T = 34, B = height - 28, max = Math.max(budget, projection) * 1.04, step = (R - L) / (n - 1)
  const px = (i: number) => L + step * i, py = (v: number) => B - (v / max) * (B - T)
  const line = curve(spent.map((v, i) => [px(i), py(v)])), over = projection > budget, top = py(spent[now]), band = (B - top) / 4
  return wrap('costline', w > 0 && (
    <svg width={w} height={height} role="group" aria-label={`Dépense cumulée : ${format(spent[now])} à ce jour, projection ${format(projection)} pour un budget de ${format(budget)}`}>
      <defs>
        {[10, 6, 3, 1].map((l, i) => <Dither key={l} id={`${id}${i}`} tone="var(--series)" level={l} />)}
        <clipPath id={`${id}c`}><path d={`${line}V${B}H${L}Z`} /></clipPath>
      </defs>
      <line className="base" x1={L} x2={R} y1={B} y2={B} />
      <g className="wipe">
        <g clipPath={`url(#${id}c)`}>{[0, 1, 2, 3].map((i) => <rect key={i} x={L} y={top + i * band} width={px(now) - L} height={band + 1} fill={`url(#${id}${i})`} />)}</g>
        <path d={line} className="edge" style={{ stroke: 'var(--series)' }} />
      </g>
      <line className="plan" x1={L} x2={R} y1={py(budget)} y2={py(budget)} />
      <line className={`proj${over ? ' hot' : ''}`} x1={px(now)} y1={top} x2={R} y2={py(projection)} />
      <rect className={`proj-end${over ? ' hot' : ''}`} x={R - 8} y={py(projection) - 4} width="8" height="8" />
      {/* budget à gauche, projection à droite et jamais sous la ligne du budget : aucune étiquette ne croise un trait */}
      <text x={L} y={py(budget) - 8} className="strong">Budget {format(budget)}</text>
      <text x={R - 14} y={py(Math.max(projection, budget)) - 8} textAnchor="end" className="strong">Projection {format(projection)}</text>
      {labels.map((l, i) => (
        <g key={`${l}${i}`} className="col" {...(i <= now ? mark(`${l} : ${format(spent[i])} dépensés`) : {})}>
          <rect x={Math.max(L, px(i) - step / 2)} y={T} width={i && i < n - 1 ? step : step / 2} height={B - T} fill="transparent" />
          {i <= now && <rect className="pt" x={px(i) - 4} y={py(spent[i]) - 4} width="8" height="8" />}
          {(i === 0 || i === now || i === n - 1) && <text x={px(i)} y={height - 8} textAnchor={i === 0 ? 'start' : i === n - 1 ? 'end' : 'middle'}>{i === now ? 'aujourd’hui' : l}</text>}
        </g>
      ))}
    </svg>
  ))
}

// ---------- Un anneau par phase ----------
export function Phases({ items }: { items: { label: string; value: number | null }[] }) {
  const id = useId(), { wrap } = usePlot(), [hot, setHot] = useState(-1)
  const S = 184, c = S / 2, t = 15
  return wrap('phases', (
    <>
      <svg width={S} height={S} role="img" aria-label={items.map((p) => `${p.label} : ${p.value === null ? 'aucune tâche' : `${p.value} %`}`).join(', ')}>
        <defs>{items.map((_, i) => <Dither key={i} id={`${id}${i}`} tone={fills[i % 3][0]} level={fills[i % 3][1]} />)}<Dither id={`${id}t`} tone="var(--series)" level={1} /></defs>
        {items.map((p, i) => {
          const r = c - i * (t + 5)
          return (
            <g key={p.label} className={hot >= 0 && hot !== i ? 'dim' : undefined}>
              <path d={arc(c, r - t, r, 0, 1)} fill={`url(#${id}t)`} />
              <mask id={`${id}m${i}`}><circle className="sweep" cx={c} cy={c} r={r - t / 2} pathLength={1} strokeWidth={t + 2} style={{ ['--to' as string]: (p.value ?? 0) / 100 }} transform={`rotate(-90 ${c} ${c})`} /></mask>
              {!!p.value && <path d={arc(c, r - t, r, 0, 1)} fill={`url(#${id}${i})`} mask={`url(#${id}m${i})`} />}
            </g>
          )
        })}
      </svg>
      <ul className="donut-keys">{items.map((p, i) => <li key={p.label} onPointerEnter={() => setHot(i)} onPointerLeave={() => setHot(-1)}><Swatch n={i % 3} /><span>{p.label}</span><strong>{p.value === null ? 'Aucune tâche' : `${p.value} %`}</strong></li>)}</ul>
    </>
  ))
}

// ---------- Un carré par compte ----------
export function Waffle({ groups, kinds }: { groups: { label: string; items: { name: string; kind: number }[] }[]; kinds: string[] }) {
  const { wrap, mark } = usePlot(), [hot, setHot] = useState(-1)
  let k = 0
  return wrap('waffle', (
    <>
      <ul className="waffle-rows">
        {groups.map((g) => (
          <li key={g.label}>
            <span>{g.label}</span>
            <span className="waffle-cells">{g.items.map((u) => <i key={u.name} className={hot >= 0 && hot !== u.kind ? 'dim' : undefined} style={{ ['--t' as string]: fills[u.kind][0], ['--i' as string]: k++ }} {...mark(`${u.name} : ${kinds[u.kind]}`)}><b style={mask(fills[u.kind][1])} /></i>)}</span>
            <strong>{g.items.length}</strong>
          </li>
        ))}
      </ul>
      <ul className="donut-keys">{kinds.map((l, i) => <li key={l} onPointerEnter={() => setHot(i)} onPointerLeave={() => setHot(-1)}><Swatch n={i} /><span>{l}</span><strong>{groups.reduce((a, g) => a + g.items.filter((u) => u.kind === i).length, 0)}</strong></li>)}</ul>
    </>
  ))
}
