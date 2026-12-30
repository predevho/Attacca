#!/usr/bin/env bash
# 새 버전을 쉬고 있는 자리(blue 또는 green)에 띄우고, 이상이 없으면 그쪽으로 바꾼다.
#
#   bash deploy/deploy.sh <커밋 SHA> <이미지 digest>
#
# 앱 서버에서 SSM 문서 attacca-deploy가 실행한다. 출력은 공개 저장소의 Actions 기록에 보일 수 있으므로
# 앱 로그나 설정값을 출력하지 않는다. 자세한 기록은 서버에서 `docker logs attacca-green-1`로 본다.
set -euo pipefail

REVISION=${1:?커밋 SHA가 필요하다}
DIGEST=${2:?이미지 digest가 필요하다}
IMAGE_REPOSITORY=${IMAGE_REPOSITORY:-ghcr.io/predevho/attacca-be}
CRON_FILE=${CRON_FILE:-/etc/cron.d/attacca-cert}
START_TIMEOUT=${START_TIMEOUT:-240}    # 새 버전이 켜질 때까지 기다리는 시간(초). DB 변경도 이때 실행된다
OBSERVE_SECONDS=${OBSERVE_SECONDS:-300} # 바꾼 뒤 지켜보는 시간(초)
MAX_ERRORS=${MAX_ERRORS:-10}           # 지켜보는 동안 5xx가 이만큼 나오면 되돌린다

cd "$(dirname "$0")/.."
# shellcheck source=deploy/common.sh
. deploy/common.sh

# DB를 읽는 공개 API들. 바꾸기 전에 모두 200이어야 한다.
SMOKE_PATHS=(
  "/api/v1/public/feed/posts"
  "/api/v1/public/performances"
  "/api/v1/public/recruitments"
  "/api/v1/public/profile-options"
)

REQUIRED_SETTINGS=(
  DB_URL DB_USERNAME DB_PASSWORD JWT_SECRET S3_BUCKET FILES_BASE_URL SITE_URL
  WS_ALLOWED_ORIGINS RABBITMQ_PASSWORD API_HOST CERTBOT_EMAIL
)

prepare_state() {
  umask 077
  mkdir -p "$STATE_DIR"/{nginx,tls,acme,letsencrypt}
  touch "$STATE_DIR/images.env"
  chmod 755 "$STATE_DIR"/{nginx,tls,acme}

  load_settings /attacca/app "$STATE_DIR/app.env" "${REQUIRED_SETTINGS[@]}"
  printf 'RABBITMQ_DEFAULT_USER=attacca\nRABBITMQ_DEFAULT_PASS=%s\n' \
    "$(setting "$STATE_DIR/app.env" RABBITMQ_PASSWORD)" > "$STATE_DIR/rabbitmq.env"

  # 인증서는 Nginx가 떠 있어야 받을 수 있고, Nginx는 인증서가 있어야 뜬다. 임시 인증서로 먼저 띄운다.
  if [ ! -s "$STATE_DIR/tls/fullchain.pem" ]; then
    openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 30 \
      -subj "/CN=attacca-temporary" \
      -keyout "$STATE_DIR/tls/privkey.pem" -out "$STATE_DIR/tls/fullchain.pem" 2>/dev/null
  fi
}

pull_image() {
  local image=$1 actual
  docker pull --quiet "$image" > /dev/null
  actual=$(docker image inspect -f '{{ index .Config.Labels "org.opencontainers.image.revision" }}' "$image")
  [ "$actual" = "$REVISION" ] || fail "이미지가 요청한 커밋으로 만든 것이 아니다."
}

# images.env의 BLUE_IMAGE 또는 GREEN_IMAGE를 바꾼다.
remember_image() {
  local key=${1^^}_IMAGE
  { grep -v "^$key=" "$STATE_DIR/images.env" || true; echo "$key=$2"; } > "$STATE_DIR/images.env.new"
  mv "$STATE_DIR/images.env.new" "$STATE_DIR/images.env"
}

