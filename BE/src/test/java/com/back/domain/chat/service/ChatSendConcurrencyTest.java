package com.back.domain.chat.service;

import static com.back.support.TestMessages.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.dto.request.InviteRequest;
import com.back.domain.chat.dto.request.SendMessageRequest;
import com.back.domain.chat.dto.response.ChatMessageResponse;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.repository.ChatParticipantRepository;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.global.exception.ErrorCode;
import com.back.support.LockWaits;
import com.back.support.TestRooms;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/** 전송이 겹치거나, 다시 오거나, 퇴장과 겹쳤을 때. 앞 요청을 커밋 직전에 세우고 뒤 요청이 기다리는지 본다. */
@SpringBootTest
@ActiveProfiles("test")
class ChatSendConcurrencyTest {

    private static final long TIMEOUT_SECONDS = 10;

    @Autowired ChatRoomService roomService;
    @Autowired ChatMessageService messageService;
    @Autowired ChatMessageWriter writer;
    @Autowired ChatParticipantRepository participantRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    @MockitoSpyBean SimpMessagingTemplate messagingTemplate;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private Long alice;
    private Long bob;
    private Long room;
    private Long otherRoom;

    @BeforeEach
    void setUp() {
        alice = saveMember();
        bob = saveMember();
        room = createRoom();
        otherRoom = createRoom();
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void 같은_번호로_다시_보내면_한_번만_저장하고_한_번만_방송한다() {
        SendMessageRequest request = message("안녕");
        ChatMessageResponse first = messageService.send(alice, room, request);
        LocalDateTime lastMessageAt = lastMessageAt(room);

        ChatMessageResponse again = messageService.send(alice, room, request);

        assertThat(again).isEqualTo(first);
        assertThat(messages(room)).containsExactly("안녕");
        assertThat(lastMessageAt(room)).as("다시 보냈다고 목록 위로 올라가지 않는다").isEqualTo(lastMessageAt);
        verify(messagingTemplate, times(1)).convertAndSend("/topic/rooms." + room, first);
    }

    @Test
    void 답을_받기_전에_다시_보내도_한_번만_저장한다() throws Exception {
        SendMessageRequest request = message("안녕");

        Future<?> second = secondWhileFirstIsOpen(
                () -> writer.write(alice, room, request), () -> messageService.send(alice, room, request));

        assertThat(((ChatMessageResponse) second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).clientMessageId())
                .isEqualTo(request.clientMessageId());
        assertThat(messages(room)).hasSize(1);
    }

    @Test
    void 쓴_번호를_다른_방이나_다른_내용에_쓰면_거절하고_다른_사람은_쓸_수_있다() {
        SendMessageRequest request = message("안녕");
        messageService.send(alice, room, request);

        assertRejected(catchThrowable(() -> messageService.send(alice, otherRoom, request)));
        assertRejected(catchThrowable(() -> messageService.send(alice, room,
                new SendMessageRequest(request.clientMessageId(), "다른 내용"))));
        messageService.send(bob, room, request);
        assertThat(messages(room)).hasSize(2);
        assertThat(messages(otherRoom)).isEmpty();
    }

    @Test
    void 같은_번호를_두_방에_동시에_보내면_한_방에만_저장된다() throws Exception {
        SendMessageRequest request = message("안녕");

        Future<?> second = secondWhileFirstIsOpen(
                () -> writer.write(alice, room, request), () -> writer.write(alice, otherRoom, request));

        assertRejected(catchThrowable(() -> second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).getCause());
        assertThat(messages(otherRoom)).isEmpty();
    }

    /** 번호가 작은 메시지가 늦게 커밋되면, 큰 번호까지 받은 화면은 그것을 영영 놓친다. */
    @Test
    void 한_방의_메시지는_번호_순서대로_커밋된다() throws Exception {
        Future<?> second = secondWhileFirstIsOpen(
                () -> writer.write(alice, room, message("먼저")),
                () -> writer.write(bob, room, message("나중")));

        second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(messages(room)).containsExactly("먼저", "나중");
    }

    @Test
    void 퇴장이_먼저_끝나면_기다리던_전송은_거절된다() throws Exception {
        Future<?> sending = secondWhileFirstIsOpen(() -> {
            roomService.leave(alice, room);
            return null;
        }, () -> messageService.send(alice, room, message("나간 뒤")));

        assertThat(catchThrowable(() -> sending.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))).cause()
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_ROOM_PARTICIPANT);
        assertThat(messages(room)).isEmpty();
    }

    @Test
    void 읽음_처리는_동시에_끝난_퇴장을_되돌리지_않는다() throws Exception {
        Long messageId = messageService.send(bob, room, message("안녕")).id();

        Future<?> reading = secondWhileFirstIsOpen(() -> {
            roomService.leave(alice, room);
            entityManager.flush(); // 퇴장을 DB에 써서 참여자 행을 잠근 채로 멈춘다
            return null;
        }, () -> {
            roomService.markRead(alice, room, messageId);
            return null;
        });

        reading.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(jdbc.queryForObject("select left_at is not null and last_read_message_id is null "
                + "from chat_participant where room_id = ? and member_id = ?", Boolean.class, room, alice)).isTrue();
    }

    @Test
    void 퇴장은_그_사이_다른_탭이_읽은_곳을_되돌리지_않는다() {
        Long messageId = messageService.send(bob, room, message("안녕")).id();

        transaction.executeWithoutResult(status -> {
            participantRepository.findByRoomIdAndMemberId(room, alice).orElseThrow(); // 퇴장이 옛 읽음 위치를 읽어 둔다
            try {
                executor.submit(() -> roomService.markRead(alice, room, messageId)).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            roomService.leave(alice, room);
        });

        assertThat(jdbc.queryForObject("select left_at is not null and last_read_message_id = ? "
                + "from chat_participant where room_id = ? and member_id = ?",
                Boolean.class, messageId, room, alice)).isTrue();
    }

    @Test
    void 같은_사람을_동시에_두_번_초대해도_한_번만_들어온다() throws Exception {
        Long carol = saveMember();
        TestRooms.acquaint(jdbc, carol, alice, bob);
        InviteRequest invitation = new InviteRequest(List.of(carol));

        Future<?> second = secondWhileFirstIsOpen(
                () -> roomService.invite(alice, room, invitation), () -> roomService.invite(bob, room, invitation));

        second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(jdbc.queryForObject("select count(*) from chat_participant where room_id = ? and member_id = ?",
                Integer.class, room, carol)).isEqualTo(1);
    }

    @Test
    void 읽은_곳은_앞으로만_가고_다른_방의_메시지로는_움직이지_않는다() {
        Long first = messageService.send(bob, room, message("1")).id();
        Long second = messageService.send(bob, room, message("2")).id();
        Long elsewhere = messageService.send(bob, otherRoom, message("다른 방")).id();

        roomService.markRead(alice, room, second);
        roomService.markRead(alice, room, first);
        roomService.markRead(alice, room, elsewhere);

        assertThat(jdbc.queryForObject("select last_read_message_id from chat_participant "
                + "where room_id = ? and member_id = ?", Long.class, room, alice)).isEqualTo(second);
    }

    @Test
    void 방송하지_못해도_저장됐으면_성공으로_답한다() {
        doThrow(new MessageDeliveryException("브로커 장애")).when(messagingTemplate)
                .convertAndSend(anyString(), any(Object.class));

        assertThat(messageService.send(alice, room, message("안녕")).id()).isNotNull();
        assertThat(messages(room)).containsExactly("안녕");
    }

    @Test
    void 저장하지_못하면_방송하지_않는다() {
        catchThrowable(() -> messageService.send(saveMember(), room, message("끼어들기")));

        verify(messagingTemplate, never()).convertAndSend(anyString(), any(Object.class));
    }

    private Future<?> secondWhileFirstIsOpen(Callable<?> firstRequest, Callable<?> secondRequest) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        Future<?> first = executor.submit(() -> transaction.execute(status -> {
            try {
                firstRequest.call();
                done.countDown();
                return commit.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }));
        assertThat(done.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
        Future<?> second = executor.submit(secondRequest);
        LockWaits.awaitOne(jdbc);
        commit.countDown();
        first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return second;
    }

    private static void assertRejected(Throwable thrown) {
        assertThat(thrown).extracting("errorCode").isEqualTo(ErrorCode.CHAT_MESSAGE_ID_REUSED);
    }

    private List<String> messages(Long roomId) {
        return jdbc.queryForList("select content from chat_message where room_id = ? order by id", String.class, roomId);
    }

    private LocalDateTime lastMessageAt(Long roomId) {
        return jdbc.queryForObject("select last_message_at from chat_room where id = ?", LocalDateTime.class, roomId);
    }

    private Long createRoom() {
        TestRooms.acquaint(jdbc, alice, bob);
        return roomService.createRoom(alice, new CreateRoomRequest(RoomType.GROUP, List.of(bob), "합주")).id();
    }

    private Long saveMember() {
        String name = "u" + UUID.randomUUID().toString().substring(0, 12);
        return memberRepository.save(Member.createLocal(name, "pw", name + "@attacca.com", name)).getId();
    }
}
