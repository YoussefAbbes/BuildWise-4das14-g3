// Page de chargement entière (connexion, réouverture) : le logo BW se pose rang par rang.
// Les pages ordinaires gardent leurs emplacements gris.
import BwMark from '@/components/ui/bw-mark'

export function LoadingPage({ leaving }: { leaving?: boolean }) {
  return (
    <div className={leaving ? 'load-page is-leaving' : 'load-page'} role="status">
      <BwMark className="load-mark" />
      <p>Préparation de votre espace…</p>
    </div>
  )
}
