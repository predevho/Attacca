package com.back.domain.verifiedperformer.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class VerificationApplicationTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long ADMIN_ID = 99L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 30, 12, 0);
    private static final OwnershipCode CODE = new OwnershipCode("ATTA-2222-3333-4444", NOW.plusDays(7));
    private static final OwnershipCode NEXT = new OwnershipCode("ATTA-5555-6666-7777", NOW.plusDays(14));

    @Test
    void apply는_PENDING_신청을_만든다() {
        VerificationApplication application =
                VerificationApplication.apply(MEMBER_ID, "10년 경력입니다", List.of("https://a.com/1"), "v1", CODE);

        assertThat(application.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(application.getStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(application.getStatement()).isEqualTo("10년 경력입니다");
        assertThat(application.getEvidenceUrls()).containsExactly("https://a.com/1");
        assertThat(application.getDecidedBy()).isNull();
        assertThat(application.getDecidedAt()).isNull();
        assertThat(application.getDecisionReason()).isNull();
    }

    @Test
    void grantByAdmin은_신청서_없이_APPROVED를_만든다() {
        VerificationApplication application =
                VerificationApplication.grantByAdmin(MEMBER_ID, "연주자", ADMIN_ID, "직접 지정", "공식 이메일");

        assertThat(application.getStatus()).isEqualTo(VerificationStatus.APPROVED);
        assertThat(application.getStatement()).isNull();
        assertThat(application.getEvidenceUrls()).isEmpty();
        assertThat(application.getDecidedBy()).isEqualTo(ADMIN_ID);
        assertThat(application.getDecisionReason()).isEqualTo("직접 지정");
        assertThat(application.getDecidedAt()).isNotNull();
    }

    @Test
    void approve는_PENDING을_APPROVED로_전이한다() {
        VerificationApplication application = pending();

        application.approve("연주자", ADMIN_ID, CODE.code(), "계정에서 확인", NOW);

        assertThat(application.getStatus()).isEqualTo(VerificationStatus.APPROVED);
        assertThat(application.getDecidedBy()).isEqualTo(ADMIN_ID);
        assertThat(application.getCheckedEvidence()).isEqualTo("계정에서 확인");
        assertThat(application.getCode()).as("쓴 코드는 남기지 않는다").isEmpty();
        assertThat(application.getDecidedAt()).isNotNull();
    }

    @Test
    void 다른_코드나_기한이_지난_코드로는_승인할_수_없다() {
        VerificationApplication application = pending();

        assertThatThrownBy(() -> application.approve("연주자", ADMIN_ID, NEXT.code(), "확인", NOW))
                .extracting("errorCode").isEqualTo(ErrorCode.OWNERSHIP_CODE_CHANGED);
        assertThatThrownBy(() -> application.approve("연주자", ADMIN_ID, CODE.code(), "확인", CODE.expiresAt()))
                .extracting("errorCode").isEqualTo(ErrorCode.OWNERSHIP_CODE_EXPIRED);
        assertThat(application.getStatus()).isEqualTo(VerificationStatus.PENDING);
    }

    @Test
    void 코드는_기한이_지나야_바뀌고_옛_코드는_쓸_수_없다() {
        VerificationApplication application = pending();

        application.renewCode(NEXT, CODE.expiresAt().minusSeconds(1));
        assertThat(application.getCode()).contains(CODE);
        application.renewCode(NEXT, CODE.expiresAt());
        assertThat(application.getCode()).contains(NEXT);

        assertThatThrownBy(() -> application.approve("연주자", ADMIN_ID, CODE.code(), "확인", CODE.expiresAt()))
                .extracting("errorCode").isEqualTo(ErrorCode.OWNERSHIP_CODE_CHANGED);
        application.reject(ADMIN_ID, "거절");
        assertThatThrownBy(() -> application.renewCode(NEXT, NOW))
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_APPLICATION_STATE);
    }

    @Test
    void reject는_PENDING을_REJECTED로_전이한다() {
        VerificationApplication application = pending();

        application.reject(ADMIN_ID, "증빙 부족");

        assertThat(application.getStatus()).isEqualTo(VerificationStatus.REJECTED);
        assertThat(application.getDecidedBy()).isEqualTo(ADMIN_ID);
        assertThat(application.getDecisionReason()).isEqualTo("증빙 부족");
        assertThat(application.getDecidedAt()).isNotNull();
    }

    @Test
    void revoke는_APPROVED를_REVOKED로_전이한다() {
        VerificationApplication application = pending();
        application.approve("연주자", ADMIN_ID, CODE.code(), "계정에서 확인", NOW);

        application.revoke(ADMIN_ID, "허위 판명");

        assertThat(application.getStatus()).isEqualTo(VerificationStatus.REVOKED);
        assertThat(application.getDecisionReason()).isEqualTo("허위 판명");
    }

    @Test
    void 종결된_신청은_다시_승인할_수_없다() {
        VerificationApplication application = pending();
        application.reject(ADMIN_ID, "거절");

        assertThatThrownBy(() -> application.approve("연주자", ADMIN_ID, CODE.code(), "계정에서 확인", NOW))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_APPLICATION_STATE);
    }

    @Test
    void PENDING이_아니면_거절할_수_없다() {
        VerificationApplication application = pending();
        application.approve("연주자", ADMIN_ID, CODE.code(), "계정에서 확인", NOW);

        assertThatThrownBy(() -> application.reject(ADMIN_ID, "거절"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_APPLICATION_STATE);
    }

    @Test
    void APPROVED가_아니면_철회할_수_없다() {
        VerificationApplication application = pending();

        assertThatThrownBy(() -> application.revoke(ADMIN_ID, "철회"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_APPLICATION_STATE);
    }

    private VerificationApplication pending() {
        return VerificationApplication.apply(MEMBER_ID, "사유", List.of("https://a.com/1"), "v1", CODE);
    }
}
