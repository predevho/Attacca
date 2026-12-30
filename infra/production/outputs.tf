output "app_ip" {
  description = "api 도메인의 A 레코드가 가리킬 주소"
  value       = aws_eip.app.public_ip
}

output "instance_ids" {
  description = "SSM으로 접속할 서버"
  value       = { for name, server in aws_instance.server : name => server.id }
}

output "database_address" {
  description = "infra/init-db.sh가 접속할 주소"
  value       = aws_db_instance.main.address
}

output "database_admin_secret_arn" {
  description = "infra/init-db.sh가 읽는 관리자 비밀번호의 위치"
  value       = one(aws_db_instance.main.master_user_secret[*].secret_arn)
}
