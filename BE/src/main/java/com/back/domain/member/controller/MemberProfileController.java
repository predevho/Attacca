package com.back.domain.member.controller;

import com.back.domain.member.dto.response.MemberIdentityResponse;
import com.back.domain.member.dto.response.ProfileImageResponse;
import com.back.domain.member.dto.response.ProfileResponse;
import com.back.domain.member.dto.request.UpdateProfileRequest;
import com.back.domain.member.dto.request.WithdrawalRequest;
import com.back.domain.member.dto.response.EmailCodeResponse;
import com.back.domain.member.dto.request.UpdateNicknameRequest;
import com.back.domain.member.dto.response.WithdrawalResponse;
import com.back.domain.member.email.EmailCodeService;
import com.back.domain.member.service.MemberProfileService;
import com.back.domain.member.service.MemberWithdrawalService;
import com.back.global.common.ApiResponse;
import com.back.global.storage.upload.UploadIdRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.back.domain.member.dto.request.ChangePasswordRequest;
import com.back.domain.member.dto.response.TokenPairResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 프로필 API. 모두 인증 필요(기본 인가 규칙) — principal은 JWT의 회원 id(Long).
 */
@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberProfileController {

    private final MemberProfileService memberProfileService;
    private final MemberWithdrawalService withdrawalService;
    private final EmailCodeService emailCodeService;
    private final com.back.domain.member.service.MemberPasswordService memberPasswordService;

    @GetMapping("/me")
    public ApiResponse<MemberIdentityResponse> getMyIdentity(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success(memberProfileService.getMyIdentity(memberId));
    }

    /**
     * 본인 닉네임만 부분 수정한다. PATCH는 회원 전체를 교체하지 않는 HTTP 의미에 맞고,
     * principal을 서비스 입력으로 사용해 다른 회원 수정 경계를 만들지 않는다.
     */
    @PatchMapping("/me")
    public ApiResponse<MemberIdentityResponse> updateMyNickname(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody UpdateNicknameRequest request) {
        return ApiResponse.success(memberProfileService.updateNickname(memberId, request));
    }

    @PostMapping("/me/onboarding")
    public ApiResponse<TokenPairResponse> completeOnboarding(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody UpdateNicknameRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return ApiResponse.success(memberProfileService.completeOnboarding(memberId, request, userAgent));
    }

    @GetMapping("/me/profile")
    public ApiResponse<ProfileResponse> getMyProfile(@AuthenticationPrincipal Long memberId) {
        return ApiResponse.success(memberProfileService.getMyProfile(memberId));
    }

    @PutMapping("/me/profile")
    public ApiResponse<ProfileResponse> updateMyProfile(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.success(memberProfileService.updateMyProfile(memberId, request));
    }

    @PutMapping("/me/profile/image")
    public ApiResponse<ProfileImageResponse> updateProfileImage(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody UploadIdRequest request) {
        return ApiResponse.success(memberProfileService.updateProfileImage(memberId, request.uploadId()));
    }

    /**
     * 비밀번호 변경. 성공하면 다른 기기의 refresh 는 모두 끊기고,
     * 부른 본인만 새 토큰 쌍을 받는다. (DOMAIN-MEMBER-STATUTE §3.5)
     */
    @PutMapping("/me/password")
    public ApiResponse<TokenPairResponse> changePassword(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody ChangePasswordRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return ApiResponse.success(memberPasswordService.change(memberId, request, userAgent));
    }

    /**
     * 탈퇴 신청. 모든 기기에서 바로 로그아웃되고, 7일 안에 로그인하면 취소할 수 있다. (DOMAIN-MEMBER-STATUTE §3.6)
     */
    @PostMapping("/me/withdrawal")
    public ApiResponse<WithdrawalResponse> requestWithdrawal(@AuthenticationPrincipal Long memberId,
            @Valid @RequestBody WithdrawalRequest request) {
        return ApiResponse.success(withdrawalService.request(memberId, request));
    }

    /** 비밀번호가 없는 회원에게 탈퇴 확인 코드를 보낸다. */
    @PostMapping("/me/withdrawal/code")
    public ApiResponse<EmailCodeResponse> sendWithdrawalCode(@AuthenticationPrincipal Long memberId) {
        emailCodeService.sendForWithdrawal(memberId);
        return ApiResponse.success(EmailCodeResponse.sent());
    }
}
