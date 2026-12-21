# RF-64 · Wave 8 progress

[Español (México)](OLA-8-AVANCE.md) · **English (US)**

**December 14, 2026.** Work on 8A and 8B began on `codex/roc8-atlas` at `4b03e76`. The [local v1.0.2 baseline](../docs/historico/estabilizacion-v1.0.2/README.en.md) still applies. The [RF-64 specification](../docs/rf-64-mongodb-atlas.en.md) defines the completion criteria.

**Wave 8 complete.** The [8H cutover and verification](8H-VERIFICACION.en.md#cutover-results) reconciled 366 documents in Atlas. RF-41 improved from 28/30 in [8E](8E-EVALUACION.en.md) to 30/30 in 8H. The following sections record the status of each stage as of its respective date.

## 8A · Target and limits

| Check | Result |
|---|---|
| Approved target | M10 dedicated to Wellmart ROC on GCP in the `CENTRAL_US` region. MongoDB 8.0.40. |
| Initial inspection | The team verified the M10 and the connection host. Before the first load, `wellmart` and `wellmart_prueba` had zero visible collections. |
| Access | The team verified one access list entry, defined two custom roles, and checked effective permissions in 8D. |
| Data | Only the `content` field of `faq` and `policy` from the 60 synthetic PDFs. The team evaluated option B with local vectors for history and memory. Chat messages and credentials are excluded from embedding generation. |
| Model | `voyage-4` via `autoEmbed`. In this mode, local preparation produces documents without manually supplied vectors. |
| Scope | The cluster tier stayed the same. There were no calls to Claude. |

**Storage.** The project owner confirmed that *Storage Scaling* remained enabled, as [MongoDB requires for Automated Embedding](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/) on an M10.

**Compute.** The project owner disabled *Cluster Tier Scaling* before the load. The connector confirmed the M10 tier and target region.

The size of the corpus in bytes does not indicate the token count. Calls to Claude require a separate budget.

## 8B · Local implementation

| Area | Deliverable | Evidence |
|---|---|---|
| MongoDB | [Validators and indexes](../data-models/mongodb-model/01-colecciones-e-indices.js) and [queries](../data-models/mongodb-model/02-consultas-busqueda.js) for local and Atlas modes. Atlas mode uses `content` and `query.text`. | [Mock catalog tests](../data-models/mongodb-model/tests/conocimiento.test.cjs) |
| Java | [Atlas profile](../src/main/resources/application-atlas.yml) with [target validation](../src/main/java/cloud/bigfito/rag/config/ValidacionAtlas.java). Chat and both catalogs retain text search. On Atlas, semantic and hybrid knowledge searches bypass the local embedding service. | [Queries](../src/test/java/cloud/bigfito/rag/repository/busqueda/BusquedaAtlasTests.java) and [connections](../src/test/java/cloud/bigfito/rag/config/ValidacionAtlasTests.java) |
| Data loading | [Corpus preparation](../knowledge-base/README.en.md#prepare-the-corpus-for-atlas-without-uploading-data) and verification. On Atlas, the initial load requires both knowledge collections to be empty. Repeat loads are restricted to `wellmart_prueba`. | [Python tests](../knowledge-base/carga/tests/test_carga.py) and [simulated load](../knowledge-base/carga/tests/carga.test.js) |

### Local checks

- PDFBox extracted 87 FAQs and 227 sections with unique IDs within each collection. The 314 `content` fields total 208 481 UTF-8 bytes. In `atlas_autoembed` mode, the process produced zero manual vectors and made zero embedding requests.
- All 42 Node.js UI tests, 16 Node.js tests for MongoDB scripts and data loading, and 11 Python tests passed. In a temporary copy, the team separately changed the model name, how `queryVector` was sent, and the initial load safeguard. Each change caused failures. All 16 tests passed after the team restored the code.
- The final Java regression run passed 1063/1063 cases across 88 Surefire test classes, including the 17 Atlas configuration checks.
- The team isolated a copy in Docker with its own volumes and ports, synthetic operators, and a read-only local model. RF-47 and the corpus verifier passed, including 18 filtered queries. The second load reproduced 87/87 FAQs and 227/227 sections exactly.
- Failsafe passed 131/131 local integration cases across 17 classes using the v1.0.2 test selection. This run used the first integrated 8B build, with 1046 Surefire cases. The final Java regression run and Python tests later covered the additional Atlas URI checks.
- The local RF-41 simulation completed all 30 questions with 30 correct answers and zero skips. There were no requests to Claude. The 19 questions with scorable sources reproduced the v1.0.2 results.

| Local search mode | Recall@3 | MRR |
|---|---:|---:|
| Text | 14/19 | 0.5132 |
| Semantic | 17/19 | 0.7412 |
| Hybrid | 19/19 | 0.8026 |

Run these local checks from the repository root. They do not load data remotely.

```powershell
.\mvnw.cmd -o -B verify
node --test src/test/js/actividad-agente.test.js src/test/js/chat.test.js
node --test data-models/mongodb-model/tests/conocimiento.test.cjs knowledge-base/carga/tests/carga.test.js
python -B -m unittest discover -s knowledge-base/carga/tests
```

Checks that use services follow the [isolation procedure](../docs/historico/estabilizacion-v1.0.2/README.en.md#reproducing-the-run-on-a-disposable-copy). Java totals from different runs overlap.

## 8C Loading and verifying data in Atlas

The loader read the 60 synthetic PDFs, prepared the documents without manual vectors, and committed the transaction to the final database, `wellmart`. It inserted 314 documents without replacing or deleting any. Verification ran with `--skip-repeat` on this database.

| Collection | Loaded | In effect | Result |
|---|---:|---:|---|
| `faq` | 87 | 85 | Five PDFs, text and vectors for `content` |
| `policy` | 227 | 215 | 55 policies, text and vectors for `content` |
| `usuario`, `session`, `session_event`, `customer_memory` | 0 | N/A | The schema is in place. Operational data remains at the source. |

Verification covered six validators, 14 explicitly defined standard indexes, and seven queryable search indexes in the `READY` state. The knowledge vector indexes specify `autoEmbed` with `voyage-4`. History and memory retain the local manual vector definitions for this stage.

The team compared all 314 documents in full against a second PDFBox extraction and confirmed all 161 links in both directions. To reproduce the SHA-256 hashes, sort the documents by `_id` and serialize each list in UTF-8 with Python using `json.dumps(lista, ensure_ascii=False, separators=(',', ':'), sort_keys=True)`.

| Collection | SHA-256 hash of content and metadata |
|---|---|
| `faq` | `623abe41eabe985d05e6c360104cc31205be5a17d235fd95c0f04eafbe2bb74b` |
| `policy` | `71a5e4937f64f666268e5433e344976d3e3d877626d6efceb85b7ce052b301da` |

### Retrieval and relevance

The test used the ten questions from [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py). Each timing includes querying both collections from the test machine. A separate evaluation covers the 19 document-based RF-41 cases.

| Search mode | Local v1.0.2 | M10 | Mean on M10 | Maximum on M10 |
|---|---:|---:|---:|---:|
| Text | 8/10 | 8/10 | 349.5 ms | 740 ms |
| Semantic | 10/10 | 9/10 | 536.9 ms | 1203 ms |
| Hybrid | 9/10 | 9/10 | 619 ms | 1532 ms |

Exact searches, all 18 filtered queries, and all 42 probes for documents no longer in effect passed. Retrieval returned only sources in effect. Semantic and hybrid search both met the 9/10 minimum. For verifier question 4, about a package marked as delivered that the customer never received, the expected policy fell outside the top three results. An expanded query placed `POL-ENVI-004#3` at ranks 5 and 9, respectively. Review this case in the end-to-end evaluation.

Two passes measured the highest semantic score for each RF-08 query using the ten business-related questions and ten unrelated questions from [Fase1IntegracionIT](../src/test/java/cloud/bigfito/rag/Fase1IntegracionIT.java). Hybrid mode used each result’s semantic contribution. The lowest business-related score was 0.66803 and the highest unrelated score was 0.66544. The [Atlas profile](../src/main/resources/application-atlas.yml) uses 0.667 for both modes and retains the text search threshold. In each mode, 10/10 business-related questions passed and the filter blocked 10/10 unrelated questions in the sample. The margin is narrow and needs testing with new queries. After the adjustment, the Java suite passed 1063/1063 tests.

### Repeat load and automatic updates

Repeating the load in `wellmart_prueba` reproduced 87/87 FAQs and 227/227 sections exactly. The team temporarily changed the content in a copy of `FAQ-DEVO-001`. Within 5.275 s, semantic and hybrid searches ranked the copy first for the new text and excluded it from the top three for the previous text. The original content reappeared in search results after 8.030 s. These timings include polling and network latency. The application did not compute any vectors.

Before removing the two temporary collections, the team confirmed that their documents matched the target. Zero test collections remained, and `wellmart` retained all six collections.

### Pilot budget

The pilot used the existing M10. One corpus load into `wellmart` and two into the disposable database accounted for 625 443 UTF-8 bytes of source content before the test edit. Byte volume does not measure token usage. For budgeting purposes, even one million inference tokens at the base rate would cost $0.06 USD. Actual Atlas charges, including any credits, data transfer, and storage, require a billing review. There were no requests to Claude.

## 8D Roles and operational data

### Pretest inventory

The team inspected a temporary in-memory copy of the local source with the original volume mounted read-only. It recorded totals without exporting names, messages, hashes, or credentials.

| Collection | Local | Atlas before 8D |
|---|---:|---:|
| `usuario` | 12 | 0 |
| `session` | 4 | 0 |
| `session_event` | 22 | 0 |
| `customer_memory` | 1 | 0 |

**Option B for history and memory.** All four conversation histories and the memory were still active at measurement time. Cutover requires a fresh inventory because expiration can change these counts. The local service computes vectors for titles and approved memories. The system reserves `autoEmbed` for the content of `faq` and `policy`. No operational data was transferred from the source.

### Permissions and test accounts

The team created both custom roles in the Atlas project and checked the action list against RF-09. Access is limited to the following collections in `wellmart`.

| Role | Collections | Allowed actions |
|---|---|---|
| `wellmart_app` | `faq`, `policy`, `usuario` | `find` |
| `wellmart_app` | `session`, `session_event`, `customer_memory` | `find`, `insert`, `update`, `remove` |
| `wellmart_alta` | `usuario` | `find`, `insert`, `update` |

The team configured three temporary SCRAM users with a six-hour expiration and access limited to the M10. The first two received the custom roles. The third received `readWrite` and `dbAdmin` exclusively on `wellmart_prueba`.

On the first attempt, Atlas returned `AuthenticationFailed` (code 18). The initial RF-09 test passed 3 of 7 cases. The remaining four could not validate MongoDB permissions. An authentication failure does not establish that MongoDB denied permission (code 13). The team removed all three users and confirmed they were gone. The application never received the administrative identity.

### Retry with the Atlas connector

The project owner authorized accounts without automatic expiration for this run. The connector would generate passwords, and the team would revoke access at the end. The connector rejected creation of `wellmart_app` because it did not receive interactive confirmation. This retry generated no credentials and started no tests against the M10. The user inventory confirmed that none of the three test accounts existed.

When the team retried account creation on December 14 at 15:11 (Mexico City time), the connector returned the same message in about three seconds. The result does not establish whether Codex displayed the confirmation prompt. The subsequent inventory still showed no test accounts.

### Verification with accounts created in the Atlas console

On December 14, 2026, the project owner created the three test accounts. The project had a single cluster, the Wellmart M10. The accounts showed `All Resources`, and the tests targeted only that M10. Passwords were entered in masked fields in a local window. The passwords passed through memory and never appeared in the repository, reports, or command line. Spring Boot used the `atlas` profile with PostgreSQL and the local embedding service in an isolated environment. There were no calls to Claude.

| Atlas test | Result |
|---|---|
| Authentication and permissions | All three accounts authenticated. Atlas returned code 13 when the operator provisioning account tried to query conversations or delete operators and when the test account tried to read FAQs or delete sessions in `wellmart`. |
| RF-09 security | 7/7 cases in `SeguridadRf09IT`. |
| Operator provisioning | A transaction inserted two synthetic operators and updated one. Verification after rollback confirmed that zero operators persisted. |
| History | 10/10 cases in `HistorialIntegracionIT`. |
| Customer memory | 5/5 cases across `MemoriaClienteIntegracionIT` and `MemoriaClienteMedicionIT`. |
| Conversations and persistence | 70/70 cases across `MemoriaIntegracionIT`, `MongoSessionRepositoryContractIT`, and `MemoriaClienteRepositoryIT`. They cover operator isolation, expiration before the TTL sweep, and event privacy. |
| Smoke tests | 122/122 checks in `wellmart_prueba`. All 36 index checks, 66 memory checks, and 20 operator checks passed. Each script left zero collections. |
| RF-33 transactional deletion | The team ran an in-memory copy of `10-eliminar-datos-cliente.js` with the target set to `wellmart_prueba` and the library path adjusted for the container. The first customer had no conversations, events, or memories left. The second retained one of each. Removing the synthetic data left zero collections. |

**8D results.** All 92 selected Java cases passed with no skips or aborts. The team counted the 122 MongoDB checks separately. Transactional operator provisioning and RF-33 were additional checks. The local replica set results appear separately to avoid counting the same cases twice.

**Network observation.** The output from all three Java test groups for history and memory included `java.net.SocketTimeoutException`. No cases failed. The summary identifies neither the affected endpoint nor the cause. The latency evaluation should correlate timeouts with operations and services without logging credentials or chat content.

**Environment cleanup.** The team removed the `wellmart_app`, `wellmart_alta`, and `wellmart_pruebas` accounts and confirmed their removal in the console and through the connector. It retained the custom roles and the administrative account. The final inventory of `wellmart` showed 87 FAQs, 227 sections, six validators, and seven search indexes in the `READY` state. All four operational collections were empty. The disposable database had no collections left, and the team removed the local test resources.

### Local checks on a disposable replica set

- The same `SeguridadRf09IT` authorization suite passed 7/7 locally. Smoke test scripts `03`, `06`, and `09` passed 36, 66, and 20 checks, respectively. Each run left `wellmart_prueba` empty.
- With all 87 FAQs and 227 sections loaded, 85/85 history, memory, repository, and isolation tests passed. The initial run, which started without the full corpus, had passed 77/85. Including RF-09, the final Java verification passed 92/92.
- The provisioning user inserted two fictitious operators and updated one within a transaction. Rolling it back left the collection empty again.
- The RF-33 setup included two synthetic customers, each with one operator, one conversation, one event, and one memory. Transactional deletion left zero documents for the first customer and retained all three for the second. The team then removed the control records.

## 8E End-to-end evaluation

### Local preparation on December 14

- In an isolated copy, 1063 Java tests across 88 classes, 58 JavaScript tests, and 11 Python tests passed. The local run required no Atlas credentials or calls to Claude.
- After line ending normalization, the [questions](../src/test/resources/evaluacion/preguntas.json) and [configuration](../src/test/resources/evaluacion/configuracion.json) match the `v1.0.2` tag. The 30 questions run from Q01 through Q30 with no missing dependencies. Nineteen require document sources to calculate Recall@3 and MRR.
- The [RF-41 estimator](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java) projects 72 requests, including 60 for answers and judgments, 11 for tools, and one for a prior turn. With the project settings, the initial estimate is $6.336 USD. The project owner authorized up to 100 total requests and an estimated $6.50 USD for RF-41, including the judge, tools, and retries. The final bill may differ from the estimate.
- The incremental Atlas budget is separate and cumulative across the wave. The console did not show a breakdown of charges attributable to the pilot.

### Results and follow-up

The [8E evaluation](8E-EVALUACION.en.md) compares search modes against the local baseline and documents [retrieval times](8e-latencias.csv) and [all 30 RF-41 results](8e-rf41.csv). The run used 63 Claude requests at an estimated cost of $3.870280 USD. Reviewers manually verified five judgments.

The catalog checks passed with the local embedding service off. Hybrid search retrieved all expected sources in the top three for 18/19 cases. The [Q06 analysis](8E-EVALUACION.en.md#retrieval-and-document-validity) explains the difference between the top three sections and the set the copilot receives. The two failed answers were Q13 and Q19. The timeouts observed in 8D did not recur during the first full RF-41 run.

### Verification after adjustments

- In the isolated local copy, **1084/1084** Java tests across 91 classes, **58/58** JavaScript tests, and **11/11** Python tests passed. The [initial result](8E-EVALUACION.en.md#claude-opus-55-results) remains available for comparison across runs.
- The team fixed tool access when documentary evidence was weak, prioritized exact identifiers in hybrid search, and aligned the catalog date with the filter date. It added recovery checks and timeout diagnostics without changing thresholds or permissions.
- The [seven integration checks](8E-EVALUACION.en.md#failure-recovery) passed in both environments. The Atlas connection monitor recorded two timeouts. The team verified retry behavior from the FAQ screen after a controlled client interruption.
- The targeted rerun passed 3/3 cases with support for all eight claims. Cumulative Claude usage reached **73 requests at an estimated cost of $4.456952 USD**. This rerun detected one additional monitor timeout. No commands timed out. The team removed the test account.

## 8F Rollback rehearsal

The [rollback report](8F-REVERSION.en.md) covers the three parallel workstreams, the rehearsal on a disposable replica set, and the premigration checks. Option B remains in effect. Atlas generates knowledge embeddings, and the local service continues to handle history and memory embeddings.

The rehearsal with data changes reconciled **319 documents** across six collections. It preserved the scenario’s inserts, edits, and deletion. An invalid insert aborted the entire transaction. All 30 Python tests, 13 Java integration tests, and four vector verification queries passed. The team verified all seven search indexes. Changes took place only in the lab. The M10 inventory remained at 87 FAQs, 227 sections, and zero operational documents before and after the rehearsal.

The [second restore](8F-REVERSION.en.md#second-restore-of-the-original-corpus) verified all 314 documents against the PDFs without the test changes. The verifier reported zero errors. Text search scored 8/10, semantic search 10/10, and hybrid search 9/10, matching the local baseline.

On December 14, 2026, the project owner signed off on 8F and authorized only migration preparation.

## 8G Migration preparation

[8G preparation](8G-PREPARACION.en.md) included a transactional rehearsal on an in-memory local replica set. The inventory showed 314 matching knowledge documents and 39 planned operational inserts. The lab reconciled 353 documents. There were no Atlas writes or profile changes. Cutover requires separate authorization.

56/56 Python migration tests and 1089/1089 Java tests passed. [Spring Boot prevalidation](8G-CONFIGURACION.en.md) still requires follow-up checks of identities and privileges using the final accounts.

### 8G operational preparation

The [rehearsal with two replica sets](8G-OPERACION.en.md) verified the transaction, rejection of incorrect identities, failure without partial writes, and a second planning run with no inserts. The team prepared the [8H verification](8H-VERIFICACION.en.md). All 90 migration tests and 1094 Java tests passed, including the 33 configuration tests. The cutover profile remained inactive, and no operational records moved to the M10.

### 8G scope adjustment · version 0.57

The project owner removed backups from the scope of the lab. The team removed the step for generating encrypted files and managing keys. The tool compares data read from both databases in memory. **82/82** migration tests passed in the isolated environment without connecting to the servers.

### Read-only plan for December 14, 2026

The command `python -B -m migration.traslado plan --indices-atlas-stdin` exited with code 0. For that first run, the project owner approved [reading the search indexes separately](8G-OPERACION.en.md#search-indexes-through-the-connector) for planning purposes only. The connector began reading at 18:48 CST (00:48 UTC on December 15). The team verified the cluster ID and SRV target. All three identities retained their collection-level roles and access limited to the M10.

| Collection | Local | Atlas before and after | Planned inserts |
|---|---:|---:|---:|
| `faq` | 87 | 87 | 0 |
| `policy` | 227 | 227 | 0 |
| `usuario` | 12 | 0 | 12 |
| `session` | 6 | 0 | 6 |
| `session_event` | 32 | 0 | 32 |
| `customer_memory` | 2 | 0 | 2 |
| **Total** | **366** | **314** | **52** |

The 52 planned inserts update the rehearsal estimate of 39. All 314 knowledge documents matched under option B. The team verified seven search indexes with the connector and three TTL indexes with the temporary account. It read the offline source from an ephemeral in-memory replica set with the original directory mounted read-only, then removed the replica set and its network. Source file sizes and timestamps stayed the same. There were no writes to Atlas, and the cutover profile remained inactive.

**90/90 migration tests** passed, including eight [planning tests with the connector](tests/test_plan_conector.py). In that version, the apply and verify operations still required direct reads.

### Isolated rehearsal of all three modes

The project owner approved extending [index reads through the connector](8G-OPERACION.en.md#search-indexes-through-the-connector) to `aplicar` and `verificar` while retaining collection-level permissions. **97/97** migration tests passed, including 15 for the connector interface. The project owner had yet to authorize cutover.

On December 14, 2026, the team rehearsed all three modes on two single-node MongoDB Community 9.0.8 replica sets with in-memory storage and no external network access. The rehearsal used synthetic documents and search indexes. Connections targeted the lab’s two internal ports. Only in the lab did a local replica set identity check replace the remote host check. The team tested authentication, migration account permissions, TTL queries, transactions, and data reconciliation with MongoDB. There were no connections to the M10 or the regular environment.

| Check | Result |
|---|---|
| Initial plan | 7 source documents, 2 target documents, and 5 planned inserts. |
| Verification before insertion | Rejected the incomplete target. |
| Search index unavailable for queries | Halted the operation before any inserts. |
| Validator rejection of events | The transaction rolled back every insert in the batch. |
| Stale read within the transaction | The test simulated a six-minute time advance before commit. Only the 2 original documents remained. |
| Apply and verify with fresh reads | Inserted 5 documents and reconciled all 7 across the six collections. |
| Second application of the changes and new plan | Zero inserts and no duplicates. |

## Completion of 8G and 8H

The project owner authorized the maintenance window, final migration, and subsequent evaluation. The team confirmed the accounts and applied all 52 planned inserts in one transaction. The application now uses Atlas. The [8H report](8H-VERIFICACION.en.md) documents the checks and the removal of the temporary user and role named `wellmart_migracion`. Wave 8 has no outstanding tasks.
