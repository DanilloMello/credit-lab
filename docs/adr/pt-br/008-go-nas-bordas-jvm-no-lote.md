# ADR 008 · Go nas bordas, JVM para o motor de lote

**Status:** aceito

## Contexto
O sistema tem dois tipos de trabalho. Os serviços de borda (API, BFF, Integração e Projeção) recebem chamadas REST, transmitem progresso por SSE e movem mensagens entre o Kafka e o MongoDB: pequenos, sem estado e limitados por I/O. O motor executa o fluxo de um contrato e processa arquivos de retorno de pagamento de 1 a 2 GB em blocos, com retomada depois de uma queda: longo, com estado e pesado em memória. O ADR 004 já colocou o primeiro grupo em Go e o motor em Kotlin na JVM, mas nunca registrou por quê, o que custa ter duas linguagens, nem de que lado a herança do catálogo é resolvida. O ADR 002 deixava isso para o motor, o que significaria a mesma regra escrita em Go e em Kotlin.

## Decisão
- **Go para os quatro serviços de borda** (`app/api`, `app/bff`, `app/integration`, `app/projection`): binários pequenos, partida rápida, pouca memória e a biblioteca padrão para HTTP, JSON e SSE.
- **Kotlin na JVM (Java 25) com Spring Batch para o motor** (`app/batch`): leitura em blocos, particionamento, retomada do último bloco confirmado e repositório de jobs vêm com o framework. O núcleo de crédito é Kotlin puro, sem Spring, em funções puras.
- **A regra de herança vive só em Go, no serviço dono do catálogo (a API).** Ela resolve a **configuração efetiva** de cada modalidade: o fluxo com suas etapas, a carga e a política de elegibilidade com os seus limites (ADR 007), cada uma com o nó de onde vem.
- **A API serve o resultado como um snapshot versionado em Avro**, e o motor só o consome. O motor nunca lê os eventos do catálogo e nunca resolve herança. A **versão** do snapshot é a posição global do último evento do catálogo que ele inclui (ADR 006). As escritas do catálogo são serializadas, então uma versão tem sempre um só conteúdo. O snapshot é derivado: a API consegue refazer qualquer versão a partir dos eventos.
- **O motor fixa a versão do snapshot no `FlowStarted`**, junto com a modalidade, o nome e a versão do fluxo e as etapas (ADR 002). Um contrato mantém a configuração com que começou, qualquer que seja o catálogo depois.
- **Como viaja:** o motor **busca o snapshot por REST, pela versão**, e o guarda em cache; uma versão nunca muda, então o cache nunca fica velho. Isso continua igual depois que o Kafka chegar. A API não publica snapshots no Kafka: gravar no Postgres e depois no Kafka seria a escrita dupla que o ADR 006 proíbe.
- **Qual versão:** a que vem na mensagem que está sendo processada (ADR 004), nunca "a última que eu tenho". Uma carga de arquivo a guarda como parâmetro do job, então uma retomada usa a mesma (ADR 005).
- **Quando a versão não está no cache e a API está fora, o motor espera e tenta de novo.** Ele nunca usa outra versão no lugar. As versões que já estão no cache continuam funcionando.
- **O snapshot em Avro é um contrato com versão e regra de compatibilidade próprias.** Só mudanças compatíveis passam sem uma versão nova do esquema. O arquivo do esquema fica no repositório, e um teste confere a compatibilidade até o Schema Registry chegar na fase 6.
- A fixture compartilhada `testdata/catalogue.json` continua. Os testes em Go provam a herança contra ela, e os testes do motor podem ler a configuração efetiva esperada como conteúdo de exemplo de snapshot.
- **Um escritor por agregado continua.** A API escreve o catálogo, o motor escreve os contratos e a Projeção escreve o MongoDB, cada um na sua linguagem.

## Consequências
- Cada parte usa a ferramenta que combina com ela: o motor ganha retomada e blocos sem escrevê-los, e as bordas ficam leves.
- **A regra de herança existe uma vez só.** Não há segunda implementação para manter em sincronia, e a resposta mostrada nas telas (a Projeção, com o mesmo código Go) e a resposta usada para processar são a mesma.
- O resultado chega pronto para o lote, então iniciar um contrato é uma consulta e não uma subida pela hierarquia.
- Custo: **o snapshot é um contrato Avro versionado** entre Go e Kotlin, que precisa ser desenhado, evoluído e testado, e uma mudança incompatível quebra o motor em tempo de execução se a checagem de compatibilidade do Schema Registry não a pegar.
- Custo: o primeiro contrato de cada versão nova espera uma chamada REST, e para ali se a API estiver fora.
- Custo: o ADR 002 dizia que o processamento resolve a herança a partir do Event Store. Este ADR substitui isso, e os ADRs 002, 004 e 005 foram ajustados. Uma mudança no catálogo feita depois que uma mensagem foi aceita não afeta essa mensagem.
- Custo: duas linguagens, duas cadeias de ferramentas e dois jobs de CI, e quem escreve precisa ser produtivo nas duas. O motor na JVM também usa mais memória e parte mais devagar que um serviço em Go (fase 5).

## Alternativas consideradas
- **O motor resolve a herança sozinho, lendo o catálogo do Event Store (o ADR 002 original):** o motor fica independente da API em tempo de execução e lê a fonte da verdade. Rejeitada porque a mesma regra existiria em Go e em Kotlin, e a fixture compartilhada só protege os casos que ela contém.
- **O motor pede a configuração efetiva à API a cada início de contrato:** uma regra só, sem snapshot. Rejeitada porque acrescenta uma chamada síncrona a cada início de contrato. Com uma versão como chave de cache, milhares de contratos dividem uma chamada.
- **Enviar o snapshot pelo Kafka:** o motor não dependeria de a API estar no ar. Rejeitada porque a API gravaria em dois lugares (ADR 006), e uma mensagem ainda poderia chegar antes do snapshot de que precisa.
- **Compartilhar a regra por código gerado ou WebAssembly:** uma única implementação. Rejeitada por ser maquinário demais para uma regra de algumas dezenas de linhas, quando o snapshot já dá uma implementação só.
- **Tudo em Go:** uma linguagem e uma cópia da regra. Rejeitada porque blocos, particionamento e retomada teriam que ser escritos e testados à mão, e essas são as partes mais difíceis do lote.
- **Tudo em Kotlin na JVM:** uma linguagem e uma cópia da regra. Rejeitada porque os serviços de borda carregariam o custo de memória e de partida da JVM para pouco trabalho, e o laboratório também existe para praticar Go nesse tipo de serviço.
