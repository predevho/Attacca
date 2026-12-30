package com.back.global.storage.upload;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FileTypeTest {

    @ParameterizedTest
    @CsvSource({"image/jpeg,a.JPG,JPEG", "image/jpeg,a.jpeg,JPEG", "IMAGE/PNG,내 사진.png,PNG",
            "image/webp,a.b.webp,WEBP", "application/pdf,악보.pdf,PDF"})
    void 형식과_확장자가_맞으면_찾는다(String contentType, String name, FileType expected) {
        assertThat(FileType.of(contentType, name)).contains(expected);
    }

    @ParameterizedTest
    @CsvSource({"image/svg+xml,a.svg", "image/gif,a.gif", "image/png,a.jpg", "text/html,a.png",
            "image/png,png", "image/png,a.png.html"})
    void 받지_않는_형식이거나_서로_다르면_찾지_않는다(String contentType, String name) {
        // 이름이 "png"뿐이면 확장자가 없는 것이다
        assertThat(FileType.of(contentType, name)).isEmpty();
    }

    @Test
    void 파일의_앞부분이_형식과_다르면_거절한다() {
        assertThat(FileType.PNG.matches(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0})).isTrue();
        assertThat(FileType.PNG.matches("<html><script>".getBytes(StandardCharsets.UTF_8))).isFalse();
        assertThat(FileType.PNG.matches(new byte[] {(byte) 0x89})).isFalse();
        assertThat(FileType.WEBP.matches("RIFF0000WEBP".getBytes(StandardCharsets.UTF_8))).isTrue();
        assertThat(FileType.WEBP.matches("RIFF0000WAVE".getBytes(StandardCharsets.UTF_8))).isFalse();
        assertThat(FileType.JPEG.matches(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).isTrue();
        assertThat(FileType.PDF.matches("%PDF-1.7".getBytes(StandardCharsets.UTF_8))).isTrue();
    }
}
