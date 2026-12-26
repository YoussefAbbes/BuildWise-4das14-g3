// Chantiers : liste, nouveau chantier (trois étapes sur une page), fiche chantier.
import { useState } from 'react'
import { useMock } from '../mock/store'
import { canEdit, canRead, type Res } from '../mock/flow'
import {
  count,
  budgetLines, categoryLabel, elapsed, frDate, mdt, orders, phases, projectById, projects, projectStatusLabel, skillLabel, stock, tasks, tnd, TODAY,
  type Phase, type Project, type Skill,
} from '../mock/data'
import { addDays, addMonths } from '../mock/dates'
import { ApiError } from '../api/http'
import { check } from '../ui/validate'
import { DatePicker } from '../ui/DatePicker'
import { Block, Btn, Data, DataTable, Drawer, EditDrawer, EmptyState, FormPanel, Page, Progress, RowActions, Select, StatTiles, useLeaveGuard, type Col, type Stat, type Field } from '../ui/kit'
import { costCurve, options, ProjectPill, ProjectsTable, StockTable, TasksTable, TimeVsDone } from './common'
import { taskFields } from './Tasks'
import { CostLine, Phases } from '../ui/dither'
import { Icon } from './Icons'
import { PxSelect } from '@/components/ui/px-select'


export function ProjectsPage() {
  const { user, settings } = useMock()
  const [status, setStatus] = useState('')
  const [city, setCity] = useState('')
  const [view, setView] = useState<'table' | 'cards'>(settings.version === 'B' ? 'cards' : 'table')
  const cities = [...new Set(projects.map((p) => p.city).filter(Boolean))]
  const rows = projects.filter((p) => (!status || p.status === status) && (!city || p.city === city))
  const filters = (
    <>
      <Select label="Statut" icon="filter" value={status} onChange={setStatus} options={[['', 'Tous les statuts'], ...(Object.entries(projectStatusLabel) as [string, string][])]} />
      <Select label="Ville" icon="pin" value={city} onChange={setCity} options={[['', 'Toutes les villes'], ...cities.map((c): [string, string] => [c, c])]} />
      <ViewToggle view={view} setView={setView} />
    </>
  )
  const actions = user && canEdit(user.role, 'projects') && <Btn kind="primary" icon="plus" to="/chantiers/nouveau">Nouveau chantier</Btn>
  return (
    <Page title="Chantiers" filters={filters} actions={actions || undefined}>
      {view === 'table'
        ? <><TimeVsDone list={rows} /><Block title="Tous les chantiers" flush><ProjectsTable rows={rows} /></Block></>
        : <Data rows={6}><div className="pcards">{rows.map((p) => <ProjectCard key={p.id} id={p.id} />)}</div></Data>}
    </Page>
  )
}

export function ViewToggle({ view, setView }: { view: 'table' | 'cards'; setView: (v: 'table' | 'cards') => void }) {
  return (
    <div className="toggle" role="group" aria-label="Affichage">
      <button type="button" aria-pressed={view === 'table'} aria-label="Tableau" onClick={() => setView('table')}><Icon name="list" size={16} /></button>
      <button type="button" aria-pressed={view === 'cards'} aria-label="Cartes" onClick={() => setView('cards')}><Icon name="cards" size={16} /></button>
    </div>
  )
}

function ProjectCard({ id }: { id: string }) {
  const { user } = useMock()
  const sees = (r: Res) => Boolean(user && canRead(user.role, r))
  const p = projectById(id)
  const n = tasks.filter((t) => t.projectId === id)
  return (
    <a className="pcard" href={`#/chantiers/${p.id}`}>
      <span className="pcard-top"><strong>{p.name}</strong><ProjectPill s={p.status} /></span>
      <span className="muted"><Icon name="pin" size={14} />{p.address}</span>
      <Progress value={p.progress} />
      <span className="pcard-meta">
        {sees('budget') && <><span><small>Budget</small>{mdt(p.budget)}</span><span><small>Réel</small>{mdt(p.cost)}</span></>}
        {sees('tasks') && <span><small>Tâches</small>{n.length}</span>}
        <span><small>Fin prévue</small>{frDate(p.end)}</span>
      </span>
    </a>
  )
}

