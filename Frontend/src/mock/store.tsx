// État de la maquette : réglages (version, palette, thème, état des données), routeur par hash, messages.
import { createContext, startTransition, useCallback, useContext, useEffect, useLayoutEffect, useMemo, useState, type ReactNode } from 'react'
import { defaultPalette, type Palette } from './default-palette'
import type { Theme } from './themes'
import { demoAccounts, notifications, setLive, users, workers, type Role, type User } from './data'
import { ApiError, getSession, onSessionExpired, setSessionUser, signIn as apiSignIn, signOut as apiSignOut } from '../api/http'
import type { Kind, Values } from '../api/actions'

// A = BMS, B = BuildIQ (v2, gardées comme sources de composants) ; C = v3 (cadre Browserbase, une seule mise en page)
export type Version = 'A' | 'B' | 'C'
export type Mode = 'light' | 'dark'
/** Préférence d'apparence : suivre l'appareil, ou rester en clair ou en sombre. */
export type Scheme = 'system' | Mode
export const systemMode = (): Mode => (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light')
export type DataState = 'filled' | 'empty' | 'loading' | 'error'
// loading : page de chargement ; down : 503 dans la zone principale ; maintenance : toute l'application
export type Outage = 'none' | 'loading' | 'down' | 'maintenance'

export interface Settings {
  version: Version
  palette: Record<Version, string> // couleurs retenues par version : id d'une palette ou d'un thème
  theme: Record<Version, string | null> // thème complet par version (police, arrondi, ombre) ; null = style d'origine
  mode: Mode // l'apparence affichée, déduite de scheme
  scheme: Scheme
  data: DataState
  outage: Outage
  userId: string | null // session de démonstration (aucun appel à Keycloak)
}

// Clé propre à cette version : les anciennes (même origine) lisent 'bw-mockui' et ne connaissent pas la version C.
const KEY = 'bw-mockui-v3r2'
// Copie locale de la palette et du thème actifs : évite un éclair au rechargement sans embarquer tout le catalogue.
const ACTIVE_CACHE_KEY = 'bw-mockui-v3r2-active'
const THEME_IDS = new Set([
  'graphite-mono', 'swiss-red', 'quantum-rose', 'sunset-horizon', 'vintage-paper',
  'cyan-dawn', 'honey-glow-gold', 'lime-grove', 'mint-signal', 'lagoon-gold',
])
const defaults: Settings = { version: 'C', palette: { A: 'harbor-blue', B: 'violet-dusk', C: 'marine-orange' }, theme: { A: null, B: null, C: null }, mode: 'light', scheme: 'system', data: 'filled', outage: 'none', userId: null }

// Une valeur gardée peut venir d'une ancienne itération ouverte dans un autre onglet (même clé, pas de « scheme ») ou être abîmée :
// tout ce qui n'est pas clair, sombre ou système vaut « système ».
const asScheme = (v: unknown): Scheme => (v === 'light' || v === 'dark' || v === 'system' ? v : 'system')
/** Les préférences d'affichage d'un jeu de réglages (ce que deux onglets partagent). */
function pick(s: Partial<Settings>) {
  const scheme = asScheme(s.scheme ?? s.mode)
  return { scheme, mode: scheme === 'system' ? systemMode() : scheme, palette: { ...defaults.palette, ...s.palette }, theme: { ...defaults.theme, ...s.theme } }
}

function load(): Settings {
  try {
    const own = localStorage.getItem(KEY)
    const saved = JSON.parse(own ?? localStorage.getItem('bw-mockui-v3') ?? localStorage.getItem('bw-mockui') ?? '{}')
    if (!own) { delete saved.palette?.C; delete saved.theme?.C } // ancienne clé : session et mode gardés, couleurs remises à zéro
    // réglages d'avant les Préférences (v6) : l'apparence choisie reste celle qu'on voyait ; sans réglage gardé, on suit l'appareil
    const scheme = asScheme(saved.scheme ?? saved.mode)
    return { ...defaults, ...saved, version: 'C', scheme, mode: scheme === 'system' ? systemMode() : scheme, data: 'filled', outage: 'none', palette: { ...defaults.palette, ...saved.palette }, theme: { ...defaults.theme, ...saved.theme } }
  } catch {
    return { ...defaults, mode: systemMode() }
  }
}

interface ActiveCache { palette?: Palette; theme?: Theme | null }
function readActiveCache(): ActiveCache {
  try { return JSON.parse(localStorage.getItem(ACTIVE_CACHE_KEY) ?? '{}') as ActiveCache } catch { return {} }
}
function writeActiveCache(palette?: Palette, theme?: Theme | null) {
  try {
    if ((!palette || palette.id === defaultPalette.id) && !theme) localStorage.removeItem(ACTIVE_CACHE_KEY)
    else localStorage.setItem(ACTIVE_CACHE_KEY, JSON.stringify({ palette: palette?.id === defaultPalette.id ? undefined : palette, theme: theme ?? null }))
  } catch { /* stockage bloqué */ }
}

let catalogPromise: Promise<{ palettes: Palette[]; themes: Theme[]; fontLoaders: typeof import('./themes').fontLoaders }> | null = null
const loadCatalog = () => (catalogPromise ??= Promise.all([import('./palettes'), import('./themes')]).then(([p, t]) => ({
  palettes: p.palettes, themes: t.themes, fontLoaders: t.fontLoaders,
})))

// ---- Lisibilité : chaque palette donne ses couleurs telles quelles ; on dérive des versions « encre » lisibles (WCAG ≥ 4,6:1)
//      pour le texte, et on choisit le texte le plus lisible sur les fonds pleins. Les couleurs de fond restent celles du thème.
type RGB = [number, number, number]
type RGBA = [number, number, number, number]
let cx: CanvasRenderingContext2D | null = null
const rgbaCache = new Map<string, RGBA>()
const HEX6 = /^#([0-9a-f]{6})$/i
const HEX3 = /^#([0-9a-f]{3})$/i
const RGB_SPACE = /^rgb\(\s*(\d{1,3})\s+(\d{1,3})\s+(\d{1,3})\s*\)$/

function rgba(c: string): RGBA {
  const hit = rgbaCache.get(c)
  if (hit) return hit
  let out: RGBA
  const m6 = HEX6.exec(c)
  if (m6) {
    const n = parseInt(m6[1], 16)
    out = [(n >> 16) & 255, (n >> 8) & 255, n & 255, 1]
  } else {
    const mRgb = RGB_SPACE.exec(c)
    if (mRgb) {
      out = [Number(mRgb[1]), Number(mRgb[2]), Number(mRgb[3]), 1]
    } else {
      const m3 = HEX3.exec(c)
      if (m3) {
        const h = m3[1]
        out = [parseInt(h[0] + h[0], 16), parseInt(h[1] + h[1], 16), parseInt(h[2] + h[2], 16), 1]
      } else {
        cx ??= Object.assign(document.createElement('canvas'), { width: 1, height: 1 }).getContext('2d', { willReadFrequently: true })!
        cx.clearRect(0, 0, 1, 1); cx.fillStyle = '#000'; cx.fillStyle = c; cx.fillRect(0, 0, 1, 1)
        const d = cx.getImageData(0, 0, 1, 1).data
        out = [d[0], d[1], d[2], d[3] / 255]
      }
    }
  }
  rgbaCache.set(c, out)
  return out
}
const rgb = (c: string): RGB => { const [r, g, b] = rgba(c); return [r, g, b] }
// couleur translucide (cartes « verre » de certains thèmes) → la couleur opaque réellement vue sur `over`
const solid = (c: string, over: RGB): RGB => { const [r, g, b, a] = rgba(c); return a === 1 ? [r, g, b] : mix(over, [r, g, b], a) }
const lum = (c: RGB) => { const f = (v: number) => { v /= 255; return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4 }; return 0.2126 * f(c[0]) + 0.7152 * f(c[1]) + 0.0722 * f(c[2]) }
const ratio = (a: RGB, b: RGB) => { const x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05) }
const mix = (a: RGB, b: RGB, t: number): RGB => [Math.round(a[0] + (b[0] - a[0]) * t), Math.round(a[1] + (b[1] - a[1]) * t), Math.round(a[2] + (b[2] - a[2]) * t)]
const css = (c: RGB) => `rgb(${c[0]} ${c[1]} ${c[2]})`
// fg rapproché de `toward` jusqu'à être lisible sur chaque fond
function readable(fg: string, bgs: RGB[], toward: string, min = 4.6) {
  const f = rgb(fg)
  // d'abord vers le texte du thème ; s'il n'y suffit pas (fond moyen), vers blanc ou noir
  for (const t of [rgb(toward), [255, 255, 255] as RGB, [0, 0, 0] as RGB])
    for (let k = 0; k <= 20; k++) { const c = mix(f, t, k / 20); if (bgs.every((b) => ratio(c, b) >= min)) return css(c) }
  return toward
}
// texte le plus lisible sur un fond plein (exporté pour les aperçus du panneau) : celui du thème s'il suffit, sinon blanc ou noir
export function onFill(bg: string, preferred: string) {
  const b = rgb(bg)
  if (ratio(rgb(preferred), b) >= 4.5) return preferred
  return ratio([255, 255, 255], b) >= ratio([0, 0, 0], b) ? '#ffffff' : '#000000'
}

