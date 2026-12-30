#!/usr/bin/env bash
# deploy.sh를 가짜 앱으로 끝까지 돌려 본다. CI가 실행한다.
#
# 이름이 attacca인 컨테이너를 만들고 80·443·5000 포트를 쓴다. 개발 PC에서는 deploy/test/in-docker.sh로 격리해 돌린다.
set -euo pipefail
cd "$(dirname "$0")/../.."

work=$(mktemp -d)
export STATE_DIR=$work/state CRON_FILE=$work/cron FAKE_PARAMETERS=$work/parameters.json
mkdir "$work/bin"
install -m 755 deploy/test/fake-aws.sh "$work/bin/aws"
export PATH=$work/bin:$PATH
export IMAGE_REPOSITORY=localhost:5000/attacca-be START_TIMEOUT=60 OBSERVE_SECONDS=20
export COMPOSE_OVERRIDE=deploy/test/compose.yml MONITORING_HOST=127.0.0.1
. deploy/common.sh

cleanup() {
  touch "$STATE_DIR/images.env" "$STATE_DIR/app.env" "$STATE_DIR/rabbitmq.env" 2>/dev/null || true
  compose down -v --timeout 1 >/dev/null 2>&1 || true
  docker rm -f attacca-test-registry >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT

docker run -d --name attacca-test-registry -p 5000:5000 registry:3 >/dev/null

jq -n '{Parameters: [
  {Name: "/attacca/app/secret/DB_PASSWORD", Value: "p$HOME=\u0027a\"b #c"},
  {Name: "/attacca/app/config/API_HOST", Value: "api.example.test"},
  {Name: "/attacca/app/secret/CERTBOT_EMAIL", Value: "admin@example.com"},
  {Name: "/attacca/app/secret/RABBITMQ_PASSWORD", Value: "test"},
  (("DB_URL","DB_USERNAME","JWT_SECRET","S3_BUCKET","FILES_BASE_URL","SITE_URL","WS_ALLOWED_ORIGINS")
    | {Name: "/attacca/app/secret/\(.)", Value: "x"})
]}' > "$FAKE_PARAMETERS"

revision() { printf '%040d' "$1"; }

# build <번호> <동작> → digest
build() {
  local tag=localhost:5000/attacca-be:$1
  docker build -q -t "$tag" --build-arg BEHAVIOR="$2" --build-arg VERSION="v$1" \
    --build-arg REVISION="$(revision "$1")" deploy/test >/dev/null
  docker push -q "$tag" >/dev/null
  docker image inspect -f '{{ index .RepoDigests 0 }}' "$tag" | cut -d@ -f2
}

step() { printf '\n== %s\n' "$*"; }
bad() {
  echo "시험 실패: $*" >&2
  compose ps -a >&2
  compose logs --tail 10 blue green nginx >&2
  exit 1
}

# deploy <번호> <동작> <기대: ok|fail>
deploy() {
  local digest result=ok
  digest=$(build "$1" "$2")
  bash deploy/deploy.sh "$(revision "$1")" "$digest" || result=fail
  [ "$result" = "$3" ] || bad "배포 결과가 $result 이다"
}

