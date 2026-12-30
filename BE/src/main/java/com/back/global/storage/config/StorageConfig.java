package com.back.global.storage.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** S3 연결. 기동할 때는 S3에 접속하지 않는다. */
@Configuration
public class StorageConfig {

    /** 저장소가 응답하지 않을 때 요청 하나가 서버를 붙잡는 최대 시간. */
    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(10);

    @Bean
    AwsCredentialsProvider storageCredentials(StorageProperties properties) {
        return properties.usesLocalServer()
                ? StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()))
                : DefaultCredentialsProvider.create();
    }

    @Bean
    S3Client s3Client(StorageProperties properties, AwsCredentialsProvider storageCredentials) {
        var builder = S3Client.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(storageCredentials)
                .overrideConfiguration(override -> override.apiCallTimeout(CALL_TIMEOUT));
        if (properties.usesLocalServer()) {
            builder.endpointOverride(URI.create(properties.endpoint())).forcePathStyle(true);
        }
        return builder.build();
    }

    @Bean
    S3Presigner s3Presigner(StorageProperties properties, AwsCredentialsProvider storageCredentials,
            S3Client s3Client) {
        var builder = S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(storageCredentials)
                .s3Client(s3Client);
        if (properties.usesLocalServer()) {
            builder.endpointOverride(URI.create(properties.endpoint()))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        return builder.build();
    }
}
