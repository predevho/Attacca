# GitHub Actions가 장기 키 없이 임시 권한을 받는 세 역할.
#   plan   : 읽기만. main 브랜치에서만.
#   apply  : 인프라 변경. 승인이 필요한 GitHub Environment "infra"에서만.
#   deploy : 앱 배포 명령만. GitHub Environment "backend"에서만.
# 포크에서 온 PR은 sub가 달라 어느 역할도 받지 못한다.

locals {
  account_id = data.aws_caller_identity.current.account_id

  # 사용자가 직접 넣는 비밀값. Terraform이 넣는 공개 설정은 /attacca/*/config/* 에 있다.
  secret_parameters = "arn:aws:ssm:${var.region}:${local.account_id}:parameter/attacca/*/secret/*"

  github_roles = {
    plan   = "ref:refs/heads/main"
    apply  = "environment:infra"
    deploy = "environment:backend"
  }
}

resource "aws_iam_openid_connect_provider" "github" {
  url            = "https://token.actions.githubusercontent.com"
  client_id_list = ["sts.amazonaws.com"]
}

data "aws_iam_policy_document" "github_trust" {
  for_each = local.github_roles

  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [aws_iam_openid_connect_provider.github.arn]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["repo:${var.github_repository}:${each.value}"]
    }
  }
}

resource "aws_iam_role" "github" {
  for_each = local.github_roles

  name                 = "attacca-github-${each.key}"
  assume_role_policy   = data.aws_iam_policy_document.github_trust[each.key].json
  max_session_duration = 3600
}

# --- plan ---

resource "aws_iam_role_policy_attachment" "plan_read" {
  role       = aws_iam_role.github["plan"].name
  policy_arn = "arn:aws:iam::aws:policy/ReadOnlyAccess"
}

data "aws_iam_policy_document" "plan" {
  # ReadOnlyAccess에는 파일 내용과 비밀값 읽기도 들어 있다. plan에는 필요 없으므로 막는다.
  statement {
    effect = "Deny"
    actions = [
      "secretsmanager:GetSecretValue",
      "ssm:GetParametersByPath", # 위쪽 경로로 부르면 그 아래의 비밀값까지 준다
      "ssm:GetParameterHistory",
      "ssm:GetCommandInvocation",
      "logs:GetLogEvents",
      "logs:FilterLogEvents",
    ]
    resources = ["*"]
  }

  statement {
    effect    = "Deny"
    actions   = ["ssm:GetParameter", "ssm:GetParameters"]
    resources = [local.secret_parameters]
  }

  statement {
    effect    = "Deny"
    actions   = ["s3:GetObject", "s3:GetObjectVersion"]
    resources = ["arn:aws:s3:::${var.files_bucket_name}/*"]
  }

  statement {
    actions   = ["s3:PutObject"]
    resources = ["${aws_s3_bucket.state.arn}/plans/*"]
  }
}

resource "aws_iam_role_policy" "plan" {
  name   = "plan"
  role   = aws_iam_role.github["plan"].id
  policy = data.aws_iam_policy_document.plan.json
}

# --- apply ---

# 서버 두 대의 역할이 가질 수 있는 최대 권한
data "aws_iam_policy_document" "server_boundary" {
  statement {
    actions = [
      "ssm:Get*", "ssm:List*", "ssm:Describe*", "ssm:Put*", "ssm:Update*", "ssmmessages:*", "ec2messages:*", "cloudwatch:Get*", "cloudwatch:List*",
      "ec2:Describe*", "tag:GetResources",
    ]
    resources = ["*"]
  }

  statement {
    actions   = ["s3:GetObject", "s3:PutObject", "s3:DeleteObject", "s3:ListBucket"]
    resources = ["arn:aws:s3:::${var.files_bucket_name}", "arn:aws:s3:::${var.files_bucket_name}/*"]
  }
}

resource "aws_iam_policy" "server_boundary" {
  name   = "attacca-server-boundary"
  policy = data.aws_iam_policy_document.server_boundary.json
}

resource "aws_iam_role_policy_attachment" "apply_power" {
  role       = aws_iam_role.github["apply"].name
  policy_arn = "arn:aws:iam::aws:policy/PowerUserAccess"
}

