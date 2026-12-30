package com.back.global.storage.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class StoragePropertiesTest {

    private static StorageProperties properties(String bucket, String baseUrl, String endpoint, String accessKey) {
        return new StorageProperties(bucket, "ap-northeast-2", baseUrl, endpoint, accessKey, accessKey);
    }

    @Test
    void 운영은_키_없이_쓰고_주소_끝의_빗금은_없앤다() {
        StorageProperties properties = properties("attacca", "https://files.example.com/", "", "");

        assertThat(properties.usesLocalServer()).isFalse();
        assertThat(properties.publicBaseUrl()).isEqualTo("https://files.example.com");
    }

    @Test
    void 버킷이나_공개_주소가_없으면_기동하지_않는다() {
        assertThatThrownBy(() -> properties("", "https://x", "", "")).hasMessageContaining("S3_BUCKET");
        assertThatThrownBy(() -> properties("attacca", "", "", "")).hasMessageContaining("FILES_BASE_URL");
    }

    @Test
    void 운영_S3에_고정_키를_쓰려_하면_기동하지_않는다() {
        assertThatThrownBy(() -> properties("attacca", "https://x", "", "AKIA")).hasMessageContaining("S3_ACCESS_KEY");
        assertThat(properties("attacca", "https://x", "http://localhost:8333", "local").usesLocalServer()).isTrue();
    }
}
