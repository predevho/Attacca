# DOMAIN-MEMBER-STATUTE

회원 도메인 구현 규칙.

> 세부 필드는 구현 착수 시 확정하며, 변경 시 이 문서를 갱신한다. 아래는 설계 기준 초안이다.

---

## 1. 패키지

```
com.back.domain.member
├── controller
├── service
├── repository
├── entity
└── dto
```

---

## 2. 엔티티 (구현 반영)

### Member (구현 완료, 2026-07-13)
* id (내부 신원 식별자, 모든 API가 사용 = JWT subject)
* loginId (자체 로그인 아이디, 유니크. **nullable** — 소셜 전용 회원은 없음)
* password (해시 저장. **nullable** — 소셜 전용 회원은 없음)
* email (인증메일 발송·연락용 + 소셜 로그인 때 기존 회원 확인용. 유니크, **전원 필수**)
* nickname (활동 표시명, 유니크, 필수)
* role (USER / ADMIN. `global.security.Role` 재사용)
* onboardingComplete (신규 소셜 회원의 닉네임·필수 동의 완료 여부. 자체 가입자와 기존 회원은 true)
* (BaseEntity 상속: createdAt, updatedAt)
* 팩토리: `createLocal(loginId, encodedPassword, email, nickname)` / `createSocial(email, nickname)`

> 자체 로그인 열쇠는 `loginId`, 이메일은 인증·연락 및 소셜 로그인 때의 기존 회원 확인용이다. 내부 신원은 `id`.

### MemberProfile (구현 완료, 2026-07-15)
* id
* member (Member 1:1 단방향, `member_id` unique — Member 쪽엔 참조 없음)
* instruments (`Instrument` enum 21종, `@ElementCollection` `member_profile_instrument`. 장르 필드는 2026-07-15 리뷰에서 제외 — 클래식 중심)
* bio (자기소개, 최대 500자)
* profileImageKey (`FileService` 경유 업로드. URL은 저장하지 않고 `FileService.getUrl`로 생성)
* 생성 시점: 가입 시 만들지 않고 첫 수정/이미지 업로드 때 생성(lazy upsert)

### SocialAccount (구현 완료, 2026-07-13)
* id
* member (Member 연관, ManyToOne, non-null)
* provider (`OAuthProvider` enum. 현재 KAKAO. 이후 GOOGLE 등 확장)
* providerUserId (소셜 측 고유 식별자)
* (provider + providerUserId 조합 유니크)

### MemberConsent (2026-09-09 도입)

* id
* memberId (`Long` 원시값. 회원이 탈퇴해도 동의 사실은 남아야 하므로 연관을 걸지 않는다)
* type (`ConsentType` — TERMS / PRIVACY)
* version (동의한 문서의 버전 문자열. 예: `2026-09-09`)
* agreedAt

**최신 1건이 아니라 이력 전부를 남긴다.** 약관이 바뀌어 다시 동의를 받으면 행이 하나 더 쌓인다.
"언제 무엇에 동의했는가"를 뒤에서 되짚을 수 있어야 하므로 덮어쓰지 않는다.

**탈퇴해도 지우지 않는다.** 이 표에는 개인 식별 정보가 없고(회원 id와 동의 사실뿐),
"동의를 받았는가"에 답하려면 사람이 사라진 뒤에도 남아 있어야 한다.

---

## 3. 인증 규칙

* 자체 가입: 인증한 이메일 + `loginId + password + nickname`. 비밀번호는 BCrypt 해시로 저장한다. (2026-07-13, 로그인 열쇠를 email→loginId로 전환)
* 로그인 성공 시 access와 refresh를 발급한다. (자체/소셜 동일) 세션 규칙은 `DOMAIN-COMMON-STATUTE.md` §4.1, 요청별 확인은 §4.2를 따른다.

### 3.1 확정된 API (구현 완료: 자체 가입/로그인 + 카카오 소셜, 2026-07-13)

* `POST /api/auth/signup` : 자체 회원가입. body `{emailTicket, loginId, password, nickname, agreedTerms, agreedPrivacy}` → `SignupResponse{id, loginId, email, nickname, role}`. 인증 없이 접근 가능해야 하므로 `/api/auth/**`(permit) 아래 둔다.
* `POST /api/auth/login` : 자체 로그인. body `{loginId, password}` → `TokenPairResponse{accessToken, refreshSession, refreshExpiresIn, isNewMember, onboardingTicket}`.
* `POST /api/auth/oauth/kakao` : 카카오 소셜 로그인. body `{code, redirectUri}` → 기존 완료 회원은 `TokenPairResponse`, 신규 또는 온보딩 미완료 회원은 짧은 수명의 `onboardingTicket`과 `isNewMember: true`를 반환한다. 프론트가 카카오에서 받은 1회용 인가코드를 전달하면 백엔드가 교환한다.
* 위치: `com.back.domain.member`(controller/service/repository/entity/dto/oauth). `Member.role`은 `global.security.Role` 재사용.
* 에러코드는 전역 `ErrorCode`에 추가한다(도메인 전용 enum 분리는 보류): `EMAIL_ALREADY_EXISTS`(409-01), `NICKNAME_ALREADY_EXISTS`(409-02), `LOGIN_ID_ALREADY_EXISTS`(409-03), `LOGIN_FAILED`(401-07), `OAUTH_EMAIL_UNVERIFIED`(401-08), `OAUTH_PROVIDER_ERROR`(502-01), `OAUTH_LOGIN_CONFLICT`(409-14, 같은 소셜 계정의 첫 로그인이 겹침).
* 자체 로그인 실패는 아이디 부재/비밀번호 없음(소셜 전용)/불일치를 구분하지 않고 `LOGIN_FAILED`(401-07)로 응답한다(계정 존재 여부 노출 방지).

