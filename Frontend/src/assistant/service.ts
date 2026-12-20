// The running assistant service behind the interface, reached through the Gateway (/assistant/**).
// The calls go through the app's own `api()`: it carries the session's token, renews it once on a 401, and goes back to the
// sign-in screen when that fails. It reads errors as ProblemDetail, so the service's `{ error }` code is lost, but the HTTP status is
// kept (0: no answer), and the status is all that is needed here.
import { useEffect, useRef, useState } from 'react'
import { api, getSession } from '@/api/http'
import { useMock } from '@/mock/store'
import type { AssistantData, FailureReason, Session, Turn } from './contract'
import { currentStep, LOOK } from './run/Steps'
import { useWords } from './run/words'

/** The open conversation as the service last sent it. `id` is null while it is new, and ours ("new-1") until the service gives one. */
type Chat = { id: string | null; turns: Turn[] }
/** A question the service does not have (yet): on its way, or refused. It stands after the turn `after`, or first. */
type Own = { chat: string; after?: string; turn: Turn }

const NEW: Chat = { id: null, turns: [] }
const isOurs = (id: string | null) => !id || id.startsWith('new-')
const statusOf = (e: unknown) => (e as { status?: number }).status

// The session can end on a question. The sign-in screen then replaces everything, so the question waits here for its author.
let parked: { user: string; chat: Chat; own: Own[] } | undefined

const REASONS: Record<number, FailureReason> = { 403: 'no_agent_for_role', 409: 'busy', 429: 'spend_limit', 503: 'no_file_store' }
const reasonOf = (e: unknown, files: boolean): FailureReason => {
  const status = statusOf(e) ?? 0
  return (status !== 503 || files ? REASONS[status] : undefined) ?? 'unknown' // 503 is also "Keycloak is down": not about files if there are none
}

// The composer takes these by their extension; what the browser says they are depends on the machine (Excel makes a CSV an .xls).
const TYPES: Record<string, string> = { pdf: 'application/pdf', csv: 'text/csv', xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }
const encode = (file: File) => new Promise<{ name: string; type: string; data: string }>((resolve, reject) => {
  const reader = new FileReader()
  reader.onerror = () => reject(reader.error)
  reader.onload = () => {
    const url = reader.result as string // data:<type>;base64,<data>
    resolve({ name: file.name, type: TYPES[file.name.split('.').at(-1)!.toLowerCase()] ?? file.type, data: url.slice(url.indexOf(',') + 1) })
  }
  reader.readAsDataURL(file)
})

const load = async (id: string): Promise<Chat> => ({ id, turns: (await api<{ turns: Turn[] }>('GET', `/assistant/conversations/${id}`)).turns })

