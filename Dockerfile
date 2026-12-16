# The backend as a container image: docker build -t job-board-backend .
# Two stages: the first has the JDK and Maven and builds the jar; the second has only a JRE and runs it,
# so the image people run is smaller and has no build tools in it.

FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
# Dependencies first: this layer is reused as long as pom.xml doesn't change, even when the code does.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw --batch-mode --quiet dependency:go-offline
COPY src/ src/
# The tests need Docker (Testcontainers) and run in CI instead.
RUN --mount=type=cache,target=/root/.m2 ./mvnw --batch-mode --quiet package -DskipTests \
    && cp target/job-board-backend-*.jar app.jar \
    # Splits the jar into layers (libraries, then our code), so an update only replaces the small last layer.
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

FROM eclipse-temurin:25-jre
# curl, for the health check below.
RUN apt-get update && apt-get install --yes --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
# Never run as root: a weakness in the app then can't take over the container.
RUN groupadd --system app && useradd --system --gid app --home /app app \
    && mkdir -p /data/uploads && chown app:app /data/uploads
WORKDIR /app
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./
USER app
ENV SPRING_PROFILES_ACTIVE=prod \
    APP_STORAGE_ROOT=/data/uploads
# Uploaded CVs and logos. Mount a volume here, or they are lost with the container.
VOLUME /data/uploads
EXPOSE 8080
# Healthy once the app answers and reaches its database (Flyway migrations take a moment on the first start).
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD curl --fail --silent http://127.0.0.1:8080/actuator/health || exit 1
# Use up to 75% of the container's memory limit for the Java heap.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
