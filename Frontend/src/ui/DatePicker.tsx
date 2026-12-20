// Champ date et son calendrier, d'après le composant 21st.dev « Apple Calendar Picker » fourni par Malek : en-tête mois + année qui ouvre
// le choix du mois, flèches de mois, grille des jours, jour choisi plein. Adapté à BuildWise : français, semaine qui commence le lundi,
// couleurs et rayons de la maquette (au lieu du rouge fixe), bornes min / max, clavier. Retirés : la bascule clair / sombre (c'est une
// préférence de l'utilisateur) et la ligne de l'heure (les formulaires ne demandent que des jours).
// Période (demande de Malek, d'après le sélecteur de période Ark UI de 21st.dev) : un champ « fin » reçoit le début (`from`), un champ
// « début » reçoit la fin (`to`) ; l'autre bout est plein, et la bande entre les deux suit le jour survolé avant même le clic.
// `note` : ce que le reste du formulaire dit d'un jour (ouvrier déjà pris, hors du chantier), montré sous la grille au survol.
// Le calendrier est un popover natif (couche du dessus, fermeture au clic dehors et à Échap), accroché au champ quand le navigateur sait
// le faire (position-area), centré sinon.
import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { TODAY } from '../mock/data'
import { DAY_MAX, DAY_MIN } from './validate'
import { Icon } from '../screens/Icons'
import './date-picker.css'

const MONTHS = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre']
const SHORT = ['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.']
const WEEKDAYS = [['lun.', 'lundi'], ['mar.', 'mardi'], ['mer.', 'mercredi'], ['jeu.', 'jeudi'], ['ven.', 'vendredi'], ['sam.', 'samedi'], ['dim.', 'dimanche']]
const pad = (n: number) => String(n).padStart(2, '0')
const iso = (y: number, m: number, d: number) => `${y}-${pad(m + 1)}-${pad(d)}`
const frDay = (v: string) => v.split('-').reverse().join('/')
const daysIn = (y: number, m: number) => new Date(y, m + 1, 0).getDate()
/** Jour décalé de n jours, au format AAAA-MM-JJ (calcul en UTC : pas de saut d'heure d'été). */
const shift = (day: string, n: number) => new Date(Date.parse(`${day}T00:00:00Z`) + n * 864e5).toISOString().slice(0, 10)
const Chevron = ({ d }: { d: string }) => <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={d} /></svg>

