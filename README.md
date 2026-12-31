<p align="center">
  <img src="Documentation/Images/banniere.webp" alt="BuildWise, le suivi de chantiers, de la première tâche au dernier dinar" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-17-12215a?style=flat-square" alt="Java 17">
  <img src="https://img.shields.io/badge/Spring_Boot-4.1-12215a?style=flat-square&logo=springboot&logoColor=white" alt="Spring Boot 4.1">
  <img src="https://img.shields.io/badge/React-19-12215a?style=flat-square&logo=react&logoColor=white" alt="React 19">
  <img src="https://img.shields.io/badge/RabbitMQ-4-f99455?style=flat-square&logo=rabbitmq&logoColor=white" alt="RabbitMQ 4">
  <img src="https://img.shields.io/badge/Keycloak-26-f99455?style=flat-square&logo=keycloak&logoColor=white" alt="Keycloak 26">
  <img src="https://img.shields.io/badge/Docker-Compose-f99455?style=flat-square&logo=docker&logoColor=white" alt="Docker Compose">
</p>

<p align="center">
  <a href="#lancer-le-projet">Lancer</a> ·
  <a href="#lapplication">L'application</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#les-services">Services</a> ·
  <a href="#développer">Développer</a> ·
  <a href="#léquipe">Équipe</a>
</p>

BuildWise suit les chantiers d'une entreprise du bâtiment au même endroit : les tâches et leur avancement, les équipes et leurs heures, les matériaux et leurs ruptures, le budget, les notes des ouvriers. Quand une tâche prend du retard ou qu'un stock passe sous son seuil, l'alerte arrive d'elle-même.

Projet Applications Web Distribuées, ESPRIT, 4DAS14, groupe 3.

## Lancer le projet

Il faut Docker avec 8 Go de mémoire, 10 de préférence (Docker Desktop : Settings, Resources, Memory). La pile en prend environ 7, dont 1,2 pour Elasticsearch.

```bash
docker compose up -d                          # premier lancement : plusieurs minutes, les images se construisent
docker compose --profile demo run --rm demo   # données d'exemple et un compte par rôle
```

Ouvrir ensuite **http://localhost:3000** et se connecter avec un de ces comptes. Le mot de passe est le même pour tous : `DEMO_PASSWORD`, dans [.env.example](.env.example).

| Compte | Rôle | Ce qu'il fait |
|---|---|---|
| `chef.projet@buildwise.tn` | Chef de projet | gère les chantiers, les tâches, l'équipe et le budget |
| `chantier@buildwise.tn` | Chef de chantier | pointe les heures, note les ouvriers, signale les pénuries |
| `achats@buildwise.tn` | Responsable achats | gère le catalogue et le stock, passe les commandes |
| `direction@buildwise.tn` | Direction | consulte l'avancement et les coûts |
| `admin@buildwise.tn` | Administrateur | gère les comptes et les entreprises |
| `superadmin@buildwise.tn` | Super administrateur | a tous les droits, dans tous les services |

Les comptes `chantier`, `achats` et `direction` sont créés par la commande `demo`. Pour changer les mots de passe, copier `.env.example` en `.env` avant le premier lancement.

<details>
<summary><b>Les autres adresses</b> : API, Eureka, Keycloak, RabbitMQ, e-mails</summary>

<br>

| Adresse | Quoi |
|---|---|
| http://localhost:8080/swagger-ui.html | la documentation des API de tous les services, par la Gateway |
| http://localhost:8761 | Eureka : les services enregistrés |
| http://localhost:8180 | Keycloak (compte `admin`) |
| http://localhost:15673 | RabbitMQ (compte `buildwise`) |
| http://localhost:8025 | les e-mails envoyés (liens d'accès, mot de passe oublié) |

</details>

<details>
<summary><b>Lancer une partie seulement, changer le nombre de copies, arrêter</b></summary>

<br>

```bash
docker compose up -d front planning           # peu de mémoire : Compose ajoute ce dont ces services dépendent
docker compose up -d --scale workforce=3      # trois copies de workforce au lieu de deux
docker compose down                           # arrêter ; avec -v, les données sont effacées aussi
```

La Gateway envoie chaque requête à la copie du service la moins occupée.

</details>

<details>
<summary><b>Comptes, e-mails, fichiers joints et assistant IA</b></summary>

<br>

