// Planning (v4, demande de l'équipe) : les tâches de chaque chantier sur un calendrier (semaine, deux semaines, mois), puis les
// affectations du jour et les prochaines échéances. Structure d'après « Gantt Chart » de 21st.dev (klyv-ui) : une ligne par tâche,
// groupée par chantier, colonne du jour. Réécrit en HTML pour que chaque barre soit un vrai lien.
// v5 : page blanche sans grille ni bandes, le nom de la tâche dans la barre, trois couleurs (à l'heure, en retard, à venir) et « bloquée ».
import { useState, useLayoutEffect, useRef } from 'react'
import { useMock } from '../mock/store'
import { can, canEdit } from '../mock/flow'
import { addDays, addMonths, clip, diffDays, monday, monthStart, weekday } from '../mock/dates'
import { count, assignments, phaseName, projectById, projects, shortDate, taskById, tasks, taskStatusLabel, TODAY, workerById, type Task } from '../mock/data'
import { Avatar, Block, Btn, Data, Page, Pill, Select } from '../ui/kit'
import { late } from './common'

type Scale = 'week' | 'two' | 'month'
const scales: [Scale, string][] = [['week', 'Semaine'], ['two', '2 semaines'], ['month', 'Mois']]
const minDay: Record<Scale, number> = { week: 92, two: 52, month: 25 } // largeur mini d'un jour, en px ; au-delà, le calendrier s'étire
const dow = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim']
const monthName = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre']

type State = 'late' | 'blocked' | 'now' | 'next' | 'done'
const stateLabel: Record<State, string> = { now: 'À l’heure', late: 'En retard', blocked: 'Bloquée', next: 'À venir', done: 'Terminée' }
const stateOf = (t: Task): State => (late(t) ? 'late' : t.status === 'BLOCKED' ? 'blocked' : t.status === 'DONE' ? 'done' : t.status === 'TODO' ? 'next' : 'now')

export function PlanningPage() {
  const { user } = useMock()
  const [scale, setScale] = useState<Scale>('two')
  const [anchor, setAnchor] = useState(TODAY)
  const [site, setSite] = useState('')
  const from = scale === 'month' ? monthStart(anchor) : monday(anchor)
  const days = scale === 'week' ? 7 : scale === 'two' ? 14 : diffDays(from, addMonths(from, 1))
  const shift = (n: number) => setAnchor(scale === 'month' ? addMonths(anchor, n) : addDays(from, n * days))
  const end = addDays(from, days - 1)
  const [y, m, d] = end.split('-').map(Number), m0 = Number(from.slice(5, 7)), d0 = Number(from.slice(8))
  const range = scale === 'month' ? `${monthName[m - 1][0].toUpperCase()}${monthName[m - 1].slice(1)} ${y}` : `${d0}${m0 === m ? '' : ` ${monthName[m0 - 1]}`} – ${d} ${monthName[m - 1]} ${y}`

  const open = projects.filter((p) => p.status !== 'DONE' && (!site || p.id === site))
  const filters = (
    <>
      <Select label="Chantier" icon="sites" value={site} onChange={setSite} options={[['', 'Tous les chantiers'], ...projects.filter((p) => p.status !== 'DONE').map((p): [string, string] => [p.id, p.name])]} />
      <div className="seg" role="radiogroup" aria-label="Échelle">
        {scales.map(([s, l]) => <label key={s}><input type="radio" name="pl-scale" checked={scale === s} onChange={() => setScale(s)} /><span>{l}</span></label>)}
      </div>
    </>
  )
  const scope = tasks.filter((t) => !site || t.projectId === site) // le filtre de chantier vaut pour toute la page
  const lateCount = scope.filter(late).length
  return (
    <Page title="Planning" filters={filters} actions={user && canEdit(user.role, 'assignments') ? <Btn kind="primary" icon="assign" to="/equipe/affectations">Affecter un ouvrier</Btn> : undefined}>
      <div className="head-row">
        <h2 aria-live="polite">{range}</h2>
        <p className="head-meta"><span>{lateCount} tâche{lateCount > 1 ? 's' : ''} en retard</span><span>{count(scope.filter((t) => t.status === 'BLOCKED').length, 'tâche bloquée')}</span></p>
        <div className="pl-nav">
          <Btn small icon="arrowLeft" onClick={() => shift(-1)}><span className="sr-only">Période précédente</span></Btn>
          <Btn small onClick={() => setAnchor(TODAY)}>Aujourd’hui</Btn>
          <Btn small icon="arrowRight" onClick={() => shift(1)}><span className="sr-only">Période suivante</span></Btn>
        </div>
      </div>
      <Block title="Tâches par chantier" tools={<Legend />} className="pl-block" flush>
        <Data rows={8} empty="Aucune tâche planifiée."><Calendar key={`${from}${days}`} from={from} days={days} scale={scale} open={open} /></Data>
      </Block>
      <div className="grid-2 even">
        <Today site={site} />
        <NextDates site={site} />
      </div>
    </Page>
  )
}

