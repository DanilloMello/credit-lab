<div align="center">

# Credit Lab

**Um motor de contratos de crédito construído como laboratório:** Event Sourcing, lote de alto volume, CQRS, Outbox por CDC e fluxos de processamento que mudam por configuração, sem código novo.

[English](README.md) · **Português**

![Status](https://img.shields.io/badge/status-fases%202%2C%203%2C%204%20em%20andamento-f59e0b)
![Go](https://img.shields.io/badge/Go-1.27-00ADD8?logo=go&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Spring Batch](https://img.shields.io/badge/Spring%20Batch-Boot%204.2-6DB33F?logo=spring&logoColor=white)
![Kubernetes](https://img.shields.io/badge/Kubernetes-kind-326CE5?logo=kubernetes&logoColor=white)
![Terraform](https://img.shields.io/badge/Terraform-4%20módulos-844FBA?logo=terraform&logoColor=white)
![AWS](https://img.shields.io/badge/AWS%20Emulator-S3%20%2B%20SQS-FF9900?logo=amazonwebservices&logoColor=white)

</div>

---

## Sumário

- [O que é](#o-que-é)
- [O que se quer provar](#o-que-se-quer-provar)
- [A arquitetura em movimento](#a-arquitetura-em-movimento)
- [Componentes](#componentes)
- [Os três fluxos](#os-três-fluxos)
- [O domínio](#o-domínio)
- [Onde o projeto está](#onde-o-projeto-está)
- [Como rodar](#como-rodar)
- [Roteiro](#roteiro)
- [Evolução arquitetural (backlog)](#evolução-arquitetural-backlog)
- [Decisões registradas (ADRs)](#decisões-registradas-adrs)
- [Estrutura do repositório](#estrutura-do-repositório)
- [Como o projeto é conduzido](#como-o-projeto-é-conduzido)

---

## O que é

Credit Lab é um **motor de administração de contratos de crédito** construído para estudo e portfólio. Os dados são inventados, mas o desenho tem os problemas que aparecem em sistemas reais de crédito e de processamento em lote:

- Um **catálogo em árvore** (fundo → programa → produto → modalidade) em que cada ramo pode ter um **processamento diferente**: mais etapas, menos etapas, integrações próprias.
- **Regras de crédito** como funções puras: cronogramas Price e SAC, multa e mora, faixas de atraso e uma política de elegibilidade versionada.
- **Contratos** que entram por **carga de arquivo** num bucket, em volume, e percorrem um fluxo de etapas que chamam sistemas externos.
- Uma tela que acompanha tudo **em tempo real**.

Os sistemas externos (os *enablers*) são **simulados**: esperam um tempo e respondem sucesso ou falha conforme um código (`cd_retorno`) que o próprio usuário escolhe. Assim dá para montar qualquer cenário, inclusive os de falha, e observar como a arquitetura se comporta.

> **O que roda hoje:** a infraestrutura local, os serviços respondendo ao health check, a herança do catálogo como código Go testado e as regras de crédito como código Kotlin testado. O motor ainda não chama essas regras, o Postgres roda no cluster com a tabela de eventos, mas nenhum serviço em execução grava nela ainda, e Kafka, Debezium, MongoDB e Redis ainda não estão no cluster. Este README descreve o desenho final; [Onde o projeto está](#onde-o-projeto-está) diz o que já existe.

---

## O que se quer provar

O projeto existe para testar, com código rodando, as hipóteses abaixo. Cada uma tem uma decisão registrada em ADR e um ponto do roteiro em que ela será validada.

| Hipótese | Como o projeto a põe à prova |
|---|---|
| **O Event Store pode ser a única fonte da verdade** | Tudo o que decide algo é lido do PostgreSQL. O MongoDB é derivado, e o Kafka é só transporte. |
| **Dá para publicar eventos sem escrita dupla e sem polling** | A própria tabela de eventos é o outbox; o Debezium lê o log de transações (CDC) e publica no Kafka. |
| **Um fluxo novo não precisa de código novo** | Fluxos são dados versionados, herdados pela hierarquia. Um ramo muda de processamento só com cadastro. |
| **Um contrato nunca muda de fluxo no meio** | A API resolve o fluxo, e o motor o fixa no evento `FluxoIniciado`, com a versão do snapshot de configuração usado. |
| **Arquivos grandes não passam pelo broker** | *Claim check*: pelo Kafka só viaja o link; o Spring Batch lê o arquivo do bucket em blocos. |
| **Entrega "pelo menos uma vez" é segura** | Consumidores idempotentes (`stream_id` + `version`; `bucket` + `chave` + `etag` na carga). |
| **Go e Kotlin conversam por um contrato explícito** | Mensagens em Avro com Schema Registry entre a Integração (Go) e o motor (Kotlin). |
| **A infraestrutura sobe do zero com um comando** | Kubernetes local (kind), AWS Emulator e Terraform em módulos, orquestrados por `up.sh`. |

---

## A arquitetura em movimento

A animação percorre os três fluxos principais. Cada cor é uma zona de responsabilidade, e o pulso num componente indica que ele acabou de receber algo.

<p align="center">
  <img src="docs/assets/arquitetura-fluxos.svg" alt="Animação dos três fluxos da arquitetura: cadastro no catálogo, início do fluxo de um contrato e carga por arquivo" width="100%">
</p>

> A versão interativa, com pausa, passo a passo e velocidade, está em [`docs/arquitetura.html`](docs/arquitetura.html). Baixe e abra no navegador.

---

## Componentes

| Zona | Componente | Tecnologia | Papel |
|---|---|---|---|
| Entrada | **Front** | Página única servida pelo BFF | Monta o cenário (sucesso ou falha por etapa), inicia o fluxo e acompanha o dashboard. |
| Entrada | **BFF** | Go | Autenticação, autorização e progresso em tempo real por SSE. Sem regra de negócio. |
| Escrita | **API** | Go | Recebe por REST, valida e chama a Integração. Cadastra o catálogo: é a **única** que grava eventos do catálogo. Resolve a herança e serve o **snapshot da configuração efetiva**, em Avro, pela versão. |
| Escrita | **Event Store** | PostgreSQL | Fonte da verdade. Um stream por agregado, concorrência otimista por versão, eventos em JSON. |
| Integração | **Integração** | Go | A porta de entrada: recebe REST e arquivos posicionais, valida e publica em **Avro** no Kafka, com a versão do catálogo a usar. Responde `202`. |
| Integração | **Bucket + fila** | S3 + SQS (AWS Emulator) | O arquivo cai no bucket e o S3 avisa por uma fila, com DLQ após 3 tentativas. |
| Mensageria | **Kafka + Schema Registry** | Kafka, Avro | Transporte. Nunca é a origem de um fato. |
| Mensageria | **Debezium** | Kafka Connect, CDC | Lê o log de transações do Postgres e publica os eventos, com o `stream_id` como chave. |
| Processamento | **Spring Batch** | Kotlin, Spring Boot 4, JVM 25 | O **motor de fluxos**: busca o snapshot da versão que vem na mensagem, decide a elegibilidade, fixa o fluxo, chama os enablers e grava os eventos do contrato. Nunca resolve herança. |
| Processamento | **Enablers** | simulados (REST e arquivo) | Os sistemas externos. Respondem conforme a posição da etapa no `cd_retorno`. |
| Leitura | **Projection** | Go | Consome os eventos e monta o modelo de leitura, incluindo a configuração efetiva de cada nó. |
| Leitura | **MongoDB** | MongoDB | Modelo de leitura para as telas. Mostra, mas não decide nada. |
| Tempo real | **Redis Stream** | Redis | Progresso efêmero até o dashboard. Não vira evento de domínio. |

**Um escritor por agregado:** a API grava o catálogo, o Spring Batch grava os contratos e a Projection escreve no MongoDB. Ninguém escreve no que é do outro.

---

## Os três fluxos

<details open>
<summary><b>1 · Cadastrar no catálogo</b>: um fundo nasce com programa, produto e modalidade numa transação</summary>

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuário / seed
    participant API as API (Go)
    participant ES as Event Store (Postgres)
    participant DBZ as Debezium
    participant K as Kafka
    participant P as Projection (Go)
    participant M as MongoDB
    U->>API: CadastrarFundo (com fluxo, carga e política de elegibilidade)
    API->>API: valida nascimento mínimo, códigos e se o fluxo e a política existem
    API->>ES: FundoCadastrado, ProgramaCadastrado,<br/>ProdutoCadastrado, ModalidadeCadastrada (1 transação)
    ES-->>DBZ: log de transações (WAL)
    DBZ->>K: eventos do catálogo (chave = stream_id)
    K->>P: consome
    P->>M: configuração efetiva de cada nó, com a origem de cada valor
```
</details>

<details>
<summary><b>2 · Iniciar o fluxo de um contrato</b>: o usuário monta o cenário e acompanha em tempo real</summary>

```mermaid
sequenceDiagram
    autonumber
    actor F as Front
    participant B as BFF
    participant API as API
    participant I as Integração
    participant K as Kafka
    participant SB as Spring Batch
    participant E as Enabler
    participant ES as Event Store
    participant R as Redis Stream
    F->>B: inicia fluxo (contratos + cd_retorno)
    B->>API: REST (autenticado)
    API->>I: REST
    I->>API: última versão do catálogo?
    I->>K: mensagem Avro (com a versão do catálogo)
    I-->>API: 202 Accepted
    K->>SB: consome
    SB->>API: snapshot dessa versão (em cache)
    SB->>ES: ContratoAprovado (ou ContratoRejeitado, e para aqui)
    SB->>ES: FluxoIniciado (fluxo fixado a partir do snapshot)
    loop cada etapa do fluxo
        SB->>E: chama o enabler da etapa
        E-->>SB: sucesso ou falha (posição do cd_retorno)
        SB->>ES: EtapaConcluida / EtapaFalhou
        SB->>R: progresso
        R-->>B: lê o stream
        B-->>F: SSE
    end
    Note over SB,ES: o booking cria as parcelas (ContratoAtivado) e o contrato fica ativo.<br/>ContratoLiquidado vem quando a última parcela é paga
    Note over ES,F: Debezium → Kafka → Projection → MongoDB atualiza o dashboard
```
</details>

<details>
<summary><b>3 · Carga por arquivo</b>: o conteúdo nunca viaja pelo Kafka</summary>

```mermaid
sequenceDiagram
    autonumber
    participant S3 as Bucket S3
    participant Q as Fila SQS
    participant I as Integração
    participant K as Kafka
    participant SB as Spring Batch
    participant ES as Event Store
    S3->>Q: ObjectCreated (F1/P1/... + máscara do layout)
    Q->>I: notificação (pelo menos uma vez)
    I->>I: nó pelo prefixo, layout pela máscara, valida a estrutura
    I->>K: ArquivoRecebido (só bucket, chave, tamanho, etag e versão do catálogo)
    K->>SB: consome
    SB->>S3: lê o arquivo em chunks
    SB->>ES: ContratoCarregado por linha (duplicados ignorados)
    Note over I,SB: idempotência por bucket + chave + etag
```
</details>

---

## O domínio

### Hierarquia e identidade

O catálogo é uma árvore de **quatro níveis fixos**. Um contrato é identificado pelo **caminho completo mais o número** que vem na linha do arquivo, por exemplo `F1-P1-PR1-M1 #42`. Os códigos são únicos só entre irmãos, então `F1-P1` e `F2-P1` são nós diferentes.

### Fluxos dinâmicos e herança

Este é o coração do projeto.

- O motor conhece um **registro de etapas** em código: `funding-request`, `disbursement`, `booking`, `antifraude` e `notificar`, cada uma com suas implementações (`rest`, `arquivo`, `parcelado/v1`...).
- Um **fluxo** é uma lista **ordenada, versionada e imutável** dessas etapas. Mudar um fluxo é cadastrar uma versão nova.
- Cada nó **aponta para um fluxo** ou **herda** o do pai. O fundo sempre define, e é o padrão de tudo abaixo.
- **A regra de herança existe uma vez só, em Go.** A API resolve a configuração efetiva de cada modalidade e a serve como um snapshot versionado; o motor em Kotlin o busca por REST, pela versão, e o guarda em cache ([ADR 008](docs/adr/pt-br/008-go-nas-bordas-jvm-no-lote.md)).
- O fluxo é **fixado no início** do fluxo do contrato. Se o nó mudar depois, quem já começou não muda.
- A **elegibilidade** é decidida antes de o fluxo começar, por uma política versionada, cadastrada como dado e herdada como o fluxo. Aprovações e rejeições são gravadas, com os fatos avaliados ([ADR 007](docs/adr/pt-br/007-mapa-de-dominio-de-credito.md)).
- As animações ainda mostram os nomes antigos das etapas (`request`, `pay`, `recover`).

<p align="center">
  <img src="docs/assets/heranca-e-execucao.svg" alt="Animação: a modalidade M1 herda antifraude/v1 do produto e falha na antifraude com cd_retorno 01000; a M2 define padrao/v1 e é liquidada com 000" width="100%">
</p>

| Fluxo | Etapas |
|---|---|
| `padrao/v1` | funding-request(rest) → disbursement(rest) → booking(parcelado/v1) |
| `padrao/v2` | funding-request(rest) → disbursement(rest) → booking(parcelado/v2) |
| `arquivo/v1` | funding-request(arquivo) → disbursement(arquivo) → booking(parcela-unica) |
| `antifraude/v1` | funding-request(rest) → antifraude → disbursement(arquivo) → notificar(rest) → booking(parcela-unica) |
| `pagamento-direto/v1` | funding-request(arquivo) → disbursement(rest) |

O catálogo de teste tem **30 nós** (2 fundos, 4 programas, 8 produtos e 16 modalidades) desenhados para exercitar cada caso de herança: herança pura, sobrescrita em cada nível, voltar ao valor do avô, definir igual ao pai, versões diferentes do mesmo fluxo. A configuração efetiva esperada de cada modalidade está tabelada, e os testes em Go conferem os 30 nós contra ela. Veja [`docs/catalogo-de-teste.md`](docs/catalogo-de-teste.md). As mesmas expectativas estão exportadas em [`testdata/catalogue.json`](testdata/catalogue.json), a fixture que os testes de Go leem e que os testes do motor podem usar como exemplo de snapshot.

### Ciclo de vida do contrato e `cd_retorno`

```mermaid
stateDiagram-v2
    direction LR
    state "Em andamento (etapa X)" as EmAndamento
    state "Falhou na etapa X" as Falhou
    [*] --> Carregado: carga de arquivo
    Carregado --> Rejeitado: ContratoRejeitado
    Carregado --> EmAndamento: ContratoAprovado, FluxoIniciado
    EmAndamento --> EmAndamento: EtapaConcluida (próxima etapa)
    EmAndamento --> Falhou: EtapaFalhou
    EmAndamento --> Ativo: todas as etapas com sucesso
    EmAndamento --> Liquidado: todas com sucesso, fluxo sem booking
    Ativo --> Liquidado: última parcela paga
    Rejeitado --> [*]
    Falhou --> [*]
    Liquidado --> [*]
```

O `cd_retorno` tem **uma posição por etapa** do fluxo: `0` é sucesso e `1` é falha. A primeira falha para o fluxo. Em `antifraude/v1`, `01000` falha na antifraude; em `padrao/v1`, `000` deixa o contrato ativo, com as parcelas a pagar. Os textos e tempos simulados de cada enabler estão em [`docs/enablers-simulados.md`](docs/enablers-simulados.md).

---

## Onde o projeto está

A **estrutura e a infraestrutura local** estão prontas e sobem com um comando. A **herança do catálogo** está escrita e testada em Go, ainda sem rota na API. O **núcleo de crédito** está escrito e testado em Kotlin; nada o chama ainda. O **Event Store** já tem o banco e a tabela de eventos; o motor já sabe gravar e ler os eventos do contrato com concorrência otimista, mas nenhum job o chama ainda, então nenhum evento é gravado no cluster. O status de cada fase está no [roteiro](#roteiro).

### O que já existe

- **4 serviços Go** (`api`, `bff`, `integration`, `projection`) num único módulo Go (`go.mod` na raiz), com `GET /health` em `net/http`, testes de tabela e imagens *distroless*.
- **Domínio do catálogo em Go** (`app/internal/catalogue`): os quatro níveis, os fluxos versionados e imutáveis, e a configuração efetiva de cada nó com a origem de cada valor, testados contra a fixture de 30 nós.
- **Motor em Kotlin** (`batch`): Spring Batch com Spring Boot 4.2, Gradle Kotlin DSL, versões em `libs.versions.toml` e toolchain Java 25, respondendo `/actuator/health`. O núcleo de crédito é um módulo Gradle separado, `core`, sem Spring no classpath. Ele tem dinheiro e taxas, cronogramas Price e SAC, encargos de atraso e faixas de inadimplência, elegibilidade versionada e o contrato como fold dos seus eventos, com 33 testes.
- **Kubernetes local com kind**, com os serviços expostos por NodePorts mapeadas para as portas 18080 a 18084 do host.
- **Postgres 18** dentro do cluster (StatefulSet com volume próprio, replicação lógica ligada), com a tabela `events` criada por um Job do Flyway a partir de `db/migrations`. Os testes do motor rodam contra um Postgres real com as mesmas migrações, via Testcontainers.
- **AWS Emulator** (o emulador oficial da AWS) dentro do cluster, com **bucket S3, fila SQS, DLQ e notificação S3 → SQS** criados por Terraform.
- **Spike SP-01 validado:** um arquivo que cai no bucket gera uma mensagem na fila, exatamente como na AWS real.
- **`up.sh`** sobe tudo do zero: cluster, imagens, Postgres, emulador, recursos da AWS e os 5 serviços `Ready`.
- **CI** no GitHub Actions: `go vet`, `go test`, `gradle test` e varredura de segredos com gitleaks em cada pull request e em cada push na `master`. Depois de cada merge, um job atualiza as partes derivadas deste README.

### Infraestrutura como código, em camadas

```mermaid
flowchart LR
    subgraph up["up.sh"]
      direction LR
      A["00-cluster<br/>kind + portas"] --> IMG["build + kind load<br/>das imagens"]
      IMG --> B["10-platform<br/>namespace platform<br/>Postgres + migrações<br/>AWS Emulator"]
      B --> H{{"emulador<br/>responde?"}}
      H --> C["20-aws<br/>bucket, filas, DLQ,<br/>política, notificação"]
      C --> D["30-apps<br/>namespace apps<br/>5 serviços"]
    end
```

Cada pasta em `infra/terraform` é um módulo com estado próprio, aplicado em ordem. O `down.sh` destrói só o cluster, que leva tudo junto, e limpa o estado dos outros módulos.

### O que a fase 0 ensinou

Problemas reais que apareceram e viraram documentação no [guia da fase 0](docs/fase-0.md):

- **cgroup v1 derruba o kubelet.** O Docker no WSL precisa estar em cgroup v2 (`kernelCommandLine = cgroup_no_v1=all` no `.wslconfig`).
- **O emulador valida como a AWS real.** A notificação S3 → SQS é recusada sem uma política na fila autorizando o S3, e a fila recebe um `s3:TestEvent` ao configurar a notificação, que o consumidor terá de ignorar.
- **O provider do kind não registra o contexto no `~/.kube/config`.** Sem `kind export kubeconfig`, os módulos seguintes não encontram o cluster.
- **O Windows reserva faixas de portas.** O Hyper-V/WSL bloqueia faixas que mudam a cada boot, e a 8080 caiu numa delas (`bind: ... forbidden by its access permissions`). As portas do host agora ficam em 18080+ com deslocamento configurável; `netsh interface ipv4 show excludedportrange protocol=tcp` mostra as faixas reservadas.
- **`set -e` + `pipefail` + `grep` sem resultado** abortavam o diagnóstico no meio e deixavam um cluster sem as portas mapeadas.
- **Apagar estado do Terraform** só é seguro quando o cluster inteiro já não existe; com ele de pé, deixa recursos órfãos.

---

## Como rodar

### Pré-requisitos

| Ferramenta | Observação |
|---|---|
| Docker | Em **cgroup v2**: `docker info --format '{{.CgroupVersion}}'` deve mostrar `2` |
| kind, kubectl | kubectl recente (1.27 é antigo demais) |
| Terraform ≥ 1.9 | |
| Go 1.27 e JDK 25 | Só para rodar e testar os serviços fora do cluster. Os testes do motor também precisam do Docker rodando |
| AWS CLI v2 | Opcional, para testar bucket e fila |

Os scripts foram feitos para Git Bash ou qualquer shell Linux/macOS. No Windows, os `.sh` precisam estar com fim de linha LF.

### Subir e derrubar

```bash
./infra/scripts/up.sh     # cluster, imagens, Postgres, emulador, AWS e os 5 serviços
./infra/scripts/down.sh   # destrói o cluster e limpa o estado
```

### Conferir

```bash
kubectl --context kind-credit-lab -n apps get pods     # 5 pods 1/1 Running
curl localhost:18080/health                            # api
curl localhost:18084/actuator/health                   # batch
curl -ks https://127.0.0.1:19297/__admin/health        # AWS Emulator
kubectl --context kind-credit-lab -n platform exec postgres-0 -- psql -U creditlab -d creditlab -c '\d events'
```

### Testar a notificação S3 → SQS

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
ep="--endpoint-url https://127.0.0.1:19297 --no-verify-ssl"

echo "linha de teste" > /tmp/teste.txt
aws $ep s3 cp /tmp/teste.txt s3://credit-lab-loads/F1/teste.txt

url=$(aws $ep sqs get-queue-url --queue-name loads-notifications --query QueueUrl --output text)
aws $ep sqs receive-message --queue-url "$url" --max-number-of-messages 10 --wait-time-seconds 5
```

| Serviço | Porta |
|---|---|
| api · bff · integration · projection | 18080 · 18081 · 18082 · 18083 |
| batch | 18084 |
| AWS Emulator | 19297 (HTTPS, certificado autoassinado) |

As portas do host são a porta do cluster mais `CREDIT_LAB_PORT_OFFSET` (padrão `10000`). Se alguma estiver ocupada, rode `CREDIT_LAB_PORT_OFFSET=20000 ./infra/scripts/up.sh`.

---

## Roteiro

Do mais simples ao mais pesado, uma fatia por vez. Uma fatia de crédito roda de ponta a ponta antes de entrarem Kafka e Debezium. O plano passo a passo, com cada tarefa marcada como manual, do agente, documento, ADR ou post do LinkedIn, está em [`docs/backlog.md`](docs/backlog.md) (em inglês).

| Fase | Status | O que entra | O que põe à prova |
|---|:---:|---|---|
| **0 · Estrutura e higiene** | ✅ concluída | Serviços Go, motor em Kotlin, kind, AWS Emulator, Terraform, `up`/`down`, harness do agente, CI, segredos fora do Git | Infra local reproduzível; repositório público confiável |
| **1 · Documentação** | ✅ concluída | Catálogo de teste, enablers simulados, ADRs 001 a 006, backlog | Modelar o domínio antes do código |
| **2 · Mapa de domínio e catálogo** | 🟡 8/9 | ADR 007 (vocabulário de crédito), ADR 008 (Go nas bordas, JVM no lote), herança do catálogo em Go contra um fixture compartilhado | A herança calcula exatamente o que o catálogo de teste espera |
| **3 · Núcleo de crédito** | 🟡 6/9 | Kotlin puro: cronogramas Price e SAC, pagamentos, multa e mora, faixas de atraso, elegibilidade versionada | Regras de crédito como funções puras, testadas sem infraestrutura |
| **4 · Event Store e primeira fatia** | 🟡 3/16 | Tabela de eventos, concorrência otimista, API → motor de ponta a ponta, teste de concorrência com k6. **K8s:** StatefulSet, PVC, probes, Job de seed | Event Sourcing; conflito de versão como erro esperado |
| **5 · Carga em lote e dashboard ao vivo** | ⬜ | Arquivo de retorno de pagamentos de 1 a 2 GB, Spring Batch particionado e retomável, quarentena de linhas, Redis Stream → dashboard com SSE. **K8s:** limites da JVM, desligamento gracioso | Lote de alto volume; retomada sem processar duas vezes |
| **6 · Publicação e leitura** | ⬜ | Debezium, Kafka, Avro e Schema Registry, Projection e MongoDB. **K8s:** Strimzi por Helm | Outbox por CDC sem escrita dupla; CQRS eventual |
| **7 · Replay de política** | ⬜ | Reprocessar contratos antigos com uma política de elegibilidade nova e comparar (champion/challenger) | Por que Event Sourcing serve para auditoria de crédito |
| **8 · Observabilidade** | ⬜ | Métricas do lote e um trace do arquivo até o evento | Operar e explicar o sistema |

---

## Evolução arquitetural (backlog)

O que ficou para depois, com o motivo e o gatilho para retomar, está em [`docs/backlog-futuro.md`](docs/backlog-futuro.md). Os destaques:

### Do laboratório para a produção

O `up.sh` com `kind load` e estado local serve ao estudo, mas não é como se entrega software. O próximo passo de infraestrutura (**DT-22**) é migrar, em etapas, para o fluxo real:

```mermaid
flowchart LR
    A["Hoje<br/>kind load + estado local"] --> B["Registry de imagens<br/>(local → ECR)"]
    B --> C["CI: build e publicação<br/>tag = hash do commit"]
    C --> D["Terraform com estado remoto,<br/>lock e ambientes separados"]
    D --> E["Pipeline de infra<br/>plan na revisão, apply aprovado"]
    E --> F["Deploy por GitOps<br/>Argo CD ou Flux"]
    F --> G["EKS efêmero<br/>(DT-19)"]
```

Segredos fora do código em todas as etapas. O EKS só entra com orçamento definido e com o Terraform destruindo tudo ao final.

### Ideias de evolução

| Tema | Itens |
|---|---|
| **Motor de fluxos** | Ramificações e etapas em paralelo (DT-21); nova tentativa de etapa (DT-04); comparação com motores prontos como Temporal, Camunda e Conductor (DT-18) |
| **Nuvem gerenciada** | Uma versão com EventBridge e Step Functions no lugar de Kafka e Spring Batch, em repositório separado, comparando os trade-offs (DT-18) |
| **Dados e volume** | Snapshots no Event Store (DT-08); histórico quente e frio (DT-09); cache de configuração no Redis só se as métricas pedirem (DT-11) |
| **Entrada externa** | Webhook como entrada externa (DT-03) |
| **Operação** | RAG sobre o sistema (DT-14); segurança do BFF (DT-15) |
| **AWS de verdade** | Laboratório de IAM com S3 e SQS (DT-16); certificações (DT-17) |

### Validações técnicas pendentes

| Spike | O que verificar |
|---|---|
| SP-02 | Consumo de memória do emulador com um arquivo de ~500 MB |
| SP-03 | Debezium no kind, com Postgres em `wal_level=logical` |
| SP-04 | Schema Registry no kind, com Avro entre Go e Kotlin |

---

## Decisões registradas (ADRs)

Cada ADR está em inglês em [`docs/adr/`](docs/adr/), com a cópia em português em `docs/adr/pt-br/`.

| ADR | Decisão |
|---|---|
| [001](docs/adr/pt-br/001-identidade-do-contrato.md) | O contrato é identificado pelo caminho completo mais o número que vem da carga |
| [002](docs/adr/pt-br/002-heranca-de-configuracao.md) | Fluxos versionados e imutáveis, herdados pela hierarquia e fixados no contrato |
| [003](docs/adr/pt-br/003-cadastro-do-catalogo.md) | Catálogo cadastrado por comandos e guardado como eventos, com nascimento mínimo |
| [004](docs/adr/pt-br/004-api-integracao-e-processamento.md) | Integração como porta única de entrada; Spring Batch como motor; Avro entre Go e Kotlin |
| [005](docs/adr/pt-br/005-carga-em-lote-por-bucket.md) | Carga por bucket com notificação SQS e claim check |
| [006](docs/adr/pt-br/006-event-store-e-publicacao.md) | Event Store no Postgres, concorrência otimista e outbox por CDC com Debezium |
| [007](docs/adr/pt-br/007-mapa-de-dominio-de-credito.md) | Vocabulário de crédito: as etapas são funding request, disbursement e booking; o servicing vem depois do fluxo; a elegibilidade é uma política versionada cadastrada como dado, e toda decisão é registrada |
| [008](docs/adr/pt-br/008-go-nas-bordas-jvm-no-lote.md) | Go nas bordas, JVM para o motor de lote; a API resolve a herança e serve um snapshot Avro versionado que o motor busca pela versão |

Cada ADR traz contexto, decisão, consequências e **alternativas consideradas**, inclusive as descartadas e o porquê.

---

## Estrutura do repositório

```text
credit-lab/
├── app/
│   ├── api/            Go · REST, catálogo e leituras
│   ├── bff/            Go · auth e SSE
│   ├── integration/    Go · porta de entrada (REST, arquivo → Avro)
│   ├── projection/     Go · modelo de leitura
│   ├── internal/       Go · domínio compartilhado (catálogo)
│   └── batch/          Kotlin · Spring Batch, o motor de fluxos
│       └── core/       Kotlin · núcleo de crédito, sem Spring (módulo Gradle)
├── infra/
│   ├── aws-emulator/   Dockerfile do AWS Emulator
│   ├── terraform/
│   │   ├── 00-cluster/   kind
│   │   ├── 10-platform/  namespace platform, Postgres, emulador
│   │   ├── 20-aws/       bucket, filas, DLQ, notificação
│   │   └── 30-apps/      namespace apps + 5 serviços
│   └── scripts/        up.sh e down.sh
├── db/migrations/      a tabela de eventos (SQL, aplicado pelo Flyway)
├── testdata/           catalogue.json, a fixture de 30 nós
├── docs/
│   ├── arquitetura.html      visão interativa da arquitetura
│   ├── fase-0.md             guia passo a passo da fase 0
│   ├── catalogo-de-teste.md  os 30 nós e a configuração esperada
│   ├── enablers-simulados.md etapas, cd_retorno, estados e textos
│   ├── backlog-futuro.md     o que ficou para depois e quando retomar
│   ├── adr/                  decisões arquiteturais (EN, com pt-br/)
│   ├── backlog.md            o plano passo a passo, fase por fase
│   ├── slices/               fatias verticais: uma por sessão de trabalho
│   └── assets/               animações deste README
├── scripts/            check.sh, slice.sh, backlog.sh e readme.sh
├── .claude/            harness do agente: ganchos, skills, revisores
├── CLAUDE.md           regras para o agente de código
└── go.mod
```

---

## Como o projeto é conduzido

- **Uma fatia por vez.** Cada fatia em `docs/slices/` termina com algo rodando e um checklist fechado antes da próxima começar.
- **Documentar antes de codar.** O domínio foi modelado (catálogo de teste, enablers, ADRs) antes da primeira regra de negócio.
- **À mão o que se defende no quadro, com agente o resto.** O núcleo de domínio (pastas listadas em [`.claude/manual-paths`](.claude/manual-paths)) é escrito à mão, com os testes antes. Infra, ligação entre serviços, handlers e telas são escritos com o Claude Code e revisados. Os commits do agente levam `Co-Authored-By`. A harness está em [`CLAUDE.md`](CLAUDE.md) e [`.claude/`](.claude).
- **Go idiomático primeiro.** Biblioteca padrão antes de dependência externa; Clean Architecture e DDD só onde não contrariam o Go.
- **Código em inglês, documentação bilíngue.** Código, identificadores, commits e PRs em inglês. Os ADRs e este README têm cópia em português, e cada PR atualiza o README nas duas línguas. Depois de um merge na `master`, `scripts/readme.sh sync` reescreve o status do roteiro, a tabela de ADRs e os badges de versão a partir do próprio repositório.
- **Problemas viram documentação.** Cada erro real de uma fatia entra nas notas dela, com sintoma, causa e conserto.

---

<div align="center">

Feito por **[Danillo Mello](https://github.com/DanilloMello)** como laboratório de arquitetura.

</div>
