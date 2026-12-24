// Paramètres (préférences d'affichage, réglages de l'assistant pour soi) et Administration › Assistant (limite, fournisseurs, dépense).
// Le service de l'assistant décide de tout : ces écrans ne font que lire et envoyer. La clé d'API n'en sort jamais.
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { endpoints } from '../config'
import { api } from '../api/http'
import { useMock } from '../mock/store'
import { users } from '../mock/data'
import { Preferences } from './Account'
import { Avatar, Block, Btn, DataTable, EmptyState, FormPanel, Page, Select, Skeleton, StatTiles, type Col } from '../ui/kit'

interface Provider { id: string; label: string; model: string; available: boolean; allowed: boolean }
interface Limit { maxCostUsd: number; hours: number | null /* sans période : une limite pour toujours */; spentUsd: number; resetsAt: string | null }
interface AssistantSettings {
  admin: boolean; enabled: boolean; providers: Provider[]; efforts: string[]
  mine: { provider: string | null; effort: string | null }; defaults: { provider: string; effort: string }
  limit: Limit; me: { spentUsd: number; requests: number }
}
interface Spending {
  limit: Limit; totalUsd: number
  users: { id: string | null; usd: number; requests: number; lastAt: string | null }[]
  days: { date: string; usd: number; requests: number }[]
  models: { model: string; usd: number; inputTokens: number; outputTokens: number }[]
}

