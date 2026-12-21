# RF-64 · Subphase B · History and memory vectors in Atlas

[Español (México)](SUBFASE-B-PLAN.md) · **English (US)**

**December 15, 2026 · Subphase B complete, phases B0 through B9**

[Migration plan, §2.3, §2.4, §3.2, and Phase 3](MIGRATION-TO-ATLAS.en.md) · [Wave 8 progress](OLA-8-AVANCE.en.md) · [Assignments](SUBFASE-B-ENCARGOS.en.md)

## Objective

Before Subphase B, the `atlas` profile used the local `voyage-4-nano` service to compute three vectors, one for each conversation title (`session.title_embedding`), one for each approved memory (`customer_memory.memory_embedding`), and one for the question used to search them. This was option B, selected in Wave 8.

Subphase B adds two `autoEmbed` indexes in Atlas using `voyage-4` for these texts, following the approach already in use for `faq` and `policy`. This removes the `atlas` profile’s dependency on the `embeddings` container. The `local` profile stays the same.

## Design decisions

| # | Decision | Rationale |
|---|---|---|
| D1 | Add the `wellmart.memoria.modo-vector` property with two possible values, `local` and `atlas-auto-embed`. It defaults to `local` and reuses the `ModoVector` enum from `BusquedaProperties`. | This lets the team enable Subphase B independently of knowledge search and deploy the code before changing the indexes. |
| D2 | In `atlas-auto-embed` mode, searches send `query.text` normalized to NFC. They use ANN with `numCandidates = max(100, limite)` and retain both the filter and the subsequent `$match` on `customer_id` and expiration. | This works regardless of whether `autoEmbed` supports `exact: true`. Each customer has few enough documents for 100 candidates to cover them all. |
| D3 | In `atlas-auto-embed` mode, the application neither computes nor stores vectors. It saves the title with `ponerTitulo(id, titulo, null)` and the memory without `memory_embedding`. Replacing a fact removes its old vector. | Atlas generates the vectors for `metadata.title` and `content`. Any leftover local vector would become stale. |
| D4 | An Atlas provider failure triggers `ExcepcionEmbeddings` through the detection logic already used by `MongoConocimientoBusquedaRepository`. | History displays the existing warning, and the turn proceeds without memories, just as it does when the local service fails today. |
| D5 | Set the `atlas` profile thresholds (`historial.puntaje-minimo` and `memoria-cliente.puntaje-minimo`) in `application-atlas.yml` after measuring them in B2. The `local` profile keeps 0.69 and 0.66. | Scores from `voyage-4` and `voyage-4-nano` are not comparable. |
| D6 | Rollback to Community uses `rehidratar_locales.py`, which already rebuilds `title_embedding` and `memory_embedding` from text. | Returning to the lab is independent of Atlas vectors. B5 must confirm that the script processes documents without vectors. |
| D7 | Create two new `autoEmbed` indexes, `session_autoembed_index` on `metadata.title` and `memory_autoembed_index` on `content`. Leave `session_vector_index` and `memory_vector_index` intact until B9. | The code on `main` searches the existing indexes with local vectors. Changing those indexes would break `main` even if the code stayed the same. The M10 has no hard limit on the number of indexes, which increases from 7 to 9. |
| D8 | In Atlas mode, the validator accepts `title_embedding` and `memory_embedding` as optional fields. Retain existing vectors until B9. | Until the branch merges, `main` continues to write and read local vectors. |

## Branch and isolation

- All work takes place on the `atlas-embeddings` branch, created from `main` at `365f5de`. Its working directory is `trabajo-atlas-embeddings/`, excluded via `.git/info/exclude`. The primary working directory stays on `main`. The application runs from there.
- Each assignment uses a `subfase-b/eN-...` branch created from `atlas-embeddings` and merged back into it. Git disallows a branch named `atlas-embeddings/eN` while `atlas-embeddings` exists.
- `main` receives a single merge in B8.
- The branch does not isolate data. Both versions of the application use the `wellmart` database on the M10. Until B8, tests of the application on the branch therefore target only `wellmart_prueba`. Writing to `wellmart` would create titles and memories without local vectors, so `main` would miss them in semantic searches.
- Compose uses one project, `mongodb-search`. The branch directory shares local ports, databases, and volumes with `main`. Never run local integration tests from both directories at the same time.

## Phases

