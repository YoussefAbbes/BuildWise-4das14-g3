// The right end: the project chief dispatching the day's tasks. A task board on posts, the chief pointing the
// way, three workers taking their orders, and the machines already at it: a wheel loader, an excavator loading a
// dump truck. 81 units wide.
import { BRICK, CHIEF, GLASS, OCHRE, LIGHT, STEEL, VEST, WORKER, walking, type Brush } from './site-brush.ts';
import { excavator, loader, truck } from './site-machines.ts';

// The board the tasks hang on: three columns of notes.
function taskBoard(b: Brush) {
  for (const x of [1, 8]) b.rect(x, 1, 1, 6, STEEL);
  b.rect(0, 6, 10, 9, STEEL);
  b.rect(1, 7, 8, 7, LIGHT);
  [[OCHRE, VEST, GLASS], [GLASS, BRICK], [VEST, OCHRE, GLASS]].forEach((notes, column) => {
    notes.forEach((colour, i) => b.rect(1 + 3 * column, 12 - 2 * i, 2, 1, colour));
  });
}

export function dispatch(b: Brush, life: number) {
  taskBoard(b);
  b.sprite(13, 1, CHIEF.point);
  b.sprite(19, 1, WORKER.stand, true);
  b.sprite(23, 1, WORKER.stand, true);
  b.sprite(27 + 3 * life, 1, WORKER[walking(life)]);
  loader(b, 33);
  excavator(b, 50, life);
  truck(b, 63);
}
