// Sample content: made-up people and companies, until Malek's real list.
import type { Partner } from './Partners.tsx';
import type { Review } from './Reviews.tsx';

export const PITCH = 'Vos chantiers, vos tâches et vos budgets, au même endroit.';

export const REVIEWS: Review[] = [
  {
    quote: "Chaque matin, je vois où en est chaque chantier sans appeler trois chefs d'équipe.",
    name: 'Salma Trabelsi',
    role: 'Conductrice de travaux, Carthage BTP',
  },
  {
    quote: 'Quand une tâche prend du retard, je le sais le jour même, pas à la réunion du vendredi.',
    name: 'Hichem Ben Amor',
    role: 'Chef de chantier, Sfax Béton',
  },
  {
    quote: "Le budget de chaque projet est à jour. Je n'attends plus la fin du mois pour savoir où part l'argent.",
    name: 'Ines Gharbi',
    role: "Maîtresse d'ouvrage, Djerba Habitat",
  },
];

// Malek's six logos (8 Dec), made ready by _checks/logos.py; the names are read off the logos.
const logo = (file: string) => new URL(`./logos/${file}`, import.meta.url).href;
export const PARTNERS: Partner[] = [
  { name: 'Tunisia Building Partners', logo: logo('tunisia-building-partners.png') },
  { name: 'Société Bouzguenda Frères', logo: logo('sbf.png') },
  { name: 'Ettounsia de Bâtiment', logo: logo('etb.svg') },
  { name: 'ETIP-Gabès', logo: logo('etip-gabes.png') },
  { name: 'High Engineering and Construction Company', logo: logo('hec.png') },
  { name: 'Entreprise Hassan Cherif de Bâtiment et Peinture', logo: logo('echbp.png') },
];
