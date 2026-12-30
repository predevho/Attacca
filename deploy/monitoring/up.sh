#!/usr/bin/env bash
# 모니터링 서버를 켜거나 새 설정을 적용한다. SSM 문서 attacca-monitoring이 실행한다.
set -euo pipefail

cd "$(dirname "$0")/../.."
# shellcheck source=deploy/common.sh
. deploy/common.sh

umask 077
mkdir -p "$STATE_DIR/targets"
chmod 755 "$STATE_DIR/targets"
settings=$STATE_DIR/monitoring.env
load_settings /attacca/monitoring "$settings" GF_SECURITY_ADMIN_PASSWORD DISCORD_WEBHOOK_URL APP_INSTANCE_ID API_HOST

# 메일은 나중에 넣어도 된다. 받을 주소가 없으면 Grafana가 켜지지 않으므로 빈자리를 채운다.
if [ -z "$(setting "$settings" ALERT_EMAIL)" ]; then
  echo "경고: ALERT_EMAIL이 없어 이메일 알림을 보내지 않는다."
  sed -i '/^ALERT_EMAIL=/d' "$settings"
  echo "ALERT_EMAIL=nobody@example.invalid" >> "$settings"
fi

jq -n --arg host "$(setting "$settings" API_HOST)" \
  '[{targets: ["https://\($host)/api/v1/public/profile-options"]}]' > "$STATE_DIR/targets/public.json"
chmod 644 "$STATE_DIR/targets/public.json"

monitoring() {
  docker compose -f deploy/monitoring/docker-compose.yml "$@"
}

monitoring pull --quiet >/dev/null 2>&1
# 파일 내용만 바뀌면 compose는 모르므로 항상 다시 만든다. 1분쯤 비지만 Alloy가 그동안의 지표를 모아 두었다가 보낸다.
monitoring up -d --force-recreate --remove-orphans >/dev/null 2>&1

for _ in $(seq 90); do
  if curl -fsS -o /dev/null http://127.0.0.1:3000/api/health 2>/dev/null \
    && curl -fsS -o /dev/null http://127.0.0.1:9090/-/ready 2>/dev/null \
    && curl -fsS -o /dev/null http://127.0.0.1:3100/ready 2>/dev/null; then
    echo "모니터링을 켰다."
    exit 0
  fi
  sleep 2
done
fail "모니터링이 켜지지 않았다. 서버에서 docker logs로 확인한다."
