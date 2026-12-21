FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src/backend
COPY backend/pom.xml .
COPY backend/openapi.json .
COPY backend/src ./src
COPY skills/learning-os/SKILL.md /src/skills/learning-os/SKILL.md
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp -Dmaven.test.skip=true package && \
    java -Djarmode=tools -jar target/learning-os-backend-*.jar extract --layers --launcher --destination /src/extracted

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S learningos && adduser -S -G learningos learningos
WORKDIR /app
COPY --from=build --chown=learningos:learningos /src/extracted/dependencies/ ./
COPY --from=build --chown=learningos:learningos /src/extracted/spring-boot-loader/ ./
COPY --from=build --chown=learningos:learningos /src/extracted/snapshot-dependencies/ ./
COPY --from=build --chown=learningos:learningos /src/extracted/application/ ./
USER learningos
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70.0 -XX:+UseG1GC"
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=4s --start-period=20s --retries=3 \
    CMD wget -q -T 3 -O /dev/null http://127.0.0.1:8080/api/v1/health || exit 1
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
