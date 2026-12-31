// Données réelles : lit les services par la Gateway et traduit leurs réponses dans les formes de mock/data.ts.
// Un service en panne ne bloque pas les autres : ses tableaux restent vides et load rend son nom.
import { endpoints } from '../config.ts'
import { canRead, type Res } from '../mock/flow.ts'
import { api } from './http.ts'
import * as d from '../mock/data.ts'
import { addDays, addMonths, diffDays, monday } from '../mock/dates.ts'

type Dto = Record<string, any> // eslint-disable-line @typescript-eslint/no-explicit-any
const get = (path: string) => api<Dto[]>('GET', path)
const day = (instant?: string) => (instant ? new Date(instant).toLocaleDateString('sv') : '')

// ---- Ce que les services ne gardent pas, déduit de ce qu'ils gardent ----
// Position approchée d'une ville tunisienne (carte des chantiers) ; ville absente de la liste = pas de repère.
const cityPos: Record<string, [number, number]> = {
  tunis: [36.8065, 10.1815], 'la marsa': [36.8782, 10.3247], ariana: [36.8625, 10.1956], 'ben arous': [36.7531, 10.2189], manouba: [36.8101, 10.0956],
  radès: [36.768, 10.275], rades: [36.768, 10.275], 'el menzah': [36.841, 10.175], 'el ghazela': [36.893, 10.187],
  sfax: [34.7406, 10.7603], sousse: [35.8256, 10.636], bizerte: [37.2744, 9.8739], nabeul: [36.4561, 10.7376], hammamet: [36.4, 10.6167],
  monastir: [35.7643, 10.8113], mahdia: [35.5047, 11.0622], kairouan: [35.6781, 10.0963], gabes: [33.8815, 10.0982], gabès: [33.8815, 10.0982],
  medenine: [33.3549, 10.5055], médenine: [33.3549, 10.5055], zarzis: [33.504, 11.111], djerba: [33.8076, 10.8451], tozeur: [33.9197, 8.1335],
  gafsa: [34.425, 8.7842], beja: [36.7256, 9.1817], béja: [36.7256, 9.1817], jendouba: [36.5011, 8.7803], 'le kef': [36.1742, 8.7049],
  zaghouan: [36.4029, 10.1429], siliana: [36.0849, 9.3708], kasserine: [35.1676, 8.8365], 'sidi bouzid': [35.0382, 9.4849], tataouine: [32.9297, 10.4518], kebili: [33.7044, 8.969],
}
const cityKeys = Object.keys(cityPos)
/** Ville = dernier morceau de l'adresse (« Avenue de la Liberté, La Marsa ») ; position = celle de la ville si elle est connue.
 *  Le dernier morceau d'abord : « Route de Tunis km 4, Sfax » est à Sfax. */
function place(address: string): { city: string; pos: [number, number] | null } {
  const city = address.split(',').pop()?.trim() ?? ''
  const known = (text: string) => cityKeys.find((k) => text.toLowerCase().includes(k))
  const key = known(city) ?? known(address)
  return { city, pos: key ? cityPos[key] : null }
}
/** Nom court pour les étiquettes de graphique : sans le type d'ouvrage en tête ni ce qui suit une virgule, 16 caractères au plus. */
export function shortName(name: string) {
  const s = name.split(',')[0].replace(/^(Résidence|Entrepôt|Clinique|Immeuble|Villa)\s+(?=\S+)/i, '').trim()
  return s.length > 16 ? `${s.slice(0, 15).trimEnd()}…` : s
}

