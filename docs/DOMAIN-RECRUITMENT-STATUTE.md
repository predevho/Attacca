# DOMAIN-RECRUITMENT-STATUTE

구인(연주자 모집) 도메인 구현 규칙.

> 작성일: 2026-07-22. 기준 spec: `docs/superpowers/specs/2026-07-22-recruitment-design.md`.
> 등록 자격·soft delete·상태머신·도메인 경계·페이징은 확정 규칙이다. 세부 시그니처는 구현 태스크에서 확정하며, 변경 시 이 문서를 갱신한다.

---

## 1. 패키지

```
com.back.domain.recruitment
├── controller
├── service
├── repository
├── entity
└── dto
```

---

## 2. 엔티티

`BaseEntity` 상속(createdAt/updatedAt). 기존 패턴 준수: `@NoArgsConstructor(access = PROTECTED)` + private 생성자 + static 팩토리, 단순 접근자는 Lombok `@Getter`, setter 금지(의도가 드러나는 변경 메서드).

### 2.1 RecruitmentPosting (soft delete)

| 필드 | 타입 | 제약 |
|---|---|---|
| `id` | Long | PK |
| `authorId` | Long | 공고 작성자. non-null |
| `title` | String | non-null, ≤100 |
| `description` | String | 모집 상세. ≤2000, nullable |
| `parts` | List\<RecruitmentPart\> | 모집 파트. 하나 이상. 규칙은 §2.3 |
| `regionCode` | String | 활동 지역(`region.code`). 옛 공고만 null. §2.4 |
| `location` | String | 자세한 위치. ≤200, nullable |
| `payType` | enum(`PAID`/`UNPAID`/`NEGOTIABLE`) | 보수 구분. 옛 공고만 null |
| `fee` | String | 금액과 조건(예: "회당 5만원"). ≤200, nullable |
| `deadline` | LocalDateTime | 모집 마감 일시. nullable(상시 모집 허용) |
| `status` | enum(`OPEN`/`CLOSED`) | 기본 OPEN |
| `deletedAt` | LocalDateTime | soft delete 마킹. null=미삭제 |

* `Instrument`는 MEMBER 프로필의 enum 21종을 **재사용**(어휘 통일, 악기별 필터/매칭). 도메인 간 연관 매핑이 아닌 값(enum) 재사용이므로 경계 위반이 아니다.
* 팩토리: `create(authorId, RecruitmentDetails)`. 작성자가 적는 내용은 `RecruitmentDetails` 하나로 묶는다.
* 변경 메서드: `edit(...)`(본문 전체 교체, PUT 시맨틱), `close()`(status→CLOSED), `delete()`(deletedAt=now), `isDeleted()`.
* 파생 판정: `isClosed(now)` = `status == CLOSED || (deadline != null && now >= deadline)`. 상태 필드 자체는 수동 전환만 한다(자동으로 CLOSED로 바꾸지 않음).
* `authorId`는 원시 Long. 작성자 정보가 필요하면 서비스 계층에서 MEMBER 서비스로 협력한다.

### 2.2 RecruitmentApplication (soft delete 없음 — 철회는 상태)

| 필드 | 타입 | 제약 |
|---|---|---|
| `id` | Long | PK |
| `postingId` | Long | 대상 공고. non-null |
| `applicantId` | Long | 지원자. non-null |
| `instrument` | enum | 지원한 악기. non-null |
| `message` | String | 지원 메시지. ≤1000, non-null |
| `status` | enum(`PENDING`/`ACCEPTED`/`REJECTED`/`WITHDRAWN`/`CANCELED`) | 기본 PENDING |
| `canceledBy`, `cancelReason`, `canceledAt` | enum(`APPLICANT`/`AUTHOR`), String ≤500, LocalDateTime | `CANCELED`일 때만 셋 다 있다(DB 제약) |

