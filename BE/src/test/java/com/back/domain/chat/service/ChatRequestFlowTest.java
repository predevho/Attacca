package com.back.domain.chat.service;

import static com.back.support.TestMessages.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.block.service.BlockService;
import com.back.domain.chat.dto.ChatPhase;
import com.back.domain.chat.dto.ParticipantView;
import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.dto.request.SendMessageRequest;
import com.back.domain.chat.dto.response.ChatRoomResponse;
import com.back.domain.chat.dto.response.ChatRoomSummaryResponse;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberEraser;
import com.back.global.common.CursorPage;
import com.back.global.common.TimeCursor;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.global.websocket.PresenceRegistry;
import com.back.support.LockWaits;
import com.back.support.TestRooms;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 1:1 메시지 요청과 차단. 실제로 커밋해서 본다. (DOMAIN-CHAT-STATUTE §4.3) */
@SpringBootTest
@ActiveProfiles("test")
class ChatRequestFlowTest {

    @Autowired ChatRoomService rooms;
    @Autowired DirectRoomService direct;
    @Autowired ChatMessageService messages;
    @Autowired ChatSignals signals;
    @Autowired PresenceRegistry presence;
    @Autowired BlockService blocks;
    @Autowired MemberEraser eraser;
    @Autowired MemberRepository members;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private Long me;
    private Long other;

    @BeforeEach
    void setUp() {
        me = member();
        other = member();
    }

    @Test
    void 처음_연락하면_한_통만_보낼_수_있고_수락하면_자유롭게_주고받는다() {
        Long room = open(me, other);
        assertThat(phase(me, room)).isEqualTo(ChatPhase.NEW);
        messages.send(me, room, message("안녕하세요"));

        assertThat(phase(me, room)).isEqualTo(ChatPhase.WAITING);
        assertThat(phase(other, room)).isEqualTo(ChatPhase.REQUESTED);
        assertError(() -> messages.send(me, room, message("한 통 더")), ErrorCode.CHAT_REQUEST_WAITING);
        assertError(() -> messages.send(other, room, message("답장")), ErrorCode.CHAT_REQUEST_NOT_ACCEPTED);
        assertError(() -> direct.accept(me, room), ErrorCode.CHAT_REQUEST_WAITING);

        direct.accept(other, room);
        direct.accept(other, room);

        assertThat(phase(me, room)).isEqualTo(ChatPhase.OPEN);
        messages.send(other, room, message("반갑습니다"));
        messages.send(me, room, message("저도요"));
        assertThat(messages.history(me, room, null, 10).items()).hasSize(3);
    }

    @Test
    void 받은_요청은_수락할_때까지_요청함에만_있다() {
        Long room = open(me, other);
        assertThat(roomIds(me)).as("메시지가 없는 방은 보이지 않는다").isEmpty();
        assertThat(roomIds(other)).isEmpty();
        assertThat(requestIds(other)).isEmpty();

        messages.send(me, room, message("안녕하세요"));
        assertThat(roomIds(me)).containsExactly(room);
        assertThat(roomIds(other)).isEmpty();
        assertThat(requestIds(other)).containsExactly(room);
        assertThat(requestIds(me)).as("보낸 요청은 요청함에 없다").isEmpty();
        assertThat(direct.countRequests(other)).isEqualTo(1);

        direct.accept(other, room);
        assertThat(roomIds(other)).containsExactly(room);
        assertThat(requestIds(other)).isEmpty();
        assertThat(direct.countRequests(other)).isZero();
    }

    @Test
    void 거절해도_보낸_사람에게는_기다리는_것과_똑같이_보인다() {
        Long room = request(me, other);
        ChatRoomResponse before = rooms.getRoom(me, room);
        ChatRoomSummaryResponse listed = onlyRoomOf(me);

        direct.decline(other, room);
        direct.decline(other, room);
        assertThat(rooms.getRoom(me, room)).isEqualTo(before);
        assertThat(onlyRoomOf(me)).isEqualTo(listed);
        assertError(() -> messages.send(me, room, message("왜 답이 없나요")), ErrorCode.CHAT_REQUEST_WAITING);
        assertThat(phase(other, room)).isEqualTo(ChatPhase.DECLINED);
        assertThat(roomIds(other)).isEmpty();
        assertThat(requestIds(other)).isEmpty();

        rooms.leave(other, room);
        assertThat(rooms.getRoom(me, room)).as("나가도 이름과 인원이 그대로다").isEqualTo(before);
        assertThat(onlyRoomOf(me)).isEqualTo(listed);
    }

