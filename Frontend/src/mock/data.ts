// Les données que lisent les écrans, avec les énumérations des services. Démonstration : exemples ci-dessous, au mardi 8 décembre 2026.
// Compte réel : les mêmes tableaux, vidés puis remplis par api/live.ts, à la date du jour (voir setLive, en bas).

const DEMO_TODAY = '2026-12-08'
export let TODAY = DEMO_TODAY
/** true quand les données viennent des services. */
export let LIVE = false

export type Role = 'SUPER_ADMIN' | 'ADMIN' | 'PROJECT_MANAGER' | 'SITE_MANAGER' | 'PURCHASING_MANAGER' | 'EXECUTIVE'
export type ProjectStatus = 'PLANNED' | 'IN_PROGRESS' | 'DONE' | 'CANCELLED'
export type TaskStatus = 'TODO' | 'IN_PROGRESS' | 'BLOCKED' | 'DONE'
export type Skill = 'MASON' | 'ELECTRICIAN' | 'PLUMBER' | 'CRANE_OPERATOR' | 'CARPENTER' | 'PAINTER' | 'WELDER' | 'LABORER'
export type OrderStatus = 'ORDERED' | 'DELIVERED' | 'CANCELLED'
export type AlertKind = 'TASK_DELAY' | 'BUDGET_OVERRUN' | 'MATERIAL_SHORTAGE' | 'WORKER_SAFETY'
export type Category = 'LABOR' | 'MATERIALS' | 'EQUIPMENT' | 'SUBCONTRACTING' | 'OTHER'
export type CostSource = 'LABOR' | 'MATERIAL' | 'MANUAL'

export const roleLabel: Record<Role, string> = {
  ADMIN: 'Administrateur',
  PROJECT_MANAGER: 'Chef de projet',
  SITE_MANAGER: 'Chef de chantier',
  PURCHASING_MANAGER: 'Responsable achats',
  EXECUTIVE: 'Direction',
  SUPER_ADMIN: 'Super administrateur',
}
export const projectStatusLabel: Record<ProjectStatus, string> = { PLANNED: 'Planifié', IN_PROGRESS: 'En cours', DONE: 'Terminé', CANCELLED: 'Annulé' }
export const taskStatusLabel: Record<TaskStatus, string> = { TODO: 'À faire', IN_PROGRESS: 'En cours', BLOCKED: 'Bloquée', DONE: 'Terminée' }
export const skillLabel: Record<Skill, string> = {
  MASON: 'Maçon', ELECTRICIAN: 'Électricien', PLUMBER: 'Plombier', CRANE_OPERATOR: 'Grutier',
  CARPENTER: 'Charpentier', PAINTER: 'Peintre', WELDER: 'Soudeur', LABORER: 'Manœuvre',
}
export const orderStatusLabel: Record<OrderStatus, string> = { ORDERED: 'Commandée', DELIVERED: 'Livrée', CANCELLED: 'Annulée' }
export const alertKindLabel: Record<AlertKind, string> = { TASK_DELAY: 'Retard', BUDGET_OVERRUN: 'Dépassement', MATERIAL_SHORTAGE: 'Pénurie', WORKER_SAFETY: 'Sécurité' }
export const categoryLabel: Record<Category, string> = {
  LABOR: 'Main-d’œuvre', MATERIALS: 'Matériaux', EQUIPMENT: 'Équipement', SUBCONTRACTING: 'Sous-traitance', OTHER: 'Divers',
}
export const costSourceLabel: Record<CostSource, string> = { LABOR: 'Pointage', MATERIAL: 'Livraison', MANUAL: 'Saisie manuelle' }

export interface Company { id: string; name: string; city: string }
export const companies: Company[] = [
  { id: 'co1', name: 'Carthage BTP', city: 'Tunis' },
  { id: 'co2', name: 'Sfax Béton', city: 'Sfax' },
  { id: 'co3', name: 'Djerba Habitat', city: 'Médenine' },
]

// contactEmail : où écrire, quand l'identifiant n'a pas de boîte
export interface User { id: string; fullName: string; email: string; role: Role; companyId: string | null; keycloakId?: string; contactEmail?: string | null }
export const users: User[] = [
  { id: 'u1', fullName: 'Sana Ben Ali', email: 'sana.benali@carthage-btp.tn', role: 'PROJECT_MANAGER', companyId: 'co1' },
  { id: 'u2', fullName: 'Hatem Gharbi', email: 'hatem.gharbi@carthage-btp.tn', role: 'SITE_MANAGER', companyId: 'co1' },
  { id: 'u3', fullName: 'Rim Trabelsi', email: 'rim.trabelsi@carthage-btp.tn', role: 'PURCHASING_MANAGER', companyId: 'co1' },
  { id: 'u4', fullName: 'Karim Jaziri', email: 'karim.jaziri@carthage-btp.tn', role: 'EXECUTIVE', companyId: 'co1' },
  { id: 'u5', fullName: 'Nadia Hammami', email: 'nadia.hammami@buildwise.tn', role: 'ADMIN', companyId: null },
  { id: 'u6', fullName: 'Youssef Mejri', email: 'youssef.mejri@sfax-beton.tn', role: 'PROJECT_MANAGER', companyId: 'co2' },
  { id: 'u7', fullName: 'Leila Chaabane', email: 'leila.chaabane@sfax-beton.tn', role: 'SITE_MANAGER', companyId: 'co2' },
  { id: 'u8', fullName: 'Omar Zouari', email: 'omar.zouari@djerba-habitat.tn', role: 'EXECUTIVE', companyId: 'co3' },
  { id: 'u9', fullName: 'Ines Karray', email: 'ines.karray@carthage-btp.tn', role: 'SUPER_ADMIN', companyId: 'co1' },
]
// Téléphone de chantier des chefs de chantier (contact affiché sur les cartes de tâche)
export const siteContacts: Record<string, { phone: string }> = {
  'Hatem Gharbi': { phone: '+216 71 960 214' },
  'Leila Chaabane': { phone: '+216 74 402 118' },
}
// Un compte de démonstration par rôle (écran de connexion, sélecteur de rôle de la maquette).
export const demoAccounts: Record<Role, User> = {
  PROJECT_MANAGER: users[0], SITE_MANAGER: users[1], PURCHASING_MANAGER: users[2], EXECUTIVE: users[3], ADMIN: users[4],
  SUPER_ADMIN: users[8],
}

