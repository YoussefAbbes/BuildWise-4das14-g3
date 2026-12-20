// The opening: what happens when, and its stages drawn in order. First the site and the street (prelude.ts),
// which leave a heap; then the logo is built from that heap while the view climbs into the sky.
import { CITY, CLIMB, FRONT, SPEED, TIME } from './config.ts';
import { filled } from './flow.ts';
import { drawFunnels } from './funnels.ts';
import { drawHeap } from './heap.ts';
import type { Layers } from './layers.ts';
import { drawLetters } from './letters.ts';
import { easeInOut, mix, span } from './maths.ts';
import { STILL, drawBackdrop, drawFront } from './picture.ts';
import { drawPrelude } from './prelude.ts';
import type { Scene } from './scene.ts';
import type { Geometry } from './types.ts';

/** Where every stage stands at one moment. */
export interface Plan {
  t: number;
  /** Progress of the build and of the opening into the name, 0 to 1. */
  building: number;
  open: number;
  /** How far the flow has travelled inside the letters, in cells. */
  reach: number;
  /** When pixels start to leave the heap, and when the last ones leave. */
  starts: number;
  empties: number;
  /** How much of the heap is left, 0 to 1. */
  heap: number;
  /** How far the view has climbed, in CSS pixels on the effect's grid: the ground has sunk by as much. */
  cam: number;
  /** The x the wipe has reached: -Infinity before it starts, Infinity once everything is smooth. */
  wipe: number;
}

function wipeAt(t: number, geo: Geometry) {
  if (t >= TIME.wipe[1]) return Infinity;
  if (t < TIME.wipe[0]) return -Infinity;
  return mix(geo.x0 - 3 * geo.cell, geo.x0 + geo.box.w + 6 * geo.cell, easeInOut(span(t, TIME.wipe)));
}

/** Pixels leave the heap one funnel-length ahead of where they are needed, so the heap is empty exactly when the
 *  last of them are on their way. The flow is linear in time: a steady pace. */
export function planAt(t: number, scene: Scene): Plan {
  const { flow, pile, geo } = scene;
  const far = flow.far + FRONT, pace = far / (TIME.build[1] - TIME.build[0]);   // cells of letter filled per second
  const transit = (pile.groundRow - flow.feetRow) / SPEED, starts = TIME.build[0] - transit;
  const building = span(t, TIME.build), used = filled(flow, (t - starts) * pace - FRONT);
  return {
    t, building, open: easeInOut(span(t, TIME.open)), reach: building * far,
    starts, empties: TIME.build[1] - transit,
    heap: 1 - used,
    cam: Math.round((scene.climb * easeInOut(span(t, CLIMB))) / geo.cell) * geo.cell,
    wipe: wipeAt(t, geo),
  };
}

// The heap on its ground, which sinks as the view climbs, and the funnels that reach from it up to the letters.
function drawGround(ctx: CanvasRenderingContext2D, scene: Scene, plan: Plan) {
  ctx.translate(0, plan.cam);
  drawHeap(ctx, scene.pile, plan.heap, scene.raster.shade);
  ctx.translate(0, -plan.cam);
  drawFunnels(ctx, scene, plan);
}

/** Draws one moment of the opening. `clocks` time what moves by itself: the stars, the dissolve, the shooting stars. */
export function drawOpening(layers: Layers, scene: Scene, plan: Plan, clocks = STILL) {
  const { ctx, svg } = layers, { geo } = scene, { wipe, t } = plan;
  const before = t < CITY.fall[1], pixels = !before && wipe !== Infinity;      // before the heap; the logo still in pixels
  ctx.setTransform(geo.dpr, 0, 0, geo.dpr, 0, 0);
  drawBackdrop(ctx, scene, plan.cam, clocks);
  // The crisp name shows only left of the wipe.
  svg.style.clipPath = wipe === Infinity ? 'none' : `inset(0 ${wipe === -Infinity ? geo.W : Math.max(0, geo.W - wipe)}px 0 0)`;
  if (before) drawPrelude(ctx, scene.pile, scene.raster.shade, scene.prelude, t);
  if (pixels) drawGround(ctx, scene, plan);
  drawFront(ctx, scene, plan.cam, clocks.time);
  if (pixels) drawLetters(ctx, scene, plan);
}
