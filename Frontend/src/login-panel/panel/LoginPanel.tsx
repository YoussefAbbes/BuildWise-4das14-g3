import { useState, type CSSProperties, type Ref } from 'react';
import type { Phase } from '../pixel-logo/mount.ts';
import type { Palette } from '../pixel-logo/palette.ts';
import { PARTNERS, PITCH, REVIEWS } from './content.ts';
import { Partners } from './Partners.tsx';
import { PixelLogo, type PixelLogoHandle } from './PixelLogo.tsx';
import { Reviews } from './Reviews.tsx';
import './LoginPanel.css';

/** The right-hand side of the login. It only arranges its parts: the logo, one line, the reviews, the partners.
 *  Each part stands alone, so the arrangement can change without touching them (see LoginPanel.css). */
interface Props {
  logoRef?: Ref<PixelLogoHandle>;
  /** Another set of colours for the panel and its pixels; without one, the palette it was drawn in. */
  palette?: Palette;
}

export function LoginPanel({ logoRef, palette }: Props) {
  const [phase, setPhase] = useState<Phase>('building');
  return (
    <div className="bw-panel" lang="fr" data-logo={phase} style={palette?.css as CSSProperties}>
      <PixelLogo ref={logoRef} onPhase={setPhase} palette={palette} />
      <p className="bw-pitch">{PITCH}</p>
      <Reviews reviews={REVIEWS} />
      <Partners partners={PARTNERS} />
    </div>
  );
}
