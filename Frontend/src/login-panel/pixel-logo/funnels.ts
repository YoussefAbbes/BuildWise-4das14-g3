// Stage 2: three funnels draw the heap's pixels up to the letters' feet: a wide mouth on the heap, its sides
// curving inward to a narrow neck, filled with pixels. Gaps travel up through them at one speed. The head reaches
// the feet as the build starts; the tail leaves the ground as the heap empties and reaches the feet as the build ends.
// While the letters fill, the view climbs: the ground sinks by `plan.cam` and the funnels follow the letters up.
import { NECK, PALE, SPARK, SPEED, TIME, type Shades } from './config.ts';
import type { Feed } from './flow.ts';
import { heapHeight } from './heap.ts';
import { clamp01, hash } from './maths.ts';
import type { Plan } from './opening.ts';
import type { Scene } from './scene.ts';

// One row in four is left empty, offset on alternate columns. `moved` grows with time, so the gaps travel
// upward and the flow is seen to move.
const isGap = (across: number, moved: number) => (moved + (across & 1 ? 2 : 0)) % 4 === 0;

// Mostly the letter's own shades, with more gold and pale pixels than at rest.
function flowColour(n: number, family: Shades['r']) {
  if (n < 0.12) return SPARK;
  if (n < 0.2) return PALE;
  return family[n < 0.55 ? 0 : n < 0.8 ? 2 : 1];
}

export function drawFunnels(ctx: CanvasRenderingContext2D, scene: Scene, plan: Plan) {
  const { t, starts, empties, heap } = plan;
  if (t <= starts || t >= TIME.build[1]) return;
  const { pile, flow } = scene, { cell, size } = pile, { feetRow } = flow;
  // The heap sinks with the view while the letters stay: the funnels stretch after them, their necks growing long.
  const groundRow = pile.groundRow + plan.cam / cell, reach = groundRow - feetRow, transit = TIME.build[0] - starts;
  const step = Math.floor(t * SPEED);
  const head = groundRow - (reach * (t - starts)) / transit, tail = groundRow - (reach * Math.max(0, t - empties)) / transit;
  const top = Math.max(Math.ceil(head), feetRow + 1), bottom = Math.min(Math.floor(tail), groundRow);
  const surface = (col: number) => groundRow - heapHeight(pile, heap, col);

  // One row of one funnel: every cell between its two sides, minus the travelling gaps and what the heap covers.
  const drawRow = (feed: Feed, row: number, flare: number) => {
    const from = feed.col - Math.round(NECK + (feed.left - NECK) * flare);
    const to = feed.col + Math.round(NECK + (feed.right - NECK) * flare);
    for (let col = from; col <= to; col++) {
      if (isGap(col - feed.col, row + step) || row > surface(col)) continue;
      ctx.fillStyle = flowColour(hash(col, row + step), scene.raster.shade[feed.family]);
      ctx.fillRect(col * cell, row * cell, size, size);
    }
  };

  for (const feed of flow.feeds) {
    const length = Math.max(1, surface(feed.col) - feetRow);
    for (let row = top; row <= bottom; row++) {
      drawRow(feed, row, Math.pow(clamp01((row - feetRow) / length), 2.6));   // flare: 0 in the neck, 1 on the heap
    }
  }
}
