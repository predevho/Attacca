# 배포

> **2026-12-31 앱을 처음 배포했다.** AWS, SSM, GitHub Actions, HTTPS는 실제로 확인했다. 모니터링에 지표와 로그가 들어오는 것도 확인했다. Discord와 메일은 아직 확인하지 않았다.
>
> 옛 운영 환경(MySQL, `.env.prod`)의 기록은 `docs/ops/2026-09-old-deployment.md`에 있다.

## 구성

| 역할 | 주소 | 어디서 도나 |
|---|---|---|
| 화면 | `https://attacca.site` | Vercel(서울) |
| API·채팅 | `https://api.attacca.site`, `wss://api.attacca.site/ws` | 앱 서버(EC2 `t3.small`) |
| 파일 | CloudFront가 준 주소 | S3 |
| DB | 밖에서 접속할 수 없음 | RDS PostgreSQL 17 |
| 모니터링 | 밖에서 접속할 수 없음 | 모니터링 서버(EC2 `t3.micro`) |

앱 서버에는 백엔드 자리가 둘(blue, green) 있다. 평소에는 하나만 켜져 있고, 배포할 때 다른 자리에 새 버전을 띄워 바꾼다. 두 서버 모두 SSH를 열지 않고 SSM으로 접속한다.

---

## 처음 만들기

순서를 지킨다. 뒤 단계가 앞 단계의 결과를 쓴다. 인프라 작업과 서버는 `main`의 코드를 쓰므로 먼저 `develop`을 `main`에 합쳐 두어야 한다. 합치면 Vercel은 새 화면을 바로 내보내지만, 백엔드가 켜질 때까지는 데이터를 불러오지 못한다.

### 1. PC 준비

aws CLI, Session Manager 플러그인, Terraform 1.15, Docker, `jq`가 필요하다. **5단계에서 요금이 시작되므로 그 전에 모두 설치한다.** 이 문서의 명령은 저장소의 맨 위 폴더에서 Git Bash(맥은 터미널)로 실행한다. 루트가 아닌 IAM 관리자로 `aws login --profile <관리자 프로필>`을 실행해 브라우저로 로그인한다. 액세스 키는 만들지 않는다. `aws sts get-caller-identity`로 계정이 맞는지 확인한다.

```bash
export AWS_PROFILE=<관리자 프로필>
export AWS_REGION=ap-northeast-2
export MSYS_NO_PATHCONV=1   # Git Bash가 /attacca/... 를 윈도우 경로로 바꾸지 않게 한다
```

예전 계정에 남은 자원(RDS, EC2, 탄력적 IP, 상태 버킷, GitHub OIDC 공급자)이 있는지 먼저 본다. 같은 이름의 자원이 있으면 아래 명령이 실패한다.

### 2. 상태 버킷과 GitHub 권한 만들기 (`infra/bootstrap`, 한 번)

```bash
terraform -chdir=infra/bootstrap init
terraform -chdir=infra/bootstrap apply \
  -var state_bucket_name=<비공개 버킷 이름> \
  -var files_bucket_name=<업로드 파일 버킷 이름> \
  -var github_repository=<아래에서 확인한 이름>
```

GitHub는 저장소 이름에 고유 번호를 붙여 AWS에 자신을 알린다(`소유자@번호/이름@번호`). 옛 형식으로 적으면 GitHub Actions가 AWS에 들어가지 못한다. 아래 명령의 결과에서 앞의 `repo:`를 뺀 값을 쓴다.

```bash
gh api repos/predevho/Attacca/actions/oidc/customization/sub --jq .sub_claim_prefix
```

버킷 이름은 전 세계에서 하나뿐이어야 한다. 끝나면 역할 주소 3개가 나온다. 이 폴더의 상태 파일(`terraform.tfstate`)은 PC에만 남는다. 커밋하지 말고 따로 보관한다.

### 3. GitHub 설정

1. Settings → Environments에서 `infra`와 `backend`를 만든다. **`infra`에는 반드시 승인자를 둔다.** 두지 않으면 인프라 변경이 확인 없이 적용된다. `backend`의 승인자는 배포가 안정되면 뺀다. 두 환경 모두 `main` 브랜치만 허용한다.
2. Secrets and variables → Actions에 값을 넣는다.

