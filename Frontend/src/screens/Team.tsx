// Équipe : ouvriers, fiche ouvrier, affectations, pointage, évaluations (workforce + evaluation).
import { useState } from 'react'
import { useMock } from '../mock/store'
import { canEdit } from '../mock/flow'
import {
  assignments, certifications, criteria, workerCriteria, teamCriteria, TODAY, LIVE, frDate, projectById, reviewNote, reviews, skillLabel, taskById, tasks, timesheets, workerById, workers,
  shortDate, type Assignment, type Review, type Skill, type Timesheet, type Worker,
} from '../mock/data'
import { endpoints } from '../config'
import { Avatar, Block, Btn, Data, DataTable, EditDrawer, EmptyState, FileList, FormPanel, Page, RowActions, Select, StatTiles, Stars, type Col, type Field } from '../ui/kit'
import type { Live } from '../ui/validate'
import { Faces, fr, Heat, Load, Phases, Radar, type Face } from '../ui/dither'
import { addDays, diffDays, monday, weekday } from '../mock/dates'
import { options } from './common'
import { Icon } from './Icons'

const who = (id: string) => <span className="who"><Avatar name={workerById(id).fullName} size={26} />{workerById(id).fullName}</span>
const face = (w: Worker): Face => ({ id: w.id, name: w.fullName, x: w.rate, y: w.score, text: `${w.fullName} : ${fr(w.score)} sur 5, ${fr(w.rate)} DT/h` })
const mean = (list: Worker[], f: (w: Worker) => number) => list.reduce((a, w) => a + f(w), 0) / (list.length || 1)
const day2 = ['Lun', 'Mar', 'Mer', 'Jeu', 'Ven', 'Sam', 'Dim']
const CriteriaGap = () => <p className="gap-note">La note d’un avis est la moyenne de ses cinq critères. Un avis donné sans détail compte sa note sur chaque critère.</p>
// échelle du nuage « note et taux » : celle de l'exemple, élargie si un taux réel en sort
const rateScale = (list: Worker[]) => { const top = Math.max(22, ...list.map((w) => w.rate)); return { min: Math.min(8, ...list.map((w) => Math.floor(w.rate / 2) * 2)), max: Math.ceil(top / 2) * 2, step: top > 40 ? 10 : 2, unit: ' DT' } }

/** Forces et faiblesses : les cinq critères de l'ouvrier, comparés à la moyenne de l'équipe. */
function Strengths({ id }: { id: string }) {
  const own = workerCriteria(id)
  if (!own) return <EmptyState text="Aucun avis pour le moment : les cinq critères apparaîtront ici." />
  return <Radar axes={criteria} values={own} compare={teamCriteria()} compareLabel="Moyenne de l’équipe" />
}

const workerFields = (w?: Worker): Field[] => [
  { label: 'Nom complet', name: 'fullName', required: true, minLength: 2, value: w?.fullName },
  { label: 'Taux horaire (DT)', name: 'hourlyRate', type: 'number', min: 0.01, max: 1000, step: 0.01, value: String(w?.rate ?? 12), required: true },
  { label: 'Compétences', name: 'skills', type: 'checks', options: options.skills, value: w?.skills.join(',') },
]

