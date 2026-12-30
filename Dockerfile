FROM eclipse-temurin:21-jdk-alpine AS construccion
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -q package -DskipTests && mv target/reservas-*.jar app.jar

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D app
USER app
COPY --from=construccion /src/app.jar /app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app.jar"]