    @Test
    void 답하지_않고_나가면_거절이고_다시_열어_수락할_수_있다() {
        Long room = request(me, other);
        rooms.leave(other, room);
        assertThat(phase(me, room)).isEqualTo(ChatPhase.WAITING);

        assertThat(open(other, me)).isEqualTo(room);
        assertThat(phase(other, room)).isEqualTo(ChatPhase.DECLINED);
        assertError(() -> messages.send(other, room, message("답장")), ErrorCode.CHAT_REQUEST_NOT_ACCEPTED);
        direct.accept(other, room);
        messages.send(other, room, message("답장"));
        assertThat(roomIds(me)).containsExactly(room);
    }

    @Test
    void 빈_방을_먼저_나간_사람도_받은_요청을_열_수_있다() {
        Long room = open(me, other);
        rooms.leave(other, room);
        messages.send(me, room, message("안녕하세요"));

        assertThat(requestIds(other)).containsExactly(room);
        assertThat(phase(other, room)).isEqualTo(ChatPhase.REQUESTED);
        direct.accept(other, room);
    }

    @Test
    void 같은_메시지를_다시_보내면_처음_답을_그대로_주고_요청은_바뀌지_않는다() {
        Long room = open(me, other);
        SendMessageRequest first = message("안녕하세요");
        Long id = messages.send(me, room, first).id();
        assertThat(messages.send(me, room, first).id()).isEqualTo(id);

        direct.decline(other, room);
        blocks.block(other, me);
        assertThat(messages.send(me, room, first).id()).as("차단한 뒤에도").isEqualTo(id);
        assertThat(phase(me, room)).isEqualTo(ChatPhase.WAITING);
    }

    @Test
    void 나간_사람은_새_메시지가_오면_돌아오고_다시_보낸_메시지로는_돌아오지_않는다() {
        Long room = request(me, other);
        direct.accept(other, room);
        SendMessageRequest sent = message("보냈던 것");
        messages.send(me, room, sent);
        rooms.leave(other, room);

        messages.send(me, room, sent);
        assertThat(roomIds(other)).isEmpty();
        messages.send(me, room, message("새 메시지"));
        assertThat(roomIds(other)).containsExactly(room);
    }

    @ParameterizedTest
    @CsvSource({"PENDING,true", "ACCEPTED,true", "REJECTED,false", "CANCELED,false"})
    void 지원으로_이어진_사이는_요청_없이_대화한다(String status, boolean opened) {
        application(other, me, status);
        Long room = request(me, other);
        assertThat(phase(me, room)).isEqualTo(opened ? ChatPhase.OPEN : ChatPhase.WAITING);
    }

    @Test
    void 지운_공고의_지원은_이어진_사이가_아니다() {
        application(other, me, "PENDING");
        jdbc.update("update recruitment_posting set deleted_at = now() where author_id = ?", other);
        assertThat(phase(me, request(me, other))).isEqualTo(ChatPhase.WAITING);
    }

    @Test
    void 기다리는_사이_지원하면_더_보낼_수_있지만_받은_사람은_먼저_수락한다() {
        Long room = request(me, other);
        application(other, me, "PENDING");

        assertError(() -> messages.send(other, room, message("답장")), ErrorCode.CHAT_REQUEST_NOT_ACCEPTED);
        assertThat(phase(me, room)).as("보낸 사람은 다시 쓸 수 있다").isEqualTo(ChatPhase.OPEN);
        assertThat(phase(other, room)).isEqualTo(ChatPhase.REQUESTED);
        messages.send(me, room, message("지원했습니다"));
        assertThat(phase(other, room)).isEqualTo(ChatPhase.OPEN);
    }

    @Test
    void 차단하면_서로_보낼_수_없고_기다리던_요청은_닫힌다() {
        Long opened = request(me, other);
        direct.accept(other, opened);
        Long third = member();
        Long waiting = request(third, other);

        blocks.block(other, me);
        blocks.block(other, third);

        assertError(() -> messages.send(me, opened, message("안녕")), ErrorCode.CHAT_NOT_ALLOWED);
        assertError(() -> messages.send(other, opened, message("안녕")), ErrorCode.CHAT_NOT_ALLOWED);
        assertThat(messages.history(me, opened, null, 10).items()).as("지난 대화는 읽는다").hasSize(1);
        assertThat(rooms.getRoom(other, opened).blockedByMe()).isTrue();
        assertThat(rooms.getRoom(me, opened).blockedByMe()).as("상대가 차단한 것은 알리지 않는다").isFalse();
        assertThat(requestIds(other)).isEmpty();
        assertError(() -> direct.accept(other, waiting), ErrorCode.CHAT_NOT_ALLOWED);

        blocks.unblock(other, me);
        messages.send(me, opened, message("다시 안녕"));
        blocks.unblock(other, third);
        assertThat(requestIds(other)).as("해제해도 요청은 되살아나지 않는다").isEmpty();
    }