export interface Project {
  id: string; name: string; short: string; city: string; address: string; start: string; end: string // short : graphiques et kanban
  status: ProjectStatus; progress: number; budget: number; cost: number; manager: string
  pos: [number, number] | null // latitude, longitude (approchées, d'après l'adresse) ; null si la ville est inconnue
}
export const projects: Project[] = [
  { id: 'p1', name: 'Résidence Les Oliviers', short: 'Les Oliviers', city: 'Sfax', address: 'Route de Tunis km 4, Sfax', start: '2026-03-02', end: '2027-04-30', status: 'IN_PROGRESS', progress: 70, budget: 2_400_000, cost: 1_590_000, manager: 'Hatem Gharbi', pos: [34.7656, 10.7419] },
  { id: 'p2', name: 'Tour Lac 2', short: 'Tour Lac 2', city: 'Tunis', address: 'Rue du Lac Biwa, Les Berges du Lac', start: '2026-01-12', end: '2027-09-30', status: 'IN_PROGRESS', progress: 48, budget: 5_800_000, cost: 3_120_000, manager: 'Hatem Gharbi', pos: [36.8380, 10.2440] },
  { id: 'p3', name: 'Centre commercial Jasmin', short: 'CC Jasmin', city: 'Sousse', address: 'Boulevard du 14 Janvier, Sousse', start: '2025-02-01', end: '2026-10-15', status: 'DONE', progress: 100, budget: 3_900_000, cost: 3_760_000, manager: 'Leila Chaabane', pos: [35.8380, 10.6250] },
  { id: 'p4', name: 'Entrepôt Zarzis', short: 'Zarzis', city: 'Médenine', address: 'Zone industrielle, Zarzis', start: '2026-06-01', end: '2027-02-28', status: 'IN_PROGRESS', progress: 60, budget: 1_100_000, cost: 640_000, manager: 'Leila Chaabane', pos: [33.5040, 11.1110] },
  { id: 'p5', name: 'Clinique Les Pins', short: 'Les Pins', city: 'Bizerte', address: 'Avenue Habib Bourguiba, Bizerte', start: '2026-09-15', end: '2027-12-20', status: 'IN_PROGRESS', progress: 22, budget: 4_200_000, cost: 900_000, manager: 'Hatem Gharbi', pos: [37.2700, 9.8730] },
  { id: 'p6', name: 'École Ennasr', short: 'Ennasr', city: 'Ariana', address: 'Cité Ennasr 2, Ariana', start: '2027-02-01', end: '2027-11-30', status: 'PLANNED', progress: 0, budget: 1_650_000, cost: 0, manager: 'Hatem Gharbi', pos: [36.8600, 10.1580] },
]
// Dépense prévue à ce stade = budget × avancement. Au-delà de 5 %, c'est un dépassement (Tour Lac 2 : +12 %, comme son alerte).
export const plannedCost = (p: Project) => p.budget * (p.progress / 100)
/** Marge avant de parler de dépassement : la même pour l'alerte, le tableau de bord et la tuile « Écart » du budget. */
export const OVERRUN_MARGIN = 0.05
// à 0 % d'avancement, la dépense prévue est nulle : on compare au budget entier, comme le service budget
export const overrun = (p: Project) => { const base = plannedCost(p) || p.budget, r = base ? p.cost / base - 1 : 0; return r > OVERRUN_MARGIN ? r : 0 }
/** Part du temps prévu déjà écoulée, en %. Un chantier est en retard quand elle dépasse son avancement. */
export const elapsed = (p: Project) => { const t = (d: string) => Date.parse(d); return Math.round(Math.min(1, Math.max(0, (t(TODAY) - t(p.start)) / (t(p.end) - t(p.start)))) * 100) }
// Un identifiant sans élément (supprimé dans un autre service) donne une fiche vide, jamais une erreur.
const noProject: Project = { id: '', name: 'Chantier supprimé', short: '—', city: '', address: '', start: DEMO_TODAY, end: DEMO_TODAY, status: 'PLANNED', progress: 0, budget: 0, cost: 0, manager: '', pos: null }
export const projectById = (id: string) => projects.find((p) => p.id === id) ?? noProject
/** Chantier terminé ou annulé : ses tâches ne sont plus en retard. */
export const closed = (id: string) => ['DONE', 'CANCELLED'].includes(projectById(id).status)

