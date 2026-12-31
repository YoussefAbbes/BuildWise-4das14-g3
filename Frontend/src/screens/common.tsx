// Tableaux et cartes réutilisés d'un écran à l'autre (mêmes noms de composants que le parcours).
import type { ReactNode } from 'react'
import { canEdit, canRead, reach, type Res } from '../mock/flow'
import { useMock } from '../mock/store'
import {
  qty,
  alertKindLabel, alerts, alertWeeks, budgetLines, categoryLabel, companies, elapsed, materials, phases, tasks, workers, frDate, roleLabel, spending, type Role,  materialById, orderStatusLabel, phaseName, projectById, projectStatusLabel, projects,
  shortages, siteContacts, skillLabel, stock, taskStatusLabel, TODAY, LIVE, users, workerById,
  closed, missing, type Alert, type AlertKind, type Order, type Project, type ProjectStatus, type Task, type TaskStatus,
} from '../mock/data'
import { AvatarStack, Btn, DataTable, Pill, Progress, type Col } from '../ui/kit'
import { Block, Data } from '../ui/kit'
import { Pace, Stack } from '../ui/dither'
import { addMonths } from '../mock/dates'
import { Icon } from './Icons'

const projectTone: Record<ProjectStatus, 'accent' | 'ok' | 'warn' | 'muted'> = { PLANNED: 'muted', IN_PROGRESS: 'accent', DONE: 'ok', CANCELLED: 'warn' }
const taskTone: Record<TaskStatus, 'accent' | 'ok' | 'danger' | 'muted'> = { TODO: 'muted', IN_PROGRESS: 'accent', BLOCKED: 'danger', DONE: 'ok' }
export const ProjectPill = ({ s }: { s: ProjectStatus }) => <Pill tone={projectTone[s]}>{projectStatusLabel[s]}</Pill>
export const TaskPill = ({ s }: { s: TaskStatus }) => <Pill tone={taskTone[s]}>{taskStatusLabel[s]}</Pill>
export const OrderPill = ({ o }: { o: Order }) => <Pill tone={o.status === 'DELIVERED' ? 'ok' : o.status === 'ORDERED' ? 'accent' : 'muted'}>{orderStatusLabel[o.status]}</Pill>
export const AlertPill = ({ a }: { a: Alert }) => <Pill tone={a.kind === 'BUDGET_OVERRUN' || a.kind === 'WORKER_SAFETY' ? 'danger' : a.kind === 'TASK_DELAY' ? 'warn' : 'accent'}>{alertKindLabel[a.kind]}</Pill>
// Avancement : une barre continue dont seul le front se défait en pixels (v5 : plus de pavés).
export function Blocks({ value, label, hot }: { value: number; label: string; hot?: boolean }) {
  return (
    <span className={`px-bar${hot ? ' is-hot' : ''}`} role="img" aria-label={label}>
      <span aria-hidden="true"><i className={value >= 100 ? 'is-full' : undefined} style={{ width: `${value}%` }} /></span>
      <em aria-hidden="true">{value}&nbsp;%</em>
    </span>
  )
}
// Gravité d'une alerte : un petit amas de pixels par type, dans la couleur du statut.
export const alertWord: Record<Alert['kind'], string> = { BUDGET_OVERRUN: 'Dépassement', MATERIAL_SHORTAGE: 'Pénurie', TASK_DELAY: 'Tâche en retard', WORKER_SAFETY: 'Sécurité' }
const alertCells: Record<Alert['kind'], string> = { BUDGET_OVERRUN: '110111011', MATERIAL_SHORTAGE: '101010101', TASK_DELAY: '010111010', WORKER_SAFETY: '111111010' }
export function PixelSeverity({ kind, title }: { kind: Alert['kind']; title?: string }) {
  return (
    <svg className={`pxsev k-${kind}`} viewBox="0 0 14 14" width="14" height="14" role={title ? 'img' : undefined} aria-label={title} aria-hidden={title ? undefined : true}>
      {title && <title>{title}</title>}
      {[...alertCells[kind]].map((on, i) => on === '1' && <rect key={i} x={(i % 3) * 5} y={Math.floor(i / 3) * 5} width="4" height="4" />)}
    </svg>
  )
}
// ---------- Données des graphiques partagés (dither.tsx) ----------
/** Avancement contre temps écoulé : qui est en avance, qui est en retard sur son calendrier. */
export function TimeVsDone({ list = projects }: { list?: Project[] }) {
  const rows = list.filter((p) => p.status === 'IN_PROGRESS').map((p) => {
    const time = elapsed(p), length = (Date.parse(p.end) - Date.parse(p.start)) / 864e5
    return { id: p.id, label: p.name, done: p.progress, time, days: Math.round((Math.abs(p.progress - time) / 100) * length) }
  }).sort((a, b) => a.done - a.time - (b.done - b.time))
  if (!rows.length) return null // filtre sans chantier en cours : rien à comparer
  return (
    <Block title="Avance et retard des chantiers" info="Le calendrier est supposé régulier : à la moitié de la durée prévue, la moitié du travail devrait être faite. Les semaines sont une estimation." tools={<p className="keys"><span><i className="key-series" />Travail fait</span><span><i className="key-time" />Prévu aujourd’hui</span><span><i className="key-spark" />Retard</span></p>} flush>
      <p className="bell-note">La barre est le travail fait, le trait est l’endroit où le chantier devrait en être aujourd’hui. Si la barre s’arrête avant le trait, il est en retard.</p>
      <Data rows={5}><Pace rows={rows} /></Data>
    </Block>
  )
}
/** Ce que le rôle doit lire pour voir chaque type d'alerte. */
const alertSource: Record<AlertKind, Res> = { TASK_DELAY: 'tasks', MATERIAL_SHORTAGE: 'stock', BUDGET_OVERRUN: 'budget', WORKER_SAFETY: 'reviews' }
export const seesAlert = (role: Role | undefined, kind: AlertKind) => Boolean(role && canRead(role, alertSource[kind]))

