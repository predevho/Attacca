package com.back.domain.chat.entity;

/** 1:1 방을 받는 사람이 수락했는가. 단체방은 늘 {@link #OPEN}이다. */
public enum RequestStatus {
    /** 아직 메시지가 없다. 첫 메시지를 보낼 때 정한다. */
    NEW,
    /** 받는 사람의 답을 기다린다. */
    PENDING,
    /** 거절했거나, 기다리는 사이 차단하거나 나갔다. 보낸 사람에게는 PENDING과 똑같이 보인다. */
    DECLINED,
    OPEN
}
