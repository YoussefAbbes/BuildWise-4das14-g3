// Avant la connexion : demander un accès, mot de passe oublié, et la page du lien à usage unique où l'on choisit son mot de passe.
// Le formulaire est celui de toute l'application (FormPanel), dans la colonne de l'écran de connexion ; aucun de ces appels ne porte de jeton.
import { useEffect, useState, type ReactNode } from 'react'
import { endpoints } from '../config'
import { ApiError, open } from '../api/http'
import { roleLabel, type Role } from '../mock/data'
import { FormPanel } from '../ui/kit'

export type AccessView = { kind: 'request' } | { kind: 'forgot' } | { kind: 'link'; token: string }

const back = <p className="login-signup"><a href="#/">Retour à la connexion</a></p>

const Done = ({ title, children }: { title: string; children: ReactNode }) => <><h1 tabIndex={-1} ref={(h) => h?.focus()}>{title}</h1><div className="login-done">{children}</div></>

const roles = (Object.keys(roleLabel) as Role[]).filter((r) => r !== 'ADMIN')
function RequestAccess() {
  const [sent, setSent] = useState('')
  if (sent) return (
    <Done title="Demande envoyée">
      <p>Un administrateur BuildWise va la lire. S’il l’accepte, vous recevrez un lien à l’adresse <strong>{sent}</strong> pour choisir votre mot de passe.</p>
      {back}
    </Done>
  )
  return (
    <>
      <h1>Demander un accès</h1>
      <p className="login-intro">Un administrateur crée votre entreprise et votre compte après avoir lu votre demande.</p>
      <FormPanel cols={1}
        submit="Envoyer la demande" done="Demande envoyée"
        fields={[
          { label: 'Entreprise', name: 'companyName', required: true, minLength: 2, autoComplete: 'organization' },
          { label: 'Ville', name: 'city', required: true, minLength: 2, autoComplete: 'address-level2' },
          { label: 'Nom complet', name: 'fullName', required: true, minLength: 2, autoComplete: 'name' },
          { label: 'E-mail', name: 'email', type: 'email', required: true, autoComplete: 'email' },
          { label: 'Votre rôle', name: 'role', type: 'select', required: true, options: [['', 'Choisir un rôle'], ...roles.map((r): [string, string] => [r, roleLabel[r]])] },
          { label: 'Message (facultatif)', name: 'message', type: 'textarea', maxLength: 500 },
        ]}
        onSubmit={async (v) => { await open('POST', endpoints.accessRequests, { ...v, message: v.message || null }); setSent(v.email) }}
      />
      <p className="login-signup">Déjà un compte ? <a href="#/">Se connecter</a></p>
    </>
  )
}

function Forgot() {
  const [sent, setSent] = useState(false)
  if (sent) return (
    <Done title="Vérifiez vos e-mails">
      <p>Si un compte existe pour cette adresse, un lien valable une heure vient de partir.</p>
      <p>Rien reçu ? Regardez dans les indésirables, ou demandez un lien à votre administrateur.</p>
      {back}
    </Done>
  )
  return (
    <>
      <h1>Mot de passe oublié</h1>
      <p className="login-intro">Indiquez l’e-mail de votre compte : vous recevrez un lien pour choisir un nouveau mot de passe.</p>
      <FormPanel cols={1} submit="Recevoir un lien" done="Demande envoyée" fields={[{ label: 'E-mail', name: 'email', type: 'email', required: true, autoComplete: 'username' }]} onSubmit={async (v) => { await open('POST', endpoints.passwordForgot, v); setSent(true) }} />
      {back}
    </>
  )
}

interface Link { fullName: string; email: string; purpose: 'WELCOME' | 'RESET'; expiresAt: string }
function ChoosePassword({ token }: { token: string }) {
  const [link, setLink] = useState<Link | null>(null), [error, setError] = useState<ApiError | null>(null), [done, setDone] = useState(false)
  useEffect(() => { open<Link>('GET', endpoints.passwordLink(encodeURIComponent(token))).then(setLink, setError) }, [token])
  if (done) return <Done title="Mot de passe enregistré"><p>Vous pouvez vous connecter avec <strong>{link?.email}</strong>.</p><p className="login-signup"><a href="#/">Se connecter</a></p></Done>
  if (error?.status === 404) return <Done title="Lien expiré"><p>Ce lien a déjà servi ou n’est plus valable.</p><p className="login-signup"><a href="#/mot-de-passe">Recevoir un nouveau lien</a></p>{back}</Done>
  if (error) return <Done title="Service indisponible"><p>{error.message}</p>{back}</Done>
  if (!link) return <p className="login-intro" aria-busy="true">Vérification du lien…</p>
  return (
    <>
      <h1>{link.purpose === 'WELCOME' ? `Bienvenue, ${link.fullName}` : 'Nouveau mot de passe'}</h1>
      <p className="login-intro">Choisissez le mot de passe du compte <strong>{link.email}</strong>.</p>
      <FormPanel cols={1}
        submit="Enregistrer" done="Mot de passe enregistré"
        fields={[
          { label: 'Mot de passe (8 caractères au moins)', name: 'password', type: 'password', required: true, minLength: 8, autoComplete: 'new-password' },
          { label: 'Confirmer le mot de passe', name: 'again', type: 'password', required: true, autoComplete: 'new-password' },
        ]}
        onSubmit={async (v) => {
          if (v.password !== v.again) throw new ApiError(400, 'Les deux mots de passe sont différents.', { again: 'Différent du mot de passe choisi.' })
          try { await open('POST', endpoints.password, { token, password: v.password }) }
          catch (x) { if (x instanceof ApiError && x.status === 404) { setError(x); return } throw x }
          setDone(true)
        }}
      />
    </>
  )
}

export default function LoginAccess({ view }: { view: AccessView }) {
  useEffect(() => { document.title = `${view.kind === 'request' ? 'Demander un accès' : view.kind === 'forgot' ? 'Mot de passe oublié' : 'Votre mot de passe'} · BuildWise` }, [view.kind])
  return view.kind === 'request' ? <RequestAccess /> : view.kind === 'forgot' ? <Forgot /> : <ChoosePassword key={view.token} token={view.token} />
}
