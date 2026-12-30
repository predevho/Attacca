# DOMAIN-REPORT-STATUTE

신고 도메인 구현 규칙.

> 작성일: 2026-12-29. 2026-12-30 구현. 지금 신고할 수 있는 것은 공연뿐이다.

## 1. 신고

* 로그인한 회원만 신고할 수 있다. 자기 콘텐츠(`REPORT_OWN_CONTENT`)와 이미 숨겨졌거나 지워진 것(`REPORT_TARGET_NOT_FOUND`)은 신고할 수 없다.
* 한 회원은 같은 대상을 **평생 한 번만** 신고할 수 있다(`uk_report_reporter_target`). 처리된 뒤에도 다시 열지 않는다. 같은 회원이 관리자를 계속 부르지 못하게 하기 위해서다.
* 이유는 `FAKE`, `WRONG_INFO`, `INAPPROPRIATE`, `SPAM`, `OTHER` 가운데 고른다. `OTHER`는 설명이 필수다. 설명은 500자까지다.
* 신고할 때의 내용 버전(`content_version`)을 함께 남긴다. 그 뒤 내용이 바뀌었으면 관리자 화면에 알린다.
* 신고가 커밋된 뒤 Discord로 알린다. 종류, 번호, 관리 화면 주소만 보낸다. 제목, 설명, 신고한 회원은 보내지 않는다. 실패해도 신고는 남고, 관리 화면에서 볼 수 있다. `REPORT_DISCORD_WEBHOOK_URL`이 비어 있으면 보내지 않는다.

## 2. 처리

| 처리 | 할 수 있는 때 | 결과 |
|---|---|---|
| `HIDE` | 공개 중이고 처리할 신고가 있을 때 | 숨기고, 본 신고를 닫고, 작성자에게 알린다 |
| `RESTORE` | 숨겨져 있을 때(신고가 없어도 된다) | 다시 공개하고 작성자에게 알린다 |
| `DISMISS` | 처리할 신고가 있을 때 | 신고만 닫는다. 공개 여부는 그대로다 |

* 사유는 필수다. 숨김·되돌리기의 사유는 작성자에게 그대로 보인다. 신고에 적힌 말을 자동으로 옮기지 않으며, 화면에서도 신고한 회원과 신고 내용을 쓰지 말라고 안내한다.
* 관리자는 본 상태(`contentVersion`, `lastDecisionId`, `upToReportId`)를 함께 보낸다. 보는 사이 내용이나 처리가 바뀌었으면 처리하지 않고 `REPORT_CASE_CHANGED`(409)다. 본 뒤에 온 신고는 닫지 않고 남긴다.
* **관리자도 자기가 올린 것에 대한 신고는 보거나 처리할 수 없다**(`REPORT_OWN_CASE`). 누가 신고했는지 알게 되기 때문이다. 관리자가 한 명뿐이면 그 신고는 처리하지 못하고 남는다.
* 한 번에 100건까지 보여 주고, 화면에 나온 신고까지만 닫는다.
* 처리 기록(`report_decision`)은 더하기만 한다. 고치거나 지우지 않는다.
* 잠그는 순서는 작성자 → 대상이다.

## 3. 숨김

* 숨김 상태는 대상 도메인이 가진다. 신고 도메인은 `ReportTarget`(`findAll`, `findHiddenIds`, `lock`, `hide`, `restore`)으로만 대상을 다룬다. 새 대상을 더하려면 `ReportTargetType`에 값을 더하고, `ReportTarget`을 구현하고, 알림 종류와 DB의 `check` 제약을 고친다.
* 숨긴 콘텐츠는 목록과 상세에서 빼고 작성자와 관리자만 볼 수 있다. 공연의 자세한 규칙은 `DOMAIN-PERFORMANCE-STATUTE.md` §3.1이다.

## 4. 개인정보

* 신고한 회원이 탈퇴를 확정하면 신고의 설명만 지운다. 신고 사실과 처리 기록은 남긴다.

## 5. API

| 주소 | 하는 일 |
|---|---|
| `POST /api/v1/reports` | 신고. `{targetType, targetId, reason, description}` |
| `GET /api/v1/admin/reports/open?cursor=&size=` | 처리할 신고가 있는 대상. 먼저 신고된 것부터 |
| `GET /api/v1/admin/reports/open/count` | 위 대상의 수 |
| `GET /api/v1/admin/reports/hidden?cursor=&size=` | 지금 숨긴 것. 최근에 숨긴 것부터. 작성자가 지운 것은 뺀다 |
| `GET /api/v1/admin/reports/targets/{type}/{id}` | 신고와 처리 이력. 각각 100건까지 |
| `POST /api/v1/admin/reports/targets/{type}/{id}/decisions` | 처리. `{action, reason, contentVersion, lastDecisionId, upToReportId}` |

| 오류 | resultCode |
|---|---|
| `REPORT_TARGET_NOT_FOUND` | 404-14 |
| `REPORT_OWN_CONTENT` | 409-28 |
| `ALREADY_REPORTED` | 409-29 |
| `REPORT_CASE_CHANGED` | 409-30 |
| `REPORT_OWN_CASE` | 403-05 |

## 6. 남은 것

* 숨긴 공연의 포스터 파일은 주소를 아는 사람이 열 수 있다. S3로 옮길 때 함께 정한다.
* 회원별 신고·등록 횟수 제한은 두지 않았다. 실제로 몰리는지 본 뒤 정한다.
