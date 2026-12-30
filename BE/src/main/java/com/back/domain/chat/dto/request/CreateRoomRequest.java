package com.back.domain.chat.dto.request;

import com.back.domain.chat.entity.RoomType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 방 생성 요청. DIRECT 는 participantIds 에 상대 1명, GROUP 은 초기 참여자(비어도 됨). */
public record CreateRoomRequest(@NotNull RoomType type,
        @Size(max = 100, message = "한 번에 100명까지 초대할 수 있습니다.") List<@NotNull Long> participantIds,
        @Size(max = 100, message = "그룹 이름은 100자까지 쓸 수 있습니다.") String title) {

    public List<Long> participantIdsOrEmpty() {
        return participantIds == null ? List.of() : participantIds;
    }
}
