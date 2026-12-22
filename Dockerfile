FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
ARG BUILD_REVISION=""
RUN if [ -n "$BUILD_REVISION" ]; then \
      printf '%s' "$BUILD_REVISION" | grep -Eq '^[0-9a-f]{40}$' && [ "${#BUILD_REVISION}" -eq 40 ] || exit 1; \
      printf '\nworkbench.revision=%s\n' "$BUILD_REVISION" >> src/main/resources/application.properties; \
    fi && mvn -q -B package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/geo-workbench.jar app.jar
ENV SPRING_PROFILES_ACTIVE=web
USER 10001
ENTRYPOINT ["java","-Duser.home=/tmp","-jar","app.jar"]
