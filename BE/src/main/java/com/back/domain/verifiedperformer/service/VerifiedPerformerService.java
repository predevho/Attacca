package com.back.domain.verifiedperformer.service;

import com.back.domain.member.service.ConsentPolicy;
import com.back.domain.member.service.MemberLocks;
import com.back.domain.notification.dto.NewNotification;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.notification.service.NotificationRecorder;
import com.back.domain.verifiedperformer.dto.response.ApplicationResponse;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.dto.request.ApproveRequest;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.entity.VerificationApplication;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 인증 연주자 자격 상태의 소유·관리 서비스. 신청→심사→승인/거절→철회의 상태 워크플로를 담당한다.
 *
 * <p>인증 여부는 {@link #isVerified(Long)}로 다른 도메인(MEMBER 프로필 뱃지 등)에 파생 제공한다.
 * 상태를 바꿀 때는 회원 행부터 잠그고 신청을 읽는다. 닉네임 변경이나 탈퇴와 겹쳐도 차례로 처리된다.
 * 회원은 원시 {@code memberId}로만 다루며 MEMBER 엔티티를 직접 참조하지 않는다
 * (DOMAIN-VERIFIED-PERFORMER-CONSTITUTION §2, §3).
 */
@Service
@RequiredArgsConstructor
public class VerifiedPerformerService {

    private final VerificationApplicationRepository repository;
    private final MemberLocks memberLocks;
    private final NicknameReservations nicknameReservations;
    private final NotificationRecorder notifications;
    private final OwnershipCodes ownershipCodes;

    /** 회원의 인증 신청. 활성 신청(PENDING/APPROVED)이 있으면 거절한다. */
    @Transactional
    public ApplicationResponse apply(Long memberId, ApplyRequest request) {
        memberLocks.lockActive(memberId);
        rejectIfActiveApplicationExists(memberId);
        VerificationApplication saved = repository.save(
                VerificationApplication.apply(memberId, request.statement(),
                        request.evidenceUrlsOrEmpty(), ConsentPolicy.CURRENT_VERSION, ownershipCodes.issue()));
        return ApplicationResponse.from(saved);
    }

    /**
     * 신청자가 기한이 지난 계정 확인 코드를 새로 받는다. 화면에서 본 그 신청이 심사 중일 때만 된다. 아직 쓸 수
     * 있으면 그대로 둔다. 여러 번 눌러도 이미 올린 코드가 바뀌지 않는다.
     */
    @Transactional
    public ApplicationResponse renewOwnershipCode(Long memberId, Long applicationId) {
        memberLocks.lockActive(memberId);
        VerificationApplication application = findMine(memberId, applicationId);
        application.renewCode(ownershipCodes.issue(), ownershipCodes.now());
        return ApplicationResponse.from(application);
    }

    /** 어드민 직접지정. 활성 신청이 있으면 거절한다. */
    @Transactional
    public ApplicationResponse grant(GrantRequest request, Long adminId) {
        String nickname = memberLocks.lockActive(request.memberId());
        rejectIfActiveApplicationExists(request.memberId());
        VerificationApplication saved = repository.save(
                VerificationApplication.grantByAdmin(request.memberId(), nickname, adminId, request.reason(),
                        request.checkedEvidence().strip()));
        announce(NotificationType.VERIFICATION_APPROVED, saved);
        return ApplicationResponse.from(saved);
    }

    /** 관리자가 신청자의 계정에서 코드를 확인하고 승인한다. */
    @Transactional
    public ApplicationResponse approve(Long applicationId, Long adminId, ApproveRequest request) {
        String nickname = memberLocks.lockActive(findApplicant(applicationId));
        VerificationApplication application = findApplication(applicationId);
        application.approve(nickname, adminId, request.ownershipCode(), request.checkedEvidence().strip(),
                ownershipCodes.now());
        announce(NotificationType.VERIFICATION_APPROVED, application);
        return ApplicationResponse.from(application);
    }

    @Transactional
    public ApplicationResponse reject(Long applicationId, Long adminId, String reason) {
        memberLocks.lock(findApplicant(applicationId));
        VerificationApplication application = findApplication(applicationId);
        application.reject(adminId, reason);
        announce(NotificationType.VERIFICATION_REJECTED, application);
        return ApplicationResponse.from(application);
    }

    @Transactional
    public ApplicationResponse revoke(Long applicationId, Long adminId, String reason) {
        memberLocks.lock(findApplicant(applicationId));
        VerificationApplication application = findApplication(applicationId);
        application.revoke(adminId, reason);
        nicknameReservations.cancelFor(application.getMemberId());
        announce(NotificationType.VERIFICATION_REVOKED, application);
        return ApplicationResponse.from(application);
    }

    /**
     * 신청서 없이 지정된 회원이 프로필 공개에 동의한다. 동의하기 전에는 로그인한 회원에게만 보인다.
     *
     * <p>화면에서 본 그 인증에만 동의한 것이다. 그 사이 회수되고 다시 지정됐으면 새로 물어봐야 한다.
     */
    @Transactional
    public ApplicationResponse agreeToPublicProfile(Long memberId, Long applicationId) {
        memberLocks.lockActive(memberId);
        VerificationApplication application = findMine(memberId, applicationId);
        application.agreeToPublicProfile(ConsentPolicy.CURRENT_VERSION);
        return ApplicationResponse.from(application);
    }

    /** 탈퇴가 확정된 회원의 신청 내용을 지우고 인증을 끝낸다. 회원 행을 잠근 트랜잭션에서 부른다. */
    @Transactional
    public void eraseFor(Long memberId) {
        repository.findByMemberId(memberId).forEach(VerificationApplication::erase);
        nicknameReservations.eraseFor(memberId);
    }

    /** 내 최신 신청 상태. 이력이 없으면 null(호출부에서 200 + data:null 로 응답). */
    @Transactional(readOnly = true)
    public ApplicationResponse getMyLatestApplication(Long memberId) {
        return repository.findTopByMemberIdOrderByCreatedAtDescIdDesc(memberId)
                .map(ApplicationResponse::from)
                .orElse(null);
    }

    /** 어드민 상태별 신청 목록. 최근 것부터 커서 다음을 읽는다. */
    @Transactional(readOnly = true)
    public CursorPage<ApplicationResponse, Long> getApplications(VerificationStatus status, Long cursor, int size) {
        return CursorPage.of(repository.findByStatusAndIdLessThanOrderByIdDesc(status,
                        cursor == null ? Long.MAX_VALUE : cursor, Limit.of(size + 1)),
                size, VerificationApplication::getId,
                rows -> rows.stream().map(ApplicationResponse::forReview).toList());
    }

    /** 뱃지 판정 근거. 회원에게 APPROVED 레코드가 있으면 인증된 것으로 본다. */
    @Transactional(readOnly = true)
    public boolean isVerified(Long memberId) {
        return repository.existsByMemberIdAndStatus(memberId, VerificationStatus.APPROVED);
    }

    /** 주어진 회원들 중 인증(APPROVED) 상태인 회원 id 집합. 피드 등 목록 뱃지 파생의 N+1 방지용. */
    @Transactional(readOnly = true)
    public Set<Long> findVerifiedMemberIds(Set<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(repository.findMemberIdsByStatus(memberIds, VerificationStatus.APPROVED));
    }

    /** 비회원에게도 프로필을 보여 줄 회원. 인증됐고 공개에 동의했어야 한다. */
    @Transactional(readOnly = true)
    public Set<Long> findPublicProfileMemberIds(Set<Long> memberIds) {
        return memberIds.isEmpty() ? Set.of() : Set.copyOf(repository.findPublicMemberIds(memberIds));
    }

    private void announce(NotificationType type, VerificationApplication application) {
        notifications.record(new NewNotification(type, application.getMemberId(), application.getId(), null, null,
                application.getDecisionReason()));
    }

    private void rejectIfActiveApplicationExists(Long memberId) {
        if (repository.existsByMemberIdAndStatus(memberId, VerificationStatus.PENDING)) {
            throw new BusinessException(ErrorCode.VERIFICATION_ALREADY_PENDING);
        }
        if (repository.existsByMemberIdAndStatus(memberId, VerificationStatus.APPROVED)) {
            throw new BusinessException(ErrorCode.VERIFICATION_ALREADY_APPROVED);
        }
    }

    private VerificationApplication findMine(Long memberId, Long applicationId) {
        return repository.findById(applicationId)
                .filter(found -> found.getMemberId().equals(memberId))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_APPLICATION_STATE));
    }

    private Long findApplicant(Long applicationId) {
        return repository.findMemberId(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
    }

    private VerificationApplication findApplication(Long applicationId) {
        return repository.findById(applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
    }
}
