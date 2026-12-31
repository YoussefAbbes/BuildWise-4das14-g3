// Structure commune : barre latérale (A = BMS claire, B = BuildIQ sombre), zone principale, routage avec droits par rôle.
import { lazy, Suspense, useCallback, useEffect, useId, useState, useSyncExternalStore, type ReactNode } from 'react'
import type { View } from '../assistant/contract'
import { Brand, Icon, type IconName } from '../screens/Icons'
import { useMock } from '../mock/store'
import { can, match, nav, screenById, type ScreenId } from '../mock/flow'
import { alerts, companyName, missing, notifications, roleLabel, type Role } from '../mock/data'
import { Avatar, Btn, EmptyState, Page, useNotificationPanel } from '../ui/kit'
import { Dissolve } from '../ui/Dissolve'
import { Flip } from '../ui/Flip'
import { preloadRoute, routes } from '../screens/routes'
import { Logo } from '../ui/Logo'
export { Toasts } from '../ui/Toasts'

const ErrorPage = lazy(() => import('../ui/ErrorPage').then((m) => ({ default: m.ErrorPage })))
const SideA = lazy(() => import('./LegacySides').then((m) => ({ default: m.SideA })))
const SideB = lazy(() => import('./LegacySides').then((m) => ({ default: m.SideB })))

const SearchDialog = lazy(() => import('../screens/SearchDialog').then((m) => ({ default: m.SearchDialog })))
const Assistant = lazy(() => import('../assistant/Assistant').then((m) => ({ default: m.Assistant })))

// Sous cette largeur, l'assistant ouvert à côté de la page et la barre dépliée laisseraient moins d'environ 880 px à la page.
const TIGHT = '(max-width: 1631px)'
const onTight = (changed: () => void) => { const m = matchMedia(TIGHT); m.addEventListener('change', changed); return () => m.removeEventListener('change', changed) }

/** Services sans lesquels un écran n'a rien à montrer. */
const source: Partial<Record<ScreenId, string[]>> = {
  projects: ['planning'], project: ['planning'], tasks: ['planning'], task: ['planning'], planning: ['planning'], budget: ['planning', 'budget'],
  assignments: ['planning', 'workforce'], timesheets: ['planning', 'workforce'], reviews: ['evaluation'],
  catalog: ['materials'], stock: ['materials'], shortages: ['materials'], orders: ['materials'], dashboard: ['planning'],
}