// ---- Réponse d'un service → forme des écrans. Les champs absents du service gardent une valeur neutre. ----
export const map = {
  company: (c: Dto): d.Company => ({ id: c.id, name: c.name, city: c.city ?? '' }),
  user: (u: Dto): d.User => ({ id: u.id, fullName: u.fullName, email: u.email, role: u.role, companyId: u.companyId ?? null, keycloakId: u.keycloakId, contactEmail: u.contactEmail ?? null }),
  project: (p: Dto) => ({ id: p.id as string, name: p.name as string, short: shortName(p.name), address: p.address as string, ...place(p.address ?? ''), start: p.startDate as string, end: p.endDate as string, status: p.status as d.ProjectStatus }),
  phase: (p: Dto): d.Phase => ({ id: p.id, projectId: p.projectId, name: p.name, position: p.position }),
  task: (t: Dto) => ({ id: t.id as string, projectId: t.projectId as string, phaseId: t.phaseId as string, name: t.name as string, status: t.status as d.TaskStatus, progress: t.progress as number, due: t.plannedEnd as string, skill: t.requiredSkill as d.Skill, ref: String(t.id).slice(-5).toUpperCase() }),
  worker: (w: Dto) => ({ id: w.id as string, fullName: w.fullName as string, skills: (w.skills ?? []) as d.Skill[], rate: Number(w.hourlyRate) }),
  assignment: (a: Dto): d.Assignment => ({ id: a.id, workerId: a.workerId, taskId: a.taskId, from: a.from, to: a.to }),
  timesheet: (t: Dto): d.Timesheet => ({ id: t.id, workerId: t.workerId, taskId: t.taskId, date: t.date, hours: Number(t.hours) }),
  review: (r: Dto): d.Review => ({ id: r.id, workerId: r.workerId, taskId: r.taskId, score: r.score, date: day(r.createdAt), at: r.createdAt, projectId: r.projectId, ...d.splitCriteria(r.comment ?? '') }),
  material: (m: Dto): d.Material => ({ id: m.id, name: m.name, unit: m.unit, price: Number(m.unitPrice), category: m.category, specs: m.specs }),
  stock: (s: Dto): d.Stock => ({ id: s.id, materialId: s.materialId, projectId: s.projectId, qty: Number(s.quantity), threshold: Number(s.threshold) }),
  order: (o: Dto) => ({ id: o.id as string, materialId: o.materialId as string, projectId: o.projectId as string, qty: Number(o.quantity), status: o.status as d.OrderStatus }),
  budgetLine: (b: Dto) => ({ id: b.id as string, projectId: b.projectId as string, category: b.category as d.Category, amount: Number(b.amount) }),
}
// Valeurs neutres des champs que seul l'exemple connaît (les écrans les cachent quand elles sont vides).
export const blank = {
  project: { progress: 0, budget: 0, cost: 0, manager: '' },
  task: { start: '', workers: [] as string[], steps: [] as [string, boolean][], notes: [] as string[] },
  worker: { score: 0, reviews: 0, phone: '' },
  order: { date: '', notes: [] as string[] },
  budgetLine: { actual: 0, invoices: [] as string[] },
}

// ---- Chargement, service par service ----
export type Service = 'identity' | 'planning' | 'workforce' | 'evaluation' | 'materials' | 'budget' | 'notification'
export const serviceLabel: Record<Service, string> = {
  identity: 'Comptes', planning: 'Chantiers et tâches', workforce: 'Équipe', evaluation: 'Évaluations', materials: 'Matériaux', budget: 'Budget', notification: 'Notifications',
}
let me: d.User | null = null
let progress: Record<string, number> = {}, scores: Dto[] = [], shortageRows: Dto[] = [], costRows: (Dto & { projectId: string })[] = []
/** Ce qui appartient à l'entreprise du compte. */
const mine = (companyId: unknown) => !me?.companyId || companyId === me.companyId
/** Avis et commandes n'ont pas d'entreprise : reçus de toutes, le super administrateur garde ceux des chantiers de la sienne. */
const onSites = async (rows: Dto[], pids: Promise<string[]>) => { if (me?.role !== 'SUPER_ADMIN') return rows; const known = new Set(await pids); return rows.filter((r) => known.has(r.projectId)) }
const each = <T,>(ids: string[], f: (id: string) => Promise<T>) => Promise.all(ids.map(f))
const ids = (rows: { id: string }[]) => rows.map((r) => r.id)
/** Le rôle lit-il cette liste ? Sinon elle n'est pas demandée (le service la refuserait) et reste vide. */
const may = (r: Res) => !me || canRead(me.role, r)
const getIf = (r: Res, url: string) => (may(r) ? get(url) : Promise.resolve([] as Dto[]))
const allServices: Service[] = ['identity', 'planning', 'workforce', 'evaluation', 'notification', 'materials', 'budget']

