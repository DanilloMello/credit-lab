# Credit Lab

Motor de evolução contratual de crédito, em laboratório: Event Sourcing, lote de alto volume e auditoria.
Go nos serviços de borda (`app/api`, `app/bff`, `app/integration`, `app/projection`), Kotlin com Spring Batch no motor (`app/batch`), infra local em `infra/` (kind, Terraform, AWS Emulator). Um `go.mod` só, na raiz.

## Como trabalhamos

- **Uma fatia vertical por sessão.** A fatia ativa é um arquivo em `docs/fatias/`. Leia ele primeiro; ele diz o objetivo, o que é manual e o que é seu, e o critério de pronto. Sem fatia, use a skill `fatia` para rascunhar uma.
- **Contexto enxuto.** Leia só o que a fatia lista. Não leia ADRs, docs ou módulos inteiros "para entender"; use `grep` e abra trechos. Não leia `docs/fase-0.md`, `docs/arquitetura.html`, `docs/assets/`, builds, `.terraform/` nem kubeconfig.
- **Verifique com o script, não com comandos soltos.** `scripts/check.sh` (Go), `scripts/check.sh kt` (Kotlin), `scripts/check.sh all`. Ele só imprime falhas.
- **Pastas manuais.** As pastas em `.claude/manual-paths` são escritas à mão pelo Danillo. Nelas você só lê e sugere em texto (casos de teste, nomes, riscos). Um gancho bloqueia a escrita.
- **Fim de sessão:** atualize `Estado` e `Passagem` no arquivo da fatia, em poucas linhas, para a próxima sessão começar sem histórico.

## Regras do código

- Os ADRs em `docs/adr/` são lei. Se algo pedir para contrariar um, pare e proponha um ADR novo (skill `adr`).
- Domínio em português (`Contrato`, `Parcela`, `FluxoIniciado`), código técnico em inglês (`handler`, `repository`).
- Go: biblioteca padrão primeiro, testes de tabela, erros com `%w`, sem framework web.
- Kotlin: núcleo de crédito sem Spring, funções puras, `val`, data e sealed classes; efeitos nas bordas.
- Um escritor por agregado: a API grava o catálogo, o motor grava os contratos, a Projection grava o MongoDB.
- O Event Store (Postgres) é a fonte da verdade. Kafka é transporte; MongoDB e Redis são derivados.

## Commits

Pequenos, um passo da fatia por commit, mensagem em português no imperativo (`adiciona leitor do arquivo de retorno`). Commits do agente levam o rodapé `Co-Authored-By`.

## Revisão

Ao fim da fatia, rode um revisor em contexto separado, passando só o diff e o caminho da fatia:
- `revisor-codigo` para o que você escreveu;
- `revisor-dominio` para o que está nas pastas manuais.
Não use outros subagentes.
