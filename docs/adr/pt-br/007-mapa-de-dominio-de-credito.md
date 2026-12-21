# ADR 007 · Mapa de domínio de crédito

**Status:** proposto

## Contexto
O projeto nasceu como um laboratório de arquitetura de eventos, então as palavras do processo são genéricas: um fluxo com as etapas `request`, `pay` e `recover`. O crédito tem um nome para cada uma delas, e há um conceito que o laboratório ainda não modela: decidir quem pode receber crédito. Dar nomes como os do mercado de crédito deixa o código legível para quem vem de banco, e faz os posts e o README dizerem o que o sistema realmente faz. O código do catálogo em Go já usa `fund`, `program`, `product` e `modality`, e o núcleo de crédito em Kotlin ainda não começou, então este é o momento mais barato para fechar o vocabulário.

## Decisão
- **Os níveis do catálogo mantêm os nomes:** fundo (`fund`), programa (`program`), produto (`product`) e modalidade (`modality`). São curtos, já estão no código, nos IDs (`F1-P1-PR1-M1`) e na fixture, e "fundo" é um termo real de crédito. Em texto corrido, o fundo é a **fonte de recursos** (funding source) e o programa é um **programa de crédito** (credit program).
- **As três etapas do fluxo são renomeadas** para o processo de crédito que representam:

| Hoje | Passa a ser | O que cobre |
|---|---|---|
| `request` | `funding-request` | pedir à fonte de recursos o dinheiro de um contrato |
| `pay` | `disbursement` | liberar o dinheiro ao tomador (desembolso) |
| `recover` | `servicing` | parcelas, inadimplência, quitação e liquidação |

- `antifraud` e `notify` mantêm os nomes. A liquidação continua não sendo uma etapa (ADR 002).
- **Elegibilidade é adicionada.** É uma **política versionada**, herdada pela hierarquia como o fluxo e a carga, avaliada antes do pedido de recursos. O resultado é *elegível* ou *rejeitado com motivos*, e fica registrado nos eventos do contrato. A política em si é código no núcleo de crédito do motor; o catálogo guarda só uma **referência a ela (nome e versão)**, como faz com o fluxo. A API resolve a referência herdada e a envia no snapshot de configuração efetiva (ADR 008), e o motor avalia a política. Isso estende o ADR 002: o nó ganha uma terceira configuração herdável, com as mesmas regras (o fundo define, um nó abaixo sobrescreve, definir o mesmo valor do pai não é herdar).
- Os eventos continuam no passado, em inglês (`FlowStarted`, `InstallmentPaid`, `ContractRejected`).
- **Onde vale:** o código novo usa os nomes novos a partir deste ADR. A fixture do catálogo de teste, o registro de etapas, o ADR 002 e os enablers simulados são atualizados na mesma mudança que aceitar este ADR.

## Consequências
- O vocabulário combina com o do mercado de crédito, e cada nome de etapa diz o que acontece com o dinheiro.
- A elegibilidade ganha lugar no modelo antes de o núcleo de crédito ser escrito, então o domínio em Kotlin já nasce com ela em vez de adicioná-la depois.
- Custo: os nomes das etapas mudam na fixture compartilhada, nos testes e no registro em Go, no ADR 002, no `enablers-simulados.md` e no README. Tudo o que já usa `request`, `pay` e `recover` precisa ser renomeado uma vez.
- Custo: o vocabulário fica misto. Os níveis mantêm nomes genéricos (`program`, `product`) enquanto as etapas usam nomes de crédito, e quem é de fora do projeto pode confundir "programa" com um programa de software.
- Custo: a elegibilidade como terceira configuração herdável aumenta o ADR 002 e os comandos do catálogo (ADR 003) com mais um evento de definição.

## Alternativas consideradas
- **Renomear os níveis também (funding source, credit program, credit product, loan type):** o vocabulário mais coerente e o melhor para entrevistas. Rejeitada por enquanto porque mexe no pacote Go já mergeado, na fixture, nos IDs e em todos os ADRs, por nomes que são mais longos e não claramente melhores que `fund` e `modality`. Pode ser revista se os nomes curtos causarem confusão.
- **Manter os nomes genéricos e acrescentar só um glossário:** a mais barata, sem mudar código. Rejeitada porque o código continuaria dizendo `request`, `pay` e `recover`, o que esconde o significado de crédito que é o ponto do laboratório.
- **Modelar a elegibilidade como uma etapa do fluxo:** simples, sem mexer no ADR 002. Rejeitada porque a elegibilidade decide *se* um contrato existe e qual fluxo ele recebe, então não cabe dentro de um fluxo que só começa depois da decisão. Os motivos de rejeição também precisam de registro próprio para o replay de política (fase 7).
