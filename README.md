# BuildWise

Suivi de chantiers pour une entreprise du bâtiment : chantiers et tâches, équipes et pointages, matériaux et ruptures, budget, évaluation des ouvriers.
Projet Applications Web Distribuées, ESPRIT, 4DAS14, groupe 3.

## Lancer le projet

Il faut Docker avec 6 Go de mémoire (la pile en prend environ 3,6) (Docker Desktop : Settings, Resources, Memory).
L'analyse photo locale des EPI est facultative et demande davantage de mémoire (prévoir 8 Go ou plus).

```bash
docker compose up -d                          # premier lancement : plusieurs minutes, les images se construisent
docker compose --profile demo run --rm demo   # données d'exemple et un compte par rôle
```

| Adresse | Quoi |
|---|---|
| http://localhost:3000 | l'application |
| http://localhost:8080/swagger-ui.html | la documentation des API de tous les services, par la Gateway |
| http://localhost:8761 | Eureka : les services enregistrés |
| http://localhost:8180 | Keycloak (compte `admin`) |
| http://localhost:15673 | RabbitMQ (compte `buildwise`) |
| http://localhost:8025 | les e-mails envoyés (liens d'accès, mot de passe oublié) |

Comptes de démonstration, tous avec le mot de passe `DEMO_PASSWORD` de [.env.example](.env.example) :

| Compte | Rôle |
|---|---|
| admin@buildwise.tn | administrateur |
| chef.projet@buildwise.tn | chef de projet |
| chantier@buildwise.tn | chef de chantier |
| achats@buildwise.tn | responsable achats |
| direction@buildwise.tn | direction |

Les trois derniers sont créés par la commande `demo`. Pour changer les mots de passe, copier `.env.example` en `.env` avant le premier lancement.

Nouveau compte : « Demander un accès » sur l'écran de connexion, puis l'administrateur accepte dans Utilisateurs. La personne reçoit un lien à usage unique et choisit son mot de passe.
Les e-mails restent dans la boîte de test ; pour qu'ils partent vraiment, remplir `SMTP_HOST` et la suite dans `.env`.

L'assistant IA a son propre dépôt et sa clé d'API : son conteneur rejoint cette pile sous le nom `assistant`. Sans lui, le reste fonctionne.

Une partie seulement (peu de mémoire) : `docker compose up -d front planning`. Compose ajoute ce dont ces services dépendent.

Pour activer l'inspection visuelle des EPI, décommenter `BUILDWISE_VISION_ENABLED=true` dans `.env`, puis lancer `docker compose --profile vision up -d`. Le premier démarrage télécharge le modèle local Qwen2.5-VL (environ 2 Go) ; les photos ne quittent pas le réseau Docker et ne sont pas conservées. L'analyse reste indicative et doit être vérifiée par un responsable.

Arrêter : `docker compose down`. Avec `-v`, les données sont effacées aussi.

### Publier les images, puis les lancer ailleurs (KillerCoda)

```bash
docker login
# DOCKERHUB_USER=<compte Docker Hub> dans .env
docker compose build
docker compose push
```

Sur l'autre machine, il faut seulement `docker-compose.yml`, le dossier `docker/` et le même `.env` : `docker compose up -d` télécharge les images au lieu de les construire.
Une machine KillerCoda a 2 Go de mémoire : y lancer une partie, `docker compose up -d front planning`, puis ouvrir les ports 3000 et 8761 (menu Traffic / Ports).

## Architecture

Le navigateur parle au front (nginx), qui relaie `/api` vers la Gateway. La Gateway vérifie le jeton Keycloak et trouve le service dans Eureka.
Les services s'appellent entre eux par OpenFeign, ou publient des événements dans RabbitMQ. Chacun a sa propre base ; pour économiser la mémoire, des bases partagent un serveur (MongoDB : quatre bases, PostgreSQL : deux).

| Service | Port | Base | Rôle | Responsable |
|---|---|---|---|---|
| `eureka` | 8761 | | annuaire des services | Malek Chine |
| `gateway` | 8080 | | entrée unique, routes, contrôle du jeton | Malek Chine |
| `identity` | 8081 | MySQL | entreprises, utilisateurs, connexion par Keycloak | Malek Chine |
| `planning` | 8083 | PostgreSQL | chantiers, phases, tâches | Malek Chine |
| `workforce` | 8084 | MongoDB | ouvriers, affectations, pointages, certifications | Ikram Soula |
| `materials` | 8085 | MongoDB | catalogue, stocks, ruptures, commandes | Nourhene Zouabi |
| `budget` | 8086 | PostgreSQL | lignes de budget, dépenses, factures | Sabri Ben Felah |
| `evaluation` | 8088 | MongoDB | avis et notes des ouvriers | Youssef Abbes |
| `search` | 8082 | Meilisearch | recherche dans tout le projet | Ahmed Zouari |
| `notification` | 8087 | MongoDB, Redis | notifications, service commun | toute l'équipe |

Technologies : Java 17, Spring Boot 4.1, Spring Cloud Gateway, Eureka, OpenFeign, Resilience4j, RabbitMQ, Keycloak ; React 19, Vite, TypeScript, Tailwind CSS.

## Dossiers

```
Backend/             un dossier par service, avec son Dockerfile
Frontend/            l'application React (Frontend/README.md, Frontend/AGENTS.md)
Documentation/       diagrammes, présentation
docker/              realm Keycloak et données d'exemple
docker-compose.yml   la pile complète
```

## Développer

Un service seul : `mvn spring-boot:run` dans son dossier. Ses réglages par défaut (`application.properties`) visent la plateforme commune de l'équipe, sur son VPN.
Le front seul : `npm ci` puis `npm run dev` dans `Frontend/`.
Les tests d'un service : `mvn test` dans son dossier.

Une branche par sujet, `feature/<service>-<sujet>`. `main` ne reçoit que ce qui a été vérifié.
