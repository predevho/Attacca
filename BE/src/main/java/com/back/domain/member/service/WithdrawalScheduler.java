package com.back.domain.member.service;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 취소할 수 있는 기간이 지난 회원의 개인정보를 매시간 지운다.
 *
 * <p>회원마다 따로 저장해 한 명이 실패해도 나머지는 계속한다. 실패한 회원은 다음 시간에 다시 한다.
 * 여러 서버가 함께 돌아도 행을 잠그고 상태를 다시 보므로 두 번 처리하지 않는다.
 */
@Slf4j
@Component
public class WithdrawalScheduler {

    private static final int BATCH = 100;

    private final MemberRepository memberRepository;
    private final MemberEraser eraser;
    private final Clock clock;
    private final Counter failed;

    public WithdrawalScheduler(MemberRepository memberRepository, MemberEraser eraser, Clock clock,
            MeterRegistry meters) {
        this.memberRepository = memberRepository;
        this.eraser = eraser;
        this.clock = clock;
        this.failed = Counter.builder("member.withdrawal.failed").description("개인정보를 지우지 못한 횟수").register(meters);
        // 작업이 멈춰도 드러나도록 작업이 아니라 DB를 보고 센다.
        Gauge.builder("member.withdrawal.overdue", this, WithdrawalScheduler::countOverdue)
                .description("기한이 하루 넘게 지났는데 아직 지우지 못한 회원").register(meters);
    }

    @Scheduled(cron = "${app.withdrawal.cron}", zone = "Asia/Seoul")
    public void eraseDue() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minus(Member.WITHDRAWAL_GRACE);
        long lastId = 0;
        int erased = 0;
        List<Long> ids;
        // 실패한 회원을 이번 차례에 다시 고르지 않도록 번호 순서로 나아간다.
        while (!(ids = memberRepository.findIdsToErase(cutoff, lastId, Limit.of(BATCH))).isEmpty()) {
            for (Long id : ids) {
                erased += erase(id, cutoff) ? 1 : 0;
            }
            lastId = ids.getLast();
        }
        if (erased > 0) {
            log.info("탈퇴 기한이 지난 회원의 개인정보를 지웠습니다. count={}", erased);
        }
    }

    private boolean erase(Long memberId, LocalDateTime cutoff) {
        try {
            return eraser.erase(memberId, cutoff);
        } catch (RuntimeException e) {
            failed.increment();
            log.error("탈퇴 회원의 개인정보를 지우지 못했습니다. memberId={}", memberId, e);
            return false;
        }
    }

    private double countOverdue() {
        return memberRepository.countByWithdrawalRequestedAtBefore(
                LocalDateTime.now(clock).minus(Member.WITHDRAWAL_GRACE).minusDays(1));
    }
}
