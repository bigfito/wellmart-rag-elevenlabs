# RF-41 with Subphase B memories in Atlas

[Español (México)](RF41-SUBFASE-B.md) · **English (US)**

**December 15, 2026** · Based on [`59b392f`](https://github.com/bigfito/wellmart-roc/commit/59b392f7424ec10163607f5b6fafeb5b3a0955ba) with the evaluator changes in this revision.

**Q20 and Q21 retrieved and cited the expected memories. The 30-question run was incomplete.** The [case-by-case breakdown](rf41-subfase-b.csv) lists the initial attempt and the single retry separately. Both original reports retain their results.

| Run | Correct answers | Critical cases passed | Citations to sources no longer in effect |
|---|---:|---:|---:|
| Full question bank | 28/30 | 8/9 | 0 |
| Targeted retry of Q30 | 1/1 | 1/1 | 0 |
| Combined results using the second attempt at Q30 | 29/30 | 9/9 | 0 |

The [RF-41 validator](verificacion_posterior.py) requires a single complete run that passes with at least 27 correct answers, including all nine critical cases. The combined results help diagnose individual cases. Formal approval is pending.

- **Q15**. The answer cited the order and `POL-DEVO-002#1` for the 30-day return window for online purchases. The judge found support for all six sentences. The question bank also required a citation to `POL-DEVO-001#2` or `FAQ-DEVO-001`. The failure remains on record for this run. A subsequent review confirmed that the specific policy carries the same authority as the general policy and establishes the applicable return window on its own. The December 12 run met the requirement because a secondary sentence cited the FAQ. As of December 15, 2026, the [question bank](../src/test/resources/evaluacion/preguntas.json) also accepts `POL-DEVO-002#1`, as explained in the [reference review](../docs/revision-referencias-rf41.en.md). None of the three sources details which items are excluded. Those exclusions appear in `POL-DEVO-001#4`.
- **Q30**. On the first run, the model produced no answer that could be evaluated. The turn’s `TURN_FAILED` event recorded the reason as `refusal`, which the copilot assigns when the provider ends a response with a refusal. This happened on the first model call, before any tool use. The copilot displayed the failure notice without disclosing the order. On retry, `detalle_pedido` returned `NO_ENCONTRADO` and the copilot abstained without disclosing another customer’s order. The refusal is intermittent. Q30 passed in [8E](8e-rf41.csv), in [8H](8h-rf41.csv), and on retry. Neither the refusal text nor its category was retained. As of this revision, the [evaluator](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java) includes the failure code, finish reason, and an excerpt from the model output in the report.
- **Q20 and Q21**. In the live run, the memories scored **0.799528** and **0.785185**. All four sentences had supporting evidence. Both cases passed in the second targeted simulation. The overall result was `incompleto` because the simulation covered a subset. The fix for that label was verified after the live run and affects only simulation mode.

The judge found support for 124 of 126 sentences in the initial run and reported two minor findings and no major ones. Q19 omitted two alternative ways to track a shipment. Q22 described a mandatory registration step as optional. The first run retained 26 correct answers under strict scoring.

## What the run verified

In [8H](8H-VERIFICACION.en.md#rf-41-after-cutover), Atlas handled document searches and the local replica set received the test turns. In this rerun, Atlas also stored conversations and generated embeddings for memories with `voyage-4`. The [application profile](../src/main/resources/application-atlas.yml) stayed the same.

- The project corpus yielded 87 FAQs and 227 policy sections. The team verified seven search indexes on the existing M10.
- The process ran without the application configuration file. The temporary account had only `readWrite` and `dbAdmin` on `wellmart_rf41`. PostgreSQL handled order queries under the copilot’s read-only role.
- The [evaluator](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionSpringConfig.java) checks the account, host, TLS usage, and actual database before any turns run. [Memory setup](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java) preserves the question bank IDs and, on Atlas, stores the text without generating a local vector.
- Both the targeted simulation and the live run verified retrieval of the return preference for Q20 and the follow-up summary for Q21. Neither used the local embedding service.

The **0.68** minimum applies to customer memory. The [history threshold](../docs/operacion-y-decisiones.en.md#monitoring-the-atlas-history-threshold) remains at **0.70** pending validation against real-world usage.

## Document retrieval

Of the 30 questions in the [question bank](../src/test/resources/evaluacion/preguntas.json), 19 have a reference document. Recall@3 measures whether the reference appears in the top three results. MRR averages `1 / mejor_posición_del_grupo` across questions and source groups. A missing group gives the question a score of zero.

| Search mode | Top-three hits | MRR | Cases outside the top three |
|---|---:|---:|---|
| Text | 14/19 | 0.5132 | Q08, Q15, Q18, Q23, and Q29 |
| Semantic | 17/19 | 0.7982 | Q05 and Q27 |
| Hybrid | 18/19 | 0.7368 | Q06 |

All three modes reproduced the 8H scores. These measurements predate the expansion of accepted sources for Q15, so results may differ with the current question bank. Hybrid search had the most top-three hits, and semantic search had the highest MRR.

## Review and usage

Reviewers checked the five sampled judgments against the evidence. The estimated date in Q11 and the statuses in Q17 and Q29 matched `detalle_pedido`. For Q07 and Q22, reviewers verified the restrictions on queries without an identified customer and on changing payments against [section 5 of the agent identity prompt](../src/main/resources/prompts/identidad-agente.md) (Spanish). All five reviews passed validation. Detailed reports and judge inputs remain outside the repository.

| Independent Claude Opus 5.5 usage counter | Requests | Input tokens | Output tokens | Estimated cost (USD) |
|---|---:|---:|---:|---:|
| Full question bank | 68 | 806 037 | 47 428 | 4.172708 |
| Q30 retry | 2 | 29 933 | 303 | 0.125792 |
| Total | 70 | 835 970 | 47 731 | 4.298500 |

The counter included auxiliary, tool, and judge calls. Usage stayed within the limits of 100 requests and an estimated $6.50 USD at the [project rates](../src/test/resources/evaluacion/configuracion.json). The CSV amounts come from the internal meter and overlap with the independent count.

The 314-document corpus provides a baseline for scale.

At the end of the run, the session, event, and memory collections were empty. The team removed the `wellmart_rf41` database, its indexes, and its temporary user and confirmed that both the database and the user were gone from Atlas. The operational database `wellmart` retained all six collections.
