package com.back.domain.member.repository;

/** 프로필 이미지 배치 조회 projection. 회원 id → 저장소 키. */
public interface MemberImageKey {
    Long getMemberId();
    String getImageKey();
}
