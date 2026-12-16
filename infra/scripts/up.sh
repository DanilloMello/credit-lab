#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

tf() { terraform -chdir="../terraform/$1" "${@:2}"; }

# Host ports = default + offset (api 18080 ... batch 18084, emulator 19297 by default).
# Windows reserves port ranges that change across boots; set CREDIT_LAB_PORT_OFFSET to move them.
offset="${CREDIT_LAB_PORT_OFFSET:-10000}"
emulator_port=$((9297 + offset))
export TF_VAR_host_port_offset="$offset"
export TF_VAR_emulator_enpoint="https://127.0.0.1:$emulator_port"

if ! cgroup=$(docker info --format '{{.CgroupVersion}}' 2>/dev/null); then
    echo "Docker não está respondendo: abra ou reinicie o Docker Desktop." >&2
    exit 1
fi
if [ "$cgroup" != "2" ]; then
    echo "Docker em cgroup v1: o kubelet não sobe. Ajuste o .wslconfig (passo 0)." >&2
    exit 1
fi

# Sem cluster no kind, o estado de todos os módulos está velho e o refresh falha.
if ! kind get clusters 2>/dev/null | grep -qx credit-lab; then
    rm -f ../terraform/*/terraform.tfstate*
fi

diagnose() {
    echo ">> cluster não subiu; reproduzindo com --retain para ler o kubelet" >&2
    kind delete cluster --name credit-lab 2>/dev/null || true
    kind create cluster --name credit-lab --retain >/dev/null 2>&1 || true
    kind export logs /tmp/kind-logs --name credit-lab >/dev/null
    grep -iE "cgroup|failed to run|not healthy|timed out" /tmp/kind-logs/*/kubelet.log | tail -n 20 >&2 || true
    kind delete cluster --name credit-lab
}

tf 00-cluster init -input=false
tf 00-cluster apply -auto-approve -input=false || { diagnose; exit 1; }
kind export kubeconfig --name credit-lab

docker build -t credit-lab/aws-emulator:dev ../aws-emulator
images=(credit-lab/aws-emulator:dev)
for svc in api bff integration projection; do
    docker build -f "../../app/$svc/Dockerfile" -t "credit-lab/$svc:dev" ../../
    images+=("credit-lab/$svc:dev")
done
docker build -t "credit-lab/batch:dev" ../../app/batch
images+=(credit-lab/batch:dev)

kind load docker-image --name credit-lab "${images[@]}"

tf 10-platform init -input=false
tf 10-platform apply -auto-approve -input=false
curl -kf --retry 30 --retry-delay 2 --retry-connrefused "https://127.0.0.1:$emulator_port/__admin/health"

tf 20-aws init -input=false
tf 20-aws apply -auto-approve -input=false

tf 30-apps init -input=false
tf 30-apps apply -auto-approve -input=false


echo "=== PLATFORM ==="
kubectl --context kind-credit-lab -n platform get pods
echo "=== APPS ==="
kubectl --context kind-credit-lab -n apps get pods

