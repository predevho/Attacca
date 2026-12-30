package com.back.global.common;

import com.fasterxml.jackson.annotation.JsonValue;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;

/**
 * 시각 순으로 읽는 목록의 커서. 마지막으로 보여 준 행의 시각과 id다. 같은 시각이면 id로 순서를 정한다.
 * 주소에는 뜻을 알 수 없는 글자로 나가고, 요청 파라미터로 받으면 스프링이 {@link #from}으로 되돌린다.
 */
public record TimeCursor(LocalDateTime at, Long id) {

    /** 가장 늦은 시각. 늦은 것부터 읽는 목록의 맨 앞이다. */
    public static final TimeCursor LATEST =
            new TimeCursor(LocalDateTime.of(9999, 1, 1, 0, 0), Long.MAX_VALUE);

    public static TimeCursor orLatest(TimeCursor cursor) {
        return cursor == null ? LATEST : cursor;
    }

    /** 읽을 수 없는 값이면 IllegalArgumentException이나 DateTimeException을 던진다. 응답은 400이 된다. */
    public static TimeCursor from(String text) {
        String[] parts = new String(Base64.getUrlDecoder().decode(text), StandardCharsets.US_ASCII).split(",", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("커서가 아니다");
        }
        LocalDateTime at = LocalDateTime.parse(parts[0]);
        // DB가 다루지 못하는 연도로 조회하면 서버 오류가 난다.
        if (at.getYear() < 1 || at.isAfter(LATEST.at)) {
            throw new IllegalArgumentException("커서의 시각이 범위를 벗어났다");
        }
        return new TimeCursor(at, Long.valueOf(parts[1]));
    }

    @JsonValue
    @Override
    public String toString() {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString((at + "," + id).getBytes(StandardCharsets.US_ASCII));
    }
}
