#!/usr/bin/env bash
# 개발 PC에서 run.sh를 격리된 Docker 안에서 돌린다. PC의 컨테이너와 포트를 건드리지 않는다.
set -euo pipefail
export MSYS_NO_PATHCONV=1
root=$(cd "$(dirname "$0")/../.." && { pwd -W 2>/dev/null || pwd; })
name=attacca-deploy-test
docker rm -f "$name" >/dev/null 2>&1 || true
docker run -d --privileged --name "$name" -v "$root:/source:ro" -v attacca-deploy-test:/var/lib/docker docker:29-dind >/dev/null
trap 'docker rm -f "$name" >/dev/null' EXIT
until docker exec "$name" docker info >/dev/null 2>&1; do sleep 1; done
# 이미지를 다시 받지 않으려고 저장 공간을 남겨 쓴다. 앞 시험이 남긴 컨테이너는 되살아나 자리를 차지하므로 치운다.
docker exec "$name" sh -c 'docker ps -aq | xargs -r docker rm -f; docker network prune -f; docker volume prune -af; rm -rf /work' >/dev/null
docker exec "$name" apk add -q bash jq curl openssl coreutils
# 저장소는 읽기만 하고 필요한 것만 옮긴다. Windows에서 받은 줄바꿈도 고친다.
docker exec "$name" sh -c 'mkdir /work && cd /source && cp -r docker-compose.prod.yml deploy /work \
  && find /work -type f -exec sed -i "s/\r$//" {} +'
docker exec -w /work "$name" bash "${1:-deploy/test/run.sh}"
