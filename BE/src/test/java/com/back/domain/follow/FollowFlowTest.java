package com.back.domain.follow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.feed.dto.request.CreatePostRequest;
import com.back.domain.feed.dto.request.FeedScope;
import com.back.domain.feed.dto.response.PostResponse;
import com.back.domain.feed.service.FeedPostService;
import com.back.domain.follow.dto.FollowCountsResponse;
import com.back.domain.follow.service.FollowService;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberEraser;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.support.LockWaits;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 팔로우와 목록, 팔로잉 피드, 탈퇴. 실제로 커밋해서 본다. */
@SpringBootTest
@ActiveProfiles("test")
class FollowFlowTest {

    @Autowired FollowService follows;
    @Autowired FeedPostService posts;
    @Autowired MemberRepository members;
    @Autowired MemberEraser eraser;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private Long me;
    private Long other;

    @BeforeEach
    void setUp() {
        me = member();
        other = member();
    }

    @Test
    void 팔로우와_취소는_여러_번_해도_결과가_같다() {
        follows.follow(me, other);
        follows.follow(me, other);
        assertThat(follows.isFollowing(me, other)).isTrue();
        assertThat(follows.isFollowing(other, me)).as("한쪽만 팔로우한다").isFalse();
        assertThat(follows.getCounts(me)).isEqualTo(new FollowCountsResponse(1, 0));
        assertThat(follows.getCounts(other)).isEqualTo(new FollowCountsResponse(0, 1));

        follows.unfollow(me, other);
        follows.unfollow(me, other);
        assertThat(follows.isFollowing(me, other)).isFalse();
    }

    @Test
    void 나와_없는_회원_가입을_마치지_않은_회원_탈퇴를_신청한_회원은_팔로우할_수_없다() {
        Long joining = member();
        jdbc.update("update member set onboarding_complete = false where id = ?", joining);
        Long leaving = member();
        requestWithdrawal(leaving);

        assertError(() -> follows.follow(me, me), ErrorCode.CANNOT_FOLLOW_SELF);
        assertError(() -> follows.follow(me, 999_999_999L), ErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> follows.follow(me, joining), ErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> follows.follow(me, leaving), ErrorCode.MEMBER_NOT_FOUND);
        assertError(() -> follows.follow(leaving, me), ErrorCode.MEMBER_NOT_FOUND);
        assertThat(follows.getCounts(me)).isEqualTo(new FollowCountsResponse(0, 0));
    }

    @Test
    void 목록은_최근_순서로_빠짐없이_이어_읽고_탈퇴를_신청한_회원은_취소할_때까지_빠진다() {
        List<Long> newestFirst = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Long target = member();
            follows.follow(me, target);
            follows.follow(target, me);
            newestFirst.addFirst(target);
        }
        assertThat(readAll(cursor -> follows.getFollowing(me, cursor, 2))).isEqualTo(newestFirst);
        assertThat(readAll(cursor -> follows.getFollowers(me, cursor, 2))).isEqualTo(newestFirst);

        // 첫 쪽에 들어갈 두 명이 모두 탈퇴를 신청해도 빈 쪽이 나오지 않는다.
        newestFirst.subList(0, 2).forEach(this::requestWithdrawal);
        List<Long> staying = newestFirst.subList(2, 5);
        assertThat(readAll(cursor -> follows.getFollowing(me, cursor, 2))).isEqualTo(staying);
        assertThat(readAll(cursor -> follows.getFollowers(me, cursor, 2))).isEqualTo(staying);
        assertThat(follows.getCounts(me)).isEqualTo(new FollowCountsResponse(3, 3));

