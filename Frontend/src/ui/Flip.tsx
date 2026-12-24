// Survol des cartes (v5.1) : la carte passe à la couleur opposée de la palette. Blanc → bleu, bleu → orange, orange → blanc.
// Le contenu existe une seconde fois dans les couleurs inversées, posé par-dessus et découpé par les pixels du panneau de connexion :
// texte, icônes et barres changent donc exactement là où les pixels passent. Le front monte vers le curseur et se bombe sous lui.
// v5.2 : sur une carte il s'arrête vers 55 à 60 % de la hauteur, juste sous le grand chiffre ; sur un bouton d'une ligne il couvre tout.
import { useEffect, useRef, type ReactNode } from 'react'
import { lift, taken } from './dissolve-math'
import { prefersReducedMotion } from '@/components/ui/px-select-utils/motion'

/** À poser en dernier enfant d'un élément positionné, avec le même contenu que lui. Couleurs : `.flip-*` dans v4.css. */
export function Flip({ to, children, intro }: { to: 'blue' | 'orange' | 'white'; children: ReactNode; intro?: number /* vague d'arrivée, rang de la carte */ }) {
  const ref = useRef<HTMLDivElement>(null)
  useEffect(() => {
    const el = ref.current!, host = el.parentElement!, still = prefersReducedMotion()
    const now = { p: 0, x: 0.5, y: 0.5 }, aim = { p: 0, x: 0.5, y: 0.5 }
    let raf = 0, last = 0, drawn = 0, stop = 0.56
    const timers: number[] = []

    const draw = (time: number) => {
      el.style.visibility = now.p > 0 ? 'visible' : ''
      if (!now.p) return
      const W = el.offsetWidth, H = el.offsetHeight, dpr = devicePixelRatio || 1
      const s = Math.round((H < 70 ? 3.5 : 5) * dpr) / dpr, band = H < 70 ? H * 0.5 : 20, cols = Math.ceil(W / s)
      let d = ''
      for (let j = 0; j < cols; j++) {
        const x = (j + 0.5) / cols, near = Math.exp(-(((x - now.x) / 0.2) ** 2))
        const top = now.p * (H < 70 ? 1.2 * (H + band) : (stop + 0.035 * near - 0.015 * now.y) * H), foot = top - band - 0.35 * band * (1 - lift(x, time))
        let i = Math.max(0, Math.round(foot / s)), from = 0
        // une colonne = des suites de carrés ; 0,4 px de recouvrement pour qu'aucun joint ne se voie à 125 ou 150 %
        const run = (end: number) => { if (end > from) d += `M${(j * s).toFixed(2)} ${(H - from * s).toFixed(2)}v${(-(end - from) * s).toFixed(2)}h${(s + 0.4).toFixed(2)}v${((end - from) * s).toFixed(2)}z` }
        for (; i * s < Math.min(top, H + s); i++) if (!taken(j, i, ((i + 0.5) * s - foot) / band, time)) { run(i); from = i + 1 }
        run(i)
      }
      el.style.clipPath = d ? `path("${d}")` : 'inset(50%)'
    }
    const frame = (t: number) => {
      const dt = Math.min(0.2, (t - last) / 1000), ease = (k: number) => 1 - Math.exp(-dt * k)
      last = t
      now.p = still || Math.abs(aim.p - now.p) < 0.004 ? aim.p : now.p + (aim.p - now.p) * ease(aim.p > now.p ? 6 : 8)
      now.x += (aim.x - now.x) * ease(7); now.y += (aim.y - now.y) * ease(7)
      const moving = now.p !== aim.p || Math.abs(aim.x - now.x) + Math.abs(aim.y - now.y) > 0.004
      // en mouvement : chaque image ; curseur immobile : le front dérive à 12 images par seconde
      if (moving || t - drawn > 80) { draw(still ? 0 : t / 1000); drawn = t }
      raf = now.p || aim.p ? (still && !moving ? 0 : requestAnimationFrame(frame)) : 0
    }
    const go = (p: number) => {
      // le front se pose dans le vide sous le grand chiffre (indicateurs) ou sous la ville (chantiers) : aucun texte n'est coupé au repos
      const big = el.querySelector<HTMLElement>('dd, strong + span')
      if (p && !now.p) stop = Math.min(0.58, big ? 1 - (big.offsetTop + big.offsetHeight - 3) / el.offsetHeight : 0.58)
      aim.p = p; if (!raf) { last = performance.now(); raf = requestAnimationFrame(frame) }
    }
    const follow = (e: PointerEvent) => {
      if (e.pointerType === 'touch') return
      const r = host.getBoundingClientRect()
      if (!still) { aim.x = (e.clientX - r.left) / r.width; aim.y = (e.clientY - r.top) / r.height }
      if (!now.p) { now.x = aim.x; now.y = aim.y } // les pixels naissent sous le curseur, pas au milieu
      go(1)
    }
    const leave = () => go(0)
    host.addEventListener('pointermove', follow); host.addEventListener('pointerenter', follow); host.addEventListener('pointerleave', leave)
    let seen: IntersectionObserver | undefined
    if (intro !== undefined && !still) {
      seen = new IntersectionObserver(([e]) => {
        if (!e.isIntersecting) return
        seen!.disconnect()
        timers.push(window.setTimeout(() => { if (!aim.p) go(0.55) }, 120 * intro), window.setTimeout(() => { if (aim.p < 1) go(0) }, 120 * intro + 480))
      })
      seen.observe(host)
    }
    return () => {
      cancelAnimationFrame(raf); timers.forEach(clearTimeout); seen?.disconnect()
      host.removeEventListener('pointermove', follow); host.removeEventListener('pointerenter', follow); host.removeEventListener('pointerleave', leave)
    }
  }, [intro])
  return <div ref={ref} className={`flip flip-${to}`} aria-hidden="true">{children}</div>
}
