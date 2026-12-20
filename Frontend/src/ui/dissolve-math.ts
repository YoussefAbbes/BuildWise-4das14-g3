// Formules exactes du front en pixels de @panel/pixel-logo/picture.ts (lignes 83-92), sans embarquer le moteur de décor de connexion.
import { clamp01, hash, lumps } from '@panel/pixel-logo/maths.ts'

export const lift = (x: number, time = 0) => clamp01(x * x * (3 - 2 * x) + 0.1 * Math.sin(x * 5 + time * 0.6))

export function taken(col: number, row: number, up: number, time = 0) {
  const density = 1 - up + 0.17 * (lumps(col / 20 + time * 0.3, 3.7) - 0.5)
  const grain = hash(col + 11, row + 5)
  const island = 0.58 * lumps(col / 3.6 + time * 0.22, row / 3.6 - time * 0.5) + 0.42 * grain
  return density >= (hash(col, row) < 0.34 ? grain : island)
}
