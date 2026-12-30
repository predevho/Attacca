package com.back.domain.member.service;

import com.back.domain.member.dto.response.MemberIdentityResponse;
import com.back.domain.member.dto.response.ProfileImageResponse;
import com.back.domain.member.dto.response.ProfileResponse;
import com.back.domain.member.dto.request.UpdateProfileRequest;
import com.back.domain.member.dto.request.UpdateNicknameRequest;
import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberProfile;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.FileService;
import com.back.global.security.token.TokenIssuer;
import com.back.domain.member.dto.response.TokenPairResponse;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 프로필 서비스. 프로필은 가입 시 만들지 않고 첫 수정/업로드 때 생성한다(lazy upsert).
 * 파일은 FileService만 경유한다(FileStorage 직접 호출 금지).
 */
@Service
@RequiredArgsConstructor
public class MemberProfileService {

    private final MemberRepository memberRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final FileService fileService;
    // 인증 뱃지는 이 도메인의 값이 아니라 VERIFIED-PERFORMER 도메인의 파생 정보다.
    // 서비스 계층으로만 협력하고 그 엔티티는 직접 참조하지 않는다(도메인 경계 유지).
    private final VerifiedPerformerService verifiedPerformerService;
    private final MemberConsentService consentService;
    private final TokenIssuer tokenIssuer;
    private final MemberNicknames nicknames;

    @Transactional(readOnly = true)
    public MemberIdentityResponse getMyIdentity(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        boolean verified = verifiedPerformerService.isVerified(memberId);
        return new MemberIdentityResponse(
                member.getId(), member.displayNickname(), member.getRole(), verified, member.getPassword() != null);
    }

    /** 내 닉네임을 바로 바꾼다. 인증 연주자는 관리자의 승인을 받아야 하므로 거절한다. */
    @Transactional
    public MemberIdentityResponse updateNickname(Long memberId, UpdateNicknameRequest request) {
        Member member = lockActive(memberId);
        if (verifiedPerformerService.isVerified(memberId)) {
            throw new BusinessException(ErrorCode.NICKNAME_NEEDS_APPROVAL);
        }
        changeNickname(member, request.nickname());
        return new MemberIdentityResponse(member.getId(), member.displayNickname(), member.getRole(), false,
                member.getPassword() != null);
    }

    /** 소셜 가입의 마지막 단계. 닉네임과 필수 동의를 저장하고 로그인시킨다. 한 번만 성공한다. */
    @Transactional
    public TokenPairResponse completeOnboarding(Long memberId, UpdateNicknameRequest request,
            String userAgent) {
        Member member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (!member.isActive() || member.isOnboardingComplete()) {
            throw new BusinessException(ErrorCode.REVOKED_TOKEN);
        }
        consentService.requireAgreed(request.agreedTerms(), request.agreedPrivacy());
        changeNickname(member, request.nickname());
        consentService.recordRequired(member.getId());
        member.completeOnboarding();
        // 닉네임이 겹쳐 저장에 실패할 것이면 로그인 세션을 만들기 전에 실패한다.
        memberRepository.flush();
        return TokenPairResponse.of(tokenIssuer.issue(member.getId(), userAgent));
    }

    private void changeNickname(Member member, String nickname) {
        nicknames.claim(nickname, member.getId());
        member.changeNickname(nickname);
    }

    @Transactional(readOnly = true)
    public ProfileResponse getMyProfile(Long memberId) {
        boolean verified = verifiedPerformerService.isVerified(memberId);
        return memberProfileRepository.findByMemberId(memberId)
                .map(profile -> toResponse(profile, verified))
                // 프로필이 없어도(악기/소개 미입력) 어드민 직접지정 등으로 인증될 수 있으므로 뱃지는 별도 파생.
                .orElseGet(() -> ProfileResponse.empty(verified));
    }

    @Transactional
    public ProfileResponse updateMyProfile(Long memberId, UpdateProfileRequest request) {
        MemberProfile profile = getOrCreate(lockActive(memberId));
        Set<Instrument> instruments = request.instruments() == null
                ? Set.of()
                : Set.copyOf(request.instruments());
        profile.updateInfo(instruments, request.bio());
        return toResponse(profile, verifiedPerformerService.isVerified(memberId));
    }

    @Transactional
    public ProfileImageResponse updateProfileImage(Long memberId, Long uploadId) {
        MemberProfile profile = getOrCreate(lockActive(memberId));
        profile.changeImage(fileService.replaceImage(uploadId, memberId, profile.getProfileImageKey()));
        return new ProfileImageResponse(fileService.getUrl(profile.getProfileImageKey()));
    }

    private Member lockActive(Long memberId) {
        return memberRepository.lockActive(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private MemberProfile getOrCreate(Member member) {
        return memberProfileRepository.findByMemberId(member.getId())
                .orElseGet(() -> memberProfileRepository.save(MemberProfile.create(member)));
    }

    private ProfileResponse toResponse(MemberProfile profile, boolean verified) {
        String url = profile.getProfileImageKey() == null
                ? null
                : fileService.getUrl(profile.getProfileImageKey());
        return ProfileResponse.from(profile, url, verified);
    }
}
