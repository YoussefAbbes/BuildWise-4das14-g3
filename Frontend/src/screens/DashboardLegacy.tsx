// Vues du tableau de bord propres aux versions A (BMS) et B (BuildIQ), chargées seulement si version !== 'C'.
import { useRef, useState } from 'react'
import { useMock } from '../mock/store'
import {
  alerts, frDate, mdt, phaseName, progressSeries, projectById, projects, projectStatusLabel, roleLabel, tasks, TODAY, users,
  type Alert,
} from '../mock/data'
import { Block, Btn, Data, StatTiles } from '../ui/kit'
import { Chart } from '../ui/Chart'
import { AlertsTable, late, ProjectsTable, TaskCard } from './common'
import { Icon } from './Icons'
import { active, budget, lateTasks, share, SiteMap, spent } from './DashboardShared'

export function ProjectManagerLegacy({ A }: { A: boolean }) {
  const stats = (
    <StatTiles items={[
      { label: 'Chantiers en cours', value: String(active().length), icon: 'sites', delta: '+1', note: 'Ce mois-ci' },
      { label: 'Tâches en retard', value: String(lateTasks().length), icon: 'clock', delta: '+2', down: true, note: 'Cette semaine' },
      { label: 'Budget consommé', value: `${Math.round(share() * 100)} %`, icon: 'budget', delta: `${mdt(spent())} / ${mdt(budget())}`, note: 'Chantiers en cours' },
      { label: 'Alertes', value: String(alerts.length), icon: 'alert', tone: 'danger', delta: '+1', down: true, note: 'Aujourd’hui' },
    ]} />
  )
  if (!A) {
    return (
      <>
        {stats}
        <div className="grid-2">
          <Chart title="Avancement du portefeuille" data={progressSeries} initial="line" />
          <Block title="Alertes récentes" link={{ to: '/alertes' }} flush><AlertsTable rows={alerts.slice(0, 3)} /></Block>
        </div>
        <Block title="Mes chantiers" link={{ to: '/chantiers' }} flush><ProjectsTable rows={projects.filter((p) => p.status !== 'DONE')} /></Block>
        <Block title="Tâches qui demandent votre attention" link={{ to: '/taches' }}>
          <Data rows={4}><div className="tcards">{tasks.filter((t) => t.status === 'BLOCKED' || late(t)).map((t) => <TaskCard key={t.id} t={t} compact />)}</div></Data>
        </Block>
      </>
    )
  }
  return (
    <>
      <div className="bms">
        <div className="bms-main">
          <StatTiles items={[
            { label: 'Chantiers en cours', value: String(active().length), icon: 'tasks', delta: '+33,3 %' },
            { label: 'Tâches en retard', value: String(lateTasks().length), icon: 'clock', delta: '+50,0 %', down: true },
            { label: 'Budget consommé', value: `${Math.round(share() * 100)} %`, icon: 'budget', delta: '+6,0 %' },
          ]} />
          <Block title="Carte des chantiers" info="Position approchée de chaque chantier en cours ou planifié."><Data rows={6}><SiteMap /></Data></Block>
        </div>
        <AlertColumn />
      </div>
      <Block title="Journal du jour" info="Tâches mises à jour aujourd’hui sur vos chantiers."><Data rows={4}><ActivityLog /></Data></Block>
      <Block title="Mes chantiers" link={{ to: '/chantiers' }} flush><ProjectsTable rows={projects.filter((p) => p.status !== 'DONE')} /></Block>
    </>
  )
}

// ---------- Colonne d'alertes (référence BMS) : même hauteur que la colonne de gauche, défile à l'intérieur ----------
const alertTitle: Record<Alert['kind'], string> = { BUDGET_OVERRUN: 'Dépassement de budget', MATERIAL_SHORTAGE: 'Pénurie de matériau', TASK_DELAY: 'Retard de tâche', WORKER_SAFETY: 'Sécurité d’un ouvrier' }
export function AlertColumn({ readOnly }: { readOnly?: boolean }) {
  const { toast } = useMock()
  const [solved, setSolved] = useState<string[]>([])
  const open: Alert[] = alerts.filter((a) => !solved.includes(a.id))
  const roleOf = (name: string) => { const u = users.find((x) => x.fullName === name); return u ? roleLabel[u.role] : 'Équipe' }
  return (
    <Block
      title="Alertes récentes" info="Retards, dépassements et pénuries remontés par l’index de recherche."
      tools={<span className="count-chip" aria-label={`${open.length} alertes ouvertes`}>{open.length}</span>}
      className="bms-side alert-col"
    >
      <Data rows={6} empty="Aucune alerte ouverte.">
        {open.length === 0 && <p className="muted">Toutes les alertes sont traitées.</p>}
        <ul className="acards">
          {open.map((a) => {
            const p = projectById(a.projectId)
            return (
              <li key={a.id} className="acard">
                <div className="acard-top">
                  <span className={`acard-ic k-${a.kind}`}><Icon name="alert" size={20} weight="fill" /></span>
                  <div>
                    <p className="acard-kind">{alertTitle[a.kind]}</p>
                    <p className="acard-by">{roleOf(a.by)} - <u>{a.by}</u></p>
                  </div>
                </div>
                <div className="acard-body">
                  <a className="acard-title" href={`#/chantiers/${a.projectId}`}>{p.name} – {projectStatusLabel[p.status]}</a>
                  <p className="acard-text">{a.detail}</p>
                </div>
                <div className="acard-foot">
                  <span className="muted small"><Icon name="clock" size={16} />{a.age}</span>
                  {!readOnly && <Btn small onClick={() => { setSolved((x) => [...x, a.id]); toast('Alerte marquée comme traitée (maquette)') }}>Marquer comme traitée</Btn>}
                </div>
              </li>
            )
          })}
        </ul>
      </Data>
    </Block>
  )
}