| 종류 | 이름 | 값 |
|---|---|---|
| Secret | `AWS_PLAN_ROLE_ARN`, `AWS_APPLY_ROLE_ARN`, `AWS_DEPLOY_ROLE_ARN` | 2단계에서 나온 주소 |
| Secret | `TF_STATE_BUCKET`, `FILES_BUCKET_NAME` | 2단계에서 정한 이름 |
| Secret | `DISCORD_DEPLOY_WEBHOOK_URL` | 배포 결과를 받을 Discord 웹훅. 없으면 알리지 않는다 |
| Secret | `ADMIN_CIDRS`, `ADMIN_SSH_PUBLIC_KEY` | SSH가 꼭 필요할 때만. `["1.2.3.4/32"]` 형식 |
| Variable | `INFRA_ENABLED` | `true`면 인프라 변경을 계획한다. 5단계에서 켠다 |
| Variable | `DEPLOY_ENABLED` | `true`면 배포한다. 8단계에서 켠다 |
| Variable | `APP_INSTANCE_TYPE` | 비우면 `t3.small` |

### 4. 비밀값 넣기

비밀값은 Parameter Store에만 둔다. 저장소, 이미지, GitHub, Terraform 상태에 넣지 않는다. 아래처럼 넣으면 값이 명령 기록에도 남지 않는다. 목록은 "설정값"에 있다. 맥의 기본 셸(zsh)에서는 `read`가 달라 실패하므로 먼저 `bash`를 실행한다.

```bash
put_secret() {
  local value; read -rsp "$1: " value || return; echo
  [ -n "$value" ] || { echo "값이 비어 있어 넣지 않았다."; return 1; }
  aws ssm put-parameter --name "$1" --type SecureString --overwrite --value="$value"
}
put_secret /attacca/app/secret/JWT_SECRET
```

### 5. AWS 자원 만들기

`INFRA_ENABLED`를 `true`로 바꾸고 Actions 탭에서 "인프라"를 실행한다. 계획이 나오면 내용을 확인하고 승인한다. 저장소가 공개라서 자세한 내용은 비공개 버킷에만 있다.

```bash
aws s3 cp s3://<상태 버킷>/plans/<실행 ID>/plan.txt -
```

실행 ID는 실행 화면의 주소 끝에 있는 긴 번호다. 화면 요약에도 `plans/…` 경로가 나온다.

적용이 끝나면 두 서버의 준비가 끝났는지 본다. 둘 다 `Success`여야 다음으로 간다. 5분이 지나도 아니면 서버에 접속해 `/var/log/cloud-init-output.log`를 보고, `sudo bash /var/lib/cloud/instance/user-data.txt`로 다시 실행한다.

```bash
id=$(aws ssm send-command --document-name AWS-RunShellScript --targets Key=tag:Project,Values=attacca \
  --parameters 'commands=["cloud-init status --wait; test -f /var/lib/attacca-ready"]' \
  --query Command.CommandId --output text | tr -d '\r')
sleep 30; aws ssm list-command-invocations --command-id "$id" --query 'CommandInvocations[].[InstanceId,Status]' --output text
```

### 6. DB 준비 (한 번)

앱 서버를 거쳐 RDS에 접속해 `attacca` DB와 앱 계정을 만든다. `DB_PASSWORD`를 먼저 넣어 두어야 한다.

```bash
cp infra/production/backend.hcl.example infra/production/backend.hcl   # 버킷 이름을 채운다
terraform -chdir=infra/production init -backend-config=backend.hcl
bash infra/init-db.sh
```

### 7. 도메인과 Vercel

1. 가비아에서 루트(`@`)의 A 레코드를 Vercel의 Domains 화면에 나오는 값으로 넣고, Vercel에서 `www`를 루트로 넘긴다(308). 채팅과 파일 올리기는 루트 주소만 허용한다.
1. 가비아에서 `api`의 A 레코드를 앱 서버 주소로 바꾼다. 주소는 `terraform -chdir=infra/production output app_ip`로 본다. **첫 배포 전에 해야** HTTPS 인증서를 받을 수 있다.
2. Vercel의 환경변수를 확인한다.

| 이름 | 값 |
|---|---|
| `BE_BASE_URL` | `https://api.attacca.site` |
| `NEXT_PUBLIC_BE_WS_URL` | `wss://api.attacca.site/ws`. 빌드할 때 들어가므로 바꾸면 다시 배포한다 |
| `BFF_SECRET` | 앱 서버의 `BFF_SECRET`과 같은 값 |
| `KAKAO_CLIENT_ID`, `KAKAO_REDIRECT_URI` | 카카오 로그인을 쓸 때 |

실행 지역은 `FE/vercel.json`이 서울로 정한다.

### 8. 첫 배포

1. `DEPLOY_ENABLED`를 `true`로 바꾸고 Actions 탭에서 CI를 실행한다. 이미지를 만들고 이어서 앱 서버에 배포한다.
2. "배포"를 `monitoring`으로 한 번 실행해 모니터링을 켠다. `revision`에는 방금 배포한 `main` 커밋의 전체 SHA를 넣는다(`git rev-parse origin/main`). 이후에는 관련 파일이 바뀔 때 자동으로 적용된다.
3. **이번에는 API 주소가 `/api/v1`로 바뀌어 화면과 백엔드가 서로 맞는 버전이어야 한다.** 백엔드 배포가 끝난 직후 Vercel에서 같은 커밋을 Production으로 올린다.
4. 아래 "배포 후 확인"을 한다.

