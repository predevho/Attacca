# DOMAIN-CHAT-STATUTE

채팅 도메인 구현 규칙.

> 작성일: 2026-07-26. 기준 spec: `docs/superpowers/specs/2026-07-26-chat-domain-design.md`.
> 통합 방 모델·1:1 유일성·WebSocket 인증/인가·soft leave·append-only·RabbitMQ 전달·도메인 경계·페이징은 확정 규칙이다. 세부 시그니처는 구현 태스크에서 확정하며, 변경 시 이 문서를 갱신한다.

---

## 1. 패키지

```
com.back.domain.chat
├── controller        # REST 컨트롤러 + STOMP @MessageMapping 핸들러
├── service
├── repository
├── entity
└── dto

com.back.global.websocket        # WebSocket 인프라(도메인 아님)
├── WebSocketConfig              # STOMP 엔드포인트/브로커/prefix 설정
├── StompAuthChannelInterceptor  # CONNECT 인증 + SUBSCRIBE/SEND 인가
├── ChatRoomDestination          # 허용하는 구독·전송 주소와 방 번호 추출
├── StompConnections             # 이 서버의 연결과 주인(회원, 로그인 세션). 로그인이 끝나면 끊는다
├── EndedSessionWatcher          # 로그인 종료 신호를 듣고 1분마다 직접 확인
├── ChatDeliveryInterceptor      # 전송 직전 받는 사람의 참여 여부 확인
├── PresenceRegistry             # 접속 상태(Redis). 모든 서버가 함께 본다
├── ChatPresenceEventListener    # 연결·해제를 접속 상태에 반영하고 방에 알린다
├── ChatBrokerProperties         # RabbitMQ 접속 설정
└── ChatBrokerHealthIndicator    # RabbitMQ와 끊기면 헬스체크를 실패시킨다
```

* WebSocket 설정·인터셉터·presence는 특정 FE에 종속되지 않는 **전역 인프라**이므로 `com.back.global.websocket`에 둔다(보안 `com.back.global.security`와 같은 위치 정책).

---

## 2. 엔티티

`BaseEntity` 상속(createdAt/updatedAt). 기존 패턴 준수: `@NoArgsConstructor(access = PROTECTED)` + private 생성자 + static 팩토리, 단순 접근자는 Lombok `@Getter`, setter 금지(의도가 드러나는 변경 메서드).

### 2.1 ChatRoom

| 필드 | 타입 | 제약 |
|---|---|---|
| `id` | Long | PK |
| `type` | enum(`DIRECT`/`GROUP`) | non-null |
| `title` | String | 그룹방 이름. ≤100, nullable. DIRECT는 항상 null(읽을 때 상대 닉네임으로 파생) |
| `createdBy` | Long | 방 생성자. non-null |
| `directKey` | String | **1:1 중복 방지 키**. `min(a,b):max(a,b)` 형식. DIRECT만 값 있음, GROUP은 null. **unique 제약** |
| `lastMessageAt` | LocalDateTime | 마지막 메시지 시각(비정규화). **생성 시각으로 초기화(non-null)**, 메시지 전송 시 갱신. 방 목록 정렬·페이징 기준 |

* `lastMessageAt`은 CHAT 자신의 데이터로, 방 생성 시 생성 시각으로 초기화하고 메시지 전송 시 서비스가 갱신한다(`updateLastMessageAt(now)`). MEMBER 데이터 비정규화 금지와 무관하다. 방 목록을 DB에서 "마지막 메시지 최신순"으로 오프셋 페이징하기 위한 읽기모델 최적화다(메시지 전체 max 집계를 매 조회마다 하지 않기 위함). non-null로 두어 `NULLS LAST` 없이 MySQL·H2 양쪽에서 이식 가능한 정렬을 쓴다.
* 팩토리:
  * `createDirect(memberA, memberB)` — `directKey = min+":"+max`로 정규화. `memberA == memberB`면 `CHAT_INVALID_PARTICIPANTS`(자기 자신과 1:1 불가).
  * `createGroup(creatorId, title)` — `directKey = null`.
* **`directKey`의 unique 제약**: DB가 최후의 심판으로 중복 DIRECT 방을 차단한다. GROUP은 `directKey`가 null이며, 표준 SQL은 null을 unique 위반으로 치지 않으므로 여러 GROUP 방이 공존한다.
* 방 자체는 이번 범위에서 soft delete를 두지 않는다(참여자 단위 leave로 처리). 모든 참여자가 나간 방의 정리(GC)는 범위 밖.

### 2.2 ChatParticipant

| 필드 | 타입 | 제약 |
|---|---|---|
| `id` | Long | PK |
| `roomId` | Long | non-null |
| `memberId` | Long | non-null |
| `leftAt` | LocalDateTime | 퇴장 마킹. null=활성 참여 |
| `lastReadMessageId` | Long | 읽음 커서. nullable(아직 아무것도 안 읽음) |

