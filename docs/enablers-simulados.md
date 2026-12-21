# Enablers simulados

Os enablers representam sistemas externos e não chamam nada de verdade. Cada um espera um tempo, registra um texto fictício e devolve sucesso ou falha. Não há dinheiro, juros nem parcelas. Este documento lista as etapas do motor, os códigos de retorno, os estados do contrato e os textos.

## Como o fluxo roda

1. O usuário inicia o fluxo de um contrato (pela tela de solicitação).
2. O motor (Spring Batch) pega no snapshot da API a configuração já resolvida (ADR 008) e decide a **elegibilidade** (ADR 007). Se o contrato for aprovado, **fixa** o fluxo: grava no `FluxoIniciado` o nome, a versão, as etapas e a versão do catálogo usada. Se for rejeitado, grava os motivos e para aqui. Se o fluxo do nó mudar depois, o contrato continua no fluxo com que começou.
3. O motor executa as etapas em ordem. Cada etapa chama o seu enabler.
4. A **primeira falha para o fluxo**. Não há nova tentativa automática.
5. A etapa `booking` cria as parcelas e deixa o contrato **ativo**. Ele é **liquidado** quando a última parcela é paga. Num fluxo sem `booking`, é liquidado quando o fluxo termina.

## Como o enabler decide

O contrato carrega um código de retorno, `cd_retorno`, com **uma posição por etapa**, na ordem do fluxo. Em cada posição, `0` é sucesso e `1` é falha. O enabler olha a posição da sua etapa e responde de acordo.

Como os fluxos têm tamanhos diferentes, o código também tem:

| Fluxo | cd_retorno | Resultado |
|---|---|---|
| `padrao/v1` (3 etapas) | `000` | Ativo |
| `padrao/v1` | `010` | Falha em disbursement |
| `antifraude/v1` (5 etapas) | `00000` | Ativo |
| `antifraude/v1` | `01000` | Falha na antifraude |
| `pagamento-direto/v1` (2 etapas) | `01` | Falha em disbursement |

Regras:
- Posições depois da primeira falha são ignoradas (`110` faz o mesmo que `100`).
- Posições que faltam contam como sucesso, e posições a mais são ignoradas. Assim `0` sozinho vale para qualquer fluxo e significa "tudo certo". Validar o tamanho de verdade entra com a validação linha a linha (backlog DT-01).
- Cada posição tem espaço para outros resultados no futuro (por exemplo, `2` para demora excessiva).

O código vem em cada linha do arquivo de carga (o valor inicial do contrato), e o usuário pode trocá-lo ao iniciar o fluxo.

## Cenário montado pelo usuário

Na tela de solicitação, o usuário escolhe contratos de **um mesmo fluxo**. A tela mostra as etapas desse fluxo, e o usuário marca sucesso ou falha em cada uma. Ao marcar falha numa etapa, as seguintes ficam desabilitadas, porque o fluxo para ali. O front gera a descrição do que vai acontecer, por exemplo: "Solicita com sucesso e falha na antifraude. O contrato termina em Falhou na etapa antifraude."

Salvar cenários com nome para reutilizar fica para depois (backlog DT-20).

## Estados do contrato

| Estado | Quando |
|---|---|
| Carregado | O contrato entrou pela carga |
| Em andamento (etapa X) | O fluxo começou e a etapa X é a atual |
| Falhou na etapa X | A etapa X falhou, e o fluxo parou |
| Rejeitado | A política de elegibilidade reprovou, e o fluxo não começou |
| Ativo | O fluxo terminou e há parcelas a pagar |
| Liquidado | A última parcela foi paga, ou o fluxo sem `booking` terminou |

## Eventos do contrato (proposta)

| Evento | Conteúdo principal |
|---|---|
| `ContratoCarregado` | caminho, número e `cd_retorno` da linha |
| `ContratoAprovado` / `ContratoRejeitado` | política e versão, versão do catálogo, fatos avaliados e, na rejeição, os motivos |
| `FluxoIniciado` | fluxo e versão, etapas resolvidas, posição do catálogo e `cd_retorno` usado |
| `EtapaConcluida` | etapa, implementação, resposta do enabler e tempo |
| `EtapaFalhou` | etapa, implementação, resposta do enabler e tempo |
| `ContratoAtivado` (`ContractBooked`) | cronograma de parcelas |
| `ParcelaPaga` | número, data, valor, multa e mora |
| `ContratoLiquidado` | instante da liquidação |

## Linha do arquivo de carga

Cada linha traz: `contrato_id`, `fundo_id`, `programa_id`, `produto_id`, `modalidade_id` e `cd_retorno`. Os campos de fundo a modalidade são os códigos do catálogo (F1, P1, PR1, M1), e o caminho do nó é a composição deles.

## Formato da linha de registro

```
<ETAPA> | <caminho> #<número> | <mensagem>
```

Exemplo: `FUNDING-REQUEST | F1-P1-PR1-M1 #42 | Envio de solicitação ao Fundo (REST)`

## Comportamento de cada enabler

1. Registra a mensagem de início.
2. Espera um tempo de requisição simulado, para parecer uma chamada externa.
3. Devolve sucesso ou falha, com o texto de resposta e o tempo gasto, por exemplo `Fundo respondeu: solicitação aceita (412 ms)`.

Tempos ilustrativos:

| Implementação | Faixa de tempo |
|---|---|
| qualquer `rest` | 200 a 800 ms |
| qualquer `arquivo` | 1 a 3 s |
| booking (qualquer) | 100 a 400 ms |
| antifraude `analise/v1` | 500 ms a 1,5 s |
| carga | proporcional ao tamanho do arquivo |

