package com.back.domain.recruitment.service;

import com.back.support.FakeFileStorage;
import com.back.support.TestFiles;
import com.back.global.config.JpaAuditingConfig;
import org.springframework.context.annotation.Import;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import com.back.domain.recruitment.dto.response.RegionResponse;
import com.back.domain.recruitment.dto.RecruitmentSearch;
import com.back.domain.recruitment.repository.RegionRepository;
import com.back.domain.recruitment.entity.PayType;
import static com.back.support.TestRecruitment.SEOCHO;
import com.back.domain.recruitment.dto.response.RecruitmentPartResponse;
import static com.back.support.TestRecruitment.partRequests;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.recruitment.dto.request.RecruitmentPostingRequest;
import com.back.domain.recruitment.dto.response.RecruitmentPostingResponse;
import com.back.domain.recruitment.dto.RecruitmentScope;
import com.back.domain.recruitment.repository.RecruitmentPostingAttachmentRepository;
import com.back.domain.recruitment.repository.RecruitmentApplicationRepository;
import com.back.domain.recruitment.repository.RecruitmentPostingRepository;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import com.back.global.storage.FileService;
import com.back.support.TestVerification;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest
@Import(JpaAuditingConfig.class)
class RecruitmentPostingServiceTest {

    @Autowired RecruitmentApplicationRepository applicationRepository;
    @Autowired RegionRepository regionRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    @Autowired RecruitmentPostingRepository postingRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired MemberProfileRepository memberProfileRepository;
    @Autowired VerificationApplicationRepository verificationApplicationRepository;
    @Autowired FileMetadataRepository fileMetadataRepository;
    @Autowired RecruitmentPostingAttachmentRepository recruitmentPostingAttachmentRepository;

    private RecruitmentPostingService service;
    private Long authorId;
    private Long otherId;

    @BeforeEach
    void setUp() {
        setUpService();
        authorId = memberRepository.save(Member.createLocal("author", "pw", "a@x.com", "작성자"))
                .getId();
        otherId = memberRepository.save(Member.createLocal("other", "pw", "o@x.com", "타인")).getId();
    }

    private void setUpService() {
        MemberQueryService memberQueryService = new MemberQueryService(memberRepository, memberProfileRepository,
                TestVerification.service(verificationApplicationRepository, memberRepository), mock(FileService.class));
        service = new RecruitmentPostingService(postingRepository, applicationRepository, memberQueryService,
                recruitmentPostingAttachmentRepository,
                new FileService(new FakeFileStorage(), fileMetadataRepository),
                new RegionCatalog(regionRepository));
    }

    private RecruitmentPostingRequest request(LocalDateTime deadline) {
        return new RecruitmentPostingRequest("첼로 구함", "설명", partRequests(2, Instrument.CELLO),
                SEOCHO, "서울", PayType.PAID, "회당 5만원", deadline);
    }

    private ErrorCode errorOf(Throwable t) {
        return ((BusinessException) t).getErrorCode();
    }

    // ---------- 수정하며 첨부 추가 ----------

    private Long temporaryFile(String name) {
        return fileMetadataRepository.save(TestFiles.temporary(
                "attachments/" + name, name, "image/png", 10L, authorId)).getId();
    }

    private RecruitmentPostingRequest attachmentRequest(List<Long> attachmentIds) {
        return new RecruitmentPostingRequest("첼로 구함", "설명", partRequests(2, Instrument.CELLO),
                SEOCHO, "서울", PayType.PAID, "회당 5만원", LocalDateTime.now().plusDays(7), attachmentIds);
    }

    private List<Integer> displayOrders(Long postingId) {
        return recruitmentPostingAttachmentRepository.findByPostingIdOrderByDisplayOrder(postingId).stream()
                .map(attachment -> attachment.getDisplayOrder()).toList();
    }

    @Test
    void 첨부가_있는_공고를_여러_번_수정해도_새_첨부가_기존_첨부_뒤에_붙는다() {
        Long a = temporaryFile("a.png");
        Long b = temporaryFile("b.png");
        Long c = temporaryFile("c.png");
        Long d = temporaryFile("d.png");
        Long postingId = service.register(authorId, attachmentRequest(List.of(b, a))).id();

        service.editPosting(authorId, postingId, attachmentRequest(List.of(d)));
        RecruitmentPostingResponse response = service.editPosting(authorId, postingId,
                attachmentRequest(List.of(c)));

        assertThat(response.attachments()).extracting(attachment -> attachment.id())
                .containsExactly(b, a, d, c);
        assertThat(displayOrders(postingId)).containsExactly(0, 1, 2, 3);
    }

