import { defineConfig, loadEnv, type Plugin } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { fileURLToPath } from 'node:url'

// Panneau de connexion, importé par l'alias « @panel/ ».
const panelDir = fileURLToPath(new URL('./src/login-panel', import.meta.url))

// Phosphor embarque 6 graisses par icône ; BuildWise n'utilise jamais thin ni light (ni en A, ni en B, ni en C).
function stripUnusedPhosphorWeights(): Plugin {
  const unused = /  \[\r?\n    "(?:thin|light)",[\s\S]*?\r?\n  \],?\r?\n/g
  return {
    name: 'strip-unused-phosphor-weights',
    transform(code, id) {
      if (!id.includes('@phosphor-icons/react/dist/defs/')) return null
      const out = code.replace(unused, '')
      return out === code ? null : { code: out, map: null }
    },
  }
}

// Le navigateur parle seulement à Vite (même origine, pas de CORS) ; Vite relaie le préfixe de l'API vers la Gateway.
// Les deux adresses viennent de .env (VITE_API_BASE, BW_GATEWAY) : c'est le même fichier que lit src/config.ts.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const base = (env.VITE_API_BASE || '/api').replace(/\/$/, '')
  // préfixe relatif : relayé, et retiré avant d'arriver à la Gateway ; adresse complète : appel direct, rien à relayer
  const proxy = base.startsWith('/')
    ? env.BW_SEARCH
      ? {
          [`${base}/search`]: { target: env.BW_SEARCH, changeOrigin: true, rewrite: (p: string) => p.slice(base.length) },
          [base]: { target: env.BW_GATEWAY || 'http://localhost:8080', changeOrigin: true, rewrite: (p: string) => p.slice(base.length) },
        }
      : { [base]: { target: env.BW_GATEWAY || 'http://localhost:8080', changeOrigin: true, rewrite: (p: string) => p.slice(base.length) } }
    : undefined
  return {
    plugins: [stripUnusedPhosphorWeights(), react(), tailwindcss()],
    // alias shadcn « @/ » (composants copiés depuis 21st.dev / shadcn)
    resolve: {
      alias: { '@': fileURLToPath(new URL('./src', import.meta.url)), '@panel': panelDir },
    },
    build: {
      rolldownOptions: {
        output: {
          codeSplitting: {
            includeDependenciesRecursively: false,
            groups: [
              { name: 'react', test: /node_modules[\\/](react|react-dom|scheduler)[\\/]/, priority: 30 },
              { name: 'login', test: /login-panel[\\/](?!pixel-logo[\\/](?:maths|logo-data)\.ts)|src[\\/]screens[\\/]Login(View)?\.(tsx|css)$/, priority: 20 },
              { name: 'app-ui', test: /src[\\/](ui[\\/](kit\.tsx|dither\.(tsx|css)|Flip\.tsx|Dissolve\.tsx|dissolve-math\.ts)|screens[\\/](Icons|common|routes)\.tsx?|mock[\\/]flow\.ts|components[\\/]ui[\\/](px-select\.tsx|px-select-utils[\\/](?!motion\.ts).+\.tsx?))$|@phosphor-icons[\\/]react[\\/]dist[\\/](?:csr|defs)[\\/](?!(?:Check|Warning|X|Envelope|Eye|EyeSlash|Lock|Palette)\.es\.js)/, priority: 15 },
              { name: 'core', test: /src[\\/](mock[\\/](data|default-palette|store|dates)\.tsx?|api[\\/]http\.ts|screens[\\/]icon-context\.ts|ui[\\/](Avatar|ConfirmDialog|Toasts|Brand)\.tsx|lib[\\/]utils\.ts|config\.ts|components[\\/]ui[\\/]px-select-utils[\\/]motion\.ts)$|preload-helper|login-panel[\\/]pixel-logo[\\/]maths\.ts|@phosphor-icons[\\/]react[\\/]dist[\\/](?:lib[\\/](?:IconBase|context)\.es\.js|(?:csr|defs)[\\/](?:Check|Warning|X|Palette)\.es\.js)/, priority: 10 },
            ],
          },
        },
      },
    },
    server: {
      port: 5174, strictPort: true, proxy, // maquette : 5174, à côté de Frontend (5173)
    },
  }
})
