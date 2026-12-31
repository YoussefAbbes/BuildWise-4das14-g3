// Écrans, routes, droits par rôle et barre latérale : repris de la page du parcours utilisateur (ux-flow v7).
// r = lecture seule, w = peut modifier. Les services ne vérifient pas encore les rôles : c'est la proposition du parcours.
import type { IconName } from '../screens/Icons'
import type { Role } from './data'

export type ScreenId =
  | 'dashboard' | 'projects' | 'projectNew' | 'project' | 'tasks' | 'task'
  | 'workers' | 'worker' | 'assignments' | 'timesheets' | 'reviews' | 'safety'
  | 'catalog' | 'stock' | 'shortages' | 'orders' | 'budget'
  | 'search' | 'alerts' | 'profile' | 'settings' | 'assistantAdmin' | 'users' | 'companies' | 'planning' | 'help'

type Access = Partial<Record<Role, 'r' | 'w'>>
const all: Access = { PROJECT_MANAGER: 'r', SITE_MANAGER: 'r', PURCHASING_MANAGER: 'r', EXECUTIVE: 'r', ADMIN: 'r' }

export interface Screen { id: ScreenId; pattern: string; title: string; section: string; icon: IconName; access: Access }

const byRole: Screen[] = [
  { id: 'dashboard', pattern: '/', title: 'Tableau de bord', section: 'Tableau de bord', icon: 'dashboard', access: all },
  { id: 'projects', pattern: '/chantiers', title: 'Chantiers', section: 'Chantiers', icon: 'sites', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'r', PURCHASING_MANAGER: 'r', EXECUTIVE: 'r' } },
  { id: 'projectNew', pattern: '/chantiers/nouveau', title: 'Nouveau chantier', section: 'Chantiers', icon: 'sites', access: { PROJECT_MANAGER: 'w' } },
  { id: 'project', pattern: '/chantiers/:id', title: 'Fiche chantier', section: 'Chantiers', icon: 'sites', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'r', PURCHASING_MANAGER: 'r', EXECUTIVE: 'r' } },
  { id: 'tasks', pattern: '/taches', title: 'Tâches', section: 'Chantiers', icon: 'tasks', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'w', EXECUTIVE: 'r' } },
  { id: 'task', pattern: '/taches/:id', title: 'Fiche tâche', section: 'Chantiers', icon: 'tasks', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'w' } },
  { id: 'workers', pattern: '/equipe/ouvriers', title: 'Ouvriers', section: 'Équipe', icon: 'team', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'r', EXECUTIVE: 'r' } },
  { id: 'worker', pattern: '/equipe/ouvriers/:id', title: 'Fiche ouvrier', section: 'Équipe', icon: 'team', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'r', EXECUTIVE: 'r' } },
  { id: 'assignments', pattern: '/equipe/affectations', title: 'Affectations', section: 'Équipe', icon: 'assign', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'r' } },
  { id: 'safety', pattern: '/equipe/securite', title: 'Inspection visuelle', section: 'Équipe', icon: 'camera', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'w' } },
  { id: 'timesheets', pattern: '/equipe/pointage', title: 'Pointage', section: 'Équipe', icon: 'clock', access: { PROJECT_MANAGER: 'r', SITE_MANAGER: 'w' } },
  { id: 'reviews', pattern: '/equipe/evaluations', title: 'Évaluations', section: 'Équipe', icon: 'reviews', access: { PROJECT_MANAGER: 'r', SITE_MANAGER: 'w', EXECUTIVE: 'r' } },
  { id: 'catalog', pattern: '/materiaux/catalogue', title: 'Catalogue', section: 'Matériaux', icon: 'materials', access: { PROJECT_MANAGER: 'r', SITE_MANAGER: 'r', PURCHASING_MANAGER: 'w', EXECUTIVE: 'r' } },
  { id: 'stock', pattern: '/materiaux/stock', title: 'Stock', section: 'Matériaux', icon: 'stock', access: { PROJECT_MANAGER: 'r', SITE_MANAGER: 'r', PURCHASING_MANAGER: 'w' } },
  { id: 'shortages', pattern: '/materiaux/penuries', title: 'Pénuries', section: 'Matériaux', icon: 'warning', access: { PROJECT_MANAGER: 'r', SITE_MANAGER: 'w', PURCHASING_MANAGER: 'r' } },
  { id: 'orders', pattern: '/materiaux/commandes', title: 'Commandes', section: 'Matériaux', icon: 'truck', access: { PROJECT_MANAGER: 'r', PURCHASING_MANAGER: 'w' } },
  { id: 'budget', pattern: '/budget', title: 'Budget et coûts', section: 'Finances', icon: 'budget', access: { PROJECT_MANAGER: 'w', EXECUTIVE: 'r' } },
  { id: 'search', pattern: '/recherche', title: 'Recherche', section: 'Barre supérieure', icon: 'search', access: all },
  { id: 'alerts', pattern: '/alertes', title: 'Alertes', section: 'Suivi', icon: 'alert', access: { PROJECT_MANAGER: 'r', SITE_MANAGER: 'r', PURCHASING_MANAGER: 'r', EXECUTIVE: 'r' } },
  { id: 'profile', pattern: '/profil', title: 'Mon profil', section: 'Compte', icon: 'user', access: all },
  { id: 'settings', pattern: '/parametres', title: 'Paramètres', section: 'Compte', icon: 'settings', access: all },
  // v4 : le planning (retour de l'équipe) remplace l'entrée « Calendrier », qui n'ouvrait que la page « Bientôt disponible ».
  { id: 'planning', pattern: '/planning', title: 'Planning', section: 'Chantiers', icon: 'calendar', access: { PROJECT_MANAGER: 'w', SITE_MANAGER: 'r', EXECUTIVE: 'r' } },
  { id: 'help', pattern: '/aide', title: 'Aide', section: 'Compte', icon: 'help', access: all }, // page « Bientôt disponible »
  { id: 'users', pattern: '/admin/utilisateurs', title: 'Utilisateurs', section: 'Administration', icon: 'users', access: { ADMIN: 'w' } },
  { id: 'companies', pattern: '/admin/entreprises', title: 'Entreprises', section: 'Administration', icon: 'company', access: { ADMIN: 'w' } },
  { id: 'assistantAdmin', pattern: '/admin/assistant', title: 'Assistant', section: 'Administration', icon: 'chartBars', access: { ADMIN: 'w' } },
]
// Le super administrateur ouvre tous les écrans et modifie partout où un autre rôle le peut.
export const screens = byRole.map((s): Screen => ({ ...s, access: { ...s.access, SUPER_ADMIN: Object.values(s.access).includes('w') ? 'w' : 'r' } }))

