package com.back.domain.member.service;

import com.back.domain.member.dto.request.LoginRequest;
import com.back.domain.member.dto.request.SignupRequest;
import com.back.domain.member.dto.response.SignupResponse;
import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.email.EmailCodeStore;
import com.back.domain.member.email.EmailPurpose;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.common.AfterCommit;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 자체(loginId+password) 회원가입·로그인 서비스. 로그인 성공 시 JWT(access+refresh)를 발급한다.
 */
@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final EmailCodeStore emailCodes;
    private final PasswordEncoder passwordEncoder;
    private final LoginPasswordVerifier passwordVerifier;
    private final MemberLogin memberLogin;
    private final MemberConsentService consentService;
    private final MemberNicknames nicknames;

    @Transactional
    public SignupResponse signup(SignupRequest request) {
        // 중복 검사보다 먼저 본다. 동의하지 않았다면 아이디가 비었는지 따질 이유가 없다.
        consentService.requireAgreed(request.agreedTerms(), request.agreedPrivacy());

        String email = emailCodes.readTicket(EmailPurpose.SIGNUP, request.emailTicket()).email();
        if (memberRepository.existsByLoginId(request.loginId())) {
            throw new BusinessException(ErrorCode.LOGIN_ID_ALREADY_EXISTS);
        }
        if (memberRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_EXISTS);
        }
        String nickname = request.nickname();
        // 비밀번호 해시는 오래 걸린다. 이름을 잠근 채로 계산하지 않는다.
        String encodedPassword = passwordEncoder.encode(request.password());
        nicknames.claim(nickname);
        Member member = memberRepository.save(
                Member.createLocal(request.loginId(), encodedPassword, email, nickname));
        consentService.recordRequired(member.getId());
        AfterCommit.run(() -> emailCodes.deleteTicket(request.emailTicket()));
        return SignupResponse.from(member);
    }

    /**
     * loginId+password 로그인. 아이디 부재·비밀번호 없음(소셜 전용)·불일치는 모두 LOGIN_FAILED 로 통일.
     */
    @Transactional
    public TokenPairResponse login(LoginRequest request, String userAgent) {
        Member member = passwordVerifier.verify(request.loginId(), request.password())
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED));

        return memberLogin.finish(member, userAgent);
    }
}
