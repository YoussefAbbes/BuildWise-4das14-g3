// Carte interactive, d'après le composant 21st.dev « AdvancedMap » (react-leaflet), réduite à ce dont la maquette a besoin :
// fond de carte, épingles avec étiquette (référence BMS), regroupement quand elles se touchent, cadrage sur les épingles.
// Retiré : recherche Nominatim, géolocalisation, satellite / trafic, polygones, cercles, lignes, marqueur au clic, popups
// (la fiche du chantier est une carte posée à côté, pas une bulle Leaflet), icônes chargées depuis des CDN.
import { useEffect, useRef, useState } from 'react'
import { MapContainer, Marker, TileLayer, ZoomControl, useMap } from 'react-leaflet'
import MarkerClusterGroup from 'react-leaflet-cluster'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import 'react-leaflet-cluster/dist/assets/MarkerCluster.css'
import './interactive-map.css'
import { MAP_CREDIT, MAP_CREDIT_ALT, MAP_TILES, MAP_TILES_ALT } from '@/config'

export interface MapMarker {
  id: string
  position: [number, number] // [lat, lng]
  label: string
  caption?: string // petite ligne au-dessus du nom
}

// Tuiles : serveur choisi dans .env (VITE_MAP_TILES), par défaut OpenStreetMap Deutschland (noms en lettres latines et en arabe ; le
// style OSM standard écrit la Tunisie en arabe et tifinagh seulement), adoucies en CSS pour approcher la carte sobre de la référence BMS,
// inversées en thème sombre. Écartés : OpenStreetMap France (le 18/12/2026 : 404 après 15 s ou aucune réponse pour toute tuile hors
// cache), CARTO (clé d'API obligatoire).
// Secours : si le premier serveur ne suit pas (trois refus de suite, ou des tuiles encore attendues 7 s après une demande), la carte passe au second
// (VITE_MAP_TILES_ALT, par défaut Esri World Topo) et y reste jusqu'au rechargement de la page.
function Tiles() {
  const [alt, setAlt] = useState(false)
  const state = useRef({ bad: 0, timer: 0 })
  useEffect(() => () => clearTimeout(state.current.timer), [])
  if (alt || !MAP_TILES_ALT) return <TileLayer key="alt" url={alt ? MAP_TILES_ALT : MAP_TILES} attribution={alt ? MAP_CREDIT_ALT : MAP_CREDIT} subdomains="abc" maxZoom={19} />
  const s = state.current
  return (
    <TileLayer
      key="main" url={MAP_TILES} attribution={MAP_CREDIT} subdomains="abc" maxZoom={19}
      eventHandlers={{
        loading: () => { clearTimeout(s.timer); s.timer = window.setTimeout(() => setAlt(true), 7000) },
        tileload: () => { s.bad = 0 },
        load: () => clearTimeout(s.timer),
        tileerror: () => { if (++s.bad >= 3) { clearTimeout(s.timer); setAlt(true) } },
      }}
    />
  )
}

// pictogramme immeuble de l'étiquette (comme la référence BMS)
const building = '<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 21h18M6 21V4h8v17M14 9h4v12M9 8h2M9 12h2M9 16h2"/></svg>'

const esc = (s: string) => s.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`)

// Épingle en HTML/CSS (couleurs de la palette, aucune image externe)
const pin = (m: MapMarker, active: boolean) =>
  L.divIcon({
    className: `bw-pin${active ? ' on' : ''}`,
    html: `<span class="bw-pin-dot"></span><span class="bw-pin-tag"><span class="bw-pin-ic">${building}</span><span class="bw-pin-txt">${m.caption ? `<small>${esc(m.caption)}</small>` : ''}${esc(m.label)}</span></span>`,
    iconSize: [22, 22],
    iconAnchor: [11, 11],
  })

const cluster = (c: { getChildCount(): number }) =>
  L.divIcon({ className: 'bw-cluster', html: `<span>${c.getChildCount()}</span>`, iconSize: [36, 36] })

// Les boutons + et − zooment autour du chantier choisi (il reste à sa place à l'écran) au lieu du centre de la carte, qui tombe en mer
// à cause de la fiche posée à droite.
function ZoomOnSite({ at }: { at?: [number, number] }) {
  const map = useMap(), lat = at?.[0], lng = at?.[1]
  useEffect(() => {
    if (lat === undefined || lng === undefined) return
    const zoomIn = map.zoomIn, zoomOut = map.zoomOut
    map.zoomIn = (delta = 1, options) => map.setZoomAround([lat, lng], map.getZoom() + delta, options)
    map.zoomOut = (delta = 1, options) => map.setZoomAround([lat, lng], map.getZoom() - delta, options)
    return () => { map.zoomIn = zoomIn; map.zoomOut = zoomOut }
  }, [map, lat, lng])
  return null
}

// Cadre toutes les épingles au premier affichage ; `padEnd` laisse la place d'une carte posée à droite.
function FitToMarkers({ markers, padEnd }: { markers: MapMarker[]; padEnd: number }) {
  const map = useMap()
  useEffect(() => {
    if (!markers.length) return
    map.fitBounds(L.latLngBounds(markers.map((m) => m.position)), { paddingTopLeft: [30, 30], paddingBottomRight: [padEnd + 30, 30], maxZoom: 9 })
    // ponytail: cadrage une seule fois ; refaire le cadrage si la liste change quand la carte lira de vraies données
  }, [map]) // eslint-disable-line react-hooks/exhaustive-deps
  return null
}

export function AdvancedMap({ markers, activeId, onMarkerClick, theme = 'light', padEnd = 0, className = '' }: {
  markers: MapMarker[]
  activeId?: string
  onMarkerClick?: (m: MapMarker) => void
  theme?: 'light' | 'dark'
  padEnd?: number
  className?: string
}) {
  return (
    <MapContainer className={`bw-map bw-map-${theme} ${className}`} center={[34.5, 10]} zoom={6} scrollWheelZoom={false} zoomControl={false} attributionControl>
      <Tiles />
      <ZoomControl position="bottomleft" zoomInTitle="Zoomer" zoomOutTitle="Dézoomer" />
      <ZoomOnSite at={markers.find((m) => m.id === activeId)?.position} />
      <FitToMarkers markers={markers} padEnd={padEnd} />
      <MarkerClusterGroup iconCreateFunction={cluster} showCoverageOnHover={false} maxClusterRadius={40}>
        {markers.map((m) => (
          <Marker
            key={m.id} position={m.position} icon={pin(m, m.id === activeId)}
            title={m.label} alt={m.label} keyboard
            eventHandlers={{ click: () => onMarkerClick?.(m) }}
          />
        ))}
      </MarkerClusterGroup>
    </MapContainer>
  )
}

export default AdvancedMap
