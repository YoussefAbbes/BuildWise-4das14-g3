// The three elements the effect draws into, stacked inside the stage: a canvas for the dots and the pixels, an
// SVG for the crisp name, a small round canvas for the lens.
import { shades } from './config.ts';
import type { LogoData, Rect } from './types.ts';

export interface Layers {
  canvas: HTMLCanvasElement;
  ctx: CanvasRenderingContext2D;
  svg: SVGSVGElement;
  /** The group holding the name; its transform places the name in its box. */
  name: SVGGElement;
  glass: HTMLCanvasElement;
  gctx: CanvasRenderingContext2D;
}

/** The slanted band of the W's first stroke, the only part of the W that carries brick joints. */
export const bandPath = (data: LogoData) => `M${data.w.band.map(p => p.join(' ')).join('L')}Z`;

const rects = (list: Rect[]) => list.map(([x, y, w, h]) => `<rect x="${x}" y="${y}" width="${w}" height="${h}"/>`).join('');
const paths = (list: string[]) => list.map(d => `<path d="${d}"/>`).join('');

function nameMarkup(data: LogoData, uid: string, red: string, black: string) {
  return `
    <defs>
      <clipPath id="${uid}-band"><path d="${bandPath(data)}"/></clipPath>
      <mask id="${uid}-b" maskUnits="userSpaceOnUse" x="-120" y="-20" width="800" height="740">
        <rect x="-120" y="-20" width="800" height="740" fill="#fff"/>${rects(data.b.cuts)}</mask>
      <mask id="${uid}-w" maskUnits="userSpaceOnUse" x="500" y="-20" width="1200" height="740">
        <rect x="500" y="-20" width="1200" height="740" fill="#fff"/><g clip-path="url(#${uid}-band)">${rects(data.w.cuts)}</g></mask>
    </defs>
    <g data-part="name">
      <g fill="${red}"><path mask="url(#${uid}-b)" d="${data.b.d}"/>${rects(data.b.loose)}<g data-part="uild">${paths(data.uild)}</g></g>
      <g fill="${black}"><path mask="url(#${uid}-w)" d="${data.w.d}" transform="translate(${data.wShift} 0)"/>${paths(data.ise)}</g>
    </g>`;
}

export function createLayers(stage: HTMLElement, data: LogoData): Layers {
  const canvas = document.createElement('canvas'), glass = document.createElement('canvas');
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  const { r: [red], k: [black] } = shades();                             // the name's two colours, as the palette has them now
  svg.innerHTML = nameMarkup(data, 'bw' + Math.random().toString(36).slice(2, 7), red, black);
  for (const el of [canvas, svg, glass]) Object.assign(el.style, { position: 'absolute', pointerEvents: 'none' });
  for (const el of [canvas, svg]) Object.assign(el.style, { inset: '0', width: '100%', height: '100%' });
  Object.assign(glass.style, {
    left: '0', top: '0', zIndex: '2', borderRadius: '50%', visibility: 'hidden',
    boxShadow: `0 0 0 1px color-mix(in srgb, ${red} 40%, transparent), 0 18px 44px color-mix(in srgb, ${black} 30%, transparent)`,
  });
  stage.replaceChildren(canvas, svg, glass);
  return {
    canvas, ctx: canvas.getContext('2d')!, svg, name: svg.querySelector<SVGGElement>('[data-part="name"]')!,
    glass, gctx: glass.getContext('2d')!,
  };
}

/** For each of "u", "i", "l", "d": how far the W must have travelled (0 to 1) before it has cleared that letter.
 *  Measured from the SVG, so it must be in the document. */
export function letterPasses(svg: SVGSVGElement, data: LogoData) {
  const wLeft = Math.min(...data.w.band.map(p => p[0])) + 40;            // the W's left edge in the mark
  return [...svg.querySelectorAll<SVGPathElement>('[data-part="uild"] path')].map(el => {
    const b = el.getBBox();
    return ((b.x + b.width - wLeft) / data.wShift) * 0.88;
  });
}
