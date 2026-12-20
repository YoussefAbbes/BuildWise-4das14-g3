// Where the user writes: a pill that opens into a field with its controls below it while it is pointed at or used.
// Shape and motion are the "AI Composer" of Aakash Mehra (21st.dev 44960), at Malek's request; the colours are the app's, and the
// app's drifting pixels stand where the original has its shadow and brush strokes.
import { useEffect, useLayoutEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { AnimatePresence, MotionConfig, animate, motion, useMotionValue, useReducedMotion } from 'motion/react'
import { Icon } from '@/screens/Icons'
import { FILES, type Ask, type Mode } from '../contract'
import { useGT, useLocale } from '../i18n'
import { PixelHalo } from '../pixels'
import { ModePicker, storedMode } from './ModePicker'
import './strings'
import './composer.css'

const SPRING = { type: 'spring', stiffness: 420, damping: 34 } as const
const POP = { type: 'spring', stiffness: 500, damping: 30 } as const
const ROLL = { duration: 0.55, ease: [0.22, 1, 0.36, 1] } as const

type Attached = { id: number; file: File }
/** One line above the controls: why a file was refused, or why Enter did nothing. */
type Note = { about: 'files'; lines: string[] } | { about: 'busy' | 'text' }

const isPhoto = (f: File) => f.type.startsWith('image/')
const accepted = (f: File) => FILES.accept.split(',').some((a) => (a.startsWith('.') ? f.name.toLowerCase().endsWith(a) : f.type === a))

/** File sizes in the reader's language: 1,2 Mo, 340 ko. */
function useSize() {
  const locale = useLocale()
  return (bytes: number, digits = 1) => {
    const [unit, value] = bytes < 1048576 ? (['kilobyte', Math.max(1, Math.round(bytes / 1024))] as const) : (['megabyte', bytes / 1048576] as const)
    return new Intl.NumberFormat(locale, { style: 'unit', unit, unitDisplay: 'short', maximumFractionDigits: digits }).format(value)
  }
}

export function Composer({ locked, busy, onSend }: { locked: boolean; busy: boolean; onSend: (ask: Ask) => void }) {
  const gt = useGT(), locale = useLocale(), size = useSize(), still = !!useReducedMotion()
  const field = useRef<HTMLTextAreaElement>(null), picker = useRef<HTMLInputElement>(null), inner = useRef<HTMLDivElement>(null)
  const nextId = useRef(0)
  const [text, setText] = useState('')
  const [files, setFiles] = useState<Attached[]>([])
  const [mode, setMode] = useState<Mode>(storedMode)
  const [inside, setInside] = useState(false) // the focus is in the composer
  const [menu, setMenu] = useState(false)
  const [over, setOver] = useState(false) // a mouse is on it; a finger has no hover
  const [dropping, setDropping] = useState(false)
  const [note, setNote] = useState<Note>()
  const [sent, setSent] = useState<{ id: number; text: string }>()

  // Disabling the focused field drops the focus without a blur event.
  if (locked && inside) setInside(false)

  const hasText = !!text.trim()
  const open = !locked && (over || inside || menu || !!text || files.length > 0)
  const ready = hasText && !busy && !locked

  // The real height follows the content with the spring, so the conversation above gives way smoothly and the hairline is never
  // stretched, which a scaled layout animation would do. The content is held at the bottom edge: the field grows upward.
  const height = useMotionValue<number | string>('auto')
  useLayoutEffect(() => {
    const el = inner.current!
    let known = false, aim = 0
    const seen = new ResizeObserver(() => {
      const h = el.offsetHeight + 2 // the border
      if (!el.offsetHeight) known = false // hidden: take the new height at once when it is shown again
      else if (!known || still) { known = true; height.jump(h) }
      else if (h !== aim) animate(height, h, SPRING) // not for a change of width alone: starting again at every step, it would lag behind
      aim = h
    })
    seen.observe(el)
    return () => { seen.disconnect(); height.stop() }
  }, [height, still])

  const add = (picked: File[]) => {
    if (locked || !picked.length) return
    const wrong = picked.filter((f) => !accepted(f)), right = picked.filter(accepted)
    const photos = right.filter((f) => isPhoto(f) && f.size > FILES.maxImageBytes)
    const large = right.filter((f) => !isPhoto(f) && f.size > FILES.maxBytes)
    const good = right.filter((f) => !photos.includes(f) && !large.includes(f))
    const room = FILES.max - files.length, extra = good.slice(room)
    // each name isolated, so a Latin file name does not reorder an Arabic sentence around it
    const names = (list: File[]) => new Intl.ListFormat(locale).format(list.map((f) => `\u2068${f.name}\u2069`))
    const lines: string[] = []
    if (wrong.length) lines.push(gt('Not added: {names}. Only PDF, Excel (.xlsx), CSV and photos (PNG, JPEG, WebP) can be read.', { names: names(wrong) }))
    if (large.length) lines.push(gt('Too large: {names}. A file can be up to {max}.', { names: names(large), max: size(FILES.maxBytes) }))
    if (photos.length) lines.push(gt('Too large: {names}. A photo can be up to {max}.', { names: names(photos), max: size(FILES.maxImageBytes, 2) }))
    if (extra.length) lines.push(gt('Not added: {names}. A message takes {max} files at most.', { names: names(extra), max: new Intl.NumberFormat(locale).format(FILES.max) }))
    setFiles([...files, ...good.slice(0, room).map((file) => ({ id: nextId.current++, file }))])
    setNote(lines.length ? { about: 'files', lines } : undefined)
  }

  const send = () => {
    if (locked) return
    field.current?.focus()
    if (!hasText) {
      if (files.length) setNote({ about: 'text' })
      return
    }
    if (busy) return setNote({ about: 'busy' })
    onSend({ text: text.trim(), mode, files: files.map((a) => a.file) })
    if (!still) setSent({ id: nextId.current++, text: text.trim() })
    setText('')
    setFiles([])
    setNote(undefined)
  }

  const onKeyDown = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key !== 'Enter' || e.shiftKey) return
    e.preventDefault()
    // Enter that confirms an IME composition (Chinese, Japanese…) is not a send; 229 covers Safari's event order.
    if (!e.nativeEvent.isComposing && e.keyCode !== 229) send()
  }

  // The line behind the empty field: examples that roll as long as it is empty, as in the original.
  const examples = [
    gt('Which tasks are running late?'),
    gt('Which materials are running low?'),
    gt('Who is free next week?'),
    gt('How much of the budget is left?'),
    gt('Help me prepare the next phase'),
  ]
  const prompt = files.length ? gt('Say what to do with these files') : gt('Ask a question')
  const rolling = !text && !files.length && !locked && !still
  const [step, setStep] = useState(0)
  useEffect(() => {
    if (!rolling) return
    const t = setInterval(() => setStep((s) => s + 1), 3000)
    return () => clearInterval(t)
  }, [rolling])
  const line = rolling ? examples[step % examples.length] : prompt

  let said: ReactNode = null
  if (note?.about === 'files') said = note.lines.map((l) => <p key={l} className="is-refusal"><Icon name="alert" size={16} /><span>{l}</span></p>)
  else if (note?.about === 'busy' && busy && hasText) said = <p><Icon name="info" size={16} /><span>{gt('The assistant is still working. You can send this once it has answered.')}</span></p>
  else if (note?.about === 'text' && !hasText && files.length) said = <p><Icon name="info" size={16} /><span>{gt('Files need a message: say what to do with them.')}</span></p>

  const sendLabel = busy ? gt('The assistant is working: sending is possible once it has answered') : gt('Send')
  const look = busy ? 'busy' : ready ? 'ready' : 'idle'
  const place = { layout: 'position', layoutDependency: open, transition: SPRING } as const

  return (
    <MotionConfig reducedMotion="user">
      <form
        className="ai-cp" data-open={open || undefined}
        onPointerEnter={(e) => setOver(e.pointerType === 'mouse')} onPointerLeave={() => setOver(false)}
        onSubmit={(e) => { e.preventDefault(); send() }}
        onFocus={() => setInside(true)}
        onBlur={(e) => {
          // not when the whole window loses focus (another application, the file dialog): the field has it again on return
          if (document.hasFocus() && !e.currentTarget.contains(e.relatedTarget)) setInside(false)
        }}
        onDragOver={(e) => {
          if (!e.dataTransfer.types.includes('Files')) return
          e.preventDefault() // also when locked: the browser would otherwise open the file in place of the app
          e.dataTransfer.dropEffect = locked ? 'none' : 'copy'
          setDropping(!locked)
        }}
        onDragLeave={(e) => { if (!e.currentTarget.contains(e.relatedTarget as Node | null)) setDropping(false) }}
        onDrop={(e) => {
          if (!e.dataTransfer.types.includes('Files')) return
          e.preventDefault()
          setDropping(false)
          if (locked) return
          add([...e.dataTransfer.files])
          field.current?.focus()
        }}
      >
        {/* what was just sent drifts up and away */}
        <AnimatePresence>
          {sent && (
            <motion.p
              key={sent.id} className="ai-cp-sent" aria-hidden dir="auto"
              initial={{ opacity: 1, y: 0, filter: 'blur(0px)' }} animate={{ opacity: 0, y: -80, filter: 'blur(6px)' }}
              transition={{ ...ROLL, duration: 0.9 }} onAnimationComplete={() => setSent(undefined)}
            >{sent.text}</motion.p>
          )}
        </AnimatePresence>

        <div className="ai-cp-pill">
        <PixelHalo level={locked ? 0.3 : open ? 1 : 0.55} burst={sent?.id ?? 0} />
        <motion.div
          className="ai-cp-box" style={{ height }} data-locked={locked || undefined} data-drop={dropping || undefined}
          // Pressing a control does not take the focus from the field, and pressing anywhere else in the box gives it the focus.
          onMouseDown={(e) => {
            if (e.target === field.current) return
            e.preventDefault()
            if (!(e.target as Element).closest('button')) field.current?.focus()
          }}
        >
          <div className="ai-cp-in" ref={inner}>
            <AnimatePresence initial={false}>
              {!locked && files.length > 0 && (
                <motion.ul
                  className="ai-cp-files" aria-label={gt('Attached files')}
                  initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0, transition: { duration: 0.1 } }}
                >
                  <AnimatePresence initial={false} mode="popLayout">
                    {files.map((a) => (
                      <motion.li
                        key={a.id} layout="position" layoutDependency={files}
                        initial={{ opacity: 0, scale: 0.85, filter: 'blur(4px)' }} animate={{ opacity: 1, scale: 1, filter: 'blur(0px)' }}
                        exit={{ opacity: 0, scale: 0.85, filter: 'blur(4px)' }} transition={POP}
                      >
                        {isPhoto(a.file) ? <Thumb file={a.file} /> : <span className="ai-cp-thumb"><Icon name="doc" size={17} /></span>}
                        <span className="ai-cp-file"><span dir="auto" title={a.file.name}>{a.file.name}</span><small>{size(a.file.size)}</small></span>
                        <button
                          type="button" className="icon-btn" aria-label={gt('Remove {name}', { name: a.file.name })} title={gt('Remove')}
                          onClick={() => { setFiles(files.filter((f) => f !== a)); setNote(undefined); field.current?.focus() }}
                        ><Icon name="close" size={14} /></button>
                      </motion.li>
                    ))}
                  </AnimatePresence>
                </motion.ul>
              )}
            </AnimatePresence>

            {/* The same elements in both shapes: only the grid changes, so the field never loses the focus. */}
            <div className="ai-cp-grid">
              <motion.div className="ai-cp-field" {...place}>
                <textarea
                  ref={field} rows={1} value={text} disabled={locked} dir="auto"
                  aria-label={gt('Message to the assistant')} placeholder={prompt}
                  onChange={(e) => { setText(e.target.value); if (note?.about !== 'files') setNote(undefined) }}
                  onKeyDown={onKeyDown}
                  onPaste={(e) => {
                    // a copied table carries text and a picture of itself: the text is what was meant
                    if (!e.clipboardData.files.length || e.clipboardData.types.includes('text/plain')) return
                    e.preventDefault()
                    add([...e.clipboardData.files])
                  }}
                />
                {!text && !locked && (
                  <div className="ai-cp-line" aria-hidden>
                    <AnimatePresence mode="popLayout" initial={false}>
                      <motion.span
                        key={line} initial={{ y: 16, opacity: 0, filter: 'blur(6px)' }} animate={{ y: 0, opacity: 1, filter: 'blur(0px)' }}
                        exit={{ y: -16, opacity: 0, filter: 'blur(6px)' }} transition={ROLL}
                      >{line}</motion.span>
                    </AnimatePresence>
                  </div>
                )}
                {/* always in the page, filled when needed: a region that appears already filled is not reliably announced */}
                <p className="ai-cp-lock" role="status">{locked && <><Icon name="lock" size={16} /><span>{gt('Answer the request above first.')}</span></>}</p>
              </motion.div>

              <div className="ai-cp-note" role="status">{said}</div>

              <motion.div className="ai-cp-add" {...place}>
                <button type="button" className="ai-cp-round" disabled={locked} aria-label={gt('Add files')} title={gt('Add files')} onClick={() => picker.current?.click()}>
                  <Icon name="plus" size={20} weight="bold" />
                </button>
              </motion.div>
              <input
                ref={picker} type="file" hidden multiple accept={FILES.accept}
                onChange={(e) => {
                  add([...(e.target.files ?? [])])
                  e.target.value = '' // the same file can be picked again after it was removed
                  field.current?.focus()
                }}
              />

              {/* always there; while the bar is closed it is hidden and out of the grid */}
              <motion.div
                className="ai-cp-mode" layout="position" layoutDependency={open} inert={!open} initial={false}
                animate={open ? { opacity: 1, x: 0, filter: 'blur(0px)' } : { opacity: 0, x: -6, filter: 'blur(4px)' }}
                transition={open ? { ...ROLL, duration: 0.35, delay: 0.08 } : { duration: 0.1 }}
              >
                <ModePicker mode={mode} onMode={setMode} onOpen={setMenu} onPicked={() => field.current?.focus()} />
              </motion.div>

              <motion.div className="ai-cp-go" {...place}>
                <button
                  type="submit" className="ai-cp-round" data-look={look}
                  disabled={locked} aria-disabled={!ready} aria-label={sendLabel} title={sendLabel}
                >
                  {/* always the arrow (Malek); it wakes up with a small spring when there is something to send */}
                  <motion.span initial={false} animate={ready ? { opacity: 1, scale: 1 } : { opacity: 0.55, scale: 0.86 }} transition={{ ...POP, stiffness: 520, damping: 28 }}>
                    <Icon name="arrowRight" size={20} weight="bold" />
                  </motion.span>
                </button>
              </motion.div>
            </div>
          </div>
          {dropping && <p className="ai-cp-drop"><Icon name="upload" />{gt('Drop the files here')}</p>}
        </motion.div>
        </div>
      </form>
    </MotionConfig>
  )
}

function Thumb({ file }: { file: File }) {
  const [url, setUrl] = useState<string>()
  useEffect(() => {
    const u = URL.createObjectURL(file)
    setUrl(u)
    return () => URL.revokeObjectURL(u)
  }, [file])
  return <span className="ai-cp-thumb">{url && <img src={url} alt="" />}</span>
}