export interface Phase { id: string; projectId: string; name: string; position: number }
export const phases: Phase[] = [
  { id: 'ph1', projectId: 'p1', name: 'Gros œuvre', position: 1 },
  { id: 'ph2', projectId: 'p1', name: 'Second œuvre', position: 2 },
  { id: 'ph3', projectId: 'p1', name: 'Finitions', position: 3 },
  { id: 'ph4', projectId: 'p2', name: 'Fondations', position: 1 },
  { id: 'ph5', projectId: 'p2', name: 'Structure', position: 2 },
  { id: 'ph6', projectId: 'p4', name: 'Charpente', position: 1 },
  { id: 'ph7', projectId: 'p5', name: 'Terrassement', position: 1 },
  { id: 'ph8', projectId: 'p4', name: 'Dallage', position: 2 },
  { id: 'ph9', projectId: 'p5', name: 'Fondations', position: 2 },
]

export interface Task {
  id: string; projectId: string; phaseId: string; name: string; status: TaskStatus; progress: number
  start: string; due: string; skill: Skill; workers: string[]; steps: [string, boolean][]; notes: string[]; ref: string
}
export const tasks: Task[] = [
  { id: 't1', ref: '04850', projectId: 'p2', phaseId: 'ph5', name: 'Coulage béton, niveau 5', status: 'IN_PROGRESS', progress: 67, start: '2026-12-07', due: '2026-12-14', skill: 'MASON', workers: ['w1', 'w2', 'w8'], steps: [['Contrôle du ferraillage', true], ['Coulage de la dalle', true], ['Cure et décoffrage', false]], notes: ['Toupie prévue à 7 h 30, accès par la rue du Lac Biwa.', 'Vérifier l’espacement des armatures avant coulage.'] },
  { id: 't2', ref: '04851', projectId: 'p1', phaseId: 'ph2', name: 'Aménagement intérieur, bloc B', status: 'IN_PROGRESS', progress: 55, start: '2026-11-24', due: '2026-12-18', skill: 'CARPENTER', workers: ['w5', 'w7'], steps: [['Cloisons placo', true], ['Menuiseries intérieures', true], ['Faux plafonds', false]], notes: ['Livraison des portes reportée au 10 décembre.'] },
  { id: 't3', ref: '04852', projectId: 'p1', phaseId: 'ph3', name: 'Finitions extérieures', status: 'TODO', progress: 0, start: '2026-12-21', due: '2027-01-05', skill: 'PAINTER', workers: ['w6'], steps: [['Enduit de façade', false], ['Peinture', false]], notes: ['Dépend de la météo : prévoir une semaine de marge.'] },
  { id: 't4', ref: '04853', projectId: 'p4', phaseId: 'ph6', name: 'Pose de la charpente métallique', status: 'BLOCKED', progress: 30, start: '2026-11-30', due: '2026-12-12', skill: 'WELDER', workers: ['w4', 'w9'], steps: [['Réception des poutrelles', true], ['Levage', false], ['Soudure des assemblages', false]], notes: ['Bloquée : acier HA12 en pénurie (signalée le 4 décembre).'] },
  { id: 't5', ref: '04854', projectId: 'p2', phaseId: 'ph4', name: 'Étanchéité des fondations', status: 'DONE', progress: 100, start: '2026-10-05', due: '2026-11-06', skill: 'LABORER', workers: ['w10'], steps: [['Membrane', true], ['Drainage', true]], notes: ['Réceptionnée par le bureau de contrôle le 6 novembre.'] },
  { id: 't6', ref: '04855', projectId: 'p1', phaseId: 'ph2', name: 'Réseau électrique, étages 1 à 3', status: 'IN_PROGRESS', progress: 40, start: '2026-11-16', due: '2026-12-04', skill: 'ELECTRICIAN', workers: ['w3'], steps: [['Gaines', true], ['Tirage des câbles', false], ['Tableaux', false]], notes: ['En retard de 4 jours sur le planning.'] },
  { id: 't7', ref: '04856', projectId: 'p5', phaseId: 'ph7', name: 'Terrassement général', status: 'IN_PROGRESS', progress: 80, start: '2026-10-01', due: '2026-12-20', skill: 'CRANE_OPERATOR', workers: ['w8', 'w10'], steps: [['Décapage', true], ['Fouilles en masse', true], ['Évacuation des déblais', false]], notes: [] },
  { id: 't8', ref: '04857', projectId: 'p1', phaseId: 'ph2', name: 'Plomberie sanitaires, bloc A', status: 'DONE', progress: 100, start: '2026-10-20', due: '2026-11-20', skill: 'PLUMBER', workers: ['w11'], steps: [['Alimentation', true], ['Évacuations', true], ['Essais de pression', true]], notes: [] },
  { id: 't9', ref: '04858', projectId: 'p2', phaseId: 'ph5', name: 'Montage de la grue n° 2', status: 'TODO', progress: 0, start: '2026-12-15', due: '2026-12-19', skill: 'CRANE_OPERATOR', workers: [], steps: [['Plan d’implantation', false], ['Montage', false], ['Contrôle', false]], notes: ['Aucun grutier affecté pour le moment.'] },
  { id: 't10', ref: '04859', projectId: 'p1', phaseId: 'ph2', name: 'Carrelage, étages 1 et 2', status: 'IN_PROGRESS', progress: 25, start: '2026-12-02', due: '2026-12-16', skill: 'MASON', workers: ['w11', 'w2'], steps: [['Chape', true], ['Pose', false], ['Joints', false]], notes: ['420 m² de grès livrés le 28 novembre.'] },
  { id: 't11', ref: '04860', projectId: 'p4', phaseId: 'ph8', name: 'Dallage industriel', status: 'TODO', progress: 0, start: '2026-12-14', due: '2027-01-08', skill: 'MASON', workers: ['w1'], steps: [['Forme et film', false], ['Treillis', false], ['Coulage', false]], notes: ['Démarre quand la charpente est levée.'] },
  { id: 't12', ref: '04861', projectId: 'p5', phaseId: 'ph9', name: 'Semelles et longrines', status: 'TODO', progress: 0, start: '2026-12-17', due: '2027-01-20', skill: 'MASON', workers: ['w9', 'w10'], steps: [['Ferraillage', false], ['Coffrage', false], ['Coulage', false]], notes: [] },
  { id: 't13', ref: '04862', projectId: 'p2', phaseId: 'ph5', name: 'Ferraillage, niveau 5', status: 'DONE', progress: 100, start: '2026-11-25', due: '2026-12-05', skill: 'MASON', workers: ['w1', 'w2'], steps: [['Coupe et façonnage', true], ['Pose des armatures', true]], notes: ['Contrôlé avant coulage le 5 décembre.'] },
]
const noTask: Task = { id: '', ref: '', projectId: '', phaseId: '', name: 'Tâche supprimée', status: 'TODO', progress: 0, start: DEMO_TODAY, due: DEMO_TODAY, skill: 'LABORER', workers: [], steps: [], notes: [] }
export const taskById = (id: string) => tasks.find((t) => t.id === id) ?? noTask
export const phaseName = (id: string) => phases.find((p) => p.id === id)?.name ?? '—'

