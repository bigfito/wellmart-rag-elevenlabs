# RF-33 · Delete the data the copilot stores about a customer

[Español (México)](rf-33-borrado.md) · **English (US)**

The right to deletion (POL-PRIV-003) applies to all three MongoDB memory collections, `customer_memory`, `session`, and `session_event`. An operator runs [`scripts/eliminar-datos-cliente.ps1`](../scripts/eliminar-datos-cliente.ps1). The copilot has no tool that invokes it. A test scans `src/main` and fails if any `@Tool` method or server code can reach the deletion logic.

| Component | Role |
|---|---|
| [`eliminar-datos-cliente.ps1`](../scripts/eliminar-datos-cliente.ps1) | Validates the request and target, coordinates the phases, maintains the receipt, and maps the result to an exit code |
| [`10-eliminar-datos-cliente.js`](../data-models/mongodb-model/10-eliminar-datos-cliente.js) | Checks the target, identity, and scope. Supports `conteo`, `bloqueo`, `captura`, `eliminacion`, `verificacion`, and `liberacion` modes |
| [`05-consultas-memoria.js`](../data-models/mongodb-model/05-consultas-memoria.js) | Implements the per-customer lock, the write fence, and `eliminarDatosDeCliente`, which handles the transaction, ownership checks, and retries |
| [`ExclusionBorradoCliente.java`](../src/main/java/cloud/bigfito/rag/repository/memoria/ExclusionBorradoCliente.java) | Implements the same fence for application writers |

## Usage

Without `-Confirmar`, the script only counts documents. The count includes expired documents that TTL has yet to remove. The output also reports the lock status.

```powershell
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7 -Confirmar 7 -Identidad wellmart_app
```

**Changes to local invocation.** Until D0, `-ClienteId 7 -Confirmar 7` deleted data as the lab administrator. Deletion now always requires `-Identidad` with a restricted account. The launcher prompts for the password without echoing it or reads it from standard input. In the lab, that account is `wellmart_app`, which already has the necessary permissions ([07-usuarios-y-roles.js](../data-models/mongodb-model/07-usuarios-y-roles.js)). The old command exits with code 1 without changing anything. Counting still works as before.

| Target | Parameters | Label for `-ConfirmarDestino` |
|---|---|---|
| Lab Compose `mongod` service | None | `local-compose/<base>`, optional for `wellmart` |
| Explicit container | `-Contenedor <nombre> -Base wellmart_<sufijo>` | `local-contenedor:<nombre>/<base>` |
| Atlas | `-Perfil atlas -HostAtlas <cluster>.mongodb.net -Identidad <usuario> -Base <base>` | `atlas:<host>/<base>` |

- **Target confirmation.** To delete data or release a lock on any target other than the default, supply the exact label in `-ConfirmarDestino`. An explicit confirmation that does not match is always rejected, even for the default target. The Compose service and a container named `compose` have distinct labels.
- **Atlas.** The launcher prompts for the `mongodb+srv` URI without echoing it or reads it from standard input.
- **Secrets.** The URI and password never appear in arguments, output, or the receipt. They pass only through an environment variable inherited by the Docker process and are cleared when it exits.

### Exit codes

| Code | Meaning | Action |
|---:|---|---|
| 0 | Count completed, deletion verified and lock released, verification successful, or lock released successfully | Keep the receipt for as long as the request requires, then delete it |
| 1 | Request, target, identity, or receipt rejected. No writes occurred | Correct the request |
| 2 | No commit occurred (`no_confirmado`, `concurrencia`, `propiedad_ajena`, `propiedad_incierta`, `bloqueado_por_otra`, or `colision_coordinacion`). Nothing was deleted, and the operation released its own lock if it acquired one | Resolve the cause and retry with a new operation |
| 3 | Deletion committed, with verification or lock release pending. **The lock remains in place** | **Do not repeat the deletion.** Run `-SoloVerificar`, then `-LiberarBloqueo` once verification succeeds |
| 4 | Commit outcome unknown because the response was missing, belonged to another operation, or was inconsistent after deletion began. **The lock remains in place** | **Do not repeat the deletion.** Run `-SoloVerificar` first |

A blind retry cannot delete the same data twice. The previous operation owns the retained lock, so a new `-Confirmar` ends with `bloqueado_por_otra` (code 2) before capture.

## Pre-write checks

- **Customer.** A positive 64-bit integer with no spaces. The confirmation must repeat the same number.
- **Profile and database.** `-Perfil` accepts only `local` or `atlas`. The database must be `wellmart` or `wellmart_<sufijo>`.
- **Ambiguous targets.** The launcher rejects the following combinations and configurations.
  - An Atlas host or URI in the local profile, or `-Contenedor` in Atlas.
  - A URI with a scheme other than `mongodb+srv`, a different host or database, or any of `directConnection`, `tls=false`, or `tlsAllowInvalid*`.
  - Nodes outside `*.mongodb.net` in Atlas, or nodes in that domain in the local profile.
  - A target without a replica set.
- **Container and data model.** An explicitly specified container must be running and use `mongodb/mongodb-community-server`. The database must contain all three collections in the model.
- **Restricted identity.** Both profiles require an identity for `bloqueo`, `captura`, `eliminacion`, and `liberacion`. Atlas requires one in every mode. The authenticated identity must match exactly. Its effective privileges, obtained from `connectionStatus` with `showPrivileges`, must satisfy two conditions.
  - Write access (`insert`, `update`, `remove`) is limited to the three memory collections in the target database. Read access to other specific collections is allowed.
  - The launcher rejects cluster or `anyResource` privileges, wildcard access to any database or collection, writes to another collection or database, database-wide write or administrative access, and collection administration privileges.

  The identity must also have the privileges required for each mode. If the launcher cannot read the privileges, it rejects the identity. No new operational privileges are necessary. `wellmart_app` already meets the requirements.
- **Output.** One line with counts and statuses, free of titles, content, URIs, and credentials. Only capture returns identifiers, and only to the launcher.

## Preventing concurrent writes

**Per-customer lock.** The lock is a `session_event` document whose `_id` and `session_id` both equal `rf33-cerrojo-<cliente>`. Its type is `RF33_CERROJO`, and it expires in the year 9999, so TTL never removes it. It satisfies the current validator. Application reads never return it because they all filter by the `session_id` of an actual conversation or by `MESSAGE` events containing text. The `bloqueo` mode acquires it **before** capture. Only `liberacion` for the same operation (UUID) removes it.

**Write fence.** Every writer that creates or moves customer data inserts and removes that same key within its own transaction. Once the lock commits, the insert fails with a duplicate key error and the write is rejected (`ClienteEnEliminacionException` in Java, `cliente_en_eliminacion` in `05`). If the insert races with lock acquisition, MongoDB detects the write conflict and orders the two transactions. Each write either commits before the lock and appears in the capture or is rejected. The fence leaves no documents behind.

| Writer | Covered by |
|---|---|
| Creating a conversation for a customer (`save`, `saveIfAbsent`) | `MongoSessionRepository` and `crearSesion` |
| Reassigning a conversation to another customer (`save`), which affects both the previous and new customers | `MongoSessionRepository` |
| Events for a conversation linked to a customer (`appendEvent`, `appendEvents`) | `MongoSessionRepository` and `agregarEventos` |
| Creating a summary and inserting or replacing a fact, with or without a vector | `MongoMemoriaClienteRepository` and `guardarMemoria` |
| General conversation with no customer | Bypasses the fence |