    @Test
    void 첨부가_없던_공고를_수정하며_첨부하면_첫_순번부터_붙는다() {
        Long a = temporaryFile("a.png");
        Long postingId = service.register(authorId, attachmentRequest(List.of())).id();

        service.editPosting(authorId, postingId, attachmentRequest(List.of(a)));

        assertThat(displayOrders(postingId)).containsExactly(0);
    }

    @Test
    void 첨부_없이_수정하면_기존_첨부가_그대로_남는다() {
        Long a = temporaryFile("a.png");
        Long postingId = service.register(authorId, attachmentRequest(List.of(a))).id();

        assertThat(service.editPosting(authorId, postingId, attachmentRequest(null))
                .attachments()).extracting(attachment -> attachment.id()).containsExactly(a);
        assertThat(service.editPosting(authorId, postingId, attachmentRequest(List.of()))
                .attachments()).extracting(attachment -> attachment.id()).containsExactly(a);
    }

    @Test
    void 기존_첨부와_합쳐_5개까지만_붙일_수_있다() {
        Long postingId = service.register(authorId, attachmentRequest(List.of(temporaryFile("1.png"), temporaryFile("2.png"), temporaryFile("3.png")))).id();
        Long fourth = temporaryFile("4.png");
        Long fifth = temporaryFile("5.png");
        Long sixth = temporaryFile("6.png");

        assertThatThrownBy(() -> service.editPosting(authorId, postingId,
                attachmentRequest(List.of(fourth, fifth, sixth))))
                .satisfies(e -> assertThat(errorOf(e)).isEqualTo(ErrorCode.ATTACHMENT_LIMIT_EXCEEDED));
        assertThat(fileMetadataRepository.findById(fourth).orElseThrow().isTemporary())
                .as("거절된 파일은 임시 상태로 남아야 한다").isTrue();
        assertThat(displayOrders(postingId)).containsExactly(0, 1, 2);

        service.editPosting(authorId, postingId, attachmentRequest(List.of(fourth, fifth)));
        assertThat(displayOrders(postingId)).containsExactly(0, 1, 2, 3, 4);
    }

    @Test
    void 작성자가_아니면_첨부도_귀속되지_않는다() {
        Long a = temporaryFile("a.png");
        Long postingId = service.register(authorId, attachmentRequest(List.of())).id();

        assertThatThrownBy(() -> service.editPosting(otherId, postingId,
                attachmentRequest(List.of(a))))
                .satisfies(e -> assertThat(errorOf(e)).isEqualTo(ErrorCode.FORBIDDEN));

        assertThat(fileMetadataRepository.findById(a).orElseThrow().isTemporary()).isTrue();
    }

    @Test
    void 인증회원_누구나_등록할_수_있고_작성자정보가_실린다() {
        RecruitmentPostingResponse res = service.register(authorId,
                request(LocalDateTime.now().plusDays(7)));

        assertThat(res.title()).isEqualTo("첼로 구함");
        assertThat(res.author().nickname()).isEqualTo("작성자");
        assertThat(res.parts()).extracting(RecruitmentPartResponse::instrument).containsExactly(Instrument.CELLO);
        assertThat(res.closed()).isFalse();
    }

    @Test
    void 임시_첨부를_포함해_등록하면_표시순서대로_귀속하고_응답한다() {
        FileMetadata first = fileMetadataRepository.save(TestFiles.temporary(
                "attachments/first.png", "first.png", "image/png", 10L, authorId));
        FileMetadata second = fileMetadataRepository.save(TestFiles.temporary(
                "attachments/second.pdf", "second.pdf", "application/pdf", 20L, authorId));
        RecruitmentPostingRequest request = new RecruitmentPostingRequest("첨부 공고", "설명",
                partRequests(2, Instrument.CELLO), SEOCHO, "서울", PayType.PAID, "회당 5만원", LocalDateTime.now().plusDays(7),
                List.of(second.getId(), first.getId()));

        RecruitmentPostingResponse response = service.register(authorId, request);

        assertThat(response.attachments()).extracting(attachment -> attachment.id())
                .containsExactly(second.getId(), first.getId());
        assertThat(recruitmentPostingAttachmentRepository
                .findByPostingIdOrderByDisplayOrder(response.id()))
                .extracting(attachment -> attachment.getFileMetadata().getId())
                .containsExactly(second.getId(), first.getId());
    }

    @Test
    void 삭제된_공고_조회는_RECRUITMENT_NOT_FOUND() {
        RecruitmentPostingResponse created = service.register(authorId,
                request(LocalDateTime.now().plusDays(7)));
        service.deletePosting(authorId, false, created.id());

        assertThatThrownBy(() -> service.getPosting(created.id()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.RECRUITMENT_NOT_FOUND));
    }

