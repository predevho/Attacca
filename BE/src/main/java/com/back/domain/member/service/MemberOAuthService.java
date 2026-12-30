package com.back.domain.member.service;

import com.back.domain.member.dto.request.SocialLinkRequest;
import com.back.domain.member.dto.response.TokenPairResponse;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberIdentity;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.member.entity.SocialAccount;
import com.back.domain.member.oauth.OAuthClient;
import com.back.domain.member.oauth.OAuthUserInfo;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.repository.SocialAccountRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.security.jwt.JwtProvider;
import com.back.global.security.jwt.SocialLinkClaims;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 소셜(OAuth2) 로그인. provider 인가코드를 검증(OAuthClient)해 얻은 유저정보로
 * 기존 로그인 / 신규 소셜 가입 준비를 수행하고 우리 JWT 를 발급한다.
 */
@Service
@RequiredArgsConstructor
public class MemberOAuthService {

    private final MemberRepository memberRepository;
    private final SocialAccountRepository socialAccountRepository;
    private final MemberLogin memberLogin;
    private final List<OAuthClient> oauthClients;
    private final JwtProvider jwtProvider;
    private final LoginPasswordVerifier passwordVerifier;

    @Transactional
    public TokenPairResponse oauthLogin(OAuthProvider provider, String code, String redirectUri,
            String userAgent) {
        OAuthUserInfo info = resolveClient(provider).fetch(code, redirectUri);

        Optional<Long> linked = socialAccountRepository.findMemberId(provider, info.providerUserId());
        if (linked.isPresent()) {
            return memberLogin.finish(lockMember(linked.get()), userAgent);
        }

        String email = verifiedEmail(info);
        if (memberRepository.existsByEmail(email)) {
            // 자체 가입은 이메일을 확인하지 않는다. 이메일이 같다고 이어 주면 남의 이메일로 먼저 가입한 사람과
            // 실제 주인이 한 계정을 쓰게 된다(DOMAIN-MEMBER-STATUTE §3.1). 비밀번호를 확인한 뒤에만 연결한다.
            return memberRepository.findIdWithPasswordByEmail(email)
                    .map(memberId -> TokenPairResponse.linkRequired(jwtProvider.createLinkTicket(
                            new SocialLinkClaims(memberId, provider.name(), info.providerUserId()))))
                    .orElseThrow(() -> new BusinessException(ErrorCode.OAUTH_LINK_REQUIRED));
        }
        return memberLogin.finish(createSocialMember(provider, info, email), userAgent);
    }

    /** 기존 회원의 비밀번호를 확인해 소셜 계정을 연결하고 로그인시킨다. 같은 티켓으로 다시 불러도 결과가 같다. */
    @Transactional
    public TokenPairResponse link(SocialLinkRequest request, String userAgent) {
        SocialLinkClaims link = jwtProvider.parseLinkTicket(request.linkTicket());
        OAuthProvider provider = OAuthProvider.valueOf(link.provider());

        String loginId = memberRepository.findLoginId(link.memberId())
                .orElseThrow(() -> new BusinessException(ErrorCode.OAUTH_LINK_EXPIRED));
        // 그 사이 탈퇴하고 다른 사람이 같은 아이디로 가입했으면 티켓의 회원이 아니다.
        Member member = passwordVerifier.verify(loginId, request.password())
                .filter(found -> found.getId().equals(link.memberId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_FAILED, "비밀번호가 올바르지 않습니다."));

        if (member.isWithdrawalRequested()) {
            // 탈퇴를 취소하기 전에는 새 로그인 방법을 붙이지 않는다.
            return memberLogin.finish(member, userAgent);
        }
        Optional<Long> owner = socialAccountRepository.findMemberId(provider, link.providerUserId());
        if (owner.isEmpty()) {
            // 겹쳐서 저장에 실패할 것이면 로그인 세션을 만들기 전에 실패한다.
            socialAccountRepository.saveAndFlush(SocialAccount.create(member, provider, link.providerUserId()));
        } else if (!owner.get().equals(member.getId())) {
            throw new BusinessException(ErrorCode.OAUTH_LOGIN_CONFLICT);
        }
        return memberLogin.finish(member, userAgent);
    }

    /** 연결을 찾은 직후에 탈퇴했으면 받지 않는다. 다시 로그인하면 새 회원으로 가입한다. */
    private Member lockMember(Long memberId) {
        return memberRepository.findByIdForUpdate(memberId)
                .filter(member -> !member.isWithdrawn())
                .orElseThrow(() -> new BusinessException(ErrorCode.OAUTH_LOGIN_CONFLICT));
    }

    private OAuthClient resolveClient(OAuthProvider provider) {
        return oauthClients.stream()
                .filter(c -> c.provider() == provider)
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.OAUTH_PROVIDER_ERROR));
    }

    private String verifiedEmail(OAuthUserInfo info) {
        if (!info.emailVerified() || info.email() == null || info.email().isBlank()) {
            throw new BusinessException(ErrorCode.OAUTH_EMAIL_UNVERIFIED);
        }
        return MemberIdentity.email(info.email());
    }

    private Member createSocialMember(OAuthProvider provider, OAuthUserInfo info, String email) {
        // 신규 소셜 회원은 닉네임 설정 화면에서 필수 동의를 남기고 가입을 완료한다.
        Member member = memberRepository.save(Member.createSocial(email, temporaryNickname()));
        socialAccountRepository.save(SocialAccount.create(member, provider, info.providerUserId()));
        return member;
    }

    /** 닉네임을 정하기 전까지 쓰는 이름. 회원이 정할 수 있는 20자보다 길어 누구의 이름과도 겹치지 않는다. */
    private String temporaryNickname() {
        return "가입중_" + UUID.randomUUID();
    }
}
