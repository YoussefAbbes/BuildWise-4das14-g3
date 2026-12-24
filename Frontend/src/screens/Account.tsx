// Mon profil, préférences d'affichage (montrées dans Paramètres), Utilisateurs et demandes d'accès, Entreprises (service identity).
import { useCallback, useEffect, useRef, useState } from 'react'
import { endpoints } from '../config'
import { api, ApiError } from '../api/http'
import { onFill, systemMode, useMock, type Scheme } from '../mock/store'
import { palettes } from '../mock/palettes'
import { fontLoaders, themes } from '../mock/themes'
import { companies, companyName, roleLabel, users, type Company, type Role, type User } from '../mock/data'
import { Waffle } from '../ui/dither'
import { accounts, options } from './common'
import { Avatar, Block, Btn, Data, DataTable, Drawer, EditDrawer, FormPanel, Page, RowActions, Select, type Col, type Field } from '../ui/kit'
import { Icon } from './Icons'

export function ProfilePage() {
  const { user, signOut, live, updateMe } = useMock()
  if (!user) return null
  const saveMe = async (v: Record<string, string>) => {
    const me = { fullName: v.fullName, contactEmail: v.contactEmail || null }
    if (live) await api('PUT', endpoints.me, me)
    updateMe({ ...user, ...me })
  }
  return (
    <Page title="Mon profil">
      <Block title="Mon compte">
        <div className="profile">
          <Avatar name={user.fullName} size={64} />
          <dl>
            <div><dt>Nom</dt><dd>{user.fullName}</dd></div>
            <div><dt>Rôle</dt><dd>{roleLabel[user.role]}</dd></div>
            <div><dt>Entreprise</dt><dd>{companyName(user.companyId)}</dd></div>
            <div><dt>Identifiant</dt><dd>{user.email}</dd></div>
          </dl>
        </div>
        <div className="form-foot"><Btn to="/parametres" icon="settings">Paramètres</Btn><Btn icon="logout" onClick={signOut}>Se déconnecter</Btn></div>
      </Block>
      {live ? <>
        <Block title="Mes informations">
          <FormPanel key={`${user.fullName}${user.contactEmail}`} keep submit="Enregistrer" done="Profil enregistré" onSubmit={saveMe} fields={[
            { label: 'Nom complet', name: 'fullName', required: true, minLength: 2, value: user.fullName, autoComplete: 'name' },
            { label: 'E-mail personnel', name: 'contactEmail', type: 'email', value: user.contactEmail ?? '', autoComplete: 'email' },
          ]} />
          <p className="notice">Les liens de connexion partent à votre e-mail personnel. Sans lui, ils partent à votre identifiant, s’il a une vraie boîte. Le rôle et l’entreprise se changent par l’administrateur.</p>
        </Block>
        <Block title="Changer mon mot de passe">
          <FormPanel cols={3} submit="Changer le mot de passe" done="Mot de passe changé" fields={[
            { label: 'Mot de passe actuel', name: 'currentPassword', type: 'password', required: true, autoComplete: 'current-password' },
            { label: 'Nouveau (8 caractères au moins)', name: 'newPassword', type: 'password', required: true, minLength: 8, autoComplete: 'new-password' },
            { label: 'Confirmer le nouveau', name: 'again', type: 'password', required: true, autoComplete: 'new-password' },
          ]} onSubmit={async (v) => {
            if (v.newPassword !== v.again) throw new ApiError(400, 'Les deux mots de passe sont différents.', { again: 'Différent du nouveau mot de passe.' })
            await api('POST', endpoints.myPassword, { currentPassword: v.currentPassword, newPassword: v.newPassword })
          }} />
        </Block>
      </> : <p className="gap-note">Compte de démonstration : les données sont des exemples, rien n’est envoyé aux services.</p>}
    </Page>
  )
}

