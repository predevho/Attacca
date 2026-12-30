# DOMAIN-COMMON-STATUTE

공통 도메인 규칙. 모든 도메인이 따르는 구체적 구현 규칙을 정의한다.

---

## 1. API 응답 포맷

* 일관된 응답 래퍼를 사용한다.

```
{
  "success": true | false,
  "data": { ... } | null,
  "error": { "resultCode": "400-01", "code": "INVALID_INPUT_VALUE", "message": "..." } | null
}
```

* 성공 시 `success = true`, `data`에 결과, `error = null`.
* 실패 시 `success = false`, `data = null`, `error`에 `resultCode`/`code`/`message`.
* 구현: `com.back.global.common.ApiResponse<T>` (정적 팩토리 `success`/`success(data)`/`error`). `error`는 nested record `ErrorBody(resultCode, code, message)`.
* `error.code` 문자열은 `ErrorCode` enum 상수 이름을 그대로 사용한다 (예: `INVALID_INPUT_VALUE`).
* `error.resultCode`(String)는 `HTTP상태-일련번호` 형식의 문자열 코드다. `ErrorCode`에 정의하며 Swagger/Postman 문서화·클라이언트 식별에 사용한다.
  * 규칙: `HTTP 상태(3자리)-일련번호(2자리)`. 예) 400 계열 `400-01`, 405 계열 `405-01`, 500 계열 `500-01`.

### 1.1 API 버전 (2026-12-29 확정, 도메인을 고칠 때 옮긴다. 모집과 공연은 2026-12-30 완료)

* 백엔드 API 주소를 `/api/v1/**`로 바꾼다. 공개·관리자·인증 경로도 `/api/v1/public/**`, `/api/v1/admin/**`, `/api/v1/auth/**`가 된다. 웹소켓 `/ws`와 브라우저가 부르는 BFF 주소(`/api/bff/**`)는 그대로 둔다.
* 주소로 판단하는 권한 규칙(`SecurityConfig`, BFF 경로)을 **같은 변경에서** 바꾸고, 관리자 API가 일반 회원에게 403인지 테스트로 확인한다.
* 항목 추가처럼 기존 클라이언트가 고장 나지 않는 변경은 v1에서 한다. 항목 삭제, 이름·의미 변경처럼 고장 나는 변경에만 v2를 만든다.
* 지금은 사용자가 없으므로 옛 주소를 함께 유지하지 않는다. BE와 FE를 같이 배포한다.

---

## 2. 예외 처리

* 위치: `com.back.global.exception`
* 구성:
  * `BusinessException` : 비즈니스 예외의 공통 상위 타입. 에러 코드를 갖는다.
  * `ErrorCode` (enum) : 에러 코드와 기본 메시지, HTTP 상태를 정의한다.
  * `GlobalExceptionHandler` (`@RestControllerAdvice`) : 예외를 응답 래퍼로 일괄 변환한다.
* 도메인은 자기 예외를 `BusinessException`을 상속하거나 `ErrorCode`를 사용해 던진다.
* `ErrorCode`는 `(resultCode:String, status:HttpStatus, message:String)`를 갖는다. `getCode()`는 enum 상수명을 반환한다.

---

## 3. 공통 엔티티

* 위치: `com.back.global.common`
* `BaseEntity` : `createdAt`, `updatedAt` 을 갖는 추상 클래스. `@MappedSuperclass` + JPA Auditing 사용.
* 모든 엔티티는 특별한 이유가 없으면 `BaseEntity`를 상속한다.

---

## 4. 인증/인가

* 위치: `com.back.global.security`
* 토큰은 서명된 JWT지만, 요청마다 Redis의 로그인 세션과 DB의 회원 상태를 확인한다(§4.2). `csrf`/`formLogin`/`httpBasic`은 비활성.
* 구성:
  * `JwtProvider` : access JWT·온보딩 티켓 발급·파싱·검증(HS256, self-issued).
  * `TokenIssuer` : 로그인 세션을 만들고 토큰을 발급·재발급·철회하는 유일한 곳. 부르기 전에 회원 행을 잠그고 flush한다.
  * `SessionStore` : 로그인 세션을 Redis에 저장·교체·삭제한다. `SessionChecker` : 세션이 살아 있는지 확인한다.
  * `AccessTokenAuthenticator` : 토큰을 지금 받아 줄지 정한다. HTTP와 채팅 연결이 함께 쓴다.
  * `JwtProperties` : `jwt.secret`과 access 만료. **비밀값의 기본값은 없다.** `JWT_SECRET`이 32바이트보다 짧거나 없으면 기동하지 않는다. `bootRun`과 테스트만 로컬용 값을 쓴다.
  * `JwtAuthenticationFilter` : Bearer 토큰을 `AccessTokenAuthenticator`로 확인해 `SecurityContext`에 넣는다. 실패하면 사유 ErrorCode를 request 속성에 저장한다.
  * `SecurityConfig` : `SecurityFilterChain`(인가 규칙 + 필터·핸들러 등록), `PasswordEncoder`(BCrypt) 빈.
  * `JwtAuthenticationEntryPoint`(401)/`JwtAccessDeniedHandler`(403) : 필터 체인 실패를 `ApiResponse` JSON 으로 직접 응답(전역 핸들러가 못 잡으므로).
  * `Role`(enum USER/ADMIN, `authority()`→`ROLE_x`). MEMBER 의 `Member.role` 이 재사용.
  * `AuthController` `POST /api/auth/reissue` : refresh를 확인하고 토큰을 다시 발급한다(§4.1).
