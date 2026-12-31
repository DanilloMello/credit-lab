terraform {
    required_providers {
        kubernetes = {
            source = "hashicorp/kubernetes"
            version = "~>2.38"
        }
        random = {
            source  = "hashicorp/random"
            version = "~>3.7"
        }
    }
}

provider "kubernetes" {
    config_path = "~/.kube/config"
    config_context = "kind-credit-lab"
}

resource "kubernetes_namespace_v1" "platform" {
    metadata {
        name = "platform"
    }
}

resource "kubernetes_deployment_v1" "aws_emulator" {
    metadata {
      name = "aws-emulator"
      namespace = kubernetes_namespace_v1.platform.metadata[0].name
    }

    spec {
        replicas = 1

        selector {
            match_labels = { app = "aws-emulator" }
        }

        template {
            metadata {
                labels = { app = "aws-emulator" }
            }

            spec {
                container {
                    name              = "aws-emulator"
                    image             = "credit-lab/aws-emulator:dev"
                    image_pull_policy = "Never"
                    args              = ["-a", "off"]
                
                    env {
                        name    = "EMULATOR_TELEMETRY"
                        value   = "off"
                    }

                    port {
                        container_port = 9297
                    }

                    readiness_probe {
                        http_get{
                            scheme  = "HTTPS"
                            path    = "/__admin/health"
                            port    = 9297
                        }
                    }

                    resources {
                        limits = { memory = "2Gi" }
                    }
                }
            }
        }
    }
}

resource "kubernetes_service_v1" "aws_emulator" {
    metadata {
        name        = "aws-emulator"
        namespace   = kubernetes_namespace_v1.platform.metadata[0].name
    }

    spec {
        type     = "NodePort"
        selector = { app = "aws-emulator" }

        port {
            port        = 9297
            target_port = 9297
            node_port   = 30297
        }
    }
}