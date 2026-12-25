FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system app && mkdir data && chown app data
COPY --from=build /src/target/dues-matcher-*.jar app.jar
USER app
ENV PORT=8080
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=70", "-jar", "app.jar"]