## Textos por etapa

### funding-request

| Implementação | Sucesso | Falha |
|---|---|---|
| `rest` | Envio de solicitação ao Fundo (REST)<br>Fundo respondeu: solicitação aceita | Envio de solicitação ao Fundo (REST)<br>Fundo respondeu: solicitação recusada |
| `arquivo` | Arquivo de solicitação gerado e enviado ao Fundo<br>Fundo confirmou o recebimento do arquivo | Arquivo de solicitação gerado e enviado ao Fundo<br>Fundo rejeitou o arquivo |

### disbursement

| Implementação | Sucesso | Falha |
|---|---|---|
| `rest` | Envio de ordem de pagamento ao Fundo (REST)<br>Fundo respondeu: pagamento confirmado | Envio de ordem de pagamento ao Fundo (REST)<br>Fundo respondeu: pagamento recusado |
| `arquivo` | Arquivo de pagamento gerado e enviado ao Fundo<br>Fundo confirmou o recebimento do arquivo | Arquivo de pagamento gerado e enviado ao Fundo<br>Fundo rejeitou o arquivo |

### booking

| Implementação | Sucesso | Falha |
|---|---|---|
| `parcelado/v1` | Registro do contrato parcelado solicitado (v1)<br>Cronograma criado (v1) | Registro do contrato parcelado solicitado (v1)<br>Registro recusado (v1) |
| `parcelado/v2` | Registro do contrato parcelado solicitado (v2)<br>Cronograma criado (v2) | Registro do contrato parcelado solicitado (v2)<br>Registro recusado (v2) |
| `parcela-unica` | Registro do contrato em parcela única solicitado<br>Parcela única criada | Registro do contrato em parcela única solicitado<br>Registro recusado |

### antifraude

| Implementação | Sucesso | Falha |
|---|---|---|
| `analise/v1` | Análise antifraude enviada ao bureau (REST)<br>Bureau respondeu: risco baixo | Análise antifraude enviada ao bureau (REST)<br>Bureau respondeu: risco alto, contrato bloqueado |

### notificar

| Implementação | Sucesso | Falha |
|---|---|---|
| `rest` | Notificação enviada ao Fundo (REST)<br>Fundo confirmou a notificação | Notificação enviada ao Fundo (REST)<br>Fundo não confirmou a notificação |

Ao final de um fluxo bem-sucedido, o motor registra `Contrato ativo`, ou `Contrato liquidado` se o fluxo não tem `booking`.

### Carga

O tratamento (por exemplo, gzip) acontece antes da leitura do layout.

| Implementação | Sucesso | Falha |
|---|---|---|
| tratamento gzip | Arquivo descompactado (gzip) | Arquivo gzip inválido |
| `posicional/v1` | Layout posicional (v1) reconhecido<br>Arquivo lido em blocos | Estrutura posicional (v1) inválida |
| `posicional/v2` | Layout posicional (v2) reconhecido<br>Arquivo lido em blocos | Estrutura posicional (v2) inválida |

Na entrada do arquivo, a Integração registra: `Arquivo recebido: <bucket>/<chave>` e, depois de validar a estrutura, `Evento de carga publicado`. Ao final, o Spring Batch registra: `Carga concluída: <n> contratos`.

## Exemplos de linha do tempo

Contrato `F1-P1-PR1-M1 #42`, fluxo `padrao/v1` (herdado de F1), `cd_retorno` = `000`:

```
FLUXO           | F1-P1-PR1-M1 #42 | Fluxo padrao/v1 iniciado (3 etapas)
FUNDING-REQUEST | F1-P1-PR1-M1 #42 | Envio de solicitação ao Fundo (REST)
FUNDING-REQUEST | F1-P1-PR1-M1 #42 | Fundo respondeu: solicitação aceita (412 ms)
DISBURSEMENT    | F1-P1-PR1-M1 #42 | Envio de ordem de pagamento ao Fundo (REST)
DISBURSEMENT    | F1-P1-PR1-M1 #42 | Fundo respondeu: pagamento confirmado (355 ms)
BOOKING         | F1-P1-PR1-M1 #42 | Registro do contrato parcelado solicitado (v1)
BOOKING         | F1-P1-PR1-M1 #42 | Cronograma criado (v1) (231 ms)
FLUXO           | F1-P1-PR1-M1 #42 | Contrato ativo
```

Contrato `F2-P2-PR1-M1 #7`, fluxo `antifraude/v1` (definido em F2-P2-PR1), `cd_retorno` = `01000`:

```
FLUXO           | F2-P2-PR1-M1 #7 | Fluxo antifraude/v1 iniciado (5 etapas)
FUNDING-REQUEST | F2-P2-PR1-M1 #7 | Envio de solicitação ao Fundo (REST)
FUNDING-REQUEST | F2-P2-PR1-M1 #7 | Fundo respondeu: solicitação aceita (388 ms)
ANTIFRAUDE      | F2-P2-PR1-M1 #7 | Análise antifraude enviada ao bureau (REST)
ANTIFRAUDE      | F2-P2-PR1-M1 #7 | Bureau respondeu: risco alto, contrato bloqueado (1104 ms)
```

O contrato fica em Falhou na etapa antifraude, e as etapas seguintes não acontecem. A diferença entre as duas linhas do tempo mostra a herança escolhendo fluxos diferentes, com etapas que um tem e o outro não.
