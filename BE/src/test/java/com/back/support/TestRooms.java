package com.back.support;

import com.back.domain.chat.entity.ChatRoom;
import org.springframework.jdbc.core.JdbcTemplate;

/** 채팅 시험 자료. */
public final class TestRooms {

    private TestRooms() {
    }

    /**
     * 1:1 대화를 수락한 사이로 만든다. 단체방에 부르면 바로 참여한다.
     * 참여자를 넣지 않아 어느 쪽의 목록에도 보이지 않는다.
     */
    public static void acquaint(JdbcTemplate jdbc, Long memberId, Long... others) {
        for (Long other : others) {
            jdbc.update("insert into chat_room (type, created_by, direct_key, request_status, last_message_at, created_at, "
                    + "updated_at) values ('DIRECT', ?, ?, 'OPEN', now(), now(), now()) on conflict do nothing",
                    memberId, ChatRoom.directKey(memberId, other));
        }
    }
}
