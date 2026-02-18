FROM eclipse-temurin:17-jdk-alpine

WORKDIR /app

COPY eureka-server/target/*.jar eureka-server.jar

EXPOSE 8761

# SPRING_PROFILES_ACTIVE from env: docker (docker-compose) or native (ECS)
ENTRYPOINT ["java", "-jar", "eureka-server.jar"]
