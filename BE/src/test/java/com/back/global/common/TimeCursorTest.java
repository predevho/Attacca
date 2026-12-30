package com.back.global.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TimeCursorTest {

    @Test
    void 글자로_바꿨다가_되돌려도_시각의_정밀도가_그대로다() {
        TimeCursor cursor = new TimeCursor(LocalDateTime.of(2026, 12, 30, 9, 0, 0, 123_456_000), 42L);

        assertThat(cursor.toString()).matches("[A-Za-z0-9_-]+");
        assertThat(TimeCursor.from(cursor.toString())).isEqualTo(cursor);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-12-30T09:00:00", "2026-12-30T09:00:00,", "2026-12-30T09:00:00,x", "어제,1",
            "+999999999-01-01T00:00:00,1", "-4800-01-01T00:00:00,1"})
    void 커서가_아닌_값은_받지_않는다(String content) {
        String text = Base64.getUrlEncoder().withoutPadding().encodeToString(content.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> TimeCursor.from(text)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void 페이지_번호처럼_생긴_값도_받지_않는다() {
        assertThatThrownBy(() -> TimeCursor.from("1")).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> TimeCursor.from("가나다")).isInstanceOf(IllegalArgumentException.class);
    }
}