첫 배포는 되돌릴 이전 버전이 없다. 실패하면 서버에서 원인을 본다.

### 9. 메일 켜기 (한 번)

하루 예산이 없는 옛 버전과 함께 떠 있으면 옛 버전이 예산을 넘겨 보낼 수 있다. 그래서 두 번에 나눠 배포한다.

1. 메일 서비스에서 도메인을 인증한다. `BFF_SECRET`을 Vercel과 Parameter Store에 같은 값으로 넣고, **화면을 먼저** 배포한다.
2. `MAIL_HOST` 없이 예산을 지원하는 버전을 앱 서버에 배포하고, 옛 컨테이너가 꺼질 때까지 기다린다.
3. `MAIL_*`를 넣고 같은 버전을 다시 배포한다.
4. 실제 메일로 코드 받기, 가입, 비밀번호 재설정까지 확인한다. **설정이 틀려도 배포와 코드 요청은 성공으로 보인다.**
5. 메일 알림 규칙을 배포한다.

되돌릴 때도 예산을 지원하는 버전까지만 되돌린다. 이전 커밋을 배포해도 설정값은 되돌아가지 않으므로, 메일이 문제면 `MAIL_HOST`를 지우고 다시 배포한다.

### 10. 외부 접속 확인

모니터링 서버까지 멈추면 스스로 알릴 수 없다. UptimeRobot 같은 외부 서비스 하나에 `https://api.attacca.site/api/v1/public/profile-options`와 `https://attacca.site`를 등록한다.

---

## 설정값

앱 서버는 배포할 때마다 Parameter Store를 읽는다. **값을 바꾸면 다시 배포해야 적용된다.** Terraform이 넣는 값(`/attacca/*/config/*`: DB 주소, 버킷, 도메인)은 손으로 바꾸지 않는다.

### `/attacca/app/secret/`

| 이름 | 필수 | 설명 |
|---|---|---|
| `DB_PASSWORD` | O | 앱 계정의 비밀번호. 바꾸면 `infra/init-db.sh`를 다시 실행하고 바로 배포한다 |
| `JWT_SECRET` | O | 32바이트 이상 무작위 값(`openssl rand -base64 48`). 바꾸면 모두 로그아웃된다 |
| `RABBITMQ_PASSWORD` | O | 무작위 값. RabbitMQ를 처음 켤 때만 쓰이므로, 나중에 바꾸려면 RabbitMQ 안의 비밀번호도 바꿔야 한다 |
| `CERTBOT_EMAIL` | O | 인증서 발급 계정의 이메일 |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_AUTH` | | 메일 서버. `MAIL_AUTH`는 `true`로 둔다. **없으면 자체 가입과 비밀번호 재설정이 503이다.** Resend: 호스트 `smtp.resend.com`, 포트 `587`, 사용자 `resend`, 비밀번호는 API 키 |
| `BFF_SECRET` | | 화면 서버가 알려 준 사용자 IP를 믿게 하는 무작위 값. Vercel의 `BFF_SECRET`과 같아야 한다. 다르거나 없으면 화면으로 들어온 사람 모두가 메일 코드의 IP별 한도 하나를 나눠 쓴다 |
| `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET` | | 카카오 로그인 |
| `REPORT_DISCORD_WEBHOOK_URL` | | 신고가 들어오면 알릴 곳 |
| `ADMIN_LOGIN_IDS` | | 켜질 때 관리자로 올릴 로그인 ID(쉼표로 구분) |

### `/attacca/monitoring/secret/`

| 이름 | 필수 | 설명 |
|---|---|---|
| `GF_SECURITY_ADMIN_PASSWORD` | O | Grafana 관리자 비밀번호 |
| `DISCORD_WEBHOOK_URL` | O | 장애 알림을 받을 곳 |
| `ALERT_EMAIL` | | 급한 알림을 받을 주소. 없으면 Discord로만 보낸다 |
| `GF_SMTP_ENABLED`, `GF_SMTP_HOST`, `GF_SMTP_USER`, `GF_SMTP_PASSWORD`, `GF_SMTP_FROM_ADDRESS` | | 메일을 보낼 서버. `GF_SMTP_ENABLED`는 `true`, 호스트는 `주소:포트` |

웹훅 주소를 아는 사람은 누구나 그 채널에 글을 쓸 수 있으므로 비밀값으로 다룬다.

---

## 배포할 때 일어나는 일

`develop`의 변경을 PR로 `main`에 합치면 시험 → 이미지 만들기 → 승인 → 배포 순서로 진행한다. 앱 서버에서는 `deploy/deploy.sh`가 다음을 한다.

1. 설정값을 읽고, 이미지가 요청한 커밋으로 만든 것인지 확인한다.
2. 쉬는 자리에 새 버전을 띄운다. DB 변경도 이때 실행된다.
3. 상태 확인과 공개 API 4개가 정상이면 Nginx를 새 자리로 바꾼다.
4. 5분 동안 지켜본다. 서버 오류가 10건 이상이거나 응답이 없으면 **이전 버전으로 되돌린다.**
5. 이상이 없으면 이전 버전을 끈다. 채팅은 이때 한 번 다시 이어지고, 화면이 놓친 메시지를 채운다.

지켜야 할 것

- **DB 변경은 이전 버전에서도 동작해야 한다.** 되돌려도 DB는 되돌아가지 않는다. 컬럼 삭제와 이름 변경은 여러 배포로 나눈다.
- API가 바뀌면 백엔드를 먼저 배포하고 이전 화면도 동작하게 한다. Vercel은 따로 배포된다.
- 블루/그린은 배포 중의 중단만 막는다. EC2나 RDS가 멈추면 서비스도 멈춘다.

## 되돌리기

- **백엔드**: Actions → "배포" → `app`과 되돌릴 커밋의 전체 SHA(40자)를 넣는다. 이미지는 최근 10개만 남는다.
- **화면**: Vercel에서 이전 배포를 Promote한다.

## 배포 후 확인

- [ ] 홈, 공연, 구인이 로그인하지 않아도 열린다. 피드는 로그인 화면으로 넘어간다(`DOMAIN-FEED-STATUTE.md` §12)
- [ ] 가입(메일 코드) → 로그인 → 새로고침해도 로그인이 유지된다
- [ ] 카카오 로그인
- [ ] 사진과 10MB에 가까운 파일을 올리고, 새로고침해도 보인다
- [ ] 두 계정으로 채팅을 주고받는다
- [ ] `https://api.attacca.site/actuator/health`가 밖에서 열리지 않는다
- [ ] Grafana에 지표와 로그가 들어온다. 백엔드를 잠시 꺼 Discord와 메일을 받는지 본다
- [ ] Actions에서 "인프라"를 다시 실행하면 변경이 0건이다

