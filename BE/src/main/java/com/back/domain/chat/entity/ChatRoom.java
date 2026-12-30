package com.back.domain.chat.entity;

import com.back.global.common.BaseEntity;
import com.back.global.exception.BusinessException;
import com.back.global.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 채팅방. 1:1(DIRECT)과 그룹(GROUP)을 통합한다. 회원은 원시 Long 으로만 참조. */
@Entity
@Table(name = "chat_room")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RoomType type;

    @Column(length = 100)
    private String title;

    @Column(nullable = false)
    private Long createdBy;

    /** 1:1 중복 방지 키. "min:max". DIRECT 만 값, GROUP 은 null. unique. */
    @Column(unique = true, length = 40)
    private String directKey;

    @Column(nullable = false)
    private LocalDateTime lastMessageAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RequestStatus requestStatus;

    /** 요청을 수락하거나 거절할 회원. PENDING과 DECLINED에만 있다. */
    private Long requestTo;

    private ChatRoom(RoomType type, String title, Long createdBy, String directKey) {
        this.type = type;
        this.title = title;
        this.createdBy = createdBy;
        this.directKey = directKey;
        this.lastMessageAt = LocalDateTime.now();
        this.requestStatus = type == RoomType.DIRECT ? RequestStatus.NEW : RequestStatus.OPEN;
    }

    /** 정렬된 쌍 키. 순서 무관 정규화(unordered pair). */
    public static String directKey(Long a, Long b) {
        long lo = Math.min(a, b);
        long hi = Math.max(a, b);
        return lo + ":" + hi;
    }

    /** {@link #directKey}로 만든 키의 두 회원. */
    public static Set<Long> membersOf(String directKey) {
        return Arrays.stream(directKey.split(":")).map(Long::valueOf).collect(Collectors.toSet());
    }

    public static ChatRoom createDirect(Long creatorId, Long otherId) {
        if (creatorId == null || otherId == null || creatorId.equals(otherId)) {
            throw new BusinessException(ErrorCode.CHAT_INVALID_PARTICIPANTS);
        }
        return new ChatRoom(RoomType.DIRECT, null, creatorId, directKey(creatorId, otherId));
    }

    public static ChatRoom createGroup(Long creatorId, String title) {
        return new ChatRoom(RoomType.GROUP, title, creatorId, null);
    }

    public boolean isDirect() {
        return type == RoomType.DIRECT;
    }

    /** 1:1의 상대. */
    public Long otherOf(Long memberId) {
        return membersOf(directKey).stream().filter(id -> !id.equals(memberId)).findFirst().orElseThrow();
    }

    public boolean isRequestedTo(Long memberId) {
        return memberId.equals(requestTo);
    }

    /** 첫 메시지를 받는 사람의 요청함에 넣는다. */
    public void requestTo(Long memberId) {
        this.requestStatus = RequestStatus.PENDING;
        this.requestTo = memberId;
    }

    /** 자유롭게 주고받는 방으로 만든다. */
    public void open() {
        this.requestStatus = RequestStatus.OPEN;
        this.requestTo = null;
    }

    /** 기다리던 요청을 닫는다. 다른 상태면 바꾸지 않는다. */
    public void decline() {
        if (requestStatus == RequestStatus.PENDING) {
            this.requestStatus = RequestStatus.DECLINED;
        }
    }

    /** 요청받은 사람만 거절할 수 있다. */
    public void declineBy(Long memberId) {
        if (isRequestedTo(memberId)) {
            decline();
        }
    }

    public void updateLastMessageAt(LocalDateTime at) {
        this.lastMessageAt = at;
    }
}
