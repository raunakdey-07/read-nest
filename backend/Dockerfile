# ReadNest backend (Spring Boot, Java 17) as a container, used by Render (render.yaml) or any Docker host.
#   docker build -t readnest-api backend
#   one server, SQLite on a volume (pilot):
#     docker run -p 8080:8080 -e APP_ENV=prod -e JWT_SECRET=... -e KYC_ENCRYPTION_KEY=... -e MONGODB_URI=... -v readnest-data:/var/data readnest-api
#   several servers (scale): no volume; give DATABASE_URL (or DB_URL), REDIS_URL, STORAGE_TYPE=s3 + S3_* - see HANDOFF.md
#   extra JVM flags without rebuilding: -e JAVA_TOOL_OPTIONS="-XX:+UseG1GC"   (the JVM reads it by itself)

# ---- 1. build the jar (tests run on your computer / in VS Code, not here) ----
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B clean package -DskipTests

# ---- 2. small image that only runs it ----
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 readnest && mkdir -p /var/data && chown readnest /var/data
COPY --from=build /src/target/readnest-backend-1.0.0.jar /app/app.jar
USER readnest
# Pilot only: the SQLite file, its backups and uploads live on the persistent disk at /var/data.
# With PostgreSQL these three are ignored (backups off, files in S3 when STORAGE_TYPE=s3).
ENV APP_ENV=prod \
    DATA_DIR=/var/data/db \
    UPLOAD_DIR=/var/data/uploads \
    BACKUP_ENABLED=true \
    ADMIN_PORT=0 \
    TZ=Asia/Kolkata
EXPOSE 8080
# probes for the platform (Render, Kubernetes, ECS): GET /actuator/health/liveness and /actuator/health/readiness
# fits a 512 MB server; raise the plan if the logs show OutOfMemoryError
CMD ["java", "-XX:MaxRAMPercentage=70", "-XX:+UseSerialGC", "-Xss512k", "-jar", "/app/app.jar"]
