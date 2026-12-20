// Every number worth tuning in the opening, in one place.
import type { Family } from './types.ts';

/** When each stage of the logo runs, in seconds from the start. Before them come the site and the street (SITE and
 *  CITY below); the funnels leave the heap as the street's fall ends. */
export const TIME = {
  build: [5.4, 7.4],
  open: [7.5, 8.5],
  wipe: [8.6, 9.3],
  end: 9.45,
} as const;

/** The view climbs with the letters, from just after they begin to fill until the name has opened. */
export const CLIMB = [TIME.build[0] + 0.3, TIME.open[1]] as const;

/** The picture behind the opening (backdrop.ts) and the dissolve into the white lower half. Lengths are CSS pixels
 *  on a 680 px panel and scale with the panel's width.
 *  below: how far above the white the scene's ground stands. blend: how tall the dissolve is. slant: how much
 *  higher the dissolve lies at the right edge than at the left. grain: its squares, as a multiple of the effect's.
 *  drift: the speed of its own slow motion (0 holds it still). blur: softening of everything behind the site.
 *  pace: how fast a layer sinks when the view climbs, compared with the ground. */
export const PICTURE = {
  below: 78, blend: 60, slant: 28, grain: 1.25, drift: 1, blur: 0.85,
  pace: { hills: 0.8, far: 0.9, front: 1.1 },
} as const;

/** The site before the heap, in seconds: it dithers in, is seen at work, then breaks up and falls. Its pieces let
 *  go over the first `spread` seconds of the fall; the rest of the fall is the longest drop, from the very top. */
export const SITE = { dither: [0, 0.3], life: [0.3, 1.3], fall: [1.3, 2.0], spread: 0.35 } as const;

/** The finished street, in seconds: it rises out of the site's heap from the ground floor up, stands, then breaks
 *  up like the site and falls back into the heap the logo is built from. */
export const CITY = { rise: [2.1, 3.2], fall: [4.0, 4.7] } as const;

/** Funnels: cells per second, and the half-width of the neck in cells. */
export const SPEED = 60;
export const NECK = 2;
/** Cells: the loose, bright head of the flow inside the letters. */
export const FRONT = 8;
/** The lens magnifies 450 % across its middle. */
export const ZOOM = 4.5;

/** Where the funnels enter the letters, in logo units along the baseline: under the middle of the B's flat
 *  foot and under the two feet of the W. */
export const FEEDS: { x: number; family: Family }[] = [
  { x: 165, family: 'r' },
  { x: 855, family: 'k' },
  { x: 1287, family: 'k' },
];

/** The effect's colours. They are not final, so they change together, as a palette: see palette.ts. Anything
 *  worked out from them (a raster, a plan, a mounted logo) is made again after a change. */
export let SPARK = '#c9973a';
export let PALE = '#ecc98b';
/** The ground of the panel's lower half, which the picture dissolves into. */
export let GROUND = '#ffffff';
/** Under the lens, where there is no letter: the night sky and its faint grain. */
export const LENS_GROUND = '#727c93';
export const DOT = '#8a93a8';

/** Four shades per family: the letter's own colour, a darker, a lighter, the darkest. */
type Tones = readonly [string, string, string, string];
export type Shades = Record<Family, Tones>;
let families: Shades = {
  r: ['#9b2c2c', '#7f2222', '#b4443c', '#641a1a'],
  k: ['#1c1512', '#33261f', '#4d392e', '#0d0907'],
};
export const shades = () => families;

export interface Colours extends Shades {
  spark: string;
  pale: string;
  ground: string;
}
export function setColours(c: Colours) {
  ({ spark: SPARK, pale: PALE, ground: GROUND } = c);
  families = { r: c.r, k: c.k };
}
