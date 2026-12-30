# DOMAIN-PERFORMANCE-STATUTE

연주회(공연) 도메인 구현 규칙.

> 작성일: 2026-07-22. 세부 필드·엔드포인트 시그니처는 구현 착수 시 확정하며, 변경 시 이 문서를 갱신한다.
> 등록 자격·soft delete·도메인 경계·페이징은 확정 규칙이다.

---

## 1. 패키지

```
com.back.domain.performance
├── controller
├── service
├── repository
├── entity
└── dto
```

---

## 2. 엔티티 (초안)

`BaseEntity` 상속(createdAt/updatedAt). 기존 패턴 준수: `@NoArgsConstructor(access = PROTECTED)` + private 생성자 + static 팩토리, 단순 접근자는 Lombok `@Getter`, setter 금지(의도가 드러나는 변경 메서드).

### Performance

| 필드 | 타입 | 제약 |
|---|---|---|
| `id` | Long | PK |
| `organizerId` | Long | 등록한 회원. non-null |
| `title` | String | 공연명. non-null, ≤100 |
| `description` | String | 홍보문구/소개. ≤2000, nullable |
| `performedAt` | LocalDateTime | 공연 시작 일시. non-null |
| `venue` | String | 장소(장소명/주소 한 줄). non-null, ≤200 |
| `program` | String | 프로그램(자유 텍스트). ≤2000, nullable |
| `ticketInfo` | String | 관람료/예매 안내(예: "전석 3만원", "무료"). ≤200, nullable |
| `ticketUrl` | String | 예매·상세 외부 링크. ≤500, nullable |
| `posterImageKey` | String | 포스터 이미지 key(FileService). nullable |
| `deletedAt` | LocalDateTime | soft delete 마킹. null=미삭제 |
| `canceledAt`, `cancelReason` | LocalDateTime, String | 취소한 시각과 사유(≤500). 취소하지 않았으면 둘 다 null(`ck_performance_cancel`) |
| `hiddenAt`, `hiddenReason` | LocalDateTime, String | 관리자가 숨긴 시각과 사유(≤500). 둘 다 있거나 둘 다 null(`ck_performance_hidden`) |
| `contentVersion` | int | 수정·포스터 변경·취소마다 1씩 오른다. 신고 처리 때 비교한다 |
| `scheduleChanges` | List\<PerformanceScheduleChange\> | 바뀌기 전의 일정 `{performedAt, venue, changedAt}`. 규칙은 §3.2 |

* 팩토리 `create(organizerId, title, description, performedAt, venue, program, ticketInfo, ticketUrl)`.
* 변경 메서드: `edit(...)`(본문 필드 전체 교체, PUT 시맨틱), `changePoster(newKey)`, `delete()`(=`deletedAt=now`), `isDeleted()`.
* `organizerId`는 원시 Long. 주최자 정보가 필요하면 서비스 계층에서 MEMBER 서비스로 협력한다.

---

## 3. 등록 자격 & 권한 규칙 (확정)

* **등록**: 로그인한 회원 누구나(§3.1).
  * 주최자(`organizerId`)는 등록한 본인이다(어드민이 등록하면 어드민이 주최자).
* **수정**: 주최자 본인만. 위반 시 `FORBIDDEN`(403-01).
* **삭제**: 주최자 또는 `ROLE_ADMIN`(모더레이션). 위반 시 `FORBIDDEN`(403-01). soft delete.
* **조회·목록**: 인증된 회원 누구나.
* 어드민 전용 경로(`/api/admin/**`)는 두지 않는다. 모더레이션 삭제는 동일 엔드포인트에서 principal 의 역할/자격으로 판정한다.

### 3.1 등록 개방과 신고 (2026-12-25·29 확정, 2026-12-30 구현)

