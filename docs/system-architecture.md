# Attacca 시스템 아키텍처

## 문서 목적

배포 경계와 요청 흐름을 설명하는 기준 문서다. README와 포트폴리오는 이 문서를 따른다.

> **상태 (2026-12-30)**: 코드와 설정은 만들었고 PC에서 시험했다. 실제 AWS에는 아직 만들지 않았다. 2026년 9월의 옛 운영 환경(MySQL, 단일 백엔드)은 내렸다. 운영을 시작하기 전에는 이 그림을 "운영 중"이라고 표현하지 않는다.

## 구성

```mermaid
flowchart TB
    subgraph Client[사용자 브라우저]
        UI["Next.js 화면"]
        Chat["STOMP 클라이언트"]
    end

    subgraph Vercel["Vercel (서울)"]
        BFF["Next.js BFF<br/>httpOnly cookie → Bearer"]
    end

    subgraph AWS["AWS 서울"]
        subgraph App["앱 서버 EC2 t3.small"]
            Proxy["Nginx<br/>TLS · blue/green 전환"]
            Blue["Spring Boot blue"]
            Green["Spring Boot green"]
            MQ["RabbitMQ<br/>채팅 전달"]
            Cache["Redis<br/>로그인 세션 · 접속 상태"]
            Alloy["Alloy<br/>지표 · 로그 수집"]
        end
        subgraph Mon["모니터링 서버 EC2 t3.micro"]
            Grafana["Prometheus · Loki · Grafana"]
        end
        RDS[("RDS PostgreSQL 17")]
        S3[("S3")]
        CDN["CloudFront"]
    end

    OAuth["Kakao OAuth2"]
    Notify["Discord · 이메일"]

    UI -->|"화면 · API"| BFF
    BFF -->|"HTTPS + Bearer"| Proxy
    BFF -->|"로그인"| OAuth
    Chat -->|"WSS /ws"| Proxy
    UI -->|"서명된 주소로 업로드"| S3
    CDN -->|"파일"| UI
    S3 --> CDN
    Proxy -->|"지금 버전"| Blue
    Proxy -.->|"배포 후 전환"| Green
    Blue & Green --> RDS & Cache & MQ & S3
    Alloy --> Grafana
    Grafana --> Notify
```

## 요청 흐름

1. **일반 API**: 브라우저는 Vercel의 BFF만 부른다. BFF가 httpOnly 쿠키의 access를 `Authorization: Bearer`로 바꿔 `api.attacca.site`로 보낸다. 백엔드는 요청마다 로그인 세션(Redis)과 회원(DB)을 확인한다.
2. **로그인**: access는 30분, refresh는 7일이고 재발급할 때마다 바뀐다. 로그인한 기기마다 세션이 하나씩 있다. 규칙은 `DOMAIN-COMMON-STATUTE.md` §4다.
3. **채팅**: 화면이 BFF에서 access를 받아 `wss://api.attacca.site/ws`에 직접 연결한다. 이 경로만 토큰을 브라우저 JavaScript에 내준다. 메시지는 REST로 저장하고, 저장된 메시지를 RabbitMQ가 참여자들에게 전달한다.
4. **파일**: 백엔드가 서명된 주소를 주면 브라우저가 S3에 직접 올린다. 백엔드가 크기와 형식을 확인한 파일만 CloudFront로 열린다.
5. **배포**: GitHub Actions가 이미지를 GHCR에 올리고 SSM으로 배포를 시킨다. 새 버전을 쉬는 자리에 띄워 확인한 뒤 Nginx를 바꾸고, 5분 안에 이상이 있으면 되돌린다.
6. **모니터링**: Alloy가 지표와 로그를 모니터링 서버로 보낸다. Grafana가 이상을 Discord와 이메일로 알린다.

## 한계

| 항목 | 내용 |
|---|---|
| 앱 서버 | 한 대다. 블루/그린은 배포 중의 중단만 막고 서버 장애는 막지 못한다 |
| RDS | 한 곳(단일 AZ)이다. 장애가 나면 백업에서 되살린다(7일 보관) |
| 채팅 연결 | 배포할 때 한 번 다시 이어진다. 놓친 메시지는 화면이 채운다 |
| 모니터링 | 이 서버까지 멈추는 경우는 외부 접속 확인 서비스가 알린다(아직 등록 전) |

## 참고

- 절차: `docs/DEPLOY.md`
- 결정 이유와 비용: `docs/superpowers/specs/2026-12-25-new-infrastructure-design.md`
- 옛 운영 환경: `docs/ops/2026-09-old-deployment.md`, `docs/ops/inventory/2026-09-21-production-state.md`. Figma 그림은 옛 구성을 그린 것이라 새로 그려야 한다.