#### 소셜 로그인 흐름 (프론트 주도 + 백엔드 코드교환)
* provider 호출은 `OAuthClient` 인터페이스로 추상화(`KakaoOAuthClient`가 RestClient로 code→token→userinfo). 실패는 `OAUTH_PROVIDER_ERROR`.
* 유저정보 확보 후:
  1. `SocialAccount(provider, providerUserId)` 존재 → 그 회원 로그인
  2. 없음 + **이메일 검증됨(is_email_verified)** + 같은 email 회원 존재 → 로그인도 연결도 하지 않고 비밀번호 확인으로 보낸다(아래 "소셜 계정 연결")
  3. 없음 + 신규 → `Member.createSocial(email, 임시 이름)` 생성(임시 이름은 `가입중_{UUID}`. 회원이 정할 수 있는 20자보다 길어 겹치지 않는다. 카카오 닉네임은 읽지 않는다) + `SocialAccount` 연결. 이때 `onboardingComplete=false`이며 닉네임 설정 화면으로 보낸다.
  * **이메일 미검증/미제공 → `OAUTH_EMAIL_UNVERIFIED` 거절** (미검증 이메일 자동연결은 계정 탈취 벡터이므로 금지)
* 카카오 `client-id`/`client-secret`은 env(`KAKAO_CLIENT_ID`/`KAKAO_CLIENT_SECRET`) 주입, 커밋 금지.
* 기존 완료 회원과 자체 로그인은 `TokenIssuer`의 access JWT + refresh 세션 발급으로 수렴한다. 신규 소셜 회원은 먼저 온보딩 티켓(`type=onboarding`, 10분)을 받고, 닉네임·필수 동의 완료 뒤 정식 토큰으로 교환한다. 티켓은 한 번만 쓸 수 있고, 쓸 수 있는 API는 `DOMAIN-COMMON-STATUTE.md` §4에 있다.

#### 소셜 계정 연결 (2026-12-30 구현)

예전에는 위 2번에서 자동으로 연결했으나 중단했다. 이메일 인증을 도입하기 전에는 자체 가입이 이메일을 확인하지 않아, 남의 이메일로 먼저 가입한 사람이 이후 카카오로 들어온 실제 주인과 계정을 공유할 수 있다.

* 같은 이메일의 회원이 있고 아직 연결되지 않았으면 로그인시키지 않고 연결 절차로 안내한다.
* **기존 비밀번호를 확인한 뒤에만** `SocialAccount`를 연결한다. 한 회원이 여러 로그인 방법을 가질 수 있다.
* 카카오 인가코드는 한 번만 쓸 수 있으므로, 카카오 신원을 담은 짧은 수명의 서명 티켓으로 연결 단계까지 이어간다.
  * `POST /api/auth/oauth/kakao`가 200과 `linkTicket`(`type=social_link`, 10분, 회원 ID·제공자·제공자 회원 번호)만 준다. 토큰은 주지 않는다.
  * `POST /api/auth/oauth/link` `{linkTicket, password}` : 비밀번호가 맞으면 연결하고 로그인시킨다. 어느 회원인지는 티켓이 알고 있어 아이디를 묻지 않는다. 티켓이 끝났거나 회원이 탈퇴했으면 `OAUTH_LINK_EXPIRED`(401-10), 그 사이 다른 회원에 연결됐으면 `OAUTH_LOGIN_CONFLICT`.
  * 웹은 티켓을 HttpOnly 쿠키 `oauth_link`에 두고 `/login/link`에서 비밀번호를 묻는다.
* 비밀번호가 없는 회원(다른 소셜로만 가입)이면 `OAUTH_LINK_REQUIRED`(409-15)로 안내만 한다. 연결 방법은 두 번째 소셜 로그인을 추가할 때 정한다.
* 웹과 앱에 같은 규칙을 적용한다.

#### 로그인 시도 제한 (2026-12-30 구현, `PasswordAttempts`)

