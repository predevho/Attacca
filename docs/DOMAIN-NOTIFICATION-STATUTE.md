# DOMAIN-NOTIFICATION-STATUTE

알림 도메인 구현 규칙.

> 작성일: 2026-12-29. 2026-12-30 구현. 공연 취소 알림은 아직 없다(§2).

## 1. 흐름

```text
도메인 작업 ─ 같은 트랜잭션 ─→ notification 저장 ──→ 사이트 안 알림
                              └→ notification_email 저장(메일로도 보낼 종류만)
                                     └→ 10초마다 NotificationMailer가 꺼내 메일 발송
```

* 다른 도메인은 `NotificationRecorder.record(NewNotification)`만 부른다. 트랜잭션 안에서만 부를 수 있고(`MANDATORY`), 작업이 취소되면 알림도 메일도 남지 않는다.
* **받는 회원의 행을 먼저 잠그고 부른다.** 탈퇴 확정이 지운 알림이 다시 생기지 않게 한다. 두 회원이 걸리면 `MemberLocks.lockAll`로 번호 순서대로 잠근 뒤 공고를 잠근다.
* 같은 일은 한 번만 남는다: `(recipient_id, type, source_id)` 유니크. `source_id`는 지원, 인증 신청, 닉네임 신청, 신고 처리의 번호다.
* RabbitMQ는 쓰지 않는다. 메일은 DB에 줄을 세우고 서버가 꺼내 보낸다. RabbitMQ를 들이면 꺼내는 부분(`NotificationEmailQueue`)만 바꾼다.

## 2. 알림 종류

| 사건 | 종류 | 받는 사람 | 사이트 안 | 이메일 묶음 |
|---|---|---|---|---|
| 새 지원 | `RECRUITMENT_APPLIED` | 공고 작성자 | O | 보내지 않음 |
| 지원 수락·거절 | `RECRUITMENT_ACCEPTED`, `RECRUITMENT_REJECTED` | 지원자 | O | `RECRUITMENT_RESULT` |
| 수락 후 취소 | `RECRUITMENT_CANCELED` | 상대방 | O | `RECRUITMENT_CANCELLATION` |
| 인증 승인·거절·회수 | `VERIFICATION_APPROVED`, `_REJECTED`, `_REVOKED` | 신청자 | O | `VERIFICATION` |
| 닉네임 변경 승인·거절 | `NICKNAME_APPROVED`, `_REJECTED` | 신청자 | O | `NICKNAME` |
| 신고로 숨김·되돌림 | `PERFORMANCE_HIDDEN`, `_RESTORED` | 공연을 올린 회원 | O | `MODERATION` |

* 새 지원은 메일로 보내지 않는다. 인기 있는 공고에서 메일이 쏟아져 다른 메일까지 스팸으로 분류될 수 있다.
* 철회(`WITHDRAWN`)는 알리지 않는다.
* 공연 취소·변경은 받을 사람(관심 등록)이 없어 알리지 않는다. 관심 등록을 만들 때 넣는다.
* 댓글·좋아요 알림은 정하지 않았다.
* 종류를 더하면 `NotificationType`, DB의 `ck_notification_type`, FE `lib/notification/content.ts`와 메일 문구를 함께 고친다. `SchemaTest`가 앞의 둘이 같은지 본다.

## 3. 저장하는 것

* `type`, `source_id`(만든 일), `target_id`(열 공고나 공연), `subject`(그때의 공고·공연 제목이나 신청한 닉네임), `detail`(사유), `read_at`. 문장과 웹 주소는 저장하지 않는다. 화면과 앱이 `type`과 `target_id`로 정한다.
* 제목과 사유를 그때 값으로 남기는 것은, 공고를 지운 뒤 참여를 취소해도 작성자가 무슨 일인지와 사유를 볼 수 있게 하기 위해서다.
* 탈퇴가 확정된 회원에게는 남기지 않는다. **탈퇴 유예 중인 회원에게는 알림은 남기고 메일은 보내지 않는다.** 탈퇴를 취소하면 그동안의 일을 볼 수 있어야 한다.
* 90일이 지난 알림은 매일 04:30에 지운다. 탈퇴가 확정되면 받은 알림과 메일 설정을 바로 지운다.