health_of() {
  local container
  container=$(compose ps -q "$1")
  [ -n "$container" ] || { echo missing; return; }
  docker inspect -f '{{ .State.Health.Status }}' "$container"
}

wait_healthy() {
  local deadline=$((SECONDS + START_TIMEOUT)) status
  while [ "$SECONDS" -lt "$deadline" ]; do
    status=$(health_of "$1")
    [ "$status" = healthy ] && return 0
    [ "$status" = unhealthy ] && return 1
    # 켜지다 죽으면 Docker가 계속 다시 켠다. 기다려도 소용없다.
    [ "$(docker inspect -f '{{ .RestartCount }}' "$(compose ps -aq "$1")")" -gt 0 ] && return 1
    sleep 2
  done
  return 1
}

smoke_test() {
  local path
  for path in "${SMOKE_PATHS[@]}"; do
    if ! compose exec -T "$1" wget -qO /dev/null -T 10 "http://127.0.0.1:8080$path"; then
      echo "점검 실패: $path"
      return 1
    fi
  done
}

# 켜진 뒤로 답한 5xx의 수
error_count() {
  compose exec -T "$1" wget -qO - -T 10 http://127.0.0.1:9000/actuator/prometheus \
    | awk '/^http_server_requests_seconds_count\{.*status="5/ { sum += $NF } END { print int(sum) }'
}

# 처음 켤 때 nginx -t가 먼저 돌면 포트를 잠깐 차지해 본체가 켜지지 못한다. 본체가 포트를 잡은 뒤 적는 pid를 기다린다.
nginx_started() {
  local _
  for _ in $(seq 20); do
    compose exec -T nginx test -s /run/nginx.pid && return 0
    sleep 0.5
  done
  return 1
}

