// Écran de connexion complet (formulaire + panneau DesignWarehouse) regroupé dans un seul morceau paresseux :
// chargé uniquement avant la connexion, jamais quand une session est déjà ouverte.
import type { ReactNode } from 'react'
import Login from './Login'
import { LoginPanel } from '@panel/panel/LoginPanel.tsx'
import { PALETTES } from '@panel/pixel-logo/palette.ts'

export default function LoginView({ onSignIn, demo, paletteId }: {
  onSignIn: (email: string, password: string) => Promise<void>
  demo?: ReactNode
  paletteId: string
}) {
  return (
    <Login
      onSignIn={onSignIn}
      demo={demo}
      // même id de palette des deux côtés ; Browserbase n'a pas d'équivalent dans le panneau : couleurs d'origine du panneau
      panel={<LoginPanel palette={PALETTES.find((p) => p.id === paletteId) ?? PALETTES[0]} />}
    />
  )
}
