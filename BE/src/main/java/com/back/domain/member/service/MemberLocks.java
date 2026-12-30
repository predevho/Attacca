package com.back.domain.member.service;

import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.util.Set;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 다른 도메인이 한 회원의 상태를 바꿀 때 회원 행부터 잠그게 한다. 닉네임 변경, 탈퇴와 차례로 처리된다.
 *
 * <p>{@code MemberQueryService}는 인증 도메인을 쓰므로, 인증 도메인이 부를 것은 여기에 따로 둔다.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class MemberLocks {

    private final MemberRepository memberRepository;

    /** 활동 중인 회원만 잠그고 지금 닉네임을 돌려준다. 가입을 마치지 않았거나 탈퇴를 신청했으면 없는 회원으로 본다. */
    public String lockActive(Long memberId) {
        return memberRepository.lockActive(memberId)
                .filter(Member::isOnboardingComplete)
                .map(Member::getNickname)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    /** 활동 중이면 잠그고 true, 아니면 false. */
    public boolean tryLockActive(Long memberId) {
        return memberRepository.lockActive(memberId).filter(Member::isOnboardingComplete).isPresent();
    }

    /** 탈퇴했더라도 잠근다. 거절과 철회는 회원의 상태와 상관없이 할 수 있다. */
    public void lock(Long memberId) {
        memberRepository.findByIdForUpdate(memberId);
    }

    /** 여러 회원을 늘 id가 작은 순서로 잠근다. 서로 상대를 기다리며 멈추지 않는다. */
    public void lockAll(Set<Long> memberIds) {
        new TreeSet<>(memberIds).forEach(this::lock);
    }
}
