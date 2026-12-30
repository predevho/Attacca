# TODO-BACKLOG

아직 시작하지 않은 예정 작업.

> 미완료 항목은 후보 목록이며, 모두 승인되었거나 현재 유효하다는 뜻은 아니다. 날짜가 붙은 구간은 당시 계획/관찰 기록으로 읽고, 착수 전 현재 코드·`docs/system-architecture.md`·`docs/DEPLOY.md`·운영 인벤토리와 대조한다. 바로 시작할 항목은 `TODO-READY.md`, 진행 중인 작업은 `TODO-DOING.md`가 기준이다.

---

## 도메인·인프라 점검 후속 (2026-12-24)

* [ ] 새 인프라 구축 — 코드와 설정은 2026-12-30에 만들었다. AWS 생성은 사용자 승인을 기다린다. `docs/DEPLOY.md`.
* [x] 점검에서 나온 "높음" 항목 수정 — 2026-12-30 모두 완료. I1·I2는 AWS를 만든 뒤 실제로 확인한다.
* [x] ~~FE 채팅: 요청이 끝난 뒤의 이동을 `useMoveFromHere`로 바꾼다.~~ — 2026-12-29 완료.
* [ ] 공지 목록 화면이 없다. 고정 공지는 홈에 최대 5건, 일정이 있는 공지는 달력에 보이지만 나머지 공지는 찾아갈 길이 없다.
* [x] ~~BE 채팅: 그룹 이름 길이 검사가 요청 단계에 없다. 100자가 넘으면 DB 오류가 된다. 화면은 100자로 막는다~~ — 2026-12-30 완료.
* [x] ~~같은 사람을 동시에 두 번 초대하면 서버 오류가 난다~~ — 2026-12-30 완료. 초대도 방을 잠그고 시작한다.
* [ ] 데이터가 늘면 인증 신청과 지원 목록의 최신순 조회 실행 계획 확인 — 지금 인덱스는 정렬의 일부만 돕는다.
* [ ] 큰 그룹방의 실행 계획 확인 — PostgreSQL 전환 때 참여자 인덱스는 만들었다. 데이터를 많이 넣고 확인한다.
* [ ] FE 글쓰기: 쓴 내용이 있는 채 나갈 때 경고하거나 임시 저장한다. 피드·구인·공연 작성에 같은 방식을 쓴다.
* [ ] BE 공연·구인 수정: 응답의 `updatedAt`이 이번 수정 시각인지 확인한다. 피드는 시험으로 확인했다. 지금 화면에서는 쓰지 않는 값이다.
* [ ] FE 피드: 사진이 한 장일 때 4:3으로 잘라 보여준다. 서버가 사진 크기를 저장하면 원래 비율로 보여줄 수 있다.
* [ ] FE: 공연 상세의 공유 버튼(모바일 공유 창, 없으면 주소 복사) — 요청받은 범위가 아니라 제안으로 남긴다.
* [ ] FE: 글 상세 조회가 서버 오류여도 "삭제되었거나 없는" 화면으로 안내한다. 404일 때만 그렇게 안내하고 나머지는 `LoadFailed`를 쓴다. 각 화면을 개편할 때 함께 고친다.
* [x] ~~FE 채팅: 대화창 높이가 줄면(창 축소, 모바일 키보드 등) 맨 아래를 보고 있었어도 최신 메시지가 가려진다. 채팅 화면을 개편할 때 바닥을 유지하게 고친다~~ — 2026-12-30 완료.
* [ ] 파일 삭제 표시와 30일 뒤 정리 — 2026-12-29 확정. 규칙은 `docs/DOMAIN-COMMON-STATUTE.md` 파일 절.
* [ ] 인증 연주자 닉네임 변경 승인제 — 2026-12-29 확정. 규칙은 `docs/DOMAIN-VERIFIED-PERFORMER-STATUTE.md` §4.4.
* [x] ~~인증 신청자의 계정 소유 확인~~ — 2026-12-30 완료. 규칙은 `docs/DOMAIN-VERIFIED-PERFORMER-STATUTE.md` §4.5. 인증 기준은 사용자 결정 필요.
* [x] 지원·취소 알림에 취소 사유를 함께 담는다. (2026-12-30 완료. 모집 1차와 알림을 함께 배포한다.)
* [x] 알림 도메인(사이트 안 알림 + 중요 알림 이메일) — 2026-12-30 완료. RabbitMQ 없이 DB에 줄을 세워 보낸다. 운영에서 메일을 보내려면 메일 서버 설정이 필요하다.
* [x] PostgreSQL 전환 때 첨부 경합 테스트를 실제 DB로 다시 실행 — 서로 다른 글에 같은 파일 묶음을 역순으로 붙이는 교착 테스트를 추가한다. `ORDER BY`가 잠금 순서를 항상 보장하는지도 확인한다. (2026-12-30 완료: `ConcurrentDuplicateTest`. 번호가 작은 파일을 기다리는 동안 큰 번호를 잠그지 않는지 확인한다.)
* [ ] 게시글 첨부 삭제 기능 — 첨부는 합쳐서 5개까지인데 붙인 첨부를 지울 방법이 없어, 5개를 채우면 바꿀 수 없다.
* [ ] 채팅 전송 직전 참여자 조회의 쿼리 수와 DB 풀 대기 측정 — 다중 탭·입력 중 신호 기준. 필요하면 캐시를 검토한다.
* [x] ~~채팅 전송·수신 안정화~~ — 2026-12-30 완료. `docs/DOMAIN-CHAT-STATUTE.md` §5.
* [x] (2026-12-30 완료) 채팅 메시지 요청함과 회원 차단 — 2026-12-29 확정. 규칙은 `docs/DOMAIN-CHAT-STATUTE.md` §4.3.
* [x] ~~공연 등록 개방과 신고·관리자 숨김~~ — 2026-12-30 완료. 남은 것: 숨긴 공연의 포스터 주소 막기, 횟수 제한 검토. 규칙은 `docs/DOMAIN-PERFORMANCE-STATUTE.md` §3.1, `docs/DOMAIN-REPORT-STATUTE.md`.
* [x] ~~팔로우와 팔로잉 피드~~ — 2026-12-30 완료. 남은 것: 팔로워 수와 목록을 남에게 공개할지 결정(지금은 본인만 본다). 규칙은 `docs/DOMAIN-FOLLOW-STATUTE.md`.
* [ ] API 주소를 `/api/v1`로 변경 — 2026-12-29 확정. 권한 규칙을 함께 바꾼다. 규칙은 `docs/DOMAIN-COMMON-STATUTE.md` §1.1.
* [ ] 목록 API 정리(커서 기본, 스프링 `Page` 직접 노출 제거). 모집은 완료, 채팅방 목록 등이 남았다 — 2026-12-29 확정. 규칙은 `docs/DOMAIN-COMMON-STATUTE.md` §5.1.
* [ ] 기능 리뉴얼·인프라 변경 — 목표와 범위는 사용자 결정 필요.

## 도메인 문서화 (구현 전 필수)

* [x] ~~DOMAIN-VERIFIED-PERFORMER-CONSTITUTION.md / STATUTE.md~~ (2026-07-15 작성 완료)
* [x] ~~DOMAIN-FEED-CONSTITUTION.md / STATUTE.md~~ (2026-07-17 작성 완료)
* [x] ~~DOMAIN-PERFORMANCE-CONSTITUTION.md / STATUTE.md~~ (2026-07-22 작성 완료)
* [x] ~~DOMAIN-RECRUITMENT-CONSTITUTION.md / STATUTE.md~~ (작성 완료 — 2026-08-18 문서 상태 점검에서 체크 누락 정정)
* [x] ~~DOMAIN-CHAT-CONSTITUTION.md / STATUTE.md~~ (작성 완료 — 2026-08-18 문서 상태 점검에서 체크 누락 정정)

## FE 화면 (도메인별 완료)