* 팩토리: `apply(postingId, applicantId, instrument, message)`(PENDING 시작).
* 변경 메서드: `accept()`, `reject()`, `withdraw()` — 각각 **PENDING에서만 전이**, 아니면 `BusinessException(RECRUITMENT_INVALID_APPLICATION_STATE)`. `cancel(by, reason, now)`은 **ACCEPTED에서만** 된다.

### 2.3 악기별 모집 (2026-12-29 확정, 2026-12-30 구현)

`RecruitmentPart(instrument, headcount)`에 둔다. 인원은 1~999 또는 미정(null)이다.

* 공고는 악기마다 모집 인원을 가진다(예: 바이올린 2명, 첼로 1명). 인원은 미정으로 둘 수 있다. 한 공고에 같은 악기를 두 번 넣지 않는다.
* 지원할 때 공고에 있는 악기 하나를 고른다. 활성 지원은 지금처럼 **공고당 하나**다.
* 악기별로 확정(수락) 인원, 모집 인원, 지원 수를 나눠 보여준다(예: 바이올린 확정 1/2 · 지원 5명). 지원 수는 `PENDING`과 `ACCEPTED`의 합이다.
* **수락한 인원이 모집 인원에 도달한 악기만** 새 지원을 막는다. 대기 중인 지원 수로는 막지 않는다. 확정 인원이 줄면 다시 받는다.
* 악기가 차도 기존 `PENDING` 지원은 자동으로 거절하지 않는다.
* 모집 인원을 넘겨 수락할 수 없다. 더 뽑으려면 작성자가 인원을 먼저 늘린다. 동시에 수락해도 넘지 않도록 **공고 행을 잠그고** 센다. 지원·수락·거절·철회·취소와 공고 수정·마감·삭제가 모두 같은 행을 잠근다. 회원 행이 필요하면 회원을 먼저 잠근다.
* 인원이 미정인 악기는 자동으로 막지 않는다. 모든 악기가 차면 목록에 모집 완료로 표시한다.
* 활성 지원이 있는 악기는 공고를 수정할 때 뺄 수 없고, 모집 인원을 이미 확정한 인원보다 줄일 수 없다.
* 탈퇴를 신청한 지원자는 수락할 수 없다(`RECRUITMENT_APPLICANT_INACTIVE`).
* 공고 본문, 파트, 지원 수를 나눠 읽으므로 상세와 목록은 같은 시점(`REPEATABLE READ`)으로 읽는다. 그 사이 공고가 바뀌면 새 파트에 옛 인원이 붙는다.
* 옛 자료(`V6__recruitment_parts.sql`): 악기가 하나인 공고는 그 악기로 옮긴다. 악기가 여럿인 공고에 지원이 남아 있으면 어느 악기인지 알 수 없으므로 이전을 멈춘다. 악기가 여럿인 공고의 총인원은 나눌 수 없어 미정으로 둔다.

### 2.4 지역과 보수 (2026-12-29 확정, 2026-12-30 구현)

* 지역 코드 표를 DB에 둔다(코드, 이름, 상위 지역, 사용 여부). 공고는 가장 아래 단계의 코드 하나만 저장하고 시·도는 상위 지역으로 알아낸다.
* 폐지된 지역은 새로 고를 수 없다. 이미 쓰던 공고에는 그대로 보이고, 지역을 바꾸지 않는 수정도 된다. 행정구역이 나뉘거나 합쳐지면 새 코드를 더하고 옛 코드의 상위 지역은 고치지 않는다.
* 지역은 시·도와 시·군·구를 목록에서 고르고, 자세한 위치는 지금의 `location`에 글로 적는다. "온라인"과 "전국"도 고를 수 있다.
* 보수는 유급·무급·협의 중에서 고르고, 금액과 조건은 지금의 `fee`에 글로 적는다.
* 새 공고와 수정에는 지역과 보수 구분이 꼭 있어야 한다. 고르게 하기 전의 공고는 비어 있고, 다음에 수정할 때 고른다. 옛 글에서 짐작해 채우지 않는다.
* 목록에서 지역과 보수 종류로 걸러 볼 수 있다. 악기 조건과 함께 쓸 수 있다.
  * 시·도를 고르면 그 시·도와 아래 시·군·구의 공고가 나온다. 시·군·구를 고르면 그곳의 공고와 그 시·도 전체로 올린 공고가 나온다. 온라인과 전국 공고는 따로 골라야 나온다.
