# syntax=docker/dockerfile:1
# Multi-stage build: frontend estatico + backend Spring Boot, todo servido en el puerto 8080.

# ---------- Stage 1: build del frontend ----------
FROM node:20-alpine AS frontend-build
WORKDIR /app/frontend

COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --ignore-scripts

COPY frontend/ ./
RUN npm run build

# ---------- Stage 2: build del backend ----------
# Imagen oficial de Gradle (Debian-based, no Alpine) con JDK 17 embebido, en
# la misma versión de Gradle usada en esta plataforma (8.14) para que el
# build se comporte igual que en el entorno de desarrollo. NOTA: el tag
# "gradle:8.14-jdk17" no se pudo confirmar contra Docker Hub en este entorno
# (no hay Docker disponible aquí) -- verificar que el tag exista antes del
# primer build real; si no existe, usar el jdk17 más cercano publicado para
# esa versión de Gradle.
FROM gradle:8.14-jdk17 AS backend-build
WORKDIR /app/backend

COPY backend/build.gradle backend/settings.gradle ./
COPY backend/src ./src

# El frontend compilado se empaqueta en el classpath de Spring Boot
# para que lo sirva como recursos estaticos.
COPY --from=frontend-build /app/frontend/dist ./src/main/resources/static

RUN gradle bootJar --no-daemon -x test

# ---------- Stage 3: runtime ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=backend-build /app/backend/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
