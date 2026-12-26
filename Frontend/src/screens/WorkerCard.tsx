// Carte d'un ouvrier : au recto sa note, sa médaille et le pentagone des cinq critères ; au verso ses derniers avis.
// Le métal est tramé comme les graphiques (ui/dither). Les couleurs de la carte sont les mêmes en clair et en sombre.
import { useEffect, useRef, useState, type PointerEvent } from 'react'
import { flushSync } from 'react-dom'
import { count, criteria, frDate, medalOf, reviewNote, reviews, skillLabel, taskById, teamCriteria, workerCriteria, type Medal, type Worker } from '../mock/data'
import { Btn, EmptyState, Stars } from '../ui/kit'
import { mask, Radar } from '../ui/dither'
import './worker-card.css'

const medalLabel: Record<Medal, string> = { gold: 'Or', silver: 'Argent', bronze: 'Bronze' }
const SHOWN = 4
/** Le métal se défait vers le bas : cinq bandes de trame, de presque pleine à presque vide. */
const Foil = () => <div className="wcard-foil" aria-hidden="true">{[14, 11, 8, 5, 2].map((n) => <i key={n} style={mask(n)} />)}</div>

export function WorkerCard({ worker: w }: { worker: Worker }) {
  const [back, setBack] = useState(false), card = useRef<HTMLDivElement>(null)
  const own = workerCriteria(w.id), medal = medalOf(w)
  const mine = reviews.filter((r) => r.workerId === w.id).sort((a, b) => b.date.localeCompare(a.date))
  // la note vient de changer sous les yeux de l'utilisateur : un reflet traverse le métal
  const now = `${w.id} ${w.score} ${w.reviews}`, before = useRef(now), [fresh, setFresh] = useState(0)
  useEffect(() => { if (before.current !== now && before.current.startsWith(w.id)) setFresh((n) => n + 1); before.current = now }, [now, w.id])
  const skills = w.skills.map((s) => skillLabel[s]).join(' · ')

  // la face cachée ne prend plus le focus : il passe au bouton de l'autre face
  const turn = (to: boolean) => {
    flushSync(() => setBack(to))
    card.current?.querySelector<HTMLElement>('.wcard-face:not([inert]) > .b')?.focus({ preventScroll: true })
  }
  // la carte s'incline vers la souris ; au doigt ou avec les animations réduites, elle reste à plat (voir le CSS)
  const tilt = (e: PointerEvent<HTMLDivElement>) => {
    if (e.pointerType !== 'mouse') return
    const box = e.currentTarget.getBoundingClientRect(), x = (e.clientX - box.left) / box.width, y = (e.clientY - box.top) / box.height
    e.currentTarget.style.setProperty('--tx', (x - 0.5).toFixed(3))
    e.currentTarget.style.setProperty('--ty', (y - 0.5).toFixed(3))
  }
  const flat = (e: PointerEvent<HTMLDivElement>) => { e.currentTarget.style.removeProperty('--tx'); e.currentTarget.style.removeProperty('--ty') }

  return (
    <div ref={card} className="wcard" data-medal={medal ?? 'none'} data-back={back || undefined} onPointerMove={tilt} onPointerLeave={flat}>
      <div className="wcard-turn">
        <article className="wcard-face" inert={back} aria-label={`Carte de ${w.fullName}`}>
          <header className="wcard-top">
            {fresh > 0 && <span key={fresh} className="wcard-fresh" aria-hidden="true" />}
            <p className="wcard-score">{w.reviews ? w.score.toLocaleString('fr-FR', { minimumFractionDigits: 1 }) : '—'}{w.reviews > 0 && <span className="sr-only"> sur 5</span>}</p>
            <p className="wcard-medal">{medal && <strong>{medalLabel[medal]}</strong>}<span>{w.reviews ? count(w.reviews, 'avis') : 'Pas encore noté'}</span></p>
            <Foil />
          </header>
          <div className="wcard-id"><h3>{w.fullName}</h3>{skills && <p>{skills}</p>}</div>
          {own
            ? <Radar key={w.id} axes={criteria} values={own} compare={teamCriteria()} compareLabel="Moyenne de l’équipe" />
            : <EmptyState text="Aucun avis pour le moment : les cinq critères apparaîtront ici." />}
          {mine.length > 0 && <Btn onClick={() => turn(true)}>Lire ses avis</Btn>}
        </article>
        <article className="wcard-face wcard-back" inert={!back} aria-label={`Avis sur ${w.fullName}`}>
          <div className="wcard-id"><h3>{w.fullName}</h3><p>{mine.length > SHOWN ? `Ses ${SHOWN} derniers avis` : 'Ses avis'}</p></div>
          <ul className="wcard-reviews">
            {mine.slice(0, SHOWN).map((r) => (
              <li key={r.id}>
                <p><strong>{taskById(r.taskId).name}</strong><Stars value={reviewNote(r)} /></p>
                {r.comment && <p className="wcard-text">{r.comment}</p>}
                <small>{frDate(r.date)}</small>
              </li>
            ))}
          </ul>
          <p className="wcard-rule">Or : 4,5 et plus, avec au moins 3 avis. Argent : 4 et plus. Bronze : 3 et plus.</p>
          <Btn onClick={() => turn(false)}>Voir la carte</Btn>
        </article>
      </div>
    </div>
  )
}