* `(roomId, memberId)` **unique 제약**(한 방에 같은 회원은 한 행). 재입장은 새 행을 만들지 않고 기존 행의 `leftAt`을 null로 되돌린다.
* 변경 메서드: `leave()`(leftAt=now), `rejoin()`(leftAt=null), `isActive()`(leftAt==null).
* 바뀐 열만 저장한다(`@DynamicUpdate`). 퇴장이 그 사이 옮겨진 읽음 커서를 덮지 않는다.
* 읽음 커서는 엔티티를 읽어 고치지 않고 조건을 붙인 UPDATE로 바꾼다(§5.3).
* `joinedAt`은 `BaseEntity.createdAt`을 사용한다(별도 필드 없음).

### 2.3 ChatMessage (append-only)

| 필드 | 타입 | 제약 |
|---|---|---|
| `id` | Long | PK. 커서·읽음 판정 기준(단조 증가) |
| `roomId` | Long | non-null |
| `senderId` | Long | non-null |
| `content` | String | 본문(텍스트). non-null, ≤2000 |
| `clientMessageId` | UUID | 보낸 기기가 붙인 번호. 이 규칙 이전의 메시지만 null. `(senderId, clientMessageId)` 부분 unique |

* 전송은 `ChatMessageRepository.insertIfAbsent`(ON CONFLICT DO NOTHING)로 저장한다. 변경 메서드 없음(이번 범위 수정·삭제 없음).
* 정렬·커서·읽음 판정은 `id`(단조 증가)를 기준으로 한다. `createdAt`은 표시용.

---

## 3. WebSocket 설정 & 인증/인가 (확정)

### 3.1 STOMP 설정 (`WebSocketConfig`)

* 엔드포인트: `/ws`(네이티브 WebSocket). 브라우저 폴백이 필요하면 SockJS는 FE 이터레이션에서 검토(범위 밖).
* application prefix(클라→서버): `/app`.
* 구독 주소(서버→클라): `/topic`. RabbitMQ가 맡는다(`enableStompBrokerRelay("/topic")`). 서버가 여러 대이거나 배포로 두 버전이 함께 떠 있어도 메시지가 서로 전달된다.
* RabbitMQ는 `/topic/` 뒤에 빗금을 더 쓰면 거절한다. 그래서 방 주소는 `/topic/rooms.{roomId}`다.
* RabbitMQ와 끊기면 서버가 브라우저 연결도 끊는다. 화면은 다시 연결하면서 놓친 메시지를 조회한다(§5).
* 도메인 코드는 `SimpMessagingTemplate`만 사용한다. 메시지는 항상 DB에 저장하며 RabbitMQ를 저장소로 쓰지 않는다.
* 로컬과 테스트도 RabbitMQ를 쓴다. `ChatTwoServersTest`가 서버 두 대 사이의 전달과 RabbitMQ가 끊겼다 돌아오는 경우를 확인한다.

### 3.2 목적지(Destination)

| 방향 | 목적지 | 설명 |
|---|---|---|
| SUBSCRIBE | `/topic/rooms.{roomId}` | 그 방의 실시간 메시지·typing·presence 이벤트 수신 |
| SEND | `/app/rooms/{roomId}/typing` | 입력 중 신호. **영속화 안 함** → `/topic/rooms.{roomId}`로 브로드캐스트 |

* 메시지는 STOMP로 보내지 않는다. STOMP에는 저장됐다는 답이 없어 실패를 알 수 없으므로 REST로 보낸다(§5.1).

* presence(접속/해제)는 클라 전송 없이 서버가 연결 생명주기 이벤트로 감지해 관련 방 topic에 브로드캐스트한다(§3.4).

### 3.3 인증/인가 (`StompAuthChannelInterceptor`, 인바운드 채널)

* **CONNECT**: STOMP CONNECT 프레임의 `Authorization: Bearer <access>` 헤더를 `AccessTokenAuthenticator`로 검증(서명, 로그인 세션, 회원 상태) → `Principal`(memberId) 설정. 실패 시 연결 거절. REST와 같은 규칙을 쓴다.
* **SUBSCRIBE** `/topic/rooms.{roomId}`: Principal이 그 방의 **활성 참여자**(`leftAt IS NULL`)인지 검증. 아니면 거절(`NOT_ROOM_PARTICIPANT`). 주소 전체가 이 형식과 정확히 일치해야 하며 와일드카드·`/user` 등 다른 주소는 모두 거절한다.
* **SEND 주소**: `/app/rooms/{roomId}/typing`만 허용한다. 슬래시를 겹친 주소도 핸들러에 매칭되므로 앞부분만 비교하지 않는다. 새 `@MessageMapping`이나 구독 주소를 추가하면 `ChatRoomDestination`에도 추가한다.
* **연결 토큰**: `type=access`인 토큰만 허용한다. 온보딩 티켓은 거절한다.
* **전송 직전 확인**: 방 메시지·typing·presence를 각 세션에 내보내기 직전에 받는 회원이 활성 참여자인지 DB로 확인한다. 나가면 열려 있던 모든 세션의 수신이 멈춘다. 세션의 회원을 모르거나 조회에 실패하면 그 세션으로의 전송만 막는다. 받는 세션 수만큼 조회가 생기므로 부하가 문제가 되면 캐시를 검토한다.
* **SEND** `/app/rooms/{roomId}/**`: 동일하게 활성 참여자 검증. 아니면 거절.
* WebSocket 인가 실패는 REST의 `ApiResponse` 래퍼가 아니라 STOMP ERROR 프레임으로 클라에 전달된다(전송 계층이 다름). 사유 코드는 REST 에러코드(`NOT_ROOM_PARTICIPANT` 403-03)와 동일 어휘를 쓴다.

