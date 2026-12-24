import { useEffect, useId, useRef } from 'react'
import { useOverlays } from '../mock/store'

/**
 * Question de confirmation posée par `ask()` (store) : une seule pour l'application. Dialog natif (focus retenu, page inerte, Échap) ;
 * le bouton sûr a le focus, et fermer sans choisir (Échap, clic à côté) vaut « non ».
 */
export function ConfirmDialog() {
  const { question } = useOverlays()
  const ref = useRef<HTMLDialogElement>(null), id = useId()
  useEffect(() => { const d = ref.current; if (question && d && !d.open) { d.showModal(); d.querySelector<HTMLElement>('button[value="no"]')?.focus() } }, [question])
  const closed = () => { const d = ref.current!, yes = d.returnValue === 'yes'; d.returnValue = ''; question?.answer(yes) }
  return (
    <dialog ref={ref} className="confirm" aria-labelledby={id} onClose={closed} {...({ closedby: 'any' } as object)}>
      {question && (
        <form method="dialog">
          <h1 id={id}>{question.text}</h1>
          <div className="form-foot">
            <button value="no" className="b b-outline">Annuler</button>
            <button value="yes" className="b b-danger">{question.yes}</button>
          </div>
        </form>
      )}
    </dialog>
  )
}
