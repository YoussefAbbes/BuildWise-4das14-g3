// Recherche (un appel, résultats groupés par type) et Alertes (service search).
import { useEffect, useRef, useState } from 'react'
import { useMock } from '../mock/store'
import {
  alertKindLabel, alerts, categoryLabel, costSourceLabel, frDate, LIVE, skillLabel, tasks, taskStatusLabel, tnd, workers,
  type AlertKind, type Category, type CostSource, type ProjectStatus, type Skill, type TaskStatus,
} from '../mock/data'
import { endpoints } from '../config'
import { api } from '../api/http'
import { canEdit, reach } from '../mock/flow'
import { Block, Btn, DataTable, EmptyState, Page, Select, Stars, type Col } from '../ui/kit'
import { AlertsByWeek, AlertsTable, ProjectPill, seesAlert } from './common'

type SearchProject = { id: string; name: string; status: ProjectStatus }
type SearchWorker = { id: string; fullName: string; skills: Skill[]; score?: number | null }
type SearchMaterial = { id: string; name: string }
type SearchAlert = { id: string; project: string; kind: AlertKind; detail: string }
type SearchTask = {
  id: string; projectId: string; project: string; name: string; status: TaskStatus
  requiredSkill: Skill; plannedEnd: string; progress: number
}
type SearchBudget = {
  id: string; projectId: string; project: string; recordType: 'BUDGET_LINE' | 'COST'
  category: Category; amount: number; source?: CostSource; description?: string; occurredAt?: string
}
export type SearchResponse = {
  projects?: SearchProject[]
  workers?: SearchWorker[]
  materials?: SearchMaterial[]
  alerts?: SearchAlert[]
  tasks?: SearchTask[]
  budgets?: SearchBudget[]
}
type SearchState = {
  q: string
  status: 'loading' | 'success' | 'error'
  results?: SearchResponse
  error?: string
}

type ReindexResult = {
  projects: number
  workers: number
  materials: number
  workerScores: number
  tasks: number
  budgetLines: number
  budgetCosts: number
  notImported: string[]
}

/** Le service ne connaît que l'identifiant de la tâche : on montre son nom. */
export const named = (detail: string) => detail.replace(/Tâche ([0-9a-f-]{36})/, (all, id: string) => { const t = tasks.find((x) => x.id === id); return t ? `« ${t.name} »` : all })

/** La note des écrans (moyenne des cinq critères) ; celle de l'index, arrondie, sert avant le chargement. */
export const scoreOf = (x: SearchWorker) => workers.find((w) => w.id === x.id)?.score || x.score

