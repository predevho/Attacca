# shellcheck shell=bash
# 배포 스크립트들이 함께 쓰는 함수

STATE_DIR=${STATE_DIR:-/var/lib/attacca} # 배포가 지나도 남아야 하는 것: 설정값, 인증서, 지금 쓰는 자리
export STATE_DIR

fail() {
  echo "실패: $*" >&2
  exit 1
}

compose() {
  docker compose -f docker-compose.prod.yml ${COMPOSE_OVERRIDE:+-f "$COMPOSE_OVERRIDE"} \
    --env-file "$STATE_DIR/images.env" "$@"
}

# Parameter Store의 한 경로 아래 값을 모두 읽어 KEY=값 파일로 만든다. 하나라도 빠지면 옛 파일을 그대로 두고 멈춘다.
#   load_settings <경로> <파일> <반드시 있어야 하는 이름>...
load_settings() {
  local path=$1 file=$2 name
  shift 2
  (
    umask 077
    aws ssm get-parameters-by-path --path "$path" --recursive --with-decryption --output json \
      | jq -r '.Parameters[] | (.Name | split("/") | last) as $name
          | if (.Value | test("\n")) then error("\($name)에 줄바꿈이 있다") else "\($name)=\(.Value)" end' \
      > "$file.new"
  ) || fail "설정값을 읽지 못했다."
  for name in "$@"; do
    [ -n "$(setting "$file.new" "$name")" ] || { rm -f "$file.new"; fail "$path/$name 값이 없다."; }
  done
  mv "$file.new" "$file"
}

# 설정 파일에서 값 하나를 읽는다. 값 속의 = 와 $ 를 그대로 둔다.
setting() {
  sed -n "s/^$2=//p" "$1"
}
