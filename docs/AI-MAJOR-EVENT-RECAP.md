# AI-MAJOR-EVENT-RECAP

사람이 빠르게 읽기 위한 주요 사건 요약.

---

* **2026-12-30 브랜치 규칙**: `main`은 운영, `develop`은 다음 배포를 모으는 곳이다. 작업마다 브랜치를 만들어 PR로 `develop`에 합친다.

* **2026-12-30 새 인프라 구현**: S3 직접 업로드, RabbitMQ 채팅, 블루/그린 배포, 모니터링, Terraform을 코드로 만들었다. 실제 AWS에는 아직 만들지 않았고 사용자의 승인을 기다린다.

* **2026-12-30 PostgreSQL 전환**: 코드와 테스트가 PostgreSQL 17을 쓴다. 옛 데이터는 옮기지 않는다. 운영 DB를 만들기 전에는 배포하지 않는다.

* **2026-12-29 화면 개편 방향**: 화면은 차분하게, 포스터와 사진이 색을 맡는다. 모바일은 하단 탭 5개를 쓰고, 구인 화면부터 하나씩 바꾼다.

* **2026-12-29 로그인 세션 정책 확정**: refresh를 재발급마다 교체하고 기기별 `sid`를 둔다. 탈취가 의심되면 그 기기만 로그아웃하고, 탈퇴·권한 회수는 다음 요청부터 반영한다. 2026-12-30에 구현했고 기기 목록 화면만 남았다.

* **2026-12-25 새 인프라 결정 1**: 백엔드는 EC2 `t3.small` + Docker로 시작하고 Nginx 블루/그린 배포를 도입한다. RabbitMQ를 채팅 relay와 향후 워커의 작업 큐로 쓴다. DB는 PostgreSQL로 바꾸고 기존 데이터는 이전하지 않는다. 파일은 S3에 직접 업로드한다. 프론트엔드는 Vercel에 유지하고 서울에서 실행하며, 수익화 전에 Cloudflare 이전을 시험한다. 배포는 GitHub Actions + SSM으로 한다. 모니터링은 Prometheus + Grafana + Loki를 별도 `t3.micro`에서 직접 운영하고 Discord·이메일로 알린다. Terraform은 새로 작성해 GitHub Actions에서 실행한다. 설계 문서는 검토 대기 중이다.

* **2026-09-26 외부 반입 폐기**: KOPIS·대학 공지 수집은 운영 복잡도 대비 초기 효용이 낮아 제품 범위에서 제외했다. 관련 API·화면·스케줄·환경변수·전용 의존성은 제거하고, 운영 DB의 반입 이력 테이블과 Flyway 이력은 안전하게 보존한다. 재도입은 새 설계와 별도 승인이 필요하다.

* **2026-09-22 운영 정본화**: 웹은 Vercel, API·WebSocket·파일은 EC2로 분리 운영한다. 채팅은 단일 BE의 Simple Broker이고 Redis는 refresh token allowlist 용도다. 현재 업로드는 EC2 Docker volume이며 S3는 후보 상태다. Blue/Green은 외부 STOMP broker relay와 공유 presence 설계·검증 전까지 도입하지 않는다.
* **2026-07-05 프로젝트 시작**: Attacca(음악인 커뮤니티 SNS) 설계 확정.
  * 도메인 6개: 회원 / 인증 연주자 / 피드 / 연주회 / 구인·구직 / 채팅
  * BE: Spring Boot 3.4.x · Java 21 · MySQL · JWT+OAuth2 · WebSocket+Redis · S3
  * FE: Next.js
  * 어드민 = 회원의 ROLE_ADMIN, 별도 도메인 아님
* **2026-07-13 소셜 로그인·식별자 설계 확정**: MEMBER 카카오 소셜 로그인 구현.
  * 로그인 열쇠를 email→loginId로 분리 (email=인증·소셜연결 키, nickname=활동명, id=내부 신원)
  * 소셜은 프론트 인가코드→백엔드 교환(무상태 유지). 검증된 이메일만 자동연결(탈취 방지)
  * OAuthClient 추상화(카카오 먼저), 실제 카카오 HTTP는 env 키 수동 검증
