// Tableau kanban des tâches (v4, demande de l'équipe). Geste d'après « Kanban Board » de 21st.dev (uvain) : la carte se soulève, suit le
// pointeur, et sa place s'ouvre dans la colonne visée. Réécrit sans framer-motion ni lucide : ici seul le statut change (pas l'ordre),
// et le glissement des cartes vient des View Transitions du navigateur (sans elles, la carte change simplement de colonne).
// Au doigt et au clavier : le menu « Déplacer » de chaque carte (popover natif).
import { useEffect, useId, useRef, useState, type PointerEvent as RPointerEvent } from 'react'
import { flushSync } from 'react-dom'
import { diffDays } from '../mock/dates'
import { phaseName, projectById, reviews, shortDate, taskStatusLabel, TODAY, workerById, type Task, type TaskStatus } from '../mock/data'
import { AvatarStack, Data } from '../ui/kit'
import { Blocks, late } from './common'
import { Icon } from './Icons'

const order: TaskStatus[] = ['TODO', 'IN_PROGRESS', 'BLOCKED', 'DONE']
const columnLabel: Record<TaskStatus, string> = { TODO: 'À faire', IN_PROGRESS: 'En cours', BLOCKED: 'Bloquées', DONE: 'Terminées' }

interface Drag { id: string; from: TaskStatus; width: number; height: number; dx: number; dy: number; x: number; y: number }

export function Kanban({ rows, canMove, canOpen, onMove }: { rows: Task[]; canMove: boolean; canOpen: boolean; onMove: (t: Task, to: TaskStatus) => void }) {
  const [drag, setDrag] = useState<Drag | null>(null)
  const [over, setOver] = useState<TaskStatus | null>(null)
  const cols = useRef(new Map<TaskStatus, HTMLElement>())
  const ghost = useRef<HTMLDivElement>(null)
  const overRef = useRef<TaskStatus | null>(null)
  const justDragged = useRef(false)
  const [placed, setPlaced] = useState<string[]>([]) // dernières cartes déplacées : elles restent en haut de leur colonne, là où la place s'est ouverte

  const animate = (run: () => void) => {
    if (document.startViewTransition && !matchMedia('(prefers-reduced-motion: reduce)').matches) document.startViewTransition(() => flushSync(run))
    else run()
  }
  const put = (t: Task, to: TaskStatus) => { if (t.status !== to) { setPlaced((p) => [t.id, ...p.filter((id) => id !== t.id)]); onMove(t, to) } }
  const move = (t: Task, to: TaskStatus) => animate(() => put(t, to))

  // Appui : on attend 6 px avant de soulever la carte, pour qu'un clic ouvre toujours la fiche. Souris et stylet seulement.
  function press(e: RPointerEvent<HTMLElement>, t: Task) {
    if (!canMove || e.button !== 0 || e.pointerType === 'touch' || (e.target as Element).closest('.kb-move, .kb-menu')) return
    const card = e.currentTarget, r = card.getBoundingClientRect(), sx = e.clientX, sy = e.clientY
    let lifted = false
    const moveTo = (ev: PointerEvent) => {
      if (!lifted) {
        if (Math.hypot(ev.clientX - sx, ev.clientY - sy) < 6) return
        lifted = true
        overRef.current = t.status
        setOver(t.status)
        setDrag({ id: t.id, from: t.status, width: r.width, height: r.height, dx: sx - r.left, dy: sy - r.top, x: ev.clientX, y: ev.clientY })
      }
      ghost.current?.style.setProperty('translate', `${ev.clientX - (sx - r.left)}px ${ev.clientY - (sy - r.top)}px`)
      const hit = [...cols.current].find(([, el]) => { const b = el.getBoundingClientRect(); return ev.clientX >= b.left && ev.clientX <= b.right })?.[0] ?? null
      if (hit !== overRef.current) { overRef.current = hit; setOver(hit) }
    }
    const end = (drop: boolean) => {
      removeEventListener('pointermove', moveTo); removeEventListener('pointerup', up); removeEventListener('pointercancel', cancel); removeEventListener('keydown', esc)
      if (!lifted) return
      justDragged.current = true
      setTimeout(() => { justDragged.current = false }, 0) // le clic qui suit le relâché ne doit pas ouvrir la fiche
      const to = overRef.current
      // tout change dans la même étape : le navigateur part de la carte sous le pointeur, jamais de sa place d'origine
      animate(() => { setDrag(null); setOver(null); if (drop && to) put(t, to) })
    }
    const up = () => end(true), cancel = () => end(false), esc = (ev: KeyboardEvent) => { if (ev.key === 'Escape') end(false) }
    addEventListener('pointermove', moveTo); addEventListener('pointerup', up); addEventListener('pointercancel', cancel); addEventListener('keydown', esc)
  }

  const dragged = drag && rows.find((t) => t.id === drag.id)
  return (
    <Data rows={6} empty="Aucune tâche pour le moment.">
      <div className="kb" data-dragging={drag ? '' : undefined}>
        {order.map((s) => {
          const rank = (t: Task) => { const i = placed.indexOf(t.id); return i < 0 ? placed.length : i }
          const list = rows.filter((t) => t.status === s).sort((a, b) => rank(a) - rank(b))
          return (
            <section key={s} className={`kb-col kb-${s}`} data-over={drag && over === s && drag.from !== s ? '' : undefined} aria-label={`${columnLabel[s]}, ${list.length} tâche${list.length > 1 ? 's' : ''}`} ref={(el) => { if (el) cols.current.set(s, el); else cols.current.delete(s) }}>
              <header className="kb-head"><h2>{columnLabel[s]}</h2><span className="kb-count">{list.length}</span></header>
              <ul className="kb-list">
                {drag && over === s && drag.from !== s && <li className="kb-slot" style={{ height: drag.height }} aria-hidden="true" />}
                {list.map((t) => (
                  <li
                    key={t.id} className="kb-card" data-lifted={drag?.id === t.id ? '' : undefined} style={{ viewTransitionName: drag?.id === t.id ? 'none' : `kb-${t.id}` }}
                    onPointerDown={(e) => press(e, t)} onClickCapture={(e) => { if (justDragged.current) { e.preventDefault(); e.stopPropagation() } }}
                  >
                    <Card t={t} canOpen={canOpen} menu={canMove ? (to) => move(t, to) : undefined} />
                  </li>
                ))}
                {list.length === 0 && !(drag && over === s) && <li className="kb-none">Aucune tâche</li>}
              </ul>
            </section>
          )
        })}
      </div>
      {drag && dragged && (
        <div ref={ghost} className="kb-card kb-ghost" style={{ width: drag.width, viewTransitionName: `kb-${drag.id}`, translate: `${drag.x - drag.dx}px ${drag.y - drag.dy}px` }} aria-hidden="true"><Card t={dragged} /></div>
      )}
    </Data>
  )
}

