package com.back.domain.feed.repository;

import com.back.domain.feed.entity.PostLike;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostLikeRepository extends JpaRepository<PostLike, Long> {

    /**
     * 좋아요를 남긴다. 이미 있으면 아무 일도 하지 않는다.
     *
     * <p>저장에 실패한 뒤 예외를 무시하는 방법은 쓸 수 없다. PostgreSQL은 제약 위반이 난 트랜잭션을 더 쓰지 못하게 한다.
     * JPA를 거치지 않으므로 시각을 직접 넣는다.
     */
    @Modifying
    @Query(value = "insert into feed_post_like (member_id, post_id, created_at, updated_at) "
            + "values (:memberId, :postId, :now, :now) on conflict (member_id, post_id) do nothing",
            nativeQuery = true)
    void insertIfAbsent(@Param("memberId") Long memberId, @Param("postId") Long postId,
            @Param("now") LocalDateTime now);

    /** 없으면 아무 일도 하지 않는다. 읽고 지우지 않고 한 번에 지워 동시에 취소해도 실패하지 않는다. */
    @Modifying
    @Query("delete from PostLike l where l.memberId = :memberId and l.postId = :postId")
    void deleteByMemberIdAndPostId(@Param("memberId") Long memberId, @Param("postId") Long postId);

    @Query("select pl.postId as id, count(pl) as count from PostLike pl "
            + "where pl.postId in :ids group by pl.postId")
    List<IdCount> countByPostIds(@Param("ids") Collection<Long> ids);

    /** 좋아요가 하나도 없는 대상은 결과에 없다. */
    @Query("select new com.back.domain.feed.repository.LikeSummary(pl.postId, count(pl), "
            + "sum(case when pl.memberId = :memberId then 1L else 0L end)) "
            + "from PostLike pl where pl.postId in :ids group by pl.postId")
    List<LikeSummary> summarize(@Param("memberId") Long memberId, @Param("ids") Collection<Long> ids);
}