* **2026-07-14 파일 저장 기반(FileStorage) 구성**: 문서 충돌 해소 + 버그 2건 발견.
  * 파일 메타데이터는 공용 `FileMetadata` 테이블 하나로 통일(도메인별 중복 정의 안 함), `FileStorage`(바이트)/`FileService`(key+메타데이터) 책임 분리
  * 앱 전역 500→404 라우팅 버그 발견: 매칭 안 되는 URL이 500으로 응답되던 것을 `RESOURCE_NOT_FOUND`(404-02)로 정정
  * key 생성 시 dotfile(`.내파일`)에서 원본 파일명이 그대로 새어나가던 취약점 발견·수정
  * **결정 번복**: 파일 저장 기본값을 S3→로컬로 변경(S3 자격증명 미발급, 개발/FE 연동 지속 위함). S3는 opt-in으로 유지, 자격증명 확보 시 운영 목표로 전환
* **2026-07-15 런타임 DB + MEMBER 프로필**: docker-compose MySQL로 `bootRun` 가능해짐(테스트는 H2 프로파일 분리).
  * 프로필: 악기 enum 21종(VOICE=성악/VOCAL=보컬 분리, 장르 제외), lazy upsert, 이미지는 FileService 경유(교체 시 옛 파일 삭제)
  * Bean Validation 도입, 클라이언트 실수 3종이 500으로 응답되던 결함을 400으로 정정
* **2026-07-15 FE 초기화 + 인증(BFF)**: Next.js 16으로 FE 시작. BFF+httpOnly 쿠키로 토큰을 UI에서 격리.
  * 회원가입/로그인/대시보드 + 미들웨어 보호 + reissue 1회 재시도
  * CORS는 BFF라 미도입(브라우저 same-origin), 통신은 네이티브 fetch(라이브러리 미도입)
  * 브라우저 E2E 6단계 검증(토큰 JS 미노출 확인). PC env DB_PASSWORD=1234가 bootRun 막던 문제 발견·해결
* **2026-07-15 VERIFIED-PERFORMER 도메인 문서화**: 인증 연주자 도메인 CONSTITUTION/STATUTE 작성(코드는 후속).
  * 인증 상태를 Member boolean이 아닌 별도 엔티티로 소유. 상태 4종(PENDING/APPROVED/REJECTED/REVOKED), 재신청=새 레코드, 어드민 직접지정·철회 가능
  * 뱃지는 MEMBER ProfileResponse.verified로 파생(서비스 협력). 심사는 ROLE_ADMIN. 공개목록은 범위 밖
* **2026-07-15 FE 카카오 소셜 로그인**: 서버 start/callback BFF 라우트 + CSRF state(httpOnly 쿠키, 단일사용).
  * 콜백을 서버 라우트로 둬 토큰이 UI에 안 닿음. client_id는 서버 env(NEXT_PUBLIC_ 아님)
  * 실제 카카오 왕복은 앱 키 확보 후 수동 검증(코드·배선은 완료)
* **2026-07-16 FE 프로필 화면**: `/profile` 조회/수정 모드 + 이미지 즉시 업로드.
  * 악기 칩 토글·자기소개, PUT 전체 교체 유지(폼이 전체를 쥠). BFF 라우트 3종 authedBeFetch 경유
  * beFetch를 FormData면 content-type 미설정으로 고쳐 멀티파트 지원(JSON 경로 불변)
* **2026-08-18 첫 실환경 통합 검증**: BE+MySQL+FE를 동시에 띄워 전 도메인을 브라우저로 왕복. 기능은 대부분 정상이었고, 채팅에서 치명 결함 1건이 드러남.
  * **채팅 실시간 수신이 아예 안 되고 있었다** — 연결되기 전에 구독을 시도해 예외. 전송·저장은 정상이라 서버 쪽만 보면 멀쩡해 보이는 유형
  * 목이 "연결 전 구독 금지"라는 프로토콜 제약을 흉내내지 않아 테스트가 통과시켰음 → 목에 제약을 넣어 재현 후 수정
  * BE는 잘못된 쿼리 파라미터가 500으로 나가던 결함 수정(400-01로 매핑)
  * 교훈: 테스트 통과 ≠ 완료. 목으로 대체한 구간(실시간·외부 연동)은 실기동 확인 전까지 미검증으로 취급
* **2026-09-21 staging 도메인 폐기**: `staging.attacca.site`는 Production과 같은 `main` 배포·EC2 API·RDS·Redis를 공유하는 추가 호스트라 독립 검증 환경이 아니었다. Vercel·카카오 OAuth·가비아 DNS·WebSocket Origin의 staging 참조를 제거하고, 공개 DNS/API·BE health·인증 채팅까지 확인했다. 운영 도메인과 EC2 rollback FE는 유지한다.
