plugins {
    java
    id("org.springframework.boot") version "3.4.5"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com"
version = "0.0.1-SNAPSHOT"

// Boot 3.4가 고른 1.20은 Docker 29와 통신하지 못한다.
extra["testcontainers.version"] = "1.21.4"
description = "attacca"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    // RabbitMQ와 STOMP로 통신할 때 쓴다.
    implementation("io.projectreactor.netty:reactor-netty-http")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")
    // refresh 토큰 화이트리스트(로테이션·철회). DOMAIN-COMMON-STATUTE §4.1
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    // 스키마 관리는 Hibernate가 아니라 Flyway가 한다(ddl-auto는 validate).
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation(platform("software.amazon.awssdk:bom:2.31.16"))
    implementation("software.amazon.awssdk:s3")
    implementation("io.jsonwebtoken:jjwt-api:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")
    compileOnly("org.projectlombok:lombok")
    developmentOnly("org.springframework.boot:spring-boot-devtools")
    runtimeOnly("org.postgresql:postgresql")
    annotationProcessor("org.projectlombok:lombok")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    // 테스트는 진짜 PostgreSQL에서 돈다. Docker가 켜져 있어야 한다.
    testImplementation("org.testcontainers:postgresql")
    testCompileOnly("org.projectlombok:lombok")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testAnnotationProcessor("org.projectlombok:lombok")
}

tasks.withType<Test> {
    useJUnitPlatform()
    // 운영과 같은 시간대. LocalDateTime이 PC나 CI 서버의 시간대를 따르지 않게 한다.
    systemProperty("user.timezone", "Asia/Seoul")
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    systemProperty("user.timezone", "Asia/Seoul")
    // 로컬 개발에서만 쓰는 값. 운영은 JWT_SECRET이 없으면 기동하지 않는다.
    // docker-compose의 Mailpit. 보낸 메일은 http://localhost:8025 에서 본다.
    environment.putIfAbsent("MAIL_HOST", "localhost")
    environment.putIfAbsent("MAIL_PORT", "1025")
    environment.putIfAbsent("MAIL_FROM", "Attacca <no-reply@localhost>")
    // docker-compose의 S3 호환 서버. 올린 파일은 http://localhost:8333/attacca/files/... 에서 본다.
    environment.putIfAbsent("S3_BUCKET", "attacca")
    environment.putIfAbsent("S3_ENDPOINT", "http://localhost:8333")
    environment.putIfAbsent("S3_ACCESS_KEY", "attacca")
    environment.putIfAbsent("S3_SECRET_KEY", "attacca-local")
    environment.putIfAbsent("FILES_BASE_URL", "http://localhost:8333/attacca")
    environment.putIfAbsent("JWT_SECRET", "local-dev-secret-please-change-in-real-environment-0123456789")
}
