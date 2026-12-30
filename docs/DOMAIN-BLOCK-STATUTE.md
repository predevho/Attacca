# DOMAIN-BLOCK-STATUTE

차단 도메인 구현 규칙.

> 작성일: 2026-12-30. 팔로우와 채팅에 연결했다. 채팅에서의 규칙은 `DOMAIN-CHAT-STATUTE.md` §4.3, §4.4.

## 1. 데이터

* `member_block(id, blocker_id, blocked_id, created_at)`. 마이그레이션 V14.
* `unique(blocker_id, blocked_id)`와 `blocker_id <> blocked_id`를 DB가 보장한다.

## 2. 규칙

* 로그인한 회원만 차단할 수 있고 자기 자신은 차단할 수 없다. 차단과 해제는 여러 번 요청해도 결과가 같다.
* 탈퇴를 신청한 회원도 차단할 수 있다. 탈퇴가 확정된 회원은 `MEMBER_NOT_FOUND`다.
* 두 회원을 id 순서로 잠근 뒤 저장하고, **같은 트랜잭션에서** `BlockListener` 구현을 모두 부른다. 하나라도 실패하면 차단도 되지 않는다. FOLLOW는 양쪽 팔로우를 지우고, CHAT은 기다리던 메시지 요청과 단체방 초대를 거절된 것으로 바꾼다.
* 의존 방향: `BlockService`(명령) → `BlockListener` 구현들 → `BlockQueryService`(조회). `BlockQueryService`는 저장소만 쓴다. 다른 도메인은 `BlockQueryService`와 `BlockListener`만 쓰고 `BlockService`를 부르지 않는다. 그러지 않으면 순환한다.
* 막힌 요청은 누가 차단했든 같은 응답이다. 차단한 본인의 화면만 `GET .../block`으로 구분한다.
* 탈퇴가 확정되면 `MemberEraser`가 양방향 차단을 지운다.

## 3. API

모두 로그인이 필요하다.

| 주소 | 하는 일 |
|---|---|
| `GET /api/v1/members/{id}/block` | 내가 차단했는지. `{blocked}` |
| `PUT /api/v1/members/{id}/block` | 차단 |
| `DELETE /api/v1/members/{id}/block` | 해제 |
| `GET /api/v1/members/me/blocks?cursor=&size=` | 내가 차단한 회원. 최근 순서. 탈퇴를 신청한 회원도 나온다 |

* 상대가 나를 차단했는지는 알려 주지 않는다.
* 에러코드: `CANNOT_BLOCK_SELF`(409-34), `FOLLOW_NOT_ALLOWED`(403-06, 차단이 있는 회원을 팔로우할 때).
