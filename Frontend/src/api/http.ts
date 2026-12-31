// Toutes les requêtes passent ici : préfixe de l'API, jeton de la session, un renouvellement du jeton sur 401,
// et les refus des services (ProblemDetail) traduits en ApiError lisible par un formulaire.
import { API_BASE, endpoints } from '../config.ts'
import type { User } from '../mock/data.ts'

export interface Session { accessToken: string; refreshToken?: string; expiresAt: number /* ms depuis epoch */; user: User }

export class ApiError extends Error {
  status: number
  /** Erreurs par champ (400 de validation : `errors` du ProblemDetail). */
  fields: Record<string, string>
  /** Refus de l'assistant : son code (`{ error: 'spend_limit' }`), là où les services Spring envoient un ProblemDetail. */
  code?: string
  constructor(status: number, message: string, fields: Record<string, string> = {}, code?: string) { super(message); this.status = status; this.fields = fields; this.code = code }
}

// ---- Session : dans sessionStorage, pour qu'un rechargement de la page ne déconnecte pas (fermée avec l'onglet).
const KEY = 'bw-session'
let session: Session | null = (() => { try { return JSON.parse(sessionStorage.getItem(KEY) ?? 'null') } catch { return null } })()
let onExpired = () => {}
export const getSession = () => session
export function setSession(s: Session | null) {
  session = s
  try { if (s) sessionStorage.setItem(KEY, JSON.stringify(s)); else sessionStorage.removeItem(KEY) } catch { /* stockage bloqué */ }
}
/** Appelé quand le jeton ne peut plus être renouvelé : l'application revient à l'écran de connexion. */
export const onSessionExpired = (f: () => void) => { onExpired = f }

const DOWN = 'Le serveur ne répond pas. Vérifiez la connexion, puis réessayez.'
const byStatus: Record<number, string> = {
  400: 'La demande est incomplète ou incohérente : vérifiez les champs.', 415: 'Ce type de fichier n’est pas accepté.',
  401: 'Session expirée : reconnectez-vous.', 403: 'Votre rôle ne permet pas cette action.', 404: 'Élément introuvable : il a peut-être été supprimé.',
  409: 'Action refusée : cet élément est encore utilisé ailleurs, ou existe déjà.', 502: DOWN, 503: 'Ce service ne répond pas pour le moment.', 504: DOWN,
}

// Connexion et renouvellement partent sans jeton : la Gateway refuserait la demande à cause d'un jeton expiré avant qu'identity la voie.
async function raw(method: string, path: string, body?: unknown, anonymous = false, signal?: AbortSignal): Promise<Response> {
  const form = body instanceof FormData
  const headers: Record<string, string> = {}
  if (session && !anonymous) headers.Authorization = `Bearer ${session.accessToken}`
  if (body !== undefined && !form) headers['Content-Type'] = 'application/json'
  try {
    return await fetch(API_BASE + path, { method, headers, body: body === undefined ? undefined : form ? body : JSON.stringify(body), signal })
  } catch {
    throw new ApiError(0, DOWN)
  }
}

/** Message d'un service, rendu lisible : sans l'identifiant technique en fin de phrase, avec une majuscule et un point. */
export function tidy(detail: string) {
  const s = detail.replace(/\s*:\s*[0-9a-f]{8}-[0-9a-f-]{27}\s*$/i, '').trim()
  return s ? s[0].toUpperCase() + s.slice(1) + (/[.!?]$/.test(s) ? '' : '.') : s
}
async function fail(res: Response): Promise<never> {
  const p = await res.json().catch(() => ({}))
  throw new ApiError(res.status, (typeof p.detail === 'string' && tidy(p.detail)) || byStatus[res.status] || `Le service a refusé la demande (${res.status}).`, p.errors ?? {}, typeof p.error === 'string' ? p.error : undefined)
}

