package com.back.global.storage.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.global.exception.BusinessException;
import com.back.global.storage.config.StorageConfig;
import com.back.global.storage.config.StorageProperties;
import com.back.support.TestS3;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** 진짜 S3처럼 서명을 검사하는 서버에 브라우저가 하는 요청을 그대로 보낸다. */
class S3FileStorageTest {

    private static final byte[] CONTENT = "0123456789abcdef".getBytes();
    private static final HttpClient BROWSER = HttpClient.newHttpClient();

    @Configuration
    @EnableConfigurationProperties(StorageProperties.class)
    @Import({StorageConfig.class, S3FileStorage.class})
    static class Config {
    }

    private final String key = "files/2026/12/30/" + UUID.randomUUID() + ".png";

    private void run(StorageTask task) {
        run(TestS3.endpoint(), task);
    }

    private void run(String endpoint, StorageTask task) {
        new ApplicationContextRunner().withUserConfiguration(Config.class).withPropertyValues(
                "storage.bucket=" + TestS3.BUCKET, "storage.region=ap-northeast-2",
                "storage.endpoint=" + endpoint, "storage.access-key=" + TestS3.ACCESS_KEY,
                "storage.secret-key=" + TestS3.SECRET_KEY,
                "storage.public-base-url=" + TestS3.endpoint() + "/" + TestS3.BUCKET + "/")
                .run(context -> task.run(context.getBean(FileStorage.class)));
    }

    private interface StorageTask {
        void run(FileStorage storage) throws Exception;
    }

    private static int put(String url, Map<String, String> headers, byte[] body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).PUT(BodyPublishers.ofByteArray(body));
        headers.forEach(request::header);
        return BROWSER.send(request.build(), BodyHandlers.discarding()).statusCode();
    }

    private static HttpResponse<byte[]> get(String url) throws Exception {
        return BROWSER.send(HttpRequest.newBuilder(URI.create(url)).build(), BodyHandlers.ofByteArray());
    }

    @Test
    void 올리고_확인하고_공개하고_지운다() {
        run(storage -> {
            assertThat(storage.findUploaded(key)).isEmpty();
            UploadTicket ticket = storage.issueUpload(key, "image/png", CONTENT.length);
            assertThat(put(ticket.url(), ticket.headers(), CONTENT)).isEqualTo(200);

            UploadedFile uploaded = storage.findUploaded(key).orElseThrow();
            assertThat(uploaded.size()).isEqualTo(CONTENT.length);
            assertThat(uploaded.head()).isEqualTo("0123456789ab".getBytes());
            assertThat(get(storage.getUrl("incoming/" + key)).statusCode()).as("확인하기 전에는 열 수 없다").isEqualTo(403);

            storage.publish(key, "image/png");
            storage.publish(key, "image/png");
            HttpResponse<byte[]> opened = get(storage.getUrl(key));
            assertThat(opened.statusCode()).isEqualTo(200);
            assertThat(opened.body()).isEqualTo(CONTENT);
            assertThat(opened.headers().firstValue("content-type")).contains("image/png");
            assertThat(opened.headers().firstValue("cache-control")).contains("public, max-age=3600");

            storage.delete(key);
            storage.delete(key);
            assertThat(get(storage.getUrl(key)).statusCode()).isEqualTo(404);
        });
    }

    @Test
    void 약속한_크기나_형식과_다르거나_헤더를_빼면_올릴_수_없다() {
        run(storage -> {
            UploadTicket ticket = storage.issueUpload(key, "image/png", CONTENT.length);

            assertThat(put(ticket.url(), ticket.headers(), new byte[CONTENT.length + 1])).isEqualTo(403);
            assertThat(put(ticket.url(), Map.of("content-type", "text/html", "if-none-match", "*"), CONTENT))
                    .isEqualTo(403);
            assertThat(put(ticket.url(), Map.of("content-type", "image/png"), CONTENT))
                    .as("덮어쓰기 금지를 뺄 수 없다").isEqualTo(403);
            assertThat(storage.findUploaded(key)).isEmpty();
        });
    }

    @Test
    void 같은_주소로_두_번_올려_내용을_바꿀_수_없다() {
        run(storage -> {
            UploadTicket ticket = storage.issueUpload(key, "image/png", CONTENT.length);
            assertThat(put(ticket.url(), ticket.headers(), CONTENT)).isEqualTo(200);

            assertThat(put(ticket.url(), ticket.headers(), "xxxxxxxxxxxxxxxx".getBytes())).isEqualTo(412);

            assertThat(storage.findUploaded(key).orElseThrow().head()).startsWith('0', '1');
        });
    }

    @Test
    void 브라우저가_스스로_붙이는_헤더는_알려_주지_않고_로그에도_주소를_남기지_않는다() {
        run(storage -> {
            UploadTicket ticket = storage.issueUpload(key, "image/png", CONTENT.length);

            assertThat(ticket.headers()).containsExactlyInAnyOrderEntriesOf(
                    Map.of("content-type", "image/png", "if-none-match", "*"));
            assertThat(ticket.toString()).doesNotContain("X-Amz-Signature");
        });
    }

    @Test
    void 저장소에_닿지_못하면_파일_오류로_답한다() {
        run("http://localhost:1", storage -> assertThatThrownBy(() -> storage.findUploaded(key))
                .isInstanceOf(BusinessException.class).hasFieldOrPropertyWithValue("errorCode",
                        com.back.global.exception.ErrorCode.FILE_UPLOAD_FAILED));
    }
}