#### 세션 종료 시 연결 끊기 (2026-12-30 구현)

* 기기 로그아웃, 비밀번호 변경·재설정, 탈퇴 신청, 재사용 감지로 `sid`가 삭제되면 그 `sid`의 WebSocket 연결을 **바로** 끊는다. 받기와 보내기가 모두 멈춘다.
* 배포 중에는 백엔드가 둘 이상일 수 있으므로 종료 신호를 Redis Pub/Sub(`auth:session:ended`)으로 모든 인스턴스에 전달하고, 연결을 가진 인스턴스가 끊는다. 신호는 세션을 지우는 Lua 안에서 보낸다.
* 신호 유실과 세션 만료에 대비해 각 인스턴스가 1분마다 자기 연결의 `sid`를 확인한다. 메시지를 보내고 받을 때는 그 연결의 주인이 남아 있는지 본다. 끊기로 하면 주인을 먼저 지워 소켓이 닫히기 전에도 바로 멈춘다.
* CONNECT는 연결을 등록한 뒤 `sid`를 한 번 더 확인한다. 확인과 등록 사이에 온 신호를 놓치지 않기 위해서다.
* Redis 장애로 확인하지 못하면 연결을 유지한다.
* 닫는 코드는 `4001`이다. 화면은 다시 연결하기 전에 토큰을 받는데, 이때 401이면 재연결을 멈추고 로그인 화면으로 간다. 비밀번호를 바꾼 본인의 다른 탭은 새 로그인으로 다시 이어진다.
* CONNECT에는 `sid`가 있는 일반 access만 허용한다. 온보딩 티켓은 거절하고, `ws-token`도 401로 답해 재연결을 멈춘다.
* CONNECT의 마지막 확인과 모든 SEND에서 회원이 활동 중인지 DB로 본다. 탈퇴했거나 신청한 회원은 거절한다. 메시지를 내보내기 직전에도 받는 사람의 참여와 회원 상태를 한 번에 확인하므로(`canReceive`), 연결을 끊으라는 신호를 놓쳐도 받을 수 없다.
* 한 소켓의 주인은 한 번만 정할 수 있다. 연결한 뒤 다시 온 CONNECT는 거절한다.

### 3.4 presence (`PresenceRegistry`)

* 접속 상태는 Redis에 둔다(`chat:presence:{memberId}`). 회원마다 열린 소켓 ID를 만료 시각과 함께 보관하는 정렬된 집합이다. 만료되지 않은 소켓이 하나라도 있으면 온라인이다.
* 소켓을 가진 서버가 30초마다 만료를 90초 뒤로 늦춘다. 서버가 갑자기 꺼져도 90초 뒤 저절로 오프라인이 된다.
* 상태 변화 시 그 회원이 활성 참여 중인 방들의 `/topic/rooms.{roomId}`에 presence 이벤트(`{memberId, online}`)를 보낸다. 보내기 직전의 상태를 차례로 보낸다.
* 개수가 아니라 소켓 ID로 센다. 개수만 세면 연결이 끝나기 전에 끊긴 소켓이나 두 번 온 해제가 다른 탭의 몫까지 뺀다.
* Redis에 닿지 못하면 모두 오프라인으로 보인다. 접속 표시 때문에 채팅을 막지는 않는다.
* 서버가 갑자기 꺼져 만료된 경우에는 알림을 보내지 않는다. 방을 다시 열면 맞는 상태가 보인다.

---

## 4. 방 생성 & 참여자 규칙 (확정)

### 4.1 방 생성 (`POST /api/v1/chat/rooms`)

* body `{type, participantIds[], title?}`. `type`은 `DIRECT`/`GROUP`.
* **DIRECT**: `participantIds`는 상대 1명(자신 제외). 이미 있으면 그 방을 돌려주고, 내가 나갔던 방이면 다시 참여한다. 없으면 만든다. 보낼 수 있는 사이인지는 §4.3을 따른다.
  * 두 회원을 id 순서로 잠근 뒤 찾고 만든다. 겹친 요청도 방이 하나다. `directKey`의 unique가 마지막으로 막는다.
  * 상대가 정확히 1명이 아니거나 자기 자신이면 `CHAT_INVALID_PARTICIPANTS`(400-03).
* **GROUP**: 요청자를 포함해 초기 참여자 행을 만든다. `participantIds`가 비어도 요청자 단독 방은 허용(이후 초대). `title`은 선택.

