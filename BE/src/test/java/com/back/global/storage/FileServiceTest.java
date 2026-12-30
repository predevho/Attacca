package com.back.global.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import com.back.support.FakeFileStorage;
import com.back.support.TestFiles;
import com.back.global.config.JpaAuditingConfig;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.metadata.AttachmentState;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

// 저장소만 가짜로 두고 메타데이터는 실제 DB로 확인한다.
@DataJpaTest
@Import(JpaAuditingConfig.class)
class FileServiceTest {

    @Autowired
    private FileMetadataRepository fileMetadataRepository;

    private FileService fileService;

    @BeforeEach
    void setUp() {
        fileService = new FileService(new FakeFileStorage(), fileMetadataRepository);
    }

    @Test
    void 이미지를_바꾸면_새_파일을_붙이고_옛_파일은_지울_것으로_표시만_한다() {
        String first = fileService.replaceImage(uploaded(7L), 7L, null);

        String second = fileService.replaceImage(uploaded(7L), 7L, first);

        assertThat(second).isNotEqualTo(first);
        assertThat(stateOf(second)).isEqualTo(AttachmentState.ATTACHED);
        assertThat(stateOf(first)).isEqualTo(AttachmentState.DELETING);
    }

    @Test
    void 응답을_놓쳐_같은_이미지를_다시_붙여도_결과가_같다() {
        Long upload = uploaded(7L);
        String key = fileService.replaceImage(upload, 7L, null);

        assertThat(fileService.replaceImage(upload, 7L, key)).isEqualTo(key);

        assertThat(stateOf(key)).isEqualTo(AttachmentState.ATTACHED);
    }

    @Test
    void 남의_파일이나_이미지가_아닌_파일이나_이미_쓴_파일로는_바꿀_수_없다() {
        Long used = uploaded(7L);
        fileService.replaceImage(used, 7L, null);
        Long pdf = save(TestFiles.temporary("files/a.pdf", "a.pdf", "application/pdf", 10L, 7L));
        Long uploading = save(FileMetadata.createUploading("files/b.png", "b.png", "image/png", 10L, 7L));

        assertRejected(uploaded(8L), ErrorCode.ATTACHMENT_NOT_OWNED);
        assertRejected(pdf, ErrorCode.INVALID_FILE);
        assertRejected(used, ErrorCode.ATTACHMENT_NOT_TEMPORARY);
        assertRejected(uploading, ErrorCode.ATTACHMENT_NOT_TEMPORARY);
        assertRejected(999_999L, ErrorCode.FILE_NOT_FOUND);
    }

    private void assertRejected(Long uploadId, ErrorCode expected) {
        assertThatThrownBy(() -> fileService.replaceImage(uploadId, 7L, null))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(expected);
    }

    private AttachmentState stateOf(String key) {
        return fileMetadataRepository.findByStorageKey(key).orElseThrow().getState();
    }

    private Long uploaded(Long uploaderId) {
        return save(TestFiles.temporaryPng("files/" + UUID.randomUUID() + ".png", uploaderId));
    }

    private Long save(FileMetadata file) {
        return fileMetadataRepository.save(file).getId();
    }

    @Test
    void 본인이_올린_임시_첨부만_귀속할_수_있다() {
        Long stored = uploaded(7L);

        List<FileMetadata> claimed = fileService.claimTemporaryFiles(List.of(stored), 7L, 0);

        assertThat(claimed).singleElement()
                .satisfies(meta -> assertThat(meta.getState()).isEqualTo(AttachmentState.ATTACHED));
    }

    @Test
    void 다른_사용자의_임시_첨부는_귀속할_수_없다() {
        Long stored = uploaded(7L);

        assertThatThrownBy(() -> fileService.claimTemporaryFiles(List.of(stored), 8L, 0))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ATTACHMENT_NOT_OWNED);
    }

    @Test
    void 임시_첨부는_최대_5개까지만_귀속할_수_있다() {
        List<Long> fileIds = java.util.stream.IntStream.range(0, 6)
                .mapToObj(index -> fileMetadataRepository.save(TestFiles.temporary(
                        "feed/2026/09/22/" + index + ".png", index + ".png", "image/png", 10L, 7L)))
                .map(FileMetadata::getId)
                .toList();

        assertThatThrownBy(() -> fileService.claimTemporaryFiles(fileIds, 7L, 0))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ATTACHMENT_LIMIT_EXCEEDED);
    }

    @Test
    void 이미_붙은_첨부와_합쳐_5개를_넘으면_거절하고_딱_5개는_허용한다() {
        List<Long> two = List.of(uploaded(7L),
                uploaded(7L));

        assertThatThrownBy(() -> fileService.claimTemporaryFiles(two, 7L, 4))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ATTACHMENT_LIMIT_EXCEEDED);
        assertThat(fileService.claimTemporaryFiles(two, 7L, 3)).hasSize(2);
    }

    @Test
    void 첨부_목록에_null이나_중복이_있으면_잘못된_입력으로_거절한다() {
        Long id = uploaded(7L);

        for (List<Long> ids : List.of(Arrays.asList(id, null), List.of(id, id))) {
            assertThatThrownBy(() -> fileService.claimTemporaryFiles(ids, 7L, 0))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getErrorCode())
                    .isEqualTo(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    @Test
    void 여러_첨부를_귀속하면_요청한_순서대로_돌려준다() {
        Long first = uploaded(7L);
        Long second = uploaded(7L);
        Long third = uploaded(7L);

        assertThat(fileService.claimTemporaryFiles(List.of(third, first, second), 7L, 0))
                .extracting(FileMetadata::getId).containsExactly(third, first, second);
    }

    @Test
    void 하나라도_귀속할_수_없으면_나머지도_임시_상태로_남는다() {
        Long mine = uploaded(7L);
        Long others = uploaded(8L);

        assertThatThrownBy(() -> fileService.claimTemporaryFiles(List.of(mine, others), 7L, 0))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> fileService.claimTemporaryFiles(List.of(mine, 999_999L), 7L, 0))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.FILE_NOT_FOUND);

        assertThat(fileMetadataRepository.findById(mine).orElseThrow().isTemporary()).isTrue();
    }
}
