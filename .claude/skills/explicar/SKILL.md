---
name: explicar
description: Gera perguntas de entrevista sobre o código que o agente escreveu, para o Danillo responder antes de aceitar a fatia. Use ao fim de uma fatia ou quando ele pedir /explicar.
---

# Explicar de volta

O Danillo precisa defender em entrevista todo código do repositório, inclusive o que o agente escreveu.

1. Pegue a parte do agente na fatia ativa (`git diff` dos arquivos fora de `.claude/manual-paths`).
2. Escreva **3 perguntas**, no estilo de entrevista de backend sênior:
   - uma de "por que assim e não de outro jeito" (trade-off);
   - uma de "o que acontece quando falha" (concorrência, reentrega, queda no meio);
   - uma de "como você mediria ou provaria" (teste, métrica, carga).
3. Não responda. Grave as perguntas na seção `Perguntas de entrevista` da fatia.
4. Quando o Danillo responder, aponte em uma frase o que faltou em cada resposta, se faltou algo. A fatia só fica `pronta` com as três respondidas.
