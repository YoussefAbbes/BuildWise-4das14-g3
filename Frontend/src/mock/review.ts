// Points à relire : chaque lien (#/revoir/<id>) choisit le rôle, ouvre le bon écran et encadre l'élément concerné un instant.
// Sert au panneau « Maquette » et aux liens envoyés dans la conversation. Rien de cela ne fait partie du produit.
import type { DataState, Outage } from './store'
import { demoAccounts, type Role } from './data'

export interface ReviewPoint { id: string; label: string; ask: string; role: Role; to: string; sel?: string; outage?: Outage; data?: DataState }

export const reviewPoints: ReviewPoint[] = [
  { id: 'radar', label: 'Radar d’un ouvrier', ask: 'Les cinq critères conviennent-ils ? Qualité, Délais, Sécurité, Autonomie, Propreté', role: 'PROJECT_MANAGER', to: '/equipe/ouvriers/w1', sel: '.radar' },
  { id: 'radar-evaluations', label: 'Radar dans Évaluations', ask: 'Même radar, pour l’ouvrier choisi dans la liste', role: 'PROJECT_MANAGER', to: '/equipe/evaluations', sel: '.radar' },
  { id: 'planning-chef-projet', label: 'Planning, chef de projet', ask: 'Il voit et modifie : d’accord ?', role: 'PROJECT_MANAGER', to: '/planning' },
  { id: 'planning-chef-chantier', label: 'Planning, chef de chantier', ask: 'Il voit sans modifier : d’accord ?', role: 'SITE_MANAGER', to: '/planning' },
  { id: 'planning-direction', label: 'Planning, direction', ask: 'Elle voit sans modifier : d’accord ?', role: 'EXECUTIVE', to: '/planning' },
  { id: 'planning-achats', label: 'Planning, achats', ask: 'Pas d’accès (Admin non plus) : d’accord ?', role: 'PURCHASING_MANAGER', to: '/planning', sel: '.state' },
  { id: 'retards', label: 'Avance et retard des chantiers', ask: 'Le graphique se comprend-il sans explication ?', role: 'PROJECT_MANAGER', to: '/chantiers', sel: '.bell-rows' },
  { id: 'sans-fichier', label: 'Aucun fichier', ask: 'Classeur vide : passez la souris sur les tiroirs', role: 'PROJECT_MANAGER', to: '/equipe/ouvriers/w3', sel: '.files.is-empty' },
  { id: 'survol', label: 'Survol des cartes', ask: 'Passez la souris : la couleur s’arrête-t-elle à la bonne hauteur ?', role: 'PROJECT_MANAGER', to: '/', sel: '.stats' },
  { id: 'connexion', label: 'Page de connexion', ask: 'Choisissez un compte : le bouton, puis la page de chargement', role: 'PROJECT_MANAGER', to: '/' },
  { id: 'chargement-page', label: 'Page de chargement', ask: 'Le logo BW se pose rang par rang', role: 'PROJECT_MANAGER', to: '/', outage: 'loading' },
  { id: 'chargement-blocs', label: 'Chargement des blocs', ask: 'Tout attend ensemble, à sa taille finale', role: 'PROJECT_MANAGER', to: '/', data: 'loading' },
  { id: 'erreur-404', label: 'Page 404', ask: 'Page introuvable', role: 'PROJECT_MANAGER', to: '/page-introuvable' },
  { id: 'erreur-503', label: 'Service indisponible', ask: '« Réessayer » lève la panne', role: 'PROJECT_MANAGER', to: '/', outage: 'down' },
  { id: 'maintenance', label: 'Maintenance', ask: 'Couvre toute l’application ; « Réessayer » la lève', role: 'PROJECT_MANAGER', to: '/', outage: 'maintenance' },
  { id: 'bientot', label: 'Bientôt disponible', ask: 'Ouverte aujourd’hui par « Aide »', role: 'PROJECT_MANAGER', to: '/aide' },
]

/** Lit #/revoir/<id> : renvoie les réglages à appliquer, remplace l'adresse par celle de l'écran et encadre l'élément dès qu'il existe. */
export function openReview(): { userId: string | null; outage: Outage; data: DataState } | null {
  const point = reviewPoints.find((p) => location.hash === `#/revoir/${p.id}`)
  if (!point) return null
  history.replaceState(null, '', `#${point.to}`)
  if (point.sel) {
    const end = performance.now() + 3000
    const look = () => {
      const el = document.querySelector(point.sel!)
      if (!el) { if (performance.now() < end) requestAnimationFrame(look); return }
      el.scrollIntoView({ block: 'center' })
      el.animate([{ outline: '3px solid var(--spark)', outlineOffset: '6px' }, { outline: '3px solid var(--spark)', outlineOffset: '6px', offset: 0.75 }, { outline: '3px solid transparent', outlineOffset: '6px' }], 3200)
    }
    setTimeout(look, 250) // laisse React poser le nouvel écran : l'ancien peut contenir le même élément
  }
  return { userId: point.id === 'connexion' ? null : demoAccounts[point.role].id, outage: point.outage ?? 'none', data: point.data ?? 'filled' }
}
