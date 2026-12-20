// How the pixels are made: the letters are drawn very small, one canvas pixel per grid cell, and that tiny
// picture is read back; each of its pixels becomes one square on the panel. Cheap enough to do every frame.
// The red letters go in the red channel and the black ones in the blue channel, so one read tells both
// coverage (alpha) and colour.
import { PALE, SPARK, TIME, shades, type Shades } from './config.ts';
import { bandPath } from './layers.ts';
import { bayer, clamp01, easeOut, hash, lumps } from './maths.ts';
import type { LogoData, Rect } from './types.ts';

/** The window of the grid to draw (`cols` x `rows` cells from `col0`, `row0`), where the letters stand in it
 *  (`ox`, `oy`, `scale`, in CSS pixels) and how far the mark has opened into the name (`open`, 0 to 1). */
interface View {
  cols: number;
  rows: number;
  col0: number;
  row0: number;
  ox: number;
  oy: number;
  scale: number;
  cell: number;
  open: number;
  t: number;
  /** Letters without their brick joints and loose bricks: for charting the flow. */
  solid?: boolean;
}

export interface Raster {
  shade: Shades;
  /** RGBA of the window, four bytes per cell. */
  paint(view: View): Uint8ClampedArray;
  /** One cell's colour from its coverage and its place on the grid, or null where the cell stays empty.
   *  `wave` shifts the clumps of shade; the lens uses it to make them drift. */
  tone(px: Uint8ClampedArray, off: number, col: number, row: number, cell: number, wave?: number): string | null;
}

export function createRaster(data: LogoData, passes: number[]): Raster {
  const tiny = document.createElement('canvas'), c = tiny.getContext('2d', { willReadFrequently: true })!;
  const shape = {
    b: new Path2D(data.b.d), w: new Path2D(data.w.d), band: new Path2D(bandPath(data)),
    uild: data.uild.map(d => new Path2D(d)), ise: data.ise.map(d => new Path2D(d)),
  };
  const shade = shades();
  const cut = (list: Rect[]) => {
    c.globalCompositeOperation = 'destination-out';
    list.forEach(r => c.fillRect(...r));
    c.globalCompositeOperation = 'source-over';
  };

  // The B and the W, with their bricks unless `solid`.
  function mark(v: View, place: (shift: number) => void) {
    place(0);
    c.fillStyle = '#f00';
    c.fill(shape.b);
    if (!v.solid) { cut(data.b.cuts); data.b.loose.forEach(r => c.fillRect(...r)); }
    place(data.wShift * v.open);
    c.fillStyle = '#00f';
    c.fill(shape.w);
    if (!v.solid) { c.save(); c.clip(shape.band); cut(data.w.cuts); c.restore(); }
  }

  // The rest of the name: "uild" comes in letter by letter as the W clears it, "ise" keeps its place behind the W.
  function rest(v: View, place: (shift: number) => void) {
    place(0);
    c.fillStyle = '#f00';
    shape.uild.forEach((path, i) => { c.globalAlpha = clamp01((v.open - passes[i]) / 0.12); c.fill(path); });
    place(data.wShift * (v.open - 1));
    c.fillStyle = '#00f';
    shape.ise.forEach((path, i) => {
      c.globalAlpha = easeOut(clamp01((v.t - (TIME.open[1] - 0.3) - i * 0.09) / 0.3));
      c.fill(path);
    });
    c.globalAlpha = 1;
  }

  function paint(v: View) {
    if (tiny.width < v.cols || tiny.height < v.rows) {
      tiny.width = Math.max(tiny.width, v.cols);
      tiny.height = Math.max(tiny.height, v.rows);
    }
    const k = v.scale / v.cell;
    const place = (shift: number) => c.setTransform(k, 0, 0, k, (v.ox + shift * v.scale) / v.cell - v.col0, v.oy / v.cell - v.row0);
    c.setTransform(1, 0, 0, 1, 0, 0);
    c.clearRect(0, 0, v.cols, v.rows);
    mark(v, place);
    if (v.open > 0) rest(v, place);
    return c.getImageData(0, 0, v.cols, v.rows).data;
  }

  return { shade, paint, tone: toneWith(shade) };
}

/** Raster.tone for these shades. Needs no canvas. */
export function toneWith(shade: Shades): Raster['tone'] {
  return (px, off, col, row, cell, wave = 0) => {
    const cover = px[off + 3] / 255;
    if (cover < 0.04) return null;
    const n = hash(col, row), edge = 0.5 + ((bayer(col, row) - 7.5) / 16) * 0.7;
    if (cover < edge) return n < 0.1 ? SPARK : null;                     // a few loose gold pixels just off the edge
    if (n < 0.03) return PALE;
    const family = px[off] >= px[off + 2] ? shade.r : shade.k;
    if (n > 0.985) return family[3];
    const clump = lumps((col * cell) / 15, (row * cell) / 15) * 0.65 + lumps((col * cell) / 6 + 40, (row * cell) / 6) * 0.35 + wave;
    return family[clump < 0.36 ? 1 : clump < 0.62 ? 0 : 2];
  };
}
