# RF-64 · 8F rollback rehearsal

[Español (México)](8F-REVERSION.md) · **English (US)**

**December 14, 2026 · Option B · Phase closed**

The project lead approved [closing 8E](8E-EVALUACION.en.md) and starting this phase. The goal is to show that we can restore the Atlas data to MongoDB Community after the simulated changes, along with the required local vectors. The existing application configuration remains unchanged. Cutover still requires authorization.

**8F approved for closure on December 14, 2026.** The project lead accepted the results and authorized [preparations for 8G](8G-PREPARACION.en.md). The final migration still requires explicit authorization.

## Parallel work

```mermaid
flowchart LR
    A[8E aprobada] --> B[1. Captura y conciliación BSON]
    A --> C[2. Reconstrucción de vectores]
    A --> D[3. Integridad y permisos]
    B --> E[Ensayo en réplica vacía]
    C --> E
    D --> E
    E --> F[Verificación y decisión de traslado]
```

| Owner | Deliverable | Acceptance criterion |
|---|---|---|
| Workstream 1 | [Capture and reconciliation](inventario.py) | Detect changes between reads and differences in identifiers, BSON types, and values across all six collections. |
| Workstream 2 | [Rehydration](rehidratar_locales.py) | Generate 1024-component vectors from the current text. Preserve valid operational vectors. Exclude operators and events. |
| Workstream 3 | [Integrity checks](integridad.py) | Verify identity, sequences and versions, isolation, validity periods, and dimensions. |
| Coordination team | [Transactional rollback](ensayo_reversion.py) and [integration scenario](tests/escenario_reversion.py) | Verify the restore with MongoDB, local search, permissions, and the application. Confirm that a validation failure leaves no partial writes. |

## Source and scope of the evidence

We queried `wellmart` on the M10 using the Atlas connector in read-only mode. Two scans ordered by identifier matched across all 87 FAQs and 227 sections. Document counts confirmed that the four operational collections were empty. We transferred the synthetic corpus to the lab using temporary Windows protection. The connector returns knowledge documents as JSON. BSON type checks begin when the documents enter the local replica set.

All subsequent changes took place exclusively in `wellmart_prueba` on a disposable replica set. The restore targeted an empty `wellmart` database on that replica set with its local indexes and validators. PostgreSQL and the local embedding model ran in isolated containers. We copied no operators or conversations from the regular environment. We made no changes to Atlas documents, created no test accounts on the M10, and made no calls to Claude.

## Rehearsal results with simulated changes

| Check | Evidence |
|---|---|
| Initial lab snapshot | 88 FAQs, including one temporary entry, and 227 sections. The other four collections were empty. All six BSON streams from `mongodump` matched the 315 documents read from the database. |
| Rejection of an incomplete record | The validator rejected the operator with no name, returning code 121. After the transaction aborted, the target contained zero documents. |
| Rollback with the corrected operator | 87 FAQs, 227 sections, one operator, one session, two events, and one customer memory. All 319 documents matched the state after the changes, except for the rebuilt vectors. The second set of six BSON streams also matched that state. |
| Preservation of changes | Edits to `FAQ-DEVO-001` and `POL-DEVO-001#1` persisted. The deleted temporary FAQ did not reappear. The system rejected a subsequent attempt to restore to the populated target. |
| Search | All seven indexes were `READY` and queryable. In each of the four collections with a vector index, a search using the control document’s own vector returned that document in the top three. This check verifies indexing and does not measure relevance for new questions. |
| Migration tests | 30/30 in Python, separate from the corpus loading tests. |
| Java integration | 13/13 in the restored environment. Seven [permissions tests](../src/test/java/cloud/bigfito/rag/SeguridadRf09IT.java), five [source and catalog tests](../src/test/java/cloud/bigfito/rag/FuentesIntegracionIT.java), and one [recovery test after an interruption](../src/test/java/cloud/bigfito/rag/RecuperacionCatalogoIT.java). |

We compared the backup streams in memory by identifier and BSON representation. The restore used a fresh read of the test collections. This rehearsal does not establish whether an external backup file can be restored or how long an actual cutover would take.

