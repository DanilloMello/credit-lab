# ADR 006 · Event Store, concorrência e publicação no Kafka

**Status:** aceito (nomes de tópicos são proposta)

## Contexto
O Event Store é a fonte da verdade (ADR 004). É preciso definir como os eventos são guardados, como se evita que dois comandos conflitem no mesmo agregado e como os eventos chegam ao Kafka sem polling e sem escrita dupla.

## Decisão

**Armazenamento**
- Uma tabela de eventos no **PostgreSQL**, com um stream por agregado.
- Colunas principais: posição global (sequência), `stream_id`, `version` (número do evento dentro do stream), `type`, versão do esquema do evento, `data` (JSON), `metadata` (JSON) e instante da ocorrência.
- Restrição de unicidade em `(stream_id, version)`.
- O corpo do evento é **JSON** com tipo e versão no próprio evento (ADR 004).

**Concorrência**
- **Otimista, por versão esperada.** Quem grava informa a versão que leu do stream e tenta gravar a seguinte. Se outro comando gravou antes, a restrição de unicidade falha e o comando é rejeitado (ou relido e repetido, conforme o caso).
- Comandos que tocam vários streams (o nascimento de um fundo com programa, produto e modalidade) gravam todos **na mesma transação**.
- Cada stream tem um único escritor lógico: a API para o catálogo e o Spring Batch para os contratos (ADR 004).

**Publicação (Outbox com CDC)**
- A **própria tabela de eventos funciona como outbox**: o evento é gravado e fica disponível no log de transações do Postgres, sem tabela extra e sem escrita dupla.
- O **Debezium** (no Kafka Connect) lê o log de transações do Postgres e publica no Kafka, sem polling. O Postgres roda com `wal_level=logical`.
- A **chave** da mensagem no Kafka é o `stream_id`, para manter a ordem dos eventos de cada agregado.
- A entrega é **pelo menos uma vez**, então os consumidores (a Projection, por exemplo) são idempotentes, usando `stream_id` + `version`.
- Tópicos (proposta): um para os eventos do catálogo e um para os eventos dos contratos.

## Consequências
- Só é publicado o que já foi confirmado no Postgres.
- A versão do catálogo registrada nos eventos de contrato (ADR 002) é a posição global do último evento lido. Posições de uma sequência podem ser confirmadas fora de ordem, então ela serve como marcador do que foi lido, e não como prova de que nada anterior ficou de fora.
- Há dois componentes a mais para subir no kind: o Kafka Connect com o Debezium e o Postgres com replicação lógica.
- Conflitos de concorrência passam a ser um erro esperado, tratado no comando.

## Alternativas consideradas
- **Polling da tabela de eventos:** descartado, por escolha explícita e por latência e carga desnecessárias.
- **Tabela de outbox separada:** descartada, porque a tabela de eventos já cumpre esse papel.
- **Publicar no Kafka direto da aplicação:** descartado, porque pularia o Event Store e cria escrita dupla (ADR 004).
- **Bloqueio pessimista por stream:** descartado, porque a contenção por stream é baixa e o otimista é o padrão em event sourcing.

## A validar
Debezium rodando no kind, com Postgres em replicação lógica (backlog SP-03).
