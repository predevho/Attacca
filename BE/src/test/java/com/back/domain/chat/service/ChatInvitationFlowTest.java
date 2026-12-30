package com.back.domain.chat.service;

import static com.back.support.TestMessages.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.block.service.BlockService;
import com.back.domain.chat.dto.ParticipantView;
import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.dto.request.InviteRequest;
import com.back.domain.chat.dto.response.ChatInvitationResponse;
import com.back.domain.chat.dto.response.ChatRoomResponse;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.domain.member.service.MemberEraser;
import com.back.global.common.CursorPage;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import com.back.support.LockWaits;
import com.back.support.TestRooms;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/** 단체방 초대와 수락. 실제로 커밋해서 본다. (DOMAIN-CHAT-STATUTE §4.4) */
@SpringBootTest
@ActiveProfiles("test")
class ChatInvitationFlowTest {

    @Autowired ChatRoomService rooms;
    @Autowired GroupInvitationService invitations;
    @Autowired ChatMessageService messages;
    @Autowired BlockService blocks;
    @Autowired MemberEraser eraser;
    @Autowired MemberRepository members;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    private Long me;
    private Long friend;
    private Long stranger;

    @BeforeEach
    void setUp() {
        me = member();
        friend = member();
        stranger = member();
        TestRooms.acquaint(jdbc, me, friend);
    }

    @Test
    void 아는_사이는_바로_참여하고_모르는_사이는_수락해야_참여한다() {
        ChatRoomResponse room = group(friend, stranger);
        assertThat(room.participants()).extracting(ParticipantView::id).containsExactly(me, friend);
        assertThat(room.invited()).extracting(MemberDisplay::memberId).containsExactly(stranger);
        assertError(() -> rooms.getRoom(stranger, room.id()), ErrorCode.NOT_ROOM_PARTICIPANT);
        assertError(() -> messages.history(stranger, room.id(), null, 20), ErrorCode.NOT_ROOM_PARTICIPANT);
        assertThat(received(friend)).isEmpty();

        accept(stranger, room.id());
        accept(stranger, room.id());

        ChatRoomResponse after = rooms.getRoom(stranger, room.id());
        assertThat(after.participants()).extracting(ParticipantView::id).containsExactly(me, friend, stranger);
        assertThat(after.invited()).isEmpty();
        assertThat(received(stranger)).isEmpty();
        messages.send(stranger, room.id(), message("안녕하세요"));
    }

    @Test
    void 받은_초대에는_누가_어떤_방에_불렀는지만_있다() {
        ChatRoomResponse room = group(friend, stranger);
        ChatInvitationResponse invitation = received(stranger).getFirst();
        assertThat(invitation.roomId()).isEqualTo(room.id());
        assertThat(invitation.title()).isEqualTo("합주");
        assertThat(invitation.inviter().memberId()).isEqualTo(me);
        assertThat(invitation.participantCount()).isEqualTo(2);
        assertThat(invitation.members()).extracting(MemberDisplay::memberId).containsExactly(me, friend);
        assertThat(invitations.countInvitations(stranger)).isEqualTo(1);
    }

    @Test
    void 모집으로_이어진_사이도_바로_참여한다() {
        Long posting = jdbc.queryForObject("insert into recruitment_posting (author_id, title, status, created_at) "
                + "values (?, '모집', 'OPEN', now()) returning id", Long.class, stranger);
        jdbc.update("insert into recruitment_application (posting_id, applicant_id, instrument, message, status, created_at) "
                + "values (?, ?, 'VIOLIN', '지원', 'ACCEPTED', now())", posting, me);
        assertThat(group(stranger).participants()).extracting(ParticipantView::id).containsExactly(me, stranger);
    }

    @Test
    void 거절해도_방에서는_똑같이_보이고_다시_불러도_알려_주지_않는다() {
        ChatRoomResponse room = rooms.getRoom(me, group(stranger).id());
        decline(stranger, room.id());
        decline(stranger, room.id());

        assertThat(rooms.getRoom(me, room.id())).isEqualTo(room);
        assertThat(invite(me, room.id(), stranger)).isEqualTo(room);
        assertThat(received(stranger)).as("모르는 사람이 다시 불러도 오지 않는다").isEmpty();
        assertThat(invitations.countInvitations(stranger)).isZero();
        assertError(() -> accept(stranger, room.id()), ErrorCode.CHAT_INVITATION_NOT_FOUND);
    }

    @Test
    void 다른_아는_사람이_부르면_기다리던_초대를_지우고_바로_참여한다() {
        ChatRoomResponse room = group(friend, stranger);
        TestRooms.acquaint(jdbc, friend, stranger);
        ChatRoomResponse after = invite(friend, room.id(), stranger);
        assertThat(after.participants()).extracting(ParticipantView::id).contains(stranger);
        assertThat(after.invited()).isEmpty();
        assertThat(received(stranger)).isEmpty();
    }

