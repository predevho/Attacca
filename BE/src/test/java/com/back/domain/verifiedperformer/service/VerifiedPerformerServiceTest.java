package com.back.domain.verifiedperformer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.back.domain.verifiedperformer.dto.response.ApplicationResponse;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.dto.request.ApproveRequest;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.entity.VerificationApplication;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.domain.verifiedperformer.service.NicknameReservations;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
class VerifiedPerformerServiceTest {

    private static final Long MEMBER = 1L;
    private static final Long ADMIN = 99L;

    @Autowired
    private VerificationApplicationRepository repository;

    private static final Instant START = Instant.parse("2026-12-30T00:00:00Z");

    private final Clock clock = mock(Clock.class);
    private VerifiedPerformerService service;

    @BeforeEach
    void setUp() {
        service = new VerifiedPerformerService(repository, org.mockito.Mockito.mock(com.back.domain.member.service.MemberLocks.class),
                org.mockito.Mockito.mock(NicknameReservations.class),
                org.mockito.Mockito.mock(com.back.domain.notification.service.NotificationRecorder.class),
                new OwnershipCodes(clock));
        setNow(START);
    }

    private ApplyRequest applyRequest() {
        return new ApplyRequest("10년 경력입니다", List.of("https://a.com/proof"), true);
    }

    private void setNow(Instant now) {
        when(clock.instant()).thenReturn(now);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
    }

    private ApplicationResponse approve(ApplicationResponse pending) {
        return service.approve(pending.id(), ADMIN, new ApproveRequest(pending.ownershipCode().code(), " 계정에서 확인 "));
    }

    private ErrorCode errorOf(Throwable t) {
        return ((BusinessException) t).getErrorCode();
    }

    // --- 신청 ---

    @Test
    void 신청하면_PENDING_레코드가_생성된다() {
        ApplicationResponse response = service.apply(MEMBER, applyRequest());

        assertThat(response.status()).isEqualTo(VerificationStatus.PENDING);
        assertThat(response.memberId()).isEqualTo(MEMBER);
        assertThat(repository.existsByMemberIdAndStatus(MEMBER, VerificationStatus.PENDING)).isTrue();
    }

    @Test
    void 심사대기_신청이_있으면_재신청은_거절된다() {
        service.apply(MEMBER, applyRequest());

        assertThatThrownBy(() -> service.apply(MEMBER, applyRequest()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.VERIFICATION_ALREADY_PENDING));
    }

    @Test
    void 이미_인증된_회원의_재신청은_거절된다() {
        ApplicationResponse pending = service.apply(MEMBER, applyRequest());
        approve(pending);

        assertThatThrownBy(() -> service.apply(MEMBER, applyRequest()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.VERIFICATION_ALREADY_APPROVED));
    }

    @Test
    void 거절_이력만_있으면_재신청이_가능하고_이력은_보존된다() {
        ApplicationResponse first = service.apply(MEMBER, applyRequest());
        service.reject(first.id(), ADMIN, "증빙 부족");

        ApplicationResponse second = service.apply(MEMBER, applyRequest());

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(second.status()).isEqualTo(VerificationStatus.PENDING);
        assertThat(repository.count()).isEqualTo(2); // 기존 레코드 보존
    }

    // --- 계정 확인 코드 ---

    @Test
    void 신청마다_다른_코드를_7일_동안_쓴다() {
        ApplicationResponse one = service.apply(1L, applyRequest());
        ApplicationResponse two = service.apply(2L, applyRequest());

        assertThat(one.ownershipCode().code()).matches("ATTA(-[2-9A-HJ-NP-Z]{4}){3}")
                .isNotEqualTo(two.ownershipCode().code());
        assertThat(one.ownershipCode().expiresAt()).isEqualTo("2027-01-06T00:00:00");
    }

