// Tableaux de bord des autres rôles (Chef de chantier, Achats, Direction, Administrateur), chargés à la demande.
import { lazy, Suspense, useState } from 'react'
import { useMock } from '../mock/store'
import {
  companies, companyName, elapsed, frDate, LIVE, materialById, mdt, orders, qty, overrun, projectById, projects, roleLabel,
  shortages, stock, tasks, users,
} from '../mock/data'
import { Avatar, Block, Btn, Data, DataTable, EmptyState, Page, StatTiles, type Col } from '../ui/kit'
import { useTaskMoves } from './Tasks'
import { Tanks, Waffle } from '../ui/dither'
import { PxSelect } from '@/components/ui/px-select'
import { accounts, AlertsByWeek, AlertsTable, late, OrderPill, ProjectsTable, ShortagesTable, StockTable, tankItems, TankKeys, TasksTable, TimeVsDone } from './common'
import { Kanban } from './Kanban'
import { Icon } from './Icons'
import { active, behind, budget, Figures, hist, liveOrders, share, SiteMap, spent, Units } from './DashboardShared'

const AlertColumn = lazy(() => import('./DashboardLegacy').then((m) => ({ default: m.AlertColumn })))
const ActivityLog = lazy(() => import('./DashboardLegacy').then((m) => ({ default: m.ActivityLog })))

// ---------- Chef de chantier : part d'un chantier choisi (lacune du parcours : rien ne relie un utilisateur à un chantier) ----------
export function SiteManager({ A }: { A: boolean }) {
  // aucun lien utilisateur → chantier dans les services : tous les chantiers en cours de l'entreprise
  const mine = projects.filter((p) => (LIVE || p.manager === 'Hatem Gharbi') && p.status === 'IN_PROGRESS')
  const [picked, setPid] = useState('')
  const pid = mine.some((m) => m.id === picked) ? picked : mine[0]?.id ?? ''
  const moves = useTaskMoves()
  const list = tasks.filter((t) => t.projectId === pid)
  const p = projectById(pid)
  const low = stock.filter((s) => s.projectId === pid)
  const running = list.filter((t) => t.status === 'IN_PROGRESS').length, stuck = list.filter((t) => t.status === 'BLOCKED' || late(t)).length, short = low.filter((s) => s.qty < s.threshold).length
  // v5 : une seule rangée. Le chantier est le sujet de la page (tout ce qui suit en dépend), les deux actions sont sur la même ligne.
  const subject = (
    <div className="site-head">
      <PxSelect compact label="Chantier" value={pid} onValueChange={setPid} options={mine.map((m) => ({ value: m.id, label: m.name }))} />
      <p><Icon name="pin" size={16} />{p.city}<span>fin prévue le {frDate(p.end)}</span><span className="info" title="Le chef de chantier choisit son chantier : aucun lien utilisateur → chantier côté serveur pour l’instant."><Icon name="info" size={16} /></span></p>
    </div>
  )
  const actions = (
    <>
      <Btn icon="clock" to="/equipe/pointage">Pointer des heures</Btn>
      <Btn kind="primary" icon="warning" to="/materiaux/penuries">Signaler un manque</Btn>
    </>
  )
  if (!pid) return <Page title="Tableau de bord"><EmptyState text="Aucun chantier en cours pour le moment." /></Page>
  return (
    <Page title="Tableau de bord" filters={subject} actions={actions}>
      <StatTiles items={[
        { label: 'Avancement', value: `${p.progress} %`, icon: 'chartLine', ring: p.progress / 100, note: 'Temps écoulé', delta: `${elapsed(p)} %`, down: elapsed(p) > p.progress },
        { label: 'Tâches en cours', value: String(running), icon: 'tasks', note: 'Sur ce chantier', visual: <Units of={list.length} on={running} text={`sur ${list.length}`} /> },
        { label: 'Bloquées ou en retard', value: String(stuck), icon: 'warning', tone: stuck ? 'spark' : undefined, note: stuck ? 'À traiter aujourd’hui' : 'Rien ne bloque', visual: <Units of={list.length} on={stuck} text={`sur ${list.length}`} /> },
        { label: 'Stock sous le seuil', of: 'materials', value: String(short), icon: 'stock', note: 'Matériaux du chantier', visual: <Units of={low.length} on={short} text={`sur ${low.length}`} /> },
      ]} />
      {A ? (
        <div className="bms">
          <div className="bms-main">
            <Block title="Tâches du chantier" link={{ to: '/taches' }} flush><TasksTable rows={list} withProject={false} /></Block>
            <Block title="Journal du jour"><Data rows={4}><Suspense fallback={null}><ActivityLog projectId={pid} /></Suspense></Data></Block>
          </div>
          <Block title="Stock sous le seuil" link={{ to: '/materiaux/stock' }} className="bms-side" flush><StockTable rows={low} withProject={false} onlyLow /></Block>
        </div>
      ) : (
        <>
          <div className="head-row"><h2>Tâches du chantier</h2><a className="see-all head-link" href="#/taches">Tout voir<Icon name="arrowUpRight" size={15} /></a></div>
          <Kanban rows={moves.apply(list)} canMove canOpen onMove={moves.onMove} />
          {low.length > 0 && <Block title="Stock du chantier" link={{ to: '/materiaux/stock' }} tools={<TankKeys />} flush><Data rows={5}><Tanks key={pid} items={tankItems(low)} /></Data></Block>}
        </>
      )}
    </Page>
  )
}

