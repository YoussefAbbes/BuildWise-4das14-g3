// Small marks drawn in squares, the way the picture above is: each is a little map of X and dots.

/** The outline of a pixel map as one SVG path: a rectangle per run of X in each row. */
export function pixelPath(rows: readonly string[]) {
  return rows
    .flatMap((row, y) => [...row.matchAll(/X+/g)].map(run => `M${run.index} ${y}h${run[0].length}v1h-${run[0].length}z`))
    .join('');
}

/** An opening quotation mark, a pause sign and a play sign. */
export const QUOTE = ['..XX...XX', '.XX...XX.', 'XXX..XXX.', 'XXXX.XXXX', 'XXXX.XXXX'];
export const PAUSE = ['XX..XX', 'XX..XX', 'XX..XX', 'XX..XX', 'XX..XX', 'XX..XX'];
export const PLAY = ['X.....', 'XXX...', 'XXXXX.', 'XXXXX.', 'XXX...', 'X.....'];
