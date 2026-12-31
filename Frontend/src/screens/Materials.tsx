// Matériaux : catalogue, stock par chantier, pénuries, commandes et bons de livraison (service materials).
import { useState } from 'react'
import { Icon } from './Icons'
import { useMock } from '../mock/store'
import { canEdit, canRead } from '../mock/flow'
import { frDate, LIVE, materialById, materials, orders, projectById, qty, shortages, stock, tnd, type Material, type Order, type Shortage, type Stock } from '../mock/data'
import { endpoints } from '../config'
import { Block, Btn, Data, DataTable, Drawer, EditDrawer, FileList, FormPanel, Page, RowActions, Select, type Col, type Field } from '../ui/kit'
import { fr, Funnel, Ring, Tanks, Treemap } from '../ui/dither'
import { options, OrderPill, ShortagesTable, StockTable, tankItems, TankKeys } from './common'

const projectFilter = (value: string, set: (v: string) => void) => (
  <Select label="Chantier" icon="sites" value={value} onChange={set} options={[['', 'Tous les chantiers'], ...options.projects()]} />
)
const units = ['sac 50 kg', 'sac', 'tonne', 'kg', 'm³', 'm²', 'm', 'palette', 'plaque', 'litre', 'unité']
const materialFields = (m?: Material): Field[] => [
  { label: 'Nom', name: 'name', required: true, minLength: 2, value: m?.name },
  { label: 'Unité', name: 'unit', type: 'select', options: m && !units.includes(m.unit) ? [m.unit, ...units] : units, value: m?.unit },
  { label: 'Prix unitaire (DT)', name: 'unitPrice', type: 'number', min: 0.001, max: 999999.999, step: 0.001, value: m ? String(m.price) : undefined, required: true },
]

export function CatalogPage() {
  const { user, go, save, remove } = useMock()
  const [form, setForm] = useState(false), [edit, setEdit] = useState<Material | null>(null)
  const buyer = user && canEdit(user.role, 'catalog')
  // valeur du stock par matériau = quantités de tous les chantiers × prix du catalogue
  const worth = materials.map((m) => {
    const lines = stock.filter((s) => s.materialId === m.id), low = lines.filter((s) => s.qty < s.threshold).length
    return { id: m.id, label: m.name, value: lines.reduce((a, s) => a + s.qty, 0) * m.price, hot: low > 0, note: low ? `sous le seuil sur ${low} chantier${low > 1 ? 's' : ''}` : `${lines.length} chantier${lines.length > 1 ? 's' : ''}` }
  }).filter((t) => t.value > 0)
  const cols: Col<Material>[] = [
    { label: 'Matériau', head: true, cell: (m) => m.name },
    { label: 'Unité', cell: (m) => m.unit },
    { label: 'Prix unitaire', num: true, cell: (m) => tnd(m.price) },
    ...(buyer ? [{ label: 'Actions', cell: (m: Material) => <RowActions name={m.name} onEdit={() => setEdit(m)} onDelete={() => remove('material', m.id, m.name)} /> }] : []),
  ]
  const actions = buyer && <Btn kind="primary" icon="plus" onClick={() => setForm(true)}>Nouveau matériau</Btn>
  return (
    <Page title="Catalogue" actions={actions || undefined}>
      {worth.length > 0 && (
        <Block title="Valeur du stock par matériau" info="La surface est la valeur en stock, tous chantiers confondus. Les plus petites valeurs gardent une case lisible." tools={<p className="keys"><span><i className="key-spark" />Sous le seuil quelque part</span></p>}>
          <Data rows={6}><Treemap items={worth} format={tnd} /></Data>
        </Block>
      )}
      <Block title="Catalogue des matériaux" flush><DataTable label="Catalogue des matériaux" cols={cols} rows={materials} rowTo={(m) => `/materiaux/stock?materiau=${m.id}`} empty="Le catalogue est vide." /></Block>
      <EditDrawer open={form} title="Nouveau matériau" onClose={() => setForm(false)} submit="Ajouter au catalogue" done="Matériau ajouté" fields={materialFields()} onSubmit={(v) => save('material', v)} />
      <EditDrawer open={Boolean(edit)} title={`Modifier ${edit?.name ?? ''}`} onClose={() => setEdit(null)} fields={edit ? materialFields(edit) : []} onSubmit={(_, changed) => save('material', changed, edit!.id)} />
    </Page>
  )
}

