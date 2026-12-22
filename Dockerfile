# syntax=docker/dockerfile:1.7

# ---- Etapa 1: compilación y extracción plana (jarmode=tools) ----
FROM eclipse-temurin:25-jdk-alpine AS builder
WORKDIR /build

COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q dependency:go-offline

COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q package -Dmaven.test.skip=true && \
    java -Djarmode=tools -jar target/rag-mongodb-atlas-11labs-*.jar extract --destination /app/extracted && \
    mv /app/extracted/rag-mongodb-atlas-11labs-*.jar /app/extracted/app.jar

# ---- Etapa 2: JRE mínimo a la medida con jdeps + jlink ----
FROM eclipse-temurin:25-jdk-alpine AS jre-builder
COPY --from=builder /app/extracted /app/extracted

RUN jdeps --ignore-missing-deps -q --recursive --multi-release 25 \
      --print-module-deps --class-path '/app/extracted/lib/*' /app/extracted/app.jar > /tmp/jdeps.txt && \
    MODULES="$(tr -d '\r\n' < /tmp/jdeps.txt),jdk.naming.dns,jdk.crypto.ec,jdk.zipfs" && \
    echo "Modulos jlink: $MODULES" && \
    jlink \
      --add-modules "$MODULES" \
      --strip-debug \
      --no-man-pages \
      --no-header-files \
      --compress=zip-6 \
      --output /opt/jre

# ---- Etapa 3: runtime ultra-delgado sobre Alpine 3.21 ----
FROM alpine:3.21 AS runtime

RUN apk add --no-cache tzdata ca-certificates libstdc++ && \
    addgroup -g 10001 -S wellmart && \
    adduser -u 10001 -S -G wellmart -H -s /sbin/nologin wellmart

ENV TZ=America/Mexico_City \
    PATH="/opt/jre/bin:${PATH}"

WORKDIR /app

COPY --from=jre-builder --chown=root:root /opt/jre /opt/jre
# Verificación temprana en build: librerías nativas, Compact Object Headers, JNDI DNS y TLS
RUN /opt/jre/bin/java -XX:+UseCompactObjectHeaders -version

# Capas separadas: dependencias cambian poco, app.jar cambia en cada desarrollo
COPY --from=builder --chown=root:root /app/extracted/lib ./lib
COPY --from=builder --chown=root:root /app/extracted/app.jar ./app.jar
COPY --chown=root:root docker/entrypoint.sh ./entrypoint.sh
RUN sed -i 's/\r$//' /app/entrypoint.sh && chmod 0555 /app/entrypoint.sh

EXPOSE 8081
USER 10001:10001

# Comprueba la sonda de liveness de Spring Boot Actuator sin crear sesiones HTTP ni exponer detalles
HEALTHCHECK --interval=10s --timeout=3s --start-period=25s --retries=6 \
    CMD wget -q -T 3 -O /dev/null http://127.0.0.1:8081/actuator/health/liveness || exit 1

ENTRYPOINT ["/app/entrypoint.sh"]
