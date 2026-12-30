package com.back.domain.member.dto;

/** 다른 도메인이 회원의 글을 보여 줄지 정할 때 보는 상태. */
public enum MemberStanding {
    ACTIVE,
    /** 탈퇴를 신청했고 아직 취소할 수 있다. */
    LEAVING,
    /** 탈퇴가 확정됐다. */
    LEFT
}
