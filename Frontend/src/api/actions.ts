// Créer, modifier, supprimer : une description par type d'élément, la même pour les deux modes.
// Compte réel : appel au service, puis relecture de ce service. Compte de démonstration : le même changement dans les données d'exemple.
// Les formulaires envoient des valeurs texte nommées comme les champs des services (startDate, hourlyRate…) :
// les erreurs de validation renvoyées par un service retombent ainsi sur le bon champ.
import { endpoints as E } from '../config.ts'
import { api, ApiError } from './http.ts'
import { blank, link, load, map, type Service } from './live.ts'
import * as d from '../mock/data.ts'

export type Values = Record<string, string>
type Dto = Record<string, any> // eslint-disable-line @typescript-eslint/no-explicit-any
type Row = { id: string } & Dto
const num = (s: string) => Number(String(s ?? '').replace(',', '.'))
const instant = (date: string) => (date ? new Date(`${date}T12:00:00`).toISOString() : new Date().toISOString())

interface Def {
  list: Row[]
  service: Service
  /** Autres services à relire un peu plus tard : les événements (coût d'un pointage, tâche bloquée par une pénurie) y arrivent après coup. */
  also?: Service[]
  url: (v: Values) => string
  item: (id: string, row: Row) => string
  /** Ligne des écrans → valeurs du formulaire (pré-remplit une modification, complète les champs que le formulaire ne montre pas). */
  form: (row: Row) => Values
  /** Valeurs du formulaire → corps attendu par le service. */
  body: (v: Values, user: d.User, editing: boolean) => Dto
  /** Démonstration : corps → ligne des écrans. */
  row: (dto: Dto, v: Values) => Dto
  blank?: Dto
  /** Compte réel : appel de plus, une fois l'élément enregistré (ce qui a son propre stockage dans le service). */
  after?: (id: string, v: Values) => Promise<unknown>
}
const s = (x: unknown) => (x === undefined || x === null ? '' : String(x))
/** Deux dates dans l'ordre, vérifié avant l'envoi : le service répond par un refus sans explication. */
function order(from: string, to: string, field: string) { if (from && to && to < from) throw new ApiError(400, 'La date de fin est avant la date de début.', { [field]: 'Doit être le même jour ou après le début' }) }

/** Les cinq notes d'un avis si elles sont toutes données, sinon rien. */
const marksOf = (v: Values) => { const c = d.criteria.map((_, i) => num(v[`c${i}`])); return c.every((n) => n >= 1 && n <= 5) ? c : undefined }

