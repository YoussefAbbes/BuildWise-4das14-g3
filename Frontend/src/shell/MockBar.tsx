// Réglages de la maquette (pas une partie du produit) : itération, rôle de démonstration, états simulés.
// Les couleurs (palette, style, clair ou sombre) sont des préférences de l'utilisateur : Mon profil › Préférences (v6).
import { lazy, Suspense, useContext, useState } from 'react'
import { PaletteIcon } from '@phosphor-icons/react/dist/icons/Palette'
import { IconWeightContext } from '../screens/icon-context'
import { useMock } from '../mock/store'

const CURRENT = 'v6'
const loadPanel = () => import('./MockPanel')
const MockPanel = lazy(loadPanel)

export function MockBar() {
  const weight = useContext(IconWeightContext)
  const [opened, setOpened] = useState(false)
  const { user, live } = useMock()
  // d'où viennent les chiffres à l'écran : le jeu d'exemple (compte de démonstration) ou les services (compte réel)
  const source = user ? (live ? 'données du serveur' : 'données d’exemple') : ''
  return (
    <>
      <button
        type="button" className="mock-fab" popoverTarget="mock-panel" aria-label={`Réglages de la maquette${source && `, ${source}`}`}
        onPointerEnter={loadPanel} onFocus={loadPanel} onClick={() => setOpened(true)}
      >
        <PaletteIcon className="icon" size={18} weight={weight} aria-hidden="true" focusable="false" /><span>Maquette {CURRENT}{source && ` · ${source}`}</span>
      </button>
      <div
        id="mock-panel" popover="auto" className="mock-panel" aria-label="Réglages de la maquette"
        onToggle={(e) => { if ((e.nativeEvent as ToggleEvent).newState === 'open') setOpened(true) }}
      >
        {opened && <Suspense fallback={null}><MockPanel /></Suspense>}
      </div>
    </>
  )
}