export const screenById = Object.fromEntries(screens.map((s) => [s.id, s])) as Record<ScreenId, Screen>

// Barre latérale : groupes du parcours ; seuls les écrans accessibles au rôle s'affichent.
export const nav: [string, ScreenId[]][] = [
  ['', ['dashboard']],
  ['Chantiers', ['projects', 'tasks', 'planning']],
  ['Équipe', ['workers', 'assignments', 'safety', 'timesheets', 'reviews']],
  ['Matériaux', ['catalog', 'stock', 'shortages', 'orders']],
  ['Finances', ['budget']],
  ['Suivi', ['alerts']],
  ['Administration', ['users', 'companies', 'assistantAdmin']],
]

/** Ce que chaque rôle lit, comme les services le vérifient. Une liste non lue n'est ni demandée ni affichée :
 *  un tableau vide passerait pour « rien à signaler ». */
export type Res = 'users' | 'projects' | 'tasks' | 'workers' | 'assignments' | 'timesheets' | 'reviews' | 'materials' | 'stock' | 'shortages' | 'orders' | 'budget'
export const reads: Record<Role, Res[]> = {
  ADMIN: ['users'],
  SUPER_ADMIN: ['users', 'projects', 'tasks', 'workers', 'assignments', 'timesheets', 'reviews', 'materials', 'stock', 'shortages', 'orders', 'budget'],
  PROJECT_MANAGER: ['projects', 'tasks', 'workers', 'assignments', 'timesheets', 'reviews', 'materials', 'stock', 'shortages', 'orders', 'budget'],
  SITE_MANAGER: ['projects', 'tasks', 'workers', 'assignments', 'timesheets', 'reviews', 'materials', 'stock', 'shortages'],
  PURCHASING_MANAGER: ['projects', 'materials', 'stock', 'shortages', 'orders'],
  EXECUTIVE: ['projects', 'tasks', 'workers', 'assignments', 'reviews', 'materials', 'budget'],
}
export const canRead = (role: Role, r: Res) => reads[role].includes(r)

export const can = (role: Role, id: ScreenId) => Boolean(screenById[id].access[role])
export const canEdit = (role: Role, id: ScreenId) => screenById[id].access[role] === 'w'
/** Ce rôle peut-il ouvrir cette adresse ? Un lien ou une ligne qui mènerait à un refus n'est pas proposé. */
export const reach = (role: Role, to: string) => Boolean(match(to.split('?')[0])?.screen.access[role])

// adresse mal formée (« 100% ») : gardée telle quelle, l'écran dira que l'élément n'existe pas
const decoded = (s: string) => { try { return decodeURIComponent(s) } catch { return s } }

// Route → écran + paramètres. Les motifs fixes passent avant les motifs à paramètre (/chantiers/nouveau avant /chantiers/:id).
export function match(path: string): { screen: Screen; params: Record<string, string> } | null {
  const parts = path.split('/').filter(Boolean)
  const sorted = [...screens].sort((a, b) => Number(a.pattern.includes(':')) - Number(b.pattern.includes(':')))
  for (const screen of sorted) {
    const pp = screen.pattern.split('/').filter(Boolean)
    if (pp.length !== parts.length) continue
    const params: Record<string, string> = {}
    if (pp.every((p, i) => (p.startsWith(':') ? (params[p.slice(1)] = decoded(parts[i])) : p === parts[i]))) return { screen, params }
  }
  return null
}
