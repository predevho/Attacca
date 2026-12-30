package com.back.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/**
 * 전역 공통 에러 코드. 코드 문자열({@link #getCode()})은 enum 상수 이름을 그대로 사용한다.
 * {@code resultCode}는 {@code HTTP상태-일련번호} 형식의 문자열 코드로, Swagger/Postman 문서화와 클라이언트 식별에 사용한다.
 * (예: 400 계열 400-01, 405 계열 405-01, 500 계열 500-01)
 * 도메인별 에러 코드는 각 도메인에서 별도 enum으로 확장하거나 여기에 추가한다.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INTERNAL_SERVER_ERROR("500-01", HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),
    INVALID_INPUT_VALUE("400-01", HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    METHOD_NOT_ALLOWED("405-01", HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 HTTP 메서드입니다."),
    UNSUPPORTED_MEDIA_TYPE("415-01", HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 요청 형식입니다."),
    RESOURCE_NOT_FOUND("404-02", HttpStatus.NOT_FOUND, "요청한 리소스를 찾을 수 없습니다."),

    // --- 인증/인가 ---
    UNAUTHORIZED("401-01", HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    MALFORMED_TOKEN("401-02", HttpStatus.UNAUTHORIZED, "토큰 형식이 올바르지 않습니다."),
    INVALID_SIGNATURE("401-03", HttpStatus.UNAUTHORIZED, "토큰 서명이 유효하지 않습니다."),
    EXPIRED_TOKEN("401-04", HttpStatus.UNAUTHORIZED, "만료된 토큰입니다."),
    UNSUPPORTED_TOKEN("401-05", HttpStatus.UNAUTHORIZED, "지원하지 않는 토큰입니다."),
    INVALID_TOKEN_TYPE("401-06", HttpStatus.UNAUTHORIZED, "토큰 종류가 올바르지 않습니다."),
    LOGIN_FAILED("401-07", HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
    // 철회됐거나 이미 쓰인 refresh. 재사용이 감지되면 그 회원의 전 기기가 함께 무효화된다.
    REVOKED_TOKEN("401-09", HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요."),
    // 비밀번호를 정해진 횟수보다 많이 틀렸다. 남은 시간은 메시지에 넣는다.
    TOO_MANY_PASSWORD_ATTEMPTS("429-01", HttpStatus.TOO_MANY_REQUESTS, "비밀번호를 여러 번 틀렸습니다. 잠시 뒤에 다시 시도해 주세요."),
    FORBIDDEN("403-01", HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    // 토큰 저장소(Redis) 장애. fail-closed — 통과시키지 않는다(DOMAIN-COMMON-STATUTE §4.1).
    TOKEN_STORE_UNAVAILABLE("503-01", HttpStatus.SERVICE_UNAVAILABLE, "일시적으로 인증을 처리할 수 없습니다."),

    // --- MEMBER ---
    EMAIL_ALREADY_EXISTS("409-01", HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다."),
    NICKNAME_ALREADY_EXISTS("409-02", HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
    LOGIN_ID_ALREADY_EXISTS("409-03", HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다."),
    WITHDRAWAL_IN_PROGRESS("409-16", HttpStatus.CONFLICT, "탈퇴를 취소할 수 있는 기간이 지나 계정을 정리하고 있습니다. 한 시간쯤 뒤에 다시 가입할 수 있습니다."),
    WITHDRAWAL_TICKET_EXPIRED("401-11", HttpStatus.UNAUTHORIZED, "탈퇴를 취소할 시간이 지났습니다. 다시 로그인해 주세요."),
    MEMBER_NOT_FOUND("404-03", HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),

    // --- 이메일 확인 ---
    EMAIL_CODE_INVALID("400-11", HttpStatus.BAD_REQUEST, "코드가 올바르지 않거나 시간이 지났습니다. 여러 번 틀렸다면 코드를 다시 받아 주세요."),
    EMAIL_TICKET_EXPIRED("400-12", HttpStatus.BAD_REQUEST, "이메일을 확인한 지 오래됐습니다. 이메일부터 다시 확인해 주세요."),
    TOO_MANY_EMAIL_CODES("429-02", HttpStatus.TOO_MANY_REQUESTS, "메일을 너무 자주 요청했습니다. 잠시 뒤에 다시 시도해 주세요."),
    MAIL_UNAVAILABLE("503-02", HttpStatus.SERVICE_UNAVAILABLE, "지금은 메일을 보낼 수 없습니다. 잠시 뒤에 다시 시도해 주세요."),

    // --- OAuth(소셜) ---
    OAUTH_EMAIL_UNVERIFIED("401-08", HttpStatus.UNAUTHORIZED, "소셜 계정의 이메일이 확인되지 않았습니다."),
    OAUTH_LINK_REQUIRED("409-15", HttpStatus.CONFLICT, "같은 이메일로 가입한 계정이 있습니다. 가입할 때 쓴 방법으로 로그인해 주세요."),
    OAUTH_LINK_EXPIRED("401-10", HttpStatus.UNAUTHORIZED, "연결할 시간이 지났습니다. 소셜 로그인을 다시 시작해 주세요."),
    OAUTH_LOGIN_CONFLICT("409-14", HttpStatus.CONFLICT, "로그인 요청이 겹쳤습니다. 다시 로그인해 주세요."),
    OAUTH_PROVIDER_ERROR("502-01", HttpStatus.BAD_GATEWAY, "소셜 로그인 제공자 연동에 실패했습니다."),

    // --- VERIFIED-PERFORMER(인증 연주자) ---
    VERIFICATION_ALREADY_PENDING("409-04", HttpStatus.CONFLICT, "이미 심사 대기 중인 신청이 있습니다."),
    VERIFICATION_ALREADY_APPROVED("409-05", HttpStatus.CONFLICT, "이미 인증된 회원입니다."),
    INVALID_APPLICATION_STATE("409-06", HttpStatus.CONFLICT, "이미 종결된 신청은 다시 처리할 수 없습니다."),
    APPLICATION_NOT_FOUND("404-04", HttpStatus.NOT_FOUND, "인증 신청을 찾을 수 없습니다."),
    NICKNAME_CHANGE_NOT_FOUND("404-13", HttpStatus.NOT_FOUND, "닉네임 변경 신청을 찾을 수 없습니다."),
    NICKNAME_NEEDS_APPROVAL("409-17", HttpStatus.CONFLICT, "인증 연주자의 닉네임은 관리자가 승인해야 바뀝니다. 변경을 신청해 주세요."),
    NICKNAME_APPROVAL_NOT_NEEDED("409-18", HttpStatus.CONFLICT, "인증 연주자가 아니면 승인 없이 바로 바꿀 수 있습니다."),
    NICKNAME_CHANGE_ALREADY_PENDING("409-19", HttpStatus.CONFLICT, "이미 심사 중인 닉네임 변경이 있습니다."),

    // --- 파일 저장 ---
    INVALID_FILE("400-02", HttpStatus.BAD_REQUEST, "올바르지 않은 파일입니다."),
    INVALID_ATTACHMENT_TYPE("400-08", HttpStatus.BAD_REQUEST, "지원하지 않는 첨부 파일 형식입니다."),
    ATTACHMENT_TOO_LARGE("400-09", HttpStatus.BAD_REQUEST, "첨부 파일 크기가 제한을 초과했습니다."),
    ATTACHMENT_LIMIT_EXCEEDED("400-10", HttpStatus.BAD_REQUEST, "첨부 파일은 최대 5개까지 추가할 수 있습니다."),
    FILE_NOT_FOUND("404-01", HttpStatus.NOT_FOUND, "파일을 찾을 수 없습니다."),
    ATTACHMENT_NOT_OWNED("403-04", HttpStatus.FORBIDDEN, "본인이 업로드한 첨부 파일만 사용할 수 있습니다."),
    ATTACHMENT_NOT_TEMPORARY("409-13", HttpStatus.CONFLICT, "게시글에 연결할 수 없는 첨부 파일입니다."),
    UPLOAD_NOT_RECEIVED("409-35", HttpStatus.CONFLICT, "파일이 아직 올라오지 않았습니다. 다시 올려 주세요."),
    UPLOAD_EXPIRED("409-36", HttpStatus.CONFLICT, "올릴 수 있는 시간이 지났습니다. 다시 올려 주세요."),
    TOO_MANY_UPLOADS("429-03", HttpStatus.TOO_MANY_REQUESTS, "올려 두고 쓰지 않은 파일이 너무 많습니다. 내일 다시 올려 주세요."),
    FILE_UPLOAD_FAILED("500-02", HttpStatus.INTERNAL_SERVER_ERROR, "파일 업로드에 실패했습니다."),

    // --- FEED ---
    POST_NOT_FOUND("404-05", HttpStatus.NOT_FOUND, "게시글을 찾을 수 없습니다."),
    COMMENT_NOT_FOUND("404-06", HttpStatus.NOT_FOUND, "댓글을 찾을 수 없습니다."),

    // --- PERFORMANCE ---
    PERFORMANCE_NOT_FOUND("404-07", HttpStatus.NOT_FOUND, "공연을 찾을 수 없습니다."),
    PERFORMANCE_CANCELED("409-27", HttpStatus.CONFLICT, "취소된 공연은 바꾸거나 다시 취소할 수 없습니다."),

    // --- RECRUITMENT(구인) ---
    RECRUITMENT_NOT_FOUND("404-08", HttpStatus.NOT_FOUND, "구인 공고를 찾을 수 없습니다."),
    RECRUITMENT_APPLICATION_NOT_FOUND("404-09", HttpStatus.NOT_FOUND, "지원 내역을 찾을 수 없습니다."),
    RECRUITMENT_CLOSED("409-07", HttpStatus.CONFLICT, "마감된 공고에는 지원할 수 없습니다."),
    ALREADY_APPLIED("409-08", HttpStatus.CONFLICT, "이미 지원한 공고입니다."),
    CANNOT_APPLY_OWN_RECRUITMENT("409-09", HttpStatus.CONFLICT, "본인이 올린 공고에는 지원할 수 없습니다."),
    RECRUITMENT_PART_FULL("409-21", HttpStatus.CONFLICT, "이 파트는 모집 인원이 모두 찼습니다."),
    RECRUITMENT_PART_NOT_FOUND("409-22", HttpStatus.CONFLICT, "이 공고에서 모집하지 않는 파트입니다. 공고를 다시 확인해 주세요."),
    RECRUITMENT_PART_IN_USE("409-23", HttpStatus.CONFLICT, "지원자가 있는 파트는 뺄 수 없습니다."),
    RECRUITMENT_HEADCOUNT_TOO_SMALL("409-24", HttpStatus.CONFLICT, "모집 인원을 이미 확정한 인원보다 줄일 수 없습니다."),
    RECRUITMENT_APPLICANT_INACTIVE("409-25", HttpStatus.CONFLICT, "탈퇴했거나 탈퇴를 신청한 회원이라 수락할 수 없습니다."),
    REGION_NOT_AVAILABLE("409-26", HttpStatus.CONFLICT, "고를 수 없는 지역입니다. 지역을 다시 골라 주세요."),
    RECRUITMENT_INVALID_APPLICATION_STATE("409-10", HttpStatus.CONFLICT, "이미 처리된 지원은 다시 처리할 수 없습니다."),

    // --- CHAT(채팅) ---
    CHAT_ROOM_NOT_FOUND("404-10", HttpStatus.NOT_FOUND, "채팅방을 찾을 수 없습니다."),
    CHAT_MESSAGE_NOT_FOUND("404-11", HttpStatus.NOT_FOUND, "메시지를 찾을 수 없습니다."),
    NOT_ROOM_PARTICIPANT("403-03", HttpStatus.FORBIDDEN, "채팅방 참여자만 접근할 수 있습니다."),
    CHAT_MESSAGE_ID_REUSED("409-20", HttpStatus.CONFLICT, "이미 다른 메시지에 쓴 번호입니다. 다시 써서 보내 주세요."),
    CHAT_INVALID_PARTICIPANTS("400-03", HttpStatus.BAD_REQUEST, "채팅 참여자 구성이 올바르지 않습니다."),
    // 화면은 채팅의 403을 "방에 들어갈 수 없음", 409를 "계정이 바뀜"으로 읽는다. 보낼 수 없는 것은 422로 구분한다.
    // 차단인지 탈퇴인지 드러나지 않게 이유를 말하지 않는다.
    CHAT_NOT_ALLOWED("422-01", HttpStatus.UNPROCESSABLE_ENTITY, "지금은 이 회원에게 메시지를 보낼 수 없습니다."),
    CHAT_REQUEST_WAITING("422-02", HttpStatus.UNPROCESSABLE_ENTITY, "상대가 요청을 수락하면 메시지를 더 보낼 수 있습니다."),
    CHAT_REQUEST_NOT_ACCEPTED("422-03", HttpStatus.UNPROCESSABLE_ENTITY, "요청을 수락한 뒤에 답할 수 있습니다."),
    CHAT_INVITE_NOT_ALLOWED("422-04", HttpStatus.UNPROCESSABLE_ENTITY, "지금은 초대할 수 없는 회원이 있습니다."),
    CHAT_INVITATION_NOT_FOUND("422-05", HttpStatus.UNPROCESSABLE_ENTITY, "취소되었거나 이미 답한 초대입니다."),
    CONSENT_REQUIRED("400-04", HttpStatus.BAD_REQUEST, "이용약관과 개인정보 수집·이용에 동의해야 가입할 수 있습니다."),
    CURRENT_PASSWORD_MISMATCH("400-05", HttpStatus.BAD_REQUEST, "현재 비밀번호가 일치하지 않습니다."),
    PASSWORD_UNCHANGED("400-06", HttpStatus.BAD_REQUEST, "지금과 다른 비밀번호를 입력해 주세요."),
    PASSWORD_NOT_SET("400-07", HttpStatus.BAD_REQUEST, "소셜 로그인 전용 계정은 비밀번호를 바꿀 수 없습니다."),

    // --- FOLLOW(팔로우) ---
    CANNOT_FOLLOW_SELF("409-33", HttpStatus.CONFLICT, "나를 팔로우할 수는 없습니다."),
    // 어느 쪽이 차단했는지 드러나지 않게 이유를 말하지 않는다.
    FOLLOW_NOT_ALLOWED("403-06", HttpStatus.FORBIDDEN, "지금은 이 회원을 팔로우할 수 없습니다."),

    // --- BLOCK(차단) ---
    CANNOT_BLOCK_SELF("409-34", HttpStatus.CONFLICT, "나를 차단할 수는 없습니다."),

    // --- REPORT(신고) ---
    REPORT_TARGET_NOT_FOUND("404-14", HttpStatus.NOT_FOUND, "신고할 대상을 찾을 수 없습니다."),
    REPORT_OWN_CONTENT("409-28", HttpStatus.CONFLICT, "내가 올린 것은 신고할 수 없습니다."),
    ALREADY_REPORTED("409-29", HttpStatus.CONFLICT, "이미 신고했습니다. 관리자가 확인하고 있습니다."),
    OWNERSHIP_CODE_CHANGED("409-31", HttpStatus.CONFLICT, "신청자가 코드를 새로 받았습니다. 새 코드로 다시 확인해 주세요."),
    OWNERSHIP_CODE_EXPIRED("409-32", HttpStatus.CONFLICT, "코드의 기한이 지났습니다. 신청자가 새 코드를 받아야 합니다."),
    REPORT_OWN_CASE("403-05", HttpStatus.FORBIDDEN, "내가 올린 것에 대한 신고는 다른 관리자가 처리합니다."),
    REPORT_CASE_CHANGED("409-30", HttpStatus.CONFLICT, "보는 사이 내용이나 처리 상태가 바뀌었습니다. 다시 확인해 주세요."),

    // --- NOTICE(공지·소식·운영 일정) ---
    NOTICE_NOT_FOUND("404-12", HttpStatus.NOT_FOUND, "공지를 찾을 수 없습니다."),

    // --- IMPORT(외부 반입) ---
    ;

    private final String resultCode;
    private final HttpStatus status;
    private final String message;

    /** 에러 코드 문자열. enum 상수 이름을 그대로 사용한다. */
    public String getCode() {
        return name();
    }
}