| Phase | Work | Owner | Criteria for advancing |
|---|---|---|---|
| **B0** Approval | Approve sending titles and memories to Voyage through Atlas (DPA). Decide whether to mask `WM-####` order numbers in titles before saving them. Authorize token usage. | Project owner | Decision recorded in this document |
| **B1** Tools | Run E1 (script `04` with Atlas mode and tests) and E4 (measurement tool) in parallel. | Opus 5.5 subagents (high) | Tests pass and the lead completes the review |
| **B2** Atlas measurements | Run script `04` in Atlas mode against `wellmart_prueba`. Measure indexing lag and scores and propose both thresholds. Check whether `exact: true` works with `autoEmbed`. Under D2, this result is for information only. Delete the test data. | Lead, with authorization | B2 criteria met. Otherwise, keep option B, discard the branch, and end the plan here. |
| **B3** Repositories | Assignment E2. | Opus 5.5 subagent (high) | `mvnw test` passes and review is complete |
| **B4** Services and configuration | Assignment E3 using the B2 thresholds. | Opus 5.5 subagent (high) | `mvnw test` passes and review is complete |
| **B5** Branch regression testing | Run `mvnw verify`, Node and Python tests, and local integration tests with `-Pintegracion`. Rehearse with two operators and two customers against `wellmart_prueba` in Atlas. Check `rehidratar_locales.py` with documents that lack vectors. | Lead | All checks pass |
| **B6** New indexes in `wellmart` | Run script `04` in Atlas mode against `wellmart` to create the two D7 indexes and apply the D8 validator. Wait until both indexes are `READY`. Use read-only queries to confirm that they find existing titles and memories. Check that `main` still works. | Lead, with authorization | Indexes are queryable and `main` is unchanged |
| **B7** Documentation | Assignment E5 on the branch. | Opus 5.5 subagent (high) | Lead review |
| **B8** Merge and activation | Enable `wellmart.memoria.modo-vector: atlas-auto-embed` and the thresholds in `application-atlas.yml`. Merge `atlas-embeddings` into `main`. Verify each customer’s history and memory using the application on `main`. | Lead, with authorization | Post-merge verification passes |
| **B9** Cleanup | Drop `session_vector_index` and `memory_vector_index` from `wellmart` and remove `title_embedding` and `memory_embedding` with `$unset`. | Lead, with separate authorization | Counts and searches match expectations |

E1 and E4 are independent. E2 starts after B2. E3 starts after E2 because it uses the new methods. E5 starts after B6.

**Rollback.** Before B8, simply skip the merge. The code on `main` is unchanged, and the two new indexes can be dropped. Between B8 and B9, revert to `wellmart.memoria.modo-vector: local`. Documents created during that interval lack local vectors, so rebuild them with `rehidratar_locales.py`. After B9, recreate both indexes and rehydrate all vectors.

## B2 criteria

| Measurement | Criterion |
|---|---|
| Indexing lag from document insertion to appearance in `$vectorSearch` | 95th percentile of 120 s or less across 10 titles and 4 memories |
| History ([casos-puntaje-semantico.json](../src/test/resources/historial/casos-puntaje-semantico.json)) | A threshold lets at least 18 of 20 paraphrases through and blocks all 20 unrelated questions. Report results for questions loosely related to retail. |
| Memory (cases from [MemoriaClienteMedicionIT](../src/test/java/cloud/bigfito/rag/MemoriaClienteMedicionIT.java)) | A threshold lets all 10 related questions through and blocks all 10 unrelated questions |
| Isolation | With two synthetic customers, no results are expired or belong to the other customer |
| Cost | Record token usage during measurement. Estimate usage per turn with a customer, per history search, and per new title or memory. |

## Known impact

- **Privacy.** The first 120 characters of the first question form the title. A memory contains text approved by the operator. The system still generates no embeddings for `session_event` or `usuario` (§2.4).
- **Lag.** A newly approved memory or new conversation appears in semantic search only after Atlas indexes it. History text search finds them immediately.
- **Dependency.** Even without `embeddings`, the `atlas` profile still works. A Voyage outage affects knowledge, history, and memory at the same time.
- **Cost from B6 onward.** The new indexes generate embeddings for existing texts and any that `main` continues to create, even before the merge.
- **Maintenance.** There will be two code paths, `local` with manual vectors and `atlas` with `autoEmbed`.
- **Wave 8 checks.** `integridad.py`, `inventario.py`, and `verificacion_posterior.py` require local vectors. They remain unchanged as historical evidence from 8H. A new post-cutover verification would need to use the Subphase B contract.

## Out of scope

Generating embeddings for `session_event`, changing the `voyage-4` model, or modifying the `local` profile, the `embeddings` service, or the corpus loading process.