function Legend() {
  return <ul className="pl-legend">{(['now', 'late', 'blocked', 'next'] as State[]).map((s) => <li key={s}><i className={`pl-${s}`} aria-hidden="true" />{stateLabel[s]}</li>)}</ul>
}

function Calendar({ from, days, scale, open }: { from: string; days: number; scale: Scale; open: typeof projects }) {
  const cells = Array.from({ length: days }, (_, i) => addDays(from, i))
  const today = diffDays(from, TODAY)
  return (
    <div className="pl-scroll" tabIndex={0} role="region" aria-label="Calendrier des tâches, faire défiler">
      <div className="pl" style={{ ['--days' as string]: days, minWidth: `calc(var(--pl-names) + ${days * minDay[scale]}px)` }} data-scale={scale}>
        <div className="pl-head">
          <span className="pl-corner">Chantier et tâche</span>
          <ol>{cells.map((c, i) => <li key={c} className={i === today ? 'is-today' : weekday(c) > 4 ? 'is-off' : undefined}><span>{scale === 'month' ? dow[weekday(c)][0] : dow[weekday(c)]}</span><strong>{Number(c.slice(8))}</strong></li>)}</ol>
        </div>
        {/* un seul repère dans les lignes : aujourd'hui */}
        {today >= 0 && today < days && <div className="pl-line" aria-hidden="true"><i style={{ left: `${((today + 0.5) / days) * 100}%` }} /></div>}
        {open.map((p) => {
          // une tâche finie hors de la période affichée n'apprend plus rien ; une tâche à venir garde sa ligne et sa date
          const list = tasks.filter((t) => t.projectId === p.id && (t.status !== 'DONE' || clip(t.start, t.due, from, days))).sort((a, b) => a.start.localeCompare(b.start))
          const lates = list.filter(late).length, stuck = list.filter((t) => t.status === 'BLOCKED').length
          const note = p.status === 'PLANNED' ? `démarre le ${shortDate(p.start)} ${p.start.slice(0, 4)}` : lates ? `${lates} tâche${lates > 1 ? 's' : ''} en retard` : stuck ? `${stuck} tâche${stuck > 1 ? 's' : ''} bloquée${stuck > 1 ? 's' : ''}` : ''
          return (
            <section key={p.id} className="pl-site" aria-label={p.name}>
              <p className={`pl-lane pl-${p.status === 'PLANNED' ? 'next' : lates ? 'late' : stuck ? 'blocked' : 'now'}`}><a href={`#/chantiers/${p.id}`}>{p.name}</a>{note && <span>· {note}</span>}</p>
              {list.map((t, i) => <Row key={t.id} t={t} from={from} days={days} i={i} />)}
            </section>
          )
        })}
      </div>
    </div>
  )
}

