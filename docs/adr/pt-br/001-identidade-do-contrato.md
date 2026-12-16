# ADR 001 · Identidade do contrato

**Status:** aceito

## Contexto
O domínio central é o contrato, que pertence a uma hierarquia de quatro níveis fixos: fundo, programa, produto e modalidade. É preciso decidir o que identifica um contrato de forma única e como o nome dele aparece no código, nos arquivos e nos eventos.

## Decisão
- Um contrato é identificado pelo **caminho completo mais o número**: `fundo_id`, `programa_id`, `produto_id`, `modalidade_id` e `contrato_id`.
- O `contrato_id` é um **inteiro** que vem em cada linha do arquivo de carga. Ele é único **dentro da modalidade**. O sistema não o gera.
- Os códigos dos nós (`F1`, `P1`, `PR1`, `M1`) são únicos **apenas entre irmãos**. O caminho de um nó é a composição dos códigos de seus ancestrais: `F1-P1-PR1-M1`.
- O stream do contrato no Event Store usa o caminho e o número no identificador, por exemplo `contrato-F1-P1-PR1-M1-42`.
- Catálogo e contrato são **agregados separados**. Cada nó do catálogo é um agregado próprio, com referência ao pai.

## Consequências
- O arquivo de carga já traz tudo que identifica o contrato, sem etapa de geração de identificador.
- Dois contratos com o mesmo número em modalidades diferentes são contratos diferentes.
- Um contrato que já existe na carga é tratado como duplicado, pela chave caminho + número.
- O gerador de arquivos de teste numera os contratos em sequência dentro de cada modalidade.

## Alternativas consideradas
- **UUID gerado pelo sistema:** descartado, porque o número vem de fora (da carga) e o sistema não tem o que gerar.
- **Número único global:** descartado, porque a unicidade natural é dentro da modalidade e exigir unicidade global criaria uma regra que o arquivo não cumpre.
- **Códigos de nó únicos globalmente:** descartado, porque deixa os códigos longos e acopla ramos diferentes da hierarquia.