// Un seul renouvellement à la fois, partagé par les requêtes parties en même temps.
let refreshing: Promise<boolean> | null = null, refused = false
function refresh(): Promise<boolean> {
  refreshing ??= (async () => {
    const s = session
    if (!s?.refreshToken) return false
    const res = await raw('POST', endpoints.refresh, { refreshToken: s.refreshToken }, true).catch(() => null)
    refused = res?.status === 401
    if (session?.refreshToken !== s.refreshToken) return Boolean(session) // déconnecté ou reconnecté entre-temps
    if (!res?.ok) return false
    const t = await res.json()
    setSession({ ...session!, accessToken: t.accessToken, refreshToken: t.refreshToken ?? s.refreshToken, expiresAt: Date.now() + t.expiresIn * 1000 })
    return true
  })().finally(() => { refreshing = null })
  return refreshing
}

// Toutes les 30 s : session fermée ou mot de passe changé, retour à la connexion sans attendre la fin du jeton (15 min).
setInterval(async () => { if (session && !(await refresh()) && refused && session) { setSession(null); onExpired() } }, 30_000)

async function send(method: string, path: string, body?: unknown, signal?: AbortSignal): Promise<Response> {
  let res = await raw(method, path, body, false, signal)
  if (res.status === 401 && session) {
    if (await refresh()) res = await raw(method, path, body, false, signal)
    else if (session) { setSession(null); onExpired() } // une seule fois, même si dix requêtes échouent ensemble
  }
  if (!res.ok) await fail(res)
  return res
}

/** Requête JSON vers la Gateway ; `undefined` pour une réponse sans corps (204). */
export async function api<T = unknown>(method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE', path: string, body?: unknown): Promise<T> {
  const res = await send(method, path, body)
  return (res.status === 204 ? undefined : await res.json().catch(() => undefined)) as T
}
/** Requête sans session (demande d'accès, mot de passe oublié, lien reçu) : aucun jeton n'est joint, même s'il y en a un. */
export async function open<T = unknown>(method: 'GET' | 'POST', path: string, body?: unknown): Promise<T> {
  const res = await raw(method, path, body, true)
  if (!res.ok) await fail(res)
  return (res.status === 204 ? undefined : await res.json().catch(() => undefined)) as T
}
/** Le profil vient de changer : la session gardée dans l'onglet le suit. */
export const setSessionUser = (user: User) => { if (session) setSession({ ...session, user }) }
/** Fichier (bon de livraison, facture, certification) : le jeton doit accompagner la requête, un simple lien ne suffit pas. */
export const download = async (path: string) => (await send('GET', path)).blob()

/** Réponse lue au fil de l'eau (voir api/stream.ts) : même jeton, mêmes refus. */
export const stream = (method: 'GET' | 'POST', path: string, body?: unknown, signal?: AbortSignal) => send(method, path, body, signal)

// ---- Connexion : identity échange e-mail + mot de passe contre les jetons Keycloak, puis GET /me donne le profil.
export async function signIn(email: string, password: string): Promise<User> {
  const res = await raw('POST', endpoints.login, { email, password }, true)
  if (res.status === 400 || res.status === 401) throw new ApiError(401, 'E-mail ou mot de passe incorrect.')
  if (!res.ok) throw new ApiError(res.status, res.status >= 500 ? 'Le service de connexion ne répond pas. Réessayez dans un instant.' : byStatus[res.status] ?? DOWN)
  const t = await res.json()
  setSession({ accessToken: t.accessToken, refreshToken: t.refreshToken, expiresAt: Date.now() + t.expiresIn * 1000, user: null as unknown as User })
  try {
    const user = await api<User>('GET', endpoints.me)
    setSession({ ...session!, user })
    return user
  } catch (e) {
    setSession(null)
    throw e instanceof ApiError && e.status === 404 ? new ApiError(404, 'Compte reconnu, mais aucun profil BuildWise n’y est associé. Contactez l’administrateur.') : e
  }
}
/** Ferme la session côté serveur au mieux ; l'application oublie la sienne de toute façon. */
export function signOut() {
  const s = session
  if (s?.refreshToken) raw('POST', endpoints.logout, { refreshToken: s.refreshToken }, true).catch(() => {})
  setSession(null)
}