const stockFields = (s?: Stock, projectId?: string): Field[] => [
  ...(s ? [] : [
    { label: 'Chantier', name: 'projectId', type: 'select', options: options.projects(true), value: projectId || undefined } as Field,
    { label: 'Matériau', name: 'materialId', type: 'select', options: options.materials() } as Field,
  ]),
  { label: `Quantité en stock${s ? ` (${materialById(s.materialId).unit})` : ''}`, name: 'quantity', type: 'number', min: 0, max: 9999999.99, step: 0.01, value: String(s?.qty ?? 0), required: true },
  { label: 'Seuil d’alerte', name: 'threshold', type: 'number', min: 0, max: 9999999.99, step: 0.01, value: String(s?.threshold ?? 0), required: true },
]

export function StockPage() {
  const { user, save, remove, query, go } = useMock()
  const [project, setProject] = useState('')
  const [form, setForm] = useState(false), [edit, setEdit] = useState<Stock | null>(null)
  // venu du catalogue : le stock de ce matériau seulement (adresse ?materiau=…), avec de quoi revenir à tout le stock
  const only = materials.find((m) => m.id === query.get('materiau'))
  const rows = stock.filter((s) => (!project || s.projectId === project) && (!only || s.materialId === only.id))
  const buyer = user && canEdit(user.role, 'stock')
  const name = (s: Stock) => `${materialById(s.materialId).name} sur ${projectById(s.projectId).name}`
  const actions = (
    <>
      {user?.role === 'SITE_MANAGER' && <Btn kind="primary" icon="warning" to="/materiaux/penuries">Signaler un manque</Btn>}
      {buyer && <Btn icon="plus" onClick={() => setForm(true)}>Suivre un matériau</Btn>}
      {user && canEdit(user.role, 'orders') && <Btn kind="primary" icon="truck" to={`/materiaux/commandes${only || project ? `?${new URLSearchParams({ ...(only ? { materiau: only.id } : {}), ...(project || (only && rows.length === 1) ? { chantier: project || rows[0].projectId } : {}) })}` : ''}`}>Commander</Btn>}
    </>
  )
  return (
    <Page title="Stock" filters={projectFilter(project, setProject)} actions={actions} readOnly={user?.role === 'SITE_MANAGER' ? 'Lecture seule pour le stock. Un manque sur votre chantier se signale avec « Signaler un manque ».' : undefined}>
      {only && <p className="only-note"><Icon name="filter" size={15} />Stock de <strong>{only.name}</strong> seulement{rows.length === 0 && ' : aucune ligne suivie pour le moment'}.<Btn small onClick={() => go('/materiaux/stock')}>Voir tout le stock</Btn></p>}
      {rows.length > 0 && <Block title="Niveau par rapport au seuil" tools={<TankKeys />} flush><Data rows={6}><Tanks key={project} items={tankItems(rows)} /></Data></Block>}
      <Block title="Stock par chantier" info="Toute ligne sous son seuil est signalée." flush>
        <StockTable rows={rows} actions={buyer ? (s) => <RowActions name={name(s)} onEdit={() => setEdit(s)} onDelete={() => remove('stock', s.id, `Stock de ${name(s)}`)} /> : undefined} />
      </Block>
      <EditDrawer open={form} title="Suivre un matériau sur un chantier" onClose={() => setForm(false)} submit="Créer la ligne de stock" done="Ligne de stock créée" fields={stockFields(undefined, project)} onSubmit={(v) => save('stock', v)} />
      <EditDrawer open={Boolean(edit)} title={edit ? `Stock : ${name(edit)}` : ''} onClose={() => setEdit(null)} fields={edit ? stockFields(edit) : []} onSubmit={(_, changed) => save('stock', changed, edit!.id)} />
    </Page>
  )
}

