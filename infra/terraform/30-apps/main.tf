terraform {
    required_providers {
        kubernetes = {
            source  = "hashicorp/kubernetes"
            version = "~>2.38"
        }
    }
}

provider "kubernetes" {
    config_path     = "~/.kube/config"
    config_context  = "kind-credit-lab"
}

locals {
  apps = {
    api         = { port = 8080, node_port = 30080, health = "/health" }
    bff         = { port = 8081, node_port = 30081, health = "/health" }
    integration = { port = 8082, node_port = 30082, health = "/health" }
    projection  = { port = 8083, node_port = 30083, health = "/health" }
    batch       = { port = 8084, node_port = 30084, health = "/actuator/health" }
  }
}

resource "kubernetes_namespace_v1" "apps" {
    metadata {
        name = "apps"
    }
}

resource "kubernetes_deployment_v1" "app" {
    for_each = local.apps

    metadata {
      name      = each.key
      namespace = kubernetes_namespace_v1.apps.metadata[0].name
    }

    spec {
      replicas = 1

      selector {
        match_labels = { app = each.key }
      }

      template {
        metadata {
            labels = { app = each.key }
        }  
        spec {
          container {
            name              = each.key
            image             = "credit-lab/${each.key}:dev"
            image_pull_policy = "Never"

            port {
                container_port = each.value.port
            }

            readiness_probe {
              http_get {
                path = each.value.health
                port = each.value.port
              }
            }
          }
        }
      }
    }
}

resource "kubernetes_service_v1" "app" {
    for_each = local.apps
    
    metadata {
        name    = each.key
        namespace = kubernetes_namespace_v1.apps.metadata[0].name
    }

    spec {
        type        = "NodePort"
        selector    = { app = each.key }

        port {
            port        = each.value.port
            target_port = each.value.port
            node_port   = each.value.node_port 
        }
    }
}