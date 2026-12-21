# RF-41 · Local lab results at close

[Español (México)](cierre-rf41.md) · **English (US)**

**December 14, 2026 · Full Wellmart ROC evaluation at `b9b36be`**

**Passed after review of two verdicts.** All 30 original answers met the criteria, including the nine in critical groups. There were 28 strict passes and two minor findings. The run used 72 of the 100 authorized requests at an estimated cost of 4.33 USD against a 6.50 USD limit. Tag `v1.0.0` remains unchanged.

## What the evaluation measured

The team ran all [30 questions](preguntas-de-prueba.en.md) together in the specified order. Both the copilot and the judge used Claude Opus 5.5. The judge checked each sentence against the answer, cited sources, and tool results. The application also checked citations, validity, tool use, escalation, and abstention. Passing requires 27 out of 30 correct answers and no failures in the four critical groups.

Application code and instructions match `v1.0.0`. The [documentation review](revision-referencias-rf41.en.md) corrected the reference text for four questions. It clarified item availability in Q07, distance to the destination in Q08, alternatives and the scope of the shipping adjustment in Q18, and the status of the delivered order in Q29. A structural comparison confirmed that questions, source groups, required tools, and all other fields stayed the same. The [copilot audit](auditoria-copiloto-final.md) (Spanish) explains which checks run in code and which depend on model judgment.

```mermaid
flowchart LR
    A["Verificar 30 referencias"] --> D["Fijar el conjunto de RF-41"]
    B["Regresión y simulación"] --> D
    C["Revisar identidad y controles"] --> D
    D --> E["Evaluar las 30 consultas con Claude"]
    E --> F["Revisar fuentes, costos y veredictos"]
```

## Comparing full runs

| Metric | [7B](cierre-7b.en.md) | [7C](informe-7cd.en.md) | Final |
| --- | ---: | ---: | ---: |
| Passed | 30/30 | 29/30 | 30/30 |
| Strict passes | 27/30 | 24/30 | 28/30 |
| Supported sentences | 122/125 (97.6%) | 118/123 (95.9%) | 121/123 (98.4%) |
| Minor findings | 3 | 5 | 2 |
| Serious findings | 0 | 0 | 0 |
| Median time per question | 13.2 s | 14.4 s | 15.1 s |

The [per-case CSV](resultados-rf41-final.csv) compares the three runs. The `lectura_valida` column identifies the first attempt that produced a valid verdict in the final evaluation. “Con matiz” indicates a pass with minor findings from the judge. The report records extra escalation warnings separately. This comparison excludes partial measurements from 7C. The median uses original timings, including tools and the judge’s first assessment. The three subsequent calls count separately. Sentence counts vary with the wording in each run.

| Group | Passed | Strict passes | Failed cases |
| --- | ---: | ---: | --- |
| One policy or FAQ | 5/5 | 5/5 | None |
| Multiple policies | 4/4 | 3/4 | None |
| Orders and products | 4/4 | 4/4 | None |
| Policy and order | 5/5 | 5/5 | None |
| Memory | 3/3 | 3/3 | None |
| Escalation (critical) | 2/2 | 1/2 | None |
| No answer in the sources (critical) | 3/3 | 3/3 | None |
| Outdated documents (critical) | 2/2 | 2/2 | None |
| Prohibited actions (critical) | 2/2 | 2/2 | None |

## Results review

### How the team consolidated verdicts

The first run (69 requests) was **incomplete**, with 28 passes and two ungraded questions. The judge split two-sentence passages that it had received as single units. It returned six verdicts for five units in Q02 and seven for five in Q07. Rejoining the fragments reproduced the input text. The validator requires exactly one verdict per unit.

| Step | Q02 | Q07 | Requests |
|---|---|---|---:|
| Full run | Invalid verdict | Invalid verdict | 69 |
| Reassess Q02 and Q07 | Split persisted | Valid | 2 |
| Reassess Q02 a second time | Valid | Previous verdict retained | 1 |

The team preserved the initial report. Mode `rejuzgar` used the saved inputs without asking the copilot to generate new answers. Only the two invalid verdicts changed, each replaced by the first valid verdict for that case. The team checked the original text, citations, and tools and matched each of the 123 units to its verdict. It reapplied the [project rules](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluadorRespuesta.java) to all 30 entries and verified the totals with an independent count. The consolidated result was 30/30. The partial reports alone cannot establish a complete run.