/** Numéro de la dernière lecture de chaque service : la réponse d'une lecture plus ancienne est ignorée. */
const turn: Partial<Record<Service, number>> = {}
let turns = 0
/** Une donnée vient de changer : les lectures en cours sont dépassées. */
export const outdate = (s: Service) => { turn[s] = ++turns }
/** Au-delà, l'écran s'ouvre sans attendre le service. */
const PATIENCE = 4000

/** Services qui n'ont pas répondu au dernier chargement. */
let down: Service[] = []

/** Relit les services demandés (tous par défaut), puis recalcule ce qui en dépend.
 *  Les appels partent ensemble ; seuls stock et coûts par chantier attendent GET /projects.
 *  `late` : ne pas attendre un service lent ; il est rappelé quand les derniers ont répondu. */
export async function load(user: d.User, only?: Service[], late?: (down: Service[]) => void): Promise<Service[]> {
  me = user
  if (!d.LIVE) return [] // déconnexion pendant le chargement : les tableaux sont déjà revenus aux exemples
  const wanted = only ? allServices.filter((s) => only.includes(s)) : allServices
  const failed: Service[] = [], waiting = new Set(wanted), started: Partial<Record<Service, number>> = {}
  for (const s of wanted) { outdate(s); started[s] = turn[s] }
  const fresh = (s: Service) => d.LIVE && turn[s] === started[s]

  // Promesse partagée des identifiants de chantiers : résolue dès que GET /projects répond (ou tout de suite si planning n'est pas relu).
  let resolvePids!: (pids: string[]) => void
  const pidsReady: Promise<string[]> = wanted.includes('planning')
    ? new Promise((r) => { resolvePids = r })
    : Promise.resolve(ids(d.projects))

  const loaders: Record<Service, () => Promise<void>> = {
    async identity() {
      // l'administrateur gère comptes et entreprises ; les autres ne lisent que leur propre entreprise (son nom, dans la barre)
      const admin = may('users')
      const [companies, users] = await Promise.all([
        admin ? get(endpoints.companies) : me?.companyId ? api<Dto>('GET', endpoints.company(me.companyId)).then((c) => [c]) : Promise.resolve([] as Dto[]),
        getIf('users', endpoints.users),
      ])
      if (!fresh('identity')) return
      d.fill(d.companies, companies.map(map.company))
      d.fill(d.users, users.map(map.user))
    },
    async planning() {
      let projects: Dto[]
      try {
        projects = (await getIf('projects', endpoints.projects)).filter((p) => mine(p.companyId))
      } catch (e) {
        resolvePids(ids(d.projects))
        throw e
      }
      const pids = ids(projects as { id: string }[])
      resolvePids(pids)
      const pidSet = new Set(pids)
      const [tasks, phases, prog] = await Promise.all([
        getIf('tasks', endpoints.tasks),
        each(pids, (p) => get(endpoints.phases(p))),
        each(pids, (p) => api<Dto>('GET', endpoints.projectProgress(p))),
      ])
      if (!fresh('planning')) return
      progress = Object.fromEntries(prog.map((x) => [x.projectId, x.progress]))
      d.fill(d.projects, projects.map((p) => ({ ...blank.project, ...map.project(p) })))
      d.fill(d.phases, phases.flat().map(map.phase).sort((a, b) => a.position - b.position))
      d.fill(d.tasks, tasks.filter((t) => pidSet.has(t.projectId)).map((t) => ({ ...structuredClone(blank.task), ...map.task(t) })))
    },
    async workforce() {
      const [workers, assignments, timesheets] = await Promise.all([getIf('workers', endpoints.workers), getIf('assignments', endpoints.assignments), getIf('timesheets', endpoints.timesheets)])
      if (!fresh('workforce')) return
      d.fill(d.workers, workers.filter((w) => mine(w.companyId)).map((w) => ({ ...blank.worker, ...map.worker(w) })))
      const known = new Set(ids(d.workers))
      d.fill(d.assignments, assignments.filter((a) => known.has(a.workerId)).map(map.assignment))
      d.fill(d.timesheets, timesheets.filter((t) => known.has(t.workerId)).map(map.timesheet).sort((a, b) => b.date.localeCompare(a.date)))
    },
    async evaluation() {
      // les critères viennent de leur propre stockage ; un service resté à l'ancienne version ne les a pas : les avis se lisent quand même
      const [reviews, sc, crit] = await Promise.all([getIf('reviews', endpoints.reviews).then((r) => onSites(r, pidsReady)), getIf('reviews', endpoints.scores), getIf('reviews', endpoints.reviewCriteria).catch(() => [] as Dto[])])
      if (!fresh('evaluation')) return
      scores = sc
      const marks = new Map(crit.map((c) => [c.reviewId as string, c.marks as number[]]))
      d.fill(d.reviews, reviews.map((r) => { const x = map.review(r), m = marks.get(x.id); return m?.length === d.criteria.length ? { ...x, criteria: m } : x }).sort((a, b) => b.date.localeCompare(a.date)))
    },
    async materials() {
      const [materials, orders, shortages, stockByProject] = await Promise.all([
        getIf('materials', endpoints.materials),
        getIf('orders', endpoints.orders).then((r) => onSites(r, pidsReady)),
        getIf('shortages', endpoints.shortages),
        may('stock') ? pidsReady.then((pids) => each(pids, (p) => get(endpoints.projectStock(p)))) : Promise.resolve([] as Dto[][]),
      ])
      if (!fresh('materials')) return
      shortageRows = shortages
      d.fill(d.materials, materials.map(map.material))
      d.fill(d.orders, orders.map((o) => ({ ...structuredClone(blank.order), ...map.order(o) })))
      d.fill(d.stock, stockByProject.flat().map(map.stock))
    },
    async budget() {
      const [lines, [pids, costs]] = await Promise.all([
        getIf('budget', endpoints.budgetLines),
        pidsReady.then(async (pids) => [pids, may('budget') ? await each(pids, (p) => get(endpoints.projectCosts(p))) : pids.map(() => [] as Dto[])] as const),
      ])
      if (!fresh('budget')) return
      const pidSet = new Set(pids)
      costRows = costs.flatMap((rows, i) => rows.map((c) => ({ ...c, projectId: pids[i] })))
      d.fill(d.budgetLines, lines.filter((b) => pidSet.has(b.projectId)).map((b) => ({ ...structuredClone(blank.budgetLine), ...map.budgetLine(b) })))
    },
    async notification() {
      if (!me?.keycloakId) return
      const rows = await get(endpoints.notifications(me.keycloakId))
      if (!fresh('notification')) return
      d.fill(d.notifications, rows.map((n) => ({ id: n.id, title: n.title, message: n.message, received: ago(n.createdAt), read: n.read, to: notifTarget(n.type, n.subjectId) })))
    },
  }

  const all = Promise.all(wanted.map((s) => loaders[s]().then(() => { if (fresh(s)) d.seen.add(s) }, () => { failed.push(s) }).finally(() => waiting.delete(s))))
  const settle = () => {
    if (!d.LIVE) return []
    const own = wanted.filter(fresh) // une lecture plus récente répond pour les autres
    down = [...down.filter((s) => !own.includes(s)), ...own.filter((s) => failed.includes(s) || waiting.has(s))]
    d.missing.clear()
    for (const s of down) if (!d.seen.has(s)) d.missing.add(s)
    link(); derive()
    return down
  }
  if (late && !(await Promise.race([all.then(() => true), new Promise<boolean>((r) => { setTimeout(() => r(false), PATIENCE) })]))) {
    void all.then(() => { if (d.LIVE && me === user) late(settle()) })
    return settle()
  }
  await all
  return settle()
}

