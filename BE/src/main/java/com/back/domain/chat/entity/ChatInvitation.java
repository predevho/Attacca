package com.back.domain.chat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 아직 참여하지 않은 단체방 초대. 저장과 변경은 겹친 요청에도 안전하도록 저장소의 쿼리로만 한다. */
@Entity
@Table(name = "chat_invitation", uniqueConstraints = @UniqueConstraint(columnNames = {"roomId", "memberId"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatInvitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long roomId;

    /** 초대받은 회원. */
    @Column(nullable = false)
    private Long memberId;

    /** 거절한 뒤 초대한 사람이 나갔으면 null이다. */
    private Long inviterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private InvitationStatus status;

    @Column(nullable = false)
    private LocalDateTime createdAt;
}
