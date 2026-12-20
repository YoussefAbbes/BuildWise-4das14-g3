# BuildWise, interface

React 19 + TypeScript, servi par Vite. Vérification des types : `tsc-rs` (portage Rust du compilateur TypeScript 7).

```
npm install
npm run dev        # http://localhost:5174
npm run build      # tsc-rs puis vite build -> dist/
```

## Où sont les adresses : un seul endroit

| Fichier | Rôle |
|---|---|
| `.env.development` | Les valeurs en développement : préfixe de l'API, Gateway visée. Suivi par git. (Le dépôt ignore les fichiers nommés `.env` : ne mettez rien dans un fichier de ce nom.) |
| `.env.production` | Les valeurs du déploiement. |
| `.env.development.local`, `.env.local` | Les valeurs d'une machine (non suivies par git) : elles remplacent celles de `.env.development`. |
| `src/config.ts` | Le seul fichier du code qui lit ces valeurs, et la liste de tous les chemins de la Gateway (`endpoints`). |
| `vite.config.ts` | Lit les mêmes fichiers pour relayer le préfixe de l'API vers la Gateway en développement. |

| Variable | Défaut | Sens |
|---|---|---|
| `VITE_API_BASE` | `/api` | Préfixe de toutes les requêtes. Chemin relatif : le serveur qui sert la page le relaie vers la Gateway (Vite en développement, nginx une fois déployé). Adresse complète : appel direct, la Gateway doit alors autoriser l'origine (CORS). |
| `BW_GATEWAY` | `http://10.66.0.10:18080` | La Gateway vers laquelle Vite relaie `VITE_API_BASE`. Inutile une fois déployé. |
| `VITE_DEMO` | `false` | Laisser à `false` : seule la connexion par e-mail et mot de passe existe ici. (À `true`, l'écran de connexion propose des comptes de démonstration sur des données d'exemple.) |
| `VITE_MAP_TILES` | OpenStreetMap Deutschland | Serveur des tuiles de la carte (modèle Leaflet `{z}/{x}/{y}`). À changer si le serveur ralentit ; d'autres adresses sans clé sont en commentaire dans `.env.development`. |
| `VITE_MAP_CREDIT` | `© contributeurs OpenStreetMap, rendu OSM.de` | Crédit affiché sur la carte : celui que demande le serveur choisi. |
| `VITE_MAP_TILES_ALT`, `VITE_MAP_CREDIT_ALT` | Esri World Topo, `Tuiles © Esri` | Serveur de secours : la carte y passe toute seule si le premier ne répond plus (trois refus de suite, ou des tuiles encore attendues après 7 s). |

Changer de plateforme (Gateway d'un collègue par le tunnel, pile de test, production) : une ligne dans `.env.development.local`, jamais dans le code.

```
# .env.development.local, exemples
BW_GATEWAY=http://10.66.0.10:18080    # la Gateway de l'équipe, par le tunnel (déjà la valeur par défaut)
BW_GATEWAY=http://localhost:18080     # la pile de test privée (infra/test-stack)
```

Ajouter un appel : son chemin va dans `endpoints` (`src/config.ts`), l'appel passe par `api()` (`src/api/http.ts`), qui ajoute le préfixe, le jeton, et traduit les refus des services.

## Se connecter

**E-mail et mot de passe** : `POST /auth/login` (identity, par la Gateway), puis `GET /me`. Les écrans lisent alors les services ; créer, modifier et supprimer partent vers eux.

Chaque service vérifie le rôle et l'entreprise du compte (guide de l'équipe, section 10). L'interface ne demande à un service que ce que le rôle peut lire (`reads` dans `src/mock/flow.ts`) et ne montre pas un bloc dont le rôle ne lit pas les données.

La session reste dans `sessionStorage` : recharger la page ne déconnecte pas, fermer l'onglet si.

## Comment le code est rangé

- `src/mock/data.ts` : les données que lisent les écrans : les réponses des services une fois connecté (et les types).
- `src/api/live.ts` : lit les services, traduit leurs réponses, calcule ce qu'ils ne gardent pas (alertes, séries des graphiques).
- `src/api/actions.ts` : créer, modifier, supprimer, une description par type d'élément.
- `src/mock/store.tsx` : session, réglages, messages, confirmation.
- `src/mock/flow.ts` : écrans et droits par rôle, les mêmes que ceux que vérifient les services.
- `src/assistant/` : l'assistant (bouton dans la barre, panneau, conversation). Une couche à part : `shell/Shell.tsx` la monte à côté de la page et la charge à la demande, `service.ts` est son seul lien avec le service, par la Gateway (`/assistant/**`). Il n'existe que pour une session réelle. Sans le service derrière la Gateway, le panneau s'ouvre et chaque question affiche une erreur.
- `src/login-panel/` : le panneau de l'écran de connexion (alias `@panel/`).
- `src/screens/` : les écrans. `src/ui/` : composants partagés et graphiques.
