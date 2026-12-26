// Primitives partagées entre le tableau de bord v3 (Chef de projet), les autres rôles et les vues historiques A/B.
import { lazy, Suspense, useState } from 'react'
import { useMock } from '../mock/store'
import { elapsed, frDate, LIVE, mdt, orders, overrun, plannedCost, progressSeries, projects, tasks, type Project, missing,
} from '../mock/data'
import { Block, Btn, Data, EmptyState, Skeleton } from '../ui/kit'
import { late } from './common'
import { DitherArea } from '@/components/ui/dither-area'
import { PxBars, type PxPair } from '@/components/ui/px-bars'
import { Icon } from './Icons'
import type { MapMarker } from '../components/ui/interactive-map'

// Leaflet n'est chargé que si une carte s'affiche
const AdvancedMap = lazy(() => import('../components/ui/interactive-map'))

// Les données changent (services, formulaires) : tout se recompte à chaque affichage, rien n'est figé au chargement du fichier.
export const active = () => projects.filter((p) => p.status === 'IN_PROGRESS')
export const lateTasks = () => tasks.filter(late)
export const budget = () => active().reduce((a, p) => a + p.budget, 0)
export const spent = () => active().reduce((a, p) => a + p.cost, 0)
export const share = () => (budget() ? spent() / budget() : 0) // part du budget consommée
export const behind = () => active().filter((p) => elapsed(p) > p.progress)
export const openTasks = () => tasks.filter((t) => t.status !== 'DONE')
export const liveOrders = () => orders.filter((o) => o.status !== 'CANCELLED')
// Écart avec une période passée : seul l'exemple a un historique, les services n'en gardent pas.
export const hist = (delta: string, note: string, now: string, down?: boolean) => (LIVE ? { note: now } : { delta, note, down })
export const niceTop = (v: number) => { const pow = 10 ** Math.floor(Math.log10(v || 1)); return [1, 2, 4, 5, 8, 10].map((k) => k * pow).find((k) => k >= v) ?? 10 * pow }

// Un carré par unité : la quantité se voit avant de se lire (pas de courbe décorative sans échelle).
export function Units({ of, on, text }: { of: number; on: number; text: string }) {
  return <span className="units"><span aria-hidden="true">{Array.from({ length: of }, (_, i) => <i key={i} className={i < on ? 'on' : undefined} style={{ ['--i' as string]: i }} />)}</span>{text && <small>{text}</small>}</span>
}

// Avancement et budget, côte à côte (chef de projet et direction). Graphiques en pixels de 21st.dev, adaptés.
// petits budgets : en milliers, sinon l'axe n'a que des décimales
const scale = () => (Math.max(0, ...active().map((p) => Math.max(plannedCost(p), p.cost))) < 1e6 ? 1e3 : 1e6)
const money = (unit: number): PxPair[] => active().map((p) => ({ label: p.short, planned: plannedCost(p) / unit, actual: p.cost / unit, over: overrun(p) ? `+${Math.round(overrun(p) * 100)} %` : undefined }))
const noBudget = <EmptyState text="Le service Budget ne répond pas pour le moment." />
export function Figures() {
  const unit = scale(), rows = money(unit), inUnit = `en ${unit === 1e3 ? 'milliers' : 'millions'} de dinars`
  return (
    <div className="grid-2 even">
      <Block title={progressSeries.title} info={progressSeries.info} tools={<p className="keys"><span><i className="key-series" />Réalisé</span><span><i className="key-plan" />Prévu</span></p>} className="figure">
        <Data rows={6}>{missing.has('budget') ? noBudget : LIVE && ![...progressSeries.values, ...progressSeries.planned].some(Boolean) ? <EmptyState text="Aucune dépense pour le moment." /> : <DitherArea label={`${progressSeries.title}, en${progressSeries.unit}`} labels={progressSeries.labels} values={progressSeries.values} planned={progressSeries.planned} max={progressSeries.max} step={progressSeries.step} unit={progressSeries.unit} />}</Data>
      </Block>
      <Block title="Budget par chantier" info={`Prévu = budget voté × avancement du chantier, ${inUnit}.`} tools={<p className="keys"><span><i className="key-ghost" />Prévu à ce stade</span><span><i className="key-series" />Réel</span><span><i className="key-spark" />Dépassement</span></p>} className="figure">
        <Data rows={6}>{missing.has('budget') ? noBudget : rows.length ? <PxBars label={`Budget par chantier, ${inUnit}`} data={rows} max={niceTop(Math.max(...rows.map((m) => Math.max(m.planned, m.actual))))} format={(v) => mdt(v * unit)} /> : <EmptyState text="Aucun chantier en cours." />}</Data>
      </Block>
    </div>
  )
}

// ---------- Carte des chantiers (référence BMS) : plan stylisé, une épingle par chantier, fiche au clic ----------
export function SiteMap() {
  const { settings } = useMock()
  const shown = projects.filter((p) => p.status !== 'DONE' && p.pos) // sans ville reconnue dans l'adresse, pas de repère
  const [selId, setSel] = useState('')
  const sel: Project | undefined = shown.find((p) => p.id === selId) ?? shown[0]
  const markers: MapMarker[] = shown.map((p) => ({ id: p.id, position: p.pos!, label: p.name, caption: 'Chantier' }))
  if (!sel) return <EmptyState text="Aucun chantier à placer sur la carte : la ville de l’adresse doit être reconnue (elle s’écrit en dernier, après une virgule)." />
  return (
    <div className="map">
      <Suspense fallback={<Skeleton rows={6} />}>
        <AdvancedMap markers={markers} activeId={sel.id} theme={settings.mode} padEnd={268 + 190} onMarkerClick={(m) => setSel(m.id)} />
      </Suspense>
      <div className="map-card" aria-live="polite">
        <p className="map-card-title">{sel.name} · {sel.status === 'PLANNED' ? 'Planifié' : 'En cours'}</p>
        <p className="map-k">Informations</p>
        <p><Icon name="pin" size={15} />{sel.city}</p>
        <p><Icon name="calendar" size={15} />{frDate(sel.start)} → {frDate(sel.end)}</p>
        <p className="map-k">Budget et avancement</p>
        <p><Icon name="budget" size={15} />Prévu : {mdt(sel.budget)}</p>
        <p><Icon name="chartBars" size={15} />Réel : {mdt(sel.cost)}</p>
        <p><Icon name="chartLine" size={15} />Avancement : {sel.progress} %</p>
        <Btn small to={`/chantiers/${sel.id}`}>Voir les détails</Btn>
      </div>
    </div>
  )
}
