// Paramètres (affichage, réglages de l'assistant pour soi) et Administration › Assistant (limite, modèles, dépense).
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { DitherArea } from '@/components/ui/dither-area'
import { endpoints } from '../config'
import { api } from '../api/http'
import { useMock } from '../mock/store'
import { users } from '../mock/data'
import { Avatar, Block, Btn, DataTable, EmptyState, FormPanel, Page, Pill, Select, Skeleton, StatTiles, type Col, type Field } from '../ui/kit'
import { Preferences } from './Account'
import { Blocks } from './common'
import { niceTop } from './DashboardShared'

interface Provider { id: string; label: string; model: string; available: boolean; allowed: boolean }
interface Limit { maxCostUsd: number; hours: number | null; spentUsd: number; resetsAt: string | null }
interface AssistantSettings {
  enabled: boolean; providers: Provider[]; efforts: string[]; limit: Limit
  mine: { provider: string | null; effort: string | null }
  defaults: { provider: string; effort: string }
  me: { spentUsd: number; requests: number }
}
interface UserSpending { id: string | null; usd: number; requests: number; lastAt: string | null }
interface DaySpending { date: string; usd: number; requests: number }
interface ModelSpending { model: string; usd: number; inputTokens: number; outputTokens: number }
interface Spending { limit: Limit; totalUsd: number; users: UserSpending[]; days: DaySpending[]; models: ModelSpending[] }

