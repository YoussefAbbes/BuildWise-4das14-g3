// Palette par défaut (Marine Orange) séparée du catalogue complet pour l'appliquer de façon synchrone avant le premier affichage
// sans embarquer les autres palettes et thèmes dans le paquet d'entrée.
export type PaletteKey =
  | 'background'
  | 'card'
  | 'foreground'
  | 'muted'
  | 'muted-foreground'
  | 'border'
  | 'primary'
  | 'primary-foreground'
  | 'accent'
  | 'accent-foreground'
  | 'destructive'
  | 'sidebar'
  | 'sidebar-foreground'
  | 'sidebar-primary'
  | 'sidebar-primary-foreground'
  | 'sidebar-accent'
  | 'sidebar-accent-foreground'
  | 'sidebar-border'
  | 'chart-1'
  | 'chart-2'
  | 'chart-3'
  | 'chart-4'
  | 'chart-5'

export interface Palette {
  id: string
  name: string
  url: string
  light: Record<PaletteKey, string>
  dark: Record<PaletteKey, string>
}

export const defaultPalette: Palette = {
  id: 'marine-orange',
  name: 'Marine Orange',
  url: '',
  light: {
    background: '#FFFFFF', card: '#FFFFFF', foreground: '#12215A', muted: '#ECEFF6', 'muted-foreground': '#4A5A80',
    border: '#D6DCE8', primary: '#12215A', 'primary-foreground': '#FFFFFF', accent: '#E6EAF3', 'accent-foreground': '#12215A',
    destructive: '#B42318', sidebar: '#F4F6FA', 'sidebar-foreground': '#12215A', 'sidebar-primary': '#12215A',
    'sidebar-primary-foreground': '#FFFFFF', 'sidebar-accent': '#E4E8F1', 'sidebar-accent-foreground': '#12215A', 'sidebar-border': '#C0C8DA',
    'chart-1': '#3D5F96', 'chart-2': '#12215A', 'chart-3': '#F99455', 'chart-4': '#C0C8DA', 'chart-5': '#7F93B8',
  },
  dark: {
    background: '#0B1233', card: '#111B45', foreground: '#EEF1F8', muted: '#1A2654', 'muted-foreground': '#A3AFCB',
    border: '#26336A', primary: '#8FA9DB', 'primary-foreground': '#0B1233', accent: '#1E2B5E', 'accent-foreground': '#EEF1F8',
    destructive: '#F2797A', sidebar: '#08102C', 'sidebar-foreground': '#E4E8F2', 'sidebar-primary': '#8FA9DB',
    'sidebar-primary-foreground': '#0B1233', 'sidebar-accent': '#1A2654', 'sidebar-accent-foreground': '#EEF1F8', 'sidebar-border': '#3A4A80',
    'chart-1': '#7F9BD0', 'chart-2': '#C0C8DA', 'chart-3': '#F99455', 'chart-4': '#3D5F96', 'chart-5': '#5D6F9A',
  },
}
