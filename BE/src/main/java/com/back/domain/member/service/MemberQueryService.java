package com.back.domain.member.service;

import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.dto.MemberStanding;
import com.back.domain.member.dto.PublicMemberDisplay;
import com.back.domain.member.dto.response.MemberProfileResponse;
import com.back.domain.member.dto.response.ProfileOptionsResponse.OptionItem;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.MemberIdentity;
import com.back.domain.member.entity.MemberProfile;
import com.back.domain.member.repository.MemberImageKey;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.FileService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 다른 도메인이 작성자/회원 표시정보를 조회할 때 쓰는 협력 서비스.
 * id 묶음을 한 번에 조회(N+1 방지)하고 인증 뱃지와 프로필 이미지 주소를 함께 파생한다.
 */
@Service
@RequiredArgsConstructor
public class MemberQueryService {

    private final MemberRepository memberRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final VerifiedPerformerService verifiedPerformerService;
    private final FileService fileService;

    /** 검색어 최소 길이. 한 글자로 회원 목록 전체를 훑는 것을 막는다. (STATUTE §3.2.1) */
    private static final int MIN_QUERY_LENGTH = 2;

    /**
     * 닉네임으로 회원을 찾는다. CHAT이 1:1 대화 상대를 고를 때 쓴다.
     *
     * <p>짧거나 빈 검색어는 예외가 아니라 **빈 목록**이다 — 타이핑 중인 것이 정상 상태라
     * 400을 던지면 화면이 매 글자마다 에러를 띄우게 된다.
     */
    @Transactional(readOnly = true)
    public List<MemberDisplay> searchDisplaysByNickname(String query, Long excludeMemberId, int size) {
        String q = query == null ? "" : MemberIdentity.nickname(query);
        if (q.length() < MIN_QUERY_LENGTH) {
            return List.of();
        }
        List<Member> found = memberRepository.searchByNickname(escapeLike(q), excludeMemberId,
                PageRequest.of(0, size));
        return toDisplays(found);
    }

    /** LIKE에서 특별한 뜻을 갖는 글자를 그 글자 자체로 찾게 한다. */
    private static String escapeLike(String value) {
        return value.replaceAll("[!%_]", "!$0");
    }

    @Transactional(readOnly = true)
    public Map<Long, MemberDisplay> findDisplaysByIds(Set<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return Map.of();
        }
        return toDisplays(memberRepository.findAllById(memberIds)).stream()
                .collect(Collectors.toMap(MemberDisplay::memberId, Function.identity()));
    }

    /** 비회원 응답용. 프로필 이미지는 공개하지 않으므로 이미지 키도 읽지 않는다. */
    @Transactional(readOnly = true)
    public Map<Long, PublicMemberDisplay> findPublicDisplaysByIds(Set<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> verifiedIds = verifiedPerformerService.findVerifiedMemberIds(memberIds);
        Set<Long> publicIds = verifiedPerformerService.findPublicProfileMemberIds(memberIds);
        return memberRepository.findAllById(memberIds).stream()
                .collect(Collectors.toMap(Member::getId, member -> new PublicMemberDisplay(
                        hasProfile(member) && publicIds.contains(member.getId()) ? member.getId() : null,
                        member.displayNickname(), verifiedIds.contains(member.getId()))));
    }

    /** 로그인한 회원이 보는 다른 회원의 프로필. */
    @Transactional(readOnly = true)
    public MemberProfileResponse getProfile(Long memberId) {
        Member member = memberRepository.findById(memberId).filter(MemberQueryService::hasProfile)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        Optional<MemberProfile> profile = memberProfileRepository.findByMemberId(memberId);
        return new MemberProfileResponse(memberId, member.getNickname(), verifiedPerformerService.isVerified(memberId),
                profile.map(MemberProfile::sortedInstruments).orElse(List.of()).stream().map(OptionItem::of).toList(),
                profile.map(MemberProfile::getBio).orElse(null),
                imageUrl(member, profile.map(MemberProfile::getProfileImageKey).orElse(null)));
    }

    /**
     * 비회원이 보는 프로필. 공개하지 않은 회원과 없는 회원을 구분하지 않는다.
     *
     * <p>공개 여부와 내용을 같은 시점으로 읽는다. 따로 읽으면 그 사이 인증이 회수되고 바뀐 소개가 새어 나간다.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MemberProfileResponse getPublicProfile(Long memberId) {
        if (verifiedPerformerService.findPublicProfileMemberIds(Set.of(memberId)).isEmpty()) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }
        return getProfile(memberId);
    }

    /** 없는 회원은 결과에 없다. */
    @Transactional(readOnly = true)
    public Map<Long, MemberStanding> findStandings(Set<Long> memberIds) {
        return memberRepository.findAllById(memberIds).stream()
                .collect(Collectors.toMap(Member::getId, MemberQueryService::standingOf));
    }

    /** 탈퇴를 신청하고 아직 취소할 수 있는 회원들. 이들의 글을 목록에서 빼는 데 쓴다. */
    @Transactional(readOnly = true)
    public Set<Long> findLeavingIds() {
        return memberRepository.findLeavingIds();
    }

    static MemberStanding standingOf(Member member) {
        if (member.isWithdrawn()) {
            return MemberStanding.LEFT;
        }
        return member.isWithdrawalRequested() ? MemberStanding.LEAVING : MemberStanding.ACTIVE;
    }

    /** 가입을 마치고 활동 중인 회원만 프로필을 보여 준다. */
    private static boolean hasProfile(Member member) {
        return member.isActive() && member.isOnboardingComplete();
    }

    /** 회원 수와 관계없이 배지 조회 1번, 이미지 키 조회 1번으로 표시정보를 만든다. */
    private List<MemberDisplay> toDisplays(List<Member> members) {
        if (members.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = members.stream().map(Member::getId).collect(Collectors.toSet());
        Set<Long> verifiedIds = verifiedPerformerService.findVerifiedMemberIds(ids);
        Map<Long, String> imageKeys = memberProfileRepository.findImageKeysByMemberIds(ids).stream()
                .collect(Collectors.toMap(MemberImageKey::getMemberId, MemberImageKey::getImageKey));
        return members.stream()
                .map(member -> new MemberDisplay(member.getId(), member.displayNickname(),
                        verifiedIds.contains(member.getId()),
                        imageUrl(member, imageKeys.get(member.getId())), hasProfile(member)))
                .toList();
    }

    private String imageUrl(Member member, String imageKey) {
        return imageKey == null || member.isWithdrawn() ? null : fileService.getUrl(imageKey);
    }
}