* 인가 규칙: `/api/auth/**` permit, `/api/admin/**` `hasRole("ADMIN")`, 그 외 `USER`·`ADMIN`. 가입을 마치지 않은 회원의 권한은 `ONBOARDING` 하나이며 `GET /api/members/me`와 `POST /api/members/me/onboarding`만 쓸 수 있다.
* 인증 계열 ErrorCode:

| 코드 | resultCode | 사유 |
|---|---|---|
| UNAUTHORIZED | 401-01 | 토큰 없음/미인증 |
| MALFORMED_TOKEN | 401-02 | 형식 오류 |
| INVALID_SIGNATURE | 401-03 | 서명 변조 |
| EXPIRED_TOKEN | 401-04 | 만료 |
| UNSUPPORTED_TOKEN | 401-05 | 미지원 |
| INVALID_TOKEN_TYPE | 401-06 | 채팅 연결에 온보딩 티켓 전달 |
| REVOKED_TOKEN | 401-09 | 로그인이 끝났거나, 탈퇴했거나, 탈퇴를 신청한 회원 |
| TOKEN_STORE_UNAVAILABLE | 503-01 | Redis나 DB에 닿지 못해 판단할 수 없음 |
| TOO_MANY_PASSWORD_ATTEMPTS | 429-01 | 비밀번호를 여러 번 틀림 |
| TOO_MANY_EMAIL_CODES | 429-02 | 확인 메일을 너무 자주 요청함 |
| MAIL_UNAVAILABLE | 503-02 | 메일을 보낼 수 없음 |
| FORBIDDEN | 403-01 | 권한 부족 |

* 소셜 로그인(OAuth2): provider 인증 성공 → 회원 조회/생성 → access JWT + 로그인 세션 발급 흐름으로 수렴 (MEMBER 도메인에서 구현).

### 4.1 로그인 세션과 토큰 교체 (2026-12-30)

access는 30분, refresh는 로그인 유지용이다. 둘 다 서명된 JWT이고 `type`으로 구분한다. 근거와 구현 결정: [설계 문서](superpowers/specs/2026-12-29-session-rotation-sid-design.md).

```text
브라우저 HttpOnly 쿠키: access_token, refresh_session
Redis: auth:session:{sid}         -> Hash(memberId, currentHash, previousHash, rotatedAt, createdAt, lastUsedAt, device, clientType)
       auth:session:member:{id}   -> 회원의 sid Set
```

| 동작 | 처리 |
|---|---|
| 로그인·소셜 로그인·온보딩 완료·비밀번호 변경 | 새 `sid`로 세션을 만들고 두 토큰을 발급 |
| `POST /api/auth/reissue` | 현재 토큰이면 둘 다 교체. 교체 후 30초 안의 직전 토큰이면 access만 발급 |
| `POST /api/auth/logout` | refresh를 확인하고 그 `sid`만 삭제. 알아볼 수 없는 토큰도 성공으로 답한다 |
| 비밀번호 변경·재설정, 탈퇴 신청 | 회원의 세션을 모두 삭제 |

**확정 규칙**

