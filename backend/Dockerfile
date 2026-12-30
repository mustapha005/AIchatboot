# ---- Build ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---- Run ----
FROM eclipse-temurin:17-jre
WORKDIR /app

# curl : necessaire a la sonde HEALTHCHECK ci-dessous (absent de l'image JRE).
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/*

COPY --from=build /app/target/*.jar app.jar
COPY knowledge-base ./knowledge-base

# SECURITE (Trivy DS-0002) : ne pas executer le conteneur en root.
# Un processus compromis heriterait sinon des privileges root dans le conteneur.
RUN useradd --system --uid 10001 --no-create-home crediz \
 && chown -R crediz:crediz /app
USER crediz

EXPOSE 8080

# SECURITE (Trivy DS-0026) : sonde de vivacite, pour que l'orchestrateur
# detecte une instance degradee au lieu de continuer a lui router du trafic.
# On interroge une route applicative : toute reponse HTTP (y compris 401)
# prouve que le serveur repond ; seul un echec de connexion fait echouer la sonde.
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD curl -sS -o /dev/null http://127.0.0.1:8080/api/auth/login || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
