# RF-64 · Migration runbook

[Español (México)](8G-OPERACION.md) · **English (US)**

**Procedure rehearsed on December 14, 2026.** After the rehearsal between replica sets, the team obtained authorization and performed the [Atlas cutover](8H-VERIFICACION.en.md#cutover-results). This procedure remains available for a future authorized window.

Version 0.57 excludes backups from RF-64. The tool compares the two databases in memory on every run. There is no need to choose a directory, create files, or retain backup keys.

## Preparation

| Workstream | Deliverable | Verification |
|---|---|---|
| Synchronization | [Migration tool](traslado.py) and [insert transaction](sincronizacion_atlas.py) | The default mode produces a plan. Applying it allows only new operational records. The tool checks both snapshots and rejects conflicts. |
| Configuration | [Spring Boot check](8G-CONFIGURACION.en.md) | An explicit host enables validation of the target, identities, TLS, database, and vector mode. Without that value the pilot configuration remains in effect. |
| Acceptance | [8H guide](8H-VERIFICACION.en.md) and [verifier](verificacion_posterior.py) | Checks inventories, search indexes, expiration, and RF-41 evidence. All 30 cases passed the subsequent evaluation. |

## Rehearsal

The team used two single-node replica sets on separate local ports with in-memory data. The source came from an in-memory copy of the local directory mounted read-only. Source file sizes and modification times stayed unchanged. The test target started with the knowledge corpus from that copy, excluding its manually computed vectors, and empty operational collections. The [previous rehearsal](8G-PREPARACION.en.md) had already checked that content against the M10.

The trial used the project’s validators and standard indexes. Offline tests simulated the SRV connection and Atlas index inspection. The team first checked that host validation rejected a local replica set. To exercise the transaction between the two replica sets, it replaced that check only in the test process. The lab used real MongoDB operations, authentication, permission separation, and file encryption (removed in version 0.57).

| Test | Result |
|---|---|
| Administrative account instead of the expected identities | Rejected before transferring data. |
| Plan based on 314 knowledge documents | 39 expected inserts covering 12 operators, 4 sessions, 22 events, and 1 memory. |
| Event validation error after inserting operators and sessions | The transaction aborted. The entire target matched the previous snapshot, with no partial writes. |
| Retry with the normal validator | The team reconciled 353 documents in six collections. IDs, types, versions, and expiration dates remained unchanged. |
| New plan after the trial migration | The new plan found zero inserts. |

The original rehearsal passed 90/90 Python migration tests, 1094/1094 Java tests, 58/58 JavaScript tests, and 11/11 Python loading tests. The team removed the test files and all lab containers, networks, and volumes. These counts describe this snapshot. The actual window may involve a different number of documents.

After the scope change, **82/82 migration tests** passed in an isolated environment with PyMongo. The suite checks in-memory data handling and rejects retired options before connecting. This last check ran without external services.

In a separate read-only check, the Atlas connector reported all seven M10 search indexes as `READY` and queryable. The check confirmed `autoEmbed` with `voyage-4` on `content` for FAQs and policies, plus 1024-dimensional operational vectors with cosine similarity. The names and fields of the three expiration indexes matched. The connector did not expose `expireAfterSeconds` or the partial filters on those indexes. A subsequent check with the temporary identity confirmed all three expiration settings at zero seconds with no partial filters.

The [read-only connector plan](OLA-8-AVANCE.en.md#read-only-plan-for-december-14-2026) confirmed 52 expected inserts. The migration suite passed **97/97** after [rehearsing all three modes](OLA-8-AVANCE.en.md#isolated-rehearsal-of-all-three-modes).

## Identities and limits

**Status after [8H completion](8H-VERIFICACION.en.md#configuration-and-closeout).** The team removed the Atlas user and custom role `wellmart_migracion`. The table records the verified permissions for recreating them only if another migration is authorized. Regular operation uses `wellmart_app`.

The lead must confirm the M10 host independently and restrict accounts to the intended cluster. Check the actions allowed by the [custom role](https://www.mongodb.com/docs/atlas/security-add-mongodb-roles/) in the Atlas administration console. The tool verifies the authenticated identity and effective privileges through [connectionStatus](https://www.mongodb.com/docs/manual/reference/command/connectionstatus/). If permissions are missing, additional grants appear, or the provider returns an unexpected response, stop and review the role before writing.

| Identity | Lifetime and scope |
|---|---|
| Local `wellmart_app` | Reads the source through a direct connection to the local `rs0` replica set. The tool leaves the source unchanged. |
| `wellmart_migracion` on Atlas | Temporary, restricted to the M10. Requires exactly `find`, `listIndexes`, and `listSearchIndexes` on each of the six collections in `wellmart`, plus `insert` on `usuario`, `session`, `session_event`, and `customer_memory`. No updates, deletion, or administrative access. After verification or cancellation of the window, remove the user and verify that the role has no assignments before deleting it. |
| `wellmart_app` on Atlas | Regular application with the [RF-09 role](MIGRATION-TO-ATLAS.en.md#34-security-least-privilege-roles-and-users-in-atlas-07-usuarios-y-rolesjs). It never receives the migration credential. |
| `wellmart_alta` on Atlas | Separate registration of new operators with `atlas,seed`. Moving existing operators requires no registration step. |

### Search indexes through the connector

The [MongoDB manual](https://www.mongodb.com/docs/manual/reference/operator/aggregation/listsearchindexes/#access-control) describes collection-level or database-level permission. On this M10, [MongoDB 8.0.40 checks the permission at database level](https://github.com/mongodb/mongo/blob/r8.0.40/src/mongo/db/pipeline/search/document_source_list_search_indexes.h#L62-L65). Although `connectionStatus` shows `listSearchIndexes` on all six collections, a direct query with the migration identity returned error 13. Collection-level permissions remain in place.

All three modes accept `--indices-atlas-stdin`. For every run the operator must obtain a fresh reading from the authorized Atlas connector. In particular, query the M10 again after applying changes and before verification. The tool checks the content and age of the reading. JSON alone cannot establish who obtained it.

1. Confirm the M10 in the project, match the connection’s cluster ID against the selected cluster, and extract the SRV DNS name. Record the UTC start time before querying indexes.
2. On the same connection, query `collection_indexes` for every collection in `wellmart`. Retain the complete `searchIndexesCount` and `searchIndexes` fields, including empty lists for `usuario` and `session_event`.
3. Pass a single JSON object to the [selected operation](#command-interface) via standard input. Use `host` (DNS name without scheme), `database` (`wellmart`), `inicioUtc` (ISO 8601 with UTC zone), and `colecciones` (object keyed by collection name with the two fields above). Pass data in memory without credentials or intermediate files.
4. At validation time the tool requires a matching host, all six collections, exact counts, and a reading at most five minutes old. It applies the same rules as the direct query to names, availability, types, model, and vectors. The migration account still verifies identity, privileges, TTL indexes, and content. The result identifies the source through `"indicesBusqueda": "conector-atlas"`.

```mermaid
flowchart TD
    A[Lectura actual del conector] --> B{Índices y destino correctos}
    C[Cuenta de migración: permisos y TTL] --> B
    B -->|No| D[Detener]
    B -->|Sí| E{Modo}
    E -->|plan| F[Calcular altas sin escribir]
    E -->|verificar| G[Comparar seis colecciones sin escribir]
    E -->|aplicar con autorización y confirmación| H[Recalcular altas y validar vigencia]
    H --> I[Insertar faltantes en transacción]
    I --> J{Datos correctos y lectura vigente}
    J -->|Sí| K[Confirmar y conciliar]
    J -->|No| L[Abortar]
```

Without the explicit option the tool uses a direct query. If MongoDB denies `$listSearchIndexes`, the operation fails. The tool never skips the index check or switches sources automatically.

## Command interface

Run from the repository root using the [migration Python environment](8G-PREPARACION.en.md#reproducing-the-rehearsal). Viewing help requires no database connection.

```powershell
target/venv8f/Scripts/python.exe -B -m migration.traslado --help
```

The process environment supplies the target and credentials. The tool loads no environment file. Inject credentials through a private channel. Keep them out of arguments, screenshots, project files, meeting notes, and messages.

| Process parameter | Use |
|---|---|
| `WELLMART_ATLAS_HOST` | Confirmed M10 SRV DNS name without credentials, port, path, or parameters. The remote client uses TLS and database `wellmart`. |
| `MONGO_PORT` | Source port on `127.0.0.1`. Defaults to 27017. |
| `WELLMART_LOCAL_PASSWORD`, `WELLMART_MIGRACION_PASSWORD` | Separate credentials for the local source and temporary Atlas account. |

| Mode | Effect |
|---|---|
| `plan --indices-atlas-stdin` | Calculates inserts per collection without writing. The default remains `plan`. |
| `aplicar --indices-atlas-stdin --confirmar-corte` | Only after explicit authorization and suspension of writes. Recalculates inserts and checks freshness before starting the transaction, before inserting, and before committing. If the reading expires during the batch, the transaction aborts. |
| `verificar --indices-atlas-stdin` | Read-only. Returns all six reconciled totals. Checks indexes using a fresh post-migration reading and rechecks its age after comparison. |

If the reading expires, get a new one from the connector. If the commit outcome is uncertain, keep writes suspended and reconcile both databases before retrying.

Each mode rereads both databases. Output from `plan` is advisory and does not serve as input to `aplicar`. The [local rehearsal](preparacion_traslado.py) remains restricted to a disposable replica set.

## Decision sequence

1. **Before the window.** Confirm M10 identity and permissions, validate the effective Spring configuration, and agree on the maximum downtime and subsequent budget. Run `plan` against the actual endpoints only with authorized access.
2. **After cutover authorization.** Suspend writes at both endpoints and rerun the plan. Stop if any changes, deletions, expirations, or discrepancies remain unresolved. Keep the local source available.
3. **During migration.** Run `aplicar` with confirmation. The Atlas transaction uses snapshot reads and majority write concern. Keep writes suspended because no shared transaction spans the two servers. If the commit outcome is uncertain, reconcile both databases before deciding whether to retry.
4. **Before resuming.** Verify data, index status, and retrieval of recent documents. Check application configuration and permissions. If a criterion fails, keep access closed and follow the [rollback procedure](MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes).
5. **Acceptance.** Complete [8H](8H-VERIFICACION.en.md) with the walkthroughs and authorized live run. Remove the temporary account and role according to the [permissions guide](#identities-and-limits). RF-64 closure requires post-migration evidence.