const paletteVarsCache = new Map<string, [string, string][]>()

// Palette → jetons de l'application. Version B : barre latérale sombre même en thème clair (comme la référence BuildIQ).
function applyPalette(p: Palette, mode: Mode, version: Version) {
  const root = document.documentElement
  const cacheKey = `${p.id}|${mode}|${version}`
  let entries = paletteVarsCache.get(cacheKey)
  if (!entries) {
    const c = p[mode]
    const side = version === 'B' ? p.dark : c
    const cs = getComputedStyle(root)
    const tok = (n: string) => cs.getPropertyValue(`${n}-${mode === 'light' ? 'l' : 'd'}`).trim()
    const canv = rgb(c.background), surf = solid(c.card, canv), soft = solid(c.muted, surf)
    // texte de couleur : lisible sur la carte, le fond, et sa propre teinte (pastilles = 13 % de la couleur du texte)
    const ink = (col: string) => {
      // carte, fond, fond doux, et sa teinte sur chacun
      const on = (x: string) => { const rx = rgb(x); return [surf, canv, soft, mix(surf, rx, 0.16), mix(soft, rx, 0.16)] }
      let out = readable(col, on(col), c.foreground)
      for (let i = 0; i < 3; i++) out = readable(out, on(out), c.foreground)
      return out
    }
    const sideBg = solid(side.sidebar, rgb(p[version === 'B' ? 'dark' : mode].background))
    const actionInk = ink(c.primary)
    const onAction = onFill(c.primary, c['primary-foreground'])
    const sideFg = rgb(side['sidebar-foreground'])
    // l'étincelle : accent vif de la palette (menu actif, retards, dépassements) ; texte foncé de la palette par-dessus, jamais blanc
    const spark = { 'marine-orange': '#f99455', browserbase: mode === 'dark' ? '#ff5a1f' : '#ff4500' }[p.id] ?? c.primary
    const sparkRgb = rgb(spark)
    // le « bleu » de la palette (Flip.tsx) : la première couleur forte distincte de l'étincelle et de la carte
    const far = (a: string, b: RGB) => { const ra = rgb(a); return Math.hypot(ra[0] - b[0], ra[1] - b[1], ra[2] - b[2]) > 90 }
    const blue = [c.primary, c['chart-1'], c.foreground].find((x) => far(x, sparkRgb) && far(x, surf)) ?? c.foreground
    const blueRgb = rgb(blue)
    const onBlue = onFill(blue, c['primary-foreground'])
    const next = css(mix(surf, solid(side['sidebar-border'], surf), 0.75)) // « à faire / à venir » : le gris de structure de la palette

    const vars: Record<string, string> = {
      '--bg': c.background, '--canvas': c.background, '--surface': css(surf), '--ink': c.foreground,
      '--muted': readable(c['muted-foreground'], [surf, canv, soft, mix(surf, rgb(c.primary), 0.12), mix(surf, rgb(c['chart-3']), 0.12), mix(surf, rgb(c.destructive), 0.12)], c.foreground),
      '--soft': css(soft), '--line': c.border, '--field-line': c.border,
      '--action': c.primary, '--on-action': onAction, '--accent': actionInk, '--brand': c.primary, '--on-brand': onAction,
      '--tint': c.accent, '--on-tint': c['accent-foreground'], '--danger': c.destructive,
      '--series': c['chart-1'], '--series-2': c['chart-2'], '--series-3': c['chart-3'], '--series-4': c['chart-4'], '--series-5': c['chart-5'],
      '--side': side.sidebar, '--on-side': side['sidebar-foreground'], '--side-line': side['sidebar-border'],
      '--side-active': side['sidebar-accent'], '--on-side-active': side['sidebar-accent-foreground'],
      '--side-primary': side['sidebar-primary'], '--on-side-primary': onFill(side['sidebar-primary'], side['sidebar-primary-foreground']),
      '--action-ink': actionInk, '--danger-ink': ink(c.destructive), '--ok-ink': ink(tok('--ok')), '--warn-ink': ink(tok('--warn')),
      '--side-text': readable(css(mix(sideFg, sideBg, 0.18)), [sideBg, mix(sideBg, sideFg, 0.1)], side['sidebar-foreground']),
      '--side-muted': readable(css(mix(sideFg, sideBg, 0.4)), [sideBg], side['sidebar-foreground']),
      '--side-primary-ink': readable(side['sidebar-primary'], [sideBg, mix(sideBg, rgb(side['sidebar-primary']), 0.14)], side['sidebar-foreground']),
      '--spark': spark, '--orange': spark,
      '--on-spark': onFill(spark, spark === c.primary ? c['primary-foreground'] : p.light.foreground),
      '--spark-ink': ink(spark),
      '--blue': css(blueRgb), '--on-blue': onBlue,
      '--blue-mark': ratio(sparkRgb, blueRgb) >= 3 ? spark : onBlue,
      '--on-danger': onFill(c.destructive, '#ffffff'),
      '--next': next, '--on-next': onFill(next, c.foreground),
      '--on-series-1': onFill(c['chart-1'], p.light.foreground),
      '--on-series-2': onFill(c['chart-2'], p.light.foreground),
      '--on-series-3': onFill(c['chart-3'], p.light.foreground),
      '--on-series-4': onFill(c['chart-4'], p.light.foreground),
      '--on-series-5': onFill(c['chart-5'], p.light.foreground),
    }
    entries = Object.entries(vars)
    paletteVarsCache.set(cacheKey, entries)
  }
  for (const [k, v] of entries) root.style.setProperty(k, v)
  root.style.colorScheme = mode
  document.querySelector('meta[name="color-scheme"]')?.setAttribute('content', mode) // barres de défilement et champs du navigateur
  root.dataset.theme = mode
  root.dataset.version = version
  root.dataset.palette = p.id // v3.css : coutures propres à Marine Orange et Browserbase
}

