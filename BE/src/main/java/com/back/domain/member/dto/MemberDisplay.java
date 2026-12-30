package com.back.domain.member.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 다른 도메인(FEED 등)에 노출할 작성자 표시정보. 닉네임, 인증 뱃지, 프로필 이미지(없으면 null).
 * {@code hasProfile}이 false면 탈퇴했거나 신청한 회원이라 프로필을 열 수 없다.
 */
public record MemberDisplay(@JsonProperty("id") Long memberId, String nickname, boolean verified,
        String profileImageUrl, boolean hasProfile) {
}
