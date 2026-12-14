# Build:  docker build -t roamplan-api backend
# Run:    docker run -p 8080:8080 -e CASSANDRA_CONTACT_POINTS=host.docker.internal:9042 roamplan-api
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests && cp target/roamplan-api-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 roamplan
USER roamplan
COPY --from=build /app.jar /app/app.jar
EXPOSE 8080
# Free hosting tiers have ~512 MB RAM: keep the heap well inside it.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