// Thème → police, arrondis, ombre, interlettrage. Sans thème : on retire tout, le CSS reprend ses valeurs d'origine.
function applyShape(t: Theme | undefined, mode: Mode, version: Version) {
  const root = document.documentElement
  const props = ['--font', '--r-ctl', '--r-sm', '--r-card', '--radius', '--shadow', '--tracking']
  if (!t) { props.forEach((k) => root.style.removeProperty(k)); delete root.dataset.styled; return }
  if (version !== 'C') loadCatalog().then(({ fontLoaders }) => { void fontLoaders[t.fontKey]().catch(() => { /* police de repli */ }) })
  else { root.style.removeProperty('--font'); root.style.removeProperty('--r-card') }
  const r = t.radius
  const vars: Record<string, string> = {
    // v3 : police fixée (Figtree) et conteneurs carrés (round 2) ; le thème change les contrôles, pas les conteneurs
    ...(version === 'C' ? {} : { '--font': t.font, '--r-card': `calc(${r} * 1.4)` }), '--radius': r,
    '--r-ctl': r, '--r-sm': `calc(${r} * 0.8)`,
    '--shadow': t.shadow[mode], '--tracking': t.letterSpacing,
  }
  for (const [k, v] of Object.entries(vars)) root.style.setProperty(k, v)
  root.dataset.styled = t.id
}