* 같은 `loginId`로 10번 실패하면 15분 동안 비밀번호 로그인을 막는다. 성공하면 횟수를 지운다.
* 15분은 첫 실패부터 센다. 횟수 증가와 만료 설정은 Redis에서 한 번에 처리한다(만료 없는 키가 남으면 계속 막힌다).
* 막혔으면 429(`TOO_MANY_PASSWORD_ATTEMPTS`, 429-01)와 남은 시간을 알린다. 막힌 동안 더 시도해도 시간은 늘지 않는다.
* BCrypt 비교 **전에** 횟수를 먼저 올린다. 틀린 뒤에 올리면 한꺼번에 보낸 요청이 모두 확인을 통과한다. 서버 오류로 확인하지 못했으면 되돌린다.
* BCrypt 비교 전에 차단 여부를 확인한다. 없는 `loginId`도 똑같이 세고 같은 응답을 준다.
* 소셜 계정을 연결할 때의 비밀번호 확인은 로그인과 횟수를 함께 센다.
* 비밀번호 변경의 "현재 비밀번호"에도 같은 제한을 두되 회원별로 따로 센다. 훔친 세션으로 맞혀 보는 것을 막으면서, 본인이 틀렸을 때 다른 기기의 로그인까지 막지 않기 위해서다.
* 이미 로그인된 세션과 연결된 소셜 로그인은 막지 않는다.
* IP만으로 막지 않는다. BFF를 거친 요청은 여러 사용자가 같은 IP로 보일 수 있다. 여러 아이디를 훑는 공격의 대응은 따로 정한다.

#### 가입 이메일 인증 (2026-12-30 구현, `domain/member/email`)

* 자체 가입은 **이메일을 인증한 뒤에만** 계정을 만든다. 순서: 이메일 입력 → 6자리 코드 확인 → 나머지 정보 입력 → 가입. 웹과 앱에서 같은 방식으로 쓰도록 링크가 아니라 코드를 쓴다.
  * `POST /api/auth/email-codes` `{email, purpose}` → `{expiresIn, resendAfter}`. `purpose`는 `SIGNUP`이나 `PASSWORD_RESET`이고, 한쪽 코드를 다른 쪽에 쓸 수 없다. 탈퇴용(`WITHDRAWAL`)은 이 공개 주소에서 받지 않는다(§3.6).
  * `POST /api/auth/email-codes/verify` `{email, purpose, code}` → `{emailTicket, expiresIn}`. 증표는 Redis에 있는 무작위 값이며 30분 동안 한 번만 쓴다. 코드를 지우는 것과 증표를 저장하는 것은 한 번에 처리한다.
  * 가입할 때 서버가 증표의 이메일로 계정을 만든다. 요청 본문으로 이메일을 받지 않는다. 증표는 DB에 저장된 뒤에 지워, 아이디나 닉네임이 겹치면 고쳐서 다시 낼 수 있다.
* 코드는 10분 동안 쓸 수 있고 5번 틀리면 버린다. 새 코드를 보내면 앞의 코드는 못 쓴다. Redis에는 코드 대신 HMAC만 둔다.
* 발송 제한: 같은 이메일은 용도와 상관없이 60초에 한 번, 하루 10번. 나머지는 용도별이고 `app.email-code`에서 바꾼다.

  | 용도 | IP당 시간 | IP당 하루 | 서버 분당 | 서버 시간당 |
  |---|---|---|---|---|
  | 가입 | 12 | 15 | 10 | 25 |
  | 비밀번호 재설정 | 3 | 5 | 3 | 8 |
  | 탈퇴 | 없음(로그인한 회원) | 없음 | 20 | 200 |

  * 가입은 연습실의 같은 와이파이에서 단원들이 함께 하는 경우를 생각해 넉넉히 둔다.
  * IP는 화면 서버가 비밀값(`BFF_SECRET`)과 함께 알려 준 것만 믿는다. 아니면 Nginx가 본 접속 주소를 쓴다. IPv6는 /64로 묶고 Redis에는 해시만 둔다.
* 하루 예산: 메일 서비스의 무료 한도(하루 100통)를 용도별로 나눈다. 가입 50, 재설정 20, 탈퇴 코드 5, 탈퇴 안내 5, 알림 15(`app.mail-budget`). 나머지 5통은 수동 시험 몫이다. 메일 서비스와 같이 UTC 자정(한국 시간 오전 9시)에 새로 시작한다.
  * 예산이 없으면 코드 요청은 503이다. 탈퇴 신청은 안내 메일 없이 그대로 처리한다. 알림 메일은 시도 횟수를 늘리지 않고 기다린다.
  * 가입하지 않은 주소의 재설정 요청도 센다. 세지 않으면 가입한 주소인지 드러난다. 그래서 실제로 보내지 않고도 재설정 예산이 줄 수 있다.
