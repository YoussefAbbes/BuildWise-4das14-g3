// Pages d'erreur (DesignWarehouse/concepts/buildwise/error-pages) : scène SVG fixe + texte + une action.
// La scène est posée dans un shadow root : son <style> utilise des classes globales (.bg, .ink, .sign…) qui
// toucheraient le reste de l'application. Les variables --ep-* traversent le shadow root, la palette reste réglable.
import { useEffect, useRef } from 'react'
import { Btn } from './kit'

export type ErrorKind = '404' | 'service-down' | 'maintenance' | 'coming-soon'

const scenes = import.meta.glob<string>('../assets/errors/*.svg', { query: '?raw', import: 'default' })
const file: Record<ErrorKind, string> = { '404': '404-still', 'service-down': 'service-down', maintenance: 'maintenance', 'coming-soon': 'coming-soon' }

const pages: Record<ErrorKind, { code: string; title: string; text: string; cta: string; alt: string }> = {
  '404': { code: 'Erreur 404', title: 'Cette page n’existe pas',
    text: 'Le lien est peut-être erroné, ou la page a été déplacée. Revenez à l’accueil pour reprendre où vous en étiez.', cta: 'Retour à l’accueil',
    alt: 'Un ouvrier de chantier lève un panneau stop devant une barrière et un cône.' },
  'service-down': { code: 'Erreur 503', title: 'Service momentanément indisponible',
    text: 'Un de nos services ne répond pas pour le moment. Nos équipes sont dessus : réessayez dans quelques minutes.', cta: 'Réessayer',
    alt: 'Une femme travaille sur son ordinateur devant une fenêtre de navigateur où deux grues et un ouvrier reconstruisent la page.' },
  maintenance: { code: 'Maintenance', title: 'BuildWise est en maintenance',
    text: 'Nous améliorons la plateforme. Elle sera de retour très bientôt, merci de votre patience.', cta: 'Réessayer',
    alt: 'Une grue soulève une maison ; une ouvrière lit les plans pendant qu’un ouvrier pousse une brouette.' },
  'coming-soon': { code: 'Bientôt disponible', title: 'Cette fonctionnalité arrive bientôt',
    text: 'Nos équipes sont en train de la construire. Revenez d’ici peu pour la découvrir.', cta: 'Retour à l’accueil',
    alt: 'Trois ouvriers sur un chantier : l’un montre un plan, un autre porte une échelle, le troisième dessine sur une table.' },
}

// Réessayer = la panne simulée est levée ; les autres pages renvoient à l'accueil.
export function ErrorPage({ kind, onRetry }: { kind: ErrorKind; onRetry?: () => void }) {
  const p = pages[kind]
  const stage = useRef<HTMLDivElement>(null)
  useEffect(() => {
    let live = true
    scenes[`../assets/errors/${file[kind]}.svg`]().then((svg) => {
      const el = stage.current
      if (!live || !el) return
      const root = el.shadowRoot ?? el.attachShadow({ mode: 'open' })
      root.innerHTML = `<style>svg{display:block;width:100%;height:auto}</style>${svg}`
      root.querySelector('svg')?.setAttribute('aria-hidden', 'true')
    })
    return () => { live = false }
  }, [kind])
  return (
    <section className="err" aria-labelledby={`err-${kind}`}>
      <div className="err-stage" ref={stage} role="img" aria-label={p.alt} />
      <p className="err-code">{p.code}</p>
      <h1 id={`err-${kind}`}>{p.title}</h1>
      <p className="err-text">{p.text}</p>
      {onRetry ? <Btn kind="primary" icon="arrowRight" onClick={onRetry}>{p.cta}</Btn> : <Btn kind="primary" icon="home" to="/">{p.cta}</Btn>}
    </section>
  )
}
