package com.back.support;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberEraser;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 7일을 기다리지 않고 탈퇴를 확정한다. */
@Component
@RequiredArgsConstructor
public class TestWithdrawals {

    private final MemberRepository members;
    private final MemberEraser eraser;

    @Transactional
    public void withdraw(Long memberId) {
        LocalDateTime now = LocalDateTime.now();
        members.findByIdForUpdate(memberId).orElseThrow().requestWithdrawal(now.minus(Member.WITHDRAWAL_GRACE));
        members.flush();
        if (!eraser.erase(memberId, now)) {
            throw new AssertionError("탈퇴를 확정하지 못했다");
        }
    }
}
