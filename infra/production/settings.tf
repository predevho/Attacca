# 서버가 배포할 때 읽는 설정 중 비밀이 아닌 것. 다른 자원의 주소가 바뀌면 함께 바뀐다.
#
# 비밀값은 상태 파일에 남지 않게 여기 적지 않고, 사용자가 /attacca/app/secret/<이름>과
# /attacca/monitoring/secret/<이름>에 직접 넣는다(docs/DEPLOY.md).

locals {
  settings = {
    "app/config/API_HOST"           = "api.${var.site_host}"
    "app/config/SITE_URL"           = "https://${var.site_host}"
    "app/config/WS_ALLOWED_ORIGINS" = "https://${var.site_host}"
    "app/config/DB_URL"             = "jdbc:postgresql://${aws_db_instance.main.address}:5432/attacca?sslmode=require"
    "app/config/DB_USERNAME"        = "attacca_app"
    "app/config/S3_BUCKET"          = aws_s3_bucket.files.id
    "app/config/S3_REGION"          = var.region
    "app/config/FILES_BASE_URL"     = "https://${aws_cloudfront_distribution.files.domain_name}"

    "monitoring/config/API_HOST"        = "api.${var.site_host}"
    "monitoring/config/APP_INSTANCE_ID" = aws_instance.server["app"].id
  }
}

resource "aws_ssm_parameter" "config" {
  for_each = local.settings

  name  = "/attacca/${each.key}"
  type  = "String"
  value = each.value
}
