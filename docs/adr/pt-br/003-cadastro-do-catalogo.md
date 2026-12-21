# ADR 003 · Cadastro do catálogo

**Status:** aceito

## Contexto
O catálogo é a árvore fundo > programa > produto > modalidade, as bibliotecas de fluxos e de políticas e a configuração de cada nó (ADR 002). É preciso definir como ele é cadastrado e guardado.

## Decisão
- O catálogo é cadastrado por **comandos** e guardado como **eventos**. Não há arquivo de configuração como fonte da verdade.

**Comandos e eventos**

| Comando | Evento | Observação |
|---|---|---|
| `CadastrarFluxo` | `FluxoCadastrado` | nome, versão e etapas com implementação. Nome e versão únicos, sem alteração depois |
| `CadastrarPolitica` | `PoliticaCadastrada` | nome, versão e limites (ADR 007). Mesma regra do fluxo: sem alteração depois |
| `CadastrarFundo` | `FundoCadastrado` (e os eventos dos filhos mínimos) | já com o fluxo, a política e a carga do fundo |
| `CadastrarPrograma` | `ProgramaCadastrado` (e filhos mínimos) | |
| `CadastrarProduto` | `ProdutoCadastrado` (e filho mínimo) | |
| `CadastrarModalidade` | `ModalidadeCadastrada` | |
| `DefinirFluxo` | `FluxoDefinido` | nó aponta para um fluxo (nome e versão) |
| `RemoverFluxo` | `FluxoRemovido` | só abaixo do fundo, o nó volta a herdar |
| `DefinirPolitica` | `PoliticaDefinida` | nó aponta para uma política (nome e versão) |
| `RemoverPolitica` | `PoliticaRemovida` | só abaixo do fundo |
| `DefinirCarga` | `CargaDefinida` | layout e tratamento |
| `RemoverCarga` | `CargaRemovida` | só abaixo do fundo |

**Regras**
- **Nascimento mínimo:** um fundo nasce com 1 programa, 1 produto e 1 modalidade. Um programa nasce com 1 produto e 1 modalidade. Um produto nasce com 1 modalidade. A modalidade nasce sozinha.
- **Um comando, uma transação:** os eventos de nascimento são gravados juntos no Postgres, em streams diferentes.
- O fluxo, a política e a carga do fundo vão **dentro do evento `FundoCadastrado`**.
- Cada versão de fluxo e cada versão de política é um agregado próprio, imutável.
- **As escritas do catálogo acontecem uma por vez**, para a posição global identificar um único estado do catálogo (ADR 006).
- A **API é a única que grava** os eventos do catálogo.
- O JSON do catálogo de teste serve **só como entrada do seed**, que dispara os comandos pela API (primeiro os fluxos e as políticas, depois os fundos). O seed nunca grava direto nos bancos.

**Validações na API**
- Nascimento mínimo, fundo com fluxo, política e carga, e códigos únicos entre irmãos.
- No `CadastrarFluxo`: pelo menos uma etapa, etapas e implementações existentes no registro, sem etapa repetida.
- No `CadastrarPolitica`: limites presentes e coerentes (por exemplo, idade mínima não maior que a máxima).
- No `DefinirFluxo` e no `DefinirPolitica`: o fluxo ou a política (nome e versão) existe.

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