* **기간.** 재발급할 때마다 7일을 새로 주되 로그인한 때부터 최대 14일이다(`app.auth.session.web`). access도 세션보다 오래 살지 않는다.
* **재사용 감지.** 서명은 맞지만 이미 교체된 토큰이 오면 탈취로 보고 **그 `sid`만** 삭제한다. 서명 오류, 만료, 다른 종류의 토큰은 거절만 하고 세션은 그대로 둔다.
* **저장.** refresh 원문은 저장하지 않고 SHA-256 해시만 둔다. 기기는 브라우저·OS 이름만 저장하고 User-Agent 원문과 IP는 저장하지 않는다. BFF는 로그인하는 요청의 User-Agent를 BE에 넘긴다.
* **원자성.** 생성, 교체, 삭제는 각각 Lua 하나로 처리한다. 유예 시간은 Redis 시계로 잰다.
* **fail-closed.** Redis에 못 붙으면 로그인·재발급·로그아웃을 `TOKEN_STORE_UNAVAILABLE`(503-01)로 거부한다.
* **경쟁.** 로그인·비밀번호 변경·가입 완료·탈퇴는 회원 행을 잠그고 차례로 처리한다. 로그인은 비밀번호를 확인한 뒤 잠그고, 그 사이 해시가 바뀌었으면 거절한다.
* **되돌리기.** DB 저장이 되돌려지면 방금 만든 세션도 지운다.
* **쿠키.** BFF는 BE가 준 남은 시간(`refreshExpiresIn`)으로 쿠키 만료를 정한다. 재발급 응답에 refresh와 기간이 모두 없을 때만 기존 refresh를 그대로 둔다. 재발급이 401일 때만 쿠키를 지운다.
* **탭 경쟁.** 일반 BFF 응답은 로그인 쿠키를 바꾸지 않는다. access가 끝났으면 `reissueAs`(회원 번호)를 붙여 401로 답하고, 브라우저(`FE/lib/api.ts`)가 `POST /api/bff/session`으로 재발급한 뒤 한 번 재시도한다. 로그인 쿠키를 바꾸는 요청은 Web Locks로 모든 탭에서 하나씩 보낸다. 재발급한 회원이 처음과 다르면 원래 요청을 다시 보내지 않는다. 새로 로그인 쿠키를 바꾸는 BFF 주소를 만들면 `CHANGES_LOGIN`에 추가한다.
  * 한계: 재발급하는 도중 화면을 떠나면 잠금이 먼저 풀린다. 그 짧은 순간 다른 탭에서 로그인하면 덮어쓸 수 있다. 요청을 취소하면 새 refresh를 잃어 나중에 로그아웃되므로 이쪽을 택했다.
* **로그아웃 실패 표시.** BFF는 쿠키를 항상 삭제하지만, 서버 철회를 확인하지 못하면 503을 반환하고 UI가 이를 표시한다.
* **배포 호환성.** 예전 쿠키는 형식이 달라 배포 후 한 번 다시 로그인해야 한다. BE와 FE를 함께 배포한다.

### 4.2 요청별 확인과 기기 관리 (2026-12-30 구현)

* 인증 요청마다 `sid`가 살아 있는지, 회원이 탈퇴했거나 신청했는지 확인하고 권한은 DB의 현재 값을 쓴다. 토큰에는 권한을 넣지 않는다.
* Redis에 닿지 못하면 `sid` 확인만 건너뛴다. 이때 요청이 함께 멈추지 않도록 200ms만 기다리는 연결을 따로 쓰고, 세 번 연달아 실패하면 5초 동안 묻지 않는다. 건너뛴 횟수는 `auth.session.check.skipped`로 센다. Redis가 오류로 답하면 건너뛰지 않고 503이며, 답이 온 것이므로 쉬던 것도 끝낸다. 다만 막 켜져 자료를 읽는 중(`LOADING`)이면 닿지 못한 것으로 본다.
* DB에서 회원을 읽지 못하면 401이 아니라 503이다. 401이면 화면이 로그인이 끝난 것으로 안다.
* 세션이 끝나면 `auth:session:ended` 채널로 `sid`를 알린다. 채팅 연결을 끊는 규칙은 `DOMAIN-CHAT-STATUTE.md` §3.3.
* access가 끝나 화면이 요청을 다시 보낼 때는 처음 보낸 회원 번호를 `x-attacca-account` 헤더에 붙인다. BFF는 지금 쿠키의 회원과 다르면 BE에 보내지 않고 409로 답한다. 이 값은 거절하는 데만 쓰고 권한 판단에는 쓰지 않는다.
* 회원은 자기 기기를 보고 로그아웃할 수 있다. 화면은 `/profile/account`.

| 메서드 | 경로 | 동작 |
|---|---|---|
| GET | `/api/members/me/sessions` | `[{id, device, clientType, loggedInAt, lastUsedAt, current}]`. 지금 기기가 맨 앞, 나머지는 최근에 쓴 순서. `lastUsedAt`은 재발급할 때만 바뀌어 30분쯤 늦을 수 있다 |
| DELETE | `/api/members/me/sessions/{id}` | 그 기기만 로그아웃. 이미 끝났거나 남의 기기여도 똑같이 성공으로 답해 있는지 알려 주지 않는다 |
| DELETE | `/api/members/me/sessions` | 이 기기를 포함해 모두 로그아웃 |

---

## 5. 페이징

* 목록 조회는 Spring `Pageable`을 사용한다.
* 응답은 페이지 정보(전체 개수, 페이지 번호, 크기)를 포함한다.

### 5.1 목록 API 정리 (2026-12-29 확정, 도메인을 고칠 때 맞춘다. 모집과 공연은 2026-12-30 완료)

