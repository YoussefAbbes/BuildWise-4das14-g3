// Avant la connexion : demander un accès, mot de passe oublié, et la page du lien à usage unique où l'on choisit son mot de passe.
// Même colonne et mêmes champs que l'écran de connexion ; aucun de ces appels ne porte de jeton.
import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { endpoints } from '../config'
import { ApiError, open } from '../api/http'
import { roleLabel, type Role } from '../mock/data'
import { check, type Field } from '../ui/validate'

export type AccessView = { kind: 'request' } | { kind: 'forgot' } | { kind: 'link'; token: string }

const back = <p className="login-signup"><a href="#/">Retour à la connexion</a></p>

/** Formulaire de cette colonne : contrôle par champ, refus du service sous le champ quand il le nomme, sinon sous le formulaire. */
function AccessForm({ fields, submit, onSubmit, both }: { fields: Field[]; submit: string; onSubmit: (v: Record<string, string>) => Promise<void>; both?: (v: Record<string, string>) => Record<string, string> }) {
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [bad, setBad] = useState<Record<string, string>>({})
  async function send(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    if (busy) return
    const form = e.currentTarget, data = new FormData(form)
    const v = Object.fromEntries(fields.map((f) => [f.name, f.type === 'password' ? String(data.get(f.name) ?? '') : String(data.get(f.name) ?? '').trim()]))
    const refused = { ...Object.fromEntries(fields.map((f) => [f.name, check(f, v[f.name])])), ...both?.(v) }
    setBad(refused); setError('')
    const first = fields.find((f) => refused[f.name])
    if (first) { (form.elements.namedItem(first.name) as HTMLElement).focus(); return }
    setBusy(true)
    try { await onSubmit(v) } catch (x) {
      if (x instanceof ApiError) setBad(x.fields)
      setError(x instanceof Error ? x.message : 'L’envoi a échoué. Réessayez.')
    } finally { setBusy(false) }
  }
  return (
    <form onSubmit={send} noValidate>
      {fields.map((f) => {
        const msg = bad[f.name], common = { id: `a-${f.name}`, name: f.name, 'aria-required': f.required || undefined, 'aria-invalid': Boolean(msg), 'aria-describedby': msg ? `a-${f.name}-err` : undefined, onInput: () => msg && setBad((b) => ({ ...b, [f.name]: '' })) }
        return (
          <div key={f.name}>
            <label htmlFor={common.id}>{f.label}</label>
            <div className="field field-plain">
              {f.type === 'select' ? <select {...common} defaultValue="">{(f.options ?? []).map((o) => <option key={o[0]} value={o[0]}>{o[1]}</option>)}</select>
                : f.type === 'textarea' ? <textarea {...common} rows={3} />
                : <input {...common} type={f.type ?? 'text'} autoComplete={f.autoComplete} />}
            </div>
            {msg && <p id={`a-${f.name}-err`} className="login-field-err">{msg}</p>}
          </div>
        )
      })}
      <button type="submit" className="btn btn-primary" aria-disabled={busy} aria-busy={busy}>{busy ? 'Envoi…' : submit}</button>
      <p className="login-error" role="alert">{error}</p>
    </form>
  )
}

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
      <AccessForm
        submit="Envoyer la demande"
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
      <AccessForm submit="Recevoir un lien" fields={[{ label: 'E-mail', name: 'email', type: 'email', required: true, autoComplete: 'username' }]} onSubmit={async (v) => { await open('POST', endpoints.passwordForgot, v); setSent(true) }} />
      {back}
    </>
  )
}

interface Link { fullName: string; email: string; purpose: 'WELCOME' | 'RESET'; expiresAt: string }
function ChoosePassword({ token }: { token: string }) {
  const [link, setLink] = useState<Link | null>(null), [error, setError] = useState<ApiError | null>(null), [done, setDone] = useState(false)
  useEffect(() => { open<Link>('GET', endpoints.passwordLink(encodeURIComponent(token))).then(setLink, setError) }, [token])
  if (done) return <Done title="Mot de passe enregistré"><p>Vous pouvez vous connecter avec <strong>{link?.email}</strong>.</p><p className="login-signup"><a className="btn btn-primary" href="#/">Se connecter</a></p></Done>
  if (error?.status === 404) return <Done title="Lien expiré"><p>Ce lien a déjà servi ou n’est plus valable.</p><p className="login-signup"><a href="#/mot-de-passe">Recevoir un nouveau lien</a></p>{back}</Done>
  if (error) return <Done title="Service indisponible"><p>{error.message}</p>{back}</Done>
  if (!link) return <p className="login-intro" aria-busy="true">Vérification du lien…</p>
  return (
    <>
      <h1>{link.purpose === 'WELCOME' ? `Bienvenue, ${link.fullName}` : 'Nouveau mot de passe'}</h1>
      <p className="login-intro">Choisissez le mot de passe du compte <strong>{link.email}</strong>.</p>
      <AccessForm
        submit="Enregistrer"
        fields={[
          { label: 'Mot de passe (8 caractères au moins)', name: 'password', type: 'password', required: true, minLength: 8, autoComplete: 'new-password' },
          { label: 'Confirmer le mot de passe', name: 'again', type: 'password', required: true, autoComplete: 'new-password' },
        ]}
        both={(v): Record<string, string> => (v.password && v.again && v.password !== v.again ? { again: 'Les deux mots de passe sont différents.' } : {})}
        onSubmit={async (v) => {
          try { await open('POST', endpoints.password, { token, password: v.password }); setDone(true) }
          catch (x) { if (x instanceof ApiError && x.status === 404) setError(x); else throw x }
        }}
      />
    </>
  )
}

export default function LoginAccess({ view }: { view: AccessView }) {
  useEffect(() => { document.title = `${view.kind === 'request' ? 'Demander un accès' : view.kind === 'forgot' ? 'Mot de passe oublié' : 'Votre mot de passe'} · BuildWise` }, [view.kind])
  return view.kind === 'request' ? <RequestAccess /> : view.kind === 'forgot' ? <Forgot /> : <ChoosePassword key={view.token} token={view.token} />
}
