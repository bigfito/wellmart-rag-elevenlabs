# Local stabilization of Wellmart ROC v1.0.2

[Español (México)](README.md) · **English (US)**

**December 14, 2026.** Technical baseline for the local installation before the proposed migrations. We tested the code at [`d4242f7`](https://github.com/bigfito/wellmart-roc/commit/d4242f70fb7ba0319953e2a4df62919180404fdd). This release adds the evidence, a reference in the base document, and local Git exclusions. The application artifacts, corpus, tests, scripts, and version-controlled service configuration are identical to those tested.

We established this baseline to compare one database engine at a time, rerun the same questions, and repeat the rollback test. Wave 8 keeps PostgreSQL local. [RF-68](../../matriz-trazabilidad.en.md#rf-68-optional-migration-to-cloud-sql) became optional after stabilization. We created no cloud services during this phase.

## What we ran

| Check | Result | Verification method |
|---|---|---|
| Local corpus | 60 PDFs with no errors | `python -B knowledge-base/verificar_corpus.py` with PDFBox and an independent comparison against the TXT files |
| Repeat load | 87/87 FAQs and 227/227 sections were identical | Second load into the disposable copy after measurements, with the application stopped |
| RF-47 integrity | Data, validators, permissions, and indexes unchanged | [Data checks](datos.en.md) before and after running the verifier |
| Java, RF-45 | 1037/1037 across 86 classes | Surefire reports from the integration profile |
| Local integration, RF-45 | 131/131 across 17 classes | Failsafe against both databases and the vector service in isolation |
| JavaScript | 42/42 | Two Node.js test files |
| Browser | 84/84 with and without JavaScript at 320 and 1440 px | [End-to-end workflows in Chromium](interfaz.en.md) |
| RF-41 | 30/30 in simulation | Live retrieval in all three modes with simulated responses |
| Performance | 270 measurements and 15 SQL plans | [Timings by operation](#local-performance) and PostgreSQL plans |

As in [7A](../pruebas-7a/PLAN.en.md), we excluded a registration method that writes temporary passwords to disk. The integration total covers the selected cases. We created four synthetic demo operators using BCrypt with a cost factor of 12. Browser tests used the actual sign-in form.

## Environment and isolation

- Windows 11, Java 25.0.5.1, Maven Wrapper 3.10.3 in offline mode, Node 24.23.0, and Docker Desktop with Engine 29.10.1 and Compose 5.8.1. The machine had an Intel Core i9-13950HX. Docker Engine reported 32 logical CPUs and 31.19 GiB of memory.
- A copy of the version-controlled tree, a dedicated Compose project named `roc102lab`, and fresh volumes for MongoDB, MongoDB Search, and PostgreSQL. We mounted the configuration files, required scripts, and a copy of the local model as read-only. The operator’s workspace remained separate.
- MongoDB Community Server 9.0.8, mongot 1.79.1, PostgreSQL 18.7, and the date service. We used llama.cpp b13151 with the local `voyage-4-nano` Q8_0 model. The model’s SHA-256 hash was `c6ed6cc898d50ae1a4492809affadc6c0d023f8ac05c07a37abe20c563152560`.
- Application traffic stayed on the loopback interface. Ports were 18081 for Spring Boot, 18082 for vectors, 37017 for MongoDB, 19946 for mongot metrics, and 15432 for PostgreSQL. We used ephemeral lab credentials. The verifier reads a file containing presence markers, and processes receive database credentials through environment variables.
- We reserved `wellmart_prueba` for scripts 03, 06, and 09. RF-47 ran before integration, with no other tests writing concurrently. For the language model provider, we used a placeholder with no authentication value to check for the variable. We did not verify a real key, provider availability, or the cost of live calls.

## Reproducing the run on a disposable copy

Follow the [operations guide](../../operacion-y-decisiones.en.md) and [project setup instructions](../../guia-tecnica.en.md#-getting-started) on a dedicated instance. Confirm the Compose target and mounts before using the scripts. A worktree alone does not isolate data or ports. Capture hashes before RF-47 and again immediately afterward. Stop on any failure. The evaluation commands reuse the tested build.

```powershell
python -B knowledge-base/verificar_corpus.py
node --test src/test/js/actividad-agente.test.js src/test/js/chat.test.js
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1
.\mvnw.cmd -o -B -Pintegracion verify '-Dit.test=*IT,!AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion'
.\mvnw.cmd -o -B -Pevaluacion -DskipTests '-Devaluacion.modo=recuperacion' verify
.\mvnw.cmd -o -B -Pevaluacion -DskipTests '-Devaluacion.modo=simulado' verify
```

Maven offline mode requires cached dependencies. After the test suites finish, use the generated JAR for the workflows and measurements. Run the UI cases before taking measurements and keep other test traffic away from the process.

## Quality and retrieval

We processed all 30 questions without omissions. Of these, 19 have document references that can be scored. Recall@3 requires at least one source from each expected group in the top three results. MRR gives more weight to higher rankings. Results for all three modes match the [final RF-41 results](../../cierre-rf41.en.md#source-retrieval) to four decimal places.

| Mode | Recall@3 | MRR | Questions with expected sources outside the top three |
|---|---:|---:|---|
| Text | 14/19 (73.68%) | 0.5132 | Q08, Q15, Q18, Q23, Q29 |
| Semantic | 17/19 (89.47%) | 0.7412 | Q05, Q06 |
| Hybrid | 19/19 (100.00%) | 0.8026 | None |

The [earlier Claude evaluation](../../cierre-rf41.en.md) remains on record, with 30 of 30 passes under consolidated scoring and 28 under strict scoring. This run did not recertify live model responses. We made no paid requests.

The [MongoDB verifier](../../../knowledge-base/carga/verificar_mongodb.py) uses a separate set of ten searches. It scored 8/10 for text, 10/10 for semantic search, and 9/10 for hybrid search. All mandatory checks passed, including repeatability. The questions and scoring criteria differ from those used for the 19 RF-41 cases. Run the repeatability check only on an isolated disposable database because it reloads the corpus.

## Local performance

We measured 270 HTTP operations in an authenticated session after discarding three warm-up rounds. We rotated the starting search mode each round. Only one request was in flight at a time. Timings include the HTML download and exclude subsequent parsing and rendering. Customer identification includes the redirect to the conversation.

| Operation | Samples | P50 (ms) | P95 (ms) | Maximum (ms) |
|---|---:|---:|---:|---:|
| Customer identification | 30 | 8.80 | 10.99 | 11.28 |
| Order list | 30 | 6.87 | 8.11 | 8.75 |
| Order details | 30 | 10.78 | 12.37 | 12.99 |
| FAQs · text | 30 | 13.99 | 16.61 | 21.01 |
| FAQs · semantic | 30 | 35.64 | 40.50 | 46.95 |
| FAQs · hybrid | 30 | 40.03 | 48.05 | 50.22 |
| Policies · text | 30 | 17.69 | 22.25 | 43.85 |
| Policies · semantic | 30 | 46.05 | 60.07 | 61.07 |
| Policies · hybrid | 30 | 62.08 | 71.87 | 77.61 |

The reference query was «devoluciones». Each round also identifies synthetic customer 1, retrieves the customer’s orders, and opens the details for WM-0010. We checked the detail view content, search mode, and results. Use the [individual timings](tiempos.csv) to recalculate percentiles. P50 and P95 use ranks rounded up to the next integer. The [15 SQL plans](planes.json) retain operations and technical names and omit predicates and customer values. We collected them from [04-consultas-copiloto.sql](../../../data-models/postgresql-model/04-consultas-copiloto.sql) using EXPLAIN with costs disabled, without executing the queries, in a read transaction under the copilot role.

Timings vary with cache state, hardware, and load. To compare a pilot, remeasure the baseline during the same window, preserve the order and sample size, and publish differences by operation. Check quality and permissions as well. The 95th percentile for 30 samples is the 29th value in ascending order. It carries no contractual guarantee.

## Limitations and cleanup

We tested authentication, queries, navigation, and clearing the customer selection. We did not conduct a live conversation with Claude. Controller tests and simulation cover the conversation turn without verifying the external provider. The HTTP sample uses sequential requests after warm-up and a single search term. It is insufficient to estimate capacity under concurrent load.

We removed the disposable environment after the run. The regular lab remains shut down. This preparation neither authorizes spending nor activates the [Atlas](../../rf-64-mongodb-atlas.en.md) pilot.