export function AlertsByWeek() {
  const { user } = useMock()
  const series = [
    { label: 'Sécurité', tone: 'var(--ink)', level: 14, kind: 'WORKER_SAFETY' as const },
    { label: 'Dépassement', tone: 'var(--danger)', level: 12, kind: 'BUDGET_OVERRUN' as const },
    { label: 'Pénurie', tone: 'var(--spark)', level: 9, kind: 'MATERIAL_SHORTAGE' as const },
    { label: 'Retard', tone: 'var(--series)', level: 6, kind: 'TASK_DELAY' as const },
  ].filter((s) => seesAlert(user?.role, s.kind)).map((s) => ({ ...s, values: alertWeeks[s.kind] }))
  return (
    <Block title="Alertes ouvertes par semaine" tools={<p className="keys">{series.map((s) => <span key={s.label}><i style={{ background: s.tone }} />{s.label}</span>)}</p>}>
      <Data rows={5}><Stack labels={alertWeeks.labels} series={series} /></Data>
    </Block>
  )
}
/** Les lignes de stock en cuves, la plus basse d'abord. */
export const tankItems = (rows: typeof stock) => [...rows].sort((a, b) => a.qty / (a.threshold || 1) - b.qty / (b.threshold || 1)).map((s) => ({ id: s.id, label: materialById(s.materialId).name, place: projectById(s.projectId).short, qty: s.qty, threshold: s.threshold, unit: materialById(s.materialId).unit }))
export const TankKeys = () => <p className="keys"><span><i className="key-mark" />Seuil</span><span><i className="key-spark" />À commander</span></p>
const monthShort = ['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.']
/** Dépense cumulée, budget et projection d'un chantier ; null si rien n'est suivi. */
export function costCurve(p: Project) {
  const part = spending[p.id]
  if (!part) return null
  const labels: string[] = []
  for (let m = `${p.start.slice(0, 7)}-01`; m <= p.end; m = addMonths(m, 1)) labels.push(`${monthShort[Number(m.slice(5, 7)) - 1]} ${m.slice(0, 4)}`)
  return { labels, spent: part.map((x) => x * p.cost), budget: p.budget, projection: p.progress ? Math.round(p.cost / (p.progress / 100)) : null }
}
export function accounts(companyId = '') {
  const roles = Object.keys(roleLabel) as Role[]
  const groups = [...companies.map((c) => ({ id: c.id as string | null, label: c.name })), { id: null, label: 'BuildWise' }]
  return {
    kinds: roles.map((r) => roleLabel[r]),
    groups: groups.filter((g) => !companyId || g.id === companyId).map((g) => ({ label: g.label, items: users.filter((u) => u.companyId === g.id).map((u) => ({ name: u.fullName, kind: roles.indexOf(u.role) })) })),
  }
}