// ---- Liens entre services (dans les deux modes) : les ouvriers d'une tâche sont ceux de ses affectations ----
export function link() {
  const byTask = new Map<string, Set<string>>()
  for (const a of d.assignments) {
    let set = byTask.get(a.taskId)
    if (!set) byTask.set(a.taskId, (set = new Set()))
    set.add(a.workerId)
  }
  for (const t of d.tasks) t.workers = [...(byTask.get(t.id) ?? [])]
}

// ---- Tout ce qui se calcule : notes, budgets, alertes, séries des graphiques ----
const monthLabel = ['janv.', 'févr.', 'mars', 'avr.', 'mai', 'juin', 'juil.', 'août', 'sept.', 'oct.', 'nov.', 'déc.']
const ago = (instant: string) => {
  const n = diffDays(day(instant), d.TODAY)
  return n <= 0 ? 'aujourd’hui' : n === 1 ? 'hier' : `il y a ${n} j`
}
// subjectId : la tâche, le chantier ou l'ouvrier dont parle le message
const notifTarget = (type: string, id?: string) => (type === 'WORKER_SAFETY' && id ? `/equipe/ouvriers/${id}` : type === 'TASK_DELAYED' && id ? `/taches/${id}` : type === 'BUDGET_OVERRUN_RISK' && id ? `/budget?chantier=${id}` : type === 'LOW_STOCK' ? '/materiaux/stock' : /BUDGET/.test(type) ? '/budget' : /SHORTAGE|MATERIAL|ORDER|DELIVER/.test(type) ? '/materiaux/penuries' : /TASK|DELAY/.test(type) ? '/taches' : /ACCESS_REQUEST/.test(type) ? '/admin/utilisateurs' : /USER|ACCOUNT/.test(type) ? '/profil' : '/alertes')

