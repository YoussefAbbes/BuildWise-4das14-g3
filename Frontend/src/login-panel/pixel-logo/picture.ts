// The picture in the panel: its layers put in place for one panel size, drawn behind and in front of the scene,
// and the white of the panel's lower half dissolving upward into it. The layers belong to the ground: when the
// view climbs with the letters they sink, the far ones more slowly, until only the sky is left. The dissolve
// stays where it is on the panel, along a slanted line, and never quite holds still.
import { STARLIGHT, TALLEST, paintFar, paintFront, paintHills, paintNear, paintSky, shootingAt, toImage, twinkle, type Lot } from './backdrop.ts';
import { GROUND, PICTURE } from './config.ts';
import type { Pile } from './heap.ts';
import { clamp01, hash, lumps, rgb } from './maths.ts';
import type { Scene } from './scene.ts';
import { siteScale } from './site.ts';
import type { SiteGrid } from './site-brush.ts';
import type { Geometry } from './types.ts';

/** One layer of the picture, placed: its image, the y of its top edge before the view climbs, its height on the
 *  panel, and how fast it sinks compared with the ground (1: with it). */
export interface Layer {
  image: CanvasImageSource;
  y: number;
  tall: number;
  pace: number;
}

/** The dissolve's own small canvas, one pixel per square, and the size of a square on the panel. */
export interface Blend {
  canvas: HTMLCanvasElement;
  g: CanvasRenderingContext2D;
  image: ImageData;
  cols: number;
  rows: number;
  square: number;
}

/** How far the view climbs, in CSS pixels on the grid: until the tallest tower has sunk under the horizon. */
export function climbOf(geo: Geometry, pile: Pile) {
  const tallest = TALLEST * siteScale(pile) * geo.cell + geo.horizon - pile.groundRow * geo.cell;
  return Math.ceil(tallest / geo.cell + 2) * geo.cell;
}

/** What the painters need for this panel: its width, the site's scale and middle, how much sky and ground. */
export function lotOf(geo: Geometry, pile: Pile, climb: number): Lot {
  const { cell } = geo, scale = siteScale(pile);
  return {
    cols: Math.ceil(geo.W / cell), scale, centre: pile.centre / cell / scale,
    sky: pile.groundRow + climb / cell,
    below: Math.ceil(geo.horizon / cell) - pile.groundRow + 2,
    name: { row: Math.round(geo.box.y / cell), rows: Math.round(geo.box.h / cell) },
  };
}

// A layer's grid as a full-size image, softened a little when it lies behind the site (so the site stands out).
function enlarge(geo: Geometry, grid: SiteGrid, blur: number) {
  const canvas = document.createElement('canvas'), small = toImage(grid);
  canvas.width = Math.round(geo.W * geo.dpr);
  canvas.height = Math.round(grid.rows * geo.cell * geo.dpr);
  const g = canvas.getContext('2d')!;
  g.imageSmoothingEnabled = false;
  if (blur) g.filter = `blur(${blur * geo.dpr}px)`;                      // where a browser has no canvas filter, it stays sharp
  g.drawImage(small, 0, 0, grid.cols * geo.cell * geo.dpr, canvas.height);
  return canvas;
}

/** Paints the picture for this panel size: the layers behind the scene, far to near, and the one in front. */
export function paintPicture(geo: Geometry, pile: Pile, climb: number) {
  const lot = lotOf(geo, pile, climb), { cell } = geo, blur = (PICTURE.blur * geo.W) / 680;
  const rows = (units: number) => Math.round(units * lot.scale);
  // A layer that stands on the ground: `above` rows over the ground line, the rest under it.
  const standing = (grid: SiteGrid, above: number, pace: number, soft: number): Layer =>
    ({ image: enlarge(geo, grid, soft), y: (pile.groundRow + 1 - above) * cell, tall: grid.rows * cell, pace });
  const hills = rows(72), far = rows(126), near = rows(TALLEST + 4), front = rows(26);
  return {
    back: [
      { image: enlarge(geo, paintSky(lot), blur), y: -climb, tall: lot.sky * cell, pace: 1 },
      standing(paintHills(lot, hills), hills, PICTURE.pace.hills, blur),
      standing(paintFar(lot, far), far, PICTURE.pace.far, blur),
      standing(paintNear(lot, near), near, 1, blur),
    ],
    front: standing(paintFront(lot, front), front, PICTURE.pace.front, 0),
  };
}

/** How high the foot of the dissolve lies above the horizon at `x` (0 at the panel's left edge, 1 at its right),
 *  as a share of the slant: an S-curve from one side up to the other, swaying slowly with `time`. */
export const lift = (x: number, time = 0) => clamp01(x * x * (3 - 2 * x) + 0.1 * Math.sin(x * 5 + time * 0.6));

/** Whether the white has taken a square of the dissolve. `up` is the square's height in the band: 0 at its foot,
 *  1 at its top. Scattered single squares and small islands, thinning upward; `time` lets the islands drift. */
export function taken(col: number, row: number, up: number, time = 0) {
  const density = 1 - up + 0.17 * (lumps(col / 20 + time * 0.3, 3.7) - 0.5);
  const grain = hash(col + 11, row + 5);
  const island = 0.58 * lumps(col / 3.6 + time * 0.22, row / 3.6 - time * 0.5) + 0.42 * grain;
  return density >= (hash(col, row) < 0.34 ? grain : island);
}

