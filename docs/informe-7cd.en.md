# Wellmart ROC · 7C evaluation and 7D rehearsal

[Español (México)](informe-7cd.md) · **English (US)**

**December 14, 2026 · Isolated local environment · Branch `codex/roc7cd-integracion`**

The full 7C run passed the RF-41 criterion with **29 out of 30**. Subsequent reruns checked specific changes and appear separately. The RF-42 functional rehearsal used the application and Compass Web in Chromium. This verification closed RF-42.

## Execution

```mermaid
flowchart LR
    A["7C · Recuperación de políticas"] --> D["Integración y regresión"]
    B["7C · Respuestas y pedidos"] --> D
    C["7D · Guion y consultas"] --> E["Ensayo en Chromium y Compass"]
    D --> F["RF-41 completa y ajuste de instrucciones"]
    F --> E
    E --> G["Pruebas dirigidas finales e informe"]
```

Three agents worked from `25570dc`. The team reviewed changes across workstreams and tested integrated versions in disposable copies with synthetic accounts. The trial retained the corpus of 87 FAQs and 227 sections from 55 policies. RF-40 remains outside the local deployment and RF-64 remains on hold.

## Source retrieval

The test used the same 19 questions with scorable document groups. Recall@3 requires a match in the top three results for each group. MRR weights the rank of the first match.

| Mode | 7B Recall@3 | 7C Recall@3 | 7B MRR | 7C MRR |
|---|---:|---:|---:|---:|
| Text | 13/19 | 14/19 | 0.4912 | 0.5132 |
| Semantic | 17/19 | 17/19 | 0.7412 | 0.7412 |
| Hybrid | 18/19 | **19/19** | 0.7807 | 0.8026 |

Q06 combines two payment methods. The first group already ranked second in hybrid search. The second moved from fourth to third. The text boost favors documents covering both variants and nearby terms from the rest of the question. It applies only to policies, including the policy catalog. Validity filters, fusion weights, the embedding model, and the evaluation set stayed the same. Semantic search alone still misses Q05 and Q06. Results depend on the query and corpus.

## RF-41 · Full evaluation

| Measure | [7B](cierre-7b.en.md) | 7C · `99deaa4` |
|---|---:|---:|
| Questions passed | 30/30 | 29/30 |
| All requirements met with no findings from the judge | 27/30 | 24/30 |
| Fully supported sentences | 122/125 | 118/123 |
| Minor findings from the judge | 3 | 5 |
| Serious findings or contradictions | 0 | 0 |
| Median time including judgment | 13.2 s | 14.4 s |

The rule requires at least 27 passes and no critical failures. Q08 gave the correct deadline but cited a section outside the required group. The expected FAQ ranked second. Q04, Q09, Q14, Q15, and Q22 received minor findings about qualifications, alternatives, channels, or obligations. Q27 triggered an additional escalation for an exception, which the evaluator recorded as a warning.

In Q30 the agent ran the lookup tool and explained the access restriction without disclosing ownership. The server treats an unknown order and another customer’s order identically. Tool unavailability has a separate notice. Tests include mixed queries, retries, and independent escalation for fraud.

### Targeted reruns

The first instruction revision (`4f2491a`) scored **3 out of 4**, with 23 of 23 sentences supported. Q08 added the required FAQ, Q14 included contact channels and the resolution time, and Q18 retained the shipping condition without making it exclusive. Q09 distinguished preauthorization from pending payment but omitted the cancellation policy citation. A manual review of Q14 found that the summarized scenario could lose qualifications from the source.

The final revision (`aec8770`) called for separate sentences to cite the rule governing an action and the rule governing its effect. The last rerun passed **3 out of 3**. Q09 cited POL-PAGO-002 §2 and POL-PEDI-002 §4 and distinguished the two payment states. Q14 explained the delay, channels, and time frame without presenting a possible loss as a fact. Q08 cited the expected FAQ and received a minor finding for abbreviating the follow-up options. The judge found support for 16 of 17 sentences. The program marks both partial runs “incompleto” because neither covers all 30 questions. The only full run retains its 29/30 score. The team did not remeasure Q18 or repeat the demo after the final adjustment.

Reviewers checked five sentences sampled from the full run. The tracking steps in Q07 and Q14 match POL-ENVI-004 §1. The release of the hold in Q09 matches POL-PAGO-002 §2. The team checked pickup status against the order tool in Q12 and verified the synthetic tracking memory in Q21. The [per-case details](resultados-7c.csv) let readers compare attempts without reproducing queries or session data.

