// The flow chart of the build: for every cell, how far it is from the funnels' mouths when travelling inside
// the letters. The mark fills in that order, so the pixels run up the strokes instead of appearing all over.
import { FEEDS } from './config.ts';
import { share } from './maths.ts';
import type { Raster } from './raster.ts';
import type { Family, Geometry, LogoData } from './types.ts';

/** Where one funnel enters the letters, and how far its mouth may reach to each side, in cells. */
export interface Feed {
  col: number;
  family: Family;
  left: number;
  right: number;
}

export interface Flow {
  /** The charted window of the grid. */
  cols: number;
  rows: number;
  row0: number;
  /** The letters' lowest row of cells. */
  feetRow: number;
  feeds: Feed[];
  /** Distance of every cell of the window from the feeds, in cells. */
  dist: Float32Array;
  /** The distances of the cells inside the letters, ascending; `far` is the last. */
  sorted: Float32Array;
  far: number;
}

// The eight neighbours of a cell as [column step, row step, length].
const AROUND = [[-1, -1, 1.414], [0, -1, 1], [1, -1, 1.414], [-1, 0, 1], [1, 0, 1], [-1, 1, 1.414], [0, 1, 1], [1, 1, 1.414]];

function placeFeeds(geo: Geometry): Feed[] {
  const cols = FEEDS.map(f => Math.round((geo.xMid + f.x * geo.s1) / geo.cell));
  const mouth = Math.round((0.1 * geo.W) / geo.cell);
  const upTo = (a: number, b: number) => Math.min(mouth, Math.floor((b - a) / 2) - 1);   // never into its neighbour's
  return FEEDS.map((f, i) => ({
    col: cols[i],
    family: f.family,
    left: i ? upTo(cols[i - 1], cols[i]) : mouth,
    right: i < cols.length - 1 ? upTo(cols[i], cols[i + 1]) : mouth,
  }));
}

// Shortest distances from the seeds, spreading cell to cell. Leaving the letter is slow, so loose bricks fill last.
function spread(cols: number, rows: number, inside: (i: number) => boolean, seeds: number[]) {
  const dist = new Float32Array(cols * rows).fill(Infinity), buckets: number[][] = [];
  const push = (i: number, d: number) => {
    if (d < dist[i]) { dist[i] = d; (buckets[Math.round(d)] ||= []).push(i); }
  };
  const visit = (i: number) => {
    const q = i % cols, r = (i - q) / cols;
    for (const [dq, dr, step] of AROUND) {
      const nq = q + dq, nr = r + dr;
      if (nq < 0 || nr < 0 || nq >= cols || nr >= rows) continue;
      const j = nr * cols + nq;
      push(j, dist[i] + step * (inside(j) ? 1 : 6));
    }
  };
  seeds.forEach(i => push(i, 0));
  for (let d = 0; d < buckets.length; d++) {
    for (const i of buckets[d] || []) if (Math.round(dist[i]) === d) visit(i);   // else: an older, longer route to this cell
  }
  return dist;
}

export function chart(geo: Geometry, data: LogoData, raster: Raster): Flow {
  const { cell, yMark, s1 } = geo;
  const cols = Math.ceil(geo.W / cell), row0 = Math.floor((yMark - 130 * s1) / cell), rows = Math.ceil((860 * s1) / cell);
  const px = raster.paint({ cols, rows, col0: 0, row0, ox: geo.xMid, oy: yMark, scale: s1, cell, open: 0, t: 0, solid: true });
  const inside = (i: number) => px[i * 4 + 3] > 100;
  const feetRow = Math.round((yMark + data.cap * s1) / cell) - 1, feeds = placeFeeds(geo);
  const seeds: number[] = [];
  for (const f of feeds) {
    for (let q = f.col - 2; q <= f.col + 2; q++) {
      for (let r = feetRow - row0 - 1; r <= feetRow - row0; r++) if (inside(r * cols + q)) seeds.push(r * cols + q);
    }
  }
  const dist = spread(cols, rows, inside, seeds);
  const sorted = dist.filter((d, i) => inside(i) && d < Infinity).sort();
  return { cols, rows, row0, feetRow, feeds, dist, sorted, far: sorted[sorted.length - 1] || 1 };
}

/** How much of the mark is filled once the flow has travelled `reach` cells, 0 to 1. */
export const filled = (flow: Flow, reach: number) => share(flow.sorted, reach);
