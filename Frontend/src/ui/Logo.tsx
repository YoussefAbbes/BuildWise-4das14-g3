// Logo BW en briques (le nôtre), dessiné dans la page pour que ses deux lettres suivent la palette : Marine Orange = B marine, W orange,
// comme dans le panneau de connexion ; les autres palettes gardent ses couleurs d'origine. Couleurs : --logo-b / --logo-w (v4.css).
import svg from '../assets/logo/bw-brick-on-light.svg?raw'

const inline = svg.replace('fill="#9b2c2c"', 'fill="var(--logo-b)"').replace('fill="#1c1512"', 'fill="var(--logo-w)"').replace('role="img" aria-label="BW"', 'aria-hidden="true"').replace('<title>BW</title>', '')
export const Logo = () => <span className="logo" dangerouslySetInnerHTML={{ __html: inline }} />
