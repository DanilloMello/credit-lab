# The Event Store database (ADR 006). Password generated here: it lives only in the
# Secret and in the local state, never in the repository.
resource "random_password" "postgres" {
    length  = 24
    special = false
}

resource "kubernetes_secret_v1" "postgres" {
    metadata {
        name      = "postgres"
        namespace = kubernetes_namespace_v1.platform.metadata[0].name
    }

    data = {
        POSTGRES_PASSWORD = random_password.postgres.result
    }
}

resource "kubernetes_config_map_v1" "postgres" {
    metadata {
        name      = "postgres"
        namespace = kubernetes_namespace_v1.platform.metadata[0].name
    }

    data = {
        POSTGRES_DB   = "creditlab"
        POSTGRES_USER = "creditlab"
    }
}

# Headless: gives the pod a stable name, postgres-0.postgres.platform.
resource "kubernetes_service_v1" "postgres" {
    metadata {
        name      = "postgres"
        namespace = kubernetes_namespace_v1.platform.metadata[0].name
    }

    spec {
        cluster_ip = "None"
        selector   = { app = "postgres" }

        port {
            port = 5432
        }
    }
}

resource "kubernetes_stateful_set_v1" "postgres" {
    metadata {
        name      = "postgres"
        namespace = kubernetes_namespace_v1.platform.metadata[0].name
    }

    spec {
        service_name = kubernetes_service_v1.postgres.metadata[0].name
        replicas     = 1

        selector {
            match_labels = { app = "postgres" }
        }

        template {
            metadata {
                labels = { app = "postgres" }
            }

            spec {
                container {
                    name  = "postgres"
                    image = "postgres:18.7-alpine"
                    # Debezium reads the transaction log in phase 6; changing this later needs a restart.
                    args  = ["-c", "wal_level=logical"]

                    env_from {
                        config_map_ref {
                            name = kubernetes_config_map_v1.postgres.metadata[0].name
                        }
                    }
                    env_from {
                        secret_ref {
                            name = kubernetes_secret_v1.postgres.metadata[0].name
                        }
                    }

                    port {
                        container_port = 5432
                    }

                    # Over TCP on purpose: during the first start the image runs a temporary
                    # server that only answers on the socket.
                    readiness_probe {
                        exec {
                            command = ["sh", "-c", "pg_isready -h 127.0.0.1 -U $POSTGRES_USER -d $POSTGRES_DB"]
                        }
                        period_seconds = 5
                    }

                    liveness_probe {
                        exec {
                            command = ["sh", "-c", "pg_isready -h 127.0.0.1 -U $POSTGRES_USER -d $POSTGRES_DB"]
                        }
                        initial_delay_seconds = 60
                        period_seconds        = 10
                        failure_threshold     = 6
                    }

                    # The 18 image keeps the data in a version folder below this path.
                    volume_mount {
                        name       = "data"
                        mount_path = "/var/lib/postgresql"
                    }

                    resources {
                        requests = { memory = "256Mi" }
                        limits   = { memory = "1Gi" }
                    }
                }
            }
        }

        volume_claim_template {
            metadata {
                name = "data"
            }

            spec {
                access_modes = ["ReadWriteOnce"]
                resources {
                    requests = { storage = "5Gi" }
                }
            }
        }
    }
}

locals {
    migrations_dir  = "${path.module}/../../../db/migrations"
    migrations      = { for f in fileset(local.migrations_dir, "*.sql") : f => replace(file("${local.migrations_dir}/${f}"), "\r\n", "\n") }
    migrations_hash = substr(sha256(jsonencode(local.migrations)), 0, 8)
}

resource "kubernetes_config_map_v1" "migrations" {
    metadata {
        name      = "migrations-${local.migrations_hash}"
        namespace = kubernetes_namespace_v1.platform.metadata[0].name
    }

    data = local.migrations
}

# A Job cannot be edited, so the hash in the name makes a new one whenever a migration
# changes. Flyway skips what it has already applied. The apply waits for it to finish.
resource "kubernetes_job_v1" "migrate" {
    metadata {
        name      = "migrate-${local.migrations_hash}"
        namespace = kubernetes_namespace_v1.platform.metadata[0].name
    }

    spec {
        backoff_limit = 3

        template {
            metadata {}

            spec {
                restart_policy = "Never"

                container {
                    name  = "flyway"
                    image = "flyway/flyway:12.11.0-alpine"
                    args  = ["-connectRetries=30", "migrate"]

                    env {
                        name  = "FLYWAY_URL"
                        value = "jdbc:postgresql://${kubernetes_service_v1.postgres.metadata[0].name}:5432/${kubernetes_config_map_v1.postgres.data.POSTGRES_DB}"
                    }
                    env {
                        name  = "FLYWAY_USER"
                        value = kubernetes_config_map_v1.postgres.data.POSTGRES_USER
                    }
                    env {
                        name = "FLYWAY_PASSWORD"
                        value_from {
                            secret_key_ref {
                                name = kubernetes_secret_v1.postgres.metadata[0].name
                                key  = "POSTGRES_PASSWORD"
                            }
                        }
                    }

                    volume_mount {
                        name       = "migrations"
                        mount_path = "/flyway/sql"
                        read_only  = true
                    }
                }

                volume {
                    name = "migrations"
                    config_map {
                        name = kubernetes_config_map_v1.migrations.metadata[0].name
                    }
                }
            }
        }
    }

    wait_for_completion = true

    timeouts {
        create = "5m"
        update = "5m"
    }

    depends_on = [kubernetes_stateful_set_v1.postgres]
}