export function WorkersPage() {
  const { user, go, save } = useMock()
  const [skill, setSkill] = useState('')
  const [search, setSearch] = useState('')
  const [form, setForm] = useState(false)
  const rows = workers.filter((w) => (!skill || w.skills.includes(skill as Skill)) && w.fullName.toLocaleLowerCase('fr').includes(search.trim().toLocaleLowerCase('fr')))
  const rated = rows.filter((w) => w.reviews > 0)
  const cols: Col<Worker>[] = [
    { label: 'Ouvrier', head: true, cell: (w) => <span className="who"><Avatar name={w.fullName} size={26} />{w.fullName}</span> },
    { label: 'Compétences', cell: (w) => <span className="chips">{w.skills.map((s) => <span key={s} className="chip">{skillLabel[s]}</span>)}</span> },
    { label: 'Taux horaire', num: true, cell: (w) => `${fr(w.rate)} DT/h` },
    { label: 'Note', cell: (w) => (w.reviews ? <Stars value={w.score} /> : <span className="muted">Pas encore noté</span>) },
  ]
  const filters = <><input className="workforce-search" type="search" aria-label="Rechercher un ouvrier" placeholder="Rechercher un ouvrier" value={search} onChange={(e) => setSearch(e.target.value)} /><Select label="Compétence" icon="filter" value={skill} onChange={setSkill} options={[['', 'Toutes les compétences'], ...options.skills]} /></>
  const actions = user && canEdit(user.role, 'workers') && <Btn kind="primary" icon="plus" onClick={() => setForm(true)}>Nouvel ouvrier</Btn>
  return (
    <Page title="Ouvriers" filters={filters} actions={actions || undefined}>
      {rated.length > 0 && (
        <Block title="Note et taux horaire" info="Un clic ouvre la fiche de l’ouvrier. Seuls les ouvriers déjà notés apparaissent." tools={<p className="keys"><span><i className="key-zone" />Mieux noté que la moyenne, à un taux plus bas</span></p>}>
          <Data rows={5}><Faces points={rated.map(face)} x={rateScale(rated)} y={{ min: Math.min(3, Math.floor(Math.min(...rated.map((w) => w.score)))), max: 5, step: 0.5 }} xName="Taux horaire" yName="Note" zone={{ x: mean(rated, (w) => w.rate), y: mean(rated, (w) => w.score) }} onPick={(id) => go(`/equipe/ouvriers/${id}`)} /></Data>
        </Block>
      )}
      <Block title="Tous les ouvriers" flush><DataTable label="Ouvriers" cols={cols} rows={rows} rowTo={(w) => `/equipe/ouvriers/${w.id}`} empty="Aucun ouvrier ne correspond aux filtres." /></Block>
      <EditDrawer open={form} title="Nouvel ouvrier" onClose={() => setForm(false)} submit="Créer l’ouvrier" done="Ouvrier créé" fields={workerFields()} onSubmit={(v) => save('worker', v)} />
    </Page>
  )
}