    @Test
    void 기한이_지나면_신청자가_새로_받아야_승인할_수_있다() {
        ApplicationResponse old = service.apply(MEMBER, applyRequest());
        assertThat(service.renewOwnershipCode(MEMBER, old.id()).ownershipCode()).as("아직 쓸 수 있으면 그대로다")
                .isEqualTo(old.ownershipCode());

        setNow(START.plus(Duration.ofDays(7)));
        assertThatThrownBy(() -> approve(old)).satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.OWNERSHIP_CODE_EXPIRED));
        assertThatThrownBy(() -> service.renewOwnershipCode(2L, old.id()))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.INVALID_APPLICATION_STATE));
        ApplicationResponse renewed = service.renewOwnershipCode(MEMBER, old.id());

        assertThatThrownBy(() -> approve(old)).satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.OWNERSHIP_CODE_CHANGED));
        assertThat(approve(renewed).status()).isEqualTo(VerificationStatus.APPROVED);
    }

    // --- 심사 전이 ---

    @Test
    void 승인하면_APPROVED가_된다() {
        ApplicationResponse pending = service.apply(MEMBER, applyRequest());

        ApplicationResponse approved = approve(pending);

        assertThat(approved.status()).isEqualTo(VerificationStatus.APPROVED);
        assertThat(approved.decisionReason()).isNull();
        assertThat(approved.checkedEvidence()).as("신청자에게는 주지 않는다").isNull();
        assertThat(service.getApplications(VerificationStatus.APPROVED, null, 10).items().getFirst().checkedEvidence())
                .isEqualTo("계정에서 확인");
    }

    @Test
    void 거절하면_REJECTED가_된다() {
        ApplicationResponse pending = service.apply(MEMBER, applyRequest());

        ApplicationResponse rejected = service.reject(pending.id(), ADMIN, "부족");

        assertThat(rejected.status()).isEqualTo(VerificationStatus.REJECTED);
    }

    @Test
    void 철회하면_REVOKED가_된다() {
        ApplicationResponse pending = service.apply(MEMBER, applyRequest());
        approve(pending);

        ApplicationResponse revoked = service.revoke(pending.id(), ADMIN, "허위");

        assertThat(revoked.status()).isEqualTo(VerificationStatus.REVOKED);
    }

    @Test
    void 종결된_신청의_재처리는_INVALID_APPLICATION_STATE() {
        ApplicationResponse pending = service.apply(MEMBER, applyRequest());
        service.reject(pending.id(), ADMIN, "거절");

        assertThatThrownBy(() -> approve(pending))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.INVALID_APPLICATION_STATE));
    }

    @Test
    void 없는_신청의_처리는_APPLICATION_NOT_FOUND() {
        assertThatThrownBy(() -> service.approve(404404L, ADMIN, new ApproveRequest("c", "확인")))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.APPLICATION_NOT_FOUND));
    }

    // --- 어드민 직접지정 ---

    @Test
    void 직접지정은_신청서_없이_APPROVED를_만든다() {
        ApplicationResponse granted = service.grant(new GrantRequest(MEMBER, "우수 연주자", "공식 이메일로 확인"), ADMIN);

        assertThat(granted.status()).isEqualTo(VerificationStatus.APPROVED);
        assertThat(granted.statement()).isNull();
        assertThat(granted.evidenceUrls()).isEmpty();
        assertThat(service.isVerified(MEMBER)).isTrue();
    }

    @Test
    void 활성_신청이_있으면_직접지정은_거절된다() {
        service.apply(MEMBER, applyRequest());

        assertThatThrownBy(() -> service.grant(new GrantRequest(MEMBER, "지정", "공식 이메일로 확인"), ADMIN))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.VERIFICATION_ALREADY_PENDING));
    }

    // --- 뱃지 판정 ---

    @Test
    void isVerified는_APPROVED만_true다() {
        assertThat(service.isVerified(MEMBER)).isFalse(); // 이력 없음

        ApplicationResponse pending = service.apply(MEMBER, applyRequest());
        assertThat(service.isVerified(MEMBER)).isFalse(); // PENDING

        approve(pending);
        assertThat(service.isVerified(MEMBER)).isTrue(); // APPROVED

        service.revoke(pending.id(), ADMIN, "철회");
        assertThat(service.isVerified(MEMBER)).isFalse(); // REVOKED
    }

    // --- 조회 ---

    @Test
    void 내_최신_신청을_조회한다() {
        service.apply(MEMBER, applyRequest());

        ApplicationResponse latest = service.getMyLatestApplication(MEMBER);

        assertThat(latest).isNotNull();
        assertThat(latest.status()).isEqualTo(VerificationStatus.PENDING);
    }

    @Test
    void 신청_이력이_없으면_null을_돌려준다() {
        assertThat(service.getMyLatestApplication(MEMBER)).isNull();
    }

    @Test
    void 어드민은_상태별_신청_목록을_최근_것부터_이어_조회한다() {
        service.apply(1L, applyRequest());
        service.apply(2L, applyRequest());

        service.apply(3L, applyRequest());

        CursorPage<ApplicationResponse, Long> first = service.getApplications(VerificationStatus.PENDING, null, 2);
        CursorPage<ApplicationResponse, Long> rest =
                service.getApplications(VerificationStatus.PENDING, first.nextCursor(), 2);

        assertThat(first.items()).extracting(ApplicationResponse::memberId).containsExactly(3L, 2L);
        assertThat(rest.items()).extracting(ApplicationResponse::memberId).containsExactly(1L);
        assertThat(rest.nextCursor()).isNull();
    }

    // --- 배치 조회 ---

    @Test
    void 승인된_회원_id만_배치로_돌려준다() {
        ApplicationResponse pending = service.apply(1L, applyRequest());
        approve(pending);     // 1L 승인
        service.apply(2L, applyRequest());                // 2L 은 PENDING

        java.util.Set<Long> verified =
                service.findVerifiedMemberIds(java.util.Set.of(1L, 2L, 3L));

        assertThat(verified).containsExactly(1L);
    }

    @Test
    void 빈_입력은_빈_집합을_돌려준다() {
        assertThat(service.findVerifiedMemberIds(java.util.Set.of())).isEmpty();
    }
}