        jdbc.update("update member set withdrawal_requested_at = null, withdrawal_id = null where id = ?",
                newestFirst.getFirst());
        assertThat(follows.getCounts(me)).as("탈퇴를 취소하면 그대로 돌아온다").isEqualTo(new FollowCountsResponse(4, 4));
    }

    @Test
    void 탈퇴를_신청한_회원도_팔로우를_끊을_수_있다() {
        follows.follow(me, other);
        requestWithdrawal(other);

        follows.unfollow(me, other);

        assertThat(follows.isFollowing(me, other)).isFalse();
    }

    @Test
    void 팔로잉_피드에는_팔로우한_회원의_글만_최신순으로_나온다() {
        Long second = member();
        assertThat(following(null).items()).isEmpty();
        follows.follow(me, other);
        follows.follow(me, second);
        Long first = write(other);
        write(me);
        write(member());
        Long middle = write(second);
        Long last = write(other);
        Long deleted = write(other);
        posts.deletePost(other, false, deleted);

        CursorPage<PostResponse, Long> page = following(null);
        assertThat(page.items()).extracting(PostResponse::id).containsExactly(last, middle);
        CursorPage<PostResponse, Long> next = following(page.nextCursor());
        assertThat(next.items()).extracting(PostResponse::id).containsExactly(first);
        assertThat(next.nextCursor()).isNull();

        requestWithdrawal(other);
        assertThat(following(null).items()).extracting(PostResponse::id).containsExactly(middle);
        follows.unfollow(me, second);
        assertThat(following(null).items()).isEmpty();
    }

    @Test
    void 팔로잉_피드는_팔로우와_글을_같은_시점으로_읽는다() {
        follows.follow(me, other);
        Long before = write(other);
        Long late = member();
        TransactionTemplate snapshot = new TransactionTemplate(tx.getTransactionManager());
        snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);

        snapshot.executeWithoutResult(status -> {
            assertThat(following(null).items()).hasSize(1);
            CompletableFuture.runAsync(() -> {
                follows.follow(me, late);
                write(late);
                write(other);
            }).join();
            assertThat(following(null).items()).extracting(PostResponse::id).containsExactly(before);
        });
        assertThat(isolationOf("getTimeline", Long.class, FeedScope.class, Long.class, int.class))
                .isEqualTo(Isolation.REPEATABLE_READ);
    }

    @Test
    void 탈퇴가_확정되면_양쪽_관계를_지우고_기다리던_팔로우는_받지_않는다() throws Exception {
        follows.follow(me, other);
        follows.follow(other, me);
        Long third = member();
        follows.follow(third, me);
        requestWithdrawalLongAgo(other);

        CompletableFuture<?> late = tx.execute(status -> {
            erase(other);
            return waiting(() -> follows.follow(third, other));
        });

        assertThatThrownBy(() -> late.get(10, TimeUnit.SECONDS)).rootCause()
                .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_NOT_FOUND);
        assertThat(relationsOf(other)).isZero();
        assertThat(follows.isFollowing(third, me)).as("남의 관계는 그대로다").isTrue();
    }

    @Test
    void 서로_팔로우한_두_회원의_탈퇴가_동시에_확정돼도_멈추지_않는다() throws Exception {
        follows.follow(me, other);
        follows.follow(other, me);
        requestWithdrawalLongAgo(me);
        requestWithdrawalLongAgo(other);

        CompletableFuture<?> second = tx.execute(status -> {
            erase(me);
            return waiting(() -> erase(other));
        });
        second.get(10, TimeUnit.SECONDS);

        assertThat(relationsOf(me) + relationsOf(other)).isZero();
        assertThat(members.findById(other).orElseThrow().isWithdrawn()).isTrue();
    }

    @Test
    void 같은_팔로우가_겹쳐도_하나만_남는다() throws Exception {
        CompletableFuture<?> second = tx.execute(status -> {
            follows.follow(me, other);
            return waiting(() -> follows.follow(me, other));
        });
        second.get(10, TimeUnit.SECONDS);

        assertThat(relationsOf(me)).isEqualTo(1);
    }

    private static Isolation isolationOf(String method, Class<?>... types) {
        try {
            return FeedPostService.class.getMethod(method, types).getAnnotation(Transactional.class).isolation();
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private CursorPage<PostResponse, Long> following(Long cursor) {
        return posts.getTimeline(me, FeedScope.FOLLOWING, cursor, 2);
    }

    private Long write(Long author) {
        return posts.createPost(author, new CreatePostRequest("글")).id();
    }

    private List<Long> readAll(Function<Long, CursorPage<MemberDisplay, Long>> read) {
        List<Long> ids = new ArrayList<>();
        Long cursor = null;
        do {
            CursorPage<MemberDisplay, Long> page = read.apply(cursor);
            assertThat(page.items()).isNotEmpty();
            page.items().forEach(item -> ids.add(item.memberId()));
            cursor = page.nextCursor();
        } while (cursor != null);
        return ids;
    }

    private int relationsOf(Long memberId) {
        return jdbc.queryForObject("select count(*) from follow where follower_id = ? or followee_id = ?",
                Integer.class, memberId, memberId);
    }

    private void requestWithdrawal(Long memberId) {
        requestedAt(memberId, LocalDateTime.now());
    }

    private void requestWithdrawalLongAgo(Long memberId) {
        requestedAt(memberId, LocalDateTime.now().minusDays(8));
    }

    private void requestedAt(Long memberId, LocalDateTime at) {
        jdbc.update("update member set withdrawal_requested_at = ?, withdrawal_id = 'w' where id = ?", at, memberId);
    }

    private void erase(Long memberId) {
        assertThat(eraser.erase(memberId, LocalDateTime.now().minusDays(7))).isTrue();
    }

    /** 다른 트랜잭션에서 시작해 잠금을 기다리게 한다. */
    private CompletableFuture<?> waiting(Runnable work) {
        CompletableFuture<?> started = CompletableFuture.runAsync(work);
        try {
            LockWaits.awaitOne(jdbc);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return started;
    }

    private void assertError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(expected);
    }

    private Long member() {
        String name = "f" + System.nanoTime();
        return members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(name.length() - 12)))
                .getId();
    }
}
