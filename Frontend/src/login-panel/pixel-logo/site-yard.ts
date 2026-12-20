// The middle of the panorama: four buildings at four stages of construction, three tower cranes each lowering
// a pallet onto one of them, a concrete mixer, and the crew at work on every level. In units from the panorama's
// left edge; the highest point is the middle crane's head at 77.
import { block, floorY, scaffold, wallGoingUp, type Block } from './site-buildings.ts';
import { crane, hoist, type Crane } from './site-cranes.ts';
import { mixer } from './site-machines.ts';
import { WORKER, walking, type Brush } from './site-brush.ts';

// Left to right: a bare frame, the tallest (three brick floors and a frame), a lower one, one barely out of the ground.
const FRAME: Block = { x: 48, w: 26, brick: 0, frame: 3 };
const TALLEST: Block = { x: 96, w: 34, brick: 3, frame: 1 };
const LOWER: Block = { x: 146, w: 26, brick: 2, frame: 1 };
const NEW: Block = { x: 180, w: 24, brick: 1, frame: 0 };

// Each crane stands right of the building it serves, its arm over it.
const CRANES: Crane[] = [
  { x: 80, tall: 56, reach: 34, counter: 9 },
  { x: 136, tall: 70, reach: 44, counter: 12 },
  { x: 210, tall: 44, reach: 32, counter: 9 },
];

// Over the second of life every trolley runs out along its arm while its pallet comes down onto the open floor.
function hoists(b: Brush, life: number) {
  const eased = life * life * (3 - 2 * life);
  hoist(b, CRANES[0], 12 + 8 * eased, 10 + 8 * eased);
  hoist(b, CRANES[1], 14 + 12 * eased, 12 + 8 * eased);
  hoist(b, CRANES[2], 14 + 4 * eased, 20 + 4 * eased);
}

// Sixteen workers. On each open floor someone guides the pallet down, arm raised.
function crew(b: Brush, life: number) {
  const step = WORKER[walking(life)];
  b.sprite(56, floorY(1), WORKER.stand);                                 // the bare frame
  b.sprite(62 + 3 * life, floorY(2), step);
  b.sprite(67, floorY(3), WORKER.point, true);
  b.sprite(90, floorY(2), WORKER.stand);                                 // the tallest: scaffold, frame floor, roof, door
  b.sprite(109 + 4 * life, floorY(3), step);
  b.sprite(124, floorY(3), WORKER.stand, true);
  b.sprite(117, floorY(4), WORKER.point, true);
  b.sprite(119 - 3 * life, 1, step, true);
  b.sprite(159, floorY(2), WORKER.stand);                                // the lower one
  b.sprite(168 - 3 * life, floorY(2), step, true);
  b.sprite(174 + 2 * life, 1, step);
  b.sprite(193, floorY(1), WORKER.stand, true);                          // the new one
  b.sprite(199, floorY(1), WORKER.point, true);
}

export function yard(b: Brush, life: number) {
  scaffold(b, 89, 3);
  [FRAME, TALLEST, LOWER, NEW].forEach(each => block(b, each));
  wallGoingUp(b, 98, floorY(3));
  wallGoingUp(b, 148, floorY(2));
  wallGoingUp(b, 182, floorY(1));
  CRANES.forEach(each => crane(b, each));
  hoists(b, life);
  mixer(b, 51);
  crew(b, life);
}
