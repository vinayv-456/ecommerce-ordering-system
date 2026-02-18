FROM eclipse-temurin:17-jdk-alpine

WORKDIR /app

COPY api-gateway/target/*.jar api-gateway.jar

EXPOSE 8080

# SPRING_PROFILES_ACTIVE from env: docker (docker-compose) or native (ECS)
ENTRYPOINT ["java", "-jar", "api-gateway.jar"]
