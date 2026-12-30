# ARCHITECTURE-STATUTE

아키텍처 구현 규칙. 구조가 바뀌면 이 문서를 갱신한다.

---

## 1. 기술 스택

### Backend

* 언어/런타임: Java 21
* 프레임워크: Spring Boot 3.4.x (안정 버전 사용, 4.x는 사용하지 않는다)
* 빌드: Gradle (Kotlin DSL, `build.gradle.kts`)
* 데이터: Spring Data JPA + PostgreSQL 17 (로컬 개발은 레포 루트 `docker-compose.yml`, `docker compose up -d`. 테스트는 Testcontainers가 띄운 진짜 PostgreSQL에서 돌아 Docker가 필요하다)
  * 동시에 온 중복 요청은 DB 유니크 제약이 마지막에 막는다. 제약 이름을 `ConstraintErrors`에 등록하면 사용자에게 409와 이유를 알린다. 등록하지 않은 제약은 서버 오류로 남는다.
  * 제약에 걸린 예외를 같은 트랜잭션에서 무시하고 이어 가지 않는다. PostgreSQL은 그 트랜잭션을 더 쓰지 못한다. 겹쳐도 되는 저장은 `on conflict do nothing`을 쓴다.
  * JVM 시간대는 `Asia/Seoul`이다(`AttaccaApplication.main`이 정한다). 시각은 시간대 없는 `timestamp(6)`에 한국 시각으로 저장한다.
* 보안: Spring Security
  * 자체 회원가입: JWT 기반 인증
  * 소셜 로그인: OAuth2 (카카오/구글 등)
* 실시간 채팅: WebSocket(STOMP) + RabbitMQ STOMP relay. Redis는 로그인 세션, 로그인 종료 신호, 접속 상태에 쓴다.
* 파일 저장: S3(`FileStorage` 인터페이스 뒤). 브라우저가 서명된 주소로 직접 올리고 CloudFront로 내려받는다. 로컬과 테스트는 S3와 호환되는 SeaweedFS를 쓴다. 실제 AWS에서는 아직 확인하지 않았다.
* 관리 포트: 9000에서 `health`와 `prometheus`만 연다. Nginx는 이 포트를 밖에 내보내지 않는다.
* 임시 첨부 정리: Spring Scheduling(`SchedulingConfig`)으로 만료된 `TEMPORARY` 첨부를 정리한다. 지우기 전에 `DELETING`으로 바꿔 커밋하며, 이 상태의 파일은 글에 붙일 수 없다.

### Frontend

