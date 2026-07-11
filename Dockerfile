FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app

COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre-alpine

RUN apk add --no-cache ca-certificates tzdata
WORKDIR /app

COPY --from=builder /app/target/picjava.jar ./picjava.jar

RUN adduser -D -u 1001 picjava && chown -R picjava:picjava /app
USER picjava

VOLUME ["/app/data"]
EXPOSE 8080
ENV DATA_DIR=/app/data

CMD ["java", "-jar", "picjava.jar"]
