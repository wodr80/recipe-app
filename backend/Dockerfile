# 백엔드 (Spring Boot 3.5 / Java 21) 멀티스테이지 빌드
# 로컬 실행 패키지(LOCAL_RUN.md) 전용. 이 개발 VM에서는 Docker 실행 검증이 불가해
# 정적 대조만 마친 상태다.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/recipe-backend-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