* 로그인한 모든 회원이 공연을 등록할 수 있다. 하루 등록 수는 제한하지 않는다(실제로 몰리는지 본 뒤 정한다). 주최자가 인증 연주자면 배지로 구분한다.
* 허위 공연은 신고를 받아 **관리자가 확인한 뒤** 숨긴다. 신고 수로 자동으로 숨기지 않는다. 규칙은 `DOMAIN-REPORT-STATUTE.md`를 따른다.
* 숨긴 공연은 목록, 달력, 홈, 비회원 상세에서 뺀다. 주최자와 관리자만 상세를 볼 수 있고, 다른 회원에게는 없는 공연과 같은 404다. 숨김은 삭제(`deletedAt`)와 구분하며 되돌릴 수 있다.
* 숨긴 동안에도 주최자는 수정·취소·삭제할 수 있다. 고쳐도 저절로 공개되지 않고 관리자가 되돌려야 한다.

### 3.2 취소와 일정 변경 (2026-12-29 확정, 2026-12-30 구현)

* 주최자는 공연을 **취소**할 수 있고 사유를 적는다. 취소는 삭제가 아니라 상태다. 관리자는 대신 취소하지 않는다(삭제만 한다).
* 취소는 되돌릴 수 없다. 취소한 공연은 수정·포스터 변경·재취소를 막는다(`PERFORMANCE_CANCELED`). 삭제는 할 수 있다.
* 취소한 공연은 예정·지난·달력 목록에서 모두 뺀다. 열리지 않은 공연을 지난 공연으로 보이지 않게 한다. 상세 링크로는 "취소된 공연"과 사유를 보여준다. 비회원 공개 조회에도 같게 적용한다.
* `performedAt`이나 `venue`가 바뀌면 이전 값과 바뀐 시각을 `performance_schedule_change`에 남기고 상세에 보여준다. 다른 항목의 수정과 장소 앞뒤의 빈칸은 변경으로 보지 않는다. 일시는 초까지만 저장한다. 한 번 바꿀 때마다 한 줄이다.
* 취소·변경 화면에 예매와 환불은 예매처에 문의하라는 안내를 넣는다. 취소해도 예매 링크는 남긴다. 지난 공연의 일정 변경에는 안내를 넣지 않는다.
* 화면은 이미 열린 공연(공연 다음 날부터)에 취소 버튼을 보이지 않는다. 열릴 공연을 삭제하려 하면 삭제 대신 취소를 쓰라고 권한다.
* 수정·취소·삭제·포스터 변경은 모두 공연 행을 잠그고 처리한다. 잠그지 않으면 동시에 저장한 수정이 취소나 삭제를 되돌린다.
* 주최자가 탈퇴를 신청하거나 탈퇴해도 공연은 감추거나 취소하지 않는다. 예매한 사람이 일정과 취소 소식을 계속 볼 수 있어야 한다. 프로필 연결만 끊는다.
* 관심 공연 등록과 알림은 나중에 추가할 후보다. 이 기록을 그대로 쓴다.

---

## 4. soft delete 규칙 (확정)

* 공연의 모든 조회(목록·단건)는 `deletedAt IS NULL` 조건을 포함한다.
* 삭제된 공연의 단건 조회·수정·포스터 변경은 `PERFORMANCE_NOT_FOUND`.

---

## 5. 주최자 표시 협력 (확정)

* PERFORMANCE 는 `organizerId` 만 저장한다. 주최자 표시정보는 **MEMBER 서비스 배치 조회**로 파생한다.
  * FEED 에서 신설한 `MemberQueryService.findDisplaysByIds(Set<Long>) → Map<Long, MemberDisplay>` 를 재사용한다(`MemberDisplay{memberId, nickname, verified}`).
  * 목록 응답은 페이지의 `organizerId` 묶음을 한 번에 조회해 N+1 을 피한다.
* fetch join 을 쓰지 않는 이유: 도메인 경계상 `Performance` 에 `Member` 연관 매핑이 없다(주최자는 원시 Long). 표시정보는 서비스 협력 + IN 배치 조회로 조립한다.

---

