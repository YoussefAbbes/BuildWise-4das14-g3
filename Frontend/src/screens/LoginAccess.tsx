// Avant la connexion : demande d'accès, mot de passe oublié, lien à usage unique. Aucun de ces appels ne porte de jeton.
import { useEffect, useState, type ReactNode } from 'react'
import { ACCOUNT_ONLY, endpoints } from '../config'
import { ApiError, open } from '../api/http'
import { roleLabel, type Role } from '../mock/data'
import { FormPanel, type Field } from '../ui/kit'
import { PixelCheck } from '../ui/PixelCheck'

export type AccessView = { kind: 'request' } | { kind: 'forgot' } | { kind: 'link'; token: string }

const back = !ACCOUNT_ONLY && <p className="login-signup"><a href="#/">Retour à la connexion</a></p>

const Done = ({ title, children }: { title: string; children: ReactNode }) => (
  <>
    <h1 tabIndex={-1} ref={(h) => h?.focus()}>{title}</h1>
    <div className="login-done">{children}</div>
  </>
)

const roles = (Object.keys(roleLabel) as Role[]).filter((r) => r !== 'ADMIN' && r !== 'SUPER_ADMIN').map((r): [string, string] => [r, roleLabel[r]])
const requestFields: Field[] = [
  { label: 'Entreprise', name: 'companyName', required: true, minLength: 2, autoComplete: 'organization' },
  { label: 'Ville', name: 'city', required: true, minLength: 2, autoComplete: 'address-level2' },
  { label: 'Nom complet', name: 'fullName', required: true, minLength: 2, autoComplete: 'name' },
  { label: 'E-mail', name: 'email', type: 'email', required: true, autoComplete: 'email' },
  { label: 'Votre rôle', name: 'role', type: 'select', required: true, options: [['', 'Choisir un rôle'], ...roles] },
  { label: 'Message', name: 'message', type: 'textarea', maxLength: 500 },
]
function RequestAccess() {
  const [sent, setSent] = useState('')
  const ask = async (v: Record<string, string>) => {
    await open('POST', endpoints.accessRequests, { ...v, message: v.message || null })
    setSent(v.email)
  }
  if (sent) return (
    <Done title="Demande envoyée">
      <p>La réponse arrivera à <strong>{sent}</strong>.</p>
      {back}
    </Done>
  )
  return (
    <>
      <h1>Demander un accès</h1>
      <FormPanel cols={1} submit="Envoyer la demande" done="Demande envoyée" fields={requestFields} onSubmit={ask} />
      {!ACCOUNT_ONLY && <p className="login-signup">Déjà un compte ? <a href="#/">Se connecter</a></p>}
    </>
  )
}

const forgotFields: Field[] = [{ label: 'E-mail', name: 'email', type: 'email', required: true, autoComplete: 'username' }]
function Forgot() {
  const [sent, setSent] = useState(false)
  const ask = async (v: Record<string, string>) => { await open('POST', endpoints.passwordForgot, v); setSent(true) }
  if (sent) return (
    <Done title="Vérifiez vos e-mails">
      <p>Si un compte existe pour cette adresse, un lien vient de partir.</p>
      {back}
    </Done>
  )
  return (
    <>
      <h1>Mot de passe oublié</h1>
      <FormPanel cols={1} submit="Recevoir un lien" done="Demande envoyée" fields={forgotFields} onSubmit={ask} />
      {back}
    </>
  )
}

interface Link { fullName: string; email: string; purpose: 'WELCOME' | 'RESET' }
function PasswordForm({ link, token, onDone, onExpired }: { link: Link; token: string; onDone: () => void; onExpired: () => void }) {
  const save = async (v: Record<string, string>) => {
    if (v.password !== v.again) throw new ApiError(400, 'Les deux mots de passe sont différents.', { again: 'Différent du mot de passe choisi.' })
    try { await open('POST', endpoints.password, { token, password: v.password }) }
    catch (x) { if (x instanceof ApiError && x.status === 404) return onExpired(); throw x }
    onDone()
  }
  return (
    <>
      <h1>{link.purpose === 'WELCOME' ? `Bienvenue, ${link.fullName}` : 'Nouveau mot de passe'}</h1>
      <p className="login-intro">{link.email}</p>
      <FormPanel cols={1} submit="Enregistrer" done="Mot de passe enregistré" onSubmit={save} fields={[
        { label: 'Mot de passe', name: 'password', type: 'password', required: true, minLength: 8, autoComplete: 'new-password' },
        { label: 'Confirmer le mot de passe', name: 'again', type: 'password', required: true, autoComplete: 'new-password' },
      ]} />
    </>
  )
}

function ChoosePassword({ token }: { token: string }) {
  const [state, setState] = useState<'loading' | 'done' | 'expired' | Link | Error>('loading')
  useEffect(() => {
    const failed = (e: ApiError) => setState(e.status === 404 ? 'expired' : e)
    open<Link>('GET', endpoints.passwordLink(encodeURIComponent(token))).then(setState, failed)
  }, [token])
  if (state === 'loading') return <p className="login-intro" aria-busy="true">Vérification du lien…</p>
  if (state === 'done') return <><PixelCheck /><Done title="Mot de passe enregistré">{!ACCOUNT_ONLY && <p className="login-signup"><a href="#/">Se connecter</a></p>}</Done></>
  if (state === 'expired') return <Done title="Lien expiré"><p className="login-signup"><a href="#/mot-de-passe">Recevoir un nouveau lien</a></p>{back}</Done>
  if (state instanceof Error) return <Done title="Service indisponible"><p>{state.message}</p>{back}</Done>
  return <PasswordForm link={state} token={token} onDone={() => setState('done')} onExpired={() => setState('expired')} />
}

const titles = { request: 'Demander un accès', forgot: 'Mot de passe oublié', link: 'Votre mot de passe' }
export default function LoginAccess({ view }: { view: AccessView }) {
  useEffect(() => { document.title = `${titles[view.kind]} · BuildWise` }, [view.kind])
  if (view.kind === 'request') return <RequestAccess />
  if (view.kind === 'forgot') return <Forgot />
  return <ChoosePassword key={view.token} token={view.token} />
}
