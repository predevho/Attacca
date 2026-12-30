package com.back.global.exception;

import static com.back.support.TestRecruitment.details;
import com.back.support.TestFiles;
import com.back.domain.member.entity.Instrument;
import static com.back.support.TestRecruitment.parts;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.service.ChatRoomService;
import com.back.domain.feed.dto.request.CreatePostRequest;
import com.back.domain.feed.entity.Comment;
import com.back.domain.feed.repository.CommentRepository;
import com.back.domain.feed.service.FeedLikeService;
import com.back.domain.feed.service.FeedPostService;
import com.back.domain.member.dto.request.UpdateNicknameRequest;
import com.back.domain.member.entity.Member;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.member.entity.SocialAccount;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.repository.SocialAccountRepository;
import com.back.domain.member.service.MemberProfileService;
import com.back.domain.recruitment.dto.request.ApplyRecruitmentRequest;
import com.back.domain.recruitment.entity.RecruitmentPosting;
import com.back.domain.recruitment.repository.RecruitmentPostingRepository;
import com.back.domain.recruitment.service.RecruitmentApplicationService;
import com.back.domain.verifiedperformer.dto.request.ApplyRequest;
import com.back.domain.verifiedperformer.dto.request.GrantRequest;
import com.back.domain.verifiedperformer.dto.request.NicknameChangeCreateRequest;
import com.back.domain.verifiedperformer.service.NicknameChangeService;
import com.back.domain.verifiedperformer.service.VerifiedPerformerService;
import com.back.support.TestLogin;
import com.back.global.storage.metadata.FileMetadata;
import com.back.global.storage.metadata.FileMetadataRepository;
import com.back.support.LockWaits;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 같은 요청이 동시에 두 번 왔을 때의 결과. 두 요청 모두 서비스의 중복 확인을 지나므로 DB 제약이 마지막에 막는다.
 * 앞 요청을 커밋 직전에 세워 두고 뒤 요청이 DB에서 기다리는 것을 확인한 다음 앞 요청을 커밋한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConcurrentDuplicateTest {

    private static final long TIMEOUT_SECONDS = 10;

    @Autowired MockMvc mockMvc;
    @Autowired TestLogin testLogin;
    @Autowired SocialAccountRepository socialAccountRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired RecruitmentPostingRepository postingRepository;
    @Autowired RecruitmentApplicationService applicationService;
    @Autowired VerifiedPerformerService verificationService;
    @Autowired NicknameChangeService nicknameChanges;
    @Autowired MemberProfileService profileService;
    @Autowired FeedPostService postService;
    @Autowired FeedLikeService likeService;
    @Autowired CommentRepository commentRepository;
    @Autowired ChatRoomService chatRoomService;
    @Autowired FileMetadataRepository fileRepository;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcTemplate jdbc;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private Long memberId;
    private Long otherId;

    @BeforeEach
    void setUp() {
        memberId = saveMember();
        otherId = saveMember();
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void 같은_공고에_동시에_지원하면_하나만_남고_이미_지원했다고_알린다() throws Exception {
        Long postingId = postingRepository.save(RecruitmentPosting.create(
                otherId, details("바이올린 구함", parts(1, Instrument.CELLO), null))).getId();
        ApplyRecruitmentRequest request = new ApplyRecruitmentRequest(Instrument.CELLO, "지원합니다");

        Future<?> second = secondWhileFirstIsOpen(
                () -> applicationService.apply(memberId, postingId, request));

        // 공고를 잠그고 확인하므로 DB 제약까지 가지 않는다.
        assertThat(catchThrowable(() -> second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.ALREADY_APPLIED);
        assertThat(count("recruitment_application where posting_id = " + postingId)).isEqualTo(1);
    }

    @Test
    void 인증을_동시에_신청하면_하나만_남고_이미_신청했다고_알린다() throws Exception {
        ApplyRequest request = new ApplyRequest("연주 경력", List.of("https://example.com/video"), true);

        Future<?> second = secondWhileFirstIsOpen(() -> verificationService.apply(memberId, request));

        // 회원 행을 잠그고 차례로 처리하므로 유니크 제약에 걸리기 전에 거절된다.
        assertThat(catchThrowable(() -> second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.VERIFICATION_ALREADY_PENDING);
        assertThat(count("verification_application where member_id = " + memberId)).isEqualTo(1);
    }

    @Test
    void 같은_이메일로_동시에_가입하면_하나만_남고_이미_쓰는_이메일이라고_알린다() throws Exception {
        String email = UUID.randomUUID() + "@attacca.com";

        Future<?> second = secondWhileFirstIsOpen(
                () -> memberRepository.saveAndFlush(Member.createSocial(email, randomName())));

        assertRejected(second, ErrorCode.EMAIL_ALREADY_EXISTS);
    }

    @Test
    void 대소문자만_다른_닉네임으로_동시에_가입하면_이미_쓰는_닉네임이라고_알린다() throws Exception {
        String nickname = randomName();

        Future<?> second = secondWhileFirstIsOpen(
                () -> memberRepository.saveAndFlush(
                        Member.createSocial(UUID.randomUUID() + "@attacca.com", nickname)),
                () -> memberRepository.saveAndFlush(
                        Member.createSocial(UUID.randomUUID() + "@attacca.com", nickname.toUpperCase())));

        assertRejected(second, ErrorCode.NICKNAME_ALREADY_EXISTS);
    }

    @Test
    void 닉네임을_동시에_같게_바꾸면_늦은_요청은_409를_받는다() throws Exception {
        String nickname = randomName();
        CountDownLatch changed = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> first = executor.submit(() -> transaction.executeWithoutResult(status -> {
            memberRepository.findById(otherId).orElseThrow().changeNickname(nickname);
            memberRepository.flush();
            changed.countDown();
            await(commit);
        }));
        await(changed);
        // 엔티티 변경은 커밋할 때 DB로 나간다. 그때 난 예외도 실제 응답까지 이어지는지 본다.
        Future<MockHttpServletResponse> second = executor.submit(() -> mockMvc.perform(patch("/api/members/me")
                        .header("Authorization", "Bearer " + testLogin.accessToken(memberId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"" + nickname + "\"}"))
                .andReturn().getResponse());
        LockWaits.awaitOne(jdbc);
        commit.countDown();
        first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        MockHttpServletResponse response = second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(response.getContentAsString()).contains("NICKNAME_ALREADY_EXISTS");
    }

    @Test
    void 심사를_신청한_이름을_동시에_다른_회원이_쓰면_늦은_쪽이_거절된다() throws Exception {
        verificationService.grant(new GrantRequest(memberId, null, "공식 이메일로 확인"), otherId);
        String nickname = randomName();
        Callable<?> request = () -> nicknameChanges.request(memberId, new NicknameChangeCreateRequest(nickname));
        Callable<?> rename = () -> profileService.updateNickname(otherId,
                new UpdateNicknameRequest(nickname.toUpperCase(), false, false));

        Future<?> second = secondWhileFirstIsOpen(request, rename);

        // 두 테이블에 걸친 중복이라 유니크 제약으로는 막지 못한다. 이름을 잠가 차례로 확인한다.
        assertThat(catchThrowable(() -> second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
    }

    @Test
    void 다른_회원이_먼저_바꾼_이름은_심사를_신청할_수_없다() throws Exception {
        verificationService.grant(new GrantRequest(memberId, null, "공식 이메일로 확인"), otherId);
        String nickname = randomName();

        Future<?> second = secondWhileFirstIsOpen(
                () -> profileService.updateNickname(otherId, new UpdateNicknameRequest(nickname, false, false)),
                () -> nicknameChanges.request(memberId, new NicknameChangeCreateRequest(nickname.toUpperCase())));

        assertThat(catchThrowable(() -> second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
    }

    @Test
    void 회수가_먼저_끝나면_기다리던_승인은_거절된다() throws Exception {
        Long verificationId = verificationService.grant(new GrantRequest(memberId, null, "공식 이메일로 확인"), otherId).id();
        Long requestId = nicknameChanges.request(memberId, new NicknameChangeCreateRequest(randomName())).id();

        Future<?> approval = secondWhileFirstIsOpen(
                () -> verificationService.revoke(verificationId, otherId, "확인 불가"),
                () -> nicknameChanges.approve(requestId, otherId));

        assertThat(catchThrowable(() -> approval.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_APPLICATION_STATE);
        assertThat(count("nickname_change_request where status = 'CANCELED' and id = " + requestId)).isEqualTo(1);
    }

    @Test
    void 승인이_먼저_끝나면_바뀐_이름과_이력은_남고_인증만_회수된다() throws Exception {
        Long verificationId = verificationService.grant(new GrantRequest(memberId, null, "공식 이메일로 확인"), otherId).id();
        String nickname = randomName();
        Long requestId = nicknameChanges.request(memberId, new NicknameChangeCreateRequest(nickname)).id();

        secondWhileFirstIsOpen(
                () -> nicknameChanges.approve(requestId, otherId),
                () -> verificationService.revoke(verificationId, otherId, "확인 불가"))
                .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(count("nickname_change_request where status = 'APPROVED' and id = " + requestId)).isEqualTo(1);
        assertThat(memberRepository.findById(memberId).orElseThrow().getNickname()).isEqualTo(nickname);
        assertThat(verificationService.isVerified(memberId)).isFalse();
    }

    @Test
    void 같은_소셜_계정을_동시에_연결하면_하나만_남고_다시_로그인하라고_알린다() throws Exception {
        String kakaoId = randomName();

        Future<?> second = secondWhileFirstIsOpen(() -> socialAccountRepository.saveAndFlush(SocialAccount.create(
                memberRepository.getReferenceById(memberId), OAuthProvider.KAKAO, kakaoId)));

        assertRejected(second, ErrorCode.OAUTH_LOGIN_CONFLICT);
    }

    @Test
    void 글에_동시에_좋아요를_눌러도_둘_다_성공하고_하나만_남는다() throws Exception {
        Long postId = postService.createPost(otherId, new CreatePostRequest("글", List.of())).id();

        secondWhileFirstIsOpen(() -> likePost(postId)).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(count("feed_post_like where created_at is not null and updated_at is not null "
                + "and post_id = " + postId)).isEqualTo(1);
    }

    @Test
    void 댓글에_동시에_좋아요를_눌러도_둘_다_성공하고_하나만_남는다() throws Exception {
        Long postId = postService.createPost(otherId, new CreatePostRequest("글", List.of())).id();
        Long commentId = commentRepository.save(Comment.create(postId, otherId, "댓글")).getId();

        secondWhileFirstIsOpen(() -> {
            likeService.likeComment(memberId, commentId);
            return null;
        }).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(count("feed_comment_like where comment_id = " + commentId)).isEqualTo(1);
    }

    @Test
    void 좋아요를_동시에_취소해도_둘_다_성공한다() throws Exception {
        Long postId = postService.createPost(otherId, new CreatePostRequest("글", List.of())).id();
        likePost(postId);

        secondWhileFirstIsOpen(() -> {
            likeService.unlikePost(memberId, postId);
            return null;
        }).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);

        assertThat(count("feed_post_like where post_id = " + postId)).isZero();
    }

    @Test
    void 연결보다_많은_사람이_한꺼번에_새_대화를_열어도_모두_열린다() throws Exception {
        int people = 12; // 테스트 연결 묶음은 5개다
        List<Long> members = new ArrayList<>();
        for (int i = 0; i < people; i++) {
            members.add(saveMember());
        }
        CyclicBarrier start = new CyclicBarrier(people);
        try (ExecutorService crowd = Executors.newFixedThreadPool(people)) {
            List<Future<Long>> rooms = members.stream()
                    .map(member -> crowd.submit(() -> openDirect(start, member, otherId))).toList();
            Set<Long> ids = new HashSet<>();
            for (Future<Long> room : rooms) {
                ids.add(room.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            assertThat(ids).hasSize(people);
        }
    }

    @Test
    void 서로_동시에_대화를_열어도_방은_하나다() throws Exception {
        for (int round = 0; round < 10; round++) {
            Long me = saveMember();
            Long other = saveMember();
            CyclicBarrier start = new CyclicBarrier(2);
            Future<Long> mine = executor.submit(() -> openDirect(start, me, other));
            Future<Long> theirs = executor.submit(() -> openDirect(start, other, me));

            assertThat(mine.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    .isEqualTo(theirs.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        }
    }

    /** 요청한 순서대로 잠그면 서로 상대가 가진 파일을 기다리다 교착에 빠진다. */
    @Test
    void 첨부는_요청한_순서와_상관없이_번호가_작은_파일부터_잠근다() throws Exception {
        Long smaller = saveFile();
        Long larger = saveFile();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Future<?> holder = executor.submit(() -> transaction.executeWithoutResult(status -> {
            fileRepository.findByIdForUpdate(smaller).orElseThrow();
            locked.countDown();
            await(release);
        }));
        await(locked);

        Future<?> reversed = executor.submit(() -> postService.createPost(
                memberId, new CreatePostRequest("글", List.of(larger, smaller))));
        LockWaits.awaitOne(jdbc);
        // 큰 번호를 먼저 잠갔다면 nowait이 바로 실패한다.
        jdbc.queryForObject("select id from file_metadata where id = ? for update nowait", Long.class, larger);

        release.countDown();
        holder.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        reversed.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    @Test
    void 알지_못하는_제약에_걸리면_서버_오류로_남긴다() {
        Throwable thrown = catchThrowable(() -> memberRepository.saveAndFlush(
                Member.createSocial("UPPER@attacca.com", randomName())));

        assertThat(respond(thrown).getStatusCode().value()).isEqualTo(500);
    }

    private Future<?> secondWhileFirstIsOpen(Callable<?> request) throws Exception {
        return secondWhileFirstIsOpen(request, request);
    }

    private Future<?> secondWhileFirstIsOpen(Callable<?> firstRequest, Callable<?> secondRequest)
            throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> first = executor.submit(() -> transaction.executeWithoutResult(status -> {
            call(firstRequest);
            done.countDown();
            await(commit);
        }));
        await(done);
        Future<?> second = executor.submit(secondRequest);
        LockWaits.awaitOne(jdbc);
        commit.countDown();
        first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return second;
    }

    private void assertRejected(Future<?> request, ErrorCode expected) {
        Throwable thrown = catchThrowable(() -> request.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));

        assertThat(thrown).isInstanceOf(ExecutionException.class);
        ResponseEntity<?> response = respond(thrown.getCause());
        assertThat(response.getStatusCode()).isEqualTo(expected.getStatus());
        assertThat(response.getBody()).extracting("error.code").isEqualTo(expected.name());
    }

    private ResponseEntity<?> respond(Throwable thrown) {
        assertThat(thrown).isInstanceOf(DataIntegrityViolationException.class);
        return new GlobalExceptionHandler().handleDataIntegrityViolation((DataIntegrityViolationException) thrown);
    }

    private Object likePost(Long postId) {
        likeService.likePost(memberId, postId);
        return null;
    }

    private Long openDirect(CyclicBarrier start, Long me, Long other) throws Exception {
        start.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return chatRoomService.createRoom(me, new CreateRoomRequest(RoomType.DIRECT, List.of(other), null)).id();
    }

    private Long saveMember() {
        String name = randomName();
        return memberRepository.save(Member.createLocal(name, "pw", name + "@attacca.com", name)).getId();
    }

    private Long saveFile() {
        return fileRepository.save(TestFiles.temporary(
                "attachments/" + UUID.randomUUID(), "a.png", "image/png", 1L, memberId)).getId();
    }

    private int count(String from) {
        return jdbc.queryForObject("select count(*) from " + from, Integer.class);
    }

    private static String randomName() {
        return "u" + UUID.randomUUID().toString().substring(0, 12);
    }

    private static void call(Callable<?> request) {
        try {
            request.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
