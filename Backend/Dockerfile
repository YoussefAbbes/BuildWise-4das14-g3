# Une seule recette pour les dix services : le contexte de build est le dossier du service (voir docker-compose.yml).
#   À la main :  docker build -f Backend/Dockerfile -t buildwise-planning Backend/planning

# Étape 1 : compiler le jar (les tests se lancent avec mvn test, pas ici)
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
# le cache garde ~/.m2 entre les builds : les dépendances ne sont téléchargées qu'une fois
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

# Étape 2 : l'image finale n'a que Java et le jar, et ne tourne pas en root
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER 1000
ENTRYPOINT ["java", "-jar", "app.jar"]
