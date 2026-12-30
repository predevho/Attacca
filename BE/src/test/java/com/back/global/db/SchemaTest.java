package com.back.global.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.back.domain.chat.entity.InvitationStatus;
import com.back.domain.chat.entity.RequestStatus;
import com.back.domain.chat.entity.RoomType;
import com.back.domain.member.entity.ConsentType;
import com.back.domain.member.entity.Instrument;
import com.back.domain.member.entity.OAuthProvider;
import com.back.domain.notice.entity.NoticeType;
import com.back.domain.notification.entity.EmailTopic;
import com.back.domain.notification.entity.NotificationType;
import com.back.domain.report.entity.DecisionAction;
import com.back.domain.report.entity.ReportReason;
import com.back.domain.report.entity.ReportTargetType;
import com.back.domain.recruitment.entity.CancelParty;
import com.back.domain.recruitment.entity.RecruitmentApplicationStatus;
import com.back.domain.recruitment.entity.PayType;
import com.back.domain.recruitment.entity.RecruitmentStatus;
import com.back.domain.verifiedperformer.entity.NicknameChangeStatus;
import com.back.domain.verifiedperformer.entity.VerificationStatus;
import com.back.global.security.Role;
import com.back.global.storage.metadata.AttachmentState;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Hibernate의 스키마 확인은 테이블·열·자료형만 본다. 제약은 여기서 확인한다. */
@DataJpaTest
class SchemaTest {

    private static final Pattern QUOTED = Pattern.compile("'([A-Z_]+)'");

    private static final Map<String, Class<? extends Enum<?>>> ENUM_CHECKS = Map.ofEntries(
            Map.entry("ck_member_role", Role.class),
            Map.entry("ck_member_consent_type", ConsentType.class),
            Map.entry("ck_member_profile_instrument", Instrument.class),
            Map.entry("ck_social_account_provider", OAuthProvider.class),
            Map.entry("ck_verification_application_status", VerificationStatus.class),
            Map.entry("ck_nickname_change_request_status", NicknameChangeStatus.class),
            Map.entry("ck_file_metadata_state", AttachmentState.class),
            Map.entry("ck_recruitment_posting_status", RecruitmentStatus.class),
            Map.entry("ck_recruitment_posting_pay_type", PayType.class),
            Map.entry("ck_recruitment_part_instrument", Instrument.class),
            Map.entry("ck_recruitment_application_instrument", Instrument.class),
            Map.entry("ck_recruitment_application_canceled_by", CancelParty.class),
            Map.entry("ck_recruitment_application_status", RecruitmentApplicationStatus.class),
            Map.entry("ck_notice_type", NoticeType.class),
            Map.entry("ck_notification_type", NotificationType.class),
            Map.entry("ck_notification_email_opt_out_topic", EmailTopic.class),
            Map.entry("ck_report_target_type", ReportTargetType.class),
            Map.entry("ck_report_reason", ReportReason.class),
            Map.entry("ck_report_decision_target_type", ReportTargetType.class),
            Map.entry("ck_report_decision_action", DecisionAction.class),
            Map.entry("ck_chat_room_type", RoomType.class),
            Map.entry("ck_chat_room_request_status", RequestStatus.class),
            Map.entry("ck_chat_invitation_status", InvitationStatus.class));

    @Autowired JdbcTemplate jdbc;

    @Test
    void 값_목록_제약은_자바_enum과_같다() {
        Map<String, Set<String>> inDatabase = jdbc.query(
                "select conname, pg_get_constraintdef(oid) as definition from pg_constraint "
                        + "where contype = 'c' and connamespace = 'public'::regnamespace "
                        + "and conname not in ('ck_member_email_lower', 'ck_member_withdrawal', 'ck_verification_application_public_consent', "
                        + "'ck_recruitment_part_headcount', 'ck_recruitment_application_cancel', 'ck_performance_cancel', 'ck_performance_hidden', "
                        + "'ck_notification_email_status', 'ck_verification_application_code', 'ck_follow_not_self', 'ck_member_block_not_self', 'ck_chat_room_request', 'ck_chat_invitation_inviter')",
                (row, index) -> Map.entry(row.getString("conname"), quoted(row.getString("definition"))))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        Map<String, Set<String>> inCode = ENUM_CHECKS.entrySet().stream().collect(Collectors.toMap(
                Map.Entry::getKey, entry -> names(entry.getValue())));

        assertThat(inDatabase).isEqualTo(inCode);
    }

    @Test
    void 이메일은_소문자가_아니면_저장되지_않는다() {
        assertThatThrownBy(() -> insertMember("Kim@attacca.com", "김첼로"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_member_email_lower");
    }

    @Test
    void 대소문자만_다른_닉네임은_저장되지_않는다() {
        insertMember("a@attacca.com", "Cello");

        assertThatThrownBy(() -> insertMember("b@attacca.com", "cELLO"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_member_nickname");
    }

    @Test
    void 끝난_지원은_여러_개_남고_살아_있는_지원은_하나뿐이다() {
        insertApplication("WITHDRAWN");
        insertApplication("REJECTED");
        insertApplication("PENDING");

        assertThatThrownBy(() -> insertApplication("ACCEPTED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_recruitment_application_active");
    }

    @Test
    void 취소된_지원에는_누가_언제_왜가_모두_있어야_한다() {
        assertThatThrownBy(() -> insertApplication("CANCELED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_recruitment_application_cancel");
    }

    @Test
    void 취소된_공연에는_시각과_사유가_모두_있어야_한다() {
        assertThatThrownBy(() -> jdbc.update("insert into performance (organizer_id, title, performed_at, venue, canceled_at) "
                + "values (1, '공연', now(), '홀', now())"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_performance_cancel");
    }

    @Test
    void 끝난_인증_신청은_여러_개_남고_살아_있는_신청은_하나뿐이다() {
        insertVerification("REJECTED");
        insertVerification("REVOKED");
        insertVerification("APPROVED");

        assertThatThrownBy(() -> insertVerification("PENDING"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_verification_application_active");
    }

    @Test
    void 테스트는_운영과_같은_시간대에서_돈다() {
        assertThat(TimeZone.getDefault().getID()).isEqualTo("Asia/Seoul");
    }

    private void insertMember(String email, String nickname) {
        jdbc.update("insert into member (email, nickname, role, onboarding_complete) values (?, ?, 'USER', true)",
                email, nickname);
    }

    private void insertApplication(String status) {
        jdbc.update("insert into recruitment_application (posting_id, applicant_id, instrument, message, status, created_at) "
                + "values (1, 1, 'CELLO', '지원합니다', ?, now())", status);
    }

    private void insertVerification(String status) {
        jdbc.update("insert into verification_application (member_id, status) values (1, ?)", status);
    }

    private static Set<String> quoted(String definition) {
        return QUOTED.matcher(definition).results().map(match -> match.group(1)).collect(Collectors.toSet());
    }

    private static Set<String> names(Class<? extends Enum<?>> type) {
        return Arrays.stream(type.getEnumConstants()).map(Enum::name).collect(Collectors.toSet());
    }
}
