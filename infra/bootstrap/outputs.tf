output "github_role_arns" {
  description = "GitHub 저장소 Secrets에 넣을 역할 주소(AWS_PLAN_ROLE_ARN, AWS_APPLY_ROLE_ARN, AWS_DEPLOY_ROLE_ARN). 계정 ID가 들어 있다."
  value       = { for name, role in aws_iam_role.github : name => role.arn }
}
