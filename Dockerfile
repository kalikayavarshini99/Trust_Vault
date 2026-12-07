# =====================================================================================
#  TrustVault image: the React UI and the Spring Boot API in one container.
#  You do not run this by hand: on EC2,  docker compose up -d --build  builds it.
#
#  Three stages, so the final image holds only a Java runtime and one JAR
#  (no Node, no Maven, no source code):
#    1. frontend  builds the React app with Node
#    2. backend   builds the JAR with Maven, with the React build inside it
#    3. runtime   runs the JAR as an unprivileged user
# =====================================================================================

# ---- 1. Build the React frontend -----------------------------------------------------
FROM node:22-slim AS frontend
WORKDIR /build/frontend
# Dependencies first: Docker reuses this layer until package-lock.json changes.
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ---- 2. Build the Spring Boot JAR ----------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build/backend
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src/main ./src/main
# Spring Boot serves everything in static/ at "/", so the React app ships inside the JAR.
COPY --from=frontend /build/frontend/dist ./src/main/resources/static
# Tests need a MySQL server and run on your laptop (mvn verify) before you deploy.
RUN mvn -B -q package -Dmaven.test.skip=true

# ---- 3. Runtime ----------------------------------------------------------------------
FROM eclipse-temurin:21-jre
RUN groupadd --system trustvault && useradd --system --gid trustvault --no-create-home trustvault
WORKDIR /app
COPY --from=backend /build/backend/target/trustvault.jar /app/app.jar
USER trustvault
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
