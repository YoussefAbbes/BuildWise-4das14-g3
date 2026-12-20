// Barres latérales des versions A (BMS claire) et B (BuildIQ sombre), chargées à la demande si version !== 'C'.
import type { ReactNode } from 'react'
import { Icon } from '../screens/Icons'
import { useMock } from '../mock/store'
import type { ScreenId } from '../mock/flow'
import { notifications, roleLabel } from '../mock/data'
import { Avatar, Btn, useNotificationPanel } from '../ui/kit'

export function SideA({ activeId, navLinks }: { activeId?: ScreenId; navLinks: ReactNode }) {
  const { user, signOut } = useMock()
  return (
    <>
      {navLinks}
      {user?.role === 'PROJECT_MANAGER' && (
        <div className="cta">
          <CtaArt />
          <p>Prêt à lancer un nouveau chantier ?</p>
          <Btn kind="soft" to="/chantiers/nouveau">Nouveau chantier</Btn>
        </div>
      )}
      <ul className="side-foot">
        <li><a href="#/profil" aria-current={activeId === 'profile' ? 'page' : undefined}><Icon name="settings" size={19} weight={activeId === 'profile' ? 'fill' : undefined} />Mon profil</a></li>
        <li><button type="button" onClick={signOut}><Icon name="logout" size={19} />Se déconnecter</button></li>
      </ul>
    </>
  )
}

export function SideB({ activeId, navLinks }: { activeId?: ScreenId; navLinks: ReactNode }) {
  const { user, signOut } = useMock()
  const notif = useNotificationPanel()
  const unread = notifications.filter((n) => !n.read).length
  if (!user) return null
  return (
    <>
      <ul className="quick">
        <li><a href="#/recherche" aria-current={activeId === 'search' ? 'page' : undefined} title="Rechercher"><Icon name="search" size={18} /><span className="nav-text">Rechercher</span></a></li>
        <li><button type="button" onClick={notif.show} title="Notifications"><Icon name="bell" size={18} /><span className="nav-text">Notifications</span>{unread > 0 && <span className="badge">{unread}</span>}</button></li>
      </ul>
      <p className="nav-label">Menu principal</p>
      {navLinks}
      <details className="side-user">
        <summary>
          <Avatar name={user.fullName} size={32} />
          <span className="nav-text" title={roleLabel[user.role]}><strong>{user.fullName}</strong></span>
          <Icon name="updown" size={16} weight="bold" />
        </summary>
        <div className="side-user-menu">
          <a href="#/profil"><Icon name="user" size={16} />Mon profil</a>
          <button type="button" onClick={signOut}><Icon name="logout" size={16} />Se déconnecter</button>
        </div>
      </details>
      {notif.node}
    </>
  )
}

// Scène de chantier dessinée (la référence BMS a une photo bleutée derrière le texte) : grue, ossature, immeubles.
function CtaArt() {
  return (
    <svg className="cta-art" viewBox="0 0 220 170" preserveAspectRatio="xMidYMax slice" aria-hidden="true">
      <g fill="none" stroke="currentColor" strokeWidth="1.4">
        <path d="M30 170V20M38 170V20M30 20h8M30 40l8-8M30 60l8-8M30 80l8-8M30 100l8-8M30 120l8-8M30 140l8-8M30 160l8-8" />
        <path d="M20 20h150M38 14l14 6M60 20v10M60 30h-6v8h12v-8z" />
        <path d="M160 20v40" strokeDasharray="3 3" /><path d="M154 60h12v8h-12z" />
        <path d="M95 170V95h70v75M95 120h70M95 145h70M118 95v75M141 95v75" />
        <path d="M175 170v-45h35v45M180 135h8M195 135h8M180 150h8M195 150h8" />
      </g>
      <path d="M0 170V150h22v-18h14v38zM60 170v-28h28v28z" fill="currentColor" opacity="0.5" />
    </svg>
  )
}
