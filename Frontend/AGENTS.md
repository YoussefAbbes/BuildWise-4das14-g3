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

## Règles

- N'écris jamais de mot de passe, jeton, clé WireGuard ou clé d'API dans un fichier, une commande affichée ou un commit. Le dépôt est **public**.
- Ne touche ni au tunnel WireGuard, ni au pare-feu, ni à la politique d'exécution de PowerShell.
- N'installe et ne mets à jour aucun paquet sans l'accord du membre. Pas de `npm audit fix`, pas de `npm update`.
- Pas d'adresse en dur dans le code : les adresses dans `.env.development.local`, les chemins dans `src/config.ts`.
- Pas de `git push`, de `git reset --hard`, ni de suppression de dossier sans l'accord explicite du membre.
- Les textes de l'interface sont en français.
- Après une modification : `npm.cmd run build` doit finir par `built in`. Il vérifie aussi les types.
- Tu ne sais pas ? Dis-le et propose de demander à Malek. N'invente ni route, ni champ, ni service.
