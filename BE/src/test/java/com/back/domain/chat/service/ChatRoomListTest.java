package com.back.domain.chat.service;

import static com.back.support.TestMessages.message;
import static org.assertj.core.api.Assertions.assertThat;

import com.back.domain.chat.dto.response.ChatRoomResponse;
import com.back.domain.chat.dto.response.ChatRoomSummaryResponse;
import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.repository.ChatRoomRepository;
import com.back.domain.member.dto.MemberDisplay;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.support.TestRooms;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ChatRoomListTest {

    @Autowired ChatRoomService roomService;
    @Autowired ChatMessageService messageService;
    @Autowired ChatRoomRepository roomRepository;
    @Autowired MemberRepository memberRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;

    private Long alice;
    private Long bob;
    private Long carol;

    @BeforeEach
    void setUp() {
        alice = memberRepository.save(Member.createLocal("alice", "pw", "a@x.com", "앨리스")).getId();
        bob = memberRepository.save(Member.createLocal("bob", "pw", "b@x.com", "밥")).getId();
        carol = memberRepository.save(Member.createLocal("carol", "pw", "c@x.com", "캐롤")).getId();
    }

    @Test
    void 방목록은_안읽은수와_마지막메시지를_담는다() {
        ChatRoomResponse room = acceptedRoomWith(bob);
        messageService.send(bob, room.id(), message("첫 메시지"));
        messageService.send(bob, room.id(), message("둘째 메시지"));

        var page = roomService.listRooms(alice, null, 20);

        assertThat(page.items()).hasSize(1);
        ChatRoomSummaryResponse summary = page.items().get(0);
        assertThat(summary.unreadCount()).isEqualTo(2); // bob 이 보낸 2개
        assertThat(summary.lastMessage().content()).isEqualTo("둘째 메시지");
        assertThat(summary.displayName()).isEqualTo("밥"); // DIRECT 는 상대 닉네임
    }

    @Test
    void 읽음처리하면_안읽은수가_준다() {
        ChatRoomResponse room = acceptedRoomWith(bob);
        var m1 = messageService.send(bob, room.id(), message("1"));
        var m2 = messageService.send(bob, room.id(), message("2"));

        roomService.markRead(alice, room.id(), m2.id());

        var page = roomService.listRooms(alice, null, 20);
        assertThat(page.items().get(0).unreadCount()).isEqualTo(0);
    }

    @Test
    void DIRECT_방이_여러개면_각각_상대_닉네임을_배치로_표시한다() {
        ChatRoomResponse roomWithBob = acceptedRoomWith(bob);
        ChatRoomResponse roomWithCarol = acceptedRoomWith(carol);
        messageService.send(bob, roomWithBob.id(), message("밥이 보냄"));
        messageService.send(carol, roomWithCarol.id(), message("캐롤이 보냄"));

        var page = roomService.listRooms(alice, null, 20);

        assertThat(page.items()).hasSize(2);
        var byRoomId = page.items().stream()
                .collect(java.util.stream.Collectors.toMap(ChatRoomSummaryResponse::id,
                        ChatRoomSummaryResponse::displayName));
        assertThat(byRoomId.get(roomWithBob.id())).isEqualTo("밥");
        assertThat(byRoomId.get(roomWithCarol.id())).isEqualTo("캐롤");
    }

    @Test
    void 그룹은_나를_뺀_참여자를_4명까지만_주고_전체_인원을_센다() {
        List<Long> others = new ArrayList<>(List.of(bob, carol));
        for (int i = 0; i < 4; i++) {
            others.add(saveMember("m" + i, "단원" + i));
        }
        createGroup(null, others);

        ChatRoomSummaryResponse summary = onlyRoomOf(alice);

        assertThat(summary.displayName()).isNull(); // 이름은 화면이 참여자로 만든다
        assertThat(summary.participantCount()).isEqualTo(7);
        assertThat(summary.members()).extracting(MemberDisplay::nickname)
                .containsExactly("밥", "캐롤", "단원0", "단원1");
    }

    @Test
    void 나간_사람은_인원과_얼굴에서_빠지지만_마지막_메시지에는_이름이_남는다() {
        Long room = createGroup("앙상블", List.of(bob, carol));
        messageService.send(bob, room, message("먼저 갈게요"));
        roomService.leave(bob, room);

        ChatRoomSummaryResponse summary = onlyRoomOf(alice);

        assertThat(summary.displayName()).isEqualTo("앙상블");
        assertThat(summary.participantCount()).isEqualTo(2);
        assertThat(summary.members()).extracting(MemberDisplay::nickname).containsExactly("캐롤");
        assertThat(summary.lastMessage().senderNickname()).isEqualTo("밥");
    }

    @Test
    void 미리보기_4명_밖의_사람이_보내도_이름을_채운다() {
        List<Long> others = new ArrayList<>(List.of(bob, carol));
        for (int i = 0; i < 4; i++) {
            others.add(saveMember("m" + i, "단원" + i));
        }
        Long room = createGroup(null, others);
        messageService.send(others.get(5), room, message("안녕하세요"));

        assertThat(onlyRoomOf(alice).lastMessage().senderNickname()).isEqualTo("단원3");
    }

    @Test
    void 나만_남은_방은_인원이_1명이다() {
        Long room = createGroup(null, List.of(bob));
        roomService.leave(bob, room);

        ChatRoomSummaryResponse summary = onlyRoomOf(alice);

        assertThat(summary.participantCount()).isEqualTo(1);
        assertThat(summary.members()).isEmpty();
        assertThat(summary.lastMessage()).isNull();
    }

    @Test
    void 커서로_이어_읽는_사이_앞쪽_방에_새_메시지가_와도_빠지거나_겹치지_않는다() {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.addFirst(createGroup("방" + i, List.of()));
        }
        entityManager.flush();
        // 두 방의 시각이 같아도 번호로 순서를 정한다.
        jdbc.update("update chat_room set last_message_at = (select last_message_at from chat_room where id = ?) "
                + "where id = ?", ids.get(2), ids.get(1));
        entityManager.clear();

        var first = roomService.listRooms(alice, null, 2);
        messageService.send(alice, ids.get(0), message("새 메시지"));
        var second = roomService.listRooms(alice, first.nextCursor(), 2);
        var third = roomService.listRooms(alice, second.nextCursor(), 2);

        assertThat(List.of(first, second, third)).flatExtracting(page -> page.items().stream()
                .map(ChatRoomSummaryResponse::id).toList()).containsExactlyElementsOf(ids);
        assertThat(third.nextCursor()).isNull();
    }

    @Test
    void 방이_늘어도_쿼리_수는_같다() {
        createGroup("방0", List.of(bob));
        long one = queriesForList();
        for (int i = 1; i < 8; i++) {
            messageService.send(alice, createGroup("방" + i, List.of(bob, carol, saveMember("q" + i, "닉" + i))), message("안녕"));
        }
        assertThat(queriesForList()).isEqualTo(one);
    }

    private long queriesForList() {
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        roomService.listRooms(alice, null, 20);
        return statistics.getPrepareStatementCount();
    }

    private ChatRoomSummaryResponse onlyRoomOf(Long memberId) {
        var rooms = roomService.listRooms(memberId, null, 20).items();
        assertThat(rooms).hasSize(1);
        return rooms.get(0);
    }

    /** 요청을 수락해 자유롭게 주고받는 1:1. */
    private ChatRoomResponse acceptedRoomWith(Long other) {
        ChatRoomResponse room = roomService.createRoom(alice, new CreateRoomRequest(RoomType.DIRECT, List.of(other), null));
        roomRepository.findById(room.id()).orElseThrow().open();
        return room;
    }

    private Long createGroup(String title, List<Long> others) {
        TestRooms.acquaint(jdbc, alice, others.toArray(Long[]::new)); // 부르면 바로 참여하는 사이
        return roomService.createRoom(alice, new CreateRoomRequest(RoomType.GROUP, others, title)).id();
    }

    private Long saveMember(String loginId, String nickname) {
        return memberRepository.save(Member.createLocal(loginId, "pw", loginId + "@x.com", nickname)).getId();
    }
}
