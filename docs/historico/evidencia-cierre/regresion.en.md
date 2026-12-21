# Historical sources and consolidated regression results for candidate C

[Español (México)](regresion.md) · **English (US)**

This document covers the sources of historical figures, the controlled reproduction of the 133/132 discrepancy, and the runs on snapshot C separately. Consolidating the results involved no test suites, Maven, Docker, applications, databases, or external services. The runs described here took place earlier on disposable copies. This review verifies their aggregate results, fingerprints, units, and limitations.

## Executive summary

- **C has no commit of its own.** Its SHA-256 inventory `04b4d27f153547a9565e7a8b2407fb92a4b6af7a3b66e41280815f9cb9d56166` contains 977 entries based on `4d1aea6a6d31706a6ebd6b1ef7e8d6f221d529c1`. The results apply only to the snapshot identified by that inventory. They cannot be attributed to the base HEAD, a validation branch, or any other commit.
- Verified results for C-completa cover **98 classes and 1 177 Surefire tests** and **18 classes and 133 Failsafe tests**, all with 0 failures, 0 errors, and 0 skipped tests. The first C attempt had one integration failure because four synthetic sample operators were missing. The record retains that failure separately from the successful rerun.
- The current comparison reproduces **133 tests with the full profile and 132 with the documented exclusion of one method**. The IDs of the tests that ran confirm how selection works. They cannot establish which SHA or arguments produced the original historical figures.
- Historical attempt `d06d5a7-intento1-B` retains a **false positive triggered by the substring 401**. A full rerun passed with the test and safeguards unchanged. The subsequent IT-401 fix was a separate task, excluded from these totals. It requires revalidation if the test changes.
- The verified total across test engines is **1 177 + 133 + 149 + 170 + 11 + 107 = 1 747**. It excludes duplicate checks, reruns, PowerShell checks, documentation artifacts, startup checks, and Actions.
- The v1.2.0 section of the README reports a run on `9015e5f7c7e62ed6658eff4b593d66505c0a482b`. The `v1.2.0` tag points to `59b392f7424ec10163607f5b6fafeb5b3a0955ba`. These references are distinct and must remain separate.

The supporting tables cover [normalized sources](regresion/fuentes.csv), the [historical integration test inventory](regresion/integracion-por-clase.csv), the [24-key manifest for C](regresion/manifiesto-c.csv), [Failsafe by class and run](regresion/failsafe-por-clase.csv), [baseline Surefire results for C by class](regresion/surefire-c-base-por-clase.csv), and [Surefire results for C-completa by class](regresion/surefire-c-completa-por-clase.csv).

## 1. Attribution rules

| Field | Meaning | What the field alone cannot establish |
|---|---|---|
| Reported test revision | SHA a source explicitly assigns to the copy used for the run | Whether an original report confirms it |
| Recording commit | Git change that introduced or published the figure | Whether the suite ran on that commit |
| Tag | Release reference and the commit it points to | Whether the tests ran against the tagged content |
| Static inventory | Classes, methods, or cases identifiable from source code and configuration | Whether the runner discovered and executed those cases and whether they passed |
| C inventory | Fingerprint and entries for a snapshot verified before and after measurement | Whether it has its own commit or another snapshot would yield the same results |

“High confidence” in a documented attribution means the source and commit are identifiable. Independent verification of the run requires additional evidence. This document explicitly flags missing original reports.

## 2. Sources of historical figures

### 2.1 B5 partial regression and local integration tests

