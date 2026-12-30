# AWS에 접속하지 않고, 바뀌면 안 되는 안전 규칙을 확인한다: terraform test

mock_provider "aws" {
  mock_data "aws_availability_zones" {
    defaults = { names = ["ap-northeast-2a", "ap-northeast-2b", "ap-northeast-2c"] }
  }
  mock_data "aws_caller_identity" {
    defaults = { account_id = "123456789012" }
  }
  mock_data "aws_iam_policy_document" {
    defaults = { json = "{\"Version\":\"2012-10-17\",\"Statement\":[]}" }
  }
  mock_resource "aws_cloudfront_distribution" {
    defaults = {
      arn         = "arn:aws:cloudfront::123456789012:distribution/TEST"
      domain_name = "test.cloudfront.net"
    }
  }
}

variables {
  files_bucket_name = "test-files"
  repository_url    = "https://github.com/owner/repository"
}

run "plan" {
  command = plan

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.ssh) == 0
    error_message = "관리자 주소를 주지 않으면 22번을 열지 않는다."
  }

  assert {
    condition = alltrue([
      for rule in aws_vpc_security_group_ingress_rule.monitoring : rule.cidr_ipv4 == null
    ])
    error_message = "모니터링 서버의 포트를 인터넷에 열지 않는다."
  }

  assert {
    condition     = !aws_db_instance.main.publicly_accessible && aws_db_instance.main.deletion_protection && aws_db_instance.main.storage_encrypted
    error_message = "DB는 공개하지 않고, 지우지 못하게 하고, 암호화한다."
  }

  assert {
    condition     = aws_db_instance.main.manage_master_user_password && aws_db_instance.main.password == null
    error_message = "DB 비밀번호를 Terraform 상태에 남기지 않는다."
  }

  assert {
    condition = alltrue([
      aws_s3_bucket_public_access_block.files.block_public_policy,
      aws_s3_bucket_public_access_block.files.restrict_public_buckets,
    ])
    error_message = "파일 버킷을 공개하지 않는다."
  }

  assert {
    condition     = alltrue([for name in keys(aws_ssm_parameter.config) : strcontains(name, "/config/")])
    error_message = "비밀값 경로에는 Terraform이 값을 넣지 않는다."
  }

  assert {
    condition     = alltrue([for server in aws_instance.server : server.metadata_options[0].http_tokens == "required"])
    error_message = "서버의 임시 권한은 IMDSv2로만 준다."
  }
}

run "create" {
  command = apply

  assert {
    condition     = aws_db_instance.main.availability_zone == aws_subnet.public.availability_zone
    error_message = "DB는 앱 서버와 같은 구역에 둔다. 나중에 옮기려면 DB를 다시 만들어야 한다."
  }

  assert {
    condition     = jsondecode(aws_ssm_document.deploy["attacca-deploy"].content).parameters.revision.allowedPattern == "^[0-9a-f]{40}$"
    error_message = "배포 명령에는 커밋 번호만 넣을 수 있어야 한다."
  }

  assert {
    condition     = aws_ssm_parameter.config["app/config/FILES_BASE_URL"].value == "https://test.cloudfront.net"
    error_message = "파일 주소는 CloudFront를 가리킨다."
  }
}

run "ssh_for_everyone" {
  command         = plan
  expect_failures = [var.admin_cidrs]

  variables {
    admin_cidrs = ["0.0.0.0/0"]
  }
}
