// The effect's colours as one set, so the whole look (the heap, the funnels, the name, the site, the street and
// the panel around them) can be tried in another palette while the colours are not final. The picture behind
// the opening keeps its own colours. The first palette is the one everything was drawn in. The others take four colours from the mock UI's palettes, light side
// (mockui/src/mock/palettes.ts: background, foreground, primary, a chart colour), and work the rest out.
import { GROUND, PALE, SPARK, setColours, shades, type Colours } from './config.ts';
import { mix, rgb } from './maths.ts';
import { BRICK, DARK, JOINT, LIGHT, WALL, tintSite } from './site-brush.ts';

export interface Palette extends Colours {
  id: string;
  name: string;
  /** The site's colours that follow the palette, by number; the materials (concrete, glass, steel...) keep their own. */
  site: Record<number, string>;
  /** The panel's CSS tokens (LoginPanel.css); none for the palette the stylesheet was written in. */
  css: Record<string, string>;
}

/** `p` of the way from one '#rrggbb' to another. */
const blend = (a: string, b: string, p: number) =>
  '#' + [16, 8, 0].map(s => Math.round(mix((rgb(a) >> s) & 255, (rgb(b) >> s) & 255, p)).toString(16).padStart(2, '0')).join('');

// A palette from its ground, its ink (the text, the W), its accent (the B, the brick, the panel's markers) and its
// spark. `own` gives the W, the panel's markers or its hairlines a colour of their own.
function from(name: string, ground: string, ink: string, accent: string, spark: string, own: { w?: string; mark?: string; rule?: string } = {}): Palette {
  const w = own.w ?? ink;
  const darker = (c: string, p: number) => blend(c, '#000000', p), lighter = (c: string, p: number) => blend(c, '#ffffff', p);
  return {
    id: name.toLowerCase().replaceAll(' ', '-'), name, ground, spark,
    pale: blend(spark, ground, 0.5),
    r: [accent, darker(accent, 0.18), lighter(accent, 0.2), darker(accent, 0.36)],
    k: [w, lighter(w, 0.12), lighter(w, 0.22), darker(w, 0.5)],
    site: { [BRICK]: accent, [JOINT]: darker(accent, 0.18), [DARK]: ink, [LIGHT]: lighter(ground, 0.5), [WALL]: blend(ground, ink, 0.1) },
    css: {
      '--ground': ground, '--ink': ink, '--red': own.mark ?? accent, '--card': lighter(ground, 0.6),
      '--soft': blend(ink, ground, 0.25), '--quiet': blend(ink, ground, 0.35), '--marker': blend(ink, ground, 0.45),
      '--rule': own.rule ?? blend(ground, ink, 0.16),
    },
  };
}

export const PALETTES: Palette[] = [
  { id: 'brick-cream', name: 'Brick and cream', spark: SPARK, pale: PALE, ground: GROUND, ...shades(), site: {}, css: {} },
  from('Harbor Blue', '#ffffff', '#0f172a', '#194391', '#4169e1'),
  from('Violet Dusk', '#f8fafc', '#030712', '#6b26d9', '#0bb8da'),
  from('Meridian Blue', '#eef0f3', '#181b21', '#3b608f', '#b8694a'),
  from('Teal Mist', '#f9fdff', '#031a1e', '#00bba7', '#00a3d7'),
  from('Forest Copper', '#f0f4f2', '#1f2e24', '#367d50', '#a17045'),
  from('Amber Slate', '#e8ebed', '#333333', '#df6035', '#d54450'),
  from('Emerald Slate', '#fcfaf7', '#0f172a', '#059669', '#fbbf24'),
  from('Indigo Rose', '#f9f9fb', '#770c37', '#221c89', '#da954d'),
  from('Rosewood Clay', '#f7f5e9', '#503e33', '#a95c64', '#c9a188'),
  from('Black Forest Gold', '#fafaf9', '#0c0a09', '#14372c', '#cba74f'),
  // Malek's four colours (8 Dec): "W is orange", the B "dark blue or meduim blue the one that fits best". The navy
  // B stands out from the sky (about 4 to 1; the medium blue about 2 to 1), so the medium blue marks the panel instead.
  from('Marine Orange', '#ffffff', '#12215a', '#12215a', '#f99455', { w: '#f99455', mark: '#3d5f96', rule: '#c0c8da' }),
];

/** Switches the effect to a palette. Whatever was made from the old colours (a mounted logo, a plan) must be made again. */
export function applyPalette(palette: Palette) {
  setColours(palette);
  tintSite(palette.site);
}