### 4.2 참여자 관리 (평평한 모델)

| 행위 | 자격 | 위반 시 |
|---|---|---|
| 초대(추가) `POST /rooms/{id}/participants` | 그 방의 **활성 참여자 누구나**(GROUP만) | 비참여자 `NOT_ROOM_PARTICIPANT`(403-03) |
| 퇴장 `DELETE /rooms/{id}/participants/me` | 본인 | — |

* **1:1 상대 고르기(2026-09-09)**: 화면은 회원 id를 입력받지 않는다 — 사용자가 알 수 없는 값이다.
  MEMBER의 `GET /api/members/search?q=`(DOMAIN-MEMBER-STATUTE §3.2.1)로 닉네임을 찾아 고른다.
  이 도메인은 검색 결과의 `id`만 받아 `participantIds`에 넣는다(회원 데이터는 MEMBER가 소유).
* **이력 화면 규칙(2026-09-09)**: 이력은 커서 페이징이므로 화면이 "이전 메시지 더 보기"를 제공한다.
  과거를 앞에 붙일 때 **스크롤 위치를 보정**한다(보정하지 않으면 읽던 자리가 아래로 밀린다).
  새 메시지는 **이미 바닥 근처일 때만** 따라 내려간다 — 이전 대화를 읽는 중에 화면이 튀면 안 된다.
* 초대는 GROUP 방에만 허용한다. DIRECT 방에 참여자를 추가하는 요청은 `CHAT_INVALID_PARTICIPANTS`(400-03)로 거절(1:1의 의미 보존).
* 초대 시 이미 활성 참여자면 no-op(멱등). 과거 퇴장자(`leftAt` 존재)도 새로 부르는 사람과 같은 규칙(§4.4)이다. 참여하면 행을 새로 만들지 않고 `rejoin()`한다.
* 한 번에 100명까지 부를 수 있다.
* 방장 권한·강제 퇴장(kick)은 두지 않는다(CONSTITUTION §2 평평한 모델).

### 4.3 메시지 요청과 차단 (2026-12-29 확정, 2026-12-30 구현)

* 처음 연락하는 회원의 1:1 메시지는 받는 사람의 **요청함**에 들어간다. 수락하면 일반 대화방이 된다.
* 이미 수락한 대화, 그리고 같은 모집 공고의 **작성자와 지원자** 사이는 요청 없이 바로 대화한다.
* 수락 전에는 보낸 사람에게 읽음 여부를 보여주지 않고, 보낼 수 있는 메시지를 1통으로 제한한다.
* 거절한 사실은 보낸 사람에게 알리지 않는다.
* 단체방도 모르는 사람이 초대하면 수락해야 참여한다. 수락 전에는 메시지를 볼 수 없다(§4.4).
* 회원을 **차단**하면 서로 1:1 메시지와 단체방 초대를 보낼 수 없다. 상대에게 차단 사실을 알리지 않는다. 회원은 차단 목록을 보고 해제할 수 있다.
* 차단은 BLOCK 도메인이 소유한다(`DOMAIN-BLOCK-STATUTE.md`). CHAT은 `BlockQueryService`로 묻고 `BlockListener`로 후속 처리를 한다.

구현 설계(2026-12-30, Codex와 합의):

