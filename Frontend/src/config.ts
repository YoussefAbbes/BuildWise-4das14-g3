// Le seul fichier qui connaît les adresses de BuildWise. Les valeurs viennent de .env (lu aussi par vite.config.ts pour le relais) ;
// les chemins ci-dessous sont ceux de la Gateway. Tester une autre plateforme ou déployer = changer .env, jamais le code.
const env = import.meta.env ?? {} // hors de Vite (scripts de contrôle) : valeurs par défaut

/** Préfixe de toutes les requêtes (« /api » relayé par Vite ou nginx, ou l'adresse complète de la Gateway). */
export const API_BASE = (env.VITE_API_BASE ?? '/api').replace(/\/$/, '')
/** Comptes de démonstration proposés à la connexion (données d'exemple, aucun service appelé). */
export const DEMO = env.VITE_DEMO !== 'false'
/** Copie publique, hors du VPN : seulement les pages de compte (lien reçu, mot de passe oublié, demande d'accès), sans connexion. */
export const ACCOUNT_ONLY = env.VITE_ACCOUNT_ONLY === 'true'
/** Fond de carte : modèle d'adresse des tuiles (Leaflet : {z} {x} {y}) et crédit demandé par le serveur. */
export const MAP_TILES = env.VITE_MAP_TILES || 'https://tile.openstreetmap.de/{z}/{x}/{y}.png'
export const MAP_CREDIT = env.VITE_MAP_CREDIT || '© contributeurs OpenStreetMap, rendu OSM.de'
/** Serveur de secours, pris tout seul quand le premier ne répond plus (voir interactive-map.tsx). Vide : pas de secours. */
export const MAP_TILES_ALT = env.VITE_MAP_TILES_ALT ?? 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}'
export const MAP_CREDIT_ALT = env.VITE_MAP_CREDIT_ALT || 'Tuiles © Esri'
/** Service de transcription (github.com/malekchine/transcriber), par exemple http://localhost:8090. Vide : pas de bouton « Dicter ». */
export const SPEECH_URL = (env.VITE_SPEECH_URL ?? '').replace(/\/$/, '')

const id = (base: string) => (x: string) => `${base}/${x}`
const files = (base: (x: string) => string) => (x: string, name?: string) => `${base(x)}${name ? `/${encodeURIComponent(name)}` : ''}`

/** Chemins de la Gateway, par service. Une fonction quand le chemin porte un identifiant. */
export const endpoints = {
  // identity
  login: '/auth/login', refresh: '/auth/refresh', logout: '/auth/logout', me: '/me',
  // demande d'accès, mot de passe oublié et lien à usage unique : sans jeton, comme la connexion
  accessRequests: '/auth/access-requests', passwordForgot: '/auth/password-links', password: '/auth/password', passwordLink: id('/auth/password-links'),
  myPassword: '/me/password', requests: '/registrations/requests', requestAccept: (r: string) => `/registrations/requests/${r}/acceptance`,
  requestRefuse: (r: string) => `/registrations/requests/${r}/refusal`, accessLink: (u: string) => `/users/${u}/access-link`,
  registrations: '/registrations', users: '/users', user: id('/users'), companies: '/companies', company: id('/companies'),
  // planning
  projects: '/projects', project: id('/projects'), projectProgress: (p: string) => `/projects/${p}/progress`,
  phases: (p: string) => `/projects/${p}/phases`, phase: (p: string, ph: string) => `/projects/${p}/phases/${ph}`,
  tasks: '/tasks', task: id('/tasks'),
  // workforce
  workers: '/workers', worker: id('/workers'), assignments: '/assignments', assignment: id('/assignments'),
  safetyInspection: '/workers/safety-inspections/analyze',
  timesheets: '/timesheets', timesheet: id('/timesheets'), certifications: files((w) => `/workers/${w}/certifications`),
  // evaluation
  reviews: '/reviews', review: id('/reviews'), scores: '/scores',
  // les cinq critères d'un avis ont leur propre stockage dans le service évaluation ; l'origine d'une tâche (auteur, heure) dans planning
  reviewStream: '/reviews/stream', reviewAnalysis: '/reviews/analyse',
  reviewCriteria: '/reviews/criteria', reviewCriteriaOf: (r: string) => `/reviews/${r}/criteria`, taskOrigin: (t: string) => `/tasks/${t}/origin`,
  // materials
  materials: '/materials', material: id('/materials'),
  stocks: (m: string) => `/materials/${m}/site-stocks`, stock: (m: string, s: string) => `/materials/${m}/site-stocks/${s}`,
  projectStock: (p: string) => `/projects/${p}/material-stock`,
  shortages: '/material-shortages', shortage: id('/material-shortages'),
  orders: '/material-orders', order: id('/material-orders'), deliveryNotes: files((o) => `/material-orders/${o}/delivery-notes`),
  // budget
  budgetLines: '/budget-lines', budgetLine: id('/budget-lines'),
  costs: (line: string) => `/budget-lines/${line}/costs`, cost: (line: string, c: string) => `/budget-lines/${line}/costs/${c}`,
  projectCosts: (p: string) => `/projects/${p}/costs`, invoices: files((l) => `/budget-lines/${l}/invoices`),
  // assistant
  assistantSettings: '/assistant/settings', assistantMine: '/assistant/settings/mine', assistantSpending: (days: number) => `/assistant/spending?days=${days}`,
  // search
  search: (q: string, type?: string, size?: number) => `/search?q=${encodeURIComponent(q)}${type ? `&type=${type}` : ''}${size ? `&size=${size}` : ''}`,
  // notification
  notifications: (user: string) => `/notifications?userId=${user}`, notificationRead: (n: string) => `/notifications/${n}/read`,
  notificationsReadAll: (user: string) => `/notifications/read-all?userId=${user}`,
}
