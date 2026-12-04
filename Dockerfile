# ---- build stage: pinned toolchain; dependency versions pinned by the Spring Boot 3.3.5 parent POM
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package          # tests run via `make test`; keeps `make run` well under 3 minutes

# ---- runtime stage
FROM eclipse-temurin:21.0.5_11-jre
WORKDIR /app
COPY --from=build /app/target/classes ./classes
COPY --from=build /app/target/bond-engine.jar ./app.jar
COPY data ./data

# Default: end-to-end run on the sample data (prices, schedule, benchmark), then exit.
CMD ["java", "-cp", "classes", "com.yubi.bond.Demo", "data/sample_bonds.csv"]
