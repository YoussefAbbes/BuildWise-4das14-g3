import { lazy, Suspense, useContext, useState, type FormEvent, type ReactNode } from 'react'
import { EnvelopeIcon } from '@phosphor-icons/react/dist/icons/Envelope'
import { EyeIcon } from '@phosphor-icons/react/dist/icons/Eye'
import { EyeSlashIcon } from '@phosphor-icons/react/dist/icons/EyeSlash'
import { LockIcon } from '@phosphor-icons/react/dist/icons/Lock'
import { Brand } from '../ui/Brand'
import { Logo } from '../ui/Logo'
import { IconWeightContext } from './icon-context'
import { check } from '../ui/validate'
import './Login.css'

const BwMark = lazy(() => import('@/components/ui/bw-mark'))

export interface LoginProps {
  // Rejette avec une Error dont le message (français) s'affiche sous le formulaire.
  onSignIn: (email: string, password: string) => Promise<void>
  demo?: ReactNode // maquette : comptes de démonstration sous le formulaire
  // v3 : panneau de droite fourni (DesignWarehouse login-panel) ; le formulaire perd alors le logo (le nom vit dans le panneau),
  // la phrase d'introduction et les connexions Google / Apple.
  panel?: ReactNode
  // à la place du formulaire de connexion : demande d'accès, mot de passe oublié, lien reçu
  instead?: ReactNode
}

// Entreprises fictives : un glyphe simple + un nom.
const clients = [
  ['Sfax Béton', 'M3 17h18M5 17V9h14v8M9 9V5h6v4'],
  ['Carthage BTP', 'M4 19V9l8-5 8 5v10M9 19v-6h6v6'],
  ['Djerba Habitat', 'M3 12l9-8 9 8M6 10v9h12v-9'],
  ['Bizerte Ponts', 'M2 16h20M5 16V8M19 16V8M5 8c3 5 11 5 14 0'],
  ['Sousse Structures', 'M4 20L12 4l8 16M7.5 13h9'],
  ['Tozeur Génie Civil', 'M12 3v18M3 12h18M6 6l12 12M18 6L6 18'],
  ['Kairouan Travaux', 'M5 5h14v14H5zM5 12h14M12 5v14'],
  ['Hammamet Immo', 'M4 20V8h7v12M11 20V4h9v16M2 20h20'],
] as const

