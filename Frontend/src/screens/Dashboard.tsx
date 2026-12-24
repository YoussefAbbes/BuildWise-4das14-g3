// Tableau de bord : une page, cinq contenus selon le rôle (parcours). La version A reprend la référence BMS
// (indicateurs, carte des chantiers, colonne d'alertes, journal du jour) ; la version B la référence BuildIQ (cartes de tâches).
import { lazy, Suspense, useState } from 'react'
import { useMock } from '../mock/store'
import {
  alerts, assignments, budgetLines, LIVE, mdt, projectById, projects, projectStatusLabel, shortDate, taskById, tasks, timesheets, TODAY, workers,
} from '../mock/data'
import { Block, Btn, Data, Page, StatTiles } from '../ui/kit'
import { Ring } from '../ui/dither'
import { Flip } from '../ui/Flip'
import { PxSelect } from '@/components/ui/px-select'
import { alertWord, Blocks, PixelSeverity } from './common'
import { Icon } from './Icons'
import { active, budget, Figures, hist, lateTasks, liveOrders, openTasks, share, SiteMap, spent, Units } from './DashboardShared'
import './Dashboard.css'

const ProjectManagerLegacy = lazy(() => import('./DashboardLegacy').then((m) => ({ default: m.ProjectManagerLegacy })))
const SiteManager = lazy(() => import('./DashboardRoles').then((m) => ({ default: m.SiteManager })))
const Purchasing = lazy(() => import('./DashboardRoles').then((m) => ({ default: m.Purchasing })))
const Executive = lazy(() => import('./DashboardRoles').then((m) => ({ default: m.Executive })))
const Admin = lazy(() => import('./DashboardRoles').then((m) => ({ default: m.Admin })))

export default function Dashboard() {
  const { user, settings } = useMock()
  if (!user) return null
  const A = settings.version === 'A'
  if (user.role === 'SITE_MANAGER') return <Suspense fallback={null}><SiteManager A={A} /></Suspense>
  const body = {
    PROJECT_MANAGER: settings.version === 'C' ? <ProjectManagerV3 /> : <Suspense fallback={null}><ProjectManagerLegacy A={A} /></Suspense>,
    PURCHASING_MANAGER: <Suspense fallback={null}><Purchasing A={A} /></Suspense>,
    EXECUTIVE: <Suspense fallback={null}><Executive A={A} /></Suspense>,
    ADMIN: <Suspense fallback={null}><Admin /></Suspense>,
  }
  return <Page title="Tableau de bord">{body[user.role]}</Page>
}

// ---------- Premiers pas : une entreprise qui vient d'arriver n'a rien à suivre encore ----------
// Chaque étape se coche d'après les données ; le bloc disparaît quand toutes le sont. L'ordre est celui que demandent les services.
const firstSteps = (): [boolean, string, string, string][] => [
  [projects.length > 0, 'Créer un chantier', 'Avec ses phases et ses tâches.', '/chantiers/nouveau'],
  [workers.length > 0, 'Ajouter vos ouvriers', 'Leurs métiers et leur taux horaire.', '/equipe/ouvriers'],
  [budgetLines.length > 0, 'Fixer le budget', 'Un poste par catégorie : les heures et les livraisons s’y ajoutent seules.', '/budget'],
  [assignments.length > 0, 'Affecter un ouvrier', 'À une tâche, sur une période.', '/equipe/affectations'],
]
function FirstSteps() {
  const steps = firstSteps(), next = steps.findIndex(([done]) => !done)
  return (
    <Block title="Premiers pas" info="Ce bloc disparaît quand les quatre étapes sont faites.">
      <ol className="first-steps">
        {steps.map(([done, title, text, to], i) => (
          <li key={to} className={done ? 'done' : i === next ? 'on' : undefined} aria-current={i === next ? 'step' : undefined}>
            <span className="ws-n" aria-hidden="true">{done ? <Icon name="check" size={14} /> : i + 1}</span>
            <span><strong>{title}</strong><small>{done ? 'Fait' : text}</small></span>
            {i === next && <Btn small kind="primary" to={to}>Commencer</Btn>}
          </li>
        ))}
      </ol>
      <p className="notice">Vos collègues ont chacun leur compte et leur rôle : ils le demandent depuis l’écran de connexion, avec le nom de votre entreprise.</p>
    </Block>
  )
}