export default function Shell() {
  const { user, path, settings, set, down, reload, live } = useMock()
  const found = match(path)
  const [navOpen, setNavOpen] = useState(() => matchMedia('(min-width: 861px)').matches)
  const [pinned, setPinned] = useState(false)
  // Assistant ouvert dans une fenêtre étroite : la barre se replie, et revient à sa fermeture. Un clic sur son bouton l'emporte.
  const [aside, setAside] = useState(false), [choice, setChoice] = useState<boolean | null>(null)
  const tight = useSyncExternalStore(onTight, () => matchMedia(TIGHT).matches)
  const rail = choice ?? (pinned || (aside && tight))
  const onAssistant = useCallback((view: View) => { setAside(view !== 'closed'); if (view === 'closed') setChoice(null) }, [])
  const [row, setRow] = useState<Element | null>(null), [icon, setIcon] = useState<Element | null>(null) // les deux places de son bouton
  const [finding, setFinding] = useState(false)
  const navId = useId()
  // Sur petit écran, le menu se referme après un choix
  useEffect(() => { if (!matchMedia('(min-width: 861px)').matches) setNavOpen(false) }, [path])
  // fenêtre élargie ou rétrécie (rotation d'une tablette, fenêtre redimensionnée) : le menu suit, ouvert en large, replié en étroit
  useEffect(() => {
    const wide = matchMedia('(min-width: 861px)'), follow = () => setNavOpen(wide.matches)
    wide.addEventListener('change', follow)
    return () => wide.removeEventListener('change', follow)
  }, [])
  // Ctrl+K (ou Cmd+K) : la recherche, depuis n'importe quel écran ou panneau ; l'administrateur n'a rien à y lire
  const finds = settings.version === 'C' && Boolean(user) && user?.role !== 'ADMIN'
  useEffect(() => {
    if (!finds) return
    const onKey = (e: KeyboardEvent) => { if ((e.ctrlKey || e.metaKey) && !e.shiftKey && !e.altKey && e.key.toLowerCase() === 'k') { e.preventDefault(); if (!document.querySelector('dialog.confirm[open]')) setFinding(true) } }
    addEventListener('keydown', onKey)
    return () => removeEventListener('keydown', onKey)
  }, [finds])
  if (!user) return null

  let body: ReactNode
  if (settings.outage === 'down') body = <div className="err-wrap"><ErrorPage kind="service-down" onRetry={() => { set({ outage: 'loading' }); setTimeout(() => set({ outage: 'none' }), 1500) }} /></div>
  else if (!found) body = <div className="err-wrap"><ErrorPage kind="404" /></div>
  else if (!can(user.role, found.screen.id)) body = <Missing text={`« ${found.screen.title} » n’est pas accessible au rôle ${roleLabel[user.role]}.`} />
  else if (source[found.screen.id]?.some((s) => missing.has(s))) body = <Page title={found.screen.title}><EmptyState text="Ces données ne sont pas disponibles pour le moment." action={<Btn onClick={reload}>Réessayer</Btn>} /></Page>
  else body = routes[found.screen.id](found.params)

  const current = found?.screen.id
  const activeId: ScreenId | undefined = current === 'project' || current === 'projectNew' ? 'projects' : current === 'task' ? 'tasks' : current === 'worker' ? 'workers' : current

  return (
    <>
    <div className="shell" data-nav={navOpen ? 'open' : 'closed'} data-rail={rail || undefined} data-loading={settings.data === 'loading' || undefined}>
      <aside className="side">
        <div className="side-top">
          {settings.version === 'C'
            ? <a href="#/" className="side-brand side-org" aria-label="BuildWise, tableau de bord" onPointerEnter={() => preloadRoute('dashboard')} onFocus={() => preloadRoute('dashboard')}><Logo /><span className="nav-text">{user.companyId ? companyName(user.companyId) : 'BuildWise'}</span></a>
            : <a href="#/" className="side-brand" aria-label="BuildWise, tableau de bord"><Brand /></a>}
          <span ref={setIcon} style={{ display: 'contents' }} />
          <button type="button" className="icon-btn side-menu-btn" aria-label="Menu de navigation" aria-expanded={navOpen} aria-controls={navId} onClick={() => setNavOpen((o) => !o)}>
            <Icon name="panel" />
          </button>
          {settings.version !== 'A' && ( // B et v3 : la barre se replie en icônes seules
            <button type="button" className="icon-btn side-rail-btn" aria-label={rail ? 'Déplier la barre latérale' : 'Replier la barre latérale'} aria-pressed={rail} onClick={() => { setPinned(!rail); setChoice(aside ? !rail : null) }}>
              <Icon name="collapse" size={14} weight="bold" />
            </button>
          )}
        </div>
        <div className="side-body" id={navId} hidden={!navOpen}>
          {settings.version === 'C'
            ? <SideC activeId={activeId} assistant={live ? <li ref={setRow} /> : null} onSearch={finds ? () => setFinding(true) : undefined} />
            : (
              <Suspense fallback={null}>
                {settings.version === 'A'
                  ? <SideA activeId={activeId} navLinks={<NavLinks activeId={activeId} />} />
                  : <SideB activeId={activeId} navLinks={<NavLinks activeId={activeId} flat />} />}
              </Suspense>
            )}
        </div>
        {settings.version === 'C' && <Dissolve selector=".side-body a:not([aria-current], .side-cta, .side-user a), .side-util button" reach={0.85} />}
      </aside>
      <main className="main" id="main" aria-busy={settings.data === 'loading'}>
        {/* zone d'annonce toujours présente : un lecteur d'écran n'annonce pas de façon fiable une zone qui apparaît déjà remplie */}
        <div role="alert">
          {down.length > 0 && (
            <p className="down-banner">
              <Icon name="warning" size={17} weight="fill" />
              <span>{down.length > 1 ? 'Ces services ne répondent pas' : 'Ce service ne répond pas'} : <strong>{down.join(', ')}</strong>. {missing.size ? `${down.length > 1 ? 'Leurs' : 'Ses'} données ne sont pas affichées` : 'Les dernières données reçues restent affichées'} ; le reste est à jour.</span>
              <Btn small onClick={reload}>Réessayer</Btn>
            </p>
          )}
        </div>
        <Suspense fallback={null}>{body}</Suspense>
      </main>
    </div>
    {finding && <Suspense fallback={null}><SearchDialog onClose={() => setFinding(false)} /></Suspense>}
    {/* hors de la page, rendue inerte en plein écran ; il lui faut une vraie session, pas un compte de démonstration */}
    {/* l'administrateur ne lit aucun chantier : l'assistant n'aurait rien à lui dire */}
    {live && user.role !== 'ADMIN' && <Suspense fallback={null}><Assistant name={user.fullName.split(' ')[0]} slots={{ row, icon }} onView={onAssistant} /></Suspense>}
    </>
  )
}

