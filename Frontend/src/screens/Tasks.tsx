// Tâches : liste filtrée (tableau ou cartes BuildIQ) et fiche tâche dans un panneau superposé à la liste.
import { useEffect, useState } from 'react'
import { useMock } from '../mock/store'
import { can, canEdit } from '../mock/flow'
import { api } from '../api/http'
import { endpoints } from '../config'
import { assignments, frDate, phases, projectById, reviewNote, reviews, taskStatusLabel, tasks as allTasks, LIVE, TODAY, workerById, type Task, type TaskStatus } from '../mock/data'
import { addDays } from '../mock/dates'
import { Avatar, Block, Btn, Data, DataTable, Drawer, EditDrawer, FormPanel, Page, Select, Stars, type Col, type Field } from '../ui/kit'
import { options, TaskCard, TaskPill, TasksTable } from './common'
import { Kanban } from './Kanban'
import { Icon, type IconName } from './Icons'

const views: [View, IconName, string][] = [['board', 'kanban', 'Kanban'], ['table', 'list', 'Tableau'], ['cards', 'cards', 'Cartes']]
type View = 'board' | 'table' | 'cards'

/** Champs d'une tâche : création (phase à choisir, celles d'un chantier si on en vient) ou modification. */
export const taskFields = (t?: Task, projectId?: string): Field[] => [
  ...(t ? [] : [{ label: 'Phase', name: 'phaseId', type: 'select', options: options.phases(projectId) } as Field]),
  { label: 'Nom', name: 'name', value: t?.name, required: true, minLength: 2 },
  { label: 'Fin prévue', name: 'plannedEnd', type: 'date', value: t?.due ?? addDays(TODAY, 14), required: true, ...(t ? {} : { live: () => ({ min: TODAY, minWhy: 'Une tâche ne se crée pas avec une échéance déjà passée' }) }) }, // une tâche ne se crée pas déjà en retard (décision du 19/12) ; une tâche existante garde sa date
  { label: 'Compétence requise', name: 'requiredSkill', type: 'select', options: options.skills, value: t?.skill },
]

/**
 * Déplacer une tâche dans le kanban : la carte change de colonne tout de suite (le geste reste fluide), puis le statut part au service ;
 * s'il refuse, la carte revient et le refus s'affiche.
 */
/**
 * Avancement changé sans toucher au statut : le statut suit, pour ne pas laisser « à faire » une tâche commencée, « en cours » une tâche
 * à 100 %, ou « terminée » une tâche redescendue. Un statut choisi par la personne, ou « bloquée », n'est jamais remplacé.
 */
const follow = (t: Task, v: Record<string, string>) => {
  const p = Number(v.progress)
  if (v.status !== t.status || t.status === 'BLOCKED') return v
  return { ...v, status: p >= 100 ? 'DONE' : p > 0 && t.status === 'TODO' ? 'IN_PROGRESS' : p < 100 && t.status === 'DONE' ? 'IN_PROGRESS' : v.status }
}
export function useTaskMoves() {
  const { save, act } = useMock()
  const [moved, setMoved] = useState<Record<string, TaskStatus>>({})
  const forget = (id: string) => setMoved(({ [id]: _, ...rest }) => rest)
  return {
    apply: (list: Task[]) => list.map((t) => (moved[t.id] ? { ...t, status: moved[t.id] } : t)),
    onMove: (t: Task, to: TaskStatus) => {
      setMoved((m) => ({ ...m, [t.id]: to }))
      // terminer une tâche la met à 100 % : c'est aussi ce que fait le service planning
      act(() => save('task', { status: to, ...(to === 'DONE' ? { progress: '100' } : {}) }, t.id), `${t.name} : ${taskStatusLabel[to].toLowerCase()}`).finally(() => forget(t.id))
    },
  }
}

