// Stage 0: what the heap is before it is a heap. A fine panorama of a construction project on the heap's ground
// line: the architects' studio, four buildings going up under three cranes, the project chief dispatching staff
// and machines. Pixel art on the effect's own grid, painted into a grid of palette numbers, one per cell, so each
// cell can later fall as a pixel. Kept low (80 units) so it does not crowd the sign-in page.
import type { Pile } from './heap.ts';
import { bayer, hash } from './maths.ts';
import { PALETTE, STEEL, brushFor, type SiteGrid } from './site-brush.ts';
import { city } from './site-city.ts';
import { dispatch } from './site-dispatch.ts';
import { studio } from './site-studio.ts';
import { yard } from './site-yard.ts';

// Design size in units. The studio fills the first 41, the buildings run from 48 to 223, the chief's end is the last 81.
const WIDE = 305, TALL = 80, DISPATCH = 224;

/** How many cells one design unit takes, so the panorama is as wide as the heap's base. */
export const siteScale = (pile: Pile) => (2.5 * pile.half) / pile.cell / WIDE;

// An empty picture of that size with the ground it stands on, and a brush for it.
function blank(scale: number) {
  const cols = Math.round(WIDE * scale), rows = Math.round(TALL * scale);
  const grid: SiteGrid = { cols, rows, cells: new Uint8Array(cols * rows) }, b = brushFor(grid, scale, 0);
  b.rect(0, 0, WIDE, 1, STEEL);
  return { grid, b };
}

/** The panorama at one moment of its life (0 to 1: the second it is seen at work). */
export function paintSite(scale: number, life: number): SiteGrid {
  const { grid, b } = blank(scale);
  studio(b, life);
  yard(b, life);
  dispatch(brushFor(grid, scale, DISPATCH), life);
  return grid;
}

/** The same ground once the work is done: a dense street of finished buildings. */
export function paintCity(scale: number): SiteGrid {
  const { grid, b } = blank(scale);
  city(b, WIDE);
  return grid;
}

/** The panel cell of the panorama's top-left corner: it stands on the heap's ground line, centred on the heap. */
export const corner = (pile: Pile, grid: SiteGrid) => ({
  col0: Math.round(pile.centre / pile.cell - grid.cols / 2),
  row0: pile.groundRow - grid.rows + 1,
});

/** Draws the panorama. `shown` (0 to 1) is how far it has come in: its pixels switch on in a scattered order. */
export function drawSite(ctx: CanvasRenderingContext2D, pile: Pile, grid: SiteGrid, shown = 1) {
  const { cell, size } = pile, { col0, row0 } = corner(pile, grid);
  for (let r = 0; r < grid.rows; r++) {
    for (let q = 0; q < grid.cols; q++) {
      const colour = grid.cells[r * grid.cols + q];
      if (!colour || (bayer(q, r) + hash(q, r)) / 16 >= shown * 1.07) continue;
      ctx.fillStyle = PALETTE[colour];
      ctx.fillRect((col0 + q) * cell, (row0 + r) * cell, size, size);
    }
  }
}