## 4. 메일

* 보내기 직전에 회원 상태와 수신 설정을 다시 본다. 늦게 나가는 수락·인증 승인 메일은 이미 취소되거나 회수됐으면 보내지 않는다. 숨김·되돌림 메일도 그 뒤 처리가 뒤집혔으면 보내지 않는다. 보내는 바로 그 순간의 취소까지는 막을 수 없다.
* 본문에는 무슨 일인지와 제목, `/notifications`와 `/notifications/settings` 주소만 적는다. **사유는 적지 않는다.** 메일은 전달되거나 다른 사람이 볼 수 있다.
* 모든 메일은 글자와 HTML을 함께 보낸다. 문구는 글자로만 쓰고 `MailHtml`이 HTML로 바꾼다. 네 칸 들여쓴 줄은 강조하고, 우리 사이트 주소만 있는 줄은 링크로 만든다. 회원이 쓴 글(공고 제목 등)은 네 칸 들여 쓴다.
* 꺼낼 때 시도 횟수를 올리고 5분 동안 맡는다. 그 안에 끝내지 못하면 다른 서버가 다시 맡는다. 결과는 같은 시도일 때만 저장한다.
* 실패하면 1분, 5분, 30분, 2시간 뒤에 다시 보낸다. 5번 실패하면 `FAILED`로 끝내고 `notification.mail.failed`로 센다. 24시간이 지난 메일은 보내지 않는다(`SKIPPED`).
* 메일 서버에 문제가 있으면 그 차례를 멈추고, 주소 하나가 거절된 것이면 다음 메일을 이어서 보낸다.
* 메일 서버가 받은 직후 우리 서버가 꺼지면 같은 메일이 두 번 갈 수 있다. 못 받는 것보다 낫다고 보고 받아들인다.
* 메일 서버 설정이 없으면 줄을 세우지 않는다. 나중에 켰을 때 지난 메일이 나가지 않게 한다.

## 5. API

모두 로그인해야 하고 자기 것만 다룬다.

| 주소 | 하는 일 |
|---|---|
| `GET /api/v1/notifications?cursor=&size=` | 최근 순 목록(커서) |
| `GET /api/v1/notifications/unread-count` | 읽지 않은 수 |
| `POST /api/v1/notifications/{id}/read` | 한 건 읽음. 남의 것이거나 없으면 아무 일도 하지 않고 성공으로 답한다 |
| `POST /api/v1/notifications/read-all` `{upToId}` | 화면에서 본 것까지 읽음. 누르는 사이 온 알림은 남긴다 |
| `GET /api/v1/notifications/email-settings` | 묶음별 메일 수신 여부 |
| `PUT /api/v1/notifications/email-settings/{topic}` `{enabled}` | 메일을 끄고 켠다. 사이트 안 알림은 끌 수 없다 |

## 6. 화면

* 헤더의 종에 읽지 않은 수를 보여준다. 화면을 옮길 때, 탭으로 돌아왔을 때, 보고 있는 동안 30초마다 확인한다. 보이지 않는 탭은 확인하지 않는다.
* 30초마다의 확인은 access가 끝나도 다시 발급받지 않는다(`peekBff`). 켜 두기만 한 화면이 로그인 기한 7일을 계속 늘리지 않게 한다. 화면을 옮기거나 탭으로 돌아오면 다시 발급받는다.
* `/notifications`에서 목록을, `/notifications/settings`에서 메일 설정을 본다. 목록을 켜 둔 동안에는 수를 확인할 때마다 첫 쪽도 다시 읽어, 새 알림을 맨 위에 붙이고 다른 탭에서 읽은 것을 반영한다.

## 7. 앱 푸시 확장

앱을 만들 때 기기 토큰을 로그인 세션의 `sid`에 연결해 저장하고 푸시 채널을 추가한다. 세션이 끝난 기기에는 보내지 않는다. 알림을 만드는 도메인의 코드는 바꾸지 않는다.