    @Test
    void scope_OPEN은_모집중만_보인다() {
        service.register(authorId, request(LocalDateTime.now().plusDays(1)));
        RecruitmentPostingResponse closed = service.register(authorId,
                request(LocalDateTime.now().plusDays(1)));
        service.closePosting(authorId, closed.id());

        assertThat(service.getPostings(RecruitmentSearch.of(RecruitmentScope.OPEN), null, 10).items()).hasSize(1);
        assertThat(service.getPostings(RecruitmentSearch.of(RecruitmentScope.ALL), null, 10).items()).hasSize(2);
    }

    @Test
    void 작성자가_아니면_수정_마감은_FORBIDDEN() {
        RecruitmentPostingResponse created = service.register(authorId,
                request(LocalDateTime.now().plusDays(7)));

        assertThatThrownBy(() -> service.editPosting(otherId, created.id(),
                request(LocalDateTime.now().plusDays(7))))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> service.closePosting(otherId, created.id()))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void 타인_삭제는_FORBIDDEN이지만_어드민은_가능하다() {
        RecruitmentPostingResponse created = service.register(authorId,
                request(LocalDateTime.now().plusDays(7)));

        assertThatThrownBy(() -> service.deletePosting(otherId, false, created.id()))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));

        service.deletePosting(otherId, true, created.id()); // 어드민 모더레이션
        assertThat(postingRepository.findByIdAndDeletedAtIsNull(created.id())).isEmpty();
    }

    // ---------- 지역과 보수 ----------

    private RecruitmentPostingRequest in(String region) {
        return new RecruitmentPostingRequest("첼로 구함", "설명", partRequests(2, Instrument.CELLO),
                region, null, PayType.NEGOTIABLE, null, null);
    }

    @Test
    void 지역은_상위_지역까지_붙인_이름으로_보여준다() {
        assertThat(service.register(authorId, in(SEOCHO)).region())
                .isEqualTo(new RegionResponse(SEOCHO, "서울특별시 서초구"));
        assertThat(service.register(authorId, in("11")).region().name()).isEqualTo("서울특별시");
        assertThat(service.register(authorId, in("ONLINE")).region().name()).isEqualTo("온라인");
    }

    @Test
    void 없거나_폐지된_지역으로는_올릴_수_없다() {
        abolish("26110");
        for (String code : List.of("99999", "26110")) {
            assertThatThrownBy(() -> service.register(authorId, in(code)))
                    .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.REGION_NOT_AVAILABLE));
        }
    }

    @Test
    void 지역이_폐지돼도_옛_공고에는_보이고_지역을_두고_고칠_수_있다() {
        Long busan = service.register(authorId, in("26110")).id();
        Long seoul = service.register(authorId, in(SEOCHO)).id();
        abolish("26110");

        assertThat(service.editPosting(authorId, busan, in("26110")).region().name()).isEqualTo("부산광역시 중구");
        assertThatThrownBy(() -> service.editPosting(authorId, seoul, in("26110")))
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.REGION_NOT_AVAILABLE));
    }

    @Test
    void 시도로_찾으면_아래_시군구까지_시군구로_찾으면_시도_전체_공고까지_나온다() {
        Long seocho = service.register(authorId, in(SEOCHO)).id();
        Long seoul = service.register(authorId, in("11")).id();
        service.register(authorId, in("11110"));
        service.register(authorId, in("26"));
        service.register(authorId, in("NATIONWIDE"));

        assertThat(found("11")).hasSize(3);
        assertThat(found(SEOCHO)).containsExactly(seoul, seocho);
        assertThat(found("99999")).isEmpty();
    }

    @Test
    void 서버가_뜬_뒤에_더해진_지역도_보여준다() {
        jdbc.update("insert into region (code, name, parent_code, sort_order) values ('11999', '새로운구', '11', 999)");

        assertThat(service.register(authorId, in("11999")).region().name()).isEqualTo("서울특별시 새로운구");
    }

    private List<Long> found(String region) {
        return service.getPostings(new RecruitmentSearch(RecruitmentScope.ALL, null, region, null),
                null, 10).map(RecruitmentPostingResponse::id).items();
    }

    /** 지역을 폐지하고 서버를 새로 띄운 것처럼 목록을 다시 읽는다. */
    private void abolish(String code) {
        jdbc.update("update region set active = false where code = ?", code);
        entityManager.clear();
        setUpService();
    }
}
