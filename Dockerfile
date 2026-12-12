FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
RUN mvn -q -B package
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/geo-workbench.jar app.jar
ENV SPRING_PROFILES_ACTIVE=web
USER 10001
ENTRYPOINT ["java","-Duser.home=/tmp","-jar","app.jar"]
