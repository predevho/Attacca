package com.back.domain.recruitment.service;

import com.back.support.TestFiles;
import com.back.domain.recruitment.entity.PayType;
import static com.back.support.TestRecruitment.SEOCHO;
import static com.back.support.TestRecruitment.partRequests;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.repository.RecruitmentPostingAttachmentRepository;
import com.back.domain.recruitment.repository.RecruitmentPostingRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 같은 공고를 동시에 수정하며 첨부를 추가하는 경합 테스트.
 * 두 트랜잭션이 실제로 커밋해야 하므로 테스트 트랜잭션을 쓰지 않고 만든 데이터를 직접 지운다.
 *
 * <p>본문은 그대로 두고 첨부만 추가한다. 본문이 바뀌면 UPDATE가 행을 잠가 버려
 * 명시적 잠금이 없어도 통과하기 때문이다.
 */
@SpringBootTest
@ActiveProfiles("test")
class RecruitmentPostingAttachmentConcurrencyTest {

    private static final LocalDateTime DEADLINE =
            LocalDate.now().plusDays(7).atTime(19, 30);
    private static final long TIMEOUT_SECONDS = 5;
    /** 뒤 요청이 잠금을 기다리는지 확인하는 시간. */
    private static final long BLOCKED_MS = 300;

    @Autowired RecruitmentPostingService service;
    @Autowired RecruitmentPostingRepository repository;
    @Autowired RecruitmentPostingAttachmentRepository attachmentRepository;
    @Autowired FileMetadataRepository fileRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired TransactionTemplate transaction;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private Long authorId;
    private Long targetId;
    private List<Long> fileIds;

    @BeforeEach
    void setUp() {
        String id = "att" + UUID.randomUUID().toString().substring(0, 8);
        authorId = memberRepository.save(Member.createLocal(id, "pw", id + "@x.com", id)).getId();
        fileIds = IntStream.range(0, 6).mapToObj(index -> fileRepository.save(
                TestFiles.temporary("attachments/" + UUID.randomUUID(), index + ".png",
                        "image/png", 1L, authorId)).getId()).toList();
        targetId = service.register(authorId, request(List.of(fileIds.get(0)))).id();
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
        attachmentRepository.deleteAll(attachmentRepository.findByPostingIdOrderByDisplayOrder(targetId));
        repository.deleteById(targetId);
        fileRepository.deleteAllById(fileIds);
        memberRepository.deleteById(authorId);
    }

    @Test
    void 동시에_첨부를_추가해도_둘_다_순서대로_붙는다() throws Exception {
        Future<?> second = editWhileFirstIsOpen(List.of(fileIds.get(1)), List.of(fileIds.get(2)));

        second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(attachedFileIds()).containsExactly(fileIds.get(0), fileIds.get(1), fileIds.get(2));
    }

    @Test
    void 동시에_추가해도_합쳐서_5개를_넘지_못한다() throws Exception {
        Future<?> second = editWhileFirstIsOpen(fileIds.subList(1, 4), fileIds.subList(4, 6));

        assertThatThrownBy(() -> second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .satisfies(e -> assertThat(((BusinessException) e.getCause()).getErrorCode())
                        .isEqualTo(ErrorCode.ATTACHMENT_LIMIT_EXCEEDED));

        assertThat(attachedFileIds()).containsExactlyElementsOf(fileIds.subList(0, 4));
        assertThat(fileRepository.findAllById(fileIds.subList(4, 6)))
                .as("거절된 요청의 파일은 임시 상태로 돌아가야 한다")
                .allMatch(FileMetadata::isTemporary);
    }

    @Test
    void 같은_요청이_두_번_와도_파일은_한_번만_붙는다() throws Exception {
        List<Long> same = List.of(fileIds.get(1));
        Future<?> second = editWhileFirstIsOpen(same, same);

        assertThatThrownBy(() -> second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .satisfies(e -> assertThat(((BusinessException) e.getCause()).getErrorCode())
                        .isEqualTo(ErrorCode.ATTACHMENT_NOT_TEMPORARY));

        assertThat(attachedFileIds()).containsExactly(fileIds.get(0), fileIds.get(1));
    }

    /** 첫 수정이 커밋하기 전에 두 번째 수정을 시작하고, 기다리는 것을 확인한 뒤 첫 수정을 커밋한다. */
    private Future<?> editWhileFirstIsOpen(List<Long> firstFiles, List<Long> secondFiles)
            throws Exception {
        CountDownLatch edited = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> first = executor.submit(() -> transaction.executeWithoutResult(status -> {
            edit(firstFiles);
            edited.countDown();
            awaitLatch(commit);
        }));
        awaitLatch(edited);
        Future<?> second = executor.submit(() -> edit(secondFiles));
        assertThatThrownBy(() -> second.get(BLOCKED_MS, TimeUnit.MILLISECONDS))
                .as("앞 수정이 끝날 때까지 기다려야 한다")
                .isInstanceOf(TimeoutException.class);
        commit.countDown();
        first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return second;
    }

    private void edit(List<Long> files) {
        service.editPosting(authorId, targetId, request(files));
    }

    private static RecruitmentPostingRequest request(List<Long> files) {
        return new RecruitmentPostingRequest("첼로 구함", "설명", partRequests(2, Instrument.CELLO),
                SEOCHO, "서울", PayType.PAID, "회당 5만원", DEADLINE, files);
    }

    private List<Long> attachedFileIds() {
        return attachmentRepository.findByPostingIdOrderByDisplayOrder(targetId).stream()
                .map(attachment -> attachment.getFileMetadata().getId()).toList();
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            assertThat(latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