`ponerTitulo` and `renovarUso` modify only existing documents. They conflict with a simultaneous deletion and cannot create new customer data. Other customers can continue working while the lock is held because each customer has a separate key.

**Separating coordination from data.**

- The `RF33_CERROJO` type identifies coordination documents. All conversation data operations exclude this type, including RF-33 event deletion, `delete` and the expired conversation sweep in `MongoSessionRepository`, counts, and verification. All coordination operations require it when acquiring, inspecting, marking, or releasing the lock.
- The fence removes only the document it inserted, with type `RF33_CERROJO` and status `escritura`. Lock release also requires a matching operation.
- Before inserting the fence document, the writer checks the key. If a document other than a lock occupies `rf33-cerrojo-<cliente>`, such as a legacy event with that `_id`, the system leaves it untouched and makes no assumptions about it. Any attempt to write, lock, or delete data for that customer stops with `colision_coordinacion` (code 2). The case requires manual review.
- The `rf33-cerrojo-` prefix is reserved. Both Java and `05` reject it in new conversation and event IDs.
- A legacy conversation whose ID matches another customer's key can be deleted without affecting that customer's lock.

**Coverage of concurrent operations.**

- The fence orders application writes.
- Competing lock releases or acquisitions conflict with the transaction's lock update. The transaction retries and no longer sees the lock.
- Operations on one customer leave other customers' locks and events untouched, even when identifiers match.
- Direct database writes and legacy documents occupying the reserved namespace are outside this coverage. The system detects direct writes as described below and rejects collisions with legacy documents.

**Dependency identified but not implemented.** A separate coordination collection would eliminate the need for a reserved prefix and type exclusions. This would require changes to the schema (`04-memoria-colecciones-e-indices.js`), roles (`07-usuarios-y-roles.js` and Atlas roles), and Atlas setup. The work exceeds the P07 allocation and requires a management decision.

**Direct writes.** Writes that bypass the application, such as writes from a database console, bypass the fence. Before committing, the transaction checks against writes committed by others and aborts with `concurrencia` if any new data appears for the customer. If data arrives later, verification runs with the lock still held, treats it as residual data (`no_capturados`), and remains pending. The system never certifies a purge while residual data remains.

**Recovery after an interruption.** The system fails closed by keeping the lock in place. The application cannot write data for that customer until the issue is resolved. Run `-SoloVerificar` with the receipt. Once verification succeeds, run `-LiberarBloqueo` with the same receipt and identity. The count reports which operation owns a lock. Repeating `bloqueo` with the same operation resumes it.

**Subsequent inserts.** After lock release, a new conversation or memory for the customer is legitimate. Verification reports these records separately (`altas_posteriores`) and excludes them from residual data. Residual data always refers to captured documents, including conversations, memories, and events with a captured `session_id`.

## Transaction and ownership

The transaction uses `readConcern: snapshot` and `writeConcern: majority`. All checks and deletions below run within that transaction.

1. It requires and marks the operation's lock (`sin_bloqueo` if missing). When called as a library without an operation, it uses the transient fence.
2. It selects conversations that belong to the customer in that snapshot. A customer conversation missing from the capture triggers `concurrencia`.
3. It checks each captured reference.
   - If the conversation still belongs to the customer, it is deleted.
   - If it exists with a different customer or with no customer, the result is `propiedad_ajena`.
   - If the conversation no longer exists but events with its `session_id` remain, the transaction makes no assumptions about ownership and returns `propiedad_incierta`.
   - If neither the conversation nor its events exist, there is nothing to delete.
4. It checks **whether each event belongs to the current conversation** (see the next section). A single event whose ownership cannot be established triggers `propiedad_incierta`.
5. It deletes the customer's memories, events for conversations verified as belonging to that customer, and those conversations, applying the customer filter again. This includes expired documents awaiting TTL cleanup. It never deletes a coordination document.

Any of these error statuses aborts the transaction before it deletes anything. A concurrent reassignment or event modifies the conversation and conflicts with deletion. The transaction retries from a fresh snapshot and detects the change in ownership. The system makes up to three attempts on `TransientTransactionError`. A commit with an unknown outcome is retried. If the outcome remains unknown, the status is `desconocido`.

### Event ownership

A matching `session_id` alone cannot establish that an event belongs to a customer's conversation. A conversation ID can be reused after the previous conversation expires, and TTL removes the conversation and its events at different times. An event belongs to the current conversation only if it meets all three conditions.

1. Its `seq` is an integer from 1 through the conversation's `last_seq` because the conversation reserves those numbers when appending events.
2. No other event in the conversation has the same `seq`.
3. Its `timestamp` is no earlier than the conversation's `created_at`.

If any event fails any check, the entire deletion stops with `propiedad_incierta` (code 2). The operation deletes nothing, certifies nothing, and releases its own lock. It does not guess who owns the event. The event may belong to an earlier conversation with the same ID for this customer or another one.

**Limits of the guarantee.**

- The documents themselves supply the evidence. History written by the application satisfies these checks because it always reserves `seq` and updates `last_seq` in the same transaction. History altered outside the application with consistent sequence numbers and dates would be indistinguishable from legitimate history.
- The date check relies on the clock that supplied each timestamp. If a legitimate event predates the creation of its conversation, for example because of clock skew, deletion stops. Preserving data takes priority over deletion, and the case requires manual review.
- Uncaptured orphan events and events from anonymous conversations still cannot be attributed to a customer.

## Launcher phases and receipt

1. **`bloqueo`.** Acquires the lock with a new operation UUID.
2. **`captura`.** Returns `session_id` values, memory `_id` values, counts, and a fingerprint of the actual target computed as the SHA-256 hash of the profile, replica set name, nodes, and database. If the capture is inconsistent or belongs to another request, the launcher releases the lock and deletes nothing.
3. **Receipt.** The launcher creates the receipt exclusively (`CreateNew`) and keeps it open without sharing write access for the entire run so no one can replace it. Validation and writing resolve the path against the same PowerShell working location. If someone creates a file between the check and creation, the launcher overwrites nothing, releases the lock, and exits with code 1.
4. **`eliminando`.** Records this status before deletion.
5. **`eliminacion`.** Deletes and verifies with the lock held.
6. **Result.** Saves the result in the receipt. If saving fails after a committed deletion or one with an uncertain outcome, the exit code is 3 or 4 (never 2). The receipt remains in `eliminando` with its references intact, and the lock stays in place. `-SoloVerificar` recovers the result without a second deletion.
7. **`liberacion`.** Releases the lock only if the status is `verificado` or nothing was deleted. Otherwise, the lock stays in place.

**Response validation.** Each response must match the request and meet all three requirements.

- A single result line with the same customer, profile, phase, and database.
- A valid status for that phase.
- A native process exit code of 0, checked separately.

Before deletion, a mismatched or contradictory response results in code 2 without capture or deletion. During deletion, the same response results in code 4 because the transaction may have committed and the outcome remains uncertain.

**Receipt v2.** The receipt contains the following information.

- `requisito` and `version`
- Operation, customer, profile, database, and target
- Actual container ID and target fingerprint
- Identity
- Conversation and memory references with pre-deletion counts
- Operation status and lock status
- Result and verification history
- `integridad`, the SHA-256 hash of the fixed fields

`-SoloVerificar` and `-LiberarBloqueo` reject the following with code 1 and leave the target untouched.

- An incomplete receipt, a receipt from another version, or one that fails its integrity check
- Duplicate references or a reference count that differs from the capture (for example, zero references for three conversations)
- A different customer, profile, database, or target
- A different underlying container at the same target

