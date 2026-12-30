# DOMAIN-VERIFIED-PERFORMER-STATUTE

인증 연주자 도메인 구현 규칙.

> 작성일: 2026-07-15. 세부 필드·엔드포인트 시그니처는 구현 착수 시 확정하며, 변경 시 이 문서를 갱신한다.
> 상태 머신·도메인 경계·뱃지 협력 방식은 확정 규칙이다.

---

## 1. 패키지

```
com.back.domain.verifiedperformer
├── controller
├── service
├── repository
├── entity
└── dto
```

---

## 2. 상태 머신 (확정)

`VerificationStatus` (enum): `PENDING` / `APPROVED` / `REJECTED` / `REVOKED`.

```
              신청                     승인
  [없음] ───────────▶ PENDING ───────────▶ APPROVED ──철회──▶ REVOKED
                         │                                       │
                         └──거절──▶ REJECTED ──재신청(새 레코드)──┘
   어드민 직접지정 ─────────────────────────▶ APPROVED (신청서 없음)
```

* `PENDING` : 심사 대기.
* `APPROVED` : 인증됨. **뱃지 판정의 근거**.
* `REJECTED` : 거절됨. 뱃지 없음. 재신청 가능.
* `REVOKED` : 승인 후 철회됨. 뱃지 없음. 재신청 가능.

### 전이 규칙

* `PENDING → APPROVED` (어드민 승인) / `PENDING → REJECTED` (어드민 거절).
* `APPROVED → REVOKED` (어드민 철회).
* 어드민 직접지정: 신청 없이 `APPROVED` 레코드를 생성한다(`statement`/`evidenceUrls` 없음).
* **이미 종결된 상태(APPROVED·REJECTED·REVOKED)의 레코드는 재처리하지 않는다.** 위반 시 `INVALID_APPLICATION_STATE`.
* 재신청은 **새 레코드**를 만든다. 기존 레코드는 이력으로 보존한다.

### 활성 신청 유일성 (확정)

* 한 회원은 **활성 신청을 하나만** 가질 수 있다. `PENDING` 또는 `APPROVED` 레코드가 존재하면 새 신청을 거절한다.
  * `PENDING` 존재 → `VERIFICATION_ALREADY_PENDING`.
  * `APPROVED` 존재 → `VERIFICATION_ALREADY_APPROVED`.
* `REJECTED`·`REVOKED`만 있는 회원은 새 신청이 가능하다.

---

## 3. 엔티티 (초안)

### VerificationApplication

`BaseEntity` 상속(createdAt/updatedAt). 기존 엔티티 패턴 준수: `@NoArgsConstructor(access = PROTECTED)` + private 생성자 + static 팩토리, 단순 접근자는 Lombok `@Getter`, setter 금지(의도가 드러나는 변경 메서드 사용).

| 필드 | 타입 | 제약 |
|---|---|---|
| `id` | Long | PK |
| `memberId` | Long | 신청 회원. non-null |
| `statement` | String | 자기서술(지원 사유). 어드민 직접지정 시 nullable |
| `evidenceUrls` | `List<String>` | 증빙 링크. `@ElementCollection`. 직접지정 시 빈 목록 |
| `status` | VerificationStatus | `@Enumerated(STRING)`, non-null |
| `decisionReason` | String | 승인/거절/철회 사유(어드민 기록). nullable |
| `ownershipCode`, `ownershipCodeExpiresAt` | String, LocalDateTime | 계정 확인 코드와 기한. 심사 중에만 있다 |
| `checkedEvidence` | String | 관리자가 확인한 내용. ≤500, 신청자에게 보이지 않음 |
| `decidedBy` | Long | 처리한 어드민 memberId. nullable(PENDING이면 없음) |
| `decidedAt` | LocalDateTime | 처리 시각. nullable |

* `memberId`를 원시 Long으로 둘지 `Member` 연관으로 둘지는 **구현 착수 시 확정**한다.
  * domain→domain 참조는 허용되나(global→domain 금지와 다름), 느슨한 결합을 위해 Long을 우선 검토한다. 조회 시 회원 정보가 필요하면 서비스 계층에서 MEMBER 서비스로 협력한다.
* 상태 변경 메서드(초안): `approve(nickname, adminId, seenCode, checkedEvidence, now)` / `reject(adminId, reason)` / `revoke(adminId, reason)`. 팩토리: `apply(…)` / `grantByAdmin(…)`.

---

## 4. API (초안)

### 4.1 회원 API (인증 필요, principal = memberId)

* `POST /api/v1/verified-performers/applications` : 인증 신청. body `{statement, evidenceUrls[]}`. 링크는 http(s) 주소, 각 500자까지. 활성 신청 있으면 409.
* `GET /api/v1/verified-performers/applications/me` : 내 최신 신청 상태 조회. 신청 이력 없으면 빈/none 응답(정책은 구현 시 확정).

### 4.2 어드민 API (`/api/v1/admin/**`, `hasRole("ADMIN")`)

