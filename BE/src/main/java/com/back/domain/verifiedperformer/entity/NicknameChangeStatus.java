package com.back.domain.verifiedperformer.entity;

/** 닉네임 변경 신청의 상태. PENDING만 끝나지 않은 상태다. */
public enum NicknameChangeStatus {
    PENDING,
    APPROVED,
    REJECTED,
    /** 본인이 취소했거나, 인증이 회수되거나 탈퇴를 신청해 심사할 이유가 없어졌다. */
    CANCELED
}
