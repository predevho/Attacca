# GitHub Actions가 부를 수 있는 명령. 커밋 번호와 이미지 digest만 받으므로 다른 명령을 끼워 넣을 수 없다.

locals {
  commit = {
    type           = "String"
    description    = "Commit SHA on main"
    allowedPattern = "^[0-9a-f]{40}$"
  }

  deploy_documents = {
    attacca-deploy = {
      command = "bash deploy/deploy.sh '{{ revision }}' '{{ digest }}'"
      parameters = {
        revision = local.commit
        digest = {
          type           = "String"
          description    = "Image digest built from the commit"
          allowedPattern = "^sha256:[0-9a-f]{64}$"
        }
      }
    }
    attacca-monitoring = {
      command    = "bash deploy/monitoring/up.sh"
      parameters = { revision = local.commit }
    }
  }
}

resource "aws_ssm_document" "deploy" {
  for_each = local.deploy_documents

  name            = each.key
  document_type   = "Command"
  document_format = "JSON"

  content = jsonencode({
    schemaVersion = "2.2"
    description   = "Check out a commit of main and run ${split(" ", each.value.command)[1]}"
    parameters    = each.value.parameters
    mainSteps = [{
      action = "aws:runShellScript"
      name   = "run"
      inputs = {
        timeoutSeconds = "1800"
        runCommand = [
          "#!/bin/bash",
          "set -euo pipefail",
          # SSM은 로그인하지 않은 환경에서 실행한다. snap으로 설치한 aws가 기본 PATH에 없다.
          "export HOME=/root PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/snap/bin AWS_DEFAULT_REGION=${var.region}",
          "test -f /var/lib/attacca-ready || { echo '서버 준비가 끝나지 않았다.' >&2; exit 1; }",
          "exec 9>/var/lock/attacca-deploy",
          "flock -n 9 || { echo '다른 배포가 진행 중이다.' >&2; exit 1; }",
          "cd /opt/attacca",
          "git fetch --quiet origin main",
          "git merge-base --is-ancestor '{{ revision }}' origin/main || { echo 'main에 없는 커밋이다.' >&2; exit 1; }",
          "git checkout --quiet --detach --force '{{ revision }}'",
          each.value.command,
        ]
      }
    }]
  })
}
