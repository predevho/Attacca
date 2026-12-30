package com.back.domain.feed.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.mock;

import com.back.support.FakeFileStorage;
import com.back.support.TestFiles;
import com.back.domain.feed.dto.request.CreatePostRequest;
import com.back.domain.feed.dto.request.FeedScope;
import com.back.domain.follow.service.FollowService;
import com.back.global.common.CursorPage;
import com.back.domain.feed.dto.response.PostResponse;
import com.back.domain.feed.dto.request.UpdatePostRequest;
import com.back.domain.feed.repository.FeedPostAttachmentRepository;
import com.back.domain.feed.entity.PostLike;
import com.back.domain.feed.repository.CommentRepository;
import com.back.domain.feed.repository.PostLikeRepository;
import com.back.domain.feed.repository.PostRepository;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberProfileRepository;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberQueryService;
import com.back.domain.verifiedperformer.repository.VerificationApplicationRepository;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.global.config.JpaAuditingConfig;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import com.back.global.storage.FileService;
import com.back.support.TestVerification;
import jakarta.persistence.EntityManager;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(JpaAuditingConfig.class)
class FeedPostServiceTest {

    @Autowired EntityManager entityManager;
    @Autowired PostRepository postRepository;
    @Autowired PostLikeRepository postLikeRepository;
    @Autowired CommentRepository commentRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired MemberProfileRepository memberProfileRepository;
    @Autowired VerificationApplicationRepository verificationApplicationRepository;
    @Autowired FileMetadataRepository fileMetadataRepository;
    @Autowired FeedPostAttachmentRepository feedPostAttachmentRepository;

    private FeedPostService service;
    private Long authorId;

    @BeforeEach
    void setUp() {
        VerifiedPerformerService vps = TestVerification.service(verificationApplicationRepository, memberRepository);
        MemberQueryService memberQueryService = new MemberQueryService(memberRepository, memberProfileRepository,
                vps, mock(FileService.class));
        service = new FeedPostService(postRepository, postLikeRepository, commentRepository,
                memberQueryService, mock(FollowService.class), feedPostAttachmentRepository,
                new FileService(new FakeFileStorage(), fileMetadataRepository));
        Member author = memberRepository.save(Member.createLocal("w", "pw", "w@x.com", "글쓴이"));
        authorId = author.getId();
    }

    private ErrorCode errorOf(Throwable t) {
        return ((BusinessException) t).getErrorCode();
    }

    @Test
    void 게시글을_작성하면_작성자_표시정보가_실린다() {
        PostResponse response = service.createPost(authorId, new CreatePostRequest("안녕"));

        assertThat(response.content()).isEqualTo("안녕");
        assertThat(response.author().nickname()).isEqualTo("글쓴이");
        assertThat(response.likeCount()).isZero();
        assertThat(response.commentCount()).isZero();
        assertThat(response.likedByMe()).isFalse();
    }

    @Test
    void 임시_첨부를_포함해_작성하면_표시순서대로_귀속하고_응답한다() {
        FileMetadata first = fileMetadataRepository.save(TestFiles.temporary(
                "attachments/first.png", "first.png", "image/png", 10L, authorId));
        FileMetadata second = fileMetadataRepository.save(TestFiles.temporary(
                "attachments/second.pdf", "second.pdf", "application/pdf", 20L, authorId));

        PostResponse response = service.createPost(authorId,
                new CreatePostRequest("첨부 글", List.of(second.getId(), first.getId())));

        assertThat(response.attachments()).extracting(attachment -> attachment.id())
                .containsExactly(second.getId(), first.getId());
        assertThat(feedPostAttachmentRepository.findByPostIdOrderByDisplayOrder(response.id()))
                .extracting(attachment -> attachment.getFileMetadata().getId())
                .containsExactly(second.getId(), first.getId());
    }

    // ---------- 수정하며 첨부 추가 ----------