Verification also compares the actual target fingerprint and certifies nothing if it differs.

## Post-deletion verification and how to repeat it

Verification runs separately from the commit. A verification failure neither rolls back nor repeats the deletion. Verification remains pending with code 3.

- **Collections.** No captured conversation or memory may remain, nor may any event with a captured `session_id`, even if the conversation no longer exists. While the operation holds the lock, no uncaptured customer data may remain either. Once the lock is gone, such records count as subsequent inserts.
- **Search indexes.** The profile determines which indexes to verify.

| Profile | Indexes |
|---|---|
| `local` | `session_text_index`, `session_vector_index`, `memory_vector_index` |
| `atlas` | `session_text_index`, `session_autoembed_index`, `memory_autoembed_index` |

  - For each index, the verifier attempts to read its status (`listo`, `ausente`, `no_consultable`, `sin_permiso`). It uses a **positive control**, an unexpired document belonging to another customer that the index must find using the document's own text or vector and its filter.
  - A search for the customer whose data was deleted must return no captured documents and, while the lock is held, no other documents either. Text search uses `exists` on the title. For vector searches, the customer filter returns that customer's documents for any query.
  - `-EsperaBusqueda` limits the wait (60 s by default, maximum 600) with polling every 2 s. Once the control appears, the result is definitive.
- **No positive control.** If no other customer has data (`sin_candidato`), the status is `sin_control` and **verification remains pending**. An empty result cannot establish that search works. The same applies if the control fails to appear before the timeout. Run verification again once another customer has data, or retry with an operational index. Repeating the deletion removes zero documents and leaves verification pending for the same reason, preserving idempotency.
- **Diagnostics.** The report counts the conversations referenced by orphan events, excluding locks. An uncaptured orphan event cannot be attributed to anyone.

To repeat **only** verification, use the same customer and target with the receipt. This operation never deletes data.

```powershell
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7 -SoloVerificar -Comprobante <ruta> [-Perfil atlas -HostAtlas <host> -Base <base> -Identidad <usuario>] [-EsperaBusqueda 120]
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7 -LiberarBloqueo -Comprobante <ruta> -Identidad <usuario> [mismo destino]
```