export function WorkerPage({ id }: { id: string }) {
  const { user, save, remove, go } = useMock()
  const w = workerById(id)
  const [edit, setEdit] = useState(false), [review, setReview] = useState<Review | null>(null)
  const mine = reviews.filter((r) => r.workerId === w.id)
  const asg = assignments.filter((a) => a.workerId === w.id)
  const pm = Boolean(user && canEdit(user.role, 'worker')), rater = Boolean(user && canEdit(user.role, 'reviews'))
  const rCols: Col<Review>[] = [
    { label: 'Tâche', head: true, cell: (r) => taskById(r.taskId).name },
    { label: 'Note', cell: (r) => <Stars value={reviewNote(r)} /> },
    { label: 'Commentaire', cell: (r) => <span className="wrap">{r.comment}</span> },
    ...(rater ? [{ label: 'Actions', cell: (r: Review) => <RowActions name={`l’avis sur ${taskById(r.taskId).name}`} onEdit={() => setReview(r)} onDelete={() => remove('review', r.id, `l’avis sur « ${taskById(r.taskId).name} »`)} /> }] : []),
  ]
  const aCols: Col<Assignment>[] = [
    { label: 'Tâche', head: true, cell: (a) => taskById(a.taskId).name },
    { label: 'Du', cell: (a) => frDate(a.from) },
    { label: 'Au', cell: (a) => frDate(a.to) },
  ]
  if (!w.id) return <Page title="Ouvrier introuvable" back={{ to: '/equipe/ouvriers', label: 'Ouvriers' }}><EmptyState text="Cet ouvrier n’existe plus." action={<Btn to="/equipe/ouvriers" icon="team">Tous les ouvriers</Btn>} /></Page>
  const actions = pm && (
    <>
      <Btn icon="trash" kind="danger" onClick={async () => { if (await remove('worker', w.id, w.fullName)) go('/equipe/ouvriers') }}>Supprimer</Btn>
      <Btn icon="edit" onClick={() => setEdit(true)}>Modifier</Btn>
    </>
  )
  return (
    <Page title={w.fullName} back={{ to: '/equipe/ouvriers', label: 'Ouvriers' }} actions={actions || undefined} readOnly={rater ? 'Lecture seule pour la fiche de l’ouvrier. Les avis, eux, se modifient et se suppriment ici.' : undefined} lead={(
      <div className="project-head">
        <Avatar name={w.fullName} size={44} />
        <span className="chips">{w.skills.map((s) => <span key={s} className="chip">{skillLabel[s]}</span>)}</span>
        {w.phone && <span className="muted"><Icon name="phone" size={15} />{w.phone}</span>}
      </div>
    )}>
      <StatTiles items={[
        { label: 'Note moyenne', value: w.reviews ? w.score.toLocaleString('fr-FR', { minimumFractionDigits: 1 }) : '—', icon: 'reviews', ring: w.score / 5, note: w.reviews ? 'Sur 5' : 'Pas encore noté' },
        { label: 'Avis', value: String(w.reviews), icon: 'doc', note: 'Toutes tâches' },
        { label: 'Taux horaire', value: `${fr(w.rate)} DT`, icon: 'budget', note: 'Par heure pointée' },
      ]} />
      <div className="grid-2">
        <Block title="Forces et faiblesses"><Data rows={6}><Strengths id={w.id} /></Data></Block>
        <div className="stacked">
          <Block title="Avis" flush>
            <DataTable label="Avis" cols={rCols} rows={mine} empty="Aucun avis pour cet ouvrier." />
            {!LIVE && mine.length < w.reviews && <p className="rows-more muted small">{mine.length} avis détaillé{mine.length > 1 ? 's' : ''} sur {w.reviews} : les autres ne font pas partie des données d’exemple.</p>}
          </Block>
          <Block title="Affectations" flush><DataTable label="Affectations" cols={aCols} rows={asg} empty="Aucune affectation." /></Block>
        </div>
      </div>
      {workerCriteria(w.id) && <CriteriaGap />}
      <Block title="Certifications"><FileList key={w.id} files={certifications[w.id] ?? []} canAdd={pm} path={(name) => endpoints.certifications(w.id, name)} /></Block>
      <EditDrawer open={edit} title={`Modifier ${w.fullName}`} onClose={() => setEdit(false)} fields={workerFields(w)} onSubmit={(v) => save('worker', v, w.id)} />
      <EditDrawer open={Boolean(review)} title="Modifier l’avis" onClose={() => setReview(null)} fields={review ? reviewFields(review).slice(2) : []} onSubmit={(v) => save('review', v, review!.id)} />
    </Page>
  )
}

const first = (name: string) => name.split(' ')[0]
/** Le chantier de la tâche borne les dates : rien avant son début ni après sa fin (le calendrier dit pourquoi). */
function siteWindow(taskId: string): Live {
  const t = taskById(taskId), p = projectById(t.projectId)
  if (!p.start || !p.end) return {}
  return {
    min: p.start, max: p.end,
    minWhy: `Avant le début du chantier ${p.short} (${frDate(p.start)})`, maxWhy: `Après la fin du chantier ${p.short} (${frDate(p.end)}) : repoussez d’abord la fin du chantier`,
    hint: `Chantier ${p.short} : du ${frDate(p.start)} au ${frDate(p.end)}. Tâche prévue jusqu’au ${frDate(t.due)}.`,
  }
}
/**
 * Affectation, en direct : dates dans le chantier de la tâche choisie ; jours où l'ouvrier choisi est déjà affecté ailleurs marqués
 * dans le calendrier et comptés sous le champ (deux tâches le même jour restent possibles, comme sur le graphique de charge).
 */
