package com.back.global.websocket;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 채팅에서 허용하는 STOMP 주소와 방 번호 추출 규칙.
 *
 * <p>구독 주소는 {@code /topic/} 뒤에 빗금을 더 쓸 수 없다. RabbitMQ가 거절한다.
 *
 * <p>주소 전체가 정확히 일치할 때만 방 번호를 돌려준다. 브로커와 핸들러는 와일드카드나 겹친
 * 슬래시도 매칭하므로, 앞부분만 비교하면 참여자 검사를 우회할 수 있다.
 */
public final class ChatRoomDestination {

    private static final Pattern TOPIC = Pattern.compile("/topic/rooms\\.([1-9][0-9]*)");
    private static final Pattern APP = Pattern.compile("/app/rooms/([1-9][0-9]*)/typing");

    private ChatRoomDestination() {
    }

    /** 이 방의 참여자들이 구독하는 주소 {@code /topic/rooms.{roomId}}. */
    public static String topicOf(Long roomId) {
        return "/topic/rooms." + roomId;
    }

    /** {@link #topicOf}의 반대. */
    static Optional<Long> roomIdOfTopic(String destination) {
        return roomId(TOPIC, destination);
    }

    /** 전송 주소 {@code /app/rooms/{roomId}/typing}. 메시지는 REST로 보낸다. */
    static Optional<Long> roomIdOfApp(String destination) {
        return roomId(APP, destination);
    }

    private static Optional<Long> roomId(Pattern pattern, String destination) {
        if (destination == null) {
            return Optional.empty();
        }
        Matcher matcher = pattern.matcher(destination);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.valueOf(matcher.group(1)));
        } catch (NumberFormatException e) { // Long 범위를 넘는 번호
            return Optional.empty();
        }
    }
}