* 지역 목록은 마이그레이션(`V7__recruitment_region_and_pay.sql`)으로만 바꾸며, 서버는 뜰 때 읽는다(`RegionCatalog`). 배포 중에 새 서버가 더한 지역을 옛 서버가 만나면 다시 읽는다. 세종은 시·군·구 단계가 없고, 일반구는 시로 묶었다.
* 상세 주소는 요구하지 않는다. 공고가 비회원에게 공개되므로 등록 화면에서 개인 주소를 적지 말라고 안내한다.

---

## 3. 등록 자격 & 권한 규칙 (확정)

### 3.1 공고(Posting)

| 행위 | 자격 | 위반 시 |
|---|---|---|
| 등록 | **인증 회원 누구나**(PERFORMANCE와 달리 인증 연주자 게이팅 없음) | — |
| 수정 | 작성자 본인 | `FORBIDDEN`(403-01) |
| 마감(CLOSED) | 작성자 본인 | `FORBIDDEN`(403-01) |
| 삭제(soft) | 작성자 또는 `ROLE_ADMIN`(모더레이션) | `FORBIDDEN`(403-01) |
| 조회·목록 | 누구나. 비회원에게 주는 것은 §3.4 | — |

* 어드민 판정은 컨트롤러가 `Authentication`의 authority에 `ROLE_ADMIN` 포함 여부로 계산해 서비스에 전달한다(FEED/PERFORMANCE와 동일 패턴).
* 어드민 전용 경로(`/api/admin/**`)는 두지 않는다. 모더레이션 삭제는 동일 엔드포인트에서 principal의 역할로 판정한다.

### 3.2 지원(Application)

- 상태: `PENDING` → `ACCEPTED`/`REJECTED`(공고 작성자) / `WITHDRAWN`(지원자, PENDING에서만). `ACCEPTED` → `CANCELED`(양쪽, §3.3).
- **활성 지원(PENDING/ACCEPTED) 유일**: 같은 공고에 활성 지원이 이미 있으면 재지원 불가(`ALREADY_APPLIED`, 409). `REJECTED`/`WITHDRAWN`/`CANCELED` 뒤엔 재지원(새 레코드) 허용(VERIFIED-PERFORMER의 활성신청 유일 판정 패턴 재사용).
  - 공고 행을 잠근 뒤에 확인하므로 동시에 지원해도 하나만 받는다. DB의 부분 유니크 인덱스도 함께 막는다.
- 공고가 CLOSED/마감돼도 **기존 PENDING 지원은 유지**되고 작성자가 계속 수락/거절 가능. **신규 지원만** 차단.

| 행위 | 자격 | 조건 | 위반 시 |
|---|---|---|---|
| 지원 | 인증 회원(본인 공고 제외) | 공고 지원가능, 활성 지원 없음 | 자기지원 `CANNOT_APPLY_OWN_RECRUITMENT` / 마감 `RECRUITMENT_CLOSED` / 중복 `ALREADY_APPLIED` (각 409) |
| 수락·거절 | 공고 작성자 | 대상 PENDING | `FORBIDDEN`(403-01) / `RECRUITMENT_INVALID_APPLICATION_STATE`(409-10) |
| 철회 | 지원자 본인 | PENDING에서만 | `FORBIDDEN`(403-01) / `RECRUITMENT_INVALID_APPLICATION_STATE`(409-10) |
| 지원자 목록 조회 | 공고 작성자만 | — | `FORBIDDEN`(403-01) |
| 내 지원 목록 조회 | 지원자 본인 | — | — |

