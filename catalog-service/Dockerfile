FROM maven:3.9-eclipse-temurin-17-alpine AS build
WORKDIR /workspace
COPY pom.xml .
COPY common/pom.xml common/
COPY catalog-service/pom.xml catalog-service/
COPY order-service/pom.xml order-service/
COPY common/src common/src
COPY catalog-service/src catalog-service/src
RUN mvn -pl catalog-service -am package -DskipTests

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /workspace/catalog-service/target/catalog-service-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]