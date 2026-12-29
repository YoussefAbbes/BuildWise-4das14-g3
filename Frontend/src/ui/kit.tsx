// Primitives partagées du parcours : Page (barre supérieure), Block, StatTiles, DataTable, StatusPill, ProgressBar,
// FormPanel, Drawer, FileList, et les états vide / erreur / chargement pilotés par la barre de la maquette.
import { lazy, Suspense, useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { Icon, type IconName } from '../screens/Icons'
import { PxSelect } from '@/components/ui/px-select'
import { useMock } from '../mock/store'
import { match, reach } from '../mock/flow'
import { LIVE, missing, notifications, roleLabel } from '../mock/data'
import { api, ApiError, download } from '../api/http'
import type { Values } from '../api/actions'
import { prefersReducedMotion } from '@/components/ui/px-select-utils/motion'
import { Flip } from './Flip'
import { Ring } from './dither'
import { Avatar } from './Avatar'
import { ConfirmDialog } from './ConfirmDialog'
import { check, checkAll, effective, type Field } from './validate'
import { DatePicker } from './DatePicker'

export { Avatar, ConfirmDialog }

// Classeur animé (@lucasmarkes/hairline, ~210 Ko) : chargé seulement quand une liste de fichiers vide s'affiche.
const PixelDrawer = lazy(() => import('@/components/ui/hairline-drawer'))

// ---------- Boutons ----------
export function Btn({ children, icon, kind = 'outline', onClick, to, type = 'button', small, disabled, label }: {
  children?: ReactNode; icon?: IconName; kind?: 'primary' | 'outline' | 'ghost' | 'soft' | 'danger'; onClick?: () => void; to?: string
  type?: 'button' | 'submit'; small?: boolean; disabled?: boolean; label?: string /* nom lu quand le bouton n'a qu'une icône */
}) {
  const { user } = useMock()
  if (to && !(user && reach(user.role, to))) return null // bouton-lien vers un écran refusé à ce rôle : pas montré
  const cls = `b b-${kind}${small ? ' b-sm' : ''}${children ? '' : ' b-icon'}`
  const inner = <>{icon && <Icon name={icon} size={small ? 15 : 17} />}{children}</>
  if (to) return <a className={cls} href={`#${to}`}>{inner}</a>
  return <button type={type} className={cls} onClick={onClick} disabled={disabled} aria-label={label} title={label}>{inner}</button>
}

export function AvatarStack({ names }: { names: string[] }) {
  if (!names.length) return <span className="muted">Personne</span>
  return <span className="stack" aria-label={names.join(', ')}>{names.slice(0, 4).map((n) => <Avatar key={n} name={n} size={26} />)}{names.length > 4 && <span className="stack-more">+{names.length - 4}</span>}</span>
}

// ---------- Page : barre supérieure (version A) ou bandeau titre + outils (version B) ----------
export function Page({ title, back, actions, filters, lead, children, wide, readOnly }: {
  title: string; back?: { to: string; label: string }; actions?: ReactNode; filters?: ReactNode; children: ReactNode; wide?: boolean
  /** Mention « lecture seule », posée d'office quand le rôle ne peut que lire cet écran. Texte : la préciser ; `false` : l'écarter. */
  readOnly?: string | false
  /** Ligne d'identité de la fiche (statut, adresse, dates) : à gauche des boutons, sur la même rangée. */
  lead?: ReactNode
}) {
  const { settings, user, go, path } = useMock()
  const [panel, setPanel] = useState(false)
  // lecture seule : annoncée seulement si un autre rôle peut écrire sur cet écran
  const here = match(path)?.screen.access
  const reads = user && readOnly !== false && here?.[user.role] === 'r' && Object.values(here).includes('w')
  const unread = notifications.filter((n) => !n.read).length
  useEffect(() => { document.title = `${title} · BuildWise${LIVE ? '' : ' (maquette)'}` }, [title])

  const search = (
    <form className="top-search" role="search" onSubmit={(e) => { e.preventDefault(); go(`/recherche?q=${encodeURIComponent(String(new FormData(e.currentTarget).get('q')))}`) }}>
      <Icon name="search" size={17} />
      <input name="q" type="search" placeholder="Rechercher un chantier, un ouvrier, un matériau…" aria-label="Rechercher" />
    </form>
  )

  return (
    <>
      {settings.version === 'A' ? (
        <header className="topbar">
          <div className="topbar-title">
            {back && <a className="back" href={`#${back.to}`}><Icon name="arrowLeft" size={15} />{back.label}</a>}
            <h1>{title}</h1>
          </div>
          {search}
          <button type="button" className="bell" aria-label={`Notifications, ${unread} non lues`} onClick={() => setPanel(true)}>
            <Icon name="bell" />{unread > 0 && <span className="badge">{unread}</span>}
          </button>
          {user && (
            <a className="top-user" href="#/profil">
              <Avatar name={user.fullName} size={38} />
              <span><strong>{roleLabel[user.role]}</strong><span>{user.fullName}</span></span>
            </a>
          )}
        </header>
      ) : (
        <header className="topbar">
          <div className="topbar-title">
            {back && <a className="back" href={`#${back.to}`}><Icon name="arrowLeft" size={15} />{back.label}</a>}
            <h1>{title}</h1>
          </div>
          {settings.version === 'B' && <div className="topbar-tools">{filters}{actions}</div>}
        </header>
      )}
      {/* v3 : la barre du haut ne porte que le titre ; filtres et boutons de la page passent dans la rangée sous elle */}
      {settings.version !== 'B' && (filters || actions || lead) && <div className="toolbar">{lead}{filters}<span className="grow" />{actions && <div className="tool-actions">{actions}</div>}</div>}
      {settings.version === 'B' && lead && <div className="toolbar">{lead}</div>}
      <div className={`page${wide ? ' page-wide' : ''}`}>{reads && <ReadOnlyNote text={readOnly || undefined} />}{children}</div>
      <NotificationPanel open={panel} onClose={() => setPanel(false)} />
    </>
  )
}

// Ouvre le panneau des notifications depuis la barre latérale (version B)
export function useNotificationPanel() {
  const [open, setOpen] = useState(false)
  return { open, show: () => setOpen(true), node: <NotificationPanel open={open} onClose={() => setOpen(false)} /> }
}

// ---------- États de données ----------
export function Skeleton({ rows = 4 }: { rows?: number }) {
  return <div className="skel" aria-busy="true" aria-label="Chargement">{Array.from({ length: rows }, (_, i) => <span key={i} style={{ width: `${92 - (i % 3) * 14}%` }} />)}</div>
}
export function EmptyState({ text = 'Rien à afficher pour le moment.', action }: { text?: string; action?: ReactNode }) {
  return <div className="state"><Icon name="layers" size={26} /><p>{text}</p>{action}</div>
}
export function ErrorState() {
  const { set, live, reload } = useMock()
  return (
    <div className="state state-error" role="alert">
      <Icon name="warning" size={26} />
      <p>Le service ne répond pas. Les données affichées ailleurs restent valables.</p>
      <Btn small icon="arrowRight" onClick={() => { set({ data: 'loading' }); if (live) reload().finally(() => set({ data: 'filled' })); else setTimeout(() => set({ data: 'filled' }), 1300) }}>Réessayer</Btn>
    </div>
  )
}

// Contenu d'un bloc selon l'état choisi dans la barre de la maquette
export function Data({ children, rows, empty }: { children: ReactNode; rows?: number; empty?: string }) {
  const { settings } = useMock()
  // le vrai contenu reste en place, invisible : le bloc garde sa taille et rien ne saute quand les données arrivent
  if (settings.data === 'loading') return <div className="wait"><div className="wait-real" aria-hidden="true" inert>{children}</div><Skeleton rows={rows} /></div>
  if (settings.data === 'empty') return <EmptyState text={empty} />
  if (settings.data === 'error') return <ErrorState />
  return <>{children}</>
}

// ---------- Bloc (carte) ----------
export function Block({ title, info, link, tools, children, className = '', flush }: {
  title?: string; info?: string; link?: { to: string; label?: string }; tools?: ReactNode; children: ReactNode; className?: string; flush?: boolean
}) {
  const id = useId(), { user } = useMock()
  if (link && !(user && reach(user.role, link.to))) link = undefined
  return (
    <section className={`block ${className}`} aria-labelledby={title ? id : undefined}>
      {(title || tools || link) && (
        <header className="block-head">
          {title && <h2 id={id}>{title}{info && <span className="info" title={info}><Icon name="info" size={16} /></span>}</h2>}
          <div className="block-tools">
            {tools}
            {link && <a className="see-all" href={`#${link.to}`}>{link.label ?? 'Tout voir'}<Icon name="arrowUpRight" size={15} /></a>}
          </div>
        </header>
      )}
      <div className={flush ? 'block-body flush' : 'block-body'}>{children}</div>
    </section>
  )
}

// ---------- Indicateurs ----------
// ring : part de 0 à 1, en jauge autour de l'icône
export interface Stat { label: string; value: string; icon?: IconName; delta?: string; down?: boolean; note?: string; tone?: 'danger' | 'ok' | 'warn' | 'spark'; visual?: ReactNode; ring?: number; of?: string /* service d'où vient le chiffre : inconnu s'il n'a pas répondu */ }
/** Le chiffre compte jusqu'à sa valeur, dans son format d'origine (« 38 % », « 5 250 000 DT ») ; s'il change, il repart de l'ancien. */
function CountUp({ text }: { text: string }) {
  const ref = useRef<HTMLSpanElement>(null), from = useRef(0)
  useEffect(() => {
    const el = ref.current!, m = /\d+(?:\s\d{3})*(?:,\d+)?/.exec(text)
    if (!m || prefersReducedMotion()) return
    const to = Number(m[0].replace(/\s/g, '').replace(',', '.')), d = m[0].split(',')[1]?.length ?? 0, a = from.current, t0 = performance.now()
    let raf = 0
    const step = (now: number) => {
      const p = Math.min(1, (now - t0) / 900), v = a + (to - a) * (1 - (1 - p) ** 3)
      from.current = v
      el.textContent = p < 1 ? text.slice(0, m.index) + v.toLocaleString('fr-FR', { minimumFractionDigits: d, maximumFractionDigits: d }) + text.slice(m.index + m[0].length) : text
      if (p < 1) raf = requestAnimationFrame(step)
    }
    raf = requestAnimationFrame(step)
    return () => { cancelAnimationFrame(raf); el.textContent = text }
  }, [text])
  return <span ref={ref}>{text}</span>
}
export function StatTiles({ items: given }: { items: Stat[] }) {
  const items = given.map((s) => (s.of && missing.has(s.of) ? { label: s.label, icon: s.icon, value: '—', note: 'Donnée indisponible' } as Stat : s))
  const { settings } = useMock()
  const loading = settings.data === 'loading', C = settings.version === 'C', filled = settings.data === 'filled'
  // le premier indicateur sans alerte est le chiffre principal, en bleu ; en chargement, aucune couleur : l'orange est déjà un résultat
  const lead = C && !loading ? items.findIndex((s) => !s.tone) : -1
  return (
    <dl className="stats" style={{ ['--n' as string]: items.length }}>
      {items.map((s, i) => {
        const tone = i === lead ? 'blue' : loading || (C && settings.data === 'empty' && s.tone === 'spark') ? undefined : s.tone
        const body = <>
          <div className="stat-top">
            <dt>{s.label}</dt>
            {s.icon && (s.ring !== undefined && (filled || loading)
              ? <span className="stat-ring" aria-hidden="true"><Ring value={loading ? 0 : s.ring} tone={tone === 'spark' ? 'var(--on-spark)' : undefined}><Icon name={s.icon} size={22} weight="duotone" /></Ring></span>
              : <span className="stat-icon" aria-hidden="true"><Icon name={s.icon} size={C ? 24 : 19} weight={C ? 'duotone' : undefined} /></span>)}
          </div>
          <dd className={s.value.length > 9 ? 'long' : undefined}>{loading ? <span>{s.value}</span> : settings.data === 'empty' ? '0' : C ? <CountUp text={s.value} /> : s.value}</dd>
          {s.visual && (filled || loading) && <div className="stat-visual">{s.visual}</div>}
          {(s.delta || s.note) && (
            <p className="stat-foot">
              <span>{settings.data === 'empty' ? 'Aucune donnée' : s.note ?? 'Mois précédent'}</span>
              {s.delta && (filled || loading) && <span className={s.down ? 'neg' : 'pos'}>{s.delta}</span>}
            </p>
          )}
        </>
        return (
          <div className={`stat${tone ? ` tone-${tone}` : ''}`} key={s.label} style={{ ['--i' as string]: i }}>
            {body}
            {C && !loading && <Flip to={tone === 'spark' ? 'white' : tone === 'blue' ? 'orange' : 'blue'} intro={i}>{body}</Flip>}
          </div>
        )
      })}
    </dl>
  )
}

// ---------- Tableau ----------
export interface Col<T> { label: string; cell: (row: T) => ReactNode; head?: boolean; num?: boolean }
/** `rowTo` : la ligne ouvre cette adresse si le rôle peut l'ouvrir, sinon elle reste du texte. `onRow` : autre action. */
export function DataTable<T>({ cols, rows, onRow, rowTo, label, empty }: { cols: Col<T>[]; rows: T[]; onRow?: (row: T) => void; rowTo?: (row: T) => string; label: string; empty?: string }) {
  const { settings, user, go } = useMock()
  if (rowTo && rows.length && user && reach(user.role, rowTo(rows[0]))) onRow = (r) => go(rowTo(r))
  if (settings.data === 'filled' && rows.length === 0) return <EmptyState text={empty ?? 'Aucune ligne ne correspond aux filtres.'} />
  const table = (
    <div className="table-wrap" tabIndex={0} role="region" aria-label={label}>
      <table>
        <thead><tr>{cols.map((c) => <th key={c.label} scope="col" className={c.num ? 'r' : undefined}>{c.label}</th>)}</tr></thead>
        <tbody>
          {rows.map((r, i) => (
            <tr key={i} className={onRow ? 'link-row' : undefined} onClick={onRow ? () => onRow(r) : undefined}>
              {cols.map((c, j) => (c.head
                ? <th key={j} scope="row">{onRow ? <button type="button" className="row-link" onClick={(e) => { e.stopPropagation(); onRow(r) }}>{c.cell(r)}</button> : c.cell(r)}</th>
                : <td key={j} data-label={c.label} className={c.num ? 'r' : undefined}>{c.cell(r)}</td>))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
  return settings.data === 'filled' ? table : <Data rows={Math.min(rows.length + 1, 10)} empty={empty}>{table}</Data>
}

// ---------- Statut et avancement ----------
export function Pill({ tone, children }: { tone: 'accent' | 'ok' | 'warn' | 'danger' | 'muted'; children: ReactNode }) {
  return <span className={`pill pill-${tone}`}>{children}</span>
}
export function Progress({ value, tone }: { value: number; tone?: 'danger' | 'ok' }) {
  return (
    <span className={`prog${tone ? ` prog-${tone}` : ''}`}>
      <span className="prog-bar" role="progressbar" aria-valuenow={value} aria-valuemin={0} aria-valuemax={100} aria-label="Avancement"><span className={value >= 100 ? 'is-full' : undefined} style={{ width: `${Math.min(value, 100)}%` }} /></span>
      {value} %
    </span>
  )
}
export function Stars({ value }: { value: number }) {
  return <span className="stars" aria-label={`${value.toLocaleString('fr-FR')} sur 5`}><Icon name="reviews" size={14} weight="fill" />{value.toLocaleString('fr-FR', { minimumFractionDigits: 1 })}</span>
}

// ---------- Formulaire ----------
export type { Field } from './validate'
/** Saisie pas encore enregistrée : le navigateur demande confirmation avant un rechargement ou la fermeture de l'onglet. */
export function useLeaveGuard(unsaved: () => boolean) {
  const ask = useRef(unsaved)
  ask.current = unsaved
  useEffect(() => {
    const warn = (e: BeforeUnloadEvent) => { if (ask.current()) { e.preventDefault(); e.returnValue = '' } }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [])
}
/** Mot de passe : l'œil du formulaire de connexion montre ce qui est tapé. Les autres champs passent tels quels. */
function Reveal({ on, children }: { on: boolean; children: (type?: 'text') => ReactNode }) {
  const [shown, setShown] = useState(false)
  if (!on) return children()
  return (
    <span className="reveal">
      {children(shown ? 'text' : undefined)}
      <button type="button" aria-pressed={shown} aria-label="Afficher le mot de passe" title="Afficher le mot de passe" onClick={() => setShown((s) => !s)}><Icon name={shown ? 'eye' : 'eyeOff'} size={18} /></button>
    </span>
  )
}
/** `onSubmit` fait l'appel ; s'il échoue, le refus s'affiche sous le champ que le service nomme, et rien n'est effacé.
 *  `keep` : ne pas vider le formulaire après la réussite. Règles de saisie : ./validate. */
export function FormPanel({ fields, submit, done, onDone, onSubmit, keep, cols = 2 }: { fields: Field[]; submit: string; done: string; onDone?: () => void; onSubmit?: (values: Values, changed: Values) => Promise<unknown>; keep?: boolean; cols?: number }) {
  const { toast } = useMock()
  const id = useId()
  const [busy, setBusy] = useState(false), [err, setErr] = useState<ApiError | null>(null), [round, setRound] = useState(0)
  const formRef = useRef<HTMLFormElement>(null)
  const [bad, setBad] = useState<Record<string, string>>({}) // refus du contrôle de saisie, par champ
  // listes et dates : valeurs suivies en direct, pour que le calendrier d'une date tienne compte des autres champs (début d'une période,
  // ouvrier et tâche choisis). `touched` : rien n'est reproché à un formulaire que personne n'a encore touché.
  const byName = (name: string) => fields.find((f) => f.name === name)
  const initial = () => Object.fromEntries(fields.filter((f) => f.type === 'select' || f.type === 'date').map((f) => { const o = f.options?.[0]; return [f.name, f.value ?? (f.type === 'select' && o ? (typeof o === 'string' ? o : o[0]) : '')] }))
  const [vals, setVals] = useState<Values>(initial), [touched, setTouched] = useState(false)
  const setVal = (name: string, value: string, also?: Values) => {
    setVals((v) => ({ ...v, ...also, [name]: value })); setTouched(true); dirty.current = true
    // un refus posé sur une date à l'envoi dépendait des autres choix : il se recalcule en direct, l'ancien ne reste pas affiché
    setBad((b) => Object.fromEntries(Object.entries(b).filter(([k]) => byName(k)?.type !== 'date')))
  }
  const [jump, setJump] = useState(0) // un envoi refusé : le premier champ en cause reprend le focus
  const dirty = useRef(false) // quelque chose a été saisi et pas encore enregistré
  useLeaveGuard(() => dirty.current)
  useEffect(() => { if (jump) formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus() }, [jump])
  // appui sur le bouton d'envoi : pas de message au champ quitté, il déplacerait le bouton sous le doigt et le clic serait perdu
  const pressing = useRef(false)
  /** Sortie d'un champ : son message. Pendant la frappe : seulement pour retirer un message devenu faux. */
  const look = (e: { currentTarget: HTMLInputElement | HTMLTextAreaElement; type: string }) => {
    const el = e.currentTarget, f = byName(el.name)
    if (!f || (e.type === 'blur' && pressing.current)) return
    const m = check(f, el.value, el.validity.badInput)
    if (e.type === 'blur' || (bad[f.name] && !m)) setBad((b) => (b[f.name] === m || (!m && !b[f.name]) ? b : { ...b, [f.name]: m }))
    if (e.type !== 'blur') dropServer(f.name)
  }
  /** Le champ vient d'être corrigé : le refus que le service avait posé dessus n'a plus lieu d'être affiché. */
  const dropServer = (name: string) => { if (err?.fields[name]) setErr((x) => x && new ApiError(x.status, x.message, Object.fromEntries(Object.entries(x.fields).filter(([k]) => k !== name)))) }
  const read = (form: HTMLFormElement): Values => { const data = new FormData(form); return Object.fromEntries(fields.map((f) => [f.name, f.type === 'checks' ? data.getAll(f.name).join(',') : String(data.get(f.name) ?? '')])) }
  // valeurs à l'ouverture : une modification n'envoie que ce que la personne a changé, sans effacer ce qu'une autre vient d'enregistrer
  const before = useRef<Values>({})
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { if (formRef.current) before.current = read(formRef.current) }, [round])
  async function send(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const form = e.currentTarget, values = read(form), changed = Object.fromEntries(Object.entries(values).filter(([k, v]) => v !== before.current[k]))
    const refused = checkAll(fields, values, (name) => Boolean((form.elements.namedItem(name) as HTMLInputElement | null)?.validity?.badInput))
    setBad(refused)
    if (Object.keys(refused).length) { setErr(null); setJump((j) => j + 1); return }
    for (const f of fields) if (f.type !== 'password' && f.type !== 'checks') { values[f.name] = values[f.name].trim(); if (f.name in changed) changed[f.name] = values[f.name] }
    if (!onSubmit) { toast(`${done} (maquette : rien n’est envoyé)`); setRound((r) => r + 1); setVals(initial()); setTouched(false); onDone?.(); return }
    setBusy(true); setErr(null)
    try {
      await onSubmit(values, changed)
      dirty.current = false
      before.current = read(form)
      toast(done)
      if (!keep) { setRound((r) => r + 1); setVals(initial()); setTouched(false) } // nouveau formulaire, listes comprises
      onDone?.()
    } catch (x) {
      setErr(x instanceof ApiError ? x : new ApiError(0, x instanceof Error ? x.message : 'L’enregistrement a échoué.'))
      setJump((j) => j + 1)
    } finally { setBusy(false) }
  }
  const known = new Set(fields.map((f) => f.name))
  const others = err ? Object.entries(err.fields).filter(([k]) => !known.has(k)).map(([k, v]) => `${k} : ${v}`) : []
  const count = Object.values(bad).filter(Boolean).length
  const one = (f: Field) => {
    const fid = `${id}-${f.name}`, msg = bad[f.name] || err?.fields[f.name], errId = msg ? `${fid}-err` : undefined
    const note = msg && <small id={errId} className="field-err">{msg}</small>
    const opts = (f.options ?? []).map((o) => (typeof o === 'string' ? { label: o } : { value: o[0], label: o[1] }))
    // liste : composant Pixel Select (son propre libellé et son champ caché pour le formulaire)
    if (f.type === 'select' && !opts.length) return <label key={f.name}><span>{f.label}</span><input disabled value="Aucun choix pour le moment" readOnly /></label>
    if (f.type === 'select') return <PxSelect key={f.name} name={f.name} label={f.label} defaultValue={f.value} options={opts} onValueChange={(v) => setVal(f.name, v)} hint={msg && <span className="field-err">{msg}</span>} />
    if (f.type === 'checks') {
      const on = new Set((f.value ?? '').split(',').filter(Boolean))
      return (
        <fieldset key={f.name} className="checks span-all" aria-describedby={errId}>
          <legend>{f.label}</legend>
          {opts.map((o) => <label key={o.value ?? o.label}><input type="checkbox" name={f.name} value={o.value ?? o.label} defaultChecked={on.has(o.value ?? o.label)} /><span>{o.label}</span></label>)}
          {note}
        </fieldset>
      )
    }
    // date : calendrier de la maquette (pas dans un <label> : un clic dans le calendrier rouvrirait le champ)
    if (f.type === 'date') {
      const e = effective(f, vals), lv = e.lv, day = vals[f.name] ?? ''
      const lo = e.min as string, hi = e.max as string
      // reproche en direct : la date ne tient plus avec le reste (autre tâche choisie, début déplacé), sans attendre l'envoi
      const now = msg || (touched && day ? check(e, day) || lv.refuse || '' : ''), nowId = now ? `${fid}-err` : undefined
      const why = (d: string) => (d < lo ? (f.startsWith && vals[f.startsWith] === lo ? `Avant le début de la période (${lo.split('-').reverse().join('/')})` : lv.minWhy) : d > hi ? lv.maxWhy : lv.note?.(d))
      return (
        <div key={f.name} className="lbl">
          <span id={`${fid}-l`}>{f.label}</span>
          <DatePicker id={fid} name={f.name} label={f.label} value={day} min={lo} max={hi} required={f.required} invalid={Boolean(now)} describedBy={nowId ?? (touched && lv.warn ? `${fid}-warn` : undefined)}
            from={f.startsWith ? vals[f.startsWith] ?? '' : undefined} to={f.endsWith ? vals[f.endsWith] ?? '' : undefined} note={why} hint={lv.hint}
            onChange={(d) => {
              // un début posé après la fin : la fin le suit, la période ne peut pas être à l'envers
              const end = f.endsWith && vals[f.endsWith] && vals[f.endsWith] < d ? { [f.endsWith]: d } : undefined
              setVal(f.name, d, end); setBad((b) => ({ ...b, [f.name]: '', ...(end ? { [f.endsWith!]: '' } : {}) })); dropServer(f.name)
            }} />
          {now ? <small id={nowId} className="field-err">{now}</small> : touched && lv.warn && <small id={`${fid}-warn`} className="field-warn"><Icon name="info" size={14} />{lv.warn}</small>}
        </div>
      )
    }
    return (
      <label key={f.name} htmlFor={fid} className={f.type === 'textarea' ? 'span-all' : undefined}>
        <span>{f.label}</span>
        {f.type === 'textarea' ? (
          <textarea id={fid} name={f.name} rows={3} defaultValue={f.value} aria-invalid={Boolean(msg)} aria-describedby={errId} onBlur={look} onInput={look} />
        ) : f.type === 'range' ? (
          <RangeField id={fid} f={f} />
        ) : (
          <Reveal on={f.type === 'password'}>{(type) => <input id={fid} name={f.name} type={type ?? f.type ?? 'text'} defaultValue={f.value} min={f.min} max={f.max} step={f.step}
            inputMode={f.type === 'number' ? (f.step === 1 ? 'numeric' : 'decimal') : undefined} aria-required={f.required || undefined} autoComplete={f.autoComplete} spellCheck={f.type === 'email' ? false : undefined}
            aria-invalid={Boolean(msg)} aria-describedby={errId} onBlur={look} onInput={look} />}</Reveal>
        )}
        {note}
      </label>
    )
  }
  // champs voisins d'un même `group` : une seule rangée sous un titre commun (les cinq critères d'un avis)
  const blocks: (Field | Field[])[] = []
  for (const f of fields) {
    const last = blocks[blocks.length - 1]
    if (f.group && Array.isArray(last) && last[0].group === f.group) last.push(f)
    else blocks.push(f.group ? [f] : f)
  }
  return (
    <form key={round} ref={formRef} className="form" onSubmit={send} onInput={() => { dirty.current = true }} noValidate style={{ ['--cols' as string]: cols }} aria-busy={busy}>
      {blocks.map((b) => (Array.isArray(b) ? <fieldset key={b[0].name} className="form-group span-all"><legend>{b[0].group}</legend><div>{b.map(one)}</div></fieldset> : one(b)))}
      <div role="alert" className="span-all form-alert">
        {err ? <p className="form-err"><Icon name="warning" size={16} weight="fill" />{err.message}{others.length > 0 && ` (${others.join(' ; ')})`}</p>
          : count > 0 && jump > 0 && <p className="form-err"><Icon name="warning" size={16} weight="fill" />{count > 1 ? `${count} champs sont à corriger avant l’envoi.` : 'Un champ est à corriger avant l’envoi.'}</p>}
      </div>
      <div className="form-foot span-all" onPointerDown={() => { pressing.current = true; window.addEventListener('pointerup', () => setTimeout(() => { pressing.current = false }, 50), { once: true }) }}><Btn kind="primary" type="submit" icon="check" disabled={busy}>{busy ? 'Envoi…' : submit}</Btn></div>
    </form>
  )
}
/** Formulaire de modification dans le panneau latéral : pré-rempli, gardé tel quel si le service refuse, fermé à la réussite. */
export function EditDrawer({ open, title, onClose, fields, onSubmit, done = 'Modification enregistrée', submit = 'Enregistrer', children }: { open: boolean; title: string; onClose: () => void; fields: Field[]; onSubmit: (values: Values, changed: Values) => Promise<unknown>; done?: string; submit?: string; children?: ReactNode }) {
  return <Drawer open={open} title={title} onClose={onClose}><FormPanel cols={1} keep submit={submit} done={done} fields={fields} onSubmit={onSubmit} onDone={onClose} />{children}</Drawer>
}
/** Modifier et supprimer, au bout d'une ligne de tableau. Le clic ne déclenche pas l'ouverture de la ligne. */
export function RowActions({ name, onEdit, onDelete }: { name: string; onEdit?: () => void; onDelete?: () => void }) {
  const run = (f: () => void) => (e: { stopPropagation: () => void }) => { e.stopPropagation(); f() }
  return (
    <span className="row-actions">
      {onEdit && <button type="button" className="icon-btn" aria-label={`Modifier ${name}`} title="Modifier" onClick={run(onEdit)}><Icon name="edit" size={16} /></button>}
      {onDelete && <button type="button" className="icon-btn is-danger" aria-label={`Supprimer ${name}`} title="Supprimer" onClick={run(onDelete)}><Icon name="trash" size={16} /></button>}
    </span>
  )
}
function RangeField({ id, f }: { id: string; f: Field }) {
  const [v, setV] = useState(Number(f.value ?? 0))
  return <span className="range"><input id={id} name={f.name} type="range" min={f.min ?? 0} max={f.max ?? 100} step={f.step ?? 5} value={v} onChange={(e) => setV(Number(e.target.value))} /><output htmlFor={id}>{v} %</output></span>
}

// ---------- Panneau latéral (dialog natif : Échap, focus piégé, fond inerte) ----------
export function Drawer({ open, title, onClose, children, footer }: { open: boolean; title: string; onClose: () => void; children: ReactNode; footer?: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null), hid = useId()
  useEffect(() => {
    const d = ref.current
    if (!d) return
    if (open && !d.open) d.showModal()
    if (!open && d.open) d.close()
  }, [open])
  // fermer en cliquant à côté : l'appui ET le relâché doivent être hors du panneau,
  // sinon une sélection de texte relâchée sur le fond le fermerait et perdrait la saisie
  const pressedOut = useRef(false)
  const outside = (e: { clientX: number }) => e.clientX < (ref.current?.querySelector('.drawer-in')?.getBoundingClientRect().left ?? 0)
  return (
    <dialog ref={ref} className="drawer" onClose={onClose} onPointerDown={(e) => { pressedOut.current = outside(e) }} onPointerUp={(e) => { if (pressedOut.current && outside(e)) onClose() }} aria-labelledby={hid}>
      <div className="drawer-in">
        <header className="drawer-head">
          <h1 id={hid}>{title}</h1>
          <button type="button" className="icon-btn" aria-label="Fermer" onClick={onClose}><Icon name="close" /></button>
        </header>
        <div className="drawer-body">{open && children}</div>
        {footer && <footer className="drawer-foot">{footer}</footer>}
      </div>
    </dialog>
  )
}

// ---------- Fichiers ----------
/** `path` (compte réel) : adresse de la liste, ou d'un fichier par son nom. Sans lui : la liste reçue, gardée le temps de la page. */
export function FileList({ files: list, canAdd, path, pdfOnly }: { files: { name: string; label?: string; size?: string; date?: string }[]; canAdd?: boolean; path?: (name?: string) => string; pdfOnly?: boolean }) {
  const { toast, settings, ask } = useMock()
  const [problem, setProblem] = useState('') // dit ici, dans le panneau : un message de l'application attendrait sa fermeture
  const act = async (run: () => Promise<unknown>, done: string) => { try { await run(); setProblem(''); toast(done); return true } catch (e) { setProblem(e instanceof Error ? e.message : 'L’action a échoué.'); return false } }
  const id = useId(), remote = LIVE && path
  const [rows, setRows] = useState(list), [state, setState] = useState<'ok' | 'wait' | 'down'>(remote ? 'wait' : 'ok')
  // le service rend des clés (« certifications/<ouvrier>/<fichier> ») : le nom affiché est le dernier morceau
  // et le service renomme chaque fichier par un identifiant : on affiche « Document 1.pdf », on garde l'identifiant pour les appels
  const read = () => api<string[]>('GET', path!()).then((keys) => { setRows(keys.map((k, i) => { const name = k.split('/').pop() ?? k; return { name, label: `Document ${i + 1}.${name.split('.').pop()}` } })); setState('ok') }, () => setState('down'))
  useEffect(() => { if (remote) read() }, []) // eslint-disable-line react-hooks/exhaustive-deps
  const files = settings.data === 'empty' ? [] : rows
  async function add(f: File) {
    if (!remote) { setRows((r) => [...r, { name: f.name, size: `${Math.max(1, Math.round(f.size / 1024))} Ko` }]); toast(`${f.name} joint (démonstration : rien n’est envoyé)`); return }
    const body = new FormData(); body.append('file', f)
    if (await act(() => api('POST', path(), body), `${f.name} envoyé`)) read()
  }
  const shown = (name: string) => rows.find((r) => r.name === name)?.label ?? name
  async function get(name: string) {
    if (!remote) { toast(`Téléchargement de ${name} (démonstration)`); return }
    await act(async () => {
      const url = URL.createObjectURL(await download(path(name)))
      Object.assign(document.createElement('a'), { href: url, download: shown(name) }).click()
      setTimeout(() => URL.revokeObjectURL(url), 10_000)
    }, `${shown(name)} téléchargé`)
  }
  async function drop(name: string) {
    if (!(await ask(`Supprimer le fichier ${shown(name)} ? Cette action est définitive.`))) return
    if (!remote) { setRows((r) => r.filter((x) => x.name !== name)); return }
    if (await act(() => api('DELETE', path(name)), `Suppression faite : ${shown(name)}`)) read()
  }
  if (state === 'wait') return <Skeleton rows={2} />
  if (state === 'down') return <p className="form-err" role="alert"><Icon name="warning" size={16} weight="fill" />Le stockage des fichiers ne répond pas pour le moment.</p>
  return (
    <div className={files.length ? 'files' : 'files is-empty'}>
      {files.length === 0 && (
        <>
          <Suspense fallback={<span className="px-drawer" aria-hidden="true" style={{ width: 248, height: 244 }} />}>
            <PixelDrawer />
          </Suspense>
          <p className="files-empty"><strong>Aucun fichier ici</strong><span>{canAdd ? `Ajoutez le premier document : ${pdfOnly ? 'PDF' : 'PDF ou photo'}.` : 'Rien n’a encore été joint.'}</span></p>
        </>
      )}
      <ul>
        {files.map((f) => (
          <li key={f.name}>
            <span className="file-ic"><Icon name="file" size={17} /></span>
            <span className="file-name">{f.label ?? f.name}{(f.size || f.date) && <small>{[f.size, f.date].filter(Boolean).join(' · ')}</small>}</span>
            <button type="button" className="icon-btn" aria-label={`Télécharger ${f.label ?? f.name}`} title="Télécharger" onClick={() => get(f.name)}><Icon name="download" size={16} /></button>
            {canAdd && <button type="button" className="icon-btn is-danger" aria-label={`Supprimer ${f.label ?? f.name}`} title="Supprimer" onClick={() => drop(f.name)}><Icon name="trash" size={16} /></button>}
          </li>
        ))}
      </ul>
      {problem && <p className="form-err" role="alert"><Icon name="warning" size={16} weight="fill" />{problem}</p>}
      {canAdd && (
        <label className="b b-soft b-sm file-add" htmlFor={id}>
          <Icon name="upload" size={15} />Ajouter un fichier
          <input id={id} type="file" className="sr-only" accept={pdfOnly ? 'application/pdf' : 'application/pdf,image/*'} onChange={(e) => { const f = e.target.files?.[0]; if (f) add(f); e.target.value = '' }} />
        </label>
      )}
    </div>
  )
}

// ---------- Filtres ----------
export function Select({ label, value, options, onChange, icon }: { label: string; value: string; options: [string, string][]; onChange: (v: string) => void; icon?: IconName }) {
  return (
    <PxSelect
      compact className="filter-px" label={label} value={value} onValueChange={onChange}
      icon={icon && <Icon name={icon} size={16} />} options={options.map(([v, l]) => ({ value: v, label: l }))}
    />
  )
}

export function ReadOnlyNote({ text = 'Lecture seule pour votre rôle : aucune action de modification n’est proposée.' }: { text?: string }) {
  return <p className="ro-note"><Icon name="eye" size={15} />{text}</p>
}

// ---------- Panneau des notifications, ouvert depuis la cloche (service notification) ----------
export function NotificationPanel({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { go, act, user, live, set, reload } = useMock()
  // relues à chaque ouverture ; une nouvelle annonce des données changées : l'écran où elle mène doit les relire aussi
  useEffect(() => {
    if (!open || !live || !user) return
    const before = new Set(notifications.map((n) => n.id))
    void import('../api/live').then((m) => m.load(user, ['notification'])).then(() => { set({}); if (notifications.some((n) => !before.has(n.id))) void reload() })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open])
  const read = (id?: string) => user && act(async () => (await import('../api/actions')).markRead(user, id), id ? 'Notification lue' : 'Tout est marqué comme lu')
  return (
    <Drawer
      open={open} title="Notifications" onClose={onClose}
      footer={<Btn small icon="check" onClick={() => read()}>Tout marquer comme lu</Btn>}
    >
      <Data rows={4} empty="Aucune notification.">
        {notifications.length === 0 && <EmptyState text="Aucune notification." />}
        <ul className="notifs">
          {notifications.map((n) => (
            <li key={n.id} className={n.read ? undefined : 'unread'}>
              <button type="button" onClick={() => { if (!n.read) read(n.id); onClose(); go(n.to) }}>
                <span className="notif-ic" aria-hidden="true"><Icon name="bell" size={16} /></span>
                <span>
                  <strong>{n.title}</strong>
                  <span>{n.message}</span>
                  <small>{n.received}{!n.read && <span className="sr-only">, non lue</span>}</small>
                </span>
              </button>
            </li>
          ))}
        </ul>
      </Data>
    </Drawer>
  )
}
