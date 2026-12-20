// node scripts/check-dates.mjs : les calculs de dates du planning.
import assert from 'node:assert/strict'
import { addDays, addMonths, clip, diffDays, monday, monthStart, weekday } from '../src/mock/dates.ts'
assert.equal(weekday('2026-12-08'), 1) // mardi
assert.equal(monday('2026-12-08'), '2026-12-07')
assert.equal(monday('2026-12-13'), '2026-12-07') // dimanche : même semaine
assert.equal(addDays('2026-12-31', 1), '2027-01-01')
assert.equal(addMonths('2026-12-08', 1), '2027-01-01')
assert.equal(addMonths('2027-01-08', -1), '2026-12-01')
assert.equal(diffDays(monthStart('2027-02-10'), addMonths('2027-02-10', 1)), 28)
assert.deepEqual(clip('2026-12-07', '2026-12-07', '2026-12-07', 7), { at: 0, span: 1, before: false, after: false })
assert.deepEqual(clip('2026-11-24', '2026-12-18', '2026-12-07', 7), { at: 0, span: 7, before: true, after: true })
assert.equal(clip('2026-11-24', '2026-12-06', '2026-12-07', 7), null)
assert.equal(clip('2026-12-14', '2026-12-20', '2026-12-07', 7), null)
console.log('dates ok')
