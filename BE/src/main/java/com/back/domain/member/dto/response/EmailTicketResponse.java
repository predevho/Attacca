package com.back.domain.member.dto.response;

/** 이메일을 확인했다는 증표와 남은 시간(초). 가입이나 비밀번호 재설정 요청에 넣는다. */
public record EmailTicketResponse(String emailTicket, long expiresIn) {
}
