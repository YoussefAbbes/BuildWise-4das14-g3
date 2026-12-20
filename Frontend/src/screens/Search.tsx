// Recherche (un appel, résultats groupés par type) et Alertes (service search).
import { useEffect, useState } from 'react'
import { useMock } from '../mock/store'
import { can } from '../mock/flow'
import { alertKindLabel, alerts, LIVE, materials, projects, skillLabel, workers, type Material, type Project, type Worker } from '../mock/data'
import { endpoints } from '../config'
import { api } from '../api/http'
import { Block, DataTable, EmptyState, Page, Select, Stars, type Col } from '../ui/kit'
import { AlertsByWeek, AlertsTable, ProjectPill } from './common'

const has = (s: string, q: string) => s.toLocaleLowerCase('fr').includes(q.toLocaleLowerCase('fr'))

export function SearchPage() {
  const { query, go, user } = useMock()
  const q = query.get('q')?.trim() ?? ''
  // Compte réel : le service de recherche dit quels chantiers, ouvriers et matériaux répondent au mot (un seul appel) ; l'écran affiche
  // ensuite ses propres lignes. S'il ne répond pas, ou si son index n'est pas encore rempli, on cherche dans ce qui est déjà chargé.
  const [hits, setHits] = useState<{ q: string; ids: Set<string> } | null>(null)
  useEffect(() => {
    if (!LIVE || !q) return
    let on = true
    api<Record<string, { id: string }[]>>('GET', endpoints.search(q)).then((r) => { if (on) setHits({ q, ids: new Set(Object.values(r).flat().map((x) => x.id)) }) }, () => { if (on) setHits(null) })
    return () => { on = false }
  }, [q])
  // un résultat n'est montré que si le rôle a l'écran correspondant : pas de stock ni d'alerte pour qui n'y a pas accès
  const sees = (id: 'projects' | 'workers' | 'catalog' | 'alerts') => Boolean(user && can(user.role, id))
  const found = (id: string) => hits?.q === q && hits.ids.has(id)
  const p = !sees('projects') ? [] : projects.filter((x) => found(x.id) || has(`${x.name} ${x.city}`, q))
  const w = !sees('workers') ? [] : workers.filter((x) => found(x.id) || has(`${x.fullName} ${x.skills.map((s) => skillLabel[s]).join(' ')}`, q))
  const m = !sees('catalog') ? [] : materials.filter((x) => found(x.id) || has(x.name, q))
  const a = !sees('alerts') ? [] : alerts.filter((x) => has(`${x.detail} ${alertKindLabel[x.kind]}`, q))
  const pCols: Col<Project>[] = [{ label: 'Chantier', head: true, cell: (x) => x.name }, { label: 'Statut', cell: (x) => <ProjectPill s={x.status} /> }]
  const wCols: Col<Worker>[] = [
    { label: 'Ouvrier', head: true, cell: (x) => x.fullName },
    { label: 'Compétences', cell: (x) => x.skills.map((s) => skillLabel[s]).join(', ') },
    { label: 'Note', cell: (x) => (x.reviews ? <Stars value={x.score} /> : <span className="muted">Pas encore noté</span>) },
  ]
  const mCols: Col<Material>[] = [{ label: 'Matériau', head: true, cell: (x) => x.name }]
  return (
    <Page title={q ? `Recherche : « ${q} »` : 'Recherche'}>
      <form className="search-big" role="search" onSubmit={(e) => { e.preventDefault(); go(`/recherche?q=${encodeURIComponent(String(new FormData(e.currentTarget).get('q')))}`) }}>
        <input name="q" type="search" defaultValue={q} key={q} placeholder="Chantier, ouvrier, matériau, alerte…" aria-label="Rechercher" />
      </form>
      {!q ? <EmptyState text="Saisissez un mot : les résultats sont regroupés par type." /> : (
        p.length + w.length + m.length + a.length === 0 ? <EmptyState text={`Aucun résultat pour « ${q} ».`} /> : (
          <div className="grid-2">
            {p.length > 0 && <Block title={`Chantiers (${p.length})`} flush><DataTable label="Chantiers" cols={pCols} rows={p} rowTo={(x) => `/chantiers/${x.id}`} /></Block>}
            {w.length > 0 && <Block title={`Ouvriers (${w.length})`} flush><DataTable label="Ouvriers" cols={wCols} rows={w} rowTo={(x) => `/equipe/ouvriers/${x.id}`} /></Block>}
            {m.length > 0 && <Block title={`Matériaux (${m.length})`} flush><DataTable label="Matériaux" cols={mCols} rows={m} rowTo={() => '/materiaux/catalogue'} /></Block>}
            {a.length > 0 && <Block title={`Alertes (${a.length})`} flush><AlertsTable rows={a} /></Block>}
          </div>
        )
      )}
    </Page>
  )
}

export function AlertsPage() {
  const [kind, setKind] = useState('')
  const rows = alerts.filter((a) => !kind || a.kind === kind)
  const filters = <Select label="Type" icon="filter" value={kind} onChange={setKind} options={[['', 'Tous les types'], ...(Object.entries(alertKindLabel) as [string, string][])]} />
  return (
    <Page title="Alertes" filters={filters}>
      <AlertsByWeek />
      <Block title="Alertes" info="Une ligne ouvre le chantier concerné." flush><AlertsTable rows={rows} /></Block>
      <p className="gap-note">Les alertes sont calculées à partir des tâches en retard, des stocks sous leur seuil et des dépenses : une alerte disparaît quand sa cause est corrigée.</p>
    </Page>
  )
}
