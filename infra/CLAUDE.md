# Infra local

- `infra/scripts/up.sh` e `down.sh` sobem e derrubam tudo. Módulos Terraform em camadas: `00-cluster`, `10-platform`, `20-aws`, `30-apps`.
- Nunca versione kubeconfig, `*.tfstate` ou `.terraform/`.
- Ao mudar infra, rode só o módulo afetado (`terraform -chdir=infra/terraform/<módulo> plan`) e mostre o resumo do plano, não a saída inteira.