## 6. 페이징 & 목록 규칙 (2026-12-30 커서로 변경)

* 목록은 공개 주소(§12) 하나만 둔다. 회원도 그것을 쓴다.
* 커서로 이어 읽는다(`CursorPage`, DOMAIN-COMMON-STATUTE §5.1). 커서는 마지막 공연의 `performedAt`과 `id`다(`TimeCursor`).
* `scope`로 구분한다. 어느 범위에도 삭제하거나 취소한 공연은 없다.
  * `UPCOMING`(기본): `performedAt >= now`, 이른 순.
  * `PAST`: `performedAt < now`, 늦은 순.
  * `SCHEDULED`: `performedAt`이 `[from, to)`, 이른 순. `from`이나 `to`가 없거나 커서가 `from`보다 이르면 400-01.
* `performedAt`이 같으면 `id`를 같은 방향으로 한 번 더 정렬한다.
* **`now`는 첫 요청에만 쓴다.** 다음부터는 커서만 따르므로, 이어 읽는 사이 공연이 시작하거나 취소돼도 다른 공연이 빠지거나 겹치지 않는다.
* 상세와 목록은 본문과 이전 일정을 나눠 읽으므로 같은 시점(`REPEATABLE READ`)으로 읽는다.
* 쓰는 곳이 없고 취소한 공연을 어떻게 다룰지 모호한 `ALL`은 없앴다.

---

## 7. API (초안)

모두 인증 필요(principal = memberId). 경로 접두사 `/api/v1/performances`(2026-12-30부터. 옛 `/api/performances`는 없앴으므로 BE와 FE를 함께 배포한다). 목록은 §12에만 있다.

* `POST /` : 등록(로그인한 회원). body `{title, description, performedAt, venue, program, ticketInfo, ticketUrl}`. → `PerformanceResponse`.
* `GET /{id}` : 단건 상세. 삭제/없음이거나, 숨긴 공연을 주최자·관리자가 아닌 회원이 열면 `PERFORMANCE_NOT_FOUND`. → `PerformanceResponse`.
* `PUT /{id}` : 수정(주최자만, 아니면 403). body 는 등록과 동일(전체 교체). → `PerformanceResponse`.
* `POST /{id}/cancel` : 취소(주최자만). body `{reason}`(필수, ≤500). → `PerformanceResponse`.
* `DELETE /{id}` : 삭제(주최자 또는 ADMIN). soft delete. → 성공.
* `PUT /{id}/poster` : 포스터 이미지 업로드(주최자만). `image/*` 멀티파트. 교체 시 옛 파일은 나중에 지운다(§8). → 갱신된 `PerformanceResponse` 또는 이미지 URL(구현 시 확정). MEMBER 프로필 이미지 로직 재사용.

### 7.1 응답 DTO

* `PerformanceResponse`: `id, organizer{id, nickname, verified}, title, description, performedAt, venue, program, ticketInfo, ticketUrl, posterImageUrl, cancellation{reason, canceledAt}, hiding{reason, hiddenAt}, previousSchedules[{performedAt, venue, changedAt}], createdAt, updatedAt`.
  * `cancellation`은 취소하지 않았으면 null이다. `previousSchedules`는 바뀌기 전의 일정이고 최근에 바뀐 것부터다.
  * `organizer` 는 `MemberDisplay`(닉네임·인증뱃지). `posterImageUrl` 은 `posterImageKey` 를 `FileService.getUrl` 로 변환(없으면 null).

---

## 8. 포스터 이미지 규칙 (확정)

* `FileService.upload(file, "performance", organizerId)` 로 저장, `image/*` contentType 만 허용(아니면 `INVALID_FILE` 400-02).
* 엔티티는 `posterImageKey` 만 보관. 옛 파일은 `deleteLater`로 표시만 하고 커밋된 뒤 정리 작업이 지운다. 바로 지우면 커밋이 실패했을 때 옛 포스터까지 잃는다.

