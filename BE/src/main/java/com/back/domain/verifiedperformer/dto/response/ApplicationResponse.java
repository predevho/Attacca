package com.back.domain.verifiedperformer.dto.response;

import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.verifiedperformer.entity.OwnershipCode;
import com.back.domain.verifiedperformer.entity.VerificationApplication;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 인증 신청 응답. 내 신청 상태 조회와 어드민 목록에 공통으로 쓴다.
 * 어드민 처리 정보(decisionReason/decidedBy/decidedAt)는 PENDING 이면 null.
 *
 * <p>{@code ownershipCode}는 심사 중일 때만 있고, {@code checkedEvidence}는 관리자 목록에서만 채운다.
 *
 * <p>{@code applicant}는 어드민 심사 목록에서만 채운다. 내 상태 조회는 보는 사람이 곧
 * 신청자라 필요가 없고, 이 도메인은 MEMBER를 직접 참조하지 않으므로 조합은
 * {@code VerificationReviewService}가 한다.
 */
public record ApplicationResponse(
        Long id,
        Long memberId,
        MemberDisplay applicant,
        String statement,
        List<String> evidenceUrls,
        VerificationStatus status,
        String decisionReason,
        Long decidedBy,
        LocalDateTime decidedAt,
        LocalDateTime createdAt,
        boolean agreedPublicProfile,
        OwnershipCode ownershipCode,
        String checkedEvidence) {

    public static ApplicationResponse from(VerificationApplication application) {
        return new ApplicationResponse(
                application.getId(),
                application.getMemberId(),
                null,
                application.getStatement(),
                List.copyOf(application.getEvidenceUrls()),
                application.getStatus(),
                application.getDecisionReason(),
                application.getDecidedBy(),
                application.getDecidedAt(),
                application.getCreatedAt(),
                application.getPublicConsentedAt() != null,
                application.getCode().orElse(null),
                null);
    }

    /** 관리자에게만 주는 응답. 무엇을 확인했는지까지 담는다. */
    public static ApplicationResponse forReview(VerificationApplication application) {
        ApplicationResponse mine = from(application);
        return new ApplicationResponse(mine.id, mine.memberId, null, mine.statement, mine.evidenceUrls, mine.status,
                mine.decisionReason, mine.decidedBy, mine.decidedAt, mine.createdAt, mine.agreedPublicProfile,
                mine.ownershipCode, application.getCheckedEvidence());
    }

    /** 신청자 표시정보를 채운 사본. 조회한 쪽(리뷰 서비스)이 붙인다. */
    public ApplicationResponse withApplicant(MemberDisplay display) {
        return new ApplicationResponse(id, memberId, display, statement, evidenceUrls,
                status, decisionReason, decidedBy, decidedAt, createdAt, agreedPublicProfile, ownershipCode,
                checkedEvidence);
    }
}