data "aws_iam_policy_document" "apply" {
  # PowerUserAccess에는 IAM 변경이 없다. 서버 두 대의 역할만 만들 수 있게 한다.
  statement {
    actions = [
      "iam:GetRole", "iam:DeleteRole", "iam:TagRole", "iam:UntagRole", "iam:UpdateRole",
      "iam:UpdateAssumeRolePolicy", "iam:ListRolePolicies", "iam:ListAttachedRolePolicies",
      "iam:ListInstanceProfilesForRole", "iam:GetRolePolicy", "iam:DeleteRolePolicy",
    ]
    resources = ["arn:aws:iam::${local.account_id}:role/attacca-server-*"]
  }

  # 새 역할에는 반드시 아래 한도를 붙여야 하고 뗄 수 없다. 이 역할로 더 큰 권한을 만들어 내지 못한다.
  statement {
    actions   = ["iam:CreateRole", "iam:PutRolePolicy"]
    resources = ["arn:aws:iam::${local.account_id}:role/attacca-server-*"]

    condition {
      test     = "StringEquals"
      variable = "iam:PermissionsBoundary"
      values   = [aws_iam_policy.server_boundary.arn]
    }
  }

  statement {
    actions   = ["iam:AttachRolePolicy", "iam:DetachRolePolicy"]
    resources = ["arn:aws:iam::${local.account_id}:role/attacca-server-*"]

    condition {
      test     = "ArnEquals"
      variable = "iam:PolicyARN"
      values   = ["arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"]
    }
  }

  statement {
    actions   = ["iam:PassRole"]
    resources = ["arn:aws:iam::${local.account_id}:role/attacca-server-*"]

    condition {
      test     = "StringEquals"
      variable = "iam:PassedToService"
      values   = ["ec2.amazonaws.com"]
    }
  }

  statement {
    actions = [
      "iam:GetInstanceProfile", "iam:CreateInstanceProfile", "iam:DeleteInstanceProfile",
      "iam:TagInstanceProfile", "iam:UntagInstanceProfile",
      "iam:AddRoleToInstanceProfile", "iam:RemoveRoleFromInstanceProfile",
    ]
    resources = ["arn:aws:iam::${local.account_id}:instance-profile/attacca-server-*"]
  }

  # RDS가 처음 만들 때 필요한 서비스 역할
  statement {
    actions   = ["iam:CreateServiceLinkedRole"]
    resources = ["arn:aws:iam::${local.account_id}:role/aws-service-role/rds.amazonaws.com/*"]
  }

  # 인프라를 만드는 데는 비밀값과 회원 파일을 읽을 일이 없다.
  statement {
    effect    = "Deny"
    actions   = ["ssm:GetParameter", "ssm:GetParameters"]
    resources = [local.secret_parameters]
  }

  statement {
    effect    = "Deny"
    actions   = ["secretsmanager:GetSecretValue", "ssm:GetParametersByPath", "ssm:GetParameterHistory"]
    resources = ["*"]
  }

  statement {
    effect    = "Deny"
    actions   = ["s3:GetObject", "s3:GetObjectVersion"]
    resources = ["arn:aws:s3:::${var.files_bucket_name}/*"]
  }
}

resource "aws_iam_role_policy" "apply" {
  name   = "apply"
  role   = aws_iam_role.github["apply"].id
  policy = data.aws_iam_policy_document.apply.json
}

# --- deploy ---

data "aws_iam_policy_document" "deploy" {
  statement {
    actions = ["ssm:SendCommand"]
    resources = [
      "arn:aws:ssm:${var.region}:${local.account_id}:document/attacca-deploy",
      "arn:aws:ssm:${var.region}:${local.account_id}:document/attacca-monitoring",
    ]
  }

  statement {
    actions   = ["ssm:SendCommand"]
    resources = ["arn:aws:ec2:${var.region}:${local.account_id}:instance/*"]

    condition {
      test     = "StringEquals"
      variable = "ssm:resourceTag/Project"
      values   = ["attacca"]
    }
  }

  # 보낸 명령의 결과를 확인한다. 이 두 동작은 대상을 좁힐 수 없다.
  statement {
    actions   = ["ssm:GetCommandInvocation", "ssm:ListCommandInvocations"]
    resources = ["*"]
  }
}

resource "aws_iam_role_policy" "deploy" {
  name   = "deploy"
  role   = aws_iam_role.github["deploy"].id
  policy = data.aws_iam_policy_document.deploy.json
}
