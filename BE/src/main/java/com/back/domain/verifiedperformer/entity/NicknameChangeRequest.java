package com.back.domain.verifiedperformer.entity;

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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 인증 연주자의 닉네임 변경 신청. (DOMAIN-VERIFIED-PERFORMER-STATUTE §4.4)
 *
 * <p>끝난 신청은 지우지 않는다. 인증한 이름이 언제 누구의 승인으로 바뀌었는지 이력이 된다.
 */
@Entity
@Table(name = "nickname_change_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NicknameChangeRequest extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long memberId;

    /** 신청할 때 유효하던 인증. */
    @Column(nullable = false)
    private Long verificationId;

    /** 탈퇴가 확정되면 두 이름을 모두 지운다. */
    private String previousNickname;

    private String requestedNickname;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NicknameChangeStatus status;

    /** 거절한 이유. 신청한 회원에게 보인다. */
    @Column(length = 500)
    private String decisionReason;

    /** 처리한 관리자. 취소됐으면 null. */
    private Long decidedBy;

    /** 승인, 거절, 취소된 시각. */
    private LocalDateTime decidedAt;

    public static NicknameChangeRequest create(Long memberId, Long verificationId, String previousNickname,
            String requestedNickname) {
        NicknameChangeRequest request = new NicknameChangeRequest();
        request.memberId = memberId;
        request.verificationId = verificationId;
        request.previousNickname = previousNickname;
        request.requestedNickname = requestedNickname;
        request.status = NicknameChangeStatus.PENDING;
        return request;
    }

    public void approve(Long adminId) {
        finish(NicknameChangeStatus.APPROVED, adminId, null);
    }

    public void reject(Long adminId, String reason) {
        finish(NicknameChangeStatus.REJECTED, adminId, reason);
    }

    public void cancel() {
        finish(NicknameChangeStatus.CANCELED, null, null);
    }

    /** 탈퇴한 회원의 이름과 사유를 지운다. 언제 누가 처리했는지는 남긴다. */
    public void erase() {
        if (status == NicknameChangeStatus.PENDING) {
            cancel();
        }
        previousNickname = null;
        requestedNickname = null;
        decisionReason = null;
    }

    private void finish(NicknameChangeStatus next, Long adminId, String reason) {
        if (status != NicknameChangeStatus.PENDING) {
            throw new BusinessException(ErrorCode.INVALID_APPLICATION_STATE);
        }
        status = next;
        decidedBy = adminId;
        decisionReason = reason;
        decidedAt = LocalDateTime.now();
    }
}
