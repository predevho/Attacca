package com.back.domain.performance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.performance.dto.request.PerformanceRequest;
import com.back.domain.performance.dto.response.PublicPerformanceResponse;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/** 같은 공연을 동시에 고치거나 읽을 때. */
@SpringBootTest
@ActiveProfiles("test")
class PerformanceCancelConcurrencyTest {

    private static final LocalDateTime BEFORE = LocalDateTime.of(2027, 3, 2, 19, 30);
    private static final LocalDateTime AFTER = LocalDateTime.of(2027, 3, 9, 19, 30);

    @MockitoSpyBean MemberQueryService memberQueries;
    @Autowired PerformanceService service;
    @Autowired MemberRepository members;
    @Autowired TransactionTemplate tx;

    private Long organizer;
    private Long id;

    @BeforeEach
    void setUp() {
        String name = "u" + System.nanoTime();
        organizer = members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(0, 12))).getId();
        id = service.register(organizer, at(BEFORE)).id();
    }

    @Test
    void 취소하는_사이_저장한_수정이_취소를_되돌리지_않는다() {
        CompletableFuture<?> edit = duringTransaction(() -> service.cancelPerformance(organizer, id, "대관 취소"));

        assertRejected(edit, ErrorCode.PERFORMANCE_CANCELED);
        assertThat(service.getPerformance(0L, false, id).cancellation().reason()).isEqualTo("대관 취소");
        assertThat(service.getPerformance(0L, false, id).performedAt()).isEqualTo(BEFORE);
    }

    @Test
    void 삭제하는_사이_저장한_수정이_공연을_되살리지_않는다() {
        CompletableFuture<?> edit = duringTransaction(() -> service.deletePerformance(organizer, false, id));

        assertRejected(edit, ErrorCode.PERFORMANCE_NOT_FOUND);
        assertThatThrownBy(() -> service.getPerformance(0L, false, id)).isInstanceOf(BusinessException.class);
    }

    /** {@code change}를 끝내기 전에 다른 요청이 수정을 저장하게 하고, 그 요청이 기다리는지 본다. */
    private CompletableFuture<?> duringTransaction(Runnable change) {
        return tx.execute(status -> {
            change.run();
            CompletableFuture<?> edit = CompletableFuture.runAsync(
                    () -> service.editPerformance(organizer, id, at(AFTER)));
            assertThatThrownBy(() -> edit.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            return edit;
        });
    }

    private static void assertRejected(CompletableFuture<?> request, ErrorCode expected) {
        assertThatThrownBy(() -> request.get(10, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                .cause().isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(expected));
    }

    @Test
    void 읽는_사이_일정이_바뀌어도_본문과_이력이_같은_시점의_것이다() {
        AtomicBoolean edited = new AtomicBoolean();
        // 주최자를 읽는 순간은 본문을 읽은 뒤이고 이전 일정을 읽기 전이다.
        doAnswer(call -> {
            if (edited.compareAndSet(false, true)) {
                CompletableFuture.runAsync(() -> service.editPerformance(organizer, id, at(AFTER)))
                        .get(10, TimeUnit.SECONDS);
            }
            return call.callRealMethod();
        }).when(memberQueries).findPublicDisplaysByIds(any());

        PublicPerformanceResponse response = service.getPublicPerformance(id);

        assertThat(edited).isTrue();
        assertThat(response.performedAt()).isEqualTo(BEFORE);
        assertThat(response.previousSchedules()).isEmpty();
        assertThat(service.getPublicPerformance(id).previousSchedules()).hasSize(1);
    }

    private static PerformanceRequest at(LocalDateTime when) {
        return new PerformanceRequest("리사이틀", null, when, "예술의전당", null, null, null);
    }
}
