// Recherche en direct : un panneau par-dessus la page, les résultats du service search pendant la frappe.
import { useEffect, useId, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { useMock } from '../mock/store'
import { alertKindLabel, categoryLabel, costSourceLabel, frDate, LIVE, projects, skillLabel, tnd } from '../mock/data'
import { can, canRead, reach } from '../mock/flow'
import { endpoints } from '../config'
import { stream } from '../api/http'
import { Btn, EmptyState, Skeleton, Stars } from '../ui/kit'
import { Icon, type IconName } from './Icons'
import { ProjectPill, TaskPill } from './common'
import { named, scoreOf, type SearchResponse } from './Search'
import './search-dialog.css'

type Kind = keyof SearchResponse
type Row = { id: string; title: string; sub?: string; meta?: ReactNode; to: string[] }
type Found = { key: string; data?: SearchResponse; error?: string }

const kinds: { kind: Kind; label: string; icon: IconName }[] = [
  { kind: 'projects', label: 'Chantiers', icon: 'sites' }, { kind: 'tasks', label: 'Tâches', icon: 'tasks' },
  { kind: 'workers', label: 'Ouvriers', icon: 'team' }, { kind: 'materials', label: 'Matériaux', icon: 'materials' },
  { kind: 'budgets', label: 'Budgets', icon: 'budget' }, { kind: 'alerts', label: 'Alertes', icon: 'alert' },
]
const RECENT = 'bw-recherches'
const recent = (user: string): string[] => { try { return JSON.parse(sessionStorage.getItem(`${RECENT}:${user}`) ?? '[]') } catch { return [] } }
const all = (q: string) => `/recherche?q=${encodeURIComponent(q)}`

/** `to` : la première adresse permise au rôle sera la bonne (la direction n'ouvre pas une tâche, mais son chantier). */
const rowsOf: { [K in Kind]-?: (x: NonNullable<SearchResponse[K]>[number]) => Row } = {
  projects: (x) => ({ id: x.id, title: x.name, meta: <ProjectPill s={x.status} />, to: [`/chantiers/${x.id}`] }),
  tasks: (x) => ({ id: x.id, title: x.name, sub: `${x.project} · fin prévue le ${frDate(x.plannedEnd)}`, meta: <TaskPill s={x.status} />, to: [`/taches/${x.id}`, `/chantiers/${x.projectId}`] }),
  workers: (x) => ({ id: x.id, title: x.fullName, sub: x.skills.map((s) => skillLabel[s] ?? s).join(', '), meta: scoreOf(x) ? <Stars value={scoreOf(x)!} /> : undefined, to: [`/equipe/ouvriers/${x.id}`] }),
  materials: (x) => ({ id: x.id, title: x.name, to: ['/materiaux/catalogue'] }),
  budgets: (x) => ({
    id: x.id, title: `${x.recordType === 'COST' ? 'Dépense' : 'Budget prévu'} · ${categoryLabel[x.category] ?? x.category}`,
    sub: [x.project, x.recordType === 'COST' && x.source && (costSourceLabel[x.source] ?? x.source)].filter(Boolean).join(' · '), meta: tnd(Number(x.amount)), to: [`/budget?chantier=${x.projectId}`],
  }),
  alerts: (x) => ({ id: x.id, title: alertKindLabel[x.kind] ?? x.kind, sub: `${x.project} · ${named(x.detail)}`, to: ['/alertes'] }),
}

export function SearchDialog({ onClose }: { onClose: () => void }) {
  const { user, go } = useMock()
  const ref = useRef<HTMLDialogElement>(null), id = useId()
  const [text, setText] = useState(''), [kind, setKind] = useState<Kind | ''>(''), [active, setActive] = useState(-1)
  const [found, setFound] = useState<Found | null>(null), [again, setAgain] = useState(0)
  const q = text.trim(), ready = q.length > 1, key = `${kind}|${q}`, stale = ready && found?.key !== key
  useEffect(() => { const d = ref.current; if (d && !d.open) d.showModal() }, [])
  // précédent ou suivant du navigateur : la page change, le panneau se ferme
  useEffect(() => { const off = () => ref.current?.close(); addEventListener('hashchange', off); return () => removeEventListener('hashchange', off) }, [])
  // une demande par pause de frappe ; la précédente est abandonnée, ses résultats restent affichés en attendant, sans pouvoir s'ouvrir
  useEffect(() => {
    setActive(-1)
    if (!LIVE || !ready) { setFound(null); return }
    const stop = new AbortController()
    const later = setTimeout(() => {
      stream('GET', endpoints.search(q, kind || undefined, kind ? 20 : 4), undefined, stop.signal).then((r) => r.json()).then(
        (data: SearchResponse) => { if (!stop.signal.aborted) setFound({ key, data }) },
        (e: unknown) => { if (!stop.signal.aborted) setFound({ key, error: e instanceof Error ? e.message : 'La recherche est indisponible.' }) },
      )
    }, 160)
    return () => { clearTimeout(later); stop.abort() }
  }, [key, ready, again])
  if (!user) return null

  const role = user.role
  const tabs = kinds.filter((k) => (k.kind === 'alerts' ? can(role, 'alerts') : canRead(role, k.kind === 'budgets' ? 'budget' : k.kind)))
  const pick = (r: Row) => ({ ...r, href: r.to.find((to) => reach(role, to)) })
  const groups = ready
    ? tabs.map((k) => ({ ...k, rows: ((found?.data?.[k.kind] ?? []) as never[]).map((x) => pick(rowsOf[k.kind](x))) })).filter((g) => g.rows.length)
    : [{ ...kinds[0], rows: projects.slice(0, 5).map((p) => pick({ id: p.id, title: p.name, sub: p.city, meta: <ProjectPill s={p.status} />, to: [`/chantiers/${p.id}`] })) }].filter((g) => g.rows.length)
  const links = groups.flatMap((g) => g.rows).map((r) => r.href ?? '')
  const past = recent(user.id)

  const leave = (to: string) => {
    if (ready) sessionStorage.setItem(`${RECENT}:${user.id}`, JSON.stringify([q, ...past.filter((x) => x !== q)].slice(0, 5)))
    // un autre panneau est ouvert dessous (notifications, fiche) : fermé d'abord, car sa fermeture peut changer d'adresse
    const under = [...document.querySelectorAll<HTMLDialogElement>('dialog:modal')].filter((d) => d !== ref.current)
    ref.current?.close()
    void Promise.all(under.map((d) => new Promise((done) => { d.addEventListener('close', done, { once: true }); d.close() }))).then(() => go(to))
  }
  const onKey = (e: KeyboardEvent) => {
    if (e.nativeEvent.isComposing) return
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      if (!links.length || stale) return
      const next = e.key === 'ArrowDown' ? (active + 1) % links.length : active < 1 ? links.length - 1 : active - 1
      setActive(next)
      document.getElementById(`${id}-${next}`)?.scrollIntoView({ block: 'nearest' })
    } else if (e.key === 'Enter') {
      e.preventDefault()
      if (links[active] && !stale) leave(links[active])
      else if (ready) leave(all(q))
    }
  }

  let n = -1
  return (
    <dialog ref={ref} className="find" aria-label="Recherche" onClose={onClose} {...({ closedby: 'any' } as object)}>
      <div className="find-bar">
        <Icon name="search" size={19} />
        <input type="text" value={text} onChange={(e) => setText(e.target.value)} onKeyDown={onKey} autoFocus autoComplete="off" spellCheck={false} enterKeyHint="search" maxLength={100}
          placeholder="Chantier, tâche, ouvrier, matériau…" role="combobox" aria-label="Rechercher" aria-autocomplete="list" aria-expanded={links.length > 0} aria-controls={`${id}-list`} aria-activedescendant={active < 0 ? undefined : `${id}-${active}`} />
        <button type="button" className="icon-btn" aria-label="Fermer" onClick={() => ref.current?.close()}><Icon name="close" /></button>
      </div>
      <div className="seg find-tabs" role="radiogroup" aria-label="Type de résultat">
        {[{ kind: '' as const, label: 'Tout' }, ...tabs].map((k) => <label key={k.kind}><input type="radio" name={`${id}-kind`} checked={kind === k.kind} onChange={() => setKind(k.kind)} /><span>{k.label}</span></label>)}
      </div>
      <div className="find-body" aria-busy={stale}>
        {!ready && past.length > 0 && (
          <section className="find-past" aria-label="Recherches récentes">
            <h2>Recherches récentes</h2>
            <div className="chips">{past.map((x) => <button type="button" className="chip" key={x} onClick={() => { setText(x); ref.current?.querySelector('input')?.focus() }}>{x}</button>)}</div>
          </section>
        )}
        <div id={`${id}-list`} role="listbox" aria-label="Résultats" className="find-list" inert={stale}>
          {groups.map((g) => (
            <div role="group" aria-labelledby={`${id}-${g.kind}`} key={g.kind}>
              <h2 id={`${id}-${g.kind}`}>{g.label}</h2>
              {g.rows.map((r) => {
                const i = ++n
                return (
                  <a key={r.id} id={`${id}-${i}`} role="option" aria-selected={i === active} tabIndex={-1} className="find-row" href={r.href ? `#${r.href}` : undefined}
                    onPointerMove={() => setActive(i)} onClick={(e) => { if (e.ctrlKey || e.metaKey) return; e.preventDefault(); if (r.href) leave(r.href) }}>
                    <span className="find-icon"><Icon name={g.icon} size={18} weight="duotone" /></span>
                    <span className="find-text"><strong>{r.title}</strong>{r.sub && <span>{r.sub}</span>}</span>
                    {r.meta && <span className="find-meta">{r.meta}</span>}
                    <Icon name="arrowUpRight" size={15} />
                  </a>
                )
              })}
            </div>
          ))}
        </div>
        {ready && !groups.length && (
          !LIVE ? <EmptyState text="Connectez-vous pour rechercher dans le service Search." /> :
          found?.error ? <EmptyState text={found.error} action={<Btn small onClick={() => setAgain((n) => n + 1)}>Réessayer</Btn>} /> :
          !stale ? <EmptyState text={`Aucun résultat pour « ${q} ».`} /> : <Skeleton rows={4} />
        )}
      </div>
      {ready && links.length > 0 && <footer className="find-foot"><a className="b b-ghost" href={`#${all(q)}`} onClick={(e) => { e.preventDefault(); leave(all(q)) }}>Voir tous les résultats<Icon name="arrowRight" size={16} /></a></footer>}
      <p className="sr-only" role="status">{ready && !stale && !found?.error ? `${links.length} résultats` : ''}</p>
    </dialog>
  )
}
