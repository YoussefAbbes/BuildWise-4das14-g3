// Page de chargement : le logo BW se pose rang par rang (DesignWarehouse/concepts/buildwise/loader-v2, mouvement « lay »).
// Vue à la connexion, à la réouverture de la maquette et dans « Page entière : Chargement ». Les pages ordinaires gardent leurs emplacements gris.
import BwMark from '@/components/ui/bw-mark'

export function LoadingPage({ leaving }: { leaving?: boolean }) {
  return (
    <div className={leaving ? 'load-page is-leaving' : 'load-page'} role="status">
      <BwMark className="load-mark" />
      <p>Préparation de votre espace…</p>
    </div>
  )
}
