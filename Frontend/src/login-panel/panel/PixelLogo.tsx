import { useEffect, useImperativeHandle, useRef, type Ref } from 'react';
import { BW_LOGO } from '../pixel-logo/logo-data.ts';
import { mountPixelLogo, type Phase, type PixelLogo as Engine } from '../pixel-logo/mount.ts';
import { applyPalette, type Palette } from '../pixel-logo/palette.ts';
import './PixelLogo.css';

/** What a parent may do with the logo: replay the opening, or (for checks and stills) set one exact moment. */
export type PixelLogoHandle = Pick<Engine, 'play' | 'seek' | 'lens'>;

interface Props {
  ref?: Ref<PixelLogoHandle>;
  /** Called when the opening starts ('building') and when the crisp name is there ('open'). */
  onPhase: (phase: Phase) => void;
  /** The colours to draw in. A change of palette starts the opening again in the new colours. */
  palette?: Palette;
}

/** The BuildWise name with its pixel opening and its lens. Renders the box where the name rests, a stage that
 *  covers the nearest positioned ancestor (the panel), and a marker for the part of the panel the picture fills
 *  (PixelLogo.css: the panel's rows above its lower half). */
export function PixelLogo({ ref, onPhase, palette }: Props) {
  const stage = useRef<HTMLDivElement>(null), box = useRef<HTMLDivElement>(null), sky = useRef<HTMLDivElement>(null);
  const engine = useRef<Engine | null>(null);

  useEffect(() => {
    if (palette) applyPalette(palette);
    const logo = mountPixelLogo(stage.current!, box.current!, sky.current!, BW_LOGO, onPhase);
    engine.current = logo;
    logo.play();
    return () => { logo.destroy(); engine.current = null; };
  }, [onPhase, palette]);

  useImperativeHandle(ref, () => ({
    play: () => engine.current?.play(),
    seek: seconds => engine.current?.seek(seconds),
    lens: (fx, fy) => engine.current?.lens(fx, fy),
  }), []);

  return (
    <>
      <div ref={stage} className="bw-stage" aria-hidden="true" />
      <div ref={sky} className="bw-sky" aria-hidden="true" />
      <div ref={box} className="bw-logo" role="img" aria-label="BuildWise" tabIndex={0} />
    </>
  );
}
