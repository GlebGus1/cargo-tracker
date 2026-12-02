# ---------- 1. Сборка: Maven + JDK 17 ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Сначала качаем только зависимости: слой кэшируется, и правка кода
# не заставляет заново скачивать весь репозиторий Maven.
COPY pom.xml .
RUN mvn -B -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

# ---------- 2. Запуск: только JRE, образ получается заметно меньше ----------
FROM eclipse-temurin:17-jre-jammy AS runtime
WORKDIR /app

# /app/uploads — каталог фотофиксации (app.upload-dir). В docker-compose
# он смонтирован именованным томом, чтобы фото не пропадали при пересборке.
RUN mkdir -p /app/uploads && chown -R 1000:1000 /app/uploads

COPY --from=build /workspace/target/cargo-tracker-backend.jar /app/app.jar

ENV APP_UPLOAD_DIR=/app/uploads
EXPOSE 8080
VOLUME ["/app/uploads"]

USER 1000

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-jar", "/app/app.jar"]
