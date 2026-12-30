package com.back.global.exception;

import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * DB가 거부한 요청 가운데 사용자에게 알릴 수 있는 것을 오류 코드로 바꾼다.
 *
 * <p>서비스가 먼저 중복을 확인하지만, 두 요청이 동시에 오면 둘 다 그 확인을 지난다. 그때는 DB가 막는다.
 * 여기에 없는 제약은 코드 잘못이므로 바꾸지 않고 서버 오류로 남긴다.
 */
final class ConstraintErrors {

    private static final Map<String, ErrorCode> BY_CONSTRAINT = Map.of(
            "uk_member_login_id", ErrorCode.LOGIN_ID_ALREADY_EXISTS,
            "uk_member_email", ErrorCode.EMAIL_ALREADY_EXISTS,
            "uk_member_nickname", ErrorCode.NICKNAME_ALREADY_EXISTS,
            "uk_social_account_provider_user", ErrorCode.OAUTH_LOGIN_CONFLICT,
            "uk_recruitment_application_active", ErrorCode.ALREADY_APPLIED,
            "uk_verification_application_active", ErrorCode.VERIFICATION_ALREADY_PENDING,
            "uk_nickname_change_request_pending", ErrorCode.NICKNAME_CHANGE_ALREADY_PENDING,
            "uk_nickname_change_request_nickname", ErrorCode.NICKNAME_ALREADY_EXISTS);

    // PostgreSQL이 저장할 수 없는 문자(NUL 등)를 받았을 때의 SQLState.
    private static final String INVALID_CHARACTER = "22021";

    private ConstraintErrors() {
    }

    static Optional<ErrorCode> find(DataIntegrityViolationException e) {
        if (e.getMostSpecificCause() instanceof SQLException sql && INVALID_CHARACTER.equals(sql.getSQLState())) {
            return Optional.of(ErrorCode.INVALID_INPUT_VALUE);
        }
        return e.getCause() instanceof ConstraintViolationException violation
                && violation.getConstraintName() != null
                ? Optional.ofNullable(BY_CONSTRAINT.get(violation.getConstraintName()))
                : Optional.empty();
    }
}
