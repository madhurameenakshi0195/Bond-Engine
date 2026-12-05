# Default target (`make run`): compile the dependency-free engine core + demo with plain javac.
# No Maven download, so a cold build only pulls one pinned JDK image.
# The Maven/Spring stages below are only built for `make serve` (docker build --target serve).

# ---- REST API build (used by `make serve` only); versions pinned by the Spring Boot 3.3.5 parent POM
FROM maven:3.9.9-eclipse-temurin-21 AS api-build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21.0.5_11-jre AS serve
WORKDIR /app
COPY --from=api-build /app/target/bond-engine.jar ./app.jar
COPY data ./data
CMD ["java", "-jar", "app.jar"]

# ---- default: end-to-end demo + benchmark (must stay LAST so it is the default target)
FROM eclipse-temurin:21.0.5_11-jdk AS demo
WORKDIR /app
COPY src/main/java/com/yubi/bond/core ./src/com/yubi/bond/core
COPY src/main/java/com/yubi/bond/Demo.java ./src/com/yubi/bond/Demo.java
RUN javac -d classes $(find src -name '*.java')
COPY data ./data
CMD ["java", "-cp", "classes", "com.yubi.bond.Demo", "data/sample_bonds.csv"]