---

## 9. 에러 코드 (전역 `ErrorCode`에 추가, 도메인 전용 enum 분리는 계속 보류)

| 코드 | resultCode | HTTP | 사유 |
|---|---|---|---|
| `PERFORMANCE_NOT_FOUND` | 404-07 | 404 | 공연 없음/삭제됨 |
| `PERFORMANCE_CANCELED` | 409-27 | 409 | 취소한 공연을 바꾸거나 다시 취소 |

* 권한(수정/삭제 위반)은 기존 `FORBIDDEN`(403-01) 재사용. 번호는 현재 미사용값(404-07)으로 확정, 구현 시 최종 대조.

---

## 10. 테스트 (구현 시)

* 엔티티: 생성/전체 교체(edit)/포스터 교체/soft delete 마킹.
* 리포지토리: `scope` 별 목록(UPCOMING asc / PAST desc / ALL desc, `deletedAt` 필터, `performedAt` 경계), 단건 미삭제 조회.
* 서비스: 등록(모든 회원), 숨긴 공연을 볼 수 있는 사람, 수정(주최자 아님 403), 삭제(주최자·어드민 허용, 타인 403), 삭제 대상 접근 404, 주최자 표시 협력 파생(닉네임·verified), 포스터 업로드/교체.
* 컨트롤러: 회원 API 흐름, 권한 403/404, 페이징·scope 응답.

---

## 11. 구현 착수 시 확정한 결정 (2026-07-22 BE 구현)

* `PUT /{id}/poster` 응답 = **갱신된 `PerformanceResponse`**(posterImageUrl 포함).
* 목록 `size` = 기본 20, 최대 50(초과 clamp, `<1`이면 기본).
* `performedAt` 과거 일시 등록 = **허용**(과거 공연 기록용, scope=PAST 로 노출).
* `edit` = 등록과 동일 `PerformanceRequest`(`@Valid`, 전체 교체).
* `description`/`program` 정규화 = 별도 트림 없이 `@NotBlank`(title/venue) + `@Size` 로만 제약.
* 어드민 판정 `isAdmin` = `PerformanceController` 로컬 static(FEED의 것과 공용 헬퍼 추출은 BACKLOG).

---

## 12. 공개 조회 (2026-09-08 추가)

새 홈이 공개 랜딩이 되면서 비인증 읽기를 열었다. 규칙 자체는 NOTICE가 먼저 확정했고(DOMAIN-NOTICE-STATUTE §6) 이 도메인은 그것을 따른다.

* 접두사 `/api/v1/public/performances`. **읽기만** 둔다 — 등록·수정·삭제·포스터는 인증 경로(`/api/v1/performances`)에 그대로 있다.
* `GET /?scope=UPCOMING|PAST|SCHEDULED&from=&to=&cursor=&size=` → `CursorPage<PublicPerformanceResponse>`. 회원도 이 목록을 쓴다. 규칙은 §6.
  * `SCHEDULED`는 홈 달력용 — `performedAt`이 `[from, to)` 범위, `performedAt ASC`. `from`/`to` 없으면 400-01. 이름과 규약은 NOTICE의 같은 값과 일부러 맞췄다(BFF가 두 도메인을 같은 모양으로 호출한다).
* `GET /{id}` → `PublicPerformanceResponse`. 삭제/없음이면 404-07.
* `PublicPerformanceResponse`: `id, organizer{nickname, verified}, title, description, performedAt, venue, program, ticketInfo, ticketUrl, posterImageUrl, cancellation, previousSchedules, createdAt`
  * `organizer`는 `PublicMemberDisplay` — **프로필을 공개한 인증 연주자만 회원 id가 있다.** 인증 응답의 `MemberDisplay`를 재사용하면 `@JsonProperty("id")`로 회원 id가 새므로 쓰지 않는다.
  * `updatedAt`은 담지 않는다(내부 상태).
* 목록 `size` 기본 20 / 최대 50.
