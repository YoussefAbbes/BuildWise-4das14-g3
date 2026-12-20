// The picture the opening plays in, drawn from scratch on the effect's grid: a sky that goes from a peach horizon
// up to a starry night, hills, a far city, taller towers close by on both flanks, the terrace the site stands on,
// and a few small dark buildings in front of it. Each is its own layer, a grid of colour numbers like the site,
// so the layers can sink at different speeds when the view climbs (far things slower) and nothing is a bitmap.
import { bayer, hash, lumps } from './maths.ts';
import { brushFor, type Brush, type SiteGrid } from './site-brush.ts';

/** The picture's own colours. 0 is an empty cell. */
const BACKDROP = [
  '',
  '#111a33', '#202f50', '#394e70', '#637895', '#8d9baa', '#e1c4b6', '#f3c9a7',   // 1-7 the sky, night down to the horizon
  '#d7e3e9', '#efe0c8',                                                         // 8-9 (were the stars: they twinkle now, see STARLIGHT)
  '#4c5c7c', '#66738f', '#828ba2',                                              // 10-12 the pale band of starlight, faint to full
  '#7d8298', '#d9b9aa',                                                         // 13-14 a cloud and its lit underside
  '#c1adb0', '#b3a1a8',                                                         // 15-16 hills, far and near
  '#a3a2ad', '#b0a7ab', '#e3c4a3',                                              // 17-19 the far city: two faces, a window
  '#5c6079', '#686c84', '#494d65', '#f2d29c',                                   // 20-23 the near towers: two faces, the side, a lit window
  '#c3b6a9', '#b3a69a',                                                         // 24-25 the terrace and its shade
  '#5d5458', '#746a6c', '#3a3438',                                              // 26-28 the small buildings in front: wall, coping, recess
];
const VEIL = 9, CLOUD = 13, UNDER = 14, HILL = 15, FAR = 17, FAR_LIT = 19;
const NEAR = 20, NEAR_SIDE = 22, NEAR_LIT = 23, TERRACE = 24, WALL = 26, COPING = 27, RECESS = 28;

/** The tallest thing in the picture, in design units above the ground: the view climbs until it has sunk away. */
export const TALLEST = 150;

/** What the painters need to know about the panel. Design units are the site's: one cell on a 680 px panel. */
export interface Lot {
  /** The panel's width in cells, and how many cells one design unit takes. */
  cols: number;
  scale: number;
  /** The middle of the site, in units from the panel's left edge. */
  centre: number;
  /** Rows of sky above the ground line, and rows painted under it. */
  sky: number;
  below: number;
  /** Where the name rests in the sky: its first row and its height, in rows from the sky's top. */
  name: { row: number; rows: number };
}

const blank = (cols: number, rows: number): SiteGrid => ({ cols, rows, cells: new Uint8Array(cols * rows) });
const put = (grid: SiteGrid, q: number, r: number, colour: number) => { grid.cells[r * grid.cols + q] = colour; };

// The sky's bands from the ground up, as shares of its height: [where the band begins, its colour].
const BANDS = [[0, 7], [0.1, 6], [0.2, 5], [0.32, 4], [0.46, 3], [0.62, 2], [0.82, 1]];

// A band is flat for most of its height, then shades into the next through an ordered dither.
function band(up: number, q: number, r: number) {
  let i = BANDS.length - 1;
  while (i > 0 && BANDS[i][0] > up) i--;
  const next = BANDS[i + 1];
  if (!next) return BANDS[i][1];
  const through = (up - BANDS[i][0]) / (next[0] - BANDS[i][0]);
  return (through - 0.55) / 0.45 > (bayer(q, r) + 0.5) / 16 ? next[1] : BANDS[i][1];
}

// How strongly the pale band of starlight shows at a cell, 0 to 3. It lies behind the name and the line under
// it, a little lower at the left than at the right, so that the dark letters can be read on a night sky.
function veil({ cols, name }: Lot, q: number, r: number) {
  const axis = name.row + name.rows * (0.95 - (0.45 * q) / cols), wide = name.rows * (1.05 + 0.3 * lumps(q / 40, 2.3));
  const cover = Math.exp(-Math.pow(Math.abs(r - axis) / wide, 2.45)) * (0.82 + 0.18 * lumps(q / 23, r / 23));
  return Math.min(3, Math.floor(cover * 3.4 + (bayer(q, r) + hash(q, r)) / 17));
}

// A few long thin clouds in the dusk part of the sky, each with a lit underside.
const cloudy = (q: number, r: number, up: number) => up > 0.2 && up < 0.4 && lumps(q / 46, r / 4 + 7) > 0.8;

// One cell of the sky, `up` of the way from the horizon to its top: a cloud, the starlight, or its band.
function skyAt(lot: Lot, q: number, r: number, up: number) {
  if (cloudy(q, r, up)) return cloudy(q, r + 1, up) ? CLOUD : UNDER;
  const light = veil(lot, q, r);
  return light ? VEIL + light : band(up, q, r);
}

