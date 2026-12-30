#!/usr/bin/env bash
# HTTPS 인증서를 받거나 갱신한다. 배포할 때와 매일 새벽에 실행된다. 만료가 멀면 아무 일도 하지 않는다.
set -euo pipefail

cd "$(dirname "$0")/.."
# shellcheck source=deploy/common.sh
. deploy/common.sh

host=$(setting "$STATE_DIR/app.env" API_HOST)
live=$STATE_DIR/letsencrypt/live/$host

compose run --rm certbot certonly --webroot -w /var/www/acme -d "$host" \
  --email "$(setting "$STATE_DIR/app.env" CERTBOT_EMAIL)" \
  --agree-tos --no-eff-email --non-interactive --keep-until-expiring

# 적용까지 끝난 인증서만 기록한다. 도중에 실패하면 다음 날 다시 한다.
applied=$STATE_DIR/tls/applied
fingerprint=$(sha256sum < "$live/fullchain.pem")
if [ "$(cat "$applied" 2>/dev/null)" != "$fingerprint" ]; then
  # 인증서와 키가 어긋난 채로 Nginx가 읽지 않게 둘 다 준비한 뒤 바꾼다. 읽는 것은 reload할 때뿐이다.
  install -m 644 "$live/fullchain.pem" "$STATE_DIR/tls/fullchain.pem"
  install -m 600 "$live/privkey.pem" "$STATE_DIR/tls/privkey.pem"
  compose exec -T nginx nginx -t
  compose exec -T nginx nginx -s reload
  echo "$fingerprint" > "$applied"
  echo "새 인증서를 적용했다."
fi
