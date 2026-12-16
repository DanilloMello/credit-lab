---
name: explain
description: Writes interview questions about the code the agent wrote, for Danillo to answer before accepting a slice. Use at the end of a slice or when he asks for /explain.
---

# Explain it back

Danillo has to defend every line of the repository in interviews, including what the agent wrote.

1. Take the agent part of the active slice (`git diff` of files outside `.claude/manual-paths`).
2. Write **3 questions**, in the style of a senior backend interview:
   - one "why this way and not another" (trade-off);
   - one "what happens when it fails" (concurrency, redelivery, crash halfway);
   - one "how would you measure or prove it" (test, metric, load).
3. Do not answer them. Write them in the `Interview questions` section of the slice.
4. When Danillo answers, say in one sentence what each answer missed, if anything. The slice is only `done` with all three answered.
5. Talk to him in Portuguese; keep the slice file in English.