* Next.js 16 (App Router) / React 19 / TypeScript / Tailwind CSS v4 / Vitest. 패키지 매니저 npm.
* 위치: `FE/`. BE와 독립 실행(`cd FE && npm run dev`, 기본 :3000).
* **BFF 패턴**: 브라우저는 Next(same-origin)하고만 통신하고, Next 서버가 Spring을 서버 간 호출한다.
  인증 정보는 httpOnly 쿠키(`access_token`/`refresh_session`)로 다루며 UI JavaScript는 쿠키를 읽지 않는다. `refresh_session`은 서명된 refresh 토큰이고 BE는 원문이 아닌 해시를 Redis 키로 사용한다. 기존 `refresh_token` 쿠키는 호환 삭제 대상이다.
  * 계층: `lib/server/*`(순수 로직·쿠키·reissue) → `app/api/bff/**`(라우트 핸들러 글루) → `app/**`(UI).
  * BE 호출 주소는 서버 env `BE_BASE_URL`(클라이언트 노출 금지). 통신은 네이티브 fetch(라이브러리 미도입).
  * 소셜 로그인: 카카오는 서버 라우트 `/api/bff/oauth/kakao/start`(state 발급→카카오 302)와 `/api/bff/oauth/kakao/callback`(state 대조→code를 60초 쿠키에 맡김), 화면 `/login/kakao`, `/api/bff/oauth/kakao/complete`(BE 코드교환→쿠키)로 처리. 화면을 거치는 이유는 다른 탭의 재발급과 차례를 지키기 위해서다. CSRF `state`는 서버 생성·httpOnly 쿠키(`oauth_state`)·단일사용. 신규 회원은 정식 access/refresh가 아닌 짧은 수명의 온보딩 티켓으로 닉네임 설정·필수 동의 화면에 진입하고, 완료 시 정식 토큰을 발급한다. BE `SecurityConfig`가 완료 전 일반 API를 막는다. `KAKAO_CLIENT_ID`/`KAKAO_REDIRECT_URI`는 서버 env.
  * 프로필: `/profile`(조회/수정 모드) + BFF `PUT /api/bff/me/profile`(악기·자기소개), `PUT /api/bff/me/profile/image`(멀티파트 즉시 업로드), `GET /api/bff/profile-options`. 멀티파트 위해 `beFetch`는 body가 FormData면 content-type을 붙이지 않는다.
  * 화면 라우트는 데이터 요청·상태·lifecycle을 조합하고, 재사용 가능한 화면 조각은 `components/<domain>/`에 둔다. 통신·스크롤처럼 ref와 cleanup을 공유하는 orchestration은 근거 없이 UI 컴포넌트나 범용 hook으로 옮기지 않는다.
  * 복잡한 화면을 기능 단위로 분리할 때는 `features/<domain>/` 아래에 화면 조각(`components`), 상태 조정(`hooks`), 화면 전용 모델(`model`), 기존 HTTP primitive를 호출하는 어댑터(`api`)를 둔다. 경로 진입점인 `app/**/page.tsx`는 조립만 담당하며, BFF 라우트는 파일 시스템 경로 유지를 위해 이동하지 않는다. 현재 `/profile`에 적용했다.
* 동일 BE API를 모바일 앱이 재사용할 수 있도록 API 소비 방식을 플랫폼 독립적으로 유지한다.

---

## 2. BE 패키지 구조

도메인별 패키지 + 계층형 구조를 사용한다.

```
com.back
├── domain
│   ├── member
│   │   ├── controller
│   │   ├── service
│   │   ├── repository
│   │   ├── entity
│   │   └── dto
│   ├── verifiedperformer
│   ├── feed
│   ├── performance
│   ├── recruitment
│   ├── chat
│   ├── notice
└── global
    ├── config          // 공통 JPA·MVC 설정
    ├── security        // 인증/인가 공통 정책, JWT, 세션 저장소
    │   ├── auth        // 인증 API와 요청·응답 DTO
    │   ├── handler     // 인증·인가 오류 처리
    │   ├── jwt
    │   ├── onboarding
    │   ├── session
    │   └── token
    ├── websocket       // STOMP 인증, 채팅 접속 상태, WebSocket 설정
    ├── exception       // 전역 예외 처리, 공통 예외, 에러 코드
    ├── common          // BaseEntity, 공통 응답 래퍼 등
    └── storage         // 공용 파일 처리
        ├── upload      // 직접 업로드 API(시작·완료), 파일 형식 확인
        ├── attachment  // 첨부 응답
        ├── adapter     // FileStorage 포트와 S3 구현
        ├── cleanup     // 쓰지 않은 파일 정리 스케줄
        ├── config      // 저장소 설정
        ├── metadata    // 파일 메타데이터·저장소·상태
        └── FileService // 도메인이 파일을 붙이고 떼는 창구, 접근 URL
```

* 각 도메인은 위 계층(controller/service/repository/entity/dto)을 자체적으로 갖는다.
* 도메인 간 협력은 서비스 계층을 통해서만 한다.
* 도메인 DTO의 HTTP 입력·출력 타입은 `dto/request`와 `dto/response`로 분리한다. 뷰 모델·정렬/범위 타입은 사용처에 따라 기존 DTO 패키지에 둔다.
* 올리는 과정은 `UploadService`가, 올린 파일을 글에 붙이고 떼는 일은 `FileService`가 맡는다. 도메인은 `FileService`만 쓴다.

---

## 3. 파일 저장 규칙

