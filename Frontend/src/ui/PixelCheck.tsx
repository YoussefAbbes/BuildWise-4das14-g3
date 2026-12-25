// La coche en pixels des e-mails, dessinée une fois puis fixe : la boîte, puis la coche. Mêmes cases que mail/check.gif (identity).
const S = 13, cells = Array.from({ length: S * S }, (_, i) => [i % S, Math.floor(i / S)])
const open = (c: number, r: number) => (c === S - 1 && r < 3) || (c === S - 2 && r === 0) // le coin que la coche traverse
const box = cells.filter(([c, r]) => (c === 0 || r === 0 || c === S - 1 || r === S - 1) && !open(c, r))
const mark = Array.from({ length: 10 }, (_, i) => [i + 3, i < 3 ? i + 6 : 10 - i]).flatMap(([c, r]) => [0, 1, 2].map((k) => [c, r + k]))

export const PixelCheck = () => (
  <svg className="pixel-check" viewBox={`0 0 ${S} ${S}`} shapeRendering="crispEdges" aria-hidden="true">
    {box.map(([c, r]) => <rect key={`${c}-${r}`} x={c} y={r} width="1.02" height="1.02" style={{ animationDelay: `${(c + r) * 16}ms` }} />)}
    {mark.map(([c, r], i) => <rect key={`m${c}-${r}`} className="on" x={c} y={r} width="1.02" height="1.02" style={{ animationDelay: `${450 + i * 28}ms` }} />)}
  </svg>
)
