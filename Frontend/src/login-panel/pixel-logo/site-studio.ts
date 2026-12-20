// The architects' studio at the left end: a small room seen with its front wall taken away. A floor plan on the
// wall, shelves, a drafting table, a scale model, three architects. 41 units wide, 26 tall.
import { ARCHITECT, BRACE, BRICK, CONC, GLASS, GLINT, OCHRE, LIGHT, SHADE, STEEL, WALL, walking, type Brush } from './site-brush.ts';

// Back wall, two side walls and a flat roof.
function shell(b: Brush) {
  b.rect(1, 1, 39, 23, WALL);
  for (const x of [0, 39]) b.rect(x, 1, 2, 23, CONC);
  b.rect(0, 24, 41, 2, CONC);
  b.rect(0, 24, 41, 1, SHADE);
}

// A floor plan in pale lines on a blue sheet, pinned to the wall.
function plan(b: Brush) {
  b.rect(4, 12, 15, 10, GLASS);
  for (const [xa, ya, xb, yb] of [[5, 13, 17, 13], [17, 13, 17, 20], [17, 20, 5, 20], [5, 20, 5, 13], [11, 13, 11, 17], [11, 17, 17, 17]]) {
    b.line(xa, ya, xb, yb, LIGHT);
  }
}

// Two shelves: rolled plans and a box above, a row of books below.
function shelves(b: Brush) {
  for (const y of [14, 19]) b.rect(22, y, 15, 1, BRACE);
  b.rect(23, 20, 4, 1, GLINT);
  b.rect(29, 20, 3, 2, OCHRE);
  b.rect(33, 20, 3, 1, GLINT);
  [BRICK, GLASS, STEEL, OCHRE, GLASS, BRICK].forEach((colour, i) => b.rect(23 + 2 * i, 15, 1, 2 + (i % 2), colour));
}

// A drafting table (a tilted board with a blue sheet) and a table with a scale model of a building.
function tables(b: Brush) {
  b.rect(4, 1, 1, 5, STEEL);
  b.rect(9, 1, 1, 8, STEEL);
  b.line(3, 6, 11, 10, BRACE);
  b.line(4, 8, 10, 11, GLASS);
  for (const x of [22, 33]) b.rect(x, 1, 1, 5, STEEL);
  b.rect(21, 6, 14, 1, BRACE);
  b.rect(24, 7, 5, 4, CONC);
  b.rect(25, 11, 3, 2, CONC);
  b.rect(30, 7, 3, 2, CONC);
}

/** Three architects: one at the drafting table, one crossing the room, one pointing at the model. */
export function studio(b: Brush, life: number) {
  shell(b);
  plan(b);
  shelves(b);
  tables(b);
  b.sprite(12, 1, ARCHITECT.stand, true);
  b.sprite(15 + 3 * life, 1, ARCHITECT[walking(life)]);
  b.sprite(35, 1, ARCHITECT.point, true);
}
