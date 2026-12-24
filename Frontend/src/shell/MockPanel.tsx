// Contenu du panneau « Maquette » (chargé seulement à l'ouverture du popover).
import { useMock, type DataState, type Outage } from '../mock/store'
import { roleLabel, type Role } from '../mock/data'
import { reviewPoints } from '../mock/review'
import { PxSelect } from '@/components/ui/px-select'

const CURRENT = 'v6'
const iterations: [string, string, string][] = [
  ['v1', '/versions/v1.1/index.html', 'Parcours complet, mise en page libre (v1.1 : Pixel Select, pages d’erreur)'],
  ['v2', '/versions/v2/index.html', 'Mise en page fidèle à BMS et BuildIQ'],
  ['v3', '/versions/v3/index.html', 'Cadre Browserbase, identité BuildWise (connexion complète, Marine Orange)'],
  ['v4', '/versions/v4/index.html', 'Retours de l’équipe : plus de couleur, menu coloré, kanban, planning, graphiques en pixels'],
  ['v5', '/versions/v5/index.html', 'Menu d’une seule couleur à survol animé, planning simple, cartes sans cadre, indicateurs vivants, graphiques variés'],
  ['v5.1', '/versions/v5.1/index.html', 'Cartes qui passent à la couleur opposée sous le curseur, kanban qui pose la carte là où on la lâche, barre latérale animée'],
  ['v5.2', '/versions/v5.2/index.html', 'Avance et retard expliqués, couleur des cartes arrêtée à mi-hauteur, pages d’erreur, liens « À relire »'],
  ['v5.3', '/versions/v5.3/index.html', 'Page de chargement au logo BW, chargement synchronisé, indicateur principal en bleu'],
  ['v6', '/', 'Branchée sur les services : connexion réelle, créer, modifier, supprimer, graphiques sur les vraies données, Préférences'],
]
const states: [DataState, string][] = [['filled', 'Remplies'], ['empty', 'Vides'], ['loading', 'Chargement'], ['error', 'Erreur']]
const outages: [Outage, string][] = [['none', 'Normale'], ['loading', 'Chargement'], ['down', 'Service indisponible'], ['maintenance', 'Maintenance']]

export default function MockPanel() {
  const { settings, set, user, signInAs, live } = useMock()
  return (
    <>
      <p className="mock-title">Réglages de la maquette</p>

      <fieldset>
        <legend>À relire <small>(ouvre l’écran avec le bon rôle)</small></legend>
        <div className="mock-versions mock-review">
          {reviewPoints.map((r) => (
            <a key={r.id} className="iter" href={`#/revoir/${r.id}`} onClick={() => document.getElementById('mock-panel')?.hidePopover()}><strong>{r.label}</strong><small>{r.ask}</small></a>
          ))}
        </div>
      </fieldset>

      <fieldset>
        <legend>Itération</legend>
        <div className="mock-versions">
          {iterations.map(([id, href, hint]) => (
            id === CURRENT
              ? <span key={id} className="iter on" aria-current="page"><strong>{id} · actuelle</strong><small>{hint}</small></span>
              : <a key={id} className="iter" href={href + location.hash}><strong>{id}</strong><small>{hint}</small></a>
          ))}
        </div>
      </fieldset>

      <p className="mock-note">Couleurs, style et clair ou sombre : <a href="#/parametres" onClick={() => document.getElementById('mock-panel')?.hidePopover()}>Paramètres › Préférences</a>.</p>

      {user && !live && (
        <PxSelect
          className="mock-field" label="Rôle" value={user.role} onValueChange={(r) => signInAs(r as Role)}
          options={(Object.keys(roleLabel) as Role[]).map((r) => ({ value: r, label: roleLabel[r] }))}
        />
      )}

      <fieldset>
        <legend>Données des blocs</legend>
        <div className="seg">
          {states.map(([s, l]) => (
            <label key={s}><input type="radio" name="mock-data" checked={settings.data === s} onChange={() => set({ data: s })} /><span>{l}</span></label>
          ))}
        </div>
      </fieldset>

      <fieldset>
        <legend>Page entière <small>(chargement, panne ou maintenance simulés)</small></legend>
        <div className="seg">
          {outages.map(([o, l]) => (
            <label key={o}><input type="radio" name="mock-outage" checked={settings.outage === o} onChange={() => set({ outage: o })} /><span>{l}</span></label>
          ))}
        </div>
      </fieldset>
    </>
  )
}
