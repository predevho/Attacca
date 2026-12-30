package com.back.domain.verifiedperformer.entity;

import com.back.global.common.BaseEntity;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 인증 연주자 신청. 인증 자격 상태의 소유·관리 책임은 이 도메인에 있으며,
 * Member 엔티티에는 인증 여부를 두지 않는다(DOMAIN-VERIFIED-PERFORMER-CONSTITUTION §2).
 *
 * <p>회원은 원시 {@code memberId}(Long)로 참조한다 — 도메인 간 느슨한 결합을 위해 연관을 두지 않는다.
 * 재신청은 기존 레코드를 덮어쓰지 않고 새 레코드로 남겨 이력을 보존한다.
 */
@Entity
@Table(name = "verification_application")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VerificationApplication extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    /** 자기서술(지원 사유). 어드민 직접지정 시 null. */
    @Column(length = 1000)
    private String statement;

    /** 증빙 링크. 어드민 직접지정 시 빈 목록. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "verification_application_evidence",
            joinColumns = @JoinColumn(name = "application_id"))
    @Column(name = "evidence_url", length = 500)
    private List<String> evidenceUrls = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationStatus status;

    /** 승인/거절/철회 사유(어드민 기록). PENDING 이면 null. */
    @Column(length = 500)
    private String decisionReason;

    /** 처리한 어드민 memberId. PENDING 이면 null. */
    private Long decidedBy;

    /** 처리 시각. PENDING 이면 null. */
    private LocalDateTime decidedAt;

    /** 계정이 신청자의 것인지 확인하는 코드. 심사 중에만 있다. */
    @Column(length = 19)
    private String ownershipCode;

    private LocalDateTime ownershipCodeExpiresAt;

    /** 승인하거나 지정할 때 관리자가 무엇을 확인했는지. 신청자에게는 보여 주지 않는다. */
    @Column(length = 500)
    private String checkedEvidence;

    /** 승인할 때의 닉네임. 나중에 이름을 바꿔도 누구를 인증했는지 알 수 있다. */
    private String approvedNickname;

    /** 프로필 공개에 동의한 시각과 그때의 문서 버전. 동의하지 않았으면 둘 다 null. */
    private LocalDateTime publicConsentedAt;

    @Column(length = 20)
    private String publicConsentVersion;

    private VerificationApplication(Long memberId, String statement, List<String> evidenceUrls,
            VerificationStatus status) {
        this.memberId = memberId;
        this.statement = statement;
        if (evidenceUrls != null) {
            this.evidenceUrls.addAll(evidenceUrls);
        }
        this.status = status;
    }

    /** 회원의 인증 신청. PENDING 으로 시작한다. 승인되면 프로필이 공개된다는 데 동의해야 신청할 수 있다. */
    public static VerificationApplication apply(Long memberId, String statement,
            List<String> evidenceUrls, String consentVersion, OwnershipCode code) {
        VerificationApplication application = new VerificationApplication(memberId, statement, evidenceUrls,
                VerificationStatus.PENDING);
        application.consentToPublicProfile(consentVersion);
        application.useCode(code);
        return application;
    }

    /** 어드민 직접지정. 신청서(statement/evidence) 없이 곧바로 APPROVED 레코드를 만든다. */
    public static VerificationApplication grantByAdmin(Long memberId, String nickname, Long adminId,
            String reason, String checkedEvidence) {
        VerificationApplication application =
                new VerificationApplication(memberId, null, null, VerificationStatus.APPROVED);
        application.approvedNickname = nickname;
        application.checkedEvidence = checkedEvidence;
        application.decide(adminId, reason);
        return application;
    }

    /** 기한이 지난 코드를 바꾼다. 아직 쓸 수 있으면 그대로 둔다. 옛 코드는 바로 쓸 수 없게 된다. */
    public void renewCode(OwnershipCode next, LocalDateTime now) {
        requireStatus(VerificationStatus.PENDING);
        if (getCode().filter(current -> !current.isExpiredAt(now)).isEmpty()) {
            useCode(next);
        }
    }

    /**
     * 어드민 승인. PENDING 에서만 가능. 관리자가 확인한 코드가 지금 코드이고 기한 안이어야 한다.
     *
     * @param seenCode 관리자가 신청자의 계정에서 본 코드
     */
    public void approve(String nickname, Long adminId, String seenCode, String checkedEvidence, LocalDateTime now) {
        requireStatus(VerificationStatus.PENDING);
        OwnershipCode current = getCode()
                .orElseThrow(() -> new BusinessException(ErrorCode.OWNERSHIP_CODE_EXPIRED));
        if (!current.code().equals(seenCode)) {
            throw new BusinessException(ErrorCode.OWNERSHIP_CODE_CHANGED);
        }
        if (current.isExpiredAt(now)) {
            throw new BusinessException(ErrorCode.OWNERSHIP_CODE_EXPIRED);
        }
        transitionFrom(VerificationStatus.PENDING, VerificationStatus.APPROVED, adminId, null);
        this.approvedNickname = nickname;
        this.checkedEvidence = checkedEvidence;
    }

    /** 심사 중일 때만 있다. */
    public Optional<OwnershipCode> getCode() {
        return Optional.ofNullable(ownershipCode).map(code -> new OwnershipCode(code, ownershipCodeExpiresAt));
    }

    /** 어드민 거절. PENDING 에서만 가능. */
    public void reject(Long adminId, String reason) {
        transitionFrom(VerificationStatus.PENDING, VerificationStatus.REJECTED, adminId, reason);
    }

    /** 어드민 철회. APPROVED 에서만 가능. */
    public void revoke(Long adminId, String reason) {
        transitionFrom(VerificationStatus.APPROVED, VerificationStatus.REVOKED, adminId, reason);
    }

    /** 직접 지정된 회원이 프로필 공개에 동의한다. 이미 동의했으면 처음 기록을 남긴다. */
    public void agreeToPublicProfile(String consentVersion) {
        requireStatus(VerificationStatus.APPROVED);
        if (publicConsentedAt == null) {
            consentToPublicProfile(consentVersion);
        }
    }

    /**
     * 탈퇴한 회원의 신청에서 본인을 알아볼 수 있는 내용을 지운다. 심사 중이거나 인증된 상태였으면 끝낸다.
     * 언제 누가 처리했는지는 남긴다.
     */
    public void erase() {
        statement = null;
        evidenceUrls.clear();
        decisionReason = null;
        approvedNickname = null;
        checkedEvidence = null;
        clearCode();
        if (status == VerificationStatus.PENDING) {
            status = VerificationStatus.REJECTED;
        } else if (status == VerificationStatus.APPROVED) {
            status = VerificationStatus.REVOKED;
        }
    }

    private void consentToPublicProfile(String version) {
        this.publicConsentedAt = LocalDateTime.now();
        this.publicConsentVersion = version;
    }

    private void transitionFrom(VerificationStatus required, VerificationStatus next,
            Long adminId, String reason) {
        requireStatus(required);
        this.status = next;
        clearCode();
        decide(adminId, reason);
    }

    private void requireStatus(VerificationStatus required) {
        if (status != required) {
            throw new BusinessException(ErrorCode.INVALID_APPLICATION_STATE);
        }
    }

    private void useCode(OwnershipCode code) {
        this.ownershipCode = code.code();
        this.ownershipCodeExpiresAt = code.expiresAt();
    }

    private void clearCode() {
        this.ownershipCode = null;
        this.ownershipCodeExpiresAt = null;
    }

    private void decide(Long adminId, String reason) {
        this.decidedBy = adminId;
        this.decisionReason = reason;
        this.decidedAt = LocalDateTime.now();
    }
}