export function useAssistant(): AssistantData {
  const { toast, reload } = useMock(), { unsent: notSent } = useWords()
  const [user] = useState(() => getSession()!.user.id)
  const [saved] = useState(() => (parked?.user === user ? parked : undefined))
  useEffect(() => { parked = undefined }, [])
  const [sessions, setSessions] = useState<Session[]>([])
  const [chat, setChat] = useState(saved?.chat ?? NEW)
  const [own, setOwn] = useState<Own[]>(saved?.own ?? [])
  const [beat, setBeat] = useState(0) // one more: something was sent, read everything again now
  const [unsent, setUnsent] = useState(0) // answers to a plan that did not arrive
  const wanted = useRef<string | null>(null) // the conversation clicked last, while it loads
  const shown = useRef(chat.id) // the conversation on screen, for an answer that arrives later
  useEffect(() => { shown.current = chat.id }, [chat.id])
  const deciding = useRef(false)
  const count = useRef(saved?.own.length ?? 0)

  const mine = own.filter((o) => o.chat === chat.id && !chat.turns.some((t) => t.id === o.turn.id))
  const after = (id?: string) => mine.filter((o) => o.after === id).map((o) => o.turn)
  const turns = [...after(), ...chat.turns.flatMap((t) => [t, ...after(t.id)])]
  const last = turns.at(-1), status = last?.status ?? 'idle', step = currentStep(last), approval = last?.approval
  // The card answers a click by itself and then waits. When the answer did not arrive it must ask again: another id gives new buttons.
  if (unsent && last && approval && status === 'approval') turns[turns.length - 1] = { ...last, approval: { ...approval, id: `${approval.id}~${unsent}` } }

  // The page beside the conversation shows the same records: read them again once a request that changed some is over.
  const changed = status !== 'working' && status !== 'approval' && last?.work?.some((w) => w.kind === 'do' && w.changes.some((c) => c.status >= 200 && c.status < 300)) ? last.id : undefined
  const watched = useRef<string>(undefined) // the turn seen at work here: opening an old conversation refreshes nothing
  useEffect(() => { if (status === 'working' || status === 'approval') watched.current = last?.id }, [status, last?.id])
  useEffect(() => { if (changed && changed === watched.current) { watched.current = undefined; void reload() } }, [changed, reload])

  const again = () => setBeat((n) => n + 1)
  /** A 409 says the conversation has moved on: reading it again shows how. */
  const complain = (e: unknown) => { if (statusOf(e) !== 409) toast((e as Error).message, true) }

  // One loop for the list and the open conversation. Whatever changes either starts it over, which also drops an answer still on its way.
  const id = isOurs(chat.id) ? null : chat.id
  useEffect(() => {
    let on = true, timer = 0
    const tick = async () => {
      let wait = 5000 // no answer: try again later
      try {
        const [{ conversations }, open] = await Promise.all([api<{ conversations: Session[] }>('GET', '/assistant/conversations'), id ? load(id) : null])
        if (!on) return
        setSessions(conversations)
        if (open) setChat((c) => (c.id === id ? open : c))
        const any = (s: Session['status']) => conversations.some((c) => c.status === s)
        wait = status === 'working' ? 1000 : any('working') ? 3000 : any('approval') ? 5000 : 0 // a plan nobody answers expires
      } catch { /* what is on screen stays */ }
      if (on && wait) timer = window.setTimeout(tick, wait)
    }
    tick()
    return () => { on = false; clearTimeout(timer) }
  }, [id, status, beat])

  return {
    sessions, current: chat.id, turns, status,
    look: step ? LOOK[step.kind] : {},
    async ask({ text, mode, files }) {
      if (status === 'working' || status === 'approval') return // one question at a time per conversation
      const n = ++count.current, key = chat.id ?? `new-${n}`
      const asked: Own = { chat: key, after: chat.turns.at(-1)?.id, turn: { id: `own-${n}`, question: text, status: 'working', steps: [] } }
      const settle = (to: string, turn: Turn) => (all: Own[]) => all.map((o) => (o.chat === key ? { ...o, chat: to, turn: o.turn.id === asked.turn.id ? turn : o.turn } : o))
      wanted.current = null
      setOwn((all) => [...all, asked])
      setChat({ ...chat, id: key })
      try {
        const body = { text, mode, conversationId: isOurs(key) ? undefined : key, files: await Promise.all(files.map(encode)) }
        const sent = await api<{ conversationId: string; turnId: string }>('POST', '/assistant/requests', body)
        setOwn(settle(sent.conversationId, { ...asked.turn, id: sent.turnId })) // until the service sends it itself
        setChat((c) => (c.id === key ? { ...c, id: sent.conversationId } : c))
      } catch (e) {
        const reason = reasonOf(e, files.length > 0), failed = settle(key, { ...asked.turn, status: 'failed', reason })
        if (!getSession()) parked = { user, chat: { ...chat, id: key }, own: failed([...own, asked]) }
        else if (shown.current !== key || (wanted.current ?? key) !== key) toast(notSent(reason), true) // left, or on the way out: nobody sees it fail there
        setOwn(failed)
      }
      again()
    },
    async decide(allow) {
      if (status !== 'approval' || !approval || deciding.current) return
      deciding.current = true
      try { await api('POST', `/assistant/approvals/${approval.id}`, { allow }) } catch (e) { setUnsent((n) => n + 1); complain(e) }
      deciding.current = false
      again()
    },
    async open(id) {
      wanted.current = id
      // The one on screen stays until the other is there: in between the welcome would flash.
      try { const next = await load(id); if (wanted.current === id) setChat(next) } catch (e) { complain(e) }
    },
    async settle(id, settled) {
      try {
        await api('POST', `/assistant/conversations/${id}/settled`, { settled })
        if (settled) setChat((c) => (c.id === id ? NEW : c)) // done with it: on to a new one
      } catch (e) { complain(e) }
      again()
    },
    fresh() { wanted.current = null; setChat(NEW) },
  }
}