const usd = (n: number) => `${n.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} $`
const when = (iso: string | null) => (iso ? new Date(iso).toLocaleString('fr-FR', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '')
const effortLabel: Record<string, [string, string]> = { low: ['Rapide', 'Réponses courtes, le moins cher'], medium: ['Équilibré', 'Pour la plupart des questions'], high: ['Approfondi', 'Questions difficiles, plus lent et plus cher'] }
const effortName = (e: string) => effortLabel[e]?.[0] ?? e

/** Lit une adresse du service à l'ouverture de l'écran ; `set` pose la réponse d'une écriture sans relire. */
function useRemote<T>(path: string | null) {
  const [data, set] = useState<T | null>(null), [error, setError] = useState('')
  const load = useCallback(() => { if (!path) return; setError(''); api<T>('GET', path).then(set, (e: Error) => setError(e.message)) }, [path])
  useEffect(load, [load])
  return { data, set, error, load }
}
function Remote<T>({ of, live, children }: { of: ReturnType<typeof useRemote<T>>; live: boolean; children: (data: T) => ReactNode }) {
  if (!live) return <EmptyState text="Disponible avec un compte réel : le compte de démonstration ne parle à aucun service." />
  if (of.data) return <>{children(of.data)}</>
  if (of.error) return <div className="state state-error" role="alert"><p>{of.error}</p><Btn small onClick={of.load}>Réessayer</Btn></div>
  return <Skeleton rows={4} />
}

const period = (l: Limit) => (!l.hours ? 'toute la durée du service' : l.hours % 24 === 0 ? `${l.hours / 24} jour${l.hours > 24 ? 's' : ''}` : `${l.hours} h`)
function Usage({ limit }: { limit: Limit }) {
  const share = limit.maxCostUsd ? Math.min(1, limit.spentUsd / limit.maxCostUsd) : 1
  return (
    <div className="usage">
      <div className="usage-bar" role="meter" aria-valuemin={0} aria-valuemax={limit.maxCostUsd} aria-valuenow={limit.spentUsd} aria-label="Dépense de la période" data-high={share >= 0.8 || undefined}><span style={{ width: `${share * 100}%` }} /></div>
      <p><strong>{usd(limit.spentUsd)}</strong> sur {usd(limit.maxCostUsd)} pour toute l’équipe, par période de {period(limit)}{limit.resetsAt ? `. Remise à zéro le ${when(limit.resetsAt)}.` : '. La période commence à la prochaine question.'}</p>
    </div>
  )
}

function Choice({ name, legend, hint, value, options, onChange }: { name: string; legend: string; hint?: string; value: string; options: [string, string][]; onChange: (v: string) => void }) {
  return (
    <fieldset>
      <legend>{legend}</legend>
      <div className="seg">{options.map(([v, l]) => <label key={v}><input type="radio" name={name} checked={value === v} onChange={() => onChange(v)} /><span>{l}</span></label>)}</div>
      {hint && <p className="pref-hint">{hint}</p>}
    </fieldset>
  )
}

function MyAssistant() {
  const { live, act } = useMock()
  const remote = useRemote<AssistantSettings>(live ? endpoints.assistantSettings : null)
  const put = (mine: AssistantSettings['mine']) => act(async () => remote.set(await api<AssistantSettings>('PUT', endpoints.assistantMine, mine)), 'Réglage enregistré')
  return (
    <Block title="Assistant" info="Vos choix valent pour vos prochaines questions, sur tous vos appareils.">
      <Remote of={remote} live={live}>{(s) => {
        const effort = s.mine.effort ?? s.defaults.effort, provider = s.mine.provider ?? s.defaults.provider
        return (
          <div className="prefs">
            {!s.enabled && <p className="notice">L’assistant est arrêté par l’administrateur. Vos anciennes conversations restent lisibles.</p>}
            <Choice name="as-provider" legend="Modèle" value={provider} options={s.providers.map((p) => [p.id, p.label])}
              hint={s.providers.length < 2 ? `${s.providers[0]?.model ?? 'Aucun modèle'} : le seul proposé pour le moment.` : s.providers.find((p) => p.id === provider)?.model}
              onChange={(v) => put({ ...s.mine, provider: v })} />
            <Choice name="as-effort" legend="Effort de réflexion" value={effort} options={s.efforts.map((e) => [e, effortName(e)])} hint={effortLabel[effort]?.[1]} onChange={(v) => put({ ...s.mine, effort: v })} />
            <div>
              <Usage limit={s.limit} />
              <p className="pref-hint">Votre part sur cette période : {usd(s.me.spentUsd)}, {s.me.requests} question{s.me.requests > 1 ? 's' : ''}. La limite est fixée par l’administrateur.</p>
            </div>
          </div>
        )
      }}</Remote>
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
function Days({ days }: { days: Spending['days'] }) {
  const max = Math.max(...days.map((d) => d.usd), 0.01)
  const label = (iso: string) => iso.slice(5).split('-').reverse().join('/')
  return (
    <figure className="spend">
      <p className="spend-max">{usd(max)}</p>
      <ol>{days.map((d) => <li key={d.date} tabIndex={0} aria-label={`${label(d.date)} : ${usd(d.usd)}, ${d.requests} questions`} data-tip={`${label(d.date)} · ${usd(d.usd)}`}><span style={{ height: `${d.usd ? Math.max(2, (d.usd / max) * 100) : 0}%` }} /></li>)}</ol>
      <figcaption><span>{label(days[0].date)}</span><span>{label(days[days.length - 1].date)}</span></figcaption>
    </figure>
  )
}

export function AssistantAdminPage() {
  const { live } = useMock()
  const [range, setRange] = useState('30')
  const settings = useRemote<AssistantSettings>(live ? endpoints.assistantSettings : null)
  const spending = useRemote<Spending>(live ? endpoints.assistantSpending(Number(range)) : null)
  const who = (id: string | null) => users.find((u) => u.keycloakId === id)?.fullName ?? (id ? 'Compte supprimé' : 'Avant le suivi par compte')
  const byUser: Col<Spending['users'][number]>[] = [
    { label: 'Utilisateur', head: true, cell: (u) => u.id ? <span className="who"><Avatar name={who(u.id)} size={26} />{who(u.id)}</span> : <span className="muted">{who(u.id)}</span> },
    { label: 'Dépense', num: true, cell: (u) => usd(u.usd) },
    { label: 'Questions', num: true, cell: (u) => u.requests },
    { label: 'Dernière question', cell: (u) => when(u.lastAt) },
  ]
  const tokens = (n: number) => n.toLocaleString('fr-FR')
  const byModel: Col<Spending['models'][number]>[] = [
    { label: 'Modèle', head: true, cell: (m) => m.model },
    { label: 'Dépense', num: true, cell: (m) => usd(m.usd) },
    { label: 'Jetons lus', num: true, cell: (m) => tokens(m.inputTokens) },
    { label: 'Jetons écrits', num: true, cell: (m) => tokens(m.outputTokens) },
  ]
  return (
    <Page title="Assistant" filters={<Select label="Période" icon="calendar" value={range} onChange={setRange} options={[['7', '7 derniers jours'], ['30', '30 derniers jours'], ['90', '90 derniers jours']]} />}>
      <Remote of={spending} live={live}>{(d) => (
        <>
          <StatTiles items={[
            { label: 'Période en cours', value: usd(d.limit.spentUsd), icon: 'budget', note: `Limite : ${usd(d.limit.maxCostUsd)} par ${period(d.limit)}`, ring: d.limit.maxCostUsd ? Math.min(1, d.limit.spentUsd / d.limit.maxCostUsd) : 1, tone: d.limit.spentUsd >= d.limit.maxCostUsd * 0.8 ? 'spark' : undefined },
            { label: 'Dépense totale', value: usd(d.totalUsd), icon: 'chartLine', note: `Sur ${range} jours` },
            { label: 'Questions posées', value: String(d.days.reduce((a, x) => a + x.requests, 0)), icon: 'help', note: `Par ${d.users.filter((u) => u.id).length} personne${d.users.filter((u) => u.id).length > 1 ? 's' : ''}` },
          ]} />
          <Block title="Dépense par jour"><Days days={d.days} /></Block>
          <Block title="Par utilisateur" flush><DataTable label="Dépense par utilisateur" cols={byUser} rows={d.users} empty="Personne n’a encore utilisé l’assistant sur cette période." /></Block>
          <Block title="Par modèle" flush><DataTable label="Dépense par modèle" cols={byModel} rows={d.models} empty="Aucun appel sur cette période." /></Block>
        </>
      )}</Remote>
      <Block title="Réglages" info="Valent pour toute la plateforme, dès la prochaine question.">
        <Remote of={settings} live={live}>{(s) => {
          const usable = s.providers.filter((p) => p.available)
          return (
            <>
              <FormPanel key={JSON.stringify(s)} cols={3} keep submit="Enregistrer les réglages" done="Réglages enregistrés"
                fields={[
                  { label: 'Assistant', name: 'enabled', type: 'select', options: [['true', 'En service'], ['false', 'Arrêté']], value: String(s.enabled) },
                  { label: 'Limite de dépense ($)', name: 'maxCostUsd', type: 'number', min: 0, max: 100, step: 0.5, required: true, value: String(s.limit.maxCostUsd) },
                  { label: 'Par période de (heures)', name: 'hours', type: 'number', min: 1, max: 720, step: 1, required: true, value: String(s.limit.hours ?? 24) },
                  { label: 'Modèle par défaut', name: 'defaultProvider', type: 'select', options: usable.map((p): [string, string] => [p.id, p.label]), value: s.defaults.provider },
                  { label: 'Effort par défaut', name: 'defaultEffort', type: 'select', options: s.efforts.map((e): [string, string] => [e, effortName(e)]), value: s.defaults.effort },
                  { label: 'Modèles que les utilisateurs peuvent choisir', name: 'allowedProviders', type: 'checks', options: usable.map((p): [string, string] => [p.id, `${p.label} (${p.model})`]), value: usable.filter((p) => p.allowed).map((p) => p.id).join(',') },
                ]}
                onSubmit={async (v) => {
                  settings.set(await api<AssistantSettings>('PUT', endpoints.assistantSettings, {
                    enabled: v.enabled === 'true', maxCostUsd: Number(v.maxCostUsd.replace(',', '.')), hours: Number(v.hours),
                    defaultProvider: v.defaultProvider, defaultEffort: v.defaultEffort, allowedProviders: v.allowedProviders.split(',').filter(Boolean),
                  }))
                  spending.load()
                }} />
              {s.providers.some((p) => !p.available) && <p className="notice">Sans clé d’API sur le serveur, donc pas proposé : {s.providers.filter((p) => !p.available).map((p) => p.label).join(', ')}.</p>}
            </>
          )
        }}</Remote>
      </Block>
    </Page>
  )
}
