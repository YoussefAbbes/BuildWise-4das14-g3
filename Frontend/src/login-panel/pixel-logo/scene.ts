// Everything worked out once per panel size: measures, the flow chart, the heap's place, the site and the street
// that come before the heap, the picture's layers and the dissolve into the white lower half.
import { PICTURE } from './config.ts';
import { chart, type Flow } from './flow.ts';
import type { Pile } from './heap.ts';
import type { Layers } from './layers.ts';
import { starsOf, type Star } from './backdrop.ts';
import { climbOf, lotOf, newBlend, paintPicture, type Blend, type Layer } from './picture.ts';
import { planPrelude } from './prelude.ts';
import type { Raster } from './raster.ts';
import type { Geometry, LogoData } from './types.ts';

export interface Scene {
  data: LogoData;
  geo: Geometry;
  raster: Raster;
  flow: Flow;
  pile: Pile;
  /** The site and the street: what the heap is before the logo is built from it. */
  prelude: ReturnType<typeof planPrelude>;
  /** How far the view climbs with the letters, in CSS pixels on the grid. */
  climb: number;
  /** The stars of the picture's sky, which twinkle. */
  stars: Star[];
  /** The picture: its layers behind the scene, far to near (the sky first), and the one in front. */
  back: Layer[];
  front: Layer | null;
  /** The dissolve into the white lower half. */
  blend: Blend | null;
  /** The lens's own pixels. */
  glass: ImageData;
}

// How tall the heap is, in CSS pixels, and how far below the letters' feet its top lies, in cells.
const heapTall = (H: number) => Math.min(H * 0.06, 52);
const DROP = 16;

// `sky` is the part of the panel the picture fills: from the panel's top down to where the white lower half begins.
function measure(stage: HTMLElement, box: HTMLElement, sky: HTMLElement, data: LogoData): Geometry | null {
  const p = stage.getBoundingClientRect(), b = box.getBoundingClientRect();
  if (!p.width || !b.width) return null;
  const W = p.width, H = p.height, x0 = b.left - p.left;
  const dpr = Math.min(devicePixelRatio || 1, 2);
  const cell = Math.round(Math.min(4, Math.max(2, Math.round(W / 340))) * dpr) / dpr;   // 2 px squares on a 680 px panel, whole on the screen (125 %, 150 %)
  const s0 = b.width / data.wordEnd;                                     // the name at rest fills the box
  const s1 = Math.min((0.78 * (W - 2 * x0)) / data.markWidth, (H * 0.3) / data.cap);
  const horizon = Math.round((sky.getBoundingClientRect().bottom - p.top) / cell) * cell;
  const ground = horizon - (PICTURE.below * W) / 680;                    // the scene stands this far above the white
  return {
    W, H, dpr, cell, gap: 0,                                              // no gap at any size: on panels over 850 px it let the sky through and the site looked faded
    x0, s0, yCap: b.top - p.top - data.top * s0,
    s1, xMid: (W - data.markWidth * s1) / 2,                             // built in the middle of the panel
    yMark: ground - heapTall(H) - (DROP - 1) * cell - data.cap * s1,     // so that the heap under it lies on that ground
    horizon,
    radius: Math.min(64, Math.max(40, W * 0.09)),
    box: { x: x0, y: b.top - p.top, w: b.width, h: b.height },
  };
}

// The heap lies under the middle of the mark, a little wider than it, 16 cells below the letters' feet.
function pileUnder(geo: Geometry, data: LogoData, feetRow: number): Pile {
  const half = (data.markWidth * geo.s1) / 2, tall = heapTall(geo.H) / geo.cell;
  return {
    cell: geo.cell, size: geo.cell - geo.gap, centre: geo.xMid + half, half: half + 12 * geo.cell,
    tall, groundRow: feetRow + Math.round(tall) + DROP,
  };
}

/** The part of the scene that needs no page: the flow chart, the heap's place, what comes before the heap, and
 *  how far the view will climb. */
export function chartScene(geo: Geometry, data: LogoData, raster: Raster) {
  const flow = chart(geo, data, raster), pile = pileUnder(geo, data, flow.feetRow), climb = climbOf(geo, pile);
  return { data, geo, raster, flow, pile, prelude: planPrelude(pile, raster.shade), climb, stars: starsOf(lotOf(geo, pile, climb)) };
}

/** Measures the panel, sizes the layers to it and prepares the scene; null while the panel has no size. */
export function buildScene(layers: Layers, stage: HTMLElement, box: HTMLElement, sky: HTMLElement, data: LogoData, raster: Raster): Scene | null {
  const geo = measure(stage, box, sky, data);
  if (!geo) return null;
  const { canvas, svg, name, glass, gctx } = layers;
  canvas.width = Math.round(geo.W * geo.dpr);
  canvas.height = Math.round(geo.H * geo.dpr);
  svg.setAttribute('viewBox', `0 0 ${geo.W} ${geo.H}`);
  name.setAttribute('transform', `translate(${geo.x0} ${geo.yCap}) scale(${geo.s0})`);
  glass.width = glass.height = Math.round(geo.radius * 2 * geo.dpr);
  glass.style.width = glass.style.height = geo.radius * 2 + 'px';
  const charted = chartScene(geo, data, raster);
  return {
    ...charted, ...paintPicture(geo, charted.pile, charted.climb), blend: newBlend(geo),
    glass: gctx.createImageData(glass.width, glass.width),
  };
}