const assignmentLive = (a: Assignment | undefined, end: boolean) => (v: Record<string, string>): Live => {
  const others = assignments.filter((x) => x.workerId === v.workerId && x.id !== a?.id), who = first(workerById(v.workerId).fullName)
  const on = (day: string) => others.find((x) => x.from <= day && day <= x.to)
  // jours de la période déjà pris, comptés une fois même si deux autres affectations s'y recouvrent
  const clash = v.from && v.to ? others.filter((x) => x.from <= v.to && v.from <= x.to) : []
  const days = clash.length ? Array.from({ length: Math.min(diffDays(v.from, v.to), 730) + 1 }, (_, i) => addDays(v.from, i)).filter((day) => on(day)).length : 0
  const due = taskById(v.taskId).due
  const late = end && due && v.to > due ? `Après la fin prévue de la tâche (${frDate(due)}).` : ''
  return {
    ...siteWindow(v.taskId),
    note: (day) => { const hit = on(day); return hit ? `${who} est déjà sur « ${taskById(hit.taskId).name} » ce jour-là.` : undefined },
    warn: [end && days ? `${who} a déjà ${days} jour${days > 1 ? 's' : ''} pris sur cette période (${[...new Set(clash.map((x) => taskById(x.taskId).name))].join(', ')}).` : '', late].filter(Boolean).join(' ') || undefined,
  }
}
const assignmentFields = (a?: Assignment, taskId?: string | null): Field[] => [
  { label: 'Ouvrier', name: 'workerId', type: 'select', options: options.workers(), value: a?.workerId },
  { label: 'Tâche', name: 'taskId', type: 'select', options: options.tasks(!a), value: a?.taskId ?? taskId ?? undefined },
  { label: 'Du', name: 'from', type: 'date', value: a?.from ?? TODAY, required: true, endsWith: 'to', live: assignmentLive(a, false) },
  { label: 'Au', name: 'to', type: 'date', value: a?.to ?? addDays(TODAY, 10), required: true, startsWith: 'from', live: assignmentLive(a, true) },
]

export function AssignmentsPage() {
  const { user, go, query, save, remove } = useMock()
  const [edit, setEdit] = useState<Assignment | null>(null)
  const [worker, setWorker] = useState('')
  const visibleAssignments = assignments.filter((a) => !worker || a.workerId === worker)
  const pm = user && canEdit(user.role, 'assignments')
  const label = (a: Assignment) => `l’affectation de ${workerById(a.workerId).fullName}`
  // venu d'une fiche chantier (?chantier=…) : la première tâche ouverte de ce chantier est proposée, pas celle d'un autre
  const fromSite = tasks.find((t) => t.projectId === query.get('chantier') && t.status !== 'DONE')?.id
  const cols: Col<Assignment>[] = [
    { label: 'Ouvrier', head: true, cell: (a) => who(a.workerId) },
    { label: 'Tâche', cell: (a) => taskById(a.taskId).name },
    { label: 'Du', cell: (a) => frDate(a.from) },
    { label: 'Au', cell: (a) => frDate(a.to) },
    ...(pm ? [{ label: 'Actions', cell: (a: Assignment) => <RowActions name={label(a)} onEdit={() => setEdit(a)} onDelete={() => remove('assignment', a.id, `l’affectation de ${workerById(a.workerId).fullName} sur « ${taskById(a.taskId).name} » (du ${frDate(a.from)} au ${frDate(a.to)})`)} /> }] : []),
  ]
  // charge : tâches ouvertes de chaque ouvrier, jour après jour, sur quatre semaines ; une tâche en retard court jusqu'à aujourd'hui
  const from = monday(TODAY), span = Array.from({ length: 28 }, (_, i) => addDays(from, i))
  const load = workers.filter((w) => !worker || w.id === worker).map((w) => {
    const mine = assignments.filter((a) => a.workerId === w.id && taskById(a.taskId).status !== 'DONE')
    const days = span.map((d) => mine.filter((a) => a.from <= d && (a.to >= d || (a.to < TODAY && d <= TODAY))).length), twice = days.filter((n) => n > 1).length
    return { id: w.id, name: w.fullName, days, text: `${w.fullName} : ${days.filter(Boolean).length} jours pris sur 28${twice ? `, dont ${twice} avec deux tâches à la fois` : ''}` }
  }).sort((a, b) => b.days.reduce((x, y) => x + y, 0) - a.days.reduce((x, y) => x + y, 0))
  return (
    <Page title="Affectations" filters={<Select label="Ouvrier" icon="filter" value={worker} onChange={setWorker} options={[['', 'Tous les ouvriers'], ...workers.map((w): [string, string] => [w.id, w.fullName])]} />}>
      {pm ? (
        <Block title="Affecter un ouvrier">
          <FormPanel cols={4} submit="Affecter" done="Ouvrier affecté" fields={assignmentFields(undefined, query.get('tache') ?? fromSite)} onSubmit={(v) => save('assignment', v)} />
        </Block>
      ) : null}
      {load.length > 0 && (
        <Block title="Charge des quatre prochaines semaines" info="Une tâche par jour = demi-hauteur ; deux tâches le même jour = hauteur pleine." tools={<p className="keys"><span><i className="key-series" />Une tâche</span><span><i className="key-spark" />Deux tâches le même jour</span></p>} flush>
          <Data rows={8}><Load rows={load} weeks={[0, 7, 14, 21].map((n) => shortDate(addDays(from, n)))} /></Data>
        </Block>
      )}
      <Block title="Affectations" flush><DataTable label="Affectations" cols={cols} rows={visibleAssignments} rowTo={(a) => `/equipe/ouvriers/${a.workerId}`} empty="Aucune affectation ne correspond au filtre." /></Block>
      <EditDrawer open={Boolean(edit)} title="Modifier l’affectation" onClose={() => setEdit(null)} fields={edit ? assignmentFields(edit) : []} onSubmit={(v) => save('assignment', v, edit!.id)} />
    </Page>
  )
}

