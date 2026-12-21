# ADR 008 · Go nas bordas, JVM para o motor de lote

**Status:** proposto

## Contexto
O sistema tem dois tipos de trabalho. Os serviços de borda (API, BFF, Integração e Projeção) recebem chamadas REST, transmitem progresso por SSE e movem mensagens entre o Kafka e o MongoDB: pequenos, sem estado e limitados por I/O. O motor executa o fluxo de um contrato e processa arquivos de retorno de pagamento de 1 a 2 GB em blocos, com retomada depois de uma queda: longo, com estado e pesado em memória. O ADR 004 já colocou o primeiro grupo em Go e o motor em Kotlin na JVM, mas nunca registrou por quê, nem o que custa ter duas linguagens.

## Decisão
- **Go para os quatro serviços de borda** (`app/api`, `app/bff`, `app/integration`, `app/projection`): binários pequenos, partida rápida, pouca memória e a biblioteca padrão para HTTP, JSON e SSE.
- **Kotlin na JVM (Java 25) com Spring Batch para o motor** (`app/batch`): leitura em blocos, particionamento, retomada do último bloco confirmado e repositório de jobs vêm com o framework. O núcleo de crédito é Kotlin puro, sem Spring, em funções puras.
- **O contrato entre os dois é Avro com Schema Registry** (ADR 004). Nenhum lado lê o código nem o banco do outro.
- **A regra de herança existe nas duas linguagens.** O motor resolve a configuração efetiva quando o fluxo de um contrato começa (ADR 002), e o Go a calcula para o modelo de leitura que as telas mostram. As duas são conferidas contra os mesmos resultados esperados, em `testdata/catalogue.json`. Uma mudança na regra é feita nos dois lugares no mesmo pull request.
- **Um escritor por agregado continua.** A API escreve o catálogo, o motor escreve os contratos e a Projeção escreve o MongoDB, cada um na sua linguagem.

## Consequências
- Cada parte usa a ferramenta que combina com ela: o motor ganha retomada e blocos sem escrevê-los, e as bordas ficam leves.
- A fixture compartilhada transforma a regra duplicada em um teste que falha quando as duas implementações divergem.
- Custo: duas linguagens, duas cadeias de ferramentas e dois jobs de CI, e quem escreve precisa ser produtivo nas duas.
- Custo: a lógica de herança é escrita duas vezes, e a fixture só protege os casos que ela contém.
- Custo: o esquema Avro precisa ser gerado e mantido em sincronia para Go e para Kotlin, e uma mudança incompatível quebra um dos lados em tempo de execução se a checagem de compatibilidade do Schema Registry não a pegar.
- Custo: o motor na JVM usa mais memória e parte mais devagar que um serviço em Go, então os limites do contêiner e as opções da JVM pedem cuidado (fase 5).

## Alternativas consideradas
- **Tudo em Go:** uma linguagem e uma cópia da regra de herança. Rejeitada porque blocos, particionamento e retomada teriam que ser escritos e testados à mão, e essas são as partes mais difíceis do lote.
- **Tudo em Kotlin na JVM:** uma linguagem e uma cópia da regra. Rejeitada porque os serviços de borda carregariam o custo de memória e de partida da JVM para pouco trabalho, e o laboratório também existe para praticar Go nesse tipo de serviço.
- **Bordas em Go, com o motor pedindo a configuração efetiva à API:** elimina a regra duplicada. Rejeitada porque o ADR 002 diz que o processamento lê o catálogo do Event Store e resolve em memória, e uma chamada à API criaria uma dependência em tempo de execução a cada início de contrato.
- **Compartilhar a regra por código gerado ou WebAssembly:** uma única implementação. Rejeitada por ser maquinário demais para uma regra de algumas dezenas de linhas que uma fixture compartilhada já consegue vigiar.
