package com.back.domain.chat.repository;

/** 방 목록에 보일 참여자 한 명. otherCount는 그 방에서 나를 뺀 전체 인원이다. */
public interface RoomMemberPreview {
    Long getRoomId();
    Long getMemberId();
    long getOtherCount();
}
