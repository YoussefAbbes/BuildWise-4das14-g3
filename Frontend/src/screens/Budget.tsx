// Budget et coûts (service budget) : synthèse, postes, coûts, factures.
import { useState } from 'react'
import { useMock } from '../mock/store'
import { canEdit } from '../mock/flow'
import { count, budgetLines, categoryLabel, costs, costSourceLabel, frDate, LIVE, mdt, OVERRUN_MARGIN, projectById, projects, TODAY, tnd, type BudgetLine, type Cost } from '../mock/data'
import { endpoints } from '../config'
import { Block, Btn, Data, DataTable, Drawer, EditDrawer, EmptyState, FileList, Page, Progress, RowActions, Select, StatTiles, type Col, type Field } from '../ui/kit'
import { CostLine, Donut } from '../ui/dither'
import { costCurve, options } from './common'

const lineFields = (pid: string, b?: BudgetLine): Field[] => [
  ...(b ? [] : [{ label: 'Chantier', name: 'projectId', type: 'select', value: pid, options: options.projects() } as Field]),
  { label: 'Poste', name: 'category', type: 'select', options: options.categories, value: b?.category },
  { label: 'Montant (DT)', name: 'amount', type: 'number', min: 0.01, max: 999999999.99, step: 0.01, value: b ? String(b.amount) : undefined, required: true },
]
const costFields = (pid: string, c?: Cost): Field[] => [
  ...(c ? [] : [{ label: 'Poste', name: 'lineId', type: 'select', options: options.budgetLines(pid) } as Field]),
  { label: 'Montant (DT)', name: 'amount', type: 'number', min: 0.01, max: 999999999.99, step: 0.01, value: c ? String(c.amount) : undefined, required: true },
  { label: 'Date', name: 'date', type: 'date', max: TODAY, value: c?.date || TODAY, required: true },
]

