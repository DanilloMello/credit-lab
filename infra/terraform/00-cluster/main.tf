terraform {
    required_version= ">=1.9"

    required_providers {
       kind = {
        source = "tehcyx/kind"
        version = "0.13.0"
       }
    }
}

# Host ports = default port + offset. The default offset keeps them out of
# 8080-8084 and 9297, which Windows (Hyper-V/WSL) often reserves.
variable "host_port_offset" {
    type    = number
    default = 10000
}

resource "kind_cluster" "this" {
    name = "credit-lab"
    wait_for_ready = true
    kind_config {
        kind = "Cluster"
        api_version = "kind.x-k8s.io/v1alpha4"

        node {
            role = "control-plane"

            extra_port_mappings {
                container_port = 30297
                host_port = 9297 + var.host_port_offset
            }
            extra_port_mappings {
                container_port = 30080
                host_port = 8080 + var.host_port_offset
            }
            extra_port_mappings {
                container_port = 30081
                host_port = 8081 + var.host_port_offset
            }
            extra_port_mappings {
                container_port = 30082
                host_port = 8082 + var.host_port_offset
            }
            extra_port_mappings {
                container_port = 30083
                host_port = 8083 + var.host_port_offset
            }
            extra_port_mappings {
                container_port = 30084
                host_port = 8084 + var.host_port_offset
            }
        }
    }
}