/** `nameOnly` : l'équipe (workforce) ne répond pas ; le nom vient des évaluations, le taux et les compétences sont inconnus. */
export interface Worker { id: string; fullName: string; skills: Skill[]; rate: number; score: number; reviews: number; phone: string; nameOnly?: boolean }
export const workers: Worker[] = [
  { id: 'w1', fullName: 'Amine Gharbi', skills: ['MASON'], rate: 14, score: 4.6, reviews: 12, phone: '+216 22 418 903' },
  { id: 'w2', fullName: 'Walid Ferchichi', skills: ['MASON', 'LABORER'], rate: 12, score: 4.1, reviews: 8, phone: '+216 98 102 554' },
  { id: 'w3', fullName: 'Sami Ayari', skills: ['ELECTRICIAN'], rate: 18, score: 3.8, reviews: 6, phone: '+216 55 730 118' },
  { id: 'w4', fullName: 'Fathi Mansour', skills: ['WELDER'], rate: 17, score: 4.4, reviews: 9, phone: '+216 21 644 270' },
  { id: 'w5', fullName: 'Nizar Belhadj', skills: ['CARPENTER'], rate: 15, score: 4.8, reviews: 15, phone: '+216 97 213 845' },
  { id: 'w6', fullName: 'Hamza Riahi', skills: ['PAINTER'], rate: 11, score: 4.0, reviews: 4, phone: '+216 50 882 310' },
  { id: 'w7', fullName: 'Mehdi Kefi', skills: ['CARPENTER', 'PAINTER'], rate: 13, score: 3.5, reviews: 5, phone: '+216 24 571 006' },
  { id: 'w8', fullName: 'Bilel Saidi', skills: ['CRANE_OPERATOR'], rate: 20, score: 4.7, reviews: 11, phone: '+216 92 340 671' },
  { id: 'w9', fullName: 'Anis Dridi', skills: ['WELDER', 'LABORER'], rate: 13, score: 4.2, reviews: 3, phone: '+216 53 118 492' },
  { id: 'w10', fullName: 'Tarek Hmidi', skills: ['LABORER'], rate: 10, score: 3.9, reviews: 7, phone: '+216 29 905 233' },
  { id: 'w11', fullName: 'Slim Bouazizi', skills: ['PLUMBER'], rate: 16, score: 4.5, reviews: 10, phone: '+216 96 457 128' },
]
const noWorker: Worker = { id: '', fullName: 'Ouvrier supprimé', skills: [], rate: 0, score: 0, reviews: 0, phone: '' }
export const workerById = (id: string) => workers.find((w) => w.id === id) ?? noWorker

export type Medal = 'gold' | 'silver' | 'bronze'
/** Médaille de la carte d'un ouvrier. Moins de 3 avis : jamais l'or, un seul 5 sur 5 ne suffit pas. */
export const medalOf = (w: Worker): Medal | null => (!w.reviews || w.score < 3 ? null : w.score >= 4.5 && w.reviews >= 3 ? 'gold' : w.score >= 4 ? 'silver' : 'bronze')

export interface Assignment { id: string; workerId: string; taskId: string; from: string; to: string }
export const assignments: Assignment[] = tasks.flatMap((t) =>
  t.workers.map((w, i) => ({ id: `${t.id}-${w}`, workerId: w, taskId: t.id, from: t.start, to: i === 0 ? t.due : t.due })),
)

export interface Timesheet { id: string; date: string; workerId: string; taskId: string; hours: number }
export const timesheets: Timesheet[] = [
  { id: 'ts1', date: '2026-12-08', workerId: 'w1', taskId: 't1', hours: 8 },
  { id: 'ts2', date: '2026-12-08', workerId: 'w2', taskId: 't1', hours: 8 },
  { id: 'ts3', date: '2026-12-08', workerId: 'w5', taskId: 't2', hours: 7.5 },
  { id: 'ts4', date: '2026-12-07', workerId: 'w1', taskId: 't1', hours: 9 },
  { id: 'ts5', date: '2026-12-07', workerId: 'w3', taskId: 't6', hours: 8 },
  { id: 'ts6', date: '2026-12-07', workerId: 'w8', taskId: 't7', hours: 6 },
  { id: 'ts7', date: '2026-12-05', workerId: 'w4', taskId: 't4', hours: 4 },
  { id: 'ts8', date: '2026-12-05', workerId: 'w7', taskId: 't2', hours: 8 },
]