export function ShortagesPage() {
  const { user, save, remove } = useMock()
  const [edit, setEdit] = useState<Shortage | null>(null)
  const site = user && canEdit(user.role, 'shortages')
  const name = (s: Shortage) => `le manque de ${materialById(s.materialId).name}`
  return (
    <Page title="Pénuries">
      {site ? (
        <Block title="Signaler un manque">
          <FormPanel cols={3} submit="Signaler" done="Manque signalé" onSubmit={(v) => save('shortage', v)} fields={[
            { label: 'Chantier', name: 'projectId', type: 'select', options: options.projects(true) },
            { label: 'Matériau', name: 'materialId', type: 'select', options: options.materials() },
            { label: 'Quantité manquante', name: 'missingQty', type: 'number', min: 0.01, max: 9999999.99, step: 0.01, value: '40', required: true },
          ]} />
          <p className="gap-note">Un manque se rattache au stock suivi du matériau sur le chantier. Les achats le voient dans cette liste.</p>
        </Block>
      ) : null}
      {shortages.length > 0 && user && canRead(user.role, 'orders') && (
        <Block title="Déjà commandé ?" info="Part du manque couverte par une commande en attente, même matériau et même chantier.">
          <Data rows={4}>
            <ul className="cover">
              {shortages.map((s) => {
                const coming = orders.filter((o) => o.status === 'ORDERED' && o.materialId === s.materialId && o.projectId === s.projectId).reduce((a, o) => a + o.qty, 0), m = materialById(s.materialId), part = Math.min(1, coming / (s.missing || 1))
                return (
                  <li key={s.id}>
                    <Ring value={part} size={84} thick={11}><strong>{Math.round(part * 100)} %</strong></Ring>
                    <p><strong>{m.name}</strong><span>{projectById(s.projectId).name}</span><span>Manque {qty(s.missing, m.unit)}</span>{coming ? <em>{fr(coming)} en commande</em> : <em className="hot">Aucune commande en attente</em>}</p>
                  </li>
                )
              })}
            </ul>
          </Data>
        </Block>
      )}
      <Block title="Pénuries signalées" flush>
        <ShortagesTable actions={site ? (s) => <RowActions name={name(s)} onEdit={() => setEdit(s)} onDelete={() => remove('shortage', s.id, `le manque de ${qty(s.missing, materialById(s.materialId).unit)} de ${materialById(s.materialId).name} sur ${projectById(s.projectId).name}`)} /> : undefined} />
      </Block>
      <EditDrawer open={Boolean(edit)} title={edit ? `Manque : ${materialById(edit.materialId).name}` : ''} onClose={() => setEdit(null)} onSubmit={(_, changed) => save('shortage', changed, edit!.id)}
        fields={edit ? [{ label: `Quantité manquante (${materialById(edit.materialId).unit})`, name: 'missingQty', type: 'number', min: 0.01, max: 9999999.99, step: 0.01, value: String(edit.missing), required: true }] : []} />
    </Page>
  )
}

