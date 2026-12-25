// Écran de connexion complet (formulaire + panneau DesignWarehouse) regroupé dans un seul morceau paresseux :
// chargé uniquement avant la connexion, jamais quand une session est déjà ouverte.
import { lazy, Suspense, type ReactNode } from 'react'
import Login from './Login'
import type { AccessView } from './LoginAccess'
import { LoginPanel } from '@panel/panel/LoginPanel.tsx'
import { PALETTES } from '@panel/pixel-logo/palette.ts'

const LoginAccess = lazy(() => import('./LoginAccess'))

export default function LoginView({ onSignIn, demo, paletteId, access }: {
  onSignIn: (email: string, password: string) => Promise<void>
  demo?: ReactNode
  paletteId: string
  access?: AccessView
}) {
  return (
    <Login
      onSignIn={onSignIn}
      demo={demo}
      instead={access && <Suspense fallback={null}><LoginAccess view={access} /></Suspense>}
      // même id de palette des deux côtés ; Browserbase n'a pas d'équivalent dans le panneau : couleurs d'origine du panneau
      panel={!access && <LoginPanel palette={PALETTES.find((p) => p.id === paletteId) ?? PALETTES[0]} />}
    />
  )
}
