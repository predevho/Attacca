package com.back.support;

import java.time.Duration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** 로컬 개발과 같은 S3 호환 서버. 서명한 크기·형식·덮어쓰기 금지를 진짜 S3처럼 검사한다. */
public final class TestS3 {

    public static final String BUCKET = "attacca";
    public static final String ACCESS_KEY = "attacca";
    public static final String SECRET_KEY = "attacca-local";

    /** 공개하는 것은 {@code files/} 아래뿐이다. */
    private static final String CONFIG = "/etc/seaweedfs/s3.json";

    private static final GenericContainer<?> CONTAINER =
            new GenericContainer<>(DockerImageName.parse("chrislusf/seaweedfs:4.59"))
                    .withCopyFileToContainer(MountableFile.forHostPath("local/s3.json"), CONFIG)
                    .withCommand("mini", "-dir=/data", "-bucket=" + BUCKET, "-s3.config=" + CONFIG)
                    .withExposedPorts(8333)
                    .waitingFor(Wait.forLogMessage(".*created bucket.*", 1)
                            .withStartupTimeout(Duration.ofSeconds(90)));

    static {
        CONTAINER.start();
    }

    private TestS3() {
    }

    public static String endpoint() {
        return "http://%s:%d".formatted(CONTAINER.getHost(), CONTAINER.getMappedPort(8333));
    }

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("storage.endpoint", TestS3::endpoint);
        registry.add("storage.public-base-url", () -> endpoint() + "/" + BUCKET);
    }
}