// ---------- Nouveau chantier : trois étapes sur une seule page ----------
const skills = Object.entries(skillLabel) as [Skill, string][]
const projectFields = (p?: Project): Field[] => [
  { label: 'Nom', name: 'name', value: p?.name, required: true, minLength: 2 },
  { label: 'Adresse (la ville en dernier)', name: 'address', value: p?.address, required: true, minLength: 2, maxLength: 200 },
  { label: 'Début', name: 'startDate', type: 'date', value: p?.start ?? TODAY, required: true, endsWith: 'endDate' },
  { label: 'Fin', name: 'endDate', type: 'date', value: p?.end ?? addMonths(TODAY, 12), required: true, startsWith: 'startDate' },
  ...(p ? [{ label: 'Statut', name: 'status', type: 'select', value: p.status, options: options.projectStatus } as Field] : []),
]
interface TaskRow { name: string; phase: number; due: string; skill: Skill }
export function ProjectWizard() {
  const { toast, go, save } = useMock()
  const [step, setStep] = useState(1), [busy, setBusy] = useState(false)
  const [pid, setPid] = useState(''), [phaseIds, setPhaseIds] = useState<string[]>([])
  const [phaseRows, setPhaseRows] = useState(['Fondations', 'Gros œuvre'])
  const [taskRows, setTaskRows] = useState<TaskRow[]>([{ name: 'Terrassement', phase: 0, due: addDays(TODAY, 30), skill: 'CRANE_OPERATOR' }])
  const steps = ['Le chantier', 'Les phases', 'Les tâches']
  useLeaveGuard(() => step > 1) // phases et tâches en cours de saisie : pas jetées sans prévenir par un rechargement
  const setTask = (i: number, patch: Partial<TaskRow>) => setTaskRows((r) => r.map((x, j) => (j === i ? { ...x, ...patch } : x)))
  // un appel par phase puis par tâche ; au premier refus on s'arrête, et ce qui est déjà créé reste
  async function run(work: () => Promise<void>) {
    setBusy(true)
    try { await work() } catch (e) { toast(e instanceof ApiError ? e.message : 'L’enregistrement a échoué.', true) } finally { setBusy(false) }
  }
  // contrôle de saisie des lignes (mêmes règles que les formulaires) : message sous la case, rien n'est envoyé tant qu'il en reste un
  const [phaseBad, setPhaseBad] = useState<string[]>([]), [taskBad, setTaskBad] = useState<{ name?: string; due?: string }[]>([])
  const nameRule = (v: string) => check({ label: 'Nom', name: 'name', required: true, minLength: 2 }, v)
  function phasesOk() {
    const seen = new Set<string>()
    const bad = phaseRows.map((n) => { const k = n.trim().toLowerCase(), m = nameRule(n) || (seen.has(k) ? 'Ce nom est déjà pris par une autre phase.' : ''); seen.add(k); return m })
    setPhaseBad(bad)
    return !bad.some(Boolean)
  }
  function tasksOk() {
    const bad = taskRows.map((t) => (t.name.trim() ? { name: nameRule(t.name), due: check({ label: 'Fin prévue', name: 'due', type: 'date', required: true, min: TODAY }, t.due) } : {}))
    setTaskBad(bad)
    return !bad.some((b) => b.name || b.due)
  }
  const savePhases = () => phasesOk() && run(async () => {
    const names = phaseRows.map((n) => n.trim()).filter(Boolean), ids: string[] = []
    for (const [i, name] of names.entries()) ids.push(await save('phase', { projectId: pid, name, position: String(i + 1) }))
    setPhaseRows(names); setPhaseIds(ids); setStep(3)
    toast(`${names.length} phase${names.length > 1 ? 's' : ''} créée${names.length > 1 ? 's' : ''}`)
  })
  const saveTasks = () => tasksOk() && run(async () => {
    const rows = taskRows.filter((t) => t.name.trim())
    for (const t of rows) await save('task', { phaseId: phaseIds[t.phase] ?? phaseIds[0], name: t.name.trim(), plannedEnd: t.due, requiredSkill: t.skill })
    toast(`Chantier créé avec ${phaseIds.length} phase${phaseIds.length > 1 ? 's' : ''} et ${rows.length} tâche${rows.length > 1 ? 's' : ''}`)
    go(`/chantiers/${pid}`)
  })
  return (
    <Page title="Nouveau chantier" back={{ to: '/chantiers', label: 'Chantiers' }}>
      <ol className="wizard-steps">
        {steps.map((s, i) => (
          <li key={s} className={step === i + 1 ? 'on' : step > i + 1 ? 'done' : undefined} aria-current={step === i + 1 ? 'step' : undefined}>
            <span className="ws-n">{step > i + 1 ? <Icon name="check" size={14} /> : i + 1}</span>{s}
          </li>
        ))}
      </ol>
      <p className="muted">Trois étapes sur une seule page. Quitter avant la fin conserve ce qui a déjà été créé : le chantier, puis ses phases, puis ses tâches.</p>

      <Block title="1. Le chantier" className={step === 1 ? '' : 'dim'}>
        {step === 1
          ? <FormPanel submit="Enregistrer et continuer" done="Chantier créé" fields={projectFields()} onSubmit={async (v) => { setPid(await save('project', v)); setStep(2) }} />
          : <p className="muted"><Icon name="check" size={15} /> {projectById(pid).name}, {projectById(pid).address}</p>}
      </Block>

      <Block title="2. Les phases" className={step === 2 ? '' : 'dim'}>
        <fieldset disabled={step !== 2 || busy} className="plain">
          <ul className="rows-edit">
            {phaseRows.map((p, i) => (
              <li key={i}>
                <span className="ws-n">{i + 1}</span>
                <span className="row-field">
                  <input aria-label={`Phase ${i + 1}`} value={p} aria-invalid={Boolean(phaseBad[i])} onChange={(e) => { setPhaseRows((r) => r.map((x, j) => (j === i ? e.target.value : x))); if (phaseBad[i]) setPhaseBad([]) }} />
                  {phaseBad[i] && <small className="field-err">{phaseBad[i]}</small>}
                </span>
                {phaseRows.length > 1 && step === 2 && <button type="button" className="icon-btn" aria-label={`Retirer la phase ${i + 1}`} title="Retirer" onClick={() => { setPhaseRows((r) => r.filter((_, j) => j !== i)); setPhaseBad([]) }}><Icon name="close" size={16} /></button>}
              </li>
            ))}
          </ul>
          <div className="form-foot">
            <Btn icon="plus" onClick={() => setPhaseRows((r) => [...r, `Phase ${r.length + 1}`])}>Ajouter une phase</Btn>
            <Btn kind="primary" icon="check" onClick={savePhases} disabled={busy || !phaseRows.some((p) => p.trim())}>Enregistrer et continuer</Btn>
          </div>
        </fieldset>
      </Block>

      <Block title="3. Les tâches" className={step === 3 ? '' : 'dim'}>
        <fieldset disabled={step !== 3 || busy} className="plain">
          <div className="table-wrap pop-out">
            <table>
              <thead><tr><th>Nom</th><th>Phase</th><th>Fin prévue</th><th>Compétence requise</th></tr></thead>
              <tbody>
                {taskRows.map((t, i) => (
                  <tr key={i}>
                    <td><input aria-label="Nom de la tâche" value={t.name} aria-invalid={Boolean(taskBad[i]?.name)} onChange={(e) => { setTask(i, { name: e.target.value }); if (taskBad.length) setTaskBad([]) }} />{taskBad[i]?.name && <small className="field-err">{taskBad[i].name}</small>}</td>
                    <td><PxSelect compact label="Phase" value={String(t.phase)} onValueChange={(v) => setTask(i, { phase: Number(v) })} options={phaseRows.map((p, k) => ({ value: String(k), label: p }))} /></td>
                    <td><DatePicker label="Fin prévue" value={t.due} min={TODAY} invalid={Boolean(taskBad[i]?.due)} onChange={(d) => { setTask(i, { due: d }); if (taskBad.length) setTaskBad([]) }} />{taskBad[i]?.due && <small className="field-err">{taskBad[i].due}</small>}</td>
                    <td><PxSelect compact label="Compétence requise" value={t.skill} onValueChange={(v) => setTask(i, { skill: v as Skill })} options={skills.map(([k, l]) => ({ value: k, label: l }))} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="form-foot">
            <Btn icon="plus" onClick={() => setTaskRows((r) => [...r, { name: '', phase: 0, due: addDays(TODAY, 30), skill: 'LABORER' }])}>Ajouter une tâche</Btn>
            <Btn kind="primary" icon="check" onClick={saveTasks} disabled={busy}>Créer le chantier</Btn>
          </div>
        </fieldset>
      </Block>
    </Page>
  )
}

// ---------- Fiche chantier ----------
export function ProjectPage({ id }: { id: string }) {
  const { user, save, remove, go, toast } = useMock()
  const p = projectById(id)
  const [edit, setEdit] = useState(false), [phasesOpen, setPhasesOpen] = useState(false), [phaseEdit, setPhaseEdit] = useState<Phase | null>(null), [taskForm, setTaskForm] = useState(false)
  const pm = user && canEdit(user.role, 'project')
  // un bloc dont le rôle ne lit pas les données n'est pas montré (vide, il passerait pour « rien à signaler »)
  const sees = (r: Res) => Boolean(user && canRead(user.role, r))
  const list = tasks.filter((t) => t.projectId === p.id)
  const own = phases.filter((ph) => ph.projectId === p.id)
  const lines = budgetLines.filter((b) => b.projectId === p.id)
  const blocked = list.filter((t) => t.status === 'BLOCKED').length, done = list.filter((t) => t.status === 'DONE').length
  const steps = own.map((ph) => { const in_ = list.filter((t) => t.phaseId === ph.id); return { label: ph.name, value: in_.length ? Math.round(in_.reduce((a, t) => a + t.progress, 0) / in_.length) : null } })
  const cost = costCurve(p)
  // Le service planning supprime le chantier avec ses phases et ses tâches, mais rien ne prévient les services budget et matériaux :
  // leurs lignes resteraient sans chantier, invisibles, et bloqueraient ensuite la suppression d'un matériau. On les fait retirer d'abord.
  async function drop() {
    const left = [count(lines.length, 'poste') + ' de budget', count(stock.filter((s) => s.projectId === p.id).length, 'ligne') + ' de stock', count(orders.filter((o) => o.projectId === p.id).length, 'commande')].filter((x) => !x.startsWith('0 '))
    if (left.length) { toast(`${p.name} a encore ${left.join(', ')} : supprimez-les d’abord, ils resteraient sans chantier.`, true); return }
    const inside = [count(own.length, 'phase'), count(list.length, 'tâche')].filter((x) => !x.startsWith('0 ')).join(' et ')
    if (await remove('project', p.id, p.name, list.length ? `${inside} ${own.length + list.length > 1 ? 'seront supprimées' : 'sera supprimée'} avec lui, ainsi que les affectations et les heures pointées. ` : '')) go('/chantiers')
  }
  if (!p.id) return <Page title="Chantier introuvable" back={{ to: '/chantiers', label: 'Chantiers' }}><EmptyState text="Ce chantier n’existe plus." action={<Btn to="/chantiers" icon="sites">Tous les chantiers</Btn>} /></Page>
  const actions = pm && (
    <>
      <Btn icon="trash" kind="danger" onClick={drop}>Supprimer</Btn>
      <Btn icon="edit" onClick={() => setEdit(true)}>Modifier</Btn>
      <Btn icon="assign" to={`/equipe/affectations?chantier=${p.id}`}>Affecter un ouvrier</Btn>
      <Btn kind="primary" icon="budget" to={`/budget?chantier=${p.id}`}>Fixer le budget</Btn>
    </>
  )
  const phaseCols: Col<Phase>[] = [
    { label: 'N°', num: true, cell: (ph) => ph.position },
    { label: 'Phase', head: true, cell: (ph) => ph.name },
    { label: 'Tâches', num: true, cell: (ph) => list.filter((t) => t.phaseId === ph.id).length },
    { label: 'Actions', cell: (ph) => <RowActions name={`la phase ${ph.name}`} onEdit={() => setPhaseEdit(ph)} onDelete={() => { const n = list.filter((t) => t.phaseId === ph.id).length; return remove('phase', ph.id, `la phase ${ph.name}`, n ? `Ses ${count(n, 'tâche')} seront supprimées avec elle. ` : '') }} /> },
  ]
  /** Deux phases du même nom ne se distinguent plus dans les listes : refus, sous le champ. */
  const samePhase = (name: string, but?: string) => {
    if (own.some((x) => x.id !== but && x.name.trim().toLowerCase() === name.trim().toLowerCase())) throw new ApiError(400, 'Phase non enregistrée.', { name: 'Ce chantier a déjà une phase de ce nom.' })
  }
  const phaseFields = (ph?: Phase): Field[] => [
    { label: 'Nom de la phase', name: 'name', value: ph?.name, required: true, minLength: 2 },
    { label: 'Position', name: 'position', type: 'number', min: 1, max: 99, step: 1, value: String(ph?.position ?? own.length + 1), required: true },
  ]
  const lineCols: Col<(typeof lines)[number]>[] = [
    { label: 'Poste', head: true, cell: (b) => categoryLabel[b.category] },
    { label: 'Budget', num: true, cell: (b) => tnd(b.amount) },
    { label: 'Réel', num: true, cell: (b) => tnd(b.actual) },
    { label: 'Consommé', cell: (b) => <Progress value={b.amount ? Math.round((b.actual / b.amount) * 100) : 0} /> },
  ]
  return (
    <Page title={p.name} back={{ to: '/chantiers', label: 'Chantiers' }} actions={actions || undefined} lead={(
      <div className="project-head">
        <ProjectPill s={p.status} />
        <span className="muted"><Icon name="pin" size={15} />{p.address}</span>
        <span className="muted"><Icon name="calendar" size={15} />{frDate(p.start)} → {frDate(p.end)}</span>
        {p.manager && <span className="muted"><Icon name="user" size={15} />Chef de chantier : {p.manager}</span>}
      </div>
    )}>
      <StatTiles items={([
        { label: 'Avancement', value: `${p.progress} %`, icon: 'chartLine', ring: p.progress / 100, note: 'Temps écoulé', delta: `${elapsed(p)} %`, down: elapsed(p) > p.progress },
        { label: 'Tâches', value: String(list.length), icon: 'tasks', note: `${done} terminée${done > 1 ? 's' : ''}` },
        { label: 'Bloquées', value: String(blocked), icon: 'warning', tone: blocked ? 'spark' : undefined, note: blocked ? 'Voir les pénuries' : 'Rien ne bloque' },
        { label: 'Coût réel / budget', value: p.budget ? `${Math.round((p.cost / p.budget) * 100)} %` : '—', icon: 'budget', ring: p.budget ? p.cost / p.budget : 0, note: p.budget ? `${mdt(p.cost)} sur ${mdt(p.budget)}` : 'Budget à fixer' },
      ] satisfies Stat[]).filter((x) => (x.label === 'Tâches' || x.label === 'Bloquées' ? sees('tasks') : x.label === 'Coût réel / budget' ? sees('budget') : true))} />
      {/* toujours les deux blocs côte à côte, comme en v5.3 : celui qui n'a pas encore de données le dit */}
      <div className="grid-2 even">
        {sees('tasks') && <Block title="Avancement par phase" info="Moyenne des tâches de chaque phase."><Data rows={5}>{steps.length > 0 ? <Phases key={p.id} items={steps} /> : <EmptyState text="Aucune phase pour le moment." />}</Data></Block>}
        {sees('budget') && <Block title="Dépense cumulée" info="Projection = coût réel divisé par l’avancement." link={{ to: `/budget?chantier=${p.id}`, label: 'Budget' }}><Data rows={5}>{cost ? <CostLine key={p.id} {...cost} format={mdt} /> : <EmptyState text={p.budget ? 'Aucun coût enregistré pour le moment : la courbe démarre au premier.' : 'Aucun budget fixé : la courbe de dépense apparaîtra ici.'} />}</Data></Block>}
      </div>
      {sees('tasks') && (
      <Block title="Phases et tâches" link={{ to: '/taches', label: 'Toutes les tâches' }} flush
        tools={pm ? <><Btn small icon="layers" onClick={() => setPhasesOpen(true)}>Gérer les phases</Btn>{own.length > 0 && <Btn small icon="plus" onClick={() => setTaskForm(true)}>Nouvelle tâche</Btn>}</> : undefined}>
        <div className="phase-chips">{own.map((ph) => <span key={ph.id} className="chip">{ph.position}. {ph.name}</span>)}</div>
        <TasksTable rows={list} withProject={false} />
      </Block>
      )}
      <div className="grid-2">
        {sees('stock') && <Block title="Stock du chantier" link={{ to: '/materiaux/stock' }} flush><StockTable rows={stock.filter((s) => s.projectId === p.id)} withProject={false} /></Block>}
        {sees('budget') && (
        <Block title="Budget par poste" link={{ to: `/budget?chantier=${p.id}` }} flush>
          <DataTable label="Budget par poste" cols={lineCols} rows={lines} empty="Aucun poste budgétaire : fixez le budget." />
        </Block>
        )}
      </div>
      <EditDrawer open={edit} title={`Modifier ${p.name}`} onClose={() => setEdit(false)} done="Chantier modifié" fields={projectFields(p)} onSubmit={(_, changed) => save('project', changed, p.id)} />
      <EditDrawer open={taskForm} title="Nouvelle tâche" onClose={() => setTaskForm(false)} submit="Créer la tâche" done="Tâche créée" fields={taskFields(undefined, p.id)} onSubmit={(v) => save('task', v)} />
      <Drawer open={phasesOpen} title={phaseEdit ? `Phase : ${phaseEdit.name}` : `Phases de ${p.name}`} onClose={() => { setPhasesOpen(false); setPhaseEdit(null) }}>
        {phaseEdit ? (
          <>
            <FormPanel cols={1} keep submit="Enregistrer" done="Phase modifiée" fields={phaseFields(phaseEdit)} onSubmit={(v, changed) => { samePhase(v.name, phaseEdit.id); return save('phase', changed, phaseEdit.id) }} onDone={() => setPhaseEdit(null)} />
            <p className="rows-more"><Btn small icon="arrowLeft" onClick={() => setPhaseEdit(null)}>Retour aux phases</Btn></p>
          </>
        ) : (
          <div className="detail">
            <DataTable label="Phases" cols={phaseCols} rows={own} empty="Aucune phase : ajoutez la première." />
            <h3 className="detail-h">Ajouter une phase</h3>
            <FormPanel cols={1} submit="Ajouter la phase" done="Phase ajoutée" fields={phaseFields()} onSubmit={(v) => { samePhase(v.name); return save('phase', { ...v, projectId: p.id }) }} />
            <p className="gap-note">Supprimer une phase supprime aussi ses tâches.</p>
          </div>
        )}
      </Drawer>
    </Page>
  )
}
