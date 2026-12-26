FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY ProviderSimulator.java .
RUN javac ProviderSimulator.java

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/*.class ./
USER 1000
ENTRYPOINT ["java", "ProviderSimulator"]