* [x] ~~FE: 구인(RECRUITMENT) 화면~~ — 2026-08-12 완료(TDD 15태스크). 공고 CRUD/목록/마감 + 지원 플로우. main 병합 완료. 설계·계획 `docs/superpowers/{specs,plans}/2026-08-12-recruitment-fe*`.
* [x] ~~FE: 인증 연주자(VERIFIED-PERFORMER) 화면~~ — 2026-08-12 완료(TDD 11태스크). 회원 신청/상태 + 어드민 심사/직접지정. main 병합 완료. 설계·계획 `docs/superpowers/{specs,plans}/2026-08-12-verified-performer-fe*`.
* [x] ~~FE: 채팅(CHAT) 화면 MVP~~ — 2026-08-12 완료(TDD 7태스크). 방 목록/대화창 실시간 송수신/1:1 시작/읽음. main 병합 완료. 설계·계획 `docs/superpowers/{specs,plans}/2026-08-12-chat-fe*`.

## 구인 FE 후속 (2026-08-12 범위 밖으로 남긴 Minor)

* [x] ~~FE 구인: 상세 페이지 지원자 목록이 첫 페이지(최대 20명)만 로드~~ — 2026-12-29 해소. 이어서 불러온다. 원문: 20명 초과 시 페이지네이션/더보기 필요. 현재는 명시적으로 첫 페이지만.
* [x] ~~FE 구인: 악기 표시가 enum명 그대로~~ — 2026-09-09 해소. `lib/recruitment/instruments.ts`(`toLabelMap`/`instrumentText`) 신설. 옵션은 화면이 이미 받아오고 있었고 카드에 안 내려주던 것뿐이라, 목록은 prop으로 전달하고 상세는 직접 조회한다. 모르는 코드는 **코드 그대로** 남긴다(빈칸이 되면 파트 없는 공고처럼 보인다). 원문:  — profile-options의 label 맵을 넘겨 한글 라벨로 변환. 목록 성능 위해 이번엔 단순화.
* [x] ~~FE 구인: 상세 지원 여부 사전판정이 없어 이미 지원한 공고도 "지원하기"가 보임~~ — 2026-12-29 해소. 공고별 내 지원 조회 API를 추가했다. 원문:(제출 시 409로 안내). 필요하면 /applications/me 교차조회로 선제 비활성화 검토.
* [x] ~~FE 구인 a11y: PostingCard 키보드 도달~~ — 2026-09-09 해소. 피드·공연 카드와 같은 방식으로 통일. 원문: (피드/공연 카드와 동일 갭) — role/tabIndex/onKeyDown. 모바일 이식과 연계.
* [x] ~~FE 구인: 지원 실패 에러가 화면 밖~~ — 2026-09-09 해소. 에러를 액션 지점(지원 패널/지원자 목록) 바로 위로 옮기고 `role="alert"` 부여. 원문: (`<dl>` 위)에 뜨는데 `ApplyPanel`은 하단이라 스크롤해야 보임 — 에러를 액션 지점(패널) 근처에 렌더하거나 토스트로. (최종 리뷰 Minor)
* [x] ~~FE 구인: 마감/수락/거절 연타 가드~~ — 2026-09-09 해소. 단일 `pending` 키로 진행 중 액션을 표시하고 버튼을 비활성화(마감은 '마감 중...'). 응답을 붙잡아 둔 채 연타해 요청이 한 번만 나가는 것을 테스트로 확인. 원문: (지원 제출만 submitting으로 막힘) — 연타 시 중복 요청 가능. (최종 리뷰 Minor)

## 인증 연주자 FE 후속 (2026-08-12 범위 밖으로 남긴 Minor)

* [x] ~~BE+FE: 어드민 신청 목록에 회원 표시정보(닉네임) 노출~~ — 2026-09-09 해소. **순환 참조 때문에 단순 협력이 불가능했다** — `MemberQueryService`가 인증 뱃지를 채우려고 이미 `VerifiedPerformerService`를 주입받고 있어, 반대 방향을 더하면 기동이 안 된다. 컨트롤러에서 합치는 것도 "도메인 간 협력은 서비스 계층으로만"(ARCHITECTURE-STATUTE §63)에 어긋나 `VerificationReviewService`(두 서비스를 아래에 두는 조합 전용 읽기 서비스)를 신설했다. 표시정보가 없으면(탈퇴 등) 화면이 회원 번호로 되돌아간다. 원문:  — 현재 응답은 `memberId`만 → FE가 "회원 #{id}"로만 표시. BE에 표시정보 확장(예: `MemberQueryService.findDisplaysByIds` 협력) 후 FE 반영.
* [x] ~~FE 인증연주자: 증빙 링크 URL 형식 검증~~ — 항목이 낡았다. FE `validateApply`는 이미 `isHttpUrl`로 검증하고 있었고, 2026-09-09에 **BE `ApplyRequest`에도 스킴 검증을 추가**해 저장 자체를 막는다(티켓 링크 XSS 수정과 같은 작업).
* [ ] FE 인증연주자: 어드민 목록·회원 상태의 "회원측 PENDING 신청 취소"는 BE 엔드포인트 없어 미구현 — 필요 시 BE 추가 후 FE 반영.
## 채팅 FE 후속 (2026-08-12 MVP 범위 밖)

* [x] ~~FE 채팅: 그룹 방 생성/초대/퇴장 UI~~ — 2026-09-09 해소. 목록 화면에 «그룹 만들기»(닉네임 검색으로 여러 명 담기 + 선택 이름), 대화창에 참여자 칩·초대·나가기를 붙였다. 초대·나가기는 **GROUP 방에만** 둔다(DIRECT는 STATUTE §139로 BE도 400). 나가기는 되돌릴 수 없어 확인을 묻는다. BE는 나 혼자인 방도 허용하지만 화면은 한 명 이상을 요구한다 — 아무도 없는 방은 다음에 뭘 할지 알 수 없다.
* [ ] FE 채팅: 같은 사람이 잇달아 보낸 메시지를 묶는다. 지금은 말풍선마다 이름과 시각이 되풀이된다.
* [ ] FE 채팅: 타이핑 표시(STOMP `/typing` 프레임 수신·표시), presence(`ParticipantView.online`) 표시.
* [x] ~~FE 채팅: 회원 검색/디렉터리~~ — 2026-09-09 해소. BE `GET /api/members/search?q=`(MEMBER 소유, STATUTE §3.2.1) 신설 + 화면을 닉네임 검색·선택으로 교체. 회원 목록을 여는 경로라 인증 필수·표시정보만 응답·2자 미만은 빈 목록·본인/탈퇴 회원 제외를 규칙으로 못박고 테스트했다.
* [x] ~~FE 채팅: 대화창 `markRead`를 `setMessages` 업데이터 내부에서 호출~~ — 2026-12-30 해소. `useReadReceipt`가 맡는다.
* [x] ~~FE 채팅: 이력 더 보기 + 스크롤 하단 고정~~ — 2026-09-09 해소. `nextCursor`를 써서 과거를 앞에 붙이고(중복 제거·오름차순 유지) **스크롤 위치를 보정**한다. 새 메시지는 이미 바닥 근처일 때만 따라간다(`shouldStickToBottom`).
* [x] ~~배포 시 `NEXT_PUBLIC_BE_WS_URL`을 실제 BE WS 주소(wss)로 설정 + Nginx WebSocket 프록시.~~ — 2026-09-21 완료. 운영 웹은 Vercel, API·WebSocket은 EC2 `wss://api.attacca.site/ws`로 분리했고 운영 브라우저에서 101 handshake와 채팅 송수신을 확인했다. 현재 주소 정본은 `docs/ops/inventory/2026-09-21-production-state.md`다.
* [x] ~~FE 채팅: 이력 날짜 구분과 표시 시간대 정합성~~ — 2026-09-29 완료. BE JVM/Flyway 시각 보정과 FE 날짜 구분선·KST 표시를 적용하고 운영 기동·브라우저 화면을 확인했다. 상세: `docs/TODO-DONE.md`의 2026-09-29 기록.

## 기능