    private Long temporaryFile(String name) {
        return fileMetadataRepository.save(TestFiles.temporary(
                "attachments/" + name, name, "image/png", 10L, authorId)).getId();
    }

    private List<Integer> displayOrders(Long postId) {
        return feedPostAttachmentRepository.findByPostIdOrderByDisplayOrder(postId).stream()
                .map(attachment -> attachment.getDisplayOrder()).toList();
    }

    @Test
    void 첨부가_있는_글을_여러_번_수정해도_새_첨부가_기존_첨부_뒤에_붙는다() {
        Long a = temporaryFile("a.png");
        Long b = temporaryFile("b.png");
        Long c = temporaryFile("c.png");
        Long d = temporaryFile("d.png");
        Long postId = service.createPost(authorId, new CreatePostRequest("글", List.of(b, a))).id();

        service.editPost(authorId, postId, new UpdatePostRequest("수정1", List.of(d)));
        PostResponse response = service.editPost(authorId, postId,
                new UpdatePostRequest("수정2", List.of(c)));

        assertThat(response.attachments()).extracting(attachment -> attachment.id())
                .containsExactly(b, a, d, c);
        assertThat(displayOrders(postId)).containsExactly(0, 1, 2, 3);
    }

    @Test
    void 첨부가_없던_글을_수정하며_첨부하면_첫_순번부터_붙는다() {
        Long a = temporaryFile("a.png");
        Long postId = service.createPost(authorId, new CreatePostRequest("글")).id();

        service.editPost(authorId, postId, new UpdatePostRequest("수정", List.of(a)));

        assertThat(displayOrders(postId)).containsExactly(0);
    }

    @Test
    void 첨부_없이_수정하면_기존_첨부가_그대로_남는다() {
        Long a = temporaryFile("a.png");
        Long postId = service.createPost(authorId, new CreatePostRequest("글", List.of(a))).id();

        assertThat(service.editPost(authorId, postId, new UpdatePostRequest("수정1", null))
                .attachments()).extracting(attachment -> attachment.id()).containsExactly(a);
        assertThat(service.editPost(authorId, postId, new UpdatePostRequest("수정2", List.of()))
                .attachments()).extracting(attachment -> attachment.id()).containsExactly(a);
    }

    @Test
    void 기존_첨부와_합쳐_5개까지만_붙일_수_있다() {
        Long postId = service.createPost(authorId, new CreatePostRequest("글",
                List.of(temporaryFile("1.png"), temporaryFile("2.png"), temporaryFile("3.png")))).id();
        Long fourth = temporaryFile("4.png");
        Long fifth = temporaryFile("5.png");
        Long sixth = temporaryFile("6.png");

        assertThatThrownBy(() -> service.editPost(authorId, postId,
                new UpdatePostRequest("초과", List.of(fourth, fifth, sixth))))
                .satisfies(e -> assertThat(errorOf(e)).isEqualTo(ErrorCode.ATTACHMENT_LIMIT_EXCEEDED));
        assertThat(fileMetadataRepository.findById(fourth).orElseThrow().isTemporary())
                .as("거절된 파일은 임시 상태로 남아야 한다").isTrue();
        assertThat(displayOrders(postId)).containsExactly(0, 1, 2);

        service.editPost(authorId, postId, new UpdatePostRequest("딱 5개", List.of(fourth, fifth)));
        assertThat(displayOrders(postId)).containsExactly(0, 1, 2, 3, 4);
    }

    @Test
    void 작성자가_아니면_첨부도_귀속되지_않는다() {
        Long a = temporaryFile("a.png");
        Long postId = service.createPost(authorId, new CreatePostRequest("글")).id();

        assertThatThrownBy(() -> service.editPost(authorId + 1, postId,
                new UpdatePostRequest("남의 글", List.of(a))))
                .satisfies(e -> assertThat(errorOf(e)).isEqualTo(ErrorCode.FORBIDDEN));

        assertThat(fileMetadataRepository.findById(a).orElseThrow().isTemporary()).isTrue();
    }

