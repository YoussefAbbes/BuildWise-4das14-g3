// Contrôle de saisie des formulaires : les règles et leurs messages, sans rien du navigateur (le formulaire est en noValidate).
// Une seule fonction, utilisée à la sortie d'un champ et à l'envoi. Les services refont leurs propres contrôles derrière.

/** Une option est son libellé, ou [valeur envoyée, libellé]. `checks` = plusieurs cases, valeurs séparées par des virgules. */
export interface Field {
  label: string; name: string
  type?: 'text' | 'number' | 'date' | 'email' | 'password' | 'select' | 'textarea' | 'range' | 'checks'
  options?: (string | [string, string])[]; value?: string
  /** Nombre : bornes. Date : bornes au format AAAA-MM-JJ. */
  min?: number | string; max?: number | string; step?: number
  required?: boolean; minLength?: number; maxLength?: number; autoComplete?: string
  /** Champs voisins portant le même `group` : réunis sur une rangée, sous ce titre. */
  group?: string
  /** Date, début d'une période : nom du champ qui en porte la fin. Le calendrier montre la période ; une fin dépassée suit le début. */
  endsWith?: string
  /** Date, fin d'une période : nom du champ qui en porte le début. Les jours d'avant ne sont pas choisissables. */
  startsWith?: string
  /** Date : ce que les autres valeurs du formulaire imposent ou signalent, recalculé à chaque changement. */
  live?: (values: Record<string, string>) => Live
}
export interface Live {
  /** Bornes, et la raison montrée dans le calendrier sur les jours écartés. */
  min?: string; max?: string; minWhy?: string; maxWhy?: string
  /** Remarque sur un jour (ouvrier déjà pris…) : un point dans le calendrier, le texte au survol. */
  note?: (day: string) => string | undefined
  /** Ligne de contexte du calendrier. */
  hint?: string
  /** Avertissement sous le champ, qui n'empêche pas l'envoi. */
  warn?: string
  /** Refus sous le champ : l'envoi est bloqué tant qu'il vaut (règle de Malek : un texte sous un champ dit que quelque chose ne va pas). */
  refuse?: string
}

const fr = (n: number) => n.toLocaleString('fr-FR', { maximumFractionDigits: 3 })
const frDay = (iso: string) => iso.split('-').reverse().join('/')
const EMAIL = /^[^\s@<>()[\],;:"]+@[^\s@<>()[\],;:"]+\.[a-z]{2,}$/i
/** Longueur acceptée quand le champ n'en fixe pas. */
export const maxLen = (f: Field) => f.maxLength ?? (f.type === 'textarea' ? 1000 : f.type === 'email' ? 254 : f.type === 'password' ? 72 : 120)
/** Dates acceptées quand le champ n'en fixe pas : de quoi écarter une faute de frappe sur l'année. */
export const DAY_MIN = '2000-01-01', DAY_MAX = '2100-12-31'

/**
 * Message à montrer sous le champ, ou '' si la valeur est acceptée.
 * `badInput` : le navigateur a refusé ce qui est tapé (lettres dans un nombre, date incomplète) et rend une valeur vide.
 */
export function check(f: Field, raw: string, badInput = false): string {
  const type = f.type ?? 'text'
  if (type === 'range' || type === 'checks') return ''
  const v = type === 'password' ? raw : raw.trim()
  if (badInput) return type === 'date' ? 'Date incomplète ou invalide.' : 'Entrez un nombre.'
  if (!v) return f.required ? 'Champ obligatoire.' : ''
  if (type === 'select') return ''

  if (type === 'number') {
    const n = Number(v.replace(',', '.'))
    if (!Number.isFinite(n)) return 'Entrez un nombre.'
    if (typeof f.min === 'number' && n < f.min) return `Minimum : ${fr(f.min)}.`
    if (typeof f.max === 'number' && n > f.max) return `Maximum : ${fr(f.max)}.`
    if (f.step) {
      const k = n / f.step
      if (Math.abs(k - Math.round(k)) > 1e-6) {
        if (f.step === 1) return 'Nombre entier attendu.'
        const places = String(f.step).split('.')[1]?.length ?? 0
        return 10 ** -places === f.step ? `${places} décimale${places > 1 ? 's' : ''} au plus.` : `Par pas de ${fr(f.step)}.`
      }
    }
    return ''
  }

  if (type === 'date') {
    const t = Date.parse(`${v}T00:00:00Z`)
    if (!/^\d{4}-\d{2}-\d{2}$/.test(v) || Number.isNaN(t) || new Date(t).toISOString().slice(0, 10) !== v) return 'Date incomplète ou invalide.'
    const min = typeof f.min === 'string' ? f.min : DAY_MIN, max = typeof f.max === 'string' ? f.max : DAY_MAX
    if (v < min) return `Au plus tôt le ${frDay(min)}.`
    if (v > max) return `Au plus tard le ${frDay(max)}.`
    return ''
  }

  if (f.minLength && v.length < f.minLength) return `${f.minLength} caractères au moins.`
  if (v.length > maxLen(f)) return `${maxLen(f)} caractères au plus (${v.length} saisis).`
  if (type === 'email') return EMAIL.test(v) ? '' : 'Adresse e-mail invalide (exemple : nom@entreprise.tn).'
  if (type === 'password') return ''
  if (/[<>]/.test(v)) return 'Les caractères < et > ne sont pas acceptés.'
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/.test(v)) return 'Caractères non imprimables refusés.'
  if (type === 'text' && f.required && !/[\p{L}\p{N}]/u.test(v)) return 'Entrez au moins une lettre ou un chiffre.'
  return ''
}

/** Champ date tel qu'il vaut pour ces valeurs : bornes du champ, de `live` et du début de période, les plus serrées. */
export function effective(f: Field, values: Record<string, string>): Field & { lv: Live } {
  const lv = (f.type === 'date' && f.live?.(values)) || {}
  if (f.type !== 'date') return { ...f, lv }
  const los = [typeof f.min === 'string' ? f.min : '', lv.min ?? '', f.startsWith ? values[f.startsWith] ?? '' : ''].filter(Boolean).sort()
  const his = [typeof f.max === 'string' ? f.max : '', lv.max ?? ''].filter(Boolean).sort()
  return { ...f, min: los[los.length - 1] ?? DAY_MIN, max: his[0] ?? DAY_MAX, lv }
}

/** Tous les champs d'un formulaire : nom du champ → message, seulement pour ceux qui sont refusés. */
export function checkAll(fields: Field[], values: Record<string, string>, badInput: (name: string) => boolean = () => false): Record<string, string> {
  const out: Record<string, string> = {}
  for (const f of fields) { const e = effective(f, values), m = check(e, values[f.name] ?? '', badInput(f.name)) || (values[f.name] && e.lv.refuse) || ''; if (m) out[f.name] = m }
  return out
}
