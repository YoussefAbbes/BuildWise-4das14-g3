import { useEffect, useRef, useState } from 'react';
import { PAUSE, PLAY, QUOTE, pixelPath } from './pixel-marks.ts';
import './Reviews.css';

export interface Review {
  quote: string;
  name: string;
  /** Role and company, on one line. */
  role: string;
}

const ADVANCE_MS = 7000;
const initials = (name: string) => name.split(' ').slice(0, 2).map(word => word[0]).join('');

// Native scrolling does the moving (swipe, wheel, keys). This follows it: which slide is nearest (`onShow`, while
// scrolling) and which one the track came to rest on (`onRest`). `go` scrolls to a slide; while it is on its way
// the marker stays on the destination, so it never flickers through the slides in between.
function watchTrack(track: HTMLElement, onShow: (i: number) => void, onRest: (i: number) => void) {
  const slides = [...track.children] as HTMLElement[], off = new AbortController();
  const left = (i: number) => slides[i].offsetLeft - slides[0].offsetLeft;
  const gap = (i: number) => Math.abs(left(i) - track.scrollLeft);
  const current = () => slides.reduce((best, _, i) => (gap(i) < gap(best) ? i : best), 0);
  let target: number | null = null;                                      // where `go` is taking the track; null = the visitor scrolls
  let queued = false, timer = 0;
  const noScrollEnd = !('onscrollend' in window);                        // older browsers: settle after a short quiet period

  const settle = () => {
    if (target !== null && gap(target) > 2) return;                      // an earlier scroll ended; ours is still on its way
    target = null;
    onRest(current());
  };
  const follow = () => {
    queued = false;
    if (target === null) onShow(current());
  };
  track.addEventListener('scroll', () => {
    if (target === null && !queued) { queued = true; requestAnimationFrame(follow); }
    clearTimeout(timer);
    if (noScrollEnd) timer = window.setTimeout(settle, 120);
  }, { signal: off.signal });
  track.addEventListener('scrollend', settle, { signal: off.signal });

  const go = (i: number) => { target = i; onShow(i); track.scrollTo({ left: left(i) }); };
  return { go, next: () => go((current() + 1) % slides.length), stop: () => { off.abort(); clearTimeout(timer); } };
}

// A mark drawn in squares of `square` CSS pixels (2: the size of the picture's own pixels on a 680 px panel).
function PixelMark({ rows, className, square = 2 }: { rows: readonly string[]; className?: string; square?: number }) {
  const wide = rows[0].length, tall = rows.length;
  return (
    <svg className={className} viewBox={`0 0 ${wide} ${tall}`} width={wide * square} height={tall * square} shapeRendering="crispEdges" aria-hidden="true">
      <path d={pixelPath(rows)} fill="currentColor" />
    </svg>
  );
}

/** Reviews, one card at a time: swipeable, with square markers, a counter, a slow auto-advance and its pause. */
export function Reviews({ reviews }: { reviews: readonly Review[] }) {
  const track = useRef<HTMLDivElement>(null);
  const carousel = useRef<ReturnType<typeof watchTrack> | null>(null);
  const held = useRef(false);                                            // pointer or focus is on the reviews
  const [shown, setShown] = useState(0);                                 // the marked dash
  const [rested, setRested] = useState<number | null>(null);             // the slide to announce; nothing before the first move
  const [paused, setPaused] = useState(() => matchMedia('(prefers-reduced-motion: reduce)').matches);

  useEffect(() => {
    const rest = (i: number) => { setShown(i); setRested(was => (was === null && i === 0 ? null : i)); };
    const watch = watchTrack(track.current!, setShown, rest);
    carousel.current = watch;
    return watch.stop;
  }, [reviews.length]);

  useEffect(() => {
    if (paused) return;
    const tick = () => { if (!held.current && !document.hidden) carousel.current?.next(); };
    const id = setInterval(tick, ADVANCE_MS);
    return () => clearInterval(id);
  }, [paused]);

  const hold = (on: boolean) => () => { held.current = on; };
  return (
    <section className="bw-reviews" aria-roledescription="carousel" aria-label="Avis de professionnels du bâtiment"
      onPointerEnter={hold(true)} onPointerLeave={hold(false)} onFocus={hold(true)} onBlur={hold(false)}>
      <div ref={track} className="bw-track" tabIndex={0} role="group" aria-label="Avis">
        {reviews.map((review, i) => (
          <article key={review.name} className="bw-card" role="group" aria-roledescription="slide" aria-label={`${i + 1} sur ${reviews.length}`}>
            <PixelMark rows={QUOTE} className="bw-quote" square={3} />
            <blockquote>{review.quote}</blockquote>
            <footer>
              <span className="bw-avatar" aria-hidden="true">{initials(review.name)}</span>
              <div><b>{review.name}</b><span>{review.role}</span></div>
            </footer>
          </article>
        ))}
      </div>
      <div className="bw-controls">
        <span className="bw-count" aria-hidden="true">{shown + 1} / {reviews.length}</span>
        <nav className="bw-markers" aria-label="Choisir un avis">
          {reviews.map((review, i) => (
            <button key={review.name} type="button" aria-label={`Avis ${i + 1}`} aria-current={i === shown} onClick={() => carousel.current?.go(i)} />
          ))}
        </nav>
        <button className="bw-pause" type="button" onClick={() => setPaused(p => !p)}
          aria-label={paused ? 'Reprendre le défilement des avis' : 'Mettre le défilement des avis en pause'}>
          <PixelMark rows={paused ? PLAY : PAUSE} />
        </button>
      </div>
      <p className="bw-sr" role="status" aria-live="polite">{rested === null ? '' : `Avis ${rested + 1} sur ${reviews.length}`}</p>
    </section>
  );
}
