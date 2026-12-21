# Catálogo de teste

Este documento define o catálogo usado em todos os testes: o seed, as cargas de arquivo e a verificação da herança. Os textos de cada etapa estão em `enablers-simulados.md`.

## Como ler

- O contrato é a hierarquia inteira: fundo, programa, produto e modalidade.
- Cada nó tem um código, único apenas entre irmãos: `F1`, `F1-P1`, `F1-P1-PR1`, `F1-P1-PR1-M1`.
- Cada nó tem duas configurações herdáveis:
  - **Fluxo:** a sequência de etapas que o contrato percorre. O nó aponta para um fluxo da biblioteca, por nome e versão.
  - **Carga:** o layout e o tratamento do arquivo de carga.
- O fundo define as duas. Elas valem como padrão para tudo abaixo dele.
- Um nó abaixo do fundo pode sobrescrever o fluxo, a carga ou as duas. O que não sobrescreve, herda do pai mais próximo que definiu.
- Definir um valor igual ao do pai não é herdar: a definição é própria e não muda se o pai mudar.

## Registro de etapas

As etapas e as implementações que existem no motor (Spring Batch). Um fluxo só pode usar o que está aqui.

| Etapa | Implementações |
|---|---|
| funding-request | `rest`, `arquivo` |
| disbursement | `rest`, `arquivo` |
| booking | `parcelado/v1`, `parcelado/v2`, `parcela-unica` |
| antifraude | `analise/v1` |
| notificar | `rest` |

A liquidação não é uma etapa: vem quando a última parcela é paga. Um fluxo sem `booking` não cria parcelas, e o contrato é liquidado quando o fluxo termina (ADR 007).

A política de elegibilidade, a terceira configuração herdável (ADR 007), ainda não está neste catálogo nem na fixture.

## Biblioteca de fluxos

Cada fluxo tem nome e versão e não muda depois de cadastrado. Uma mudança vira uma versão nova.

| Fluxo | Etapas |
|---|---|
| `padrao/v1` | funding-request(rest) → disbursement(rest) → booking(parcelado/v1) |
| `padrao/v2` | funding-request(rest) → disbursement(rest) → booking(parcelado/v2) |
| `arquivo/v1` | funding-request(arquivo) → disbursement(arquivo) → booking(parcela-unica) |
| `antifraude/v1` | funding-request(rest) → antifraude(analise/v1) → disbursement(arquivo) → notificar(rest) → booking(parcela-unica) |
| `pagamento-direto/v1` | funding-request(arquivo) → disbursement(rest) |

## Opções de carga

`posicional/v1` ou `posicional/v2` (posições diferentes dos campos), com ou sem gzip.

## Árvore (30 nós)

2 fundos, 4 programas, 8 produtos e 16 modalidades.

```
F1
├─ F1-P1
│  ├─ F1-P1-PR1  ── M1, M2
│  └─ F1-P1-PR2  ── M1, M2
└─ F1-P2
   ├─ F1-P2-PR1  ── M1, M2
   └─ F1-P2-PR2  ── M1, M2
F2
├─ F2-P1
│  ├─ F2-P1-PR1  ── M1, M2
│  └─ F2-P1-PR2  ── M1, M2
└─ F2-P2
   ├─ F2-P2-PR1  ── M1, M2
   └─ F2-P2-PR2  ── M1, M2
```

## Definições

Só aparece o que é definido. Célula vazia significa que o nó herda.

| Nó | Fluxo | Carga |
|---|---|---|
| **F1** | `padrao/v1` | posicional/v1, sem tratamento |
| **F2** | `arquivo/v1` | posicional/v2, gzip |
| F1-P1-PR2 | `antifraude/v1` | |
| F1-P1-PR2-M2 | `padrao/v1` | |
| F1-P2 | `padrao/v2` | |
| F1-P2-PR1 | | posicional/v2, sem tratamento |
| F1-P2-PR1-M2 | `pagamento-direto/v1` | |
| F2-P1 | | posicional/v1, gzip |
| F2-P1-PR2 | `padrao/v1` | |
| F2-P2-PR1 | `antifraude/v1` | |
| F2-P2-PR2-M2 | `arquivo/v1` | posicional/v2, sem tratamento |

## Configuração efetiva das 16 modalidades