// ---------- Chef de projet, v3 (cadre Browserbase) : bande de chantiers, rangée de titre avec période, puis deux plateaux :
// indicateurs, et carte + alertes. Les composants viennent de v2 (carte BMS) et changent de forme pour le cadre.
type Period = '7' | '30' | '90'
// Écarts sur la période : le chiffre du jour moins celui du début de période (moins de retards = bon signe, en vert).
const periods: Record<Period, { label: string; range: string; deltas: [string, string, string, string] }> = {
  '7': { label: '7 derniers jours', range: '2 – 8 déc. 2026', deltas: ['+1', '−2', '+4 pts', '+1'] },
  '30': { label: '30 derniers jours', range: '9 nov. – 8 déc. 2026', deltas: ['+2', '−3', '+11 pts', '+3'] },
  '90': { label: 'Trimestre', range: '10 sept. – 8 déc. 2026', deltas: ['+3', '−1', '+27 pts', '+5'] },
}
function ProjectManagerV3() {
  const [period, setPeriod] = useState<Period>('7')
  const per = periods[period]
  const { settings } = useMock()
  // la bande tient sur une rangée : six chantiers au plus, ceux en cours d'abord ; les autres sont dans « Chantiers »
  const open = projects.filter((p) => p.status !== 'DONE' && p.status !== 'CANCELLED').sort((a, b) => Number(b.status === 'IN_PROGRESS') - Number(a.status === 'IN_PROGRESS')).slice(0, 6)
  const starting = LIVE && firstSteps().some(([done]) => !done)
  if (starting && !projects.length) return <FirstSteps /> // rien à montrer d'autre : des indicateurs à zéro n'aideraient pas
  return (
    <>
      {starting && <FirstSteps />}
      {settings.data !== 'empty' && open.length > 0 && <nav className="site-strip" aria-label="Mes chantiers">
        {open.map((p) => {
          const mine = alerts.filter((a) => a.projectId === p.id)
          const body = (
            <>
              <strong>{p.name}</strong>
              <span>{p.city} · {projectStatusLabel[p.status]}</span>
              <Blocks value={p.progress} label={`Avancement ${p.progress} %`} />
              <span className="strip-flags">{mine.length ? [...new Set(mine.map((a) => a.kind))].map((k) => { const n = mine.filter((a) => a.kind === k).length; return <span key={k}><PixelSeverity kind={k} />{alertWord[k]}{n > 1 && ` × ${n}`}</span> }) : <span>{p.status === 'PLANNED' ? `Démarre le ${shortDate(p.start)}` : 'Rien à signaler'}</span>}</span>
              <Icon name="arrowRight" size={16} />
            </>
          )
          return <a key={p.id} href={`#/chantiers/${p.id}`}>{body}{settings.data !== 'loading' && <Flip to="blue">{body}</Flip>}</a>
        })}
      </nav>}
      <div className="head-row">
        <h2>Suivi</h2>
        {/* la période compare à un historique que seuls les exemples ont ; avec les services, on dit seulement l'heure de la lecture */}
        <p className="head-meta">{!LIVE && <span>{per.range}</span>}<span>Mis à jour à {LIVE ? new Date().toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }) : '11:54'}</span></p>
        {!LIVE && <PxSelect
          compact label="Période" value={period} onValueChange={(v) => setPeriod(v as Period)} className="head-period"
          options={(Object.keys(periods) as Period[]).map((k) => ({ value: k, label: periods[k].label }))}
        />}
      </div>
        <StatTiles items={[
          { label: 'Chantiers en cours', value: String(active().length), icon: 'sites', ...hist(per.deltas[0], per.label, 'En ce moment'), visual: <Units of={projects.length} on={active().length} text={`${active().length} en cours sur ${projects.length}`} /> },
          // seul indicateur plein : il ne se remplit que s'il y a un retard à traiter
          { label: 'Tâches en retard', value: String(lateTasks().length), icon: 'clock', tone: lateTasks().length ? 'spark' : undefined, ...hist(per.deltas[1], per.label, 'À traiter'), visual: <Units of={openTasks().length} on={lateTasks().length} text={`sur ${openTasks().length} ouvertes`} /> },
          { label: 'Budget consommé', value: `${Math.round(share() * 100)} %`, icon: 'budget', delta: LIVE ? undefined : per.deltas[2], note: `${mdt(spent())} / ${mdt(budget())}`, ring: share(), visual: <span className="units"><small>pour {Math.round((active().reduce((a, p) => a + p.progress * p.budget, 0) / (budget() || 1)))} % d’avancement</small></span> },
          { label: 'Alertes ouvertes', value: String(alerts.length), icon: 'alert', ...hist(per.deltas[3], per.label, 'Calculées à l’instant', true), visual: <span className="units">{alerts.map((a) => <PixelSeverity key={a.id} kind={a.kind} title={alertWord[a.kind]} />)}<small>{[...new Set(alerts.map((a) => a.projectId))].length} chantiers touchés</small></span> },
        ]} />
      <Figures />
      <div className="pair">
        <Block title="Carte des chantiers" info="Position approchée de chaque chantier en cours ou planifié."><Data rows={6}><SiteMap /></Data></Block>
        <div className="pair-side">
          <AlertRows />
          <DayMeters />
        </div>
      </div>
    </>
  )
}

