// Réponses qui restent ouvertes (SSE) du service evaluation : les avis en direct, et l'analyse d'une phrase par l'IA.
// Lues avec fetch et non EventSource, qui ne sait pas envoyer le jeton.
import { endpoints, SPEECH_URL } from '../config.ts'
import { ApiError, stream, tidy } from './http.ts'

interface Event { name: string; data: string }

async function* events(res: Response): AsyncGenerator<Event> {
  const reader = res.body!.pipeThrough(new TextDecoderStream()).getReader()
  let rest = ''
  try {
    for (;;) {
      const { done, value } = await reader.read()
      if (done) return
      const blocks = (rest + value).split(/\r?\n\r?\n/)
      rest = blocks.pop()!
      for (const block of blocks) {
        const field = (key: string) => block.split(/\r?\n/).filter((l) => l.startsWith(`${key}:`)).map((l) => l.slice(key.length + 1).replace(/^ /, '')).join('\n')
        const name = field('event')
        if (name) yield { name, data: field('data') } // un commentaire (« : ok ») n'est qu'un signe de vie
      }
    }
  } finally { reader.cancel().catch(() => {}) }
}

/** Un avis a changé (`mark` : note de sécurité, seulement pour une alerte). `workerId` absent : reprise après une coupure, tout relire. */
export interface Signal { alert: boolean; workerId?: string; mark?: number }

/** Suit les avis jusqu'à l'appel de la fonction rendue. Se rebranche seul : coupure, ou jeton expiré. */
export function followReviews(onSignal: (s: Signal) => void, onLive: (live: boolean) => void) {
  const stop = new AbortController()
  void (async () => {
    let wait = 1000, opened = false
    while (!stop.signal.aborted) {
      try {
        for await (const e of events(await stream('GET', endpoints.reviewStream, undefined, stop.signal))) {
          if (e.name === 'ready') {
            wait = 1000; onLive(true)
            if (opened) onSignal({ alert: false }) // des avis ont pu passer pendant la coupure
            opened = true
          } else onSignal({ alert: e.name === 'worker.safety-alert', ...JSON.parse(e.data) })
        }
      } catch (e) {
        // rôle refusé, ou service d'avant cette route (400, 404) : inutile d'insister
        if (e instanceof ApiError && [400, 401, 403, 404].includes(e.status)) break
      }
      if (stop.signal.aborted) return
      onLive(false)
      await new Promise((r) => setTimeout(r, wait))
      wait = Math.min(wait * 2, 30_000)
    }
    if (!stop.signal.aborted) onLive(false)
  })()
  return () => stop.abort()
}

/** Avis proposé par l'IA ; null : la phrase n'en dit rien. */
export interface Draft { workerId: string | null; marks: (number | null)[]; comment: string }

export async function analyseReview(text: string, workers: { id: string; fullName: string }[], signal: AbortSignal): Promise<Draft> {
  for await (const e of events(await stream('POST', endpoints.reviewAnalysis, { text, workers }, signal))) {
    if (e.name === 'draft') return JSON.parse(e.data)
    if (e.name === 'failed') throw new ApiError(502, tidy(JSON.parse(e.data).detail))
  }
  throw new ApiError(502, 'L’analyse s’est interrompue : réessayez.')
}

/** Service de transcription (github.com/malekchine/transcriber). `terms` : noms propres à reconnaître. */
export async function transcribe(audio: Blob, terms: string[], signal: AbortSignal): Promise<string> {
  const form = new FormData()
  form.set('file', audio, 'avis.webm'); form.set('language', 'fr'); form.set('context_terms', terms.join(','))
  const res = await fetch(`${SPEECH_URL}/transcribe`, { method: 'POST', body: form, signal }).catch((e) => {
    if (signal.aborted) throw e
    throw new ApiError(0, 'Le service de transcription ne répond pas : écrivez la phrase.')
  })
  if (!res.ok) throw new ApiError(res.status, 'La transcription a échoué : réessayez, ou écrivez la phrase.')
  return String((await res.json()).text ?? '').trim()
}
