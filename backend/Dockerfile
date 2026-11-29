# syntax=docker/dockerfile:1
#
# Imagen del backend de Passly (PAS-48, condicion G1: todo levanta con `docker compose up`).
#
# Dos etapas: la primera compila con Maven, la segunda solo lleva el JRE y el jar. Containerizar
# el proceso no cambia que el contenedor que administra el ciclo de vida de los componentes
# (scopes, @PostConstruct/@PreDestroy, transacciones) es el contenedor IoC de Spring: Docker
# empaqueta el proceso, Spring administra los beans.

# ---- Etapa 1: compilacion ----
FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /app

# Primero solo el pom: si no cambio, Docker reutiliza la capa con las dependencias bajadas.
COPY pom.xml .
RUN --mount=type=cache,id=passly-maven,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
# Los tests corren en CI contra Postgres real; aca solo se empaqueta.
RUN --mount=type=cache,id=passly-maven,target=/root/.m2 mvn -B -q -DskipTests package \
    && cp target/backend-*.jar /app/passly.jar

# ---- Etapa 2: ejecucion ----
FROM eclipse-temurin:21-jre
WORKDIR /app

# curl solo para el healthcheck de docker compose (/actuator/health).
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 passly

COPY --from=build /app/passly.jar /app/passly.jar
USER passly

EXPOSE 8080
# UTC por el mismo motivo que en pom.xml: el alias de zona horaria de Windows no existe en la
# imagen de Postgres. Dentro del contenedor no pasa, pero se fija igual para que los logs y
# los timestamps sean los mismos en cualquier maquina.
ENTRYPOINT ["java", "-Duser.timezone=UTC", "-XX:MaxRAMPercentage=75", "-jar", "/app/passly.jar"]