* 지원 가능 조건 = `status == OPEN` **그리고** (`deadline == null` 또는 `now < deadline`), 즉 `!posting.isClosed(now)`.

### 3.3 수락 후 취소 (2026-12-29 확정, 2026-12-30 구현)

* 수락된 지원은 **지원자와 공고 작성자가 각각** 취소할 수 있다. 상대의 동의는 필요 없고 사유는 반드시 적는다.
* 누가, 언제, 왜 취소했는지 남기고 상대에게 보여준다. 취소는 삭제가 아니라 상태로 표현하며, 수락 전 철회(`WITHDRAWN`)·거절(`REJECTED`)과 구분한다.
* 취소하면 그 악기의 확정 인원이 줄고 자리가 다시 열린다. 마감 기한이 지났거나 공고를 닫았으면 새 지원은 열리지 않지만, 작성자는 남아 있는 `PENDING` 지원을 수락할 수 있다.
* 공고를 닫았거나 지운 뒤에도 취소할 수 있다.
* 상대에게 사유와 함께 알린다(`docs/DOMAIN-NOTIFICATION-STATUTE.md`). 공고를 지운 뒤의 취소도 알림에서 사유를 볼 수 있다. 지원 현황 화면에도 취소 사실과 사유를 보여준다.
* 수락·거절·취소는 지원자와 작성자의 회원 행을 번호 순서로 잠근 뒤 공고를 잠근다.

### 3.4 비회원 공개 (2026-12-29 확정, 2026-12-30 구현)

* 공고 목록과 상세는 비회원에게도 공개한다. `/api/v1/public/recruitments` 아래에 읽기 전용으로 둔다.
* 회원용 주소와 나눈다. 한 주소에서 둘 다 받으면 토큰이 만료된 회원이 401 대신 비회원 응답을 받아 토큰을 다시 발급받지 못한다.
* 비회원 응답의 작성자는 **닉네임과 배지만** 싣는다(`PublicRecruitmentResponse.Author`). 회원 id와 사진은 인증 연주자라도 싣지 않는다.
* 첨부 파일도 공개한다. 등록 화면에 공고와 첨부가 공개된다는 점과 연락처·집 주소를 적지 말라는 안내를 보여준다.
* 지원, 지원 현황, 작성자 프로필은 로그인한 회원만 이용한다.
* 삭제한 공고는 공개 조회에서도 제외한다.

### 3.5 작성자의 탈퇴 (2026-12-30 구현)

* 작성자가 탈퇴를 신청하면 공고를 목록과 상세에서 감추고 새 지원을 막는다(`RECRUITMENT_NOT_FOUND`). 공고 자체는 바꾸지 않으므로 탈퇴를 취소하면 마감 여부와 기한이 그대로 돌아온다.
* 탈퇴가 확정되면 모집 중이던 공고를 모두 마감한다. 공고는 남고 작성자는 "탈퇴한회원"으로 보인다.
* 지원할 때는 지원자와 작성자를 id 순서로 잠근 뒤 공고를 잠그고, 작성자가 탈퇴를 신청했는지 다시 본다.
* 수락·거절도 작성자를 먼저 잠근다. 기다리는 사이 작성자가 탈퇴를 신청했으면 처리하지 않는다(`RECRUITMENT_NOT_FOUND`).
* 지원자의 내 지원 목록에는 공고의 상태(`postingState`)를 함께 준다. 지원자는 어느 상태에서나 지원을 거두거나 참여를 취소할 수 있다.
  * `VISIBLE`: 볼 수 있다. `HIDDEN`: 작성자가 탈퇴를 신청해 지금은 볼 수 없다. 제목은 남긴다. 화면은 탈퇴 신청 사실을 알리지 않는다.
  * `ABANDONED`: 작성자가 탈퇴했다. 공고는 볼 수 있지만 답할 사람이 없어 대기 중인 지원을 "처리되지 않음"으로 보인다. `DELETED`: 지운 공고다. 제목은 null이고 대기 중인 지원은 마찬가지로 보인다.