serving() {
  local actual
  actual=$(curl -fsSk https://127.0.0.1/api/v1/public/feed/posts)
  [ "$actual" = "$1" ] || bad "$1 이 답해야 하는데 $actual 이 답한다"
}

running() {
  local actual
  actual=$(compose ps --services --status running | grep -E '^(blue|green)$' | paste -sd' ')
  [ "$actual" = "$1" ] || bad "켜진 자리가 '$1'이어야 하는데 '$actual'이다"
}

step "첫 배포"
deploy 1 good ok; serving v1; running blue
[ "$(stat -c %a "$STATE_DIR/app.env")" = 600 ] || bad "설정 파일을 다른 사용자가 읽을 수 있다"
[ "$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1/api/x)" = 301 ] || bad "HTTPS로 보내지 않는다"
[ "$(curl -sk -o /dev/null -w '%{http_code}' https://127.0.0.1/actuator/prometheus)" = 404 ] || bad "지표가 밖에 열렸다"

step "다음 배포. 바꾸는 동안 요청이 하나도 실패하지 않는다"
(while [ ! -f "$work/stop" ]; do
  curl -fsSk -o /dev/null --max-time 5 https://127.0.0.1/api/v1/public/feed/posts || echo x >> "$work/failed"
  echo . >> "$work/requests"
  sleep 0.05
done) 2>/dev/null &
deploy 2 good ok
touch "$work/stop"; wait
serving v2; running green
echo "요청 $(wc -l < "$work/requests")건, 실패 $(cat "$work/failed" 2>/dev/null | wc -l)건"
[ ! -f "$work/failed" ] || bad "바꾸는 동안 실패한 요청이 있다"

step "켜지지 않는 버전";              deploy 3 crash fail;        serving v2; running green
step "상태 확인을 통과하지 못하는 버전"; deploy 4 unhealthy fail;    serving v2; running green
step "API가 고장 난 버전";             deploy 5 broken-api fail;   serving v2; running green
step "바꾼 뒤 오류를 내는 버전";        deploy 6 errors-later fail; serving v2; running green
step "바꾼 뒤 멈추는 버전"
OBSERVE_SECONDS=60 deploy 7 dies-later fail; serving v2; running green

step "바꾼 뒤 두 버전이 함께 나빠지면 되돌리지 않는다"
(until grep -q blue "$STATE_DIR/nginx/backend.inc"; do sleep 1; done
  compose exec -T green touch /tmp/sick) &
OBSERVE_SECONDS=60 deploy 8 dies-later fail; wait
serving v8; running "blue green"

step "그 뒤에도 배포할 수 있다";       deploy 9 good ok; serving v9; running green

step "Nginx 설정이 잘못된 커밋은 적용하지 않고, 재부팅해도 이전 설정으로 뜬다"
cp deploy/nginx/default.conf "$work/default.conf"
echo 'broken' >> deploy/nginx/default.conf
deploy 12 good fail; serving v9; running green
compose restart nginx >/dev/null 2>&1; sleep 2; serving v9
cp "$work/default.conf" deploy/nginx/default.conf

step "앞 배포가 도중에 끊겨 설정이 꺼진 자리를 가리켜도 바로잡고 배포한다"
sed -i 's/green/blue/' "$STATE_DIR/nginx/backend.inc"
deploy 13 good ok; serving v13; running blue
deploy 9 good ok; serving v9; running green

step "인증서를 받아 적용한다"
issuer() { echo | openssl s_client -connect 127.0.0.1:443 2>/dev/null | openssl x509 -noout -issuer; }
[[ $(issuer) == *attacca-temporary* ]] || bad "처음에는 임시 인증서여야 한다"
echo hi > "$STATE_DIR/acme/probe"; mkdir -p "$STATE_DIR/acme/.well-known/acme-challenge"
mv "$STATE_DIR/acme/probe" "$STATE_DIR/acme/.well-known/acme-challenge/"; chmod -R a+rX "$STATE_DIR/acme"
[ "$(curl -s http://127.0.0.1/.well-known/acme-challenge/probe)" = hi ] || bad "발급 기관이 확인할 파일을 열 수 없다"
compose up -d pebble >/dev/null 2>&1; sleep 3
printf 'server = https://pebble:14000/dir\nno-verify-ssl = true\n' > "$STATE_DIR/letsencrypt/cli.ini"
bash deploy/cert.sh >"$work/cert.log" 2>&1 || { cat "$work/cert.log"; bad "인증서를 받지 못했다"; }
for _ in $(seq 10); do [[ $(issuer) == *Pebble* ]] && break; sleep 1; done # 새 설정은 잠시 뒤 적용된다
[[ $(issuer) == *Pebble* ]] || bad "받은 인증서를 쓰지 않는다: $(issuer)"
before=$(sha256sum "$STATE_DIR/tls/fullchain.pem"); bash deploy/cert.sh >/dev/null 2>&1
[ "$before" = "$(sha256sum "$STATE_DIR/tls/fullchain.pem")" ] || bad "만료가 먼 인증서를 다시 받았다"
rm "$STATE_DIR/tls/applied"; [[ $(bash deploy/cert.sh 2>/dev/null) == *적용했다* ]] || bad "적용하지 못한 인증서를 다시 적용하지 않는다"
serving v9

step "커밋과 다른 이미지는 띄우지 않는다"
digest=$(build 10 good)
if bash deploy/deploy.sh "$(revision 11)" "$digest"; then bad "다른 커밋의 이미지를 받아들였다"; fi
serving v9

step "설정값이 빠지면 옛 설정을 그대로 두고 멈춘다"
before=$(sha256sum "$STATE_DIR/app.env")
jq '.Parameters |= map(select(.Name != "/attacca/app/secret/JWT_SECRET"))' "$FAKE_PARAMETERS" > "$work/p" && mv "$work/p" "$FAKE_PARAMETERS"
if bash deploy/deploy.sh "$(revision 10)" "$digest"; then bad "빠진 설정값을 알아채지 못했다"; fi
[ "$before" = "$(sha256sum "$STATE_DIR/app.env")" ] || bad "옛 설정이 바뀌었다"
serving v9; running green

printf '\n모두 통과\n'
