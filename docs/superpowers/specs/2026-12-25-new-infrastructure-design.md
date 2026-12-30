# 새 인프라 설계 (EC2 블루/그린 · RabbitMQ · PostgreSQL)

- 작성일: 2026-12-25
- 상태: **저장소 구현 완료, AWS 생성 전 (2026-12-30)** — 1절의 결정은 사용자가 승인했다. `[제안]`은 사용자가 맡겨 Codex와 상의해 그대로 구현했고, 비용이 드는 생성 전에 사용자가 확인한다.
- 대체: `2026-09-17-vercel-api-blue-green-terraform-design.md`의 EC2·Terraform 부분을 대체한다.
- 전제: 기존 AWS 인프라는 사용자가 내렸고, 운영 데이터는 이전하지 않는다.

## 1. 결정 요약

| 항목 | 결정 | 선택 이유 |
|---|---|---|
| 백엔드 | EC2 `t3.small` + Docker, Nginx 블루/그린 | 서버 운영과 무중단 배포를 직접 구현 |
| 메시지 큐 | RabbitMQ | 채팅 relay, 향후 배치·스케줄러 워커의 작업 큐 |
| DB | RDS PostgreSQL 17 | 회사에서 쓰는 DB 학습. 버전은 구축 전에 다시 맞출 수 있음 |
| 파일 | S3, 브라우저 직접 업로드 | Vercel 요청 한도(기본 4.5MB) 회피, 서버 부담 감소 |
| 프론트엔드 | Vercel, 함수는 서울(`icn1`)에서 실행 | 현재 동작 중. 수익화 전에 Cloudflare 이전을 시험 |
| 배포 | GitHub Actions → SSM | 인바운드 포트와 장기 키가 필요 없음 |
| 모니터링 | Prometheus + Grafana + Loki, 별도 `t3.micro` | 직접 운영 경험. 앱 서버 장애와 분리 |
| 알림 | Discord 웹훅 + 이메일 | 사용자 선택 |
| 인프라 코드 | Terraform 새로 작성, GitHub Actions에서 실행 | 변경 검토와 기록을 자동으로 남김 |

구현하면서 정한 것 (2026-12-30)

- 접속 상태는 Redis에 두고, 채팅 주소는 `/topic/rooms.{id}`로 바꿨다. RabbitMQ가 옛 주소를 거절하는 것을 확인했다.
- 지표는 Prometheus가 가져가지 않고 앱 서버의 Alloy가 보낸다. 앱 서버에 들어오는 포트를 열 필요가 없고, 모니터링이 잠시 멈춰도 그동안의 지표를 모아 뒀다 보낸다.
- 예약 작업에 잠금을 두지 않았다. 각 작업이 행을 잠그거나 조건을 걸어 고치므로 두 서버에서 함께 돌아도 두 번 처리하지 않는다.
- 22번 포트는 기본으로 닫는다. 관리자 주소를 넣을 때만 연다.
- 메모리는 1.9GB로 제한한 PC의 컨테이너에서 쟀다. 두 버전이 함께 떠 있을 때 약 1.3GB와 스왑 250MB를 썼다. `t3.small`에서 다시 확인한다.
- SES는 Terraform에 넣지 않았다. 메일 서버 정보를 Parameter Store에 넣으면 어느 서비스든 쓸 수 있다.

## 2. 전체 구성

```mermaid
flowchart TB
    User[브라우저]
    Vercel["Vercel (서울)<br/>Next.js 화면 + BFF"]
    GH["GitHub Actions"]
    GHCR[(GHCR 이미지)]
    Notify["Discord · 이메일"]

    subgraph AWS["AWS 서울"]
        subgraph App["앱 서버 t3.small"]
            Nginx
            Blue["Spring 블루"]
            Green["Spring 그린"]
            MQ["RabbitMQ"]
            Redis
            Agent["지표·로그 수집기"]
        end
        subgraph Mon["모니터링 서버 t3.micro"]
            Prom["Prometheus"]
            Loki
            Grafana
        end
        RDS[(RDS PostgreSQL 17)]
        S3[(S3)]
    end

    User -->|화면·API| Vercel
    Vercel -->|HTTPS| Nginx
    User -->|WSS 채팅| Nginx
    User -->|서명된 주소로 업로드| S3
    Nginx -->|현재 색상| Blue
    Nginx -.->|배포 후 전환| Green
    Blue & Green --> MQ & Redis & RDS
    Prom -->|지표 수집| Agent
    Agent -->|로그 전송| Loki
    Grafana --> Notify
    GH -->|이미지| GHCR
    GH -->|SSM 배포 명령| App
```

