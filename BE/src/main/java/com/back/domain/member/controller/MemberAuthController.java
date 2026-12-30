package com.back.domain.member.controller;

import com.back.domain.member.dto.request.EmailCodeRequest;
import com.back.domain.member.dto.request.EmailCodeVerifyRequest;
import com.back.domain.member.dto.request.LoginRequest;
import com.back.domain.member.dto.request.PasswordResetRequest;
import jakarta.validation.Valid;
import com.back.domain.member.dto.request.OAuthLoginRequest;
import com.back.domain.member.dto.request.SignupRequest;
import com.back.domain.member.dto.request.SocialLinkRequest;
import com.back.domain.member.dto.request.WithdrawalCancelRequest;
import com.back.domain.member.dto.response.EmailCodeResponse;
import com.back.domain.member.dto.response.EmailTicketResponse;
import com.back.domain.member.dto.response.SignupResponse;
import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.email.EmailCodeService;
import com.back.domain.member.email.EmailCodeStore;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.member.service.MemberOAuthService;
import com.back.domain.member.service.MemberService;
import com.back.domain.member.service.MemberWithdrawalService;
import com.back.domain.member.service.PasswordResetService;
import com.back.global.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 인증 엔드포인트(자체 가입/로그인).
 * 인증 없이 접근 가능해야 하므로 {@code /api/auth/**} 경로(SecurityConfig permitAll) 아래 둔다.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class MemberAuthController {

    private final MemberService memberService;
    private final MemberOAuthService memberOAuthService;
    private final EmailCodeService emailCodeService;
    private final PasswordResetService passwordResetService;
    private final MemberWithdrawalService withdrawalService;

    @PostMapping("/signup")
    public ApiResponse<SignupResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ApiResponse.success(memberService.signup(request));
    }

    /** 이메일로 확인 코드를 보낸다. 가입한 이메일인지와 상관없이 똑같이 답한다. */
    @PostMapping("/email-codes")
    public ApiResponse<EmailCodeResponse> sendEmailCode(@Valid @RequestBody EmailCodeRequest request) {
        emailCodeService.send(request.purpose(), request.email());
        return ApiResponse.success(EmailCodeResponse.sent());
    }

    @PostMapping("/email-codes/verify")
    public ApiResponse<EmailTicketResponse> verifyEmailCode(@Valid @RequestBody EmailCodeVerifyRequest request) {
        String ticket = emailCodeService.verify(request.purpose(), request.email(), request.code());
        return ApiResponse.success(new EmailTicketResponse(ticket, EmailCodeStore.TICKET_TTL.toSeconds()));
    }

    @PostMapping("/password-reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.reset(request);
        return ApiResponse.success();
    }

    @PostMapping("/login")
    public ApiResponse<TokenPairResponse> login(@Valid @RequestBody LoginRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return ApiResponse.success(memberService.login(request, userAgent));
    }

    @PostMapping("/oauth/kakao")
    public ApiResponse<TokenPairResponse> kakaoLogin(@Valid @RequestBody OAuthLoginRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return ApiResponse.success(
                memberOAuthService.oauthLogin(
                OAuthProvider.KAKAO, request.code(), request.redirectUri(), userAgent));
    }

    /** 같은 이메일의 회원이 있을 때, 그 회원의 비밀번호를 확인하고 소셜 계정을 연결한다. */
    @PostMapping("/oauth/link")
    public ApiResponse<TokenPairResponse> linkSocial(@Valid @RequestBody SocialLinkRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return ApiResponse.success(memberOAuthService.link(request, userAgent));
    }

    /** 탈퇴를 취소하고 로그인시킨다. 티켓은 탈퇴를 신청한 회원이 로그인하면 받는다. */
    @PostMapping("/withdrawal/cancel")
    public ApiResponse<TokenPairResponse> cancelWithdrawal(@Valid @RequestBody WithdrawalCancelRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent) {
        return ApiResponse.success(withdrawalService.cancel(request.withdrawalTicket(), userAgent));
    }
}
