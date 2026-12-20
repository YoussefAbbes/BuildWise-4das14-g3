// Le fondu en pixels du panneau de connexion, au survol du menu : la couleur glisse de gauche à droite et s'arrête avant le bout, son front
// se défait en carrés qui dérivent. Les deux fonctions (pied incliné, carré pris ou non) viennent du panneau lui-même.
// Un seul canevas pour tout le conteneur : il se place sous le texte (z-index) et dessine la ligne survolée, plus celles qui se retirent.
import { useEffect, useRef } from 'react'
import { lift, taken } from './dissolve-math'
import { prefersReducedMotion } from '@/components/ui/px-select-utils/motion'

const BAND = 62, SLANT = 16, SQUARE = 3.5

/** À poser dans un parent positionné. `selector` : les lignes qui se remplissent ; `--sweep` et `--sweep-a` donnent couleur et opacité. */
export function Dissolve({ selector, reach }: { selector: string; reach: number }) {
  const ref = useRef<HTMLCanvasElement>(null)
  useEffect(() => {
    const cv = ref.current!, host = cv.parentElement!, g = cv.getContext('2d')!
    const rows = new Map<HTMLElement, { p: number; to: number }>(), still = prefersReducedMotion()
    let raf = 0, last = 0, drawn = 0, over: HTMLElement | null = null

    const draw = (time: number) => {
      const box = host.getBoundingClientRect(), dpr = Math.min(devicePixelRatio || 1, 2)
      const W = Math.round(box.width * dpr), H = Math.round(box.height * dpr)
      if (cv.width !== W || cv.height !== H) { cv.width = W; cv.height = H } else g.clearRect(0, 0, W, H)
      const s = Math.max(2, Math.round(SQUARE * dpr))
      for (const [el, row] of rows) {
        const r = el.getBoundingClientRect(), cs = getComputedStyle(el), clip = el.closest('.side-scroll')?.getBoundingClientRect() ?? box
        const x = Math.round((r.left - box.left) * dpr), y = Math.round((r.top - box.top) * dpr), w = Math.round(r.width * dpr), h = Math.round(r.height * dpr)
        const front = row.p * w, band = Math.min(BAND * dpr, w * 0.45), slant = Math.min(SLANT * dpr, w * 0.12) // barre pliée : le fondu rétrécit avec la ligne
        g.save()
        g.beginPath(); g.rect(0, (clip.top - box.top) * dpr, W, clip.height * dpr); g.clip()
        g.beginPath(); g.roundRect(x, y, w, h, parseFloat(cs.borderRadius) * dpr || 0); g.clip()
        g.fillStyle = cs.getPropertyValue('--sweep'); g.globalAlpha = Number(cs.getPropertyValue('--sweep-a')) || 0.25
        for (let j = 0; j * s < h; j++) {
          const foot = front - band - slant * (1 - lift((j + 0.5) / (h / s), time)), solid = Math.max(0, Math.round(foot / s))
          if (solid) g.fillRect(x, y + j * s, solid * s, s)
          for (let i = solid; i * s < front; i++) if (taken(j, i, ((i + 0.5) * s - foot) / band, time)) g.fillRect(x + i * s, y + j * s, s, s)
        }
        g.restore()
      }
    }
    const frame = (now: number) => {
      const dt = Math.min(0.2, (now - last) / 1000)
      let moving = false
      last = now
      for (const [el, row] of rows) {
        if (!el.isConnected) { rows.delete(el); continue }
        row.p = still || Math.abs(row.to - row.p) < 0.004 ? row.to : row.p + (row.to - row.p) * (1 - Math.exp(-dt * (row.to > row.p ? 7 : 9)))
        if (row.p !== row.to) moving = true
        else if (!row.to) rows.delete(el)
      }
      // en mouvement : chaque image ; au repos, le front dérive à 12 images par seconde comme sur le panneau
      if (moving || !rows.size || now - drawn > 80) { draw(still ? 0 : now / 1000); drawn = now }
      raf = rows.size && !(still && !moving) ? requestAnimationFrame(frame) : 0
    }
    const aim = (el: HTMLElement, to: number) => {
      rows.set(el, { p: rows.get(el)?.p ?? 0, to })
      if (!raf) { last = performance.now(); raf = requestAnimationFrame(frame) }
    }
    const hover = (el: HTMLElement | null) => {
      if (el === over) return
      if (over) aim(over, 0)
      over = el
      if (el) aim(el, reach)
    }
    const onOver = (e: PointerEvent) => { if (e.pointerType !== 'touch') hover((e.target as Element).closest<HTMLElement>(selector)) }
    const onLeave = () => hover(null)
    host.addEventListener('pointerover', onOver); host.addEventListener('pointerleave', onLeave)
    return () => { cancelAnimationFrame(raf); host.removeEventListener('pointerover', onOver); host.removeEventListener('pointerleave', onLeave) }
  }, [selector, reach])
  return <canvas ref={ref} className="dissolve" aria-hidden="true" />
}
