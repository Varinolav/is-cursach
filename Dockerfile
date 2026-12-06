# Сборка и запуск приложения в контейнере (для локального тестирования через docker compose).

# 1. Клиент React
FROM node:20-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# 2. Серверная часть; собранный клиент кладётся в build/frontend и попадает в JAR
FROM eclipse-temurin:17-jdk AS backend
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew --no-daemon -q dependencies > /dev/null
COPY src src
COPY --from=frontend /app/build/frontend build/frontend
RUN ./gradlew --no-daemon -q bootJar -PskipFrontend

# 3. Запуск
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=backend /app/build/libs/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