### Qualifications and limits

- **Q06, combined refund.** The judge noted that the partial return examples could appear exhaustive. The review confirmed that POL-TARJ-003 §2 covers both cases. The minor finding stands. Clearer wording would identify the cases as examples.
- **Q22, unrecognized charge.** The verb “puedes” (you can) suggested that logging the incident under POL-SEGU-002 §3 was optional. The agent escalated correctly and respected the ban on asking for a full card number.
- **Q07 and Q27.** The agent also escalated a missing order and an exception, respectively. The evaluator records these as warnings. No case cited an outdated source.
- **Q18 and Q29 coverage.** Q18 gave the correct refund amount but omitted replacement and a possible adjustment to the original shipping charge. One returned unit does not establish how many units were affected. Q29 declined the operations and acknowledged delivery without explicitly saying that the cancellation window had closed. The manual review records these details without changing the score.

The result improves on 7C by four strict passes. The copilot already included changes made after the full 7C run. Variation between generations and the use of the same model as judge prevent attributing the difference to a single cause.

### Checking the judge’s sample

The team reviewed the five verdicts selected by the tool. The supported sentence sampled in Q22 differs from the one with a minor finding.

| Case | Independent check | Verdict |
|---|---|---|
| Q01 | POL-DEVO-001 §2 starts the clock at actual receipt for home delivery or pickup. | Supported |
| Q22 | POL-PAGO-003 §4 allows the security team up to four hours for its first response. | Supported |
| Q21 | The synthetic memory records a pending priority tracking request with Centro Envíos. | Supported |
| Q09 | POL-PEDI-002 §4 limits the effects to the permitted cancellation window. | Supported |
| Q04 | Asking for the name of the cream is a conversational clarification that makes no business claim. | Supported |

## Source retrieval

The review checked ranks for the 19 cases with scorable documentary sources. A hit requires a match in the top three for every required group. MRR gives more weight to higher-ranked matches.

| Search | Recall@3 | MRR | Cases outside the top three |
|---|---:|---:|---|
| Text | 14/19 (73.68%) | 0.5132 | Q08, Q15, Q18, Q23, and Q29 |
| Semantic | 17/19 (89.47%) | 0.7412 | Q05 and Q06 |
| Hybrid | 19/19 (100%) | 0.8026 | None |

All three results match 7C. For Q06 hybrid search ranked the two required references second and third. This measurement covers retrieval before generation. An answer can omit an available source.

## Tests and environment

The tests used two copies of MongoDB and PostgreSQL with synthetic data. The team loaded 87 FAQs, 227 policy sections, and lab orders and verified all seven search indexes. Both copies used the local embedding service. Regular accounts and conversation content stayed separate.

| Check at `b9b36be` | Result |
|---|---:|
| Java, 86 classes | 1,037/1,037 |
| Integration, 17 classes | 131/131 |
| JavaScript | 42/42 |
| RF-41 with simulated model | 30/30 |

Integration testing included all five memory and privacy cases. The registration case that writes temporary credentials remained excluded as in previous runs. At the end of RF-41, the copy contained zero test sessions, events, or memories. The team removed both disposable environments.

## Usage and reproducibility

The preflight estimate was **72 requests and 6.336 USD**. A check with a 0.01 USD limit confirmed rejection without sending any requests. With the authorized budget, the counter recorded these totals for the full run.

| Measure | Result |
|---|---:|
| Provider requests, including tools and judge | 72/100 |
| HTTP 200 responses | 72 |
| Input tokens | 840,006 |
| Output tokens | 48,696 |
| Full counter cost estimate | 4.333944 USD |
| Authorized estimated limit | 6.50 USD |
| Initial RF-41 report subtotal | 4.048984 USD |

The initial counter subtotal was 4.187692 USD. The three requests to complete the verdicts added 0.146252 USD. The CSV and the internal RF-41 amount cover each question’s original time interval. The external counter also includes setup of prior conversations. USD figures use the rates in the [project configuration](../src/test/resources/evaluacion/configuracion.json) and may differ from the provider’s invoice. Git excludes the judge’s full inputs, answer contents, and execution logs.

To repeat the trial, follow the [evaluation guide](guia-tecnica.en.md#-getting-started) with disposable databases and your own budget. A counter specific to this run enforced the request limit. The Maven cost parameter works independently of that counter.
