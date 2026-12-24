# BuildWise, le front : contexte pour une IA

Tu aides un membre de l'équipe BuildWise à installer, lancer ou modifier le front. Réponds en français, simplement.
Ce fichier ne contient aucun secret. Tout ce qui est écrit ici a été essayé : suis-le avant d'inventer une autre méthode.

## Le projet en bref

- BuildWise : gestion de chantiers (chantiers, tâches, équipes, matériaux, budget). Projet d'étudiants, plusieurs microservices.
- Ce dossier : l'interface. React 19, TypeScript, Vite 8, Tailwind 4. Elle tourne sur le PC du membre, `http://localhost:5174`.
- Navigateur → Vite (`/api/...`) → Gateway `http://10.66.0.10:18080` → les services. La Gateway est sur une machine de l'équipe,
  allumée en permanence, joignable **seulement par le tunnel WireGuard**.
- Rien d'autre à installer que Node et Git : ni Java, ni base de données, ni Docker, ni fichier `.env` à créer, ni clé d'API.

## Installer (Windows, PowerShell)

Lance les commandes une par une et vérifie le résultat attendu avant la suivante.
Écris toujours `npm.cmd`, jamais `npm` : sur un Windows neuf, PowerShell bloque `npm`.

| Étape | Commande | Attendu |
|---|---|---|
| 1 | `node -v` | `v22.12` ou plus récent, ou `v20.19` et plus dans la série 20. Sinon : version LTS de https://nodejs.org, puis rouvrir PowerShell |
| 2 | `git --version` | une version |
| 3 | `cd $HOME` | |
| 4 | `git clone --single-branch -b feature/frontend https://github.com/YoussefAbbes/BuildWise-4das14-g3.git BuildWise-front` | le dossier `BuildWise-front`. S'il existe déjà : `git pull` dedans, ne le supprime pas |
| 5 | `cd BuildWise-front\Frontend` | |
| 6 | `npm.cmd install` | `added 167 packages`, à peu près |
| 7 | `curl.exe -s -m 10 http://10.66.0.10:18080/actuator/health` | `"status":"UP"`. Rien : le tunnel WireGuard est coupé, demande au membre de l'activer |
| 8 | `npm.cmd run dev` | `VITE ... ready`, `http://localhost:5174/`. La commande ne rend pas la main, c'est normal : garde ce terminal ouvert |
| 9 | ouvrir `http://localhost:5174` | l'écran de connexion |

