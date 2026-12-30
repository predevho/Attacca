# DOMAIN-FOLLOW-STATUTE

팔로우 도메인 구현 규칙.

> 작성일: 2026-12-29. **2026-12-30 구현.**

## 1. 데이터

* `follow(id, follower_id, followee_id, created_at)`. 마이그레이션 V13.
* `unique(follower_id, followee_id)`와 `follower_id <> followee_id`를 DB가 보장한다. 취소하면 행을 지운다.
* 목록과 수는 `(follower_id, id)`, `(followee_id, id)` 인덱스로 읽는다.

## 2. 규칙

* 로그인한 회원만 팔로우할 수 있고 자기 자신은 팔로우할 수 없다.
* 팔로우와 취소는 여러 번 요청해도 결과가 같다.
* **팔로우할 때는 두 회원을 id 순서로 잠근 뒤** 둘 다 가입을 마치고 활동 중인지 본다. 아니면 `MEMBER_NOT_FOUND`다. 취소는 상대가 탈퇴를 신청했어도 된다.
* 탈퇴를 신청한 회원은 목록, 수, 팔로잉 피드에서 질의할 때 뺀다. 탈퇴를 취소하면 그대로 돌아온다. 이미 읽은 쪽에서 빼지 않으므로 빈 쪽이 생기지 않는다.
* 탈퇴가 확정되면 `MemberEraser`가 같은 트랜잭션에서 양쪽 관계를 모두 지운다. 다른 회원은 잠그지 않고, 관계 행을 id 순서로 잠근 뒤 지운다. 서로 팔로우한 두 회원의 탈퇴가 겹쳐도 멈추지 않는다.
* 새 팔로워 알림은 보내지 않는다.
* 팔로워 수와 목록을 남에게 공개할지는 **정하지 않았다**. 그전까지 수와 목록은 본인만 본다.

## 3. API

모두 로그인이 필요하다.

| 주소 | 하는 일 |
|---|---|
| `GET /api/v1/members/{id}/follow` | 내가 팔로우하는지. `{following}` |
| `PUT /api/v1/members/{id}/follow` | 팔로우. `{following: true}` |
| `DELETE /api/v1/members/{id}/follow` | 취소. `{following: false}` |
| `GET /api/v1/members/me/following?cursor=&size=` | 내가 팔로우한 회원. 최근 순서 |
| `GET /api/v1/members/me/followers?cursor=&size=` | 나를 팔로우한 회원. 최근 순서 |
| `GET /api/v1/members/me/follow-counts` | `{following, followers}` |

* 커서는 관계의 id다. 목록과 표시정보, 수는 같은 시점으로 읽는다(REPEATABLE_READ).
* 에러코드: `CANNOT_FOLLOW_SELF`(409-33), `MEMBER_NOT_FOUND`(404-03).

## 4. 팔로잉 피드

* 글은 FEED가 읽는다. `FollowService.findFolloweeIds`로 회원 번호만 받는다(`DOMAIN-FEED-STATUTE.md` §6).
* 내 글은 들어가지 않는다.

## 5. 화면

* 다른 회원의 프로필에 "팔로우"/"팔로잉" 단추를 둔다. 상태를 읽지 못하면 "팔로우"로 보이지 않고 다시 확인하게 한다. 비회원에게는 "로그인하고 팔로우"를 보이고, 로그인하면 그 프로필로 돌아온다. 저절로 팔로우하지는 않는다.
* 다른 탭에서 계정이 바뀌었으면 누른 것을 새 계정으로 보내지 않는다.
* 응답을 받지 못했으면 반영됐는지 서버에 다시 묻는다.
* 피드에 "전체"와 "팔로잉"(`/feed?tab=following`) 탭을 둔다. 기본은 전체다. 비었을 때 팔로우한 사람이 없는 것과 그 사람들의 글이 없는 것을 구분한다.
* 내 프로필에 수를 보이고 `/profile/following`, `/profile/followers`로 연결한다.

## 6. 차단

* 두 회원 가운데 한쪽이라도 차단했으면 팔로우할 수 없다. 누가 차단했든 `FOLLOW_NOT_ALLOWED`(403-06)다.
* 차단하면 같은 트랜잭션에서 서로의 팔로우를 끊는다(`BlockListener`). 해제해도 되살리지 않는다.
