package com.back.domain.chat.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChatParticipantTest {

    @Test
    void join하면_활성상태이고_읽음커서는_null이다() {
        ChatParticipant p = ChatParticipant.join(10L, 1L);

        assertThat(p.isActive()).isTrue();
        assertThat(p.getLeftAt()).isNull();
        assertThat(p.getLastReadMessageId()).isNull();
    }

    @Test
    void leave하면_비활성_rejoin하면_다시_활성이다() {
        ChatParticipant p = ChatParticipant.join(10L, 1L);

        p.leave();
        assertThat(p.isActive()).isFalse();
        assertThat(p.getLeftAt()).isNotNull();

        p.rejoin();
        assertThat(p.isActive()).isTrue();
        assertThat(p.getLeftAt()).isNull();
    }
}
