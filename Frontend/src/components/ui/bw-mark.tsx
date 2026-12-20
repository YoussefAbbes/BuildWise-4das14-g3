// Copie de DesignWarehouse/concepts/buildwise/loader-v2 ; seul ajout : la classe bw-w, pour donner au W sa couleur du logo.
import type { CSSProperties } from "react"
import { useId } from "react"
import { cn } from "@/lib/utils"
import { B_JOINTS, B_LOOSE, B_NOTCHES, B_PATH, W_PATH } from "@/components/ui/bw-mark-data"

/**
 * The BW mark of logos-v3 without colour; the W is plain. The B always keeps its brick OUTLINE (the two bricks missing at its left
 * edge, the two loose bricks); `texture={false}` drops the mortar joints inside it.
 * Fill is currentColor, so the tone comes from the parent (`text-muted-foreground` in BwLoader).
 *  - lay:     the courses drop into place bottom-up over a faint ghost, the B first; each course joins the one below it
 *             without a seam as soon as it lands; after a hold they lift off again TOP-first (the reverse), so the course
 *             underneath is always whole and no join ever shows
 *  - shimmer: skeleton-style, a lighter band sweeps across a faint mark (the `skeleton-shimmer` keyframes)
 * Reduced motion: the whole mark shows and only breathes its opacity (index.css).
 */
export type BwMarkMotion = "lay" | "shimmer"

const COURSES = 7 // the B's courses are 100 units tall; bands are cut in the middle of the joints
const W_LAG = 2 // the W starts two courses after the B
const OVERLAP = 40 // each band reaches this far down over the (already laid) band below it: covers the anti-aliased join
const CYCLE = 2600 // ms
const STEP = 75 // ms between courses
const DROP = 330 // ms for one course to land (all landed at 8 * 75 + 330 = 930)
const UNLAY = 1500 // ms: the top course lifts off first, the bottom one last (gone at 1500 + 8 * 75 + 300 = 2400)
const LIFT = 300 // ms for one course to lift off

const pct = (ms: number) => `${((ms / CYCLE) * 100).toFixed(2)}%`
const SLOTS = COURSES + W_LAG
const AWAY = "opacity:0;transform:translateY(-60px)"
const HOME = "opacity:1;transform:none"
// one keyframe set per start slot, all on the same clock: slot k lands k-th and lifts off (SLOTS - 1 - k)-th
const LAY_CSS = Array.from({ length: SLOTS }, (_, k) => {
  const s = k * STEP
  const u = UNLAY + (SLOTS - 1 - k) * STEP
  return (
    `@keyframes bw-lay-${k}{0%,${pct(s)}{${AWAY};animation-timing-function:cubic-bezier(.3,.7,.35,1)}` +
    `${pct(s + DROP)},${pct(u)}{${HOME};animation-timing-function:cubic-bezier(.55,0,.75,.3)}${pct(u + LIFT)},100%{${AWAY}}}`
  )
}).join("")

export function BwMark({
  motion = "lay",
  texture = true,
  className,
}: {
  motion?: BwMarkMotion
  texture?: boolean
  className?: string
}) {
  const id = useId().replace(/[^\w-]/g, "")
  const b = `#${id}-b`
  const w = `#${id}-w`

  const band = (letter: string, lag: number, cls = "") =>
    Array.from({ length: COURSES }, (_, c) => (
      // course 0 is the bottom one, so it is laid first
      <g
        key={c}
        className={cn("bw-lay", cls)}
        style={{ "--bw-anim": `bw-lay-${c + lag} ${CYCLE}ms linear infinite both` } as CSSProperties}
        clipPath={`url(#${id}-c${COURSES - 1 - c})`}
      >
        <use href={letter} />
      </g>
    ))

  return (
    <svg viewBox="-110 -80 1700 800" fill="currentColor" aria-hidden="true" className={cn("bw-mark", className)}>
      {motion === "lay" && <style>{LAY_CSS}</style>}
      <defs>
        <mask id={`${id}-cut`} maskUnits="userSpaceOnUse" x="-120" y="-20" width="800" height="740">
          <rect x="-120" y="-20" width="800" height="740" fill="white" />
          {[...B_NOTCHES, ...(texture ? B_JOINTS : [])].map(([x, y, rw, rh], i) => (
            <rect key={i} x={x} y={y} width={rw} height={rh} fill="black" />
          ))}
        </mask>
        <g id={`${id}-b`}>
          <path mask={`url(#${id}-cut)`} d={B_PATH} />
          {B_LOOSE.map(([x, y, rw, rh], i) => (
            <rect key={i} x={x} y={y} width={rw} height={rh} />
          ))}
        </g>
        <path id={`${id}-w`} d={W_PATH} />

        {motion === "lay" &&
          Array.from({ length: COURSES }, (_, i) => {
            // band i (0 = top) spans its course and reaches OVERLAP down into the course below
            const top = i === 0 ? -80 : i * 100
            const bottom = i === COURSES - 1 ? 720 : (i + 1) * 100 + OVERLAP
            return (
              <clipPath key={i} id={`${id}-c${i}`}>
                <rect x="-200" y={top} width="2000" height={bottom - top} />
              </clipPath>
            )
          })}

        {motion === "shimmer" && (
          <>
            <linearGradient id={`${id}-sh`} x1="0" x2="1" y1="0" y2="0">
              <stop offset="0.3" stopColor="currentColor" stopOpacity="0" />
              <stop offset="0.5" stopColor="currentColor" stopOpacity="1" />
              <stop offset="0.7" stopColor="currentColor" stopOpacity="0" />
            </linearGradient>
            <mask id={`${id}-letters`} maskUnits="userSpaceOnUse" x="-110" y="-80" width="1700" height="800">
              <use href={b} fill="white" />
              <use href={w} fill="white" />
            </mask>
          </>
        )}
      </defs>

      {motion === "lay" && (
        <>
          <g className="bw-ghost">
            <use href={b} />
            <use href={w} className="bw-w" />
          </g>
          {band(b, 0)}
          {band(w, W_LAG, "bw-w")}
        </>
      )}

      {motion === "shimmer" && (
        <>
          <g className="bw-faint">
            <use href={b} />
            <use href={w} />
          </g>
          <g mask={`url(#${id}-letters)`}>
            <rect className="bw-shimmer" x="-110" y="-80" width="1700" height="800" fill={`url(#${id}-sh)`} />
          </g>
        </>
      )}
    </svg>
  )
}

export default BwMark
