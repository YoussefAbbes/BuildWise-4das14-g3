// Buildings at any stage of construction, drawn fine: a floor is 12 units (10 of wall or columns, 2 of slab).
// Finished floors are brick with windows; floors above them are a bare concrete frame; rebar stands out of the top.
import { BRACE, BRICK, CONC, DARK, GLASS, GLINT, JOINT, SHADE, STEEL, VEST, type Brush } from './site-brush.ts';

const FLOOR = 12;

/** A building: its left edge and width, how many floors are finished in brick and how many are still bare frame. */
export interface Block {
  x: number;
  w: number;
  brick: number;
  frame: number;
}

/** The y where someone stands on floor `f` (0 is the ground). */
export const floorY = (f: number) => 1 + FLOOR * f;

// Brick courses two units tall with a joint above, bricks five long, in running bond.
function brickwork(b: Brush, x: number, y: number, w: number, h: number) {
  b.rect(x, y, w, h, BRICK);
  for (let k = 0; 3 * k < h; k++) {
    for (let at = x + 2 + (k % 2) * 3; at < x + w; at += 6) b.rect(at, y + 3 * k, 1, Math.min(2, h - 3 * k), JOINT);
    if (3 * k + 2 < h) b.rect(x, y + 3 * k + 2, w, 1, JOINT);
  }
}

// Where the columns of a frame stand, about ten units apart.
function posts(x: number, w: number) {
  const n = Math.round(w / 10);
  return Array.from({ length: n + 1 }, (_, i) => Math.round(x + (i * (w - 2)) / n));
}

/** Windows spread evenly along a floor ten units tall; on the ground floor the middle one is the door. */
export function openings(b: Brush, x: number, y: number, w: number, ground: boolean) {
  const n = Math.floor((w - 3) / 8), gap = (w - 5 * n) / (n + 1);
  for (let i = 0; i < n; i++) {
    const at = Math.round(x + gap + i * (5 + gap));
    if (ground && i === n >> 1) { b.rect(at, y, 5, 8, DARK); continue; }
    b.rect(at, y + 2, 5, 1, CONC);                                       // sill
    b.rect(at, y + 3, 5, 5, GLASS);
    b.rect(at + 1, y + 6, 1, 1, GLINT);
  }
}

/** One finished floor in brick, with its windows. */
export function storey(b: Brush, x: number, y: number, w: number, ground: boolean) {
  brickwork(b, x, y, w, 10);
  openings(b, x, y, w, ground);
}

export function block(b: Brush, { x, w, brick, frame }: Block) {
  const columns = posts(x, w);
  for (let f = 0; f < brick + frame; f++) {
    const y = floorY(f);
    if (f < brick) storey(b, x, y, w, f === 0);
    else columns.forEach(at => { b.rect(at, y, 2, 10, CONC); b.rect(at + 1, y, 1, 10, SHADE); });
    b.rect(x - 1, y + 10, w + 2, 2, CONC);                               // the slab above, its underside in shade
    b.rect(x - 1, y + 10, w + 2, 1, SHADE);
  }
  columns.forEach(at => b.rect(at, floorY(brick + frame), 1, 4, VEST));  // rebar
}

/** Stepped courses of a wall still being laid. */
export function wallGoingUp(b: Brush, x: number, y: number) {
  [9, 6, 3].forEach((w, i) => brickwork(b, x, y + 3 * i, w, 3));
}

/** A scaffold `floors` high, six units wide from `x`: two poles, a plank at every floor, a brace between planks. */
export function scaffold(b: Brush, x: number, floors: number) {
  for (const at of [x, x + 5]) b.rect(at, 1, 1, FLOOR * floors, STEEL);
  for (let f = 0; f < floors; f++) {
    b.line(x + (f % 2 ? 5 : 0), FLOOR * f + 2, x + (f % 2 ? 0 : 5), FLOOR * (f + 1) - 1, STEEL);
    b.rect(x - 1, FLOOR * (f + 1), 8, 1, BRACE);
  }
}