Keep the receipt private. It contains the customer number and captured IDs. The default location is `%LOCALAPPDATA%\WellmartROC\rf33\`. Delete it when the request is closed.

## Evidence

[Closeout evidence in `docs/evidencia-cierre/rf33/`](historico/evidencia-cierre/rf33/README.en.md).

| Environment | Tests |
|---|---|
| Test doubles, no server | [`rf33.test.cjs`](../data-models/mongodb-model/tests/rf33.test.cjs), [`eliminar-datos-cliente.pruebas.ps1`](../scripts/tests/eliminar-datos-cliente.pruebas.ps1), [`rf33-laboratorio.pruebas.ps1`](../scripts/tests/rf33-laboratorio.pruebas.ps1), [`rf33-laboratorio.test.cjs`](../scripts/tests/rf33-laboratorio.test.cjs) (Atlas and local harness with simulated `mongosh --nodb`), and Java tests for the repositories and `ExclusionBorradoCliente` |
| Isolated Community 9.0.8 + mongot 1.79.1 | [`rf33-laboratorio.ps1`](../scripts/tests/rf33-laboratorio.ps1) |
| Disposable Atlas environment | Trial run by the project lead on December 16, 2026, on the M10 using the disposable database and synthetic customers. See the next section and the aggregate results in the [evidence index](historico/evidencia-cierre/rf33/README.en.md#atlas) |

The Community lab creates an internal network, volumes, and containers with a 128-bit run label. Before creating anything, it checks that none of the planned names exist. If any name exists, it stops without creating or deleting anything. Once creation is verified, the lab records each resource by its immutable ID. It also detects when `volume create` silently reuses an existing volume. At the end of the run, it removes only its own resources by ID after rechecking ownership. Anonymous volumes are removed with their containers. Any remaining anonymous volume is removed only if a container owned by the lab mounted it, the volume carries the anonymous label, and nobody still uses it. The lab never removes resources based on a name match or an inventory difference. It publishes no ports, bypasses the default Compose setup, and never reads user credentials.

## Trial in a disposable Atlas environment

The project lead or another authorized person runs this trial. P07 does not operate on Atlas. The goal is to verify the same criteria on the M10 using the disposable `wellmart_prueba` database and synthetic customers.

**Status.** The project lead ran the trial on December 16, 2026, from 18:05 to 18:14 (UTC−6) on the integration trial revision, using the same functional inputs as the current revision. The trial validated P07.3 and P07.4. Integration into the closeout branch still awaits action by the project lead. The initial deliverables are historical records. The trial is no longer suspended or pending. This section distinguishes observations on the M10 from checks performed only with test doubles.

### Outstanding authorizations and permissions

1. The owner's authorization to write and delete data in `wellmart_prueba` on the M10. Only aggregate counts may be read from `wellmart`.
2. A provisioning identity to create collections and indexes in `wellmart_prueba` using `04` in `atlas_autoembed` mode and to create and remove the temporary role and user.
3. A temporary custom role, `wellmart_rf33_ensayo`, on the three memory collections in `wellmart_prueba`. Grant only `find`, `insert`, `update`, `remove`, and `listSearchIndexes`. The verifier rejects any write privileges outside those collections, wildcards, and cluster privileges. A temporary user with the same name must have this role.
4. The trial computer's IP address must be on the access list. The local `mongodb/mongodb-community-server:9.0.8-ubi9` image supplies only `mongosh`.

### Atlas test harness

[`rf33-laboratorio.js`](../scripts/tests/rf33-laboratorio.js) runs with `mongosh --nodb`. In the `atlas` profile, it never reads `db` or opens a fallback connection. With `--nodb`, reading `db`, even with `typeof`, throws `SHAPI-10004`.

| Variable | Value |
|---|---|
| `RF33_LAB_PERFIL` · `RF33_LAB_BASE` | `atlas` · `wellmart_prueba`, the only database allowed |
| `RF33_LAB_URI` | Temporary user's `mongodb+srv` URI. Required. Removed from the environment before any checks |
| `RF33_LAB_HOST` | Cluster DNS SRV host. The URI must point to it |
| `RF33_LAB_IDENTIDAD` | Temporary user, who must be the authenticated identity |
| `RF33_LAB_CORRIDA` | A new UUID for each trial, required for every step except `huella`. It determines the document provenance marker, the lock operations for `casos`, and the binding of references to the run |
| `RF33_LAB_FASE`, `RF33_LAB_REFERENCIA`, and `RF33_LAB_ESPERA` | Used by `evidencia` (next section) |

Before each step, the harness checks the following.

- The URI meets the same requirements as in 10. It uses `mongodb+srv` and the specified host, points to no other database, omits `directConnection`, and keeps TLS enabled.
- The target is a replica set with all nodes in `*.mongodb.net`, and the effective database is correct.
- The authenticated identity and its scope meet the rule in 10. Writes are limited to the three collections in `wellmart_prueba`, with no wildcards or cluster privileges.
- The identity has the permissions required for the step.

If any check fails, the harness stops without writing. A failure displays only the error name and never exposes the URI or password.

The local profile rejects Atlas URIs, hosts, identities, and connections with Atlas nodes. Atlas does not support `buscar`, `usuarios`, `soltar_indice`, or `retraso`.

In `casos`, verification through 10 receives the profile, host, identity, and the harness's existing authenticated connection. This keeps it from taking the local path or opening a second connection. If 10 rejects verification because of authorization, identity, or scope, or if the connection fails, the cases stop. The output identifies the phase, and the harness releases only locks belonging to the run. Case fingerprints exclude expired data because TTL may remove it between reads.

**Indexes under the restricted identity.** Two separate observations are required. Neither requires additional permissions.

- The restricted identity may receive `sin_permiso` when listing indexes and still be able to query them. Evidence collection accepts an index with a listing status of `sin_permiso` only if search works and B appears as the positive control.
- The provisioning identity verifies in step 1 that all three indexes are `READY` and queryable.

### Evidence protocol

`evidencia` is read-only. It searches by customer, applying customer and validity filters to all three indexes in the profile. In Atlas these are `session_text_index`, `session_autoembed_index`, and `memory_autoembed_index`. It also counts each group of documents in all three collections.

| Phase | Searches on each index | Collections |
|---|---|---|
| `antes` | Searches for both A and B find documents | A and B have unexpired data in all three collections |
| `despues` | A returns zero results and B matches the reference | No documents for A, whether expired or unexpired. Counts and fingerprints for B and unlinked data remain unchanged |
| `sin_cambios` | Both A and B match the reference | All groups match the reference |

- **Positive control.** B is the control. If B fails to appear in an index (`sin_control`), a zero for A proves nothing and evidence remains pending, even during `antes`.
- **Wait time and lag.** `RF33_LAB_ESPERA` limits the wait (120 s by default, maximum 600). The harness polls every 2 s because mongot indexes and removes entries asynchronously.
- **Per-index statuses.** The report gives the poll count, elapsed seconds, and status. Possible statuses are `ok`, `indisponible` (missing, not queryable, building, or in an error state), `sin_control`, `sin_resultados`, `con_resultados`, `cambio`, and `control_cambiado`. An unavailable index never counts as evidence that data is absent.
- **Expiration.** The fingerprint includes only unexpired data. Expired documents are counted separately so TTL removal of A's expired documents does not register as a change. After deletion the expired count must also be zero.
- **Provenance.** If a synthetic customer group contains documents without the run marker, evidence remains pending.
- **Reference.** `referencia` (version 2) provides the `RF33_LAB_REFERENCIA` input for `despues` and `sin_cambios`. It contains the following data.
  - Counts, truncated fingerprints, and search results.
  - An opaque fingerprint of the effective target, computed as the SHA-256 hash of the profile, replica set, nodes, and database.
  - An opaque fingerprint of the run.
  - An HMAC-SHA256 integrity value computed using the run ID as the key over a serialization with sorted keys, so reordering the keys does not invalidate it.

  Neither fingerprint contains connection details or raw identifiers.
- **Reference rejection.** The harness rejects a missing, incomplete, tampered, or wrong-version reference without writing anything. It also rejects a reference from another run or target, even another cluster with the same profile and database.
- **Result.** The status is `ok` or `pendiente`, accompanied by the reasons. The output includes the UTC timestamp and total elapsed seconds. It omits titles, content, and identifiers.

`conciliar` is also read-only. It counts the following items.

- Documents in the harness inventory found by exact `_id` with the run marker (`conocidos`).
- Inventory documents with a different provenance (`otra_corrida`).
- Unknown residual documents outside the inventory that have the `lab-` prefix, a synthetic customer, or the run marker.
- Locks classified as belonging to the run, of uncertain ownership, or belonging to others.

| Status | Meaning |
|---|---|
| `limpio` | Nothing from the harness remains |
| `residuos` | Only documents or locks belonging to the run remain |
| `propiedad_incierta` | There are unknown residual documents, inventory documents from a different run, a synthetic customer's lock that does not belong to the run, or an unrelated document occupying its key |
| `cerrojos_ajenos` | There are locks for other customers |

`sembrar` requires `limpio`. `casos` requires intact seed data for C through G, with the run marker and no locks. Both operations stop without writing if their prerequisites are unmet.

The M-01 regression test checks the following safety rule verbatim in Spanish.

> `limpiar` se detiene sin tocar nada ante `propiedad_incierta` o `cerrojos_ajenos`.

`limpiar` stops on `propiedad_incierta` or `cerrojos_ajenos` without releasing locks, updating data, or deleting anything. It returns status `detenido` and an error. When it can proceed, it performs the following actions.

- Releases only locks belonging to its run.
- Removes inventory documents by exact `_id` and run marker, without wildcards.
- Returns an error unless the database ends in `limpio`.

Repeating cleanup removes zero documents. Cleanup never releases or deletes a lock owned by another operation.

### Provenance and its limits

| What the harness verifies | What depends on an empty database with a single writer |
|---|---|
| Each document the harness creates carries a run marker derived by hashing `RF33_LAB_CORRIDA`. It uses existing schema fields for conversations (`metadata.principal_name`), memories (`metadata.approved_by`), and events (`payload.rf33_lab`) | The marker and run ID are ordinary data. Anyone who can write to `wellmart_prueba` and knows the run ID can reproduce them. Treat the run ID as private trial data |
| If a document has an inventory `_id` but lacks the run marker, the harness treats it as outside the run (`otra_corrida`) and stops cleanup. Removal filters on both `_id` and marker | The harness uses fixed `_id` values. Two simultaneous runs in the same database conflict. Seeding requires `limpio`, but two simultaneous seed operations can interleave. In that case, `conciliar` reports uncertain ownership and neither run removes anything |
| References are valid only for the same effective target and run and must pass the integrity check | The target fingerprint includes the nodes. If Atlas changes them during maintenance or scaling, prior references are rejected and pre-deletion evidence must be collected again. The check fails closed |
| Locks from `casos` carry an operation ID derived from the run, and only that run releases them | Local runs without `RF33_LAB_CORRIDA` use a fixed run ID because the Community lab creates a new, dedicated database with a single writer |

### Steps

Prepare a temporary folder containing `05-consultas-memoria.js`, `10-eliminar-datos-cliente.js`, and `scripts/tests/rf33-laboratorio.js`, and a private folder for receipts outside the repository. Run everything from the repository root in an interactive PowerShell console. Tests with doubles covered the harness's `atlas` mode, and the project lead ran it with the actual `mongosh` during the December 16 trial. The checks in this guide (`Confirm-Rf33*`) have been tested only with doubles.

**Keeping the URI private.**

- The harness receives the URI in `RF33_LAB_URI`, which `Set-Rf33UriPrivada` sets by prompting without echo.
- Each launcher command prompts again for the same URI without echoing it.
- Never pass the URI in arguments, save it in a file, or redirect it to the launcher.
- At completion or after a stop, remove `RF33_LAB_URI` and `RF33_LAB_CORRIDA` from the environment.

The following setup opens no connections.

```powershell
$carpeta = "<carpeta temporal>"
$privada = "<carpeta privada de comprobantes>"
$env:RF33_LAB_HOST = '<host>'
$env:RF33_LAB_IDENTIDAD = 'wellmart_rf33_ensayo'
$env:RF33_LAB_CORRIDA = [guid]::NewGuid().ToString()
$atlas = @{ Perfil = 'atlas'; HostAtlas = $env:RF33_LAB_HOST; Base = 'wellmart_prueba'; Identidad = $env:RF33_LAB_IDENTIDAD }
function Set-Rf33UriPrivada {
    $segura = Read-Host 'URI mongodb+srv del usuario temporal' -AsSecureString
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
    try { $env:RF33_LAB_URI = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
}
function Invoke-Rf33Atlas([string]$Paso, [hashtable]$Extra = @{}) {
    foreach ($k in $Extra.Keys) { Set-Item -Path "env:$k" -Value $Extra[$k] }
    try {
        $salida = @(docker run --rm -i --network bridge --entrypoint mongosh -e RF33_LAB_PASO=$Paso -e RF33_LAB_BASE=wellmart_prueba -e RF33_LAB_PERFIL=atlas -e RF33_LAB_URI -e RF33_LAB_HOST -e RF33_LAB_IDENTIDAD -e RF33_LAB_CORRIDA -e RF33_LAB_FASE -e RF33_LAB_ESPERA -e RF33_LAB_REFERENCIA -v "${carpeta}:/rf33:ro" mongodb/mongodb-community-server:9.0.8-ubi9 --nodb --quiet /rf33/rf33-laboratorio.js 2>&1)
        $codigo = $LASTEXITCODE
    } finally {
        foreach ($k in $Extra.Keys) { Remove-Item -Path "env:$k" -ErrorAction SilentlyContinue }
    }
    $linea = @($salida | ForEach-Object { "$_" } | Where-Object { $_ -like 'LAB_RF33=*' }) | Select-Object -Last 1
    [pscustomobject]@{ Codigo = $codigo; Resultado = $(if ($linea) { $linea.Substring(9) | ConvertFrom-Json }) }
}
function Get-Rf33Referencia($R) { $R.Resultado.referencia | ConvertTo-Json -Compress -Depth 6 }
function Confirm-Rf33Arnes($R, [string]$Estado, [string]$Paso) {
    if ($R.Codigo -ne 0 -or $null -eq $R.Resultado -or ($Estado -and $R.Resultado.estado -ne $Estado)) {
        throw "Paso ${Paso}: el arnés respondió '$($R.Resultado.estado)' con código $($R.Codigo); se esperaba '$Estado'. Parar y conciliar con la misma corrida."
    }
}
function Confirm-Rf33Lanzador([int]$Esperado, [string]$Paso) {
    if ($LASTEXITCODE -ne $Esperado) {
        throw "Paso ${Paso}: el lanzador salió con $LASTEXITCODE; se esperaba $Esperado. Parar, no repetir el borrado y seguir la tabla de paradas."
    }
}
function ConvertTo-Rf33Utc($Valor) {
    if ($Valor -is [datetime]) { return $Valor.ToUniversalTime() }
    [DateTime]::Parse([string]$Valor, [Globalization.CultureInfo]::InvariantCulture, ([Globalization.DateTimeStyles]::AdjustToUniversal -bor [Globalization.DateTimeStyles]::AssumeUniversal))
}
function Get-Rf33Verificaciones([string]$Ruta) {
    if (-not (Test-Path -LiteralPath $Ruta)) { throw 'Paso 12: falta el comprobante del paso 8. Parar.' }
    @(([IO.File]::ReadAllText($Ruta, [Text.Encoding]::UTF8) | ConvertFrom-Json).verificaciones | Where-Object { $null -ne $_ }).Count
}
# Paso 12: cada fuente debe nombrar una sola vez cada índice obligatorio. Se cuentan los registros de cada
# nombre exacto (con mayúsculas y minúsculas), no el total de filas, así que el orden de las filas no cuenta.
$Rf33IndicesSesion = @('session_text_index', 'session_autoembed_index')
function Get-Rf33Registros($Filas, [string]$Campo, [string]$Nombre) { @($Filas | Where-Object { $null -ne $_ -and $_.$Campo -ceq $Nombre }) }
function Test-Rf33UnaVez($Filas, [string]$Campo, [string[]]$Nombres, [ref]$Detalle) {
    $Detalle.Value = ($Nombres | ForEach-Object { "${_}: $(@(Get-Rf33Registros $Filas $Campo $_).Count)" }) -join ', '
    @($Nombres | Where-Object { @(Get-Rf33Registros $Filas $Campo $_).Count -ne 1 }).Count -eq 0
}
# Paso 12, lanzador: salida 3 con una verificación nueva de este intento y una sola causa, el índice de memoria.
function Confirm-Rf33Paso12Lanzador([string]$Ruta, [int]$Previas, [datetime]$Inicio) {
    $codigo = $LASTEXITCODE
    if ($codigo -ne 3) { throw "Paso 12: el lanzador salió con $codigo; se esperaba 3 (verificación pendiente). Parar; no repetir el borrado." }
    $recibo = [IO.File]::ReadAllText($Ruta, [Text.Encoding]::UTF8) | ConvertFrom-Json
    $verificaciones = @($recibo.verificaciones | Where-Object { $null -ne $_ })
    # La verificación nueva se identifica por su momento, no por su posición en la lista.
    $nuevas = @($verificaciones | Where-Object { $_.momento -and (ConvertTo-Rf33Utc $_.momento) -ge $Inicio.ToUniversalTime() })
    if ($verificaciones.Count -ne ($Previas + 1) -or $nuevas.Count -ne 1) {
        throw 'Paso 12: el comprobante no registra una verificación nueva de este intento (rechazo de identidad, respuesta inválida o error). Parar; no repetir el borrado.'
    }
    $nueva = $nuevas[0]
    if ($recibo.estado -ne 'verificacion_pendiente' -or $nueva.estado -ne 'verificacion_pendiente') { throw 'Paso 12: el comprobante no quedó en verificacion_pendiente. Parar; no repetir el borrado.' }
    if ($recibo.bloqueo -ne 'liberado') { throw 'Paso 12: el cerrojo del comprobante no está liberado. Parar y seguir la recuperación del lanzador.' }
    $indices = @($nueva.verificacion.indices)
    $detalle = ''
    if (-not (Test-Rf33UnaVez $indices 'indice' ($Rf33IndicesSesion + 'memory_autoembed_index') ([ref]$detalle))) {
        throw "Paso 12: el comprobante no identifica cada índice una sola vez ($detalle). Parar; no repetir el borrado."
    }
    $motivos = @($nueva.verificacion.motivos | Where-Object { $_ })
    $memoria = (Get-Rf33Registros $indices 'indice' 'memory_autoembed_index')[0]
    $sesionOk = @($Rf33IndicesSesion | Where-Object { (Get-Rf33Registros $indices 'indice' $_)[0].estado -eq 'ok' })
    if ($motivos.Count -ne 1 -or $motivos[0] -ne 'memory_autoembed_index: indisponible' -or $memoria.estado -ne 'indisponible' -or $sesionOk.Count -ne 2) {
        throw "Paso 12: la salida 3 tiene otra causa ($($motivos -join '; ')). Parar; no repetir el borrado."
    }
}
# Paso 12, arnés: siempre pendiente. Memoria indisponible, o sin_control solo si todo lo demás lo corrobora,
# incluida la confirmación independiente del aprovisionador. Devuelve la variante admitida.
function Confirm-Rf33Paso12Arnes($R, [string]$RefDespues, $Confirmacion, $MomentoDespues) {
    $e = $R.Resultado
    if ($R.Codigo -ne 0 -or $null -eq $e -or $e.estado -ne 'pendiente') { throw "Paso 12: la evidencia del arnés debe quedar pendiente; respondió '$($e.estado)' con código $($R.Codigo). Parar y conciliar." }
    if ($e.colecciones.estado -ne 'ok') { throw 'Paso 12: las colecciones no quedaron ok. Parar y conciliar.' }
    $ref = $RefDespues | ConvertFrom-Json
    foreach ($k in 's', 'e', 'm') {
        $actual = $e.colecciones.grupos.b.$k
        $previo = $ref.grupos.b.$k
        if ($null -eq $actual -or $null -eq $previo -or $actual.n -ne $previo.n -or $actual.h -ne $previo.h) { throw 'Paso 12: B no conserva sus datos o huellas. Parar y conciliar.' }
    }
    $indices = @($e.busquedas.indices)
    $detalle = ''
    if (-not (Test-Rf33UnaVez $indices 'indice' $Rf33IndicesSesion ([ref]$detalle))) { throw "Paso 12: los índices de sesión no siguen operativos, cada uno una sola vez ($detalle). Parar y conciliar." }
    $sesion = @($Rf33IndicesSesion | ForEach-Object { (Get-Rf33Registros $indices 'indice' $_)[0] } | Where-Object { $_.estado -eq 'ok' -and $_.b -gt 0 })
    if ($sesion.Count -ne 2) { throw 'Paso 12: los índices de sesión no siguen operativos. Parar y conciliar.' }
    $memoria = @(Get-Rf33Registros $indices 'indice' 'memory_autoembed_index')
    if ($memoria.Count -ne 1) { throw "Paso 12: la evidencia del arnés no tiene exactamente un registro del índice de memoria ($($memoria.Count)). Parar y conciliar." }
    $m = $memoria[0]
    if ($m.estado -eq 'indisponible') { return 'indisponible' }
    if ($m.estado -ne 'sin_control') { throw "Paso 12: estado inesperado del índice de memoria ($($m.estado)). Parar y conciliar." }
    if ($m.listado -ne 'sin_permiso') { throw 'Paso 12: sin_control solo se admite con listado sin_permiso. Parar y conciliar.' }
    if ($m.a -ne 0 -or $m.b -ne 0) { throw 'Paso 12: sin_control exige A=0 y B=0 en memoria. Parar y conciliar.' }
    if (-not ($ref.busquedas.memory_autoembed_index.b -gt 0)) { throw 'Paso 12: B no era positivo en memoria antes de retirar el índice. Parar y conciliar.' }
    if ($null -eq $Confirmacion) { throw 'Paso 12: falta la confirmación independiente del aprovisionador. Parar; un cero no demuestra la ausencia.' }
    if ($Confirmacion.fuente -ne 'aprovisionador') { throw 'Paso 12: la confirmación no procede del aprovisionador. Parar.' }
    if ($Confirmacion.base -ne 'wellmart_prueba' -or $Confirmacion.host -ne $env:RF33_LAB_HOST) { throw 'Paso 12: la confirmación del aprovisionador es de otro destino. Parar.' }
    $momento = ConvertTo-Rf33Utc $Confirmacion.momento
    if ($momento -le (ConvertTo-Rf33Utc $MomentoDespues) -or $momento -gt [DateTime]::UtcNow) { throw 'Paso 12: la confirmación del aprovisionador no es de este recorrido. Parar.' }
    $listados = @($Confirmacion.indices | Where-Object { $null -ne $_ })
    $ausentes = @($Confirmacion.ausentes | Where-Object { $null -ne $_ } | ForEach-Object { "$_" })
    $ausenciasMemoria = @($ausentes | Where-Object { $_ -ceq 'memory_autoembed_index' }).Count
    if ($ausenciasMemoria -eq 0 -or @(Get-Rf33Registros $listados 'nombre' 'memory_autoembed_index').Count -gt 0) { throw 'Paso 12: la confirmación del aprovisionador no acredita la ausencia de memory_autoembed_index. Parar.' }
    if ($ausenciasMemoria -ne 1) { throw "Paso 12: la confirmación del aprovisionador no acredita la ausencia de memory_autoembed_index una sola vez ($ausenciasMemoria registros). Parar." }
    foreach ($n in $Rf33IndicesSesion) { if ($ausentes -ccontains $n) { throw "Paso 12: la confirmación del aprovisionador es contradictoria: declara ausente $n. Parar." } }
    foreach ($n in $ausentes) { if (@(Get-Rf33Registros $listados 'nombre' $n).Count -gt 0) { throw "Paso 12: la confirmación del aprovisionador es contradictoria: $n figura listado y ausente. Parar." } }
    $detalle = ''
    if (-not (Test-Rf33UnaVez $listados 'nombre' $Rf33IndicesSesion ([ref]$detalle))) { throw "Paso 12: la confirmación no muestra operativos los dos índices restantes, cada uno una sola vez ($detalle). Parar." }
    $operativos = @($Rf33IndicesSesion | ForEach-Object { (Get-Rf33Registros $listados 'nombre' $_)[0] } | Where-Object { $_.estado -ceq 'READY' -and $_.consultable -eq $true })
    if ($operativos.Count -ne 2) { throw 'Paso 12: la confirmación no muestra operativos los dos índices restantes. Parar.' }
    'sin_control_corroborado'
}
```

Run the walkthrough one command at a time. Each `Confirm-Rf33*` check stops the walkthrough if the response differs from the expected result.

```powershell
# RF-33 · recorrido en Atlas (pasos 3 a 13; 0 a 2 y las barreras del 6, aparte)
Set-Rf33UriPrivada
$comprobanteA = "$privada\comprobante-a.json"
$comprobanteA2 = "$privada\comprobante-a-2.json"
# Paso 3: conciliar
$r = Invoke-Rf33Atlas conciliar; Confirm-Rf33Arnes $r 'limpio' '3'
# Paso 4: sembrar
$r = Invoke-Rf33Atlas sembrar; Confirm-Rf33Arnes $r $null '4'
# Paso 5: evidencia previa y conteos de A y B
$antes = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'antes'; RF33_LAB_ESPERA = '300' }; Confirm-Rf33Arnes $antes 'ok' '5'
$refAntes = Get-Rf33Referencia $antes
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071; Confirm-Rf33Lanzador 0 '5'
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910072; Confirm-Rf33Lanzador 0 '5'
# Paso 6: tras las barreras de la tabla (todas con código 1), nada cambió
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refAntes }; Confirm-Rf33Arnes $r 'ok' '6'
# Paso 7 (opcional): fallos, titularidad y exclusión
$r = Invoke-Rf33Atlas casos; Confirm-Rf33Arnes $r 'completado' '7'
if ($r.Resultado.casos.altas_bloqueadas.perfil_verificacion -ne 'atlas' -or $r.Resultado.casos.posterior.perfil_verificacion -ne 'atlas') { throw 'Paso 7: la verificación con 10 no usó el perfil atlas. Parar y conciliar.' }
# Paso 8: borrar A
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -Confirmar 910071 -ConfirmarDestino "atlas:$($atlas.HostAtlas)/$($atlas.Base)" -Comprobante $comprobanteA -EsperaBusqueda 120; Confirm-Rf33Lanzador 0 '8'
# Paso 9: evidencia posterior
$despues = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'despues'; RF33_LAB_REFERENCIA = $refAntes; RF33_LAB_ESPERA = '300' }; Confirm-Rf33Arnes $despues 'ok' '9'
$refDespues = Get-Rf33Referencia $despues
# Paso 10: repetir con otro comprobante: cero eliminados
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -Confirmar 910071 -ConfirmarDestino "atlas:$($atlas.HostAtlas)/$($atlas.Base)" -Comprobante $comprobanteA2 -EsperaBusqueda 120; Confirm-Rf33Lanzador 0 '10'
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refDespues }; Confirm-Rf33Arnes $r 'ok' '10'
# Paso 11: solo verificar, con el comprobante original y el mismo destino e identidad
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -SoloVerificar -Comprobante $comprobanteA -EsperaBusqueda 120; Confirm-Rf33Lanzador 0 '11'
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refDespues }; Confirm-Rf33Arnes $r 'ok' '11'
# Paso 12 (opcional): antes, el aprovisionador retira memory_autoembed_index y, desde su propia consola,
# deja confirmacion-paso12.json en la carpeta privada (ver «Paso 12: tres fuentes de evidencia»)
$previas12 = Get-Rf33Verificaciones $comprobanteA; $inicio12 = [DateTime]::UtcNow
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -SoloVerificar -Comprobante $comprobanteA -EsperaBusqueda 10; Confirm-Rf33Paso12Lanzador $comprobanteA $previas12 $inicio12
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refDespues; RF33_LAB_ESPERA = '10' }
$rutaConfirmacion12 = "$privada\confirmacion-paso12.json"
$confirmacion12 = if (Test-Path -LiteralPath $rutaConfirmacion12) { [IO.File]::ReadAllText($rutaConfirmacion12, [Text.Encoding]::UTF8) | ConvertFrom-Json } else { $null }
$variante12 = Confirm-Rf33Paso12Arnes $r $refDespues $confirmacion12 $despues.Resultado.momento
# Paso 13: limpieza y conciliación final
$r = Invoke-Rf33Atlas limpiar; Confirm-Rf33Arnes $r 'limpio' '13'
$r = Invoke-Rf33Atlas conciliar; Confirm-Rf33Arnes $r 'limpio' '13'
Remove-Item -Path env:RF33_LAB_URI, env:RF33_LAB_CORRIDA -ErrorAction SilentlyContinue
```

| # | Step | Command or action | Required check |
|---:|---|---|---|
| 0 | Initial inventory | Count documents in all three collections in `wellmart` and `wellmart_prueba`. Inventory the search indexes | Record the counts for `wellmart` |
| 1 | Provision | Set `WELLMART_VECTOR_MODE=atlas_autoembed` and `WELLMART_DB=wellmart_prueba`. Run `04` with the provisioning identity | Use that identity to verify that all three indexes are `READY` and queryable |
| 2 | Temporary identity | Create the role and user described above | — |
| 3 | Reconcile | Run the walkthrough | Require `limpio`. Otherwise, skip seeding |
| 4 | Seed | Run the walkthrough | Code 0. Synthetic customers A=910071 through G=910077, an anonymous conversation, and an orphan event, all with the run marker |
| 5 | Pre-deletion evidence | Run `evidencia antes` and count A and B with `@atlas` as shown in the walkthrough | Require `ok`. A and B appear in all three indexes and have unexpired data in all three collections. No locks or documents from other sources. Both counts return code 0 |
| 6 | Safeguards | Run the launcher with `@atlas -ClienteId 910071 -Confirmar 910071`, introducing a different error each time. Use a `-ConfirmarDestino` value for another database or a conflicting value, a different `-HostAtlas`, `-Identidad wellmart_app`, and a URI with `directConnection=true`. Then collect `sin_cambios` evidence as shown in the walkthrough | Code 1 for every attempt. Evidence status `ok` |
| 7 | Failures, ownership, and write exclusion (optional) | Run `casos` as shown in the walkthrough | Require `completado` and `perfil_verificacion` equal to `atlas` for E and G. Failures return `no_confirmado` with an identical fingerprint. Reassignment returns `propiedad_ajena`. An orphan returns `propiedad_incierta`. A blocked writer returns `rechazado`. A direct write race returns `concurrencia`. A missing lock returns `sin_bloqueo`. At least 1 subsequent insert. Zero locks |
| 8 | Delete A's data | Run the launcher as shown with `@atlas`, `-ClienteId 910071 -Confirmar 910071`, `-ConfirmarDestino atlas:<host>/wellmart_prueba`, receipt A, and `-EsperaBusqueda 120` | Code 0, status `verificado`, and lock `liberado`. All three indexes report `ok` with the control found and 0 captured documents returned. Record elapsed seconds |
| 9 | Post-deletion evidence | Run `evidencia despues` as shown with the reference from step 5 | Require `ok`. A has zero results in all three indexes and all three collections, including expired data. B appears as before with the same count and fingerprint. Unlinked data remains unchanged. No locks |
| 10 | Repeat | Repeat step 8 with receipt A2 and collect `sin_cambios` evidence using the reference from step 9 | Code 0 and zero documents deleted. Evidence status `ok` |
| 11 | Verify only | Run the launcher as shown with `@atlas -ClienteId 910071 -SoloVerificar`, the original receipt A, and `-EsperaBusqueda 120`. Then collect `sin_cambios` evidence | Code 0. Evidence status `ok` |
| 12 | Unavailable index (optional) | The provisioner removes `memory_autoembed_index` and supplies confirmation. Then repeat step 11 as shown with `-EsperaBusqueda 10` and collect `sin_cambios` evidence with `RF33_LAB_ESPERA = '10'` | Exactly one record per required index in each source. The launcher returns code 3 with a new verification for this attempt, status `verificacion_pendiente`, the lock released, and `memory_autoembed_index: indisponible` as the sole reason. The harness reports `pendiente`, collections `ok`, B matching the step 9 reference, session indexes `ok`, and memory `indisponible` or `sin_control` corroborated by the provisioner. See the next section |
| 13 | Cleanup | Run `limpiar` and `conciliar` as shown with the same run ID. Remove the temporary user and role and the trial indexes or collections | Both return `limpio`. Counts for `wellmart` match step 0. Receipts and private folder deleted |

**Step 12 and its three sources of evidence.** Step 12 relies on three distinct sources of evidence. Each has its own role and cannot replace the others.

| Source | What it provides | Requirements |
|---|---|---|
| Launcher with `-SoloVerificar` | Output and receipt from step 8 | Code 3 and a new verification for this attempt in the receipt. There must be one more verification than before the command and exactly one timestamp after the command started, regardless of list position. That verification must have exactly one record for each of the three indexes. Status `verificacion_pendiente`, lock `liberado`, only one reason, `memory_autoembed_index: indisponible`, and both session indexes `ok`. Never repeat the deletion |
| Harness with `evidencia sin_cambios` | Searches and collection checks under the trial identity | Status always `pendiente`. Collections `ok`. Counts and fingerprints for B match the step 9 reference. Exactly one record per session index with status `ok` and B greater than zero. Exactly one memory index record with `indisponible`, or `sin_control` under the conditions below |
| Provisioner | Index inventory obtained with the provisioner's own identity in a separate console | Only for `sin_control`, the `confirmacion-paso12.json` file in the private folder |

**Index identity.** Each source is evaluated by exact, case-sensitive name. The total row count is irrelevant. Each required name must have exactly one record, and that record must meet its condition. A duplicate, an omission, or two contradictory records stop the walkthrough even if the total appears correct, for example when one session index appears twice and the other is missing. The order of rows and of verifications in the receipt does not affect the decision. Only the three required indexes are evaluated.

The trial identity cannot list indexes (`sin_permiso`). When an index is missing, Atlas returns zero results without an error, and the harness correctly and safely classifies the result as `sin_control`. Zero results alone cannot establish absence, so the walkthrough accepts that outcome only when all the following conditions hold.

- Listing the memory index returns `sin_permiso`, with A=0 and B=0.
- In the step 9 reference, B had a positive result count for the memory index.
- B and the collections remain unchanged, and both session indexes remain operational, each with exactly one record.
- The provisioner's confirmation meets all the following requirements.
  - It covers `wellmart_prueba` on the same host.
  - Its timestamp is later than the step 9 evidence and is not in the future.
  - It includes `memory_autoembed_index` exactly once in `ausentes` and omits it from the index listing.
  - It declares no session index absent and never lists a name as both present and absent.
  - It lists each session index exactly once, `READY` and queryable.

Any omission or contradiction stops the walkthrough. Corroboration does not turn the result into a success. Step 12 ends in `pendiente` by design. Corroboration establishes only that the missing index is the cause. The check uses the files and output from the sequence. Neither the harness nor the launcher receives provisioning credentials.

The confirmation is a JSON document containing no credentials or URI.

```json
{
  "fuente": "aprovisionador",
  "base": "wellmart_prueba",
  "host": "<host>",
  "momento": "<fecha y hora ISO 8601 en UTC>",
  "ausentes": ["memory_autoembed_index"],
  "indices": [
    { "nombre": "session_text_index", "estado": "READY", "consultable": true },
    { "nombre": "session_autoembed_index", "estado": "READY", "consultable": true }
  ]
}
```

**Timeout.** The documented timeout for step 12 is 10 s. Tests with doubles verify that the command includes it. When the index is missing, the launcher's positive control fails to appear before the timeout and the index status remains `indisponible`. A longer timeout only makes the command take longer.

**Observations on the M10 and checks with test doubles.**

| Source | Observed by the project lead on December 16, 2026 | Verified only with test doubles |
|---|---|---|
| Launcher | `-SoloVerificar` with `-EsperaBusqueda 120` returned code 3. The receipt showed `verificacion_pendiente`, the lock was released, the memory index was `indisponible` after 58 polls and 120.5 s, and both session indexes were `ok` | The documented 10 s timeout and all checks in `Confirm-Rf33Paso12Lanzador`, including index identity and uniqueness |
| Harness | `evidencia sin_cambios` with a 10 s timeout returned `pendiente`. Collections were `ok`. Memory returned `sin_control` with listing status `sin_permiso`, A=0 and B=0 after 6 polls. Both session indexes were `ok` with B=2 | The checks in `Confirm-Rf33Paso12Arnes` and rejection of duplicate, missing, or contradictory rows |
| Provisioner | The inventory obtained with the provisioner's own identity showed `memory_autoembed_index` removed and both session indexes `READY` and queryable | The format of `confirmacion-paso12.json` and its rejection cases, because the trial predates that format |

The checks in this guide were added after the trial. Replaying them against the project lead's sanitized aggregate results yields `sin_control_corroborado`.

**Responses that stop the walkthrough.**

| Response | Action |
|---|---|
| Launcher returns code 1 in step 5, 8, 10, or 11 | The request, target, identity, or receipt was rejected. No writes occurred. Correct the command and repeat that step |
| Launcher returns code 2 | Nothing was committed or deleted. Resolve the cause (`propiedad_ajena`, `propiedad_incierta`, `bloqueado_por_otra`, `concurrencia`, or `colision_coordinacion`) and reconcile before proceeding |
| Launcher returns code 3 outside step 12 | Deletion committed and verification is pending with the lock retained. Do not repeat the deletion. Run `-SoloVerificar` with the same receipt. Once verified, run `-LiberarBloqueo` with `@atlas` |
| Step 12 returns a code other than 3, or returns 3 without a new verification for this attempt, with another cause besides the memory index, or with the lock still held | Stop without repeating the deletion. Code 3 without a new verification can indicate identity rejection, an invalid response, or an error. Correct the cause and repeat only verification |
| In step 12, evidence has a status other than `pendiente`, the collections or B changed, session indexes are unavailable, or `sin_control` fails any required condition | Stop and reconcile. Zero results alone cannot establish absence |
| In step 12, any of the three sources has a duplicate, missing, or contradictory required index record or declares a session index absent | Stop without repeating the deletion or accepting the outcome, even if the row count looks correct. Rerun the affected source and reconcile |
| Launcher returns code 4 | The commit outcome is unknown. Do not repeat the deletion. First run `-SoloVerificar` with the same receipt |
| Harness returns a code other than 0 or status `detenido` | Reconcile with the same run ID |
| Evidence is `pendiente` in any step except step 12, which expects this result | Do not proceed with any write steps. For an index issue (`indisponible`, `sin_control`, or `con_resultados`), collect that evidence again with a longer timeout. For collection or provenance issues, reconcile |

**When to reconcile.** Always use the same `RF33_LAB_CORRIDA` at the start (step 3), after any stop or interruption, and at the end (step 13).

- With `residuos`, `limpiar` removes only the run's own data and releases only its locks.
- With `propiedad_incierta` or `cerrojos_ajenos`, `limpiar` stops without touching anything. Review the case manually. The harness never deletes by pattern or releases locks belonging to others.
- A lock for A left behind by an interrupted launcher execution does not belong to the harness run and appears as uncertain. Resolve it using the launcher's receipt with `-SoloVerificar` and `-LiberarBloqueo`. Never use the harness for this.

Record only aggregate information, including exit codes, statuses, counts, truncated fingerprints, poll counts, and elapsed seconds. Using the December 16 evidence from the M10, the project lead validated P07.3 and P07.4. Integration still awaits action by the project lead.

## Stated limitations

| Area | What RF-33 does not cover |
|---|---|
| Anonymous conversations | A conversation without `customer_id` is not associated with the customer even if it discusses that customer. TTL expires it after 30 days |
| Orphan events | An event whose conversation was never captured cannot be attributed to a customer. It expires according to its own TTL |
| Event ownership | An event whose ownership cannot be established stops the entire deletion (`propiedad_incierta`) pending review. The evidence cannot distinguish a manipulated history with consistent numbers and dates from a legitimate one |
| Coordination namespace | A legacy document occupying `rf33-cerrojo-<cliente>` without being a lock blocks deletion for that customer (`colision_coordinacion`) pending review |
| Writes outside the application | These writes bypass the fence. The system detects them before commit or during verification and never certifies a deletion with residual writes. It cannot prevent them |
| Availability | Application writes for the customer fail while the lock is held. If the lock stays in place, writes continue to fail until verification succeeds and the lock is released |
| Excluded data | RF-33 does not delete operator accounts from the MongoDB `usuario` collection or modify customers, orders, or other business data in PostgreSQL. The copilot has read-only access to business data through 6 SQL views |
| Application logs | Logs may retain conversation or customer IDs according to their retention policy. The deletion process leaves logs intact |
| Copies | M10 backups and snapshots, lab volumes, and trial replicas retain the data until they expire or are removed |
| Providers | Text sent to Anthropic is subject to its retention policy. In Atlas, `autoEmbed` vectors (Voyage AI through Atlas) disappear from the index when mongot synchronizes the deletion. The local `voyage-4-nano` service stores nothing |
| Search indexes | mongot removes entries asynchronously. The wait is bounded. Verification remains pending if the timeout is too short or the positive control is missing |
| Receipt | The receipt contains identifiers and the customer number. The operator is responsible for keeping it private and deleting it when the request closes |

## Documents that must reflect this change

These documents fall outside P07's scope. The team responsible for each work package will update them.

- The RF-33 row in the [traceability matrix](matriz-trazabilidad.en.md) (P02).
- The RF-33 notice in the README, which currently says that the requirement does not cover Atlas.
- The «Caducidad y eliminación» section of [MODELO-MEMORIA-MONGODB.en.md](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.en.md), which must describe the lock and the write fence.
- The Atlas guide (P03) and the base document (P04).