export function DatePicker({ id, name, label, value, defaultValue, onChange, min = DAY_MIN, max = DAY_MAX, invalid, describedBy, required, from, to, note, hint }: {
  id?: string; name?: string; label: string
  /** `value` + `onChange` : champ piloté. `defaultValue` seul : le champ garde sa valeur et la remet au formulaire par son champ caché. */
  value?: string; defaultValue?: string; onChange?: (day: string) => void
  min?: string; max?: string; invalid?: boolean; describedBy?: string; required?: boolean
  /** Ce champ est la fin d'une période qui commence à `from` ('' : début pas encore choisi). */
  from?: string
  /** Ce champ est le début d'une période qui finit à `to`. */
  to?: string
  /** Remarque sur un jour, choisissable ou non (déjà pris, hors bornes…). */
  note?: (day: string) => string | undefined
  /** Ligne de contexte sous la grille quand aucun jour n'est survolé. */
  hint?: string
}) {
  const pid = useId(), pop = useRef<HTMLDivElement>(null), btn = useRef<HTMLButtonElement>(null)
  const [own, setOwn] = useState(defaultValue ?? '')
  const day = value ?? own
  // mois montré à l'ouverture : celui de la date, ramenée dans les bornes (une date devenue impossible n'ouvre pas sur un mois vide)
  const near = /^\d{4}-\d{2}-\d{2}$/.test(day) ? day : TODAY
  const start = near < min ? min : near > max ? max : near
  const [view, setView] = useState({ y: Number(start.slice(0, 4)), m: Number(start.slice(5, 7)) - 1 })
  const [months, setMonths] = useState(false) // le choix du mois recouvre la grille
  const [focus, setFocus] = useState('') // jour à qui rendre le focus après un déplacement au clavier
  const [hover, setHover] = useState('') // jour survolé ou atteint au clavier : il prolonge la période avant le clic
  useEffect(() => { if (focus) pop.current?.querySelector<HTMLElement>(`[data-day="${focus}"]`)?.focus() }, [focus, view])

  const { y, m } = view
  const first = (new Date(y, m, 1).getDay() + 6) % 7 // lundi = 0
  const days = Array.from({ length: daysIn(y, m) }, (_, i) => iso(y, m, i + 1))
  const ok = (d: string) => d >= min && d <= max
  const tab = [focus, day, TODAY].find((d) => d && days.includes(d) && ok(d)) ?? days.find(ok) // le seul jour dans l'ordre de tabulation
  const go = (d: string) => setView({ y: Number(d.slice(0, 4)), m: Number(d.slice(5, 7)) - 1 })
  const step = (n: number) => { const at = new Date(y, m + n, 1); setView({ y: at.getFullYear(), m: at.getMonth() }) }
  const monthOk = (yy: number, mm: number) => iso(yy, mm, daysIn(yy, mm)) >= min && iso(yy, mm, 1) <= max
  // période montrée : du début à la fin, le bout de ce champ suivant le survol
  const mine = hover && ok(hover) ? hover : day
  const a = to !== undefined ? mine : from ?? '', b = to !== undefined ? to : from !== undefined ? mine : ''
  const span = a && b && a <= b ? { a, b, n: Math.round((Date.parse(`${b}T00:00:00Z`) - Date.parse(`${a}T00:00:00Z`)) / 864e5) + 1 } : null
  const trying = Boolean(span) && mine !== day // une autre fin est essayée au survol : le jour déjà choisi s'efface le temps de l'essai
  const kind = (d: string) => [d === day && !trying && 'on', !ok(d) && 'off', span && d > span.a && d < span.b && 'in', span && span.n > 1 && d === span.a && 'rs', span && span.n > 1 && d === span.b && 're',
    span && (d === span.a || d === span.b) && 'end', ok(d) && note?.(d) && 'busy'].filter(Boolean).join(' ') || undefined
  const said = (hover && note?.(hover)) || (span ? `Du ${frDay(span.a)} au ${frDay(span.b)} : ${span.n} jour${span.n > 1 ? 's' : ''}` : '')

  function pick(d: string) {
    if (value === undefined) setOwn(d)
    onChange?.(d)
    pop.current?.hidePopover()
    btn.current?.focus()
  }
  function keys(e: KeyboardEvent<HTMLDivElement>) {
    const from = (e.target as HTMLElement).dataset.day
    const n = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 }[e.key]
    if (!from || !n) return
    e.preventDefault()
    const to = shift(from, n)
    if (ok(to)) { go(to); setFocus(to) }
  }

  return (
    <span className="date-field">
      {name && <input type="hidden" name={name} value={day} />}
      <button ref={btn} type="button" id={id} className="date-btn" popoverTarget={pid} aria-invalid={invalid || undefined} aria-describedby={describedBy} aria-required={required || undefined} aria-label={`${label} : ${day ? frDay(day) : 'aucune date'}. Ouvrir le calendrier`}>
        <span className={day ? undefined : 'date-none'}>{day ? frDay(day) : 'jj/mm/aaaa'}</span>
        <Icon name="calendar" size={17} />
      </button>
      <div
        ref={pop} id={pid} popover="auto" role="dialog" aria-label={`Calendrier : ${label}`} className="cal"
        onToggle={(e) => { if ((e.nativeEvent as ToggleEvent).newState === 'open') { go(start); setMonths(false); setFocus(start) } else { setFocus(''); setHover('') } }}
      >
        <div className="cal-head">
          <button type="button" className="cal-title" aria-expanded={months} onClick={() => setMonths((s) => !s)}>
            <span>{MONTHS[m][0].toUpperCase() + MONTHS[m].slice(1)} {y}</span><Chevron d="m6 9 6 6 6-6" />
          </button>
          <span className="cal-nav">
            <button type="button" aria-label="Mois précédent" disabled={months || !monthOk(m ? y : y - 1, (m + 11) % 12)} onClick={() => step(-1)}><Chevron d="m15 18-6-6 6-6" /></button>
            <button type="button" aria-label="Mois suivant" disabled={months || !monthOk(m === 11 ? y + 1 : y, (m + 1) % 12)} onClick={() => step(1)}><Chevron d="m9 18 6-6-6-6" /></button>
          </span>
        </div>
        <div className="cal-week" aria-hidden="true">{WEEKDAYS.map(([short]) => <span key={short}>{short}</span>)}</div>
        <div className="cal-body">
          <div className="cal-days" onKeyDown={keys} onMouseLeave={() => setHover('')}>
            {Array.from({ length: first }, (_, i) => <span key={`vide-${i}`} />)}
            {days.map((d, i) => (
              <button
                key={d} type="button" data-day={d} aria-disabled={!ok(d) || undefined} tabIndex={d === tab ? 0 : -1} className={kind(d)}
                aria-pressed={d === day} aria-current={d === TODAY ? 'date' : undefined} aria-label={`${WEEKDAYS[(first + i) % 7][1]} ${i + 1} ${MONTHS[m]} ${y}${note?.(d) ? `. ${note(d)}` : ''}`}
                onMouseEnter={() => setHover(d)} onFocus={(e) => { if (e.currentTarget.matches(':focus-visible')) setHover(d) }} onClick={() => { if (ok(d)) pick(d) }}
              ><span>{i + 1}</span></button>
            ))}
          </div>
          {months && (
            <div className="cal-months">
              <div className="cal-year">
                <button type="button" aria-label="Année précédente" disabled={`${y - 1}-12-31` < min} onClick={() => setView({ y: y - 1, m })}><Chevron d="m15 18-6-6 6-6" /></button>
                <strong aria-live="polite">{y}</strong>
                <button type="button" aria-label="Année suivante" disabled={`${y + 1}-01-01` > max} onClick={() => setView({ y: y + 1, m })}><Chevron d="m9 18 6-6-6-6" /></button>
              </div>
              <div className="cal-month-grid">
                {MONTHS.map((name, i) => (
                  <button key={name} type="button" className={i === m ? 'on' : undefined} aria-pressed={i === m} aria-label={`${name} ${y}`} disabled={!monthOk(y, i)} onClick={() => { setView({ y, m: i }); setMonths(false) }}>{SHORT[i]}</button>
                ))}
              </div>
            </div>
          )}
        </div>
        <p className="cal-note"><span aria-live="polite">{said}</span>{hint && <small>{hint}</small>}</p>
        <div className="cal-foot">
          <button type="button" disabled={!ok(TODAY)} onClick={() => pick(TODAY)}>Aujourd’hui</button>
          <span>{day ? frDay(day) : 'Aucune date'}</span>
        </div>
      </div>
    </span>
  )
}