* **1:1 방의 상태**: `NEW`(메시지 없음), `PENDING`(수락 대기), `DECLINED`(거절), `OPEN`. 요청받은 회원은 `request_to`에 둔다. 단체방은 늘 `OPEN`이다.
* **수락 전에는 1통만** 보낼 수 있다. 같은 `clientMessageId`로 다시 보낸 것은 상태를 바꾸지 않고 저장된 메시지를 돌려준다.
* 첫 전송 때 정한다. 같은 공고의 작성자와 살아 있는 지원(대기·수락)의 지원자면 바로 `OPEN`, 아니면 `PENDING`이다. 기다리는 사이 지원 관계가 생기면 다음 전송에서 `OPEN`이 된다.
* 받은 사람은 **명시적으로 수락해야** 답할 수 있다. 거절한 뒤 마음이 바뀌면 그 방을 열어 수락한다. 전송이 저절로 수락이 되지 않는다.
* 받은 방은 요청함에만, 거절한 방은 어느 목록에도 나오지 않는다. 보낸 사람에게는 둘이 똑같이 "수락을 기다리는 중"이다. 메시지가 없는 방은 양쪽 목록에 나오지 않는다.
* `OPEN`이 아니거나 차단이 있으면 상대의 접속 상태와 입력 중을 서로에게 숨긴다. 내 접속 상태는 그대로 준다. 접속·입력 중 신호는 언제나 일으킨 본인에게 되돌려 주지 않는다(`ChatDeliveryInterceptor.SIGNAL_FROM`). 되돌아오지 않는 것으로 차단을 알 수 있기 때문이다.
* 1:1의 상대 이름은 상대가 나갔어도 보인다. 상대가 나간 것도 알려 주지 않는다.
* 차단이 있거나 상대가 탈퇴했거나 신청했으면 새 방과 전송을 같은 문구로 거절한다. 이미 있는 방은 읽을 수 있다. 차단한 본인에게만 차단한 회원이라고 보인다.
* 차단하면 기다리던 요청은 거절된 것으로 바꾼다. 차단을 풀어도 되살리지 않는다.
* 1:1에서 나간 뒤 내가 다시 열거나 상대가 새 메시지를 보내면 다시 참여한다. 요청받은 사람이 나가면 거절이다. 나가기 전 대화를 숨기는 것은 아직 하지 않는다.
* 1:1 전송과 방 만들기는 두 회원(id 순서) → 방 → 참여자 순서로 잠근다. 단체방 전송은 방만 잠근다.
* 구현: `DirectRoomService`(판정과 상태 변경), `ChatSignals`(접속·입력 중을 알려도 되는지), `ChatRoomViews`(보는 사람별 응답), `RecruitmentRelations`(모집 관계). 응답의 `phase`는 `NEW`/`WAITING`/`REQUESTED`/`DECLINED`/`OPEN`이고, 상대가 거절한 것은 `WAITING`이다. 기다리는 사이 모집으로 이어져 더 보낼 수 있으면 방의 상태와 달리 보낸 사람의 상세에는 `OPEN`으로 준다. V15 전에 메시지가 있던 1:1은 `OPEN`으로 옮겼다.
* 화면: 쓸 수 없는 방은 입력창 자리에 이유와 단추를 보인다(`FE/components/chat/RoomGate.tsx`). 상대가 수락한 것은 따로 알리지 않는다. 기다리는 동안 새 메시지가 오거나, 화면으로 돌아오거나, 20~30초마다 방을 다시 읽는다. 보낼 수 없다는 답(422)은 그 메시지에 이유를 붙이고 방을 다시 읽는다.
* 응답 코드로 422를 쓴다. 화면은 채팅의 403을 "들어갈 수 없는 방", 409를 "계정이 바뀜"으로 읽는다.

### 4.4 단체방 초대 (2026-12-30 구현, Codex와 합의)

* **아는 사이면 바로 참여**하고, 아니면 `chat_invitation`(V16)에 남겨 수락을 기다린다. 아는 사이는 `OPEN`인 1:1이 있거나 모집의 작성자와 살아 있는 지원의 지원자인 경우다. 방을 만들 때와 나중에 부를 때 같은 규칙이다.
* 부르는 사람과 차단이 있거나 활동하지 않는 회원이 한 명이라도 있으면 아무도 부르지 않고 `CHAT_INVITE_NOT_ALLOWED`로 답한다. 누구 때문인지는 말하지 않는다.
* 한 방에 한 회원의 초대는 하나다. 거절한 회원을 모르는 사람이 다시 부르면 성공한 것처럼 끝나고 초대는 가지 않는다. 아는 사람이 부르면 초대를 지우고 바로 참여한다.
* 방에 있는 사람에게는 참여하지 않은 회원을 "수락 대기"로 보인다(`invited`). 거절한 회원도 똑같이 보인다.
* 부른 사람이 나가면 그 사람이 보낸, 답하지 않은 초대를 거둔다. 거절한 초대도 부른 사람을 비워 방에서 보이지 않게 한다. 그러지 않으면 남은 것이 거절임을 알 수 있다. 돌아와도 되살아나지 않고, 누군가 새로 부르면 다시 "수락 대기"로 보인다(거절한 회원에게는 가지 않는다).
* 답할 때는 화면에서 본 초대의 번호를 함께 보낸다. 그사이 거두고 다른 사람이 새로 부른 초대에 옛 답이 적용되지 않게 한다.
* 차단하면 두 사람 사이의 초대는 거절한 것이 된다. 부른 사람이 탈퇴를 신청하면 숨기고, 확정되면 나갔을 때와 같이 거둔다.
* 회원(id 순서) → 방 → 초대 순서로 잠근다. 수락은 아직 답하지 않은 초대를 지우는 데 성공했을 때만 참여한다.
* 초대에는 방 이름, 있는 사람 최대 4명, 인원, 부른 사람만 담는다. 참여하면 이전 대화도 볼 수 있다(전부터 있던 규칙).

---

## 5. 메시지 전송 & 읽음 규칙 (확정)

### 5.1 전송 (REST, 2026-12-30 변경)

* `POST /rooms/{id}/messages` body `{clientMessageId, content}` → 저장 → 커밋 → `/topic/rooms.{roomId}`에 `ChatMessageResponse` 브로드캐스트 → 저장된 메시지로 응답.
* 저장(`ChatMessageWriter`)은 방 행을 `FOR UPDATE`로 잠그고 시작한다. 초대와 퇴장도 같다. 그래서 한 방에서는 **번호 순서와 커밋 순서가 같다**. "이 번호 다음"을 조회하는 화면이 늦게 커밋된 앞 번호를 놓치지 않는다. 회원 행도 잠가야 하면 회원 → 방 → 참여자 순서로 잠근다.
* 표시정보 조회와 브로드캐스트는 잠금을 푼 뒤에 한다. 브로드캐스트가 실패해도 저장됐으므로 성공으로 답한다.
* **다시 보내기**: 같은 사람이 같은 `clientMessageId`로 같은 방에 같은 내용을 보내면 이미 저장된 메시지를 돌려준다. 다시 방송하지 않고 `lastMessageAt`도 바꾸지 않는다. 방이나 내용이 다르면 `CHAT_MESSAGE_ID_REUSED`(409-20).

