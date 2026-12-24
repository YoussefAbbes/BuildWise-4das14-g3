import { lazy, Suspense, useEffect, useState } from 'react'
import { MockBar } from './shell/MockBar'
import { MockProvider, useMock } from './mock/store'
import { prefersReducedMotion } from '@/components/ui/px-select-utils/motion'
import { demoAccounts, roleLabel, type Role } from './mock/data'
import { Avatar } from './ui/Avatar'
import { ConfirmDialog } from './ui/ConfirmDialog'
import { Toasts } from './ui/Toasts'
import { DEMO } from './config'

// Sans les comptes de démonstration (VITE_DEMO=false, la version livrée) : les notes en pointillés, qui expliquent la maquette, ne sont pas montrées.
if (!DEMO) document.documentElement.dataset.product = 'true'
import { ApiError } from './api/http'
import type { AccessView } from './screens/LoginAccess'
import { IconWeightContext } from './screens/icon-context'

const loadLoginView = () => import('./screens/LoginView')
const loadShell = () => import('./shell/Shell')
const loadLoadingPage = () => import('./ui/LoadingPage')
const loadErrorPage = () => import('./ui/ErrorPage')

const LoginView = lazy(loadLoginView)
const Shell = lazy(loadShell)
const LoadingPage = lazy(() => loadLoadingPage().then((m) => ({ default: m.LoadingPage })))
const ErrorPage = lazy(() => loadErrorPage().then((m) => ({ default: m.ErrorPage })))

// Précharge Shell + Dashboard en parallèle au survol d'un compte démo ou dès qu'une session est ouverte (supprime la cascade Shell → Dashboard).
function warmApp() {
  void loadShell()
  void import('./screens/Dashboard')
}

// Deux façons d'entrer : e-mail et mot de passe (services, par la Gateway), ou un compte de démonstration (données d'exemple,
// aucun appel) quand VITE_DEMO le permet.
export default function App() {
  return <MockProvider><Root /></MockProvider>
}

function Root() {
  const { user, signInAs, signIn: realSignIn, loading, settings, set, path } = useMock()
  // page de chargement à l'ouverture et après la connexion : le logo a le temps de se poser (0,93 s), puis elle s'efface sur l'écran déjà prêt
  const [boot, setBoot] = useState<'on' | 'leaving' | null>(() => (user && !prefersReducedMotion() ? 'on' : null))
  useEffect(() => {
    if (!boot) return
    const t = setTimeout(() => setBoot(boot === 'on' ? 'leaving' : null), boot === 'on' ? 1250 : 260)
    return () => clearTimeout(t)
  }, [boot])
  useEffect(() => { if (user) warmApp() }, [user])
  const enter = (r: Role) => { warmApp(); signInAs(r); if (!prefersReducedMotion()) { void loadLoadingPage(); setBoot('on') } }
  useEffect(() => { if (!user && path === '/') document.title = 'Connexion · BuildWise' }, [user, path])
  // adresses ouvertes sans compte ; un lien reçu passe devant la session déjà ouverte dans cet onglet (celle d'un autre compte, peut-être)
  const token = /^\/acces\/([\w-]+)$/.exec(path)?.[1]
  const access: AccessView | undefined = token ? { kind: 'link', token } : user ? undefined : path === '/demande' ? { kind: 'request' } : path === '/mot-de-passe' ? { kind: 'forgot' } : undefined
  const retry = () => { set({ outage: 'loading' }); setTimeout(() => set({ outage: 'none' }), 1500) }
  async function signIn(email: string, password: string) {
    warmApp()
    if (!prefersReducedMotion()) void loadLoadingPage()
    try {
      await realSignIn(email, password)
      if (!prefersReducedMotion()) setBoot('on')
    } catch (e) {
      // aucun serveur joignable : on le dit, et on rappelle les comptes de démonstration s'ils sont proposés
      if (e instanceof ApiError && e.status !== 401 && e.status !== 404 && DEMO) throw new Error(`${e.message} En attendant, les comptes de démonstration ci-dessous fonctionnent sans serveur.`)
      throw e
    }
  }
  const demo = DEMO && (
    <div className="demo-accounts">
      <p>Comptes de démonstration <small>· données d’exemple, sans serveur</small></p>
      <ul>
        {(Object.keys(demoAccounts) as Role[]).map((r) => (
          <li key={r}>
            <button type="button" onPointerEnter={warmApp} onFocus={warmApp} onClick={() => enter(r)}>
              <Avatar name={demoAccounts[r].fullName} size={28} />
              <span><strong>{roleLabel[r]}</strong><small>{demoAccounts[r].email}</small></span>
            </button>
          </li>
        ))}
      </ul>
    </div>
  )
  return (
    <IconWeightContext.Provider value={settings.version === 'B' ? 'fill' : 'regular'}>
      <Suspense fallback={null}>
        {settings.outage === 'loading' || (!token && (boot === 'on' || (user && loading))) ? <LoadingPage />
          : settings.outage === 'maintenance' ? <main className="err-wrap err-full"><ErrorPage kind="maintenance" onRetry={retry} /></main>
          : user && !token ? <Shell /> : <LoginView access={access} onSignIn={signIn} demo={demo} paletteId={settings.palette.C} />}
        {boot === 'leaving' && !loading && <LoadingPage leaving />}
      </Suspense>
      {DEMO && <MockBar />}
      <ConfirmDialog />
      <Toasts />
    </IconWeightContext.Provider>
  )
}