* `GET /api/v1/admin/verified-performers/applications?status=PENDING&cursor=&size=` : 상태별 신청 목록. 최근 것부터이고 커서로 이어 읽는다. `checkedEvidence`는 이 목록에만 있다.
* `POST /api/v1/admin/verified-performers/applications/{id}/approve` : 승인. body `{ownershipCode, checkedEvidence}`(§4.5).
* `POST /api/v1/admin/verified-performers/applications/{id}/reject` : 거절. body `{reason}`.
* `POST /api/v1/admin/verified-performers/applications/{id}/revoke` : 철회. body `{reason}`.
* `POST /api/v1/admin/verified-performers/grant` : 직접 지정. body `{memberId, checkedEvidence, reason?}`. `reason`만 회원에게 보인다. 활성 신청 있으면 409.

### 4.3 도메인 간 협력 (내부)

* `VerifiedPerformerService.isVerified(Long memberId) → boolean` : 그 회원에게 `APPROVED` 레코드가 있으면 true.
* MEMBER의 `MemberProfileService`가 이 메서드를 호출해 `ProfileResponse`에 `verified` 필드를 채운다. (MEMBER 도메인 구현 시 `ProfileResponse`에 `verified` 추가)

* 인증 연주자의 프로필은 비회원에게도 공개한다(2026-12-30 구현). 공개 규칙은 `DOMAIN-MEMBER-STATUTE.md` §3.2를 따른다.
  * 신청할 때 `agreedPublicProfile: true`가 필수다. 동의한 시각과 문서 버전(`ConsentPolicy`)을 그 신청에 남긴다.
  * 직접 지정된 회원은 동의한 적이 없으므로, 본인이 `POST /api/v1/verified-performers/applications/{id}/public-profile-consent`로 동의한 뒤에 공개된다. 화면에서 본 그 인증이 아니면(남의 것이거나 회수됨) 409다. 배지는 바로 보인다.
  * 동의는 그 인증에만 쓴다. 회수된 뒤 다시 인증되면 새로 받는다.
* 신청, 승인, 거절, 철회, 직접 지정은 **회원 행을 먼저 잠그고**(`MemberLocks`) 신청을 읽는다. 닉네임 변경, 탈퇴 신청과 겹쳐도 차례로 처리하기 위해서다. 가입을 마치지 않았거나 탈퇴를 신청한 회원은 인증할 수 없다(404-03).
* 승인하거나 지정할 때의 닉네임을 `approvedNickname`에 남긴다.
* 탈퇴가 확정되면 신청 내용을 지우고 인증을 끝낸다(`eraseFor`).

### 4.4 인증 연주자의 닉네임 변경 (2026-12-29 확정, 2026-12-30 구현)

* 인증된 회원의 닉네임 변경은 **관리자가 승인해야** 적용한다. 심사하는 동안 기존 닉네임, 배지, 공개 프로필을 유지한다.
* 인증할 때의 닉네임을 인증 기록에 남긴다. 변경이 승인되면 새 이름도 이력으로 남긴다.
* 신청한 닉네임은 심사가 끝날 때까지 다른 회원이 쓸 수 없다. 거절하거나 신청을 취소하면 풀린다.
* 한 회원은 심사 중인 변경 신청을 하나만 가질 수 있다. 거절할 때는 사유를 남긴다.
* 일반 회원은 지금처럼 바로 바꾼다.
* 대소문자만 바꾸는 것도 승인을 받는다. 지금과 똑같은 이름은 신청할 수 없다(400).
* 신청은 `nickname_change_request`에 남긴다. 상태는 `PENDING`, `APPROVED`, `REJECTED`, `CANCELED`다.
* 인증이 회수되거나 탈퇴를 신청하면 심사 중인 신청을 `CANCELED`로 끝낸다. 탈퇴를 취소해도 되살리지 않는다. 탈퇴가 확정되면 이력의 이름과 사유를 지우고 상태, 처리자, 시각은 남긴다.
* 회원 API(`/api/v1/members/me/nickname-change`): `POST {nickname}` 신청, `GET` 내 최근 신청(없으면 null), `DELETE /{id}` 화면에서 본 신청 취소(심사 중인 그 신청이 아니면 409).
* 관리자 API(`/api/v1/admin/nickname-changes`): `GET ?status=PENDING&cursor=&size=` 목록, `POST /{id}/approve`, `POST /{id}/reject {reason}`(사유 필수).
* **닉네임은 `MemberNicknames`로만 차지한다.** 가입, 변경, 신청, 승인이 모두 여기를 지난다. 회원과 심사 중인 신청 두 테이블에 걸친 중복이라 유니크 제약만으로는 막지 못한다. 그래서 이름을 커밋할 때까지 잠그고(`pg_advisory_xact_lock`, 키는 DB의 `lower` 결과) 두 곳을 다시 확인한다. 잠그는 순서는 회원 행, 닉네임이다.

### 4.5 신청자 본인 확인 (2026-12-29 확정, 2026-12-30 구현)