const timesheetFields = (t?: Timesheet, taskId?: string | null): Field[] => [
  { label: 'Ouvrier', name: 'workerId', type: 'select', options: options.workers(), value: t?.workerId },
  { label: 'Tâche', name: 'taskId', type: 'select', options: options.tasks(!t), value: t?.taskId ?? taskId ?? undefined },
  { label: 'Date', name: 'date', type: 'date', max: TODAY, value: t?.date ?? TODAY, required: true, live: (v) => {
    // pointage, en direct : dans le chantier de la tâche, jusqu'à aujourd'hui ; jours déjà pointés par cet ouvrier sur cette tâche marqués
    const same = timesheets.filter((x) => x.workerId === v.workerId && x.taskId === v.taskId && x.id !== t?.id), who = first(workerById(v.workerId).fullName)
    const done = (day: string) => same.find((x) => x.date === day)
    const planned = assignments.some((x) => x.workerId === v.workerId && x.taskId === v.taskId && x.from <= v.date && v.date <= x.to)
    const hit = done(v.date)
    return {
      ...siteWindow(v.taskId), maxWhy: 'Un pointage ne se fait pas à l’avance, ni après la fin du chantier',
      note: (day) => { const x = done(day); return x ? `${who} a déjà ${x.hours.toLocaleString('fr-FR')} h pointées ce jour-là sur cette tâche.` : undefined },
      // refus, côté maquette seulement (décision du 19/12) ; un pointage déjà enregistré reste modifiable même si l'affectation a changé depuis
      refuse: hit ? `${who} a déjà ${hit.hours.toLocaleString('fr-FR')} h pointées ce jour-là sur cette tâche : corrigez cette ligne dans « Heures pointées ».`
        : !t && !planned && v.workerId && v.taskId && v.date ? `${who} n’est pas affecté à cette tâche ce jour-là : l’affectation se demande au chef de projet.` : undefined,
    }
  } },
  { label: 'Heures', name: 'hours', type: 'number', min: 0.25, max: 24, step: 0.25, value: String(t?.hours ?? 8), required: true },
]

