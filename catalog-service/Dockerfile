# Etape 1 : compilation (Java 17, Maven). Le cache evite de retelecharger les dependances.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -q -B package -Dmaven.test.skip=true

# Etape 2 : image finale, sans Maven ni code source
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/app.jar app.jar
USER 1000
ENTRYPOINT ["java", "-jar", "app.jar"]
