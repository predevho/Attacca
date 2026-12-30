# Attacca

**음악인 커뮤니티** — 연주회를 알리고, 함께 연주할 사람을 찾고, 서로 이야기하는 공간.

서로 모르는 연주자들이 자신의 연주회를 소개하고(PERFORMANCE), 구인 공고로 함께할 사람을 찾고(RECRUITMENT),
자유롭게 소통하며(FEED), 1:1로 이야기한다(CHAT). 인증 연주자 심사를 거친 사람만 공연을 올릴 수 있다(VERIFIED-PERFORMER).

> **Attacca** — 악장 사이를 쉬지 않고 바로 이어 연주하라는 악상 기호.

---

## 목차

- [프로젝트 소개](#프로젝트-소개)
- [핵심 기능](#핵심-기능)
- [기술 스택](#기술-스택)
- [시스템 아키텍처](#시스템-아키텍처)
- [ERD](#erd)
- [실행](#실행)
- [테스트](#테스트)
- [현재 상태](#현재-상태)
- [문서](#문서)

## 프로젝트 소개

| 구분 | 내용 |
|---|---|
| 프로젝트 형태 | 개인 프로젝트 |
| 서비스 | 음악인 커뮤니티 |
| 핵심 도메인 | 회원·피드·공연·구인·채팅·공지·인증 연주자 |
| 운영 주소 | [attacca.site](https://attacca.site) |
| 개발 방식 | 문서 기반 에이전트 코딩 하네스 |

## 이 프로젝트의 성격

**LLM 에이전트로 개발한 프로젝트입니다.** 코드보다 먼저 **문서**가 있고, 에이전트는 그 문서를 근거로만 작업합니다.

`docs/`에는 프로젝트 원칙·구현 규칙·작업 기록·학습 기록이 있으며, 설계 원칙과 구현 규칙은 다음 두 층으로 나뉩니다.

| 층 | 파일 | 역할 |
|---|---|---|
| 원칙 | `*-CONSTITUTION.md` | 왜 그렇게 하는가. 임의로 바꾸지 않고, 바꿔야 하면 보고한다 |
| 규칙 | `*-STATUTE.md` | 어떻게 구현하는가. 필드·엔드포인트·에러코드까지 |

이 구조가 실제로 설계를 막아선 적이 있습니다. 홈 달력이 **공연 + 공지**를 함께 보여줘야 해서
"BE가 둘을 합쳐 한 응답으로 내려주자"고 정했는데, `ARCHITECTURE-CONSTITUTION §2`의
**"BE는 화면(뷰) 로직을 갖지 않는다"**와 정면으로 부딪혔습니다. 원칙을 고치는 대신 합성을 BFF로 옮겼고,
BE는 도메인별 범위 조회만 제공합니다. 이런 판단과 근거는 전부 `docs/AI-ACTION-LOGS.md`에 남아 있습니다.

규칙을 문서에만 두지 않고 **타입으로 강제**하기도 합니다. 공개 API는 회원 id를 노출하면 안 되는데,
기존 `MemberDisplay`는 `@JsonProperty("id")`로 회원 id를 직렬화합니다. 그래서 공개 응답 전용으로
회원 id가 **아예 없는** `PublicMemberDisplay`를 따로 두었습니다 — 실수로 새는 일이 구조적으로 불가능해집니다.

### 에이전트 코딩 하네스

이 프로젝트에서 에이전트 코딩은 “AI에게 코드를 맡긴다”는 뜻이 아닙니다. 사람이 우선순위와 운영 변경을 승인하고,
에이전트는 `AGENTS.md`와 `docs/`의 원칙·규칙을 읽은 뒤 작은 단위로 구현합니다. 테스트·타입 검사·lint·색상 토큰 검사·빌드,
CI와 운영 smoke를 단계별 게이트로 사용하고, 결정 이유와 미검증 범위는 다시 문서에 기록합니다.
시크릿·DNS·AWS·OAuth 콘솔 변경은 사람이 수행하며, 에이전트는 명령과 확인 기준을 준비합니다.

실제 작업 흐름과 포트폴리오용 사례는 [`docs/portfolio/attacca-agent-harness.md`](docs/portfolio/attacca-agent-harness.md)에 정리했습니다.

---

## 핵심 기능

| 화면 | 경로 | 설명 |
|---|---|---|
| 홈 | `/` | **비로그인 공개.** 자동 전환 캐러셀(공연·공지) + 게시글 위젯(최신/인기) + 월간 달력 |
| 피드 | `/feed` | 무한 스크롤 타임라인, 인라인 작성, 게시글·댓글 좋아요 |
| 공연 | `/performances` | 다가오는/지난 탭, 2단계 등록 마법사, 포스터 업로드 |
| 구인 | `/recruitments` | 모집중/마감 탭, 악기 필터, 지원·수락·거절 플로우 |
| 채팅 | `/chat` | 1:1 실시간 송수신(STOMP), 안읽은 수, 읽음 커서 |
| 프로필 | `/profile` | 악기·자기소개 수정, 프로필 이미지 즉시 업로드 |
| 인증 연주자 | `/verified-performer` | 신청·상태 확인 / 어드민 심사 화면 별도 |

디자인은 **헨레(G. Henle) 악보**에서 가져왔습니다 — 크림색 종이, 잉크 검정, 표지의 dove-blue.
시맨틱 색 토큰 15종으로 라이트/다크 두 팔레트를 운영하며, **컴포넌트는 다크를 알지 못합니다**(값만 교체).
헤더만 명암이 반전됩니다 — 라이트에서는 짙은 표지, 다크에서는 밝은 표지가 어둠 위로 떠오릅니다.

<!-- 스크린샷(라이트/다크)은 별도 캡처 후 docs/images/ 에 추가 예정 — TODO-BACKLOG "화면 스크린샷 확보" -->

---

## 기술 스택

### Backend

![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 3.4.5](https://img.shields.io/badge/Spring%20Boot-3.4.5-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-6DB33F?logo=springsecurity&logoColor=white)
![Spring Data JPA](https://img.shields.io/badge/Spring%20Data%20JPA-6DB33F?logo=spring&logoColor=white)
![WebSocket STOMP](https://img.shields.io/badge/WebSocket-STOMP-6DB33F?logo=spring&logoColor=white)
![JWT](https://img.shields.io/badge/JWT-0.12.6-000000?logo=jsonwebtokens&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle-8.11.1-02303A?logo=gradle&logoColor=white)

- Spring Security + 30분 JWT `access_token` HttpOnly 쿠키 + 재발급마다 바뀌는 `refresh_session` HttpOnly 쿠키(7일, 최대 14일)/Redis 기기별 세션 + 카카오 OAuth2
- WebSocket(STOMP) — RabbitMQ relay로 여러 백엔드 사이에 메시지 전달, 접속 상태는 Redis에 공유
- Spring Data JPA, Bean Validation, Actuator
- 파일은 브라우저가 S3에 직접 업로드하고 CloudFront로 제공, 채팅은 RabbitMQ STOMP relay로 전달

### Database & Infra

![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)
![Redis 7](https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-4-FF6600?logo=rabbitmq&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-Migrations-CC0200?logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Nginx](https://img.shields.io/badge/Nginx-1.31-009639?logo=nginx&logoColor=white)
![AWS EC2](https://img.shields.io/badge/AWS-EC2-FF9900?logo=amazonaws&logoColor=white)
![Terraform](https://img.shields.io/badge/Terraform-Infrastructure-844FBA?logo=terraform&logoColor=white)

- 화면은 Vercel, 백엔드는 AWS EC2(Nginx·Spring Boot·Redis·RabbitMQ)와 RDS PostgreSQL 17
- 스키마 변경: Flyway + `ddl-auto: validate`
- Nginx 블루/그린 배포. 새 버전에 이상이 있으면 이전 버전으로 자동 복귀
- 별도 서버의 Prometheus·Loki·Grafana가 지표와 로그를 모아 Discord와 이메일로 알림
- 코드와 설정을 만들고 PC에서 시험한 상태이며, 새 AWS 환경은 아직 만들지 않음

### Frontend

![Next.js 16.2.10](https://img.shields.io/badge/Next.js-16.2.10-000000?logo=nextdotjs&logoColor=white)
![React 19.2.4](https://img.shields.io/badge/React-19.2.4-61DAFB?logo=react&logoColor=20232A)
![TypeScript 5](https://img.shields.io/badge/TypeScript-5-3178C6?logo=typescript&logoColor=white)
![Tailwind CSS 4](https://img.shields.io/badge/Tailwind%20CSS-4-06B6D4?logo=tailwindcss&logoColor=white)
![Vitest 4.1.10](https://img.shields.io/badge/Vitest-4.1.10-6E9F18?logo=vitest&logoColor=white)
![STOMP.js 7.3.0](https://img.shields.io/badge/STOMP.js-7.3.0-111827?logo=websocket&logoColor=white)

- App Router 기반 Next.js + same-origin BFF 3계층
- 토큰은 UI에서 격리하고 서버 BFF가 httpOnly 쿠키를 Bearer 헤더로 변환
- 통신은 네이티브 `fetch`, 실시간 채팅만 `@stomp/stompjs` 사용

### CI / Delivery

![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-CI-2088FF?logo=githubactions&logoColor=white)
![GHCR](https://img.shields.io/badge/GHCR-Container%20Images-2088FF?logo=github&logoColor=white)
![Vercel](https://img.shields.io/badge/Vercel-Frontend-000000?logo=vercel&logoColor=white)

- GitHub Actions가 BE·FE·배포 스크립트·Terraform을 검사하고 백엔드 이미지를 GHCR에 게시
- 임시 AWS 권한으로 SSM 배포 명령을 실행(장기 키와 SSH 포트 없음)
- 인프라 변경은 계획을 비공개로 저장하고 승인한 계획 그대로 적용

데이터베이스 테이블과 관계는 [ERD 문서](docs/ERD.md)에서 확인할 수 있습니다.

---

## 시스템 아키텍처

화면은 Vercel의 Next.js가, API와 채팅은 AWS EC2의 Spring Boot가 맡습니다. 브라우저는 일반 API를 Next.js BFF를 통해 부르고, 채팅(WebSocket)과 파일 업로드(S3)만 직접 연결합니다. 앱 서버에는 백엔드 자리가 둘 있어 배포할 때 새 버전으로 바꿔 끼웁니다.

```mermaid
flowchart LR
    Browser["Browser"]
    Vercel["Vercel (서울)<br/>Next.js App Router + BFF"]
    Nginx["EC2 Nginx<br/>TLS · blue/green"]
    BE["Spring Boot<br/>blue / green"]
    Redis["Redis<br/>로그인 세션 · 접속 상태"]
    MQ["RabbitMQ<br/>채팅 전달"]
    RDS[("RDS PostgreSQL 17")]
    S3[("S3 + CloudFront")]
    Kakao["Kakao OAuth2"]

    Browser -->|"화면 · BFF"| Vercel
    Browser -->|"WSS 채팅"| Nginx
    Browser -->|"파일"| S3
    Vercel -->|"HTTPS API"| Nginx
    Vercel -->|"로그인"| Kakao
    Nginx --> BE
    BE --> RDS & Redis & MQ & S3
```

> 새 구성의 코드와 설정을 만들고 시험한 상태이며, AWS에는 아직 만들지 않았습니다. 요청 흐름과 한계는 [시스템 아키텍처 문서](docs/system-architecture.md), 절차는 [배포 문서](docs/DEPLOY.md)에 있습니다.

## ERD

Flyway V1~V17을 기준으로 현재 테이블, 물리 FK, 논리적 도메인 협력 관계를 정리한 [ERD 문서](docs/ERD.md)를 제공합니다.

## 도메인 및 설계 원칙

### 도메인 11개

| 도메인 | 책임 |
|---|---|
| MEMBER | 회원가입/로그인(JWT + 카카오), 프로필, 권한(USER/ADMIN) |
| VERIFIED-PERFORMER | 인증 연주자 신청 → 어드민 승인·거절·철회, 뱃지 |
| FEED | 게시글·댓글·좋아요, 타임라인 |
| PERFORMANCE | 연주회 등록·홍보(일시·장소·프로그램·포스터) |
| RECRUITMENT | 구인 공고 + 지원 상태머신 |
| CHAT | 1:1 / 그룹 실시간 채팅 |
| NOTICE | 운영자 공지·소식·일정 (홈 캐러셀·달력의 원천) |
| NOTIFICATION | 사이트 안 알림과 중요한 알림의 이메일 발송 |
| REPORT | 공연 신고와 관리자의 숨김 처리 |
| FOLLOW | 회원 팔로우와 팔로잉 피드 |
| BLOCK | 회원 차단 |

도메인끼리는 **엔티티를 직접 참조하지 않고 서비스 계층으로만 협력**합니다.
예를 들어 게시글은 작성자를 원시 `authorId`(Long)로만 들고 있고, 닉네임·인증뱃지는 읽는 시점에
`MemberQueryService.findDisplaysByIds`로 **배치 조회**해 붙입니다(연관이 없으니 fetch join이 불가능하고,
그래서 N+1을 IN 배치로 막습니다).

### 토큰이 브라우저 JS에 닿지 않는 구조

```
브라우저 ──(httpOnly 쿠키)──> Next.js BFF ──(Bearer)──> Spring BE
```

UI 코드는 토큰을 다루지 않습니다. 쿠키는 httpOnly라 `document.cookie`로 읽히지 않고,
BFF가 서버에서 꺼내 `Authorization` 헤더로 바꿔 답니다. 브라우저가 BE를 직접 호출하지 않으므로
웹 경로에는 **CORS가 필요 없습니다**.

### 공개 경로와 인증 경로의 분리

홈이 공개 랜딩이라 비인증 읽기가 필요합니다. 인증 경로를 열어주는 대신 **별도 컨트롤러·별도 DTO**를 둡니다.

| | 인증 | 공개 |
|---|---|---|
| 경로 | `/api/**` | `/api/public/**` (permitAll) |
| 쓰기 | 있음 | **없음** |
| 회원 식별자 | 노출 | **비노출** |
| 보는 사람 종속 값(`likedByMe`) | 있음 | **없음** (계산 자체가 불가) |

DTO를 공유하지 않는 이유는 단순합니다. 하나를 공유하면 나중에 추가된 필드가 공개로 새는지
**아무도 알아채지 못합니다.** 분리해 두면 공개 노출이 항상 명시적 선택이 됩니다.

---

## 실행

### 사전 준비

- JDK 21 (⚠️ Gradle 8.11.1은 JDK 25에서 Kotlin DSL 컴파일에 실패합니다. `JAVA_HOME`을 21로 맞추세요)
- Node.js 20+
- Docker (PostgreSQL·Redis·RabbitMQ·SeaweedFS·Mailpit과 백엔드 테스트 용)

### 1. 함께 쓰는 서비스

```bash
docker compose up -d
```

PostgreSQL 17(`5432`), Redis, RabbitMQ, S3 역할을 하는 SeaweedFS(`8333`)가 뜹니다. 가입 확인 코드 같은 메일은 실제로 나가지 않고 Mailpit이 받습니다. `http://localhost:8025`에서 볼 수 있습니다.

### 2. 백엔드

```bash
cd BE && ./gradlew bootRun
```

`http://localhost:8080`. 데이터소스는 환경변수(`DB_URL`/`DB_USERNAME`/`DB_PASSWORD`)로 주입되며
기본값은 compose와 맞춰져 있습니다. 시스템에 `DB_PASSWORD`가 이미 있으면 그 값이 이기므로,
접속이 거부되면 명령행으로 덮어쓰세요.

```bash
./gradlew bootRun "--args=--spring.datasource.password=attacca-local"
```

### 3. 프론트엔드

```bash
cd FE && npm install && npm run dev
```

`http://localhost:3000`. BE 주소는 `FE/.env.local`의 `BE_BASE_URL`로 바꿀 수 있습니다.

> 카카오 로그인을 쓰려면 `KAKAO_CLIENT_ID`/`KAKAO_CLIENT_SECRET`(BE)와
> `KAKAO_CLIENT_ID`/`KAKAO_REDIRECT_URI`(FE)가 필요합니다. 키는 커밋하지 않습니다.

---

## 테스트

```bash
cd BE && ./gradlew test
cd FE && npm test
```

백엔드 테스트는 Testcontainers가 띄운 PostgreSQL·Redis·RabbitMQ·SeaweedFS에서 돕니다. Docker가 켜져 있어야 합니다.
프론트엔드는 Vitest + Testing Library.

테스트는 "동작한다"보다 **"이 규칙이 지켜지는가"**를 겨냥합니다. 예를 들어 공개 조회 테스트는
응답 본문에 회원 id가 **값으로도** 들어 있지 않은지 확인합니다 — 필드명을 바꿔도 잡히도록.

---

## 현재 상태

백엔드 11개 도메인과 화면이 로컬에서 동작합니다. 새 AWS 환경은 코드와 설정까지 만들었고 아직 배포하지 않았습니다.

알려진 제약:

- 앱 서버와 DB가 한 대씩입니다. 블루/그린은 배포 중의 중단만 막습니다.
- 메일 서버를 설정하지 않으면 자체 가입과 비밀번호 재설정을 쓸 수 없습니다.
- 약관과 개인정보처리방침은 법률 확인을 받지 않은 초안입니다.

---

## 문서

| 문서 | 내용 |
|---|---|
| `docs/CONTEXT.md` | 지금 작업에 필요한 최소 정보(캐시). 로그 저장소가 아님 |
| `docs/ARCHITECTURE-*.md` | 아키텍처 원칙과 구현 규칙 |
| `docs/DOMAIN-*.md` | 도메인별 원칙·규칙 (도메인 문서 없이 구현하지 않음) |
| `docs/TODO-*.md` | READY / DOING / BACKLOG / DONE |
| `docs/AI-ACTION-LOGS.md` | 작업 로그 — 무엇을 왜 그렇게 했는지 |
| `docs/AI-MAJOR-EVENT*.md` | 주요 결정과 사건 |
| `docs/TIL/` | 학습 기록 |
| `docs/portfolio/attacca-agent-harness.md` | 에이전트 코딩 하네스, 검증 게이트, 실제 적용 사례 |
| `docs/ERD.md` | Flyway 기준 현재 데이터베이스 테이블과 관계 |
| `docs/system-architecture.md` | 시스템 구성과 요청 흐름 |