function derive() {
  // tâche : début = première affectation (le service ne garde que la fin prévue) ; à défaut, la fin elle-même
  const minStart = new Map<string, string>()
  for (const a of d.assignments) {
    const cur = minStart.get(a.taskId)
    if (cur === undefined || a.from < cur) minStart.set(a.taskId, a.from)
  }
  for (const t of d.tasks) t.start = minStart.get(t.id) ?? t.due

  // workforce éteint et jamais lu : les évaluations gardent le nom des ouvriers notés, les avis restent donc lisibles
  if (d.LIVE && down.includes('workforce') && d.workers.every((w) => w.nameOnly)) {
    d.fill(d.workers, scores.map((s) => ({ ...blank.worker, id: s.workerId as string, fullName: (s.fullName as string) || 'Ouvrier sans nom', skills: [], rate: 0, nameOnly: true })))
  }

  const scoreByWorker = new Map<string, Dto>()
  for (const s of scores) if (!scoreByWorker.has(s.workerId)) scoreByWorker.set(s.workerId, s)
  for (const w of d.workers) {
    const s = scoreByWorker.get(w.id)
    // note de l'ouvrier : moyenne des notes de ses avis, détail des critères compris, pour qu'elle dise la même chose que le pentagone
    // (le service ne moyenne que les notes entières) ; le service reste la source tant que les avis ne sont pas chargés
    const mine = d.reviews.filter((r) => r.workerId === w.id)
    w.score = mine.length ? Math.round((mine.reduce((a, r) => a + d.reviewNote(r), 0) / mine.length) * 10) / 10 : s ? Number(s.average) : 0
    w.reviews = mine.length || (s?.count ?? 0)
  }

  const stockById = new Map<string, d.Stock>()
  for (const x of d.stock) if (!stockById.has(x.id)) stockById.set(x.id, x)
  d.fill(d.shortages, shortageRows.flatMap((s) => {
    const line = stockById.get(s.siteStockId)
    return line ? [{ id: s.id as string, materialId: line.materialId, projectId: line.projectId, missing: Number(s.missingQty), date: day(s.reportedAt) }] : []
  }))

  const lineById = new Map<string, d.BudgetLine>()
  for (const b of d.budgetLines) if (!lineById.has(b.id)) lineById.set(b.id, b)
  d.fill(d.costs, costRows.map((c) => {
    const line = lineById.get(c.budgetLineId)
    return { id: c.id as string, projectId: c.projectId, lineId: c.budgetLineId as string, date: day(c.occurredAt), source: c.source as d.CostSource, amount: Number(c.amount), label: line ? d.categoryLabel[line.category] : '—' }
  }).sort((a, b) => b.date.localeCompare(a.date)))

  const actualByLine = new Map<string, number>()
  const costByProject = new Map<string, number>()
  for (const c of d.costs) {
    if (c.lineId) actualByLine.set(c.lineId, (actualByLine.get(c.lineId) ?? 0) + c.amount)
    costByProject.set(c.projectId, (costByProject.get(c.projectId) ?? 0) + c.amount)
  }
  const budgetByProject = new Map<string, number>()
  for (const b of d.budgetLines) {
    b.actual = actualByLine.get(b.id) ?? 0
    budgetByProject.set(b.projectId, (budgetByProject.get(b.projectId) ?? 0) + b.amount)
  }
  for (const p of d.projects) {
    p.progress = progress[p.id] ?? 0
    p.budget = budgetByProject.get(p.id) ?? 0
    p.cost = costByProject.get(p.id) ?? 0
  }
  alerts(); series()
}