export const late = (t: Task) => t.status !== 'DONE' && t.due < TODAY && !closed(t.projectId)

// ---------- Choix des formulaires : [identifiant envoyé au service, libellé]. Relus à chaque affichage (les données changent). ----------
type Opt = [string, string]
const labels = (o: Record<string, string>) => Object.entries(o) as Opt[]
export const options = {
  /** Seul un super administrateur peut donner son rôle ; identity le vérifie aussi. */
  roles: (by?: Role) => labels(roleLabel).filter(([r]) => r !== 'SUPER_ADMIN' || by === 'SUPER_ADMIN'),
  projects: (open?: boolean) => projects.filter((p) => !open || (p.status !== 'DONE' && p.status !== 'CANCELLED')).map((p): Opt => [p.id, p.name]),
  phases: (projectId?: string) => phases.filter((ph) => !projectId || ph.projectId === projectId).map((ph): Opt => [ph.id, projectId ? ph.name : `${projectById(ph.projectId).short} · ${ph.name}`]),
  tasks: (open?: boolean) => tasks.filter((t) => !open || t.status !== 'DONE').map((t): Opt => [t.id, `${t.name} · ${projectById(t.projectId).short}`]),
  workers: () => workers.map((w): Opt => [w.id, w.fullName]),
  materials: () => materials.map((m): Opt => [m.id, m.name]),
  companies: () => companies.map((c): Opt => [c.id, c.name]),
  budgetLines: (projectId: string) => budgetLines.filter((b) => b.projectId === projectId).map((b): Opt => [b.id, categoryLabel[b.category]]),
  skills: labels(skillLabel), projectStatus: labels(projectStatusLabel), taskStatus: labels(taskStatusLabel),
  orderStatus: labels(orderStatusLabel), categories: labels(categoryLabel),
}

export function ProjectsTable({ rows = projects }: { rows?: Project[] }) {
  const { go } = useMock()
  const cols: Col<Project>[] = [
    { label: 'Chantier', head: true, cell: (p) => p.name },
    { label: 'Ville', cell: (p) => p.city },
    { label: 'Statut', cell: (p) => <ProjectPill s={p.status} /> },
    { label: 'Avancement', cell: (p) => <Progress value={p.progress} /> },
  ]
  return <DataTable label="Chantiers" cols={cols} rows={rows} rowTo={(p) => `/chantiers/${p.id}`} />
}

export function TasksTable({ rows, withProject = true }: { rows: Task[]; withProject?: boolean }) {
  const { go } = useMock()
  const cols: Col<Task>[] = [
    { label: 'Tâche', head: true, cell: (t) => t.name },
    ...(withProject ? [{ label: 'Chantier', cell: (t: Task) => projectById(t.projectId).name }] : [{ label: 'Phase', cell: (t: Task) => phaseName(t.phaseId) }]),
    { label: 'Statut', cell: (t) => <TaskPill s={t.status} /> },
    { label: 'Avancement', cell: (t) => <Progress value={t.progress} tone={t.status === 'BLOCKED' ? 'danger' : undefined} /> },
    { label: 'Fin prévue', cell: (t) => <time dateTime={t.due} className={late(t) ? 'neg' : undefined}>{frDate(t.due)}</time> },
  ]
  return <DataTable label="Tâches" cols={cols} rows={rows} rowTo={(t) => `/taches/${t.id}`} />
}