* [x] ~~외부 공연 정보(KOPIS)·입시 모집요강 반입~~ — 2026-09-26 운영 부담 대비 초기 서비스 효용이 낮아 기능을 의도적으로 제외했다. KOPIS·대학 수집기, 승인 API·BFF·관리 화면·스케줄·환경변수·전용 의존성을 제거하고, 기존 반입 이력 테이블과 Flyway 이력은 데이터 안전을 위해 보존한다. 재도입은 새 설계와 별도 승인을 전제로 한다. 결정 근거와 제거 범위: `docs/superpowers/specs/2026-09-26-retire-external-import-design.md`.
* [ ] MEMBER: 소셜 로그인 provider 확장(구글 등 — `OAuthClient` 어댑터 추가) *(카카오는 2026-07-13 완료)*
* [x] ~~VERIFIED-PERFORMER: 인증 연주자 신청 → 어드민 승인/거절/철회, 뱃지~~ — 2026-07-16 BE 구현 완료(TDD). 엔티티/상태머신 + 회원 API 2종 + 어드민 API 5종 + `isVerified` 협력 + MEMBER `ProfileResponse.verified` 통합. 에러코드 409-04~06/404-04 추가.
  * 확정한 결정: `memberId`=원시 Long, `GET .../applications/me` 이력없음=200+data:null, 어드민 목록=`?status`+Pageable(createdAt desc, id 타이브레이크), 뱃지는 프로필 미생성 회원도 파생.
  * 남은 범위 밖: 공개 인증자 목록/신청 첨부파일/이력 테이블, 어드민 grant 시 회원 존재 검증(느슨한 결합 유지로 미도입), 실FE 화면.
* [x] ~~FEED: 게시글/댓글/좋아요, 피드 타임라인~~ — 2026-07-17 BE 구현 완료(TDD, 서브에이전트 주도). 엔티티 4종 + 리포지토리(커서/배치) + 서비스 3종 + 컨트롤러 3종 + MEMBER 배치 협력(MemberQueryService). 에러코드 404-05/06. 전 계층 테스트 + 전체 회귀 통과, 최종 전체-브랜치 리뷰 MERGEABLE.
  * 남은 범위 밖: 이미지첨부·대댓글·댓글수정·팔로우타임라인·신고·PERFORMANCE 카드.
* [x] ~~PERFORMANCE: 연주회 등록·홍보~~ — 2026-07-22 BE 구현 완료(TDD, 서브에이전트 주도 6태스크). 엔티티 `Performance`(soft delete) + 리포지토리(scope별) + 서비스(등록 게이팅/CRUD/포스터) + 컨트롤러 + MEMBER 배치 협력 재사용. 에러코드 404-07/403-02. 전 계층 테스트 + 전체 회귀 통과, 최종 전체-브랜치 리뷰 MERGEABLE.
  * 남은 범위 밖: 관심/북마크, 피드 카드 노출, 곡목 구조화, 좌석/예매, 공개 조회, 태그/장르 필터.
* [x] ~~RECRUITMENT: 구인 공고 + 지원~~ — 2026-07-23 BE 구현 완료(TDD, 서브에이전트 주도 8태스크). 구인만(구직은 범위 밖). 엔티티 2종(공고 soft delete + 지원 상태머신) + 리포지토리(scope/instrument `member of` 필터) + 서비스 2종(등록=인증 회원 누구나, 지원 게이팅/상태전이) + 컨트롤러 2종 + MEMBER 배치 협력. 에러코드 404-08/09·409-07~10. instruments N+1은 `@BatchSize`로 해결. 전체 266/266 통과, 최종 리뷰 통과.
  * 남은 범위 밖: 구직 공고, PERFORMANCE 연결(`performanceId`), 지원 첨부파일, 지원자↔작성자 메시징(CHAT), 키워드/태그 검색, 알림, 마감 자동화 배치, `applicationCount` 응답, 공통 `PageResponse<T>` DTO(코드베이스 공통 BACKLOG).
* [x] ~~CHAT: WebSocket(STOMP) 기반 1:1 / 1:N 채팅~~ — 2026-07-27 BE 구현 완료(TDD, 서브에이전트 주도 14태스크), **main 병합 완료(커밋 `7b5cff4`)**. 통합 방 모델(1:1 directKey 유일성+find-or-create, 그룹 평평한 모델), 인메모리 Simple Broker, CONNECT 프레임 JWT 인증, 읽음/안읽은수·presence·typing. 에러코드 404-10/404-11/403-03/400-03. 전체 307/307 통과.
  * 남은 범위 밖: FE 화면(채팅 UI), 메시지 수정/삭제, 파일 첨부, 메시지 검색, 알림 푸시, RECRUITMENT/PERFORMANCE 채팅 연계.
  * 다중 서버 이연: RabbitMQ 또는 ActiveMQ 같은 외부 STOMP broker를 `enableStompBrokerRelay`에 연결하고 공유 `PresenceRegistry`를 구현한다(현재 인메모리·단일서버만 정확). Redis는 refresh token allowlist에 이미 쓰며 presence 보조 저장소 후보로만 검토한다.
  * 리뷰 이연(Minor): (1)DIRECT 방 2스레드 실경합 통합테스트(REQUIRES_NEW 구조는 correct-by-construction, 테스트만 이연), (2)`WebSocketConfig.setAllowedOriginPatterns("*")`를 프로덕션 시 FE origin으로 좁히기, (3)WS 통합테스트 `@AfterEach` 세션 disconnect/`stompClient.stop()` 정리(누수·공유 채널 인터셉터 변경창 하드닝), (4)`StompAuthChannelInterceptor` 미사용 import·`ChatPresenceEventListener` Principal FQN→import 정리.
