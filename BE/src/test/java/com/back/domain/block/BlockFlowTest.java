package com.back.domain.block;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.back.domain.block.service.BlockQueryService;
import com.back.domain.block.service.BlockService;
import com.back.domain.follow.service.FollowService;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberEraser;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.support.LockWaits;
import com.back.support.TestLogin;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** 차단과 해제, 팔로우와의 관계. 실제로 커밋해서 본다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BlockFlowTest {

    @Autowired BlockService blocks;
    @Autowired BlockQueryService blockQuery;
    @Autowired FollowService follows;
    @Autowired MemberRepository members;
    @Autowired MemberEraser eraser;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired MockMvc mockMvc;
    @Autowired TestLogin testLogin;

    private Long me;
    private Long other;

    @BeforeEach
    void setUp() {
        me = member();
        other = member();
    }

    @Test
    void 차단과_해제는_여러_번_해도_결과가_같다() {
        blocks.block(me, other);
        blocks.block(me, other);
        assertThat(blockQuery.hasBlocked(me, other)).isTrue();
        assertThat(blockQuery.hasBlocked(other, me)).as("방향이 있다").isFalse();
        assertThat(blockQuery.isBlockedBetween(other, me)).as("막을 때는 방향을 가리지 않는다").isTrue();
        assertThat(blockQuery.isBlockedWithAny(other, List.of(member(), me))).isTrue();
        assertThat(blockQuery.isBlockedWithAny(other, List.of(member()))).isFalse();
        assertThat(blockQuery.isBlockedWithAny(other, List.of())).isFalse();

        blocks.unblock(me, other);
        blocks.unblock(me, other);
        assertThat(blockQuery.isBlockedBetween(me, other)).isFalse();
    }

    @Test
    void 서로_차단했으면_한쪽이_해제해도_막혀_있다() {
        blocks.block(me, other);
        blocks.block(other, me);

        blocks.unblock(me, other);

        assertThat(blockQuery.isBlockedBetween(me, other)).isTrue();
    }

    @Test
    void 나와_없는_회원은_차단할_수_없고_탈퇴를_신청한_회원은_차단할_수_있다() {
        assertError(() -> blocks.block(me, me), ErrorCode.CANNOT_BLOCK_SELF);
        assertError(() -> blocks.block(me, 999_999_999L), ErrorCode.MEMBER_NOT_FOUND);

        requestWithdrawal(other, 0);
        blocks.block(me, other);
        assertThat(blocks.getBlocks(me, null, 20).items()).singleElement()
                .satisfies(item -> assertThat(item.hasProfile()).isFalse());
    }

    @Test
    void 차단하면_서로의_팔로우가_끊기고_어느_쪽도_다시_팔로우할_수_없다() {
        Long third = member();
        follows.follow(me, other);
        follows.follow(other, me);
        follows.follow(third, me);

        blocks.block(me, other);

        assertThat(follows.isFollowing(me, other)).isFalse();
        assertThat(follows.isFollowing(other, me)).isFalse();
        assertThat(follows.isFollowing(third, me)).isTrue();
        assertError(() -> follows.follow(me, other), ErrorCode.FOLLOW_NOT_ALLOWED);
        assertError(() -> follows.follow(other, me), ErrorCode.FOLLOW_NOT_ALLOWED);

        blocks.unblock(me, other);
        assertThat(follows.isFollowing(me, other)).as("해제해도 되살리지 않는다").isFalse();
        follows.follow(other, me);
        assertThat(follows.isFollowing(other, me)).isTrue();
    }

    @Test
    void 차단하는_사이_온_팔로우는_받지_않는다() throws Exception {
        CompletableFuture<?> late = tx.execute(status -> {
            blocks.block(me, other);
            return waiting(() -> follows.follow(other, me));
        });

        assertThatThrownBy(() -> late.get(10, TimeUnit.SECONDS)).rootCause()
                .extracting("errorCode").isEqualTo(ErrorCode.FOLLOW_NOT_ALLOWED);
        assertThat(follows.isFollowing(other, me)).isFalse();
    }

    @Test
    void 팔로우하는_사이_차단해도_팔로우가_남지_않는다() throws Exception {
        CompletableFuture<?> block = tx.execute(status -> {
            follows.follow(other, me);
            return waiting(() -> blocks.block(me, other));
        });
        block.get(10, TimeUnit.SECONDS);

        assertThat(follows.isFollowing(other, me)).isFalse();
    }

    @Test
    void 서로_동시에_차단해도_멈추지_않는다() throws Exception {
        CompletableFuture<?> second = tx.execute(status -> {
            blocks.block(me, other);
            return waiting(() -> blocks.block(other, me));
        });
        second.get(10, TimeUnit.SECONDS);

        assertThat(blockQuery.hasBlocked(me, other)).isTrue();
        assertThat(blockQuery.hasBlocked(other, me)).isTrue();
    }

    @Test
    void 목록은_최근_순서로_이어_읽고_남의_차단은_나오지_않는다() {
        Long second = member();
        Long third = member();
        blocks.block(me, other);
        blocks.block(me, second);
        blocks.block(me, third);
        blocks.block(other, me);

        CursorPage<MemberDisplay, Long> page = blocks.getBlocks(me, null, 2);
        assertThat(page.items()).extracting(MemberDisplay::memberId).containsExactly(third, second);
        CursorPage<MemberDisplay, Long> next = blocks.getBlocks(me, page.nextCursor(), 2);
        assertThat(next.items()).extracting(MemberDisplay::memberId).containsExactly(other);
        assertThat(next.nextCursor()).isNull();
    }

    @Test
    void 탈퇴가_확정되면_양쪽_차단을_지우고_더는_차단할_수_없다() {
        blocks.block(me, other);
        blocks.block(other, me);
        requestWithdrawal(other, 8);
        assertThat(eraser.erase(other, LocalDateTime.now().minusDays(7))).isTrue();

        assertThat(blockQuery.isBlockedBetween(me, other)).isFalse();
        assertError(() -> blocks.block(me, other), ErrorCode.MEMBER_NOT_FOUND);
    }

    @Test
    void API는_로그인이_필요하고_나를_차단한_것은_알려_주지_않는다() throws Exception {
        String path = "/api/v1/members/" + other + "/block";
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(put(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/members/me/blocks")).andExpect(status().isUnauthorized());

        String mine = "Bearer " + testLogin.accessToken(me);
        String others = "Bearer " + testLogin.accessToken(other);
        mockMvc.perform(put(path).header("Authorization", mine))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.blocked").value(true));
        mockMvc.perform(get("/api/v1/members/" + me + "/block").header("Authorization", others))
                .andExpect(jsonPath("$.data.blocked").value(false));
        mockMvc.perform(get("/api/v1/members/me/blocks").header("Authorization", mine))
                .andExpect(jsonPath("$.data.items[0].id").value(other));
        mockMvc.perform(put("/api/v1/members/" + me + "/follow").header("Authorization", others))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.resultCode").value("403-06"));
        mockMvc.perform(delete(path).header("Authorization", mine))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.blocked").value(false));
    }

    private void requestWithdrawal(Long memberId, int daysAgo) {
        jdbc.update("update member set withdrawal_requested_at = ?, withdrawal_id = 'w' where id = ?",
                LocalDateTime.now().minusDays(daysAgo), memberId);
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
        String name = "b" + System.nanoTime();
        return members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(name.length() - 12)))
                .getId();
    }
}