/** The sky without its stars, from the night at its top row to the horizon at its last. */
export function paintSky(lot: Lot): SiteGrid {
  const grid = blank(lot.cols, lot.sky);
  for (let r = 0; r < lot.sky; r++) {
    for (let q = 0; q < lot.cols; q++) put(grid, q, r, skyAt(lot, q, r, 1 - r / (lot.sky - 1)));
  }
  return grid;
}

/** A star: its cell in the sky, its tint, whether it is one of the few large ones, and the rhythm it twinkles at. */
export interface Star {
  q: number;
  r: number;
  warm: boolean;
  big: boolean;
  /** Seconds for one dim-to-bright-to-dim, and where in it the star is at time 0 (radians). */
  period: number;
  phase: number;
}

/** A star's four shades, dim to bright. */
export const STARLIGHT = {
  cool: ['#56688a', '#8fa0b8', '#bccbd8', '#e8f1f5'],
  warm: ['#6b6a7c', '#a59a97', '#d2c3b0', '#f5e8d2'],
};

/** The stars: in the upper six tenths of the sky, more of them toward the top, none in the thick of the starlight
 *  behind the name. They are not part of the painted sky because they twinkle. */
export function starsOf(lot: Lot): Star[] {
  const stars: Star[] = [];
  for (let r = 0; r < lot.sky * 0.6; r++) {
    const up = 1 - r / (lot.sky - 1);
    for (let q = 0; q < lot.cols; q++) {
      if (hash(q * 7 + 1, r * 13 + 5) >= 0.002 + 0.008 * (up - 0.4) || veil(lot, q, r) >= 2) continue;
      stars.push({ q, r, warm: hash(q, r + 3) < 0.3, big: hash(q + 5, r) < 0.05, period: 2.5 + 3.5 * hash(r, q), phase: 6.283 * hash(q + 9, r + 9) });
    }
  }
  return stars;
}

/** How bright a star is at `time` seconds: 0 dim to 3 bright, in steps, each star at its own slow rhythm. */
export const twinkle = (star: Star, time: number) => Math.min(3, Math.floor(2 + 2 * Math.sin(star.phase + (time * 6.283) / star.period)));

/** How long a shooting star flies, in seconds. */
const FLIGHT = 0.55;

/** The shooting star in the sky `rest` seconds after the name has come to rest, or null when there is none: one
 *  every 6 to 12 seconds. `x`, `y`: where it starts, as shares of the panel's width and of the height above the
 *  horizon; `dir`: 1 flying right, -1 left (always toward the middle); `reach`: how far it flies, as a share of
 *  the width; `slope`: how steeply it falls; `p`: how far through its flight it is, 0 to 1. `seed` picks one
 *  of many skies, so that two visits do not see the same ones. */
export function shootingAt(rest: number, seed = 0) {
  for (let k = 0, at = 0; rest >= at; k++) {
    const n = (salt: number) => hash(k + seed * 97, salt);
    at += 6 + 6 * n(91);
    if (rest >= at && rest < at + FLIGHT) {
      const x = 0.12 + 0.76 * n(3);
      return { x, y: 0.04 + 0.3 * n(5), dir: x > 0.5 ? -1 : 1, reach: 0.25 + 0.08 * n(7), slope: 0.3 + 0.3 * n(11), p: (rest - at) / FLIGHT };
    }
  }
  return null;
}

/** Two ridges of hills, `above` rows tall, solid down to the foot of the layer. */
export function paintHills(lot: Lot, above: number): SiteGrid {
  const grid = blank(lot.cols, above + lot.below);
  for (let q = 0; q < lot.cols; q++) {
    const x = q / lot.scale;
    const far = (38 + 22 * lumps(x / 60, 1.3) + 8 * lumps(x / 17, 5.1)) * lot.scale;
    const near = (22 + 16 * lumps(x / 45 + 3, 2.2)) * lot.scale;
    for (let r = Math.max(0, Math.round(above - far)); r < grid.rows; r++) put(grid, q, r, r < above - near ? HILL : HILL + 1);
  }
  return grid;
}

// A brush whose ground line is `under` rows above the foot of its grid.
function raised(grid: SiteGrid, lot: Lot): Brush['rect'] {
  const b = brushFor(grid, lot.scale, 0), lift = lot.below / lot.scale;
  return (x, y, w, h, colour) => b.rect(x, y + lift, w, h, colour);
}

// A tower: its face, a shaded side, windows here and there, a set-back top and sometimes a mast.
function tower(rect: Brush['rect'], x: number, w: number, h: number, face: number, side: number, lit: number, seed: number) {
  rect(x, 0, w, h, face);
  rect(x + w - 2, 0, 2, h, side);
  for (let y = 3; y < h - 3; y += 4) {
    for (let at = 2; at < w - 3; at += 3) if (hash(seed + at, y) < 0.38) rect(x + at, y, 1, 2, lit);
  }
  rect(x + 2, h, w - 4, 2, face);
  if (hash(seed, 9) < 0.45) rect(x + (w >> 1), h + 2, 1, 6, side);
}