export interface Toast { id: number; text: string; error?: boolean }
export interface Question { text: string; yes: string; answer: (ok: boolean) => void }
interface OverlayCtxValue {
  toasts: Toast[]
  dismiss: (id: number) => void
  question: Question | null
}
// Délai de grâce : l'auteur d'un élément peut le corriger ou le supprimer pendant 15 minutes, même si son rôle n'en a plus le droit.
const GRACE = 15 * 60_000, RECENT = 'bw-recent'
const recent = (): Record<string, [string, number]> => { try { return JSON.parse(localStorage.getItem(RECENT) ?? '{}') } catch { return {} } }
function remember(kind: string, id: string, userId: string) {
  const live = Object.fromEntries(Object.entries(recent()).filter(([, [, at]]) => Date.now() - at < GRACE))
  try { localStorage.setItem(RECENT, JSON.stringify({ ...live, [`${kind}:${id}`]: [userId, Date.now()] })) } catch { /* stockage refusé */ }
}
function graceLeft(kind: string, id: string, userId: string) {
  const e = recent()[`${kind}:${id}`]
  return e && e[0] === userId ? Math.max(0, Math.ceil((GRACE - (Date.now() - e[1])) / 60_000)) : 0
}

interface Ctx {
  settings: Settings
  set: (patch: Partial<Settings>) => void
  setPalette: (id: string) => void
  setTheme: (id: string | null) => void
  path: string
  query: URLSearchParams
  go: (to: string) => void
  toast: (text: string, error?: boolean) => void
  dismiss: (id: number) => void
  user: User | null
  signInAs: (role: Role) => void
  signOut: () => void
  // ---- services ----
  /** Le profil du compte ouvert vient d'être modifié. */
  updateMe: (u: User) => void
  /** true : les données viennent des services (compte réel) ; false : données d'exemple. */
  live: boolean
  /** Premier chargement des données réelles en cours (page de chargement). */
  loading: boolean
  /** Services qui n'ont pas répondu, en clair. */
  down: string[]
  signIn: (email: string, password: string) => Promise<void>
  reload: () => Promise<void>
  /** Avis suivis en direct : `on`, la liaison est ouverte ; `workerId`, le dernier ouvrier dont un avis a changé. */
  liveReviews: { on: boolean; workerId?: string }
  /** Crée (sans id) ou modifie. Lève ApiError : le formulaire affiche le refus du service. */
  save: (kind: Kind, values: Values, id?: string) => Promise<string>
  /** Minutes pendant lesquelles ce compte peut encore corriger ou supprimer l'élément qu'il a créé (0 : délai passé, ou pas le sien). */
  grace: (kind: Kind, id: string) => number
  /** Supprime après confirmation ; le refus du service s'affiche en message. Rend true si c'est fait. */
  remove: (kind: Kind, id: string, name: string, warning?: string) => Promise<boolean>
  /** Fait une action et affiche son résultat (message de réussite, ou le refus du service). */
  act: (run: () => Promise<unknown>, done: string) => Promise<boolean>
  ask: (text: string, yes?: string) => Promise<boolean>
}
const MockCtx = createContext<Ctx | null>(null)
const OverlayCtx = createContext<OverlayCtxValue | null>(null)

