package com.back.domain.performance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.util.UUID;
import com.back.support.TestFiles;
import com.back.support.FakeFileStorage;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.performance.dto.request.PerformanceRequest;
import com.back.domain.performance.dto.response.PerformanceResponse;
import com.back.domain.performance.dto.response.PreviousSchedule;
import com.back.domain.performance.dto.response.PublicPerformanceResponse;
import com.back.domain.performance.dto.PerformanceScope;
import com.back.domain.performance.repository.PerformanceRepository;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.common.CursorPage;
import com.back.global.common.TimeCursor;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.metadata.AttachmentState;
import com.back.global.storage.metadata.FileMetadataRepository;
import com.back.global.storage.FileService;
import com.back.support.TestVerification;
import java.time.LocalDateTime;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
class PerformanceServiceTest {

    @Autowired PerformanceRepository performanceRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired MemberProfileRepository memberProfileRepository;
    @Autowired VerificationApplicationRepository verificationApplicationRepository;
    @Autowired FileMetadataRepository fileMetadataRepository;

    private VerifiedPerformerService verifiedPerformerService;
    private PerformanceService service;
    private final FakeFileStorage storage = new FakeFileStorage();
    private Long verifiedId;
    private Long normalId;

    @BeforeEach
    void setUp() {
        verifiedPerformerService = TestVerification.service(verificationApplicationRepository, memberRepository);
        MemberQueryService memberQueryService =
                new MemberQueryService(memberRepository, memberProfileRepository,
                verifiedPerformerService, mock(FileService.class));
        FileService fileService = new FileService(storage, fileMetadataRepository);
        service = new PerformanceService(performanceRepository, memberQueryService, fileService);

        Member verified = memberRepository.save(
                Member.createLocal("perf", "pw", "perf@x.com", "연주자"));
        verifiedId = verified.getId();
        verifiedPerformerService.grant(new GrantRequest(verifiedId, "지정", "공식 이메일로 확인"), 99L); // 인증 처리
        Member normal = memberRepository.save(Member.createLocal("norm", "pw", "norm@x.com", "일반"));
        normalId = normal.getId();
    }

    private PerformanceRequest request(LocalDateTime when) {
        return new PerformanceRequest("리사이틀", "소개", when, "예술의전당", "베토벤", "3만원",
                "https://t.example/1");
    }

    private ErrorCode errorOf(Throwable t) {
        return ((BusinessException) t).getErrorCode();
    }

