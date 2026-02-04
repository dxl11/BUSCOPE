FROM maven:3.8.7-openjdk-17 AS build
WORKDIR /app

# Copy pom files
COPY pom.xml .
COPY buscope-storage/pom.xml buscope-storage/
COPY buscope-dsl/pom.xml buscope-dsl/
COPY buscope-engine/pom.xml buscope-engine/
COPY buscope-collector/pom.xml buscope-collector/
COPY buscope-analyzer/pom.xml buscope-analyzer/
COPY buscope-api/pom.xml buscope-api/

# Download dependencies
RUN mvn dependency:go-offline -B

# Copy source code
COPY buscope-storage/src buscope-storage/src
COPY buscope-dsl/src buscope-dsl/src
COPY buscope-engine/src buscope-engine/src
COPY buscope-collector/src buscope-collector/src
COPY buscope-analyzer/src buscope-analyzer/src
COPY buscope-api/src buscope-api/src

# Build application
RUN mvn clean package -DskipTests

# Runtime stage
FROM openjdk:17-jre-slim
WORKDIR /app

# Copy built JAR
COPY --from=build /app/buscope-api/target/buscope-api-*.jar app.jar

# Expose port
EXPOSE 8080

# Run application
ENTRYPOINT ["java", "-jar", "app.jar"]