---

## 운영

```bash
# 서버 번호 확인
terraform -chdir=infra/production output instance_ids

# 서버 접속
aws ssm start-session --target <서버 번호>

# Grafana 열기: 실행해 둔 채로 http://localhost:3000 (사용자 admin)
aws ssm start-session --target <모니터링 서버 번호> \
  --document-name AWS-StartPortForwardingSession \
  --parameters '{"portNumber":["3000"],"localPortNumber":["3000"]}'
```

로컬에서 화면을 3000번에 켜 두었으면 `localPortNumber`를 바꾼다.

앱 서버 안에서 (`sudo -i` 후)

```bash
docker ps                                  # 지금 켜진 자리: attacca-blue-1 또는 attacca-green-1
docker logs --tail 200 attacca-blue-1      # 앱 기록. 지난 14일은 Grafana에서 본다
cat /var/lib/attacca/deployments.log       # 배포 이력
cat /var/log/attacca-cert.log              # 인증서 갱신 기록(매일 새벽 4시 17분에 확인)
```

상태(설정값, 인증서, 지금 쓰는 자리)는 `/var/lib/attacca`에 있다. 저장소(`/opt/attacca`)를 손으로 고치면 다음 배포가 덮어쓴다.

### 서버 크기를 올릴 때

메모리 80% 이상이 15분 이어지거나, 스왑이 계속 늘거나, 배포 중에 메모리가 모자라면 `APP_INSTANCE_TYPE`을 `t3.medium`으로 바꾸고 "인프라"를 실행한다. 서버가 몇 분 멈춘다.

2026-12-30에 메모리를 1.9GB로 제한한 PC의 컨테이너에서 동시 사용자 40명으로 재 보니, 배포 중 두 버전이 함께 떠 있을 때 약 1.3GB와 스왑 250MB를 썼다. 실제 `t3.small`에서 다시 확인한다.

---

## 시험

```bash
bash deploy/test/in-docker.sh   # 배포 스크립트. 이 PC의 컨테이너를 건드리지 않게 격리된 Docker 안에서 돈다

docker run --rm -v "$PWD/infra:/w" -w /w/production hashicorp/terraform:1.15 init -backend=false
docker run --rm -v "$PWD/infra:/w" -w /w/production hashicorp/terraform:1.15 test
```

배포 시험은 정상 배포, 켜지다 죽음, 상태 확인 실패, API 실패, 바꾼 뒤 오류, 바꾼 뒤 죽음, 잘못된 Nginx 설정, 중단된 배포, 인증서 발급을 확인한다. 모두 CI에서도 돈다.