* **이미 가입한 이메일인지 화면에 드러내지 않는다.** 응답은 같게 주고, 그 주소로는 코드 대신 이미 가입했다는 안내 메일을 보낸다.
* 메일은 요청이 끝난 뒤 따로 보낸다. 보낼 자리를 **회원을 조회하기 전에** 잡고, 메일 서버가 설정되지 않았거나 밀려 있으면 503(`MAIL_UNAVAILABLE`)이다. 자리를 나중에 잡으면 가입한 주소와 아닌 주소의 응답이 달라질 수 있다. 코드는 메일 제목과 로그에 넣지 않는다. 보내다 실패한 횟수는 `mail.failed`로 센다.
* 에러코드: `EMAIL_CODE_INVALID`(400-11, 틀림과 만료를 구분하지 않는다), `EMAIL_TICKET_EXPIRED`(400-12), `TOO_MANY_EMAIL_CODES`(429-02), `MAIL_UNAVAILABLE`(503-02).
* 카카오 가입자는 카카오가 확인한 이메일을 쓰므로 추가로 인증하지 않는다.
* 웹은 증표를 용도별 HttpOnly 쿠키(`email_ticket_signup`, `email_ticket_reset`)에 두고 화면에는 증표를 가리키는 값(`ticketId`, 해시 앞 16자)만 준다. 두 탭에서 다른 이메일을 확인하면 쿠키는 나중 것만 남으므로, 화면이 낸 `ticketId`가 쿠키와 다르면 서버로 보내지 않고 처음부터 하게 한다. 카카오 연결 티켓(`oauth_link`)도 같다. 가입이나 재설정에 성공해도 이메일 증표 쿠키는 지우지 않는다. 그 사이 다른 탭이 새로 받은 증표를 지울 수 있어서다. 쓴 증표는 서버에서 이미 무효다.

### 3.2 프로필 API (구현 완료, 2026-07-15 — 모두 인증 필요, principal = JWT 회원 id)

* 닉네임·프로필·사진을 저장할 때는 먼저 회원 행을 잠그고 탈퇴 여부를 다시 본다. 비밀번호 변경이나 탈퇴와 겹쳤을 때 옛 비밀번호나 지운 개인정보가 되살아나지 않게 하기 위해서다. `Member`는 바뀐 열만 저장한다.

* `GET /api/members/me` (인증) → `{id, nickname, role, verified}`. 프로필과 분리된 공용 신원 소스(작성자/어드민 판정용). verified는 VERIFIED-PERFORMER 파생.
* `PATCH /api/members/me` (인증) → 닉네임 변경. 신규 소셜 회원은 `{nickname, agreedTerms: true, agreedPrivacy: true}`로 가입을 완료하고 동의 이력을 남긴다. 이미 완료된 회원의 동의 필드는 무시한다.
  * 인증 연주자는 관리자가 승인해야 바뀐다. 바로 바꾸려 하면 409(`NICKNAME_NEEDS_APPROVAL`)다. `DOMAIN-VERIFIED-PERFORMER-STATUTE.md` §4.4.
* `GET /api/members/me/profile` : 내 프로필. 미생성 시 빈 기본값(404 아님) → `ProfileResponse{instruments[], bio, profileImageUrl}`
* `PUT /api/members/me/profile` : 전체 교체 upsert. body `{instruments: [코드], bio}` (악기 최대 10개, bio 최대 500자)
* `PUT /api/members/me/profile/image` : multipart(`file`) 이미지 교체. `image/*`만 허용(위반 시 400-02), 새 파일 저장 확정 후 옛 파일 삭제
* `GET /api/v1/public/profile-options` : 악기 선택지 `{code, label}` 목록. 비회원도 구인 목록을 파트로 거르므로 로그인 없이 읽는다(2026-12-30)
* 에러코드 추가: `MEMBER_NOT_FOUND`(404-03)

#### 다른 회원의 프로필 (2026-12-30 구현)

* `GET /api/public/members/{id}/profile` : 비회원용. 지금 인증이 유효하고 그 인증에서 공개에 동의한 회원만 나온다.
* `GET /api/members/{id}/profile` : 로그인한 회원용.
* 둘 다 `{id, nickname, verified, instruments[{code, label}], bio, profileImageUrl}`을 준다. 비공개, 없는 회원, 가입을 마치지 않은 회원, 탈퇴했거나 신청한 회원은 모두 같은 404(`MEMBER_NOT_FOUND`)다.
* 웹 화면은 `/members/{id}`다. 피드·댓글의 이름과 사진, 공연·모집 상세와 지원자 목록의 이름에서 들어간다. 줄 전체가 링크인 목록에서는 잘못 누르지 않도록 이름을 링크로 만들지 않는다.

* 인증 연주자의 프로필은 비회원에게도 공개하고, 일반 회원의 프로필은 로그인한 회원에게만 보여준다.
* 인증이 회수되면 일반 회원과 같은 규칙으로 돌아간다.
* 이메일, `loginId`, 가입일은 싣지 않는다.
* **닉네임과 배지는 비회원에게도 공개한다.** 피드, 공연, 모집 공고에 같은 규칙을 적용한다. 가입과 닉네임 변경 화면에서 닉네임이 외부에 공개된다고 안내한다.
* 탈퇴 유예 중이거나 탈퇴한 회원의 프로필은 보여주지 않는다.
* 주소에는 바뀔 수 있는 닉네임이 아니라 고정된 회원 식별자를 쓴다.

