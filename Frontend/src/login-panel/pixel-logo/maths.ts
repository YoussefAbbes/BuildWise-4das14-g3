// Small pure helpers: easing, and noise that gives the same answer every time for the same cell.

export const clamp01 = (v: number) => Math.min(1, Math.max(0, v));
/** How far `t` is through the stretch from a to b, 0 to 1. */
export const span = (t: number, [a, b]: readonly [number, number]) => clamp01((t - a) / (b - a));
export const easeInOut = (p: number) => (p < 0.5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2);
export const easeOut = (p: number) => 1 - Math.pow(1 - p, 3);
export const mix = (a: number, b: number, p: number) => a + (b - a) * p;

const rgbCache = new Map<string, number>();
/** '#9b2c2c' -> 0x9b2c2c */
export function rgb(hex: string) {
  let value = rgbCache.get(hex);
  if (value === undefined) rgbCache.set(hex, (value = parseInt(hex.slice(1), 16)));
  return value;
}

/** The share of an ascending list that is at or below `limit`, 0 to 1. */
export function share(sorted: Float32Array, limit: number) {
  let lo = 0, hi = sorted.length;
  while (lo < hi) {
    const mid = (lo + hi) >> 1;
    if (sorted[mid] <= limit) lo = mid + 1; else hi = mid;
  }
  return lo / Math.max(1, sorted.length);
}

const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5];
/** Ordered-dither threshold of a cell, 0 to 15. */
export const bayer = (col: number, row: number) => BAYER[(row & 3) * 4 + (col & 3)];

/** Repeatable noise per cell, 0 to 1. */
export function hash(x: number, y: number) {
  let h = Math.imul(x, 374761393) + Math.imul(y, 668265263);
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}

/** The same noise, smooth: neighbouring cells agree and form clumps. */
export function lumps(x: number, y: number) {
  const xi = Math.floor(x), yi = Math.floor(y), fx = x - xi, fy = y - yi;
  const u = fx * fx * (3 - 2 * fx), v = fy * fy * (3 - 2 * fy);
  const a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
  return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
}
