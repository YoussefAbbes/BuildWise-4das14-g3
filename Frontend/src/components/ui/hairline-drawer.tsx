// Classeur à trois tiroirs, vide (21st.dev « hairline drawer », paquet @lucasmarkes/hairline, MIT) : le tiroir à hauteur du curseur s'ouvre.
// Notre ajout : la figure d'origine reste dans la page (elle gère le curseur et le mouvement) mais invisible ; un petit canvas la redessine
// carré par carré, et le tiroir ouvert prend la trame orange des graphiques.
import { useEffect, useRef } from 'react'
import { Drawer as HairlineDrawer } from '@lucasmarkes/hairline/react'
import { useMock } from '../../mock/store'

const CELL = 2, W = 124, H = 122, SCALE = 0.42 // un carré = 2 px ; la figure (400 × 320) est cadrée sur le classeur
const OX = W / 2 - 200 * SCALE, OY = H / 2 - 160 * SCALE
const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5]

/** Décoratif : à poser à côté d'un texte qui dit qu'il n'y a pas de fichier. */
export default function PixelDrawer() {
  const box = useRef<HTMLSpanElement>(null)
  const { settings } = useMock() // palette ou mode changé : on redessine
  useEffect(() => {
    const el = box.current!, svg = el.querySelector('svg')!, cx = el.querySelector('canvas')!.getContext('2d')!
    const css = getComputedStyle(el), tone = (n: string) => css.getPropertyValue(n).trim()
    const ink = tone('--ink'), edge = tone('--series'), low = tone('--side-line'), plate = tone('--surface'), spark = tone('--spark')
    const tile = document.createElement('canvas'); tile.width = tile.height = 4
    const tx = tile.getContext('2d')!; tx.fillStyle = spark
    BAYER.forEach((b, i) => { if (b < 8) tx.fillRect(i % 4, i >> 2, 1, 1) })
    const dots = cx.createPattern(tile, 'repeat')!

    const line = ([x0, y0]: number[], [x1, y1]: number[]) => { // Bresenham : un trait net d'un carré, sans lissage
      const dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1
      for (let e = dx + dy; ;) {
        cx.fillRect(x0, y0, 1, 1)
        if (x0 === x1 && y0 === y1) return
        const e2 = 2 * e
        if (e2 >= dy) { e += dy; x0 += sx }
        if (e2 <= dx) { e += dx; y0 += sy }
      }
    }
    const draw = () => {
      cx.clearRect(0, 0, W, H)
      for (const p of svg.querySelectorAll('path')) {
        const has = (c: string) => p.classList.contains(c), front = has('hi')
        // la bibliothèque n'écrit que des polygones : M x y L x y … Z
        for (const part of (p.getAttribute('d') ?? '').split('M').slice(1)) {
          const pts = part.replace('Z', '').split('L').map((q) => { const [x, y] = q.split(' ').map(Number); return [Math.round(x * SCALE + OX), Math.round(y * SCALE + OY)] })
          if (!has('nf')) {
            cx.beginPath(); pts.forEach(([x, y]) => cx.lineTo(x + 0.5, y + 0.5)); cx.closePath()
            cx.fillStyle = plate; cx.fill()
            if (front) { cx.fillStyle = dots; cx.fill() }
          }
          cx.fillStyle = front ? ink : has('sil') ? edge : low
          pts.forEach((q, i) => { if (i) line(pts[i - 1], q) })
          if (part.endsWith('Z')) line(pts[pts.length - 1], pts[0])
        }
      }
    }
    draw()
    const watch = new MutationObserver(draw) // une image de l'animation = un seul appel
    watch.observe(svg, { subtree: true, attributes: true, attributeFilter: ['d', 'class'] })
    return () => watch.disconnect()
  }, [settings])
  return (
    <span className="px-drawer" ref={box} aria-hidden="true" style={{ width: W * CELL, height: H * CELL }}>
      <HairlineDrawer intensity={0.8} />
      <canvas width={W} height={H} />
    </span>
  )
}
