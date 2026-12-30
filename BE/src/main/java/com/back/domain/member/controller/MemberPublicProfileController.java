package com.back.domain.member.controller;

import com.back.domain.member.dto.response.MemberProfileResponse;
import com.back.domain.member.dto.response.ProfileOptionsResponse;
import com.back.domain.member.service.MemberQueryService;
import com.back.global.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 다른 회원의 프로필. 공개에 동의한 인증 연주자는 누구나, 나머지는 로그인한 회원만 본다.
 * 볼 수 없는 이유는 알리지 않고 모두 404로 답한다.
 */
@RestController
@RequiredArgsConstructor
public class MemberPublicProfileController {

    private final MemberQueryService memberQueryService;

    @GetMapping("/api/public/members/{memberId}/profile")
    public ApiResponse<MemberProfileResponse> publicProfile(@PathVariable Long memberId) {
        return ApiResponse.success(memberQueryService.getPublicProfile(memberId));
    }

    /** 프로필과 모집 공고에서 고르는 악기. 회원 정보가 아니므로 누구나 본다. */
    @GetMapping("/api/v1/public/profile-options")
    public ApiResponse<ProfileOptionsResponse> profileOptions() {
        return ApiResponse.success(ProfileOptionsResponse.create());
    }

    @GetMapping("/api/members/{memberId}/profile")
    public ApiResponse<MemberProfileResponse> profile(@PathVariable Long memberId) {
        return ApiResponse.success(memberQueryService.getProfile(memberId));
    }
}
