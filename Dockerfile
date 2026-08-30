# --- Build stage -------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Cache dependencies separately from source so a source-only change doesn't
# re-download the entire Maven repository.
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests

# --- Runtime stage -------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S taskmaster && adduser -S taskmaster -G taskmaster
COPY --from=build /app/target/taskmaster.jar app.jar
RUN mkdir -p /app/uploads && chown -R taskmaster:taskmaster /app

USER taskmaster
EXPOSE 8080

ENV SPRING_PROFILES_ACTIVE=docker
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