## 3. 앱 서버

- 컨테이너마다 메모리 상한을 둔다. 상한이 없으면 현재 이미지 설정(`MaxRAMPercentage=75`)으로 Spring 하나가 호스트 메모리의 75%까지 힙을 잡을 수 있다.
- RabbitMQ와 Redis는 계속 켜 두고 블루/그린 전환 대상에서 뺀다. RabbitMQ와 Redis 데이터는 볼륨에 보존한다. Redis는 AOF(1초)와 RDB(1시간)를 켠다(2026-12-29 확정, `2026-12-29-session-rotation-sid-design.md` §5).
- 추정 메모리는 평소 약 1.2GB, 전환 중 약 1.7GB다. **실측해 확인하기 전에는 `t3.small`에서 가능하다고 확정하지 않는다.**
- 다음 중 하나가 확인되면 `t3.medium`으로 올린다: 메모리 80% 이상 15분 지속, 스왑의 지속적인 증가, 배포 중 메모리 부족. 변경할 때 서버를 몇 분간 중지해야 한다.
- 공개 포트는 80·443이다. 22번은 관리자 IP에만 연다.

## 4. 블루/그린 배포

1. `main` 푸시 → 테스트 → 커밋 SHA 태그로 이미지를 GHCR에 올린다.
2. GitHub에서 배포를 승인한다. `[제안]` 안정되면 뺀다.
3. GitHub Actions가 임시 AWS 권한으로 SSM 명령을 보낸다.
4. EC2의 배포 스크립트가 새 색상을 띄운다. 이때 Flyway 마이그레이션이 실행된다.
5. 헬스체크와 핵심 API 점검을 통과하면 Nginx를 새 색상으로 전환한다.
6. 5분간 오류를 확인한다. 이상이 있으면 이전 색상으로 되돌리고, 정상이면 이전 색상을 종료한다.

지켜야 할 규칙

- DB 변경은 이전 버전에서도 동작해야 한다. 컬럼 삭제·이름 변경은 여러 배포로 나눈다. 되돌릴 때 DB는 되돌리지 않는다.
- 이전 색상이 종료되면 채팅은 한 번 재연결된다. 화면은 재연결 때 누락된 메시지를 조회한다.
- 예약 작업은 잠금을 두어 두 색상이 중복 실행하지 않게 한다.
- Vercel과 백엔드는 따로 배포된다. API가 바뀌면 백엔드를 먼저 배포하고 이전 화면과 호환되게 한다.

블루/그린은 배포 중 중단을 막는다. EC2 한 대나 RDS의 장애까지 막지는 못한다.

## 5. 채팅과 RabbitMQ

- Simple Broker를 RabbitMQ STOMP relay로 바꾸고, 접속 상태는 Redis로 옮긴다.
- 현재 목적지 `/topic/rooms/{id}`는 이름 안에 `/`가 들어간다. RabbitMQ에서 동작하지 않을 가능성이 높으므로, 로컬 RabbitMQ로 먼저 확인하고 필요하면 `/topic/rooms.{id}`로 바꾼다.
- 구독은 정해진 형식만 허용한다. 와일드카드 구독을 거부한다(점검 문서 S1).
- 방에서 나간 회원의 기존 구독을 끊는다(S2). relay에서는 서버가 구독만 골라 끊기 어려우므로 해당 회원의 연결을 종료하고 재연결시키는 방식을 우선 검토한다.
- 작업 큐는 워커가 실제로 필요해질 때 추가한다. 지금 빈 큐나 워커를 미리 만들지 않는다.