- **Nouveau compte** : « Demander un accès » sur l'écran de connexion, puis l'administrateur accepte dans Utilisateurs. La personne reçoit un lien à usage unique et choisit son mot de passe.
- **E-mails** : ils restent dans la boîte de test. Pour qu'ils partent vraiment, remplir `SMTP_HOST` et la suite dans `.env`.
- **Avis proposé par l'IA** : mettre `GROQ_API_KEY` ou `ANTHROPIC_API_KEY` dans `.env`. Sans clé, on note à la main.
- **Assistant IA** : il a son propre dépôt et sa clé d'API. Son conteneur rejoint cette pile sous le nom `assistant`. Sans lui, le reste fonctionne.
- **Inspection visuelle** : `BUILDWISE_VISION_ENABLED=true` dans `.env`, puis `docker compose --profile vision up -d` (carte NVIDIA).
- **Fichiers joints** (certifications, bons de livraison, factures) : ils vont dans le Floci du Dell, VPN de l'équipe allumé. Sans lui, le reste fonctionne.

</details>

<details>
<summary><b>Publier les images, puis les lancer ailleurs (KillerCoda)</b></summary>

<br>

```bash
docker login
# DOCKERHUB_USER=<compte Docker Hub> dans .env
docker compose build
docker compose push
```

Sur l'autre machine, il faut seulement `docker-compose.yml`, le dossier `docker/` et le même `.env` : `docker compose up -d` télécharge les images au lieu de les construire.

Une machine KillerCoda a 2 Go de mémoire : y lancer une partie, `docker compose up -d front planning`, puis ouvrir le port 3000 (menu Traffic / Ports).

</details>

## L'application

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="Documentation/Images/tableau-de-bord-sombre.webp">
  <img src="Documentation/Images/tableau-de-bord-clair.webp" alt="Tableau de bord : avancement des chantiers, tâches en retard, budget consommé et alertes ouvertes" width="100%">
</picture>

<p align="center"><sub>Le tableau de bord du chef de projet. Chaque rôle a le sien, en clair ou en sombre. Les captures montrent des données d'exemple.</sub></p>

<table>
  <tr>
    <td width="50%" valign="top">
      <img src="Documentation/Images/planning.webp" alt="Planning des tâches par chantier sur deux semaines">
      <p><b>Planning</b><br>Les tâches de tous les chantiers sur une même frise, avec les retards et les blocages.</p>
    </td>
    <td width="50%" valign="top">
      <img src="Documentation/Images/taches.webp" alt="Tableau kanban des tâches : à faire, en cours, bloquées, terminées">
      <p><b>Tâches</b><br>Un kanban où une tâche bloquée dit pourquoi elle l'est.</p>
    </td>
  </tr>
  <tr>
    <td valign="top">
      <img src="Documentation/Images/evaluations.webp" alt="Répartition des notes et carte d'un ouvrier avec ses cinq critères">
      <p><b>Évaluations</b><br>Cinq critères par avis et une carte par ouvrier. On décrit le travail en une phrase, l'IA propose l'avis, le chef de chantier décide.</p>
    </td>
    <td valign="top">
      <img src="Documentation/Images/ouvriers.webp" alt="Ouvriers placés selon leur note et leur taux horaire">
      <p><b>Ouvriers</b><br>Qui est bien noté, à quel taux, et qui est encore libre cette semaine.</p>
    </td>
  </tr>
  <tr>
    <td valign="top">
      <img src="Documentation/Images/budget.webp" alt="Budget d'un chantier : dépense par poste et projection">
      <p><b>Budget</b><br>Le coût réel, et la projection de ce que coûtera le chantier terminé.</p>
    </td>
    <td valign="top">
      <img src="Documentation/Images/stock.webp" alt="Niveau de stock de chaque matériau par rapport à son seuil">
      <p><b>Stock</b><br>Chaque matériau face à son seuil : ce qui est en orange est à commander.</p>
    </td>
  </tr>
  <tr>
    <td valign="top">
      <img src="Documentation/Images/carte.webp" alt="Carte des chantiers en Tunisie et alertes récentes">
      <p><b>Carte</b><br>Où sont les chantiers, et où en est chacun.</p>
    </td>
    <td valign="top">
      <img src="Documentation/Images/alertes.webp" alt="Alertes ouvertes par semaine et par type">
      <p><b>Alertes</b><br>Retard, pénurie, dépassement, sécurité. Une alerte se ferme quand sa cause est corrigée.</p>
    </td>
  </tr>
</table>

## Architecture

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="Documentation/Images/architecture-sombre.webp">
  <img src="Documentation/Images/architecture-clair.webp" alt="Le navigateur parle au front, qui passe par l'API Gateway. Elle s'appuie sur Keycloak et Eureka pour joindre les huit services, qui échangent des événements par RabbitMQ." width="100%">
</picture>

