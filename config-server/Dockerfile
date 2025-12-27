FROM openjdk:17-jdk-slim

WORKDIR /app

COPY target/*.jar config-server.jar
COPY config-repo /app/config-repo

EXPOSE 8888

ENTRYPOINT ["java", "-jar", "config-server.jar"]
