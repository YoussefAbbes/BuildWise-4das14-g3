// Stage 4: the lens. A circle that follows the pointer over the name and shows the name's pixels. It magnifies
// 450 % across the middle; in its outer ring the view bends, like the edge of a glass lens, so the pixel grid
// curves toward the rim.
import { DOT, LENS_GROUND, TIME, ZOOM } from './config.ts';
import type { Layers } from './layers.ts';
import { clamp01, rgb } from './maths.ts';
import type { Scene } from './scene.ts';
import type { Geometry } from './types.ts';

interface Lens {
  on: boolean;
  /** Led by a pointer; when not (keyboard focus), it drifts by itself. */
  steered: boolean;
  /** 0 hidden to 1 fully open. */
  size: number;
  x: number;
  y: number;
  vx: number;
  vy: number;
  /** Where it is heading. */
  tx: number;
  ty: number;
}

export const newLens = (): Lens => ({ on: false, steered: false, size: 0, x: 0, y: 0, vx: 0, vy: 0, tx: 0, ty: 0 });

/** Points the lens at a place in the name's box, given as fractions of the box. `steered`: led by a pointer;
 *  keyboard focus is not, and does not take the lens from a pointer. `ready`: the opening is over. */
export function aimLens(lens: Lens, box: Geometry['box'], fx: number, fy: number, steered: boolean, ready: boolean) {
  if (!steered && lens.on) return;
  lens.tx = box.x + fx * box.w;
  lens.ty = box.y + fy * box.h;
  lens.steered = steered;
  if (!lens.on) { lens.x = lens.tx; lens.y = lens.ty; lens.vx = lens.vy = 0; }   // it opens where the pointer is
  lens.on = ready;
}

/** Moves the lens one step of `dt` seconds: a soft spring toward its target, opening or closing in 0.2 s. */
export function stepLens(lens: Lens, dt: number, box: Geometry['box'], clock: number, still: boolean) {
  if (lens.on && !lens.steered) {                                        // reached by keyboard: a slow figure of eight
    lens.tx = box.x + (0.5 + (still ? 0 : 0.38 * Math.sin(clock / 1.7))) * box.w;
    lens.ty = box.y + (0.5 + (still ? 0 : 0.28 * Math.sin(clock / 0.85))) * box.h;
  }
  lens.vx += (((lens.tx - lens.x) * 160 - lens.vx * 22) * dt) / 0.6;
  lens.vy += (((lens.ty - lens.y) * 160 - lens.vy * 22) * dt) / 0.6;
  lens.x += lens.vx * dt;
  lens.y += lens.vy * dt;
  lens.size = clamp01(lens.size + (lens.on ? dt : -dt) / 0.2);
}

// The colour of every cell under the lens as 0xRRGGBB, -1 where it is empty. The clumps of shade drift with `clock`.
function cellsUnder(lens: Lens, scene: Scene, clock: number) {
  const { geo, raster } = scene, { cell, radius } = geo;
  const n = Math.ceil((2 * radius) / cell) + 2, col0 = Math.floor((lens.x - radius) / cell), row0 = Math.floor((lens.y - radius) / cell);
  const px = raster.paint({ cols: n, rows: n, col0, row0, ox: geo.x0, oy: geo.yCap, scale: geo.s0, cell, open: 1, t: TIME.end });
  const colours = new Int32Array(n * n);
  for (let j = 0; j < n; j++) {
    for (let i = 0; i < n; i++) {
      const wave = Math.sin((col0 + i) * 0.16 + (row0 + j) * 0.24 - clock * 2.2) * 0.2;
      const colour = raster.tone(px, (j * n + i) * 4, col0 + i, row0 + j, cell, wave);
      colours[j * n + i] = colour ? rgb(colour) : -1;
    }
  }
  return { n, col0, row0, colours };
}

// What the lens shows at one point of the panel (in cells): the cell's colour, or the dotted ground where the
// cell is empty and, when magnified (`sharp`), in the gap between two pixels.
function seen(under: ReturnType<typeof cellsUnder>, sx: number, sy: number, sharp: boolean) {
  const col = Math.floor(sx), row = Math.floor(sy), fx = sx - col, fy = sy - row;
  const colour = under.colours[(row - under.row0) * under.n + (col - under.col0)];
  if (colour >= 0 && !(sharp && (fx > 0.8 || fy > 0.8))) return colour;   // `undefined >= 0` is false: outside the window
  return col % 3 === 0 && row % 3 === 0 && fx < 0.5 && fy < 0.5 ? rgb(DOT) : rgb(LENS_GROUND);
}

export function drawLens(layers: Layers, lens: Lens, scene: Scene, clock: number) {
  const { glass, gctx } = layers, { geo } = scene, r = geo.radius;
  glass.style.visibility = lens.size > 0.01 ? 'visible' : 'hidden';
  if (lens.size <= 0.01) return;
  glass.style.transform = `translate(${lens.x - r}px, ${lens.y - r}px) scale(${lens.size})`;
  const under = cellsUnder(lens, scene, clock), D = glass.width, px = scene.glass.data;
  for (let y = 0; y < D; y++) {
    for (let x = 0; x < D; x++) {
      const dx = (x + 0.5) / geo.dpr - r, dy = (y + 0.5) / geo.dpr - r, u = Math.hypot(dx, dy) / r, o = (y * D + x) * 4;
      if (u >= 1) { px[o + 3] = 0; continue; }
      const bend = u < 0.7 ? 0 : ((u - 0.7) / 0.3) ** 2;                 // a plain 450 % in the middle, curving in the outer ring
      const m = 1 / ZOOM + (0.62 - 1 / ZOOM) * bend;                     // how far from the centre the lens looks
      const colour = seen(under, (lens.x + dx * m) / geo.cell, (lens.y + dy * m) / geo.cell, m < 0.5);
      const shade = u > 0.9 ? 1 - (u - 0.9) * 1.6 : 1;                   // the rim of the glass is a little darker
      px[o] = (colour >> 16) * shade;
      px[o + 1] = ((colour >> 8) & 255) * shade;
      px[o + 2] = (colour & 255) * shade;
      px[o + 3] = 255;
    }
  }
  gctx.putImageData(scene.glass, 0, 0);
}