// Pointages plus anciens, pour le calendrier de chaleur : du 23 novembre au 5 décembre, dimanche exclu (0 = pas pointé).
const olderDays = ['2026-11-23', '2026-11-24', '2026-11-25', '2026-11-26', '2026-11-27', '2026-11-28', '2026-11-30', '2026-12-01', '2026-12-02', '2026-12-03', '2026-12-04', '2026-12-05']
const older: [string, string, number[]][] = [
  ['w1', 't13', [0, 0, 8, 8, 8.5, 5, 8, 8, 9, 8, 8, 4]],
  ['w2', 't13', [0, 0, 8, 8, 8, 0, 8, 7.5, 8, 8, 9.5, 0]],
  ['w3', 't6', [8, 8, 6, 8, 8, 0, 8, 0, 8, 10, 9, 0]],
  ['w4', 't4', [0, 0, 0, 0, 0, 0, 8, 8, 8, 4, 0, 0]],
  ['w5', 't2', [0, 8, 8, 8, 8, 4, 8, 8, 8, 8, 7, 0]],
  ['w7', 't2', [0, 8, 7, 8, 8, 0, 6, 8, 8, 8, 8, 0]],
  ['w8', 't7', [8, 8, 9, 10, 8, 0, 8, 9, 8, 8, 8, 0]],
  ['w10', 't7', [8, 8, 8, 8, 8, 4, 8, 8, 0, 0, 8, 0]],
  ['w11', 't10', [0, 0, 0, 0, 0, 0, 0, 0, 8, 8, 8, 4]],
]
for (const [w, t, hours] of older) hours.forEach((h, i) => { if (h) timesheets.push({ id: `${w}-${olderDays[i]}`, date: olderDays[i], workerId: w, taskId: t, hours: h }) })
timesheets.sort((a, b) => b.date.localeCompare(a.date) || a.workerId.localeCompare(b.workerId, 'fr', { numeric: true }))

// Critères d'évaluation, proposition de la maquette : le service n'enregistre qu'une note et un commentaire par avis.
// La moyenne des cinq critères est la note moyenne de l'ouvrier (vérifié par scripts/check-data.mjs).
export const criteria = ['Qualité', 'Délais', 'Sécurité', 'Autonomie', 'Propreté']
export const criteriaOf: Record<string, number[]> = {
  w1: [4.8, 4.7, 4.5, 4.4, 4.6], w2: [4.3, 3.6, 4.2, 4, 4.4], w3: [4.5, 2.8, 4.4, 3.9, 3.4], w4: [4.8, 4.2, 4, 4.6, 4.4],
  w5: [5, 4.7, 4.6, 4.8, 4.9], w6: [4.4, 3.9, 3.4, 3.7, 4.6], w7: [3.9, 3.1, 3.6, 3, 3.9], w8: [4.6, 4.8, 5, 4.7, 4.4],
  w9: [4.1, 4.4, 3.9, 4.5, 4.1], w10: [3.8, 4.3, 4, 3.2, 4.2], w11: [4.9, 4.3, 4.5, 4.7, 4.1],
}
/** Les cinq critères d'un avis voyagent à la fin de son commentaire (« … [Q4 D5 S3 A4 P5] ») : le service ne garde qu'une note et un texte. */
const TAIL = /\s*\[Q([1-5]) D([1-5]) S([1-5]) A([1-5]) P([1-5])\]\s*$/
export function splitCriteria(comment: string): { comment: string; criteria?: number[] } {
  const m = TAIL.exec(comment)
  return m ? { comment: comment.slice(0, m.index), criteria: m.slice(1, 6).map(Number) } : { comment }
}
export const joinCriteria = (comment: string, c: number[]) => `${comment.replace(TAIL, '').trim()} [Q${c[0]} D${c[1]} S${c[2]} A${c[3]} P${c[4]}]`.trim()
const round1 = (n: number) => Math.round(n * 10) / 10
/** Les cinq critères d'un ouvrier : la moyenne de ses avis (sans détail, la note compte pour chaque critère). `null` : aucun avis.
 *  Données d'exemple : le jeu fixe ci-dessus tant qu'aucun de ses avis ne porte de détail. */