---

## 4. soft delete 규칙 (확정)

* 공고의 모든 조회(목록·단건)는 `deletedAt IS NULL` 조건을 포함한다.
* 삭제된 공고의 단건 조회·수정·마감·지원 시도는 `RECRUITMENT_NOT_FOUND`.
* 지원(Application)은 soft delete를 두지 않는다. 철회는 삭제가 아니라 상태(`WITHDRAWN`)다.

---

## 5. 표시 협력 (확정)

* 공고는 `authorId`, 지원은 `applicantId`만 저장한다. 표시정보(닉네임·인증뱃지)는 **MEMBER 서비스 배치 조회**로 파생한다.
  * FEED/PERFORMANCE에서 쓰는 `MemberQueryService.findDisplaysByIds(Set<Long>) → Map<Long, MemberDisplay>`를 재사용한다(`MemberDisplay{memberId, nickname, verified}`).
  * 목록 응답은 페이지의 `authorId`/`applicantId` 묶음을 한 번에 조회해 N+1을 피한다.
* fetch join을 쓰지 않는 이유: 도메인 경계상 `RecruitmentPosting`/`RecruitmentApplication`에 `Member` 연관 매핑이 없다(작성자·지원자는 원시 Long). 표시정보는 서비스 협력 + IN 배치 조회로 조립한다.
* 공고의 `parts`는 목록 매핑 시 행마다 지연 로딩되면 N+1이 되므로 `@BatchSize(size = 100)`로 배치 초기화한다(페이지 한 번당 IN 한 번). 전역 `default_batch_fetch_size`는 두지 않고 이 컬렉션에만 스코프한다.

---

## 6. 페이징 & 목록 규칙 (확정)

* 목록·지원자 목록·내 지원 목록 모두 커서로 이어 읽는다(`CursorPage`, DOMAIN-COMMON-STATUTE §5.1). 만든 시각과 id의 내림차순이며, 커서는 둘을 함께 담은 글자다(`TimeCursor`).
* 같은 시각에 만든 행이 쪽 경계에 걸려도 빠지거나 겹치지 않는다. 만든 시각은 반드시 있어야 한다(`V8__recruitment_created_at_required.sql`). 읽을 수 없는 커서는 `INVALID_INPUT_VALUE`(400).
* `size` 기본 20 / 최대 50(초과 clamp).
* 공고 목록은 `scope` 쿼리로 구분한다(기본 `OPEN`), `instrument`(모집 파트에 해당 악기 포함), `region`, `payType` 선택 필터를 함께 적용한다:
  * `OPEN`: `deletedAt IS NULL AND status=OPEN AND (deadline IS NULL OR deadline > now)`, 최신순.
  * `CLOSED`: `deletedAt IS NULL AND (status=CLOSED OR (deadline IS NOT NULL AND deadline <= now))`, 최신순.
  * `ALL`: `deletedAt IS NULL`, 최신순.
* `now` 기준 경계는 서비스에서 `LocalDateTime.now()`로 계산한다.

---

## 7. API

`/api/v1/public/recruitments`를 빼고 모두 인증 필요(principal = memberId). 경로 접두사 `/api/v1/recruitments`(2026-12-30부터. 옛 `/api/recruitments`는 없앴으므로 BE와 FE를 함께 배포한다). 어드민 전용 경로는 두지 않는다(모더레이션 삭제는 동일 엔드포인트에서 principal 역할로 판정 — FEED/PERFORMANCE 패턴).

### 7.1 공고(Posting)

