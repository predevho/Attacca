data "aws_availability_zones" "available" {
  state = "available"

  # 로컬 존은 뺀다.
  filter {
    name   = "opt-in-status"
    values = ["opt-in-not-required"]
  }
}

locals {
  # t3와 t4g가 모두 있는 서울의 a, c 구역
  zones = [
    for zone in data.aws_availability_zones.available.names : zone
    if contains(["${var.region}a", "${var.region}c"], zone)
  ]

  # 앱 서버가 지표와 로그를 보내는 주소. 서버를 다시 만들어도 바뀌지 않게 고정한다.
  monitoring_private_ip = "10.20.0.20"
}

resource "aws_vpc" "main" {
  cidr_block           = "10.20.0.0/16"
  enable_dns_hostnames = true

  tags = { Name = "attacca" }
}

resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id

  tags = { Name = "attacca" }
}

# 서버 두 대. NAT Gateway는 이 규모에 비싸서 쓰지 않고, 공인 IP로 이미지를 받는다.
resource "aws_subnet" "public" {
  vpc_id            = aws_vpc.main.id
  availability_zone = local.zones[0]
  cidr_block        = "10.20.0.0/24"

  tags = { Name = "attacca-public" }
}

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }

  tags = { Name = "attacca-public" }
}

resource "aws_route_table_association" "public" {
  subnet_id      = aws_subnet.public.id
  route_table_id = aws_route_table.public.id
}

# DB. 인터넷으로 나가는 길이 없다. RDS는 구역이 다른 서브넷 두 개를 요구한다.
resource "aws_subnet" "database" {
  count = 2

  vpc_id            = aws_vpc.main.id
  availability_zone = local.zones[count.index]
  cidr_block        = "10.20.${10 + count.index}.0/24"

  tags = { Name = "attacca-database-${count.index}" }
}

# --- 보안 그룹 ---

resource "aws_security_group" "app" {
  name        = "attacca-app"
  description = "App server"
  vpc_id      = aws_vpc.main.id

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_ingress_rule" "web" {
  for_each = toset(["80", "443"])

  security_group_id = aws_security_group.app.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "tcp"
  from_port         = tonumber(each.value)
  to_port           = tonumber(each.value)
}

resource "aws_vpc_security_group_ingress_rule" "ssh" {
  count = length(var.admin_cidrs)

  security_group_id = aws_security_group.app.id
  cidr_ipv4         = var.admin_cidrs[count.index]
  ip_protocol       = "tcp"
  from_port         = 22
  to_port           = 22
}

resource "aws_vpc_security_group_egress_rule" "app" {
  security_group_id = aws_security_group.app.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

# 밖에서 들어오는 포트가 없다. Grafana는 SSM 포트 전달로 연다.
resource "aws_security_group" "monitoring" {
  name        = "attacca-monitoring"
  description = "Monitoring server"
  vpc_id      = aws_vpc.main.id

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_ingress_rule" "monitoring" {
  for_each = { prometheus = 9090, loki = 3100 }

  security_group_id            = aws_security_group.monitoring.id
  referenced_security_group_id = aws_security_group.app.id
  ip_protocol                  = "tcp"
  from_port                    = each.value
  to_port                      = each.value
}

resource "aws_vpc_security_group_egress_rule" "monitoring" {
  security_group_id = aws_security_group.monitoring.id
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

resource "aws_security_group" "database" {
  name        = "attacca-database"
  description = "PostgreSQL"
  vpc_id      = aws_vpc.main.id

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_ingress_rule" "database" {
  security_group_id            = aws_security_group.database.id
  referenced_security_group_id = aws_security_group.app.id
  ip_protocol                  = "tcp"
  from_port                    = 5432
  to_port                      = 5432
}
