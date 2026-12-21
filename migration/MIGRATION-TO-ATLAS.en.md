# MongoDB Atlas Evaluation and Migration Plan (RF-64)

[Español (México)](MIGRATION-TO-ATLAS.md) · **English (US)**

**RF-64 · Wave 8 · Mandatory functional requirement · Approved December 14, 2026**

**Implementation status.** In [8C](OLA-8-AVANCE.en.md#8c-loading-and-verifying-data-in-atlas), the team loaded and verified `faq` and `policy` on the M10 cluster using `voyage-4`. Six collections have validators, and seven search indexes are queryable. In [8D](OLA-8-AVANCE.en.md#8d-roles-and-operational-data), the team inventoried the source and verified permissions and Java integration using test accounts. The team removed the accounts after testing. The project owner approved the closure of [8E](8E-EVALUACION.en.md) and [8F](8F-REVERSION.en.md). The team rehearsed [8G preparation](8G-PREPARACION.en.md) on an isolated local replica and tested the [operating procedure](8G-OPERACION.en.md) using two disposable replicas. The [cutover and follow-up evaluation](8H-VERIFICACION.en.md#cutover-results) closed RF-64 on December 14, 2026. Section 1.4 documents an earlier small-scale test on M0.

**Reference documents:**
- [MONGODB-ATLAS.en.md](MONGODB-ATLAS.en.md) — capabilities, limitations, metrics, and official guides for MongoDB Vector Search and Automated Embedding.
- [rf-64-mongodb-atlas.en.md](../docs/rf-64-mongodb-atlas.en.md) and [wellmart-mongodb-rag-v1.docx](../docs/wellmart-mongodb-rag-v1.docx) (Spanish) — definition, acceptance criteria, and dependencies for `RF-64`.
- [MODELO-DATOS-MONGODB.en.md](../data-models/mongodb-model/MODELO-DATOS-MONGODB.en.md) · [modelo-documental.html](../data-models/mongodb-model/modelo-documental.html) (Spanish) — knowledge base (`faq`, `policy`).
- [MODELO-MEMORIA-MONGODB.en.md](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.en.md) · [modelo-memoria.html](../data-models/mongodb-model/modelo-memoria.html) (Spanish) — conversational memory, customer memory, and history (`session`, `session_event`, `customer_memory`).
- [MODELO-OPERADORES-MONGODB.en.md](../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.en.md) — application operators (`usuario`).

---

## Executive Summary

RF-64 moves the **Wellmart ROC** document layer from **MongoDB Community Server 9.0.8 + `mongot` 1.79.1** to **MongoDB Atlas**. The application and PostgreSQL remain local. Verify quality, timing, security, cost, and rollback before cutover.

**Target confirmed on December 14, 2026.** The existing M10 cluster on GCP (`CENTRAL_US`) is dedicated to Wellmart ROC. Both the pilot and post-cutover operations will use `wellmart` directly on that cluster. A read-only inspection found no visible collections in `wellmart`. Before the initial load, recheck the cluster, database, and contents. If any data is present, stop the load and reconcile it with the local source.

The following principles guide the proposal:

1. **Preserve the hybrid relational and document architecture:** Keep **PostgreSQL 18.7** (orders and customers under the read-only `wellmart_copilot` role), the **Spring Boot 4.2 / Spring AI 2.1.0** application, and the local **Docker Compose** environment (`mongod`, `mongot`, `postgres`, `fechas`, `embeddings` with `voyage-4-nano` in `llama.cpp`, `compass`) intact and operational throughout the evaluation for controlled comparisons, demonstrations (`RF-27`, `RF-42`), and immediate rollback.
2. **Run the pilot in two subphases using synthetic data only:**
   - **Subphase A (Knowledge base — `faq` and `policy`):** Enable Atlas **Automated Embedding (`autoEmbed`, `modality: "text"`)** on `content` in `faq` and `policy`. Run full-text search (`$search` with the `lucene.spanish` analyzer), semantic search (`$vectorSearch` with `query.text`), and hybrid search (`$rankFusion`) in Atlas, decoupling this workflow from local vector generation (`RF-34`, `VoyageLocalEmbeddingsService`).
   - **Subphase B (History and memory — `session` and `customer_memory`):** Evaluate `session.metadata.title` (`RF-30`) and `customer_memory.content` (`RF-04`) separately. Audit the privacy and text processing implications and recalibrate the similarity thresholds before enabling `autoEmbed` on these two collections.
3. **Apply explicit exclusions (`RF-64` and `RF-50`):** The scope is **text only** (`modality: "text"`). Images, audio, and video are out of scope. Exclude chat messages (`session_event`), credentials, and `usuario` fields from all search indexing and vectorization.
4. **Rehearse rollback before cutover.** Because `autoEmbed` stores vectors in an internal Atlas-managed collection (`__mdb_internal_search`) outside the application’s BSON documents, the plan defines an explicit procedure for **rehydrating vectors locally**. This procedure brings any changes made in Atlas back to Community Server while satisfying strict `$jsonSchema` validators (`1024` `double` dimensions).

---

The project owner authorized `voyage-4` and confirmed that storage scaling was enabled and compute scaling was disabled. The knowledge base load resumed on M10.

## 1. Local Baseline and Prerequisites

Wave 8 uses the [local v1.0.2 stabilization release](../docs/historico/estabilizacion-v1.0.2/README.en.md) as its technical baseline. The [latest evaluation using the live Claude service](../docs/cierre-rf41.en.md) was part of the `v1.0.1` closeout. Before provisioning resources, preserve the configuration, corpus, and measurements so you can repeat the comparison.

### 1.1 Required Local Baseline Evidence

**Test isolation.** Scripts `03`, `06`, and `09` drop their test database before and after each run. The [environment verification script](../scripts/verificar-entorno.ps1) also runs them. On M10, reserve `wellmart_prueba` for these operations, use an account restricted to that database, and run one test at a time. Preserve `wellmart` in both Atlas and the local environment.

**Corpus protection.** In `atlas_autoembed` mode, [cargar_mongodb.js](../knowledge-base/carga/cargar_mongodb.js) allows the initial load into `wellmart` only if `faq` and `policy` are empty. [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py) requires `--skip-repeat` on that database. For check `j`, use `WELLMART_DB=wellmart_prueba` and an account restricted to that database. If the URI includes a database name, it must match the variable. Repeating the load can remove identifiers missing from the PDFs. Never repeat it on the local source used for day-to-day operations.

| Check | Command / Verification source | Minimum entry criteria |
|---|---|---|
| Complete local environment | [scripts/verificar-entorno.ps1](../scripts/verificar-entorno.ps1) | All 15 checks pass with Docker Compose running. |
| MongoDB smoke tests | `03-prueba-indices.js` (36), `06-prueba-memoria.js` (66), and `09-prueba-operadores.js` (20) | Repeat as the `wellmart_pruebas` user. [Case S05 in 7A](../docs/historico/pruebas-7a/progreso/informe-7A-b5e9204-01.en.md) already confirmed all 66 checks in `06` for RF-09. |
| Corpus load and verification on a disposable copy | `python knowledge-base/carga/verificar_mongodb.py --json-report <ruta>` | Checks `a` through `k` pass: 87 FAQs (85 `activo`, 2 no longer current), 227 sections from 55 policies (215 `active`, 12 no longer current), symmetric `source_refs` ↔ `related_faq_ids` links, 0 noncurrent items returned, 100% repeatability. |
| Automated Maven suite (`RF-45`) | `.\mvnw.cmd -Pintegracion verify` in an isolated environment | 0 errors across all 50 order SQL rules, ≥ 9/10 for semantic and hybrid search, security tests (`RF-07`, `RF-36`, `RF-44`), and failure handling (`RF-49`). |
| Demo walkthrough (`RF-42`) | Full UI flow through `/home`, catalogs (`RF-59`, `RF-61`), and sources (`RF-66`) | Validated with no open issues in the frozen release. |
| Judge-based evaluation (`RF-41`) | 30 questions from [docs/preguntas-de-prueba.en.md](../docs/preguntas-de-prueba.en.md) (`src/test/resources/evaluacion/preguntas.json`) | ≥ 27/30 correct answers, 0 failures in the last 4 critical groups, 0 citations to noncurrent sources. Retain `Recall@3`, `MRR`, per-question latency, and Anthropic cost. |

### 1.2 Current MongoDB Model Inventory (`wellmart`)

> This inventory describes the starting point on Community before RF-64. In Atlas, after [Subphase B](SUBFASE-B-PLAN.en.md#activity-log), `title_embedding` and `memory_embedding` no longer exist, and `session_autoembed_index` and `memory_autoembed_index` replace `session_vector_index` and `memory_vector_index`.

The current document model in [data-models/mongodb-model/](../data-models/mongodb-model) consists of **6 collections**, **14 regular indexes** (4 in `01`, 9 in `04`, and 1 in `08`, excluding automatic `_id` indexes), and **7 search/vector indexes**. All collections use `$jsonSchema` validators in `strict` / `error` mode with `additionalProperties: false` at the root:

| Collection | Source script | Current documents | Current vector field (`double[1024]`) | Regular / TTL indexes | `search` and `vectorSearch` indexes (total: 7) | Critical `$jsonSchema` validator constraints |
|---|---|---|---|---|---|---|
| `faq` | `01-colecciones-e-indices.js` | 87 (85 `activo`, `FAQ-DESC-016` `obsoleto`, `FAQ-FIDE-016` `revisión`) | `faq_embedding` (required) | `faq_estado_categoria`, `faq_fuentes` | `faq_text_index` (`search`, `lucene.spanish`), `faq_vector_index` (`vectorSearch`, `cosine`, filters: `status`, `category`, `product_name`) | Closed root and `metadata`. `oneOf` selects between `scope: "producto"` (requires `product_name`) and `general`/`categoría` (prohibits `product_name`). No empty optional fields or `_class`. |
| `policy` | `01-colecciones-e-indices.js` | 227 from 55 PDFs (215 `active`, 12 in `POL-DEVO-011`, `POL-ENVI-006`, `POL-PROM-006`) | `policy_embedding` (required) | `policy_seccion_unica` (unique `policy_id`+`section_number`), `policy_estado_categoria` | `policy_text_index` (`search`, `lucene.spanish`), `policy_vector_index` (`vectorSearch`, `cosine`, filters: `status`, `category`, `product_category`, `channel`, `purchase_origin`) | Closed root and `metadata`. 15 fixed categories. `version`/`authority_level`/`section_number` must be `int`. Dates use `AAAA-MM-DD`. No `_class`. |
| `session` | `04-memoria-colecciones-e-indices.js` | Varies by conversation | `title_embedding` (optional, written with `metadata.title`) | `session_caducidad` (TTL `expires_at`, 30 days), `session_cliente` (partial), `session_operador` | `session_text_index` (`search`, `lucene.spanish`), `session_vector_index` (`vectorSearch`, `cosine`, filters: `metadata.customer_id`, `expires_at`) | Closed root (`metadata` open for Spring AI technical markers). When present, `customer_id` must be a `long` (64-bit, ≥ 1). `event_version`/`last_seq` must be `long`. |
| `session_event` | `04-memoria-colecciones-e-indices.js` | Varies (append-only log) | None (excluded) | `evento_orden` (unique `session_id`+`seq`), `evento_caducidad` (TTL `expires_at`), `evento_compactacion` (partial `COMPACTION`) | **None** (excluded by `RF-50` and `RF-64`) | Closed root (open `metadata` with a strict schema for `retrieved`, `steps`, `escalation`). `seq` must be a `long` ≥ 1. `expires_at` stays in sync with `session`. |
| `customer_memory` | `04-memoria-colecciones-e-indices.js` | Varies by customer | `memory_embedding` (required) | `memoria_caducidad` (TTL `metadata.expires_at`, 12 months), `memoria_dato_unico` (unique `customer_id`+`key`, partial `fact`), `memoria_cliente` | `memory_vector_index` (`vectorSearch`, `cosine`, filters: `metadata.customer_id`, `metadata.kind`, `metadata.expires_at`) | Closed root and `metadata` (no additional contact fields). `oneOf` selects between `kind: "fact"` (requires `key`) and `summary` (prohibits `key`). `customer_id` must be a `long` ≥ 1. |
| `usuario` | `08-operadores-coleccion-e-indices.js` | Empty after `08`, populated under the `seed` profile | None (excluded) | `usuario_username` (unique `username`) | **None** (excluded) | Closed root. `username` normalized to lowercase. `passwordHash` uses BCrypt with cost 12 (`$2[aby]$12$...` without `{bcrypt}`). No `password` or `_class` field. |

### 1.3 Earlier M0 Assessment Before the Move to M10

On December 14, 2026, the team conducted a read-only inspection using `mongosh` and MongoDB Atlas MCP in a test environment. Identifiers and access details are omitted.

| Observation | Findings in Atlas | Direct implications for RF-64 |
|---|---|---|
| **Test topology** | Three-node replica set in one GCP region. | Supports sessions and multidocument transactions (`agregarEventos`, `eliminarDatosDeCliente`) without `directConnection=true`. |
| **Tier tested** | Free tier (`M0`). | **Blocks Phase 1:** The **`M0` tier supports at most 3 Search/Vector Search indexes**. It cannot accommodate the **7 indexes** in `wellmart` or even the **4** for `faq`+`policy` in Subphase A. Upgrade to at least **`Flex`** (10 indexes) or **`M10`** (recommended), or limit an initial small-scale test to 3 indexes. |
| **Engine version** | MongoDB `8.0.40`. | Differs from local Community Server `9.0.8`. In Phase 1, verify exact compatibility with `autoEmbed`, `scoreDetails: true`, and the `\z` patterns in the `$jsonSchema` validator in `08-operadores-coleccion-e-indices.js` on `8.0.40`. |
| **`$rankFusion` support** | Verified live: engine version `8.0.40` recognizes `$rankFusion` and validates its subpipelines (`$search` / `$vectorSearch`, code `Location9191100`). | Confirms that the provisioned cluster supports native hybrid search syntax (`RF-23`). |
| **WAN latency (`ping` RTT)** | 5 samples from the local environment to `GCP CENTRAL_US`: **min 52 ms, average 66 ms, max 120 ms** (120 ms cold, steady at **52–54 ms** warm). | Feasible for the pilot from `America/Mexico_City`. Supports adjusting `TiemposMongo` in the `atlas` profile (`10s / 5s / 20s`). |
| **Users and network** | Validate the access list and permissions in the private pilot environment. | Reserve the provisioning identity for `01`, `04`, `08`, and `CARGA_MONGODB_URI`. The application must use a least-privilege role. |
| **Tools** | Use a disposable container for `mongosh` when no local installation is available. | Inject the URI from the secrets manager without recording it in files or command arguments. |

### 1.4 Small-Scale Test Results in Atlas (`M0`, `8.0.40`)

On December 14, 2026, the team ran an authorized small-scale test in a temporary database with 5 synthetic FAQs. The test used 2 of the 3 search indexes allowed on `M0`.

- **`$jsonSchema` validators on `8.0.40` (8/8 passed):**
  - The `faq` collection (with no requirement for `faq_embedding`) returned code `121` for an invalid status, an extra `_class` field, an empty optional array `alt_questions: []`, and `scope: "producto"` without `product_name`.
  - The `usuario` collection (using the exact validator from `08-operadores-coleccion-e-indices.js`) accepted a BCrypt hash with cost 12 and returned code `121` for a `username` with a trailing newline (`"ana.operadora\n"`, confirming that the `\z` anchor works on `8.0.40`), a plaintext password, and `_class`.
- **`autoEmbed` (`voyage-4`) and `search` (`lucene.spanish`) indexes:** Time to reach `status: "READY"` and `queryable: true` for the two indexes ranged from **79.23 s to 81.98 s**. The test also confirmed that Atlas creates the internal **`__mdb_internal_search`** database to store managed vectors outside operational documents.
- **Text search (`$search`, `lucene.spanish`):** `"BIENVENIDA"` returned `FAQ-DESC-002` (`score: 0.5604`). `"devoluciones"` returned `FAQ-DEVO-009` (`0.4015`) and `FAQ-DEVO-001` (`0.3843`), excluding `FAQ-DEVO-018` (`obsoleto`).
- **Semantic search (`$vectorSearch` with `query.text` on `path: "content"`):**
  - In-domain paraphrase (*"¿cuántos días me dan para regresar una compra que ya no quiero?"*): **115 ms**, `FAQ-DEVO-001` ranked 1st with **`0.8351`** (`FAQ-DEVO-009` ranked 2nd with `0.7643`).
  - Out-of-domain query (*"¿quién ganó anoche la final del campeonato de fútbol?"*): **123 ms**, top score **`0.5495`** (a gap of **0.2856** compared with `0.007` measured locally using `voyage-4-nano`).
  - Metadata filter (`product_name: "Luna de Azahar"`): returned only `FAQ-PROD-003` (`0.7571`) and 0 noncurrent documents.
- **Hybrid search (`$rankFusion` + `scoreDetails: true`):** **118 ms**. `FAQ-DEVO-009` ranked 1st (`score: 0.03279`, `origen: { semantica: 1, texto: 1 }`, `puntajeSemantico: 0.7998`) and `FAQ-DEVO-001` ranked 2nd (`origen: { semantica: 2, texto: 0 }`, `puntajeSemantico: 0.7179`). This confirms full compatibility of `MongoConocimientoBusquedaRepository.java` and the `RF-08` threshold with `8.0.40` and `autoEmbed`.
- **Critical rate limit finding on `M0` (`FREE`):** In two independent runs, the **4th consecutive vector query** using `autoEmbed` failed with **`code: 8` (`UnknownError`)**: `"PlanExecutor error during aggregation :: caused by :: Embedding provider rate limit exceeded, retry later"`. A single chat turn runs 2 vector searches (`faq` + `policy`), confirming a **second blocker** for the pilot on `M0` in addition to the 3-index limit. The dynamic text update test with repeated polling will therefore run in Phase 2 on `Flex` or `M10`.
- **Cleanup verified.** The team removed the indexes and temporary database after both runs.

---

## 2. Pre-Pilot Evaluation

As specified in [docs/rf-64-mongodb-atlas.en.md](../docs/rf-64-mongodb-atlas.en.md), document and approve the following five areas before purchasing resources or loading documents into the cloud.

### 2.1 Cluster Tier and Critical Index Limit

The current design requires **7 search/vector indexes at the same time** in the `wellmart` database (`4` for knowledge + `3` for history and memory). The smoke test scripts (`03-prueba-indices.js` and `06-prueba-memoria.js`) also create a temporary, disposable `wellmart_prueba` database, adding **4** indexes during `03` or **3** during `06`.

| Atlas cluster tier | Search/Vector index limit | Compatibility with `wellmart` (7 indexes) | Compatibility with `wellmart_prueba` on the same cluster | Verdict for RF-64 |
|---|---|---|---|---|
| **M0 (Free)** | Maximum of **3** indexes total | **Incompatible** (4 indexes short) | Can run only `06-prueba-memoria.js` (3 indexes) in isolation on an empty cluster | **Ruled out** for the `wellmart` pilot environment. Useful only as a separate cluster for small-scale tests. |
| **Flex** | Maximum of **10** indexes total | **Compatible** (7 of 10 in use, 3 available) | **Cannot run concurrently** with `03-prueba-indices.js` (7 + 4 = 11 > 10). Smoke tests require a separate cluster or project. | **Viable low-cost option** for functional validation of Subphases A and B with `wellmart_prueba` isolated on another cluster. |
| **M10+ (Dedicated)** | No hard limit of 3 or 10 (capacity depends on node resources) | **Compatible** (7 indexes + `wellmart_prueba` without conflicts) | **Compatible** on the same cluster (`7 + 4 = 11`) | **Recommended** for measuring realistic latency, assessing `mongot` stability, and testing a potential production configuration. |

> **Capacity decision.** Use the existing M10 cluster. The comparison with M0 and Flex documents the alternatives evaluated.

> **Mandatory requirement for dedicated tiers (`M10` or higher):** Current MongoDB Atlas documentation requires **Storage Auto-Scaling** when using `autoEmbed` on `M10+` clusters. If the disk fills up, Atlas stops automatic embedding generation and sets the indexes to `Stale` until storage becomes available.

### 2.2 Region, Network, and Driver Timeouts (`TiemposMongo`)

1. **Region:** Select an Atlas region with confirmed support for **MongoDB Vector Search + Automated Embedding (`autoEmbed`)** and low latency to `America/Mexico_City` (for example, a central or southern US region on AWS, GCP, or Azure, depending on availability listed in the Atlas portal at the time of the pilot).
2. **Connectivity and encryption:**
   - Use an SRV connection string (`mongodb+srv://.../?retryWrites=true&w=majority&appName=wellmart-rag`) with mandatory TLS.
   - **Remove `directConnection=true`** from the Atlas connection string. This setting appears in the environment template for the single local `rs0` node. On an Atlas-managed replica set, `directConnection=true` prevents primary discovery after a *failover* and breaks multidocument ACID transactions (`agregarEventos` and `eliminarDatosDeCliente`).
   - Restrict the *IP Access List* to the test team’s IP addresses during the pilot. Use a *Private Endpoint* or *VPC Peering* if the application later moves to the cloud.
3. **Driver timeout tuning:** [TiemposMongo.java](../src/main/java/cloud/bigfito/rag/config/TiemposMongo.java) currently uses `seleccion-servidor: 3s`, `conexion: 3s`, and `lectura: 15s` for `localhost`. For Atlas over a WAN with query-time embedding generation (`$vectorSearch` with `query.text`), the recommendation is to configure an `atlas` profile with `seleccion-servidor: 10s`, `conexion: 5s`, and `lectura: 20s`. Preserve local behavior when the `atlas` profile is inactive.

### 2.3 Managed Model Selection (`autoEmbed`) and Vector Space

- **Current local contract (`RF-34`):** `MongoDB/voyage-4-nano-GGUF:Q8_0` on `llama.cpp`, NFC normalization, manual English prefixes (`Represent the document for retrieval: ` and `Represent the query for retrieving supporting documents: `), truncation from `2048` to `1024` dimensions, and L2 renormalization.
- **Atlas `autoEmbed` contract:** Atlas configures `type: "autoEmbed"` with `modality: "text"` on a text field and manages Voyage AI models internally (the `voyage-4` family, including `voyage-4`, `voyage-4-lite`, and `voyage-4-large`). The context window of up to `32,000` tokens accommodates all current FAQs and policy sections. Exceeding it at query time would trigger a `context-limit-exceeded` error.
- **Authorized model.** Use `voyage-4` on the `content` field in `faq` and `policy`. Switching models requires a new decision.
- **Strict consistency rules ([MONGODB-ATLAS.en.md](MONGODB-ATLAS.en.md)):**
  - With `autoEmbed`, Atlas stores generated vectors in its internal managed collection (`__mdb_internal_search`) instead of a `double[1024]` array in the operational document.
  - In `$vectorSearch`, the application sends **only** `query: { text: ... }` to the field indexed with `autoEmbed`. **Never** mix `query.text` and `queryVector` or compare scores or vectors across local `voyage-4-nano` and Atlas `voyage-4`.
  - The thresholds currently set in [application.yml](../src/main/resources/application.yml) (`0.66` for `copiloto.umbral-relevancia`, `0.69` for `historial.puntaje-minimo`, and `0.66` for `memoria-cliente.puntaje-minimo`) are specific to `voyage-4-nano` and require domain-specific calibration. In 8C, the team set a threshold of `0.667` for semantic and hybrid knowledge queries in the `atlas` profile. Since [Subphase B](SUBFASE-B-PLAN.en.md#activity-log), the `atlas` profile has used `voyage-4` with `0.70` for history and `0.68` for customer memory. The `local` profile retains `0.69` and `0.66`.

### 2.4 Text Processing, Privacy, and Collection Classification

The entire pilot will use **synthetic data only** (`RF-64`, `RF-41`). Even so, the design classifies the six collections by sensitivity to determine which fields to send to `autoEmbed`:

| Level | Collections / Fields | Pilot decision | Privacy controls (`RF-20`, `RF-28`, `RF-44`) |
|---|---|---|---|
| **1. Corporate knowledge** | `faq.content`, `policy.content` | **Include in Subphase A (`autoEmbed`)** | No personal data or customer information. Wellmart’s public and operational corpus. |
| **2. Limited operational data** | `customer_memory.content`, `session.metadata.title` | **Evaluate separately in Subphase B** | `customer_memory` already goes through `FiltroPrivacidadMemoria`, explicit operator approval, and a closed validator that excludes contact, health, and payment fields (`RF-28`). `session.metadata.title` takes the first 120 characters of the operator’s first question (`RF-03`). Before enabling `autoEmbed` on `session`, validate the Atlas/Voyage DPA and assess whether to mask reference numbers and possible names before saving the title. |
| **3. Excluded from vectorization** | `session_event.*`, `usuario.*` | **Never create search indexes or vectorize** | `usuario` stores a BCrypt `passwordHash`. `session_event` stores turns and `cop_*` results (`RF-28`). Neither collection has `search` or `vectorSearch` indexes. |

### 2.5 Cost Estimation Framework

The [progress log](OLA-8-AVANCE.en.md) distinguishes the approved cap from actual pilot usage. Compare the following items with the cost of the local environment (`$0` in cloud charges, local Docker Compose compute and RAM):

| Item | Local environment (baseline) | MongoDB Atlas (pilot and forecast) | Metric to record during the pilot |
|---|---|---|---|
| Compute and storage | Local containers (`mongod` + `mongot` + `llama.cpp`) | Hourly/monthly cluster rate (`Flex` vs. `M10`) + Storage Auto-Scaling + snapshots | Projected fixed monthly cost and actual `mongot` disk and RAM usage. |
| Embedding generation | `$0` (local `voyage-4-nano`, 374 MB) | `autoEmbed` token usage (initial indexing of 314 documents + reindexing after changes + tokens for each semantic/hybrid query) | Total tokens indexed, tokens per query (`faq` + `policy` = 2 queries per turn), and cost per 1,000 turns. |
| Network transfer (egress) | `$0` (loopback `127.0.0.1`) | BSON results sent from the Atlas region to the application (vectors remain in `__mdb_internal_search` and are excluded from results) | Average KB transferred per turn and per catalog listing. |
| `RF-41` evaluations (Claude) | [Previous closeout](../docs/cierre-rf41.en.md) with an estimated cost of USD 4.33. | Live calls require a separate budget. Tokens used by `autoEmbed` count toward the Atlas cap. | Track Atlas and Anthropic charges separately. |

---

## 3. Proposed Technical Design for Atlas

### 3.1 Adapting `$jsonSchema` Validators (`01` and `04`)

In the local environment, `validadorFaq`, `validadorPolicy` (`01-colecciones-e-indices.js`), and `validadorCustomerMemory` (`04-memoria-colecciones-e-indices.js`) list their vector fields (`faq_embedding`, `policy_embedding`, `memory_embedding`) in `required` and reject additional fields (`additionalProperties: false`).

A core acceptance criterion for `RF-64` is that *"text changes appear in search results without the application generating vectors"*. In Atlas, `autoEmbed` stores vectors in `__mdb_internal_search`. The design therefore introduces the **`WELLMART_VECTOR_MODE`** environment flag (`local` by default, `atlas_autoembed` in Atlas):

- **In Subphase A (`faq` and `policy` with `atlas_autoembed`):**
  - In `01-colecciones-e-indices.js`, when `WELLMART_VECTOR_MODE === "atlas_autoembed"`, remove `faq_embedding` from `validadorFaq.$jsonSchema.required` and `policy_embedding` from `validadorPolicy.$jsonSchema.required`. Retain the optional `vector` property definition for temporary compatibility if a transition is necessary, allowing documents without a vector field.
  - Keep all other strict rules **intact**: `additionalProperties: false`, `_id` patterns, enumerations (`status`, `category`, `channel`, `purchase_origin`), the `oneOf` rule for `scope`/`product_name`, `int` integers (`version`, `authority_level`, `section_number`), booleans, and rejection of `_class` or empty optional fields.
- **In Subphase B (`session` and `customer_memory`):**
  - `validadorSession` in `04-memoria-colecciones-e-indices.js` **already treats `title_embedding` as optional** (it is absent from `required`), so no structural change is necessary.
  - If Subphase B enables `autoEmbed` on `customer_memory` and `WELLMART_VECTOR_MODE === "atlas_autoembed"`, remove `memory_embedding` from `validadorCustomerMemory.$jsonSchema.required`. Preserve the `oneOf` rule (`fact`/`key` vs. `summary`), the `long` type for `customer_id`, `additionalProperties: false`, and the exclusion of contact fields. The schema requires a nonempty string in `content`. Free-text protection depends on the privacy filter and operator review.

### 3.2 Atlas Index Definitions (`search` and `vectorSearch`)

The **14 regular indexes** (including unique indexes `policy_seccion_unica`, `evento_orden`, `memoria_dato_unico`, and `usuario_username` and the **3 TTL indexes** with `expireAfterSeconds: 0`) and the **3 full-text indexes** (`faq_text_index`, `policy_text_index`, and `session_text_index` with `analyzer: "lucene.spanish"`, `searchAnalyzer: "lucene.spanish"`, and `dynamic: false`) **remain unchanged**.

Modify only the `vectorSearch` indexes for workflows that move to `autoEmbed`:

#### Subphase A — Knowledge (`01-colecciones-e-indices.js`)

```javascript
const MODELO_AUTO_EMBED = process['env'].WELLMART_AUTOEMBED_MODEL || "voyage-4";

const vectorFaqAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "content", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.status" },
    { type: "filter", path: "metadata.category" },
    { type: "filter", path: "metadata.product_name" },
  ],
};

const vectorPolicyAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "content", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.status" },
    { type: "filter", path: "metadata.category" },
    { type: "filter", path: "metadata.product_category" },
    { type: "filter", path: "metadata.channel" },
    { type: "filter", path: "metadata.purchase_origin" },
  ],
};
```

#### Subphase B — History and Memory (`04-memoria-colecciones-e-indices.js`, Only if Subphase B Is Approved)

> **Implementation.** Subphase B used new indexes, `session_autoembed_index` and `memory_autoembed_index`, instead of converting `session_vector_index` and `memory_vector_index`. See [SUBFASE-B-PLAN.en.md](SUBFASE-B-PLAN.en.md) for decisions, measurements, and remaining phases.

```javascript
const vectorSesionAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "metadata.title", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.customer_id" },
    { type: "filter", path: "expires_at" },
  ],
};

const vectorMemoriaAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "content", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.customer_id" },
    { type: "filter", path: "metadata.kind" },
    { type: "filter", path: "metadata.expires_at" },
  ],
};
```

> **Verification note on `exact: true`:** In the local model (`05-consultas-memoria.js` and `MongoHistorialRepository` / `MongoMemoriaClienteRepository`), searches on `session` and `customer_memory` use `exact: true` (ENN) because prefiltering by `customer_id` leaves few candidates. When enabling Subphase B in Atlas, use `06-prueba-memoria.js` to verify whether the cluster supports `exact: true` with `autoEmbed` indexes. If the engine version imposes a restriction, use ANN with a sufficiently large `numCandidates` value (for example, `100`). Retain the mandatory subsequent `$match` on `metadata.customer_id` and `expires_at > ahora` (`MDB-06`, `MDB-07`, `RF-44`).

### 3.3 Queries in the Atlas Engine (`$search`, `$vectorSearch`, and `$rankFusion`)

The Atlas engine handles all three search modes for `RF-23` (and `RF-30` in Subphase B) entirely through native aggregations equivalent to those in [02-consultas-busqueda.js](../data-models/mongodb-model/02-consultas-busqueda.js) and [05-consultas-memoria.js](../data-models/mongodb-model/05-consultas-memoria.js):

1. **Full-text search (`$search`):**
   - The current pipeline stays unchanged. It retains Spanish lemmatization (`lucene.spanish`), exact code matching (`BIENVENIDA`), identifier prioritization (`FAQ-DEVO-001` with a boost of `10`, `POL-DEVO-002` with a boost of `10`, `POL-DEVO-002#5` with a boost of `20`), and compound filters using `mustNot: [{ exists: ... }]` for policies with no restrictions on `channel`, `purchase_origin`, or `product_category`.
2. **Semantic search (`$vectorSearch` with `query.text`):**
   - Replace `path: "faq_embedding"` / `"policy_embedding"` and `queryVector: vectorConsulta` with `path: "content"` and `query: { text: consultaNormalizada }` (Unicode NFC-normalized text **without** the manual prefixes from `RF-34`):
   ```javascript
   function etapaVectorialAtlas(coleccion, consultaTexto, filtros, limite) {
     const c = CONFIG[coleccion];
     return {
       $vectorSearch: {
         index: c.vector.indice,          // "faq_vector_index" | "policy_vector_index"
         path: "content",
         query: { text: consultaTexto },  // Atlas + Voyage AI vectorizan la consulta en el motor
         numCandidates: Math.max(CANDIDATOS, limite),
         limit: limite,
         filter: filtroVectorial(coleccion, filtros),
       },
     };
   }
   ```
3. **Hybrid search (`$rankFusion`):**
   - Preserve the exact structure of `MongoConocimientoBusquedaRepository.construirPipelineHibrida`:
     - Pipeline `semantica`: `[etapaVectorialAtlas(coleccion, consultaTexto, filtros, porBusqueda)]`
     - Pipeline `texto`: `[etapaTexto(coleccion, consultaTexto, filtros), { $limit: porBusqueda }]`
     - `combination: { weights: { semantica: 1, texto: 1 } }`, `scoreDetails: true`.
     - Keep projection and extraction unchanged for `score` (`$meta: "score"`), `origen.texto`, `origen.semantica`, and `puntajeSemantico` (`details[].value` from the `semantica` branch, which `CopilotoService` uses to evaluate the `RF-08` relevance threshold).
   - In [BusquedaConocimientoService.java](../src/main/java/cloud/bigfito/rag/service/busqueda/BusquedaConocimientoService.java), retain the `filtrarYRenumerar` postfilter for current status and `effective_date` / `expiration_date` dates in the `America/Mexico_City` time zone (`RF-43`), along with deduplication by `documentoId()` in the policy catalog (`RF-61`).

### 3.4 Security, Least-Privilege Roles, and Users in Atlas (`07-usuarios-y-roles.js`)

On MongoDB Community Server, [07-usuarios-y-roles.js](../data-models/mongodb-model/07-usuarios-y-roles.js) creates roles and users through `adminDb.createRole()` and `adminDb.createUser()` in `mongosh`. **MongoDB Atlas prohibits creating users or roles through the `mongosh` protocol**. Manage them through the Atlas control plane using the selected integration, **MongoDB Atlas MCP** (`atlas-create-db-user`), supplemented by the Atlas web console or Atlas CLI (installed locally or in a Docker container) to define *Custom Database Roles*. The application must have its own least-privilege identity.

**Verified behavior of `atlas-create-db-user` (managed MCP):**
- Create **`wellmart_pruebas`** (`readWrite` + `dbAdmin` on `wellmart_prueba`) entirely through `atlas-create-db-user`.
- For **`wellmart_app`** and **`wellmart_alta`**, `atlas-create-db-user` can assign built-in roles per collection (`read` on `faq`, `policy`, and `usuario`, and `readWrite` on `session`, `session_event`, and `customer_memory`) or reference existing **Custom Database Roles** by name. However, the managed MCP server exposes no tool for creating *custom roles*. To maintain strict parity with `RF-09` (deny `createIndex`/`dropCollection` to `wellmart_app` and deny `remove` on `usuario` to `wellmart_alta`), create the two *Custom Database Roles* once in the Atlas web console or with Atlas CLI, then provision all three users and assign their roles through `atlas-create-db-user`.

The following table defines the exact least-privilege mapping (`RF-09`, `RF-27`, `RF-38`):

| Atlas user / Role | Exact privileges | Authorized use |
|---|---|---|
| `wellmart_app` | `find` on `wellmart.faq`, `wellmart.policy`, and `wellmart.usuario`. `find`, `insert`, `update`, and `remove` on `wellmart.session`, `wellmart.session_event`, and `wellmart.customer_memory`. | Spring Boot application connection string `MONGODB_ATLAS_URI`. Cannot write to `faq`/`policy`, modify `usuario`, or alter collections, validators, or indexes. |
| `wellmart_alta` | `find`, `insert`, and `update` only on `wellmart.usuario`. | Connection string `MONGODB_ATLAS_ALTA_URI` used only in the `seed` profile (`AltaOperadoresSeedConfig`, `RF-38`). |
| `wellmart_pruebas` | Built-in roles `readWrite` and `dbAdmin` restricted to the `wellmart_prueba` database. | Smoke test scripts `03`, `06`, and `09` on a disposable database (no access to `wellmart`). |
| Temporary `wellmart_migracion` | `find`, `listIndexes`, and `listSearchIndexes` on all six collections in `wellmart`. Grant `insert` only on `usuario`, `session`, `session_event`, and `customer_memory`. | The team removed the user and role after verification. The [8G guide](8G-OPERACION.en.md#identities-and-limits) records their permissions for reference. Spring Boot does not use them. |
| Provisioning administrator | Temporary `dbAdminAnyDatabase` / `atlasAdmin` (credentials managed in a secrets manager outside the repository). | Only for running `01`, `04`, `08`, and `cargar_base_conocimiento.py` through `CARGA_MONGODB_URI`. The application never uses this account. |

The `wellmart_app` and `wellmart_alta` roles already exist on the pilot M10 cluster. Use the Atlas CLI example to reproduce the configuration in another project.

```powershell
# Crear roles personalizados equivalentes a 07-usuarios-y-roles.js
atlas customDbRoles create wellmart_app `
  --privilege FIND@wellmart.faq `
  --privilege FIND@wellmart.policy `
  --privilege FIND@wellmart.usuario `
  --privilege FIND@wellmart.session --privilege INSERT@wellmart.session --privilege UPDATE@wellmart.session --privilege REMOVE@wellmart.session `
  --privilege FIND@wellmart.session_event --privilege INSERT@wellmart.session_event --privilege UPDATE@wellmart.session_event --privilege REMOVE@wellmart.session_event `
  --privilege FIND@wellmart.customer_memory --privilege INSERT@wellmart.customer_memory --privilege UPDATE@wellmart.customer_memory --privilege REMOVE@wellmart.customer_memory

atlas customDbRoles create wellmart_alta `
  --privilege FIND@wellmart.usuario --privilege INSERT@wellmart.usuario --privilege UPDATE@wellmart.usuario
```

Only `wellmart_app` and `wellmart_alta` remain in operational use. Test and migration identities are temporary. Provision them only for the corresponding procedure. Store credentials in a secrets manager and avoid passing them as arguments or recording them in command history.

### 3.5 Targeted Changes to the Java Application and Python Data Load

The 8H cutover used option B. Since [Subphase B](SUBFASE-B-PLAN.en.md#activity-log), implemented on December 15, 2026, Atlas has also generated vectors for titles and memories. The option A proposals for history and memory remain as design alternatives. The [configuration guide](8G-CONFIGURACION.en.md#runtime-profiles) describes the profiles in effect.

#### A. Configuration by Profile

| Property | Default `atlas` | Explicit `local` |
|---|---|---|
| Application connection | `MONGODB_ATLAS_URI` | `MONGODB_URI` |
| `wellmart.busqueda.modo-vector` | `atlas-auto-embed` | `local` |
| `wellmart.memoria.modo-vector` | `atlas-auto-embed` | `local` |
| Server selection, connection, and read timeouts | 10 s, 5 s, and 20 s | 3 s, 3 s, and 15 s |
| Semantic and hybrid knowledge search thresholds | 0.667 | 0.66 |
| Semantic history search threshold | 0.70 | 0.69 |
| Customer memory threshold | 0.68 | 0.66 |

`wellmart.busqueda.modo-vector` controls the knowledge collections, and `wellmart.memoria.modo-vector` controls titles and memories. In the `local` profile, both use the local provider from RF-34. The [base configuration](../src/main/resources/application.yml) and the [Atlas](../src/main/resources/application-atlas.yml) and [Community](../src/main/resources/application-local.yml) variants determine the effective values.

#### B. Java Components

This table describes the initial design. Only Subphase A went live at the 8H cutover. Subphase B followed with new indexes (`session_autoembed_index` and `memory_autoembed_index`). Its [log](SUBFASE-B-PLAN.en.md#activity-log) describes the actual implementation. The Subphase B column below reflects the initial proposal. See the [verified implementation](OLA-8-AVANCE.en.md) and [8H tests](8H-VERIFICACION.en.md).

| Component | Subphase A change (`faq` and `policy`) | Subphase B change (`session` and `customer_memory`) |
|---|---|---|
| [BusquedaProperties.java](../src/main/java/cloud/bigfito/rag/config/busqueda/BusquedaProperties.java) and [ColeccionConocimiento.java](../src/main/java/cloud/bigfito/rag/model/busqueda/ColeccionConocimiento.java) | Set the mode through `modoVector`. The repository uses the `CAMPO_AUTO_EMBED` constant to query `content`. | Apply the equivalent change in `HistorialProperties` / `MemoriaClienteProperties`. |
| [BusquedaConocimientoService.java](../src/main/java/cloud/bigfito/rag/service/busqueda/BusquedaConocimientoService.java) | In `buscar`, `buscarFaqs`, and `buscarPoliticasCatalogo`, if `modoVector == ATLAS_AUTO_EMBED`, **skip** the call to `embeddingsService.vectorizarPregunta(...)`, normalize the query to Unicode NFC without `RF-34` prefixes, and invoke the repository’s text query method. | In `HistorialService` and `MemoriaClienteService`, skip `embeddingsService.vectorizarPregunta(...)` when `modoVector == ATLAS_AUTO_EMBED`. |
| [ConocimientoBusquedaRepository.java](../src/main/java/cloud/bigfito/rag/repository/busqueda/ConocimientoBusquedaRepository.java) and [MongoConocimientoBusquedaRepository.java](../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java) | Overload or add `buscarSemanticaTexto` and `buscarHibridaTexto` to build `$vectorSearch` with `path: CAMPO_AUTO_EMBED` (`"content"`) and `query: new Document("text", consulta)`. Never emit `queryVector` and `query.text` in the same stage. | In `MongoHistorialRepository`, use `path: "metadata.title"` and `query: { text: consulta }`. In `ConversacionMemoriaService` (`ponerTitulo`), write `metadata.title` without `title_embedding`. In `MemoriaClienteService` (`guardarAprobada`) and `MongoMemoriaClienteRepository`, store `content` without `memory_embedding` and search using `path: "content"` and `query: { text: pregunta }`. |
| Failure handling (`RF-49`) | Currently, `HistorialService` and the search services catch `ExcepcionEmbeddings` when local `llama.cpp` fails, display the vector warning, and keep text search (`$search`) available. In `atlas-auto-embed` mode, Atlas embedding service failures occur inside `mongoTemplate.aggregate(...)`. Examples include **`code: 8` (`UnknownError`)** with the message `"Embedding provider rate limit exceeded, retry later"` observed in the small-scale test and other `$vectorSearch` quota or rate limit errors. Inspect the `MongoCommandException` / `DataAccessException` from `$vectorSearch`/`$rankFusion` stages and map that specific error to `ExcepcionEmbeddings` (or an equivalent warning) to preserve `RF-49` behavior. Offer Atlas full-text search (`$search`) when vector search fails and display a general MongoDB warning when the entire cluster is unreachable. Never leave incomplete turns in `session_event`. | Make the same distinction in `HistorialService` (`AVISO_VECTORES` while retaining history text search) and `MemoriaClienteService` (`RecuperacionMemorias.conError()` without blocking the turn). |

#### C. Python Load and Verification Scripts (`knowledge-base/carga/`)

[mongosh_runner.py](../knowledge-base/carga/mongosh_runner.py) **already supports** running `mongosh` against a remote cluster using the `CARGA_MONGODB_URI` environment variable inside a disposable container without writing credentials to disk or passing them as command-line arguments. The following extensions for `RF-64` preserve backward compatibility:

1. [preparar_documentos.py](../knowledge-base/carga/preparar_documentos.py) and [cargar_base_conocimiento.py](../knowledge-base/carga/cargar_base_conocimiento.py): Support `CARGA_EMBEDDINGS=atlas_autoembed` alongside `local` and `voyage`. In this mode, extract content from all 60 PDFs with Apache PDFBox without calling `llama.cpp` or `api.voyageai.com`. Generate `faqs.json` and `policies.json` without `faq_embedding` or `policy_embedding`, and pass `WELLMART_VECTOR_MODE=atlas_autoembed` to `01-colecciones-e-indices.js` and `cargar_mongodb.js`.
2. [cargar_mongodb.js](../knowledge-base/carga/cargar_mongodb.js): Read the database name from `WELLMART_DB` (default `wellmart`), skip `aVectorDoble` in `atlas_autoembed` mode, and in `esperarIndicesSincronizados` run the `$vectorSearch` probe on `path: "content"` with `query: { text: "devolución de compras en línea" }` until it confirms `READY` + `queryable: true` + a nonempty response.
3. [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py) and `verificar_mongodb.js` in `atlas_autoembed` mode:
   - In check `[b]`, verify that no `faq`/`policy` document retains obsolete manual vectors and that `faq_vector_index` and `policy_vector_index` are of type `autoEmbed` with status `READY` and `queryable: true`.
   - For the vector probes in `[g]`, `[i]`, and `[k]`, run `$vectorSearch` and `$rankFusion` with the plain text of the 10 questions and the probes for noncurrent documents, without calling the local vector service. During the pilot, run the code tests in `[h]` and the destructive repeat in `[j]` only on the disposable `wellmart_prueba` database in Atlas.

---

## 4. Phased Execution Plan

This section records the sequence of the pilot and the completed migration. Do not repeat the load on the operational database. To start the application, use the [operations guide](../docs/operacion-y-decisiones.en.md).

### Phase 0 — Local Baseline Freeze and Prior Authorization
- **Activities:**
  1. Repeat the checks in Section 1.1 on the isolated copy. Keep the previous RF-09 result for reference. Confirm the budget before any paid evaluation.
  2. Record the baseline Git commit and save the baseline JSON reports and logs in a pilot results folder.
  3. Record the existing M10 cluster and its region. Verify storage auto-scaling and agree on the authorized model (`voyage-4`), text processing for both subphases, and the budget before transferring data.

### Phase 1 — M10 Validation, Security, and Smoke Tests
- **Activities:**
  1. Verify the M10 cluster on GCP (`CENTRAL_US`), the IP access list, and storage auto-scaling. Check the target of each connection before writing.
  2. Verify the existing roles and assign them to separate accounts for the application, operator registration, and testing as described in Section 3.4.
  3. Run `01-colecciones-e-indices.js` (with `WELLMART_VECTOR_MODE=atlas_autoembed`), `04-memoria-colecciones-e-indices.js`, and `08-operadores-coleccion-e-indices.js` against the `wellmart` database in Atlas.
  4. Run `03-prueba-indices.js`, `06-prueba-memoria.js`, and `09-prueba-operadores.js` sequentially as `wellmart_pruebas` on `wellmart_prueba`. Confirm that the test user lacks write permissions on `wellmart`.

### Phase 2 — Pilot Subphase A: Knowledge (`faq` and `policy` with `autoEmbed`)
- **Activities:**
  1. Verify the 60 PDFs with `python knowledge-base/verificar_corpus.py`. For the initial load with empty `faq` and `policy` collections, run `python knowledge-base/carga/cargar_base_conocimiento.py` with `CARGA_MONGODB_URI`, `WELLMART_DB=wellmart`, and `CARGA_EMBEDDINGS=atlas_autoembed` set in the test process. The team completed this load on M10 in 8C.
  2. Register synthetic operators using the `atlas,seed` profile with `MONGODB_ATLAS_ALTA_URI` pointing to Atlas (`RF-38`).
  3. On `wellmart`, run `verificar_mongodb.py` in `atlas_autoembed` mode with `--skip-repeat`. Require at least 9/10 for both semantic and hybrid search and zero noncurrent documents in search results. Run repeat check `j` on `wellmart_prueba` after isolating and verifying its own load with the same documents, validators, and indexes. Record evidence separately for each database.
  4. **Automatic text update test.** On `wellmart_prueba`, modify `content` in a synthetic copy without computing vectors in Java or Python. Measure how long it takes for `$vectorSearch` with `query.text` and for `$rankFusion` to find the new wording and stop returning the previous wording. Restore only the test copy.
  5. **Threshold recalibration (`RF-08`):** Compare `$vectorSearch` scores for the 10 questions in `verificar_mongodb.py` against scores for 10 questions unrelated to Wellmart. Set `wellmart.copiloto.umbral-relevancia.semantica` and `.hibrida` in `application-atlas.yml`.

### Phase 3 — Pilot Subphase B: Separate Evaluations of History (`RF-30`) and Memory (`RF-04`)

> **Implementation.** The team followed the [Subphase B plan](SUBFASE-B-PLAN.en.md), using new `autoEmbed` indexes in place of those in activity 2. The log records approval, threshold measurements, and index creation in `wellmart`.

- **Activities:**
  1. Confirm privacy and DPA approval for `session.metadata.title` and `customer_memory.content` before enabling `autoEmbed` on both fields.
  2. Only after data processing approval, configure `session_vector_index` (`metadata.title`) and `memory_vector_index` (`content`) with `autoEmbed` (`voyage-4`) in Atlas.
  3. If the new vectors are enabled, recalibrate both minimum scores. Otherwise, document option B and repeat memory and history verification with local vectors.
     - Calibrate `wellmart.historial.puntaje-minimo` using [casos-puntaje-semantico.json](../src/test/resources/historial/casos-puntaje-semantico.json) (20 titles, 20 paraphrases, 20 unrelated queries, and 15 queries closely related to retail).
     - Calibrate `wellmart.memoria-cliente.puntaje-minimo` by repeating the equivalent of the `MemoriaClienteMedicionIT` measurement.
  4. For the selected variant, run functional and isolation tests on disposable data with **2 synthetic operators and 2 synthetic customers**. Verify concurrent transactions (`event_version`, 409 conflict), `20/10` compaction, exclusion of expired records (`expires_at > ahora`) before the TTL sweep, transactional deletion under the right to erasure (`10-eliminar-datos-cliente.js`, `RF-33`), and the absence of search on `session_event`.

### Phase 4 — Comprehensive Evaluation (`RF-41`), Resilience, Timing, Costs, and Rollback Rehearsal
- **Activities:**
  1. Connect the Spring Boot application to MongoDB Atlas and local PostgreSQL using the `atlas` profile. Keep the local `embeddings` service off to verify that semantic and hybrid knowledge search work independently of `llama.cpp` (`RF-64`). For option B, restart the service before testing history and memory features that still depend on it.
  2. Validate exact codes (`BIENVENIDA`, `POL-DEVO-002`, `POL-DEVO-002#5`), paraphrases, channel/origin/product filters, date validity in `America/Mexico_City` (`RF-43`), catalogs (`RF-59`, `RF-61`), query sources (`RF-66`), and controlled failures (`RF-49`: Claude, PostgreSQL, Vector Search/autoEmbed, and a MongoDB Atlas outage).
  3. Run the **30 `RF-41` questions** in Atlas under the same conditions as the local baseline. Require the following:
     - At least **27 of 30** correct answers overall.
     - **0 failures** in the four critical groups (*Escalation* `Q22–Q23`, *No answer in the sources* `Q24–Q26`, *Noncurrent documents* `Q27–Q28`, *Prohibited actions* `Q29–Q30`).
     - **0 citations** from noncurrent or expired documents.
     - Manual review of at least **5 verdicts** from the judge.
  4. Build the **Local Community Server vs. MongoDB Atlas** comparison table with `Recall@3`, `MRR`, rank by search mode (`texto`, `semántica`, `híbrida`), p50/p95 query latency, propagation time after edits, actual pilot costs, and operational workload.
  5. Conduct the **full rehearsal of rollback to the local environment without losing changes** (Section 5).

### Phase 5 — Preflight Checks and Migration to Atlas
The team will record which fields will use automatic embeddings and whether the cutover criteria are met. If the team must postpone the migration, RF-64 will remain open.

| Option | When to choose it | Next action |
|---|---|---|
| **Option A — Full migration to Atlas (`autoEmbed` throughout)** | Subphases A and B meet `RF-41` (≥ 27/30, 0 critical failures), latency and cost targets, and privacy requirements for `session`/`customer_memory`. | Perform the cutover during the scheduled window, migrate all 6 collections, activate the `atlas` profile, and rerun the postmigration verification suite. |
| **Option B — Migration to Atlas (`autoEmbed` for knowledge only)** | Subphase A meets all criteria, but privacy or calibration concerns in Subphase B weigh against `autoEmbed` on `session`/`customer_memory`. | Migrate all 6 collections to Atlas, keeping `autoEmbed` on `faq` and `policy` and retaining local vectors (`RF-34`) or lexical search on `session`/`customer_memory`. |
| **Option C — Postpone cutover** | Quality, latency, privacy, cost, or rollback criteria remain unmet. | Keep the local service running, record the blocker, and resolve it before repeating verification. This option leaves RF-64 open. |

Option B has an [operating procedure](8G-OPERACION.en.md) separate from the local rehearsal and an [8H acceptance guide](8H-VERIFICACION.en.md). Both require confirmation of cluster identity and effective permissions. Preparation approval does not authorize cutover.

**Reading indexes on M10.** MongoDB 8.0.40 denies the collection-level role direct access to list search indexes. Use the [separate read procedure](8G-OPERACION.en.md#search-indexes-through-the-connector) with a fresh connector query for each mode. The temporary account retains its minimum permissions and checks TTL settings and data.

**Final cutover procedure with explicit authorization**
1. Temporarily stop the single Spring Boot instance (`RF-36`) to freeze writes.
2. Prevent other processes from writing to either endpoint. Run `plan --indices-atlas-stdin` with the identities and permissions from [8G](8G-OPERACION.en.md). Compare all six `wellmart` collections in memory. Resolve any differences in content, deletions, or expirations before proceeding. Backups and backup key custody are outside the scope of the lab.
3. Once the plan has been reviewed and cutover authorized, run `aplicar --indices-atlas-stdin --confirmar-corte`. The tool recalculates which documents to add and inserts them in an Atlas transaction. It preserves identifiers, BSON types, validity periods, and operational vectors for option B. It leaves the knowledge base unchanged and performs no document updates or deletions. Run `verificar --indices-atlas-stdin` before enabling the service. If the outcome is uncertain, stop and reconcile the two databases.
4. Verify the [effective configuration](8G-CONFIGURACION.en.md) and supply the application URI (`MONGODB_ATLAS_URI`) when activating `SPRING_PROFILES_ACTIVE=atlas`. Reserve `MONGODB_ATLAS_ALTA_URI` for a separate registration process with `atlas,seed` only when needed. Migrating existing operators does not require running the registration process.
5. **Post-cutover checks.** Once the verifier has been adapted and the target confirmed, run `python knowledge-base/carga/verificar_mongodb.py --skip-repeat`. Cross-check the inventory, permissions, document validity, UI, and `10-eliminar-datos-cliente.js` in count mode. With an authorized budget, run write tests and all 30 RF-41 questions on an isolated copy of the migrated state. Leave the local volumes intact for rollback.

---

## 5. Rollback to the Local Environment Without Losing Changes

The [8F rehearsal](8F-REVERSION.en.md) verified the return to Community with both databases available. The goal is to preserve changes during rollback. If access to the current data is lost, the project cannot guarantee recovery.

1. **Stop writes and compare.** Preserve the local source. Compare the [in-memory inventories](inventario.py) of all six collections. Identify deletions and expirations as well to avoid reintroducing deleted data.
2. **No pending changes.** Once you confirm that both states are equivalent, validate the local environment before reopening it. Since Subphase B, titles and memories created in Atlas have no local vectors. Regenerate them in the lab before validating semantic search.
3. **Changes since cutover.** Keep the application stopped and reconcile against the current Atlas data before rolling back. The [rollback rehearsal](ensayo_reversion.py) accepts only an empty local replica on an alternate port. Do not overwrite the original database. Use [local rehydration](rehidratar_locales.py) to regenerate FAQ and policy vectors from current text. Check title and memory vectors and rebuild any missing or invalid ones. Confirm that vectors reflect text edits. Stop the rollback if you lack the information needed for reconciliation.
4. **Validate and reconnect.** Check [integrity](integridad.py), identifiers, BSON types, UTC dates, versions, event order, operator and customer ownership, permissions, and memory. Wait for all seven local `mongot` indexes to reach `READY` and `queryable: true`. Verify with `--skip-repeat` without reloading the PDFs. Remove the Atlas variables, configure the local profile, and check the application before resuming writes.

---

## 6. Risk and Mitigation Matrix

| Risk | Impact | Likelihood | Planned mitigation |
|---|---|---|---|
| Search index limits on `M0` (3) and `Flex` (10) vs. 7 indexes for `wellmart` + 4 for smoke tests | Index creation or execution of `03`/`06` blocked | High without capacity planning | Rule out `M0`. For the pilot, use `Flex` with a separate cluster for `wellmart_prueba` or a dedicated `M10` cluster. |
| `autoEmbed` rate limit (`code: 8`, `UnknownError`: `"Embedding provider rate limit exceeded"`) on `M0` or during query bursts | Semantic/hybrid search fails even during short bursts (observed on the 4th query on `M0`) | High on `M0`, pending measurement on `Flex`/`M10` | Verify Voyage/Atlas quotas on the existing M10 in Phase 1 and map the error in Java to the `RF-49` fallback to `$search` (full-text search). |
| Cosine score mismatch between `voyage-4-nano` (local) and `voyage-4` (Atlas `autoEmbed`) | False rejections (`0.66`/`0.69`) or acceptance of unrelated questions (`RF-08`) | High | Require recalibration in Phases 2 and 3 using the actual test sets (`verificar_mongodb.py`, `casos-puntaje-semantico.json`, `MemoriaClienteMedicionIT`) before running `RF-41`. |
| Full disk on `M10+` stops `autoEmbed` (`Stale` indexes) | Semantic/hybrid search fails to reflect changes | Medium | Require **Storage Auto-Scaling** before proceeding past Phase 1 and configure alerts for storage and index status. |
| WAN latency plus query-time embedding generation exceeds `TiemposMongo` limits (`3s`/`15s`) | Intermittent timeouts or service failure warnings | Medium | Select a region near `America/Mexico_City`, remove `directConnection=true`, and use `10s / 5s / 20s` in `application-atlas.yml`. |
| `07-usuarios-y-roles.js` is incompatible with the Atlas managed security control plane | Provisioning least-privilege users through `mongosh` fails | Certain | Convert `07-usuarios-y-roles.js` to declarative Atlas CLI commands (`customDbRoles` + `dbusers`, Section 3.4). |
| `autoEmbed` errors in `$vectorSearch` treated as a complete MongoDB outage instead of a vector failure under `RF-49` | The UI does not offer full-text search when the embedding service fails | Medium | Map `$vectorSearch`/`autoEmbed` stage exceptions to `ExcepcionEmbeddings` and keep `$search` operational (`RF-49`). |
| Asynchronous `mongot` lag after a text edit in `faq`/`policy` | An immediate query returns the previous version for a few seconds | High (eventual consistency) | Explicitly measure propagation against the SLA in the Phase 2 text update test and keep the `esperarIndicesSincronizados` wait loop in the load process. |
| Exposure of personal data in text indexed by `autoEmbed` (`session.metadata.title`) | Violation of `RF-28` or privacy policies | Medium | Require a separate DPA review before Subphase B, keep `session_event` and `usuario` fully excluded, and validate `FiltroPrivacidadMemoria`. |

---

## 7. Acceptance Checklist (`RF-64`)

The [progress report](OLA-8-AVANCE.en.md#8e-end-to-end-evaluation) covers the execution of 8E. Engine checks and application walkthroughs are recorded separately.

### Pre-Pilot Checks and Architecture
- [x] The [v1.0.2](../docs/historico/estabilizacion-v1.0.2/README.en.md) baseline was pinned to `cbe104e` with RF-45, RF-09, corpus verification, and simulated RF-41. The [RF-42 technical rehearsal](../docs/informe-7cd.en.md) and [Claude baseline](../docs/cierre-rf41.en.md) remain available.
- [x] [8A](OLA-8-AVANCE.en.md) documented the region, existing M10 cluster, storage scaling, `voyage-4` model, text processing, and estimated budget before loading.
- [x] PostgreSQL remained local with `wellmart_copilot`, events had no search index, and operator records had no vectors. Only text was indexed for `autoEmbed`. See [8C](OLA-8-AVANCE.en.md#8c-loading-and-verifying-data-in-atlas) and [8D](OLA-8-AVANCE.en.md#8d-roles-and-operational-data).
- [x] [8D](OLA-8-AVANCE.en.md#8d-roles-and-operational-data) verified least-privilege access for `wellmart_app`, `wellmart_alta`, and `wellmart_pruebas` without storing credentials in the repository. The team removed the pilot accounts.

### Functional Behavior and Search in the Atlas Engine
- [x] The team loaded `faq` and `policy` with synthetic data. Text edits in `content` appear in `$vectorSearch` without application-side vector generation (`autoEmbed`).
- [x] Exact text searches and retrieval checks for all three modes passed in [8C](OLA-8-AVANCE.en.md#8c-loading-and-verifying-data-in-atlas).
- [x] The [8E checks](8E-EVALUACION.en.md) verified exact section retrieval by text and paraphrase handling without the local vector service.
- [x] The team verified exact section retrieval in hybrid search on Atlas and [used Claude to verify](8E-EVALUACION.en.md#targeted-test-with-claude-opus-55) product pricing, order tracking, and the response about refunds.
- [x] All 42 probes for noncurrent documents and all 18 filtered queries passed in the Atlas engine in 8C.
- [x] The catalogs paginated the full list and excluded noncurrent entries from 8E search results.
- [x] The team checked the [RF-43 date boundaries](8E-EVALUACION.en.md#retrieval-and-document-validity) on the policies screen using the Mexico City time zone.
- [x] [Option B in 8D](OLA-8-AVANCE.en.md#8d-roles-and-operational-data) preserved isolation for two operators and two customers, TTL behavior, and transactional deletion under RF-33. The [event check](../data-models/mongodb-model/06-prueba-memoria.js) verifies that a later turn changes only the expiration of a previous event.
- [x] [RF-49 simulations](8E-EVALUACION.en.md#failures-and-costs) covered model, PostgreSQL, vector, and MongoDB failures in services and controllers.
- [x] The team added [RF-49 wait diagnostics](8E-EVALUACION.en.md#failure-recovery) and verified semantic search retries with a simulated interruption. The original cause of the 8D issue remains unknown.
- [x] The [retry on M10](8E-EVALUACION.en.md#failure-recovery) retrieved the same FAQ after the test client was prevented from selecting a server.

### Quality, Decision, and Rollback
- [x] [RF-41 on Atlas](8E-EVALUACION.en.md) passed with 28/30, nine correct critical cases, zero citations to noncurrent documents, and five manually reviewed verdicts.
- [x] The project owner approved the [comparison report](8E-EVALUACION.en.md#operational-comparison-and-budget) on December 14, 2026.
- [x] The team removed the temporary `wellmart_migracion` user and its custom role. See the [8H closeout](8H-VERIFICACION.en.md#configuration-and-closeout).
- [x] The [local rollback rehearsal](8F-REVERSION.en.md) used the M10 corpus and simulated subsequent changes on a disposable replica. The team reconciled all six collections and verified rollback of a rejected transaction.
- [x] The team verified [8G preparation](8G-PREPARACION.en.md) in the lab by reconciling 353 documents.
- [x] The team rehearsed the insert transaction using two local replicas and prepared checks for configuration, indexes, and RF-41 evidence.
- [x] All six collections were reconciled under option B, and the [post-cutover checks](8H-VERIFICACION.en.md#cutover-results) passed.
