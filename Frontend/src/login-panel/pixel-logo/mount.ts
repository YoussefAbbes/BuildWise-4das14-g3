// BuildWise pixel logo. A heap of pixels gathers under the middle of the panel; its pixels are drawn up three
// funnels into the feet of the B and the W and on along the letters' strokes, at a steady pace, until the mark
// stands; still in pixels, it shrinks and expands to both sides into the name; a wipe from left to right then
// smooths the pixels into the crisp vector name. Over the name, a lens follows the pointer and shows the pixel
// layer again, magnified. No library, no framework: the React wrapper is ../panel/PixelLogo.tsx.
//
//   const logo = mountPixelLogo(stage, box, sky, BW_LOGO, phase => ...);
//   logo.play()             run the opening from the start
//   logo.seek(seconds)      draw one exact moment of the opening (for stills and checks)
//   logo.lens(0.3, 0.5)     put the lens at that fraction of the name's box; logo.lens(null) takes it away
//   logo.destroy()
//
// `stage` is an empty element that covers the whole panel (the effect fills it); `box` is the element where
// the name rests, and where the lens works; `sky` is an element whose bottom edge is where the picture ends and
// the panel's white lower half begins.
import { shootingAt } from './backdrop.ts';
import { PICTURE, TIME } from './config.ts';
import { createLayers, letterPasses } from './layers.ts';
import { aimLens, drawLens, newLens, stepLens } from './lens.ts';
import { drawOpening, planAt } from './opening.ts';
import { createRaster } from './raster.ts';
import { buildScene, type Scene } from './scene.ts';
import type { LogoData } from './types.ts';

/** 'building' until the wipe has left the crisp name, then 'open'. */
export type Phase = 'building' | 'open';

export interface PixelLogo {
  play(): void;
  seek(seconds: number): void;
  lens(fx: number | null, fy?: number): void;
  destroy(): void;
}

type Aim = (fx: number, fy: number, steered: boolean) => void;

// Pointer, touch and keyboard on the name's box. `aim` takes a place in the box as fractions of its size.
function bindPointer(box: HTMLElement, aim: Aim, away: () => void, signal: AbortSignal) {
  const at = (e: PointerEvent) => {
    const b = box.getBoundingClientRect();
    aim((e.clientX - b.left) / b.width, (e.clientY - b.top) / b.height, true);
  };
  box.style.cursor = 'none';                                             // the lens is the pointer here
  box.addEventListener('pointermove', e => { if (e.pointerType !== 'touch' || e.buttons) at(e); }, { signal });
  box.addEventListener('pointerdown', at, { signal });
  box.addEventListener('pointerleave', away, { signal });
  box.addEventListener('pointerup', e => { if (e.pointerType === 'touch') away(); }, { signal });
  box.addEventListener('pointercancel', away, { signal });
  box.addEventListener('focus', () => aim(0.5, 0.5, false), { signal });
  box.addEventListener('blur', away, { signal });
}

export function mountPixelLogo(stage: HTMLElement, box: HTMLElement, sky: HTMLElement, data: LogoData, onPhase: (phase: Phase) => void): PixelLogo {
  const layers = createLayers(stage, data);
  const raster = createRaster(data, letterPasses(layers.svg, data));
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const lens = newLens(), off = new AbortController(), seed = Math.floor(Math.random() * 1000);   // this visit's shooting stars
  let scene: Scene | null = null, phase: Phase | null = null;
  let t: number = TIME.end, playing = false, raf = 0, last = 0, clock = 0, drawn = 0, restAt = -1;

  // Seconds since the name came to rest, less than nothing while the opening runs: the shooting stars wait for it.
  function resting() {
    if (t < TIME.end) restAt = -1;
    else if (restAt < 0) restAt = clock;
    return restAt < 0 ? -1 : clock - restAt;
  }

  // The scene for the panel's size now.
  function measure() {
    scene = buildScene(layers, stage, box, sky, data, raster) ?? scene;
    render();
  }

  function render() {
    if (!scene) return;
    drawOpening(layers, scene, planAt(t, scene), { time: clock, rest: resting(), seed });
    drawLens(layers, lens, scene, clock);
    drawn = clock;
    const now: Phase = t >= TIME.wipe[1] ? 'open' : 'building';
    if (now !== phase) onPhase((phase = now));
  }

  // The opening's own clock: it stops at the end.
  function advance(dt: number) {
    if (!playing) return;
    t += dt;
    if (t >= TIME.end) { t = TIME.end; playing = false; }
  }
  // Every frame is drawn while the opening, the lens or a shooting star moves. Otherwise only the dissolve drifts
  // and the stars twinkle, slowly: a few frames a second are enough, and none for someone who asked for reduced motion.
  const busy = () => playing || lens.on || lens.size > 0 || shootingAt(resting(), seed) !== null;
  const drifting = () => PICTURE.drift > 0 && !reduced.matches;
  const due = () => busy() || clock - drawn >= 1 / 12;
  const alive = () => busy() || drifting();
  function tick(dt: number) {
    advance(dt);
    if (!reduced.matches) clock += dt;
    if (scene) stepLens(lens, dt, scene.geo.box, clock, reduced.matches);
  }
  function frame(now: number) {
    tick(Math.min(0.05, (now - last) / 1000));
    last = now;
    if (due()) render();
    raf = alive() ? requestAnimationFrame(frame) : 0;
  }
  const wake = () => { if (!raf) { last = performance.now(); raf = requestAnimationFrame(frame); } };

  const aim: Aim = (fx, fy, steered) => {
    if (!scene) return;
    aimLens(lens, scene.geo.box, fx, fy, steered, t >= TIME.end);
    wake();
  };
  const away = () => { lens.on = false; wake(); };

  const api: PixelLogo = {
    play() {
      if (reduced.matches) return api.seek(TIME.end);
      t = 0; playing = true; lens.on = false; lens.size = 0;
      render(); wake();
    },
    seek(seconds) { playing = false; t = Math.min(TIME.end, Math.max(0, seconds)); render(); },
    lens(fx, fy = 0.5) {                                                 // for checks: place it without a pointer, at once
      lens.on = false; lens.size = 0;
      if (fx !== null) { aim(fx, fy, true); lens.size = 1; }
      render();
    },
    destroy() { cancelAnimationFrame(raf); observer.disconnect(); off.abort(); stage.replaceChildren(); },
  };

  bindPointer(box, aim, away, off.signal);
  const observer = new ResizeObserver(measure);
  observer.observe(stage);
  observer.observe(sky);
  measure();
  wake();
  return api;
}
