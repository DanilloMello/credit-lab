---
name: fatia
description: Planeja ou executa uma fatia vertical do Credit Lab a partir de docs/fatias/. Use ao começar uma sessão de trabalho, ao pedir "próxima fatia" ou ao retomar uma fatia em andamento.
---

# Fatia vertical

Uma fatia entrega um comportamento de ponta a ponta, pequeno o bastante para uma sessão. O arquivo da fatia é o único contexto obrigatório.

## Sem fatia ativa: planejar

1. `scripts/fatia.sh lista` para ver o que existe. Não abra as fatias concluídas.
2. `scripts/fatia.sh nova <nome-curto>` e preencha o arquivo criado:
   - Objetivo em até 2 frases, com um comportamento observável (um endpoint responde, um job grava eventos, o dashboard mostra progresso).
   - No máximo 5 itens de contexto: ADRs e arquivos, com o trecho que importa. Ache-os com `grep -rn`, não lendo pastas inteiras.
   - Divisão: o que toca as pastas de `.claude/manual-paths` é **Manual**; o resto é **Agente**.
   - Critérios de pronto verificáveis por comando.
3. Mostre o rascunho ao Danillo e pare. Ele aprova ou ajusta antes da execução.

## Com fatia ativa: executar

1. Leia o arquivo da fatia e só os itens de contexto dele.
2. Para a parte **Manual**: não escreva código. Entregue em texto os casos de teste sugeridos (entrada, saída esperada, por quê) e os riscos. Pare e espere o Danillo, se a parte do agente depender dela.
3. Para a parte **Agente**: implemente no menor número de arquivos, um passo por commit.
4. Verifique com `scripts/check.sh` (ou `kt`, `all`). Nunca cole a saída inteira na conversa; resuma a falha.
5. Ao terminar, rode o subagente `revisor-codigo` com o diff (`git diff master...HEAD -- . ':!docs'`) e o caminho da fatia. Se a fatia teve parte manual, rode também `revisor-dominio` com os arquivos manuais alterados. Corrija o que for seu; repasse o resto ao Danillo.
6. Rode a skill `explicar` sobre a parte do agente.
7. Atualize `Estado` (`em andamento`, `pronta`) e `Passagem` no arquivo da fatia.
