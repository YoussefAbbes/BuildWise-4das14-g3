// Stage 3: the letters, in pixels. They fill along their strokes from the feet, then the mark shrinks and
// expands into the name, then the wipe takes the pixels away from left to right.
import { FRONT, PALE, SPARK, TIME } from './config.ts';
import { bayer, hash, mix } from './maths.ts';
import type { Plan } from './opening.ts';
import type { Scene } from './scene.ts';

// A cell while the flow is filling the mark. `f` is how far the flow is past it, in lengths of the flow's head:
// not reached yet below 0, loose and bright inside the head, its own colour behind it.
function arriving(colour: string, f: number, col: number, row: number) {
  if (f <= 0) return null;
  if (f >= 1) return colour;
  if (f * 16 < bayer(col, row) + 1) return null;
  if (f >= 0.6) return colour;
  return hash(col, row + 99) < 0.5 ? SPARK : PALE;
}

export function drawLetters(ctx: CanvasRenderingContext2D, scene: Scene, plan: Plan) {
  if (plan.t < TIME.build[0]) return;
  const { geo, flow, raster } = scene, { cols, rows, row0 } = flow, { cell } = geo, size = cell - geo.gap;
  const px = raster.paint({
    cols, rows, col0: 0, row0, cell, open: plan.open, t: plan.t,
    ox: mix(geo.xMid, geo.x0, plan.open), oy: mix(geo.yMark, geo.yCap, plan.open), scale: mix(geo.s1, geo.s0, plan.open),
  });

  const colourOf = (q: number, r: number) => {
    const row = r + row0, colour = raster.tone(px, (r * cols + q) * 4, q, row, cell);
    if (!colour) return null;
    if (plan.building < 1) return arriving(colour, (plan.reach - flow.dist[r * cols + q]) / FRONT, q, row);
    if (q * cell < plan.wipe + 4 * cell) return hash(q, row + 7) < 0.5 ? PALE : SPARK;   // the wipe's bright edge
    return colour;
  };

  for (let r = 0; r < rows; r++) {
    for (let q = 0; q < cols; q++) {
      if (!px[(r * cols + q) * 4 + 3] || q * cell < plan.wipe) continue;   // empty, or already smoothed by the wipe
      const colour = colourOf(q, r);
      if (!colour) continue;
      ctx.fillStyle = colour;
      ctx.fillRect(q * cell, (r + row0) * cell, size, size);
    }
  }
}