    @Test
    void 차단했거나_탈퇴를_신청한_회원과는_새_방을_만들_수_없고_이유는_같다() {
        Long leaving = member();
        requestWithdrawal(leaving, 0);
        blocks.block(other, me);

        assertError(() -> open(me, other), ErrorCode.CHAT_NOT_ALLOWED);
        assertError(() -> open(me, leaving), ErrorCode.CHAT_NOT_ALLOWED);
        assertError(() -> open(me, 999_999_999L), ErrorCode.CHAT_NOT_ALLOWED);
        assertThat(jdbc.queryForObject("select count(*) from chat_room where direct_key like ?", Integer.class,
                me + ":%")).isZero();
    }

    @Test
    void 이미_있는_방은_차단했어도_읽을_수_있다() {
        Long room = request(me, other);
        rooms.leave(me, room);
        blocks.block(me, other);
        assertThat(open(me, other)).isEqualTo(room);
        assertThat(rooms.getRoom(me, room).blockedByMe()).isTrue();
    }

    @Test
    void 접속_상태는_수락한_뒤에만_알리고_차단하면_숨긴다() {
        presence.connected(other, "socket-" + other);
        try {
            Long room = request(me, other);
            assertThat(online(me, room)).isFalse();
            assertThat(signals.isAllowed(room, other)).isFalse();
            assertThat(signals.roomIdsOf(other)).isEmpty();

            direct.accept(other, room);
            assertThat(online(me, room)).isTrue();
            assertThat(signals.isAllowed(room, other)).isTrue();
            assertThat(signals.roomIdsOf(other)).containsExactly(room);

            blocks.block(me, other);
            assertThat(online(me, room)).isFalse();
            assertThat(signals.isAllowed(room, other)).isFalse();
            assertThat(signals.roomIdsOf(other)).isEmpty();
            assertThat(signals.roomIdsOf(me)).isEmpty();
            assertThat(online(other, room)).as("내 상태까지 숨기면 차단당한 것을 안다").isTrue();
        } finally {
            presence.disconnected(other, "socket-" + other);
        }
    }

    @Test
    void 단체방의_접속_상태는_차단과_상관없이_알린다() {
        TestRooms.acquaint(jdbc, me, other);
        Long group = rooms.createRoom(me, new CreateRoomRequest(RoomType.GROUP, List.of(other), "합주")).id();
        blocks.block(me, other);
        assertThat(signals.isAllowed(group, me)).isTrue();
        assertThat(signals.roomIdsOf(other)).containsExactly(group);
        messages.send(other, group, message("안녕"));
    }

    @Test
    void 요청함은_최신순으로_이어_읽고_탈퇴를_신청한_회원의_요청은_숨긴다() {
        Long second = member();
        Long third = member();
        Long leaving = member();
        Long a = request(me, other);
        Long b = request(second, other);
        Long c = request(third, other);
        request(leaving, other);
        requestWithdrawal(leaving, 0);

        CursorPage<ChatRoomSummaryResponse, TimeCursor> page = direct.getRequests(other, null, 2);
        assertThat(page.items()).extracting(ChatRoomSummaryResponse::id).containsExactly(c, b);
        page = direct.getRequests(other, page.nextCursor(), 2);
        assertThat(page.items()).extracting(ChatRoomSummaryResponse::id).containsExactly(a);
        assertThat(page.nextCursor()).isNull();
        assertThat(direct.countRequests(other)).isEqualTo(3);
    }

    @Test
    void 탈퇴가_확정되면_주고받던_요청이_닫힌다() {
        Long third = member();
        Long received = request(me, other);
        Long sent = request(other, third);
        requestWithdrawal(other, 8);
        assertThat(eraser.erase(other, LocalDateTime.now().minusDays(7))).isTrue();

        assertThat(requestIds(third)).isEmpty();
        assertThat(jdbc.queryForList("select request_status from chat_room where id in (?, ?)", String.class,
                received, sent)).containsOnly("DECLINED");
        assertError(() -> direct.accept(third, sent), ErrorCode.CHAT_NOT_ALLOWED);
    }

    @Test
    void 남의_방과_단체방은_수락하거나_거절할_수_없다() {
        Long room = request(me, other);
        Long stranger = member();
        assertError(() -> direct.accept(stranger, room), ErrorCode.NOT_ROOM_PARTICIPANT);
        assertError(() -> direct.decline(stranger, room), ErrorCode.NOT_ROOM_PARTICIPANT);
        direct.decline(me, room);
        assertThat(phase(other, room)).as("보낸 사람이 거절해도 바뀌지 않는다").isEqualTo(ChatPhase.REQUESTED);
        Long group = rooms.createRoom(me, new CreateRoomRequest(RoomType.GROUP, List.of(), "합주")).id();
        assertError(() -> direct.accept(me, group), ErrorCode.CHAT_INVALID_PARTICIPANTS);
        assertError(() -> direct.accept(me, 999_999_999L), ErrorCode.CHAT_ROOM_NOT_FOUND);
    }