export function StockTable({ rows = stock, withProject = true, onlyLow, actions }: { rows?: typeof stock; withProject?: boolean; onlyLow?: boolean; actions?: (s: (typeof stock)[number]) => ReactNode }) {
  const { go } = useMock()
  const list = onlyLow ? rows.filter((s) => s.qty < s.threshold) : rows
  const cols: Col<(typeof stock)[number]>[] = [
    { label: 'Matériau', head: true, cell: (s) => materialById(s.materialId).name },
    ...(withProject ? [{ label: 'Chantier', cell: (s: (typeof stock)[number]) => projectById(s.projectId).name }] : []),
    { label: 'Quantité', num: true, cell: (s) => qty(s.qty, materialById(s.materialId).unit) },
    { label: 'Seuil', num: true, cell: (s) => s.threshold.toLocaleString('fr-FR') },
    { label: 'État', cell: (s) => (s.qty < s.threshold ? <Pill tone="danger">Sous le seuil</Pill> : <Pill tone="ok">Suffisant</Pill>) },
    ...(actions ? [{ label: 'Actions', cell: actions }] : []),
  ]
  return <DataTable label="Stock" cols={cols} rows={list} rowTo={actions ? undefined : () => '/materiaux/stock'} empty={onlyLow ? 'Aucun matériau sous le seuil.' : 'Aucun stock suivi pour le moment.'} />
}

export function AlertsTable({ rows = alerts, empty = 'Aucune alerte ouverte.' }: { rows?: Alert[]; empty?: string }) {
  const { go } = useMock()
  const cols: Col<Alert>[] = [
    { label: 'Type', cell: (a) => <AlertPill a={a} /> },
    { label: 'Chantier', head: true, cell: (a) => projectById(a.projectId).name },
    { label: 'Détail', cell: (a) => <span className="wrap">{a.detail}</span> },
  ]
  return <DataTable label="Alertes" cols={cols} rows={rows} rowTo={(a) => (a.kind === 'WORKER_SAFETY' && a.to) || `/chantiers/${a.projectId}`} empty={missing.size ? 'Alertes incomplètes : un service ne répond pas.' : empty} />
}

export function ShortagesTable({ rows = shortages, onRow, actions }: { rows?: typeof shortages; onRow?: () => void; actions?: (s: (typeof shortages)[number]) => ReactNode }) {
  const { go } = useMock()
  const cols: Col<(typeof shortages)[number]>[] = [
    { label: 'Matériau', head: true, cell: (s) => materialById(s.materialId).name },
    { label: 'Chantier', cell: (s) => projectById(s.projectId).name },
    { label: 'Manque', num: true, cell: (s) => qty(s.missing, materialById(s.materialId).unit) },
    { label: 'Signalé le', cell: (s) => frDate(s.date) },
    ...(actions ? [{ label: 'Actions', cell: actions }] : []),
  ]
  return <DataTable label="Pénuries" cols={cols} rows={rows} onRow={onRow} rowTo={onRow ? undefined : () => '/materiaux/commandes'} empty="Aucune pénurie signalée." />
}

