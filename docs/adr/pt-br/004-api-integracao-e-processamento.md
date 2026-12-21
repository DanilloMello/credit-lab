# ADR 004 · API, Integração e processamento dos contratos

**Status:** aceito

## Contexto
É preciso definir quem faz o quê entre o front, o BFF, a API, a Integração, o Kafka e o processamento dos contratos, e quais formatos circulam em cada ponto.

## Decisão

**Componentes**
- **Front (React):** o usuário escolhe contratos de um mesmo fluxo, monta o cenário (sucesso ou falha em cada etapa) e inicia o fluxo.
- **BFF (Go):** autenticação, autorização e entrega do progresso por SSE. Sem regra de negócio.
- **API (Go):** recebe do front, por REST, a requisição que inicia o fluxo dos contratos, valida e chama a Integração **por REST**. Atende as leituras, cadastra o catálogo (ADR 003) e serve o snapshot de configuração efetiva por versão (ADR 008). É a única que grava os eventos do catálogo.
- **Integração (Go):** a porta de entrada. Recebe REST (inclusive a chamada da API) e arquivos posicionais (ADR 005), valida o formato, **converte para mensagens Avro** e publica no Kafka. Responde `202` à API depois de publicar, sem esperar o processamento.
- **Spring Batch (Kotlin, na JVM 25):** é o **motor de fluxos**: consome as mensagens, busca na API a versão do snapshot que cada mensagem informa (ADR 008), decide a elegibilidade (ADR 007), fixa o fluxo do contrato (ADR 002), executa as etapas em ordem chamando os enablers simulados e **grava os eventos do contrato** no Event Store. É o único que grava eventos de contrato. Publica o progresso no Redis Stream.
- **Projection (Go):** consome os eventos e monta o modelo de leitura no MongoDB. É a única que escreve no MongoDB.

**Formatos**
- Mensagens que a Integração publica no Kafka: **Avro**, com Schema Registry. É o contrato entre Go e Kotlin. Toda mensagem traz a **versão do catálogo** com que deve ser processada: a Integração pede a mais recente à API quando aceita a requisição ou o arquivo.
- Eventos de domínio: **JSON** com tipo e versão no próprio evento.
- Entradas externas: REST e arquivo posicional. Webhook fica para depois.

**Saída para os enablers (chamados pelo Spring Batch, conforme a etapa do fluxo)**
- Os enablers representam sistemas externos: o canal é **REST ou arquivo**, tanto em `funding-request` quanto em `disbursement`.

**Fonte da verdade**
- Tudo que decide algo no processamento fica no **Event Store** (PostgreSQL). O MongoDB é derivado, e o Kafka é só transporte. O Kafka nunca é a origem de um fato.
- O progresso em tempo real é efêmero (Redis Stream → BFF → SSE) e não vira evento de domínio.

## Consequências
- Há uma única porta de entrada para tudo que chega de fora, e o resto do sistema só vê mensagens Avro.
- A Integração precisa de uma chave de idempotência (por exemplo, o id da solicitação), porque a API pode repetir a chamada se a publicação no Kafka falhar.
- Entre o `202` e o processamento não existe evento do contrato. Nesse intervalo o dashboard mostra "em processamento", vindo do Redis.
- O Schema Registry é um componente a mais para subir no kind.

## Alternativas consideradas
- **A API publica direto no Kafka:** descartada, para manter a Integração como única porta de entrada e simular uma chamada externa.
- **Só a API escreve eventos (inclusive de contrato):** descartada, porque o processamento em volume fica no Spring Batch.
- **Avro em todos os eventos:** descartado. Em event sourcing o padrão é guardar o evento como JSON, que é legível e fácil de depurar.
- **Motor em Java:** possível, porque a JVM e o Spring Batch são os mesmos. O Kotlin foi escolhido para estudar a linguagem neste projeto, com a mesma base de outro projeto do autor: Gradle com Kotlin DSL, versões fixadas em `libs.versions.toml` e toolchain Java 25.
- **EventBridge e Step Functions no lugar de Kafka e Spring Batch:** fica como experimento futuro (backlog DT-18).

## Ver também
O armazenamento dos eventos, o controle de concorrência e a publicação no Kafka (Outbox com Debezium) estão no ADR 006.
