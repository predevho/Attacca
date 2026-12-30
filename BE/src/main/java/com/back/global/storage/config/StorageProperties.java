package com.back.global.storage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

/**
 * 파일 저장소 설정.
 *
 * @param publicBaseUrl 파일을 여는 주소의 앞부분. 운영에서는 CloudFront 도메인이다.
 * @param endpoint 로컬과 테스트에서 쓰는 S3 호환 서버의 주소. 운영에서는 비워 두고 AWS S3를 쓴다.
 * @param accessKey {@code endpoint}를 쓸 때만 필요하다. 운영에서는 키를 두지 않고 EC2의 IAM 역할을 쓴다.
 */
@ConfigurationProperties(prefix = "storage")
public record StorageProperties(String bucket, String region, String publicBaseUrl,
        String endpoint, String accessKey, String secretKey) {

    public StorageProperties {
        Assert.hasText(bucket, "S3_BUCKET을 설정해야 합니다.");
        Assert.hasText(region, "S3_REGION을 설정해야 합니다.");
        Assert.hasText(publicBaseUrl, "FILES_BASE_URL을 설정해야 합니다.");
        Assert.isTrue(StringUtils.hasText(endpoint) || !StringUtils.hasText(accessKey),
                "운영에서는 S3 접근 키를 쓰지 않습니다. S3_ACCESS_KEY는 S3_ENDPOINT와 함께만 설정합니다.");
        publicBaseUrl = StringUtils.trimTrailingCharacter(publicBaseUrl, '/');
    }

    boolean usesLocalServer() {
        return StringUtils.hasText(endpoint);
    }
}