// La journée en trois jauges rondes, comptées dans les données (affectations, pointages, commandes).
function DayMeters() {
  const assignedToday = new Set(assignments.filter((a) => taskById(a.taskId).status === 'IN_PROGRESS' && a.from <= TODAY).map((a) => a.workerId))
  const clockedToday = new Set(timesheets.filter((t) => t.date === TODAY).map((t) => t.workerId))
  const meters: [string, number, number, string][] = [
    ['Ouvriers pointés', clockedToday.size, Math.max(assignedToday.size, clockedToday.size), '/equipe/pointage'],
    ['Tâches terminées', tasks.length - openTasks().length, tasks.length, '/taches'],
    ['Commandes livrées', liveOrders().filter((o) => o.status === 'DELIVERED').length, liveOrders().length, '/materiaux/commandes'],
  ]
  return (
    <Block title="À ce jour" className="day" flush>
      <Data rows={3}>
        <ul className="day-rings">
          {meters.map(([label, n, of, to]) => (
            <li key={label}><a href={`#${to}`}><Ring value={of ? n / of : 0} size={74} thick={9}><strong>{n}<small>/{of}</small></strong></Ring>{label}</a></li>
          ))}
        </ul>
      </Data>
    </Block>
  )
}

// Alertes en lignes séparées par des filets ; la gravité est un petit amas de pixels dans la couleur du statut.
function AlertRows() {
  const { toast } = useMock()
  const [solved, setSolved] = useState<string[]>([])
  const open = alerts.filter((a) => !solved.includes(a.id))
  return (
    <Block title="Alertes récentes" link={{ to: '/alertes' }} className="alert-rows" flush>
      <Data rows={5} empty="Aucune alerte ouverte.">
        {open.length === 0 ? <p className="muted alert-none">Toutes les alertes sont traitées.</p> : (
          <ul>
            {open.map((a) => {
              const p = projectById(a.projectId)
              return (
                <li key={a.id}>
                  <p className="alert-kind"><PixelSeverity kind={a.kind} />{alertWord[a.kind]}{a.age && <span className="muted">· {a.age}</span>}</p>
                  <a className="alert-site" href={`#/chantiers/${a.projectId}`}>{p.name}</a>
                  <p className="muted small">{a.detail}</p>
                  {/* alerte calculée (services) : elle disparaît quand sa cause est corrigée, d'où le lien vers l'écran où le faire */}
                  {a.to ? <a className="alert-done" href={`#${a.to}`}>Ouvrir pour corriger</a>
                    : <button type="button" className="alert-done" onClick={() => { setSolved((x) => [...x, a.id]); toast('Alerte marquée comme traitée (démonstration)') }}>Marquer comme traitée</button>}
                </li>
              )
            })}
          </ul>
        )}
      </Data>
    </Block>
  )
}
