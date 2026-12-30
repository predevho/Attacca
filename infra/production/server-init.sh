#!/bin/bash
# 서버가 처음 켜질 때 한 번 실행된다. 기록: /var/log/cloud-init-output.log
# 중간에 실패했으면 서버에서 다시 실행해도 된다: sudo bash /var/lib/cloud/instance/user-data.txt
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive

if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

# 앱 서버는 켜지는 도중 공인 IP가 고정 IP로 바뀌어 연결이 한 번 끊긴다.
retry() {
  local _
  for _ in $(seq 10); do
    "$@" && return 0
    sleep 15
  done
  return 1
}

retry apt-get update
retry apt-get install -y docker.io docker-compose-v2 git jq
retry snap install aws-cli --classic
systemctl enable --now docker

clone() {
  rm -rf /opt/attacca
  git clone ${repository_url} /opt/attacca
}
[ -d /opt/attacca/.git ] || retry clone

touch /var/lib/attacca-ready
