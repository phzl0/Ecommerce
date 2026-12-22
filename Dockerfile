# ── Build ────────────────────────────────────────────────
FROM maven:3.9.6-eclipse-temurin-17 AS build
WORKDIR /app

# Dependências numa camada própria: só baixam de novo quando o pom.xml muda.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ── Runtime ──────────────────────────────────────────────
FROM eclipse-temurin:17-jre
WORKDIR /app

# Usuário sem privilégio, com UID fixo (o compose ajusta o volume de imagens para ele).
RUN groupadd --system --gid 10001 app \
 && useradd --system --uid 10001 --gid app --home-dir /app --shell /usr/sbin/nologin app \
 && mkdir -p /app/storage \
 && chown app:app /app/storage

COPY --from=build --chown=app:app /app/target/*.jar app.jar

USER app
EXPOSE 8080

# A JVM usa no máximo 75% da memória do contêiner e encerra em OutOfMemory
# (o restart do compose sobe de novo) em vez de ficar travada.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["java", "-jar", "app.jar"]