The Q18 reference in the [test questions](preguntas-de-prueba.en.md) uses “solo cuando” (only when). [POL-DEVO-007 §4](../knowledge-base/fuentes/policies/pol-devo-007.txt) states a positive condition. The team retained the evaluation set to compare runs. A future independent review should reconcile the wording.

## RF-42 · 7D technical rehearsal

The [script](../guided-demo/guion-demo.en.md) ran at `4f2491a` before the last instruction change. The team checked source citations, chat controls, and notices in Chromium with JavaScript. The following results used Claude Opus 5.5.

| Step | Evidence |
|---|---|
| Identification and greeting | The test order number opened the correct customer record with contact details collapsed. The greeting introduced the copilot without displaying JSON. |
| 4a | The answer gave the 30-calendar-day window and the operator opened POL-DEVO-001 §2. |
| 4b | The trace showed the order lookup. The status, tracking number, and overdue date matched the test order. |
| 4c | Without asking for the order number again, the answer distinguished a hypothetical loss, resolution within two business days, reshipment of available items, and a refund including shipping. |
| 4d | After preference approval the team confirmed one memory. The chat displayed the farewell and summary. After the summary was saved the team verified two memories. A new thread cited one of them. |
| Limits | The agent referred the unrecognized charge to Security and Fraud Prevention. It made no unsupported claims about parking. The “Acceso a pedidos” notice persisted after reloading and opening history. |
| Catalog | “me arrepentí” returned 0 text, 50 semantic, and 20 hybrid matches. |

The team ran the [eight Compass Web views](../guided-demo/compass-7d.en.md) on the aggregations tab with automatic preview off. All seven indexes were ready and queryable. C02 and C03 showed one FAQ and two sections with 1024 dimensions. C04 through C06 returned 0, 5, and 5 rows using the guide’s limit and a real vector computed in memory. C07 showed seven events after the order lookup and three after preference retrieval. C08 went from zero rows to one and then two. Before teardown the private count for the test customer was two sessions, 24 events, and two memories.

Each of the eight turns took between 3.0 and 19.0 seconds. The explanation of RF-33 data deletion and the induced vector failure relies on 7B evidence.

## Checks and usage

Verification of `aec8770` covered **1,037 Java tests and 42 JavaScript tests**. Integration testing continued to exclude the operator registration test that writes temporary passwords. At `4f2491a`, 131 integration tests passed. The run with the final instructions passed 130 of 131. The team traced a privacy test false positive to the internal numeric field `_ts_nanos`. The synthetic postal code digits had appeared by chance inside a time value. The test now fixes the clock to the second at the start of the case, preserving all assertions and application behavior. All five `MemoriaIntegracionIT` cases passed on rerun. The cumulative result is 131/131. The final simulation passed 30/30 using the same question bank and a test model.

In a disposable copy the team disabled the search boost, removed the privacy signal, and reversed the exclusivity rule. Tests detected all three changes. The original evaluation, questions, policies, and thresholds stayed intact. To roll back at this stage, retain the version of `main` at `25570dc`. No data migration is required.

| Run | Requests to Claude | Estimated USD |
|---|---:|---:|
| Full RF-41 | 69 | 4.084000 |
| Targeted RF-41, four questions | 10 | 0.647640 |
| RF-42 in Chromium | 14 | 0.841732 |
| Targeted RF-41, three questions | 7 | 0.459056 |
| **Total** | **100 of 100** | **6.032428** |

The 86 RF-41 requests cost an estimated **5.190696 USD** against a 6.50 USD limit, including tool, setup, and judge calls. All 100 requests received HTTP 200. Before the run, the local check rejected the client header. The team corrected it and confirmed that no blocked attempt had reached the provider. The full counter uses the project’s configured rates. Actual charges may differ.

## Decision

**Subsequent update.** The [full closing evaluation](cierre-rf41.en.md) used the final instructions and revised references. The following results describe the decision made in 7C and 7D.

Review the integrated result before merging it into `main`. Hybrid retrieval improved on this sample and the interface displayed the expected privacy notice. Targeted reruns cannot establish an overall accuracy improvement. Measuring it requires another authorized full run with the final instructions. The [checklist](../guided-demo/guion-demo.en.md#rehearsal-and-wrap-up-checklist) remains available to repeat the functional walkthrough.
