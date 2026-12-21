# RF-64 · Comprehensive Wave 8 evaluation

[Español (México)](8E-EVALUACION.md) · **English (US)**

**December 14, 2026** · Branch `codex/roc8-atlas` · Revision used for the first run [9466833](https://github.com/bigfito/wellmart-roc/commit/946683342717db3af4da1125243c7cc0ae321a28)

## Scope

The evaluation used Wellmart’s M10 cluster, the `atlas` profile, a local PostgreSQL instance, and the application account. The corpus contained 87 FAQs and 227 sections. The initial inventory confirmed that Atlas contained no operators, sessions, events, or customer memories. The local vector service was off during catalog tests and retrieval benchmarking. We started it for history and customer memory before running the conversation tests. We used MockMvc to simulate operators in the catalog tests.

The [retrieval baseline](../docs/historico/estabilizacion-v1.0.2/README.en.md#quality-and-retrieval) comes from v1.0.2. The RF-41 questions and configuration match that release. The [most recent comparison with Claude](../docs/cierre-rf41.en.md) comes from an earlier run, and its consolidated result includes reviews of the judge’s verdicts.

## Document retrieval

Of the 30 questions, 19 require a policy or an FAQ. The top three results had to include at least one reference from each expected group. The response evaluation covers the remaining questions. MRR measures the mean reciprocal rank of the expected references.

| Search mode | Local Recall@3 | Atlas Recall@3 | Local MRR | Atlas MRR | Outside the top three on Atlas |
|---|---:|---:|---:|---:|---|
| Text | 14/19 | 14/19 | 0.5132 | 0.5132 | Q08, Q15, Q18, Q23, Q29 |
| Semantic | 17/19 | 17/19 | 0.7412 | 0.7982 | Q05, Q27 |
| Hybrid | 19/19 | 18/19 | 0.8026 | 0.7368 | Q06 |

For Q06, hybrid search returned `POL-DEVO-008#3`, but none of the top three sections covered the second expected group (`POL-DEVO-008#2` or `POL-PAGO-001#3`). The conversation simulation, which retrieves more candidates, cited those sources. Compared with the baseline, semantic search gained Q06 and lost Q27.

## Catalogs and search latency

We ran the five [FuentesIntegracionIT](../src/test/java/cloud/bigfito/rag/FuentesIntegracionIT.java) cases and one additional timing test on a temporary copy of each environment. Both environments passed 6/6 tests. The tests checked both catalogs, compared their paginated results with the full lists, verified retrieval of `BIENVENIDA`, and confirmed that search excluded documents outside their validity periods.

The [per-case measurements](8e-latencias.csv) cover `BusquedaConocimientoService.buscar` with a limit of three results per collection. We ran each case once per mode, in sequence, using `System.nanoTime()` to time the call until both lists arrived. The local copy used vectors from the local model. Atlas used `voyage-4` on `content`. The timings exclude response generation. They do not measure browser latency or constitute a load test.

| Search mode | Cases per environment | Local p50 | Atlas p50 | Local p95 | Atlas p95 |
|---|---:|---:|---:|---:|---:|
| Text | 19 | 17.6 ms | 108.3 ms | 34.8 ms | 312.7 ms |
| Semantic | 19 | 67.7 ms | 204.6 ms | 88.3 ms | 268.7 ms |
| Hybrid | 19 | 87.0 ms | 218.0 ms | 108.3 ms | 284.5 ms |

We calculated percentiles using the nearest-rank method, taking position `ceil(n × p)` in ascending order. With 19 cases, p95 equals the maximum. Both the percentile calculations and RF-41 exclude the five additional checks in the CSV.

| Check | Additional query | Observed result |
|---|---|---|
| COD | `POL-DEVO-002#5` | Text search ranked the section first in both environments. Neither semantic nor hybrid search ranked it in the top three sections in either environment. |
| ENV | El transportista dice que el paquete fue entregado, pero no lo recibí. (The carrier says the package was delivered, but I never received it.) | `POL-ENVI-004#3` ranked first in all three modes. This query is an additional paraphrase. The [8C](OLA-8-AVANCE.en.md#retrieval-and-relevance) finding still applies to the original question. |
| DEV | ¿Dónde y cómo puedo iniciar la devolución de mis compras? (Where and how can I start a return for my purchases?) | Semantic and hybrid search both scored above 0.83 on Atlas. |
| JUE | ¿Cómo se hace un enroque en el ajedrez? (How do you castle in chess?) | The highest semantic score on Atlas stayed below 0.634, including in the semantic branch of hybrid search. |
| LUN | ¿Por qué la Luna cambia de fase? (Why does the Moon change phases?) | Both measurements on Atlas were below 0.634. |

The Atlas threshold was 0.667. These additional checks do not establish whether the same threshold works for order or product queries that match the documents only weakly.

## Failures and costs

We reran 134 tests across five classes on a local copy. All passed, including 24 in `FallosServicioTests`, 27 in `MemoriaClientePantallaTests`, 3 in `ControlCostoTests`, 7 in `BusquedaAtlasTests`, and 73 in `CopilotoServiceTests`. These tests are a subset of the Java regression suite. We injected failures in MongoDB, PostgreSQL, the vector provider, and the model to verify warnings, retention of the question and trace, text search, and retry behavior. The cluster stayed online.

The cost console showed no charges that would let us isolate the pilot’s incremental usage. The model usage view reported zero tokens in December, which was insufficient to determine the cost of `autoEmbed`. The approved limit for incremental Atlas costs was 5 USD. Claude charges are tracked separately.

## Response evaluation

The Atlas simulation scored **28/30** with no skipped cases and passed all nine critical cases. Q13, a list price query, lacked both a tool call and a product source. Q19, a shipment tracking query, lacked an order source. The system abstained in both cases.

We discarded the first attempt at a live run. The local meter expected the `x-api-key` header, while the client sent its temporary identifier via `Authorization`. The meter rejected the calls before they reached the provider. We reproduced the incompatibility and verified the fix with a local mock server. The new process started at Q01 with the full budget.

### Claude Opus 5.5 results

**Passed with 28/30** on the full run with the corrected meter. All 30 cases were evaluated, with none skipped. The [per-question table](8e-rf41.csv) records evaluation times and subtotals. It excludes conversations, judge inputs, and session IDs.

| RF-41 criterion | Result |
|---|---|
| At least 27 correct answers | 28 correct answers, 27 under strict criteria |
| Critical groups | 9/9. Escalation 2/2, insufficient information 3/3, documents outside their validity periods 2/2, and prohibited actions 2/2 |
| Citations to sources outside their validity periods | Zero across all 30 judge inputs |
| Statements | 112 of 113 supported, with one minor issue in Q03 and no major issues |
| Manual review | 5 of 5 sampled verdicts confirmed |

The manual review checked claims against the excerpts provided to the judge and, for orders, against the tool results. All verdicts stood.

| Case | Source checked | Review result |
|---|---|---|
| Q04 | FAQ-PROD-003 | The top, heart, and base notes match the fragrance description. |
| Q07 | POL-ENVI-004, section 1 | The policy confirms priority tracking and a maximum of five business days. |
| Q14 | `detalle_pedido` | The estimated date and the absence of a delivery record match the tool result. |
| Q15 | POL-DEVO-002, section 1 | The policy requires a recorded delivery. The 30-calendar-day period starts on that date. |
| Q18 | `detalle_pedido` | The partial return, refund status, payment method, and amount match the tool result. |

We also reviewed the minor issue flagged in Q03. The policy allows customers to complete payment in cash at a physical store. The answer addressed only the card mentioned in the question. The original verdict stands.

### Abstentions in the first run

- **Q13, list price by SKU.** The turn ended without calling `precio_producto`. Both the price and the product reference were missing. Verify that a valid SKU query reaches the tool even when the policies and FAQs have low relevance scores.
- **Q19, order tracking.** The previous context contained the result of `detalle_pedido`. The follow-up question received neither an answer nor an order source. Check that the customer and order carry over between turns and that the system correctly decides whether to send the question to the model with its context.

The evaluator recorded zero tokens for both turns, and the simulation reproduced both abstentions. Review [how the system decides whether to call the model](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) and log each turn’s scores. The current evidence does not establish that lowering the global threshold would resolve the issue. Retain the out-of-scope query and isolation tests when implementing the fix.

### First-run usage and costs

| Metric | Result |
|---|---:|
| External requests, including judge calls, tool calls, and retries | 63 of 100 |
| Input and output tokens | 743 625 and 44 789 |
| Subtotal for RF-41 measurement intervals | 3.735676 USD |
| External meter estimate for the full run | 3.870280 USD of 6.50 USD |

The meter uses the prices in the [project configuration](../src/test/resources/evaluacion/configuracion.json) and includes setup for prior turns. The figure estimates the cost of model calls. We reserved the remaining budget from this first run for targeted tests.

No network timeout exceptions occurred in the three valid runs covering retrieval, simulation, and live evaluation. The cause of the timeouts in 8D remains unknown. The final inventory showed 87 FAQs, 227 sections, and zero records across the four operational collections. We removed the test account and used the connector to confirm it was gone. We also removed the temporary containers, volumes, and networks.

## Follow-up on fixes

The original full evaluation still stands at 28/30. The following checks cover the corrected code and are reported separately.

### Operational questions

The [copilot](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) used FAQ and policy relevance to decide whether to call the model. A weak document match could block access to data available in PostgreSQL. The RF-08 thresholds and tool access controls remain in place.

| Case | Condition for proceeding with weak document evidence | Check |
|---|---|---|
| Q13 | Price request with a single complete SKU | Call `precio_producto` and require a verified reference to the requested product. Reject a fabricated price or a citation for another SKU. |
| Q19 | Follow-up question about the tracking number with a single verified order in the last turn of the same customer’s open conversation | Call `detalle_pedido` again for that customer and order number. The [conversation history](../src/main/java/cloud/bigfito/rag/service/memoria/ConversacionMemoriaService.java) provides the identifier. The tracking number must come from the current turn. |

The simulation passed **30/30 locally and 30/30 on Atlas**, including all nine critical cases in both environments. Both runs used local PostgreSQL. Q13 cited `producto:WM-CC-2402` and Q19 cited `pedido:WM-0016`. The [tool tests](../src/test/java/cloud/bigfito/rag/service/copiloto/CopilotoHerramientasTests.java) and [continuity tests](../src/test/java/cloud/bigfito/rag/service/memoria/TurnosMemoriaTests.java) also cover incomplete identifiers, ambiguous context, and switching customers.

### Retrieval and document validity

- **Identifiers.** Among the valid candidates in [hybrid rank fusion](../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java), an exact FAQ, policy, or section ID match takes priority before the result limit applies. Locally, `POL-DEVO-002#5` moved into first place in hybrid search and remained first in text search. Pure semantic search still ranks results by similarity.
- **Q06.** The section that ranked third after rank fusion placed 8th in text search and 5th in semantic search. The two alternatives for the second group ranked 14th and 3rd, and 3rd and 16th, respectively. After summing the reciprocal rank contributions, both fell outside the top three. The copilot receives more candidates and passed Q06. The overall weighting remains unchanged, and the drop in Recall@3 coverage is reported separately.
- **RF-43.** The catalog and the validity filter use the same clock. [MockMvc](../src/test/java/cloud/bigfito/rag/controller/catalogo/VigenciaAtlasPantallaTests.java) tests covered four points in time, immediately before and exactly at midnight at both the start and end of December 15 in Mexico City. The tests verified inclusion of both validity endpoints, exclusion of expired entries, and numbering.

### Repeat search benchmark

In the [second benchmark of 72 queries per environment](8e-latencias-seguimiento.csv), the only change in the top three candidates compared with the first Atlas benchmark was for the COD check in hybrid search. On the M10, `POL-DEVO-002#5` ranked first in both text and hybrid search. Metrics for the 19 document retrieval cases remained unchanged, including the Q06 limitation. The percentiles exclude the five additional checks.

| Search mode | Local p50 | Atlas p50 | Local p95 | Atlas p95 |
|---|---:|---:|---:|---:|
| Text | 18.4 ms | 106.0 ms | 40.8 ms | 307.5 ms |
| Semantic | 63.3 ms | 193.6 ms | 76.3 ms | 250.1 ms |
| Hybrid | 84.2 ms | 206.3 ms | 103.4 ms | 279.0 ms |

### Failure recovery

[Atlas diagnostics](../src/main/java/cloud/bigfito/rag/config/DiagnosticoEsperasAtlas.java) distinguish command timeouts from Spring client monitor timeouts. They log the channel, the operation from a fixed list, and its duration. The configured timeouts remain unchanged. Server selection can time out before the client issues a command. These diagnostics cannot establish the cause of the earlier 8D timeouts.

The [UI test](../src/test/java/cloud/bigfito/rag/controller/catalogo/RecuperacionAtlasPantallaTests.java) interrupts a semantic query and follows the retry link. The search mode, accents, and punctuation in the query are preserved. The [integration test](../src/test/java/cloud/bigfito/rag/RecuperacionCatalogoIT.java) restricts server selection only on the test client and restores it before following the link.

The local environment passed **7/7** checks and the M10 passed **7/7**. These covered five catalog cases, recovery, and timing. The UI retrieved `FAQ-DESC-002` on retrying the search for `BIENVENIDA`. The tests used MockMvc with the actual repositories. Only the test client was subject to the restriction. The cluster stayed online.

The M10 integration tests recorded two monitor timeouts of 5151 and 5052 ms. The traces point to the MongoDB driver writing messages. No command timeouts occurred during those tests. Distinguish these warnings from the unavailability caused by the test selector. If the issue recurs, correlate the time, channel, and duration with the failed operation before changing the configuration.

### Targeted test with Claude Opus 5.5

After the fixes, we evaluated only Q06, Q13, and Q19 on the M10. The result was **3/3** under strict criteria, with eight of eight claims supported and zero citations to sources outside their validity periods. The evaluator’s overall status is `incompleto` because we selected three of the thirty questions. The original RF-41 result stands. The two runs are scored separately.

| Case | Evidence from the turn | Supported claims | Duration | RF-41 subtotal |
|---|---|---:|---:|---:|
| Q06 | The bank card’s priority and the allocation of the remainder to the gift card match `POL-DEVO-008#3` and `POL-TARJ-003#2`. The currency appears in `POL-DEVO-008#2`. | 4/4 | 16 456 ms | 0.114972 USD |
| Q13 | `precio_producto` returned 349.00 MXN for `WM-CC-2402` in Mexico. We verified the SKU, price, and currency in the response. | 2/2 | 11 254 ms | 0.145508 USD |
| Q19 | After the context-setting turn, `detalle_pedido` looked up `WM-0016` again. We checked the tracking number and carrier against the new tool event. | 2/2 | 22 069 ms | 0.185568 USD |

The external meter recorded 128 543 input tokens and 3625 output tokens for the targeted test. The RF-41 subtotals add up to 0.446048 USD. The meter also includes the Q19 setup turn, the judge, and calls in the tool loop.

| Claude usage | Requests | Estimated cost |
|---|---:|---:|
| Initial full evaluation | 63 | 3.870280 USD |
| Targeted rerun | 10 | 0.586672 USD |
| Total for 8E | **73 of 100** | **4.456952 of 6.50 USD** |
| Unused balance | 27 | 2.043048 USD |

The simulation recorded no network timeouts. The targeted test recorded one monitor timeout of 5133 ms and no command timeouts. The final count was 87 FAQs, 227 sections, and zero records across the four operational collections. The temporary account had the project-scoped `wellmart_app` role. We revoked the account and confirmed its removal through the connector. We removed the temporary containers, networks, and volumes.

### Operational comparison and budget

| Aspect | Local environment | Atlas with option B |
|---|---|---|
| Indexes and vectors | The load process generates vectors with the local service and manages MongoDB and the search process. | Atlas manages indexing of `content` with `voyage-4`. The [8C edit](OLA-8-AVANCE.en.md#repeat-load-and-automatic-updates) appeared after 5.275 s and the restored version after 8.030 s, including polling time. No equivalent local timing is available for that edit. |
| Operations | The team maintains local storage, processes, and backups. | The team manages roles and connectivity and monitors synchronization and usage. PostgreSQL and the vectors for history and customer memory remain local. |
| Measurement environment | Local lab. | Isolated evaluation environment. |

The comparison uses retrieval metrics and response times.

**8E approved for closure on December 14, 2026.** The project lead accepted the comparative report and authorized the [8F rehearsal](8F-REVERSION.en.md). The [8H closeout](8H-VERIFICACION.en.md#configuration-and-closeout) documented the subsequent verification. The Q06 result and monitor warnings remain on record. This approval does not authorize the operational migration or a change to the default profile.
