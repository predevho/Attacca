package com.back.domain.member.dto.response;

import com.back.domain.member.dto.response.ProfileOptionsResponse.OptionItem;
import java.util.List;

/**
 * 다른 회원의 프로필. 비회원에게도 나가므로 이메일, 로그인 아이디, 가입일은 넣지 않는다.
 * 비회원은 악기 선택지를 따로 읽을 수 없어 악기 이름을 함께 준다. (DOMAIN-MEMBER-STATUTE §3.2)
 */
public record MemberProfileResponse(Long id, String nickname, boolean verified, List<OptionItem> instruments,
        String bio, String profileImageUrl) {
}