Le membre se connecte **lui-même** avec `chef.projet@buildwise.tn` ; le mot de passe est dans `LISEZMOI-integration.txt` (zip protégé du guide
de l'équipe). Ne le demande pas et ne l'écris nulle part.

Les fois suivantes, dans `BuildWise-front\Frontend` : `git pull`, `npm.cmd install`, `npm.cmd run dev`.

## Si ça ne marche pas

| Message | Cause | Correction |
|---|---|---|
| « Le service de connexion ne répond pas », après 20 s environ | la Gateway n'est pas jointe | tunnel WireGuard activé ? Puis l'étape 7. Si `ping 10.66.0.1` répond mais pas l'étape 7 : prévenir Malek |
| `npm.ps1` ... « l'exécution de scripts est désactivée » | PowerShell bloque les scripts | `npm.cmd`. Ne change pas la politique d'exécution |
| `node` ou `npm.cmd` n'est pas reconnu | Node absent, ou terminal ouvert avant l'installation | installer Node LTS, rouvrir le terminal |
| `Could not read package.json` | mauvais dossier | aller dans `BuildWise-front\Frontend` |
| `Found another Vite dev process`, `Port 5174 is already in use` | le front tourne déjà | ouvrir `http://localhost:5174`, ou fermer l'autre terminal. Ne change pas le port |
| « E-mail ou mot de passe incorrect » | la Gateway répond, c'est le compte | recopier le mot de passe du zip, sans espace |
| Bandeau « Ces services ne répondent pas » | des membres n'ont pas lancé leur service | normal, rien à corriger |
| 401 | session expirée | se reconnecter |
| 403 | le rôle du compte n'a pas ce droit | normal, vérifié par les services |

## Où est quoi

| Fichier | Rôle |
|---|---|
| `.env.development` | l'adresse de la Gateway (`BW_GATEWAY`) et le préfixe `/api` |
| `.env.development.local` | à créer seulement pour viser une autre Gateway ; jamais dans Git |
| `vite.config.ts` | le relais de `/api` vers la Gateway, le port 5174 |
| `src/config.ts` | **tous** les chemins appelés, service par service (`endpoints`) |
| `src/api/http.ts` | l'appel HTTP : préfixe, jeton, messages d'erreur |
| `src/api/live.ts`, `src/api/actions.ts` | lire les services ; créer, modifier, supprimer |
| `src/mock/data.ts` | les données et les types que lisent les écrans |
| `src/mock/flow.ts` | les écrans et les droits de chaque rôle |
| `src/screens/`, `src/ui/` | les écrans ; les composants partagés |
| `src/assistant/` | le panneau de l'assistant. Son service tourne à distance, derrière la Gateway |
| `README.md` | le reste |

<!-- modifier : généré par front_map.py, ne pas éditer ici -->
## Modifier ou ajouter un élément

Chaque membre a ses écrans. Demande au membre son prénom et reste dans sa partie ; `src/mock/data.ts`, `src/api/live.ts`, `src/api/actions.ts` et
`src/config.ts` sont communs : n'y change que les lignes du type concerné.

L'ordre, toujours le même, pour un champ qui vient d'un service :

1. le champ existe d'abord **dans le service** (model et dto), sinon il est ignoré et la colonne reste vide ;
2. `src/mock/data.ts` : le type ; 3. `src/api/live.ts`, `map` : lire ; 4. `src/api/actions.ts`, `form` et `body` : modifier et enregistrer ;
5. `src/screens/…` : le champ du formulaire (`…Fields`), puis la colonne (`cols`).
6. `npm.cmd run build` doit finir par `built in`.

Un élément qui ne vient d'aucun service (texte, bloc, bouton) : seulement le fichier de l'écran, dans le `return` de sa page.

### Ahmed (search et notification)

| Écran | Adresse | Fichier | Composant |
|---|---|---|---|
| Recherche | `/recherche` | `src/screens/Search.tsx` | `SearchPage` |
| Alertes | `/alertes` | `src/screens/Search.tsx` | `AlertsPage` (calculées dans live.ts, aucun service ne les envoie) |
| Panneau des notifications (la cloche) |  | `src/ui/kit.tsx` | `NotificationPanel` |

Données : Notification `src/mock/data.ts` (Notification) ; lecture `src/api/live.ts` (async notification()) ; « marquer comme lu » `src/api/actions.ts` (markRead) ; écran ouvert par une notification `src/api/live.ts` (notifTarget).
Chemins, dans `src/config.ts` › `endpoints` : `search`, `notifications`, `notificationRead`, `notificationsReadAll`.

Exemple, afficher le type d'une notification, et la ville dans les résultats de recherche :

1. `src/mock/data.ts`, le type de la donnée. Chercher `interface Notification { id: string; title: string; message: string;` et ajouter juste après, sur la même ligne : `kind?: string;`
2. `src/api/live.ts`, lire la réponse du service. Chercher `rows.map((n) => ({ id: n.id, title: n.title, message: n.message,` et ajouter juste après, sur la même ligne : `kind: n.type,`
3. `src/ui/kit.tsx`, l'affichage, dans le panneau. Chercher `<span>{n.message}</span>` et ajouter sur la ligne suivante : `{n.kind && <small>{n.kind}</small>}`
4. `src/screens/Search.tsx`, la colonne des chantiers trouvés. Chercher `const pCols: Col<Project>[] = [{ label: 'Chantier', head: true, cell: (x) => x.name },` et ajouter juste après, sur la même ligne : `{ label: 'Ville', cell: (x) => x.city },`

### Ikram (workforce)

| Écran | Adresse | Fichier | Composant |
|---|---|---|---|
| Ouvriers | `/equipe/ouvriers` | `src/screens/Team.tsx` | `WorkersPage` |
| Fiche ouvrier | `/equipe/ouvriers/:id` | `src/screens/Team.tsx` | `WorkerPage` |
| Affectations | `/equipe/affectations` | `src/screens/Team.tsx` | `AssignmentsPage` |
| Pointage | `/equipe/pointage` | `src/screens/Team.tsx` | `TimesheetsPage` |

Données : formulaires `src/screens/Team.tsx` (workerFields, assignmentFields, timesheetFields) ; types `src/mock/data.ts` (Worker, Assignment, Timesheet) ; lecture `src/api/live.ts` (map.worker, map.assignment, map.timesheet) ; enregistrement `src/api/actions.ts` (worker, assignment, timesheet).
Chemins, dans `src/config.ts` › `endpoints` : `workers`, `worker`, `assignments`, `assignment`, `timesheets`, `timesheet`, `certifications`.
Team.tsx est partagé avec Youssef (évaluations) : ne touchez pas à ReviewsPage.

Exemple, ajouter l'e-mail d'un ouvrier (champ « email » du service workforce) :

1. `src/mock/data.ts`, le type de la donnée. Chercher `interface Worker { id: string; fullName: string;` et ajouter juste après, sur la même ligne : `email?: string;`
2. `src/api/live.ts`, lire la réponse du service. Chercher `worker: (w: Dto) => ({ id: w.id as string, fullName: w.fullName as string,` et ajouter juste après, sur la même ligne : `email: w.email as string,`
3. `src/api/actions.ts`, pré-remplir le formulaire de modification. Chercher `form: (r) => ({ fullName: r.fullName, hourlyRate: s(r.rate),` et ajouter juste après, sur la même ligne : `email: s(r.email),`
4. `src/api/actions.ts`, ce qui part au service à l'enregistrement. Chercher `body: (v, u) => ({ companyId: u.companyId, fullName: v.fullName.trim(),` et ajouter juste après, sur la même ligne : `email: v.email?.trim() || null,`
5. `src/screens/Team.tsx`, le champ du formulaire. Chercher `{ label: 'Nom complet', name: 'fullName', required: true, minLength: 2, value: w?.fullName },` et ajouter sur la ligne suivante : `{ label: 'E-mail', name: 'email', type: 'email', value: w?.email },`
6. `src/screens/Team.tsx`, la colonne du tableau. Chercher `{ label: 'Taux horaire', num: true, cell: (w) => `${fr(w.rate)} DT/h` },` et ajouter sur la ligne suivante : `{ label: 'E-mail', cell: (w) => w.email || '—' },`

### Youssef (evaluation)

| Écran | Adresse | Fichier | Composant |
|---|---|---|---|
| Évaluations | `/equipe/evaluations` | `src/screens/Team.tsx` | `ReviewsPage` |
| Points forts, sur la fiche ouvrier | `/equipe/ouvriers/:id` | `src/screens/Team.tsx` | `Strengths` |

Données : formulaire `src/screens/Team.tsx` (reviewFields) ; type, et les cinq critères `src/mock/data.ts` (Review, criteria) ; lecture `src/api/live.ts` (map.review, async evaluation()) ; enregistrement `src/api/actions.ts` (review).
Chemins, dans `src/config.ts` › `endpoints` : `reviews`, `review`, `scores`, `reviewCriteria`, `reviewCriteriaOf`.
Team.tsx est partagé avec Ikram (ouvriers, affectations, pointage) : ne touchez pas à ses pages. La liste criteria a cinq noms parce que le service attend cinq notes : changez les deux ensemble.

Exemple, ajouter un conseil à un avis (champ « advice » du service evaluation) :

1. `src/mock/data.ts`, le type de la donnée. Chercher `interface Review { id: string; workerId: string; taskId: string; score: number; comment: string;` et ajouter juste après, sur la même ligne : `advice?: string;`
2. `src/api/live.ts`, lire la réponse du service. Chercher `review: (r: Dto): d.Review => ({ id: r.id, workerId: r.workerId, taskId: r.taskId, score: r.score,` et ajouter juste après, sur la même ligne : `advice: r.advice,`
3. `src/api/actions.ts`, pré-remplir le formulaire de modification. Chercher `form: (r) => ({ workerId: r.workerId, taskId: r.taskId, score: s(r.score), comment: r.comment,` et ajouter juste après, sur la même ligne : `advice: s(r.advice),`
4. `src/api/actions.ts`, ce qui part au service à l'enregistrement. Chercher `: num(v.score), comment,` et ajouter juste après, sur la même ligne : `advice: v.advice?.trim() || null,`
5. `src/screens/Team.tsx`, le champ du formulaire. Chercher `{ label: 'Commentaire', name: 'comment', type: 'textarea', value: r?.comment },` et ajouter sur la ligne suivante : `{ label: 'Conseil', name: 'advice', value: r?.advice },`
6. `src/screens/Team.tsx`, la colonne du tableau. Chercher `{ label: 'Ouvrier', head: true, cell: (r) => who(r.workerId) },` et ajouter sur la ligne suivante : `{ label: 'Conseil', cell: (r) => r.advice || '—' },`

### Nourhene (materials)

| Écran | Adresse | Fichier | Composant |
|---|---|---|---|
| Catalogue | `/materiaux/catalogue` | `src/screens/Materials.tsx` | `CatalogPage` |
| Stock | `/materiaux/stock` | `src/screens/Materials.tsx` | `StockPage` |
| Pénuries | `/materiaux/penuries` | `src/screens/Materials.tsx` | `ShortagesPage` |
| Commandes | `/materiaux/commandes` | `src/screens/Materials.tsx` | `OrdersPage` |

Données : formulaires `src/screens/Materials.tsx` (materialFields, stockFields ; ceux des pénuries et des commandes sont dans leur page) ; tableaux partagés `src/screens/common.tsx` (StockTable, ShortagesTable) ; types `src/mock/data.ts` (Material, Stock, Shortage, Order) ; lecture `src/api/live.ts` (map.material, map.stock, map.order) ; enregistrement `src/api/actions.ts` (material, stock, shortage, order).
Chemins, dans `src/config.ts` › `endpoints` : `materials`, `material`, `stocks`, `stock`, `projectStock`, `shortages`, `shortage`, `orders`, `order`, `deliveryNotes`.

Exemple, ajouter le fournisseur d'un matériau (champ « supplier » du service materials) :

1. `src/mock/data.ts`, le type de la donnée. Chercher `interface Material { id: string; name: string; unit: string; price: number;` et ajouter juste après, sur la même ligne : `supplier?: string;`
2. `src/api/live.ts`, lire la réponse du service. Chercher `material: (m: Dto): d.Material => ({ id: m.id, name: m.name, unit: m.unit, price: Number(m.unitPrice),` et ajouter juste après, sur la même ligne : `supplier: m.supplier,`
3. `src/api/actions.ts`, pré-remplir le formulaire de modification. Chercher `form: (r) => ({ name: r.name, unit: r.unit, unitPrice: s(r.price),` et ajouter juste après, sur la même ligne : `supplier: s(r.supplier),`
4. `src/api/actions.ts`, ce qui part au service à l'enregistrement. Chercher `body: (v) => ({ name: v.name.trim(), unit: v.unit, unitPrice: num(v.unitPrice),` et ajouter juste après, sur la même ligne : `supplier: v.supplier?.trim() || null,`
5. `src/screens/Materials.tsx`, le champ du formulaire. Chercher `{ label: 'Nom', name: 'name', required: true, minLength: 2, value: m?.name },` et ajouter sur la ligne suivante : `{ label: 'Fournisseur', name: 'supplier', value: m?.supplier },`
6. `src/screens/Materials.tsx`, la colonne du tableau. Chercher `{ label: 'Prix unitaire', num: true, cell: (m) => tnd(m.price) },` et ajouter sur la ligne suivante : `{ label: 'Fournisseur', cell: (m) => m.supplier || '—' },`

### Sabri (budget)

| Écran | Adresse | Fichier | Composant |
|---|---|---|---|
| Budget et coûts | `/budget` | `src/screens/Budget.tsx` | `BudgetPage` |

Données : formulaires `src/screens/Budget.tsx` (lineFields, costFields) ; types, et les noms des postes `src/mock/data.ts` (BudgetLine, Cost, categoryLabel) ; lecture `src/api/live.ts` (map.budgetLine, async budget()) ; enregistrement `src/api/actions.ts` (budgetLine, cost) ; chiffres du tableau de bord `src/screens/DashboardShared.tsx` (Figures).
Chemins, dans `src/config.ts` › `endpoints` : `budgetLines`, `budgetLine`, `costs`, `cost`, `projectCosts`, `invoices`.

Exemple, ajouter une remarque à un poste de budget (champ « note » du service budget) :

1. `src/mock/data.ts`, le type de la donnée. Chercher `interface BudgetLine { id: string; projectId: string; category: Category; amount: number;` et ajouter juste après, sur la même ligne : `note?: string;`
2. `src/api/live.ts`, lire la réponse du service. Chercher `category: b.category as d.Category,` et ajouter juste après, sur la même ligne : `note: b.note as string,`
3. `src/api/actions.ts`, pré-remplir le formulaire de modification. Chercher `form: (r) => ({ id: r.id, projectId: r.projectId, category: r.category,` et ajouter juste après, sur la même ligne : `note: s(r.note),`
4. `src/api/actions.ts`, ce qui part au service à l'enregistrement. Chercher `return { projectId: v.projectId, category: v.category,` et ajouter juste après, sur la même ligne : `note: v.note?.trim() || null,`
5. `src/screens/Budget.tsx`, le champ du formulaire. Chercher `step: 0.01, value: b ? String(b.amount) : undefined, required: true },` et ajouter sur la ligne suivante : `{ label: 'Remarque', name: 'note', value: b?.note },`
6. `src/screens/Budget.tsx`, la colonne du tableau. Chercher `{ label: 'Réel', num: true, cell: (b) => tnd(b.actual) },` et ajouter sur la ligne suivante : `{ label: 'Remarque', cell: (b) => b.note || '—' },`

### Les autres écrans (Malek)

Tableau de bord : `src/screens/Dashboard.tsx, DashboardRoles.tsx, DashboardShared.tsx`; Chantiers, phases : `src/screens/Projects.tsx`; Tâches, kanban : `src/screens/Tasks.tsx, Kanban.tsx`; Planning : `src/screens/Planning.tsx`; Profil, utilisateurs, entreprises : `src/screens/Account.tsx`; Connexion : `src/screens/Login.tsx, src/login-panel/`; Barre latérale, cadre : `src/shell/Shell.tsx`; Assistant : `src/assistant/`. Ne les change pas sans son accord.

### Une nouvelle page

Créer `src/screens/MaPage.tsx` :

```tsx
import { Block, EmptyState, Page } from '../ui/kit'

export function MaPage() {
  return (
    <Page title="Ma page">
      <Block title="Mon bloc"><EmptyState text="Rien pour le moment." /></Block>
    </Page>
  )
}
```

1. `src/mock/flow.ts`, déclarer l'écran. Chercher `export type ScreenId =` et ajouter sur la ligne suivante :

```ts
| 'maPage'
```
2. `src/mock/flow.ts`, son adresse, son titre, son icône, et qui y a droit (r : lire, w : modifier). Chercher `export const screens: Screen[] = [` et ajouter sur la ligne suivante :

```ts
{ id: 'maPage', pattern: '/ma-page', title: 'Ma page', section: 'Suivi', icon: 'list', access: { PROJECT_MANAGER: 'w', EXECUTIVE: 'r' } },
```
3. `src/mock/flow.ts`, son entrée dans le menu. Chercher `['Suivi', ['alerts'` et ajouter juste après, sur la même ligne :

```ts
, 'maPage'
```
4. `src/screens/routes.tsx`, charger la page. Chercher `const loadErrorPage = () => import('../ui/ErrorPage')` et ajouter sur la ligne suivante :

```ts
const loadMaPage = () => import('./MaPage')
const MaPage = lazy(() => loadMaPage().then((m) => ({ default: m.MaPage })))
```
5. `src/screens/routes.tsx`, la précharger au survol du menu. Chercher `const preloaders: Record<ScreenId, () => Promise<unknown>> = {` et ajouter sur la ligne suivante :

```ts
maPage: loadMaPage,
```
6. `src/screens/routes.tsx`, relier l'écran à la page. Chercher `export const routes: Record<ScreenId, (p: P) => ReactNode> = {` et ajouter sur la ligne suivante :

```ts
maPage: () => <MaPage />,
```

### Les variables

| Nom | Fichier | Rôle | Quand y toucher |
|---|---|---|---|
| `BW_GATEWAY` | `.env.development` | la Gateway que Vite appelle | jamais ici ; pour un essai, la même ligne dans .env.development.local |
| `VITE_API_BASE` | `.env.development, .env.production` | le préfixe des appels, /api | jamais |
| `VITE_DEMO` | `.env.development, .env.production` | true : comptes de démonstration et données d'exemple, sans aucun service | true dans .env.development.local pour dessiner un écran sans tunnel |
| `VITE_MAP_TILES, VITE_MAP_CREDIT` | `.env.development` | le fond de la carte des chantiers | si le serveur de cartes ne répond plus |
| `endpoints` | `src/config.ts` | tous les chemins des services | quand votre service a une nouvelle route |

- Nouvelle route d'un service : une entrée dans `endpoints`. Si son début n'existe pas encore dans la Gateway (`/workers`, `/materials`…), Malek doit l'ajouter là-bas.
- Nouvelle variable : son nom commence par `VITE_`, elle va dans `.env.development` **et** `.env.production`, et se lit seulement dans `src/config.ts` :
  `export const MON_OPTION = env.VITE_MON_OPTION ?? 'défaut'`. Tout ce qui commence par `VITE_` est visible dans le navigateur : jamais de secret.
- Composants prêts (`src/ui/kit.tsx`) : `Page`, `Block`, `DataTable`, `StatTiles`, `Btn`, `Pill`, `Progress`, `EditDrawer`, `FormPanel`, `EmptyState`. Icônes : `src/screens/Icons.tsx`.
- Couleurs : les variables (`var(--ink)`, `var(--muted)`, `var(--accent)`, `var(--ok)`, `var(--warn)`, `var(--danger)`), jamais un code `#…` : sinon le mode sombre casse.
- Travail sur une branche à soi (`git switch -c feature/front-<prénom>`), pas directement sur `feature/frontend`.
<!-- fin modifier -->

## Règles

- Aucun texte d'explication dans l'interface : ni phrase d'aide sous un bloc ou un champ, ni parenthèse dans un libellé. Seulement des libellés, des données, un état (« Envoyé à… ») ou une erreur.
- Seulement les composants existants : `src/ui/kit.tsx`, `src/ui/dither.tsx`, `src/components/ui`. Pas de liste, de graphique ni de jauge écrits à la main.
- N'écris jamais de mot de passe, jeton, clé WireGuard ou clé d'API dans un fichier, une commande affichée ou un commit. Le dépôt est **public**.
- Ne touche ni au tunnel WireGuard, ni au pare-feu, ni à la politique d'exécution de PowerShell.
- N'installe et ne mets à jour aucun paquet sans l'accord du membre. Pas de `npm audit fix`, pas de `npm update`.
- Pas d'adresse en dur dans le code : les adresses dans `.env.development.local`, les chemins dans `src/config.ts`.
- Pas de `git push`, de `git reset --hard`, ni de suppression de dossier sans l'accord explicite du membre.
- Les textes de l'interface sont en français.
- Après une modification : `npm.cmd run build` doit finir par `built in`. Il vérifie aussi les types.
- Tu ne sais pas ? Dis-le et propose de demander à Malek. N'invente ni route, ni champ, ni service.