## 6. PostgreSQL

- MySQL 마이그레이션 V1~V9를 옮기지 않고 PostgreSQL용 초기 스키마를 새로 만든다. 폐기한 외부 반입 테이블은 제외한다.
- 닉네임·이메일은 대소문자를 무시하는 고유 인덱스로 현재 동작을 유지한다.
- 진행 중인 지원과 인증 신청은 부분 고유 인덱스로 하나만 허용한다.
- 목록 조회 조건에 맞는 인덱스를 추가한다.
- 테스트는 H2 대신 PostgreSQL 컨테이너에서 Flyway까지 실행한다.
- RDS는 `db.t4g.micro`, 단일 AZ, 자동 백업 7일, 삭제 보호로 시작한다. `[제안]`

## 7. 파일 업로드

1. 화면이 파일 이름·형식·크기를 백엔드에 보낸다.
2. 백엔드가 권한과 제한을 확인하고, 짧은 시간만 유효한 업로드 주소를 발급한다.
3. 브라우저가 S3에 직접 올린다.
4. 화면이 완료를 알리면 백엔드가 S3에서 실제 크기와 형식을 확인한 뒤 임시 첨부로 등록한다.

- 버킷은 비공개로 두고 CloudFront로 제공한다. `[제안]`
- EC2는 IAM 역할로 접근한다. 현재 코드의 정적 키 방식은 제거한다.
- 글에 연결되지 않은 파일은 24시간 뒤 정리한다. 정리 직전에 상태를 다시 확인한다(D3).

## 8. 모니터링

- Prometheus는 30초 간격으로 수집하고, 지표와 로그는 14일 보관한다. 디스크 용량 상한도 둔다.
- 두 서버는 내부망으로만 통신한다. Grafana는 공개하지 않고 SSM 포트 전달로 접속한다. `[제안]`
- 비밀번호, 토큰, 메시지 본문은 로그에 남기지 않는다.
- 모니터링 서버가 멈춰도 서비스 중단을 알 수 있도록 외부 접속 확인 서비스를 하나 둔다.

| 알림 | 초기 기준 | Discord | 이메일 |
|---|---|---|---|
| 서비스 중단 | 외부 확인 연속 3회 실패 | O | O |
| 서버 오류 | 5분간 5xx 10건 이상 | O | O |
| RDS 저장 공간·연결 부족 | 80% 이상 | O | O |
| 메모리·디스크 | 80% 이상 15분 | O | |
| 스왑·CPU 크레딧 | 지속적인 증가·감소 | O | |
| RabbitMQ 적체 | 메시지가 10분 이상 증가 | O | |
| 배포 결과 | 성공·실패 | O | |

이메일은 바로 대응할 것만 보낸다. 발송에는 SMTP가 필요하며 Amazon SES를 쓴다. `[제안]` 가입 이메일 인증에도 메일 발송이 필요하다(2026-12-29 확정). 기준값은 2주 운영 후 조정한다.

## 9. Terraform과 GitHub Actions

저장소가 공개이므로 다음을 지킨다.

- **권한 분리:** 읽기 전용 plan 역할, 인프라 변경 apply 역할, 앱 배포 역할을 따로 둔다. apply 역할은 승인이 필요한 GitHub Environment에서만 쓸 수 있다.
- **외부 PR 차단:** 포크에서 온 PR에는 AWS 권한을 주지 않는다. 문법 검사만 한다.
- **plan 비공개:** 공개 저장소의 Actions 로그와 산출물은 다른 사람도 볼 수 있다. 상세 plan은 비공개 S3에 두고 로그에는 변경 개수만 남긴다. apply는 저장해 둔 바로 그 plan을 적용한다.
- **비밀값:** 앱 비밀값은 SSM Parameter Store에 둔다. RDS 관리자 비밀번호는 AWS가 관리하게 해 Terraform 상태에 남기지 않는다.
- **공개 정보 정리:** 관리자 IP와 계정 ID를 코드에 적지 않고 변수로 받는다. 기존 `infra/`에는 이 값들이 이미 공개돼 있다.
- **보호:** RDS와 S3에는 삭제 방지를 건다.

