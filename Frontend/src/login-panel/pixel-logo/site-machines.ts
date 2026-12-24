// The machines on the site, each drawn from the x of its left end, standing on the ground.
import { BRACE, BRICK, CONC, DARK, GLASS, OCHRE, SHADE, STEEL, VEST, type Brush } from './site-brush.ts';

function wheel(b: Brush, x: number, size: number) {
  b.rect(x, 1, size, size, DARK);
  b.rect(x + 1, 2, size - 2, size - 2, STEEL);
}

// A lorry's chassis and cab, 18 long, the cab at the right end in `colour`.
function lorry(b: Brush, x: number, colour: number) {
  b.rect(x, 3, 18, 1, STEEL);
  for (const at of [x + 2, x + 13]) wheel(b, at, 3);
  b.rect(x + 13, 4, 5, 6, colour);
  b.rect(x + 14, 7, 3, 2, GLASS);
}

/** An excavator facing right: tracks, engine, cab, a boom reaching 21 units ahead. Its bucket dips with `life`. */
export function excavator(b: Brush, x: number, life: number) {
  b.rect(x, 1, 13, 3, DARK);
  for (const at of [x + 2, x + 6, x + 10]) b.rect(at, 2, 1, 1, STEEL);
  b.rect(x + 1, 4, 11, 1, BRACE);
  b.rect(x + 1, 5, 5, 4, OCHRE);
  b.rect(x + 6, 5, 5, 7, OCHRE);
  b.rect(x + 7, 8, 3, 3, GLASS);
  const endX = x + 21, endY = 15 - 2 * Math.sin(life * Math.PI);         // where the stick ends
  for (const up of [0, 1]) {
    b.line(x + 10, 7 + up, x + 16, 18 + up, OCHRE);
    b.line(x + 16, 18 + up, endX, endY + up, OCHRE);
  }
  b.rect(endX - 2, endY - 3, 4, 3, STEEL);
}

/** A dump truck facing right, its bed half full of sand. */
export function truck(b: Brush, x: number) {
  lorry(b, x, VEST);
  b.rect(x, 4, 12, 5, CONC);
  b.rect(x, 8, 12, 1, SHADE);
  b.rect(x + 1, 9, 10, 1, BRACE);
  b.rect(x + 3, 10, 6, 1, BRACE);
}

/** A concrete mixer facing right: a striped drum, a chute at the back. */
export function mixer(b: Brush, x: number) {
  lorry(b, x, BRICK);
  b.rect(x + 1, 5, 11, 5, CONC);
  b.rect(x + 2, 4, 9, 7, CONC);
  for (const at of [x + 3, x + 7]) b.line(at, 4, at + 2, 10, VEST);
  b.line(x, 6, x - 2, 3, STEEL);
}

/** A wheel loader facing left, its bucket low in front. */
export function loader(b: Brush, x: number) {
  for (const at of [x + 4, x + 11]) wheel(b, at, 4);
  b.rect(x + 4, 4, 12, 4, OCHRE);
  b.rect(x + 9, 8, 5, 5, OCHRE);
  b.rect(x + 10, 10, 3, 2, GLASS);
  for (const up of [0, 1]) b.line(x + 6, 6 + up, x + 2, 3 + up, STEEL);
  b.rect(x, 1, 3, 4, STEEL);
  b.rect(x - 1, 1, 1, 2, STEEL);
}
