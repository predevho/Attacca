package com.back.global.storage.metadata;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FileMetadataRepository extends JpaRepository<FileMetadata, Long> {

    Optional<FileMetadata> findByStorageKey(String storageKey);

    /** 한 회원의 업로드 시작을 트랜잭션이 끝날 때까지 한 줄로 세운다. */
    @Query(value = "select 1 from pg_advisory_xact_lock(hashtextextended('upload:' || :memberId, 0))",
            nativeQuery = true)
    Integer lockUploadsOf(@Param("memberId") Long memberId);

    @Query("select count(f) from FileMetadata f where f.uploaderId = :memberId "
            + "and f.state in (AttachmentState.UPLOADING, AttachmentState.TEMPORARY)")
    long countUnused(@Param("memberId") Long memberId);

    /**
     * 올리다 말았거나 글에 붙지 않은 채 만료된 파일과, 지우기로 표시한 파일의 id.
     * 삭제 직전에 잠금과 함께 최신 상태를 다시 읽도록 엔티티가 아니라 id만 읽는다.
     */
    @Query("select f.id from FileMetadata f where "
            + "(f.state = AttachmentState.DELETING and f.createdAt < :settledBefore) or (f.state in (AttachmentState.UPLOADING, AttachmentState.TEMPORARY) and f.createdAt < :unusedBefore) "
            + "order by f.id")
    List<Long> findCleanupTargetIds(@Param("unusedBefore") LocalDateTime unusedBefore,
            @Param("settledBefore") LocalDateTime settledBefore);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileMetadata f where f.id = :id")
    Optional<FileMetadata> findByIdForUpdate(@Param("id") Long id);

    /** 이미 지워졌어도 오류를 내지 않고 0을 돌려준다. */
    @Modifying
    @Query("delete from FileMetadata f where f.id = :id")
    int deleteRow(@Param("id") Long id);

    /** 여러 요청이 같은 파일들을 잠가도 교착되지 않도록 항상 id 순서로 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FileMetadata f where f.id in :ids order by f.id")
    List<FileMetadata> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);
}
