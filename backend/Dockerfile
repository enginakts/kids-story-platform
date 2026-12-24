FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -ntp dependency:go-offline
COPY src src
# Testler CI'da çalışır (.github/workflows/tests.yml)
RUN ./mvnw -B -ntp package -DskipTests && rm -f target/*.original && mv target/*.jar /app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
  && useradd --system --uid 10001 --user-group masal && mkdir /media && chown masal:masal /media
COPY --from=build /app.jar app.jar
USER masal
ENV SPRING_PROFILES_ACTIVE=prod MEDIA_DIR=/media JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
  CMD curl -fsS -o /dev/null http://127.0.0.1:8080/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
