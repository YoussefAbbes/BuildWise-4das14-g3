// node scripts/check-actions.mjs : créer, modifier, supprimer sur les données d'exemple (aucun service), et les garde-fous avant l'envoi.
import assert from 'node:assert/strict'
import * as d from '../src/mock/data.ts'
import { save, remove } from '../src/api/actions.ts'
import { ApiError, tidy } from '../src/api/http.ts'

const pm = d.demoAccounts.PROJECT_MANAGER
const refused = async (run, status) => { await assert.rejects(run, (e) => e instanceof ApiError && e.status === status) }

// ouvrier : création, modification, suppression
const n = d.workers.length
const wid = await save(pm, 'worker', { fullName: ' Zied Essai ', hourlyRate: '13,5', skills: 'MASON,PAINTER' })
const w = d.workers.find((x) => x.id === wid)
assert.deepEqual([w.fullName, w.rate, w.skills, w.reviews], ['Zied Essai', 13.5, ['MASON', 'PAINTER'], 0])
await save(pm, 'worker', { hourlyRate: '15' }, wid)
assert.deepEqual([w.fullName, w.rate, w.skills.length], ['Zied Essai', 15, 2], 'les champs absents du formulaire sont gardés')
await remove(pm, 'worker', wid)
assert.equal(d.workers.length, n)

// tâche : une nouvelle tâche commence aujourd'hui ; la modifier garde son début, ses étapes et ses notes
const tid = await save(pm, 'task', { phaseId: 'ph5', name: 'Essai', plannedEnd: '2026-12-30', requiredSkill: 'MASON' })
assert.deepEqual([d.taskById(tid).projectId, d.taskById(tid).start, d.taskById(tid).status], ['p2', d.TODAY, 'TODO'])
await save(pm, 'task', { status: 'DONE', progress: '100' }, 't1')
assert.deepEqual([d.taskById('t1').status, d.taskById('t1').start, d.taskById('t1').steps.length, d.taskById('t1').name], ['DONE', '2026-12-07', 3, 'Coulage béton, niveau 5'])

// affectation : les ouvriers d'une tâche suivent ses affectations ; dates dans le désordre refusées avant l'envoi
const aid = await save(pm, 'assignment', { workerId: 'w6', taskId: tid, from: '2026-12-10', to: '2026-12-20' })
assert.deepEqual(d.taskById(tid).workers, ['w6'])
await remove(pm, 'assignment', aid)
assert.deepEqual(d.taskById(tid).workers, [])
await refused(() => save(pm, 'assignment', { workerId: 'w6', taskId: tid, from: '2026-12-20', to: '2026-12-10' }), 400)
await refused(() => save(pm, 'project', { name: 'x', address: 'y', startDate: '2027-02-01', endDate: '2027-01-01' }), 400)

// pénurie : rattachée à la ligne de stock du matériau sur le chantier ; refusée s'il n'y en a pas
await save(pm, 'shortage', { projectId: 'p2', materialId: 'm1', missingQty: '12' })
assert.deepEqual([d.shortages[0].projectId, d.shortages[0].materialId, d.shortages[0].missing], ['p2', 'm1', 12])
await refused(() => save(pm, 'shortage', { projectId: 'p5', materialId: 'm6', missingQty: '1' }), 400)

// budget : un poste par catégorie et par chantier ; un coût saisi s'ajoute au réel du poste
await refused(() => save(pm, 'budgetLine', { projectId: 'p2', category: 'LABOR', amount: '10' }), 409)
await save(pm, 'budgetLine', { amount: '2000000' }, 'b1') // modifier son propre poste n'est pas un doublon
assert.equal(d.budgetLines.find((b) => b.id === 'b1').amount, 2_000_000)
const cid = await save(pm, 'cost', { lineId: 'b5', amount: '500', date: '2026-12-08' })
assert.deepEqual([d.costs.find((c) => c.id === cid).projectId, d.costs.find((c) => c.id === cid).label], ['p2', 'Divers'])

// messages des services rendus lisibles
assert.equal(tidy("l'entreprise a encore des utilisateurs : c0000000-0000-0000-0000-000000000002"), "L'entreprise a encore des utilisateurs.")
assert.equal(tidy('cet ouvrier a déjà un avis pour cette tâche'), 'Cet ouvrier a déjà un avis pour cette tâche.')

// retour aux exemples : rien de ce qui précède ne reste
d.setLive(false)
assert.deepEqual([d.workers.length, d.tasks.length, d.taskById('t1').status, d.shortages.length], [11, 13, 'IN_PROGRESS', 3])

