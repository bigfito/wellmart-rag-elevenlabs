# RF-33 closeout evidence

[Español (México)](README.md) · **English (US)**

See [docs/rf-33-borrado.en.md](../../../rf-33-borrado.en.md) for the procedure. All data is synthetic. The files contain only aggregate data consisting of counts, truncated fingerprints, statuses, exit codes, and timings. They contain no document IDs or text. Customers appear as A and B.

The working revision is calculated from the manifest of changes relative to base `4d1aea6`, excluding this directory and internal coordination files.

## Status

- **Atlas.** Project management ran the test on the M10 on December 16, 2026, confirming P07.3 and P07.4. The [Atlas section](#atlas) lists the aggregate results.
- **Integration.** The merge into the closeout branch is pending action by project management.
- **Background.** The original deliveries (D0, R1, and R2) and their Community evidence are historical. Subsequent recovery work preserved the functional inputs tested on Atlas.
- **Step 12 checks.** The checks in the guide require exactly one entry for each required index in each source. They were added after the test run and have only been tested with doubles.

## R2 · Unit tests with in-memory doubles (historical)

Revision `4d1aea6+8088c3ee69e9ce4b`. R2 fixes P07-A (event ownership) and P07-D (separation of coordination from data). It allows only unit tests with synthetic data and local in-memory doubles. The tests ran without Docker, Community, Atlas, or PostgreSQL.

| Suite | Result |
|---|---|
| `node --test data-models/mongodb-model/tests/rf33.test.cjs` | 40/40, including 7 R2 tests. Of these, 5 fail with the R1 code |
| `powershell -File scripts/tests/eliminar-datos-cliente.pruebas.ps1` | 100/100 |
| `powershell -File scripts/tests/rf33-laboratorio.pruebas.ps1` (Docker test double, no Docker) | 33/33 |
| Java unit tests in `ExclusionBorradoClienteTests`, `MongoSessionRepositoryTests`, and `MongoMemoriaCliente*Tests` | 9 + 15 + 6 + 6 = 36, 0 failures |
| `node --test` for the models and data loading, and for the frontend | 25/25 and 42/42 |

The team retains the detailed test log as internal evidence.

Server integration tests **did not run** on this revision. They require a separate, authorized phase. The historical Community evidence below covers the R1 code.

## R1 · Isolated Community 9.0.8 + mongot 1.79.1 environment (historical since R2)

[`community-r1-20261216T132458.json`](community-r1-20261216T132458.json)

| Field | Value |
|---|---|
| Result | 58 of 58 checks |
| Time | 13:24:58 to 13:28:08 (UTC−6), 189.7 s |
| SHA-256 | `1b6511e58d0c3ceb48432c0eee768aab28d14f4f8ad9a9e17e42d2ddce7866d3` |
| Revision | Ran on `4d1aea6+ab53385f848c3910` |

The results also apply to the final revision `4d1aea6+e39a16833df61c07`. The only subsequent change was to `data-models/mongodb-model/tests/rf33.test.cjs`, which the lab does not use.

The test used the command `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/rf33-laboratorio.ps1 -Evidencia <ruta>`

| Area | Result |
|---|---|
| Resource ownership and isolation (P07-J) | No preexisting conflicts. An `--internal` network, 3 volumes, and 3 containers carried a 128-bit run label. The lab also tracked 3 anonymous volumes by mount and published no ports. Cleanup used resource IDs to remove 10 resources belonging to the run, with 0 issues and 0 resources left behind. The host inventory was identical before and after the run at 8 containers, 140 volumes, and 6 networks |
| Safeguards (P07.1, P07-B, P07-C) | Exit code 1 for an invalid customer, confirmation for a different customer, an unconfirmed target or one confirmed for a different database, deletion without a restricted identity, deletion as the lab administrator, and a database with no data model. Counts for A and B returned code 0. With real identities, the lock requires `remove`. The checks flag `dropDatabase` or write access to another collection as excessive privileges, reject an unexpected identity, and allow the identity with exactly the required permissions to count documents. The fingerprint stays the same |
| Failures (P07.2) | Both a failure before commit and a failure midway through the operation returned `no_confirmado` with an unchanged fingerprint |
| Ownership (P07-A) | A captured conversation reassigned to another customer with an event belonging to that customer returned `propiedad_ajena`. A missing captured conversation with existing events returned `propiedad_incierta`. Neither case deleted any data |
| Mutual exclusion (P07-D) | While the lock is held, the system rejects the application writer (`agregarEventos`), an untitled conversation, and a memory without a vector. Deletion commits on the first attempt and verification runs while the lock is still held. Another customer can still write and leaves no fences behind. A direct write without a fence returns `concurrencia` without deleting data. Without its own lock, the operation returns `sin_bloqueo`. After release, a legitimate insert is recorded as a subsequent insert and verification returns `verificado`. The run ends with 0 locks |
| Deletion for A (P07.3, P07.4) | Exit code 0, `verificado`, and lock released. The initial counts were 3 memories, 4 conversations, and 10 events. The transaction committed those same counts in 1 attempt. The transaction took 182 ms and the launcher took 7.2 s. All three indexes returned `ok`, with the control found and 0 captured items remaining |
| After deletion | A had zero results across all three collections and in text, semantic, and memory searches. B retained the same counts, fingerprints, and search results. The anonymous conversation and orphan record remained intact. No locks remained. Neither the output nor the receipt contained titles or content |
| Rerun, verification only, and missing index | The rerun returned code 0 with zero deletions. Verification alone returned code 0 with no writes. Without `memory_vector_index`, the operation returned code 3 without retrying deletion |
| Observed delay | `session_text_index` took 2 polls (2.1 s) to reach `verificado` |
| Regression | `06-prueba-memoria.js` passed 66 of 66 checks against the modified version of `05` |

### Tests on the final revision without a server

| Suite | Result |
|---|---|
| `node --test data-models/mongodb-model/tests/rf33.test.cjs` | 33/33 |
| `powershell -File scripts/tests/eliminar-datos-cliente.pruebas.ps1` | 98/98 |
| `powershell -File scripts/tests/rf33-laboratorio.pruebas.ps1` | 33/33 |
| `mvnw -q -B verify` | 1165 tests across 97 classes, 0 failures, and 0 skipped |
| `node --test` for the models and data loading | 25/25 |
| `node --test` for the frontend | 42/42 |

`mvnw` ran on `ab53385f`. The Java code did not change afterward.

## D0 · Historical

[`community-20261216T122946.json`](community-20261216T122946.json)

| Field | Value |
|---|---|
| Result | 53 of 53 |
| SHA-256 | `3bbf23446c689a9d349424a85e5b98383a74e9ac7f6a9f37377729d8eae4b259` |
| Revision | `4d1aea6+8453063c57368ba4` |

This evidence does not validate R1. An independent review identified defects P07-A through P07-J in the revision under review.

## Atlas

Project management ran the [test on a disposable Atlas database](../../../rf-33-borrado.en.md#trial-in-a-disposable-atlas-environment) on December 16, 2026, from 18:05 to 18:14 (UTC−6). The test ran on the M10 with the disposable test database, a temporary restricted identity, and synthetic customers, using recovery revision R1-F2. Its functional inputs match those of the current revision. Project management keeps the full diagnostics internal. Only sanitized aggregate results appear here.

### Observations on the M10

| Step | Result |
|---|---|
| Initial reconciliation | `limpio`, with no locks, unidentified leftovers, or documents from another run |
| Seeding | Exit code 0. After seeding, the test database contained 12 conversations, 33 events, and 15 memories, all synthetic |
| Pre-deletion evidence | `ok`. All three indexes returned results for A and B, with `sin_permiso` for the index listing. Counts for A and B returned code 0 |
| Safeguards | Exit code 1 for a different database, a different host, a missing identity, a different identity, and a direct connection. The subsequent evidence still showed `ok` |
| Failures, ownership, and mutual exclusion | `completado` with verification under the `atlas` profile. Results included `no_confirmado` failures with an unchanged fingerprint, `propiedad_ajena`, `propiedad_incierta`, writer status `rechazado`, `concurrencia`, `sin_bloqueo`, and 0 locks at the end |
| Deletion for A | Exit code 0. The operation deleted 2 memories, 3 conversations, and 9 events, leaving 0 records |
| Post-deletion evidence | `ok`. A had zero results in all three indexes and all three collections. B retained 2 conversations, 6 events, and 2 memories with their fingerprints and 2 results per index. Unrelated data remained intact |
| Rerun and verification only | Exit code 0 with no deletions. Evidence remained stable (`ok`) in both cases |
| Step 12 · Launcher | `-SoloVerificar` with `-EsperaBusqueda 120` returned code 3, left the receipt in `verificacion_pendiente` status, and released the lock. `memory_autoembed_index` was `indisponible` after 58 polls and 120.5 s. Both session indexes returned `ok` |
| Step 12 · Test harness | A 10 s wait across two readings yielded `pendiente`, collections `ok`, memory `sin_control` (listing `sin_permiso`, A=0 and B=0 after 6 polls), and both session indexes `ok` with B=2 |
| Step 12 · Provisioner | `memory_autoembed_index` was removed. Both session indexes were `READY` and queryable, each listed once |
| Cleanup | Removed 27 documents comprising 7 conversations, 14 events, and 6 memories. Final reconciliation returned `limpio` with no locks |

### Verified only with test doubles

- The launcher variant with the documented 10 s wait.
- The guide’s `Confirm-Rf33Paso12*` checks and the `confirmacion-paso12.json` format, both introduced after the test run. Reconstructing the aggregate results above in memory yields `sin_control_corroborado`.
- Rejection of duplicate, missing, or conflicting indexes in the inventory, test harness, and receipt, and independence from row order, covered by `node --test scripts/tests/rf33-laboratorio.test.cjs`.