/** The dissolve's canvas for this panel size. Its squares are larger than the effect's, on whole device pixels. */
export function newBlend(geo: Geometry): Blend {
  const square = Math.round(geo.cell * PICTURE.grain * geo.dpr) / geo.dpr, k = geo.W / 680;
  const cols = Math.ceil(geo.W / square), rows = Math.ceil(((PICTURE.blend + PICTURE.slant * 1.1) * k) / square) + 1;
  const canvas = document.createElement('canvas');
  canvas.width = cols;
  canvas.height = rows;
  const g = canvas.getContext('2d')!;
  return { canvas, g, image: g.createImageData(cols, rows), cols, rows, square };
}

// The dissolve at one moment, row 0 at its top: white where the lower half has taken a square.
function fillBlend(blend: Blend, geo: Geometry, time: number) {
  const { cols, rows, square } = blend, k = geo.W / 680, band = PICTURE.blend * k, c = rgb(GROUND);
  const white = (0xff000000 | ((c & 255) << 16) | (c & 0xff00) | (c >> 16)) >>> 0;   // as the canvas stores it: alpha, blue, green, red
  const px = new Uint32Array(blend.image.data.buffer);
  for (let col = 0; col < cols; col++) {
    const foot = PICTURE.slant * k * lift((col + 0.5) / cols, time);
    for (let j = 0; j < rows; j++) {                                     // j counts squares up from the horizon
      const up = ((j + 0.5) * square - foot) / band;
      px[(rows - 1 - j) * cols + col] = up < 1 && (up <= 0 || taken(col, j, up, time)) ? white : 0;
    }
  }
  blend.g.putImageData(blend.image, 0, 0);
}

function drawLayer(ctx: CanvasRenderingContext2D, geo: Geometry, layer: Layer, cam: number) {
  ctx.drawImage(layer.image, 0, layer.y + Math.round(cam * layer.pace), geo.W, layer.tall);
}

/** The clocks of what moves by itself: `time` runs always (the stars, the dissolve); `rest` is the seconds since
 *  the name came to rest, less than nothing before that (the shooting stars, which `seed` varies from visit to visit). */
interface Clocks {
  time: number;
  rest: number;
  seed: number;
}
export const STILL: Clocks = { time: 0, rest: -1, seed: 0 };

// The stars on the sky layer, twinkling: one square each; a large one opens into a plus at its brightest.
function drawStars(ctx: CanvasRenderingContext2D, scene: Scene, top: number, time: number) {
  const { cell, horizon } = scene.geo;
  for (const star of scene.stars) {
    const x = star.q * cell, y = top + star.r * cell;
    if (y < -cell || y > horizon) continue;
    const level = twinkle(star, time), shades = star.warm ? STARLIGHT.warm : STARLIGHT.cool;
    ctx.fillStyle = shades[level];
    ctx.fillRect(x, y, cell, cell);
    if (!star.big || level < 3) continue;
    ctx.fillStyle = shades[1];
    for (const [dx, dy] of [[-1, 0], [1, 0], [0, -1], [0, 1]]) ctx.fillRect(x + dx * cell, y + dy * cell, cell, cell);
  }
}

// A shooting star's shades, from its head back along its tail.
const STREAK = ['#f4fbff', '#c9d6e2', '#93a4bd', '#63759a'];

// The shooting star of this moment, if there is one: a bright head and up to ten squares of fading tail on a
// slanted line. The tail grows as it sets off and shortens as it dies.
function drawShooting(ctx: CanvasRenderingContext2D, geo: Geometry, { rest, seed }: Clocks) {
  const star = shootingAt(rest, seed);
  if (!star) return;
  const { cell } = geo, far = star.reach * geo.W * star.p;
  const col = Math.round((star.x * geo.W + star.dir * far) / cell), row = Math.round((star.y * geo.horizon + star.slope * far) / cell);
  const tail = Math.round(10 * Math.min(1, star.p * 4, (1 - star.p) * 4));
  for (let i = 0; i <= tail; i++) {
    ctx.fillStyle = STREAK[Math.min(3, Math.ceil(i / 3))];
    ctx.fillRect((col - star.dir * i) * cell, (row - Math.round(star.slope * i)) * cell, cell, cell);
  }
}

/** Clears the frame and lays the picture behind the scene, `cam` pixels into the climb: the sky with its stars,
 *  then everything that stands in front of the sky. */
export function drawBackdrop(ctx: CanvasRenderingContext2D, scene: Scene, cam: number, clocks: Clocks) {
  const [sky, ...nearer] = scene.back;
  ctx.clearRect(0, 0, scene.geo.W, scene.geo.H);
  if (!sky) return;
  drawLayer(ctx, scene.geo, sky, cam);
  drawStars(ctx, scene, sky.y + Math.round(cam * sky.pace), clocks.time);
  drawShooting(ctx, scene.geo, clocks);
  for (const layer of nearer) drawLayer(ctx, scene.geo, layer, cam);
}

/** What lies over the scene: the small buildings in front of it, then the dissolve at `time` seconds of its own
 *  slow motion, with nothing left below the horizon. */
export function drawFront(ctx: CanvasRenderingContext2D, scene: Scene, cam: number, time: number) {
  const { geo, front, blend } = scene;
  if (front) drawLayer(ctx, geo, front, cam);
  if (blend) {
    fillBlend(blend, geo, time * PICTURE.drift);
    ctx.imageSmoothingEnabled = false;
    ctx.drawImage(blend.canvas, 0, geo.horizon - blend.rows * blend.square, blend.cols * blend.square, blend.rows * blend.square);
    ctx.imageSmoothingEnabled = true;
  }
  ctx.clearRect(0, geo.horizon, geo.W, geo.H - geo.horizon);
}