    @Test
    void 인증연주자는_등록할_수_있고_주최자정보가_실린다() {
        PerformanceResponse response = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));

        assertThat(response.title()).isEqualTo("리사이틀");
        assertThat(response.organizer().nickname()).isEqualTo("연주자");
        assertThat(response.organizer().verified()).isTrue();
        assertThat(response.posterImageUrl()).isNull();
    }

    @Test
    void 인증연주자가_아니어도_등록하고_배지로_구분된다() {
        PerformanceResponse response = service.register(normalId, request(LocalDateTime.now().plusDays(3)));

        assertThat(response.organizer().nickname()).isEqualTo("일반");
        assertThat(response.organizer().verified()).isFalse();
    }

    @Test
    void 숨긴_공연은_주최자와_관리자만_사유와_함께_보고_주최자는_고칠_수_있다() {
        Long id = service.register(normalId, request(LocalDateTime.now().plusDays(3))).id();
        performanceRepository.findById(id).orElseThrow().hide("허위 공연");

        assertThat(service.getPerformance(normalId, false, id).hiding().reason()).isEqualTo("허위 공연");
        assertThat(service.getPerformance(verifiedId, true, id).hiding()).isNotNull();
        assertThatThrownBy(() -> service.getPerformance(verifiedId, false, id))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.PERFORMANCE_NOT_FOUND));
        assertThatThrownBy(() -> service.getPublicPerformance(id))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.PERFORMANCE_NOT_FOUND));
        for (PerformanceScope scope : List.of(PerformanceScope.UPCOMING, PerformanceScope.SCHEDULED)) {
            assertThat(service.getPublicPerformances(scope, LocalDateTime.now(), LocalDateTime.now().plusDays(9), null, 20)
                    .items()).isEmpty();
        }

        assertThat(service.editPerformance(normalId, id, request(LocalDateTime.now().minusDays(3))).hiding())
                .as("고쳐도 저절로 공개되지 않는다").isNotNull();
        assertThat(service.getPublicPerformances(PerformanceScope.PAST, null, null, null, 20).items()).isEmpty();
        assertThat(service.cancelPerformance(normalId, id, "취소").hiding()).isNotNull();
        service.deletePerformance(normalId, false, id);
    }

    @Test
    void 단건_조회는_삭제되면_PERFORMANCE_NOT_FOUND() {
        PerformanceResponse created = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));
        service.deletePerformance(verifiedId, false, created.id());

        assertThatThrownBy(() -> service.getPerformance(0L, false, created.id()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    @Test
    void 목록은_scope로_구분되고_주최자정보를_배치로_채운다() {
        LocalDateTime now = LocalDateTime.now();
        service.register(verifiedId, request(now.plusDays(1)));
        service.register(verifiedId, request(now.minusDays(1)));

        assertThat(list(PerformanceScope.UPCOMING, null, 10).items()).singleElement()
                .satisfies(p -> assertThat(p.organizer().nickname()).isEqualTo("연주자"));
        assertThat(list(PerformanceScope.PAST, null, 10).items()).hasSize(1);
    }

    @Test
    void 다음_쪽은_지금_시각이_아니라_커서부터_읽는다() {
        LocalDateTime now = LocalDateTime.now();
        for (int day = 1; day <= 3; day++) {
            service.register(verifiedId, request(now.plusDays(day)));
        }
        // 첫 쪽을 본 뒤 그다음 공연이 시작한 것과 같다. 이미 시작했어도 보던 목록에서 빠지면 안 된다.
        Long started = service.register(verifiedId, request(now.minusMinutes(1))).id();
        TimeCursor seen = new TimeCursor(now.minusMinutes(2), 0L);

        CursorPage<PublicPerformanceResponse, TimeCursor> next = list(PerformanceScope.UPCOMING, seen, 2);

        assertThat(next.items()).hasSize(2).first().satisfies(p -> assertThat(p.id()).isEqualTo(started));
        assertThat(list(PerformanceScope.UPCOMING, next.nextCursor(), 2).items()).hasSize(2);
        assertThat(list(PerformanceScope.UPCOMING, next.nextCursor(), 2).nextCursor()).isNull();
    }

    private CursorPage<PublicPerformanceResponse, TimeCursor> list(PerformanceScope scope, TimeCursor cursor, int size) {
        return service.getPublicPerformances(scope, null, null, cursor, size);
    }

    @Test
    void 취소하면_상세에는_사유가_남고_목록에서는_빠진다() {
        Long id = service.register(verifiedId, request(LocalDateTime.now().plusDays(3))).id();
        assertThat(service.getPerformance(0L, false, id).cancellation()).isNull();

        service.cancelPerformance(verifiedId, id, "  연주자 부상  ");

        assertThat(service.getPerformance(0L, false, id).cancellation().reason()).isEqualTo("연주자 부상");
        assertThat(service.getPublicPerformance(id).cancellation().canceledAt()).isNotNull();
        assertThat(list(PerformanceScope.UPCOMING, null, 10).items()).isEmpty();
    }

    @Test
    void 취소는_주최자만_한다() {
        Long id = service.register(verifiedId, request(LocalDateTime.now().plusDays(3))).id();

        assertThatThrownBy(() -> service.cancelPerformance(normalId, id, "사유"))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));
        assertThat(service.getPerformance(0L, false, id).cancellation()).isNull();
    }

    @Test
    void 취소한_공연은_바꾸거나_다시_취소할_수_없지만_지울_수는_있다() {
        Long id = service.register(verifiedId, request(LocalDateTime.now().plusDays(3))).id();
        service.cancelPerformance(verifiedId, id, "연주자 부상");

        for (ThrowingCallable change : List.<ThrowingCallable>of(
                () -> service.editPerformance(verifiedId, id, request(LocalDateTime.now())),
                () -> service.updatePoster(verifiedId, id, png()),
                () -> service.cancelPerformance(verifiedId, id, "다른 사유"))) {
            assertThatThrownBy(change).satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.PERFORMANCE_CANCELED));
        }
        service.deletePerformance(verifiedId, false, id);
        assertThatThrownBy(() -> service.getPerformance(0L, false, id))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.PERFORMANCE_NOT_FOUND));
    }

    @Test
    void 초보다_작은_차이는_일정_변경이_아니다() {
        LocalDateTime when = LocalDateTime.of(2027, 3, 2, 19, 30);
        Long id = service.register(verifiedId, request(when.plusNanos(500_000_000))).id();

        assertThat(service.editPerformance(verifiedId, id, request(when)).previousSchedules()).isEmpty();
    }

    @Test
    void 달력은_다른_기간의_커서를_받지_않는다() {
        LocalDateTime february = LocalDateTime.of(2027, 2, 1, 0, 0);
        TimeCursor january = new TimeCursor(february.minusDays(1), 1L);

        assertThatThrownBy(() -> service.getPublicPerformances(PerformanceScope.SCHEDULED, february,
                february.plusMonths(1), january, 10))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.INVALID_INPUT_VALUE));
    }

    @Test
    void 포스터를_바꾸면_옛_파일은_지울_것으로_표시만_한다() {
        Long id = service.register(verifiedId, request(LocalDateTime.now().plusDays(3))).id();
        service.updatePoster(verifiedId, id, png());
        String oldKey = performanceRepository.findById(id).orElseThrow().getPosterImageKey();

        service.updatePoster(verifiedId, id, png());

        assertThat(fileMetadataRepository.findByStorageKey(oldKey).orElseThrow().getState())
                .isEqualTo(AttachmentState.DELETING);
    }

    @Test
    void 일시나_장소가_바뀔_때만_이전_일정을_남긴다() {
        LocalDateTime first = LocalDateTime.of(2027, 3, 2, 19, 30);
        Long id = service.register(verifiedId, request(first)).id();

        PerformanceResponse sameSchedule = service.editPerformance(verifiedId, id,
                new PerformanceRequest("새 제목", "새 소개", first, " 예술의전당 ", null, null, null));
        assertThat(sameSchedule.previousSchedules()).isEmpty();

        service.editPerformance(verifiedId, id, request(first.plusDays(7)));
        PerformanceResponse moved = service.editPerformance(verifiedId, id,
                new PerformanceRequest("리사이틀", null, first.plusDays(7), "롯데홀", null, null, null));

        assertThat(moved.previousSchedules()).extracting(PreviousSchedule::performedAt)
                .containsExactly(first.plusDays(7), first);
        assertThat(moved.previousSchedules()).extracting(PreviousSchedule::venue)
                .allSatisfy(venue -> assertThat(venue).contains("예술의전당"));
        assertThat(service.getPublicPerformance(id).previousSchedules()).isEqualTo(moved.previousSchedules());
    }

    @Test
    void 주최자가_아니면_수정은_FORBIDDEN() {
        PerformanceResponse created = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));

        assertThatThrownBy(() -> service.editPerformance(normalId, created.id(),
                request(LocalDateTime.now().plusDays(5))))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void 주최자는_수정할_수_있다() {
        PerformanceResponse created = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));

        PerformanceResponse updated = service.editPerformance(verifiedId, created.id(),
                new PerformanceRequest("바뀐공연", "소개2", LocalDateTime.now().plusDays(5), "롯데홀",
                        null, null, null));

        assertThat(updated.title()).isEqualTo("바뀐공연");
        assertThat(updated.venue()).isEqualTo("롯데홀");
    }

    @Test
    void 타인_삭제는_FORBIDDEN이지만_어드민은_가능하다() {
        PerformanceResponse created = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));

        assertThatThrownBy(() -> service.deletePerformance(normalId, false, created.id()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));

        service.deletePerformance(normalId, true, created.id()); // 어드민 모더레이션
        assertThat(performanceRepository.findByIdAndDeletedAtIsNull(created.id())).isEmpty();
    }

    private Long png() {
        return uploaded("poster.png", "image/png");
    }

    private Long uploaded( String name, String contentType) {
        return fileMetadataRepository.save(TestFiles.temporary("files/" + UUID.randomUUID(), name, contentType,
                10L, verifiedId)).getId();
    }

    @Test
    void 주최자는_포스터를_올릴_수_있고_url이_실린다() {
        PerformanceResponse created = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));

        PerformanceResponse withPoster = service.updatePoster(verifiedId, created.id(), png());

        assertThat(withPoster.posterImageUrl()).isNotBlank();
        assertThat(performanceRepository.findByIdAndDeletedAtIsNull(created.id())
                .orElseThrow().getPosterImageKey()).startsWith("files/");
    }

    @Test
    void 주최자가_아니면_포스터_업로드는_FORBIDDEN() {
        PerformanceResponse created = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));

        assertThatThrownBy(() -> service.updatePoster(normalId, created.id(), png()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void 이미지가_아닌_포스터는_INVALID_FILE() {
        PerformanceResponse created = service.register(verifiedId,
                request(LocalDateTime.now().plusDays(3)));
        Long pdf = uploaded("a.pdf", "application/pdf");

        assertThatThrownBy(() -> service.updatePoster(verifiedId, created.id(), pdf))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.INVALID_FILE));
    }
}
