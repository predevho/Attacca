terraform {
  required_version = ">= 1.11"

  # 버킷 이름은 저장소에 적지 않고 init할 때 넣는다(backend.hcl.example).
  backend "s3" {
    key          = "production/terraform.tfstate"
    region       = "ap-northeast-2"
    use_lockfile = true
  }

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project   = "attacca"
      ManagedBy = "terraform"
    }
  }
}