    @Test
    void 둘이_동시에_첫_메시지를_보내면_한_통만_요청이_된다() throws Exception {
        Long room = open(me, other);
        CompletableFuture<?> late = tx.execute(status -> {
            messages.send(me, room, message("먼저"));
            return waiting(() -> messages.send(other, room, message("나중")));
        });
        assertFails(late, ErrorCode.CHAT_REQUEST_NOT_ACCEPTED);
        assertThat(messages.history(me, room, null, 10).items()).hasSize(1);
    }

    @Test
    void 동시에_같은_상대와_방을_열어도_하나다() throws Exception {
        Long[] first = new Long[1];
        CompletableFuture<Long> second = new CompletableFuture<>();
        CompletableFuture<?> late = tx.execute(status -> {
            first[0] = open(me, other);
            return waiting(() -> second.complete(open(other, me)));
        });
        late.get(10, TimeUnit.SECONDS);
        assertThat(second.join()).isEqualTo(first[0]);
    }

    @Test
    void 차단하는_사이_보낸_메시지는_저장되지_않는다() throws Exception {
        Long room = request(me, other);
        direct.accept(other, room);
        CompletableFuture<?> late = tx.execute(status -> {
            blocks.block(other, me);
            return waiting(() -> messages.send(me, room, message("늦음")));
        });
        assertFails(late, ErrorCode.CHAT_NOT_ALLOWED);
        assertThat(messages.history(me, room, null, 10).items()).hasSize(1);
    }

    @Test
    void 첫_메시지를_보내는_사이_차단하면_요청이_남지_않는다() throws Exception {
        Long room = open(me, other);
        CompletableFuture<?> block = tx.execute(status -> {
            messages.send(me, room, message("먼저"));
            return waiting(() -> blocks.block(other, me));
        });
        block.get(10, TimeUnit.SECONDS);
        assertThat(requestIds(other)).isEmpty();
        assertThat(phase(other, room)).isEqualTo(ChatPhase.DECLINED);
    }

    private Long open(Long from, Long to) {
        return rooms.createRoom(from, new CreateRoomRequest(RoomType.DIRECT, List.of(to), null)).id();
    }

    private Long request(Long from, Long to) {
        Long room = open(from, to);
        messages.send(from, room, message("안녕하세요"));
        return room;
    }

    private ChatPhase phase(Long viewer, Long room) {
        return rooms.getRoom(viewer, room).phase();
    }

    private boolean online(Long viewer, Long room) {
        return rooms.getRoom(viewer, room).participants().stream().anyMatch(ParticipantView::online);
    }

    private List<Long> roomIds(Long viewer) {
        return rooms.listRooms(viewer, null, 20).items().stream()
                .map(ChatRoomSummaryResponse::id).toList();
    }

    private ChatRoomSummaryResponse onlyRoomOf(Long viewer) {
        return rooms.listRooms(viewer, null, 20).items().getFirst();
    }

    private List<Long> requestIds(Long viewer) {
        return direct.getRequests(viewer, null, 20).items().stream().map(ChatRoomSummaryResponse::id).toList();
    }

    private void application(Long author, Long applicant, String status) {
        Long posting = jdbc.queryForObject("insert into recruitment_posting (author_id, title, status, created_at) "
                + "values (?, '모집', 'OPEN', now()) returning id", Long.class, author);
        boolean canceled = status.equals("CANCELED");
        jdbc.update("insert into recruitment_application (posting_id, applicant_id, instrument, message, status, created_at, "
                + "canceled_by, cancel_reason, canceled_at) values (?, ?, 'VIOLIN', '지원', ?, now(), ?, ?, ?)",
                posting, applicant, status, canceled ? "AUTHOR" : null, canceled ? "사정" : null,
                canceled ? LocalDateTime.now() : null);
    }

    private void requestWithdrawal(Long memberId, int daysAgo) {
        jdbc.update("update member set withdrawal_requested_at = ?, withdrawal_id = 'w' where id = ?",
                LocalDateTime.now().minusDays(daysAgo), memberId);
    }

    /** 다른 트랜잭션에서 시작해 잠금을 기다리게 한다. */
    private CompletableFuture<?> waiting(Runnable work) {
        CompletableFuture<?> started = CompletableFuture.runAsync(work);
        try {
            LockWaits.awaitOne(jdbc);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return started;
    }

    private static void assertFails(CompletableFuture<?> late, ErrorCode expected) {
        assertThatThrownBy(() -> late.get(10, TimeUnit.SECONDS)).rootCause()
                .extracting("errorCode").isEqualTo(expected);
    }

    private static void assertError(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(expected);
    }

    private Long member() {
        String name = "c" + System.nanoTime();
        return members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(name.length() - 12)))
                .getId();
    }
}