function Row({ t, from, days, i }: { t: Task; from: string; days: number; i: number }) {
  const { user } = useMock()
  const s = stateOf(t)
  // une tâche en retard s'étire jusqu'à aujourd'hui
  const bar = clip(t.start, s === 'late' ? TODAY : t.due, from, days)
  // texte trop long pour sa barre (tâche courte, échelle du mois) : écrit à côté de la barre au lieu d'être coupé en « M… »
  const label = useRef<HTMLElement>(null), [beside, setBeside] = useState(false)
  useLayoutEffect(() => {
    // largeur finale de la barre (part de la piste), pas sa largeur du moment : elle s'allonge en animation à l'arrivée
    const fit = () => { const el = label.current, track = el?.closest<HTMLElement>('.pl-track'); if (el && track && bar) setBeside(el.scrollWidth + 24 > (track.clientWidth * bar.span) / days) }
    fit()
    window.addEventListener('resize', fit)
    return () => window.removeEventListener('resize', fit)
  }, [from, days, t.name, t.start, t.due, t.status, bar?.span])
  const crew = t.workers.length ? `${t.workers.length} ouvrier${t.workers.length > 1 ? 's' : ''}` : 'aucun ouvrier'
  // deux morceaux : le second passe à la ligne, donc disparaît, quand la barre est trop courte (v4.css)
  const [head, more] = { late: [`+${diffDays(t.due, TODAY)} j`, 'de retard'], blocked: ['Bloquée', `· ${t.progress} %`], done: ['Terminée', ''], now: [t.name, `· ${crew}`], next: [t.name, `· ${crew}`] }[s]
  const full = `${t.name} : ${stateLabel[s].toLowerCase()}, du ${shortDate(t.start)} au ${shortDate(t.due)}, ${t.progress} %, ${crew}`
  const href = user && can(user.role, 'task') ? `#/taches/${t.id}` : `#/chantiers/${t.projectId}`
  return (
    <div className="pl-row">
      <a className="pl-name" href={href} title={`${t.name}, ${phaseName(t.phaseId)}`}>{t.name}</a>
      <div className="pl-track">
        {bar ? (
          <a
            href={href} className={`pl-bar pl-${s}`} title={full} aria-label={full}
            data-before={bar.before || undefined} data-after={bar.after || undefined}
            style={{ left: `${(bar.at / days) * 100}%`, width: `${(bar.span / days) * 100}%`, ['--i' as string]: i }}
          >
            <span data-out={beside || undefined}><strong ref={label}>{head}</strong>{more && <em>{more}</em>}</span>
          </a>
        ) : null}
        {bar && beside && ((bar.at + bar.span) / days < 0.74
          ? <span className="pl-tag" aria-hidden="true" style={{ left: `${((bar.at + bar.span) / days) * 100}%` }}>{head}</span>
          : <span className="pl-tag pl-tag-before" aria-hidden="true" style={{ right: `${100 - (bar.at / days) * 100}%` }}>{head}</span>)}
        {bar ? null : <span className={`pl-out${t.due < from ? '' : ' is-next'}`}>{t.due < from ? `← ${shortDate(t.due)}` : `${shortDate(t.start)} →`}</span>}
      </div>
    </div>
  )
}

function Today({ site }: { site: string }) {
  const { user, go } = useMock()
  const rows = assignments.filter((a) => a.from <= TODAY && (a.to >= TODAY || (late(taskById(a.taskId)) && taskById(a.taskId).status === 'IN_PROGRESS')) && (!site || taskById(a.taskId).projectId === site))
  const shown = rows.slice(0, 5)
  const canWorker = user && can(user.role, 'assignments')
  return (
    <Block title="Affectations du jour" link={canWorker ? { to: '/equipe/affectations' } : undefined} flush>
      <Data rows={5} empty="Aucun ouvrier affecté aujourd’hui.">
        <ul className="rows-list">
          {shown.map((a) => {
            const t = taskById(a.taskId), w = workerById(a.workerId)
            return (
              <li key={a.id}>
                <Avatar name={w.fullName} size={36} />
                <span><button type="button" className="row-link" onClick={() => go(`/equipe/ouvriers/${w.id}`)}>{w.fullName}</button><small>{t.name} · {projectById(t.projectId).short}{t.status !== 'IN_PROGRESS' && ` · ${taskStatusLabel[t.status]}`}</small></span>
                <span className="muted small">{shortDate(a.from)} → {shortDate(a.to)}{a.to < TODAY && <><br />tâche en retard, toujours en cours</>}</span>
              </li>
            )
          })}
        </ul>
        {rows.length > shown.length && <p className="rows-more muted small">et {rows.length - shown.length} autres affectations</p>}
      </Data>
    </Block>
  )
}

function NextDates({ site }: { site: string }) {
  const next = tasks.filter((t) => t.status !== 'DONE' && t.due >= TODAY && (!site || t.projectId === site)).sort((a, b) => a.due.localeCompare(b.due)).slice(0, 5)
  return (
    <Block title="Prochaines échéances" flush>
      <Data rows={5} empty="Aucune échéance à venir.">
        <ul className="rows-list">
          {next.map((t) => (
            <li key={t.id}>
              <time className={`date-tile${t.status === 'BLOCKED' ? ' is-hot' : ''}`} dateTime={t.due}><strong>{Number(t.due.slice(8))}</strong>{shortDate(t.due).split(' ')[1]}</time>
              <span><strong>{t.name}</strong><small>{projectById(t.projectId).name}</small></span>
              <Pill tone={t.status === 'BLOCKED' ? 'danger' : 'accent'}>{t.status === 'BLOCKED' ? 'Menacée' : 'Prévue'}</Pill>
            </li>
          ))}
        </ul>
      </Data>
    </Block>
  )
}
