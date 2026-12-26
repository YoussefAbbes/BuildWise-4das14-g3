# BuildWise Search

## Moteur Elasticsearch

Le service utilise Elasticsearch comme moteur unique. Pour un essai local, démarrez Elasticsearch 9.4.2 :

```powershell
docker run --name buildwise-elasticsearch -p 9200:9200 `
  -e discovery.type=single-node `
  -e xpack.security.enabled=false `
  -e ES_JAVA_OPTS="-Xms512m -Xmx512m" `
  -v buildwise-es-data:/usr/share/elasticsearch/data `
  -d docker.elastic.co/elasticsearch/elasticsearch:9.4.2
```

Le mode sans sécurité est réservé au développement local. Pour un serveur protégé, configurez
`ELASTICSEARCH_URL`, `ELASTICSEARCH_USERNAME` et `ELASTICSEARCH_PASSWORD` dans l’environnement.
Si Search tourne dans Docker et Elasticsearch sur l’hôte, utilisez
`ELASTICSEARCH_URL=http://host.docker.internal:9200`. Si les deux tournent dans Compose, utilisez
le nom du service Elasticsearch sur leur réseau partagé.
Puis lancez Search depuis `Backend\search` ; les index `projects`, `workers`, `materials` et `alerts`
sont créés au démarrage. Elasticsearch applique un analyseur français et une recherche multi-champs
tolérante aux fautes (`fuzziness=AUTO`).

L’API actuelle reste compatible avec le front :

```text
GET http://localhost:8082/search?q=ordinatuer%20portable
GET http://localhost:8082/search?q=Rad%C3%A8s&type=projects&page=0&size=20
```

Les nouveaux enregistrements arrivent par les événements RabbitMQ déjà consommés par Search.
Pour importer les données déjà présentes, connectez-vous avec un compte autorisé (par exemple
PROJECT_MANAGER), puis appelez `POST /search/reindex` via la Gateway. Search récupère les projets,
ouvriers, matériaux et notes auxquels ce compte a accès, puis les indexe dans Elasticsearch.
La réponse précise les volumes importés. Les alertes historiques ne sont pas exposées par une API
source et ne peuvent donc pas être réimportées; les nouvelles alertes continuent d'arriver par RabbitMQ.