### 5.2 이력 (REST)

* `GET /rooms/{id}/messages?cursor=&size=` — **커서 페이징**(최신→과거). `cursor`(마지막으로 받은 messageId) 미만을 `id DESC`로 조회, 응답에 `nextCursor` 포함. FEED 타임라인 커서 방식 재사용.
* `GET /rooms/{id}/messages?after=&size=` — `after` 다음 메시지를 **오래된 것부터** 준다. `nextCursor`가 있으면 그 값을 다음 `after`로 쓴다. `cursor`와 함께 보내면 400.
* 참여 확인과 메시지 조회는 같은 시점을 본다(REPEATABLE_READ).
* size 기본 20 / 최대 50(초과 clamp). 활성 참여자만 조회 가능(아니면 403-03).

### 5.3 읽음 처리 & 안 읽은 수

* `POST /rooms/{id}/read` body `{lastReadMessageId}` — 참여자의 `lastReadMessageId`를 **더 큰 값으로만 전진**시킨다(뒤로 안 감). 활성 참여자의 행이고 그 방의 메시지일 때만 바꾸는 UPDATE 한 번으로 처리해, 겹친 퇴장을 되돌리지 않는다.
* 화면은 메시지를 실제로 봤을 때만 읽음을 보낸다. 브라우저 탭이 보이고 대화의 끝이 화면 안에 있어야 한다. 보내는 번호는 빠짐없이 받은 마지막 번호다(§5.4).
* 안 읽은 수 = 그 방에서 `id > lastReadMessageId AND senderId != me`인 메시지 수(본인 메시지는 세지 않음). `lastReadMessageId == null`이면 상대 메시지 전체.
* 방 목록 응답의 방별 안 읽은 수는 페이지 방 묶음에 대해 **배치 집계**(방별 그룹 카운트 1회)로 계산해 방마다 쿼리하는 N+1을 피한다.

### 5.4 화면의 전송·수신 규칙 (2026-12-30 구현)

첫 범위는 글자 메시지의 안정화로 한정했다. 앱을 만들어도 같은 규칙을 쓴다.

* **빠짐없이 받기**(`FE/lib/chat/catchUp.ts`): 화면은 빠짐없이 받은 마지막 번호를 기억하고 그 다음을 `after`로 채운다. 이 기준은 처음 이력과 `after` 조회로만 올린다. 실시간으로 온 번호로 올리면 그 앞에 빠진 메시지를 건너뛴다.
* **채우는 때**: 연결 직후와 1초 뒤, 실시간 메시지를 받은 직후, 탭으로 돌아오거나 인터넷이 다시 연결됐을 때, 그리고 보고 있는 동안 20~30초마다. 주기 확인은 배포 중에 두 서버가 함께 떠 있어 실시간으로 오지 않는 메시지 때문에 필요하다.
* **전송 상태**(`FE/lib/chat/outbox.ts`): 보내는 메시지를 바로 보여주고 "보내는 중"을 표시한다. 서버가 거절하면 "보내지 못했습니다", 서버 오류·끊김이거나 15초 동안 답이 없으면 "전송을 확인하지 못했습니다"로 알리고 다시 보내기와 지우기를 준다. 뒤의 경우는 이미 저장됐을 수 있어 "화면에서 지우기"라고 쓴다. 15초가 지나면 요청을 취소하지만, 이미 서버에 닿은 것은 나중에 나타날 수 있고 순서도 보장하지 않는다. 자동으로 다시 보내지 않는다.
* **순서**: 한 방의 메시지는 하나씩 차례로 보낸다. 하나가 실패해도 다음 것은 보낸다. 다시 보낸 것은 맨 뒤에 선다.
* **대기열의 수명**: 메모리에만 둔다. 다른 화면에 다녀와도 이어지고, 방에서 나가거나 로그아웃하거나 회원이 바뀌면 비운다. 새로고침하면 사라진다.
* **연결 상태**: 실시간 연결이 2초 넘게 끊기면 알린다. 끊겨 있어도 보낼 수 있다. 로그인이 끝나거나(401) 계정이 바뀌거나(409) 방에 들어갈 수 없으면(403·404) 바로 멈춘다.

나중에 확장할 후보: 읽음 표시, 사진·파일, 메시지 삭제, 답장, 공감, 검색. 메시지 요청·차단(§4.3)과 세션 종료 시 연결 끊기(§3.3)는 이 범위와 별개로 확정된 항목이다.

---

## 6. 표시 협력 (확정)