* [x] ~~FE: MEMBER 프로필 화면(조회/수정/이미지)~~ — 2026-07-16 완료(조회/수정 모드, 이미지 즉시 업로드, beFetch 멀티파트 지원). 라이브 수동 검증까지 성공(멀티파트 실체인: 브라우저→BFF→Spring @RequestPart→디스크→/files/** 서빙→DB key 저장·새로고침 유지). 실이미지 S3 검증만 별개 BACKLOG.
* [x] ~~FE: 카카오 실제 로그인 왕복 수동 검증~~ — 2026-07-15 완료. 실제 카카오 앱 키/Client Secret/Redirect URI/이메일 동의로 브라우저 왕복 성공(로그인→/dashboard). 개인 개발자 비즈 앱 전환, redirect_uri는 `/config/callback`에 등록.

## FE 공통 (정리)

* [x] ~~FE: BFF 라우트 status 폴백~~ — 2026-09-09 해소. 12개 라우트가 `res.status || 200`이라 **BE 연결 실패가 HTTP 200으로 나가고 있었다**(테스트로 12건 전부 재현). 순수 패스스루 8개는 `proxyAuthed`로 흡수하고, 쿠키를 함께 손대는 4개(login·signup·탈퇴·비밀번호)는 `bffResultJson` 헬퍼로 응답 생성만 모았다. **`bffResultJson`은 일부러 `data`를 싣지 않는다** — 로그인·비밀번호 변경 응답의 data에는 토큰이 들어 있어 그대로 내보내면 BFF 3계층 격리가 깨진다. 그 성질을 지키는 테스트도 함께 넣었다. 원문:  — 모든 BFF 라우트가 `{ status: res.status || 200 }`을 써서 BE 연결 실패(`beFetch` status 0)를 HTTP 200으로 응답한다. 현재 클라이언트는 바디의 `ok`로 판단해 무해하나, status 기준 소비처가 생기면 오작동. `res.status || 502`(또는 `=== 0 ? 502`)로 login/signup/logout/me/oauth·프로필 등 전체를 한 번에 정리. (2026-07-16 프로필 리뷰에서 식별) *(신규 피드 라우트는 `proxyAuthed` 헬퍼로 이미 502 처리 — 기존 인증/프로필 라우트만 남음)*

* [x] ~~FE: 타입 검사(`tsc --noEmit`)가 CI에 없다~~ — 2026-09-09 해소. 오류 100건 중 **97건이 한 원인**이었다: fetch 목을 `vi.fn(async () => ...)`로 인자 없이 선언해 호출 시그니처가 `() => ...`로 추론되고 `mock.calls`가 빈 튜플이 됐다. 6개 파일에 복붙돼 있던 `okFetch` 헬퍼를 `__tests__/helpers/fetchMock.ts`로 모으고 시그니처를 붙여 일괄 해소. `npm run typecheck` 신설 + CI에 `npm test`보다 앞에 배치(컴파일 안 되는 코드로 테스트를 돌릴 이유가 없다). `_` 접두 인자를 미사용 경고에서 제외하도록 eslint 설정 추가 — 안 하면 시그니처를 지우는 쪽으로 몰린다.

## 피드 FE 후속 (2026-08-02 최종 리뷰 이연 Minor)

* [x] ~~FE 접근성(a11y): `LikeButton`·`ComposeForm`·`PostCard`~~ — 2026-09-09 해소. LikeButton은 하트가 aria-hidden이라 이름이 숫자뿐이었다 → `aria-label="좋아요 N개"`(눌림은 aria-pressed). textarea는 placeholder만 있어 접근명이 없었다 → `aria-label` + 글자수를 `aria-describedby`로 연결. 카드는 stretched-link(제목/본문을 감싼 real button + `after:inset-0`)로 바꿔 heading을 살리면서 탭 정지 하나로 카드 전체가 열리게 했다. 원문: (하트+숫자만, 접근명 없음)·`ComposeForm` textarea(placeholder만, label 없음)에 접근명 부여, `PostCard`의 `<article onClick>`을 키보드 도달 가능하게(role/tabIndex/onKeyDown). 스펙 참조 코드에서 그대로 내려온 갭.
* [x] ~~FE 피드: `commentCount` 드리프트~~ — 2026-09-09 해소. `withCommentDelta`로 상세에서 댓글 작성·삭제 시 게시글 수를 함께 증감(0 아래로 내려가지 않음). 원문:  — 상세에서 댓글 작성/삭제 시 게시글 카드의 댓글 수가 새로고침 전까지 드리프트(현재 미갱신). 목록/상세 상태에 반영.
* [x] ~~FE: BFF 동적 라우트 `Ctx` 타입 중복~~ — 2026-09-09 해소. 20곳에 복붙돼 있던 것을 `lib/server/routeParams.ts`의 `IdParams`/`AidParams`로 통합. 원문: `type Ctx = { params: Promise<{ id: string }> }` 중복(피드 라우트 5+개) → `lib/server` 공용 타입으로 추출.
* [ ] BE: `MemberProfileService.getMyIdentity`/`getMyProfile`가 `isVerified`+member 조회를 각각 중복 — 3번째 신원 인접 엔드포인트가 생기면 공용 헬퍼로 추출 검토.

## 공연 FE 후속 (2026-08-02 최종 리뷰 이연)

* [x] ~~FE(전역): 신원 조회에 네트워크 레벨 fetch reject용 `.catch` 없음~~ — 2026-09-08 해소. 개별 호출부가 아니라 **`lib/api.ts`의 공용 `request()`에서 한 번에** 흡수한다(fetch reject → `{ok:false, message:'서버에 연결할 수 없습니다.'}`). 모든 호출부가 이미 `ok===false`를 다루고 있어 반환 모양은 그대로다. 원문: `getBff('/api/bff/me/identity')` 등 신원 조회에 네트워크 레벨 fetch reject용 `.catch` 없음 — 정상 경로는 middleware 쿠키 보장으로 동작하나, fetch 자체가 reject하면 unhandled rejection + 페이지가 "불러오는 중…"에 영구 정지. 피드+공연 8+개 호출부 공통 → `getBff`/`beClient` 레벨 또는 공용 훅으로 **한 번에** 처리(개별 페이지 말고). (opus 최종 리뷰 Important, 비블로커)
* [x] ~~FE 공연 a11y: 포스터 입력 접근명~~ — 2026-09-09 해소. 수정 화면과 같이 `<label>`로 감쌌다. 원문:  `<input type=file>`에 접근명 없음(다른 폼 필드는 aria-label 있음). edit 페이지는 `<label>` 래핑으로 회피 — new도 동일 처리.
* [x] ~~FE 목록 empty-state 1프레임 flash~~ — 2026-09-09 해소. `useInfiniteList`가 `loaded`를 내보내고, 목록 6곳(피드·채팅·공연·구인·인증심사·댓글)이 `!hasMore && !isLoading` 대신 `loaded`로 게이팅한다. 원문: : `/performances`(및 피드)에서 첫 렌더 시 `isLoading` 세팅 전 "등록된 공연이 없습니다"가 한 프레임 노출 → 훅의 `loaded` 플래그로 게이팅하면 해소.
* [x] ~~FE 공연: 삭제 확인(confirm) 없음~~ — 2026-09-29 해소. 상세 삭제 전에 확인창을 표시하고 취소 시 삭제 API를 호출하지 않는다.
* [ ] FE 공연 테스트 갭: ADMIN 비주최자 삭제버튼 페이지레벨 미테스트(canDelete 단위테스트는 있음), 포스터 즉시업로드 성공 후 `<img>` 재렌더 미단언.

## BE 공통 정리 (도메인 리뷰에서 이연된 Minor)

* [x] ~~BE: 오프셋 페이징 응답을 안정적 `PageResponse<T>` DTO로 공통화~~ — 2026-09-27 완료. VERIFIED-PERFORMER 어드민 목록·PERFORMANCE 목록을 기존 공통 DTO로 전환하고, FE의 `number` 의존도 `page` 계약으로 바꿨다. 다른 도메인은 별도 전환 작업으로 남긴다.
* [x] ~~FEED/PERFORMANCE: 목록 크기 보정·관리자 판별 공용화~~ — 2026-09-29 `PageRequestPolicy`와 `AuthorizationRoles`로 통합했다. 회원 검색·고정 공지는 다른 범위 규칙이라 제외했다. 상세: `TODO-DONE.md`의 2026-09-29 기록.
* [x] ~~FEED: `VerificationApplicationRepository.findApprovedMemberIds`의 JPQL이 enum을 FQN 리터럴로 사용~~ — 2026-09-29 완료. `findMemberIdsByStatus(ids, status)`가 `@Param`으로 enum을 바인딩하며, 인증 연주자 서비스는 기존처럼 `APPROVED`만 전달한다. 리포지터리 테스트로 승인 회원 ID 배치 조회 결과를 고정했다.

* [ ] HSTS 적용 검토 — 지금은 헤더가 없다. 넣으면 브라우저가 이후 https만 쓰지만, HTTPS가 깨졌을 때 되돌리기 어려워진다(max-age 동안 http 접속 불가). 짧은 max-age로 시작해 늘리는 방식 검토. `includeSubDomains`/`preload`는 신중히.
* [x] 접속 로그·모니터링 — 2026-12-30 구현(배포 전).

* [x] 업로드 파일 정리 정책 — 2026-12-30 S3로 옮기고 쓰지 않은 파일을 정리한다. 교체·삭제한 파일을 30일 뒤 지우는 규칙(`DOMAIN-COMMON-STATUTE.md` §7.1)은 남아 있다.

* [ ] **AI: 공연 홍보물 OCR → 등록 폼 자동 작성** (2026-09-08 구상, 착수 미정)
  * 인증 연주자가 공연 홍보물(PDF 또는 이미지)을 올리면 읽어서 **일시 / 장소 / 프로그램 / 소개**를 자동으로 채운다. 지금은 이 네 가지를 전부 손으로 입력해야 한다.
  * **왜 이 프로젝트에 맞나**: "LLM 에이전트로 만든 프로젝트"라는 포폴 주제와 기능 자체가 맞아떨어지고, 인증 연주자 도메인의 실제 마찰을 없앤다.
  * **착수 전에 정할 것**
    * 도메인 귀속 — PERFORMANCE 안의 기능인가, 별도 도메인인가. 별도라면 CONSTITUTION/STATUTE를 먼저 쓴다(프로젝트 규칙).
    * OCR·추출 방식 — 범용 OCR 후 LLM 파싱인지, 멀티모달 모델에 이미지를 그대로 넘기는지. 후자가 포스터 레이아웃(표·2단 구성)에 강할 가능성이 높다.
    * 비용·지연 — 업로드마다 외부 API를 부른다. 동기 처리는 등록 화면을 붙잡으므로 비동기(작업 큐)와 실패 시 수동 입력 폴백이 필요하다.
    * 키 보관 — BE 환경변수. FE에 노출하지 않는다(BFF 원칙과 동일).
    * **결과는 초안이지 확정이 아니다.** 반드시 사용자가 검토·수정하는 단계를 거친다. 잘못 읽은 일시로 공연이 잘못 공지되면 서비스 신뢰가 깨진다.

* [x] ~~**어드민 부트스트랩**~~ — 2026-09-09 완료. 환경변수 `ADMIN_LOGIN_IDS` 로 기동 시 승격. 올리기만 하고 내리지 않으며, 없는 loginId는 경고만 남기고 기동을 막지 않는다. 규칙은 DOMAIN-MEMBER-STATUTE §4.1.
  * 어드민이 다른 회원을 승격시키는 API는 아직 없다 — 두 번째 어드민도 이 환경변수로 만든다. 필요해지면 그때 만든다.
* [ ] 약관·개인정보처리방침 문안 검토 — `FE/lib/legal/policy.ts`의 문안은 실제 수집 항목에 맞춰 썼지만 **법적 검토를 받지 않은 초안**이다. 실사용자를 받기 전에 운영자 표시, 보유 기간, 수탁자 목록을 실제와 맞추고 검토받을 것. 문서를 고치면 `POLICY_VERSION`과 BE `ConsentPolicy.CURRENT_VERSION`을 함께 올린다.
* [ ] 기존 회원 재동의 — 규칙 도입(2026-09-09) 전 가입자(`admin`)는 동의 이력이 없다. 소급 생성하지 않기로 했으므로, 다음 로그인 때 동의를 받는 화면이 필요하다.

* [ ] **이메일·닉네임 변경이 없다**(비밀번호 재설정은 2026-12-30 구현) (2026-09-09 확인, 같은 날 비밀번호 *변경*은 도입). 회원이 스스로 바꿀 수 있는 것은 프로필(악기·소개·사진)·비밀번호·탈퇴뿐이다. **닉네임은 `UpdateProfileRequest`에 아예 없어서 요청에 넣어도 조용히 무시된다** — 서비스 전역 표시명인데 오타를 고칠 수단이 없다. 유니크 제약이 있어 중복 처리와 기존 글 표시(배치 조회라 자동 반영) 확인이 함께 필요하다.
  * 비밀번호 변경과 재설정은 구현했다.
  * 이메일 변경이 없어서 **계정을 다른 사람에게 넘길 수 없다** — 시드 계정을 당사자에게 이관할 때 실제로 걸렸다(`scripts/seed/README.md` 참고).
  * 필요한 것: `PUT /api/members/me/password`(현재 비밀번호 확인 후 변경, 변경 시 refresh 전부 철회), 이메일 변경(소셜 자동연결 매칭 키라 신중히), 비밀번호 재설정(메일 발송 수단이 선행 조건).

* [x] 업로드 동작을 배포 후 확인하는 수단 — 2026-12-30 `docs/DEPLOY.md`의 배포 후 확인 목록에 넣었다.

* [ ] 공연 목록 기본 탭이 '다가오는'이라 지금은 비어 보인다 — 지난 공연만 있어서 방문자가 처음 보는 화면이 "등록된 공연이 없습니다"다. 데이터 문제(예정 공연 없음)라 기본 탭을 바꾸는 것은 미봉책일 수 있다. 후보: 빈 상태에서 "지난 공연 보기"를 안내 / 실제 예정 공연 확보 / 홈에 지난 공연 구획.

* [x] ~~Next.js 16 `middleware.ts` → `proxy.ts`~~ — 2026-09-09 해소. 파일·export·테스트를 함께 옮겼고 기동 경고가 사라진 것을 확인. 원문: Next.js 16이 `middleware.ts` 를 `proxy.ts` 로 바꾸라고 경고한다(로컬 기동 로그). 지금은 동작하지만 언젠가 깨진다.
* [ ] 헤더가 신원을 마운트 때 한 번만 읽는다 — 경로가 바뀌어도 다시 읽지 않아 상태 변화(탈퇴·인증 승인 등)가 즉시 반영되지 않는다. 탈퇴는 전체 새로고침으로 우회했지만 근본은 남아 있다.

* [x] **의도한 철회와 재사용 감지를 구분한다** (2026-09-09 확인) — 2026-09-27 opaque 세션 전환으로 해소됐고, 새 `sid` 설계도 철회된 세션을 단순 거부한다. 아래는 당시 기록이다. 비밀번호 변경·전 기기 로그아웃처럼 **우리가 일부러 철회한** 뒤에는 옛 refresh가 도는 것이 예상된 일인데, 지금은 화이트리스트에 없다는 이유로 탈취로 간주해 전 기기를 날린다. 그러면 비밀번호를 방금 바꾼 본인의 새 세션까지 끊긴다.
  * 보안이 깨지는 것은 아니다(다시 로그인하면 된다). "바꿔도 로그인 유지" 의도만 어긋난다.
  * 고치는 방법: 회원별 철회 시각(`tokensRevokedAt`)을 두고, 그보다 먼저 발급된 refresh는 **전 기기 무효화 없이** `REVOKED_TOKEN` 으로 거절한다. 그 이후 발급된 것이 화이트리스트에 없으면 그때는 진짜 재사용이다.

* [ ] 공지 커버 이미지 업로드 화면 — BFF 라우트(`PUT /api/bff/admin/notices/{id}/cover`)는 뒀는데 화면이 없다. 커버 없는 공지는 캐러셀에서 "이미지 없음"으로 나온다.

## BE 공통 (도메인 확장 전후로 필요)

* [x] ~~CORS 설정~~ — BFF 채택으로 브라우저 경로는 same-origin이라 불필요. 모바일 앱 등 BE 직접 호출 소비처가 생기면 재도입 검토. (2026-07-15 결정)
* [ ] Swagger/OpenAPI 문서화 — `resultCode`의 문서화 용도가 COMMON-STATUTE §1에 명시돼 있으나 도입은 미착수
* [x] ~~refresh 토큰 로테이션·철회~~ — 2026-09-08 완료. Redis 화이트리스트(`rt:{memberId}` Set) + 로테이션 + 재사용 감지(전 기기 무효화) + `POST /api/auth/logout` 신설. fail-closed(503-01). 겸사겸사 **`reissue`의 role을 DB에서 다시 읽도록 고쳤다** — 이전에는 refresh claim의 role을 옮겨 담아 강등이 최대 14일간 안 먹혔다. 규칙은 COMMON-STATUTE §4.1.

## 배포 (AWS 전환) — 2026-08-18 정리

* [x] ~~**FE를 Vercel로 분리 검토 — 2단계(도메인+HTTPS) 이후로 미룸**~~ — 2026-09-21 Vercel Production 전환을 완료했다. 현재 운영 정본은 Vercel FE + EC2 API/WebSocket이며, 아래 설명은 전환 전 판단 근거로 보존한다.
  * 동기는 "AWS 관리 부담 줄이기"였는데, **수치가 그걸 지지하지 않았다.** FE 컨테이너는 메모리 28MB(전체 911MB의 3%)다. 빼도 서버가 가벼워지지 않는다. 실제 병목은 t3.micro에서 굽는 빌드였고(캐시 5GB), 그건 GHCR 도입으로 이미 해결됐다.
  * 지금 옮기면 선행 조건이 줄줄이 생긴다: BFF가 Vercel→EC2를 공개 인터넷으로 호출하므로 **HTTPS 필수**(HTTP면 토큰 평문), 브라우저가 https 페이지에서 `ws://`를 못 여니 **wss 필수**(안 하면 채팅이 죽는다), `WS_ALLOWED_ORIGINS`에 Vercel 오리진 추가, BFF 합성(달력은 BE 2회 호출)이 도커 브리지 대신 인터넷 왕복이라 지연 증가.
  * **순서가 반대다.** 2단계를 먼저 하면 이 선행 조건이 저절로 충족되고, 그때는 CDN·프리뷰 배포라는 진짜 이득만 남는다. 그 시점에 다시 판단한다.



배포 목표: BE(EC2/ECS) + FE(EC2 또는 Vercel) + DB(RDS)를 각각 분리 운영. **레포는 단일 유지**(빌드 산출물이 `BE/build/libs/*.jar` / `FE/.next`로 이미 독립, 연결점은 런타임 env 주소뿐).

### A. 배포 전 반드시 결정해야 하는 것 (블로커) — 2026-09-08 전부 해소

* [x] ~~**`ddl-auto` 정책 확정**~~ — 2026-09-08 완료. `validate`로 내리고 **Flyway 도입**(`V1__baseline_schema.sql`, 기존 `update` 스키마 19테이블 추출). 기존 DB는 `baseline-on-migrate`로 흡수, 빈 DB에서는 실제로 마이그레이션이 돌아 앱이 뜨는 것까지 확인(컨테이너 포함). 테스트는 `src/test/resources/application.properties`에서 Flyway를 끄고 `create-drop`을 쓴다. 원문: — 현재 `${DDL_AUTO:update}`. 운영 DB에서 Hibernate가 스키마를 자기 판단으로 바꾸고, 컬럼 삭제·타입 변경은 반영조차 안 해 코드/스키마가 조용히 어긋난다. RDS 전환 시 `validate`로 내리고 **Flyway 도입**(현재 마이그레이션 도구 없음 — 2026-08-18 확인). 초기 스키마는 현재 `update`로 생성된 DDL을 베이스라인으로 추출.
* [x] ~~**단일 인스턴스 운영 여부 확정**~~ — **1대로 운영(2026-09-08, 2026-09-22 정정)**. 현재 채팅은 STOMP Simple Broker와 `PresenceRegistry`가 모두 인메모리여서 다중 서버에서 정확하지 않다. 스케일아웃·Blue/Green은 지금 도입하지 않으며, 필요해질 때 RabbitMQ 또는 ActiveMQ 같은 외부 STOMP broker relay와 공유 presence를 먼저 설계·검증한다. Redis는 refresh token allowlist와 presence 보조 저장소 후보이며 `enableStompBrokerRelay`의 직접 대상이 아니다.
* [x] ~~**WS origin 좁히기**~~ — 2026-09-08 완료. `app.ws.allowed-origins`(`WS_ALLOWED_ORIGINS`)로 환경변수화. 기본값은 로컬 주소뿐이고 운영에서는 FE origin으로 좁힌다. 원문: — `WebSocketConfig.setAllowedOriginPatterns("*")`(BE/src/main/java/com/back/global/websocket/WebSocketConfig.java:24)를 실제 FE origin으로 제한. 프로덕션 노출 전 필수.

### B. 인프라 구성

* [x] ~~**RDS 전환**~~ — RDS MySQL 8.4는 이미 운영 중인 관리형 DB다. 현재 상태와 EC2 관계는 `docs/system-architecture.md` 및 `docs/ops/inventory/2026-09-21-production-state.md`를 기준으로 한다. 남은 보안·파라미터·용량 설정 검증은 별도 운영 점검 항목으로 다루며, 전환 작업으로 표현하지 않는다.
* [x] **단일 EC2 블루/그린** — 2026-12-30 구현(배포 전). `docs/DEPLOY.md`.
* [x] ~~**Nginx 리버스 프록시 + WebSocket 프록시**~~ — 2026-09-08 완료. 도메인이 없어 **2단계로 나눴다**: `deploy/nginx.conf`(1단계, IP+HTTP)와 `deploy/nginx.https.conf`(2단계, 도메인+TLS). 둘 다 문법 검증 통과(2단계는 인증서 파일만 없음). WS Upgrade 헤더·1시간 타임아웃, 업로드 상한을 BE multipart 10MB와 일치, actuator는 외부 차단. 원문: — `/ws` 업그레이드 헤더 통과 설정 포함. (기존 항목)
* [x] ~~**CI/CD 구성**~~ — 2026-09-08 `.github/workflows/ci.yml` 작성. 한 워크플로 안에서 `dorny/paths-filter` + `needs`로 BE→FE 순서 강제. **배포 job은 아직 없다**(EC2 접속 방식 미정). 원문: — 모노레포 경로 필터로 BE/FE 파이프라인 분리. ⚠️ 워크플로 **파일**을 나누면 두 쪽이 같이 바뀐 커밋에서 배포 순서가 보장되지 않아 계약 변경 배포 때 깨진 창이 생긴다. 한 워크플로 안에서 job 레벨 변경 감지(`dorny/paths-filter`) + `needs`로 **BE → FE 순서 강제**.
* [x] ~~**헬스체크 엔드포인트**~~ — 2026-09-08 완료. Actuator 추가, `health`만 노출하고 SecurityConfig에서 `/actuator/health`만 permitAll. `/actuator/env`·`/beans`가 401인 것까지 확인. 원문: — 현재 Spring Actuator 미도입(2026-08-18 확인). ALB/ECS 헬스체크·무중단 배포에 필요하므로 `actuator` 추가 후 `/actuator/health`만 노출(나머지 엔드포인트는 차단).
* [x] ~~**프로덕션 환경변수 목록 정리**~~ — 2026-09-08 완료. `docs/DEPLOY.md`에 주입 시점까지 포함한 표, `.env.prod.example` 추가. `NEXT_PUBLIC_BE_WS_URL`이 **빌드 시점**에 박힌다는 점을 명시. 원문: — `DB_*`, `JWT_SECRET`, `KAKAO_CLIENT_ID`/`SECRET`, `STORAGE_TYPE`/`S3_*`, `DDL_AUTO`, FE의 `BE_BASE_URL`/`NEXT_PUBLIC_BE_WS_URL`(wss)/`KAKAO_REDIRECT_URI`. 한 곳에 표로 정리(어디에 주입하는지 포함). 카카오 `redirect_uri`는 개발자 콘솔에도 운영 주소 등록 필요.
* [x] ~~**도메인 확보 후 HTTPS 전환(2단계)**~~ — 2026-09-08 완료. `attacca.site`·`www.attacca.site` HTTPS와 카카오 callback, WebSocket 보안 연결을 확인했다. 이후 2026-09-21 웹은 Vercel Production, API·WebSocket은 `api.attacca.site`로 분리했다. 초기 구축 절차는 `docs/DEPLOY.md`에 역사 기록으로 보존한다.
* [x] ~~CI의 SSH 기반 push 배포 job은 도입하지 않음~~ — 현재는 GitHub Actions가 동일 SHA의 이미지를 GHCR에 게시하고 EC2 `attacca-update.timer`가 주기적으로 pull·검증·갱신한다. 서버 SSH 자격증명을 GitHub에 보관하는 push 배포는 선택하지 않았다. 자동 배포의 기준은 `docs/DEPLOY.md`이며, timer 상태는 운영 변경 전 재확인한다.

### C. 배포 후 / 최적화

* [ ] **S3 실연동 검증** — SeaweedFS로 확인했다. 실제 S3와 CloudFront, EC2 역할은 AWS를 만든 뒤 확인한다.
* [ ] 고아 파일 정리(GC) — 메타데이터 없는 물리 파일, 업로드 실패로 남은 파일 정리 배치
* [x] CDN 전환 — 2026-12-30 CloudFront로 구성(배포 전).
* [x] 로그/모니터링 방침 — 2026-12-30 Loki에 모은다(배포 전).

## 기타 (추후)

* [x] ~~FE: middleware → proxy 마이그레이션~~ — 2026-09-09 해소. 지목한 대로 **쿠키 이름 하드코딩이 사라졌다** — proxy는 nodejs 런타임이라 `server-only`인 `lib/server/cookies.ts`의 `ACCESS_COOKIE`를 직접 import한다(예전에는 edge라 못 해서 이름을 양쪽에 적어 두고 있었다). 원문:  — Next 16.2에서 'middleware' 파일 규약이 deprecated(경고만, 현재 정상 동작). proxy는 edge가 아닌 nodejs 런타임이라 'server-only' import 제약이 사라질 수 있어 쿠키 이름 하드코딩 재검토 대상. (2026-07-15 발견)

## 실환경 스모크 검증에서 새로 확인한 항목 (2026-08-18)

* [x] ~~FE 전역 내비게이션 부재~~ — 2026-08-18 해소. 공용 헤더 도입, 홈을 /feed로 전환, /dashboard 제거.
* [x] ~~FE 프로필 화면에 닉네임·인증뱃지 미표시~~ — 2026-08-18 해소. 신원 조회 추가 + AuthorBadge 재사용. "내 지원 현황" 링크도 함께 추가.
* [x] ~~문서 계약 표기 정정 확산 확인~~ — 2026-09-29 완료. 실제 컨트롤러·FE·BFF는 처음부터 enum 상수 대문자(`OPEN|CLOSED|ALL`, `UPCOMING|PAST|ALL`)를 사용했고 소문자는 `400-01`이다. 현재 계약 정본인 PERFORMANCE·RECRUITMENT STATUTE의 소문자 표기를 바로잡았다. 과거 설계 계획의 소문자 서술은 당시 작업 기록으로 보존한다.
* [x] ~~채팅 대화창 스크롤~~ — 2026-09-09 해소. 새 메시지는 바닥 근처일 때만 따라가고, 과거 이력을 앞에 붙일 때는 읽던 위치를 보정한다. `ChatRoomTimeline`과 `shouldStickToBottom` 테스트로 계약을 고정했다.
* [x] ~~채팅 1:1 시작이 회원 id 입력이라 실사용 불가 수준~~ — 2026-09-09 해소. `MemberSearchInput`으로 닉네임을 검색·선택해 DIRECT 방을 만들며, 회원 검색 API의 인증·최소 검색어·표시 정보 규칙도 함께 도입했다.

## 테마·상호작용 디자인 후속 (2026-08-18 범위 밖)

* [ ] 상호작용 요소 색상 대비 재점검 — 버튼·링크의 hover/active/disabled 상태가 배경과 충분히 구분되는지 화면별로 확인한다. 기능 안정화 후 진행하는 후순위 작업이다.
* [x] ~~사용자 테마 선택~~ — `ThemeControl`에서 시스템/라이트/다크를 선택하고 `ThemeProvider`가 선택을 저장한다. 기본값은 라이트다. 세부 대비 점검은 상호작용 색상 대비 항목과 별개로 유지한다.
* [ ] 폼/패널 컨테이너의 `bg-surface` 여부 일관성 재검토 — 치환 작업에서 목록 항목·상세 패널에는 `bg-surface`를 넣고, 입력 폼을 감싼 래퍼(`ComposeForm`·`NewChatForm`·`ApplyPanel`의 폼 패널, `ApplicationReviewItem`의 사유 입력 패널)에는 넣지 않는 판단을 했다. 여러 담당이 독립적으로 같은 결론을 냈고 실화면상 문제는 없으나, 디자인 의도상 폼도 카드로 보여야 한다면 한 번에 정리할 것.
* [ ] `body`의 `font-family: Arial, Helvetica, sans-serif`가 Geist 변수 폰트를 덮어쓰고 있다 — 프로젝트 초기부터 있던 것으로 이번 범위 밖이었으나, 폰트를 의도대로 쓰려면 정리 필요.
* [ ] 테스트 플레이크: `__tests__/chat-room-page.test.tsx`의 "DIRECT 헤더는 본인을 제외한 참여자만 표시"가 전체 병렬 실행에서 드물게 실패하고 단독·재실행에서는 통과한다(2026-08-18 관측 1회). 원인 규명 필요 — 목 `useRouter` 참조 변화로 인한 기존 flakiness와 같은 계열일 가능성.

## 포트폴리오 정비 (2026-08-18 식별)

* [x] ~~**README 부재**~~ — 2026-09-08 작성. 루트(서비스 소개·LLM 에이전트 개발 방식·아키텍처·실행·현재 상태와 한계) + `BE/README.md`(경로 규약·응답 형식·JDK 21 함정) + `FE/README.md`(BFF 3계층·색 토큰·레이아웃 주의). FE의 create-next-app 기본 README를 교체했다. **스크린샷만 아직 비어 있다**(아래 항목). 원문: 루트·FE·BE 어디에도 README가 없다. 포트폴리오에서는 사실상 첫인상이므로 우선순위가 높다. 담을 것: 서비스 소개, 스택, 아키텍처(BFF·도메인 6개·JWT/OAuth·STOMP), 실행법(docker compose + bootRun + npm run dev, JDK 21 주의), 화면 스크린샷(라이트/다크), 그리고 LLM 에이전트 기반 개발 방식과 `docs/` 문서 체계 소개.
* [ ] 화면 스크린샷 확보 — 새 홈·피드·공연·구인·채팅을 라이트/다크 각각. `docs/images/`에 넣고 루트 README "화면" 절의 주석 자리를 채운다. 홈이 생겼으니 이제 찍어도 다시 찍을 일이 없다.
* [x] ~~헤더 로그아웃 버튼에 `cursor: pointer` 피드백 추가~~ — 2026-09-29 해소. 전역 버튼·버튼 역할 요소에 클릭 커서와 hover/active 피드백을 적용했다.

## 홈 화면 신설 (2026-09-08 목업 → BE → FE 완료)

목업: Claude Design 캔버스 "Attacca 화면 목업"(아트보드 11장 — 홈 라이트/다크/모바일 375 + 기존 8화면). 색·간격·컴포넌트 값은 실제 코드에서 그대로 가져왔다. 작업 `.dc.html` 파일은 세션 스크래치패드에 있어 휘발성이므로, 재작업 시 캔버스에서 `seed-canvas.mjs --extract`로 복원할 것.

구성: 상단 자동 전환 캐러셀(공연·공지·뉴스) / 하단 2단 — 왼쪽 게시글 위젯(최신글·인기글 탭), 오른쪽 월간 달력 + 이번 달 일정.

**확정된 결정 — 달력에 올라오는 것은 두 가지뿐이다 (2026-09-08).**

* 공연 — 회원이 등록한 것(2026-12-30부터 모든 회원). 숨기거나 취소한 공연은 공연 도메인의 조회에서 빠지므로 달력에서 따로 거르지 않는다.
* 공지 일정 — ROLE_ADMIN이 직접 등록한 것.
* 구인 마감은 달력에서 **제외**한다.

선행 작업:

* [x] ~~BE FEED: 인기글 정렬 옵션~~ — 2026-09-08 완료. `GET /api/public/feed/posts?sort=LATEST|POPULAR`. 인기순은 **최근 30일 창** 안에서 (좋아요+댓글) 내림차순(창이 없으면 옛 글이 영구 고정). 정렬 키가 id가 아니라 집계값이라 커서가 아닌 오프셋 페이징이며, 인증 경로의 커서 타임라인은 최신순 그대로 두었다. FEED-STATUTE §12.
* [x] ~~BE PERFORMANCE: 월 범위 조회~~ — 2026-09-08 완료. `GET /api/public/performances?scope=SCHEDULED&from=&to=`. NOTICE와 같은 이름·같은 `[from, to)` 규약이라 BFF가 두 번 같은 모양으로 호출해 합치면 된다. PERFORMANCE-STATUTE §12.
* [x] ~~NOTICE 도메인 문서 작성~~ — 2026-09-08 완료. `DOMAIN-NOTICE-CONSTITUTION.md` / `DOMAIN-NOTICE-STATUTE.md`. ARCHITECTURE-CONSTITUTION §3 도메인 표와 ARCHITECTURE-STATUTE §2 패키지 트리에도 반영.
* [x] ~~NOTICE 도메인 BE 구현~~ — 2026-09-08 완료(TDD, 테스트 46개, 전체 358/358). STATUTE §11 미결정 4건도 함께 확정: `pinned`는 등록 제한 없이 **조회에서 상위 5건만**, 목록 size 기본 20/최대 50(PINNED만 5), 공개·어드민 모두 **`PageResponse<T>`**, `content`는 **순수 텍스트**(마크다운 미허용).
* [x] ~~기존 도메인 목록 응답을 `PageResponse<T>`로 전환~~ — 2026-09-27 완료. NOTICE에 이어 VERIFIED-PERFORMER 어드민 목록·PERFORMANCE 목록을 전환했다. 채팅·구인 등 나머지 Spring 페이지 응답은 별도 범위로 남긴다.
* [ ] NOTICE 본문 마크다운 지원 — 지금은 순수 텍스트로 확정. 서식이 필요해지면 FE 렌더러와 XSS 처리(허용 태그 화이트리스트)를 함께 도입할 것.
* [x] ~~**PERFORMANCE: 공개 조회 추가**~~ — 2026-09-08 완료(위 항목과 함께).
* [x] ~~BFF `/api/bff/public/calendar`~~ — 2026-09-08 완료. 공연·공지 두 공개 조회를 호출해 시각순 한 벌로 합친다. 한쪽이라도 실패하면 반쪽 달력을 그리지 않고 실패로 내린다(빠진 일정이 "없는 일정"으로 보이면 안 되므로).
* [x] ~~FE 홈 화면~~ — 2026-09-08 완료. `/`(공개), 캐러셀·게시글 위젯(최신/인기)·월간 달력. 비로그인 헤더(로그인·회원가입)와 로그인 후 원래 경로 복귀(`next`)도 함께.
* [x] ~~홈의 비로그인 노출 여부 결정~~ — **공개 랜딩으로 확정·구현 완료(2026-09-08)**. 비로그인도 홈을 볼 수 있고, 상세로 들어가면 로그인으로 유도한다. 포트폴리오에서 링크만 열어도 서비스가 보이는 것이 목적.
* [x] ~~**BE: 공개 조회 경로 신설**~~ — 2026-09-08 완료. `/api/public/**` permitAll + 도메인별 공개 컨트롤러·DTO 분리(NOTICE·PERFORMANCE·FEED 3종). 회원 id 미노출은 `PublicMemberDisplay`가 구조적으로 강제한다. 규칙은 NOTICE-STATUTE §6.
* [x] ~~홈 도입 시 헤더 변경~~ — 2026-09-08 완료. `NAV_ITEMS`에 홈 추가, 로고·홈 경로를 `/`로, 컨테이너 `max-w-4xl`→`max-w-5xl`. 비로그인이면 로그인·회원가입을 보여준다(예전에는 신원을 못 얻으면 헤더 자체를 렌더하지 않아 공개 홈에서 로그인할 방법이 없었다).
* [ ] (목업 제안, 선택) 채팅을 방 목록+대화창 한 화면 2단으로 / 공연 상세 포스터를 왼쪽 열로.
* [x] ~~홈 후속: 캐러셀 자동 전환을 **hover·포커스 시** 일시정지. *(2026-09-09에 «직접 넘기면 정지»와 `prefers-reduced-motion`(motion-reduce)은 이미 도입 — 남은 것은 마우스를 올리거나 포커스가 들어왔을 때의 일시정지뿐이다.)*~~ — 2026-12-30 배너를 없애 필요 없어졌다.
* [x] ~~홈 후속: 공지 상세 화면(`/notices/[id]`)이 없어 달력의 공지 항목은 클릭할 수 없다. 캐러셀의 공지 슬라이드도 CTA가 없다.~~ — 공지 상세 화면이 있고 달력과 고정 공지에서 연결된다(2026-12-30 확인).
* [x] ~~홈 후속: 히어로의 "이미지 없음" 회색 박스~~ — 2026-09-09 해소. 사진 없는 장은 어둠막 없이 글을 세로 가운데 두는 타이포 중심 레이아웃으로 분기했다. 원문: 히어로 이미지가 없을 때 "이미지 없음" 회색 박스가 그대로 보인다 — 포스터 없는 공연이 많으면 밋밋하다. 타이포 기반 대체 디자인 검토.

## 접근성 — 색 대비·글자 크기 (2026-09-08 식별 → 2026-09-09 해소)

앞으로는 `__tests__/color-contrast.test.ts`가 토큰 명암비를 지킨다 — 값이 미달로 돌아가면 실제 비율과 함께 실패한다.

WCAG AA 본문 기준(4.5:1) 미달. 특정 화면이 아니라 **토큰 값 자체**의 문제라 사용처를 하나씩 고치는 대신 한 번에 정리해야 한다.

* [x] ~~`--ink-faint` 대비 미달~~ — 2026-09-09 해소. 라이트 `#8a8378`→`#6b655b`, 다크 `#75706a`→`#989188`. 실제로 쓰이는 가장 어두운 배경(`surface-muted`)까지 4.5:1을 넘긴다. 원문:  — 라이트 `#8a8378`가 `--surface`(#faf7f0)에서 **3.5:1**, `--paper`(#f5f0e6)에서 **3.3:1**. 다크 `#75706a`도 `--surface`(#232120)에서 **3.3:1**. 타임스탬프·입력 플레이스홀더·"불러오는 중..." 등 전 화면에 쓰여 영향 범위가 넓다.
* [x] ~~헤더 비활성 내비의 `opacity-75`~~ — 2026-09-09 해소. `opacity-80`으로(라이트 4.65:1 / 다크 4.93:1). 원문:  — `--on-header`가 `--header` 위에서 **4.3:1**로 기준을 아슬하게 못 넘긴다(`components/layout/Header.tsx`). 불투명도를 올리거나 별도 토큰으로 분리.
* [x] ~~인증 뱃지 `text-[10px]`~~ — 2026-09-09 해소. 앱 전체의 `text-[10px]` 5곳을 `text-xs`(12px)로. 원문:  — 12px 미만(`components/feed/AuthorBadge.tsx`, `components/layout/Header.tsx`의 헤더 뱃지도 동일). 12px 이상으로 올리거나 아이콘+접근명으로 대체 검토.


* [ ] **운영 메일 발송 수단(SES 등)** — 사용자가 서비스를 정해 가입하고 값을 넣어야 한다. 없이 배포하면 자체 가입과 비밀번호 재설정이 503이다.
* [ ] **되돌리기 어려운 다른 요청에도 화면의 회원 번호를 보낼지 정한다** — 탈퇴 신청에는 2026-12-30 적용했다. 글 삭제 등 나머지는 옛 화면에서 처음 보내면 새 계정으로 처리될 수 있다. 보통은 다른 탭의 계정이 바뀌면 화면을 새로 열어 막는다.
* [ ] **차단한 회원의 글과 댓글을 피드에서 감출지** — 확정된 차단 범위에 없어 지금은 보인다. 사용자 결정 필요.
* [ ] **1:1에서 나간 뒤 다시 대화하면 나가기 전 대화를 숨기기** — 카카오톡은 숨긴다. 지금은 이전 대화가 함께 보인다.
* [ ] **유예 중인 회원의 새 채팅** — 검색과 구인 공고(2026-12-30)에서 뺐다. 공연은 예매한 사람을 위해 그대로 보인다. 채팅은 새 1:1과 초대를 막고 있던 방은 읽게 했다(2026-12-30). 피드에서 어떻게 할지는 남아 있다.
* [x] **정리 작업 알림** — 2026-12-30 "예약 작업 실패" 알림으로 만들었다(배포 전).
* [ ] **개인정보처리방침 확정** — 2026-12-30 탈퇴 유예에 맞춰 사실만 고치고 버전을 올렸다(`FE/lib/legal/policy.ts`, `ConsentPolicy`). 아직 초안이다. 메일 발송 업체와 Vercel을 쓰게 되면 '맡기는 곳'에 넣고, 출시 전에 법률 확인을 받는다.
* [ ] **프로필 공개 동의 철회** — 지금은 인증이 끝나야 비공개로 돌아간다. 본인이 동의만 거둘 수 있게 할지 정한다.
* [ ] **프로필에서 그 회원의 글과 공연 보기** — 메시지 보내기는 2026-12-30에 넣었다.
* [ ] **카카오 개발자 콘솔에서 닉네임 동의 항목 빼기** — 2026-12-30부터 카카오 닉네임을 읽지 않는다. 콘솔 설정은 사용자가 직접 바꿔야 한다.
* [x] **닉네임 변경 심사 결과 알림** — 2026-12-30 완료. 인증 신청 결과도 알린다.
* [ ] **채팅 재연결 시각 흩기** — 배포로 연결이 끊기면 모든 화면이 비슷한 때에 다시 연결한다. 회원이 늘면 간격을 무작위로 나눈다.
* [ ] **한 연결의 구독 수 제한** — 지금은 참여한 방이면 몇 번이든 구독할 수 있다.
* [ ] **올린 이미지의 크기(가로·세로) 확인** — 지금은 파일 앞부분으로 형식만 확인한다.
* [ ] **공지 목록과 `/api/members/**`를 `/api/v1`로 옮기기** — 앱을 만들기 전에 한다.
* [ ] **`FE/Dockerfile` 정리** — 화면은 Vercel이 맡아 더 쓰지 않는다. 지워도 되는지 사용자가 정한다.
* [ ] **Figma 아키텍처 그림 다시 그리기** — 옛 구성이다. 운영을 시작한 뒤 한다.
