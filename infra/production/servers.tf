data "aws_ssm_parameter" "ubuntu" {
  name = "/aws/service/canonical/ubuntu/server/24.04/stable/current/amd64/hvm/ebs-gp3/ami-id"
}

data "aws_caller_identity" "current" {}

locals {
  servers = {
    app = {
      type           = var.app_instance_type
      disk           = 30
      security_group = aws_security_group.app.id
      private_ip     = "10.20.0.10"
      key_name       = one(aws_key_pair.admin[*].key_name)
    }
    monitoring = {
      type           = "t3.micro"
      disk           = 20
      security_group = aws_security_group.monitoring.id
      private_ip     = local.monitoring_private_ip
      key_name       = null
    }
  }
}

resource "aws_key_pair" "admin" {
  count = length(var.admin_cidrs) > 0 ? 1 : 0

  key_name   = "attacca-admin"
  public_key = var.admin_ssh_public_key
}

resource "aws_instance" "server" {
  for_each = local.servers

  ami                    = data.aws_ssm_parameter.ubuntu.insecure_value
  instance_type          = each.value.type
  subnet_id              = aws_subnet.public.id
  private_ip             = each.value.private_ip
  vpc_security_group_ids = [each.value.security_group]
  iam_instance_profile   = aws_iam_instance_profile.server[each.key].name
  key_name               = each.value.key_name

  # 이미지를 받고 알림을 보내는 데 쓴다. 앱 서버는 아래 고정 IP로 바뀐다.
  associate_public_ip_address = true

  user_data = templatefile("${path.module}/server-init.sh", { repository_url = var.repository_url })

  root_block_device {
    volume_type = "gp3"
    volume_size = each.value.disk
    encrypted   = true
  }

  metadata_options {
    http_tokens                 = "required"
    http_put_response_hop_limit = 2 # 컨테이너 안에서 역할의 권한을 받는다
  }

  # 크레딧을 다 쓰면 추가 요금 대신 느려진다. 크레딧이 줄면 알림이 온다.
  credit_specification {
    cpu_credits = "standard"
  }

  tags = { Name = "attacca-${each.key}" }

  # 켜지자마자 프로그램을 내려받으므로 인터넷 길과 권한이 먼저 있어야 한다.
  depends_on = [
    aws_route_table_association.public,
    aws_vpc_security_group_egress_rule.app,
    aws_vpc_security_group_egress_rule.monitoring,
    aws_iam_role_policy_attachment.ssm,
  ]

  lifecycle {
    # 새 Ubuntu 이미지가 나오거나 초기화 스크립트를 고쳤다고 돌고 있는 서버를 다시 만들지 않는다.
    ignore_changes = [ami, user_data, associate_public_ip_address]
  }
}

resource "aws_eip" "app" {
  domain = "vpc"

  tags = { Name = "attacca-app" }

  lifecycle {
    prevent_destroy = true # DNS와 인증서가 이 주소를 가리킨다
  }
}

resource "aws_eip_association" "app" {
  allocation_id = aws_eip.app.id
  instance_id   = aws_instance.server["app"].id
}

# --- 권한 ---

resource "aws_iam_role" "server" {
  for_each = local.servers

  name                 = "attacca-server-${each.key}"
  permissions_boundary = "arn:aws:iam::${data.aws_caller_identity.current.account_id}:policy/attacca-server-boundary"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Action    = "sts:AssumeRole"
      Principal = { Service = "ec2.amazonaws.com" }
    }]
  })
}

resource "aws_iam_instance_profile" "server" {
  for_each = local.servers

  name = "attacca-server-${each.key}"
  role = aws_iam_role.server[each.key].name
}

resource "aws_iam_role_policy_attachment" "ssm" {
  for_each = local.servers

  role       = aws_iam_role.server[each.key].name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"

  # 이 정책은 모든 Parameter Store 값을 읽게 한다. 자기 것만 남기는 제한을 먼저 붙인다.
  depends_on = [aws_iam_role_policy.server]
}

data "aws_iam_policy_document" "server" {
  for_each = local.servers

  # 자기 것이 아닌 Parameter Store 값은 읽지 못하게 막는다.
  statement {
    effect        = "Deny"
    actions       = ["ssm:GetParameter", "ssm:GetParameters", "ssm:GetParametersByPath"]
    not_resources = [local.parameters[each.key], "${local.parameters[each.key]}/*"]
  }

  statement {
    actions   = ["ssm:GetParametersByPath"]
    resources = [local.parameters[each.key], "${local.parameters[each.key]}/*"]
  }

  dynamic "statement" {
    for_each = each.key == "app" ? [1] : []

    content {
      actions   = ["s3:GetObject", "s3:PutObject", "s3:DeleteObject"]
      resources = ["${aws_s3_bucket.files.arn}/incoming/*", "${aws_s3_bucket.files.arn}/files/*"]
    }
  }

  # 이 권한이 없으면 S3는 없는 파일에 404가 아니라 403으로 답해 아직 올리지 않은 것인지 알 수 없다.
  dynamic "statement" {
    for_each = each.key == "app" ? [1] : []

    content {
      actions   = ["s3:ListBucket"]
      resources = [aws_s3_bucket.files.arn]
    }
  }

  # Grafana가 RDS와 CPU 크레딧을 본다.
  dynamic "statement" {
    for_each = each.key == "monitoring" ? [1] : []

    content {
      actions = [
        "cloudwatch:GetMetricData", "cloudwatch:GetMetricStatistics", "cloudwatch:ListMetrics",
        "ec2:DescribeInstances", "ec2:DescribeRegions", "ec2:DescribeTags", "tag:GetResources",
      ]
      resources = ["*"]
    }
  }
}

resource "aws_iam_role_policy" "server" {
  for_each = local.servers

  name   = "server"
  role   = aws_iam_role.server[each.key].id
  policy = data.aws_iam_policy_document.server[each.key].json
}

locals {
  parameters = {
    for name in ["app", "monitoring"] :
    name => "arn:aws:ssm:${var.region}:${data.aws_caller_identity.current.account_id}:parameter/attacca/${name}"
  }
}