* 방·참여자·메시지는 `createdBy`/`memberId`/`senderId`(원시 Long)만 저장한다. 표시정보(닉네임·인증뱃지)는 **MEMBER 서비스 배치 조회**로 파생한다.
  * `MemberQueryService.findDisplaysByIds(Set<Long>) → Map<Long, MemberDisplay>`를 재사용한다(`MemberDisplay{id, nickname, verified, profileImageUrl}`).
  * 방 목록·메시지 이력·참여자 목록 응답은 등장하는 memberId를 한 번에 조회해 N+1을 피한다.
* DIRECT 방의 표시 이름은 저장하지 않고 **요청자 관점에서 상대 참여자의 닉네임**으로 파생한다. 그룹 방은 `title`을 쓰고, 없으면 `displayName`을 null로 보내 화면이 참여자 이름으로 만든다.
  * 화면의 이름 규칙(목록과 대화창 공통, `FE/lib/chat/room.ts`): 나를 뺀 앞의 세 명, 더 있으면 " 외 n명". 혼자면 "나만 있는 방", 상대를 알 수 없는 1:1은 "대화 상대 없음".
* 방 목록의 참여자 미리보기는 나를 뺀 활성 참여자를 먼저 들어온 순서로 방마다 최대 4명 읽고, 전체 인원은 따로 센다. 한 번의 쿼리로 읽어 방이 늘어도 쿼리 수가 같다. 마지막 메시지를 보낸 사람은 이미 나갔거나 4명 밖이어도 닉네임을 채운다.
* fetch join을 쓰지 않는 이유: 도메인 경계상 CHAT 엔티티에 `Member` 연관 매핑이 없다(원시 Long). 표시정보는 서비스 협력 + IN 배치 조회로 조립한다.

---

## 7. 페이징 & 목록 규칙 (확정)

* 방 목록(`GET /rooms`): 커서 `(lastMessageAt, id)`. size 기본 20 / 최대 50. 요청자의 **활성 참여 방**만, 마지막 메시지 시각 최신순. 메시지가 없는 1:1과 내가 받은 요청·거절한 요청은 빠진다.
* 요청함: 메시지 요청은 같은 커서, 단체방 초대는 id 커서다. 탈퇴를 신청한 회원이 보낸 것은 숨긴다. 수도 같은 조건으로 센다.
* 메시지 이력(`GET /rooms/{id}/messages`): 커서 페이징(§5.2).
* `now`/집계 기준은 서비스에서 계산한다.
* 화면은 목록을 보는 동안 20초마다, 그리고 탭으로 돌아오거나 인터넷이 다시 연결되면 첫 쪽을 다시 읽는다. 순서가 바뀌면 다음 쪽의 경계도 달라지므로 첫 쪽부터 새로 시작한다. 아래쪽을 읽는 중이면 줄을 옮기지 않고 "새 대화 보기"로 알린다.

---

## 8. API (REST)

모두 인증 필요(principal = memberId). 경로 접두사 `/api/v1/chat`.

* `POST /rooms` : 방 생성. body `{type, participantIds[], title?}`. DIRECT는 find-or-create. → `ChatRoomResponse`.
* `GET /rooms?cursor=&size=` : 내 활성 참여 방 목록(마지막 메시지·안 읽은 수 포함). → `CursorPage<ChatRoomSummaryResponse>`.
* `GET /requests?cursor=&size=` : 받은 메시지 요청. → `CursorPage<ChatRoomSummaryResponse>`.
* `GET /requests/count` : 답하지 않은 메시지 요청과 단체방 초대를 더한 수. → `{count}`.
* `POST /rooms/{id}/accept`, `POST /rooms/{id}/decline` : 메시지 요청에 답한다.
* `GET /invitations?cursor=&size=` : 받은 단체방 초대. → `CursorPage<ChatInvitationResponse>`.
* `POST /rooms/{id}/invitations/{invitationId}/accept`, `POST /rooms/{id}/invitations/{invitationId}/decline` : 단체방 초대에 답한다.
* `GET /rooms/{id}` : 방 상세(참여자 표시정보 포함). 비참여자 403-03, 없음 404-10. → `ChatRoomDetailResponse`.
* `GET /rooms/{id}/messages?cursor=&size=` : 메시지 이력(커서). `?after=&size=`는 그 다음 메시지. → `CursorPage<ChatMessageResponse>{items[], nextCursor}`.
* `POST /rooms/{id}/messages` : 메시지 전송. body `{clientMessageId, content}`. → `ChatMessageResponse`.
* `POST /rooms/{id}/participants` : 그룹방 참여자 초대. body `{memberIds[]}`. → `ChatRoomDetailResponse`.
* `DELETE /rooms/{id}/participants/me` : 방 나가기(soft leave). → 성공.
* `POST /rooms/{id}/read` : 읽음 커서 갱신. body `{lastReadMessageId}`. → 성공(또는 갱신된 안 읽은 수).

### 8.1 WebSocket (STOMP)

