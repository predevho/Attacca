package com.back.global.storage.upload;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.adapter.FileStorage;
import com.back.global.storage.adapter.UploadedFile;
import com.back.global.storage.metadata.AttachmentState;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 브라우저가 저장소에 직접 올리는 파일의 시작과 끝을 맡는다.
 *
 * <ol>
 *   <li>{@link #start}: 형식과 크기를 확인하고 {@code UPLOADING} 행을 남긴 뒤 올릴 주소를 준다.
 *       행이 먼저 있어야 올리다 만 파일도 정리할 수 있다.</li>
 *   <li>브라우저가 그 주소로 파일을 올린다.</li>
 *   <li>{@link #complete}: 실제로 올라온 파일을 확인해 공개하고 {@code TEMPORARY}로 바꾼다. 이때부터 글에 붙일 수 있다.</li>
 * </ol>
 */
@Service
public class UploadService {

    public static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    /** 한 회원이 올려만 두고 쓰지 않은 파일의 최대 개수. 하루가 지나면 정리되어 다시 올릴 수 있다. */
    static final int MAX_UNUSED = 50;
    /** 정리 작업은 이보다 늦게 지운다({@code TemporaryAttachmentCleaner.UPLOAD_SETTLED}). 지운 파일이 다시 공개되지 않는다. */
    public static final Duration COMPLETE_WITHIN = Duration.ofHours(1);

    private final FileStorage storage;
    private final FileMetadataRepository files;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public UploadService(FileStorage storage, FileMetadataRepository files,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.storage = storage;
        this.files = files;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Transactional
    public UploadResponse start(Long memberId, UploadRequest request) {
        FileType type = FileType.of(request.contentType(), request.name())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ATTACHMENT_TYPE));
        if (request.size() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_FILE);
        }
        if (request.size() > MAX_SIZE_BYTES) {
            throw new BusinessException(ErrorCode.ATTACHMENT_TOO_LARGE);
        }
        files.lockUploadsOf(memberId); // 동시에 요청해 개수 제한을 넘기지 못하게 한다
        if (files.countUnused(memberId) >= MAX_UNUSED) {
            throw new BusinessException(ErrorCode.TOO_MANY_UPLOADS);
        }
        FileMetadata file = files.save(FileMetadata.createUploading(newKey(type), request.name(),
                type.contentType(), request.size(), memberId));
        return UploadResponse.of(file.getId(),
                storage.issueUpload(file.getStorageKey(), file.getContentType(), file.getSize()));
    }

    /**
     * 응답을 받지 못해 다시 불러도 결과가 같다. 저장소와 통신하는 동안에는 DB 연결을 잡지 않는다.
     */
    public void complete(Long memberId, Long id) {
        FileMetadata file = files.findById(id)
                .filter(found -> memberId.equals(found.getUploaderId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.FILE_NOT_FOUND));
        if (isCompleted(file)) {
            return;
        }
        if (file.getCreatedAt().isBefore(LocalDateTime.now(clock).minus(COMPLETE_WITHIN))) {
            throw new BusinessException(ErrorCode.UPLOAD_EXPIRED);
        }
        UploadedFile uploaded = storage.findUploaded(file.getStorageKey())
                .orElseThrow(() -> new BusinessException(ErrorCode.UPLOAD_NOT_RECEIVED));
        if (uploaded.size() != file.getSize()
                || !FileType.ofStored(file.getContentType()).matches(uploaded.head())) {
            // 같은 자리에 다시 올릴 수 없으므로 되살릴 방법이 없다.
            transaction.executeWithoutResult(status -> files.findByIdForUpdate(id)
                    .filter(FileMetadata::isUploading).ifPresent(FileMetadata::markDeleting));
            throw new BusinessException(ErrorCode.INVALID_ATTACHMENT_TYPE);
        }
        storage.publish(file.getStorageKey(), file.getContentType());
        transaction.executeWithoutResult(status -> finish(id));
    }

    private void finish(Long id) {
        FileMetadata file = files.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.FILE_NOT_FOUND));
        if (!isCompleted(file)) {
            file.completeUpload();
        }
    }

    /** 이미 끝난 파일이면 true. 지우는 중이면 없는 파일로 본다. */
    private static boolean isCompleted(FileMetadata file) {
        if (file.getState() == AttachmentState.DELETING) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        return !file.isUploading();
    }

    /** {@code files/{yyyy}/{MM}/{dd}/{UUID}.{확장자}}. 원본 이름은 주소로 새어 나가지 않게 넣지 않는다. */
    private String newKey(FileType type) {
        LocalDate today = LocalDate.now(clock);
        return "files/%04d/%02d/%02d/%s.%s".formatted(today.getYear(), today.getMonthValue(),
                today.getDayOfMonth(), UUID.randomUUID(), type.extension());
    }
}