export function SearchPage() {
  const { query, user, ask, toast } = useMock()
  const q = query.get('q')?.trim() ?? ''
  const [search, setSearch] = useState<SearchState | null>(null)
  const [importing, setImporting] = useState(false), [again, setAgain] = useState(0)
  // la page suit la frappe : l'adresse change à chaque pause, sans remplir l'historique ; une recherche venue d'ailleurs remplit le champ
  const [text, setText] = useState(q), typed = useRef(q)
  const show = (next: string) => { typed.current = next; location.replace(`#/recherche${next ? `?q=${encodeURIComponent(next)}` : ''}`) }
  useEffect(() => { if (q !== typed.current) { typed.current = q; setText(q) } }, [q])
  useEffect(() => {
    const next = text.trim()
    if (next === typed.current) return
    const later = setTimeout(() => show(next), 220)
    return () => clearTimeout(later)
  }, [text])
  useEffect(() => {
    if (!q) {
      setSearch(null)
      return
    }
    if (!LIVE) {
      setSearch(null)
      return
    }
    let on = true
    setSearch((s) => (s?.status === 'success' ? s : { q, status: 'loading' })) // les résultats précédents restent en attendant
    api<SearchResponse>('GET', endpoints.search(q, undefined, 100)).then(
      (results) => { if (on) setSearch({ q, status: 'success', results }) },
      (error: unknown) => { if (on) setSearch({ q, status: 'error', error: error instanceof Error ? error.message : 'La recherche est indisponible.' }) },
    )
    return () => { on = false }
  }, [q, LIVE, again])
  const current = q ? search : null
  /** Première adresse permise au rôle. */
  const open = (...to: string[]) => to.find((x) => user && reach(user.role, x)) ?? to[0]
  const p = current?.status === 'success' ? current.results?.projects ?? [] : []
  const w = current?.status === 'success' ? current.results?.workers ?? [] : []
  const m = current?.status === 'success' ? current.results?.materials ?? [] : []
  const a = current?.status === 'success' ? current.results?.alerts ?? [] : []
  const t = current?.status === 'success' ? current.results?.tasks ?? [] : []
  const b = current?.status === 'success' ? current.results?.budgets ?? [] : []
  /** Les données d'avant le service de recherche : il relit tout chez les autres. */
  async function runReindex() {
    if (!(await ask('Relire toutes les données de votre entreprise pour la recherche ?', 'Relire'))) return
    setImporting(true)
    try {
      const r = await api<ReindexResult>('POST', '/search/reindex')
      toast(`Recherche à jour : ${r.tasks} tâches, ${r.budgetLines} lignes de budget, ${r.budgetCosts} dépenses`)
    } catch (e) { toast(e instanceof Error ? e.message : 'La mise à jour a échoué.', true) } finally { setImporting(false) }
  }
  const pCols: Col<SearchProject>[] = [{ label: 'Chantier', head: true, cell: (x) => x.name }, { label: 'Statut', cell: (x) => <ProjectPill s={x.status} /> }]
  const wCols: Col<SearchWorker>[] = [
    { label: 'Ouvrier', head: true, cell: (x) => x.fullName },
    { label: 'Compétences', cell: (x) => x.skills.map((s) => skillLabel[s] ?? s).join(', ') },
    { label: 'Note', cell: (x) => (scoreOf(x) ? <Stars value={scoreOf(x)!} /> : <span className="muted">Pas encore noté</span>) },
  ]
  const mCols: Col<SearchMaterial>[] = [{ label: 'Matériau', head: true, cell: (x) => x.name }]
  const aCols: Col<SearchAlert>[] = [
    { label: 'Type', head: true, cell: (x) => alertKindLabel[x.kind] },
    { label: 'Chantier', cell: (x) => x.project },
    { label: 'Détail', cell: (x) => named(x.detail) },
  ]
  const tCols: Col<SearchTask>[] = [
    { label: 'Tâche', head: true, cell: (x) => x.name },
    { label: 'Chantier', cell: (x) => x.project },
    { label: 'Statut', cell: (x) => taskStatusLabel[x.status] ?? x.status },
    { label: 'Compétence', cell: (x) => skillLabel[x.requiredSkill] ?? x.requiredSkill },
    { label: 'Fin prévue', cell: (x) => frDate(x.plannedEnd) },
  ]
  const bCols: Col<SearchBudget>[] = [
    { label: 'Chantier', head: true, cell: (x) => x.project },
    { label: 'Budget / dépense', cell: (x) => x.recordType === 'COST' ? 'Dépense' : 'Budget prévu' },
    { label: 'Catégorie', cell: (x) => categoryLabel[x.category] ?? x.category },
    { label: 'Détail', cell: (x) => x.recordType === 'COST' ? (x.source ? costSourceLabel[x.source] ?? x.source : '—') : 'Ligne budgétaire' },
    { label: 'Montant', cell: (x) => tnd(Number(x.amount)) },
  ]
  return (
    <Page title={q ? `Recherche : « ${q} »` : 'Recherche'}
      actions={LIVE && user && canEdit(user.role, 'projects') && <Btn icon="search" onClick={runReindex} disabled={importing}>{importing ? 'Mise à jour…' : 'Mettre à jour la recherche'}</Btn>}>
      <form className="search-big" role="search" onSubmit={(e) => { e.preventDefault(); const next = text.trim(); if (next === q) setAgain((n) => n + 1); else show(next) }}>
        <input name="q" type="search" value={text} onChange={(e) => setText(e.target.value)} autoComplete="off" maxLength={100} placeholder="Chantier, tâche, ouvrier, matériau, budget…" aria-label="Rechercher" />
      </form>
      {!q ? <EmptyState text="Saisissez un mot : les résultats sont regroupés par type." /> : (
        !LIVE ? <EmptyState text="Connectez-vous pour rechercher dans le service Search." /> :
        !current || current.status === 'loading' ? <EmptyState text="Recherche en cours…" /> :
        current.status === 'error' ? <EmptyState text={current.error ?? 'La recherche est indisponible.'} /> :
        p.length + w.length + m.length + a.length + t.length + b.length === 0 ? <EmptyState text={`Aucun résultat pour « ${current.q} ».`} /> : (
          <div className="grid-2" inert={current.q !== q}>
            {p.length > 0 && <Block title={`Chantiers (${p.length})`} flush><DataTable label="Chantiers" cols={pCols} rows={p} rowTo={(x) => `/chantiers/${x.id}`} /></Block>}
            {w.length > 0 && <Block title={`Ouvriers (${w.length})`} flush><DataTable label="Ouvriers" cols={wCols} rows={w} rowTo={(x) => `/equipe/ouvriers/${x.id}`} /></Block>}
            {m.length > 0 && <Block title={`Matériaux (${m.length})`} flush><DataTable label="Matériaux" cols={mCols} rows={m} rowTo={() => '/materiaux/catalogue'} /></Block>}
            {a.length > 0 && <Block title={`Alertes (${a.length})`} flush><DataTable label="Alertes" cols={aCols} rows={a} rowTo={() => '/alertes'} /></Block>}
            {t.length > 0 && <Block title={`Tâches (${t.length})`} flush><DataTable label="Tâches" cols={tCols} rows={t} rowTo={(x) => open(`/taches/${x.id}`, `/chantiers/${x.projectId}`)} /></Block>}
            {b.length > 0 && <Block title={`Budgets et dépenses (${b.length})`} flush><DataTable label="Budgets et dépenses" cols={bCols} rows={b} rowTo={(x) => `/budget?chantier=${x.projectId}`} /></Block>}
          </div>
        )
      )}
    </Page>
  )
}

export function AlertsPage() {
  const { user } = useMock()
  const [kind, setKind] = useState('')
  const rows = alerts.filter((a) => !kind || a.kind === kind)
  const filters = <Select label="Type" icon="filter" value={kind} onChange={setKind} options={[['', 'Tous les types'], ...(Object.entries(alertKindLabel) as [AlertKind, string][]).filter(([k]) => seesAlert(user?.role, k))]} />
  return (
    <Page title="Alertes" filters={filters}>
      <AlertsByWeek />
      <Block title="Alertes" info="Une ligne ouvre le chantier ou l’ouvrier concerné." flush><AlertsTable rows={rows} empty={kind ? 'Aucune alerte de ce type.' : undefined} /></Block>
      <p className="gap-note">Les alertes sont calculées à partir des tâches en retard, des stocks sous leur seuil, des dépenses et du dernier avis de chaque ouvrier : une alerte disparaît quand sa cause est corrigée.</p>
    </Page>
  )
}
