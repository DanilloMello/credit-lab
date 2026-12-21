# ADR 005 · Carga em lote por bucket

**Status:** aceito

## Contexto
Os contratos entram no sistema por carga de arquivo, em cenários pequenos e grandes (para medir desempenho). O jeito de receber o arquivo pode variar por nó da hierarquia, e o arquivo pode ficar grande (no futuro, 2 GB).

## Decisão
- O arquivo é colocado num **bucket S3** (AWS Emulator). O S3 avisa por uma **fila SQS** de notificação.
- O **prefixo da chave** é o caminho do nó (por exemplo, `F1/P1/...`). A **máscara do nome** indica o layout e o tratamento.
- A **Integração** lê a notificação, identifica o nó pelo prefixo e o layout pela máscara, e **valida a estrutura** do arquivo. Se a estrutura for inválida, rejeita o arquivo inteiro.
- Depois de validar, a Integração publica a mensagem leve **`ArquivoRecebido`** (em Avro) com o tipo de carga, o bucket, a chave, o tamanho, o `etag` e a versão do catálogo. **O conteúdo nunca viaja pelo Kafka** (claim check).
- O **Spring Batch** consome `ArquivoRecebido`, pega a configuração efetiva no snapshot **daquela versão do catálogo** (ADR 008), a fixa para o arquivo e **lê o arquivo do bucket em blocos (chunks)**, sem carregá-lo inteiro na memória. Cada linha vira eventos no stream do contrato. Contratos que já existem são tratados como duplicados.
- A versão do catálogo é um **parâmetro do job**, então uma retomada depois de uma queda usa a mesma configuração da primeira execução.
- A **idempotência** da carga usa `bucket + chave + etag`, porque a notificação do S3 é entregue pelo menos uma vez.
- Layouts: **posicional/v1** e **posicional/v2**, com ou sem tratamento (por exemplo, gzip). O tratamento acontece antes da leitura do layout.
- Cada linha traz: `contrato_id`, `fundo_id`, `programa_id`, `produto_id`, `modalidade_id` e `cd_retorno` (o código que define como os enablers simulados respondem).
- O Spring Batch publica o progresso no Redis Stream durante a leitura.
- A **carga** é uma configuração herdável do nó, como o fluxo (ADR 002): o fundo define o padrão, e qualquer nó pode sobrescrever.

## Consequências
- O Kafka nunca carrega o conteúdo do arquivo, só o aviso e o link.
- O desenho já aceita arquivos grandes, porque a leitura é em fluxo e o tamanho do chunk é configurável.
- Um arquivo repetido (mesmo `etag`) não é processado duas vezes.
- O emulador guarda o estado em memória. Para o teste de 2 GB, o consumo de memória precisa ser verificado antes (backlog SP-02).

## Alternativas consideradas
- **Enviar o conteúdo do arquivo pelo Kafka:** descartado, pelo tamanho e porque o Kafka não é lugar de arquivo grande.
- **Upload por REST:** descartado, porque a entrada por arquivo em bucket é o padrão de integração externa que queremos estudar.
- **Validar linha a linha e isolar linhas inválidas (quarentena):** fica para depois (backlog DT-01).

## Em aberto
Política de retomada quando uma carga falha no meio (backlog DT-05).