#### 다른 도메인에 주는 표시정보 (2026-12-29)

* 로그인한 회원에게 주는 응답은 `MemberDisplay{id, nickname, verified, profileImageUrl, hasProfile}`를 쓴다. `hasProfile`이 false면 프로필로 연결하지 않는다. 이미지가 없거나 탈퇴한 회원이면 `profileImageUrl`은 null이다.
* 비회원에게 주는 응답은 `PublicMemberDisplay{id, nickname, verified}`를 쓰고 `MemberQueryService.findPublicDisplaysByIds`로 조회한다. 이미지는 싣지 않는다. id는 프로필을 비회원에게 공개한 회원만 넣고 나머지는 null이다.
* 이미지 키는 회원 묶음마다 한 번에 조회한다. 회원 수만큼 조회가 늘지 않아야 한다.

### 3.2.1 회원 검색 (2026-09-09 도입)

CHAT이 1:1 대화를 시작할 때 상대를 고르려면 닉네임으로 사람을 찾을 수 있어야 한다.
그전에는 화면이 **회원 id를 숫자로 입력받고** 있었는데, 그건 사용자가 알 수 있는 값이 아니다.

* `GET /api/members/search?q=&size=` (인증) → `MemberDisplay[]` (`{id, nickname, verified, profileImageUrl}`)
* **회원 목록을 여는 일**이므로 아래를 규칙으로 못박는다.
  * **인증 필수.** 비로그인에게는 열지 않는다(공개 조회 경로 `/api/public/**`에 두지 않는다).
  * 응답은 `MemberDisplay`뿐이다. 이메일·로그인 id·가입일 등 **식별·연락 정보는 절대 싣지 않는다.**
  * `q`는 **공백 제거 후 2자 이상**이어야 한다. 1자로 전체 회원을 훑는 것을 막는다. 미만이면 빈 목록(400이 아니다 — 타이핑 중이 정상 상태다).
  * 부분 일치(대소문자 무시). 접두 일치만 하면 "정하윤"을 "하윤"으로 못 찾는다.
  * `size` 기본 10 / 최대 20. 페이징을 주지 않는다 — 더 보려면 더 정확히 입력하게 한다.
  * **본인은 결과에서 제외**한다(자기 자신과 대화할 수 없다).
  * **가입을 마치지 않았거나, 탈퇴했거나, 탈퇴를 신청한 회원은 제외**한다. 탈퇴 시 닉네임이 `탈퇴한회원_…`으로 바뀌므로 검색에 걸릴 수 있다.
* 정렬은 닉네임 오름차순. 관련도 정렬은 두지 않는다(결과가 최대 20건이라 의미가 없다).

### 3.3 입력 검증 (2026-09-09 도입)

**2026-09-09 이전에는 검증이 하나도 없었다.** `SignupRequest`에 제약 애노테이션이 없었고
컨트롤러에 `@Valid`도 없어서, 운영에서 비밀번호 `1` / 이메일 `not-an-email` / 닉네임 공백 한 칸으로
가입과 로그인이 됐다. 다른 도메인 DTO에는 검증이 있었는데 **가장 바깥 입구인 MEMBER만** 빠져 있었다.

| 항목 | 규칙 | 왜 |
|---|---|---|
| `loginId` | 8~20자, `^[a-z0-9_]+$` | 대소문자 혼용은 "같은 아이디"로 착각하게 만든다. 로그인 열쇠라 모양을 좁힌다 |
| `password` | 8~20자, 공백 불가 | 길이를 기준으로 삼는다. 특수문자 강제는 오히려 예측 가능한 변형(`Password1!`)을 부른다는 게 NIST 권고다. 서비스 입력 길이를 아이디와 같은 20자로 제한한다 |
| `email` | 형식 검증, 최대 254자 | 연락과 소셜 로그인 때의 기존 회원 확인에 쓴다. 형식이 깨지면 둘 다 못 한다 |
| `nickname` | 2~20자, **앞뒤 공백 금지** | 표시명이다. 공백만으로 된 닉네임을 막는다 |

* **서버가 `@Valid`로 강제한다.** 화면 검증은 편의일 뿐이다.
* **비교하는 값은 저장 전에 같은 모양으로 맞춘다**(`MemberIdentity`). 앞뒤 공백은 모두 지운다.
  * `loginId`, `email`: 소문자로 바꿔 저장한다. 로그인할 때 입력한 아이디도 똑같이 바꿔 찾는다.
  * `nickname`: 쓴 모양을 그대로 보이되 한글 자모가 풀린 글자는 합친다(NFC). 2~20자는 이렇게 맞춘 뒤에 센다. **대소문자만 다르면 같은 닉네임으로 본다.** 자기 닉네임의 대소문자만 바꾸는 것은 허용한다. 인증 연주자가 심사받고 있는 이름도 쓸 수 없다.
  * DB도 `lower(nickname)` 유니크 인덱스와 이메일 소문자 `check`로 같은 규칙을 지킨다.