const pct = (x: number) => Math.round(x * 100)
function alerts() {
  const fr = (n: number) => n.toLocaleString('fr-FR')
  const out: d.Alert[] = []
  for (const p of d.projects) {
    const ov = d.overrun(p)
    if (ov && p.status !== 'CANCELLED') out.push({ id: `over-${p.id}`, kind: 'BUDGET_OVERRUN', projectId: p.id, by: '', age: '', to: `/budget?chantier=${p.id}`, detail: `Le coût réel dépasse de ${pct(ov)} % la dépense prévue à ${p.progress} % d’avancement.` })
  }
  const shortageByKey = new Map<string, d.Shortage>()
  for (const x of d.shortages) {
    const k = `${x.materialId}\0${x.projectId}`
    if (!shortageByKey.has(k)) shortageByKey.set(k, x)
  }
  for (const s of d.stock) if (s.qty < s.threshold && d.projectById(s.projectId).status !== 'CANCELLED') {
    const m = d.materialById(s.materialId), report = shortageByKey.get(`${s.materialId}\0${s.projectId}`)
    out.push({ id: `low-${s.id}`, kind: 'MATERIAL_SHORTAGE', projectId: s.projectId, by: '', age: report ? ago(report.date) : '', to: '/materiaux/commandes', detail: `${m.name} sous le seuil : ${d.qty(s.qty, m.unit)} pour ${fr(s.threshold)}.` })
  }
  for (const t of d.tasks) if (t.status !== 'DONE' && t.due < d.TODAY && !d.closed(t.projectId)) {
    const n = diffDays(t.due, d.TODAY)
    out.push({ id: `late-${t.id}`, kind: 'TASK_DELAY', projectId: t.projectId, by: '', age: `depuis ${n} j`, to: `/taches/${t.id}`, detail: `${t.name} : ${n} jour${n > 1 ? 's' : ''} de retard.` })
  }
  for (const r of d.lowSafety()) {
    const w = d.workers.find((x) => x.id === r.workerId)
    if (w) out.push({ id: `safe-${r.workerId}`, kind: 'WORKER_SAFETY', projectId: r.projectId ?? '', by: '', age: ago(r.at ?? r.date), to: `/equipe/ouvriers/${r.workerId}`, detail: `${w.fullName} : ${r.criteria![2]} sur 5 en sécurité à son dernier avis.` })
  }
  d.fill(d.alerts, out)
}

