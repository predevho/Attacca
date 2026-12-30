#!/bin/bash
# 서버가 처음 켜질 때 한 번 실행된다. 기록: /var/log/cloud-init-output.log
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive

if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

apt-get update
apt-get install -y docker.io docker-compose-v2 git jq
snap install aws-cli --classic
systemctl enable --now docker

git clone ${repository_url} /opt/attacca

touch /var/lib/attacca-ready