최초 한 번은 PC에서 상태 저장용 S3 버킷과 GitHub 연동 권한을 만들어야 한다. GitHub Actions가 자기 자신의 권한을 처음부터 만들 수는 없기 때문이다.

## 10. 예상 월 비용

730시간, 온디맨드 기준의 어림값이다. 인스턴스 요금은 제3자 요금 사이트에서 확인했다. 디스크 단가는 확인하지 못한 추정이므로 구축 전에 AWS Pricing Calculator로 다시 계산한다.

| 항목 | 월 비용(USD) |
|---|---|
| 앱 서버 `t3.small` | 약 19 |
| 모니터링 서버 `t3.micro` | 약 9.5 |
| RDS `db.t4g.micro` | 약 18 |
| 공인 IPv4 2개 | 약 7.3 |
| 디스크(EC2 50GB, RDS 20GB) | 약 8 (추정) |
| **합계** | **약 62 + S3·CloudFront·트래픽 사용량, 세금** |

모니터링 서버의 공인 IP는 이미지 다운로드와 알림 전송용이다. 외부에서 들어오는 포트는 열지 않는다. NAT Gateway는 이 규모에 비해 비싸 쓰지 않는다.

## 11. 작업 순서 `[제안]`

| 단계 | 내용 | 완료 기준 |
|---|---|---|
| 0 | `api.attacca.site` 레코드 제거, 날짜로 깨진 테스트 수정, 채팅 보안(S1·S2) 수정 | 전체 테스트 통과, 와일드카드 구독이 거부됨 |
| 1 | PostgreSQL 전환과 컨테이너 테스트 | 빈 DB에서 마이그레이션과 전체 테스트 통과 |
| 2 | S3 직접 업로드 | 10MB 파일 업로드 성공, 형식·크기 위반 거부 |
| 3 | RabbitMQ relay, 접속 상태 공유, 예약 작업 잠금, 누락 메시지 조회 | 로컬에서 Spring 2개로 채팅이 서로 전달됨 |
| 4 | Terraform으로 AWS 구축 | 재실행 시 변경 사항 0건 |
| 5 | SSM 블루/그린 배포 | 전환 중 API 실패 0건, 강제 실패 시 자동 복귀, 메모리 실측 |
| 6 | 모니터링과 알림 | 앱을 일부러 멈췄을 때 Discord와 이메일 수신 |
| 7 | 재오픈 점검 | 로그인, 작성, 업로드, 채팅을 운영 주소에서 확인 |

0~3단계는 AWS 없이 로컬에서 진행할 수 있다. 기능 리뉴얼은 7단계 이후에 별도 설계로 진행한다. 점검 문서의 나머지 "높음" 항목(D1·D2, F1)은 1~3단계에서 관련 코드를 고칠 때 함께 처리한다.

## 12. 구축 전에 확인할 것

- 회사 PostgreSQL 버전(`SELECT version();`)
- 기존 AWS 계정에 남은 자원과 Terraform 상태 버킷
- 알림을 받을 Discord 채널과 이메일 주소(저장소에 적지 않음)

## 참고 자료

- 점검 결과: `docs/ops/audit/2026-12-24-domain-and-infra-audit.md`
- [Vercel 함수 제한](https://vercel.com/docs/functions/limitations), [실행 지역](https://vercel.com/docs/functions/configuring-functions/region) — 업로드 한도와 기본 실행 지역
- [RDS for PostgreSQL 릴리스 일정](https://docs.aws.amazon.com/AmazonRDS/latest/PostgreSQLReleaseNotes/postgresql-release-calendar.html) — 버전 선택
- [AWS 공인 IPv4 요금](https://aws.amazon.com/blogs/aws/new-aws-public-ipv4-address-charge-public-ip-insights) — 시간당 0.005달러
- [t3.small 서울 요금](https://calculator.holori.com/aws/ec2/t3.small/ap-northeast-2), [db.t4g.micro 요금](https://sparecores.com/database/aws/db.t4g.micro) — 제3자 요금 자료