export function TimesheetsPage() {
  const { user, query, save, remove } = useMock()
  const [edit, setEdit] = useState<Timesheet | null>(null)
  const site = user && canEdit(user.role, 'timesheets'), [all, setAll] = useState(false)
  const [worker, setWorker] = useState('')
  const visibleTimesheets = timesheets.filter((t) => !worker || t.workerId === worker)
  const totalHours = visibleTimesheets.reduce((sum, t) => sum + t.hours, 0)
  const cols: Col<Timesheet>[] = [
    { label: 'Date', cell: (t) => frDate(t.date) },
    { label: 'Ouvrier', head: true, cell: (t) => who(t.workerId) },
    { label: 'Tâche', cell: (t) => taskById(t.taskId).name },
    { label: 'Heures', num: true, cell: (t) => `${t.hours.toLocaleString('fr-FR')} h` },
    ...(site ? [{ label: 'Actions', cell: (t: Timesheet) => <RowActions name={`le pointage de ${workerById(t.workerId).fullName} du ${frDate(t.date)}`} onEdit={() => setEdit(t)} onDelete={() => remove('timesheet', t.id, `le pointage de ${workerById(t.workerId).fullName} du ${frDate(t.date)} sur « ${taskById(t.taskId).name} » (${t.hours.toLocaleString('fr-FR')} h)`)} /> }] : []),
  ]
  const from = addDays(TODAY, -15), dates = Array.from({ length: 16 }, (_, i) => addDays(from, i)) // seize jours qui finissent aujourd'hui
  const heat = workers.map((w) => ({ id: w.id, name: w.fullName, hours: dates.map((d) => visibleTimesheets.filter((t) => t.workerId === w.id && t.date === d).reduce((a, t) => a + t.hours, 0)) })).filter((r) => r.hours.some(Boolean))
  return (
    <Page title="Pointage" filters={<Select label="Ouvrier" icon="filter" value={worker} onChange={(v) => { setWorker(v); setAll(false) }} options={[['', 'Tous les ouvriers'], ...workers.map((w): [string, string] => [w.id, w.fullName])]} />}>
      {site ? (
        <Block title="Pointer des heures">
          <FormPanel cols={4} submit="Pointer" done="Heures pointées" fields={timesheetFields(undefined, query.get('tache'))} onSubmit={(v) => save('timesheet', v)} />
          <p className="gap-note">Chaque pointage ajoute son coût de main-d’œuvre au budget du chantier (heures × taux horaire). Corriger ou supprimer un pointage ne corrige pas ce coût : prévenez le chef de projet, qui le rectifie dans le budget du chantier.</p>
        </Block>
      ) : null}
      {heat.length > 0 && (
        <Block title="Heures par ouvrier et par jour" tools={<p className="keys"><span><i className="key-series" />Jusqu’à 8 h</span><span><i className="key-spark" />Au-delà de 8 h</span></p>} flush>
          <Data rows={8}><Heat rows={heat} limit={8} days={dates.map((d) => ({ key: d, top: day2[weekday(d)], n: String(Number(d.slice(8))), off: weekday(d) === 6, today: d === TODAY }))} /></Data>
        </Block>
      )}
      <Block title="Heures pointées" flush>
        <p className="rows-more muted">Total du filtre : {totalHours.toLocaleString('fr-FR')} h</p>
        <DataTable label="Heures pointées" cols={cols} rows={all ? visibleTimesheets : visibleTimesheets.slice(0, 8)} empty="Aucun pointage ne correspond au filtre." />
        {!all && visibleTimesheets.length > 8 && <p className="rows-more"><Btn small onClick={() => setAll(true)}>Voir les {visibleTimesheets.length} pointages</Btn></p>}
      </Block>
      <EditDrawer open={Boolean(edit)} title="Modifier le pointage" onClose={() => setEdit(null)} fields={edit ? timesheetFields(edit) : []} onSubmit={(v) => save('timesheet', v, edit!.id)} />
    </Page>
  )
}

