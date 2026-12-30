package com.back.global.storage.cleanup;

import com.back.global.storage.adapter.FileStorage;
import com.back.global.storage.metadata.AttachmentState;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import com.back.global.storage.upload.UploadService;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 올리다 말았거나 글에 붙지 않은 채 만료된 파일과, 지우기로 표시한 파일({@code FileService.deleteLater})을 지운다.
 *
 * <ol>
 *   <li>행을 잠그고 아직 임시 상태인지 다시 확인한 뒤 {@code DELETING}으로 바꿔 커밋한다.
 *       글에 붙이는 쪽({@code FileService.claimTemporaryFiles})도 같은 행을 잠그므로
 *       둘 중 하나만 성공한다.</li>
 *   <li>저장소의 파일을 지운다.</li>
 *   <li>메타데이터를 지운다.</li>
 * </ol>
 *
 * <p>파일 삭제는 롤백할 수 없다. 상태를 먼저 커밋해 두면 2나 3이 실패해도 실물 없는 파일이
 * 글에 붙지 않고, 다음 실행에서 이어서 지운다.
 */
@Component
@Slf4j
public class TemporaryAttachmentCleaner {

    /**
     * 만든 지 이만큼 지나야 지운다. 업로드 확인은 한 시간까지만 받으므로, 늦게 끝난 확인이 지운 파일을 다시 공개할 수 없다.
     */
    static final Duration UPLOAD_SETTLED = UploadService.COMPLETE_WITHIN.plusHours(1);

    private final FileStorage fileStorage;
    private final FileMetadataRepository fileMetadataRepository;
    private final TransactionTemplate transactionTemplate;
    private final Counter failed;

    public TemporaryAttachmentCleaner(FileStorage fileStorage,
            FileMetadataRepository fileMetadataRepository,
            PlatformTransactionManager transactionManager, MeterRegistry meters) {
        this.fileStorage = fileStorage;
        this.fileMetadataRepository = fileMetadataRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.failed = Counter.builder("storage.cleanup.failed").description("정리하지 못한 파일").register(meters);
        // 단계마다 실제로 커밋돼야 하므로 바깥 트랜잭션에 합류하지 않는다.
        this.transactionTemplate.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 파일별로 실패를 격리한다. 실패한 파일은 다음 실행에서 다시 시도한다.
     *
     * @param unusedBefore 이보다 먼저 만들었고 글에 붙지 않은 파일을 지운다
     * @param settledBefore 지우기로 표시한 파일도 이보다 먼저 만든 것만 지운다
     */
    public int deleteExpired(LocalDateTime unusedBefore, LocalDateTime settledBefore) {
        int deletedCount = 0;
        for (Long id : fileMetadataRepository.findCleanupTargetIds(unusedBefore, settledBefore)) {
            try {
                if (delete(id)) {
                    deletedCount++;
                }
            } catch (RuntimeException e) {
                failed.increment();
                log.warn("파일 정리에 실패했습니다. fileMetadataId={}", id, e);
            }
        }
        return deletedCount;
    }

    private boolean delete(Long id) {
        String storageKey = transactionTemplate.execute(status -> markDeleting(id));
        if (storageKey == null) {
            return false;
        }
        fileStorage.delete(storageKey);
        // 다른 서버가 같은 파일을 먼저 지웠으면 0이다.
        return Integer.valueOf(1).equals(
                transactionTemplate.execute(status -> fileMetadataRepository.deleteRow(id)));
    }

    /** 지울 파일의 key를 돌려준다. 그사이 글에 붙었거나 이미 지워졌으면 null이다. */
    private String markDeleting(Long id) {
        FileMetadata metadata = fileMetadataRepository.findByIdForUpdate(id).orElse(null);
        if (metadata == null || metadata.getState() == AttachmentState.ATTACHED) {
            return null;
        }
        metadata.markDeleting();
        return metadata.getStorageKey();
    }
}
