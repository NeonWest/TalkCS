# Container image for hosting platforms that run Docker (e.g. Render).
# Build stage: Java 21 and Node.js 22, because bootJar also builds the frontend.
FROM eclipse-temurin:21-jdk AS build
COPY --from=node:22-bookworm-slim /usr/local/bin/node /usr/local/bin/node
COPY --from=node:22-bookworm-slim /usr/local/lib/node_modules /usr/local/lib/node_modules
RUN ln -s /usr/local/lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
 && ln -s /usr/local/lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx
WORKDIR /app
COPY backend/ backend/
COPY frontend/ frontend/
RUN cd backend && chmod +x gradlew && ./gradlew bootJar --no-daemon

# Run stage: only the Java runtime and the single executable JAR
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/backend/build/libs/backend-0.0.1-SNAPSHOT.jar app.jar
COPY docker-entrypoint.sh docker-entrypoint.sh
# Stay within small memory limits (Render's free plan has 512 MB)
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
ENTRYPOINT ["sh", "/app/docker-entrypoint.sh"]
