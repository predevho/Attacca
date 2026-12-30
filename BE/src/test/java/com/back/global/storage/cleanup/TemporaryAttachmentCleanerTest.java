package com.back.global.storage.cleanup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.support.FakeFileStorage;
import com.back.support.TestFiles;
import com.back.global.config.JpaAuditingConfig;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.FileService;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** 두 트랜잭션의 경합을 실제 커밋으로 확인하므로 테스트 트랜잭션을 끄고 데이터를 직접 지운다. */
@DataJpaTest
@Import(JpaAuditingConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TemporaryAttachmentCleanerTest {

    private static final Long OWNER = 7L;
    private static final long TIMEOUT_SECONDS = 5;
    /** 상대 트랜잭션이 잠금을 기다리는지 확인하는 시간. */
    private static final long BLOCKED_MS = 300;

    @Autowired FileMetadataRepository repository;
    @Autowired PlatformTransactionManager transactionManager;

    private final FakeStorage storage = new FakeStorage();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private TransactionTemplate transaction;
    private FileService fileService;
    private TemporaryAttachmentCleaner cleaner;

    @BeforeEach
    void setUp() {
        transaction = new TransactionTemplate(transactionManager);
        fileService = new FileService(storage, repository);
        cleaner = new TemporaryAttachmentCleaner(storage, repository, transactionManager, meters);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
        repository.deleteAll();
    }

    @Test
    void 만료된_임시_첨부만_저장소와_메타데이터에서_지운다() {
        FileMetadata temporary = saveTemporary();
        FileMetadata attached = saveTemporary();
        claim(attached.getId());

        assertThat(clean(future())).isEqualTo(1);

        assertDeleted(temporary);
        assertKept(attached);
    }

    @Test
    void 지우기로_표시한_파일은_저장소_오류가_나도_다음에_다시_지운다() {
        FileMetadata photo = saveTemporary();
        claim(photo.getId());
        markForDeletion(photo);
        storage.onDelete = key -> {
            throw new IllegalStateException("저장소 오류");
        };

        assertThat(clean(LocalDateTime.now().minusHours(24))).isZero();
        assertThat(repository.findById(photo.getId())).isPresent();
        assertThat(meters.counter("storage.cleanup.failed").count()).isEqualTo(1);

        storage.onDelete = key -> { };
        assertThat(clean(LocalDateTime.now().minusHours(24))).isEqualTo(1);
        assertDeleted(photo);
    }

    private void markForDeletion(FileMetadata file) {
        transaction.executeWithoutResult(status -> fileService.deleteLater(file.getStorageKey()));
    }

    @Test
    void 올리다_만_파일도_보관기간이_지나면_지운다() {
        FileMetadata abandoned = repository.save(FileMetadata.createUploading(
                "files/" + UUID.randomUUID() + ".png", "a.png", "image/png", 1L, OWNER));

        assertThat(clean(LocalDateTime.now().minusHours(24))).isZero();
        assertThat(clean(future())).isEqualTo(1);

        assertDeleted(abandoned);
    }

    @Test
    void 보관기간이_남은_임시_첨부는_지우지_않는다() {
        FileMetadata recent = saveTemporary();

        assertThat(clean(LocalDateTime.now().minusHours(24))).isZero();

        assertKept(recent);
    }

    @Test
    void 목록을_읽은_뒤_글에_붙은_파일은_지우지_않는다() {
        FileMetadata first = saveTemporary();
        FileMetadata second = saveTemporary();
        // 첫 파일을 지우는 순간 사용자가 두 번째 파일을 글에 붙인다.
        storage.onDelete = key -> {
            if (key.equals(first.getStorageKey())) {
                await(executor.submit(() -> claim(second.getId())));
            }
        };

        assertThat(clean(future())).isEqualTo(1);

        assertDeleted(first);
        assertKept(second);
        assertThat(repository.findById(second.getId()).orElseThrow().isTemporary()).isFalse();
    }

    @Test
    void 붙이는_중이면_정리가_기다렸다가_건너뛴다() throws Exception {
        FileMetadata file = saveTemporary();
        CountDownLatch claimed = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> claiming = executor.submit(() -> transaction.executeWithoutResult(status -> {
            fileService.claimTemporaryFiles(List.of(file.getId()), OWNER, 0);
            claimed.countDown();
            awaitLatch(commit);
        }));
        awaitLatch(claimed);

        Future<Integer> cleaning = executor.submit(() -> clean(future()));
        assertBlocked(cleaning);
        commit.countDown();

        await(claiming);
        assertThat(cleaning.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isZero();
        assertKept(file);
    }

    @Test
    void 정리가_시작된_파일은_붙일_수_없다() throws Exception {
        FileMetadata file = saveTemporary();
        CountDownLatch deleting = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        storage.onDelete = key -> {
            deleting.countDown();
            awaitLatch(finish);
        };
        Future<Integer> cleaning = executor.submit(() -> clean(future()));
        awaitLatch(deleting);

        assertCannotClaim(file); // 저장소 삭제가 오래 걸려도 기다리지 않고 바로 거절한다
        finish.countDown();

        assertThat(cleaning.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isEqualTo(1);
        assertDeleted(file);
    }

    @Test
    void 파일은_지워졌는데_뒤처리가_실패해도_실물_없는_파일이_글에_붙지_않는다() {
        FileMetadata file = saveTemporary();
        storage.onDelete = key -> {
            storage.keys.remove(key);
            throw new IllegalStateException("응답 시간 초과");
        };

        assertThat(clean(future())).isZero();
        assertCannotClaim(file);

        storage.onDelete = key -> { };
        assertThat(clean(LocalDateTime.now().minusHours(24)))
                .as("삭제가 시작된 파일은 보관기간과 관계없이 마저 지운다").isEqualTo(1);
        assertDeleted(file);
    }

    @Test
    void 바깥_트랜잭션이_롤백돼도_지운_파일의_정보가_되살아나지_않는다() {
        FileMetadata file = saveTemporary();

        transaction.executeWithoutResult(status -> {
            clean(future());
            status.setRollbackOnly();
        });

        assertDeleted(file);
    }

    @Test
    void 붙이기가_롤백된_파일은_다시_정리_대상이다() {
        FileMetadata file = saveTemporary();
        transaction.executeWithoutResult(status -> {
            fileService.claimTemporaryFiles(List.of(file.getId()), OWNER, 0);
            status.setRollbackOnly();
        });

        assertThat(clean(future())).isEqualTo(1);

        assertDeleted(file);
    }

    @Test
    void 파일_삭제가_실패하면_그_파일만_남기고_다음_실행에서_다시_지운다() {
        FileMetadata broken = saveTemporary();
        FileMetadata healthy = saveTemporary();
        storage.onDelete = key -> {
            if (key.equals(broken.getStorageKey())) {
                throw new IllegalStateException("저장소 장애");
            }
        };

        assertThat(clean(future())).isEqualTo(1);
        assertKept(broken);
        assertCannotClaim(broken);
        assertDeleted(healthy);

        storage.onDelete = key -> { };
        assertThat(clean(future())).isEqualTo(1);
        assertDeleted(broken);
    }

    @Test
    void 두_서버가_함께_정리해도_오류_없이_모두_지운다() {
        List<FileMetadata> expired = IntStream.range(0, 20).mapToObj(i -> saveTemporary()).toList();

        Future<Integer> other = executor.submit(() -> clean(future()));
        clean(future());
        await(other);

        expired.forEach(this::assertDeleted);
        assertThat(meters.counter("storage.cleanup.failed").count()).isZero();
    }

    @Test
    void 물리_파일이_이미_없어도_메타데이터를_정리한다() {
        FileMetadata file = saveTemporary();
        storage.keys.clear();

        assertThat(clean(future())).isEqualTo(1);

        assertDeleted(file);
    }

    @Test
    void 지우기로_표시했어도_업로드_확인이_끝날_수_있는_동안은_지우지_않는다() {
        FileMetadata photo = saveTemporary();
        markForDeletion(photo);

        assertThat(cleaner.deleteExpired(future(), LocalDateTime.now().minusHours(2))).isZero();
        assertKept(photo);

        assertThat(cleaner.deleteExpired(LocalDateTime.now().minusHours(24), future())).isEqualTo(1);
        assertDeleted(photo);
    }

    // ---------- 도우미 ----------

    /** 업로드 확인을 더는 받지 않는 파일들로 보고 정리한다. */
    private int clean(LocalDateTime unusedBefore) {
        return cleaner.deleteExpired(unusedBefore, future());
    }

    private FileMetadata saveTemporary() {
        String key = "attachments/" + UUID.randomUUID() + ".png";
        storage.keys.add(key);
        return repository.save(TestFiles.temporary(key, "a.png", "image/png", 1L, OWNER));
    }

    private void claim(Long id) {
        transaction.executeWithoutResult(
                status -> fileService.claimTemporaryFiles(List.of(id), OWNER, 0));
    }

    private void assertCannotClaim(FileMetadata file) {
        assertThatThrownBy(() -> claim(file.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ATTACHMENT_NOT_TEMPORARY);
    }

    private static LocalDateTime future() {
        return LocalDateTime.now().plusMinutes(1);
    }

    private void assertDeleted(FileMetadata file) {
        assertThat(repository.findById(file.getId())).isEmpty();
        assertThat(storage.keys).doesNotContain(file.getStorageKey());
    }

    private void assertKept(FileMetadata file) {
        assertThat(repository.findById(file.getId())).isPresent();
        assertThat(storage.keys).contains(file.getStorageKey());
    }

    private static void assertBlocked(Future<?> future) {
        assertThatThrownBy(() -> future.get(BLOCKED_MS, TimeUnit.MILLISECONDS))
                .as("상대 트랜잭션이 끝날 때까지 기다려야 한다")
                .isInstanceOf(TimeoutException.class);
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            assertThat(latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(Future<?> future) {
        try {
            future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 지우는 순간에 끼어들 수 있는 저장소. */
    private static class FakeStorage extends FakeFileStorage {

        final Set<String> keys = ConcurrentHashMap.newKeySet();
        volatile Consumer<String> onDelete = key -> { };

        @Override
        public void delete(String key) {
            onDelete.accept(key);
            keys.remove(key);
        }
    }
}
