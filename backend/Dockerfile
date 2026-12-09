# syntax=docker/dockerfile:1

# ---------- Etapa 1: build ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Copiar primero el wrapper y los descriptores para aprovechar la cache de capas.
COPY gradlew ./
COPY gradle ./gradle
COPY settings.gradle build.gradle ./
# Windows checkouts can leave CRLF on gradlew; strip it so the shebang works in Linux.
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew

# Codigo fuente y build del jar ejecutable (sin tests: la imagen es de despliegue; el CI corre la suite).
COPY src ./src
RUN ./gradlew --no-daemon clean bootJar -x test \
    && find build/libs -maxdepth 1 -name '*.jar' ! -name '*-plain.jar' -exec cp {} app.jar \;

# ---------- Etapa 2: runtime ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

# Usuario no root (buena practica en contenedores).
RUN groupadd --system app && useradd --system --gid app app
COPY --from=build /workspace/app.jar app.jar
RUN chown app:app app.jar
USER app

# La plataforma (Railway) define PORT; application-prod.properties lo respeta (server.port=${PORT:8090}).
EXPOSE 8090
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"
# Perfil productivo por defecto: un contenedor nunca debe arrancar con la config de dev.
# Se puede sobrescribir con la variable SPRING_PROFILES_ACTIVE de la plataforma.
ENV SPRING_PROFILES_ACTIVE=prod

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
