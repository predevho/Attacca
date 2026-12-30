resource "aws_db_subnet_group" "main" {
  name       = "attacca"
  subnet_ids = aws_subnet.database[*].id
}

resource "aws_db_instance" "main" {
  identifier     = "attacca"
  engine         = "postgres"
  engine_version = "17"
  instance_class = "db.t4g.micro"

  allocated_storage = 20
  storage_type      = "gp3"
  storage_encrypted = true

  # 관리자 비밀번호는 AWS가 만들고 바꾼다. 상태 파일에 남지 않는다.
  # 앱은 이 계정을 쓰지 않는다. infra/init-db.sh가 만드는 attacca_app을 쓴다.
  username                    = "attacca_admin"
  manage_master_user_password = true

  db_subnet_group_name   = aws_db_subnet_group.main.name
  vpc_security_group_ids = [aws_security_group.database.id]
  publicly_accessible    = false
  multi_az               = false
  availability_zone      = aws_subnet.public.availability_zone # 앱 서버와 같은 구역. 구역 사이의 전송 요금과 지연이 없다

  # 시각은 UTC. 백업은 한국 시간 새벽 3시, 점검은 월요일 새벽 4시.
  backup_retention_period    = 7
  backup_window              = "18:00-18:30"
  maintenance_window         = "sun:19:00-sun:20:00"
  auto_minor_version_upgrade = true
  copy_tags_to_snapshot      = true

  deletion_protection       = true
  skip_final_snapshot       = false
  final_snapshot_identifier = "attacca-final"

  lifecycle {
    prevent_destroy = true
  }
}