* 목록의 **항목 모양, 조회 조건, 권한 규칙은 하나로** 두고, 넘기는 방식만 커서와 페이지 번호로 나눈다. 웹과 앱의 화면 차이는 프론트엔드에서 만든다.
* 회원이 이어서 보는 목록은 커서(`CursorPage`)를 기본으로 한다.
* 관리자 표처럼 페이지 번호로 이동하는 화면은 `PageResponse`를 쓴다. 같은 목록에 두 방식이 필요하면 그 목록에만 추가하고, 쓰지 않는 방식을 미리 만들지 않는다.
* 인기글처럼 점수가 계속 바뀌는 정렬은 커서가 맞지 않으므로 페이지 번호를 쓴다.
* 커서에는 정렬 기준값과 `id`를 함께 담는다. 클라이언트는 커서의 내용을 해석하지 않는다. 시각 순서면 `TimeCursor`를 쓴다.
* 스프링 `Page`를 응답으로 직접 내보내지 않는다. `CursorPage`는 feed가 아니라 공통 패키지에 둔다.
* 웹 전용·앱 전용 API를 따로 만들지 않는다. 웹에서 여러 API를 모아야 하면 BFF에서 한다.

---

## 6. DTO 규칙

* 요청 DTO와 응답 DTO를 분리한다.
* Entity ↔ DTO 변환은 도메인 내부(서비스 또는 DTO 정적 팩토리)에서 처리한다.
* Entity를 그대로 반환하지 않는다.

---

## 7. 파일 업로드

* 브라우저가 저장소(S3)에 직접 올린다. 파일은 백엔드와 BFF를 지나지 않는다.
  1. `POST /api/v1/uploads` — 이름·형식·크기를 보내면 서버가 확인하고 `UPLOADING` 행을 만든 뒤, 잠깐만 쓸 수 있는 업로드 주소를 준다.
  2. 브라우저가 그 주소로 올린다. 아직 공개되지 않는 자리(`incoming/`)다.
  3. `POST /api/v1/uploads/{id}/complete` — 서버가 실제 크기와 파일 앞부분의 형식을 확인하고 `files/`로 옮겨 공개한다. 상태가 `TEMPORARY`가 되고, 이때부터 글에 붙일 수 있다.
* 상태는 `UPLOADING` → `TEMPORARY` → `ATTACHED`이고, 지우는 중이면 `DELETING`이다. `DELETING`인 파일은 붙일 수 없고 되살리지 않는다.
* 완료는 시작한 지 1시간 안에만 받는다. 정리 작업은 만든 지 2시간이 지난 `DELETING` 파일만 지운다. 늦게 온 완료가 이미 지운 파일을 다시 공개하지 못하게 하기 위해서다.
* 완료를 다시 불러도 결과가 같다. 크기나 형식이 신고한 것과 다르면 거절하고 지운다.
* 파일 하나는 10MB까지, 한 회원이 올려만 두고 쓰지 않은 파일은 50개까지다. 24시간 동안 쓰지 않은 파일은 정리한다.
* 도메인은 `FileService`로 파일을 붙이고 뗀다. `FileStorage`(저장소)를 직접 호출하지 않는다. 받을 수 있는 형식과 개수는 각 도메인이 더 좁힐 수 있다.
* 도메인 엔티티는 `storageKey`를 보관한다. 접근 URL은 `FileService.getUrl(key)`로 만든다(저장하지 않는다).
* key 형식: `files/{yyyy}/{MM}/{dd}/{UUID}.{확장자}`. 확장자는 확인한 형식으로 정하고, 원본 파일명은 넣지 않는다.

### 7.1 파일 삭제 (2026-12-29 확정, **구현 전**)

* 교체하거나 삭제한 파일은 바로 지우지 않고 삭제 표시를 한 뒤, 30일이 지나면 저장소와 `FileMetadata`에서 실제로 지운다.
* 삭제 표시를 한 파일은 주소를 알아도 열 수 없어야 한다.
* 글에 붙지 않은 임시 파일은 지금처럼 만료되면 정리한다. 지우기 직전에 상태를 다시 확인해, 그 사이 글에 붙은 파일을 지우지 않는다.
* 탈퇴가 확정된 회원의 프로필 이미지는 30일을 기다리지 않고, 확정한 뒤 처음 도는 파일 정리 작업(매시간)에서 지운다.
* 파일을 바꾸면 주소도 바뀐다(key를 재사용하지 않는다).

---

## 8. Lombok / 코드 스타일

* 단순 필드 접근자는 손으로 작성하지 않고 Lombok `@Getter`로 생성한다. (클래스/enum 단위 부착, 필드만 유지)
* 파생 값(예: `ErrorCode.getCode()` = `name()`)처럼 필드 접근이 아닌 메서드는 명시적으로 작성한다.