export function workerCriteria(id: string): number[] | null {
  const mine = reviews.filter((r) => r.workerId === id)
  if (!LIVE && criteriaOf[id] && !mine.some((r) => r.criteria)) return criteriaOf[id]
  if (!mine.length) return null
  return criteria.map((_, i) => round1(mine.reduce((a, r) => a + (r.criteria?.[i] ?? r.score), 0) / mine.length))
}
/** Note d'un avis : la moyenne de ses cinq critères quand il en porte, sinon sa note. Les écrans n'en montrent pas d'autre. */
export const reviewNote = (r: Review) => (r.criteria ? round1(r.criteria.reduce((a, n) => a + n, 0) / r.criteria.length) : r.score)
/** « 1 tâche », « 3 tâches » ; les mots suivants s'accordent aussi (« 2 tâches bloquées »). */
export const count = (n: number, words: string) => `${n.toLocaleString('fr-FR')} ${n > 1 ? words.split(' ').map((w) => (/[sxz]$/.test(w) || w.length < 3 ? w : `${w}s`)).join(' ') : words}`
/** Quantité et unité : « 3 barres », « 300 sacs 50 kg », mais « 12 m³ » et « 2,5 kg » (un symbole ne s'accorde pas). */
export const qty = (n: number, unit: string) => `${n.toLocaleString('fr-FR')} ${n >= 2 ? unit.replace(/^[a-zà-ÿ]{2,}[a-rt-wyà-ÿ](?= |$)/i, '$&s') : unit}`
/** Note de sécurité à partir de laquelle un ouvrier est signalé : la même que le service d'évaluation. */
export const LOW_SAFETY = 2
/** Le dernier avis noté de chaque ouvrier, jusqu'à ce jour, quand sa sécurité est basse. */
export function lowSafety(until = '9999'): Review[] {
  const last = new Map<string, Review>()
  for (const r of reviews) if (r.criteria && r.date <= until && (r.at ?? r.date) > (last.get(r.workerId)?.at ?? last.get(r.workerId)?.date ?? '')) last.set(r.workerId, r)
  return [...last.values()].filter((r) => r.criteria![2] <= LOW_SAFETY)
}
export const teamCriteria = () => { const rated = workers.map((w) => workerCriteria(w.id)).filter((c): c is number[] => c !== null); return criteria.map((_, i) => round1(rated.reduce((a, c) => a + c[i], 0) / (rated.length || 1))) }

export interface Review { id: string; workerId: string; taskId: string; score: number; comment: string; date: string; criteria?: number[]; projectId?: string; at?: string /* date et heure, pour savoir lequel est le dernier */ }
export const reviews: Review[] = [
  { id: 'r1', workerId: 'w1', taskId: 't5', score: 5, comment: 'Travail propre, en avance sur le planning.', date: '2026-11-06' },
  { id: 'r2', workerId: 'w1', taskId: 't1', score: 4, comment: 'Bonne coordination avec l’équipe de coffrage.', date: '2026-12-02' },
  { id: 'r3', workerId: 'w11', taskId: 't8', score: 5, comment: 'Essais de pression réussis du premier coup.', date: '2026-11-20' },
  { id: 'r4', workerId: 'w3', taskId: 't6', score: 3, comment: 'Retard sur le tirage des câbles.', date: '2026-12-04' },
  { id: 'r5', workerId: 'w5', taskId: 't2', score: 5, comment: 'Menuiseries posées sans reprise.', date: '2026-12-01' },
]

// category, specs : gardés tels quels pour le service
export interface Material { id: string; name: string; unit: string; price: number; category?: string; specs?: Record<string, unknown> }
export const materials: Material[] = [
  { id: 'm1', name: 'Ciment CEM II 42,5', unit: 'sac 50 kg', price: 18.5 },
  { id: 'm2', name: 'Acier HA12', unit: 'tonne', price: 2950 },
  { id: 'm3', name: 'Sable 0/4', unit: 'm³', price: 42 },
  { id: 'm4', name: 'Gravier 5/15', unit: 'm³', price: 48 },
  { id: 'm5', name: 'Brique 12 trous', unit: 'palette', price: 310 },
  { id: 'm6', name: 'Carrelage grès 60×60', unit: 'm²', price: 36 },
  { id: 'm7', name: 'Plaque de plâtre BA13', unit: 'plaque', price: 14.2 },
  { id: 'm8', name: 'Bois de coffrage', unit: 'm³', price: 820 },
]
const noMaterial: Material = { id: '', name: 'Matériau supprimé', unit: '', price: 0 }
export const materialById = (id: string) => materials.find((m) => m.id === id) ?? noMaterial

export interface Stock { id: string; materialId: string; projectId: string; qty: number; threshold: number }
export const stock: Stock[] = [
  { id: 's1', materialId: 'm1', projectId: 'p2', qty: 140, threshold: 200 },
  { id: 's2', materialId: 'm2', projectId: 'p4', qty: 0.8, threshold: 3 },
  { id: 's3', materialId: 'm3', projectId: 'p2', qty: 65, threshold: 40 },
  { id: 's4', materialId: 'm5', projectId: 'p1', qty: 22, threshold: 10 },
  { id: 's5', materialId: 'm7', projectId: 'p1', qty: 90, threshold: 120 },
  { id: 's6', materialId: 'm1', projectId: 'p1', qty: 260, threshold: 150 },
  { id: 's7', materialId: 'm4', projectId: 'p5', qty: 110, threshold: 60 },
  { id: 's8', materialId: 'm8', projectId: 'p2', qty: 4, threshold: 6 },
]

export interface Shortage { id: string; materialId: string; projectId: string; missing: number; date: string }
export const shortages: Shortage[] = [
  { id: 'sh1', materialId: 'm2', projectId: 'p4', missing: 2.5, date: '2026-12-04' },
  { id: 'sh2', materialId: 'm1', projectId: 'p2', missing: 80, date: '2026-12-07' },
  { id: 'sh3', materialId: 'm7', projectId: 'p1', missing: 40, date: '2026-12-08' },
]