function NavLinks({ activeId, flat }: { activeId?: ScreenId; flat?: boolean }) {
  const { user, settings } = useMock()
  if (!user) return null
  return (
    <nav aria-label="Navigation principale" className="side-nav">
      {nav.map(([group, ids]) => {
        const visible = ids.filter((id) => can(user.role, id))
        if (!visible.length) return null
        return (
          <div className="nav-group" key={group || 'menu'}>
            {!flat && (group || settings.version !== 'C') && <p className="nav-label">{group || 'Menu'}</p>}
            <ul>
              {visible.map((id) => {
                const s = screenById[id]
                const warm = () => preloadRoute(id)
                return (
                  <li key={id}>
                    <a href={`#${s.pattern}`} aria-current={activeId === id ? 'page' : undefined} title={s.title} onPointerEnter={warm} onFocus={warm}>
                      <Icon name={s.icon} size={settings.version === 'C' ? 21 : 19} weight={settings.version === 'C' ? 'duotone' : activeId === id ? 'fill' : undefined} /><span className="nav-text">{s.title}</span>
                      {settings.version === 'C' && id === 'alerts' && !missing.size && <span className="badge" aria-label={`${alerts.length} ouvertes`}>{alerts.length}</span>}
                    </a>
                  </li>
                )
              })}
            </ul>
          </div>
        )
      })}
    </nav>
  )
}

const mainAction: Partial<Record<Role, [string, string, IconName, ScreenId]>> = {
  PROJECT_MANAGER: ['Nouveau chantier', '/chantiers/nouveau', 'plus', 'projectNew'],
  SITE_MANAGER: ['Pointer des heures', '/equipe/pointage', 'clock', 'timesheets'],
  PURCHASING_MANAGER: ['Passer commande', '/materiaux/commandes', 'truck', 'orders'],
  SUPER_ADMIN: ['Nouveau chantier', '/chantiers/nouveau', 'plus', 'projectNew'],
  ADMIN: ['Ajouter un utilisateur', '/admin/utilisateurs', 'assign', 'users'],
}
function SideC({ activeId, assistant, onSearch }: { activeId?: ScreenId; assistant: ReactNode; onSearch?: () => void }) {
  const { user, signOut } = useMock()
  const notif = useNotificationPanel()
  const unread = notifications.filter((n) => !n.read).length
  if (!user) return null
  const main = mainAction[user.role]
  const util = (id: ScreenId, href: string, icon: IconName, label: string) => {
    const warm = () => preloadRoute(id)
    return <li><a href={href} title={label} aria-current={activeId === id ? 'page' : undefined} onPointerEnter={warm} onFocus={warm}><Icon name={icon} size={21} weight="duotone" /><span className="nav-text">{label}</span></a></li>
  }
  const cta = main && <><Icon name={main[2]} size={19} weight="bold" /><span className="nav-text">{main[0]}</span></>
  return (
    <>
      {/* le menu défile seul (comme la référence) : liens utilitaires et utilisateur restent visibles en bas */}
      <div className="side-scroll">
        <NavLinks activeId={activeId} />
      </div>
      {main && <a className="side-cta" href={`#${main[1]}`} title={main[0]} onClick={() => window.scrollTo(0, 0)} onPointerEnter={() => preloadRoute(main[3])} onFocus={() => preloadRoute(main[3])}>{cta}<Flip to="orange">{cta}</Flip></a>}
      <ul className="side-util">
        {assistant}
        {onSearch
          ? <li><button type="button" onClick={onSearch} title="Recherche (Ctrl+K)" aria-keyshortcuts="Control+K"><Icon name="search" size={21} weight="duotone" /><span className="nav-text">Recherche</span></button></li>
          : util('search', '#/recherche', 'search', 'Recherche')}
        <li><button type="button" onClick={notif.show} title="Notifications"><Icon name="bell" size={21} weight="duotone" /><span className="nav-text">Notifications</span>{unread > 0 && <span className="badge">{unread}</span>}</button></li>
        {util('help', '#/aide', 'help', 'Aide')}
        {util('settings', '#/parametres', 'settings', 'Paramètres')}
        {util('profile', '#/profil', 'user', 'Mon profil')}
      </ul>
      <details className="side-user">
        <summary>
          <Avatar name={user.fullName} size={30} />
          <span className="nav-text">{user.fullName}</span>
          <span className="role-pill">{roleLabel[user.role]}</span>
        </summary>
        <div className="side-user-menu">
          <button type="button" onClick={signOut} title="Se déconnecter"><Icon name="logout" size={16} /><span className="nav-text">Se déconnecter</span></button>
        </div>
      </details>
      {notif.node}
    </>
  )
}

function Missing({ text }: { text: string }) {
  useEffect(() => { document.title = 'Accès refusé · BuildWise' }, [])
  return (
    <div className="page">
      <EmptyState text={text} action={<Btn to="/" icon="dashboard">Retour au tableau de bord</Btn>} />
    </div>
  )
}