// Préférences : tout ce qui change les couleurs de l'application, gardé sur cet appareil.
const schemes: [Scheme, string][] = [['system', 'Système'], ['light', 'Clair'], ['dark', 'Sombre']]
export function Preferences() {
  const { settings, set, setPalette, setTheme } = useMock()
  const current = settings.palette[settings.version], theme = settings.theme[settings.version]
  const fromTheme = themes.some((t) => t.id === current)
  // chaque aperçu « Aa » dans sa propre police
  useEffect(() => { Object.values(fontLoaders).forEach((load) => load().catch(() => {})) }, [])
  return (
    <Block title="Préférences" info="Gardées sur cet appareil, pour ce navigateur.">
      <div className="prefs" id="preferences">
        <fieldset>
          <legend>Apparence</legend>
          <div className="seg">
            {schemes.map(([s, l]) => (
              <label key={s}><input type="radio" name="pref-scheme" checked={settings.scheme === s} onChange={() => set({ scheme: s })} /><span>{s !== 'system' && <Icon name={s === 'light' ? 'sun' : 'moon'} size={15} />}{s === 'system' ? `Système (${systemMode() === 'dark' ? 'sombre' : 'clair'})` : l}</span></label>
            ))}
          </div>
          <p className="pref-hint">{settings.scheme === 'system' ? 'Suit le réglage de l’appareil, y compris quand il change.' : 'Reste ainsi, quel que soit le réglage de l’appareil.'}</p>
        </fieldset>
        <fieldset>
          <legend>Couleurs <small>{fromTheme ? '(en ce moment celles du style choisi plus bas)' : ''}</small></legend>
          <div className="swatches">
            {palettes.map((p) => (
              <label key={p.id}>
                <input type="radio" name="pref-palette" className="sr-only" checked={current === p.id} onChange={() => setPalette(p.id)} />
                <span className="swatch" aria-hidden="true"><i style={{ background: p.light.primary }} /><i style={{ background: p.light['chart-2'] }} /><i style={{ background: p.dark.sidebar }} /></span>
                <span className="swatch-name">{p.name}</span>
              </label>
            ))}
          </div>
        </fieldset>
        <fieldset>
          <legend>Style <small>(couleurs, arrondis et ombres ensemble)</small></legend>
          <div className="themes">
            <label>
              <input type="radio" name="pref-theme" className="sr-only" checked={!theme} onChange={() => setTheme(null)} />
              <span className="theme-aa" style={{ fontFamily: "'Figtree Variable'" }}>Aa</span>
              <span className="theme-text"><strong>BuildWise</strong><small>Style d’origine</small></span>
            </label>
            {themes.map((t) => (
              <label key={t.id}>
                <input type="radio" name="pref-theme" className="sr-only" checked={theme === t.id} onChange={() => setTheme(t.id)} />
                <span className="theme-aa" style={{ fontFamily: t.font, borderRadius: `min(${t.radius}, 12px)`, background: t.light.primary, color: onFill(t.light.primary, t.light['primary-foreground']) }}>Aa</span>
                <span className="theme-text"><strong>{t.name}</strong><small>{t.font.split(',')[0].replace(/'| Variable/g, '')}</small></span>
              </label>
            ))}
          </div>
        </fieldset>
      </div>
    </Block>
  )
}

const userFields = (u?: User): Field[] => [
  { label: 'Nom complet', name: 'fullName', required: true, minLength: 2, value: u?.fullName, autoComplete: 'off' },
  ...(u ? [] : [{ label: 'E-mail (identifiant de connexion)', name: 'email', type: 'email', required: true, autoComplete: 'off' } as Field]),
  { label: 'E-mail personnel (facultatif)', name: 'contactEmail', type: 'email', value: u?.contactEmail ?? '', autoComplete: 'off' },
  // création : aucun rôle choisi d'avance (le premier de la liste est Administrateur)
  { label: 'Rôle', name: 'role', type: 'select', options: u ? options.roles : [['', 'Choisir un rôle'], ...options.roles], value: u?.role ?? '', required: true },
  { label: 'Entreprise', name: 'companyId', type: 'select', required: true, options: u ? options.companies() : [['', 'Choisir une entreprise'], ...options.companies()], value: u?.companyId ?? '' },
]

// ---------- Lien d'accès : à usage unique, la personne y choisit son mot de passe ; personne d'autre ne le connaît ----------
interface AccessLink { token: string; expiresAt: string; sent: boolean; sentTo: string | null }
type Shown = AccessLink & { name: string }
function LinkDrawer({ link, onClose }: { link: Shown | null; onClose: () => void }) {
  const { toast } = useMock()
  const field = useRef<HTMLInputElement>(null)
  if (!link) return <Drawer open={false} title="" onClose={onClose}>{null}</Drawer>
  const url = `${location.origin}${location.pathname}#/acces/${link.token}`
  async function copy() {
    // le presse-papiers n'existe que sur https et localhost : ailleurs, le texte est sélectionné pour Ctrl+C
    try { await navigator.clipboard.writeText(url); toast('Lien copié') } catch { field.current?.select() }
  }
  return (
    <Drawer open title={`Lien d’accès de ${link.name}`} onClose={onClose}>
      <div className="form" style={{ ['--cols' as string]: 1 }}>
        <p>{link.sent ? <>Un e-mail vient de partir à <strong>{link.sentTo}</strong>. Vous pouvez aussi donner ce lien vous-même.</> : 'Aucun e-mail n’est parti : copiez ce lien et envoyez-le à la personne, par message par exemple.'}</p>
        <label><span>Lien</span><input ref={field} readOnly value={url} onFocus={(e) => e.currentTarget.select()} /></label>
        <div className="form-foot"><Btn kind="primary" icon="check" onClick={copy}>Copier le lien</Btn></div>
        <p className="muted">Il sert une seule fois, jusqu’au {new Date(link.expiresAt).toLocaleString('fr-FR', { day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' })}. La personne y choisit son mot de passe. Un nouveau lien annule celui-ci.</p>
      </div>
    </Drawer>
  )
}

// ---------- Demandes d'accès envoyées depuis l'écran de connexion ----------
interface AccessRequest { id: string; companyName: string; city: string; companyId: string | null; fullName: string; email: string; role: Role; message: string | null; status: 'PENDING' | 'ACCEPTED' | 'REFUSED'; createdAt: string }
function Requests({ onLink }: { onLink: (l: Shown) => void }) {
  const { live, ask, act, reload } = useMock()
  const [rows, setRows] = useState<AccessRequest[]>([]), [error, setError] = useState(''), [open, setOpen] = useState<AccessRequest | null>(null)
  const load = useCallback(() => { if (live) api<AccessRequest[]>('GET', `${endpoints.requests}?status=PENDING`).then((r) => { setRows(r); setError('') }, (e: Error) => setError(e.message)) }, [live])
  useEffect(load, [load])
  const cols: Col<AccessRequest>[] = [
    { label: 'Nom', head: true, cell: (r) => <span className="who"><Avatar name={r.fullName} size={26} />{r.fullName}</span> },
    { label: 'E-mail', cell: (r) => r.email },
    { label: 'Entreprise', cell: (r) => `${r.companyName}, ${r.city}${r.companyId ? '' : ' (nouvelle)'}` },
    { label: 'Rôle demandé', cell: (r) => roleLabel[r.role] },
    { label: 'Reçue le', cell: (r) => new Date(r.createdAt).toLocaleDateString('fr-FR') },
    { label: 'Actions', cell: (r) => (
      <span className="req-actions">
        <Btn small kind="primary" onClick={() => setOpen(r)}>Accepter</Btn>
        <Btn small onClick={async () => { if (await ask(`Refuser la demande de ${r.fullName} ?`, 'Refuser') && await act(() => api('POST', endpoints.requestRefuse(r.id)), 'Demande refusée')) load() }}>Refuser</Btn>
      </span>
    ) },
  ]
  return (
    <Block title={rows.length ? `Demandes en attente (${rows.length})` : 'Demandes en attente'} info="Envoyées par « Demander un accès », sur l’écran de connexion." flush={rows.length > 0}>
      {error ? <p className="notice" role="alert">{error}</p> : <DataTable label="Demandes en attente" cols={cols} rows={rows} empty="Aucune demande en attente." />}
      <Drawer open={Boolean(open)} title={`Accepter ${open?.fullName ?? ''}`} onClose={() => setOpen(null)}>
        {open && <>
          {open.message && <blockquote className="req-message">{open.message}</blockquote>}
          <FormPanel cols={1} keep submit="Créer le compte" done="Compte créé"
            fields={[
              { label: 'Rôle', name: 'role', type: 'select', required: true, options: options.roles, value: open.role },
              { label: 'Entreprise', name: 'companyId', type: 'select', options: [...(open.companyId ? [] : [['', `Créer « ${open.companyName} », ${open.city}`] as [string, string]]), ...options.companies()], value: open.companyId ?? '' },
            ]}
            onSubmit={async (v) => {
              const { link } = await api<{ link: AccessLink }>('POST', endpoints.requestAccept(open.id), { role: v.role, companyId: v.companyId || null })
              const name = open.fullName
              setOpen(null); load(); void reload(); onLink({ ...link, name })
            }} />
        </>}
      </Drawer>
    </Block>
  )
}

export function UsersPage() {
  const { save, remove, user: me, query, live, act } = useMock()
  const [company, setCompany] = useState(query.get('entreprise') ?? ''), [edit, setEdit] = useState<User | null>(null), [link, setLink] = useState<Shown | null>(null)
  const rows = users.filter((u) => !company || u.companyId === company)
  const newLink = async (id: string, name: string) => setLink({ ...await api<AccessLink>('POST', endpoints.accessLink(id)), name })
  const cols: Col<User>[] = [
    { label: 'Nom', head: true, cell: (u) => <span className="who"><Avatar name={u.fullName} size={26} />{u.fullName}</span> },
    { label: 'E-mail', cell: (u) => <>{u.email}{u.contactEmail && <small className="contact-mail">{u.contactEmail}</small>}</> },
    { label: 'Rôle', cell: (u) => roleLabel[u.role] },
    { label: 'Entreprise', cell: (u) => companyName(u.companyId) },
    // on ne supprime pas son propre compte depuis sa propre session
    { label: 'Actions', cell: (u) => (
      <span className="req-actions">
        {live && u.id !== me?.id && <Btn small icon="mail" onClick={() => act(() => newLink(u.id, u.fullName), 'Nouveau lien prêt')}>Lien d’accès</Btn>}
        <RowActions name={u.fullName} onEdit={() => setEdit(u)} onDelete={u.id === me?.id ? undefined : () => remove('user', u.id, u.fullName)} />
      </span>
    ) },
  ]
  const filters = <Select label="Entreprise" icon="company" value={company} onChange={setCompany} options={[['', 'Toutes les entreprises'], ...options.companies()]} />
  return (
    <Page title="Utilisateurs" filters={filters}>
      <Requests onLink={setLink} />
      <Block title="Créer un compte">
        <FormPanel cols={3} submit="Créer le compte" done="Compte créé" fields={userFields()} onSubmit={async (v) => { const id = await save('user', v); if (live) await newLink(id, v.fullName) }} />
        <p className="notice">Aucun mot de passe à inventer : la personne reçoit un lien à usage unique et choisit le sien. L’e-mail personnel sert quand l’identifiant n’a pas de vraie boîte.</p>
      </Block>
      {rows.length > 0 && <Block title="Comptes par entreprise et par rôle" info="Un carré par compte."><Data rows={4}><Waffle key={company} {...accounts(company)} /></Data></Block>}
      <Block title="Utilisateurs" flush><DataTable label="Utilisateurs" cols={cols} rows={rows} empty="Aucun compte." /></Block>
      <EditDrawer open={Boolean(edit)} title={`Modifier ${edit?.fullName ?? ''}`} onClose={() => setEdit(null)} fields={edit ? userFields(edit) : []} onSubmit={(v) => save('user', v, edit!.id)} />
      <LinkDrawer link={link} onClose={() => setLink(null)} />
    </Page>
  )
}

const companyFields = (c?: Company): Field[] => [
  { label: 'Nom', name: 'name', required: true, minLength: 2, value: c?.name },
  { label: 'Ville', name: 'city', required: true, minLength: 2, value: c?.city },
]
export function CompaniesPage() {
  const { go, save, remove } = useMock()
  const [edit, setEdit] = useState<Company | null>(null)
  const cols: Col<Company>[] = [
    { label: 'Nom', head: true, cell: (c) => c.name },
    { label: 'Ville', cell: (c) => c.city },
    { label: 'Utilisateurs', num: true, cell: (c) => users.filter((u) => u.companyId === c.id).length },
    { label: 'Actions', cell: (c) => <RowActions name={c.name} onEdit={() => setEdit(c)} onDelete={() => remove('company', c.id, c.name)} /> },
  ]
  return (
    <Page title="Entreprises">
      <Block title="Nouvelle entreprise">
        <FormPanel cols={2} submit="Créer l’entreprise" done="Entreprise créée" fields={companyFields()} onSubmit={(v) => save('company', v)} />
        <p className="gap-note">Une entreprise qui a encore des utilisateurs ne peut pas être supprimée.</p>
      </Block>
      <Block title="Entreprises" info="Une ligne ouvre ses utilisateurs." flush><DataTable label="Entreprises" cols={cols} rows={companies} rowTo={(c) => `/admin/utilisateurs?entreprise=${c.id}`} empty="Aucune entreprise." /></Block>
      <EditDrawer open={Boolean(edit)} title={`Modifier ${edit?.name ?? ''}`} onClose={() => setEdit(null)} fields={edit ? companyFields(edit) : []} onSubmit={(v) => save('company', v, edit!.id)} />
    </Page>
  )
}
