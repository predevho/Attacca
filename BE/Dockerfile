# --- 빌드 ---
# JDK 21 고정. Gradle 8.11.1은 JDK 25에서 Kotlin DSL 컴파일에 실패한다.
FROM gradle:8.11.1-jdk21 AS build
WORKDIR /src

# 의존성 레이어를 먼저 굳혀 소스만 바뀐 재빌드를 빠르게 한다.
COPY build.gradle.kts settings.gradle.kts ./
RUN gradle dependencies --no-daemon || true

COPY src ./src
# 테스트는 CI에서 이미 돌았다. 이미지 빌드에서 또 돌리지 않는다(테스트에는 Docker가 필요하다).
RUN gradle bootJar --no-daemon -x test

# --- 실행 ---
FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

# root로 돌리지 않는다. 파일은 S3에 두므로 이 안에 쓰는 것이 없다.
RUN useradd --system --uid 10001 attacca
USER attacca

COPY --from=build --chown=attacca:attacca /src/build/libs/*.jar app.jar

# 8080: API와 채팅, 9000: 상태 확인과 지표(밖에 열지 않는다)
EXPOSE 8080 9000

# 컨테이너 메모리에 맞춰 힙을 잡는다. 힙 밖에서도 200MB 넘게 쓰므로 운영은 더 낮게 준다(docker-compose.prod.yml).
ENV JAVA_OPTS="-XX:MaxRAMPercentage=50"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