function series() {
  const costsByProject = new Map<string, d.Cost[]>()
  for (const c of d.costs) {
    let list = costsByProject.get(c.projectId)
    if (!list) costsByProject.set(c.projectId, (list = []))
    list.push(c)
  }

  // dépense cumulée par mois de chaque chantier, en part du coût d'aujourd'hui (costCurve la remet en dinars)
  for (const k of Object.keys(d.spending)) delete d.spending[k]
  for (const p of d.projects) {
    const mine = costsByProject.get(p.id)
    if (!mine?.length || !p.cost) continue
    const asc = [...mine].sort((a, b) => (a.date < b.date ? -1 : a.date > b.date ? 1 : 0))
    const parts: number[] = []
    let idx = 0, acc = 0
    for (let m = `${p.start.slice(0, 7)}-01`; m <= d.TODAY; m = addMonths(m, 1)) {
      const next = addMonths(m, 1)
      while (idx < asc.length && asc[idx].date < next) acc += asc[idx++].amount
      parts.push(acc / p.cost)
    }
    d.spending[p.id] = parts
  }

  // portefeuille : faute d'historique d'avancement dans les services, la dépense réelle cumulée des sept derniers mois,
  // contre le budget consommé régulièrement sur la durée de chaque chantier
  const first = addMonths(`${d.TODAY.slice(0, 7)}-01`, -6), months = Array.from({ length: 7 }, (_, i) => addMonths(first, i))
  // mois en cours : jusqu'à aujourd'hui
  const cutoffs = months.map((m) => { const next = addMonths(m, 1); return next > d.TODAY ? addDays(d.TODAY, 1) : next })
  const spentBuckets = new Array<number>(7).fill(0)
  for (const c of d.costs) {
    for (let i = 0; i < 7; i++) if (c.date < cutoffs[i]) { spentBuckets[i] += c.amount; break }
  }
  const spent = new Array<number>(7)
  let runningSpent = 0
  for (let i = 0; i < 7; i++) { runningSpent += spentBuckets[i]; spent[i] = runningSpent }
  const plan = cutoffs.map((until) => d.projects.reduce((a, p) => { const len = diffDays(p.start, p.end) || 1; return a + p.budget * Math.min(1, Math.max(0, diffDays(p.start, until) / len)) }, 0))
  const top = Math.max(1, ...spent, ...plan), unit = top >= 2e6 ? 1e6 : 1e3, max = niceMax(top / unit)
  Object.assign(d.progressSeries, {
    title: 'Dépense du portefeuille', info: 'Dépense réelle cumulée, comparée au budget s’il était consommé régulièrement sur la durée de chaque chantier.',
    labels: months.map((m) => monthLabel[Number(m.slice(5, 7)) - 1]), values: spent.map((v) => Math.round((v / unit) * 10) / 10), planned: plan.map((v) => Math.round((v / unit) * 10) / 10),
    max, step: max / 4, unit: unit === 1e6 ? ' MDT' : ' kDT',
  })

  // alertes ouvertes à la fin de chacune des huit dernières semaines, reconstituées avec les dates connues
  const weeks = Array.from({ length: 8 }, (_, i) => addDays(monday(d.TODAY), (i - 7) * 7 + 6)).map((w) => (w > d.TODAY ? d.TODAY : w))
  const taskDelays = new Array<number>(8).fill(0)
  for (const t of d.tasks) {
    if (t.status === 'DONE' || d.closed(t.projectId)) continue
    for (let i = 0; i < 8; i++) if (t.due < weeks[i]) { taskDelays[i]++; break }
  }
  for (let i = 1; i < 8; i++) taskDelays[i] += taskDelays[i - 1]

  const matShortages = new Array<number>(8).fill(0)
  for (const s of d.shortages) {
    for (let i = 0; i < 8; i++) if (s.date <= weeks[i]) { matShortages[i]++; break }
  }
  for (let i = 1; i < 8; i++) matShortages[i] += matShortages[i - 1]

  const budgetOverruns = new Array<number>(8).fill(0)
  for (const p of d.projects) {
    const planned = d.plannedCost(p)
    if (planned <= 0) continue
    const limit = planned * 1.05
    const mine = costsByProject.get(p.id)
    if (!mine?.length) continue
    const buckets = new Array<number>(8).fill(0)
    for (const c of mine) {
      for (let i = 0; i < 8; i++) if (c.date <= weeks[i]) { buckets[i] += c.amount; break }
    }
    let acc = 0
    for (let i = 0; i < 8; i++) {
      acc += buckets[i]
      if (acc > limit) budgetOverruns[i]++
    }
  }
  // la dernière semaine est aujourd'hui : elle reprend le compte exact des alertes affichées ailleurs (menu, tableau, tuile)
  const now = (kind: d.Alert['kind']) => d.alerts.filter((a) => a.kind === kind).length
  taskDelays[7] = now('TASK_DELAY'); matShortages[7] = now('MATERIAL_SHORTAGE'); budgetOverruns[7] = now('BUDGET_OVERRUN')
  Object.assign(d.alertWeeks, {
    labels: weeks.map((w) => `${Number(w.slice(8))} ${monthLabel[Number(w.slice(5, 7)) - 1]}`),
    TASK_DELAY: taskDelays,
    MATERIAL_SHORTAGE: matShortages,
    BUDGET_OVERRUN: budgetOverruns,
    WORKER_SAFETY: weeks.map((w) => d.lowSafety(w).length),
  })
}
/** Haut d'axe lisible : 1, 2, 4, 8, 20, 40… juste au-dessus de la plus grande valeur. */
function niceMax(v: number) {
  const pow = 10 ** Math.floor(Math.log10(v || 1))
  return [1, 2, 4, 8, 10].map((k) => k * pow).find((k) => k >= v) ?? 10 * pow
}
