# RF-64 · Preparing the move to MongoDB Atlas

[Español (México)](8G-PREPARACION.md) · **English (US)**

**Rehearsal on December 14, 2026.** The [8H report](8H-VERIFICACION.en.md#cutover-results) documents the subsequent cutover.

The project owner accepted the [8F rollback rehearsal](8F-REVERSION.en.md) and authorized preparation for 8G. The regular application kept its profile and connections throughout the trial. Access to the M10 was read-only. All trial writes went to a disposable local replica set.

The [8G operations guide](8G-OPERACION.en.md) documents the second rehearsal between independent replica sets and the pre-cutover checks. [8H acceptance](8H-VERIFICACION.en.md) followed the migration.

The [subsequent read-only plan](OLA-8-AVANCE.en.md#read-only-plan-for-december-14-2026) identified 52 inserts. The table below describes the initial rehearsal.

## Inventory and decision

| Collection | Local source | M10 before and after | Lab inserts | Lab result |
|---|---:|---:|---:|---:|
| `faq` | 87 | 87 | 0 | 87 |
| `policy` | 227 | 227 | 0 | 227 |
| `usuario` | 12 | 0 | 12 | 12 |
| `session` | 4 | 0 | 4 | 4 |
| `session_event` | 22 | 0 | 22 | 22 |
| `customer_memory` | 1 | 0 | 1 | 1 |
| **Total** | **353** | **314** | **39** | **353** |

The corpora matched after excluding only the manually computed knowledge vectors from the local source. The projected 39 operational records reflect this read and may change with activity and expiration. Cutover preparation will recalculate the differences.

Option B remains in effect. Atlas uses `voyage-4` and `autoEmbed` for FAQ and policy content. Title and memory embedding generation, PostgreSQL, and the application remain local.

## Parallel work and checks

| Owner | Verified result |
|---|---|
| Workstream 1 · Inventory | [In-memory reads](inventario.py) of all six collections. Comparison detects changes in ID, BSON type, and content between reads. |
| Workstream 2 · Configuration | [Spring Boot tests and guide](8G-CONFIGURACION.en.md). The first trial passed five new cases and 28 in the targeted suite. Operational preparation expanded the suite to 33. Only the separate registration process uses the registration account. |
| Workstream 3 · Acceptance | [Independent comparison](aceptacion_traslado.py) by ID and BSON type. Preserves list order and allows differences in key order. Checks integrity, dates, relationships, and operational vectors. |
| Coordination · Rehearsal | [Planning and transaction](preparacion_traslado.py) in `wellmart_prueba` on an isolated replica set. The rehearsal code rejects `wellmart`, remote servers, the regular port, and connections without a direct target. |

```mermaid
flowchart LR
    A[Lecturas estables en memoria] --> B[Conciliar seis colecciones]
    B --> C[Plan de altas]
    C --> D{Corte autorizado}
    D -->|No| E[Informar sin escribir]
    D -->|Sí| F[Revalidar e insertar en transacción]
    F --> G[Verificar integridad]
```

## Rehearsal scope

1. The team verified that the local source was stopped, mounted its directory read-only, and started an authenticated in-memory copy without external networking. Source file sizes and modification times stayed unchanged. The team extracted six BSON streams with `mongodump` and checked validity in UTC.
2. The team counted all six Atlas collections. Two ordered reads of the knowledge corpus through the connector matched. A type-aware comparison confirmed equivalence with local knowledge under option B.
3. The original rehearsal used two temporary encrypted files and removed them afterward. Version 0.57 eliminated this step and its custody requirement.
4. The team reproduced the pilot state in a disposable replica set with in-memory storage, validators, and standard indexes. A transaction inserted only new operational records. Checks ran inside the transaction and after it completed.
5. Repeating the inventory yielded zero inserts and left every document unchanged. The team removed the test containers, networks, and volumes. The final M10 inventory remained at 314 documents.

Reading files, planning, running the transaction, and checking acceptance locally took **303 ms** in one run. This excludes provisioning, capture, network traffic to the M10, application checks, and restoration of the previous environment. That measurement cannot establish the required maintenance window.

## Reproducing the rehearsal

From the project root, use Python 3.13 and a separate virtual environment. If the 8F environment already exists, skip the first command and update its dependencies.

```powershell
uv venv --python 3.13 target/venv8f
uv pip install --python target/venv8f/Scripts/python.exe -r migration/requirements.txt
target/venv8f/Scripts/python.exe -B -m unittest discover -s migration/tests
```

The migration suite passed **97/97** tests, including the 30 from 8F. The original [operational preparation](8G-OPERACION.en.md) rehearsal also passed **1094/1094** Java tests in 92 classes, **58/58** JavaScript tests, and **11/11** Python loading tests. The 33 targeted configuration tests are part of the Java regression suite.

To repeat integration testing, prepare a disposable local `rs0` replica set with a direct connection to `127.0.0.1`, an alternate port, and timezone-aware UTC dates. In `wellmart_prueba` create the six collections with the option B validators and load the pilot’s initial state. Use an isolated lab with no other writers. The function accepts the test database and two in-memory inventories, each containing a list of documents per collection.

```python
from migration.preparacion_traslado import ensayar_altas

ensayar_altas(laboratorio, local=datos_locales, atlas=datos_piloto)
```

## Pre-cutover checks

- [x] The owner authorized a 45-minute maintenance window. The team rechecked the data before cutover.
- [x] Verify the M10, all three identities, and their effective permissions. The team confirmed cluster restrictions and separation of duties.
- [x] Run read-only planning with the search index definitions supplied by the connector.
- [x] Extend [connector reads](8G-OPERACION.en.md#search-indexes-through-the-connector) to `aplicar` and `verificar` without changing permissions. Both modes ran in isolated replica sets.
- [x] Review the effective [configuration](8G-CONFIGURACION.en.md) with the selected accounts. Keep administrative credentials out of Spring Boot. Configuration tests use fictitious targets.
- [x] The owner authorized the RF-41 budget for [8H](8H-VERIFICACION.en.md#rf-41-after-cutover). No Claude calls ran in 8G.
- [x] The owner expressly authorized cutover. The [local rehearsal](preparacion_traslado.py) remains restricted to the lab. The [operations tool](traslado.py) was tested on isolated replica sets and only calculates inserts by default.

Only after authorization should you suspend writes at both ends and repeat planning with current data. Stop before changing the target if you find content discrepancies, deletions, expired data, or unresolved identities. Never delete or replace M10 records automatically.

The [cutover and rollback procedure](MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes) keeps the local source available. RF-64 closure requires checking all six collections, seven search indexes, access, the interface, and acceptance tests on an isolated copy of the migrated state.
