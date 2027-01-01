# 1. Build the jar. The tests run in Jenkins, not here
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
# Downloads the libraries first, so a code change does not download them again
RUN mvn -q dependency:go-offline
COPY src src
RUN mvn -q package -DskipTests

# 2. Run it: a small image with only Java and our jar
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# Not as root
RUN adduser -D app
USER app
EXPOSE 8081
CMD ["java", "-jar", "app.jar"]