export interface Order { id: string; materialId: string; projectId: string; qty: number; status: OrderStatus; date: string; notes: string[] }
export const orders: Order[] = [
  { id: 'o1', materialId: 'm2', projectId: 'p4', qty: 3, status: 'ORDERED', date: '2026-12-05', notes: [] },
  { id: 'o2', materialId: 'm1', projectId: 'p2', qty: 300, status: 'ORDERED', date: '2026-12-07', notes: [] },
  { id: 'o3', materialId: 'm6', projectId: 'p1', qty: 420, status: 'DELIVERED', date: '2026-11-28', notes: ['BL-2026-1182.pdf'] },
  { id: 'o4', materialId: 'm8', projectId: 'p2', qty: 6, status: 'DELIVERED', date: '2026-11-21', notes: ['BL-2026-1140.pdf', 'Photo-réception.jpg'] },
  { id: 'o5', materialId: 'm5', projectId: 'p5', qty: 12, status: 'CANCELLED', date: '2026-11-15', notes: [] },
]

export interface BudgetLine { id: string; projectId: string; category: Category; amount: number; actual: number; invoices: string[] }
export const budgetLines: BudgetLine[] = [
  { id: 'b1', projectId: 'p2', category: 'LABOR', amount: 1_900_000, actual: 1_210_000, invoices: [] },
  { id: 'b2', projectId: 'p2', category: 'MATERIALS', amount: 2_600_000, actual: 1_480_000, invoices: ['FAC-SOTACIB-0912.pdf', 'FAC-ACIERS-1103.pdf'] },
  { id: 'b3', projectId: 'p2', category: 'EQUIPMENT', amount: 700_000, actual: 330_000, invoices: ['FAC-GRUES-0044.pdf'] },
  { id: 'b4', projectId: 'p2', category: 'SUBCONTRACTING', amount: 450_000, actual: 100_000, invoices: [] },
  { id: 'b5', projectId: 'p2', category: 'OTHER', amount: 150_000, actual: 0, invoices: [] },
  { id: 'b6', projectId: 'p1', category: 'LABOR', amount: 820_000, actual: 610_000, invoices: [] },
  { id: 'b7', projectId: 'p1', category: 'MATERIALS', amount: 1_200_000, actual: 870_000, invoices: ['FAC-CERAM-1128.pdf'] },
  { id: 'b8', projectId: 'p1', category: 'EQUIPMENT', amount: 380_000, actual: 110_000, invoices: [] },
  { id: 'b9', projectId: 'p4', category: 'MATERIALS', amount: 600_000, actual: 440_000, invoices: [] },
  { id: 'b10', projectId: 'p4', category: 'LABOR', amount: 500_000, actual: 200_000, invoices: [] },
]

// lineId : le poste budgétaire du coût (services)
export interface Cost { id: string; projectId: string; lineId?: string; date: string; source: CostSource; label: string; amount: number }
export const costs: Cost[] = [
  { id: 'c1', projectId: 'p2', date: '2026-12-08', source: 'LABOR', label: 'Pointage, coulage niveau 5', amount: 1_840 },
  { id: 'c2', projectId: 'p2', date: '2026-12-07', source: 'LABOR', label: 'Pointage, coulage niveau 5', amount: 2_060 },
  { id: 'c3', projectId: 'p2', date: '2026-11-21', source: 'MATERIAL', label: 'Bois de coffrage, 6 m³', amount: 4_920 },
  { id: 'c4', projectId: 'p2', date: '2026-11-18', source: 'MANUAL', label: 'Location grue, novembre', amount: 18_500 },
  { id: 'c5', projectId: 'p1', date: '2026-11-28', source: 'MATERIAL', label: 'Carrelage grès, 420 m²', amount: 15_120 },
  { id: 'c6', projectId: 'p1', date: '2026-12-08', source: 'LABOR', label: 'Pointage, aménagement bloc B', amount: 900 },
]

// Dépense cumulée par mois depuis le début du chantier, en part du coût réel d'aujourd'hui (dernière valeur = 1).
export const spending: Record<string, number[]> = {
  p1: [0.03, 0.09, 0.16, 0.25, 0.35, 0.45, 0.57, 0.7, 0.86, 1],
  p2: [0.04, 0.1, 0.17, 0.25, 0.34, 0.43, 0.52, 0.6, 0.7, 0.8, 0.91, 1],
  p4: [0.08, 0.2, 0.35, 0.52, 0.7, 0.88, 1],
}

// Alertes ouvertes à la fin de chaque semaine ; la dernière est la liste d'aujourd'hui.
export const alertWeeks: { labels: string[] } & Record<AlertKind, number[]> = {
  labels: ['19 oct.', '26 oct.', '2 nov.', '9 nov.', '16 nov.', '23 nov.', '30 nov.', '7 déc.'],
  TASK_DELAY: [1, 2, 2, 1, 3, 2, 2, 1], MATERIAL_SHORTAGE: [0, 1, 1, 0, 1, 1, 2, 2], BUDGET_OVERRUN: [0, 0, 0, 0, 0, 1, 1, 1], WORKER_SAFETY: [0, 0, 0, 0, 0, 0, 0, 0],
}

// to : l'écran où la corriger (alertes calculées)
export interface Alert { id: string; kind: AlertKind; projectId: string; detail: string; age: string; by: string; to?: string }
export const alerts: Alert[] = [
  { id: 'a1', kind: 'BUDGET_OVERRUN', projectId: 'p2', detail: 'Le poste Matériaux dépasse la projection de 12 % à 48 % d’avancement.', age: 'il y a 5 h', by: 'Sana Ben Ali' },
  { id: 'a2', kind: 'MATERIAL_SHORTAGE', projectId: 'p4', detail: 'Acier HA12 sous le seuil : 0,8 t pour 3 t. La charpente est bloquée.', age: 'il y a 4 j', by: 'Leila Chaabane' },
  { id: 'a3', kind: 'TASK_DELAY', projectId: 'p1', detail: 'Réseau électrique, étages 1 à 3 : 4 jours de retard.', age: 'hier', by: 'Hatem Gharbi' },
  { id: 'a4', kind: 'MATERIAL_SHORTAGE', projectId: 'p2', detail: 'Ciment CEM II : 140 sacs pour un seuil de 200.', age: 'hier', by: 'Hatem Gharbi' },
]