* 비밀번호 확인(재입력)은 **화면에서만** 다룬다. 서버로 보내지 않는다 — 서버가 확인할 것이 없고,
  같은 비밀번호를 한 번 더 실어 보낼 이유도 없다.
* `LoginRequest` / `OAuthLoginRequest`도 `@NotBlank`를 붙인다. 빈 요청은 서비스까지 가지 않는다.

### 3.4 동의 (2026-09-09 도입)

* 종류는 둘이며 **둘 다 필수**다: `TERMS`(이용약관), `PRIVACY`(개인정보 수집·이용).
  선택 동의(마케팅 등)는 두지 않는다 — 보내는 것이 없으므로 받을 이유가 없다.
* 버전은 문서 상단의 날짜 문자열(`2026-09-09`)이고 상수로 관리한다. 문서를 고치면 버전을 올린다.
* **가입 완료 시 동의가 없으면 거절한다.** 자체 가입은 가입 요청에서, 신규 소셜 가입은 온보딩 티켓을 사용한 닉네임 설정 요청에서 둘 다 확인한다. `CONSENT_REQUIRED`(400-04).
* 소셜 경로: 카카오 로그인 버튼은 즉시 인가를 시작한다. 신규 회원은 자동 생성 뒤 닉네임 설정으로 이동하며, 그 화면에서 필수 동의와 닉네임을 함께 제출해야 `onboardingComplete=true`가 된다. 완료 전 상태로 다시 카카오 로그인하면 `isNewMember: true`로 닉네임 설정을 재개한다. 완료 전에는 `GET`/`PATCH /api/members/me` 외의 인증 API를 서버 필터가 403으로 차단한다.
* 기존 회원(이 규칙 도입 전 가입자)은 동의 이력이 없다. 소급해 만들지 않는다 —
  받지 않은 동의를 있었던 것처럼 기록하는 것이 더 나쁘다.

### 3.5 비밀번호 변경 (2026-09-09 도입)

**바꿀 방법이 없었다.** 회원이 스스로 할 수 있는 것은 프로필 수정과 탈퇴뿐이라,
비밀번호가 새면 **탈퇴 말고는 손쓸 방법이 없었다.**

* `PUT /api/members/me/password` (인증). body `{currentPassword, newPassword}`
  → `TokenPairResponse`.
* **현재 비밀번호를 확인한다.** 인증된 요청이어도 다시 묻는다 — 자리를 비운 사이
  남이 쥔 화면으로 비밀번호가 바뀌면 계정을 통째로 빼앗긴다.
* 새 비밀번호는 가입과 **같은 규칙**(8~20자, 공백 불가)을 따른다(§3.3). 규칙이 갈리면 어느 한쪽이 약해진다.
* **같은 값으로는 바꿀 수 없다.** 바꾼 줄 알았는데 그대로인 상태를 만들지 않는다.
* **소셜 전용 회원은 바꿀 수 없다.** `password`가 null이라 확인할 현재 값이 없다.
  자체 로그인을 새로 여는 것은 다른 기능이므로 여기서 하지 않는다.
* **성공하면 refresh 세션을 전부 철회한다.** 비밀번호를 바꾸는 이유의 절반이
  "남이 들어와 있을지 모른다"이므로, 다른 기기를 끊지 않으면 바꾸나 마나다.
  * 다만 **부른 본인에게는 새 토큰 쌍을 발급해 돌려준다.** 전부 끊고 끝내면
    비밀번호를 바꾼 사람이 자기도 튕겨 나가 다시 로그인해야 한다.
  * 다른 기기는 이미 받은 access도 다음 요청부터 막히고, 열려 있던 채팅은 바로 끊긴다.
* 에러코드: `CURRENT_PASSWORD_MISMATCH`(400-05), `PASSWORD_UNCHANGED`(400-06),
  `PASSWORD_NOT_SET`(400-07)
* 확인 입력(새 비밀번호 재입력)은 **화면에서만** 다룬다. 서버로 보내지 않는다.

철회된 옛 세션으로 갱신을 시도하면 401로 거부될 뿐, 본인의 새 세션에는 영향이 없다.

#### 비밀번호 재설정과 아이디 찾기 (2026-12-30 구현, `PasswordResetService`)

* 이메일 입력 → 6자리 코드 확인(§3.1과 같은 구조) → 새 비밀번호 설정. 웹 화면은 `/password-reset`이고 로그인과 카카오 연결 화면에서 갈 수 있다.
  * `POST /api/auth/password-reset` `{emailTicket, newPassword}`.
