// Stage 0, second picture: the project delivered. Where the site stood, a dense street of finished buildings in
// two rows, the taller ones behind: brick, concrete and glass, each with its roof. Same brush and same floors as
// the site, so it can rise out of the heap and fall back into it pixel by pixel.
import { hash } from './maths.ts';
import { CONC, DARK, GLASS, GLINT, SHADE, STEEL, type Brush } from './site-brush.ts';
import { floorY, openings, storey } from './site-buildings.ts';

// One floor of wall, ten units tall.
type Wall = (b: Brush, x: number, y: number, w: number, ground: boolean) => void;

const concrete: Wall = (b, x, y, w, ground) => {
  b.rect(x, y, w, 10, CONC);
  openings(b, x, y, w, ground);
};
// A curtain wall: glass from edge to edge, a mullion every four units, the way in on the ground floor.
const glass: Wall = (b, x, y, w, ground) => {
  b.rect(x, y, w, 10, GLASS);
  for (let at = x + 3; at < x + w - 1; at += 4) b.rect(at, y, 1, 10, GLINT);
  if (ground) b.rect(x + (w >> 1) - 2, y, 5, 8, DARK);
};
// From the B's side to the W's: brick on the left, concrete and glass on the right.
const WALLS = [storey, storey, storey, concrete, glass, concrete];

// What stands on a roof, at most five units tall: nothing, a water tank on legs, a mast, the stair head with its door.
const ROOFS: ((b: Brush, x: number, y: number) => void)[] = [
  () => {},
  (b, x, y) => { b.rect(x + 1, y, 1, 2, STEEL); b.rect(x + 4, y, 1, 2, STEEL); b.rect(x, y + 2, 6, 3, SHADE); },
  (b, x, y) => b.rect(x + 2, y, 1, 5, DARK),
  (b, x, y) => { b.rect(x, y, 7, 4, CONC); b.rect(x + 2, y, 2, 3, DARK); },
];

function tower(b: Brush, x: number, w: number, floors: number, wall: Wall, roof: number) {
  for (let f = 0; f < floors; f++) {
    wall(b, x, floorY(f), w, f === 0);
    b.rect(x, floorY(f) + 10, w, 2, SHADE);                              // the edge of the floor above
  }
  const top = floorY(floors);
  b.rect(x + w - 1, 1, 1, top - 1, STEEL);                               // its right side in shadow, so neighbours part
  b.rect(x - 1, top, w + 2, 2, CONC);                                    // the parapet
  ROOFS[roof](b, x + 2, top + 2);
}

// One row of towers side by side from edge to edge, `low` to `high` floors each; `seed` makes the rows differ.
function row(b: Brush, wide: number, seed: number, low: number, high: number) {
  for (let x = 2, i = 0; x < wide - 2; i++) {
    const n = (k: number) => hash(i, seed + k), left = wide - 2 - x, size = 12 + Math.floor(n(0) * 12);
    const w = left < size + 14 ? left : size;                            // the last one reaches the edge
    const lean = n(1) * 0.45 + (x / wide) * 0.55;
    tower(b, x, w, low + Math.floor(n(2) * (high - low + 1)), WALLS[Math.floor(lean * WALLS.length)], Math.floor(n(3) * ROOFS.length));
    x += w + 1 + Math.floor(n(4) * 3);
  }
}

/** The street, `wide` units from edge to edge: about fifteen towers behind, three to six floors, and as many in front, one to three. */
export function city(b: Brush, wide: number) {
  row(b, wide, 11, 3, 6);
  row(b, wide, 23, 1, 3);
}
