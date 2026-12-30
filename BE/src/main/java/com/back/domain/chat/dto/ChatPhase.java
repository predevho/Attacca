package com.back.domain.chat.dto;

import com.back.domain.chat.entity.ChatRoom;

/** 보는 사람이 이 방에서 무엇을 할 수 있는지. 보낸 사람에게 거절한 사실이 드러나지 않게 두 경우를 하나로 준다. */
public enum ChatPhase {
    /** 메시지가 없는 1:1. */
    NEW,
    /** 내가 보낸 요청의 답을 기다린다. */
    WAITING,
    /** 받은 요청. 수락하거나 거절한다. */
    REQUESTED,
    /** 내가 거절한 요청. 마음이 바뀌면 수락할 수 있다. */
    DECLINED,
    OPEN;

    public static ChatPhase of(ChatRoom room, Long viewerId) {
        return switch (room.getRequestStatus()) {
            case NEW -> NEW;
            case OPEN -> OPEN;
            case PENDING -> room.isRequestedTo(viewerId) ? REQUESTED : WAITING;
            case DECLINED -> room.isRequestedTo(viewerId) ? DECLINED : WAITING;
        };
    }
}
