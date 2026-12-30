package com.back.domain.block.service;

import com.back.domain.block.entity.MemberBlock;
import com.back.domain.block.repository.MemberBlockRepository;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.dto.MemberStanding;
import com.back.domain.member.service.MemberLocks;
import com.back.domain.member.service.MemberQueryService;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 차단과 해제, 내 차단 목록. 차단과 해제는 여러 번 해도 결과가 같다. */
@Service
@RequiredArgsConstructor
public class BlockService {

    private final MemberBlockRepository blockRepository;
    private final MemberLocks memberLocks;
    private final MemberQueryService memberQueryService;
    private final List<BlockListener> listeners;

    /** 이미 차단했어도 끊을 것을 다시 확인한다. */
    @Transactional
    public void block(Long blockerId, Long blockedId) {
        if (blockerId.equals(blockedId)) {
            throw new BusinessException(ErrorCode.CANNOT_BLOCK_SELF);
        }
        memberLocks.lockAll(Set.of(blockerId, blockedId));
        memberLocks.lockActive(blockerId);
        MemberStanding standing = memberQueryService.findStandings(Set.of(blockedId)).get(blockedId);
        if (standing == null || standing == MemberStanding.LEFT) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }
        blockRepository.insertIfAbsent(blockerId, blockedId, LocalDateTime.now());
        listeners.forEach(listener -> listener.onBlocked(blockerId, blockedId));
    }

    @Transactional
    public void unblock(Long blockerId, Long blockedId) {
        if (blockerId.equals(blockedId)) {
            return;
        }
        memberLocks.lockAll(Set.of(blockerId, blockedId));
        blockRepository.deletePair(blockerId, blockedId);
    }

    /** 탈퇴를 신청한 회원도 보여 준다. 취소하고 돌아올 수 있어 해제할 수 있어야 한다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<MemberDisplay, Long> getBlocks(Long blockerId, Long cursor, int size) {
        List<MemberBlock> rows = blockRepository.findBlocks(blockerId, cursor, Limit.of(size + 1));
        return CursorPage.of(rows, size, MemberBlock::getId, this::toDisplays);
    }

    /** 탈퇴가 확정된 회원의 차단을 양쪽 모두 지운다. 부르는 쪽이 그 회원을 잠그고 있어야 한다. */
    @Transactional
    public void eraseFor(Long memberId) {
        blockRepository.deleteAllOf(memberId);
    }

    private List<MemberDisplay> toDisplays(List<MemberBlock> page) {
        Map<Long, MemberDisplay> displays = memberQueryService.findDisplaysByIds(
                page.stream().map(MemberBlock::getBlockedId).collect(Collectors.toSet()));
        return page.stream().map(block -> displays.get(block.getBlockedId())).filter(Objects::nonNull).toList();
    }
}