* 증빙 링크에 더해 **계정 소유를 확인한다.** 신청마다 코드를 발급하고, 신청자가 증빙으로 낸 본인 SNS나 홈페이지에 잠깐 올리면 관리자가 확인한다. 처음에는 자동으로 확인하지 않는다.
* 코드는 신청마다 다르고 7일 동안 쓴다(운영하며 조정할 값이다). 헷갈리는 글자를 뺀 32자로 만든 `ATTA-XXXX-XXXX-XXXX`다.
* 기한이 지나면 신청자가 새로 받는다(`POST /api/v1/verified-performers/applications/{id}/ownership-code`). 아직 쓸 수 있으면 그대로 돌려준다. 새로 받으면 옛 코드는 바로 쓸 수 없다. 관리자는 새로 발급할 수 없다.
* 승인할 때 관리자가 본 코드를 함께 보낸다. 지금 코드와 다르면 `OWNERSHIP_CODE_CHANGED`, 기한이 지났으면 `OWNERSHIP_CODE_EXPIRED`다.
* 처리하면 코드를 지운다.
* 계정이 없는 신청자는 소속 단체의 공식 이메일 등으로 관리자가 따로 확인하고 직접 지정한다. 심사 중인 신청이 있으면 먼저 거절해야 지정할 수 있다.
* 승인하거나 지정할 때 무엇을 확인했는지 `checkedEvidence`에 반드시 남긴다. 신청자에게는 보이지 않고, 탈퇴가 확정되면 지운다.
* 신분증은 받지 않는다.
* 인증 기준(공연 경력 등)은 정해서 신청 화면에 안내한다. 기준은 아직 정하지 않았다.

---

## 5. 에러 코드 (전역 `ErrorCode`에 추가, 도메인 전용 enum 분리는 계속 보류)

| 코드 | resultCode | HTTP | 사유 |
|---|---|---|---|
| `VERIFICATION_ALREADY_PENDING` | 409-04 | 409 | 심사 대기 중인 신청이 이미 있음 |
| `VERIFICATION_ALREADY_APPROVED` | 409-05 | 409 | 이미 인증된 회원의 재신청/직접지정 |
| `OWNERSHIP_CODE_CHANGED` | 409-31 | 409 | 관리자가 본 코드가 지금 코드가 아님 |
| `OWNERSHIP_CODE_EXPIRED` | 409-32 | 409 | 코드의 기한이 지남 |
| `INVALID_APPLICATION_STATE` | 409-06 | 409 | 이미 종결된 신청을 재처리 시도 |
| `APPLICATION_NOT_FOUND` | 404-04 | 404 | 신청 레코드 없음 |
| `NICKNAME_CHANGE_NOT_FOUND` | 404-13 | 404 | 닉네임 변경 신청 없음 |
| `NICKNAME_NEEDS_APPROVAL` | 409-17 | 409 | 인증 연주자가 닉네임을 바로 바꾸려 함 |
| `NICKNAME_APPROVAL_NOT_NEEDED` | 409-18 | 409 | 인증 연주자가 아닌 회원이 변경을 신청함 |
| `NICKNAME_CHANGE_ALREADY_PENDING` | 409-19 | 409 | 심사 중인 변경 신청이 이미 있음 |

* 번호는 현재 미사용값(404-04, 409-04~06)으로 확정. 구현 시 최종 대조.

---

## 6. 테스트 (구현 시)

* 신청 성공 / 활성 신청 중복 거절(PENDING·APPROVED)
* 승인·거절·철회 전이, 종결 상태 재처리 거절
* 어드민 직접지정(신청서 없이 APPROVED)
* 재신청(REJECTED·REVOKED → 새 레코드)
* `isVerified` 판정(APPROVED만 true)
* 권한별 접근 제어(회원 API vs 어드민 API)

---

## 7. 구현 착수 시 확정한 결정 (2026-07-16 BE 구현)

* `memberId` : **원시 Long**으로 확정(도메인 간 느슨한 결합). `Member` 연관 미사용.
* `GET .../applications/me` 이력 없음 : **HTTP 200 + `data: null`**(404 아님 — 프로필 조회의 빈 기본값 정책과 결).
* 어드민 목록 : `?status=PENDING`(기본) + Spring `Pageable`. 정렬은 `createdAt DESC, id DESC`. **id 타이브레이크**는 동시 저장(같은 순간 `createdAt`)에도 "최신"/페이지 순서가 결정적이도록 하기 위함.
* MEMBER `ProfileResponse.verified` : 추가 완료. `MemberProfileService`가 `VerifiedPerformerService.isVerified`를 호출해 채운다. 프로필 미생성 회원도 뱃지는 파생된다(어드민 직접지정 대비).
* 어드민 `grant` 시 회원 존재 검증 : 2026-12-30 도입. `MemberLocks`가 활동 중인 회원인지 확인한다.
* 요청 DTO : 신청 `ApplyRequest{statement(필수), evidenceUrls(≤10)}`, 거절/철회 `DecisionReasonRequest{reason(필수)}`, 승인 `DecisionRequest{reason?}`(본문 생략 가능), 직접지정 `GrantRequest{memberId(필수), reason?}`.
