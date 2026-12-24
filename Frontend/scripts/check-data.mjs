// node scripts/check-data.mjs : les données des graphiques disent la même chose que le reste de la maquette.
import assert from 'node:assert/strict'
import * as d from '../src/mock/data.ts'
for (const w of d.workers) {
  const c = d.criteriaOf[w.id]
  assert.equal(c.length, d.criteria.length, w.fullName)
  assert.ok(Math.abs(c.reduce((a, b) => a + b, 0) / c.length - w.score) < 1e-9, `${w.fullName} : la moyenne des critères n'est pas sa note`)
}
for (const k of ['TASK_DELAY', 'MATERIAL_SHORTAGE', 'BUDGET_OVERRUN']) {
  assert.equal(d.alertWeeks[k].length, d.alertWeeks.labels.length)
  assert.equal(d.alertWeeks[k].at(-1), d.alerts.filter((a) => a.kind === k).length, `${k} : la dernière semaine doit être la liste ouverte`)
}
for (const [id, part] of Object.entries(d.spending)) {
  const p = d.projectById(id), lines = d.budgetLines.filter((b) => b.projectId === id)
  const months = (d.TODAY.slice(0, 4) - p.start.slice(0, 4)) * 12 + (d.TODAY.slice(5, 7) - p.start.slice(5, 7)) + 1
  assert.equal(part.length, months, `${p.name} : une valeur par mois depuis le début`)
  assert.equal(part.at(-1), 1)
  assert.ok(part.every((x, i) => !i || x >= part[i - 1]), `${p.name} : une dépense cumulée ne baisse pas`)
  assert.equal(lines.reduce((a, b) => a + b.actual, 0), p.cost, `${p.name} : réel des postes = coût du chantier`)
  assert.equal(lines.reduce((a, b) => a + b.amount, 0), p.budget, `${p.name} : postes = budget`)
}
assert.equal(new Set(d.timesheets.map((t) => t.id)).size, d.timesheets.length)
for (const w of d.workers) for (const day of new Set(d.timesheets.map((t) => t.date)))
  assert.ok(d.timesheets.filter((t) => t.workerId === w.id && t.date === day).length <= 1, `${w.fullName} pointé deux fois le ${day}`)
console.log('données ok')
