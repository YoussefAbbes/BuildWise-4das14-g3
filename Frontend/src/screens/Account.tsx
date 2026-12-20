// Mon profil (compte et préférences d'affichage), Utilisateurs, Entreprises (service identity).
import { useEffect, useState } from 'react'
import { onFill, systemMode, useMock, type Scheme } from '../mock/store'
import { palettes } from '../mock/palettes'
import { fontLoaders, themes } from '../mock/themes'
import { companies, companyName, roleLabel, users, type Company, type User } from '../mock/data'
import { Waffle } from '../ui/dither'
import { accounts, options } from './common'
import { Avatar, Block, Btn, Data, DataTable, EditDrawer, FormPanel, Page, RowActions, Select, type Col, type Field } from '../ui/kit'
import { Icon } from './Icons'

export function ProfilePage() {
  const { user, signOut, live } = useMock()
  if (!user) return null
  return (
    <Page title="Mon profil">
      <Block title="Mon compte">
        <div className="profile">
          <Avatar name={user.fullName} size={64} />
          <dl>
            <div><dt>Nom</dt><dd>{user.fullName}</dd></div>
            <div><dt>Rôle</dt><dd>{roleLabel[user.role]}</dd></div>
            <div><dt>Entreprise</dt><dd>{companyName(user.companyId)}</dd></div>
            <div><dt>E-mail</dt><dd>{user.email}</dd></div>
          </dl>
        </div>
        <div className="form-foot"><Btn icon="logout" onClick={signOut}>Se déconnecter</Btn></div>
      </Block>
      <Preferences />
      <p className="gap-note">{live ? 'La session reste ouverte tant que cet onglet l’est ; elle se ferme avec lui ou par « Se déconnecter ».' : 'Compte de démonstration : les données sont des exemples, rien n’est envoyé aux services.'}</p>
    </Page>
  )
}

// Préférences : tout ce qui change les couleurs de l'application, gardé sur cet appareil.
const schemes: [Scheme, string][] = [['system', 'Système'], ['light', 'Clair'], ['dark', 'Sombre']]
function Preferences() {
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

const companyChoice = (): [string, string][] => [...options.companies(), ['', 'Aucune (équipe BuildWise)']]
const userFields = (u?: User): Field[] => [
  { label: 'Nom complet', name: 'fullName', required: true, minLength: 2, value: u?.fullName, autoComplete: 'off' },
  ...(u ? [] : [
    { label: 'E-mail', name: 'email', type: 'email', required: true, autoComplete: 'off' } as Field,
    { label: 'Mot de passe provisoire (8 caractères au moins)', name: 'password', type: 'password', required: true, minLength: 8, autoComplete: 'new-password' } as Field,
  ]),
  // création : aucun rôle choisi d'avance (le premier de la liste est Administrateur)
  { label: 'Rôle', name: 'role', type: 'select', options: u ? options.roles : [['', 'Choisir un rôle'], ...options.roles], value: u?.role ?? '', required: true },
  { label: 'Entreprise', name: 'companyId', type: 'select', options: companyChoice(), value: u ? u.companyId ?? '' : undefined },
]

export function UsersPage() {
  const { save, remove, user: me, query } = useMock()
  const [company, setCompany] = useState(query.get('entreprise') ?? ''), [edit, setEdit] = useState<User | null>(null)
  const rows = users.filter((u) => !company || u.companyId === company)
  const cols: Col<User>[] = [
    { label: 'Nom', head: true, cell: (u) => <span className="who"><Avatar name={u.fullName} size={26} />{u.fullName}</span> },
    { label: 'E-mail', cell: (u) => u.email },
    { label: 'Rôle', cell: (u) => roleLabel[u.role] },
    { label: 'Entreprise', cell: (u) => companyName(u.companyId) },
    // on ne supprime pas son propre compte depuis sa propre session
    { label: 'Actions', cell: (u) => <RowActions name={u.fullName} onEdit={() => setEdit(u)} onDelete={u.id === me?.id ? undefined : () => remove('user', u.id, u.fullName)} /> },
  ]
  const filters = <Select label="Entreprise" icon="company" value={company} onChange={setCompany} options={[['', 'Toutes les entreprises'], ...options.companies()]} />
  return (
    <Page title="Utilisateurs" filters={filters}>
      <Block title="Créer un compte">
        <FormPanel cols={3} submit="Créer le compte" done="Compte créé : la personne peut se connecter" fields={userFields()} onSubmit={(v) => save('user', v)} />
        <p className="gap-note">La personne se connecte avec cette adresse et ce mot de passe provisoire. Une adresse e-mail déjà utilisée est refusée.</p>
      </Block>
      {rows.length > 0 && <Block title="Comptes par entreprise et par rôle" info="Un carré par compte."><Data rows={4}><Waffle key={company} {...accounts(company)} /></Data></Block>}
      <Block title="Utilisateurs" flush><DataTable label="Utilisateurs" cols={cols} rows={rows} empty="Aucun compte." /></Block>
      <EditDrawer open={Boolean(edit)} title={`Modifier ${edit?.fullName ?? ''}`} onClose={() => setEdit(null)} fields={edit ? userFields(edit) : []} onSubmit={(v) => save('user', v, edit!.id)} />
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