const usd = (n: number) => `${n.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} $`
const whole = (n: number) => n.toLocaleString('fr-FR')
const plural = (n: number, word: string) => `${n} ${word}${n > 1 ? 's' : ''}`
const when = (iso: string | null) =>
  iso ? new Date(iso).toLocaleString('fr-FR', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : ''
const share = (l: Limit) => (l.maxCostUsd ? Math.min(1, l.spentUsd / l.maxCostUsd) : 1)
const period = ({ hours }: Limit) => (hours && hours % 24 === 0 ? plural(hours / 24, 'jour') : `${hours} h`)
const effortLabel: Record<string, string> = { low: 'Rapide', medium: 'Équilibré', high: 'Approfondi' }
const effortName = (e: string) => effortLabel[e] ?? e
const pairs = (list: string[], name: (x: string) => string) => list.map((x): [string, string] => [x, name(x)])

/** Lit une adresse à l'ouverture de l'écran ; `set` pose la réponse d'une écriture sans relire. */
function useRemote<T>(path: string | null) {
  const [data, set] = useState<T | null>(null), [error, setError] = useState('')
  const load = useCallback(() => {
    if (!path) return
    setError('')
    api<T>('GET', path).then(set, (e: Error) => setError(e.message))
  }, [path])
  useEffect(load, [load])
  return { data, set, error, load }
}
function Remote<T>({ of, live, children }: { of: ReturnType<typeof useRemote<T>>; live: boolean; children: (data: T) => ReactNode }) {
  if (!live) return <EmptyState text="Indisponible en démonstration." />
  if (of.data) return <>{children(of.data)}</>
  if (of.error) return <div className="state state-error" role="alert"><p>{of.error}</p><Btn small onClick={of.load}>Réessayer</Btn></div>
  return <Skeleton rows={4} />
}

// ---------- Paramètres : l'assistant, pour soi ----------
function Usage({ limit, mine }: { limit: Limit; mine: number }) {
  const percent = Math.round(share(limit) * 100)
  return (
    <div className="usage">
      <Blocks value={percent} label={`Dépense de la période : ${percent} % de la limite`} hot={percent >= 80} />
      <dl>
        <div><dt>Équipe</dt><dd>{usd(limit.spentUsd)} / {usd(limit.maxCostUsd)}</dd></div>
        <div><dt>Vous</dt><dd>{usd(mine)}</dd></div>
        {limit.resetsAt && <div><dt>Remise à zéro</dt><dd>{when(limit.resetsAt)}</dd></div>}
      </dl>
    </div>
  )
}

interface ChoiceProps { name: string; legend: string; value: string; options: [string, string][]; onChange: (v: string) => void }
function Choice({ name, legend, value, options, onChange }: ChoiceProps) {
  return (
    <fieldset>
      <legend>{legend}</legend>
      <div className="seg">
        {options.map(([v, label]) => (
          <label key={v}><input type="radio" name={name} checked={value === v} onChange={() => onChange(v)} /><span>{label}</span></label>
        ))}
      </div>
    </fieldset>
  )
}

function MyAssistant() {
  const { live, act } = useMock()
  const remote = useRemote<AssistantSettings>(live ? endpoints.assistantSettings : null)
  const put = (mine: AssistantSettings['mine']) =>
    act(async () => remote.set(await api<AssistantSettings>('PUT', endpoints.assistantMine, mine)), 'Réglage enregistré')
  return (
    <Block title="Assistant">
      <Remote of={remote} live={live}>{({ enabled, providers, efforts, mine, defaults, limit, me }) => (
        <div className="prefs">
          {!enabled && <Pill tone="warn">Arrêté par l’administrateur</Pill>}
          <Choice name="as-provider" legend="Modèle" value={mine.provider ?? defaults.provider}
            options={providers.map((p) => [p.id, p.model])} onChange={(provider) => put({ ...mine, provider })} />
          <Choice name="as-effort" legend="Effort de réflexion" value={mine.effort ?? defaults.effort}
            options={pairs(efforts, effortName)} onChange={(effort) => put({ ...mine, effort })} />
          <Usage limit={limit} mine={me.spentUsd} />
        </div>
      )}</Remote>
    </Block>
  )
}

export function SettingsPage() {
  const { user } = useMock()
  return (
    <Page title="Paramètres">
      {user?.role !== 'ADMIN' && <MyAssistant />}
      <Preferences />
    </Page>
  )
}

// ---------- Administration › Assistant ----------
const nameOf = (id: string | null) => users.find((u) => u.keycloakId === id)?.fullName ?? (id ? 'Compte supprimé' : 'Avant le suivi')
const userCols: Col<UserSpending>[] = [
  { label: 'Utilisateur', head: true, cell: (u) => <span className="who"><Avatar name={nameOf(u.id)} size={26} />{nameOf(u.id)}</span> },
  { label: 'Dépense', num: true, cell: (u) => usd(u.usd) },
  { label: 'Questions', num: true, cell: (u) => u.requests },
  { label: 'Dernière question', cell: (u) => when(u.lastAt) },
]
const modelCols: Col<ModelSpending>[] = [
  { label: 'Modèle', head: true, cell: (m) => m.model },
  { label: 'Dépense', num: true, cell: (m) => usd(m.usd) },
  { label: 'Jetons lus', num: true, cell: (m) => whole(m.inputTokens) },
  { label: 'Jetons écrits', num: true, cell: (m) => whole(m.outputTokens) },
]

function Days({ days }: { days: DaySpending[] }) {
  const max = niceTop(Math.max(...days.map((d) => d.usd), 0.1))
  const labels = days.map((d) => d.date.slice(5).split('-').reverse().join('/'))
  const values = days.map((d) => Math.round(d.usd * 100) / 100)
  return <DitherArea label="Dépense par jour, en dollars" labels={labels} values={values} max={max} step={max / 4} unit=" $" />
}

function SpendingReport({ data, range }: { data: Spending; range: string }) {
  const { limit, totalUsd, days, models } = data
  const questions = days.reduce((sum, d) => sum + d.requests, 0), people = data.users.filter((u) => u.id).length
  return (
    <>
      <StatTiles items={[
        {
          label: 'Période en cours', value: usd(limit.spentUsd), icon: 'budget', ring: share(limit),
          note: `Limite : ${usd(limit.maxCostUsd)} par ${period(limit)}`, tone: share(limit) >= 0.8 ? 'spark' : undefined,
        },
        { label: 'Dépense totale', value: usd(totalUsd), icon: 'chartLine', note: `Sur ${range} jours` },
        { label: 'Questions posées', value: String(questions), icon: 'help', note: `Par ${plural(people, 'personne')}` },
      ]} />
      <Block title="Dépense par jour ($)" className="figure"><Days days={days} /></Block>
      <Block title="Par utilisateur" flush>
        <DataTable label="Dépense par utilisateur" cols={userCols} rows={data.users} empty="Aucune question sur cette période." />
      </Block>
      <Block title="Par modèle" flush>
        <DataTable label="Dépense par modèle" cols={modelCols} rows={models} empty="Aucun appel sur cette période." />
      </Block>
    </>
  )
}

const settingFields = ({ enabled, limit, defaults, efforts }: AssistantSettings, usable: Provider[]): Field[] => [
  { label: 'Assistant', name: 'enabled', type: 'select', options: [['true', 'En service'], ['false', 'Arrêté']], value: String(enabled) },
  { label: 'Limite de dépense ($)', name: 'maxCostUsd', type: 'number', min: 0, max: 100, step: 0.5, required: true, value: String(limit.maxCostUsd) },
  { label: 'Par période de (heures)', name: 'hours', type: 'number', min: 1, max: 720, step: 1, required: true, value: String(limit.hours ?? 24) },
  { label: 'Modèle par défaut', name: 'defaultProvider', type: 'select', options: usable.map((p) => [p.id, p.model]), value: defaults.provider },
  { label: 'Effort par défaut', name: 'defaultEffort', type: 'select', options: pairs(efforts, effortName), value: defaults.effort },
  {
    label: 'Modèles que les utilisateurs peuvent choisir', name: 'allowedProviders', type: 'checks',
    options: usable.map((p) => [p.id, p.model]), value: usable.filter((p) => p.allowed).map((p) => p.id).join(','),
  },
]

function AdminSettings({ settings, onSaved }: { settings: AssistantSettings; onSaved: (s: AssistantSettings) => void }) {
  const save = async (v: Record<string, string>) => onSaved(await api<AssistantSettings>('PUT', endpoints.assistantSettings, {
    enabled: v.enabled === 'true',
    maxCostUsd: Number(v.maxCostUsd.replace(',', '.')),
    hours: Number(v.hours),
    defaultProvider: v.defaultProvider,
    defaultEffort: v.defaultEffort,
    allowedProviders: v.allowedProviders.split(',').filter(Boolean),
  }))
  const fields = settingFields(settings, settings.providers.filter((p) => p.available))
  // la clé refait le formulaire quand le service rend d'autres valeurs
  return <FormPanel key={JSON.stringify(settings)} cols={3} keep submit="Enregistrer les réglages" done="Réglages enregistrés" fields={fields} onSubmit={save} />
}

const ranges: [string, string][] = [['7', '7 derniers jours'], ['30', '30 derniers jours'], ['90', '90 derniers jours']]
export function AssistantAdminPage() {
  const { live } = useMock()
  const [range, setRange] = useState('30')
  const settings = useRemote<AssistantSettings>(live ? endpoints.assistantSettings : null)
  const spending = useRemote<Spending>(live ? endpoints.assistantSpending(Number(range)) : null)
  const saved = (s: AssistantSettings) => { settings.set(s); spending.load() }
  return (
    <Page title="Assistant" filters={<Select label="Période" icon="calendar" value={range} onChange={setRange} options={ranges} />}>
      <Remote of={spending} live={live}>{(data) => <SpendingReport data={data} range={range} />}</Remote>
      <Block title="Réglages">
        <Remote of={settings} live={live}>{(s) => <AdminSettings settings={s} onSaved={saved} />}</Remote>
      </Block>
    </Page>
  )
}