## Activity log

- **B0 · December 14, 2026.** The project owner approved phase B0, authorizing the transfer of conversation titles and approved memories to Voyage through Atlas and token usage for Automated Embedding. The owner did not request masking `WM-####` order numbers in titles, so the application continues to store them as before. The data remains synthetic.
- **B1 · December 14, 2026.** Work on E1 and E4 began on the `subfase-b/e1-script-memoria` and `subfase-b/e4-medicion` branches.
- **B1 · December 15, 2026.** E1 and E4 passed review and merged into `atlas-embeddings`. In E1, script `04` gained an `atlas_autoembed` mode that creates `session_autoembed_index` and `memory_autoembed_index` without touching the existing indexes. 16 of 16 Node tests pass. E4 added `medicion_subfase_b.py` with test cases in `casos_subfase_b.json`. 107 of 107 Python tests in `migration/tests` pass. None of the tests connected to Atlas. B2 still needs to confirm that the M10 accepts `autoEmbed` on `metadata.title` and that untitled sessions do not block the index.
- **B2 · December 15, 2026.** The authorized measurement ran through the Atlas connector against `wellmart_prueba` on the M10 cluster. It met the criteria. Scores are available in [b2-puntajes.csv](b2-puntajes.csv).

  | Measurement | Result |
  |---|---|
  | Indexes | Atlas accepted `autoEmbed` with `voyage-4` on `metadata.title` and `content`. Both indexes reached `READY` within a few minutes. An untitled session stays out of the index without blocking it. |
  | Indexing lag | All 31 titles and 9 memories appeared on the first poll, about 5 s after insertion. The criterion was a 95th percentile of 120 s. |
  | History | For 20 of 20 paraphrases, the expected result ranked first, with scores from 0.7612 to 0.8541. Unrelated questions scored 0.5691 to 0.6605. Questions loosely related to retail scored 0.5934 to 0.7191. |
  | Memory | For 10 of 10 related questions, the expected result ranked first, with scores from 0.7063 to 0.8328. Unrelated questions scored 0.5693 to 0.6458. |
  | Isolation | Neither collection returned expired results or results for another customer. |
  | `exact: true` | Atlas accepts it with `autoEmbed` in both collections. D2 still applies (ANN with 100 candidates). |

  **Thresholds for the `atlas` profile.** `historial.puntaje-minimo` = **0.72** (20 of 20 paraphrases passed, with no unrelated or loosely related questions) and `memoria-cliente.puntaje-minimo` = **0.68** (10 of 10 related questions passed and no unrelated questions did). With `voyage-4-nano` and 0.69, history search accepted 18 of 20 paraphrases and 2 loosely related questions.

  **Deviations from the plan.** The connector cannot run `mongosh` or the E4 tool, so the team created the collections without validators and defined the indexes exactly as script `04` does in Atlas mode. It inserted the same E4 cases with the fields the indexes read. A single poll per collection measured the lag at a resolution of about 5 s. Script `04` in Atlas mode and `medicion_subfase_b.py` have yet to run against Atlas. The estimate was about 40 short texts indexed and roughly 85 queries, on the order of 2 000 tokens.

  **State of `wellmart_prueba`.** The empty `session` and `customer_memory` collections remain in place with `session_autoembed_index` and `memory_autoembed_index` for the B5 rehearsal. The `wellmart` database was unchanged.