* 가입 여부를 드러내지 않는다. 없는 이메일이면 메일을 보내지 않고 같은 응답을 준다.
* 메일에 `loginId`를 함께 적어 아이디 찾기를 겸한다.
* 비밀번호가 없는 소셜 전용 회원에게는 코드 대신 소셜 로그인을 안내하는 메일을 보낸다.
* 코드를 확인한 뒤 비밀번호가 바뀌었거나 탈퇴했으면 그 증표로 바꿀 수 없다. 회원 행을 잠그고 확인한다.
* 새 비밀번호는 가입과 같은 규칙(§3.3)을 따른다.
* 성공하면 **모든 기기의 세션을 삭제**하고 로그인과 비밀번호 변경의 실패 횟수를 지운다. 자동으로 로그인시키지 않는다.

### 3.6 회원 탈퇴 (2026-12-30부터 7일 유예)

신청(`MemberWithdrawalService`) → 7일 동안 취소 가능 → 확정(`MemberEraser`) 순서다. **사람은 지우고 글은 남긴다.** 작성물까지 지우면 남의 글타래가 무너진다.

#### 신청

* `POST /api/members/me/withdrawal` `{password}` 또는 `{code}` → `{deadline}`. 이 시각 전까지 취소할 수 있다.
* 비밀번호가 있는 회원은 비밀번호로, 소셜 전용 회원은 이메일 코드로 본인을 확인한다. 서로 바꿔 쓸 수 없다.
  * 비밀번호가 틀린 횟수는 비밀번호 변경과 함께 센다.
  * 코드는 `POST /api/members/me/withdrawal/code`가 로그인한 회원의 이메일로만 보낸다. 로그인 없이 부르는 `/api/auth/email-codes`는 이 용도(`WITHDRAWAL`)를 받지 않는다.
* 신청하면 모든 기기에서 바로 로그아웃하고, 기한을 메일로 알린다. 메일을 보내지 못해도 신청은 된다.
* 웹은 화면을 연 회원의 번호를 함께 보낸다. 그 사이 다른 탭에서 계정을 바꿨으면 409이고 아무도 탈퇴되지 않는다.

#### 유예 중

* 어떤 API도 쓸 수 없고 채팅에도 연결할 수 없다. 로그인하면 토큰 대신 `withdrawalTicket`(`type=withdrawal_cancel`, 10분)과 `withdrawalDeadline`을 준다. 웹은 티켓을 HttpOnly 쿠키 `withdrawal_ticket`에 두고 `/login/withdrawal`에서 취소할지 묻는다. 취소하지 않고 나가거나, 다른 계정으로 로그인하거나, 로그아웃하면 쿠키를 지운다. 남겨 두면 같은 브라우저를 쓰는 다른 사람이 비밀번호 없이 취소하고 로그인할 수 있다.
* `POST /api/auth/withdrawal/cancel` `{withdrawalTicket}` : 취소하고 로그인시킨다. 티켓은 신청 번호와 그때의 비밀번호에 묶여 있다. 취소했다가 다시 신청했거나 비밀번호를 재설정했으면 앞 티켓은 못 쓴다.
* 비밀번호 재설정은 할 수 있다. 재설정은 취소가 아니다.
* 새 소셜 계정을 연결할 수 없고 관리자로 올리지 않는다. 회원 검색에서 빠진다. 이메일·아이디·닉네임은 확정될 때까지 다른 사람이 쓸 수 없다.
* 이미 쓴 글과 채팅의 이름은 그대로 보인다. 프로필은 볼 수 없고(§3.2), 구인 공고는 감춘다(`DOMAIN-RECRUITMENT-STATUTE.md` §3.5). 공연의 표시는 그 도메인을 점검할 때 정한다.

#### 확정

* 신청하고 정확히 7일이 되면, 정리 작업이 돌기 전이라도 취소와 재설정을 할 수 없다(`WITHDRAWAL_IN_PROGRESS`).
* `WithdrawalScheduler`가 **매시간** 기한이 지난 회원을 지운다. 처음에는 매일 실행하기로 했으나, 그러면 최대 하루 동안 취소도 재가입도 할 수 없어 매시간으로 바꿨다.
  * 회원마다 따로 저장하고, 행을 잠근 뒤 상태를 다시 본다. 한 명이 실패해도 나머지는 계속하고, 여러 서버가 함께 돌아도 한 번만 처리한다.
  * 실패 횟수는 `member.withdrawal.failed`, 기한이 하루 넘게 지났는데 남은 회원 수는 `member.withdrawal.overdue`로 낸다. 알림은 인프라 단계에서 건다.
