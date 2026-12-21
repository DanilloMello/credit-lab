# ADR 002 · Fluxos dinâmicos e herança de configuração

**Status:** aceito. O item sobre como o processamento lê o catálogo é substituído em parte pelo ADR 008 (proposto).

## Contexto
Cada ramo da hierarquia (fundo, programa, produto, modalidade) pode precisar de um processamento diferente: não só variações das mesmas etapas, mas etapas e enablers que outros ramos não têm. Um nó novo deve começar a funcionar apenas com um cadastro, sem código novo, herdando o que o pai definiu.

## Decisão

**Registro de etapas (código)**
- As etapas que o motor sabe executar, e as implementações de cada uma, vivem em código no Spring Batch: por exemplo `solicitar` (`rest`, `arquivo`), `pagar`, `recuperar`, `antifraude` e `notificar`.
- A API conhece só os nomes, para validar os cadastros. Os nomes precisam coincidir nos dois lados.

**Biblioteca de fluxos (dados)**
- Um **fluxo** é uma lista **ordenada e linear** de etapas, cada uma com a sua implementação. Exemplo: `padrao/v1` = solicitar(rest) → pagar(rest) → recuperar(parcelado/v1).
- Cada fluxo tem **nome e versão** e é **imutável** depois de cadastrado. Mudar um fluxo é cadastrar uma versão nova.
- A liquidação não é uma etapa: acontece sozinha quando todas as etapas do fluxo dão sucesso.

**Configuração do nó e herança**
- Cada nó tem duas configurações herdáveis: o **fluxo** (referência a nome e versão) e a **carga** (layout e tratamento do arquivo).
- **O fundo define as duas.** Elas são o padrão para tudo abaixo.
- Um nó abaixo do fundo pode **sobrescrever** o fluxo, a carga ou as duas. O que não sobrescreve, herda do pai mais próximo que definiu.
- A herança é do **fluxo inteiro**: um nó não insere nem remove etapas do fluxo do pai, ele aponta para outro fluxo.
- **Definir igual ao pai não é herdar**: a definição é própria e não acompanha mudanças do pai.
- A herança é **dinâmica**: se o fundo passa a apontar para outro fluxo, quem herda muda junto. Quem aponta para `padrao/v1` não muda quando `padrao/v2` é cadastrado.

**Fixação no contrato**
- O fluxo é resolvido e **fixado no início do fluxo do contrato** e registrado no evento `FluxoIniciado`, com nome, versão, etapas e a posição do catálogo usada. Um contrato nunca muda de fluxo no meio.
- A carga é resolvida e fixada na chegada de cada arquivo.
- O processamento **lê o catálogo do Event Store**, a fonte da verdade, e resolve a herança em memória (o ADR 008 propõe que a API a resolva e que o motor consuma um snapshot versionado). O MongoDB guarda a configuração efetiva, com a origem de cada valor, só para exibição.

## Consequências
- Um ramo pode ter um processamento completamente diferente (mais etapas, menos etapas, enablers próprios) só com cadastro.
- Vários ramos compartilham o mesmo fluxo sem repetir a definição.
- Os eventos e os estados do contrato passam a ser genéricos por etapa (`EtapaConcluida`, `EtapaFalhou`), e as telas mostram as etapas do fluxo do contrato.
- O `cd_retorno` tem uma posição por etapa e um tamanho que varia com o fluxo.
- Uma etapa nova exige código no motor e o nome na API. Um fluxo novo, não.

## Alternativas consideradas
- **Fluxo fixo com variações por etapa:** era o desenho anterior. Descartado porque não permite etapas que só um ramo tem.
- **Fluxo definido inline em cada nó:** descartado, porque repete a mesma definição em vários nós e não tem identidade nem versão.
- **Herança por etapa (o filho insere ou troca etapas no fluxo do pai):** descartada, porque ordem e conflitos ficam difíceis de entender e testar.
- **Ramificações e etapas em paralelo:** ficam para depois (backlog DT-21). Isso já é um motor de BPMN.
- **Motores prontos (Temporal, Camunda, Conductor, Step Functions):** ficam para a evolução de cloud (backlog DT-18). Nenhum resolve a herança pela hierarquia, que continua sendo do catálogo.
- **Ler a configuração do MongoDB no processamento:** descartado, porque o modelo de leitura é eventualmente consistente.