The [B5 log](../../../migration/SUBFASE-B-PLAN.en.md#activity-log) and its change history identify four milestones.

1. `1a2a937ba42cfc18b902ddf565a116b3363f65b5` recorded the close of B4 at 00:29:52 -06:00 on December 15, 2026. B4 already reported 1 128 tests with `mvnw test`.
2. At 00:34:39, `d06d5a71d07a32a97a9d75a41014e2ee936aadf8` published the partial B5 regression results of 1 128 Java, 66 Node, and 118 Python tests. The original text cited the `atlas-embeddings` branch and reference `63c11e8d3f300d3319b71e1f51efb1dc7bebe1f7` (`63c11e8`).
3. At 00:48:00, `ca98adf31381bf855baa60cbee771ba36acef3ed` published the local integration results for `mvnw verify -Pintegracion`, with 1 128 unit tests and 133/133 integration tests across 18 classes.
4. At 01:19:12, `91b61cf40fff9d8c4c834d39b82794313c7bbb66` replaced that reference with `1a2a937` in the text. This documentation correction changes the published context but cannot establish which revision ran.

The recorded sequence is therefore **original reference `63c11e8` → corrected reference `1a2a937` in `91b61cf`**. Neither reference is verified as the SHA of the 133-test run. That field must also exclude `ca98adf`. The recorded test revision for B5-integración is `DESCONOCIDA`. The integration change only added documentation to the plan.

The original record provides insufficient detail on skipped tests, cancellations, actual exclusions, versions, and exit codes for those runs. A total reported as having “no failures” does not establish that every count was zero.

### 2.2 Reported v1.2.0 run, publication, and tag

The [v1.2.0 table](../../guia-tecnica.en.md#stable-release-v120) reports that the regression suite ran again on December 15, 2026, on an isolated copy of `9015e5f7c7e62ed6658eff4b593d66505c0a482b` in a local lab with MongoDB Community, PostgreSQL, and local vectors.

| Suite | Reported result | Reported scope |
|---|---:|---|
| Surefire | 1 128/1 128 | 94 classes |
| Failsafe | 132/132 | 18 classes |
| Node | 67/67 | 29 activity + 13 chat + 8 knowledge + 9 memory + 8 data loading |
| Python | 118/118 | 107 migration + 11 data loading |

Commit `9015e5f` at 01:39:05 -06:00 changed only `PerfilesMongoTests.java`, a unit/web test. Commit `59b392f` at 02:05:57 published the table and is the target of the `v1.2.0` tag. Neither `pom.xml` nor `src/test` changed between the two commits. The publication commit changed documentation, a DOCX file, and `scripts/iniciar-atlas.ps1`.

The identical sources narrow the range of possible content differences. They cannot establish `59b392f` as the revision tested or confirm the totals without the original reports. The record attributes **the reported run to `9015e5f` and publication and tagging to `59b392f`**.

Audit finding H-106 had already noted that the figures 132, 67, and 118 appear only in the README, that B5 recorded 133, and that the integration result could not be confirmed. See [DOCUMENTATION_FINDINGS.md](../auditoria-documental/v1.2.0/DOCUMENTATION_FINDINGS.md#h-106--regresión-de-la-versión-estable-sin-evidencia-versionada) (Spanish). The [overall assessment](../auditoria-documental/v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#6-evaluación-global) (Spanish) left the accuracy of 132 unresolved.

### 2.3 Java test count from 1 128 in 94 classes to 1 153 in 96

Check V6 in the [v1.2.0 audit](../auditoria-documental/v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#16-resultados-de-validación) (Spanish) attributes 1 153/1 153 tests in 96 classes to an isolated copy **with the contents of `b725325`**. That attribution does not apply to the v1.2.0 tag. The same section notes that the check did not run again after the documentation fixes.

| Commit | Test changes | Cases added | Classes added |
|---|---|---:|---:|
| `534e1cbdf7cb467403dca116f89e19f8f95a7b24` | `EvaluacionSpringConfigTests` went from 1 to 11 cases. The new `MemoriasEvaluacionTests` added 4 cases | 14 | 1 |
| `b725325911313528e0a9e7d35a4a1d432b96a13f` | New `ChatModelMedidorTests` with 6 cases, `EvaluadorRespuestaTests` +2, `InformeEvaluacionTests` +1, `RejuzgarEvaluacionTests` +2 | 11 | 1 |
| **Total** | **1 128 + 14 + 11 = 1 153; 94 + 1 + 1 = 96** | **25** | **2** |

In `EvaluacionSpringConfigTests`, one new method takes five parameter values. Another method in `MemoriasEvaluacionTests` takes two. This explains why the method count differs from the number of cases executed. The **1 177 tests and 98 classes in C** come from a later measurement on a different snapshot. They cannot be extrapolated from the 1 153 tests.

### 2.4 Node test count from 66 to 67

Commit `8dc825cdbbb0ee18be2bcc4a5286c77e76ed421b` updated `data-models/mongodb-model/tests/memoria.test.cjs` by adding the test case `Un valor por omisión que Atlas agrega a la definición no reenvía el índice`. This accounts for the one-case difference between B5 and B6/v1.2.0 (**66 + 1 = 67**).

The README breaks down the 67 tests into 29 for activity, 13 for chat, 8 for knowledge, 9 for memory, and 8 for data loading. These are reported run results. This review did not repeat the count. Counting literal `test(` calls cannot establish those results because generated tests and subtests prevent a one-to-one mapping between calls in the source and cases in the test runner.

### 2.5 Python tests for migration (107) and data loading (11)

Analysis of the Python abstract syntax tree (AST) counted test methods without running or importing the modules.

| Family | Scope | `test*` methods |
|---|---|---:|
| Migration | 11 files under `migration/tests` | 107 |
| Data loading | `knowledge-base/carga/tests/test_carga.py` | 11 |
| **Total** | **12 files** | **118** |

The inventory was identical across `1a2a937`, `9015e5f`, `59b392f`, and `b725325`. It matches the 107 + 11 documented for B5 and v1.2.0. This agreement supports the static breakdown but cannot independently confirm that all 118 historical tests passed. A new measurement on C covered **107 migration tests and 11 data loading tests**, with exit code 0 for both families.

## 3. Integration test discrepancy of 133 → 132

### 3.1 Historical inventory comparison

The comparison of `1a2a937`, `9015e5f`, `59b392f`, `b725325`, and `4d1aea6` read Git objects directly, without switching branches or checking out another revision.

- All five revisions contain the same 18 `*IT.java` classes.
- They contain 77 `@Test` annotations with identical names and distribution across classes.
- Between `1a2a937` and `9015e5f`, the only change under `src/test` was to `PerfilesMongoTests.java`, which is outside the integration test suite.
- `pom.xml` and the integration classes remained identical between those two references. The known difference lies in the test selection specified by the documented command.
- None of the 18 classes contained `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, conditions, or assumptions. The synthetic data defined in those sources also remained unchanged. External differences that went unrecorded are still possible.
- `MongoSessionRepositoryContractIT` extends `org.springframework.ai.test.session.AbstractSessionRepositoryContractTests` from `spring-ai-test` 2.1.0. The inherited cases are absent from the local sources and therefore excluded from the 77 methods.

See [integracion-por-clase.csv](regresion/integracion-por-clase.csv) for the historical breakdown. The 77 methods form a source inventory and do **not** predict the number of tests that will run. Current runs record 57 cases for that class, one local and 56 inherited cases discovered by the runner. This count applies only to the current runs. The original reports are missing.

### 3.2 Documented and reproduced test selections

| Selection | Command used to reproduce it | Effect |
|---|---|---|
| A · Full profile | `mvnw.cmd -o -B verify -Pintegracion -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF` | Includes all 18 classes and the operator registration method |
| B · Restricted selection | Command A plus `-Dit.test=*IT,!AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion` | Excludes exactly one method |

Public sources distinguish the full B5 profile from the 132-test selection linked from v1.2.0. The [v1.0.2 protocol](../estabilizacion-v1.0.2/README.en.md#reproducing-the-run-on-a-disposable-copy) and the [7A plan](../pruebas-7a/PLAN.en.md#coordinator-commands) document the filter. The `it.test` setting excludes the method from Failsafe. Surefire is unaffected.

Only the following method differs between the selections.

`cloud.bigfito.rag.AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion`

The SHA-256 digest of the full set of test IDs is `61b8e6fdce538c09a2f2cc5267c260f450a4a029836c3cef681f3ae4a7a470bb`. The restricted set has digest `53579b068d3ce9937295d28b5797c3d7a5f21263377466784cf1a69192a77894`. Both A runs share the same 133 IDs. Both successful B runs share the same 132.

### 3.3 Five recorded runs

The times below cover the Maven process only, excluding lab setup and cleanup. Each run used dedicated resources that were removed afterward.

| Run | Maven start and end | Surefire classes / tests / F-E-O (failures-errors-skipped) | Failsafe classes / tests / F-E-O (failures-errors-skipped) | Duration / exit code | Output SHA-256 | Run record SHA-256 |
|---|---|---|---|---:|---|---|
| `d06d5a7-A` | 20:58:08.866 → 21:01:34.458 | 94 / 1 128 / 0-0-0 | 18 / 133 / 0-0-0 | 205 591 ms / 0 | `68d6fb6aee3c88155fbdd897fdf25ea8e790e88a0f652d9b645dc02ea42c5a69` | `eceb4a153d7fcd4357533d853ca061511ad65e45c8ed3609e660d7206163ccfa` |
| `9015e5f-B` | 21:04:25.811 → 21:07:34.505 | 94 / 1 128 / 0-0-0 | 18 / 132 / 0-0-0 | 188 694 ms / 0 | `1270d89926a1994efe5f0924a140575072790e5d5adadd5ab6cecdde3979d2bb` | `0c4ceaa698beaecac1300286a29ea7dda94a652617075493628a58d52f52c5ba` |
| `d06d5a7-intento1-B` | 21:10:23.591 → 21:13:32.746 | 94 / 1 128 / 0-0-0 | 18 / 132 / **1-0-0** | 189 154 ms / **1** | `3ef42df278c608b8f90ed799e8abaf8172afee44e3ac7589cbd691909898ba6b` | `1774d8080a48f562843169ba389b669ba71e2e8554738e431d6464522d6ede28` |
| `9015e5f-A` | 21:17:04.065 → 21:20:34.692 | 94 / 1 128 / 0-0-0 | 18 / 133 / 0-0-0 | 210 627 ms / 0 | `168f54f403d56c37df72617364313bf7993bad60fcef9f40f5e389dab4ce0228` | `3dad20a79728185a41d2b3f049c452dc437a14a5e2ef683825f51a653e5f33fd` |
| `d06d5a7-B` · rerun | 21:23:35.717 → 21:26:45.168 | 94 / 1 128 / 0-0-0 | 18 / 132 / 0-0-0 | 189 451 ms / 0 | `6c7513d3603f2d8eb576acc80fbb9d8ad78b62eedfa76fc35abb0ef40fd73a03` | `39019af57514eacc986607de9b0142e31b59d6ceb315274edb2953c72f34d13f` |

The content manifests were `c7b8aa279b5f3c17f2958429e9b4caac9107aef1cc90fcb653f493dcd5377ba8` with 936 entries for `d06d5a7` and `99741d264c2d7ed43753114081a80a775e21d248fca22b57a1a5ab75d7f22593` with 938 entries for `9015e5f`. The `d06d5a7-B` rerun kept the content, selection, and safeguards unchanged.

### 3.4 Results by class

Each cell shows **tests / failures / errors / skipped**. See [failsafe-por-clase.csv](regresion/failsafe-por-clase.csv) for fingerprints of the aggregate reports by class and run.

| Class | d06d5a7-A | 9015e5f-A | d06d5a7-B rerun | 9015e5f-B | d06d5a7-intento1-B | C-inicial | C-completa |
|---|---:|---:|---:|---:|---:|---:|---:|
| `AccesoIntegracionIT` | 2/0/0/0 | 2/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | **2/1/0/0** | 2/0/0/0 |
| `CatalogoFaqIT` | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 |
| `CatalogoRf35IT` | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 |
| `ClientesPedidosIntegracionIT` | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 |
| `DestinosEscalamientoIT` | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 |
| `EvaluacionCorpusIT` | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 |
| `Fase1IntegracionIT` | 9/0/0/0 | 9/0/0/0 | 9/0/0/0 | 9/0/0/0 | **9/1/0/0** | 9/0/0/0 | 9/0/0/0 |
| `FiltroPrivacidadCorpusIT` | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 |
| `FuentesIntegracionIT` | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 |
| `HistorialIntegracionIT` | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 |
| `MemoriaClienteIntegracionIT` | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 |
| `MemoriaClienteMedicionIT` | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 |
| `MemoriaIntegracionIT` | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 |
| `RecuperacionCatalogoIT` | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 |
| `ReglasPedidosRf45IT` | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 |
| `MongoSessionRepositoryContractIT` | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 |
| `MemoriaClienteRepositoryIT` | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 |
| `SeguridadRf09IT` | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 |
| **Total** | **133/0/0/0** | **133/0/0/0** | **132/0/0/0** | **132/0/0/0** | **132/1/0/0** | **133/1/0/0** | **133/0/0/0** |

### 3.5 The 401 false positive and subsequent fix

The failure in `d06d5a7-intento1-B` occurred in `Fase1IntegracionIT#busquedaYPantallaSiguenFuncionandoCuandoClaudeFallaONoResponde`. The sanitized aggregate record shows four occurrences of “401”, all within the same conversation UUID, and zero occurrences outside the UUID. The user-friendly message was present and the simulated header was absent. The aggregate report fingerprint is `2a29734995100d41b5b4559413b14ac845a13821c1298b02fdca1ae2cb246896`.

The record retains this failure. A subsequent rerun of the entire selection with the test and safeguards unchanged passed 132/132. **IT-401** identifies a later fix made as a separate task. It was outside these five runs, does not explain the initial failure on C, and leaves the consolidated totals unchanged. Any change to that test requires separate revalidation of the fix.

### 3.6 Conclusion and limits of the historical evidence

The reproduction confirms how the current selection works. A runs 133 distinct tests and B runs 132. The operator registration method accounts for the entire difference. The result also holds across both revisions tested.

The original cause remains unknown. The actual SHA and arguments used for B5 integration remain unverified. The review also failed to recover the original reports linking the published figures to a specific invocation. Keep the roles of the four commits distinct. The historical record and context come from `d06d5a7`, the B5 account was published in `ca98adf`, the reported v1.2.0 run used `9015e5f`, and the actual publication and tag point to `59b392f`. The reproduction leaves that history intact and cannot rule out other causes in the original runs.

## 4. Identity, environment, and isolation of C

### 4.1 Snapshot measured

Inventory `04b4d27f153547a9565e7a8b2407fb92a4b6af7a3b66e41280815f9cb9d56166` identifies C and contains 977 entries based on `4d1aea6a6d31706a6ebd6b1ef7e8d6f221d529c1`. The copies were verified before and after measurement. Cleaning the data directories removed four empty placeholders from the integration copies, leaving 973/977 entries. This cleanup does not make the base revision the one tested.

### 4.2 Observed versions

| Component | Version |
|---|---|
| Operating system | Windows 10.0.26300 |
| Java | 25.0.5.1, 2026-11-17 LTS |
| Maven | 3.10.3 |
| Node | v24.23.0 |
| Python, including the isolated migration environment | 3.13.14 |
| PowerShell | 5.1.26100.10248 |
| Python packages | `dnspython==2.9.2`, `pymongo==4.20.3` |

“Node-Linux” and “Node-Windows” identify file selections. Both ran locally on Windows. The Python migration tests used the isolated interpreter specified by `PYTHON_MIGRACION`.

### 4.3 Resources and cleanup

Reconciliation covered nine dedicated environments with no overlap in time. These included an initial setup discarded before data loading, two attempts on C, five historical runs, and one local startup check. The final inventory shows zero remaining containers, volumes, and networks in each environment. Operational names, ports, locations, and identifiers are withheld.

## 5. Runs on C

### 5.1 Suites run without the application’s external services

| Run | Command | Result | Duration | Exit code | Output SHA-256 |
|---|---|---|---:|---:|---|
| Baseline Surefire | `node scripts/ci/exigir-surefire.mjs -- mvnw.cmd -o -B verify` | 98 classes, 1 177 tests, 0 failures, 0 errors, 0 skipped | 92 301 ms | 0 | `bbc2102e1042ee815b3efc20ce040fc9809d6d1efe0139d8fde3fd025fd6256d` |
| Node Linux selection on a Windows host | `node scripts/ci/ejecutar-node.mjs --plataforma linux` | 11 files, 149 cases | 18 417 ms | 0 | `0ca0695a64321df40801ccf66a16ea2d276696819502320549f5b23f04cca41c` |
| Node Windows selection | `node scripts/ci/ejecutar-node.mjs --plataforma windows` | 2 files, 170 cases | 187 876 ms | 0 | `ce3e78f7771f23638facfa40cd859e2c357f09e08e24f051dba07c638a6c5e56` |
| PowerShell contracts run via the selector | `powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File scripts/ci/contratos.ps1` | 2 verified contracts, 100 + 33 = 133 checks | 8 547 ms for the group | 0 | `373e692a61fbccf5874072a1fce1a2f4029376c5c563e6be6364c2b90439ddf3` |
| Links | `node scripts/ci/verificar-enlaces.mjs` | 80 documents, 1 810 links, 7 images, 224 anchors | 1 171 ms | 0 | `35d814ef5c2dafe557fc41f8869abba5ccba818d091578f7cacb2f44fc9a6920` |
| Python data loading | `node scripts/ci/ejecutar-python.mjs corpus` | 11 tests | 634 ms | 0 | `292e619afb99afc3e66bc51548c81785099d7f9541f4486dedc943995485b31d` |
| Python migration | `node scripts/ci/ejecutar-python.mjs migracion PYTHON_MIGRACION` | 107 tests | 10 028 ms | 0 | `a3b94fc1ed73142573e5f9b9081354166d3309307a8a9d73e896701dee58b36b` |

Several of the seven runs started in parallel, so adding their durations would misrepresent elapsed time. The 133 PowerShell checks and documentation items count toward neither Failsafe nor Node.

Both PowerShell contracts ran locally with test doubles and no application services. The selector verified that they ran and checked their counts of 100 deletion checks and 33 RF-33 checks. It did not verify a lab target. The 8 547 ms duration applies to the group as a whole and cannot be allocated to individual files.

### 5.2 Supplemental Node recount by file

A supplemental check on Windows measured each file with `node scripts/ci/ejecutar-node.mjs --un-archivo <ruta>`. All files recorded exit code 0, 0 failures, and 0 skipped tests. Errors and cancellations were never reported separately, so they remain `NO_INFORMADO` and cannot be treated as zero. These runs break down the selections and **do not count again** toward the total for C.

| Key | File | Cases | Duration | File SHA-256 | Individual output SHA-256 |
|---|---|---:|---:|---|---|
| `NODE-ACTIVIDAD` | `src/test/js/actividad-agente.test.js` | 29 | 203 ms | `2007e6a9b5f65dd8d2ef5ef2dc1c6f40ab6a488f050bbf4db5b0a4a3071ab727` | `542803231796db9ba5a7d21489267a6e37b70dbef44240f0bf9c8c5a97b16feb` |
| `NODE-CHAT` | `src/test/js/chat.test.js` | 13 | 149 ms | `d5111a8a2078bc540db18740bce73ddab886db6d97d84627c450c959807f2793` | `52c897232a282dc6624917fe2281f3c02c399e91e1f80d8d9788b4b93ae20146` |
| `NODE-CONOCIMIENTO` | `data-models/mongodb-model/tests/conocimiento.test.cjs` | 8 | 161 ms | `77162c65459716eaa6e9636b09edb6d186b8e7e1d93a0f71f2031a7ec72fcdb5` | `38c1fe71e0f49eb93bd99e85dd2d5955ffc69f8bd929e10c7bb4cf0de9ef21ad` |
| `NODE-MEMORIA` | `data-models/mongodb-model/tests/memoria.test.cjs` | 9 | 151 ms | `a99733fc1d9a990244ba32524ed52f38d249e7724fafb33c74d9bb58cee6b6e0` | `8d637d7a35c8e1805318c5ec588c58bddcac6a3b189d84557d283ced0ede6109` |
| `NODE-CARGA` | `knowledge-base/carga/tests/carga.test.js` | 8 | 129 ms | `882fec60685cb10cd1aea7dd8ae585d1b446c9edd9b519c1a15268a873f1f324` | `43ed68aa72feebf24b641679c6bebb4de607b864555741a06e174f9ddb5d901a` |
| `NODE-RF33` | `data-models/mongodb-model/tests/rf33.test.cjs` | 40 | 345 ms | `c3acd41b87d9b7c5fdf74acf85c6ba5844e00d7d1055dc8243221e14f71cfd69` | `82d9429fe6708749197b6fe1c4e0f9941b0e9fcdb69bc645541237a68df2d66d` |
| `NODE-CI-EJECUTAR-NODE` | `scripts/ci/ejecutar-node.test.mjs` | 13 | 4 755 ms | `236a9fe69fd750d600c217a69235e86ecbfd805de677d9e87570f2d47409ea6c` | `91d0e326aa904f4926316ffe661aa953953714ae5048eba66c4092a2b13332e3` |
| `NODE-CI-EJECUTAR-PYTHON` | `scripts/ci/ejecutar-python.test.mjs` | 4 | 120 ms | `186f3b0a8619bb9c86f84b7e9c30fc15b28df800e81d6ba7e627555ae82e7856` | `81f179c368201f4be75d7813e312304d113c7dbd0bf120fdb4abd3aae27dbdb9` |
| `NODE-CI-EXIGIR-SUREFIRE` | `scripts/ci/exigir-surefire.test.mjs` | 9 | 1 858 ms | `5ccfd2979fe810586c01a8d8a10bb36dacf6faa358925cceb7a6dcc95e758cd3` | `03c8f6b4bac5cac8f89071f1c8d24e84a9b378af1c2df4f7e0e10168049bd9d9` |
| `NODE-CI-RESUMEN` | `scripts/ci/resumen.test.mjs` | 4 | 841 ms | `393a3dd92754e76041ba7578a687cffbf96efac90e6cb86572d5f339cbac763b` | `dafcebee4acd473f50bfe74663f9a1a3fb035aa174624083f3711c2cb76ee27f` |
| `NODE-CI-VERIFICAR-ENLACES` | `scripts/ci/verificar-enlaces.test.mjs` | 12 | 3 391 ms | `b7b0424e93cbaa2dce2115314a698018e150c71245df51518f08cb1ee3fee361` | `812e9cd5446f61d460d1cc0bf2ac413df27bca1d08b7535be3ef1ba28342ae62` |
| `NODE-CI-CONTRATOS` | `scripts/ci/contratos.test.mjs` | 20 | 119 247 ms | `7220c168ba1916f2b46a09e5571a9a78ea766a90ef1bf0f522faaf4e44b2d625` | `e7ca0da2f67a659d2712db6c3bf8cc13926d7480ab3239ab64c328950e3118a3` |
| `NODE-RF33-LABORATORIO` | `scripts/tests/rf33-laboratorio.test.cjs` | 150 | 102 686 ms | `9fd8182fe092688889e5cc847023daec862cf39a1fc3a4f78a23cb34681961aa` | `03de2375b1e12a08fd222378d1eb5d72475cca46800816977ff8850058e58571` |
| **Linux selection** | **11 files** | **149** | **18 417 ms for the selection** | — | `0ca0695a64321df40801ccf66a16ea2d276696819502320549f5b23f04cca41c` |
| **Windows selection** | **2 files** | **170** | **187 876 ms for the selection** | — | `ce3e78f7771f23638facfa40cd859e2c357f09e08e24f051dba07c638a6c5e56` |

Individual durations cannot replace the durations measured for the grouped selections. The 20 cases in `contratos.test.mjs` are distinct from the 133 PowerShell checks that the file helps orchestrate.

### 5.3 Two Maven attempts on C

Both attempts used the full profile, disposable copies, synthetic data, and the command `mvnw.cmd -o -B verify -Pintegracion`. The timings cover Maven only. Setup and cleanup had separate time windows.

| Attempt | Maven start and end | Duration / exit code | Surefire | Failsafe | Cause and recovery | Fingerprints |
|---|---|---:|---|---|---|---|
| **C-inicial** | 20:44:20.665 → 20:47:46.588 | 205 923 ms / **1** | 98 classes, 1 177 tests, 0/0/0 | 18 classes, 133 tests, **1 failure**, 0 errors, 0 skipped | Four synthetic sample operators were missing. `AccesoIntegracionIT` recorded 2 tests and 1 failure. Overall, 23/24 steps succeeded. The environment was removed. | Output `d8c5b0313ee57902508351a2e731fb1b2a79a46ab968942b6573dc2144982bf8`, run record `12f7117d04094e42943ca690f4c7f4b9b87eb177e84b0e177a48485dce2bde15` |
| **C-completa** | 20:51:09.762 → 20:54:51.010 | 221 248 ms / 0 | 98 classes, 1 177 tests, 0/0/0 | 18 classes, 133 tests, 0/0/0 | A fresh environment was preloaded with four inactive synthetic identities. The registration test uses its own identities. All 25/25 steps succeeded. The environment was removed. | Output `e2c5f09bc8a87fc084754ad439f397933b6e138cfb98a3726b99f25fb8b00033`, run record `3203e0738ff184641c20e2da8f57e59eb0121d50bdf1eddce2efec126ddbc470` |

An earlier infrastructure setup failed to publish its ports and was discarded before data loading. It counts as neither a third Maven attempt nor the C-inicial failure. Recovery on C left the tests and safeguards unchanged and was unrelated to the 401 false positive in the historical comparison.

### 5.4 Change to the Node Windows selection

Only `scripts/ci/contratos.test.mjs` changed since the previous preparatory run, from `fbd077e3314b1b1050f96236dae4374dc66a21a2db4e979008a9a28af95d829f` to `7220c168ba1916f2b46a09e5571a9a78ea766a90ef1bf0f522faaf4e44b2d625`. The fingerprints for the other 14 paths in the inventory stayed the same.

The Windows selection grew from 119 cases in the first run to 165 in the second and **170 in C**. C has 20 known cases in `contratos.test.mjs` and 150 in `rf33-laboratorio.test.cjs`. The previous run lacked enough detail to allocate the differences retrospectively. No share of the increase can therefore be attributed to a file without further evidence.

### 5.5 RF-45, profiles, environment, and startup

- **RF-45** — `ReglasPedidosRf45IT` passed 2/2 tests in C-completa, covering 50 rules. Those two tests already count toward the 133 Failsafe tests and are counted only once.
- **Checks within Surefire** — `WellmartRagApplicationTests` 1/1, `PerfilesMongoTests` 11/11, and `ValidacionAtlasTests` 17/17 are part of the 1 177 tests. Their names alone cannot establish that the application started with Atlas or made an external connection.
- **Environment verification** — All 15 stages succeeded, including setup, in 97 363 ms with exit code 0 and fingerprint `b421e05c1909e355e9ee88410d082add0711b102fe263fbc4235ae8a61cbe416`. The 15 stages do not count as individual tests.
- **Local startup** — The JAR with SHA-256 `d1db855cb63f259823efd3d8af6aa23eeba415259ab208c441d8e44eaf0933ec` ran with the `local` profile and listened on the loopback interface. Checks covered Spring startup, the operator form, `/login` returning HTTP 200, and `/` → `/login` returning HTTP 302. The check sent no credentials, made no chat requests, and did not connect to Atlas.

  The command below reproduces the actual invocation with placeholders for the operational ports.

  ```text
  java -jar wellmart-rag-0.0.1-SNAPSHOT.jar --spring.profiles.active=local --server.address=127.0.0.1 --server.port=<puerto-local> --spring.ai.anthropic.base-url=http://127.0.0.1:<puerto-aislamiento-proveedor> --logging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF
  ```

- The 166 475 ms Java time window includes observation and cleanup. It cannot be used as a measure of startup latency. The process was stopped and zero resources remained. The output fingerprint was `1b1ea28fc12244a3e3444e9527bddf8129e1f368bc1b8fa9fcb8e7531fdcc265`.

These measurements cannot establish a successful startup on Atlas, an Atlas test run, retrieval measurements, or installation from scratch.

### 5.6 Separate remote validation

The public [continuous integration](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213) run completed with **6/6 successful jobs** on revision `b5b01e749a7517a574f7767229fe81c640d0d164`, branch `codex/validacion-c`. That revision includes a limited CI adjustment and differs from the local C inventory.

The remote run did not include data integration. Its Java, Node, Python, contract, and documentation results provide separate remote validation. They are excluded from local totals and cannot be attributed to the base HEAD.

## 6. Manifest and counting rules to prevent duplication

[manifiesto-c.csv](regresion/manifiesto-c.csv) contains **24 unique composite keys** (`corrida_id`, `suite_id`). It retains the five original Node identifiers, replaces the generic PowerShell contract row with two contract-specific rows, and records the 15 test paths in the C inventory.

### 6.1 Representative total by test engine

| Engine or selection | Count included once |
|---|---:|
| Baseline Surefire | 1 177 tests |
| Failsafe, C-completa | 133 tests |
| Node, Linux selection on a Windows host | 149 cases |
| Node, Windows selection | 170 cases |
| Python data loading | 11 tests |
| Python migration | 107 tests |
| **Verified total across test engines** | **1 747** |

The total combines only compatible units. It excludes 133 PowerShell checks, 80 documents, 1 810 links, seven images, 224 anchors, 15 environment stages, six remote jobs, and the startup criteria.

### 6.2 Checks excluded from the sum

| Check | Relationship to the total |
|---|---|
| Surefire within C-completa | Repeats the same 1 177 baseline Surefire tests as a cross-check with no increase in the total |
| Node recount by file | Breaks down the 149 + 170 cases already counted and adds nothing to the total |
| RF-45 | Functional check covering two tests already included in the 133 Failsafe tests |
| Spring profiles and context | The 1 + 11 + 17 tests already count toward Surefire |
| Historical 133/132 comparison | Five runs on other revisions provide no additional results for C |
| C-inicial | The record preserves this failed attempt. C-completa supersedes it for the final result |
| Startup and environment verification | Criteria and stages do not constitute additional test engine cases |
| Actions | Six remote jobs on a different revision are excluded from the local C total |

## 7. Reusable results by functional area

This is the sole reference table for reuse. Use it only if the target snapshot is still C or the affected results have been explicitly revalidated.

| Functional area | Reusable result | Limits and revalidation |
|---|---|---|
| RF-45 order rules | 2/2 tests in `ReglasPedidosRf45IT` and verification of 50 rules within C-completa | Count the two tests only within Failsafe. Revalidate the rules, synthetic data, and class if the functional scope changes |
| Startup and profiles | Verified local startup, `/login` 200, `/` → `/login` 302, `local` profile, resources removed. Surefire checks covered context 1/1, Mongo profiles 11/11, and Atlas validation 17/17 | Make no claims about live Atlas, chat, installation, or retrieval. Repeat startup and check the profile and target if configuration, packaging, or dependencies change |
| Security and integration | C-completa integration covered 18 classes and 133 tests with 0/0/0, including `SeguridadRf09IT` 7/7 | The aggregate result cannot serve as an independent security audit. Revalidate any rules, data, and classes affected by changes |
| Documentation and remote validation | 80 documents, 1 810 links, seven images, and 224 anchors with exit code 0. Remote CI passed 6/6 as a separate check | Documentation items do not count as tests. Regenerate links if any document or asset changes. Keep remote results separate from local C results |
| Consolidation and closeout | Local total of 1 747 across test engines, a 24-key manifest, and remote validation of 6/6 on `b5b01e749a7517a574f7767229fe81c640d0d164` | Keep local and remote revisions separate. Exclude Actions and C-inicial from the sum. Reconcile all figures again if C or the CI definition changes |

If the snapshot changes, record a new inventory ID, compare functional inputs and suite fingerprints, invalidate affected measurements and any that depend on them, and rerun the relevant regression tests before reusing the new totals. An unchanged fingerprint for one file cannot guarantee that the aggregate result remains valid.

## 8. Limitations and open items

| Item | Status and limitations |
|---|---|
| Historical cause of 133/132 | The mechanism was reproduced. The original cause remains unproven because the actual SHA, arguments used, and original B5 reports are missing |
| C-inicial | The record retains the failure caused by four missing synthetic operators. It is excluded from both successful runs and the final total |
| IT-401 | A separate, subsequent fix requires revalidation if the test changes and leaves these figures unchanged |
| Atlas, installation, and retrieval | This regression did not exercise those scenarios directly. Test names cannot substitute for those runs |
| Remote validation | Passed on another revision, without data integration. The results are excluded from local C totals |
| Validity and revalidation | Results describe the C snapshot identified in this document. Any functional change requires invalidating and repeating the affected measurements before reuse |

## 9. Consolidation method

The review included static inspection of public documents and sanitized aggregate results, SHA-256 checks of inputs and preserved copies, arithmetic reconciliation, and comparison of class and method IDs. The public per-class Surefire aggregates were copied unchanged. The aggregate table retains the Failsafe fingerprints.

The review required no new scripts or changes to tests, code, data, or configuration. It involved no test runs, applications, services, Docker, Actions, or network access. Content fingerprints and editorial checks allow readers to verify the integrity and preservation of the evidence.
