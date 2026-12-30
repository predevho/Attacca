package com.back.domain.chat.service;

import static com.back.support.TestMessages.message;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;

import com.back.domain.chat.dto.request.CreateRoomRequest;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.chat.repository.ChatMessageRepository;
import com.back.domain.member.entity.Member;
import com.back.domain.member.repository.MemberRepository;
import com.back.support.TestRooms;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** 읽는 도중 방에서 나가면, 나간 뒤에 올라온 메시지는 보이지 않아야 한다. */
@SpringBootTest
@ActiveProfiles("test")
class ChatLeaveRaceTest {

    @Autowired ChatRoomService roomService;
    @Autowired JdbcTemplate jdbc;
    @Autowired ChatMessageService messageService;
    @Autowired MemberRepository memberRepository;
    @MockitoSpyBean ChatMessageRepository messageRepository;

    private Long reader;
    private Long sender;
    private Long roomId;

    @BeforeEach
    void setUp() {
        reader = saveMember();
        sender = saveMember();
        TestRooms.acquaint(jdbc, sender, reader);
        roomId = roomService.createRoom(sender,
                new CreateRoomRequest(RoomType.GROUP, List.of(reader), "연습")).id();
        messageService.send(sender, roomId, message("나가기 전"));
    }

    @Test
    void 메시지_이력은_참여를_확인한_시점까지만_보인다() {
        doAnswer(this::leaveThenRead).when(messageRepository).findHistory(any(), any(), any());

        assertThat(messageService.history(reader, roomId, null, 20).items())
                .extracting("content").containsExactly("나가기 전");
    }

    @Test
    void 방_목록의_마지막_메시지도_목록을_읽은_시점까지만_보인다() {
        doAnswer(this::leaveThenRead).when(messageRepository).findLatestPerRoom(any());

        assertThat(roomService.listRooms(reader, null, 20).items().get(0)
                .lastMessage().content()).isEqualTo("나가기 전");
    }

    /** 참여 확인과 메시지 조회 사이에, 다른 연결에서 퇴장과 새 메시지를 커밋한다. */
    private Object leaveThenRead(InvocationOnMock query) throws Throwable {
        CompletableFuture.runAsync(() -> {
            roomService.leave(reader, roomId);
            messageService.send(sender, roomId, message("나간 뒤"));
        }).get(10, TimeUnit.SECONDS);
        return mockingDetails(messageRepository).getMockCreationSettings().getDefaultAnswer().answer(query);
    }

    private Long saveMember() {
        String name = "u" + UUID.randomUUID().toString().substring(0, 12);
        return memberRepository.save(Member.createLocal(name, "pw", name + "@attacca.com", name)).getId();
    }
}
