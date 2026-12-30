package com.back.domain.notification.entity;

/** 회원이 따로 끌 수 있는 메일의 묶음. */
public enum EmailTopic {
    /** 지원 수락과 거절. */
    RECRUITMENT_RESULT,
    /** 수락한 뒤의 취소. */
    RECRUITMENT_CANCELLATION,
    /** 연주자 인증의 승인, 거절, 회수. */
    VERIFICATION,
    /** 닉네임 변경 심사. */
    NICKNAME,
    /** 관리자가 숨기거나 되돌린 것. */
    MODERATION
}