// A row of towers from `from` to `to` (units), their heights between `low` and `high`.
function towers(rect: Brush['rect'], from: number, to: number, seed: number, size: [low: number, high: number, narrow: number, wide: number], face: number, side: number, lit: number) {
  const [low, high, narrow, wide] = size;
  for (let x = from, i = 0; x < to; i++) {
    const n = (k: number) => hash(i, seed + k), w = Math.min(narrow + Math.floor(n(0) * (wide - narrow)), Math.max(4, to - x));
    tower(rect, x, w, low + Math.floor(n(1) * (high - low)), face + (n(2) < 0.5 ? 0 : 1), side, lit, seed * 31 + i * 7);
    x += w + Math.floor(n(3) * 4);
  }
}

/** The far city, `above` rows tall: a dense row of hazy towers, lower behind the site so its cranes stand clear. */
export function paintFar(lot: Lot, above: number): SiteGrid {
  const grid = blank(lot.cols, above + lot.below), rect = raised(grid, lot), wide = lot.cols / lot.scale, { centre } = lot;
  rect(0, -lot.below / lot.scale, wide, lot.below / lot.scale + 12, FAR);          // the mass of the city under the towers
  towers(rect, -4, centre - 92, 41, [66, 116, 10, 18], FAR, FAR, FAR_LIT);
  towers(rect, centre - 90, centre + 90, 53, [34, 62, 9, 16], FAR, FAR, FAR_LIT);
  towers(rect, centre + 92, wide + 4, 67, [66, 116, 10, 18], FAR, FAR, FAR_LIT);
  return grid;
}

/** The near layer, `above` rows tall: taller, darker towers close by on both flanks, and the terrace the site
 *  stands on, which fills everything under the ground line. */
export function paintNear(lot: Lot, above: number): SiteGrid {
  const grid = blank(lot.cols, above + lot.below), rect = raised(grid, lot), wide = lot.cols / lot.scale, { centre } = lot;
  towers(rect, -6, centre - 110, 71, [96, TALLEST - 8, 16, 26], NEAR, NEAR_SIDE, NEAR_LIT);
  towers(rect, centre + 110, wide + 6, 83, [96, TALLEST - 8, 16, 26], NEAR, NEAR_SIDE, NEAR_LIT);
  const ground = above;                                                           // the first row under the ground line
  for (let r = ground; r < grid.rows; r++) {
    for (let q = 0; q < grid.cols; q++) put(grid, q, r, hash(q >> 2, r >> 1) < 0.22 + (0.5 * (r - ground)) / lot.below ? TERRACE + 1 : TERRACE);
  }
  return grid;
}

/** The small dark buildings in front of the site, `above` rows tall: a house at the left end and a shed at the
 *  right, each with a low wall reaching a little way in. They only touch the outer ends of the site. */
export function paintFront(lot: Lot, above: number): SiteGrid {
  const grid = blank(lot.cols, above + lot.below), rect = raised(grid, lot), wide = lot.cols / lot.scale, { centre } = lot;
  const under = -lot.below / lot.scale, left = centre - 150, right = centre + 150;
  rect(-2, under, left + 2, 16 - under, WALL);                                    // the house: wall, stepped roof, a window
  rect(-2, 16, left + 4, 2, COPING);
  rect(-2, 18, left - 4, 3, WALL);
  rect(-2, 21, left - 2, 1, COPING);
  rect(left - 9, 6, 4, 5, RECESS);
  rect(left, under, 12, 3 - under, WALL);                                         // its low wall
  rect(left, 3, 12, 1, COPING);
  rect(right, under, wide - right + 2, 12 - under, WALL);                         // the shed
  rect(right - 2, 12, wide - right + 4, 2, COPING);
  rect(right + 5, 4, 4, 4, RECESS);
  rect(right - 10, under, 10, 2 - under, WALL);                                   // and its wall
  rect(right - 10, 2, 10, 1, COPING);
  return grid;
}

/** One layer as an image: a canvas with one pixel per cell, to be drawn enlarged without smoothing. */
export function toImage(grid: SiteGrid) {
  const canvas = document.createElement('canvas');
  canvas.width = grid.cols;
  canvas.height = grid.rows;
  const g = canvas.getContext('2d')!, image = g.createImageData(grid.cols, grid.rows), px = new Uint32Array(image.data.buffer);
  const inks = BACKDROP.map(hex => (hex ? 0xff000000 | (parseInt(hex.slice(5, 7), 16) << 16) | (parseInt(hex.slice(3, 5), 16) << 8) | parseInt(hex.slice(1, 3), 16) : 0));
  grid.cells.forEach((colour, i) => { px[i] = inks[colour]; });
  g.putImageData(image, 0, 0);
  return canvas;
}
