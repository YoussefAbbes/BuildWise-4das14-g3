import { initials } from '../mock/data'

export function Avatar({ name, size = 30 }: { name: string; size?: number }) {
  // Teinte stable par nom, prise dans les couleurs de graphique de la palette
  const n = [...name].reduce((a, c) => a + c.charCodeAt(0), 0) % 5
  return (
    <span className="avatar-c" style={{ width: size, height: size, fontSize: size * 0.36, ['--av' as string]: `var(${n ? `--series-${n + 1}` : '--series'})`, ['--on-av' as string]: `var(--on-series-${n + 1})` }} title={name} aria-hidden="true">
      {initials(name)}
    </span>
  )
}