* `POST /` : 등록(인증 회원 누구나). body `{title, description, parts[{instrument, headcount}], region, location, payType, fee, deadline, attachmentIds}`. → `RecruitmentPostingResponse`.
* `GET /{id}` : 단건 상세. 없음/삭제 시 `RECRUITMENT_NOT_FOUND`. → `RecruitmentPostingResponse`.
* `PUT /{id}` : 수정(작성자만). 등록과 동일 body(전체 교체, PUT 시맨틱). → `RecruitmentPostingResponse`.
* `POST /{id}/close` : 마감(작성자만, status→CLOSED). → `RecruitmentPostingResponse`.
* `DELETE /{id}` : 삭제(작성자 또는 ADMIN). soft delete. → 성공.

로그인하지 않아도 되는 조회(`/api/v1/public/recruitments`):

* `GET /?scope=OPEN|CLOSED|ALL&instrument=&region=&payType=&cursor=&size=` : 목록. `scope` 기본 `OPEN`. 회원용 목록은 따로 두지 않는다. → `CursorPage<PublicRecruitmentResponse>`.
* `GET /{id}` : 단건 상세. → `PublicRecruitmentResponse`.
* `GET /regions` : 고를 수 있는 지역 `[{code, name, children}]`. 회원도 이 주소를 쓴다.
* 악기 선택지는 `GET /api/v1/public/profile-options`(DOMAIN-MEMBER-STATUTE).

### 7.2 지원(Application)

* `POST /{id}/applications` : 공고에 지원. body `{instrument, message}`. 본인공고/마감/중복/없는 악기/인원이 찬 악기는 각 409. → `RecruitmentApplicationResponse`.
* `GET /{id}/applications?cursor=&size=` : 지원자 목록(공고 작성자만, 아니면 403). → `CursorPage<RecruitmentApplicationResponse>`.
* `GET /{id}/applications/me` : 이 공고에 내가 낸 가장 최근 지원 한 건. 없으면 data가 null. 화면이 지원 여부를 미리 보여주는 데 쓴다. 거절·철회된 지원이면 다시 지원할 수 있다. → `RecruitmentApplicationResponse`.
* `GET /applications/me?cursor=&size=` : 내 지원 목록(지원자 본인). → `CursorPage<RecruitmentApplicationResponse>`.
* `POST /applications/{applicationId}/accept` : 수락(공고 작성자). → `RecruitmentApplicationResponse`.
* `POST /applications/{applicationId}/reject` : 거절(공고 작성자). → `RecruitmentApplicationResponse`.
* `POST /applications/{applicationId}/withdraw` : 철회(지원자 본인, PENDING에서만). → `RecruitmentApplicationResponse`.
* `POST /applications/{applicationId}/cancel` : 수락 후 취소(지원자 또는 공고 작성자, ACCEPTED에서만). body `{reason}`(필수, ≤500). → `RecruitmentApplicationResponse`.

### 7.3 응답 DTO

* `RecruitmentPostingResponse`: `id, author{id,nickname,verified}, title, description, parts[{instrument, headcount, accepted, applied, full}], full(모든 악기가 참), region{code, name}|null, location, payType|null, fee, deadline, status, closed(파생 boolean), attachments, createdAt, updatedAt`.
* `PublicRecruitmentResponse`: 위에서 `status`를 빼고 `author{nickname, verified}`만 준다.
* `RecruitmentApplicationResponse`: `id, postingId, postingTitle, postingState, applicant{id,nickname,verified}, instrument, message, status, cancellation{by, reason, canceledAt}|null, createdAt, updatedAt`.
  * `author`/`applicant`는 `MemberDisplay` 배치 협력 파생(닉네임·인증뱃지).

---

## 8. 에러 코드 (전역 `ErrorCode`에 추가, 도메인 전용 enum 분리는 계속 보류)

