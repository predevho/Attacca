variable "region" {
  type    = string
  default = "ap-northeast-2"
}

variable "files_bucket_name" {
  description = "업로드 파일 버킷. 전 세계에서 하나뿐인 이름이어야 한다."
  type        = string
}

variable "site_host" {
  description = "화면의 도메인. API는 api.<도메인>이다."
  type        = string
  default     = "attacca.site"
}

variable "repository_url" {
  description = "서버가 배포 스크립트와 설정을 받는 공개 저장소"
  type        = string

  validation {
    condition     = can(regex("^https://github\\.com/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$", var.repository_url))
    error_message = "https://github.com/소유자/이름 형식으로 적는다."
  }
}

variable "admin_cidrs" {
  description = "SSH(22번)를 열 관리자 주소. 비우면 열지 않는다. 평소 접속은 SSM으로 한다."
  type        = list(string)
  default     = []
  sensitive   = true

  validation {
    condition     = alltrue([for cidr in var.admin_cidrs : can(cidrhost(cidr, 0)) && endswith(cidr, "/32")])
    error_message = "한 사람의 주소(/32)만 적는다."
  }
}

variable "admin_ssh_public_key" {
  description = "admin_cidrs를 쓸 때만 필요한 SSH 공개키"
  type        = string
  default     = ""
}

variable "app_instance_type" {
  description = "메모리 80% 이상이 15분 이어지거나 배포 중 메모리가 모자라면 t3.medium으로 올린다. 바꾸는 동안 서버가 몇 분 멈춘다."
  type        = string
  default     = "t3.small"
}
