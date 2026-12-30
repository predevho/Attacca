package com.back.domain.notification.repository;

import com.back.domain.notification.entity.Notification;
import com.back.domain.notification.entity.NotificationType;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("""
            select n from Notification n
            where n.recipientId = :recipientId
              and n.createdAt <= :before and (n.createdAt < :before or n.id < :beforeId)
            order by n.createdAt desc, n.id desc""")
    List<Notification> findByRecipient(@Param("recipientId") Long recipientId,
            @Param("before") LocalDateTime before, @Param("beforeId") Long beforeId, Limit limit);

    long countByRecipientIdAndReadAtIsNull(Long recipientId);

    boolean existsByTypeAndSourceId(NotificationType type, Long sourceId);

    boolean existsByTypeAndTargetIdAndIdGreaterThan(NotificationType type, Long targetId, Long id);

    /** 처음 읽은 시각을 지킨다. 남의 알림이면 아무 일도 하지 않는다. */
    @Modifying
    @Query("update Notification n set n.readAt = :now where n.id = :id and n.recipientId = :recipientId and n.readAt is null")
    void markRead(@Param("recipientId") Long recipientId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.recipientId = :recipientId and n.id <= :upToId and n.readAt is null")
    void markReadUpTo(@Param("recipientId") Long recipientId, @Param("upToId") Long upToId,
            @Param("now") LocalDateTime now);

    @Modifying
    @Query("delete from Notification n where n.recipientId = :recipientId")
    void deleteByRecipient(@Param("recipientId") Long recipientId);

    @Modifying
    @Query("delete from Notification n where n.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") LocalDateTime cutoff);
}
