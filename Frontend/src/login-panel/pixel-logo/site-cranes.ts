// Tower cranes: a footing, a lattice tower five units wide, an arm to the left, a short counter-arm to the right
// with its weights, a cab under the arm, and a hoist carrying a pallet of bricks.
import { BRACE, BRICK, CONC, DARK, GLASS, JOINT, OCHRE, SHADE, STEEL, type Brush } from './site-brush.ts';

/** `x` is the tower's left edge, `tall` the height of the arm, `reach` and `counter` the lengths of the two arms. */
export interface Crane {
  x: number;
  tall: number;
  reach: number;
  counter: number;
}

export function crane(b: Brush, { x, tall, reach, counter }: Crane) {
  b.rect(x - 3, 1, 11, 2, CONC);
  b.rect(x - 3, 1, 11, 1, SHADE);
  for (const at of [x, x + 4]) b.rect(at, 3, 1, tall - 3, OCHRE);
  for (let y = 3, k = 0; y < tall - 4; y += 5, k++) b.line(x + (k % 2 ? 3 : 1), y, x + (k % 2 ? 1 : 3), y + 4, BRACE);
  b.rect(x - reach, tall, reach + 5 + counter, 1, OCHRE);                // lower chord, arm and counter-arm in one
  b.rect(x - reach + 2, tall + 2, reach, 1, OCHRE);                      // upper chord of the arm
  for (let at = x - reach + 1; at < x; at += 2) b.rect(at, tall + 1, 1, 1, BRACE);
  b.rect(x + 1, tall, 3, 7, OCHRE);                                      // the head, and its ties to both arms
  b.line(x + 2, tall + 7, x - Math.round(reach * 0.55), tall + 3, STEEL);
  b.line(x + 2, tall + 7, x + 3 + counter, tall + 1, STEEL);
  b.rect(x + counter - 1, tall - 4, 6, 4, CONC);                         // counterweights
  b.rect(x + counter - 1, tall - 4, 6, 1, SHADE);
  b.rect(x - 5, tall - 6, 5, 6, OCHRE);                                  // the cab
  b.rect(x - 4, tall - 4, 3, 3, GLASS);
}

/** The crane's trolley `out` units along the arm, a pallet of bricks hanging `drop` units below the arm. */
export function hoist(b: Brush, { x, tall }: Crane, out: number, drop: number) {
  const at = x - out, y = tall - drop;                                   // y: the pallet's underside
  b.rect(at - 1, tall - 1, 3, 1, DARK);
  b.rect(at, y + 4, 1, drop - 5, DARK);
  b.rect(at - 3, y, 7, 1, BRACE);
  b.rect(at - 2, y + 1, 5, 3, BRICK);
  b.rect(at - 2, y + 2, 5, 1, JOINT);
}
