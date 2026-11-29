# syntax=docker/dockerfile:1.7
# ---------------------------------------------------------------------------
# Backend Spring Boot (Java 21) - imagen multi-stage para Render.
# Render construye esta imagen y la ejecuta como Web Service.
# ---------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Cachea dependencias antes de copiar el codigo fuente.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# -Dmaven.test.skip=true evita compilar/ejecutar tests dentro de la imagen.
# Los tests corren en GitHub Actions (CI), no en el build de Render.
RUN mvn -B -q -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine AS runtime

# Usuario sin privilegios.
RUN addgroup -S app && adduser -S app -G app

WORKDIR /app
COPY --from=build /build/target/*.jar /app/app.jar

# Render inyecta PORT. En local el valor por defecto es 8080.
ENV PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"

EXPOSE 8080
USER app

# JAVA_TOOL_OPTIONS es leido por la JVM; permite ajustar memoria sin cambiar el CMD.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
