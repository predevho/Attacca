# CONTEXT

현재 작업 수행에 필요한 최소 정보만 유지한다. 기능별 상세·작업 로그는 복제하지 않고 정본 문서를 참조한다.

---

## 현재 상태

* **시스템 아키텍처 정본**: `docs/system-architecture.md`. 새 구성(EC2 블루/그린, RabbitMQ, Redis, RDS PostgreSQL 17, S3+CloudFront, Vercel, 별도 모니터링 서버)의 코드와 설정을 만들었고 PC에서 시험했다. **실제 AWS에는 아직 만들지 않았고 배포한 적이 없다.** 옛 운영 환경은 내렸다.
* **다음 할 일**: `docs/DEPLOY.md`의 "처음 만들기"를 진행 중이다. 3단계(상태 버킷, GitHub 역할·환경·Secrets)까지 끝났다. 4단계(비밀값 6개)도 끝났고 첫 배포 전 QA를 마쳤다. 다음은 5단계로, `main`에 합치면 나오는 인프라 계획을 사용자가 승인하면 서버와 DB가 만들어진다(이때부터 비용 발생).
* **브랜치**: 작업 브랜치 → `develop` → `main`(운영). 규칙은 `CLAUDE.md`의 "브랜치"다.
* **인증 핵심**: 브라우저 인증 쿠키는 HttpOnly다. 기기별 `sid`와 교체되는 서명 refresh를 쓰고, 요청마다 세션과 회원을 확인한다(`DOMAIN-COMMON-STATUTE.md` §4). 일반 API는 Vercel BFF가 access cookie를 Bearer로 변환한다.
* **채팅·배포**: 채팅은 RabbitMQ가 전달하고 접속 상태는 Redis에 있어 백엔드를 여러 대 켤 수 있다. 배포 중에는 두 버전이 함께 뜨므로 DB 변경은 이전 버전에서도 동작해야 한다.
* **파일 저장**: 브라우저가 S3에 직접 올린다(`DOMAIN-COMMON-STATUTE.md` §7). 로컬과 테스트는 SeaweedFS를 쓴다.
* **폐기 기능**: 외부 반입(IMPORT)은 2026-09-26 제거했다. 재도입은 별도 설계와 사용자 승인 전까지 하지 않는다. 결정 근거는 `docs/superpowers/specs/2026-09-26-retire-external-import-design.md`.
* **문서 정본**: 운영 절차=`docs/DEPLOY.md`, 테이블 구조=`docs/ERD.md`, 원칙·규칙=`docs/ARCHITECTURE-CONSTITUTION.md`·`docs/ARCHITECTURE-STATUTE.md`, 진행 상태=`docs/TODO-*.md`, 운영 실측=`docs/ops/inventory/`.
* **외부 참고 자료**: 설계·계획·트러블슈팅 판단에 사용한 외부 URL과 적용 범위는 해당 문서의 `참고 자료`에 기록한다. 참고 자료가 없으면 없다고 명시한다.

## 작업 시 주의

* 배포·AWS 변경 전 `docs/DEPLOY.md`를 확인한다. 비밀값은 Parameter Store에서만 관리하며 저장소·이미지·Terraform 상태·Actions 로그에 넣지 않는다.
* 저장소가 공개다. 점검 문서(`docs/ops/audit/`)에 고치기 전의 취약점이 적혀 있으므로, 수정이 배포된 뒤에 올린다.
* FE/BE 로직의 구체적인 클래스·API 계약은 CONTEXT에 복사하지 말고 각 도메인 문서와 현재 코드를 확인한다.
* 작업 우선순위는 `TODO-DOING.md` → `TODO-READY.md` → `TODO-BACKLOG.md`를 따른다. CONTEXT는 작업 이력 저장소가 아니다.
