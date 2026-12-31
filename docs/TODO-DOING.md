# TODO-DOING

현재 진행 중인 작업.

---

* **첫 배포 이어서 하기** — 2026-12-30에 멈춘 곳. 다른 PC에서도 이 순서대로 이어서 할 수 있다.
  * 끝난 것: `main`에 합치기, 앱 이미지 만들기, AWS 자원 51개, 두 서버의 준비 확인, `attacca` DB와 앱 계정(`infra/init-db.sh`), 필수 비밀값 6개. `INFRA_ENABLED`는 켜져 있고 `DEPLOY_ENABLED`는 없다.
  * 남은 순서
    1. [사용자] 가비아에서 `api`의 A 레코드를 앱 서버 주소로 추가한다. 주소는 아래 명령으로 본다. `www`는 그대로 둔다.
       * 루트 도메인 `attacca.site`(호스트 `@`)도 Vercel을 가리키게 한다. 값은 Vercel의 Domains 화면에 나오는 것을 쓴다. 2026-12-31 확인 결과 루트에 A 레코드가 없어 화면이 `www`에서만 열리는데, 서버의 채팅 허용 주소와 S3 업로드 허용 주소는 `https://attacca.site`뿐이다. 이대로 배포하면 `www`에서 채팅과 파일 올리기가 막힌다.
       * Vercel의 Domains에서 `www`는 `attacca.site`로 넘긴다(기존 결정: 주소가 둘이면 로그인 쿠키가 갈라진다). 루트가 열리는 것을 확인한 뒤에 바꾼다.
    2. [사용자] Vercel의 Production 환경변수 `BE_BASE_URL`, `NEXT_PUBLIC_BE_WS_URL`을 바꾼다(값은 `docs/DEPLOY.md` 7단계). 아직 재배포하지 않는다.
    3. `api.attacca.site`가 앱 서버 주소로 나오는지 확인한다. `https://attacca.site`가 열리는지도 본다. **나오기 전에 배포하면 인증서를 받지 못한다.**
    4. 사용자에게 확인한 뒤 `gh variable set DEPLOY_ENABLED --body true`, 이어서 `main`의 CI를 실행한다. `backend` 환경의 승인은 사용자가 누른다.
    5. HTTPS가 열리는지 확인한다. 인증서 발급은 실패해도 경고만 남으므로 직접 본다.
    6. "배포"를 `monitoring`으로 실행한다. `revision`은 방금 배포한 `main` 커밋의 전체 SHA다.
    7. [사용자] Vercel에서 같은 커밋을 Production으로 다시 배포한다.
    8. `docs/DEPLOY.md`의 "배포 후 확인"을 하고, 첫 배포의 메모리와 스왑을 잰다.
  * 그 뒤에 정할 것(한 번에 하나씩): 메일 서비스(없으면 자체 가입과 비밀번호 재설정이 안 된다), 카카오 키, 외부 접속 확인 서비스, 브랜치 보호.
  * 아직 안 한 것: 노션 반영.
  * 남은 순서에는 git, GitHub CLI(`gh auth login`), AWS CLI만 있으면 된다.

    ```bash
    aws login --profile attacca    # 브라우저에서 IAM 관리자로 로그인
    export AWS_PROFILE=attacca AWS_REGION=ap-northeast-2
    aws ec2 describe-instances --filters Name=tag:Name,Values=attacca-app Name=instance-state-name,Values=running \
      --query 'Reservations[].Instances[].PublicIpAddress' --output text
    ```

* **기존 문제 수정(1단계)** — 2026-12-29 시작. 순서: 기존 문제 → PostgreSQL → 인증 → 도메인 기능 → 인프라.
  * 완료: 채팅 접근 통제(S1·S2), 날짜가 지나 실패하던 테스트 9건. 배포 전이다.
  * 완료: 백엔드 버그 D1(첨부 추가), D2(탈퇴), D3(임시 첨부 정리). Codex 교차 검토 반영, 전체 테스트 547개 통과.
  * 완료: 프론트 F1 — 로그인이 끝났을 때(401)만 쿠키를 지우고 로그인 화면으로 보낸다. 배포 전이다.

* **도메인 기능** — 2026-12-30 시작. 앞 단계 "인증과 세션"은 끝났다(`docs/TODO-DONE.md`). 규칙은 각 `DOMAIN-*-STATUTE.md`의 "구현 전" 항목이다.
  * 순서(Codex와 합의): 채팅 안정화 → 모집 → 공연 취소·변경 → 알림 → 신고·숨김과 공연 등록 개방 → 팔로우 → 메시지 요청·차단.
    * 공연 등록 개방은 신고 처리와 함께 낸다. 숨김 조회 조건을 먼저 정해야 팔로잉 피드에서 다시 쓸 수 있어 신고를 팔로우보다 앞에 둔다.
    * 인증 연주자 본인 확인 코드(`DOMAIN-VERIFIED-PERFORMER-STATUTE.md` §4.5)는 신고·숨김 단계에서 함께 한다. `/api/v1`과 목록 API 정리는 도메인을 고칠 때 맞춘다.
  * 채팅 안정화 완료(`docs/TODO-DONE.md`). 모집 1차(악기별 인원, 파트 선택 지원, 수락 후 취소)도 완료했다.
  * 모집 2차 중 지역·보수 선택과 `/api/v1/recruitments` 주소까지 끝냈다. 지역 목록은 국토교통부 전국 법정동 자료(2026-07-29 수정, 이용 제한 없음)로 만들었다.
  * 모집 비회원 공개와 커서 목록 완료(Codex 검토 반영).
  * 공연 취소·변경 완료(Codex 검토 반영).
  * 알림 완료(Codex 검토 반영).
  * 신고·숨김과 공연 등록 개방 완료(Codex 검토 반영).
  * 인증 연주자 본인 확인 코드 완료(Codex 검토 반영).
  * 팔로우와 팔로잉 피드 완료(Codex 검토 반영).
  * 메시지 요청·차단·단체방 초대 완료(Codex 검토 반영). **도메인 기능 단계가 끝났다.**