export interface Notification { id: string; title: string; message: string; received: string; read: boolean; to: string }
export const notifications: Notification[] = [
  { id: 'n1', title: 'Pénurie signalée', message: 'Plaque de plâtre BA13 : 40 manquantes sur Résidence Les Oliviers.', received: 'il y a 12 min', read: false, to: '/materiaux/penuries' },
  { id: 'n2', title: 'Dépassement probable', message: 'Tour Lac 2 : le poste Matériaux dépasse la projection.', received: 'il y a 5 h', read: false, to: '/alertes' },
  { id: 'n3', title: 'Commande livrée', message: 'Bois de coffrage livré sur Tour Lac 2, bon joint.', received: 'hier', read: true, to: '/materiaux/commandes' },
  { id: 'n4', title: 'Nouveau compte', message: 'Leila Chaabane a rejoint Sfax Béton.', received: 'il y a 3 j', read: true, to: '/admin/utilisateurs' },
]

export interface FileItem { name: string; size: string; date: string }
export const certifications: Record<string, FileItem[]> = {
  w1: [{ name: 'CACES-R482-Amine-Gharbi.pdf', size: '412 Ko', date: '2026-03-14' }, { name: 'Habilitation-travail-en-hauteur.pdf', size: '186 Ko', date: '2025-11-02' }],
  w8: [{ name: 'CACES-R487-grue-a-tour.pdf', size: '530 Ko', date: '2026-01-20' }],
}

// Progression du portefeuille (graphique de la direction et du chef de projet)
export const progressSeries: { title: string; info: string; labels: string[]; values: number[]; planned: number[]; max: number; step: number; unit: string } = {
  title: 'Avancement du portefeuille', info: 'Moyenne des chantiers en cours, comparée au planning.',
  labels: ['juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.'],
  // décembre = moyenne des quatre chantiers en cours (70, 48, 60, 22) ; planned = ce que le planning prévoyait
  values: [12, 17, 23, 30, 37, 44, 50],
  planned: [13, 19, 26, 34, 42, 49, 56],
  max: 60, step: 20, unit: ' %',
}

// ---- Petites aides d'affichage ----
export const frDate = (iso: string) => (iso ? iso.split('-').reverse().join('/') : '—')
const months = ['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.']
export const shortDate = (iso: string) => { if (!iso) return '—'; const [, m, d] = iso.split('-'); return `${Number(d)} ${months[Number(m) - 1]}` }
export const tnd = (n: number) => `${n.toLocaleString('fr-FR', { maximumFractionDigits: n < 100 ? 2 : 0 })} DT`
// en millions de dinars ; un petit montant reste en dinars (« 0,02 MDT » ne dit plus rien)
export const mdt = (n: number) => (Math.abs(n) < 100_000 ? tnd(Math.round(n)) : `${(n / 1_000_000).toLocaleString('fr-FR', { maximumFractionDigits: 2 })} MDT`)
export const initials = (name: string) => name.split(/\s+/).map((w) => w[0] ?? '').join('').slice(0, 2).toUpperCase()
export const companyName = (id: string | null) => companies.find((c) => c.id === id)?.name ?? '—'

// ---- Démonstration ou services ----
// Les écrans importent ces tableaux et ces objets une fois ; on ne les remplace donc jamais, on change leur contenu.
const lists = { companies, users, projects, phases, tasks, workers, assignments, timesheets, reviews, materials, stock, shortages, orders, budgetLines, costs, alerts, notifications }
const maps = { siteContacts, criteriaOf, spending, certifications, alertWeeks, progressSeries }
const seed = structuredClone({ lists, maps })
/** Remplace le contenu d'un tableau (même tableau pour tous les écrans). */
export function fill<T>(list: T[], rows: T[]) { list.length = 0; list.push(...rows) }
function refill(target: Record<string, unknown>, from: Record<string, unknown>) { for (const k of Object.keys(target)) delete target[k]; Object.assign(target, from) }
/** Passe des données d'exemple (false) aux données des services (true : tout est vidé, api/live.ts remplit). */
/** Services déjà lus depuis la connexion ; ceux qui ne répondent pas et n'ont encore rien donné (leurs chiffres sont inconnus, pas nuls). */
export const seen = new Set<string>(), missing = new Set<string>()
export function setLive(on: boolean) {
  LIVE = on
  seen.clear(); missing.clear()
  TODAY = on ? new Date().toLocaleDateString('sv') : DEMO_TODAY // « sv » : AAAA-MM-JJ, à l'heure locale
  const copy = structuredClone(seed)
  for (const k of Object.keys(lists) as (keyof typeof lists)[]) fill(lists[k] as unknown[], on ? [] : copy.lists[k])
  for (const k of Object.keys(maps) as (keyof typeof maps)[]) refill(maps[k], on && k !== 'alertWeeks' && k !== 'progressSeries' ? {} : copy.maps[k])
  if (on) { for (const k of ['labels', 'TASK_DELAY', 'MATERIAL_SHORTAGE', 'BUDGET_OVERRUN'] as const) alertWeeks[k] = []; Object.assign(progressSeries, { labels: [], values: [], planned: [] }) }
}
