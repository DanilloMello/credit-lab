# ADR 003 · Cadastro do catálogo

**Status:** aceito

## Contexto
O catálogo é a árvore fundo > programa > produto > modalidade, a biblioteca de fluxos e a configuração de cada nó (ADR 002). É preciso definir como ele é cadastrado e guardado.

## Decisão
- O catálogo é cadastrado por **comandos** e guardado como **eventos**. Não há arquivo de configuração como fonte da verdade.

**Comandos e eventos**

| Comando | Evento | Observação |
|---|---|---|
| `CadastrarFluxo` | `FluxoCadastrado` | nome, versão e etapas com implementação. Nome e versão únicos, sem alteração depois |
| `CadastrarFundo` | `FundoCadastrado` (e os eventos dos filhos mínimos) | já com o fluxo e a carga do fundo |
| `CadastrarPrograma` | `ProgramaCadastrado` (e filhos mínimos) | |
| `CadastrarProduto` | `ProdutoCadastrado` (e filho mínimo) | |
| `CadastrarModalidade` | `ModalidadeCadastrada` | |
| `DefinirFluxo` | `FluxoDefinido` | nó aponta para um fluxo (nome e versão) |
| `RemoverFluxo` | `FluxoRemovido` | só abaixo do fundo, o nó volta a herdar |
| `DefinirCarga` | `CargaDefinida` | layout e tratamento |
| `RemoverCarga` | `CargaRemovida` | só abaixo do fundo |

**Regras**
- **Nascimento mínimo:** um fundo nasce com 1 programa, 1 produto e 1 modalidade. Um programa nasce com 1 produto e 1 modalidade. Um produto nasce com 1 modalidade. A modalidade nasce sozinha.
- **Um comando, uma transação:** os eventos de nascimento são gravados juntos no Postgres, em streams diferentes.
- O fluxo e a carga do fundo vão **dentro do evento `FundoCadastrado`**.
- Cada versão de fluxo é um agregado próprio, imutável.
- A **API é a única que grava** os eventos do catálogo.
- O JSON do catálogo de teste serve **só como entrada do seed**, que dispara os comandos pela API (primeiro os fluxos, depois os fundos). O seed nunca grava direto nos bancos.

**Validações na API**
- Nascimento mínimo, fundo com fluxo e carga, e códigos únicos entre irmãos.
- No `CadastrarFluxo`: pelo menos uma etapa, etapas e implementações existentes no registro, sem etapa repetida.
- No `DefinirFluxo`: o fluxo (nome e versão) existe.

## Consequências
- Um fundo novo já nasce navegável e com configuração completa.
- O histórico de como o catálogo evoluiu fica no Event Store.
- O seed exercita o mesmo caminho que um usuário real usaria.

## Alternativas consideradas
- **Arquivo JSON como fonte da verdade:** descartado, porque perde histórico e foge do modelo de eventos.
- **Um comando por nó:** descartado, porque permitiria fundos sem programa, produto ou modalidade.
- **Permitir alterar um fluxo já cadastrado:** descartado, porque contratos em andamento e nós que apontam para ele mudariam sem perceber. Uma mudança vira uma versão nova.

## Ver também
Controle de concorrência e publicação dos eventos no Kafka: ADR 006.