const defs = {
  company: {
    list: d.companies, service: 'identity', url: () => E.companies, item: E.company,
    form: (r) => ({ name: r.name, city: r.city }), body: (v) => ({ name: v.name.trim(), city: v.city?.trim() ?? '' }), row: map.company,
  },
  user: {
    list: d.users, service: 'identity', url: () => E.registrations, item: E.user,
    form: (r) => ({ fullName: r.fullName, email: r.email, role: r.role, companyId: s(r.companyId), contactEmail: s(r.contactEmail) }),
    body: (v, _u, editing) => ({ fullName: v.fullName.trim(), role: v.role, companyId: v.companyId || null, contactEmail: v.contactEmail?.trim() || (editing ? '' : null) /* '' efface, null laisse tel quel */, ...(editing ? {} : { email: v.email.trim() }) }),
    row: (b, v) => map.user({ ...b, email: v.email }),
  },
  project: {
    list: d.projects, service: 'planning', also: ['materials', 'budget'], url: () => E.projects, item: E.project, blank: blank.project,
    form: (r) => ({ name: r.name, address: r.address, startDate: r.start, endDate: r.end, status: r.status }),
    body: (v, u) => { order(v.startDate, v.endDate, 'endDate'); return { companyId: v.companyId || u.companyId, name: v.name.trim(), address: v.address.trim(), startDate: v.startDate, endDate: v.endDate, status: v.status || 'PLANNED' } },
    row: map.project,
  },
  phase: {
    list: d.phases, service: 'planning', url: (v) => E.phases(v.projectId), item: (id, r) => E.phase(r.projectId, id),
    form: (r) => ({ projectId: r.projectId, name: r.name, position: s(r.position) }), body: (v) => ({ name: v.name.trim(), position: num(v.position) || 1 }),
    row: (b, v) => map.phase({ ...b, projectId: v.projectId }),
  },
  task: {
    list: d.tasks, service: 'planning', url: () => E.tasks, item: E.task, blank: blank.task,
    form: (r) => ({ phaseId: r.phaseId, name: r.name, plannedEnd: r.due, requiredSkill: r.skill, progress: s(r.progress), status: r.status }),
    body: (v, _u, editing) => ({ name: v.name.trim(), plannedEnd: v.plannedEnd, requiredSkill: v.requiredSkill, ...(editing ? { progress: num(v.progress), status: v.status } : { phaseId: v.phaseId }) }),
    row: (b, v) => {
      const t = map.task({ progress: 0, status: 'TODO', ...b, phaseId: v.phaseId, projectId: d.phases.find((p) => p.id === v.phaseId)?.projectId })
      return d.tasks.some((x) => x.id === t.id) ? t : { ...t, start: t.due < d.TODAY ? t.due : d.TODAY } // nouvelle tâche : elle commence aujourd'hui
    },
  },
  worker: {
    list: d.workers, service: 'workforce', url: () => E.workers, item: E.worker, blank: blank.worker,
    form: (r) => ({ fullName: r.fullName, hourlyRate: s(r.rate), skills: r.skills.join(',') }),
    body: (v, u) => ({ companyId: u.companyId, fullName: v.fullName.trim(), hourlyRate: num(v.hourlyRate), skills: v.skills ? v.skills.split(',') : [] }),
    row: map.worker,
  },
  assignment: {
    list: d.assignments, service: 'workforce', url: () => E.assignments, item: E.assignment,
    form: (r) => ({ workerId: r.workerId, taskId: r.taskId, from: r.from, to: r.to }),
    body: (v) => { order(v.from, v.to, 'to'); return { workerId: v.workerId, taskId: v.taskId, from: v.from, to: v.to } }, row: map.assignment,
  },
  timesheet: {
    list: d.timesheets, service: 'workforce', also: ['budget'], url: () => E.timesheets, item: E.timesheet,
    form: (r) => ({ workerId: r.workerId, taskId: r.taskId, date: r.date, hours: s(r.hours) }), body: (v) => ({ workerId: v.workerId, taskId: v.taskId, date: v.date, hours: num(v.hours) }), row: map.timesheet,
  },
  review: {
    list: d.reviews, service: 'evaluation', url: () => E.reviews, item: E.review,
    // cinq critères (c0…c4, de 1 à 5) : la note envoyée est leur moyenne arrondie ; le détail part dans son propre stockage (after).
    // Les anciens avis, dont le détail suivait le commentaire, se lisent encore (splitCriteria).
    form: (r) => ({ workerId: r.workerId, taskId: r.taskId, score: s(r.score), comment: r.comment, ...Object.fromEntries(d.criteria.map((_, i) => [`c${i}`, s(r.criteria?.[i] ?? r.score)])) }),
    body: (v, u, editing) => {
      const c = d.criteria.map((_, i) => num(v[`c${i}`])), detailed = c.every((n) => n >= 1 && n <= 5)
      const comment = v.comment?.trim() ?? ''
      return { score: detailed ? Math.round(c.reduce((a, n) => a + n, 0) / c.length) : num(v.score), comment, ...(editing ? {} : { workerId: v.workerId, taskId: v.taskId, projectId: d.taskById(v.taskId).projectId, authorId: u.id }) }
    },
    row: (b, v) => ({ ...map.review({ ...b, workerId: v.workerId, taskId: v.taskId }), ...(marksOf(v) ? { criteria: marksOf(v) } : {}), date: d.TODAY }),
    after: (id, v) => (marksOf(v) ? api('PUT', E.reviewCriteriaOf(id), { marks: marksOf(v) }) : Promise.resolve()),
  },
  material: {
    list: d.materials, service: 'materials', url: () => E.materials, item: E.material,
    form: (r) => ({ name: r.name, unit: r.unit, unitPrice: s(r.price), category: r.category ?? '', specs: JSON.stringify(r.specs ?? {}) }),
    body: (v) => ({ name: v.name.trim(), unit: v.unit, unitPrice: num(v.unitPrice), category: v.category || 'divers', specs: JSON.parse(v.specs || '{}') }),
    row: map.material,
  },
  stock: {
    list: d.stock, service: 'materials', url: (v) => E.stocks(v.materialId), item: (id, r) => E.stock(r.materialId, id),
    form: (r) => ({ materialId: r.materialId, projectId: r.projectId, quantity: s(r.qty), threshold: s(r.threshold) }),
    body: (v) => ({ projectId: v.projectId, quantity: num(v.quantity), threshold: num(v.threshold) }), row: (b, v) => map.stock({ ...b, materialId: v.materialId }),
  },
  shortage: {
    list: d.shortages, service: 'materials', also: ['planning'], url: () => E.shortages, item: E.shortage,
    form: (r) => ({ materialId: r.materialId, projectId: r.projectId, missingQty: s(r.missing) }),
    body: (v) => {
      // le service rattache un manque à une ligne de stock : on retrouve celle du matériau sur ce chantier
      const line = d.stock.find((x) => x.materialId === v.materialId && x.projectId === v.projectId)
      if (!line) throw new ApiError(400, 'Ce matériau n’a pas de ligne de stock sur ce chantier. Demandez aux achats de la créer (Matériaux › Stock), puis signalez le manque.', { materialId: 'Pas de stock suivi sur ce chantier' })
      return { siteStockId: line.id, missingQty: num(v.missingQty) }
    },
    row: (b, v) => ({ id: b.id, materialId: v.materialId, projectId: v.projectId, missing: b.missingQty, date: d.TODAY }),
  },
  order: {
    list: d.orders, service: 'materials', also: ['budget', 'planning'], url: () => E.orders, item: E.order, blank: blank.order,
    form: (r) => ({ materialId: r.materialId, projectId: r.projectId, quantity: s(r.qty), status: r.status }),
    body: (v, _u, editing) => ({ projectId: v.projectId, materialId: v.materialId, quantity: num(v.quantity), ...(editing ? { status: v.status } : {}) }),
    row: (b) => ({ ...map.order({ status: 'ORDERED', ...b }), date: d.TODAY }),
  },
  budgetLine: {
    list: d.budgetLines, service: 'budget', url: () => E.budgetLines, item: E.budgetLine, blank: blank.budgetLine,
    form: (r) => ({ id: r.id, projectId: r.projectId, category: r.category, amount: s(r.amount) }),
    body: (v) => {
      // un seul poste par catégorie et par chantier : sinon on ne sait plus lequel reçoit les coûts de main-d'œuvre ou de matériaux
      if (d.budgetLines.some((b) => b.projectId === v.projectId && b.category === v.category && b.id !== v.id)) throw new ApiError(409, 'Ce chantier a déjà un poste pour cette catégorie : modifiez son montant.', { category: 'Poste déjà présent sur ce chantier' })
      return { projectId: v.projectId, category: v.category, amount: num(v.amount) }
    },
    row: map.budgetLine,
  },
  cost: {
    list: d.costs, service: 'budget', url: (v) => E.costs(v.lineId), item: (id, r) => E.cost(r.lineId, id),
    form: (r) => ({ lineId: s(r.lineId), amount: s(r.amount), date: r.date, source: r.source }),
    body: (v) => ({ source: v.source || 'MANUAL', amount: num(v.amount), occurredAt: instant(v.date) }),
    row: (b, v) => { const line = d.budgetLines.find((x) => x.id === v.lineId); return { id: b.id, lineId: v.lineId, projectId: line?.projectId ?? '', date: v.date || d.TODAY, source: b.source, amount: b.amount, label: line ? d.categoryLabel[line.category] : '—' } },
  },
} satisfies Record<string, Def>
export type Kind = keyof typeof defs
const def = (kind: Kind) => defs[kind] as Def