Le navigateur parle au front (nginx), qui relaie `/api` vers la Gateway. La Gateway vérifie le jeton Keycloak et trouve le service dans Eureka. Les services se parlent de deux façons :

- **par appel direct** (OpenFeign), quand la réponse est nécessaire tout de suite. Resilience4j coupe l'appel si l'autre service est en panne ;
- **par événement** (RabbitMQ), quand il suffit de prévenir. Celui qui publie n'attend personne.

### Un exemple : un ouvrier noté 1 sur 5 en sécurité

```mermaid
sequenceDiagram
    actor C as Chef de chantier
    participant G as Gateway
    participant E as evaluation
    participant W as workforce
    participant R as RabbitMQ
    participant N as notification
    participant S as search
    C->>G: avis et notes, avec le jeton
    G->>E: jeton vérifié
    E->>W: cet ouvrier existe-t-il ? (OpenFeign)
    W-->>E: oui
    E-->>C: avis enregistré
    E-)R: worker.rated, worker.safety-alert
    par chacun à son rythme
        R-)N: crée l'alerte de sécurité
    and
        R-)S: met l'ouvrier à jour dans la recherche
    end
```

<details>
<summary><b>Qui publie quoi, et qui écoute</b></summary>

<br>

Tout passe par l'exchange `buildwise.events`.

| Publié par | Événements | Écoutés par |
|---|---|---|
| `identity` | `user.*`, `access.requested` | notification |
| `planning` | `project.*`, `task.*` | notification, search, budget (avancement), workforce (tâche supprimée) |
| `workforce` | `worker.upserted`, `worker.deleted`, `hours.logged` | search, evaluation, budget (heures) |
| `materials` | `material.*` | notification, search, budget (livraison) |
| `budget` | `budget.*` | notification (dépassement), search |
| `evaluation` | `worker.rated`, `worker.safety-*`, `review.criteria-saved` | notification (sécurité), search, evaluation (écrans en direct) |

</details>

## Les services

| Service | Port | Base | Rôle | Responsable |
|---|---|---|---|---|
| [`eureka`](Backend/eureka) | 8761 | | annuaire des services | Malek Chine |
| [`gateway`](Backend/gateway) | 8080 | | entrée unique, routes, contrôle du jeton | Malek Chine |
| [`identity`](Backend/identity) | 8081 | MySQL | entreprises, utilisateurs, connexion par Keycloak | Malek Chine |
| [`planning`](Backend/planning) | 8083 | PostgreSQL | chantiers, phases, tâches | Malek Chine |
| [`workforce`](Backend/workforce) | 8084 | MongoDB | ouvriers, affectations, pointages, certifications | Ikram Soula |
| [`materials`](Backend/materials) | 8085 | MongoDB | catalogue, stocks, ruptures, commandes | Nourhene Zouabi |
| [`budget`](Backend/budget) | 8086 | PostgreSQL | lignes de budget, dépenses, factures | Sabri Ben Felah |
| [`evaluation`](Backend/evaluation) | 8088 | MongoDB | avis et notes des ouvriers | Youssef Abbes |
| [`search`](Backend/search) | 8082 | Elasticsearch | recherche dans tout le projet | Ahmed Zouari |
| [`notification`](Backend/notification) | 8087 | MongoDB, Redis | notifications, service commun | toute l'équipe |

Chaque service a sa propre base. Pour économiser la mémoire, des bases partagent un serveur (MongoDB : quatre bases, PostgreSQL : deux).

## Développer

```bash
cd Backend/evaluation && mvn spring-boot:run   # un service seul
cd Backend/evaluation && mvn test              # ses tests
cd Frontend && npm ci && npm run dev           # le front seul, http://localhost:5174
```

Les réglages par défaut d'un service (`application.properties`) visent la plateforme commune de l'équipe, sur son VPN. Pour lancer un service dans Docker en restant relié à cette plateforme, voir [docker-compose.dell.yml](docker-compose.dell.yml).

```
Backend/             un dossier par service, avec son Dockerfile
Frontend/            l'application React (Frontend/README.md, Frontend/AGENTS.md)
Documentation/       images de cette page, diagrammes, présentation
docker/              realm Keycloak et données d'exemple
docker-compose.yml   la pile complète
```

Une branche par sujet, `feature/<service>-<sujet>`. `main` ne reçoit que ce qui a été vérifié.

## L'équipe

**Malek Chine** · **Ikram Soula** · **Nourhene Zouabi** · **Sabri Ben Felah** · **Youssef Abbes** · **Ahmed Zouari**

ESPRIT, 4DAS14, groupe 3, projet Applications Web Distribuées, 2026.