| 코드 | resultCode | HTTP | 사유 |
|---|---|---|---|
| `RECRUITMENT_NOT_FOUND` | 404-08 | 404 | 공고 없음/삭제됨/작성자가 탈퇴를 신청함 |
| `RECRUITMENT_APPLICATION_NOT_FOUND` | 404-09 | 404 | 지원 내역 없음 |
| `RECRUITMENT_CLOSED` | 409-07 | 409 | 마감/기한 지난 공고에 지원 시도 |
| `ALREADY_APPLIED` | 409-08 | 409 | 활성 지원 이미 존재(중복 지원) |
| `CANNOT_APPLY_OWN_RECRUITMENT` | 409-09 | 409 | 본인 공고에 지원 시도 |
| `RECRUITMENT_INVALID_APPLICATION_STATE` | 409-10 | 409 | 잘못된 상태 전이(이미 처리된 지원 재처리 등) |
| `RECRUITMENT_PART_FULL` | 409-21 | 409 | 인원이 찬 악기에 지원하거나 수락 |
| `RECRUITMENT_PART_NOT_FOUND` | 409-22 | 409 | 공고가 모집하지 않는 악기 |
| `RECRUITMENT_PART_IN_USE` | 409-23 | 409 | 활성 지원이 있는 악기를 공고에서 뺌 |
| `RECRUITMENT_HEADCOUNT_TOO_SMALL` | 409-24 | 409 | 인원을 확정 인원보다 줄임 |
| `RECRUITMENT_APPLICANT_INACTIVE` | 409-25 | 409 | 탈퇴를 신청한 지원자를 수락 |
| `REGION_NOT_AVAILABLE` | 409-26 | 409 | 없거나 폐지된 지역을 새로 고름 |

* 권한 위반(수정/마감/삭제/수락·거절/철회)은 기존 `FORBIDDEN`(403-01) 재사용.
* 검증 실패(빈 parts, 같은 악기 두 번, message 누락 등)는 기존 `INVALID_INPUT_VALUE`(400-01, Bean Validation) 매핑.
* `APPLICATION_NOT_FOUND`(404-04)/`INVALID_APPLICATION_STATE`(409-06)는 VERIFIED-PERFORMER 도메인에서 이미 사용 중이므로, 이 도메인은 이름이 겹치지 않도록 `RECRUITMENT_` 접두사를 붙인 `RECRUITMENT_APPLICATION_NOT_FOUND`(404-09)/`RECRUITMENT_INVALID_APPLICATION_STATE`(409-10)를 쓴다.

---

## 9. 테스트 (구현 시)

* 엔티티: `RecruitmentPosting` 생성/전체 교체(edit)/마감(close)/soft delete 마킹/`isClosed` 파생(수동 CLOSED, deadline 경과, 상시 모집). `RecruitmentApplication` 생성(PENDING)/accept·reject·withdraw(PENDING에서만 전이, 재처리 시 `RECRUITMENT_INVALID_APPLICATION_STATE`).
* 리포지토리: 공고 `scope`별 목록(OPEN/CLOSED/ALL) + `instrument` 필터(`member of`) + soft delete 필터, 지원 활성 지원 존재 판정 + 공고별/지원자별 페이징 목록.
* 서비스: 등록(인증 회원 누구나 허용), 수정/마감(작성자 아니면 403), 삭제(작성자·어드민 허용, 타인 403, 대상 접근 404), 지원(본인공고 409/마감 409/중복 409 게이팅), 지원자 목록(작성자만, 아니면 403), 내 지원 목록, 수락·거절(작성자, PENDING 아니면 409), 철회(지원자 본인, PENDING 아니면 409/타인 403), 거절·철회 후 재지원 허용, 작성자·지원자 표시 협력 파생(닉네임·verified).
* 컨트롤러: 인증 회원 등록/목록/상세/수정/마감/삭제 흐름, 악기 필터, 권한 403/404, 페이징·scope 응답, 지원 흐름(지원/지원자목록/내지원목록/수락/거절/철회) 각 성공·실패 케이스.
* 동시성: 마지막 자리를 두고 동시에 수락하면 한 명만 확정된다(`RecruitmentPartConcurrencyTest`). 옛 자료 이전은 `RecruitmentPartMigrationTest`.
* 비회원 공개, 작성자의 탈퇴, 같은 시각의 커서 경계는 `RecruitmentPublicTest`.
