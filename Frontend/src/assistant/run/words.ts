// Every word the run view shows that depends on the service's codes: agents, steps, tools, the values of a change, failures.
// Labels are whole sentences, one per case, so no translated name is ever slotted into another sentence.
import type { AgentId, FailureReason, Step } from '../contract'
import { useGT, useLocale } from '../i18n'
import { areaOf, newItem, type Area, type Line, type Outcome, type Reason } from './plan'

const UUID = /[0-9a-f]{8}-[0-9a-f]{4}-/i

export function useWords() {
  const gt = useGT(), locale = useLocale()
  const agent = (a?: AgentId) =>
    a === undefined ? gt('Assistant') : ({ planning: gt('Planning'), materials: gt('Materials'), workforce: gt('Workforce'), budget: gt('Budget'), evaluation: gt('Evaluation') })[a]

  // ---------- steps ----------
  const reading: Record<Area, string> = {
    sites: gt('Reading the list of sites'), progress: gt("Reading the sites' progress"), phases: gt('Reading the phases'), tasks: gt('Reading the tasks'),
    materials: gt('Reading the material catalog'), stock: gt('Reading the stock'), orders: gt('Reading the orders'),
    shortages: gt('Reading the shortage reports'), notes: gt('Reading the delivery notes'), team: gt('Reading the team'),
    assignments: gt('Reading the assignments'), timesheets: gt('Reading the timesheets'), certifications: gt('Reading the certifications'),
    budget: gt('Reading the budget'), costs: gt('Reading the costs'), invoices: gt('Reading the invoices'), reviews: gt('Reading the reviews and ratings'),
  }
  const changing: Partial<Record<Area, string>> = {
    sites: gt('Changing the sites'), phases: gt('Changing the phases'), tasks: gt('Changing the tasks'), materials: gt('Changing the material catalog'),
    stock: gt('Changing the stock'), orders: gt('Changing the orders'), shortages: gt('Changing the shortage reports'),
    notes: gt('Changing the delivery notes'), team: gt('Changing the team'), assignments: gt('Changing the assignments'),
    timesheets: gt('Changing the timesheets'), certifications: gt('Changing the certifications'), budget: gt('Changing the budget'),
    costs: gt('Changing the costs'), invoices: gt('Changing the invoices'), reviews: gt('Changing the reviews'),
  }
  const step = (s: Step) => {
    const area = areaOf(s.tool)
    switch (s.kind) {
      case 'thinking': return gt('Working out what is needed')
      case 'delegating': return gt('Handing the job to a specialist agent')
      case 'reading': return (area && reading[area]) ?? gt('Reading BuildWise data')
      case 'searching': return gt('Searching the web')
      case 'changing': return (area && changing[area]) ?? gt('Making a change in BuildWise')
      case 'waiting': return gt('Asking for your approval')
      case 'retrying': return gt('A model did not respond, another one is taking over')
      case 'answering': return gt('Writing the answer')
    }
  }

  // ---------- changes of a plan ----------
  const tools: Record<string, string> = {
    create_phase: gt('Create a phase'), create_task: gt('Create a task'), set_task_progress: gt('Set the progress'), update_task: gt('Change a task'),
    delete_project: gt('Delete a site, with its phases and tasks'), delete_phase: gt('Delete a phase, with its tasks'), delete_task: gt('Delete a task'),
    create_material: gt('Add a material'), update_material: gt('Change a material'), delete_material: gt('Delete a material'),
    create_site_stock: gt('Track a material on a site'), update_site_stock: gt('Change a stock line'), delete_site_stock: gt('Delete a stock line'),
    create_order: gt('Create an order'), update_order: gt('Change an order'), delete_order: gt('Delete an order'),
    create_shortage: gt('Report a shortage'), update_shortage: gt('Change a shortage report'), delete_shortage: gt('Delete a shortage report'),
    delete_delivery_note: gt('Delete a delivery note'),
    create_worker: gt('Add a worker'), update_worker: gt('Change a worker'), delete_worker: gt('Delete a worker'),
    create_assignment: gt('Assign a worker'), update_assignment: gt('Change an assignment'), delete_assignment: gt('Delete an assignment'),
    create_timesheet: gt('Log hours'), update_timesheet: gt('Correct logged hours'), delete_timesheet: gt('Delete logged hours'),
    delete_certification: gt('Delete a certification'),
    create_budget_line: gt('Add a budget line'), update_budget_line: gt('Change a budget line'), delete_budget_line: gt('Delete a budget line'),
    create_cost: gt('Book a cost'), update_cost: gt('Change a cost'), delete_cost: gt('Delete a cost'), delete_invoice: gt('Delete an invoice'),
    create_review: gt('Add a review'), update_review: gt('Change a review'), delete_review: gt('Delete a review'),
  }
  const change = (l: Line) => tools[l.tool] ?? (l.danger ? gt('Delete a record') : gt('Change a record'))

  const num = (n: number, o?: Intl.NumberFormatOptions) => new Intl.NumberFormat(locale, o).format(n)
  const day = (v: string) =>
    // a plain date has no time zone: read it and write it in the same one
    new Intl.DateTimeFormat(locale, { dateStyle: 'medium', ...(v.length === 10 && { timeZone: 'UTC' }) }).format(new Date(v))
  const codes: Record<string, string> = {
    MASON: gt('Mason'), ELECTRICIAN: gt('Electrician'), PLUMBER: gt('Plumber'), CRANE_OPERATOR: gt('Crane operator'), CARPENTER: gt('Carpenter'),
    PAINTER: gt('Painter'), WELDER: gt('Welder'), LABORER: gt('Laborer'),
    TODO: gt('To do'), IN_PROGRESS: gt('Ongoing'), BLOCKED: gt('Blocked'), DONE: gt('Completed'),
    ORDERED: gt('Ordered'), DELIVERED: gt('Delivered'), CANCELLED: gt('Cancelled'),
    LABOR: gt('Labor'), MATERIALS: gt('Materials'), MATERIAL: gt('Materials'), EQUIPMENT: gt('Equipment'), SUBCONTRACTING: gt('Subcontracting'),
    OTHER: gt('Other'), MANUAL: gt('Entered by hand'),
  }
  const labels: Record<string, string> = {
    name: gt('Name'), fullName: gt('Name'), progress: gt('Progress'), plannedEnd: gt('Planned end'), requiredSkill: gt('Trade'), skills: gt('Trades'),
    status: gt('Status'), position: gt('Rank'), from: gt('From'), to: gt('To'), date: gt('Day'), hours: gt('Hours'), hourlyRate: gt('Hourly rate'),
    quantity: gt('Quantity'), threshold: gt('Alert below'), missingQty: gt('Missing quantity'), unit: gt('Unit'), unitPrice: gt('Unit price'),
    category: gt('Category'), specs: gt('Details'), amount: gt('Amount'), source: gt('Type of cost'), occurredAt: gt('Date'),
    score: gt('Score'), comment: gt('Comment'),
  }
  const items: Record<string, string> = { projectId: gt('Site'), phaseId: gt('Phase'), taskId: gt('Task'), workerId: gt('Worker'), materialId: gt('Material') }
  const list = (items: string[]) => new Intl.ListFormat(locale, { type: 'unit' }).format(items)
  const show = (key: string, v: unknown): string => {
    if (Array.isArray(v)) return list(v.map((one) => show(key, one)))
    if (v && typeof v === 'object') return list(Object.entries(v).map(([k, one]) => gt('{label}: {value}', { label: k, value: show(k, one) })))
    if (typeof v === 'boolean') return v ? gt('Yes') : gt('No')
    if (typeof v === 'number')
      return key === 'progress' ? num(v / 100, { style: 'percent' }) : key === 'score' ? gt('{score} out of 5', { score: num(v) }) : num(v, { maximumFractionDigits: 2 })
    const s = String(v)
    return /^\d{4}-\d{2}-\d{2}(T|$)/.test(s) && !Number.isNaN(Date.parse(s)) ? day(s) : (codes[s] ?? s)
  }
  /** The meaningful values of a change, as label and value. Ids never: an item the plan creates first is shown by its name. */
  const values = (l: Line): [label: string, value: string][] =>
    Object.entries(l.args).flatMap(([key, v]): [string, string][] => {
      const fresh = newItem(v)
      if (fresh) return [[items[key] ?? gt('New item'), fresh]]
      if (v === undefined || v === null || v === '' || /Id$|^id$/.test(key) || UUID.test(String(v))) return []
      if ((key === 'name' || key === 'fullName') && v === l.name) return []
      return [[labels[key] ?? gt('Other detail'), show(key, v)]]
    })

  const outcome = (o: Outcome) =>
    ({ planned: gt('Planned'), current: gt('In progress'), done: gt('Done'), failed: gt('Failed'), different: gt('Different'), unconfirmed: gt('Not confirmed') })[o]
  const why = (r: Reason) =>
    ({
      state: gt('BuildWise refused this change: the present state of the record does not allow it.'),
      right: gt('You do not have the right to make this change.'),
      silent: gt('BuildWise did not answer: the change may or may not have been made. Check it before asking again.'),
      error: gt('BuildWise returned an error.'),
    })[r]

  const failure = (r?: FailureReason) => {
    switch (r) {
      case 'no_agent_for_role': return gt('No assistant agent is available for your role.')
      case 'spend_limit': return gt('The assistant has reached its usage limit for now. Try again later.')
      case 'not_found': return gt('The assistant could not find what you asked about.')
      case 'busy': return gt('The assistant is busy with another question. Try again in a moment.')
      case 'model_error': return gt('The assistant could not get an answer from its models. Try again in a moment.')
      case 'no_model': return gt('No model is available to answer right now.')
      case 'turn_limit': return gt('This question needed too many steps. Try asking for something smaller.')
      case 'file_not_stored': return gt('A file could not be saved, so the question was not sent. Attach it again.')
      case 'no_file_store': return gt('The assistant cannot receive files at the moment. Ask without an attachment.')
      case 'disabled': return gt('The administrator has switched the assistant off.')
      case 'provider_unavailable': return gt('The model you chose is not available any more. Choose another one in the settings.')
      default: return gt('Something went wrong. Try again.')
    }
  }
  /** For a question whose conversation is no longer on screen. */
  const unsent = (r?: FailureReason) => gt('Your question could not be sent. {reason}', { reason: failure(r) })
  /** Nothing under a tenth of a second: "0.0 s" says nothing. */
  const secs = (ms: number) =>
    ms < 100 ? '' : num(ms / 1000, { style: 'unit', unit: 'second', unitDisplay: 'short', minimumFractionDigits: 1, maximumFractionDigits: 1 })
  return { gt, agent, step, change, values, outcome, why, failure, unsent, num, secs }
}
export type Words = ReturnType<typeof useWords>