// ---------- Journal du jour (référence BMS) : carrousel de cartes, deux visibles, points de pagination ----------
const hours = ['07:45', '10:20', '14:05', '16:40']
export function ActivityLog({ projectId }: { projectId?: string }) {
  const list = tasks.filter((t) => t.status === 'IN_PROGRESS' && (!projectId || t.projectId === projectId))
  const track = useRef<HTMLUListElement>(null)
  const [page, setPage] = useState(0)
  if (!list.length) return <p className="muted">Aucune mise à jour aujourd’hui sur ce chantier.</p>
  const go = (i: number) => { const el = track.current; if (el) el.scrollTo({ left: (el.children[i] as HTMLElement).offsetLeft - el.offsetLeft, behavior: 'smooth' }) }
  const onScroll = () => {
    const el = track.current; if (!el) return
    const w = (el.children[0] as HTMLElement).offsetWidth + 16
    setPage(Math.min(list.length - 1, Math.round(el.scrollLeft / w)))
  }
  return (
    <div className="logs-wrap">
      <ul className="logs" ref={track} onScroll={onScroll} tabIndex={0} aria-label="Journal du jour, faire défiler">
        {list.map((t, i) => {
          const p = projectById(t.projectId)
          return (
            <li key={t.id} className="log">
              <div className="log-head">
                <span className="log-ic"><Icon name="sites" size={20} /></span>
                <div>
                  <p className="log-phase">{phaseName(t.phaseId)}</p>
                  <p className="acard-by">Chef de chantier - <u>{p.manager}</u></p>
                </div>
                <a className="log-site" href={`#/chantiers/${p.id}`}>{p.name} – {projectStatusLabel[p.status]}</a>
              </div>
              <div className="log-body">
                <div>
                  <a className="log-task" href={`#/taches/${t.id}`}>{t.name} : avancement passé à {t.progress} %</a>
                  <ul className="log-steps">{t.steps.map(([st, d]) => <li key={st}>-{d ? 'Fait : ' : 'À faire : '}{st}</li>)}</ul>
                  <p className="log-time muted small"><Icon name="clock" size={16} />{frDate(TODAY)} – {hours[i % 4]}</p>
                </div>
                <div className="photos" aria-hidden="true"><SitePhoto v={i} /><SitePhoto v={i + 1} /></div>
              </div>
            </li>
          )
        })}
      </ul>
      <div className="dots" role="tablist" aria-label="Pages du journal">
        {list.map((t, i) => <button key={t.id} type="button" role="tab" aria-selected={page === i} aria-label={`Carte ${i + 1}`} onClick={() => go(i)} />)}
      </div>
    </div>
  )
}

// Vignette « photo de chantier » dessinée (la référence montre des photos ; la maquette n'en a pas)
function SitePhoto({ v }: { v: number }) {
  const k = v % 3
  return (
    <svg className="photo" viewBox="0 0 80 80">
      <rect width="80" height="80" className="ph-sky" />
      {k === 0 && <><path d="M0 60L80 52V80H0z" className="ph-ground" /><path d="M10 62h44v-6H10z" className="ph-slab" /><path d="M58 58v-14h3v14M56 44h7" className="ph-line" /><circle cx="59.5" cy="41" r="2.6" className="ph-hat" /></>}
      {k === 1 && <><path d="M0 64h80v16H0z" className="ph-ground" /><path d="M14 64V22h34v42M14 36h34M14 50h34M26 22v42M37 22v42" className="ph-line" /><path d="M60 64V12M60 12h18M60 18l-8-6" className="ph-line" /><circle cx="22" cy="58" r="2.6" className="ph-hat" /></>}
      {k === 2 && <><path d="M0 58c20-6 50-6 80 0v22H0z" className="ph-ground" /><path d="M8 58h30v-10H8z" className="ph-slab" /><path d="M46 58v-16h3v16M60 58v-16h3v16" className="ph-line" /><circle cx="47.5" cy="39" r="2.6" className="ph-hat" /><circle cx="61.5" cy="39" r="2.6" className="ph-hat" /></>}
    </svg>
  )
}
