FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn --batch-mode --no-transfer-progress verify

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/zyra-0.1.0-SNAPSHOT.jar /app/zyra.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/zyra.jar"]