export function TasksPage({ openId }: { openId?: string }) {
  const { go, user, save } = useMock()
  const moves = useTaskMoves()
  const tasks = moves.apply(allTasks)
  const opened = tasks.find((t) => t.id === openId)
  const [project, setProject] = useState('')
  const [phase, setPhase] = useState('')
  const [status, setStatus] = useState('')
  const [view, setView] = useState<View>('board')
  const [form, setForm] = useState(false)
  const rows = tasks.filter((t) => (!project || t.projectId === project) && (!phase || t.phaseId === phase) && (!status || t.status === status))
  const writer = Boolean(user && canEdit(user.role, 'tasks'))
  const filters = (
    <>
      <Select label="Chantier" icon="sites" value={project} onChange={(v) => { setProject(v); setPhase('') }} options={[['', 'Tous les chantiers'], ...options.projects()]} />
      <Select label="Phase" icon="layers" value={phase} onChange={setPhase} options={[['', 'Toutes les phases'], ...options.phases(project || undefined)]} />
      {view !== 'board' && <Select label="Statut" icon="eye" value={status} onChange={setStatus} options={[['', 'Tous les statuts'], ...options.taskStatus]} />}
      <div className="toggle toggle-text" role="group" aria-label="Affichage">
        {views.map(([v, icon, label]) => <button key={v} type="button" aria-pressed={view === v} onClick={() => { setView(v); if (v === 'board') setStatus('') }}><Icon name={icon} size={16} />{label}</button>)}
      </div>
    </>
  )
  const actions = writer && phases.length > 0 && <Btn kind="primary" icon="plus" onClick={() => setForm(true)}>Nouvelle tâche</Btn>
  return (
    <Page title="Tâches" filters={filters} actions={actions || undefined}>
      {view === 'board' && <Kanban rows={rows} canMove={writer} canOpen={Boolean(user && can(user.role, 'task'))} onMove={moves.onMove} />}
      {view === 'board' ? null : view === 'table'
        ? <Block flush><TasksTable rows={rows} /></Block>
        : <Data rows={6}><div className="tcards">{rows.map((t) => <TaskCard key={t.id} t={t} />)}</div></Data>}
      <Drawer open={Boolean(opened)} title={opened?.name ?? ''} onClose={() => go('/taches')}>
        {opened && <TaskDetail key={opened.id + opened.status + opened.progress} t={opened} />}
      </Drawer>
      <EditDrawer open={form} title="Nouvelle tâche" onClose={() => setForm(false)} submit="Créer la tâche" done="Tâche créée" fields={taskFields(undefined, project || undefined)} onSubmit={(v) => save('task', v)}>
        {user?.role !== 'PROJECT_MANAGER' && <p className="gap-note">Une erreur de saisie se corrige ou se supprime pendant 15 minutes après la création, depuis la fiche de la tâche. Ensuite, la suppression revient au chef de projet.</p>}
      </EditDrawer>
    </Page>
  )
}

