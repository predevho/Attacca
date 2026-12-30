package com.back.domain.follow.service;

import com.back.domain.block.service.BlockListener;
import com.back.domain.block.service.BlockQueryService;
import com.back.domain.follow.dto.FollowCountsResponse;
import com.back.domain.follow.entity.Follow;
import com.back.domain.follow.repository.FollowRepository;
import com.back.domain.member.dto.MemberDisplay;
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
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 팔로우와 취소, 내 팔로우 목록. 팔로우와 취소는 여러 번 해도 결과가 같다. */
@Service
@RequiredArgsConstructor
public class FollowService implements BlockListener {

    private final FollowRepository followRepository;
    private final MemberLocks memberLocks;
    private final MemberQueryService memberQueryService;
    private final BlockQueryService blockQueryService;

    /** 두 회원을 잠근 뒤 활동 중인지, 차단이 없는지 본다. 그 사이 탈퇴하거나 차단한 회원과의 관계가 남지 않는다. */
    @Transactional
    public void follow(Long followerId, Long followeeId) {
        if (followerId.equals(followeeId)) {
            throw new BusinessException(ErrorCode.CANNOT_FOLLOW_SELF);
        }
        memberLocks.lockAll(Set.of(followerId, followeeId));
        memberLocks.lockActive(followerId);
        memberLocks.lockActive(followeeId);
        if (blockQueryService.isBlockedBetween(followerId, followeeId)) {
            throw new BusinessException(ErrorCode.FOLLOW_NOT_ALLOWED);
        }
        followRepository.insertIfAbsent(followerId, followeeId, LocalDateTime.now());
    }

    /** 상대가 탈퇴를 신청했어도 취소할 수 있다. */
    @Transactional
    public void unfollow(Long followerId, Long followeeId) {
        if (followerId.equals(followeeId)) {
            return;
        }
        memberLocks.lockAll(Set.of(followerId, followeeId));
        followRepository.deletePair(followerId, followeeId);
    }

    /** 차단하면 서로의 팔로우를 끊는다. */
    @Override
    @Transactional
    public void onBlocked(Long blockerId, Long blockedId) {
        followRepository.deletePair(blockerId, blockedId);
        followRepository.deletePair(blockedId, blockerId);
    }

    @Transactional(readOnly = true)
    public boolean isFollowing(Long followerId, Long followeeId) {
        return followRepository.existsByFollowerIdAndFolloweeId(followerId, followeeId);
    }

    /** 관계, 뺄 회원, 표시정보를 따로 읽으므로 같은 시점으로 읽는다. 그 사이 탈퇴하면 이름 없는 줄이 생긴다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<MemberDisplay, Long> getFollowing(Long memberId, Long cursor, int size) {
        List<Follow> rows = followRepository.findFollowing(memberId, memberQueryService.findLeavingIds(), cursor,
                Limit.of(size + 1));
        return CursorPage.of(rows, size, Follow::getId, page -> toDisplays(page, Follow::getFolloweeId));
    }

    /** {@link #getFollowing}과 같은 이유로 같은 시점으로 읽는다. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CursorPage<MemberDisplay, Long> getFollowers(Long memberId, Long cursor, int size) {
        List<Follow> rows = followRepository.findFollowers(memberId, memberQueryService.findLeavingIds(), cursor,
                Limit.of(size + 1));
        return CursorPage.of(rows, size, Follow::getId, page -> toDisplays(page, Follow::getFollowerId));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public FollowCountsResponse getCounts(Long memberId) {
        Set<Long> leaving = memberQueryService.findLeavingIds();
        return new FollowCountsResponse(followRepository.countFollowing(memberId, leaving),
                followRepository.countFollowers(memberId, leaving));
    }

    /** 팔로잉 피드에 글을 보일 회원들. 탈퇴를 신청한 회원은 뺀다. */
    @Transactional(readOnly = true)
    public Set<Long> findFolloweeIds(Long memberId) {
        return followRepository.findFolloweeIds(memberId, memberQueryService.findLeavingIds());
    }

    /** 탈퇴가 확정된 회원의 관계를 양쪽 모두 지운다. 부르는 쪽이 그 회원을 잠그고 있어야 한다. */
    @Transactional
    public void eraseFor(Long memberId) {
        followRepository.deleteAllOf(memberId);
    }

    private List<MemberDisplay> toDisplays(List<Follow> page, Function<Follow, Long> memberIdOf) {
        List<Long> ids = page.stream().map(memberIdOf).toList();
        Map<Long, MemberDisplay> displays = memberQueryService.findDisplaysByIds(
                ids.stream().collect(Collectors.toSet()));
        return ids.stream().map(displays::get).filter(Objects::nonNull).toList();
    }
}