- **B3 · December 15, 2026.** E2 passed review and merged into `atlas-embeddings`. `HistorialRepository` now has `buscarSemanticaTexto` and `buscarHibridaTexto`, and `MemoriaClienteRepository` has `buscarRelevantesTexto`. All three methods query the `autoEmbed` indexes with `query.text` and ANN. A memory with an empty vector is saved without `memory_embedding`, and replacing a fact deletes its previous vector. The code for detecting provider failures is now in `repository/ConsultaAutoEmbed`. Existing methods are unchanged. All 1112 tests passed with `mvnw test` (11 new). For E3, note that the repositories do not normalize text to NFC. To save a memory without a vector, the service passes an empty vector in `NuevaMemoria`.
- **B4 · December 15, 2026.** E3 passed review and merged into `atlas-embeddings`. `MemoriaProperties` now has `modoVector` (`wellmart.memoria.modo-vector`, defaulting to `local`). In `atlas-auto-embed` mode, `HistorialService`, `MemoriaClienteService`, and `ConversacionMemoriaService` make no calls to `EmbeddingsService`. They pass the NFC-normalized query to the `...Texto` methods, save the memory with an empty vector, and save the title without a vector. The `ValidacionLocal` validator rejects this mode in the `local` profile. The mode and the 0.72 and 0.68 thresholds remain commented out in `application-atlas.yml` until B8 and must be enabled together. All 1128 tests passed with `mvnw test` (16 new).
- **Open items for B5.** The `ValidacionAtlas` validator lets the `atlas` profile start only with the `wellmart` database. Targeting `wellmart_prueba` from the branch therefore requires a change or a dedicated test. Atlas testing still needs to confirm that hybrid history search receives the semantic score from the `autoEmbed` branch within `$rankFusion`. This requires `session_text_index` in `wellmart_prueba`.
- **B5 · December 15, 2026 · partial results.** Regression testing on `atlas-embeddings` (`1a2a937`).

  | Check | Result |
  |---|---|
  | `mvnw verify` | All 1128 Java tests passed. The build produced the JAR. |
  | Node | 66 of 66 passed across chat, agent activity, knowledge, memory, and data loading. |
  | Python | 107 of 107 passed in `migration/tests` and 11 of 11 in `knowledge-base/carga/tests`. |
  | `rehidratar_locales.py` (D6) | A title or memory without a valid vector enters the pending list for recalculation. The test `test_repara_solo_operativos_ausentes_o_invalidos` covers this behavior. |
  | Application queries in Atlas | On `wellmart_prueba`, the connector ran the queries generated by `pipelineSemanticaTexto`, `pipelineHibridaTexto`, and `pipelineRelevantesTexto`. They return only unexpired documents for the requested customer. The documents had no local vectors. |
  | Hybrid history search | `$rankFusion` returns the semantic score from the `autoEmbed` branch in `scoreDetails` (0.789 and 0.821). The 0.72 filter discards results that match only semantically and score below that threshold. |

  **Tests skipped.** Local integration testing with `-Pintegracion` requires a dedicated disposable instance with the full lab setup ([v1.0.2 procedure](../docs/historico/estabilizacion-v1.0.2/README.en.md#reproducing-the-run-on-a-disposable-copy)). The team had not set one up. Docker hosts a PostgreSQL container for another project, which the team left untouched. Unit tests cover the unchanged `local` path.

  **Coverage gap.** The full application has yet to run against Atlas in `atlas-auto-embed` mode because `ValidacionAtlas` accepts only the `wellmart` database. Testing covered the queries alone. The first full run with live services will take place in B8.

  **B6 prerequisite.** The Atlas connector cannot modify validators (`collMod`). Without the Atlas mode validator, `customer_memory` rejects a memory that lacks `memory_embedding` (code 121). B6 requires running script `04` with `mongosh` and a provisioning identity on `wellmart`.

  **State of `wellmart_prueba`.** The `session` and `customer_memory` collections are empty and have `session_text_index`, `session_autoembed_index`, and `memory_autoembed_index`. Neither collection has a validator.
- **B5 · December 15, 2026 · local integration.** The team set up a disposable lab copy in `trabajo-atlas-embeddings/` with Compose project `wellmart-subfase-b`, dedicated ports (MongoDB 27117, PostgreSQL 5532, embeddings 8182), data in the branch’s `data/` directory, and an environment file with keys generated for the copy. Setup followed the README instructions for the PostgreSQL schema, data, and role (1000 orders, 50 rules at 0), MongoDB scripts `01`, `04`, `08`, and `07`, corpus loading (87 FAQs and 227 sections), and provisioning four test operators.

  | Check | Result |
  |---|---|
  | `verificar-entorno.ps1` (RF-47) | `RESULTADO: OK` for all 16 stages, including smoke tests 03, 06, and 09 |
  | `mvnw verify -Pintegracion` | All 1128 unit tests and **133 of 133 integration tests across 18 classes** passed. The v1.0.2 baseline was 131 across 17 classes |
  | E1 script `04` | Ran in `local` mode against MongoDB Community 9.0.8 without errors |

  The team stopped the copy with `docker compose down`. Its data remains in `trabajo-atlas-embeddings/data/` and its secrets volume in Docker. The lab on `main` was untouched. This completes B5 except for running the full application against Atlas in `atlas-auto-embed` mode, scheduled for B8.
- **B6 · December 15, 2026 · preparation.** The project owner authorized B6. Because the connector cannot change validators, the team runs script `04` through [aplicar_subfase_b.ps1](aplicar_subfase_b.ps1). The PowerShell script prompts for a provisioning account URI without displaying it, rejects the `wellmart_app`, `wellmart_alta`, and `wellmart_pruebas` accounts and any non-Atlas host, and runs `mongosh` in a disposable container. With no parameters it targets `wellmart_prueba`. With `-Base wellmart` it requires typed confirmation. Script `04` no longer resubmits an index when the only changes are defaults that Atlas added, such as `numPartitions`. This avoids rebuilding `session_text_index`. The plan is to rehearse on `wellmart_prueba`, perform read-only verification through the connector, apply the changes to `wellmart`, and verify again.
- **B6 · December 15, 2026 · rehearsal on `wellmart_prueba`.** The project owner ran `aplicar_subfase_b.ps1` without parameters. The connector verified the following results.

  | Check | Result |
  |---|---|
  | Collections | `session`, `session_event`, and `customer_memory`. The script created `session_event`, which did not previously exist. |
  | Standard indexes | All nine from the script, three per collection, including TTL indexes. |
  | Search indexes | `session_text_index`, `session_autoembed_index`, and `memory_autoembed_index` reached `READY` with the expected definitions. The script did not create `session_vector_index` or `memory_vector_index`. |
  | Validator for `customer_memory` | Accepts a memory without `memory_embedding`. Rejects a 3-dimensional vector and a field outside the schema. |
  | Search | The application query finds the memory with no vector and a 64-bit `customer_id` (score 0.83). |

  The team deleted the test document. This was the first run of script `04` in `atlas_autoembed` mode against Atlas.
- **B6 · December 15, 2026 · applying changes to `wellmart`.** The project owner ran `aplicar_subfase_b.ps1 -Base wellmart`. Read-only verification through the connector produced the following results.

  | Check | Result |
  |---|---|
  | New indexes | `session_autoembed_index` and `memory_autoembed_index` reached `READY` with `autoEmbed` using `voyage-4` and the expected filters |
  | Existing indexes | `session_text_index`, `session_vector_index`, and `memory_vector_index` remained `READY` with unchanged definitions (1024-dimensional vectors, cosine similarity) |
  | Standard indexes | All four on `session` and all four on `customer_memory` remained unchanged |
  | Counts | `faq` 87, `policy` 227, `usuario` 12, `session` 6, `session_event` 32, and `customer_memory` 2, accounting for all 366 documents from cutover. The 6 titles and 2 memories retain their local vectors |
  | Semantic search | The 6 existing titles and 2 memories appear in the new indexes. A question about home delivery, filtered by customer and expiration, returns the three shipping titles with scores from 0.78 to 0.79. The others score below 0.72 |

  The code on `main` is unchanged and still uses the existing indexes. From this point on, Atlas generates embeddings for titles and memories created by `main`. The comparison uses the 8H cutover counts because no one took a count immediately before applying the changes.
- **B7 · December 15, 2026.** E5 passed review and merged into `atlas-embeddings`. It updates `README.en.md`, `MODELO-MEMORIA-MONGODB.en.md`, `rf-64-mongodb-atlas.en.md`, `operacion-y-decisiones.en.md`, `matriz-trazabilidad.en.md`, two execution notes in `MIGRATION-TO-ATLAS.en.md`, and the architecture diagram JSON. The documents describe the `atlas` profile with the mode enabled as planned for B8. Until then, all three properties remain commented out in `application-atlas.yml`. The `local` profile and historical Wave 8 documents are unchanged. The team still needs to regenerate the diagram HTML and image from the JSON. The `iniciar-atlas.ps1` launcher still starts `embeddings`, which the `atlas` profile will no longer use.
- **B8 · December 15, 2026.** The project owner authorized this phase. The team enabled `wellmart.memoria.modo-vector: atlas-auto-embed` and the 0.72 and 0.68 thresholds in `application-atlas.yml` on the branch (1128 Java tests, zero failures). The team merged `atlas-embeddings` into `main` locally (`27e3612`) without pushing to `origin`. The project owner started the application from `main` with the `atlas` profile and walked through a scenario for customer 1, asking one question in a conversation, closing it, and approving the summary.

  | Check | Result |
  |---|---|
  | Application log | No errors or warnings. The turn retrieved 2 memories above the minimum score of 0.68 and produced an answer with 2 verified citations |
  | New conversation | Has a title and no `title_embedding`. The previous 6 retain their vectors |
  | New memory | Summary saved without `memory_embedding`. The previous 2 retain their vectors |
  | Counts | `session` 7, `session_event` 38, and `customer_memory` 3. Counts for `faq` 87, `policy` 227, and `usuario` 12 were unchanged |
  | Semantic search through the connector | The new memory scores 0.82 on retrieval. The new title appears in `session_autoembed_index` with a score of 0.7216 for «reglas para mandar productos a casa» |

  **Walkthrough coverage gap.** The log shows no history searches from the application. The team verified the equivalent query through the connector.

  **Observation.** The new title combines two topics (shipping and order status) and scored just above the 0.72 threshold. Single-topic titles scored 0.75 to 0.76 for the same question. The B2 measurement used single-topic titles, so the team should monitor this threshold for titles that combine topics.
- **Follow-up after B8 · December 15, 2026.** The team regenerated the [HTML diagram](../docs/wellmart-roc-architecture.html) (Spanish) and its [image](../docs/img/arquitectura.png) (Spanish) from the JSON updated in B7. The output passed the tool’s automatic checks, and the image retained its previous dimensions. Testing history search in the UI and completing B9 are still pending.
- **History test · December 15, 2026.** The project owner searched conversation history in the application. The log shows one semantic search and one hybrid search with 4 results each and no errors or warnings.
- **B9 · December 15, 2026.** After that test, the project owner authorized cleanup. The team used the connector to perform it on `wellmart`.

  | Operation | Result |
  |---|---|
  | Drop `session_vector_index` and `memory_vector_index` | Both dropped |
  | Remove `title_embedding` from `session` | Updated 6 documents. None retain the field |
  | Remove `memory_embedding` from `customer_memory` | Updated 2 documents. None retain the field |
  | Counts before and after | Unchanged at `faq` 87, `policy` 227, `usuario` 12, `session` 7, `session_event` 38, and `customer_memory` 3 |
  | Remaining indexes | `session_text_index`, `session_autoembed_index`, and `memory_autoembed_index` are `READY`. Standard indexes are unchanged |
  | Search after cleanup | Retrieval returns customer 1’s titles and memories with the same scores as before |

  As of B9, reverting to `local` mode in the `atlas` profile requires recreating both vector indexes and rebuilding the vectors with `rehidratar_locales.py`. The local lab retains its indexes and vectors.
- **History threshold review with two-topic titles · December 15, 2026.** The team used the connector in `wellmart_prueba` to test `session_autoembed_index` with 10 titles combining two topics from the B2 cases, 20 paraphrases (one per topic), and 10 short searches of two or three words. For comparison, the team ran the same short searches against 10 single-topic titles. Scores are available in [umbral-historial-dos-temas.csv](umbral-historial-dos-temas.csv). The team deleted all 20 test documents.

  | Group | Two-topic titles | Single-topic titles |
  |---|---|---|
  | Paraphrases (20) | 0.7243 to 0.8175, mean 0.772. All expected results ranked first | 0.7612 to 0.8541, mean 0.810 (B2) |
  | Short searches (10) | 0.6913 to 0.8256, mean 0.758 | 0.7255 to 0.8458, mean 0.785 |
  | Unrelated questions (20), highest score | 0.6720 | 0.6605 (B2) |
  | Questions loosely related to retail (15), highest score | 0.6909 | 0.7191 (B2) |

  | Threshold | Valid, two topics (30) | Valid, one topic (30) | Unrelated (40) | Loosely related, one topic (15) | Loosely related, two topics (15) |
  |---|---:|---:|---:|---:|---:|
  | 0.72 (current) | 29 | 30 | 0 | 0 | 0 |
  | 0.71 | 29 | 30 | 0 | 1 | 0 |
  | 0.70 | 29 | 30 | 0 | 2 | 0 |
  | 0.69 | 30 | 30 | 0 | 2 | 1 |

  A two-topic title scores about 3 or 4 hundredths lower than a single-topic title. At 0.72, no unrelated or loosely related questions pass, but four valid searches fall within one hundredth of the threshold. Semantic search misses one short query («puntos Aura», 0.6913). Hybrid search retrieves it through keyword matching. The sample is small and synthetic.
- **History threshold change · December 15, 2026.** Based on those measurements, the project owner decided to lower `wellmart.historial.puntaje-minimo` in the `atlas` profile from 0.72 to **0.70**. At 0.70, the same valid searches in the sample pass with roughly two hundredths more headroom. No unrelated questions pass, and 2 of 15 questions loosely related to retail pass for single-topic titles. The customer memory threshold remains at 0.68, and the `local` profile retains 0.69. The 0.72 values recorded for phases B2 through B9 reflect the threshold in effect at the time.
