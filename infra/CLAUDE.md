# Local infra

- `infra/scripts/up.sh` and `down.sh` bring everything up and down. Layered Terraform modules: `00-cluster`, `10-platform`, `20-aws`, `30-apps`.
- Never commit kubeconfig, `*.tfstate` or `.terraform/`.
- When changing infra, plan only the affected module (`terraform -chdir=infra/terraform/<module> plan`) and show the plan summary, not the whole output.
