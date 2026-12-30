# Attacca ERD

## 기준

- 기준 스키마: `BE/src/main/resources/db/migration/`
- DB: PostgreSQL 17. 현재 Flyway 마이그레이션은 `V1`~`V17`이다. `V17`은 `FILE_METADATA.state`에 `UPLOADING`을 더했다
- 총 테이블: **33개**
- 모든 주요 엔티티의 `created_at`, `updated_at`은 가독성을 위해 다이어그램에서 생략했다.
- `--` 관계는 Flyway에 명시된 물리 FK, `..` 관계는 컬럼명과 도메인 코드로 확인되는 논리 관계다.
- 다이어그램의 `enum`은 DB에서 `varchar`와 값 목록 `check` 제약이다.
- 옛 운영 MySQL에 남아 있던 `import_run`, `imported_item`은 새 스키마에 만들지 않는다.

## 전체 ERD

```mermaid
erDiagram
    MEMBER {
        bigint id PK
        varchar email UK
        varchar login_id UK
        varchar nickname UK
        enum role
        timestamp deleted_at
        timestamp withdrawal_requested_at
        varchar withdrawal_id
        boolean onboarding_complete
    }

    MEMBER_PROFILE {
        bigint id PK
        bigint member_id FK UK
        varchar bio
        varchar profile_image_key
    }

    MEMBER_PROFILE_INSTRUMENT {
        bigint member_profile_id PK, FK
        enum instrument PK
    }

    MEMBER_CONSENT {
        bigint id PK
        bigint member_id
        varchar type
        varchar version
        timestamp agreed_at
    }

    SOCIAL_ACCOUNT {
        bigint id PK
        bigint member_id FK
        enum provider
        varchar provider_user_id
    }

    FEED_POST {
        bigint id PK
        bigint author_id
        varchar content
        timestamp deleted_at
    }

    FEED_COMMENT {
        bigint id PK
        bigint post_id
        bigint author_id
        varchar content
        timestamp deleted_at
    }

    FEED_POST_LIKE {
        bigint id PK
        bigint post_id
        bigint member_id
    }

    FEED_COMMENT_LIKE {
        bigint id PK
        bigint comment_id
        bigint member_id
    }

    FEED_POST_ATTACHMENT {
        bigint id PK
        bigint post_id FK
        bigint file_metadata_id FK UK
        int display_order
    }

    PERFORMANCE {
        bigint id PK
        bigint organizer_id
        varchar title
        timestamp performed_at
        varchar venue
        varchar poster_image_key
        timestamp canceled_at
        varchar cancel_reason
        timestamp hidden_at
        varchar hidden_reason
        int content_version
        timestamp deleted_at
    }

    FOLLOW {
        bigint id PK
        bigint follower_id
        bigint followee_id
        timestamp created_at
    }

    MEMBER_BLOCK {
        bigint id PK
        bigint blocker_id
        bigint blocked_id
        timestamp created_at
    }

    REPORT {
        bigint id PK
        bigint reporter_id
        varchar target_type
        bigint target_id
        varchar reason
        varchar description
        int content_version
        bigint decision_id FK
        timestamp created_at
    }

    REPORT_DECISION {
        bigint id PK
        varchar target_type
        bigint target_id
        varchar action
        varchar reason
        int content_version
        bigint decided_by
        timestamp created_at
    }

    PERFORMANCE_SCHEDULE_CHANGE {
        bigint id PK
        bigint performance_id FK
        timestamp performed_at
        varchar venue
        timestamp changed_at
    }

    RECRUITMENT_POSTING {
        bigint id PK
        bigint author_id
        varchar title
        varchar region_code FK
        enum pay_type
        enum status
        timestamp deadline
        timestamp deleted_at
    }

    REGION {
        varchar code PK
        varchar name
        varchar parent_code FK
        int sort_order
        boolean active
    }

    RECRUITMENT_PART {
        bigint id PK
        bigint posting_id FK
        enum instrument
        int headcount
    }

    RECRUITMENT_APPLICATION {
        bigint id PK
        bigint posting_id
        bigint applicant_id
        enum instrument
        enum status
        varchar message
        enum canceled_by
        varchar cancel_reason
        timestamp canceled_at
    }

    RECRUITMENT_POSTING_ATTACHMENT {
        bigint id PK
        bigint posting_id FK
        bigint file_metadata_id FK UK
        int display_order
    }

    CHAT_ROOM {
        bigint id PK
        bigint created_by
        enum type
        varchar direct_key UK
        varchar title
        timestamp last_message_at
        enum request_status "NEW, PENDING, DECLINED, OPEN"
        bigint request_to "수락할 회원, nullable"
    }

    CHAT_INVITATION {
        bigint id PK
        bigint room_id "uk: room_id, member_id"
        bigint member_id "초대받은 회원"
        bigint inviter_id
        enum status "PENDING, DECLINED"
        timestamp created_at
    }

    CHAT_PARTICIPANT {
        bigint id PK
        bigint room_id
        bigint member_id
        bigint last_read_message_id
        timestamp left_at
    }

    CHAT_MESSAGE {
        bigint id PK
        bigint room_id
        bigint sender_id
        varchar content
        uuid client_message_id
    }

    NOTIFICATION {
        bigint id PK
        bigint recipient_id "uk: recipient_id, type, source_id"
        varchar type
        bigint source_id "지원·신청 번호"
        bigint target_id "열 공고, nullable"
        varchar subject "그때의 제목, nullable"
        varchar detail "사유, nullable"
        timestamp read_at "nullable"
        timestamp created_at
    }

    NOTIFICATION_EMAIL {
        bigint notification_id PK, FK
        varchar status "PENDING, SENT, SKIPPED, FAILED"
        int attempts
        timestamp next_attempt_at
        timestamp created_at
    }

    NOTIFICATION_EMAIL_OPT_OUT {
        bigint member_id PK
        varchar topic PK
    }

    NOTICE {
        bigint id PK
        bigint author_id
        enum type
        varchar title
        timestamp scheduled_at
        boolean pinned
        varchar cover_image_key
        varchar source_url
        timestamp deleted_at
    }

    VERIFICATION_APPLICATION {
        bigint id PK
        bigint member_id
        bigint decided_by
        enum status
        varchar statement
        timestamp decided_at
        timestamp public_consented_at
        varchar public_consent_version
        varchar approved_nickname
        varchar ownership_code "심사 중에만"
        timestamp ownership_code_expires_at
        varchar checked_evidence
    }

    NICKNAME_CHANGE_REQUEST {
        bigint id PK
        bigint member_id "회원당 PENDING 하나"
        bigint verification_id "신청할 때의 인증"
        varchar previous_nickname "탈퇴 확정 때 지움"
        varchar requested_nickname "PENDING끼리 lower 유니크"
        varchar status "PENDING, APPROVED, REJECTED, CANCELED"
        varchar decision_reason
        bigint decided_by
        timestamp decided_at
    }

    VERIFICATION_APPLICATION_EVIDENCE {
        bigint application_id FK
        varchar evidence_url
    }

    FILE_METADATA {
        bigint id PK
        bigint uploader_id
        varchar original_name
        varchar content_type
        bigint file_size
        varchar storage_key UK
        enum state
    }

    MEMBER ||--o| MEMBER_PROFILE : has
    MEMBER_PROFILE ||--o{ MEMBER_PROFILE_INSTRUMENT : selects
    MEMBER ||--o{ SOCIAL_ACCOUNT : connects

    MEMBER ||..o{ MEMBER_CONSENT : records
    MEMBER ||..o{ FEED_POST : writes
    MEMBER ||..o{ FEED_COMMENT : writes
    MEMBER ||..o{ FEED_POST_LIKE : likes
    MEMBER ||..o{ FEED_COMMENT_LIKE : likes
    FEED_POST ||..o{ FEED_COMMENT : contains
    FEED_POST ||..o{ FEED_POST_LIKE : receives
    FEED_COMMENT ||..o{ FEED_COMMENT_LIKE : receives
    FEED_POST ||--o{ FEED_POST_ATTACHMENT : attaches
    FILE_METADATA ||--o| FEED_POST_ATTACHMENT : references

    MEMBER ||..o{ PERFORMANCE : organizes
    PERFORMANCE ||--o{ PERFORMANCE_SCHEDULE_CHANGE : rescheduled
    MEMBER ||..o{ FOLLOW : follows
    MEMBER ||..o{ FOLLOW : "followed by"
    MEMBER ||..o{ MEMBER_BLOCK : blocks
    MEMBER ||..o{ REPORT : reports
    PERFORMANCE ||..o{ REPORT : reported
    REPORT_DECISION |o--o{ REPORT : closes
    PERFORMANCE ||..o{ REPORT_DECISION : decided

    MEMBER ||..o{ RECRUITMENT_POSTING : authors
    RECRUITMENT_POSTING ||--|{ RECRUITMENT_PART : seeks
    REGION ||--o{ RECRUITMENT_POSTING : located
    REGION ||--o{ REGION : contains
    RECRUITMENT_POSTING ||..o{ RECRUITMENT_APPLICATION : receives
    MEMBER ||..o{ RECRUITMENT_APPLICATION : submits
    RECRUITMENT_POSTING ||--o{ RECRUITMENT_POSTING_ATTACHMENT : attaches
    FILE_METADATA ||--o| RECRUITMENT_POSTING_ATTACHMENT : references

    MEMBER ||..o{ CHAT_ROOM : creates
    CHAT_ROOM ||..o{ CHAT_PARTICIPANT : includes
    CHAT_ROOM ||..o{ CHAT_INVITATION : invites
    MEMBER ||..o{ CHAT_INVITATION : receives
    MEMBER ||..o{ CHAT_PARTICIPANT : joins
    CHAT_ROOM ||..o{ CHAT_MESSAGE : contains
    MEMBER ||..o{ CHAT_MESSAGE : sends

    MEMBER ||..o{ NOTICE : authors
    MEMBER ||..o{ VERIFICATION_APPLICATION : submits
    MEMBER ||..o{ NICKNAME_CHANGE_REQUEST : requests
    VERIFICATION_APPLICATION ||..o{ NICKNAME_CHANGE_REQUEST : covers
    VERIFICATION_APPLICATION ||--o{ VERIFICATION_APPLICATION_EVIDENCE : includes
    MEMBER ||..o{ FILE_METADATA : uploads
    MEMBER ||..o{ NOTIFICATION : receives
    NOTIFICATION ||--o| NOTIFICATION_EMAIL : "queued as"
    MEMBER ||..o{ NOTIFICATION_EMAIL_OPT_OUT : "turns off"