Entre parênteses, o nó de onde vem o valor quando não é o fundo.

| Modalidade | Fluxo | Etapas | Carga |
|---|---|---|---|
| F1-P1-PR1-M1 | `padrao/v1` | 3 | posicional/v1 |
| F1-P1-PR1-M2 | `padrao/v1` | 3 | posicional/v1 |
| F1-P1-PR2-M1 | `antifraude/v1` (PR2) | 5 | posicional/v1 |
| F1-P1-PR2-M2 | `padrao/v1` (M2) | 3 | posicional/v1 |
| F1-P2-PR1-M1 | `padrao/v2` (P2) | 3 | posicional/v2 (PR1) |
| F1-P2-PR1-M2 | `pagamento-direto/v1` (M2) | 2 | posicional/v2 (PR1) |
| F1-P2-PR2-M1 | `padrao/v2` (P2) | 3 | posicional/v1 |
| F1-P2-PR2-M2 | `padrao/v2` (P2) | 3 | posicional/v1 |
| F2-P1-PR1-M1 | `arquivo/v1` | 3 | posicional/v1, gzip (P1) |
| F2-P1-PR1-M2 | `arquivo/v1` | 3 | posicional/v1, gzip (P1) |
| F2-P1-PR2-M1 | `padrao/v1` (PR2) | 3 | posicional/v1, gzip (P1) |
| F2-P1-PR2-M2 | `padrao/v1` (PR2) | 3 | posicional/v1, gzip (P1) |
| F2-P2-PR1-M1 | `antifraude/v1` (PR1) | 5 | posicional/v2, gzip |
| F2-P2-PR1-M2 | `antifraude/v1` (PR1) | 5 | posicional/v2, gzip |
| F2-P2-PR2-M1 | `arquivo/v1` | 3 | posicional/v2, gzip |
| F2-P2-PR2-M2 | `arquivo/v1` (M2) | 3 | posicional/v2, sem tratamento (M2) |

## O que cada caso exercita

| Caso | Onde |
|---|---|
| Herança pura | F1-P1-PR1 (M1 e M2), F2-P1-PR1 (fluxo) e F2-P2-PR2-M1 |
| Sobrescrita no programa | F1-P2 (fluxo), F2-P1 (carga) |
| Sobrescrita no produto | F1-P1-PR2, F2-P1-PR2, F2-P2-PR1 (fluxo) e F1-P2-PR1 (carga) |
| Sobrescrita na modalidade | F1-P1-PR2-M2, F1-P2-PR1-M2 e F2-P2-PR2-M2 |
| Fluxo com mais etapas e enablers que só ele tem | `antifraude/v1` (antifraude e notificar) |
| Fluxo com menos etapas | `pagamento-direto/v1` (2 etapas) |
| Outra versão do mesmo fluxo | F1-P2 (`padrao/v2`, enquanto F1 usa `padrao/v1`) |
| Voltar ao valor do avô | F1-P1-PR2-M2 (pai usa `antifraude/v1`, ela define `padrao/v1`, igual a F1) |
| Definir igual ao pai | F2-P2-PR2-M2 (define `arquivo/v1`, igual a F2) |
| Origens misturadas na mesma modalidade | F1-P2-PR1-M2 (fluxo dela mesma, carga do produto) |
| RemoverFluxo | cenário de teste: remover o fluxo de F1-P2 devolve a subárvore ao `padrao/v1` de F1 |
| Nova versão não afeta quem aponta para a anterior | cenário de teste: cadastrar `padrao/v3` não muda nenhuma modalidade |

## Verificação

Se a definição de um fundo mudar, estas modalidades (de 8) são afetadas:

| Mudança | Afetadas | Quais |
|---|---|---|
| Fluxo de F1 | 2 | F1-P1-PR1-M1 e F1-P1-PR1-M2 |
| Carga de F1 | 6 | todas menos as 2 de F1-P2-PR1 |
| Fluxo de F2 | 3 | F2-P1-PR1 (2) e F2-P2-PR2-M1 |
| Carga de F2 | 3 | F2-P2-PR1 (2) e F2-P2-PR2-M1 |

Estes números viram testes: o sistema calcula a configuração efetiva e confere com as tabelas acima. Se divergir, há um bug na herança.
