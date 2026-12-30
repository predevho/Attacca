variable "region" {
  type    = string
  default = "ap-northeast-2"
}

variable "state_bucket_name" {
  description = "Terraform 상태와 plan을 두는 비공개 버킷. 전 세계에서 하나뿐인 이름이어야 한다."
  type        = string
}

variable "files_bucket_name" {
  description = "업로드 파일 버킷(infra/production의 files_bucket_name과 같은 값). plan 역할이 회원의 파일을 읽지 못하게 막는 데 쓴다."
  type        = string
}

variable "github_repository" {
  description = "AWS 권한을 줄 GitHub 저장소. GitHub가 OIDC 토큰에 적는 이름과 같아야 한다. 고유 번호를 붙이는 저장소는 소유자@번호/이름@번호로 적는다(docs/DEPLOY.md 2단계)."
  type        = string

  validation {
    condition     = can(regex("^[^/*]+/[^/*]+$", var.github_repository))
    error_message = "소유자/이름 형식으로 적는다. 와일드카드는 쓸 수 없다."
  }
}