## Second restore of the original corpus

We prepared a new disposable replica set with the M10 content, without the test edits, and with all four operational collections empty. We reconciled six BSON streams against the 314 documents, rebuilt the vectors, and rechecked all seven indexes. The [corpus verifier](../knowledge-base/carga/verificar_mongodb.py) finished with **zero errors** using `--skip-repeat`. The text and metadata matched the PDFs. Final reconciliation confirmed the same 87 FAQs and 227 sections.

| Search mode | Hits on the restored replica set | 8C local baseline |
|---|---:|---:|
| Text | 8/10 | 8/10 |
| Semantic | 10/10 | 10/10 |
| Hybrid | 9/10 | 9/10 |

The [local baseline](OLA-8-AVANCE.en.md#retrieval-and-relevance) uses the same ten questions as the verifier. This measurement is independent of the thirty RF-41 questions. Each restore used a different replica set. We removed the containers, networks, volumes, and temporary copy of the corpus. The Atlas inventory remained unchanged.

## Migration preparation

1. Keep option B from 8D. Continue to compute vectors for titles and customer memories locally. Only knowledge documents use `autoEmbed` on Atlas.
2. Repeat the inventory of both environments before the migration window. The 8D inventory recorded 12 operators, four sessions, 22 events, and one customer memory locally. Current counts may differ as records change or expire.
3. Agree on a write freeze window and a dedicated budget for post-migration checks. Confirm that access is limited to the intended cluster and that the application retains only the minimum permissions it needs.
4. At the authorized cutover, pause writes, compare fresh reads in memory, and reconcile the synchronization results. If any differences remain unexplained, stop the profile switch and keep the current environment in place.

No cloud resources were provisioned during 8F. See the [operational comparison](8E-EVALUACION.en.md#operational-comparison-and-budget) and the [8H closeout](8H-VERIFICACION.en.md#configuration-and-closeout).

## How to reproduce the checks

Run these tests in PowerShell from the project root. The migration tools use Python 3.13 and a dedicated virtual environment.

```powershell
uv venv --python 3.13 target/venv8f
uv pip install --python target/venv8f/Scripts/python.exe -r migration/requirements.txt
target/venv8f/Scripts/python.exe -B -m unittest discover -s migration/tests
```

For the integration rehearsal, use a disposable `rs0` replica set with no other writers or project volumes in use. Bind the services to the local interface on alternate ports. Set up `wellmart` using [MongoDB](../data-models/mongodb-model/) scripts 01, 04, 07, and 08 in local mode. Leave `wellmart_prueba` empty. Set up the [PostgreSQL](../data-models/postgresql-model/) schema and permissions in the lab. The target must stay isolated even after a network or validation error.

The example takes an already authenticated local client configured with `directConnection=True`, `tz_aware=True`, and host `127.0.0.1` on a port other than 27017. The `corpus` argument contains the pilot’s `faq` and `policy` lists without manual vectors or the temporary identifier `FAQ-DEVO-999`. Run all three functions in the same process. Keep secrets out of the code and arguments.

```python
from migration.tests.escenario_reversion import preparar, cambiar, probar

def verificar_retorno(cliente_local, corpus, puerto_embeddings):
    origen = cliente_local.wellmart_prueba
    destino = cliente_local.wellmart
    preparar(origen, corpus)
    cambiar(origen)
    return probar(origen, destino, puerto=puerto_embeddings)
```

The [scenario](tests/escenario_reversion.py) adds a temporary FAQ, deletes it, and edits one FAQ and one section. It creates a fictional operator, a session, a turn with two events, and one customer memory. It omits operational vectors to test regeneration. The rejection test removes the operator’s name before the restore and verifies that MongoDB rejects the transaction for a schema violation. It then corrects the operator record and retries the operation. Unit tests also cover valid operational vectors that must remain intact.

The [migration procedure](MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes) keeps the local source available and compares the current data at both ends in memory. Reading the data twice in memory detects observable differences and requires a pause in writes. If expiration changes the inventory, reconcile the change before retrying.
