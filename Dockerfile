# syntax=docker/dockerfile:1.7

FROM eclipse-temurin:25-jdk-alpine AS builder
WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY common-contracts/pom.xml common-contracts/pom.xml
COPY gateway-service/pom.xml gateway-service/pom.xml
COPY auth-service/pom.xml auth-service/pom.xml
COPY infrastructure-service/pom.xml infrastructure-service/pom.xml
COPY event-service/pom.xml event-service/pom.xml
COPY order-service/pom.xml order-service/pom.xml
COPY payment-service/pom.xml payment-service/pom.xml
COPY waitingroom-service/pom.xml waitingroom-service/pom.xml

RUN chmod +x mvnw

ARG SERVICE_NAME
COPY common-contracts/src common-contracts/src
COPY ${SERVICE_NAME}/src ${SERVICE_NAME}/src

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -pl ${SERVICE_NAME} -am package -DskipTests -B && \
    cp ${SERVICE_NAME}/target/*.jar /workspace/app.jar

FROM eclipse-temurin:25-jre-alpine AS runtime
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=builder /workspace/app.jar /app/app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser
ENV JAVA_OPTS="-Xms64m -Xmx192m -XX:MaxMetaspaceSize=128m"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]