function readHash() {
  const raw = location.hash.replace(/^#/, '') || '/'
  const [path, q = ''] = raw.split('?')
  return { path: path || '/', query: new URLSearchParams(q) }
}

export function MockProvider({ children }: { children: ReactNode }) {
  const [settings, setSettings] = useState(load)
  const [route, setRoute] = useState(readHash)
  const [toasts, setToasts] = useState<Toast[]>([])
  // compte réel : session gardée par api/http.ts ; les tableaux de data.ts passent en mode « services » avant le premier affichage
  const [account, setAccount] = useState<User | null>(() => { const u = getSession()?.user as User | undefined; if (u) setLive(true); return u ?? null })
  const [loading, setLoading] = useState(Boolean(account))
  const [down, setDown] = useState<string[]>([])
  const [rev, setRev] = useState(0) // les données sont des tableaux partagés : ce compteur fait redessiner les écrans après un changement
  const bump = useCallback(() => setRev((r) => r + 1), [])
  const [question, setQuestion] = useState<Question | null>(null)

  const [resolved, setResolved] = useState<ActiveCache>(() => readActiveCache())
  const paletteId = settings.palette[settings.version]
  const themeId = settings.theme[settings.version]
  const activePalette = paletteId === defaultPalette.id ? defaultPalette : resolved.palette?.id === paletteId ? resolved.palette : undefined
  const activeTheme = themeId === null ? null : resolved.theme?.id === themeId ? resolved.theme : undefined

  // Charge le catalogue complet seulement si une palette ou un thème autre que Marine Orange est demandé et absent du cache local.
  useEffect(() => {
    if (activePalette && activeTheme !== undefined) return
    let live = true
    loadCatalog().then(({ palettes, themes }) => {
      if (!live) return
      const p = [...palettes, ...themes].find((x) => x.id === paletteId) ?? defaultPalette
      const t = themeId ? themes.find((x) => x.id === themeId) ?? null : null
      writeActiveCache(p, t)
      setResolved({ palette: p, theme: t })
    })
    return () => { live = false }
  }, [paletteId, themeId, activePalette, activeTheme])

  // La palette ou le thème du cache local peuvent dater d'une ancienne livraison :
  // navigateur au repos, on relit le catalogue et on remplace la copie si elle a changé.
  useEffect(() => {
    const cached = readActiveCache()
    if (!cached.palette && !cached.theme) return
    const idle = window.requestIdleCallback ?? ((f: () => void) => setTimeout(f, 2000))
    idle(() => loadCatalog().then(({ palettes, themes }) => {
      const p = cached.palette && [...palettes, ...themes].find((x) => x.id === cached.palette!.id)
      const t = cached.theme ? themes.find((x) => x.id === cached.theme!.id) ?? null : null
      if (JSON.stringify([p, t]) !== JSON.stringify([cached.palette, cached.theme ?? null])) { paletteVarsCache.clear(); writeActiveCache(p, t); setResolved({ palette: p, theme: t }) }
    }).catch(() => {}))
  }, [])

  // Si les versions A ou B sont réactivées un jour, leur police se charge à la demande (sans embarquer Poppins/Inter en version C).
  useEffect(() => {
    if (settings.version === 'A') loadCatalog().then(({ fontLoaders }) => fontLoaders.poppins()).catch(() => {})
    else if (settings.version === 'B') loadCatalog().then(({ fontLoaders }) => fontLoaders.inter()).catch(() => {})
  }, [settings.version])

  useLayoutEffect(() => {
    const p = activePalette ?? defaultPalette
    applyPalette(p, settings.mode, settings.version)
    applyShape(activeTheme ?? undefined, settings.mode, settings.version)
    if (activePalette && activeTheme !== undefined) writeActiveCache(activePalette, activeTheme)
  }, [activePalette, activeTheme, settings.mode, settings.version])

  useEffect(() => {
    try { localStorage.setItem(KEY, JSON.stringify(settings)) } catch { /* stockage bloqué : réglages non conservés */ }
  }, [settings])

  useEffect(() => {
    const on = () => {
      if (location.hash.startsWith('#/revoir/')) {
        import('./review').then(({ openReview }) => {
          const review = openReview() // lien #/revoir/<id> : rôle et écran choisis d'un coup
          if (review) setSettings((s) => ({ ...s, ...review }))
          startTransition(() => setRoute(readHash()))
        })
        return
      }
      startTransition(() => setRoute(readHash()))
    }
    if (location.hash.startsWith('#/revoir/')) on()
    addEventListener('hashchange', on)
    return () => removeEventListener('hashchange', on)
  }, [])

  useEffect(() => { window.scrollTo(0, 0) }, [route.path])

  // l'apparence affichée suit la préférence ; en « Système », elle suit aussi l'appareil quand il change (jour, nuit)
  const set = useCallback((patch: Partial<Settings>) => setSettings((s) => { const n = { ...s, ...patch }; return { ...n, mode: n.scheme === 'system' ? systemMode() : n.scheme } }), [])
  useEffect(() => {
    const mq = matchMedia('(prefers-color-scheme: dark)'), on = () => set({})
    mq.addEventListener('change', on)
    // Un autre onglet a changé les préférences : celui-ci les reprend.
    // Rien ne change si elles sont déjà les mêmes, sinon deux onglets se réécriraient l'un l'autre sans fin.
    const other = (e: StorageEvent) => {
      if (e.key !== KEY || !e.newValue) return
      let p: ReturnType<typeof pick>
      try { p = pick(JSON.parse(e.newValue)) } catch { return }
      setSettings((s) => (s.scheme === p.scheme && JSON.stringify([s.palette, s.theme]) === JSON.stringify([p.palette, p.theme]) ? s : { ...s, ...p }))
    }
    addEventListener('storage', other)
    return () => { mq.removeEventListener('change', on); removeEventListener('storage', other) }
  }, [set])
  const setPalette = useCallback((id: string) => setSettings((s) => ({ ...s, palette: { ...s.palette, [s.version]: id } })), [])
  // Choisir un thème change aussi les couleurs ; « aucun thème » rend la palette par défaut si les couleurs venaient du thème.
  const setTheme = useCallback((id: string | null) => setSettings((s) => {
    const v = s.version
    const fromTheme = THEME_IDS.has(s.palette[v])
    return { ...s, theme: { ...s.theme, [v]: id }, palette: { ...s.palette, [v]: id ?? (fromTheme ? defaults.palette[v] : s.palette[v]) } }
  }), [])
  const go = useCallback((to: string) => { location.hash = to }, [])
  // Un dialog modal rend le reste inerte : le message attend sa fermeture.
  // Une réussite s'efface seule ; un refus reste jusqu'à ce qu'on le ferme.
  const dismiss = useCallback((id: number) => setToasts((t) => t.filter((x) => x.id !== id)), [])
  const toast = useCallback(function show(text: string, error?: boolean) {
    const modal = document.querySelector('dialog:modal')
    if (modal) { modal.addEventListener('close', () => show(text, error), { once: true }); return }
    const id = Date.now() + Math.random()
    setToasts((t) => [...t.filter((x) => x.text !== text), { id, text, error }]) // le même message ne s'empile pas
    if (!error) setTimeout(() => dismiss(id), 3200)
  }, [dismiss])

  const user = account ?? users.find((u) => u.id === settings.userId) ?? null
  // ---- services : chargement, connexion, actions ----
  const reload = useCallback(async () => {
    const u = getSession()?.user as User | undefined
    if (!u) return
    const { load: loadData, serviceLabel } = await import('../api/live')
    const next = (await loadData(u)).map((s) => serviceLabel[s])
    setDown((prev) => (prev.length === next.length && prev.every((x, i) => x === next[i]) ? prev : next))
    bump()
  }, [bump])
  useEffect(() => { if (account) reload().finally(() => setLoading(false)) }, [account, reload])
  // Onglet visible : les notifications sont relues toutes les 30 s, le reste chaque minute, ou dès qu'une nouvelle arrive.
  useEffect(() => {
    if (!account) return
    let turn = 0
    const look = async () => {
      if (document.hidden) return
      if (++turn % 2 === 0) return reload()
      const { load: loadData } = await import('../api/live'), before = new Set(notifications.map((n) => n.id))
      await loadData(account, ['notification'])
      if (notifications.some((n) => !before.has(n.id))) await reload()
      else bump()
    }
    const timer = setInterval(() => { void look() }, 30_000), back = () => { void look() }
    document.addEventListener('visibilitychange', back)
    return () => { clearInterval(timer); document.removeEventListener('visibilitychange', back) }
  }, [account, reload, bump])
  // Avis en direct : le service signale un changement, l'écran relit ses données par les routes habituelles.
  const [liveReviews, setLiveReviews] = useState<{ on: boolean; workerId?: string }>({ on: false })
  const follows = account && account.role !== 'ADMIN' && account.role !== 'PURCHASING_MANAGER' ? account : null
  useEffect(() => {
    if (!follows) return
    let timer = 0, ended = false, stop = () => {}
    void Promise.all([import('../api/stream'), import('../api/live')]).then(([{ followReviews }, { load: loadData, serviceLabel }]) => {
      if (ended) return
      stop = followReviews(({ alert, workerId, mark }) => {
        clearTimeout(timer) // un avis fait deux signaux (la note, puis les critères) : une seule relecture
        timer = window.setTimeout(async () => {
          const next = (await loadData(follows, ['evaluation'])).map((s) => serviceLabel[s])
          if (ended) return
          setDown((prev) => (prev.length === next.length && prev.every((x, i) => x === next[i]) ? prev : next))
          if (workerId) setLiveReviews((l) => ({ ...l, workerId }))
          bump()
        }, 400)
        if (alert && workerId) toast(`Alerte sécurité : ${workers.find((w) => w.id === workerId)?.fullName ?? 'un ouvrier'} a reçu ${mark} sur 5 en sécurité.`, true)
      }, (on) => setLiveReviews((l) => (l.on === on ? l : { ...l, on })))
    })
    return () => { ended = true; clearTimeout(timer); stop(); setLiveReviews({ on: false }) }
  }, [follows, bump, toast])
  // les messages du compte qui part ne restent pas pour le suivant
  const leave = useCallback(() => { setLive(false); setAccount(null); setDown((p) => (p.length ? [] : p)); setToasts([]) }, [])
  useEffect(() => onSessionExpired(() => { leave(); toast('Session expirée : reconnectez-vous.', true) }), [leave, toast])

  const signIn = useCallback(async (email: string, password: string) => {
    const [u, { reach }] = await Promise.all([apiSignIn(email, password) as Promise<User>, import('./flow')])
    setLive(true); setLoading(true); setAccount(u)
    if (!reach(u.role, readHash().path)) location.hash = '/' // sinon la page demandée avant la connexion
  }, [])
  const updateMe = useCallback((u: User) => { setSessionUser(u); setAccount(u) }, [])
  const signInAs = useCallback((role: Role) => { apiSignOut(); setLive(false); setAccount(null); setDown((p) => (p.length ? [] : p)); set({ userId: demoAccounts[role].id }); location.hash = '/' }, [set])
  const signOut = useCallback(() => { apiSignOut(); leave(); location.hash = '/'; set({ userId: null }) }, [leave, set])

  const ask = useCallback((text: string, yes = 'Supprimer') => new Promise<boolean>((answer) => setQuestion({ text, yes, answer: (ok) => { setQuestion(null); answer(ok) } })), [])
  const save = useCallback(async (kind: Kind, values: Values, id?: string) => {
    if (!user) throw new ApiError(401, 'Session expirée : reconnectez-vous.')
    const actions = await import('../api/actions')
    try {
      const out = await actions.save(user, kind, values, id, bump)
      if (!id) remember(kind, out, user.id)
      return out
    } finally { bump() }
  }, [user, bump])
  const grace = useCallback((kind: Kind, id: string) => (user ? graceLeft(kind, id, user.id) : 0), [user])
  const act = useCallback(async (run: () => Promise<unknown>, done: string) => {
    try { await run(); toast(done); return true }
    catch (e) { toast(e instanceof Error ? e.message : 'L’action a échoué.', true); return false }
    finally { bump() }
  }, [toast, bump])
  const remove = useCallback(async (kind: Kind, id: string, name: string, warning = '') => {
    if (!user || !(await ask(`Supprimer ${name} ? ${warning}Cette action est définitive.`))) return false
    const actions = await import('../api/actions')
    return act(() => actions.remove(user, kind, id, bump), `Suppression faite : ${name}`)
  }, [user, ask, act, bump])

  const live = Boolean(account)
  const value = useMemo(
    () => ({ settings, set, setPalette, setTheme, ...route, go, toast, dismiss, user, signInAs, signOut, live, loading, down, signIn, updateMe, reload, liveReviews, save, grace, remove, act, ask }),
    // rev force un nouveau contexte quand les tableaux partagés de data.ts changent
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [settings, set, setPalette, setTheme, route, go, toast, dismiss, user, signInAs, signOut, live, loading, down, signIn, updateMe, reload, liveReviews, save, grace, remove, act, ask, rev],
  )
  const overlays = useMemo(() => ({ toasts, dismiss, question }), [toasts, dismiss, question])
  return (
    <MockCtx.Provider value={value}>
      <OverlayCtx.Provider value={overlays}>{children}</OverlayCtx.Provider>
    </MockCtx.Provider>
  )
}

export function useMock() {
  const ctx = useContext(MockCtx)
  if (!ctx) throw new Error('useMock hors de MockProvider')
  return ctx
}

export function useOverlays() {
  const ctx = useContext(OverlayCtx)
  if (!ctx) throw new Error('useOverlays hors de MockProvider')
  return ctx
}
