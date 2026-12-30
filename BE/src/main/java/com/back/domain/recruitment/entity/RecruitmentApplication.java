package com.back.domain.recruitment.entity;

import java.time.LocalDateTime;
import com.back.domain.member.entity.Instrument;
import com.back.global.common.BaseEntity;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 구인 공고 지원. 공고·지원자는 원시 Long 으로 참조한다.
 * 상태 전이: PENDING → ACCEPTED/REJECTED(작성자) 또는 WITHDRAWN(지원자). PENDING 에서만 전이한다.
 * 수락된 뒤에는 어느 쪽이든 취소할 수 있다: ACCEPTED → CANCELED.
 */
@Entity
@Table(name = "recruitment_application")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecruitmentApplication extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long postingId;

    @Column(nullable = false)
    private Long applicantId;

    /** 지원한 악기. 공고에서 그 악기가 빠져도 이력에는 남는다. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Instrument instrument;

    @Column(nullable = false, length = 1000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RecruitmentApplicationStatus status;

    /** 아래 셋은 수락된 뒤 취소됐을 때만 값이 있다. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CancelParty canceledBy;

    @Column(length = 500)
    private String cancelReason;

    private LocalDateTime canceledAt;

    private RecruitmentApplication(Long postingId, Long applicantId, Instrument instrument, String message) {
        this.postingId = postingId;
        this.applicantId = applicantId;
        this.instrument = instrument;
        this.message = message;
        this.status = RecruitmentApplicationStatus.PENDING;
    }

    public static RecruitmentApplication apply(Long postingId, Long applicantId, Instrument instrument,
            String message) {
        return new RecruitmentApplication(postingId, applicantId, instrument, message);
    }

    public void accept() {
        transition(RecruitmentApplicationStatus.ACCEPTED);
    }

    public void reject() {
        transition(RecruitmentApplicationStatus.REJECTED);
    }

    public void withdraw() {
        transition(RecruitmentApplicationStatus.WITHDRAWN);
    }

    /** 수락된 지원의 취소. 수락 전의 철회·거절과 구분해 누가 왜 했는지 남긴다. */
    public void cancel(CancelParty by, String reason, LocalDateTime now) {
        if (this.status != RecruitmentApplicationStatus.ACCEPTED) {
            throw new BusinessException(ErrorCode.RECRUITMENT_INVALID_APPLICATION_STATE);
        }
        this.status = RecruitmentApplicationStatus.CANCELED;
        this.canceledBy = by;
        this.cancelReason = reason;
        this.canceledAt = now;
    }

    /** 이미 처리된 지원이면 거절한다. */
    public void requirePending() {
        if (this.status != RecruitmentApplicationStatus.PENDING) {
            throw new BusinessException(ErrorCode.RECRUITMENT_INVALID_APPLICATION_STATE);
        }
    }

    private void transition(RecruitmentApplicationStatus next) {
        requirePending();
        this.status = next;
    }
}
