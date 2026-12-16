terraform {
    required_providers {
        aws = {
            source  = "hashicorp/aws"
            version = "~> 5.100"  
        }
    }
}

variable "emulator_enpoint" {
    type    = string
    default = "https://127.0.0.1:9297"
}

provider "aws" {
    region      = "us-east-1"
    access_key  = "test"
    secret_key  = "test"

    insecure          = true
    s3_use_path_style = true 

    skip_credentials_validation = true
    skip_metadata_api_check     = true
    skip_requesting_account_id  = true
    skip_region_validation      = true

    endpoints {
        s3  = var.emulator_enpoint
        sqs = var.emulator_enpoint
        sts = var.emulator_enpoint
        iam = var.emulator_enpoint
    }
}

resource "aws_s3_bucket" "loads" {
    bucket = "credit-lab-loads"
}

resource "aws_sqs_queue" "loads_dlq" {
    name = "loads-notifications-dlq"
}

resource "aws_sqs_queue" "loads" {
    name = "loads-notifications"

    redrive_policy = jsonencode({
        deadLetterTargetArn = aws_sqs_queue.loads_dlq.arn
        maxReceiveCount     = 3
    })
}

resource "aws_sqs_queue_policy" "loads" {
    queue_url = aws_sqs_queue.loads.id

    policy = jsonencode({
        Version     = "2012-10-17"
        Statement   = [{
            Effect      = "Allow"
            Principal   = { Service = "s3.amazonaws.com" }
            Action      = "sqs:SendMessage"
            Recource    = aws_sqs_queue.loads.arn
        }]
    })
}

resource "aws_s3_bucket_notification" "loads" {
    bucket = aws_s3_bucket.loads.id
    depends_on = [aws_sqs_queue_policy.loads]
    
    queue {
       queue_arn    = aws_sqs_queue.loads.arn
       events       = ["s3:ObjectCreated:*"]
    }
}