// Carte de tâche, référence BuildIQ : colonne teintée (avancement, horaires, dates, étapes), en-tête (titre, référence,
// actions), deux colonnes (infos chantier + équipe | contact du chantier), puis étapes et notes.
const shifts: [string, string, number][] = [['07:30', '16:30', 8], ['08:00', '16:00', 7], ['07:00', '15:00', 7]]
const fullDate = (iso: string) => { const [y, m, d] = iso.split('-'); return `${Number(d)} ${['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.'][Number(m) - 1]} ${y}` }
export function TaskCard({ t, compact }: { t: Task; compact?: boolean }) {
  const { go, user, toast } = useMock()
  const p = projectById(t.projectId)
  const doneSteps = t.steps.filter(([, d]) => d).length
  const site = user && canEdit(user.role, 'timesheets')
  const [from, to, h] = shifts[[...t.id].reduce((a, c) => a + c.charCodeAt(0), 0) % shifts.length]
  const boss = users.find((u) => u.fullName === p.manager)
  const contact = siteContacts[p.manager]
  const opens = Boolean(user && reach(user.role, `/taches/${t.id}`)) // la fiche tâche n'est pas ouverte à tous les rôles
  return (
    <article className={`tcard tcard-${t.status.toLowerCase()}`}>
      <aside className="tcard-side">
        <p className="tcard-pct"><span className="tcard-alarm"><Icon name="alarm" size={14} weight="fill" /></span>{t.progress} %</p>
        <dl>
          {!LIVE && <div><dt>Début et fin</dt><dd>{from} – {to}</dd><dd><span className="tcard-hours">pour {h} heures</span></dd></div>}
          <div>
            <dt>Du</dt><dd>{fullDate(t.start)}</dd>
            <dt className="tcard-to">Au</dt><dd>{fullDate(t.due)}</dd>
            {t.due === TODAY && <dd className="tcard-flag">Aujourd’hui</dd>}
            {late(t) && <dd className="tcard-flag tcard-late">En retard</dd>}
          </div>
          {t.steps.length > 0 && <div><dt>Étapes</dt><dd>{doneSteps}/{t.steps.length} terminées</dd></div>}
        </dl>
      </aside>
      <div className="tcard-main">
        <header className="tcard-head">
          <Icon name="tool" size={20} />
          <h3>{opens ? <button type="button" className="row-link" onClick={() => go(`/taches/${t.id}`)}>{t.name} - {p.name}</button> : `${t.name} - ${p.name}`}</h3>
          <span className="tcard-ref">{t.ref}</span>
          <span className="grow" />
          {site && <Btn small kind="outline" icon="clock" to={`/equipe/pointage?tache=${t.id}`}>Pointer</Btn>}
          <button type="button" className="icon-btn" aria-label="Photos du chantier" onClick={() => toast('Photos : aucun service de fichiers pour les tâches pour le moment')}><Icon name="camera" size={18} /></button>
          {opens && <button type="button" className="icon-btn" aria-label={`Ouvrir ${t.name}`} onClick={() => go(`/taches/${t.id}`)}><Icon name="edit" size={18} /></button>}
          <button type="button" className="icon-btn" aria-label="Voir le chantier" onClick={() => go(`/chantiers/${p.id}`)}><Icon name="grid" size={18} /></button>
        </header>
        <div className="tcard-grid">
          <div>
            <p className="tcard-label">Infos chantier :</p>
            <ul className="tcard-info">
              {p.manager && <li><Icon name="user" size={16} />{p.manager}</li>}
              <li><Icon name="tag" size={16} />{skillLabel[t.skill]} requis</li>
              <li><Icon name="folder" size={16} />{phaseName(t.phaseId)}</li>
              <li><Icon name="doc" size={16} /><TaskPill s={t.status} /></li>
            </ul>
            <div className="tcard-people">
              {!LIVE && <div><p>Chef de projet</p><AvatarStack names={['Sana Ben Ali']} /></div>}
              {p.manager && <div><p>Chef de chantier</p><AvatarStack names={[p.manager]} /></div>}
              <div><p>Ouvriers</p><AvatarStack names={t.workers.map((w) => workerById(w).fullName)} /></div>
            </div>
          </div>
          <div>
            <p className="tcard-label">{contact || boss ? 'Contact du chantier :' : 'Adresse du chantier :'}</p>
            <ul className="tcard-contact">
              {contact && <li><Icon name="phone" size={16} />{contact.phone}</li>}
              {boss && <li><Icon name="mail" size={16} />{boss.email}</li>}
              <li><Icon name="pin" size={16} />{p.address}</li>
            </ul>
          </div>
          {!compact && t.steps.length + t.notes.length > 0 && (
            <>
              <div>
                <p className="tcard-label">Étapes :</p>
                <ul className="steps">
                  {t.steps.map(([st, d]) => <li key={st} className={d ? 'on' : undefined}><span className="box" aria-hidden="true">{d && <Icon name="check" size={12} weight="bold" />}</span>{st}<span className="sr-only">{d ? ' (faite)' : ' (à faire)'}</span></li>)}
                </ul>
              </div>
              <div>
                <p className="tcard-label">Notes de la tâche</p>
                {t.notes.length ? <ul className="notes">{t.notes.map((n) => <li key={n}>{n}</li>)}</ul> : <p className="muted">Aucune note.</p>}
              </div>
            </>
          )}
        </div>
      </div>
    </article>
  )
}