const reviewFields = (r?: Review, taskId?: string | null): Field[] => [
  { label: 'Ouvrier', name: 'workerId', type: 'select', options: options.workers(), value: r?.workerId },
  { label: 'Tâche', name: 'taskId', type: 'select', options: options.tasks(), value: r?.taskId ?? taskId ?? undefined },
  ...criteria.map((c, i): Field => ({ label: c, group: 'Note de 1 à 5 par critère (la note de l’avis est leur moyenne)', name: `c${i}`, type: 'number', min: 1, max: 5, step: 1, value: String(r?.criteria?.[i] ?? r?.score ?? 4), required: true })),
  { label: 'Commentaire', name: 'comment', type: 'textarea', value: r?.comment },
]

export function ReviewsPage() {
  const { user, go, query, save, remove } = useMock()
  const site = user && canEdit(user.role, 'reviews')
  const rated = workers.filter((w) => w.reviews > 0)
  const [picked, setPick] = useState(''), [edit, setEdit] = useState<Review | null>(null)
  const pick = rated.some((w) => w.id === picked) ? picked : rated[0]?.id ?? ''
  const cols: Col<Worker>[] = [
    { label: 'Ouvrier', head: true, cell: (w) => <span className="who"><Avatar name={w.fullName} size={26} />{w.fullName}</span> },
    { label: 'Note', cell: (w) => <Stars value={w.score} /> },
    { label: 'Avis', num: true, cell: (w) => w.reviews },
  ]
  const rCols: Col<Review>[] = [
    { label: 'Date', cell: (r) => frDate(r.date) },
    { label: 'Ouvrier', head: true, cell: (r) => who(r.workerId) },
    { label: 'Tâche', cell: (r) => taskById(r.taskId).name },
    { label: 'Note', cell: (r) => <Stars value={reviewNote(r)} /> },
    { label: 'Commentaire', cell: (r) => <span className="wrap">{r.comment}</span> },
    ...(site ? [{ label: 'Actions', cell: (r: Review) => <RowActions name={`l’avis sur ${workerById(r.workerId).fullName}`} onEdit={() => setEdit(r)} onDelete={() => remove('review', r.id, `l’avis de ${workerById(r.workerId).fullName} sur « ${taskById(r.taskId).name} »`)} /> }] : []),
  ]
  const low = Math.min(3, Math.floor(Math.min(5, ...rated.map((w) => w.score))))
  return (
    <Page title="Évaluations">
      {site ? (
        <Block title="Noter un ouvrier">
          <FormPanel cols={3} submit="Noter" done="Note enregistrée, moyenne mise à jour" fields={reviewFields(undefined, query.get('tache'))} onSubmit={(v) => save('review', v)} />
          <p className="gap-note">Un ouvrier ne reçoit qu’un avis par tâche : pour changer une note déjà donnée, modifiez-la dans la liste des avis.</p>
        </Block>
      ) : null}
      {rated.length > 0 && (
        <div className="grid-2 even">
          <Block title="Répartition des notes" info="Un visage par ouvrier noté ; un clic affiche son profil à côté."><Data rows={5}><Faces points={rated.map((w) => ({ ...face(w), x: w.score }))} x={{ min: low, max: 5, step: 0.5 }} xName="Note moyenne sur 5" height={326} avg={mean(rated, (w) => w.score)} picked={pick} onPick={setPick} /></Data></Block>
          <Block title={workerById(pick).fullName} link={{ to: `/equipe/ouvriers/${pick}`, label: 'Voir la fiche' }}><Data rows={6}><Strengths key={pick} id={pick} /></Data></Block>
        </div>
      )}
      {pick && workerCriteria(pick) && <CriteriaGap />}
      <Block title="Notes moyennes" flush><DataTable label="Notes moyennes" cols={cols} rows={[...rated].sort((a, b) => b.score - a.score)} rowTo={(w) => `/equipe/ouvriers/${w.id}`} empty="Aucun ouvrier noté pour le moment." /></Block>
      <Block title="Avis donnés" flush><DataTable label="Avis donnés" cols={rCols} rows={reviews} empty="Aucun avis pour le moment." /></Block>
      <EditDrawer open={Boolean(edit)} title="Modifier l’avis" onClose={() => setEdit(null)} fields={edit ? reviewFields(edit).slice(2) : []} onSubmit={(v) => save('review', v, edit!.id)} />
    </Page>
  )
}
