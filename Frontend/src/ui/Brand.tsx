// Marque : trois niveaux qui montent (étages d'un bâtiment, avancement d'un chantier).
// Les couleurs viennent de --mark-bg / --mark-fg, posées par le conteneur.
export function Brand() {
  return (
    <span className="brand">
      <svg width="30" height="30" viewBox="0 0 30 30" aria-hidden="true" focusable="false">
        <rect width="30" height="30" rx="8" fill="var(--mark-bg)" />
        <path d="M7 22v-5h5v-5h5V7h6v15z" fill="var(--mark-fg)" />
      </svg>
      <span className="brand-name">BuildWise</span>
    </span>
  )
}
