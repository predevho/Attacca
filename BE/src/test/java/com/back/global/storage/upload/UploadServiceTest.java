package com.back.global.storage.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.global.config.JpaAuditingConfig;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.metadata.AttachmentState;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import com.back.support.FakeFileStorage;
import com.back.support.TestFiles;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 저장소와 통신하는 동안 트랜잭션이 없는 것이 중요하므로 실제로 커밋하며 확인한다. */
@DataJpaTest
@Import(JpaAuditingConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class UploadServiceTest {

    private static final Long ME = 7L;
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4, 5};

    @Autowired FileMetadataRepository files;
    @Autowired PlatformTransactionManager transactionManager;

    private final FakeFileStorage storage = new FakeFileStorage();
    private UploadService service;
    private TransactionTemplate transaction;

    @BeforeEach
    void setUp() {
        service = serviceAt(Clock.systemDefaultZone());
        transaction = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    void cleanUp() {
        files.deleteAll();
    }

    private UploadService serviceAt(Clock clock) {
        return new UploadService(storage, files, transactionManager, clock);
    }

    /** 서비스를 직접 만들어 {@code @Transactional}이 붙지 않으므로 트랜잭션을 열어 준다. */
    private UploadResponse start(Long memberId, UploadRequest request) {
        return transaction.execute(status -> service.start(memberId, request));
    }

    private UploadResponse startPng() {
        return start(ME, new UploadRequest("내 사진.png", "image/png", PNG.length));
    }

    private FileMetadata file(Long id) {
        return files.findById(id).orElseThrow();
    }

    @Test
    void 시작하면_올릴_주소를_주고_올리는_중인_파일을_남긴다() {
        UploadResponse response = startPng();

        FileMetadata file = file(response.uploadId());
        assertThat(file.getState()).isEqualTo(AttachmentState.UPLOADING);
        assertThat(file.getOriginalName()).isEqualTo("내 사진.png");
        assertThat(file.getUploaderId()).isEqualTo(ME);
        assertThat(file.getStorageKey()).matches("files/\\d{4}/\\d{2}/\\d{2}/[0-9a-f-]{36}\\.png");
        assertThat(response.url()).endsWith(file.getStorageKey());
    }

    @ParameterizedTest
    @CsvSource({"a.png,image/png,0,INVALID_FILE", "a.png,image/png,-1,INVALID_FILE",
            "a.png,image/png,10485761,ATTACHMENT_TOO_LARGE", "a.svg,image/svg+xml,10,INVALID_ATTACHMENT_TYPE"})
    void 형식이나_크기가_맞지_않으면_주소를_주지_않는다(String name, String type, long size, ErrorCode expected) {
        assertFails(() -> start(ME, new UploadRequest(name, type, size)), expected);
        assertThat(files.count()).isZero();
    }

    @Test
    void 딱_10MB는_올릴_수_있다() {
        assertThat(start(ME, new UploadRequest("a.pdf", "application/pdf", 10_485_760L)).uploadId()).isNotNull();
    }

    @Test
    void 올린_파일을_확인하면_공개하고_글에_붙일_수_있게_된다() {
        Long id = startPng().uploadId();
        String key = file(id).getStorageKey();
        storage.put(key, PNG);

        service.complete(ME, id);

        assertThat(storage.published).containsKey(key);
        assertThat(file(id).isTemporary()).isTrue();
    }

    @Test
    void 응답을_놓쳐_다시_알려도_결과가_같다() {
        Long id = startPng().uploadId();
        storage.put(file(id).getStorageKey(), PNG);
        service.complete(ME, id);
        storage.uploaded.clear();

        service.complete(ME, id);

        assertThat(file(id).isTemporary()).isTrue();
    }

    @Test
    void 글에_붙은_뒤에_늦게_온_확인이_상태를_되돌리지_않는다() {
        Long id = startPng().uploadId();
        storage.put(file(id).getStorageKey(), PNG);
        storage.beforePublish = () -> transaction.executeWithoutResult(status -> {
            FileMetadata file = files.findByIdForUpdate(id).orElseThrow();
            file.completeUpload();
            file.attach();
        });

        service.complete(ME, id);

        assertThat(file(id).getState()).isEqualTo(AttachmentState.ATTACHED);
    }

    @Test
    void 확인하는_사이_지우기로_표시한_파일은_그대로_지울_파일로_남는다() {
        Long id = startPng().uploadId();
        storage.put(file(id).getStorageKey(), PNG);
        storage.beforePublish = () -> transaction.executeWithoutResult(
                status -> files.findByIdForUpdate(id).orElseThrow().markDeleting());

        assertFails(() -> service.complete(ME, id), ErrorCode.FILE_NOT_FOUND);

        assertThat(file(id).getState()).isEqualTo(AttachmentState.DELETING);
    }

    @Test
    void 아직_올리지_않았으면_나중에_다시_확인할_수_있다() {
        Long id = startPng().uploadId();
        assertFails(() -> service.complete(ME, id), ErrorCode.UPLOAD_NOT_RECEIVED);

        storage.put(file(id).getStorageKey(), PNG);
        service.complete(ME, id);

        assertThat(file(id).isTemporary()).isTrue();
    }

    @Test
    void 내용이나_크기가_약속과_다르면_공개하지_않고_버린다() {
        Long html = startPng().uploadId();
        storage.put(file(html).getStorageKey(), "<html><body>".concat("x").getBytes());
        Long small = startPng().uploadId();
        storage.put(file(small).getStorageKey(), new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});

        for (Long id : List.of(html, small)) {
            assertFails(() -> service.complete(ME, id), ErrorCode.INVALID_ATTACHMENT_TYPE);
            assertThat(file(id).getState()).isEqualTo(AttachmentState.DELETING);
            assertFails(() -> service.complete(ME, id), ErrorCode.FILE_NOT_FOUND);
        }
        assertThat(storage.published).isEmpty();
    }

    @Test
    void 남이_올린_파일은_없는_파일로_답한다() {
        Long id = startPng().uploadId();
        storage.put(file(id).getStorageKey(), PNG);

        assertFails(() -> service.complete(8L, id), ErrorCode.FILE_NOT_FOUND);
        assertFails(() -> service.complete(ME, 999_999L), ErrorCode.FILE_NOT_FOUND);
        assertThat(storage.published).isEmpty();
    }

    @Test
    void 한_시간이_지나면_확인하지_않지만_이미_끝난_것은_그대로_답한다() {
        Long late = startPng().uploadId();
        Long done = startPng().uploadId();
        storage.put(file(late).getStorageKey(), PNG);
        storage.put(file(done).getStorageKey(), PNG);
        service.complete(ME, done);

        UploadService later = serviceAt(Clock.offset(Clock.systemDefaultZone(), Duration.ofMinutes(61)));

        assertFails(() -> later.complete(ME, late), ErrorCode.UPLOAD_EXPIRED);
        later.complete(ME, done);
    }

    @Test
    void 쓰지_않은_파일이_50개면_더_올릴_수_없고_붙인_파일과_남의_파일은_세지_않는다() {
        saveUnused(ME, 49);
        files.save(TestFiles.attached("files/attached.png", "a.png", "image/png", 1L, ME));
        files.save(TestFiles.temporaryPng("files/other.png", 8L));

        startPng();

        assertFails(this::startPng, ErrorCode.TOO_MANY_UPLOADS);
    }

    @Test
    void 동시에_시작해도_50개를_넘지_않는다() throws Exception {
        saveUnused(ME, 48);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Boolean>> starts = IntStream.range(0, 4).<Callable<Boolean>>mapToObj(i -> () -> {
                try {
                    startPng();
                    return true;
                } catch (BusinessException e) {
                    return false;
                }
            }).toList();
            int started = 0;
            for (Future<Boolean> result : executor.invokeAll(starts)) {
                started += result.get() ? 1 : 0;
            }
            assertThat(started).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }

    private void saveUnused(Long memberId, int count) {
        files.saveAll(IntStream.range(0, count)
                .mapToObj(i -> TestFiles.temporaryPng("files/unused-" + i, memberId)).toList());
    }

    private static void assertFails(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode()).isEqualTo(expected);
    }
}
