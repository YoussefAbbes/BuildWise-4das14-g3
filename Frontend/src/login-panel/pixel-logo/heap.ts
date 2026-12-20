// Stage 1: the heap of pixels under the mark. It needs nothing but its own shape and how much of it is left,
// so it can be drawn alone: see pile.html.
import { PALE, SPARK, type Shades } from './config.ts';
import { hash, lumps } from './maths.ts';

/** Where the heap lies, in cells unless said otherwise. */
export interface Pile {
  /** One pixel of the effect in CSS pixels, and the side of the square drawn for it. */
  cell: number;
  size: number;
  /** Middle of the heap and half its base, in CSS pixels. */
  centre: number;
  half: number;
  /** Height at its highest. */
  tall: number;
  /** The row it lies on. */
  groundRow: number;
}

/** Height of the heap above the ground at this column, when `amount` (0 to 1) of it is left. */
export function heapHeight(pile: Pile, amount: number, col: number) {
  const x = col * pile.cell, away = Math.abs(x - pile.centre) / (pile.half * 1.25);
  if (away >= 1 || amount <= 0.06) return 0;                             // below that it is scraps, not a heap
  const bumps = 0.25 + lumps(x / 26, 7.3) * 0.75 + lumps(x / 9, 3.1) * 0.25;
  const height = Math.round(bumps * pile.tall * Math.pow(1 - away, 0.55) * amount);
  return height < 2 ? 0 : height;
}

// Red toward the B's side, black toward the W's, in clumps, with a few gold and pale pixels.
function colourAt(pile: Pile, shade: Shades, col: number, row: number, n: number) {
  if (n < 0.07) return SPARK;
  if (n < 0.13) return PALE;
  const x = col * pile.cell, y = row * pile.cell;
  const family = lumps(x / 40 + 9, y / 40) + (x - pile.centre) / (pile.half * 2) < 0.5 ? shade.r : shade.k;
  const clump = lumps(x / 12, y / 12 + 5);
  return family[clump < 0.4 ? 1 : clump < 0.65 ? 0 : 2];
}

/** The colour the heap has at one cell: what a pixel landing there turns into. */
export const heapColour = (pile: Pile, shade: Shades, col: number, row: number) => colourAt(pile, shade, col, row, hash(col, row));

export function drawHeap(ctx: CanvasRenderingContext2D, pile: Pile, amount: number, shade: Shades) {
  const { cell, size, centre, half, groundRow } = pile;
  for (let col = Math.floor((centre - half * 1.25) / cell); col <= (centre + half * 1.25) / cell; col++) {
    const height = heapHeight(pile, amount, col);
    for (let j = 0; j < height; j++) {                                   // piled from the ground up
      const row = groundRow - j, n = hash(col, row);
      if (j === height - 1 && n < 0.5) continue;                         // a ragged top
      ctx.fillStyle = colourAt(pile, shade, col, row, n);
      ctx.fillRect(col * cell, row * cell, size, size);
    }
  }
}
