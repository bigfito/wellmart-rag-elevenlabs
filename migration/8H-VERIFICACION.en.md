# 8H · RF-64 post-migration verification

[Español (México)](8H-VERIFICACION.md) · **English (US)**

**8H completed on December 14, 2026.** The migration met the [RF-64 acceptance criteria](../docs/rf-64-mongodb-atlas.en.md#acceptance-criteria).

```mermaid
flowchart LR
    A[Capturas estables] --> B[Conciliación de datos e índices]
    C[RF-41 en copia aislada] --> D[Contraste de dictámenes con fuentes]
    B --> E[Decisión del responsable]
    D --> E
    F[Permisos y recorridos de aplicación] --> E
```

## Cutover results

The option B cutover was authorized on December 14, 2026. The 45-minute window opened at 19:00:52 Mexico City time. Data verification finished at 19:09:44. Before 19:11:26, the application was already serving requests on the local interface on port 8081 with the `atlas` profile. The Community source remained shut down. PostgreSQL 18, date handling, and the vector service for titles and customer memories remained local.

| Collection | Documents already in Atlas | Inserts | Reconciled total |
|---|---:|---:|---:|
| `faq` | 87 | 0 | 87 |
| `policy` | 227 | 0 | 227 |
| `usuario` | 0 | 12 | 12 |
| `session` | 0 | 6 | 6 |
| `session_event` | 0 | 32 | 32 |
| `customer_memory` | 0 | 2 | 2 |
| **Total** | **314** | **52** | **366** |

We read the source using a temporary in-memory replica set with the original directory mounted read-only. The transaction inserted the 52 expected documents with no updates or deletions. Verification reads reconciled BSON types, relationships, identifiers, expiration, and content under option B. We verified that seven search indexes were `READY` and checked three TTL indexes. Each mode used a fresh read of the search indexes through the M10 connector with the minimum permissions from 8G. The final Atlas count again came to 366.

### Service and isolation checks

- We verified the effective permissions for application access, account creation, and migration. Using the Atlas application account, we retrieved all six titles through both text and vector search and both customer memories through vector search. Sign-in returned HTTP 200 on the live service.
- The corpus verifier passed without errors using `--skip-repeat`. Out of ten queries, text search scored eight hits, semantic search nine, and hybrid search nine. For the rehearsal, we supplied the connection through standard input and used the connector to read the indexes because Atlas restricts direct index queries.
- On Atlas, RF-33 only counted documents. On an isolated disposable copy, we verified deletion of two customer memories, six conversations, and 32 events. That environment passed 61 integration and failure tests. Two operators working with different customers signed in, looked up orders, browsed history and catalogs, and signed out in parallel.
- We removed the test replica sets and networks. The lab retains its original data. Before an operational rollback, reconcile all post-cutover writes as described in the [rollback plan](MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes).

### RF-41 after cutover

The live evaluation with Claude Opus 5.5 retrieved FAQs and policies from the M10 through the application repository. The test environment routed conversation and customer memory writes to the isolated local replica set. Synthetic questions stayed out of the operational database. Both the simulation and the live run passed 30 of 30 cases. The live run passed all nine critical cases, with no skipped cases or citations to sources outside their validity periods. All 128 statements evaluated had supporting evidence. We checked Q01, Q05, Q14, Q18, and Q27 against their sources, rules, or tool results. The RF-41 validator accepted the report, the judge inputs, and all five reviews.

Of the 19 questions with reference documents, text search retrieved the expected references for 14, semantic search for 17, and hybrid search for 18. The respective MRR scores were 0.5132, 0.7982, and 0.7368. Hybrid search missed the Q06 reference. The median time per question was 15.49 s and the 95th percentile was 23.87 s.

The [per-question breakdown](8h-rf41.csv) totals 793 590 input tokens, 45 140 output tokens, and an estimated 4.077160 USD. The independent meter also included auxiliary requests. It recorded **69 of 100 requests**, 823 861 input tokens, and 46 002 output tokens, at an **estimated cost of 4.215484 USD** out of the approved 6.50 USD. The two amounts overlap. The full report and judge inputs remain private.

### Configuration and closeout

A total of 97 Python migration tests and 1101 Java tests across 93 classes passed, including 40 configuration tests. The [Atlas launcher](../scripts/iniciar-atlas.ps1) prompts for the password when it is missing from the environment file template in the project root. We verified that the launcher blocks startup when the port is in use and used a test process to check that it passes dummy credentials. After integration, we verified startup from the project root without an explicit profile, authentication with Atlas, and read access to all six collections. The `local` profile is reserved for the lab.

**RF-64 closeout · December 14, 2026.** We removed the temporary `wellmart_migracion` user from Atlas. After confirming that no user held the custom role of the same name, we removed that role as well. We verified that the other accounts retained their assignments and scope. The two remaining custom roles, `wellmart_app` and `wellmart_alta`, retained their permissions. The M10 returned to the `IDLE` state and the sign-in page returned HTTP 200.

The Claude budget was tracked separately.

## Verification procedure

### Checks before resuming writes

**Verification with current permissions.** After migration, obtain a fresh read of the M10 search indexes and pass it through standard input to `python -B -m migration.traslado verificar --indices-atlas-stdin`. Follow the [connector procedure](8G-OPERACION.en.md#search-indexes-through-the-connector). Retain the temporary identity to verify the TTL indexes and documents. Do not reuse the read from `plan` or `aplicar`.

The [read-only verification procedure](verificacion_posterior.py) takes separate clients for the two `wellmart` databases. The person performing the migration must confirm the M10, the local source, TLS settings, and permissions as described in the [configuration guide](8G-CONFIGURACION.en.md). The read identity needs `find` on all six collections in both databases and must be able to list them using `authorizedCollections`. The target requires `listIndexes`. For search indexes, use either the connector’s output or direct access with `listSearchIndexes`. Keep these permissions separate from the application’s regular identity.

- Both direct queries and connector reads require seven queryable search indexes in the `READY` state. The verifier checks that FAQs and policies use text `autoEmbed` with `voyage-4` on `content`. Vectors for titles and customer memories retain 1024 dimensions and use cosine similarity. The verifier rejects additional search indexes and checks for three TTL indexes with absolute expiration and no partial filters. Index status alone cannot confirm that the latest document update has been indexed.
- The `verificar` mode requires two matching reads of each database, rechecks the indexes, and applies the [option B acceptance criteria](aceptacion_traslado.py). It returns only the six reconciled counts. Keep writes paused because reading twice does not freeze the source or stop automatic expiration.
- If any check fails, halt acceptance. Reconcile the differences before repeating the read. Keep the local source available as specified in the [rollback plan](MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes).

## Independent RF-41 evidence

After migration, run all thirty questions on an isolated copy with an approved budget. Keep the `real.json` and `real-entradas-juez.json` files generated by [EvaluacionAplicacion](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java) private. Identify the run, the source copy, and the reviewer in the review record. Do not publish the judge files.

For each item in `muestrasJuez`, check the statement and its verdict against the corresponding source or the tool event for that turn. Record the fingerprint returned by `huella_muestra(muestra)`, the `confirmado` Boolean, and a `justificacion` written by the reviewer in separate fields. Record five distinct rows. Resolve any discrepancy before proceeding. The validator does not generate confirmations.

```python
from migration.verificacion_posterior import verificar_rf41

resultado = verificar_rf41(informe_real, entradas_juez, acta["revisiones"])
```

The first two arguments are the complete JSON objects. The validator cross-checks identifiers Q01 through Q30, the text and groups in the [question bank](../src/test/resources/evaluacion/preguntas.json), responses, rankings, tools, and citations. It recalculates the score and requires at least 27 correct answers, correct answers on all nine critical cases Q22 through Q30, zero citations to sources outside their validity periods, and all five linked reviews. A partial or simulated report, or one without a review record, cannot establish completion. The fingerprint links a review to the sample content. Independent checks must establish who wrote the review, where the files came from, and whether they correspond to the current migration.

## Checks in the authorized environment

1. Check each role’s access and restrictions. After confirming the profile and target, verify the corpus using [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py) with `--skip-repeat`. Run [RF-33](../data-models/mongodb-model/10-eliminar-datos-cliente.js) in count-only mode, without `WELLMART_CONFIRMAR`.
2. On the isolated copy, verify that two operators can sign in and test workflows for two customers. Check orders, conversations, customer memory, history, validity periods, deletion, and failure recovery. Verify each search mode and the content retrieved after synchronization.
3. Record the counts, results, issues, and the project lead’s decision. Read checks and unit tests alone do not authorize cutover or closeout.

## Offline tests

With the [migration dependencies](requirements.txt) installed, run the following command in PowerShell from the project root.

```powershell
target/venv8f/Scripts/python.exe -B -m unittest migration.tests.test_verificacion_posterior
```