* 되돌릴 수 없다. 행은 남기고 개인정보만 지운다.
  * `loginId`, `password` → `null`
  * `email` → `deleted-{무작위 UUID}@attacca.invalid` (유니크 제약 때문에 비울 수 없다. `.invalid`는 RFC 2606이 이 용도로 예약한 TLD라 실수로도 발송되지 않는다)
  * `nickname` → `탈퇴한회원_{무작위 UUID}`. 20자를 넘고 추측할 수 없어 다른 회원이 먼저 가질 수 없다. 화면과 API에는 `탈퇴한회원`으로만 내보낸다(`Member.displayNickname`)
  * 인증 신청의 지원 사유·증빙 링크·처리 사유·승인 당시 닉네임을 지우고, 심사 중이면 거절, 인증 상태면 철회로 끝낸다. 처리한 관리자와 시각은 남긴다. 닉네임 변경 이력의 이름과 사유도 지운다
  * 회원이 한 신고의 설명을 지운다. 신고 사실은 남긴다
  * 팔로우와 차단 관계를 양쪽 모두 지운다
  * 답을 기다리던 채팅 요청은 거절된 것으로 바꾸고, 주고받은 단체방 초대는 지운다
  * 받은 알림과 알림 메일 설정을 지운다. 상대가 받은 알림의 취소 사유는 상대의 기록이라 90일까지 남는다
  * `MemberProfile`의 자기소개와 사진, `SocialAccount` 삭제. 사진 파일은 같은 트랜잭션에서 지울 파일(`DELETING`)로 표시하고, 매시간 도는 파일 정리 작업이 지운다. 실패하면 다음 시간에 다시 하고 `storage.cleanup.failed`로 센다
  * `deletedAt` 기록
  * 모집 중이던 구인 공고를 마감한다
* 확정한 뒤에는 같은 이메일이나 소셜 계정으로 새로 가입할 수 있다.
* 동의 이력(`MemberConsent`)은 남긴다(§2). 보관과 파기 기준은 출시 전에 법률 확인을 받는다.
* 에러코드: `WITHDRAWAL_IN_PROGRESS`(409-16), `WITHDRAWAL_TICKET_EXPIRED`(401-11), `CURRENT_PASSWORD_MISMATCH`(400-05). `MEMBER_ALREADY_WITHDRAWN`(409-07)은 없앴다.

---

## 4. 권한 규칙

* 신규 회원 기본 권한은 `ROLE_USER`.
* `ROLE_ADMIN` 부여/회수는 관리 기능으로만 수행한다. (일반 API로 노출하지 않음)

### 4.1 어드민 부트스트랩 (2026-09-09 도입)

**첫 어드민을 만들 방법이 없었다.** 코드에 ADMIN을 부여하는 경로가 전혀 없어 DB를
직접 고쳐야 했고, 그러지 않으면 배포된 서비스는 **영영 공지를 못 올리고 인증 연주자를
승인할 수 없었다.** 운영 구멍이었다.

* 환경변수 `ADMIN_LOGIN_IDS`(쉼표 구분)에 적힌 loginId를 **기동 시 ADMIN으로 올린다.**
* **올리기만 한다. 내리지 않는다.** 목록에서 이름을 빼도 강등되지 않는다 —
  설정 파일 한 줄로 운영자가 조용히 사라지면 그게 더 위험하다. 회수는 사람이 판단해서 한다.
* **계정을 만들지 않는다.** 없는 loginId는 경고만 남기고 넘어간다. 기동을 막지 않는다 —
  어드민 하나 때문에 서비스 전체가 안 뜨는 것이 더 나쁘다. 가입한 뒤 다시 띄우면 올라간다.
* **이미 ADMIN이면 아무것도 하지 않는다.** 여러 번 떠도 로그가 늘지 않는다.
* **모든 승격을 로그로 남긴다.** 권한이 조용히 올라가는 일이 없어야 한다.
* 값이 비어 있으면(기본) 아무 일도 하지 않는다.

**승격은 다음 요청부터 반영된다.** 권한을 토큰이 아니라 DB에서 읽으므로 다시 로그인하지 않아도 된다
(`DOMAIN-COMMON-STATUTE.md` §4.2).

**신뢰 경계**: 이 환경변수를 쥔 사람이 어드민을 만들 수 있다. DB 접근 권한과 같은
수준이며, DB 자격증명을 나눠 주는 것보다 낫다. 값은 커밋하지 않는다.

> 어드민이 다른 회원을 승격시키는 API는 아직 없다. 두 번째 어드민도 이 환경변수로 만든다.

---

## 5. 주요 기능(초안)

* 회원가입 (자체)
* 로그인 (자체 / 소셜)
* 내 프로필 조회/수정 (BE 2026-07-15, FE 화면 2026-07-16 완료)
* 프로필 이미지 업로드 (FileStorage 경유; FE 즉시 업로드 2026-07-16 완료)
* 다른 회원 프로필 조회 (공개 범위 내)

---

## 6. 테스트

* 회원가입/로그인 성공·실패 케이스
* 중복 loginId/email/nickname 검증
* 소셜 로그인 신규/기존 분기
* 권한별 접근 제어