export default function Login({ onSignIn, demo, panel, instead }: LoginProps) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [bad, setBad] = useState<{ email?: string; password?: string }>({}) // contrôle de saisie, par champ
  const [showPassword, setShowPassword] = useState(false)
  const weight = useContext(IconWeightContext)

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    if (busy) return // pas de double envoi
    const form = e.currentTarget, data = new FormData(form)
    const refused = {
      email: check({ label: 'E-mail', name: 'email', type: 'email', required: true }, String(data.get('email'))),
      password: check({ label: 'Mot de passe', name: 'password', type: 'password', required: true }, String(data.get('password'))),
    }
    setBad(refused)
    if (refused.email || refused.password) { setError(''); (form.elements.namedItem(refused.email ? 'email' : 'password') as HTMLInputElement).focus(); return }
    setBusy(true)
    setError('')
    try {
      await onSignIn(String(data.get('email')).trim(), String(data.get('password')))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'La connexion a échoué. Réessayez.')
      setBusy(false)
    }
  }

  return (
    <div className={instead ? 'login login-solo' : panel ? 'login login-v3' : 'login'}>
      <main className="login-form-col">
        <div className="login-inner">
          {!panel && !instead && <Brand />}

          <div className="login-body">
            {instead ? <><div className="login-logo"><Logo /></div>{instead}</> : <>
            <h1>Bon retour !</h1>
            {!panel && (
              <p className="login-intro">
                Connectez-vous pour retrouver vos chantiers, vos tâches et vos budgets là où vous les avez laissés.
              </p>
            )}

            <form onSubmit={submit} noValidate>
              <label htmlFor="email">E-mail</label>
              <div className="field">
                <EnvelopeIcon className="icon" size={18} weight={weight} aria-hidden="true" focusable="false" />
                <input
                  id="email" name="email" type="email" autoComplete="username" spellCheck={false}
                  aria-required placeholder="prenom.nom@entreprise.tn" enterKeyHint="next"
                  aria-invalid={Boolean(bad.email)} aria-describedby={bad.email ? 'email-err' : undefined} onInput={() => bad.email && setBad((b) => ({ ...b, email: '' }))}
                />
              </div>
              {bad.email && <p id="email-err" className="login-field-err">{bad.email}</p>}

              <label htmlFor="current-password">Mot de passe</label>
              <div className="field">
                <LockIcon className="icon" size={18} weight={weight} aria-hidden="true" focusable="false" />
                <input
                  id="current-password" name="password" type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password" aria-required placeholder="Votre mot de passe" enterKeyHint="done"
                  aria-invalid={Boolean(bad.password)} aria-describedby={bad.password ? 'password-err' : undefined} onInput={() => bad.password && setBad((b) => ({ ...b, password: '' }))}
                />
                <button
                  type="button" className="field-toggle" aria-pressed={showPassword}
                  aria-label="Afficher le mot de passe" title="Afficher le mot de passe"
                  onClick={() => setShowPassword((s) => !s)}
                >
                  {showPassword
                    ? <EyeIcon className="icon" size={18} weight={weight} aria-hidden="true" focusable="false" />
                    : <EyeSlashIcon className="icon" size={18} weight={weight} aria-hidden="true" focusable="false" />}
                </button>
              </div>

              {bad.password && <p id="password-err" className="login-field-err">{bad.password}</p>}

              <a className="login-forgot" href="#/mot-de-passe">Mot de passe oublié ?</a>

              <button type="submit" className="btn btn-primary" aria-disabled={busy} aria-busy={busy}>
                {busy && <Suspense fallback={null}><BwMark texture={false} className="btn-mark" /></Suspense>}
                {busy ? 'Connexion…' : 'Se connecter'}
              </button>

              <p className="login-error" role="alert">{error}</p>
            </form>

            {demo}

            {!panel && <>
            <div className="login-or" role="separator"><span>OU</span></div>

            <button type="button" className="btn btn-outline" title="Bientôt disponible">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" aria-hidden="true">
                <path d="M20 12h-8M20 12a8 8 0 11-2.3-5.6" />
              </svg>
              Continuer avec Google
            </button>
            <button type="button" className="btn btn-outline" title="Bientôt disponible">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
                <path d="M12 8c-1.5-1.2-3.4-1.3-4.8-.3C5.600 8.800 5 10.600 5.300 12.700c.4 3 2.200 6.300 4.200 6.300.9 0 1.500-.6 2.500-.6s1.600.6 2.500.6c2 0 3.800-3.300 4.200-6.300.3-2.100-.3-3.900-1.900-5-1.400-1-3.300-.900-4.800.3zM12 6.500c0-1.800 1.200-3.200 3-3.500 0 1.800-1.200 3.200-3 3.500z" />
              </svg>
              Continuer avec Apple
            </button>
            </>}

            <p className="login-signup">Pas encore de compte ? <a href="#/demande">Demander un accès</a></p>
            </>}
          </div>
        </div>
      </main>

      {instead ? null : panel ? <aside className="login-art">{panel}</aside> : <aside className="login-panel">
        <div className="panel-pitch">
          <h2>Chaque chantier suivi,<br />de la fondation à la livraison</h2>
          <figure>
            <blockquote>
              «&nbsp;Avant, j'apprenais les retards en réunion de chantier. Avec BuildWise, je vois chaque phase,
              chaque livraison de matériaux et chaque dépassement de budget le jour même.&nbsp;»
            </blockquote>
            <figcaption>
              <span className="avatar" aria-hidden="true">HG</span>
              <span>
                <strong>Hatem Gharbi</strong>
                <span>Chef de chantier, Carthage BTP</span>
              </span>
            </figcaption>
          </figure>
        </div>

        <div className="panel-clients">
          <p>Ils pilotent leurs chantiers avec BuildWise</p>
          <ul>
            {clients.map(([name, glyph]) => (
              <li key={name}>
                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                  <path d={glyph} />
                </svg>
                {name}
              </li>
            ))}
          </ul>
        </div>
      </aside>}
    </div>
  )
}
