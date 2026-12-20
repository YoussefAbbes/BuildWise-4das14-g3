// What stage 0 is painted with: a palette, a grid of palette numbers (one per cell, so each cell can later fall
// as a pixel) and a brush that works in design units: x from a left edge, y up from the ground. One unit is one
// cell on a 680 px panel; on a narrower one the shapes shrink, the people do not.

// Warm and muted, tuned to the panel's cream ground. 0 is an empty cell.
export const PALETTE = [
  '',
  '#9b2c2c',   // 1 brick: the logo's red
  '#7f2222',   // 2 joints between bricks
  '#a89a85',   // 3 concrete
  '#8c7f6b',   // 4 concrete in shade
  '#6f8fa3',   // 5 glass, blueprints, the architects' shirts
  '#9bb3c2',   // 6 a glint on glass, rolled plans, the chief's helmet
  '#d9a520',   // 7 the crane, the excavator, helmets
  '#a87c14',   // 8 the crane's bracing, wood, sand
  '#d9682a',   // 9 vests, rebar, the truck's cab
  '#fff3d0',   // 10 pale: straps, lines on a plan, the task board
  '#1c1512',   // 11 dark: cables, tyres, tracks, the door
  '#c9966b',   // 12 skin
  '#5c4a3f',   // 13 steel: scaffold, ties, legs and posts, the ground line
  '#ecd9ad',   // 14 the back wall of a room
];
export const BRICK = 1, JOINT = 2, CONC = 3, SHADE = 4, GLASS = 5, GLINT = 6, OCHRE = 7, BRACE = 8;
export const VEST = 9, LIGHT = 10, DARK = 11, STEEL = 13, WALL = 14;
const SKIN = 12;

const OWN = [...PALETTE];
/** Repaints the palette for another set of colours: `changes` gives new values by number, the rest go back to their own. */
export const tintSite = (changes: Record<number, string>) => { Object.assign(PALETTE, OWN, changes); };

/** A picture as palette numbers, row 0 at the top, the last row on the ground. */
export interface SiteGrid {
  cols: number;
  rows: number;
  cells: Uint8Array;
}

export interface Brush {
  rect(x: number, y: number, w: number, h: number, colour: number): void;
  line(xa: number, ya: number, xb: number, yb: number, colour: number): void;
  /** A small picture, one character per cell, never scaled; `x`, `y` is its bottom-left corner. */
  sprite(x: number, y: number, art: string[], flip?: boolean): void;
}

// The letters a sprite is written in.
const INK: Record<string, number> = { h: OCHRE, s: SKIN, v: VEST, d: DARK, t: STEEL, c: CONC, b: GLASS, g: GLINT };

/** A brush for one view, whose left edge stands `left` units from the grid's. */
export function brushFor(grid: SiteGrid, scale: number, left: number): Brush {
  const { cols, rows, cells } = grid, to = (v: number) => Math.round(v * scale);
  const dot = (i: number, j: number, colour: number) => {                // cell i from the left, j up from the ground
    if (i >= 0 && i < cols && j >= 0 && j < rows) cells[(rows - 1 - j) * cols + i] = colour;
  };
  return {
    rect(x, y, w, h, colour) {                                           // never thinner than one cell
      const i0 = to(left + x), j0 = to(y), i1 = Math.max(i0 + 1, to(left + x + w)), j1 = Math.max(j0 + 1, to(y + h));
      for (let j = j0; j < j1; j++) for (let i = i0; i < i1; i++) dot(i, j, colour);
    },
    line(xa, ya, xb, yb, colour) {
      const ia = to(left + xa), ja = to(ya), di = to(left + xb) - ia, dj = to(yb) - ja, n = Math.max(Math.abs(di), Math.abs(dj), 1);
      for (let k = 0; k <= n; k++) dot(Math.round(ia + (di * k) / n), Math.round(ja + (dj * k) / n), colour);
    },
    sprite(x, y, art, flip = false) {
      art.forEach((row, r) => [...row].forEach((ch, c) => {
        if (INK[ch]) dot(to(left + x) + (flip ? row.length - 1 - c : c), to(y) + art.length - 1 - r, INK[ch]);
      }));
    },
  };
}

// ---- people: small, 3 cells wide and 6 tall, facing right. A is the head's top (a helmet, or hair), X the top
// they wear, L their legs.
const POSES = {
  stand: ['AAA', '.s.', 'XXX', 'XXX', 'L.L', 'L.L'],
  stride: ['AAA', '.s.', 'XXX', 'XXX', '.L.', 'L.L'],
  point: ['AAA.', '.s.s', 'XXXX', 'XXX.', 'L.L.', 'L.L.'],                // one arm raised, on the right
};
type Look = Record<'A' | 'X' | 'L', string>;
const dress = (pose: string[], look: Look) => pose.map(row => row.replace(/[AXL]/g, ch => look[ch as keyof Look]));
const people = (look: Look) => ({ stand: dress(POSES.stand, look), stride: dress(POSES.stride, look), point: dress(POSES.point, look) });

/** Site workers: ochre helmet, orange vest. Architects: dark hair, blue shirt. The project chief: light helmet, dark jacket. */
export const WORKER = people({ A: 'h', X: 'v', L: 'd' });
export const ARCHITECT = people({ A: 'd', X: 'b', L: 't' });
export const CHIEF = people({ A: 'g', X: 'd', L: 't' });

/** The two frames of a walk, alternating eight times over the second of life. */
export const walking = (life: number) => (Math.floor(life * 8) % 2 ? 'stride' : 'stand');
