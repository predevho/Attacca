package com.back.global.storage;

import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.adapter.FileStorage;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 올리기를 마친 파일을 도메인에 붙이고 떼어 낸다. 올리는 일은 {@code UploadService}가 맡는다.
 * 도메인 서비스는 {@link FileStorage}가 아니라 이 클래스를 사용한다.
 */
@Service
@RequiredArgsConstructor
public class FileService {

    private static final int MAX_ATTACHMENT_COUNT = 5;

    private final FileStorage fileStorage;
    private final FileMetadataRepository fileMetadataRepository;

    /**
     * 작성자가 선택한 임시 첨부를 검증한 뒤 귀속 상태로 전환한다.
     * 관계 엔티티 생성은 호출 도메인이 담당해 global-storage가 feed/recruitment를 알 필요가 없다.
     *
     * <p>파일 행을 잠가 만료 첨부 정리나 다른 글의 귀속과 겹치지 않게 한다.
     *
     * @param existingCount 글에 이미 붙어 있는 첨부 수. 합쳐서 최대 개수를 넘으면 거절한다.
     */
    @Transactional
    public List<FileMetadata> claimTemporaryFiles(List<Long> attachmentIds, Long uploaderId,
            int existingCount) {
        List<Long> ids = attachmentIds == null ? List.of() : attachmentIds;
        if (ids.stream().anyMatch(Objects::isNull) || new HashSet<>(ids).size() != ids.size()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        if (existingCount + ids.size() > MAX_ATTACHMENT_COUNT) {
            throw new BusinessException(ErrorCode.ATTACHMENT_LIMIT_EXCEEDED);
        }

        Map<Long, FileMetadata> filesById = new HashMap<>();
        for (FileMetadata metadata : fileMetadataRepository.findAllByIdForUpdate(ids)) {
            filesById.put(metadata.getId(), metadata);
        }
        if (filesById.size() != ids.size()) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }

        List<FileMetadata> files = ids.stream().map(filesById::get).toList();
        files.forEach(file -> requireUsable(file, uploaderId));
        files.forEach(FileMetadata::attach);
        return files;
    }

    /**
     * 프로필 사진, 포스터, 공지 커버처럼 하나만 두는 이미지를 새로 올린 것으로 바꾼다.
     *
     * <p>옛 파일은 지울 것으로 표시만 한다. 바로 지우면 이 변경의 커밋이 실패했을 때 옛 이미지까지 잃는다.
     * 응답을 받지 못한 화면이 같은 요청을 다시 보내면 이미 바뀐 결과를 그대로 돌려준다.
     *
     * @param currentKey 지금 쓰는 이미지. 없으면 null
     * @return 새 이미지의 key
     */
    @Transactional
    public String replaceImage(Long uploadId, Long uploaderId, String currentKey) {
        FileMetadata file = fileMetadataRepository.findByIdForUpdate(uploadId)
                .orElseThrow(() -> new BusinessException(ErrorCode.FILE_NOT_FOUND));
        if (file.getStorageKey().equals(currentKey)) {
            return currentKey;
        }
        requireUsable(file, uploaderId);
        if (!file.isImage()) {
            throw new BusinessException(ErrorCode.INVALID_FILE, "이미지 파일만 사용할 수 있습니다.");
        }
        file.attach();
        if (currentKey != null) {
            deleteLater(currentKey);
        }
        return file.getStorageKey();
    }

    private static void requireUsable(FileMetadata file, Long uploaderId) {
        if (!Objects.equals(file.getUploaderId(), uploaderId)) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_OWNED);
        }
        if (!file.isTemporary()) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_TEMPORARY);
        }
    }

    /**
     * 호출한 쪽의 변경과 함께 커밋되도록 지울 파일로 표시만 한다. 실제 파일은 매시간 도는
     * {@code TemporaryAttachmentCleanupScheduler}가 지우고, 실패하면 다음 시간에 다시 한다.
     */
    @Transactional
    public void deleteLater(String storageKey) {
        fileMetadataRepository.findByStorageKey(storageKey).ifPresent(FileMetadata::markDeleting);
    }

    public String getUrl(String storageKey) {
        return fileStorage.getUrl(storageKey);
    }
}