    @Test
    void 나갔던_사람도_모르는_사람이_부르면_수락해야_돌아온다() {
        ChatRoomResponse room = group(friend, stranger);
        accept(stranger, room.id());
        rooms.leave(stranger, room.id());

        assertThat(invite(me, room.id(), stranger).participants()).extracting(ParticipantView::id).doesNotContain(stranger);
        accept(stranger, room.id());
        assertThat(rooms.getRoom(stranger, room.id()).participants()).hasSize(3);

        rooms.leave(friend, room.id());
        assertThat(invite(me, room.id(), friend).participants()).extracting(ParticipantView::id).contains(friend);
    }

    @Test
    void 부를_수_없는_회원이_섞여_있으면_아무도_부르지_않는다() {
        Long blocked = member();
        Long leaving = member();
        blocks.block(blocked, me);
        requestWithdrawal(leaving, 0);
        ChatRoomResponse room = rooms.getRoom(me, group().id());

        for (Long unreachable : List.of(blocked, leaving, 999_999_999L)) {
            assertError(() -> invite(me, room.id(), friend, unreachable), ErrorCode.CHAT_INVITE_NOT_ALLOWED);
            assertError(() -> group(friend, unreachable), ErrorCode.CHAT_INVITE_NOT_ALLOWED);
        }
        assertThat(rooms.getRoom(me, room.id())).isEqualTo(room);
        assertThat(jdbc.queryForObject("select count(*) from chat_room where type = 'GROUP' and created_by = ?",
                Integer.class, me)).as("실패한 그룹은 만들어지지 않는다").isEqualTo(1);
    }

    @Test
    void 차단하면_기다리던_초대는_거절과_같고_해제해도_되살아나지_않는다() {
        ChatRoomResponse room = group(stranger);
        blocks.block(stranger, me);

        assertThat(received(stranger)).isEmpty();
        assertError(() -> accept(stranger, room.id()), ErrorCode.CHAT_INVITATION_NOT_FOUND);
        assertThat(rooms.getRoom(me, room.id()).invited()).as("부른 사람에게는 그대로 보인다").hasSize(1);
        blocks.unblock(stranger, me);
        assertThat(received(stranger)).isEmpty();
    }

    @Test
    void 부른_사람이_나가면_답하지_않은_초대를_거둔다() {
        ChatRoomResponse room = group(friend, stranger);
        Long declined = member();
        invite(me, room.id(), declined);
        decline(declined, room.id());
        rooms.leave(me, room.id());

        assertThat(received(stranger)).isEmpty();
        assertError(() -> accept(stranger, room.id()), ErrorCode.CHAT_INVITATION_NOT_FOUND);
        assertThat(rooms.getRoom(friend, room.id()).invited()).as("거절한 사람만 남으면 거절한 것이 드러난다").isEmpty();

        invite(friend, room.id(), me);
        assertThat(rooms.getRoom(me, room.id()).invited()).as("돌아와도 거절한 사람만 되살아나지 않는다").isEmpty();
        invite(friend, room.id(), declined, stranger);
        assertThat(rooms.getRoom(friend, room.id()).invited()).extracting(MemberDisplay::memberId)
                .as("새로 부르면 거절했던 사람도 똑같이 보인다").containsExactly(stranger, declined);
        assertThat(received(stranger)).hasSize(1);
        assertThat(received(declined)).as("거절한 사람에게는 다시 가지 않는다").isEmpty();
    }

    @Test
    void 옛_화면에서_누른_답은_새로_온_초대에_영향이_없다() {
        ChatRoomResponse room = group(friend, stranger);
        Long old = received(stranger).getFirst().id();
        rooms.leave(me, room.id());
        invite(friend, room.id(), stranger);

        assertError(() -> invitations.accept(stranger, room.id(), old), ErrorCode.CHAT_INVITATION_NOT_FOUND);
        invitations.decline(stranger, room.id(), old);
        assertThat(received(stranger)).singleElement()
                .satisfies(invitation -> assertThat(invitation.inviter().memberId()).isEqualTo(friend));
        Long current = received(stranger).getFirst().id();
        assertError(() -> invitations.accept(member(), room.id(), current), ErrorCode.CHAT_INVITATION_NOT_FOUND);
        accept(stranger, room.id());
    }