function TaskDetail({ t }: { t: Task }) {
  const { user, go, save, remove, grace, toast } = useMock()
  const [more, setMore] = useState(false)
  const site = user?.role === 'SITE_MANAGER'
  const pm = user?.role === 'PROJECT_MANAGER'
  // délai de grâce de l'auteur, en minutes. Compte réel : l'auteur et l'heure viennent du service (planning les garde et applique la règle),
  // le délai tient donc depuis un autre poste. Exemples, ou service resté à l'ancienne version : ce que ce navigateur a retenu.
  const [served, setServed] = useState<number | null>(null)
  useEffect(() => {
    if (!LIVE || !site) return
    let on = true
    api<{ createdBy: string; createdAt: string }>('GET', endpoints.taskOrigin(t.id))
      .then((o) => { if (on) setServed(o.createdBy === user?.keycloakId ? Math.max(0, Math.ceil(15 - (Date.now() - Date.parse(o.createdAt)) / 60000)) : 0) })
      .catch(() => { /* pas d'origine connue : on garde ce que le navigateur a retenu, le service tranche à la suppression */ })
    return () => { on = false }
  }, [t.id, site, user?.keycloakId])
  const left = served ?? grace('task', t.id)
  const edit = user && canEdit(user.role, 'task')
  const rows = assignments.filter((a) => a.taskId === t.id)
  const cols: Col<(typeof rows)[number]>[] = [
    { label: 'Ouvrier', head: true, cell: (a) => <span className="who"><Avatar name={workerById(a.workerId).fullName} size={24} />{workerById(a.workerId).fullName}</span> },
    { label: 'Du', cell: (a) => frDate(a.from) },
    { label: 'Au', cell: (a) => frDate(a.to) },
    { label: 'Note', cell: (a) => (workerById(a.workerId).reviews ? <Stars value={workerById(a.workerId).score} /> : <span className="muted">—</span>) },
  ]
  return (
    <div className="detail">
      <p className="detail-meta"><TaskPill s={t.status} /><span className="muted">{projectById(t.projectId).name} · fin prévue {frDate(t.due)}</span></p>
      <div className="detail-actions">
        {site && <Btn small icon="clock" to={`/equipe/pointage?tache=${t.id}`}>Pointer des heures</Btn>}
        {site && <Btn small icon="warning" to="/materiaux/penuries">Signaler un manque</Btn>}
        {site && <Btn small icon="reviews" to={`/equipe/evaluations?tache=${t.id}`}>Noter un ouvrier</Btn>}
        {pm && <Btn small icon="assign" to={`/equipe/affectations?tache=${t.id}`}>Affecter un ouvrier</Btn>}
        {(pm || left > 0) && <Btn small icon="edit" onClick={() => setMore((m) => !m)}>{more ? 'Fermer la modification' : 'Modifier la tâche'}</Btn>}
        {(pm || left > 0) && <Btn small icon="trash" kind="danger" onClick={async () => { if (!pm && !left) { toast('Le délai de 15 minutes est passé : la suppression revient au chef de projet.', true); return } if (await remove('task', t.id, t.name)) go('/taches') }}>Supprimer</Btn>}
      </div>
      {!pm && left > 0 && <p className="gap-note">Vous venez de créer cette tâche : une erreur de saisie se corrige ou se supprime encore pendant {left} min. Ensuite, la suppression revient au chef de projet.</p>}
      {more && (
        <>
          <h3 className="detail-h">Nom, échéance, compétence</h3>
          <FormPanel cols={1} keep submit="Enregistrer" done="Tâche modifiée" fields={taskFields(t)} onSubmit={(v) => save('task', v, t.id)} onDone={() => setMore(false)} />
        </>
      )}
      <h3 className="detail-h">Avancement</h3>
      {edit ? (
        <FormPanel
          cols={1} keep submit="Enregistrer" done="Avancement enregistré" onSubmit={(v) => save('task', follow(t, v), t.id)}
          fields={[
            { label: 'Avancement (0 à 100)', name: 'progress', type: 'range', value: String(t.progress) },
            { label: 'Statut', name: 'status', type: 'select', value: t.status, options: options.taskStatus },
          ]}
        />
      ) : <p>{t.progress} % · {taskStatusLabel[t.status]}</p>}
      <h3 className="detail-h">Ouvriers affectés</h3>
      <DataTable label="Ouvriers affectés" cols={cols} rows={rows} rowTo={(a) => `/equipe/ouvriers/${a.workerId}`} empty="Aucun ouvrier affecté à cette tâche." />
      {reviews.some((r) => r.taskId === t.id) && (
        <>
          <h3 className="detail-h">Notes déjà données</h3>
          <ul className="notes">{reviews.filter((r) => r.taskId === t.id).map((r) => <li key={r.id}>{workerById(r.workerId).fullName} : {reviewNote(r).toLocaleString('fr-FR')}/5{r.comment && `, ${r.comment}`}</li>)}</ul>
        </>
      )}
    </div>
  )
}
