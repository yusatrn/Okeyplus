# Stage 1: Build React + TypeScript Frontend
FROM node:22-alpine AS frontend-build
WORKDIR /app/frontend
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# Stage 2: Build Spring Boot Backend with Embedded React Frontend
FROM maven:3.9-eclipse-temurin-21 AS backend-build
WORKDIR /app/backend
COPY backend/pom.xml ./
RUN mvn -B dependency:go-offline
COPY backend/src ./src
COPY --from=frontend-build /app/frontend/dist ./src/main/resources/static
RUN mvn -B package -DskipTests

# Stage 3: Lightweight Production Runtime (tuned for 512MB free cloud tiers)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=backend-build /app/backend/target/okeyplus-backend-1.0.0.jar app.jar
ENV PORT=8080
ENV DB_PATH=/tmp/okeyplus-db
EXPOSE 8080
ENTRYPOINT ["java", "-Xms128m", "-Xmx350m", "-XX:+UseSerialGC", "-jar", "app.jar"]