    @Test
    void 부른_사람이_탈퇴를_신청하면_숨기고_확정되면_지운다() {
        ChatRoomResponse room = group(stranger);
        requestWithdrawal(me, 8);
        assertThat(received(stranger)).isEmpty();
        assertThat(invitations.countInvitations(stranger)).isZero();
        assertError(() -> accept(stranger, room.id()), ErrorCode.CHAT_INVITATION_NOT_FOUND);

        assertThat(eraser.erase(me, LocalDateTime.now().minusDays(7))).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from chat_invitation where room_id = ?", Integer.class,
                room.id())).isZero();
    }

    @Test
    void 초대_목록은_최근_순서로_이어_읽는다() {
        Long first = group(stranger).id();
        Long second = group(stranger).id();
        Long third = group(stranger).id();
        CursorPage<ChatInvitationResponse, Long> page = invitations.getInvitations(stranger, null, 2);
        assertThat(page.items()).extracting(ChatInvitationResponse::roomId).containsExactly(third, second);
        page = invitations.getInvitations(stranger, page.nextCursor(), 2);
        assertThat(page.items()).extracting(ChatInvitationResponse::roomId).containsExactly(first);
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    void 참여하지_않은_사람은_초대할_수_없다() {
        ChatRoomResponse room = group(stranger);
        assertError(() -> invite(stranger, room.id(), friend), ErrorCode.NOT_ROOM_PARTICIPANT);
        assertError(() -> accept(friend, room.id()), ErrorCode.CHAT_INVITATION_NOT_FOUND);
    }

    @Test
    void 부른_사람이_나가는_사이_수락하면_참여하지_않는다() throws Exception {
        ChatRoomResponse room = group(friend, stranger);
        CompletableFuture<?> late = tx.execute(status -> {
            rooms.leave(me, room.id());
            return waiting(() -> accept(stranger, room.id()));
        });
        assertFails(late, ErrorCode.CHAT_INVITATION_NOT_FOUND);
        assertThat(rooms.getRoom(friend, room.id()).participants()).hasSize(1);
    }

    @Test
    void 차단하는_사이_온_초대는_받지_않는다() throws Exception {
        ChatRoomResponse room = group();
        CompletableFuture<?> late = tx.execute(status -> {
            blocks.block(stranger, me);
            return waiting(() -> invite(me, room.id(), stranger));
        });
        assertFails(late, ErrorCode.CHAT_INVITE_NOT_ALLOWED);
        assertThat(received(stranger)).isEmpty();
    }

    @Test
    void 거절하는_사이_수락하면_먼저_끝난_거절이_남는다() throws Exception {
        ChatRoomResponse room = group(stranger);
        CompletableFuture<?> late = tx.execute(status -> {
            decline(stranger, room.id());
            return waiting(() -> accept(stranger, room.id()));
        });
        assertFails(late, ErrorCode.CHAT_INVITATION_NOT_FOUND);
        assertThat(rooms.getRoom(me, room.id()).participants()).hasSize(1);
    }

    @Test
    void 서로를_다른_방에_동시에_불러도_멈추지_않는다() throws Exception {
        ChatRoomResponse mine = group();
        Long theirs = rooms.createRoom(stranger, new CreateRoomRequest(RoomType.GROUP, List.of(), "다른 방")).id();
        CompletableFuture<?> late = tx.execute(status -> {
            invite(me, mine.id(), stranger);
            return waiting(() -> invite(stranger, theirs, me));
        });
        late.get(10, TimeUnit.SECONDS);
        assertThat(received(stranger)).hasSize(1);
        assertThat(received(me)).hasSize(1);
    }

    /** 화면처럼, 받은 초대의 번호로 답한다. 받은 것이 없으면 옛 화면이 들고 있던 번호 대신 없는 번호로 답한다. */
    private void accept(Long memberId, Long room) {
        invitations.accept(memberId, room, invitationIdOf(memberId, room));
    }

    private void decline(Long memberId, Long room) {
        invitations.decline(memberId, room, invitationIdOf(memberId, room));
    }

    private Long invitationIdOf(Long memberId, Long room) {
        return jdbc.queryForList("select id from chat_invitation where member_id = ? and room_id = ?", Long.class,
                memberId, room).stream().findFirst().orElse(-1L);
    }

    private ChatRoomResponse group(Long... others) {
        return rooms.createRoom(me, new CreateRoomRequest(RoomType.GROUP, Arrays.asList(others), "합주"));
    }

    private ChatRoomResponse invite(Long inviter, Long room, Long... others) {
        return rooms.invite(inviter, room, new InviteRequest(Arrays.asList(others)));
    }

    private List<ChatInvitationResponse> received(Long memberId) {
        return invitations.getInvitations(memberId, null, 20).items();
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
        String name = "i" + System.nanoTime();
        return members.save(Member.createLocal(name, "pw", name + "@attacca.com", name.substring(name.length() - 12)))
                .getId();
    }
}
