// Dates du planning, en jours UTC (pas de changement d'heure). Vérifié par scripts/check-dates.mjs.
const DAY = 86_400_000
const num = (iso: string) => Date.parse(`${iso}T00:00:00Z`) / DAY
const iso = (n: number) => new Date(n * DAY).toISOString().slice(0, 10)

export const addDays = (d: string, n: number) => iso(num(d) + n)
export const diffDays = (a: string, b: string) => num(b) - num(a)
/** 0 = lundi … 6 = dimanche */
export const weekday = (d: string) => (new Date(num(d) * DAY).getUTCDay() + 6) % 7
export const monday = (d: string) => addDays(d, -weekday(d))
export const monthStart = (d: string) => `${d.slice(0, 7)}-01`
export const addMonths = (d: string, n: number) => {
  const m = Number(d.slice(0, 4)) * 12 + Number(d.slice(5, 7)) - 1 + n
  return `${Math.floor(m / 12)}-${String((m % 12) + 1).padStart(2, '0')}-01`
}
/** Partie visible d'une tâche (fin incluse) dans une fenêtre de `days` jours ; null si elle est dehors. */
export function clip(start: string, end: string, from: string, days: number) {
  const a = diffDays(from, start), b = diffDays(from, end) + 1
  const at = Math.max(0, a), to = Math.min(days, b)
  return to <= at ? null : { at, span: to - at, before: a < 0, after: b > days }
}
