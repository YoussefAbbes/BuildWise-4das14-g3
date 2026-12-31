// Demandes d'accès reçues par l'administrateur, et le lien à usage unique où la personne choisit son mot de passe.
import { useCallback, useEffect, useRef, useState } from 'react'
import { endpoints } from '../config'
import { api } from '../api/http'
import { useMock } from '../mock/store'
import { roleLabel, type Role } from '../mock/data'
import { Avatar, Block, Btn, DataTable, Drawer, FormPanel, Pill, type Col } from '../ui/kit'
import { options } from './common'

interface AccessLink { token: string; expiresAt: string; sent: boolean; sentTo: string | null }
export type ShownLink = AccessLink & { name: string }

interface AccessRequest {
  id: string; companyName: string; city: string; companyId: string | null
  fullName: string; email: string; role: Role; message: string | null; createdAt: string
}

/** Une personne et ses adresses dans une seule colonne : les boutons de la ligne restent à l'écran sur un portable. */
export const Person = ({ name, mails }: { name: string; mails: (string | null | undefined)[] }) => (
  <span className="who">
    <Avatar name={name} size={26} />
    <span>{name}{mails.map((m) => m && <small key={m} className="contact-mail">{m}</small>)}</span>
  </span>
)

export const newAccessLink = async (userId: string, name: string): Promise<ShownLink> =>
  ({ ...await api<AccessLink>('POST', endpoints.accessLink(userId)), name })

const until = (iso: string) => new Date(iso).toLocaleString('fr-FR', { day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' })

export function LinkDrawer({ link, onClose }: { link: ShownLink | null; onClose: () => void }) {
  return (
    <Drawer open={Boolean(link)} title={`Lien d’accès de ${link?.name ?? ''}`} onClose={onClose}>
      {link && <LinkCard link={link} />}
    </Drawer>
  )
}
function LinkCard({ link }: { link: ShownLink }) {
  const { toast } = useMock()
  const field = useRef<HTMLInputElement>(null)
  const url = `${location.origin}${location.pathname}#/acces/${link.token}`
  // le presse-papiers n'existe que sur https et localhost : ailleurs, le texte est sélectionné
  const copy = async () => {
    try { await navigator.clipboard.writeText(url); toast('Lien copié') } catch { field.current?.select() }
  }
  return (
    <div className="form" style={{ ['--cols' as string]: 1 }}>
      <Pill tone={link.sent ? 'ok' : 'warn'}>{link.sent ? `Envoyé à ${link.sentTo}` : 'E-mail non envoyé'}</Pill>
      <label><span>Lien</span><input ref={field} readOnly value={url} onFocus={(e) => e.currentTarget.select()} /></label>
      <div className="form-foot"><Btn kind="primary" icon="check" onClick={copy}>Copier le lien</Btn></div>
      <p className="muted">Valable jusqu’au {until(link.expiresAt)}</p>
    </div>
  )
}

interface AcceptProps { request: AccessRequest | null; onClose: () => void; onAccepted: (link: ShownLink) => void }
function AcceptDrawer({ request, onClose, onAccepted }: AcceptProps) {
  return (
    <Drawer open={Boolean(request)} title={`Accepter ${request?.fullName ?? ''}`} onClose={onClose}>
      {request && <AcceptForm request={request} onAccepted={onAccepted} />}
    </Drawer>
  )
}
function AcceptForm({ request, onAccepted }: { request: AccessRequest; onAccepted: (link: ShownLink) => void }) {
  const { user } = useMock()
  const create: [string, string][] = request.companyId ? [] : [['', `Créer « ${request.companyName} », ${request.city}`]]
  const accept = async (v: Record<string, string>) => {
    const body = { role: v.role, companyId: v.companyId || null }
    const { link } = await api<{ link: AccessLink }>('POST', endpoints.requestAccept(request.id), body)
    onAccepted({ ...link, name: request.fullName })
  }
  return (
    <>
      {request.message && <blockquote className="req-message">{request.message}</blockquote>}
      <FormPanel cols={1} keep submit="Créer le compte" done="Compte créé" onSubmit={accept} fields={[
        { label: 'Rôle', name: 'role', type: 'select', required: true, options: options.roles(user?.role), value: request.role },
        { label: 'Entreprise', name: 'companyId', type: 'select', options: [...create, ...options.companies()], value: request.companyId ?? '' },
      ]} />
    </>
  )
}

/** Liste des demandes en attente, relue à l'ouverture et après chaque décision. */
function usePending(live: boolean) {
  const [rows, setRows] = useState<AccessRequest[]>([]), [error, setError] = useState('')
  const load = useCallback(() => {
    if (!live) return
    api<AccessRequest[]>('GET', `${endpoints.requests}?status=PENDING`).then((r) => { setRows(r); setError('') }, (e: Error) => setError(e.message))
  }, [live])
  useEffect(load, [load])
  return { rows, error, load }
}

export function AccessRequests({ onLink }: { onLink: (link: ShownLink) => void }) {
  const { live, ask, act, reload } = useMock()
  const { rows, error, load } = usePending(live)
  const [open, setOpen] = useState<AccessRequest | null>(null)
  const refuse = async (r: AccessRequest) => {
    if (!await ask(`Refuser la demande de ${r.fullName} ?`, 'Refuser')) return
    if (await act(() => api('POST', endpoints.requestRefuse(r.id)), 'Demande refusée')) load()
  }
  const accepted = (link: ShownLink) => { setOpen(null); load(); void reload(); onLink(link) }
  const cols: Col<AccessRequest>[] = [
    { label: 'Nom', head: true, cell: (r) => <Person name={r.fullName} mails={[r.email]} /> },
    { label: 'Entreprise', cell: (r) => `${r.companyName}, ${r.city}${r.companyId ? '' : ' (nouvelle)'}` },
    { label: 'Rôle demandé', cell: (r) => roleLabel[r.role] },
    { label: 'Reçue le', cell: (r) => new Date(r.createdAt).toLocaleDateString('fr-FR') },
    { label: 'Actions', cell: (r) => (
      <span className="req-actions">
        <Btn small kind="primary" onClick={() => setOpen(r)}>Accepter</Btn>
        <Btn small onClick={() => refuse(r)}>Refuser</Btn>
      </span>
    ) },
  ]
  return (
    <Block title={rows.length ? `Demandes en attente (${rows.length})` : 'Demandes en attente'} flush={rows.length > 0}>
      {error
        ? <div className="state state-error" role="alert"><p>{error}</p><Btn small onClick={load}>Réessayer</Btn></div>
        : <DataTable label="Demandes en attente" cols={cols} rows={rows} empty="Aucune demande en attente." />}
      <AcceptDrawer request={open} onClose={() => setOpen(null)} onAccepted={accepted} />
    </Block>
  )
}
