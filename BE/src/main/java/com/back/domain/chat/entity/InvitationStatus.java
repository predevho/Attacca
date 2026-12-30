package com.back.domain.chat.entity;

/** 단체방 초대의 상태. 수락하면 참여자가 되고 초대는 지운다. */
public enum InvitationStatus {
    PENDING,
    /** 거절했거나 초대한 사람과 차단이 생겼다. 방에 있는 사람에게는 PENDING과 똑같이 보인다. */
    DECLINED
}
