# ADR 007 · Mapa de domínio de crédito

**Status:** aceito

## Contexto
O projeto nasceu como um laboratório de arquitetura de eventos, então as palavras do processo eram genéricas: um fluxo com as etapas `request`, `pay` e `recover`. O crédito tem um nome para cada uma delas, e há um conceito que o laboratório ainda não modela: decidir quem pode receber crédito. Dar nomes como os do mercado de crédito deixa o código legível para quem vem de banco, e faz os posts e o README dizerem o que o sistema realmente faz. O código do catálogo em Go já usa `fund`, `program`, `product` e `modality`, e o núcleo de crédito em Kotlin ainda não tem código, então este é o momento mais barato para fechar o vocabulário.

## Decisão
- **Os níveis do catálogo mantêm os nomes:** fundo (`fund`), programa (`program`), produto (`product`) e modalidade (`modality`). São curtos, já estão no código, nos IDs (`F1-P1-PR1-M1`) e na fixture, e "fundo" é um termo real de crédito. Em texto corrido, o fundo é a **fonte de recursos** (funding source) e o programa é um **programa de crédito** (credit program).
- **As três etapas do fluxo são renomeadas** para o processo de crédito que representam:

| Antes | Agora | O que cobre |
|---|---|---|
| `request` | `funding-request` | pedir à fonte de recursos o dinheiro de um contrato |
| `pay` | `disbursement` | liberar o dinheiro ao tomador (desembolso) |
| `recover` | `booking` | criar o cronograma de pagamento e ativar o contrato |

- `antifraud` e `notify` mantêm os nomes.
- **Servicing não é uma etapa.** É o que acontece depois do fluxo, durante meses: parcelas, inadimplência e quitação. O fluxo concede o crédito e termina; o contrato fica **ativo** e é **liquidado** quando a última parcela é paga. Um fluxo sem `booking` (`direct-payment/v1`) não cria parcelas, então o contrato é liquidado quando o fluxo termina.
- **A elegibilidade é adicionada**, como uma decisão tomada antes de o fluxo começar:
  - A **política é dado**, versionada e imutável como um fluxo: um nome, uma versão e os seus limites (idade, renda, comprometimento, score, principal). É cadastrada no catálogo (ADR 003). Como os limites são avaliados é código, no núcleo de crédito do motor.
  - É uma **terceira configuração herdável** (ADR 002). A API a resolve e a envia no snapshot **com os limites** (ADR 008), então o motor não consulta mais nada.
  - O resultado é *aprovado* ou *rejeitado com todos os motivos*. O `FlowStarted` só vem depois de uma aprovação.
  - **Os dois resultados são registrados** no stream do contrato (`ContractApproved`, `ContractRejected`), com o nome e a versão da política, a versão do catálogo e os **fatos avaliados**: idade, renda, score, principal e parcela. Sem os fatos, e sem os contratos rejeitados, o replay de política (fase 7) não tem o que comparar.
- Os eventos continuam no passado, em inglês (`ContractApproved`, `ContractRejected`, `FlowStarted`, `ContractBooked`, `InstallmentPaid`, `ContractSettled`).
- **Onde vale:** os ADRs 002 a 005, o documento do catálogo de teste, os enablers simulados e os READMEs mudam junto com o aceite deste ADR. A fixture `testdata/catalogue.json` ainda tem os nomes antigos das etapas: ela muda junto com o teste em Go, escrito à mão, que cadastra um fluxo contra ela (backlog, fase 2).

## Consequências
- O vocabulário combina com o do mercado de crédito, e cada nome de etapa diz o que acontece com o dinheiro.
- A elegibilidade ganha lugar no modelo antes de o núcleo de crédito ser escrito, então o domínio em Kotlin já nasce com ela em vez de adicioná-la depois.
- Uma política nova é um cadastro, sem deploy, e a fase 7 pode comparar duas versões sobre os fatos já registrados.
- Custo: os nomes das etapas mudam na fixture compartilhada, nos ADRs, no `enablers-simulados.md` e no README.
- Custo: o vocabulário fica misto. Os níveis mantêm nomes genéricos (`program`, `product`) enquanto as etapas usam nomes de crédito, e quem é de fora do projeto pode confundir "programa" com um programa de software.
- Custo: a elegibilidade como terceira configuração herdável aumenta o catálogo em Go, a fixture e os comandos do catálogo (ADR 003).
- Custo: um **tipo** novo de regra ainda exige código, no motor e no formato da política.
- Custo: a linha do arquivo de carga (ADR 005) ainda não traz os dados do solicitante nem as condições do crédito. Os layouts ganham esses campos na fase 4.
- Custo: idade, renda e score ficam num evento que nunca é apagado. Os dados aqui são fictícios; com pessoas reais seria preciso uma resposta ao direito de eliminação (LGPD), como criptografia com uma chave por pessoa.

## Alternativas consideradas
- **Renomear os níveis também (funding source, credit program, credit product, loan type):** o vocabulário mais coerente e o melhor para entrevistas. Rejeitada por enquanto porque mexe no pacote Go já mergeado, na fixture, nos IDs e em todos os ADRs, por nomes que são mais longos e não claramente melhores que `fund` e `modality`. Pode ser revista se os nomes curtos causarem confusão.
- **Manter os nomes genéricos e acrescentar só um glossário:** a mais barata, sem mudar código. Rejeitada porque o código continuaria dizendo `request`, `pay` e `recover`, o que esconde o significado de crédito que é o ponto do laboratório.
- **Modelar a elegibilidade como uma etapa do fluxo:** simples, sem mexer no ADR 002. Rejeitada porque a elegibilidade decide *se* o fluxo começa, então não cabe dentro dele. A decisão também precisa de registro próprio para o replay de política (fase 7).
- **Política como código no motor, só com o nome no catálogo:** sem limites para cadastrar nem enviar. Rejeitada porque cada limite novo exigiria um deploy, que é o que o catálogo existe para evitar, e o motor e a API teriam que combinar os nomes.
- **`servicing` como última etapa:** o primeiro rascunho deste ADR. Rejeitada porque uma etapa dá sucesso ou falha dentro de uma execução do fluxo, enquanto o servicing dura o tempo do contrato.
