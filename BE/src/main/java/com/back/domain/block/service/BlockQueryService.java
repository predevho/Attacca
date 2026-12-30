package com.back.domain.block.service;

import com.back.domain.block.repository.MemberBlockRepository;
import java.util.Collection;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 다른 도메인이 차단이 있는지 물어볼 때 쓴다. 누가 차단했는지는 그 도메인도 구분하지 않는 것이 기본이다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BlockQueryService {

    private final MemberBlockRepository blockRepository;

    /** 두 회원 가운데 한쪽이라도 차단했는가. 이 답으로 무엇을 저장하려면 두 회원을 먼저 잠근다. */
    public boolean isBlockedBetween(Long memberId, Long otherId) {
        return blockRepository.existsBetween(memberId, Set.of(otherId));
    }

    /** {@code others} 가운데 한 명이라도 차단 관계가 있는가. */
    public boolean isBlockedWithAny(Long memberId, Collection<Long> others) {
        return !others.isEmpty() && blockRepository.existsBetween(memberId, others);
    }

    /** 어느 쪽이든 차단 관계가 있는 회원들. */
    public Set<Long> findBlockedWith(Long memberId) {
        return blockRepository.findBlockedWith(memberId);
    }

    public boolean hasBlocked(Long blockerId, Long blockedId) {
        return blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId);
    }
}