// ---------- Responsable achats ----------
export function Purchasing({ A }: { A: boolean }) {
  const pending = orders.filter((o) => o.status === 'ORDERED')
  const cols: Col<(typeof orders)[number]>[] = [
    { label: 'Matériau', head: true, cell: (o) => materialById(o.materialId).name },
    { label: 'Chantier', cell: (o) => projectById(o.projectId).name },
    { label: 'Quantité', num: true, cell: (o) => qty(o.qty, materialById(o.materialId).unit) },
    { label: 'Statut', cell: (o) => <OrderPill o={o} /> },
  ]
  const { go } = useMock()
  return (
    <>
      <StatTiles items={[
        { label: 'Pénuries ouvertes', of: 'materials', value: String(shortages.length), icon: 'warning', tone: shortages.length ? 'spark' : undefined, ...hist('+1', 'Depuis hier', 'À traiter', true), visual: <Units of={shortages.length} on={shortages.length} text="" /> },
        { label: 'Commandes en attente', of: 'materials', value: String(pending.length), icon: 'truck', note: 'Livraisons attendues', visual: <Units of={liveOrders().length} on={pending.length} text={`sur ${liveOrders().length}`} /> },
        { label: 'Stock sous le seuil', of: 'materials', value: String(stock.filter((s) => s.qty < s.threshold).length), icon: 'stock', note: 'Tous chantiers', ring: stock.filter((s) => s.qty < s.threshold).length / stock.length, visual: <span className="units"><small>sur {stock.length} lignes de stock</small></span> },
      ]} />
      <Block title="Niveau de stock par rapport au seuil" link={{ to: '/materiaux/stock' }} tools={<TankKeys />} flush>
        <Data rows={6}><Tanks items={tankItems(stock)} /></Data>
      </Block>
      <div className={A ? 'bms' : 'stacked'}>
        <Block title="Pénuries à traiter" link={{ to: '/materiaux/penuries' }} flush className={A ? 'bms-main-block' : ''}><ShortagesTable /></Block>
        <Block title="Livraisons attendues" link={{ to: '/materiaux/commandes' }} flush className={A ? 'bms-side' : ''}>
          <DataTable label="Livraisons attendues" cols={cols} rows={pending} rowTo={() => '/materiaux/commandes'} empty="Aucune livraison attendue." />
        </Block>
      </div>
    </>
  )
}

// ---------- Direction ----------
export function Executive({ A }: { A: boolean }) {
  const stats = (
    <StatTiles items={[
      { label: 'Chantiers', value: String(projects.length), icon: 'sites', ...hist('+1', 'Depuis le mois dernier', 'Tous statuts'), visual: <Units of={projects.length} on={active().length} text={`${active().length} en cours`} /> },
      { label: 'En retard', value: String(behind().length), icon: 'clock', tone: behind().length ? 'spark' : undefined, ...hist('+1', 'Depuis le mois dernier', 'Sur leur calendrier', true), visual: <Units of={active().length} on={behind().length} text={`sur ${active().length} en cours`} /> },
      { label: 'Budget consommé', of: 'budget', value: `${Math.round(share() * 100)} %`, icon: 'budget', ring: share(), note: `${projects.filter(overrun).length} dépassement${projects.filter(overrun).length > 1 ? 's' : ''} probable${projects.filter(overrun).length > 1 ? 's' : ''}`, visual: <span className="units"><small>{mdt(spent())} sur {mdt(budget())}</small></span> },
    ]} />
  )
  if (!A) {
    return (
      <>
        {stats}
        <Figures />
        <div className="grid-2 even"><TimeVsDone /><AlertsByWeek /></div>
        <Block title="Alertes" link={{ to: '/alertes' }} flush><AlertsTable /></Block>
        <Block title="Chantiers" link={{ to: '/chantiers' }} flush><ProjectsTable /></Block>
      </>
    )
  }
  return (
    <>
      <div className="bms">
        <div className="bms-main">
          {stats}
          <Block title="Carte des chantiers" info="Position approchée de chaque chantier."><Data rows={6}><SiteMap /></Data></Block>
        </div>
        <Suspense fallback={null}><AlertColumn readOnly /></Suspense>
      </div>
      <Block title="Chantiers" link={{ to: '/chantiers' }} flush><ProjectsTable /></Block>
    </>
  )
}

// ---------- Administrateur ----------
export function Admin() {
  const { go } = useMock()
  const cols: Col<(typeof users)[number]>[] = [
    { label: 'Nom', head: true, cell: (u) => <span className="who"><Avatar name={u.fullName} size={26} />{u.fullName}</span> },
    { label: 'Rôle', cell: (u) => roleLabel[u.role] },
    { label: 'Entreprise', cell: (u) => companyName(u.companyId) },
  ]
  return (
    <>
      <StatTiles items={[
        { label: 'Utilisateurs', value: String(users.length), icon: 'users', ...hist('+2', 'Depuis le mois dernier', 'Comptes actifs') },
        { label: 'Entreprises', value: String(companies.length), icon: 'company', note: 'Clientes de BuildWise' },
      ]} />
      <Block title="Comptes par entreprise et par rôle" info="Un carré par compte."><Data rows={4}><Waffle {...accounts()} /></Data></Block>
      <Block title="Derniers comptes" link={{ to: '/admin/utilisateurs' }} flush>
        <DataTable label="Derniers comptes" cols={cols} rows={[...users].reverse().slice(0, 6)} rowTo={() => '/admin/utilisateurs'} />
      </Block>
    </>
  )
}
