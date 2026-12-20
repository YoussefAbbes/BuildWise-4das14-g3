// Stage 0 in time. The site dithers in from the panel's dots, is seen at work for a second, then breaks up all at
// once, loosely, and falls into a heap. Out of that heap the finished street rises, from the ground floor up,
// stands for a moment, then breaks up the same way and falls back into the heap the logo is built from.
// A pixel keeps its place until it lets go, drops straight down under gravity, turns evenly from its own colour
// into the heap's as it falls, and joins the heap when it reaches the ground: the heap holds exactly the share
// that is on the ground. Rising is the same fall, run backwards.
import { CITY, SITE, type Shades } from './config.ts';
import { drawHeap, heapColour, heapHeight, type Pile } from './heap.ts';
import { clamp01, hash, lumps, rgb, share, span } from './maths.ts';
import { corner, drawSite, paintCity, paintSite, siteScale } from './site.ts';
import { PALETTE, type SiteGrid } from './site-brush.ts';

/** One picture's fall, worked out once per panel size and palette. Times are in seconds from the moment it begins. */
interface Fall {
  grid: SiteGrid;
  /** For every cell: when it lets go, when it reaches the ground, and which of `tones` it lands as. */
  release: Float32Array;
  land: Float32Array;
  tone: Uint8Array;
  tones: string[];
  /** The landing times of the filled cells, ascending, and the last of them. */
  sorted: Float32Array;
  end: number;
  /** Colours between a pixel's own and the heap's, as they are worked out. */
  mixed: Map<number, string>;
}

/** When a cell lets go, as a share (0 to 1) of the time the picture takes to come loose. */
type Order = (q: number, r: number, rows: number) => number;
const loosely: Order = (q, r) => 0.7 * lumps(q / 9, r / 9) + 0.3 * hash(q, r);     // in clumps, all over
const topFirst: Order = (q, r, rows) => 0.8 * (r / rows) + 0.2 * hash(q, r);        // backwards: the ground floor arrives first

const STEPS = 10;                                                        // shades between a pixel's colour and the heap's

// `spread`: seconds over which the picture comes loose. `drop`: seconds the fall from the very top takes.
function planFall(pile: Pile, shade: Shades, grid: SiteGrid, spread: number, drop: number, order: Order): Fall {
  const { cols, rows, cells } = grid, { col0 } = corner(pile, grid);
  const release = new Float32Array(cells.length), land = new Float32Array(cells.length);
  const tone = new Uint8Array(cells.length), tones: string[] = [];
  for (let i = 0; i < cells.length; i++) {
    if (!cells[i]) continue;
    const q = i % cols, r = (i - q) / cols;
    release[i] = spread * order(q, r, rows);
    land[i] = release[i] + drop * Math.sqrt((rows - 1 - r) / rows);      // gravity: time grows with the root of the height
    const colour = heapColour(pile, shade, col0 + q, pile.groundRow - Math.floor(hash(r, q) * pile.tall * 0.8));
    if (!tones.includes(colour)) tones.push(colour);
    tone[i] = tones.indexOf(colour);
  }
  const sorted = land.filter((_, i) => cells[i] > 0).sort();
  return { grid, release, land, tone, tones, sorted, end: sorted[sorted.length - 1], mixed: new Map() };
}

/** Everything stage 0 needs for one panel size: the site's fall, the street's rise (a fall to run backwards) and its fall. */
interface Prelude {
  scale: number;
  site: Fall;
  rise: Fall;
  fall: Fall;
}

export function planPrelude(pile: Pile, shade: Shades): Prelude {
  const scale = siteScale(pile), street = paintCity(scale), { spread } = SITE;
  const length = ([a, b]: readonly [number, number]) => b - a;
  return {
    scale,
    site: planFall(pile, shade, paintSite(scale, 1), spread, length(SITE.fall) - spread, loosely),
    rise: planFall(pile, shade, street, 0.75 * length(CITY.rise), 0.25 * length(CITY.rise), topFirst),
    fall: planFall(pile, shade, street, spread, length(CITY.fall) - spread, loosely),
  };
}

// Which fall is on at `t` seconds into the opening, and how far into it: the site's, the street's rise (its
// clock runs down to nothing), or the street's own, which waits at less than nothing while the street stands.
function fallAt(prelude: Prelude, t: number): [Fall, number] {
  if (t < CITY.rise[0]) return [prelude.site, t - SITE.fall[0]];
  if (t < CITY.rise[1]) return [prelude.rise, prelude.rise.end * (1 - span(t, CITY.rise))];
  return [prelude.fall, t - CITY.fall[0]];
}

/** How much of the heap lies on the ground at `t` seconds into the opening, 0 to 1. */
export function preludeHeap(prelude: Prelude, t: number) {
  const [fall, since] = fallAt(prelude, t);
  return share(fall.sorted, since);
}

// A pixel's colour `p` of the way through its fall: from its own toward the heap's, in even steps.
function turning(fall: Fall, i: number, p: number) {
  const from = fall.grid.cells[i], step = Math.round(p * STEPS);
  if (!step) return PALETTE[from];
  const key = (from * 256 + fall.tone[i]) * 16 + step;
  let colour = fall.mixed.get(key);
  if (!colour) {
    const a = rgb(PALETTE[from]), b = rgb(fall.tones[fall.tone[i]]), f = step / STEPS;
    const channel = (shift: number) => Math.round(((a >> shift) & 255) * (1 - f) + ((b >> shift) & 255) * f);
    fall.mixed.set(key, (colour = `rgb(${channel(16)}, ${channel(8)}, ${channel(0)})`));
  }
  return colour;
}

// The picture's pixels that are not in the heap: still in place, or in the air.
function drawFalling(ctx: CanvasRenderingContext2D, pile: Pile, fall: Fall, since: number, heap: number) {
  const { grid, release, land } = fall, { cols, cells } = grid, { cell, size, groundRow } = pile;
  const { col0, row0 } = corner(pile, grid);
  const surface = Array.from({ length: cols }, (_, q) => groundRow - heapHeight(pile, heap, col0 + q));
  for (let i = 0; i < cells.length; i++) {
    if (!cells[i] || since >= land[i]) continue;                         // empty, or part of the heap
    const q = i % cols, top = row0 + (i - q) / cols;
    const p = clamp01((since - release[i]) / (land[i] - release[i]));    // 0 while it holds, 1 as it lands
    const row = Math.round(top + (groundRow - top) * p * p);
    if (row > surface[q]) continue;                                      // behind the heap
    const drift = Math.round((hash(q + 7, top) - 0.5) * 4 * p);          // a little sideways, so it falls loosely
    ctx.fillStyle = turning(fall, i, p);
    ctx.fillRect((col0 + q + drift) * cell, row * cell, size, size);
  }
}

/** Draws stage 0 at `t` seconds into the opening: the site, then the heap with whatever is in the air or standing. */
export function drawPrelude(ctx: CanvasRenderingContext2D, pile: Pile, shade: Shades, prelude: Prelude, t: number) {
  if (t <= SITE.fall[0]) {
    drawSite(ctx, pile, paintSite(prelude.scale, span(t, SITE.life)), span(t, SITE.dither));
    return;
  }
  const [fall, since] = fallAt(prelude, t), heap = share(fall.sorted, since);
  drawHeap(ctx, pile, heap, shade);
  drawFalling(ctx, pile, fall, since, heap);
}