// Démonstration : montants recalculés après un changement, comme le ferait le service budget.
function demoTotals() {
  for (const b of d.budgetLines) if (d.costs.some((c) => c.lineId === b.id)) b.actual = Math.max(b.actual, d.costs.filter((c) => c.lineId === b.id).reduce((a, c) => a + c.amount, 0))
}

let later: ReturnType<typeof setTimeout> | undefined
/** Après un changement réel : relit le service, puis, un peu plus tard, ceux que ses événements touchent. */
async function reread(user: d.User, x: Def, changed: () => void) {
  await load(user, [x.service])
  if (!x.also) return
  clearTimeout(later)
  later = setTimeout(() => { load(user, x.also).then(changed, () => {}) }, 1500) // ponytail: délai fixe ; un flux d'événements (SSE) le remplacerait
}

/** Crée (sans id) ou modifie (avec id). Rend l'identifiant de la ligne. `changed` est rappelé si une relecture différée arrive. */
export async function save(user: d.User, kind: Kind, values: Values, id?: string, changed: () => void = () => {}): Promise<string> {
  const x = def(kind), row = id ? x.list.find((r) => r.id === id) : undefined
  if (id && !row) throw new ApiError(404, 'Élément introuvable : il a peut-être été supprimé.')
  const v = row ? { ...x.form(row), ...values } : values
  const body = x.body(v, user, Boolean(row))
  if (d.LIVE) {
    const res = await api<Dto>(row ? 'PUT' : 'POST', row ? x.item(row.id, row) : x.url(v), body)
    const saved = res?.id ?? id ?? ''
    // l'élément est enregistré : si la suite échoue, on relit quand même avant de remonter l'erreur
    try { if (saved) await x.after?.(saved, v) } finally { await reread(user, x, changed) }
    return saved
  }
  const dto = { ...body, id: id ?? crypto.randomUUID() }
  if (row) Object.assign(row, x.row(dto, v))
  else x.list.unshift({ ...structuredClone(x.blank ?? {}), ...x.row(dto, v) } as Row)
  link(); demoTotals()
  return dto.id
}

export async function remove(user: d.User, kind: Kind, id: string, changed: () => void = () => {}) {
  const x = def(kind), row = x.list.find((r) => r.id === id)
  if (!row) return
  if (d.LIVE) {
    await api('DELETE', x.item(id, row))
    await reread(user, x, changed)
    return
  }
  x.list.splice(x.list.indexOf(row), 1)
  link()
}

// ---- Notifications ----
export async function markRead(user: d.User, id?: string) {
  if (d.LIVE) await api('PATCH', id ? E.notificationRead(id) : E.notificationsReadAll(user.keycloakId ?? ''))
  for (const n of d.notifications) if (!id || n.id === id) n.read = true
}
