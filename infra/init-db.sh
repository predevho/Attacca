#!/usr/bin/env bash
# 앱이 쓸 DB와 계정을 만든다. RDS를 만든 뒤 첫 배포 전에 PC에서 한 번 실행한다. 다시 실행하면 비밀번호만 맞춘다.
#
#   AWS_PROFILE=<관리자 프로필> bash infra/init-db.sh
#
# 필요한 것: aws CLI와 Session Manager 플러그인, terraform, Docker.
# RDS는 인터넷에 열려 있지 않으므로 앱 서버를 거쳐 이 PC의 15432 포트로 잇는다.
# 관리자 비밀번호를 서버에 줄 필요가 없도록 서버가 아니라 PC에서 실행한다.
set -euo pipefail
export MSYS_NO_PATHCONV=1

# 윈도우용 aws와 jq는 줄 끝에 CR을 붙인다. 그대로 두면 비밀번호가 달라진다.
output() { terraform -chdir="$(dirname "$0")/production" output -raw "$1" | tr -d '\r'; }
aws_text() { aws "$@" --output text | tr -d '\r'; }

host=$(output database_address)
secret=$(output database_admin_secret_arn)
instance=$(aws_text ec2 describe-instances --query 'Reservations[0].Instances[0].InstanceId' \
  --filters Name=tag:Name,Values=attacca-app Name=instance-state-name,Values=running)

aws ssm start-session --target "$instance" \
  --document-name AWS-StartPortForwardingSessionToRemoteHost \
  --parameters "{\"host\":[\"$host\"],\"portNumber\":[\"5432\"],\"localPortNumber\":[\"15432\"]}" > /dev/null &
tunnel=$!
trap 'kill "$tunnel" 2>/dev/null || true' EXIT

# 비밀번호는 명령줄이 아니라 환경값으로 넘긴다. 명령줄은 이 PC의 다른 프로그램이 볼 수 있다.
credentials=$(aws_text secretsmanager get-secret-value --secret-id "$secret" --query SecretString)
PGPASSWORD=$(jq -r .password <<< "$credentials" | tr -d '\r')
PGUSER=$(jq -r .username <<< "$credentials" | tr -d '\r')
APP_PASSWORD=$(aws_text ssm get-parameter --name /attacca/app/secret/DB_PASSWORD --with-decryption \
  --query Parameter.Value)
export PGPASSWORD PGUSER APP_PASSWORD
export PGHOST=${INIT_DB_HOST:-host.docker.internal} PGPORT=15432 PGSSLMODE=require

psql_in_docker() {
  docker run --rm -i -e PGHOST -e PGPORT -e PGSSLMODE -e PGUSER -e PGPASSWORD -e APP_PASSWORD \
    postgres:17-alpine psql -v ON_ERROR_STOP=1 -q "$@"
}

for _ in $(seq 30); do
  psql_in_docker -d postgres -c 'select 1' >/dev/null 2>&1 && break
  sleep 1
done

psql_in_docker -d postgres <<'SQL'
\getenv app_password APP_PASSWORD
select 'create role attacca_app login' where not exists (select from pg_roles where rolname = 'attacca_app') \gexec
alter role attacca_app password :'app_password';
-- RDS의 관리자는 슈퍼유저가 아니라서, 남에게 소유권을 주려면 그 역할에 속해야 한다.
grant attacca_app to current_user;
select 'create database attacca owner attacca_app' where not exists (select from pg_database where datname = 'attacca') \gexec
revoke all on database attacca from public;
SQL
echo "attacca DB와 attacca_app 계정을 준비했다."