    @Test
    void 단건_조회는_좋아요수와_내좋아요를_반영한다() {
        PostResponse created = service.createPost(authorId, new CreatePostRequest("글"));
        postLikeRepository.save(PostLike.create(authorId, created.id()));

        PostResponse response = service.getPost(authorId, created.id());

        assertThat(response.likeCount()).isEqualTo(1);
        assertThat(response.likedByMe()).isTrue();
    }

    @Test
    void 삭제된_게시글_조회는_POST_NOT_FOUND() {
        PostResponse created = service.createPost(authorId, new CreatePostRequest("글"));
        service.deletePost(authorId, false, created.id());

        assertThatThrownBy(() -> service.getPost(authorId, created.id()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.POST_NOT_FOUND));
    }

    @Test
    void 타임라인은_최신순_커서페이지를_돌려준다() {
        PostResponse p1 = service.createPost(authorId, new CreatePostRequest("1"));
        PostResponse p2 = service.createPost(authorId, new CreatePostRequest("2"));
        PostResponse p3 = service.createPost(authorId, new CreatePostRequest("3"));

        CursorPage<PostResponse, Long> firstPage = service.getTimeline(authorId, FeedScope.ALL, null, 2);
        assertThat(firstPage.items()).extracting(PostResponse::id)
                .containsExactly(p3.id(), p2.id());
        assertThat(firstPage.nextCursor()).isEqualTo(p2.id());

        CursorPage<PostResponse, Long> secondPage = service.getTimeline(authorId, FeedScope.ALL, firstPage.nextCursor(), 2);
        assertThat(secondPage.items()).extracting(PostResponse::id).containsExactly(p1.id());
        assertThat(secondPage.nextCursor()).isNull();
    }

    @Test
    void 작성자가_아니면_수정은_FORBIDDEN() {
        PostResponse created = service.createPost(authorId, new CreatePostRequest("글"));
        Member other = memberRepository.save(Member.createLocal("o", "pw", "o@x.com", "남"));

        assertThatThrownBy(() -> service.editPost(other.getId(), created.id(),
                new UpdatePostRequest("바꿈")))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void 수정_응답의_수정_시각은_다시_조회한_값과_같다() {
        PostResponse created = service.createPost(authorId, new CreatePostRequest("원본"));
        assertThat(created.updatedAt()).isEqualTo(created.createdAt());

        PostResponse edited = service.editPost(authorId, created.id(), new UpdatePostRequest("수정", null));

        assertThat(edited.updatedAt()).isAfter(edited.createdAt());
        // 메모리에 남은 엔티티가 아니라 DB에서 다시 읽는다. DB는 마이크로초까지만 저장한다.
        entityManager.flush();
        entityManager.clear();
        assertThat(service.getPost(authorId, created.id()).updatedAt())
                .isCloseTo(edited.updatedAt(), within(1, ChronoUnit.MICROS));
    }

    @Test
    void 작성자는_수정할_수_있다() {
        PostResponse created = service.createPost(authorId, new CreatePostRequest("이전"));

        PostResponse updated = service.editPost(authorId, created.id(), new UpdatePostRequest("이후"));

        assertThat(updated.content()).isEqualTo("이후");
    }

    @Test
    void 타인_삭제는_FORBIDDEN이지만_어드민은_가능하다() {
        PostResponse created = service.createPost(authorId, new CreatePostRequest("글"));
        Member other = memberRepository.save(Member.createLocal("o2", "pw", "o2@x.com", "남2"));

        assertThatThrownBy(() -> service.deletePost(other.getId(), false, created.id()))
                .isInstanceOf(BusinessException.class)
                .satisfies(t -> assertThat(errorOf(t)).isEqualTo(ErrorCode.FORBIDDEN));

        service.deletePost(other.getId(), true, created.id()); // 어드민 모더레이션
        assertThat(postRepository.findByIdAndDeletedAtIsNull(created.id())).isEmpty();
    }
}
