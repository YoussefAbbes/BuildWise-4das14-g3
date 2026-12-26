# Étape 1 : compiler le JAR
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

# Conserver le cache des dépendances Maven
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

# Étape 2 : image finale
FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

USER 1000

EXPOSE 8086

ENTRYPOINT ["java", "-jar", "app.jar"]