* 파일 저장 접근은 반드시 `FileStorage` 인터페이스를 통해서만 한다. 도메인 서비스가 S3 SDK나 물리 경로를 직접 다루지 않는다.
* 저장 결과는 물리 경로가 아니라 **논리 key + 접근 URL**로 다룬다.
* 접근 URL은 `FILES_BASE_URL + key`로 만든다. CDN을 바꿀 때 이 값만 바꾼다.
* 브라우저가 S3에 직접 올린다. 파일이 서버와 Vercel을 지나지 않는다. 절차와 제한은 `DOMAIN-COMMON-STATUTE.md` §7이 정한다.
* 업로드 파일 메타데이터는 공용 `FileMetadata` 엔티티에 저장한다. (`DOMAIN-COMMON-STATUTE §7`)
* 운영에서는 EC2의 IAM 역할로 접근한다. 접근 키(`S3_ACCESS_KEY`, `S3_SECRET_KEY`)는 로컬과 테스트에서만 쓴다.

---

## 4. 실시간 채팅 규칙

* 클라이언트-서버 실시간 통신은 WebSocket(STOMP)으로 한다.
* 구독 주소(`/topic`)는 RabbitMQ가 맡는다. 회원들이 서로 다른 서버에 붙어 있어도 메시지가 전달되므로 BE를 여러 대 켤 수 있다.
* 접속 상태(`PresenceRegistry`)는 Redis에 둔다. 서버가 갑자기 꺼져도 90초 뒤 저절로 오프라인이 된다.
* RabbitMQ와 끊기면 브라우저 연결도 끊는다. 화면은 다시 연결하면서 놓친 메시지를 조회한다. RabbitMQ와 이어지지 않은 서버는 헬스체크에 실패한다.
* 채팅 메시지는 DB에 영속화한다. (히스토리 조회 지원)

---

## 5. 배포

* 화면은 Vercel, 백엔드는 EC2로 나눈다. `https://attacca.site`는 Vercel(Next.js+BFF), `https://api.attacca.site`는 EC2(Nginx+BE+Redis+RabbitMQ)다.
* 브라우저 REST 요청은 `attacca.site/api/bff/**`로 Vercel BFF에 보내고, BFF가 서버 간 통신으로 `api.attacca.site`의 BE를 호출한다. 브라우저가 직접 연결하는 곳은 WebSocket(`api.attacca.site`), 업로드(S3), 파일(CloudFront)뿐이다.
* BE는 블루/그린으로 배포한다. 두 버전이 함께 떠 있으므로 DB 마이그레이션은 이전 버전에서도 동작해야 한다(expand/contract). 예약 작업은 두 번 돌아도 결과가 같아야 한다.
* 배포는 GitHub Actions가 SSM 문서로 시킨다. 문서는 커밋 번호와 이미지 digest만 받는다. 서버에 들어오는 관리 포트는 열지 않는다.
* AWS 자원은 Terraform(`infra/`)으로 만들고 GitHub Actions에서 승인 후 적용한다. 비밀값은 Parameter Store에만 두고 저장소·이미지·Terraform 상태·Actions 기록에 넣지 않는다.
* 저장소가 공개다. 관리자 IP와 계정 ID를 코드에 적지 않고, 배포 스크립트는 앱 기록이나 설정값을 출력하지 않는다.
* 절차는 `docs/DEPLOY.md`, 결정 이유는 `docs/superpowers/specs/2026-12-25-new-infrastructure-design.md`를 본다. 아직 실제 AWS에 만들지 않았다(2026-12-30).

---

## 6. 테스트 규칙

* 도메인별 단위 테스트와 통합 테스트를 작성한다.
* 가능하면 TDD로 진행한다.
* 모든 테스트/린트 통과를 작업 완료의 기준으로 한다.

---

## 7. 조회·변경 서비스 경계

* 읽기와 변경이 서로 다른 의존성과 규칙을 가질 때, 조회 서비스와 변경 서비스를 분리한다.
* 공지 도메인은 `NoticeQueryService`가 공개·관리자 조회와 읽기 DTO 변환을, `NoticeCommandService`가 등록·수정·삭제·파일 변경을 맡는다.
* 공유 응답 변환은 별도 assembler에 두되, HTTP 경로·DTO 계약을 바꾸는 이유로 사용하지 않는다.