// contrôle de saisie des formulaires (src/ui/validate.ts)
{
  const { check, checkAll } = await import('../src/ui/validate.ts')
  const name = { label: 'Nom', name: 'name', required: true, minLength: 2 }
  assert.equal(check(name, ''), 'Champ obligatoire.')
  assert.equal(check(name, '   '), 'Champ obligatoire.')
  assert.match(check(name, 'a'), /2 caractères/)
  assert.match(check(name, 'x'.repeat(121)), /120 caractères au plus/)
  assert.match(check(name, '<b>1</b>'), /< et >/)
  assert.match(check(name, '-- !!'), /lettre ou un chiffre/)
  assert.equal(check(name, 'Résidence Les Jasmins (lot 2)'), '')
  const rate = { label: 'Taux', name: 'hourlyRate', type: 'number', min: 0.01, max: 1000, step: 0.01, required: true }
  assert.equal(check(rate, '12,5'), '')
  assert.match(check(rate, '0'), /Minimum/)
  assert.match(check(rate, '99999999'), /Maximum/)
  assert.match(check(rate, '1.234'), /2 décimales/)
  assert.equal(check(rate, '', true), 'Entrez un nombre.')
  assert.equal(check({ ...rate, step: 0.25, max: 24 }, '7.3'), 'Par pas de 0,25.')
  assert.equal(check({ label: 'N', name: 'position', type: 'number', min: 1, step: 1 }, '1.5'), 'Nombre entier attendu.')
  const day = { label: 'Date', name: 'date', type: 'date', required: true, max: '2026-12-18' }
  assert.equal(check(day, '2026-12-18'), '')
  assert.equal(check(day, '2030-01-01'), 'Au plus tard le 18/12/2026.')
  assert.equal(check(day, '1900-01-01'), 'Au plus tôt le 01/01/2000.')
  assert.match(check(day, '2026-02-30'), /invalide/)
  const mail = { label: 'E-mail', name: 'email', type: 'email', required: true }
  for (const bad of ['pas-un-email', 'a@b', 'a b@c.tn', 'a@@c.tn', '<a>@c.tn']) assert.match(check(mail, bad), /invalide/, bad)
  assert.equal(check(mail, ' chef.projet@buildwise.tn '), '')
  assert.match(check({ label: 'Mot de passe', name: 'password', type: 'password', required: true, minLength: 8 }, 'abc'), /8 caractères/)
  assert.equal(check({ label: 'Commentaire', name: 'comment', type: 'textarea' }, ''), '')
  assert.deepEqual(Object.keys(checkAll([name, rate, mail], { name: 'Ok', hourlyRate: '-1', email: 'x' })), ['hourlyRate', 'email'])
}
// les cinq critères d'un avis : la note est leur moyenne arrondie, le détail suit le commentaire et n'est pas montré
{
  assert.deepEqual(d.splitCriteria('Soudures soignées. [Q5 D4 S5 A3 P4]'), { comment: 'Soudures soignées.', criteria: [5, 4, 5, 3, 4] })
  assert.deepEqual(d.splitCriteria('Sans détail [Q9 D4 S5 A3 P4]'), { comment: 'Sans détail [Q9 D4 S5 A3 P4]' })
  assert.equal(d.joinCriteria('Bien. [Q1 D1 S1 A1 P1]', [5, 4, 5, 3, 4]), 'Bien. [Q5 D4 S5 A3 P4]')
  assert.equal(d.joinCriteria('', [5, 5, 5, 5, 5]), '[Q5 D5 S5 A5 P5]')
  const w = d.workers.find((x) => !d.reviews.some((r) => r.workerId === x.id) && !d.criteriaOf[x.id]) ?? d.workers[0]
  const t = d.tasks[0]
  const before = d.workerCriteria(w.id)
  const rid = await save(pm, 'review', { workerId: w.id, taskId: t.id, c0: '5', c1: '2', c2: '4', c3: '4', c4: '4', comment: 'Essai' })
  const r = d.reviews.find((x) => x.id === rid)
  assert.equal(r.score, 4); assert.equal(r.comment, 'Essai'); assert.deepEqual(r.criteria, [5, 2, 4, 4, 4])
  if (!before) assert.deepEqual(d.workerCriteria(w.id), [5, 2, 4, 4, 4])
  assert.equal(d.teamCriteria().length, 5)
  await save(pm, 'review', { c0: '3', c1: '3', c2: '3', c3: '3', c4: '3', comment: 'Revu' }, rid)
  assert.deepEqual(d.reviews.find((x) => x.id === rid).criteria, [3, 3, 3, 3, 3])
  await remove(pm, 'review', rid)
}
// dates liées : la fin ne peut pas précéder le début, et les bornes venues des autres champs s'appliquent à l'envoi
{
  const { checkAll, effective } = await import('../src/ui/validate.ts')
  const fields = [
    { label: 'Du', name: 'from', type: 'date', required: true, endsWith: 'to', live: (v) => (v.site === 'court' ? { min: '2026-06-01', max: '2027-02-28' } : {}) },
    { label: 'Au', name: 'to', type: 'date', required: true, startsWith: 'from', live: (v) => (v.site === 'court' ? { min: '2026-06-01', max: '2027-02-28' } : {}) },
  ]
  assert.deepEqual(checkAll(fields, { from: '2026-12-08', to: '2026-12-18' }), {})
  assert.deepEqual(checkAll(fields, { from: '2026-12-21', to: '2026-12-18' }), { to: 'Au plus tôt le 21/12/2026.' })
  assert.deepEqual(checkAll(fields, { site: 'court', from: '2026-05-20', to: '2027-03-15' }), { from: 'Au plus tôt le 01/06/2026.', to: 'Au plus tard le 28/02/2027.' })
  assert.equal(effective(fields[1], { site: 'court', from: '2026-12-08' }).min, '2026-12-08')
}
// accords : nombres avec leur nom, quantités avec leur unité
assert.equal(d.count(1, 'tâche bloquée'), '1 tâche bloquée'); assert.equal(d.count(2, 'tâche bloquée'), '2 tâches bloquées'); assert.equal(d.count(0, 'poste'), '0 poste')
assert.equal(d.qty(3, 'barre'), '3 barres'); assert.equal(d.qty(1, 'sac'), '1 sac'); assert.equal(d.qty(12, 'm³'), '12 m³'); assert.equal(d.qty(2.5, 'kg'), '2,5 kg'); assert.equal(d.qty(300, 'sac'), '300 sacs')
assert.equal(d.reviewNote({ score: 5, criteria: [5, 5, 4, 5, 5] }), 4.8); assert.equal(d.reviewNote({ score: 4 }), 4)
console.log('actions ok')
