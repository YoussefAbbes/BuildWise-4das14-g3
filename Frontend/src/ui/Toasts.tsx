import { useContext, useLayoutEffect, useRef } from 'react'
import { CheckIcon } from '@phosphor-icons/react/dist/icons/Check'
import { WarningIcon } from '@phosphor-icons/react/dist/icons/Warning'
import { XIcon } from '@phosphor-icons/react/dist/icons/X'
import { IconWeightContext } from '../screens/icon-context'
import { useOverlays } from '../mock/store'

export function Toasts() {
  const { toasts, dismiss } = useOverlays()
  const weight = useContext(IconWeightContext)
  // devant un panneau ouvert, les messages passent dans la même couche du navigateur, au-dessus de lui
  const box = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const el = box.current
    if (!el) return
    el.popover = null
    if (toasts.length && document.querySelector('dialog:modal')) { el.popover = 'manual'; el.showPopover() }
  }, [toasts])
  return (
    <div ref={box} className="toasts" role="status" aria-live="polite">
      {toasts.map((t) => (
        <p key={t.id} className={t.error ? 'toast toast-error' : 'toast'}>
          {t.error
            ? <WarningIcon className="icon" size={16} weight="fill" aria-hidden="true" focusable="false" />
            : <CheckIcon className="icon" size={16} weight={weight} aria-hidden="true" focusable="false" />}
          {t.text}
          {t.error && (
            <button type="button" className="icon-btn" aria-label="Fermer le message" onClick={() => dismiss(t.id)}>
              <XIcon className="icon" size={15} weight={weight} aria-hidden="true" focusable="false" />
            </button>
          )}
        </p>
      ))}
    </div>
  )
}
