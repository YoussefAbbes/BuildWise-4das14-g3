// Auto or Manual: a button that shows the choice and opens a small list upward. A listbox, so the arrows only look around
// and nothing changes before Enter, Space or a click.
import { useId, useRef, useState, type KeyboardEvent } from 'react'
import { motion } from 'motion/react'
import { Icon } from '@/screens/Icons'
import type { Mode } from '../contract'
import { useGT } from '../i18n'

const KEY = 'bw-assistant-mode'
/** The last choice. Storage can be blocked: then it is auto every time. */
export function storedMode(): Mode {
  try { return localStorage.getItem(KEY) === 'manual' ? 'manual' : 'auto' } catch { return 'auto' }
}

export function ModePicker({ mode, onMode, onOpen, onPicked }: { mode: Mode; onMode: (m: Mode) => void; onOpen: (open: boolean) => void; onPicked: () => void }) {
  const gt = useGT(), id = useId()
  const button = useRef<HTMLButtonElement>(null), list = useRef<HTMLDivElement>(null)
  const [open, setOpen] = useState(false)
  const modes: { id: Mode; name: string; note: string; label: string }[] = [
    { id: 'auto', name: gt('Auto'), note: gt('Small changes run without asking.'), label: gt('Mode: Auto') },
    { id: 'manual', name: gt('Manual'), note: gt('Nothing changes before you approve the plan.'), label: gt('Mode: Manual') },
  ]
  const now = modes.find((m) => m.id === mode)!

  const choose = (m: Mode, then: () => void) => {
    onMode(m)
    try { localStorage.setItem(KEY, m) } catch { /* remembered for this visit only */ }
    list.current!.hidePopover()
    then()
  }
  const back = () => button.current!.focus()
  const onKeyDown = (e: KeyboardEvent) => {
    const items = [...list.current!.querySelectorAll('button')], at = items.indexOf(e.target as HTMLButtonElement)
    const to = { ArrowDown: at + 1, ArrowUp: at - 1, Home: 0, End: items.length - 1 }[e.key]
    if (to !== undefined) items[(to + items.length) % items.length].focus()
    else if (e.key === 'Enter' || e.key === ' ') choose(modes[at].id, back)
    else if (e.key === 'Escape' || e.key === 'Tab') { list.current!.hidePopover(); back() }
    else return
    e.stopPropagation() // Escape closes this list only, not the assistant around it
    if (e.key !== 'Tab') e.preventDefault() // Tab goes on from the button
  }
  return (
    <>
      <button ref={button} type="button" className="ai-cp-pick" popoverTarget={id} aria-haspopup="listbox" aria-expanded={open} aria-controls={id} aria-label={now.label}>
        {now.name}
        <motion.svg animate={{ rotate: open ? 180 : 0 }} transition={{ type: 'spring', stiffness: 500, damping: 30 }} viewBox="0 0 24 24" width="12" height="12" aria-hidden>
          <path d="m6 15 6-6 6 6" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
        </motion.svg>
      </button>
      <div
        ref={list} id={id} popover="auto" className="ai-cp-list" role="listbox" aria-label={gt('How changes are made')} onKeyDown={onKeyDown}
        onToggle={(e) => {
          const is = e.newState === 'open'
          setOpen(is)
          onOpen(is)
          if (is) list.current!.querySelector<HTMLElement>('[aria-selected="true"]')?.focus()
        }}
      >
        {modes.map((m) => (
          <button key={m.id} type="button" role="option" tabIndex={-1} aria-selected={m.id === mode} onClick={() => choose(m.id, onPicked)}>
            <strong>{m.name}</strong>{m.id === mode && <Icon name="check" size={16} weight="bold" />}<small>{m.note}</small>
          </button>
        ))}
      </div>
    </>
  )
}