* **인프라** — 저장소 안의 작업은 2026-12-30에 끝났다(`docs/TODO-DONE.md`). 남은 일은 사용자의 승인과 직접 설정이 필요하다. 순서는 `docs/DEPLOY.md`의 "처음 만들기"다.
  * `main`에 합치기, AWS 자원 생성(비용 발생), GitHub 환경·Secrets, 비밀값, 도메인, 메일 서비스, Discord 채널, 외부 접속 확인 서비스.
  * 2026-12-30: 옛 AWS 자원이 없는 것을 확인하고 상태 버킷, GitHub 역할 3개, GitHub 환경 2개(본인 승인 필요)와 Secrets 5개를 만들었다. 이후 비밀값 6개를 모두 넣고 `INFRA_ENABLED`를 켰다. `DEPLOY_ENABLED`는 켜지 않았다.
  * 2026-12-30: 첫 배포 전 QA를 마쳤다. 고친 것과 확인한 것은 `docs/AI-ACTION-LOGS.md`, 미룬 것은 `docs/TODO-BACKLOG.md`에 있다.
  * 만든 뒤 확인할 것: 실제 `t3.small`의 메모리, SSM 배포, CloudWatch 알림 3개, Discord와 메일 수신, 카카오 로그인.

* **UI/UX 개선** — 2026-12-29 시작. Claude와 Codex가 따로 진단하고 토론한 방향으로 진행한다.
  * 방향: 화면은 차분하게 두고 포스터와 사진이 색을 맡는다. 구인은 조건과 마감, 공연은 날짜와 포스터, 피드는 사람과 글, 채팅은 목록이 먼저 보이게 한다.
  * 모바일은 햄버거 메뉴 대신 하단 탭 5개를 쓴다. 채팅방 안에서는 숨긴다.
  * 순서: 0 급한 버그(완료, Codex 검토 반영) → 1 공통 요소와 구인(완료, Codex 검토 반영) → 2 공연(완료, Codex 검토 반영) → 3 피드(완료, Codex 검토 반영) → 4 채팅 목록(완료, Codex 검토 반영) → 5 홈(완료, Codex 검토 반영) → 6 프로필·인증·로그인(완료, Codex 검토 반영). 단계마다 화면을 사용자에게 보여준다.
  * 글꼴: Pretendard로 정했다. 방향은 사용자가 맡겨 Claude와 Codex가 합의했다. 쓰인 글자가 든 조각만 내려받는다.
  * 목록 화면은 조건을 주소에 담고 위치 복원(`useListReturn`)과 `BackLink`를 쓴다. 피드까지 적용했다.
  * 주소의 조건을 읽는 화면은 정적으로 만들지 않는다(`force-dynamic`). Next 16.2.10은 정적 화면이 처음 열린 주소를 공식 주소로 기억해 조건이 풀리지 않는다. 이유는 `FE/app/recruitments/page.tsx`에 적었다.

* **문서 정합성 감사** — 상태표 1차 정리는 완료했고, 오래된 백로그·현재 상태 요약·운영 절차를 현행 코드와 대조한다.
  * 완료: 낡은 인프라 전환 작업을 DOING에서 분리하고, RDS·배포 방식·공용 페이지 규칙·테마 상태를 바로잡았다.
  * 완료: `CONTEXT.md`를 현행 요약과 정본 링크 중심으로 축약하고, `DEPLOY.md`의 초기 IAM 사용자 안내를 과거 기록으로 표시해 현재 Terraform SSO 절차와 구분했다.
  * 진행: `TODO-BACKLOG.md`의 나머지 미완료 항목을 근거별로 `완료`, `보류`, `사용자 결정 필요`, `실제 미완료`로 분류한다. 미검증 상태는 완료 처리하지 않는다.
  * 다음: 백로그의 남은 항목을 코드·운영 인벤토리와 대조한 뒤, 실제 작업은 승인·외부 상태 확인·비용 결정 필요 여부에 따라 READY/BACKLOG로 나눈다. READY에는 현재 README 화면 캡처만 등록돼 있다.
  * 과거 인프라 전환 기록은 `TODO-DONE.md`, `AI-ACTION-LOGS.md`, `ops/inventory/`에 보존하며 현재 진행 목록에 복제하지 않는다.
  * 정본 역할: 아키텍처=`system-architecture.md`, 운영 절차=`DEPLOY.md`, DB 구조=`ERD.md`, 작업 상태=`TODO-*.md`.

* **포트폴리오 UI/UX 정돈** — 화면을 하나씩 검토한다. 첫 단계로 홈 공개 조회의 실패와 실제 빈 결과를 구분하고, 재시도 경로 및 섹션 위계를 정돈했다. 다음은 로그인·게시글 작성 등 핵심 사용자 흐름을 같은 기준으로 살핀다.
