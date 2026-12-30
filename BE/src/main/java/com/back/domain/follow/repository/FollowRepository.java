package com.back.domain.follow.repository;

import com.back.domain.follow.entity.Follow;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** {@code hidden}은 목록과 수에서 뺄 회원이다. 탈퇴를 신청하고 아직 취소할 수 있는 회원들이 들어온다. */
public interface FollowRepository extends JpaRepository<Follow, Long> {

    boolean existsByFollowerIdAndFolloweeId(Long followerId, Long followeeId);

    /** 이미 있으면 아무 일도 하지 않는다. */
    @Modifying
    @Query(value = "insert into follow (follower_id, followee_id, created_at) values (:followerId, :followeeId, :now) "
            + "on conflict (follower_id, followee_id) do nothing", nativeQuery = true)
    void insertIfAbsent(@Param("followerId") Long followerId, @Param("followeeId") Long followeeId,
            @Param("now") LocalDateTime now);

    /** 없으면 아무 일도 하지 않는다. */
    @Modifying
    @Query("delete from Follow f where f.followerId = :followerId and f.followeeId = :followeeId")
    void deletePair(@Param("followerId") Long followerId, @Param("followeeId") Long followeeId);

    /**
     * 한 회원이 한 팔로우와 받은 팔로우를 모두 지운다.
     *
     * <p>서로 팔로우한 두 회원의 탈퇴가 동시에 확정될 수 있다. 늘 번호 순서로 잠가 서로 기다리며 멈추지 않는다.
     */
    @Modifying
    @Query(value = "delete from follow where id in (select id from follow "
            + "where follower_id = :memberId or followee_id = :memberId order by id for update)", nativeQuery = true)
    void deleteAllOf(@Param("memberId") Long memberId);

    @Query("select f.followeeId from Follow f where f.followerId = :memberId and f.followeeId not in :hidden")
    Set<Long> findFolloweeIds(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden);

    /** 최근에 팔로우한 순서. */
    @Query("select f from Follow f where f.followerId = :memberId and f.followeeId not in :hidden "
            + "and (:cursor is null or f.id < :cursor) order by f.id desc")
    List<Follow> findFollowing(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden,
            @Param("cursor") Long cursor, Limit limit);

    /** 최근에 팔로우받은 순서. */
    @Query("select f from Follow f where f.followeeId = :memberId and f.followerId not in :hidden "
            + "and (:cursor is null or f.id < :cursor) order by f.id desc")
    List<Follow> findFollowers(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden,
            @Param("cursor") Long cursor, Limit limit);

    @Query("select count(f) from Follow f where f.followerId = :memberId and f.followeeId not in :hidden")
    long countFollowing(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden);

    @Query("select count(f) from Follow f where f.followeeId = :memberId and f.followerId not in :hidden")
    long countFollowers(@Param("memberId") Long memberId, @Param("hidden") Collection<Long> hidden);
}