# 새 설정과 자리를 Nginx에 적용한다. 하나라도 잘못되면 파일까지 모두 이전으로 돌려, 재부팅해도 이전 버전이 뜨게 한다.
switch_to() {
  local live=$STATE_DIR/nginx previous=$STATE_DIR/nginx.previous
  rm -rf "$previous"
  cp -R "$live" "$previous"
  install -m 644 deploy/nginx/default.conf "$live/default.conf"
  # shellcheck disable=SC2016 # $backend는 Nginx의 변수다
  printf 'set $backend %s:8080;\n' "$1" > "$live/backend.inc"
  chmod 644 "$live/backend.inc"

  if compose up -d nginx && nginx_started && compose exec -T nginx nginx -t && compose exec -T nginx nginx -s reload; then
    return 0
  fi
  rm -f "${live:?}"/*
  cp "$previous"/* "$live"/ 2>/dev/null || true
  return 1
}

configured_color() {
  # shellcheck disable=SC2016 # $backend는 Nginx의 변수다
  sed -nE 's/^set \$backend (blue|green):8080;$/\1/p' "$STATE_DIR/nginx/backend.inc" 2>/dev/null || true
}

# 지금 회원이 쓰는 자리. 앞 배포가 도중에 끊겼으면 설정과 실제가 다를 수 있어 먼저 맞춘다.
settle_active() {
  local color other
  color=$(configured_color)
  [ -n "$color" ] || return 0
  if [ "$color" = blue ]; then other=green; else other=blue; fi
  if [ "$(health_of "$color")" != healthy ] && [ "$(health_of "$other")" = healthy ]; then
    color=$other
  fi
  switch_to "$color" >/dev/null 2>&1 || true
  configured_color
}

# 실제 회원과 같은 길(Nginx, HTTPS)로 새 버전에 닿는지 본다.
reachable_through_nginx() {
  local _
  for _ in $(seq 10); do
    curl -fsSk -o /dev/null --max-time 10 "https://127.0.0.1:${HTTPS_PORT:-443}${SMOKE_PATHS[0]}" && return 0
    sleep 1
  done
  return 1
}

observe() {
  local color=$1 deadline=$((SECONDS + OBSERVE_SECONDS)) misses=0 errors
  while [ "$SECONDS" -lt "$deadline" ]; do
    sleep "$((OBSERVE_SECONDS < 10 ? 1 : 10))"
    if [ "$(health_of "$color")" = healthy ] && errors=$(error_count "$color"); then
      misses=0
      if [ "$errors" -ge "$MAX_ERRORS" ]; then
        echo "서버 오류가 ${errors}건 나왔다."
        return 1
      fi
    else
      misses=$((misses + 1))
      if [ "$misses" -ge 3 ]; then
        echo "새 버전이 상태 확인에 답하지 않는다."
        return 1
      fi
    fi
  done
}

record() {
  echo "$(date -u +%FT%TZ) $REVISION $DIGEST $1" >> "$STATE_DIR/deployments.log"
}

roll_back() {
  local new=$1 old=$2
  record "failed"
  if [ -z "$old" ]; then
    fail "첫 배포라 되돌릴 버전이 없다. 새 버전을 켜 둔 채 멈춘다."
  fi
  # DB나 RabbitMQ가 멈추면 두 버전이 함께 나빠진다. 그때는 되돌려도 나아지지 않는다.
  if [ "$(health_of "$old")" != healthy ]; then
    fail "이전 버전($old)도 정상이 아니라 되돌리지 않았다. 함께 쓰는 DB, Redis, RabbitMQ를 확인한다."
  fi
  switch_to "$old" >/dev/null 2>&1 || fail "이전 버전($old)으로 되돌리지 못했다. 서버를 직접 확인한다."
  compose stop "$new" >/dev/null 2>&1
  fail "이전 버전($old)으로 되돌렸다."
}

main() {
  [[ $REVISION =~ ^[0-9a-f]{40}$ ]] || fail "커밋 SHA 형식이 아니다."
  [[ $DIGEST =~ ^sha256:[0-9a-f]{64}$ ]] || fail "이미지 digest 형식이 아니다."

  local image=$IMAGE_REPOSITORY@$DIGEST old new
  prepare_state
  pull_image "$image"
  old=$(settle_active)
  if [ "$old" = blue ]; then new=green; else new=blue; fi
  remember_image "$new" "$image"

  echo "${new}에 새 버전을 띄운다. 지금은 ${old:-아무것도 없음}."
  compose up -d --wait --wait-timeout 180 redis rabbitmq >/dev/null 2>&1 || fail "Redis나 RabbitMQ가 켜지지 않았다."
  compose up -d alloy >/dev/null 2>&1 || echo "경고: 지표 수집기를 켜지 못했다."
  compose up -d --no-deps --force-recreate "$new" >/dev/null 2>&1

  if ! wait_healthy "$new" || ! smoke_test "$new"; then
    record "not-started"
    compose stop "$new" >/dev/null 2>&1
    fail "새 버전이 정상으로 켜지지 않았다. 회원은 계속 이전 버전을 쓴다."
  fi

  switch_to "$new" >/dev/null 2>&1 || { compose stop "$new" >/dev/null 2>&1; fail "Nginx에 적용하지 못해 바꾸지 않았다. 설정을 확인한다."; }
  echo "${new}로 바꿨다. ${OBSERVE_SECONDS}초 동안 지켜본다."
  if ! reachable_through_nginx || ! observe "$new"; then
    roll_back "$new" "$old"
  fi

  if [ -n "$old" ]; then
    compose stop "$old" >/dev/null 2>&1
    echo "이전 버전($old)을 껐다."
  fi
  record "ok"
  # 켜져 있거나 꺼진 자리의 이미지는 남고, 그보다 오래된 것만 지운다.
  docker image prune -a -f --filter until=168h >/dev/null

  echo "17 4 * * * root STATE_DIR=$STATE_DIR bash $PWD/deploy/cert.sh >> /var/log/attacca-cert.log 2>&1" > "$CRON_FILE"
  bash deploy/cert.sh >/dev/null 2>&1 || echo "경고: 인증서를 받거나 갱신하지 못했다. DNS가 이 서버를 가리키는지 확인한다."
  echo "배포를 마쳤다."
}

main