function Card({ t, canOpen, menu }: { t: Task; canOpen?: boolean; menu?: (to: TaskStatus) => void }) {
  const p = projectById(t.projectId)
  const toReview = t.status === 'DONE' && !reviews.some((r) => r.taskId === t.id)
  const going = t.status === 'IN_PROGRESS' || t.status === 'BLOCKED'
  return (
    <>
      <div className="kb-tags">
        <span className="kb-site" title={p.name}>{p.short}</span>
        {late(t) && <span className="tag-late">{diffDays(t.due, TODAY)} j de retard</span>}
        {toReview && <span className="tag-todo">À évaluer</span>}
        {menu && <MoveMenu t={t} onPick={menu} />}
      </div>
      <h3>{canOpen ? <a href={`#/taches/${t.id}`} draggable={false}>{t.name}</a> : t.name}</h3>
      <p className="kb-phase">{phaseName(t.phaseId)}</p>
      {t.status === 'BLOCKED' && t.notes[0] && <p className="kb-why"><Icon name="warning" size={15} weight="fill" />{t.notes[0].replace(/^Bloquée : (.)/, (_, c: string) => c.toUpperCase())}</p>}
      {going && <Blocks value={t.progress} label={`Avancement ${t.progress} %`} />}
      <p className="kb-foot">
        <span className="kb-dates"><Icon name="calendar" size={15} />{t.status === 'DONE' ? `Échéance le ${shortDate(t.due)}` : t.start === t.due ? `Fin le ${shortDate(t.due)}` : `${shortDate(t.start)} → ${shortDate(t.due)}`}</span>
        {t.workers.length > 0 ? <AvatarStack names={t.workers.map((w) => workerById(w).fullName)} /> : <span className="muted small">Personne</span>}
      </p>
    </>
  )
}

// Menu de la carte : popover natif (Échap, clic dehors, retour du focus). Placé par l'ancre implicite du bouton ; sans ancrage CSS, il
// s'ouvre au centre de l'écran (position par défaut du navigateur).
function MoveMenu({ t, onPick }: { t: Task; onPick: (to: TaskStatus) => void }) {
  const id = `kb-menu-${useId().replace(/:/g, '')}`
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => () => ref.current?.hidePopover?.(), [])
  return (
    <>
      <button type="button" className="icon-btn kb-move" popoverTarget={id} aria-label={`Déplacer « ${t.name} »`} title="Déplacer"><Icon name="kebab" size={18} weight="bold" /></button>
      <div ref={ref} id={id} popover="auto" className="kb-menu" role="group" aria-label="Déplacer vers">
        <p>Déplacer vers</p>
        {order.filter((s) => s !== t.status).map((s) => (
          <button key={s} type="button" onClick={() => { ref.current?.hidePopover(); onPick(s) }}><i className={`kb-dot kb-${s}`} aria-hidden="true" />{taskStatusLabel[s]}</button>
        ))}
      </div>
    </>
  )
}