* SUBSCRIBE `/topic/rooms.{roomId}` — 실시간 수신.
* SEND `/app/rooms/{roomId}/typing` — 입력 중 신호.

### 8.2 응답 DTO

* `ChatRoomResponse`: `id, type, title(파생/nullable), participants[{id,nickname,verified}], createdAt`.
* `ChatRoomSummaryResponse`: `id, type, displayName(파생/nullable), members[MemberDisplay](나를 뺀 최대 4명), participantCount(나 포함), lastMessage{content,senderId,senderNickname,createdAt}, unreadCount, lastMessageAt, phase`.
* `ChatRoomDetailResponse`(코드의 `ChatRoomResponse`): `id, type, title, participants[{id,nickname,verified,online}], createdAt, phase, blockedByMe, invited[MemberDisplay]`.
* `ChatInvitationResponse`: `id, roomId, title, members[MemberDisplay](최대 4명), participantCount, inviter, createdAt`.
* `ChatMessageResponse`: `id, roomId, sender{id,nickname,verified}, content, createdAt, clientMessageId`.
* 참여자·발신자의 `{nickname,verified}`는 `MemberDisplay` 배치 협력 파생. `online`은 `PresenceRegistry` 조회 파생.

---

## 9. 에러 코드 (전역 `ErrorCode`에 추가, 도메인 전용 enum 분리는 계속 보류)

| 코드 | resultCode | HTTP | 사유 |
|---|---|---|---|
| `CHAT_ROOM_NOT_FOUND` | 404-10 | 404 | 방 없음 |
| `CHAT_MESSAGE_NOT_FOUND` | 404-11 | 404 | 메시지 없음(읽음 커서가 없는 메시지 지정 등) |
| `NOT_ROOM_PARTICIPANT` | 403-03 | 403 | 비참여자의 구독/전송/조회/초대 시도 |
| `CHAT_MESSAGE_ID_REUSED` | 409-20 | 409 | 이미 다른 방이나 다른 내용에 쓴 `clientMessageId` |
| `CHAT_INVALID_PARTICIPANTS` | 400-03 | 400 | 1:1 상대가 1명 아님/자기 자신/DIRECT에 참여자 추가 등 |
| `CHAT_NOT_ALLOWED` | 422-01 | 422 | 차단이 있거나 활동하지 않는 상대. 이유는 말하지 않는다 |
| `CHAT_REQUEST_WAITING` | 422-02 | 422 | 내 요청을 상대가 아직 수락하지 않음 |
| `CHAT_REQUEST_NOT_ACCEPTED` | 422-03 | 422 | 받은 요청을 수락하지 않고 답함 |
| `CHAT_INVITE_NOT_ALLOWED` | 422-04 | 422 | 부를 수 없는 회원이 섞여 있음 |
| `CHAT_INVITATION_NOT_FOUND` | 422-05 | 422 | 거두었거나 이미 답한 초대 |

* 권한 위반(비참여자)은 `NOT_ROOM_PARTICIPANT`(403-03)로 통일한다. 기존 `FORBIDDEN`(403-01)과 구분해 "그 방의 참여자가 아님"을 명확히 한다.
* Bean Validation 실패(빈 content, content 초과 등)는 기존 `INVALID_INPUT_VALUE`(400-01) 매핑. 참여자 구성 규칙 위반은 의미가 다르므로 `CHAT_INVALID_PARTICIPANTS`(400-03)로 분리한다. (400-02는 기존 `INVALID_FILE`이 점유 중이므로 400-03을 쓴다.)

---

## 10. 테스트 (구현 시)

* **엔티티**: `ChatRoom` DIRECT/GROUP 팩토리(directKey 정규화·자기자신 거절), `ChatParticipant` leave/rejoin/isActive, `ChatMessage` 생성.
* **리포지토리**: `findByDirectKey`(유일성), 활성 참여 방 목록(오프셋 페이징, leftAt 필터), 메시지 커서 조회(id DESC), 안 읽은 수 배치 집계, 방별 참여자 조회.
* **서비스**: DIRECT find-or-create(재요청 시 동일 방·멱등), GROUP 생성/초대(멱등·rejoin)/퇴장(soft leave), 메시지 전송(영속화 후 응답), 이력 커서 조회, 읽음 커서 전진·안 읽은 수 계산, 비참여자 접근 403-03, 표시 협력 파생(닉네임·verified·online).
* **WebSocket 통합**: `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `@ActiveProfiles("test")` + `WebSocketStompClient`로 실제 연결→CONNECT 인증(유효/무효 토큰)→구독 인가(참여자/비참여자)→전송→수신, typing 브로드캐스트, presence connect/disconnect 이벤트.
* **REST 컨트롤러**: 방 생성(DIRECT/GROUP)·목록(안 읽은 수)·상세·이력(커서)·초대·퇴장·읽음 각 성공/실패(403-03/404-10/400-02) 케이스. `@WebMvcTest` 슬라이스에서 WebSocket/`PresenceRegistry`/`StorageProperties` 등 필요한 빈은 목/설정으로 준비.
