---
name: adr
description: Rascunha um ADR novo em docs/adr/ no formato do projeto. Use quando uma decisão de arquitetura mudar ou quando algo contrariar um ADR existente.
---

# ADR

1. Próximo número: `ls docs/adr | tail -n 1`.
2. Arquivo `docs/adr/NNN-titulo-curto.md` com exatamente estas seções:

```markdown
# ADR NNN · Título

**Status:** proposto

## Contexto
O problema, em 2 a 4 frases, com o que força a decisão.

## Decisão
- Bullets curtos, com os termos em negrito.

## Consequências
- O que fica mais fácil e o que fica mais caro. Sempre um custo.

## Alternativas consideradas
- **Alternativa:** por que foi descartada.
```

3. A decisão é do Danillo. Rascunhe as alternativas com prós e contras honestos e deixe o status em `proposto`.
4. Se substituir um ADR antigo, adicione no antigo: `**Status:** substituído pelo ADR NNN`.
5. Adicione a linha na tabela de ADRs do README.