export function OrdersPage() {
  const { user, save, remove, query } = useMock()
  const [project, setProject] = useState(query.get('chantier') ?? '') // venu du stock : le chantier et le matériau regardés sont repris
  const [openId, setOpen] = useState('')
  const open = orders.find((o) => o.id === openId) // relu à chaque affichage : le panneau suit la commande après un changement
  const buyer = user && canEdit(user.role, 'orders')
  const rows = orders.filter((o) => !project || o.projectId === project)
  const cancelled = rows.filter((o) => o.status === 'CANCELLED').length
  const cols: Col<Order>[] = [
    { label: 'Matériau', head: true, cell: (o) => materialById(o.materialId).name },
    { label: 'Chantier', cell: (o) => projectById(o.projectId).name },
    { label: 'Quantité', num: true, cell: (o) => qty(o.qty, materialById(o.materialId).unit) },
    ...(LIVE ? [] : [{ label: 'Commandée le', cell: (o: Order) => frDate(o.date) }]), // le service ne garde pas la date de commande
    { label: 'Statut', cell: (o) => <OrderPill o={o} /> },
    ...(buyer ? [{ label: 'Actions', cell: (o: Order) => <RowActions name={`la commande de ${materialById(o.materialId).name}`} onEdit={() => setOpen(o.id)} onDelete={() => remove('order', o.id, `la commande de ${qty(o.qty, materialById(o.materialId).unit)} de ${materialById(o.materialId).name} pour ${projectById(o.projectId).name}`)} /> }] : []),
  ]
  return (
    <Page title="Commandes" filters={projectFilter(project, setProject)}>
      {buyer ? (
        <Block title="Commander">
          <FormPanel cols={3} submit="Commander" done="Commande passée" onSubmit={(v) => save('order', v)} fields={[
            { label: 'Matériau', name: 'materialId', type: 'select', options: options.materials(), value: materials.some((m) => m.id === query.get('materiau')) ? query.get('materiau')! : undefined },
            { label: 'Chantier', name: 'projectId', type: 'select', options: options.projects(true), value: project || undefined },
            { label: 'Quantité', name: 'quantity', type: 'number', min: 0.01, max: 9999999.99, step: 0.01, value: '10', required: true },
          ]} />
        </Block>
      ) : null}
      {rows.length > 0 && <Block title="De la commande au bon de livraison">
        <Data rows={4}>
          <Funnel key={project} stages={[
            { label: 'Passées', value: rows.length, note: 'toutes les commandes' },
            { label: 'Non annulées', value: rows.length - cancelled, note: `${cancelled} annulée${cancelled > 1 ? 's' : ''}` },
            { label: 'Livrées', value: rows.filter((o) => o.status === 'DELIVERED').length, note: `${rows.filter((o) => o.status === 'ORDERED').length} en attente` },
            // le nombre de bons joints demande un appel par commande : gardé pour l'exemple seulement
            ...(LIVE ? [] : [{ label: 'Bon joint', value: rows.filter((o) => o.notes.length).length, note: 'livraison justifiée' }]),
          ]} />
        </Data>
      </Block>}
      <Block title="Commandes" info="Une ligne ouvre la commande : statut et bon de livraison dans le même panneau." flush>
        <DataTable label="Commandes" cols={cols} rows={rows} onRow={(o) => setOpen(o.id)} empty="Aucune commande pour le moment." />
      </Block>
      <Drawer open={Boolean(open)} title={open ? `Commande : ${materialById(open.materialId).name}` : ''} onClose={() => setOpen('')}>
        {open && (
          <div className="detail">
            <p className="detail-meta"><OrderPill o={open} /><span className="muted">{projectById(open.projectId).name} · {qty(open.qty, materialById(open.materialId).unit)}</span></p>
            {buyer && open.status !== 'DELIVERED' && (
              <FormPanel key={open.status + open.qty} cols={1} keep submit="Enregistrer" done="Commande mise à jour" onSubmit={(_, changed) => save('order', changed, open.id)} fields={[
                { label: `Quantité (${materialById(open.materialId).unit})`, name: 'quantity', type: 'number', min: 0.01, max: 9999999.99, step: 0.01, value: String(open.qty), required: true },
                { label: 'Statut', name: 'status', type: 'select', value: open.status, options: options.orderStatus },
              ]} />
            )}
            <h3 className="detail-h">Bon de livraison</h3>
            <FileList key={open.id} files={open.notes.map((n) => ({ name: n }))} canAdd={Boolean(buyer)} path={(name) => endpoints.deliveryNotes(open.id, name)} />
            <p className="gap-note">Passer la commande à « Livrée » ajoute la quantité au stock du chantier et son coût au budget. Le bon de livraison se joint ci-dessus.</p>
          </div>
        )}
      </Drawer>
    </Page>
  )
}