export function BudgetPage() {
  const { user, query, save, remove, go } = useMock()
  // premier chantier qui a déjà un budget, sinon le premier chantier
  // le chantier choisi est dans l'adresse : un rechargement le garde, et la saisie suivante ne vise pas un autre chantier
  const picked = query.get('chantier') ?? '', setPid = (id: string) => go(`/budget?chantier=${id}`)
  const pid = projects.some((x) => x.id === picked) ? picked : (projects.find((x) => budgetLines.some((b) => b.projectId === x.id)) ?? projects[0])?.id ?? ''
  const [form, setForm] = useState(false), [costForm, setCostForm] = useState(false)
  const [invId, setInv] = useState(''), [editLine, setEditLine] = useState<BudgetLine | null>(null), [editCost, setEditCost] = useState<Cost | null>(null)
  const p = projectById(pid)
  const lines = budgetLines.filter((b) => b.projectId === pid), inv = lines.find((b) => b.id === invId)
  const total = lines.reduce((a, b) => a + b.amount, 0)
  const actual = lines.reduce((a, b) => a + b.actual, 0)
  // projection = coût réel divisé par l'avancement : sans avancement, elle n'existe pas encore (ni l'écart)
  const projection = p.progress ? Math.round(actual / (p.progress / 100)) : null
  const gap = projection === null || !total ? null : projection - total // sans budget fixé, pas d'écart à juger
  // même test que l'alerte « Dépassement » : la projection dépasse le budget de plus que la marge
  const risky = gap !== null && total > 0 && gap / total > OVERRUN_MARGIN
  const pm = user && canEdit(user.role, 'budget'), curve = costCurve(p)

  const lCols: Col<BudgetLine>[] = [
    { label: 'Poste', head: true, cell: (b) => categoryLabel[b.category] },
    { label: 'Budget', num: true, cell: (b) => tnd(b.amount) },
    { label: 'Réel', num: true, cell: (b) => tnd(b.actual) },
    { label: 'Consommé', cell: (b) => { const v = b.amount ? Math.round((b.actual / b.amount) * 100) : 0; return <Progress value={v} tone={v > p.progress + 10 ? 'danger' : undefined} /> } },
    // compter les factures demande un appel par poste : dans le panneau
    ...(LIVE ? [] : [{ label: 'Factures', num: true, cell: (b: BudgetLine) => b.invoices.length }]),
    ...(pm ? [{ label: 'Actions', cell: (b: BudgetLine) => <RowActions name={`le poste ${categoryLabel[b.category]}`} onEdit={() => setEditLine(b)} onDelete={() => { const own = costs.filter((c) => c.lineId === b.id); return remove('budgetLine', b.id, `le poste ${categoryLabel[b.category]} de ${p.name}`, own.length ? `${own.length > 1 ? `Ses ${count(own.length, 'coût enregistré')}` : 'Son coût enregistré'} (${tnd(own.reduce((a, c) => a + c.amount, 0))}) ${own.length > 1 ? 'seront supprimés avec lui et sortiront' : 'sera supprimé avec lui et sortira'} du coût réel du chantier. ` : '') }} /> }] : []),
  ]
  const cCols: Col<Cost>[] = [
    { label: 'Date', cell: (c) => frDate(c.date) },
    { label: 'Source', cell: (c) => costSourceLabel[c.source] },
    { label: 'Libellé', head: true, cell: (c) => c.label },
    { label: 'Montant', num: true, cell: (c) => tnd(c.amount) },
    // un coût saisi à la main se modifie et se supprime ; un coût venu d'un pointage ou d'une livraison se supprime seulement
    // (pointage ou commande corrigés après coup : le service ne retire pas le coût tout seul)
    ...(pm ? [{ label: 'Actions', cell: (c: Cost) => {
      if (!c.lineId) return null
      const what = `le coût de ${tnd(c.amount)} du ${frDate(c.date)} (${costSourceLabel[c.source].toLowerCase()}, ${c.label})`
      const drop = () => remove('cost', c.id, what, c.source === 'MANUAL' ? '' : 'Il vient d’un pointage ou d’une livraison : ne le supprimez que si ce pointage ou cette livraison a été corrigé ou supprimé. ')
      return <RowActions name={what} onEdit={c.source === 'MANUAL' ? () => setEditCost(c) : undefined} onDelete={drop} />
    } }] : []),
  ]
  if (picked && pid !== picked && projects.length) return <Page title="Budget et coûts"><EmptyState text="Ce chantier n’existe plus." action={<Btn to="/budget" icon="budget">Tous les budgets</Btn>} /></Page>
  if (!pid) return <Page title="Budget et coûts"><EmptyState text="Aucun chantier pour le moment : le budget se fixe chantier par chantier." /></Page>
  const filters = <Select label="Chantier" icon="sites" value={pid} onChange={setPid} options={options.projects()} />
  const actions = pm && (
    <>
      {lines.length > 0 && <Btn icon="plus" onClick={() => setCostForm(true)}>Saisir un coût</Btn>}
      <Btn kind="primary" icon="plus" onClick={() => setForm(true)}>Ajouter un poste</Btn>
    </>
  )
  return (
    <Page title="Budget et coûts" filters={filters} actions={actions || undefined}>
      <StatTiles key={pid} items={[
        { label: 'Budget', value: tnd(total), icon: 'budget', note: p.name },
        { label: 'Coût réel', value: tnd(actual), icon: 'chartBars', note: total ? `${Math.round((actual / total) * 100)} % consommé` : 'Aucun budget fixé' },
        { label: 'Projection', value: projection === null ? '—' : tnd(projection), icon: 'chartLine', note: projection === null ? 'Disponible dès que le chantier avance' : `À ${p.progress} % d’avancement` },
        gap === null ? { label: 'Écart', value: '—', icon: 'warning', note: total ? 'Pas encore de projection' : 'Aucun budget fixé' } : { label: 'Écart', value: `${gap > 0 ? '+' : ''}${tnd(gap)}`, icon: 'warning', tone: risky ? 'spark' : 'ok', note: risky ? 'Dépassement probable' : gap > 0 ? `Dans la marge de ${OVERRUN_MARGIN * 100} %` : 'Dans le budget' },
      ]} />
      {(actual > 0 || curve) && (
        <div className="grid-2 even">
          {actual > 0 && <Block title="Dépense par poste" info="Part de chaque poste dans le coût réel."><Data rows={5}><Donut key={pid} items={lines.map((b) => ({ label: categoryLabel[b.category], value: b.actual }))} format={mdt} total={mdt(actual)} /></Data></Block>}
          {curve && <Block title="Dépense cumulée" info="Projection = coût réel divisé par l’avancement."><Data rows={5}><CostLine key={pid} {...curve} format={mdt} /></Data></Block>}
        </div>
      )}
      <Block title="Postes" info="Une ligne ouvre ses factures." flush><DataTable label="Postes" cols={lCols} rows={lines} onRow={(b) => setInv(b.id)} empty={pm ? 'Aucun poste budgétaire : ajoutez le premier.' : 'Aucun poste budgétaire.'} /></Block>
      <Block title="Coûts" flush><DataTable label="Coûts" cols={cCols} rows={costs.filter((c) => c.projectId === pid)} empty="Aucun coût enregistré." /></Block>
      <p className="gap-note">Les coûts de main-d’œuvre (pointages) et de matériaux (livraisons) s’ajoutent seuls ; les autres se saisissent ici. Un pointage ou une livraison corrigé après coup ne retire pas son coût : supprimez-le dans la liste ci-dessus.</p>
      <EditDrawer open={form} title="Ajouter un poste" onClose={() => setForm(false)} submit="Ajouter le poste" done="Poste ajouté" fields={lineFields(pid)} onSubmit={(v) => save('budgetLine', v)} />
      <EditDrawer open={Boolean(editLine)} title={editLine ? `Poste : ${categoryLabel[editLine.category]}` : ''} onClose={() => setEditLine(null)} fields={editLine ? lineFields(pid, editLine) : []} onSubmit={(_, changed) => save('budgetLine', changed, editLine!.id)} />
      <EditDrawer open={costForm} title="Saisir un coût" onClose={() => setCostForm(false)} submit="Enregistrer le coût" done="Coût enregistré" fields={costFields(pid)} onSubmit={(v) => save('cost', v)} />
      <EditDrawer open={Boolean(editCost)} title="Modifier le coût" onClose={() => setEditCost(null)} fields={editCost ? costFields(pid, editCost) : []} onSubmit={(_, changed) => save('cost', changed, editCost!.id)} />
      <Drawer open={Boolean(inv)} title={inv ? `Factures : ${categoryLabel[inv.category]}` : ''} onClose={() => setInv('')}>
        {inv && <><FileList key={inv.id} files={inv.invoices.map((n) => ({ name: n }))} canAdd={Boolean(pm)} pdfOnly path={(name) => endpoints.invoices(inv.id, name)} /><p className="gap-note">Les factures se joignent en PDF.</p></>}
      </Drawer>
    </Page>
  )
}
