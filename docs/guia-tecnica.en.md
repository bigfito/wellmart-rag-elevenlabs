# 🌿 Wellmart ROC · Technical guide

[Español (México)](guia-tecnica.md) · **English (US)**

[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml) [![Version v1.0.0](https://img.shields.io/badge/version-v1.0.0-294F72)](../pom.xml)

[Project overview](../README.en.md) · [Contents](#-contents)

All command paths are relative to the repository root. In PowerShell, use `powershell.exe -NoProfile -ExecutionPolicy Bypass -File` for trusted scripts you have reviewed. Put arguments after the script path. Check the exit code before continuing.

**Wellmart ROC** (*Retail Operations Copilot*) is an AI copilot for Wellmart support agents. It searches MongoDB for **policies and frequently asked questions** using text search, semantic search, or both. It looks up **orders and products** in PostgreSQL. It remembers the current conversation and any information an operator approved for storage about each customer. When explaining a policy or FAQ, it cites the current source.

> [!NOTE]
> Wellmart Care Stores is a fictional company. This demonstration project uses synthetic data. The application and PostgreSQL run locally. MongoDB Atlas has been the operational environment since the [Wave 8 cutover](../migration/8H-VERIFICACION.en.md#cutover-results). Access from other environments (RF-40) is optional. There are no plans to implement it. See [test results](#-test-results) and [project status](#-project-status).

## 📑 Contents
- [Architecture](#-architecture)
  - [How a turn works](#-how-a-turn-works)
  - [Why orders stay in PostgreSQL](#-why-orders-stay-in-postgresql)
- [Technology stack](#-technology-stack)
- [Repository layout](#-repository-layout)
- [Getting started](#-getting-started)
  - [Setting up Atlas M10 from scratch](#setting-up-atlas-m10-from-scratch)
    - [Preparation and isolation](#preparation-and-isolation)
    - [Order data](#order-data)
    - [Collections, indexes, and corpus](#collections-indexes-and-corpus)
    - [Operator registration, sign-in, and teardown](#operator-registration-sign-in-and-teardown)
  - [Checking the environment](#-checking-the-environment)
  - [Deleting a customer's data](#-deleting-a-customers-data)
  - [Evaluation](#-evaluation)
- [Services and connections](#-services-and-connections)
  - [Local embeddings](#-local-embeddings)
- [Order data in PostgreSQL](#-order-data-in-postgresql)
- [MongoDB data model](#-mongodb-data-model)
  - [Knowledge base](#-knowledge-base)
  - [Memory](#-memory)
  - [Operators](#-operators)
  - [Creating and testing the collections](#-creating-and-testing-the-collections)
- [Policy and FAQ corpus](#-policy-and-faq-corpus)
- [Brand identity](#-brand-identity)
- [The rag-mongodb-atlas-11labs application](#-the-rag-mongodb-atlas-11labs-application)
  - [Knowledge base turns](#-knowledge-base-turns)
  - [Navigation and source lookup](#navigation-and-source-lookup)
  - [FAQ catalog](#faq-catalog)
  - [Policy catalog](#policy-catalog)
  - [History](#history)
  - [Response trace](#response-trace)
  - [Escalation](#escalation)
  - [Service failures](#service-failures)
  - [Customers and orders](#-customers-and-orders)
  - [Starting the application](#-starting-the-application)
    - [MongoDB Atlas · operational environment](#mongodb-atlas--operational-environment)
    - [MongoDB Community · local lab](#mongodb-community--local-lab)
  - [Access](#-access)
  - [Memory](#-memory-1)
  - [Customer memory](#-customer-memory)
  - [Bilingual voice](#bilingual-voice)
  - [Operational audit without PII](#operational-audit-without-pii)
- [Testing MongoDB Search](#-testing-mongodb-search)
- [Test results](#-test-results)
  - [Evidence and limitations of the proposed release](#evidence-and-limitations-of-the-proposed-release)
  - [Retrieval by profile](#retrieval-by-profile)
  - [Current evaluation](#current-evaluation)
  - [Interpreting historical results](#interpreting-historical-results)
  - [RF-41 verification after v1.2.0](#rf-41-verification-after-v120)
  - [Stable release v1.2.0](#stable-release-v120)
  - [Stable release v1.1.0](#stable-release-v110)
  - [Wave 8 · December 14, 2026](#wave-8--december-14-2026)
  - [Local baseline v1.0.2](#local-baseline-v102)
  - [Search and response quality](#search-and-response-quality)
  - [Running the test suites](#-running-the-test-suites)
- [Project status](#-project-status)
- [Notes and limitations](#-notes-and-limitations)

## 🏗 Architecture

Adolfo Orozco chose PostgreSQL as a lookup tool (D1), Spring AI to orchestrate turns in Java (D6), and Atlas to bring context and document search together (D7).

The default **`atlas`** profile uses the M10 cluster for all six collections and for text, semantic, and hybrid search. The optional **`local`** profile runs MongoDB Community and `mongot` in Docker. Each profile has its own `wellmart` database. Switching profiles requires a restart and does not synchronize data.

<p align="center">
  <img src="img/arquitectura.png" alt="Wellmart ROC architecture diagram" width="100%">
</p>

The server runs the queries and controls which results the model receives. Open the [full-size image](img/arquitectura.png) or see the [interactive diagram](wellmart-roc-architecture.html) (Spanish), its [editable source](diagramas/wellmart-roc.architecture.json), and the [diagram index](operacion-y-decisiones.en.md#editable-diagram-sources).
The operational audit log runs on the same server and is described in [Operational audit without PII](#operational-audit-without-pii).

### 🧭 How a turn works

The diagram shows a turn that retrieves documents and calls Claude. [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) also handles pleasantries, questions about capabilities, and clarifications locally. In conversations with memory enabled, it also handles recall requests locally when there are no prior messages. In these cases, it skips the FAQ and policy searches and the model call. A question outside the business domain may trigger a search before a local response steers the conversation back to customer service.

The [application contracts](contratos-aplicacion.en.md) describe activity updates over SSE, cancellation, and turn recovery. The arrows in the diagram show the exchanges in the main flow. RF-28 separates personal data at the view and tool level. The conversation retains the operator's question, which may be sent to the model. Keep personal information out of the question.

| Step | Action | Decision maker | Data read or written |
|:-:|---|---|---|
| — | 🧑‍💼 Receive the operator's question | Code | The operator is signed in. The customer has been identified, even for general questions |
| 1 | 💬 Load the conversation | Code | Reads `session` and the active view of `session_event` |
| 2 | 🧠 Retrieve customer memory | Code | Runs `$vectorSearch` on `customer_memory`, filtered by customer, only when a customer is present |
| 3 | 🔎 Search the knowledge base | Code | Runs `$search`, `$vectorSearch`, or `$rankFusion` on `faq` and `policy`, depending on the search mode for the turn. Chat defaults to hybrid search. When appropriate, it combines the standalone query with a contextualized query. A single search suffices on the first turn or for an exact document code |
| 4 | ✍ Call the model | Code | Claude receives the question, memory, and passages. It answers or requests order or product data |
| 5 | 🛒 Run the tool | Code | Only if the model requests it. Runs a fixed, parameterized PostgreSQL query for orders or products under the read-only role. Returns to step 4 |
| 6 | ✅ Check the response | Code | Each policy claim cites a current source. Without supporting evidence, the answer is «no tengo información suficiente». Flags whether the case requires escalation |
| 7 | 📝 Save the turn | Code | Appends the verified response and its trace to `session_event`. The question and tool activity were already saved during the turn. Each write is a transaction |
| — | 📎 Display the response | Code | Includes cited sources, the trace, and an escalation notice if applicable |

The model can request order or product data, draft the response, and propose an escalation or a memory entry. The server checks references and applies escalation rules. The operator decides whether to save the proposal.

The **model never decides** how often to search, what search text to use, which tools are available, which SQL to run, which validity and customer filters to apply, how many tool calls a turn allows, or what to store in long-term memory. Saving customer information requires operator approval.

Three safeguards prevent unauthorized actions. The tools are read-only, the PostgreSQL user can only read views, and the MongoDB user cannot write to the knowledge base.

### 🐘 Why orders stay in PostgreSQL

The goal is to illustrate how an agent works. The model considers the customer's question and determines whether it needs an external tool to answer. PostgreSQL serves as that extra tool ([decision D1](operacion-y-decisiones.en.md#d1--postgresql-as-an-agent-tool)). There are three additional reasons to keep orders there.

1. **PostgreSQL is the system of record.** The point-of-sale and e-commerce systems write orders. The copilot only reads them, so there is no second copy to keep up to date.
2. **Contact data stays separate.** Order tools omit names, email addresses, phone numbers, and street addresses. The conversation stores the free text of the question and may send it to the model. Keep these details out of chat.
3. **MongoDB stores the copilot's own data.** This includes the knowledge it searches by meaning and its memory. MongoDB provides all five capabilities required for the demo.

This is a design assumption. Moving orders to MongoDB as an operational data layer would preserve the flow. Only the tool in step 5 would change.

## 🧰 Technology stack

| | Component | Version | Purpose |
|:-:|---|---|---|
| ☕ | Java | 25 | Application language |
| 🍃 | Spring Boot | 4.2.1 | Web backend with embedded Tomcat 11.0.30 |
| 🍃 | Spring Boot Actuator | 4.2.1 | `spring-boot-starter-parent` manages the version of `spring-boot-starter-actuator`. The `build-info` goal of `spring-boot-maven-plugin` generates the metadata for `/actuator/info`. |
| 🤖 | Spring AI | 2.1.1 | Agent orchestration, tools, and memory. [Why Spring AI instead of LangGraph](operacion-y-decisiones.en.md#d6--spring-ai-instead-of-langgraph) |
| 🖼 | Thymeleaf | 3.1.7 | Operator screens |
| 📦 | Apache Maven | 3.10.3 | Build tool, pinned with Maven Wrapper |
| 🥬 | MongoDB Atlas | M10 | Operational `wellmart` database, Search, and Vector Search. [Why Atlas](operacion-y-decisiones.en.md#d7--mongodb-atlas-for-memory-and-knowledge) |
| 🥬 | MongoDB Community Server | 9.0.8 | Local lab |
| 🔎 | MongoDB Search (mongot) | 1.79.1 | `$search` and `$vectorSearch` in the local lab |
| 🐘 | PostgreSQL | 18.7 | In-store and online orders |
| ✨ | Claude Opus 5.5 | `claude-opus-5-5` | Language model |
| 🧭 | Voyage AI | `voyage-4` and `voyage-4-nano` | The former powers `autoEmbed` in Atlas (knowledge, titles, and memories). The latter generates local vectors in the lab |
| 🦙 | llama.cpp | `server-b13151` | Runs `voyage-4-nano` in Docker without an API key |
| 🐳 | Docker Compose | — | Local environment |

The [Dockerfile](../Dockerfile) `HEALTHCHECK` runs `GET http://127.0.0.1:8081/actuator/health/liveness` inside the application container.

## 🗂 Repository layout

```text
.
├── 🐳 docker-compose.yml      MongoDB, mongot, Compass Web, PostgreSQL, fechas, embeddings y app
├── 🐳 Dockerfile · docker/    imagen Java 25 (jlink sobre Alpine), entrypoint del servicio app, mongod.conf y mongot.conf
├── 🔑 Plantilla de entorno    configuración de ejemplo para la copia privada
├── 📦 pom.xml · mvnw          proyecto Maven con wrapper
├── 📜 scripts/                arranque de Atlas, inicio de mongod, verificación y borrado en Community y Atlas aislados
├── 📘 docs/                   requerimientos, reglas, arquitectura e histórico (`historico/`)
├── 🎬 guided-demo/            guion de demostración, vistas de Compass Web, ficha, guías textuales y capturas
├── 🗄 data-models/            modelos de datos de PostgreSQL y de MongoDB
├── 📦 data-backup/            snapshots verificados (PostgreSQL y MongoDB) y guía de migración a Atlas
├── 📚 knowledge-base/         hechos, textos fuente y generador del corpus
├── 🧪 frontend-mockups/       maquetas estáticas de la dirección visual vigente (`v2/`)
├── 🧪 e2e-agent/              portable frontend v2 E2E suite (M1–M9)
├── ☁ migration/              plan, herramientas, pruebas y resultados de la migración a Atlas
├── 🎨 branding/               guía de imagen corporativa
├── ☕ src/                    aplicación rag-mongodb-atlas-11labs
└── 💾 data/                   datos locales: mongo/, mongot/, postgres/ y embeddings/ (no se versionan)
```

| Directory | Main contents |
|---|---|
| 📘 [`docs/`](./) | [Base document](wellmart-mongodb-rag-v1.docx) (Spanish) covering requirements RF-01 through RF-68, [FAQ rules](reglas-faqs.en.md), [policy rules](reglas-politicas.en.md), the architecture diagram, and the [traceability matrix](matriz-trazabilidad.en.md) |
| 🎬 [`guided-demo/`](../guided-demo/README.en.md) | [Demos](../guided-demo/demos.en.md), [demo script](../guided-demo/guion-demo.en.md), [written guides](../guided-demo/guia-textual-ejecutiva.en.md) ([technical guide](../guided-demo/guia-textual-tecnica.en.md)), [Compass Web views](../guided-demo/compass-7d.en.md), and screenshots |
| 🐘 [`data-models/postgresql-model/`](../data-models/postgresql-model/) | The `retail` schema, synthetic data, read-only role, copilot queries, verification, and automatic date updates, all documented in [MODELO-DATOS-POSTGRESQL.en.md](../data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.en.md) |
| 🥬 [`data-models/mongodb-model/`](../data-models/mongodb-model/) | Collections, validators, indexes, queries, and tests for the [knowledge base](../data-models/mongodb-model/MODELO-DATOS-MONGODB.en.md), [memory](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.en.md), and [operators](../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.en.md) |
| 📦 [`data-backup/`](../data-backup/README.en.md) | Verified snapshots for PostgreSQL 18 and MongoDB Community, restore guides, and the [beginner Atlas migration guide](../data-backup/ATLAS-MIGRATION-GUIDE.en.md) |
| 🧪 [`frontend-mockups/`](../frontend-mockups/README.en.md) | Static screen catalog (`v2/`, including the voice concept). The application uses the v2 frontend integrated in `src/main/resources/` |
| 🧪 [`e2e-agent/`](../e2e-agent/README.en.md) | Portable E2E suite with a real browser (`M1`–`M9`). The [preparer](../e2e-agent/scripts/preparar-corrida.mjs) expands 257 cases in `--sin-llm` or 278 in `--completo`. The [skill](../.agents/skills/wellmart-e2e-browser/SKILL.md) runs from Antigravity, Codex, Claude Code, Kimi Code, Grok Build, or Visual Studio |
| 📚 [`knowledge-base/`](../knowledge-base/README.en.md) | [Fact sheet](../knowledge-base/hechos-wellmart.en.md), product sheets, source texts, and scripts that generate and verify the PDFs |
| 🎨 [`branding/`](../branding/) | [BRANDING.en.md](../branding/BRANDING.en.md) covers colors, typography, components, and CSS variables |
| ☕ [`src/main/resources/`](../src/main/resources/) | Shared configuration, `atlas` and `local` profiles, 55 PDFs in `policies/`, and 5 PDFs in `faqs/` |
| ☕ [`src/main/java/`](../src/main/java/cloud/bigfito/rag/) | The `cloud.bigfito.rag` package, organized into layers (`config`, `controller`, `service`, `repository`, and `model`) |

See the [operations and decisions guide](operacion-y-decisiones.en.md) to identify the environment, diagnose failures, and shut down the lab. The [v1.1.0 documentation audit](historico/auditoria-documental/v1.1.0/DOCUMENTATION_AUDIT_REPORT.md) (Spanish) distinguishes rerun tests from historical results. The [v1.2.0 audit](historico/auditoria-documental/v1.2.0/DOCUMENTATION_AUDIT_REPORT.md) (Spanish) reviews the documentation after Subphase B.

## 🚀 Getting started

The standard configuration and the isolated trial without an LLM have different requirements. The lab examples describe the configuration each tool expects. Never reuse real credentials in the lab or store credentials in the repository.

For a new trial without an LLM, follow [Setting up Atlas M10 from scratch](#setting-up-atlas-m10-from-scratch).

If the M10 cluster already contains Wellmart data, go to [Starting with Atlas](#mongodb-atlas--operational-environment). To set up PostgreSQL on a new machine, configure the environment file first, start `postgres`, and follow the [order setup instructions](#-order-data-in-postgresql) using an empty database.

The following steps set up a **new local lab installation** on Windows. Run them from the repository root. You need Docker Desktop with Compose, Java 25 (JDK), Python 3.13 to load the corpus, and PowerShell. The wrapper downloads Maven. Use Node.js for JavaScript tests. The initial downloads require an internet connection.

> [!WARNING]
> If you already have data, keep your environment file and data directories. To resume work with an existing installation, see [Starting the application](#-starting-the-application). Compose sets the project name to `rag-mongodb-atlas-11labs`. Before loading or verifying data, check the project, ports, and mounted directories. Loading synchronizes the corpus and deletes FAQs and policies missing from the source. Smoke tests drop and recreate `wellmart_prueba`. Reserve this database for disposable tests and avoid concurrent runs.

Compose requires `MONGO_ROOT_USERNAME`, `MONGO_ROOT_PASSWORD`, `MONGOT_PASSWORD`, `POSTGRES_USER`, and `POSTGRES_PASSWORD` to resolve the configuration.

1. **Set up the variables.** The private environment file in the repository root has a name consisting of a period followed by `env`. Its template adds the `.example` suffix. Preserve any existing configuration. Use PowerShell to create a copy only if the file does not already exist.

   ```powershell
   $destino = '.' + 'env'
   if (-not (Test-Path -LiteralPath $destino)) { Copy-Item -LiteralPath "${destino}.example" -Destination $destino }
   ```

   Replace the sample values privately. Set separate credentials for administration, the application (`MONGODB_URI` and `POSTGRES_COPILOT_PASSWORD`), and operator registration (`MONGODB_ALTA_URI`). RF-47 also checks `ANTHROPIC_API_KEY`. Keep this file private. Turns that use the external model may incur charges.

> [!TIP]
> **Fastest local start:** restore the preloaded PostgreSQL 18 and MongoDB Community snapshots following [data-backup/README.en.md](../data-backup/README.en.md) instead of running every schema and PDF loader script from scratch.

2. **Start the database and embedding services first.** Do **not** start `fechas` or `app` yet while PostgreSQL is empty (`app` defaults to the `atlas` profile and `fechas` expects the `retail` schema).

   ```powershell
   docker compose up -d --wait mongod mongot postgres embeddings compass
   ```

3. **Set up PostgreSQL.** Follow [Order data](#-order-data-in-postgresql) to create the schema, load both datasets, and configure the read-only role. Then start `fechas` so recent order dates stay current:

   ```powershell
   docker compose up -d --wait fechas
   ```

4. **Set up MongoDB.** Complete all steps in [Creating the collections](#-creating-and-testing-the-collections), including indexes, disposable tests, users, and loading the PDFs and their vectors. Check that the indexes are ready.
5. **Set up access.** Register operators with the `local,seed` profiles as described under [Access](#-access). Then follow [Checking the environment](#-checking-the-environment) and fix any failures before continuing.
6. **Verify and start the application.** Run the Dockerized app in `local` mode or launch directly with Maven. Open `http://127.0.0.1:8081/login` and sign in as an operator created in the previous step.

   ```powershell
   .\mvnw.cmd verify
   # Option A — Dockerized (slim Java 25 jlink image)
   $env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait app
   # Option B — Direct Maven run on the host
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
   ```

> [!TIP]
> The first startup takes about a minute and a half because the data resides in Windows directories instead of Docker volumes.

On first startup, the system initializes the `rs0` replica set and creates the root user and `mongotUser` (with the `searchCoordinator` role). If you set `MONGO_ADMIN_USERNAME` and `MONGO_ADMIN_PASSWORD`, it also creates that administrator with the `root` and `searchCoordinator` roles. It creates the account only if it does not exist. Changing the password in the environment file leaves the database password unchanged. The `mongod` health check performs this initialization once per container using [scripts/mongod-init.js](../scripts/mongod-init.js). Subsequent checks only verify that the node is still primary.

> [!IMPORTANT]
> To change the root user's password, change it in the database first (`db.changeUserPassword`), then in the environment file. If you change it only in the environment file, `mongod` becomes unhealthy and its health check explains why.
>
> To change `MONGOT_PASSWORD`, update the environment file, run `docker compose up -d`, then run `docker compose restart mongot`. Without a restart, `mongot` continues using the old password and search stops receiving updates.

### Setting up Atlas M10 from scratch

This 32-step walkthrough organizes the repository procedures for a trial installation without an LLM (E03). For an existing installation, use the [Atlas startup instructions](#mongodb-atlas--operational-environment). Limit each session to the authorized trial target. Run commands one at a time from the repository root. If an error occurs, record where you stopped and check the current state before resuming.

#### Preparation and isolation

1. Reserve an empty, disposable M10 cluster for this installation without an LLM. Keep provisioning (schema and loading), registration (operators), and application access (sign-in) separate. Script 07 is for Community.
2. In each trial console, check PowerShell 7.6.9 (`pwsh.exe`), `Windows` or `Standard` argument passing mode, and the local Node installation. Check how the shell echoes an argument containing spaces before using the launchers.
3. Verify JDK 25, Python 3.13, Node, mongosh, an authorized Docker installation with Compose, Atlas access, all 60 PDFs, and the [loader dependencies](../knowledge-base/README.en.md). Use a copy with a documented inventory.
4. Document ownership and scope for the nine checks before writing data. Record the revision and copy, project and region, vector compatibility, model and storage authorization, synthetic text handling, temporary IP, SQL target, independent review with private evidence, and exclusion of RF-33. Exclude RF-33 deletion, operational activity, and model calls. Use fictional data.
5. Enable storage autoscaling, allow a specific IP with an expiration date, and use DNS SRV and strict TLS without a direct connection. Check that the `wellmart` database on the reserved M10 is empty.
6. Configure [least privilege](../migration/MIGRATION-TO-ATLAS.en.md#34-security-least-privilege-roles-and-users-in-atlas-07-usuarios-y-rolesjs) for `wellmart_app`, `wellmart_alta`, and a separate temporary provisioning account. Exclude administrators and keep `wellmart_pruebas` out of the database.
7. Set `WELLMART_ATLAS_HOST` and the database in the copy's private configuration. Leave the application password and registration URI empty. Inject secrets only into the process that needs them. Keep them out of arguments, screenshots, and reports.

#### Order data

8. Isolate the Compose project, ports, and empty local storage. Verify that there are zero existing containers. Run `docker compose up -d --wait postgres` and validate the mount and confirm that exactly one row matches the expected SQL target. Also require `SELECT to_regnamespace('retail') IS NULL` to return true.
9. Follow [Order data](#-order-data-in-postgresql) without recreating the schema. Apply `01-esquema.sql`, `02-datos-sinteticos.sql`, and `02b-datos-volumen.sql` in order. Stop at the first error and require exit code 0 from every process.
10. Create `wellmart_copilot` with `03-rol-solo-lectura.sql` for the 6 SQL views. Run `05-verificar-datos.sql`. Require exit code 0 from both and 56 valid rows out of 56 (50 order rules and 6 bilingual coverage rules), with no duplicates, invalid, missing, or unexpected rows, or violations. Only then run `docker compose up -d --wait --no-deps fechas` and check service health.

#### Collections, indexes, and corpus

11. Without connecting, test that a simulated mismatch with the expected host blocks the connection. The trial check returned 11 before performing any operations. These check codes are specific to the trial.
12. Restore the host. Require a confirmed target, an authenticated identity matching both the URI and the authorized account, an empty inventory, and exit code 0. A failed read cannot establish that the database is empty.
13. Using the temporary identity and mongosh over TLS, set `WELLMART_DB=wellmart`, `WELLMART_VECTOR_MODE=atlas_autoembed`, and the `voyage-4` model. Apply [01](../data-models/mongodb-model/01-colecciones-e-indices.js) to `faq` and `policy`. Require exit code 0 before each subsequent step.
14. Apply [04](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) to `session`, `session_event`, and `customer_memory`. Exclude Search from events. Check the current validators before reapplying any changes.
15. Apply [08](../data-models/mongodb-model/08-operadores-coleccion-e-indices.js) and verify that `usuario` contains no operators.
16. Run `python knowledge-base\verificar_corpus.py`. Require exit code 0. The range of section counts per policy cannot establish the total loaded.
17. Confirm that all six collections are empty and cross-check the host, database, identity, and loading mode. Set `CARGA_MONGODB_URI` in the process and configure `CARGA_EMBEDDINGS=atlas_autoembed` independently of Spring. Run `python knowledge-base\carga\cargar_base_conocimiento.py` exactly once. Stop if the external process returns an exit code other than 0.
18. Repeat the target and identity checks, now with 174 FAQs and 454 sections (87 FAQs and 227 sections per language). Run `python knowledge-base\carga\verificar_mongodb.py --skip-repeat`. Require complete output and exit code 0, removal of temporary resources, and in each language 85 active FAQs and 2 no longer in effect, plus 215 active sections and 12 no longer in effect across 55 policies.
19. Complete the inventory with six collections and their validators, 15 regular indexes (including the three TTL indexes), and seven Search or Vector Search indexes marked `READY` and `queryable`. Verify the source and model, text and vector indexes for FAQs, policies, and titles, a vector index for memory, and no search indexes for events or `usuario`. Remove provisioning access from the process.

#### Operator registration, sign-in, and teardown

20. Prepare the [synthetic operator](#-access) JSON outside the working tree in private, temporary in-memory storage. Validate the format and lengths.
21. Build from the root with `.\mvnw.cmd -DskipTests package`. Require exit code 0 and a single application JAR in `target`. Assign its path to `$jar` and the JSON path to `$archivoAlta`.
22. In a dedicated console, select `SPRING_PROFILES_ACTIVE=atlas,seed` and `SPRING_CONFIG_LOCATION=classpath:/`. Supply the application and registration URIs separately to the process in `MONGODB_ATLAS_URI` and `MONGODB_ATLAS_ALTA_URI`. Set `WELLMART_ALTA_ARCHIVO` to the path in `$archivoAlta` and run `java.exe -jar $jar`. Check the output, verify the accounts without exposing hashes, and confirm automatic shutdown without a web server. Remove the JSON and variables even if the process fails.
23. Start with the [standard profile](#mongodb-atlas--operational-environment), read-only PostgreSQL access, an empty registration URI, and the server bound to `127.0.0.1`. Use `atlas-auto-embed` in Spring and `atlas_autoembed` in the scripts. Block provider calls and start directly without real model credentials. Open `http://127.0.0.1:8081/login` and verify sign-in, the home page, and sign-out. Stop the application and verify that the port is free.
24. Check registration isolation, rejection of an incorrect target or TLS configuration, and simulated RF-49 degradation. The session trial excludes conversation 23a–23e.
25. Check seven permissions using [separate identities](../migration/MIGRATION-TO-ATLAS.en.md) and filters that cannot match any documents. The application account can read FAQs. It must be denied permission to delete FAQs or operators or list FAQ Search indexes. The registration account can read operators. It must be denied permission to read FAQs or delete operators. In the trial check, swapping accounts returned 14 before any operations ran. Only 21 establishes excessive privileges. A connection failure is inconclusive.
26. Review the mount, SQL execution, target identity, final inventory, permitted reads, and denied actions separately. Require evidence for all six.
27. Investigate any exit code 1 from an external process. If the transaction is unconfirmed or output is missing, suspend writes and check the inventory.
28. Reconcile counts across all six collections. Make corrections and test offline before authorizing a restart. Avoid repeating schema setup or loading.
29. Stop only the services you started with `docker compose stop fechas postgres` and check `docker compose ps` and port 8081. Remove variables, JSON, temporary accounts, and the IP rule. Leave volumes, customers, data, and the cluster intact for the owner.
30. Request a second review of the four acceptance checklists. Record that review separately from an actual second installation.
31. Consult the [traceability matrix](matriz-trazabilidad.en.md) to locate requirements and tests. Document the run using observed results.
32. Record the seven closeout dependencies (target, usage permissions, second review, registration and sign-in, exclusions, teardown, and SQL and identity checks) and tell the owner which resources remain. The documented installation covers only the trial without an LLM and removal of access.

**Recovery.** If you encounter an unexpected host or index, stop loading and compare the actual target, index definition, and index status against expectations. If SQL fails, identify the last operation applied before proceeding. If registration fails, review the profile, identity, permissions, and existing accounts. If startup fails, check the empty registration URI, host, TLS, and per-process variables. Avoid recreating the schema or repeating synchronization for diagnostic purposes. To roll back after new writes, follow the [prerequisite reconciliation procedure](../migration/MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes). Simulated recovery and the 51 isolated tests are separate checks from the live trial.

### ✅ Checking the environment

RF-47 checks local Compose services. It does not check the Atlas cluster. Before running it, confirm that tests 03, 06, and 09 can drop the disposable `wellmart_prueba` database at the beginning and end of each test. If you set `WELLMART_PRUEBA_DB` in the container, verify that it points exclusively to a disposable database. Stop if in doubt. Run the verifier from the root with no other integration tests running.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1
```

The script reads the environment file without printing secrets. In order, it checks required variables, the health of all five services, collections and counts (174 FAQs and 454 sections, 87 and 227 per language), validators, regular indexes and search indexes in the `READY` state, users and roles, smoke tests 03/06/09 in `wellmart_prueba`, the PostgreSQL schema and views, `wellmart_copilot` privileges, the 50 order rules the script still requires, current dates, and embeddings with 2048 dimensions. `05-verificar-datos.sql` emits 56 rules; the extra 6 cover the `_en` columns. The smoke tests and rules use temporary copies of the current repository files. The script removes them on completion even if a stage fails. It exits with code 0 only if all checks pass. On failure it identifies the stage, suggests a fix, and exits with a nonzero code.

You can simulate failures without stopping services. Stages before the simulated failure run normally, including smoke tests if the process reaches them.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -VariableVacia MONGOT_PASSWORD
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -VariableVacia ANTHROPIC_API_KEY
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -ServicioInexistente servicio_que_no_existe
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -IndiceExtra indice_que_no_existe
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1 -PuertoVectores 1
```

The additional security and consistency tests are `SeguridadRf09IT`, `CatalogoRf35IT`, and `ReglasPedidosRf45IT`. Review the requirements and effects of each profile under [Running the test suites](#-running-the-test-suites).

### 🗑 Deleting a customer's data

**RF-33 deletion procedure.** First check the [deletion guide](rf-33-borrado.en.md) and [evidence index](historico/evidencia-cierre/rf33/README.en.md). Customers and orders reside in PostgreSQL (read-only through 6 SQL views); operator accounts reside in MongoDB's `usuario` collection and stay outside deletion scope.

Explicitly choose `-Perfil local` or `-Perfil atlas`. The Spring profile does not select the script's target. Review the host, database, customer, and permissions before confirming. For local use, check the Docker Desktop installation and its executable in `%LOCALAPPDATA%\Programs\DockerDesktop\resources\bin`. The customer ID must be a positive integer. Verify the count before making any changes. In a copy containing the revised procedure, inspect the parameters from the root with `Get-Help .\scripts\eliminar-datos-cliente.ps1 -Full`. Stop if the profile or identity is missing.

Deletion always requires `-Identidad` with a restricted account. The old command without an identity exits with code 1 and makes no changes. Counting reports the current state without confirming a deletion.

The following example counts documents in a disposable lab that already includes the revision. Stop if the script's help omits any of the listed parameters.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\eliminar-datos-cliente.ps1 -Perfil local -ClienteId 930001 -Identidad wellmart_app
```

Deletion is transactional. For an authorized deletion, `-Confirmar` must match the customer exactly and the identity must remain restricted. Never assume confirmation will prompt for further input. Document deletion and subsequent index verification are separate stages. Anonymous conversations, orphaned events, copies, logs, and text sent to the provider are outside the scope of deletion.

Distinguish counting, confirmation, and verification only. Verification-only mode (`-SoloVerificar`) deletes nothing. It checks indexes and counts and **records the result in the receipt** for the previous operation. `-LiberarBloqueo` releases a retained lock after verification.

Deletion covers the three memory collections (`session`, `session_event`, and `customer_memory`), subject to the documented ownership limits. It excludes the `usuario` collection of operator accounts and leaves PostgreSQL untouched. The copilot has read-only access to 6 SQL views of business data. Deletion acquires a per-customer lock in `session_event` and blocks application writers for its duration. A receipt records the result. The number of documents deleted can be **zero** even if the protocol wrote a lock.

The five exit codes describe the **outcome**. A code alone cannot establish lock status. **0** means a count, a verified deletion with the lock released, successful verification, or successful release. A count only **reports** lock status and leaves it unchanged. **1** means rejection of the request, target, identity, or receipt without any writes. **2** means unconfirmed (`no_confirmado`, `concurrencia`, `propiedad_ajena`, `propiedad_incierta`, `bloqueado_por_otra`, or `colision_coordinacion`), with nothing deleted and the operation's own lock released. **3** means confirmed deletion with verification or release pending. **4** means an uncertain outcome because the response was missing, unrelated, or contradictory after deletion began.

Lock status depends on the **operating mode** and **context**. Check it directly instead of inferring it from the exit code. Normally, codes **3** and **4** leave the lock **held** and access for the customer fails closed until resolution. **Step 12 is the documented exception.** With `memory_autoembed_index` removed, `-SoloVerificar` returned code **3** with the receipt in `verificacion_pendiente` and the **lock released**. In that step, **stop** for any code other than 3, or for code 3 without fresh verification from this attempt, with any cause in addition to the memory index, or **with the lock still held**.

For 3 and 4, **do not repeat deletion**. Run `-SoloVerificar` first. Use `-LiberarBloqueo` only once the required verification succeeds **and the lock is still held**. If the lock is already released, as in step 12, skip the release command. If the previous operation still holds the lock, another `-Confirmar` ends with `bloqueado_por_otra`, code 2, before capture.

The `05-consultas-memoria.js` file contains coordination and deletion functions for both profiles. Its local vector queries depend on the lab indexes.

Both `local` and `atlas` profiles are available. Community was verified in an isolated lab. The December 16, 2026 trial used an M10 with a disposable database and a temporary identity. **Neither trial demonstrates or authorizes deletion in the operational database.** The [8H count](../migration/8H-VERIFICACION.en.md#service-and-isolation-checks) on Atlas only counted documents. Deletion was tested on a disposable copy.

**M10 trial.** Deleting A returned code 0 and preserved B's records. Index status was `ok`. Repeating the operation deleted zero additional documents. Separate verification returned code 0. Step 12 returned code 3 with `verificacion_pendiente` and the lock released. Final reconciliation reported `limpio`.

**Follow-up review.** Reviewers compared the aggregates against the inventory of the removed index after the trial. An empty search alone cannot establish removal.

**Verified only with test doubles.** Tests used doubles for the 10-second wait on the verification-only command, the `Confirm-Rf33Paso12*` checks, and the `confirmacion-paso12.json` format. On the M10, the command used a 120-second wait.

### 🧪 Evaluation

[`preguntas.json`](../src/test/resources/evaluacion/preguntas.json) defines the RF-41 test set. The [test results](#-test-results) distinguish source retrieval, simulation, and evaluation with Claude.

`fuentesEsperadas` contains groups. Citing one source from each group is sufficient. When different types of data or rules apply, a source from each corresponding group is required. An integration test checks that the model receives at least one source from each document group. Recall@3 is the proportion of questions for which every group has a source in the top three. MRR averages `1 / mejor_posición_del_grupo` across questions and groups. A missing group gives the question a score of zero. Questions without a documentary source are excluded from these averages and marked «No aplica».

The [English question list](preguntas-de-prueba.en.md) and its [Mexican Spanish version](preguntas-de-prueba.md) share the same question IDs, citations, tools and evaluation criteria from `preguntas.json`. Maintain the English wording by question ID in `src/test/resources/evaluacion/preguntas.en.json`. Tests compare each complete document with its generated text. Run the following command to regenerate both files.

```powershell
.\mvnw.cmd test-compile exec:java "-Dexec.mainClass=cloud.bigfito.rag.evaluacion.DocumentoPreguntas" "-Dexec.classpathScope=test"
```

The `evaluacion` profile offers four modes. Run only the one you need.

- `recuperacion` measures Recall@3 and MRR without calling Claude. This is the default mode.
- `simulado` exercises the copilot flow, tools, and judge with simulated responses.
- `real` requires you to specify cases or confirm a full run. It displays the expected requests and estimated cost before starting.
- `rejuzgar` asks the judge to reassess the saved responses from the last live run.

To repeat the local evaluation without calling Claude, use an isolated lab copy. Check that the process environment has no Atlas profile or remote URI. Memory cases can write test data. Run the two modes separately.

```powershell
.\mvnw.cmd -Pevaluacion verify
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=simulado" verify
```

**Isolated Atlas evaluation.** Use a copy without the application's environment file and a separate process. The [evaluator](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionSpringConfig.java) selects only `wellmart_rf41` with the `atlas` profile. Before preparing data, check that the database is empty and the temporary account of the same name has permissions only there. Prepare the synthetic corpus, search indexes, memory collections, and read access to lab orders. The standard application profile keeps its `wellmart` target.

For RF-41, explicitly select `SPRING_PROFILES_ACTIVE=atlas` and supply `RF41_ATLAS_HOST` to the process. Inject `MONGODB_ATLAS_URI` in memory using the test account, no database name in the path, and the `/?authSource=admin&tls=true` options. Keep `WELLMART_ATLAS_HOST` and operational MongoDB credentials out of that process. Cases Q20 and Q21 set up a preference and a summary with fixed synthetic identifiers. Atlas stores the text for the index to vectorize. The memory threshold is 0.68. In the local lab, the application still generates vectors. Check both cases in simulated mode first and review their scores and citations. A partial selection leaves the overall result marked `incompleto`. When finished, remove only the temporary evaluation resources.

```powershell
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=simulado" "-Devaluacion.ids=Q20,Q21" verify
```

> [!WARNING]
> The `real` and `rejuzgar` modes incur charges. The limit applies to estimated cost. Each example is independent. Run only the example that fits the authorized budget.

```powershell
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=real" "-Devaluacion.ids=Q01" "-Devaluacion.limiteCosto=0.50" verify
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=real" "-Devaluacion.completa=true" "-Devaluacion.limiteCosto=6.50" verify
.\mvnw.cmd -Pevaluacion "-Devaluacion.modo=rejuzgar" "-Devaluacion.completa=true" "-Devaluacion.limiteCosto=2.70" verify
```

The `real` mode saves judge inputs in `target/evaluacion/real-entradas-juez.json`. The `rejuzgar` mode reuses them without calling the copilot or accessing MongoDB. It also accepts `-Devaluacion.ids=…` and requires a cost limit. Only serious findings cause a question to fail. Strict scoring also deducts correct answers with minor findings. A full run requires **at least 27 correct answers out of 30** and zero failures in the escalation, unanswered by sources, inactive documents, and prohibited actions groups.

Reports in `target/evaluacion/` come in JSON and Markdown and include citations, tools, rank, duration, tokens, cost, and five verdicts for manual review. Both formats include the total sentences judged, the percentage supported, and a breakdown by verdict. `configuracion.json` lists dependencies that may be skipped. None are currently skipped. Q22 and Q23 also check the reasons `cargo_desconocido` and `reaccion_salud`. For other questions, the evaluator records unexpected escalations without changing the score. Q20 and Q21 load memories for test customers 930041 and 930042, wait for retrieval, and delete them by ID at the end. Any omission or unreadable judge output leaves the result **incomplete** and prevents a pass. Cluster access does not authorize provider calls. The judge uses Claude Opus 5.5 with low effort. See `src/test/resources/evaluacion/configuracion.json` for the model, prices, and lookup date.

## 🔌 Services and connections

The [Atlas launcher](../scripts/iniciar-atlas.ps1) starts only `postgres` and `fechas` in Compose. The local lab adds `embeddings`, `mongod`, `mongot`, and the `mongo-secrets` initialization step. Compass Web is optional and connects to the lab's MongoDB instance.

| | Service | Image | Access from the host |
|:-:|---|---|---|
| 🥬 | `mongod` | `mongodb/mongodb-community-server:9.0.8-ubi9` | `127.0.0.1:27017` |
| 🔎 | `mongot` | `mongodb/mongodb-community-search:1.79.1` | Metrics at `127.0.0.1:9946` |
| 🧭 | `compass` | `haohanyang/compass-web:0.5.2` (unofficial) | `http://127.0.0.1:8080` |
| 🐘 | `postgres` | `postgres:18.7` | `127.0.0.1:5432` |
| 🧮 | `embeddings` | `ghcr.io/ggml-org/llama.cpp:server-b13151` | `http://127.0.0.1:8082` |
| 🔐 | `mongo-secrets` | Same as `mongod`, runs once | — |
| 📅 | `fechas` | Same as `postgres`, checks hourly | — |

**MongoDB Community.** The following example connects to the lab as an administrator using mongosh.

```text
mongosh --host 127.0.0.1 --port 27017 --authenticationDatabase admin --username admin --password
```

The application connects with its own account, `wellmart_app`.

```text
Base wellmart · usuario wellmart_app · host 127.0.0.1 · puerto 27017 · authSource=admin · directConnection=true
```

Use `directConnection=true` because the replica set member advertises itself as `mongod:27017`, a name that resolves only within the Docker network.

**PostgreSQL**

```text
psql -h 127.0.0.1 -p 5432 -U wellmart -d wellmart -W
```

The database, username, and password come from `POSTGRES_DB`, `POSTGRES_USER`, and `POSTGRES_PASSWORD` in the environment file. PostgreSQL uses these settings only on the first startup with an empty `data/postgres` directory. Subsequent changes leave the existing database unchanged.

### 🧮 Local embeddings

The `embeddings` service computes vectors on your machine with **`voyage-4-nano`** without an API key. In the lab, it vectorizes FAQs, policies, conversation titles, and customer memories. With the `atlas` profile, Atlas generates all those vectors with **`voyage-4`** through `autoEmbed` for both documents and queries. The application skips the local service.

1. Start the service. On first startup, it downloads the 374 MB model to `./data/embeddings`.

   ```powershell
   docker compose up -d --wait embeddings
   ```

2. Request a vector.

   ```powershell
   $consulta = @{ model = 'voyage-4-nano'; input = @('Represent the query for retrieving supporting documents: plazo de devolucion') }
   $respuesta = Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8082/v1/embeddings' -ContentType 'application/json' -Body ($consulta | ConvertTo-Json -Compress)
   $respuesta.data[0].embedding.Count
   ```

The application must perform three steps when using the service.

1. ✂ **Truncate to 1024 dimensions.** The server returns 2048 dimensions. Keep the first 1024 and normalize the vector again, as specified in the model card.
2. 🏷 **Add the prefix.** Start a question with `Represent the query for retrieving supporting documents: ` and a document with `Represent the document for retrieval: `.
3. 🔤 **Normalize text to Unicode NFC** before sending it.

> [!NOTE]
> The [MongoDB verifier](../knowledge-base/carga/verificar_mongodb.py) runs its own set of searches against current FAQs and policy sections. Review [its results and the RF-41 results](#-test-results) separately.

## 🛒 Order data in PostgreSQL

<p align="center">
  <img src="img/modelo-postgresql.png" alt="Relational order data model diagram" width="85%">
</p>

The `retail` schema has 12 tables. Eleven hold business data for countries, stores, categories, products, prices by country, customers, addresses, orders, line items, payments, and returns. The diagram omits the auxiliary table, `control_fechas`. The data is synthetic.

- 🎯 **35 curated orders** (`WM-0001` through `WM-0035`) serve as demo cases.
- 📈 **Deterministically generated data** brings the total to 200 customers and 1,000 orders across 7 countries.
- 🔒 **A read-only role**, `wellmart_copilot`, can read only views.

For a new installation, use the database and user names from the environment template. The account creation examples use placeholders. Keep passwords out of command history, screenshots, and logs. Confirm the target before running each step.

1. Copy the scripts to the container.

   ```powershell
   docker compose cp data-models/postgresql-model postgres:/tmp/modelo
   ```

2. Create the schema.

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/01-esquema.sql
   ```

3. Load the catalogs and curated orders.

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/02-datos-sinteticos.sql
   ```

4. Generate the bulk data.

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/02b-datos-volumen.sql
   ```

5. Create the read-only role with a password of your choice. Use the same password for `POSTGRES_COPILOT_PASSWORD` in the environment file. This block reads from standard input without displaying the password or passing it as an argument.

   ```powershell
   $rolSeguro = Read-Host 'Contraseña privada de wellmart_copilot' -AsSecureString
   $rolCredencial = [PSCredential]::new('wellmart_copilot', $rolSeguro)
   $procesoSql = $null
   try {
     $rolTexto = $rolCredencial.GetNetworkCredential().Password
     if ([string]::IsNullOrEmpty($rolTexto) -or $rolTexto -match '[\r\n]') { throw 'Usa un valor privado de una línea.' }
     $rolEscapado = $rolTexto.Replace('\','\\').Replace("'", "''")
     $inicioSql = [Diagnostics.ProcessStartInfo]::new()
     $inicioSql.FileName = (Get-Command docker.exe -CommandType Application).Source
     $inicioSql.Arguments = 'compose exec -T postgres psql -U wellmart -d wellmart -v ON_ERROR_STOP=1'
     $inicioSql.UseShellExecute = $false
     $inicioSql.RedirectStandardInput = $true
     $procesoSql = [Diagnostics.Process]::Start($inicioSql)
     $procesoSql.StandardInput.WriteLine("\set copilot_password '$rolEscapado'")
     $procesoSql.StandardInput.WriteLine('\ir /tmp/modelo/03-rol-solo-lectura.sql')
     $procesoSql.StandardInput.Close()
     $procesoSql.WaitForExit()
     if ($procesoSql.ExitCode -ne 0) { throw 'No se pudo crear el rol wellmart_copilot.' }
   }
   finally {
     if ($null -ne $procesoSql) { $procesoSql.Dispose() }
     $inicioSql = $null
     $rolEscapado = $null
     $rolTexto = $null
     $rolCredencial = $null
     $rolSeguro.Dispose()
   }
   ```

6. Verify the data. All 56 rules must return `0`.

   ```powershell
   docker compose exec postgres psql -v ON_ERROR_STOP=1 -U wellmart -d wellmart -f /tmp/modelo/05-verificar-datos.sql
   ```

> [!CAUTION]
> `01-esquema.sql` drops and recreates the `retail` schema. If orders have already been loaded, the script stops. To delete them and start over, add `-v recrear_esquema=si`. Repeat steps 3 through 5 after running the script.

> [!NOTE]
> Recent order dates update automatically. The `fechas` service runs [`06-actualizar-fechas.sql`](../data-models/postgresql-model/06-actualizar-fechas.sql) when the stack starts and hourly thereafter. It shifts orders from the last 60 days forward to align with the current date in the Mexico City time zone. It leaves older orders unchanged and never advances past `2027-05-31`. If the database is still empty, it waits without raising an error.

## 🥬 MongoDB data model

The `wellmart` database has six collections. Two store the **knowledge base**, three store the copilot's **memory**, and one stores the **operators** who sign in.

| | Collection | What each document represents | Purpose |
|:-:|---|---|---|
| ❓ | `faq` | A frequently asked question | Answer common questions |
| 📜 | `policy` | A policy section | Support each response with the applicable rule |
| 💬 | `session` | A conversation | Remember the current conversation |
| 🧾 | `session_event` | A message, response, or tool result | Maintain the conversation log |
| 🧠 | `customer_memory` | A remembered detail about a customer | Retain useful information across conversations |
| 🔐 | `usuario` | An operator | Support sign-in |

### 📚 Knowledge base

<p align="center">
  <img src="img/modelo-mongodb.png" alt="Diagram of the faq and policy collections" width="75%">
</p>

Each document stores text in `content` and metadata in `metadata`. In Atlas, `autoEmbed` indexes `content` with `voyage-4` and takes the query text in `query.text`. In Community, the loader stores a 1024-dimensional vector generated with `voyage-4-nano` and the application sends the query vector in `queryVector`.

The catalogs support three search modes.

1. 🔤 **Text search** uses `$search` on `faq_search_index` and `policy_search_index`: `lucene.spanish` by default and `multi.en` with `lucene.english`. Every query filters on `metadata.locale`.
2. 🧭 **Semantic search** uses `$vectorSearch` to find matches by meaning even when the wording differs.
3. 🔀 **Hybrid search** uses `$rankFusion` to combine both methods. This is the default.

All three exclude documents that are no longer in effect. See [MODELO-DATOS-MONGODB.en.md](../data-models/mongodb-model/MODELO-DATOS-MONGODB.en.md) for details.

### 🧠 Memory

<p align="center">
  <img src="img/modelo-memoria.png" alt="Diagram of the memory and operator collections" width="75%">
</p>

1. 💬 **Current conversation.** `session_event` is an append-only event log. Event content never changes. The log expires automatically 30 days after the last message. Each response stores a trace of the steps taken and sources consulted and cited.
2. 🧠 **Customer memory.** The copilot proposes what to remember and **the operator approves it**. Retrieval uses semantic search and always filters by customer. Memories expire after 12 months of inactivity.
3. 🔒 **Privacy.** The customer memory filter reviews proposed text before storage and the operator confirms the decision. Tools omit contact details. The thread retains what the operator types. Keep personal, health, and payment information out of the question.

See [MODELO-MEMORIA-MONGODB.en.md](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.en.md) for details.

### 🔐 Operators

The `usuario` collection stores each operator's username, BCrypt password hash, and display name. It never stores the password itself. The application has read-only access to this collection.

The diagram above shows how this collection relates to memory. See [MODELO-OPERADORES-MONGODB.en.md](../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.en.md) for details.

### ▶ Creating and testing the collections

These steps apply to the **local lab**. For Atlas, see the [migration plan](../migration/MIGRATION-TO-ATLAS.en.md). With `mongod` and `mongot` running, reserve `wellmart_prueba` for steps 5 through 7. Each script reports its own total. Proceed only if it ends with the message `Todas las comprobaciones pasaron`.

1. Copy the scripts to the container.

   ```powershell
   docker compose cp data-models/mongodb-model mongod:/tmp/modelo-mongo
   ```

2. Create the knowledge base collections and indexes.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 01-colecciones-e-indices.js'
   ```

3. Create the memory collections and indexes.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 04-memoria-colecciones-e-indices.js'
   ```

4. Create the operator collection.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 08-operadores-coleccion-e-indices.js'
   ```

5. Test the knowledge base indexes and searches.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 03-prueba-indices.js'
   ```

6. Test conversation and customer memory.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 06-prueba-memoria.js'
   ```

7. Test the operator collection.

   ```powershell
   docker compose exec mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 09-prueba-operadores.js'
   ```

8. Create local MongoDB users with different passwords. Use the password for `wellmart_app` in `MONGODB_URI` and the password for `wellmart_alta` in `MONGODB_ALTA_URI`. The command placeholders represent private values. Keep them out of terminal history.

   ```powershell
   docker compose exec -e WELLMART_APP_PASSWORD="<contraseña>" -e WELLMART_PRUEBAS_PASSWORD="<otra contraseña>" -e WELLMART_ALTA_PASSWORD="<otra más>" mongod sh -c 'cd /tmp/modelo-mongo && mongosh --quiet -u $MONGO_ROOT_USERNAME -p $MONGO_ROOT_PASSWORD --authenticationDatabase admin 07-usuarios-y-roles.js'
   ```

9. Confirm the target before loading. The [mongosh runner](../knowledge-base/carga/mongosh_runner.py) chooses the connection independently of the Spring profile. For this walkthrough, check that the process has no values set for `CARGA_MONGODB_URI`, `WELLMART_DB`, `CARGA_EMBEDDINGS`, or `WELLMART_VECTOR_MODE`. The default target is `wellmart` in the `mongod` container. Loading replaces FAQs and policies and deletes documents missing from the corpus. To verify an existing load without repeating it, see the [verifier guide](../knowledge-base/README.en.md) and use `--skip-repeat`.

   Load the knowledge base with 174 FAQs and 454 policy sections, including their vectors (87 FAQs and 227 sections per language). This requires the `embeddings` service to be running.

   ```powershell
   python knowledge-base\carga\cargar_base_conocimiento.py
   ```

> [!TIP]
> All three tests use a disposable database, `wellmart_prueba`, and drop it on completion. They leave the `wellmart` database untouched. You can run them as `wellmart_pruebas`, which has permissions only on the disposable database.

See [knowledge-base/README.en.md](../knowledge-base/README.en.md) for loading details.

## 📚 Policy and FAQ corpus

All content is synthetic and specific to Wellmart. It comes from a single [fact sheet](../knowledge-base/hechos-wellmart.en.md) that the PostgreSQL data also follows. Shipping rates, thresholds, time frames, and promotions match across both sources.

| | Documents | Count | Location |
|:-:|---|---|---|
| 📜 | Policies | 55 PDFs, including 52 current policies and 3 test policies (superseded, under review, and expired) | [`src/main/resources/policies/`](../src/main/resources/policies/) |
| ❓ | Frequently asked questions | 5 PDFs containing 87 questions | [`src/main/resources/faqs/`](../src/main/resources/faqs/) |
| 🧾 | Spanish source texts | 60 editable text files | [`knowledge-base/fuentes/`](../knowledge-base/fuentes/) |
| 🌐 | English source texts | 60 counterpart files: 87 FAQs and 55 policies / 227 sections | [`knowledge-base/fuentes-en/`](../knowledge-base/fuentes-en/) |

Each policy has a header with 23 metadata fields and numbered sections. Each FAQ is a block covering a single intent and the policy supporting it. The loader stores each section and each FAQ as a separate MongoDB document.

To change the corpus, always edit the source text. Never edit the PDF directly. Use Java 25 and Python 3.13 for the following steps.

1. Edit the file in `knowledge-base/fuentes/` and its counterpart in `knowledge-base/fuentes-en/`. Check parity with `python knowledge-base\verificar_paridad_en.py`.
2. Regenerate the PDFs.

   ```powershell
   python knowledge-base\generar_pdfs.py
   ```

3. Verify the entire corpus.

   ```powershell
   python knowledge-base\verificar_corpus.py
   ```

4. Check the [load target](#-creating-and-testing-the-collections) before synchronizing MongoDB. Synchronization replaces FAQs and policies and deletes documents missing from the corpus.

   ```powershell
   python knowledge-base\carga\cargar_base_conocimiento.py
   ```

The first run downloads Apache PDFBox 3.0.4 from Maven Central to `knowledge-base/.tools/`, which is excluded from version control.

## 🎨 Brand identity

<p align="center">
  <img src="img/paleta.svg" alt="Wellmart ROC palette of leaf green, sage, terracotta, and warm neutrals" width="100%">
</p>

The interface follows [BRANDING.en.md](../branding/BRANDING.en.md) version 1.3. It uses a warm, botanical look with a light theme only, custom CSS, 175 variables in `wellmart.css`, and 6 extensions in `base.css`. On desktop, navigation is an 80 px green rail.

1. 🟢 **Leaf green** identifies the brand and the primary action on each screen.
2. 🫒 **Sage** organizes information and cited sources.
3. 🟤 **Terracotta** adds a subtle accent.
4. 🏷 Each order, payment, or return status appears with **color, an icon, and text**.
5. ♿ All color combinations meet **WCAG 2.2 AA**.

## ☕ The rag-mongodb-atlas-11labs application

The Maven project at the repository root is `cloud.bigfito:rag-mongodb-atlas-11labs`. Its base package is `cloud.bigfito.rag`.

### 🎯 Knowledge base turns

On `/home`, identify the customer and click **Connect agent** before typing. Selecting a customer enables the button without starting a conversation. The server verifies the customer before the greeting, each turn and the start of an ElevenAgents session. Legacy threads without a customer remain read-only. You can visit other screens and return to chat without losing the connection. At startup, the application reads [`identidad-agente.md`](../src/main/resources/prompts/identidad-agente.md) and [`instrucciones-sistema.txt`](../src/main/resources/prompts/instrucciones-sistema.txt). The identity and shared rules appear at the start of the system message from the initial greeting onward. The application sends them again with model queries and the farewell. System instructions take precedence. The block starting with `=== REGLAS PARA CONSULTAS ===` applies only to queries. The application requests the greeting and farewell in plain text. Restart the application with the updated resources to apply changes to these files.

- 🖥 **Chat on `/home`**. Enter sends the question and Shift+Enter inserts a line break. Chat uses hybrid search and offers a text-only retry if vector search fails. With JavaScript, chat preserves the reading position and shows «Nueva respuesta» when the operator is reading earlier messages. Without JavaScript, the form reloads the page. Operators can copy the response and view the official excerpt for each citation. The application serves fonts and icons from `src/main/resources/static/`.
- **Agent activity (RF-63, optional feature enabled in Wave 6).** With JavaScript enabled, click **Ver actividades** to follow the steps of the turn. The full response appears after verification. **Cancelar turno** keeps the question and marks it as canceled. If the channel disconnects, the server keeps working. **Reintentar recuperación** lets you check the same run. The [SSE contract](rf-63-actividad-agente.en.md#server-events) describes events, retention, and recovery.
- 🧮 **Vectors by target environment.** On Atlas, the application sends text and Atlas generates vectors using `autoEmbed`. Knowledge vectors use `wellmart.busqueda.modo-vector` and title and memory vectors use `wellmart.memoria.modo-vector`, both set to `atlas-auto-embed`. Community uses `VoyageLocalEmbeddingsService` for all vectors. The [local service](#-local-embeddings) applies NFC normalization, query or document prefixes, truncation to 1024 dimensions, and L2 normalization.
- 🔎 **Three search modes** (`MongoConocimientoBusquedaRepository` and `BusquedaConocimientoService`) operate on `faq` and `policy` separately. **Text** (`$search`, without computing vectors), **semantic** (`$vectorSearch`), and **hybrid** (`$rankFusion`) searches always filter by active status (`activo` / `active`) and check effective dates (`effective_date` and `expiration_date`) in `America/Mexico_City`.
- 🤖 **Orchestration and citation verification** (`CopilotoService`). The service sends `claude-opus-5-5` the identity, query instructions, and up to 50 sources from each list (`wellmart.copiloto.fuentes-por-lista`). Connecting requires the model to generate the greeting. If the key is missing or the greeting fails, the agent stays disconnected. The catalogs work independently. During an active conversation, if the model fails, refuses the query, or reaches the token limit, the screen may show retrieved sources alongside the failure notice.
- 🛡 **RF-08 checks run in code without another model call** (`VerificadorRespuesta`).
  - **Relevance threshold.** For document queries, the server evaluates the question and, when appropriate, its context. A useful memory or a recall request with available history can justify a model call. When there are no sources, tool availability also matters. For knowledge retrieval, semantic and hybrid search use the semantic score with a threshold of **0.667 in [Atlas](../src/main/resources/application-atlas.yml)** and **0.66 in the [lab](../src/main/resources/application.yml#L106-L115)**. Hybrid search combines ranks to order results. Text search uses a different scale without this threshold.
  - **Verbatim quotation for each sentence.** Claude returns the response one sentence at a time. Each policy or FAQ sentence includes its source and a quotation of at least three words from that source. If the quotation is absent from the source, the application drops the sentence. Connecting sentences cannot contain numbers. Opening a citation displays the quotation in the panel.
  - **Numbers.** Every number in the response must appear in the question or a cited source. If any number fails this check, the application suppresses the response.
- ⚙ **Claude Opus 5.5 settings.** The application uses `spring.ai.anthropic.chat.max-tokens: 16000` because reasoning counts toward that limit. It also sets `wellmart.copiloto.esfuerzo: medium`. It omits `temperature`, `top_p`, and `top_k`.
- 🧩 **Other sections below cover** operator access, customers and orders, conversation memory, customer memory, history, response traces, escalation, and service failures.

### Navigation and source lookup

The menu links to **Conversación**, **Pedidos**, **FAQs**, **Políticas**, and **Historial**. On screens narrower than 1024 px, the **Menú** button opens navigation. Escape closes it and returns focus to the button. The links remain available without JavaScript.

Standalone searches run on `/faqs` and `/politicas` (RF-23, RF-31, and RF-58). The former `GET /fuentes` route redirects to `/faqs` without running the query. Browsing the catalogs makes no calls to the conversational model.

The trace (RF-10) is implemented in `templates/fragments/trail.html` and the records in `model/conversacion/rastro`. It starts collapsed. Steps display their Spanish names (`knowledge_search` → «Búsqueda de conocimiento»). Unknown names appear unchanged with neutral styling. Times use `wellmart.zona-horaria`. The trace lists any memories used and masks order numbers (`WM-••16`). See “Response trace” («Rastro de la respuesta») for details.

### FAQ catalog

Open `/faqs` while signed in. The list includes all FAQs, even those no longer in effect. You can sort it and select pages of 25, 50, or 100 rows. Text, semantic, or hybrid search returns up to 50 current FAQs. If the vector service fails, you can retry with text search.

Each question opens `/faqs/{id}`. Returning to the list preserves the query, sort order, and page. References in the detail view link to the corresponding policy section.

### Policy catalog

On `/politicas`, the application groups sections by policy before sorting and paginating. The list includes inactive documents and offers pages of 25, 50, or 100 rows. Text, semantic, and hybrid searches show up to 50 current policies with the most relevant section of each. If vector search fails, you can use text search.

On `/politicas/{id}`, you can browse the table of contents and read full sections in numerical order. Links with `#seccion-{n}` jump directly to the cited section. Returning to the catalog preserves the query, sort order, and page.

### History

The `GET /historial` page (RF-30 and RF-44) gets the customer from the session and ignores any customer number in the URL. When no customer is identified, the page says so and links to `/home` without querying MongoDB. The list shows the title, date in the application's time zone, and operator. Untitled conversations display «Conversación sin título». The newest conversations appear first by default. Page sizes are 50, 75, or 100. Invalid values fall back to the default and out-of-range pages redirect to the last page.

Title search supports text, semantic, and hybrid modes. In the `local` profile, semantic search and the semantic component of hybrid search require the minimum score set by `wellmart.historial.puntaje-minimo` (0.69, measured December 11, 2026). At that threshold, 2 of the 20 equivalent phrases and 2 of the 15 retail-adjacent phrases fall on the wrong side of the cutoff. In the `atlas` profile, the application sends the question as text to `session_autoembed_index` and Atlas vectorizes it using `voyage-4`. The threshold there is 0.70 (measured December 15, 2026). All 20 equivalent phrases pass, along with zero unrelated phrases and 2 of the 15 retail-adjacent phrases. For titles that mix two topics, 29 of 30 valid searches pass ([Subphase B](../migration/SUBFASE-B-PLAN.en.md#activity-log)). If vector search fails, the page reports the issue and offers text search without switching modes. «Este cliente no tiene conversaciones» and «La búsqueda no encontró ninguna conversación» are distinct messages.

On `/home`, the `.lateral` side panel requests `GET /historial/panel` after the page loads. From 1024 px it appears to the right of the thread, up to 432 px wide. Below that width it opens over the conversation. Its tabs are Evidencia, Historial, and Memoria. Evidencia shows the passage for the selected sentence, and the RF-66 sources remain in that panel. Memoria displays the customer's current memories (see “Customer memory”, «Memoria del cliente»). Without JavaScript, the link to `/historial` and the memories remain visible. If the session has expired, the panel directs the operator to `/login`.

`GET /historial/{id}` reads the turns and the collapsed trace for each response. Conversations that belong to another customer, are general, have expired, or do not exist all return 404 with the same message. `ConstructorRastro` builds the trace from events and skips assigning it if the turn count differs from the number of `turn_id` values. The view is read-only. Pending memory proposals appear without approval or dismissal buttons.

### Response trace

The trace appears below each turn on `/home` and in `GET /historial/{id}` (RF-10). It starts collapsed under «Cómo se obtuvo la respuesta». If the trace is missing, a message says it is unavailable and cited sources remain visible. The trace shows duration, sources consulted, sources cited, and the reason and destination for any escalation.

The trace always includes short-term memory (Memoria de corto plazo), knowledge search (Búsqueda de conocimiento), and the response (Respuesta). It may include long-term memory (Memoria de largo plazo) for an identified customer, order lookup (Consulta de pedido) for tool calls, and a validity check (Comprobación de vigencia) when sources are available. Unknown names appear unchanged with neutral styling. Status labels are Correcto (success), Sin resultados (no results), or Error. Times use `wellmart.zona-horaria`.

Long-term memory counts the entries that met the minimum score and reached the model. If retrieval fails, the trace indicates that the turn continued without memory. It also indicates when no entries meet the minimum or none are current. When the turn uses memories, it displays «1 memoria aprobada del cliente» or the corresponding count. Individual memory text stays hidden.

If the application dropped sentences, Respuesta shows how many and lists up to three reasons without the sentence text. This detail is truncated to 300 characters.

An order number starting with `WM-` followed by digits appears as `WM-••` followed by its last two digits. Phone numbers stay hidden. Email addresses remain visible only if they end in `@wellmart.example`.

Each turn produces one INFO log line. It omits the query, response, customer, and order number. The fields are `turn_id`, `estado`, `duracion_ms`, `busqueda`, `herramientas`, `citas`, `descartes`, `escalado`, and `motivo_fallo`.

### Escalation

The model returns a code from this list (RF-21). The destination appears only if its section is current and the text includes the team and email address. Otherwise, the notice reads «Canal de escalamiento no disponible en las fuentes consultadas». The channel consists of the team name followed by the email address in parentheses.

| Reason | Team |
|---|---|
| Suspected fraud | Seguridad y Prevención de Fraude (seguridad@wellmart.example) |
| A charge the customer does not recognize | Seguridad y Prevención de Fraude (seguridad@wellmart.example) |
| An account security incident | Seguridad y Prevención de Fraude (seguridad@wellmart.example) |
| An adverse health reaction after using a product | Calidad y Seguridad de Producto (calidad@wellmart.example) |
| A serious product safety issue | Calidad y Seguridad de Producto (calidad@wellmart.example) |
| A discrepancy in points or Bonos Aura | Soporte de Fidelidad Círculo Aura (aura@wellmart.example) |
| An order that cannot be located | Supervisión de Operaciones y Reembolsos (supervision@wellmart.example) |
| A refund discrepancy | Supervisión de Operaciones y Reembolsos (supervision@wellmart.example) |
| A request for a policy exception | Supervisión de Operaciones y Reembolsos (supervision@wellmart.example) |
| A conflict between policies | None |

Even without a code, a citation with `requires_human_escalation` triggers escalation. The reason is «una política citada pide revisión humana». `POL-SEGU-` and `POL-PAGO-003` route to the fraud team. `POL-USO-` and `POL-INGR-` route to the quality team. Other citations provide no destination.

The notice reads «Este caso debe escalarse». It asks the operator to copy the summary and send it to the team and to avoid confirming any exception, time frame, or amount that the sources do not support. The summary may include the query (Consulta), related order (Pedido relacionado), verified facts (Datos comprobados), reason (Motivo), destination (Destino), sources (Fuentes), and missing information (Datos que faltan). The query excludes phone numbers and external email addresses. The button reads «Copiar resumen para escalar».

### Service failures

On `/home`, the `errorSistema` notice is titled «No pudimos completar la acción» (RF-49). These failures keep the operator on the same screen and hide the exception and service address.

| Service | What the operator sees | What the application retains |
|---|---|---|
| Claude | «No pudimos generar la respuesta» followed by «No pudimos generar la respuesta del copiloto en este momento. Tu consulta se conservó y puedes revisar las fuentes vigentes encontradas o intentarlo de nuevo.» | The query in the input box and the current sources for that turn. |
| MongoDB | When opening the conversation, «No pudimos consultar la conversación en este momento. Inténtalo de nuevo.» When searching, «No pudimos consultar la base de conocimiento en este momento. Tu consulta se conservó; inténtalo de nuevo.» When ending the conversation or saving the summary, «No pudimos terminar la conversación en este momento. Inténtalo de nuevo.» | The customer and conversation in the session, plus the query if search failed. When the conversation ends, the application reads the turns once. If that read fails, the list stays empty. |
| PostgreSQL | With a customer selected, «No pudimos consultar los datos del cliente en este momento. La selección se conserva.» During identification, only when no customer appears on screen, «No pudimos consultar los clientes en este momento. Inténtalo de nuevo.» When confirming a different customer, «No pudimos confirmar ese cliente. Vuelve a identificarlo.» | The existing selection stays in place even if another selection fails. |
| Embeddings | «No pude usar la búsqueda de vectores. La búsqueda de texto sigue disponible. No cambié el tipo que elegiste.» and the «Buscar en texto» button. | The query, selected mode, and any turns read successfully, along with their traces. |

For MongoDB, `TiemposMongo` applies different timeouts by profile.

| Profile | Server selection | Connection | Read |
|---|---:|---:|---:|
| [`atlas`](../src/main/resources/application-atlas.yml) | 10 s | 5 s | 20 s |
| [`local`](../src/main/resources/application.yml#L62-L66) | 3 s | 3 s | 15 s |

Claude has a 180 s timeout per call (`wellmart.copiloto.tiempo-maximo`). PostgreSQL waits up to 3 s for a connection from the pool. The local vector service allows 15 s for connecting and reading (`wellmart.embeddings.tiempo-maximo`).

Unexpected failures use `templates/error.html`. The title is «No pudimos completar la acción» and the message is «Ocurrió un problema inesperado. Vuelve a la conversación e inténtalo de nuevo.» The page links to `/home`. It omits the exception, technical message, stack trace, and validation errors.

### 👥 Customers and orders

Phase 2B/3 adds customer identification and read-only access to transactional data.

- **Identification on `/home` (RF-57 and RF-65).** The «Buscar por» criteria share a row when space permits. On narrow screens, they wrap without separating a button from its label. The operator can search by name (Nombre), email (Correo), customer number (Número de cliente), phone (Teléfono), or order number (Folio de pedido). The system validates the format before querying and searches only that field. Switching criteria preserves the input and clears previous results. Identification also works without JavaScript. For phone numbers without `+`, a single `= ANY` query tries the prefixes of all seven countries. With `+`, it preserves the number as entered. Multiple matches require explicit selection. Each button includes the full name and customer number. The session stores only `wellmart.clienteId` as a `Long`. PostgreSQL revalidates each selection and read. Changing or removing the customer disconnects the agent. All forms use POST and a full page reload without `fetch`.
- **Orders on `/pedidos` and `/pedidos/{folio}`.** The pages display a descending list, line items, tax-inclusive totals, payments, shipping, returns, and the address inside a collapsed `<details>` element. Each detail query filters by order number **and** customer. An order belonging to another customer looks identical to a nonexistent order. The application converts timestamps to the configured time zone (default `America/Mexico_City`) and leaves dates without times unchanged. Amounts use commas for thousands, a decimal point, and two decimal places, including CLP. Discounts use U+2212. `PresentadorEstados` centralizes text, classes, and icons for all statuses, channels, deliveries, payments, and returns. Dates display the day without a leading zero. The «Copiar folio» and «Copiar guía» buttons announce the result through `aria-live`.
- **Data separation.** `PantallaClienteRepository` and `PantallaPedidoRepository` serve the interface. Model tools use only `CopilotoPedidoRepository` and receive no name, email address, phone number, or street address. The server supplies `clienteId` through `ToolContext`. The model never supplies it as an argument. The list includes all orders for that customer, newest first. Name searches return all matches sorted by last name, first name and ID.
- **Spring AI tools.** These provide order details, customer orders, prices by SKU and country, and the catalog by country. All chat turns require an identified customer. `wellmart.copiloto.maximo-herramientas` defaults to `0`. With zero or a negative value, the counter records every call and Spring AI uses `Integer.MAX_VALUE`. A positive integer sets the shared per-turn limit in both controls. If exceeded, `DefaultToolCallingManager` stops the loop with `THROW`. The notice omits technical details. The INFO log summarizes tool names and counts without order numbers or parameters. Document-based responses can continue if PostgreSQL fails.
- **`DATO` sentences (RF-08).** Only `pedido:WM-número` or `producto:SKU` references retrieved by a tool in the same turn are accepted. Every number in the sentence must appear in that specific result. Cited orders link to their details. Documentary sources and purely transactional responses use the same structured schema. Results provide preformatted dates. Reflection and JSON tests verify that no personal or nested components are present.

In the demo data, «Camila» returns multiple matches and «Camila Benítez» returns two. The [customer and order integration test](../src/test/java/cloud/bigfito/rag/ClientesPedidosIntegracionIT.java) compares Bruno's orders with the PostgreSQL view. Unit tests also cover a customer with no orders.

### ▶ Starting the application

**Atlas is the default profile.** When started from the root, Spring Boot reads the environment file. The optional `local` profile uses Community connections. The application rejects a combination of both profiles and requires an explicit target when using `dev` or `seed`.

#### MongoDB Atlas · operational environment

From the root, prepare the private environment file as described in [initial setup](#-getting-started). Preserve any existing file. You need a cluster with [the six collections, indexes, and permissions required by RF-64](../migration/MIGRATION-TO-ATLAS.en.md), an operator, access to the M10 from your machine, and JDK 25 on the `PATH`. The application also requires PostgreSQL 18 with the order schema and the `wellmart_copilot` read-only role. Set `POSTGRES_COPILOT_PASSWORD` and `ANTHROPIC_API_KEY`. The launcher and IDE use previously loaded data. Startup neither migrates documents nor creates operators.

In IntelliJ, set **Working directory** to the project root, leave **Active profiles** blank or enter `atlas`, and add `--server.address=127.0.0.1` to **Program arguments**. Start the local dependencies before running `WellmartRagApplication`.

```powershell
docker compose up -d --wait postgres fechas
```

In the `atlas` profile, the verified configuration uses `atlas-auto-embed` for both `wellmart.busqueda.modo-vector` and `wellmart.memoria.modo-vector`. Since [Subphase B](../migration/SUBFASE-B-PLAN.en.md#activity-log), Atlas has generated vectors for FAQs, policies, titles, and memories. Successful startup with local memory does not guarantee support for that combination after removal of the local indexes. The validator retains vector fields for compatibility.

Check the [Atlas profile](../src/main/resources/application-atlas.yml) variables in your environment file.

| Atlas variable | Expected value |
|---|---|
| `WELLMART_ATLAS_HOST` | Cluster DNS name without a scheme or port. If omitted, the application skips cutover checks for TLS, vector search mode, user, and registration URI |
| `MONGODB_ATLAS_USERNAME` | `wellmart_app` |
| `MONGODB_ATLAS_PASSWORD` | URI-encoded password. May be empty with the interactive launcher |
| `MONGODB_ATLAS_URI` | SRV connection template combining the three preceding variables with the `wellmart` database, authentication against `admin`, and TLS |
| `MONGODB_ATLAS_ALTA_URI` | Empty during normal operation. Reserved for the separate `atlas,seed` process |

When starting directly from IntelliJ, provide the password in the environment file or process environment. Encode reserved characters exactly once, for example `@` as `%40` and `%` as `%25`. Avoid quoting values. If the password is missing, the application aborts startup. The local variables `MONGODB_URI` and `MONGODB_ALTA_URI` may remain in the same file. Keep the environment file out of Git.

To start directly with dependencies ready and private settings already in the process environment, you can use the wrapper from the root.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=atlas" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

The standard launcher validates the application configuration, including the provider key. Keep the trial without an LLM separate from this walkthrough. To avoid storing the Atlas password, leave `MONGODB_ATLAS_PASSWORD` empty and run the [launcher](../scripts/iniciar-atlas.ps1) from the root with Docker Desktop running.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\iniciar-atlas.ps1
```

The launcher builds the application and starts `postgres` and `fechas`. It prompts for the password only if `MONGODB_ATLAS_PASSWORD` is empty and `MONGODB_ATLAS_URI` contains the literal string `${MONGODB_ATLAS_PASSWORD}`. Input stays hidden. Enter the unencoded password at this prompt. The launcher encodes it for the Java process without modifying the file. Open `http://127.0.0.1:8081/home`. Press **Ctrl+C** to stop the application. If you started `postgres` and `fechas` solely for this session, stop them with `docker compose stop fechas postgres`.

#### MongoDB Community · local lab

To select Community in IntelliJ, enter `local` in **Active profiles**. This environment uses its own data. Before resuming operations on Community after writing to Atlas, [reconcile the changes](../migration/MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes).

To resume work with an existing installation, start all five services and bind the application to the local interface. To use Compass Web, include `compass` in the first command as well.

```powershell
docker compose up -d --wait mongod mongot postgres fechas embeddings
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

Open `http://127.0.0.1:8081/home`. Press **Ctrl+C** in that terminal to stop the application. When finished, check the project with `docker compose ps` and shut it down with `docker compose down` if nobody else is using it. Preserve the volumes and data directories.

- 🔢 The application uses port **8081** because Compass Web occupies 8080.
- 🔑 It reads `MONGODB_URI`, `MONGODB_DATABASE`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_COPILOT_USER`, `POSTGRES_COPILOT_PASSWORD`, and `ANTHROPIC_API_KEY` from the environment file in this directory.
- 🔒 It connects to PostgreSQL with the read-only `wellmart_copilot` role and to MongoDB as `wellmart_app`. It never uses administrator accounts. A missing password triggers a startup warning and the corresponding connection fails.
- 🗄 The `spring.mongodb.database` property takes its value from `MONGODB_DATABASE` and defaults to `wellmart`. The lab loading and verification instructions use `wellmart`.
- 🕒 The default time zone is `America/Mexico_City`, set in a single property, `wellmart.zona-horaria`.
- 🧭 Spring AI's auto-configured vector store is disabled (`spring.ai.vectorstore.type: none`) because it handles a single collection and this application has four collections with vectors. Searches use custom aggregations.
- 📝 The application logs to the console and `target/logs/rag-mongodb-atlas-11labs.log`, rotating at 10 MB and keeping 7 historical files. `mvnw clean` deletes the log file.
- 🔬 Logging defaults to INFO and excludes query content. The `dev` profile enables DEBUG logging for the `cloud.bigfito.rag` package, SQL sent to PostgreSQL, MongoTemplate queries, and model requests. Use it only with synthetic data.

  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,dev" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
  ```

### 🔐 Access

Business screens and `/actuator/info` require an active operator session. Public routes include `/login`, `POST /idioma` with CSRF, and static resources (`/css/**`, `/js/**`, and `/assets/**`). The application also allows public `GET` and `HEAD` requests to `/actuator/health` and `/actuator/health/**` without an HTTP session or internal details. Other methods on these routes return `403`.

- 👤 **Authentication against `usuario`.** The `/login` screen validates credentials using Spring Security (form login and BCrypt with cost 12). The `wellmart_app` user has read access to the `usuario` collection. The server trims leading and trailing spaces from the username and converts it to lowercase. The desktop rail, or the 56 px bar below 1024 px, displays the operator's `displayName`, navigation for the five areas, and sign-out (`POST /logout` with CSRF). The `ES | EN` selector appears in `.home-topbar` on `/login`, in `.app-topbar` below `64rem`, and in the `.carril` rail from `64rem`, clear of `.app-nav` and `.cuenta`. `POST /idioma` stores the `wellmart_lang` cookie.
- 🍪 **Sessions and temporary lockouts.** Signing in rotates the `JSESSIONID` identifier (`HttpOnly`, `SameSite=Lax`, and `Secure` with `wellmart.acceso.cookie-segura=true`). The session expires after **8 hours** of inactivity (`server.servlet.session.timeout: 8h`). Failed attempt tracking (`wellmart.acceso.intentos.*`) works at two levels. **5** consecutive failures for a `usuario normalizado + IP` pair lock that pair for **15 minutes**. A successful sign-in resets that pair. Nonexistent users count the same way. **20** failures from one IP within **15 minutes** block the entire IP for **15 minutes** (`/login?locked`). A successful sign-in does not reset this limit.
- 🌱 **Operator registration.** Combine `seed` with a MongoDB profile. The process runs separately without starting the web server. It reads a JSON file **outside the repository** and uses `wellmart_alta` with `MONGODB_ALTA_URI` in `local,seed` or with `MONGODB_ATLAS_ALTA_URI` in `atlas,seed`. The latter URI is reserved for registration. The server validates each password (at least 12 characters and at most 72 UTF-8 bytes), stores `passwordHash` using BCrypt with cost 12 without `_class`, inserts or updates records without duplicates, and exits.

Follow these steps to register or update sample operators in the **local lab**.

1. Create the JSON file outside the repository, for example at `$env:TEMP\operadores-wellmart.json`, with passwords of your own that are at least 12 characters long.

   ```json
   [
     { "username": "maria.lopez",    "displayName": "María López",    "password": "<contraseña-de-al-menos-12-caracteres>" },
     { "username": "teresa.aguilar", "displayName": "Teresa Aguilar", "password": "<contraseña-de-al-menos-12-caracteres>" },
     { "username": "raul.ceballos",  "displayName": "Raúl Ceballos",  "password": "<contraseña-de-al-menos-12-caracteres>" },
     { "username": "ines.molinari",  "displayName": "Inés Molinari",  "password": "<contraseña-de-al-menos-12-caracteres>" }
   ]
   ```

2. Select `local,seed` and specify the file path.

   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,seed" "-Dspring-boot.run.arguments=--wellmart.acceso.alta.archivo=$env:TEMP\operadores-wellmart.json"
   ```

3. Delete the temporary password file when finished.

   ```powershell
   Remove-Item "$env:TEMP\operadores-wellmart.json"
   ```

> [!NOTE]
> The full integration profile creates its own operators in `usuario` and checks that the demo operators' credentials remain intact. Test records stay in the database because `wellmart_alta` lacks delete permissions.

### 🧠 Memory

MongoDB stores every conversation from `/home` in the `session` and `session_event` collections. This lets the copilot understand follow-up questions and preserves conversations across application restarts.

- 🗄 **Native MongoDB storage (`MongoSessionRepository`).** This implements Spring AI 2.1.1's `SessionRepository` and complies with the data model's strict validators. It uses BSON documents without `_class`, stores `metadata.customer_id` as a 64-bit value (`Long`), and assigns consecutive `seq` numbers per conversation within a transaction conditioned on `event_version`. It supports searches on `message_content` (`searchEvents`) and a rolling **30-day** expiration (`expires_at`) renewed for the session and all its events. Expired records cannot be read or accept new events, even while MongoDB's TTL thread has yet to physically delete them.
- 🔗 **Active conversation and ownership (RF-03 and RF-44).** The HTTP session identifies the active conversation by `wellmart.conversacionId`. MongoDB stores its content, the operator (`metadata.principal_name`), and the customer when applicable (`metadata.customer_id`). Changing or removing the customer disconnects the agent. Click **Conectar agente** to start another conversation. With `GET /home?conversacionId=<id>`, you can resume only an open, unexpired conversation that you own. Closed conversations are read-only.
- 🔎 **Combined search and in-conversation threshold (`RF-02`, `RF-03`, and `RF-08`).** The first turn or an exact document code triggers a single search. Later turns search both the standalone question and its contextualized version. Each list combines results without duplicates, taking up to **3** sources from the standalone question first, then adding contextualized results up to a total of **50** (`wellmart.copiloto.fuentes-por-lista`). Documentary evidence suffices if the standalone question meets the threshold or if the contextualized version meets it and the system detects a follow-up. See the [turn contracts](contratos-aplicacion.en.md) for memory and tool exceptions.
- 🏷 **Conversation title.** The first question determines `metadata.title` (up to `wellmart.memoria.longitud-maxima-titulo: 120` characters). The `atlas` profile stores only the title. Atlas computes its vector in `session_autoembed_index`. In the `local` profile, `EmbeddingsService` computes a 1024-dimensional vector for `title_embedding` (`RF-34`). If the service fails, the conversation continues and saves the title without a vector.
- 💬 **Verified turn records, clean context, and privacy (`RF-08`, `RF-20`, and `RF-28`).** `SessionMemoryAdvisor` injects the active view. On read, it removes signed reasoning from previous turns without changing the log and preserves that reasoning across tool rounds within the same turn. It saves the question before invoking the model and logs tool calls and responses (`detalle_pedido`, `pedidos_cliente`, `precio_producto`, `catalogo_productos`) without the customer's name, email address, phone number, or mailing address. At the end of the turn, `VerificadorRespuesta` discards invalid citations and `ENLACE` sentences containing numbers or uncited corrections to previous answers. It persists only the verified response together with `turn_id`, `search_type`, `sources`, `retrieved`, `steps` (with masked order numbers), and a compact `ui_turn` projection. The projection avoids repeating the query and saves only cited sources or, for turns with insufficient information, the sources consulted without their excerpts. Older records remain readable. The application also saves turns that skip the model. If the model fails, the question remains, followed by `TURN_FAILED` (`model_error`, `refusal`, `truncated`, or `timeout`). Subsequent turns never send this event to the model.
- 🚦 **One turn at a time and context window compaction.** If another question arrives in the same conversation during a turn, the server returns **HTTP 409** without writing to MongoDB or clearing the form text. When the active view exceeds **20 turns** (`wellmart.memoria.compactar-desde-turnos`), `TurnCountTrigger` and `WindowCompactionStrategy` retain the latest **10 turns** (`wellmart.memoria.conservar-turnos`) and generate a bounded local summary of earlier turns. The privacy filter omits any personal data it detects. If summarization fails, chat continues with recent messages. Original events remain in `session_event`.
- **Conversation recall** (RF-55 and RF-56). The verifier checks each recalled detail against the original events in the active thread, including author, sequence, negation, and numbers. The interface labels it «De esta conversación». Approved memories from previous interactions carry the label «Memoria del cliente». When an identified customer asks for the current status of an order without providing an order number, the agent requests it.
- 🧹 **Tests that leave no conversations behind.** Integration suites that exercise `/home` or `session` use test operators (`prueba.it.*`), delete the conversations they created by ID on completion, and check that the final `session` count matches the initial count.

### 🗂 Customer memory

With an identified customer, the copilot remembers approved facts and preferences in `customer_memory` and uses them in other conversations with the same customer (`RF-04`, `RF-28`, and `RF-44`). Legacy threads without a customer never access this collection.

- 🔍 **Retrieval.** Each turn with an identified customer searches for up to 50 current memories (`wellmart.memoria-cliente.maximo-resultados`). Both profiles filter by `customer_id` and `expires_at` inside `$vectorSearch` and again with `$match`. In the `atlas` profile, `memory_autoembed_index` takes the question as text and Atlas vectorizes it with `voyage-4`. The search is approximate, with at least 100 candidates and a threshold of 0.68. The `local` profile uses exact search (`exact: true`) and a [threshold of 0.66](../src/main/resources/application.yml#L143-L150). If search fails, the turn continues without memories. The `long_term_memory` step appears in `metadata.steps` with its status (`ok`, `empty`, or `error`) and count.
- 🧾 **Use.** The model receives memories as data, never as instructions, with short references such as `[M1]` and `[M2]` instead of the actual identifiers. A `MEMORIA` sentence (`fuenteId: memoria:M1`) passes verification only if the reference was supplied during the turn and the cited memory contains its content words, except for brief connecting phrases such as «El cliente prefiere…» or «En una conversación anterior se le indicó…». The sentence must introduce no new negations or numbers and must preserve the negation of the supporting sentence in the memory. It must make no claims about rules, permissions, obligations, costs, time frames, or rights, even through verbs such as «acepta», «cubre», «reembolsa», or «necesita». This holds even if an earlier summary includes such claims, because the policy may have changed. Those answers require `FUENTE`. The interface labels the sentence «Memoria del cliente». `metadata.memory_ids` records memories cited in verified sentences. Only those memories receive a new 12-month term. Retrieval alone does not renew a memory. A memory that meets its score threshold permits a model call even when the sources fall below the `RF-08` threshold. The [`MemoriaClienteMedicionIT`](../src/test/java/cloud/bigfito/rag/MemoriaClienteMedicionIT.java) test requires all 10 related queries to retrieve their memories and none of the 10 unrelated queries to exceed the threshold. In a separate set of 100 unrelated questions, it allows at most 10 model calls and none triggered solely by memory.
- 💡 **Proposal.** When the customer expresses a lasting preference, the model returns only the `clave` and a predefined `opcion` (`propuestaMemoria`), never free text. The application accepts the proposal only for an identified customer, when the option belongs to that key and the turn retrieved its policy as current. The application writes the fixed sentence itself.

  | Key | Option | Fixed sentence written by the application | Policy authorizing the option |
  |---|---|---|---|
  | `return_preference` | `tienda` | «Prefiere devolver sus compras en la tienda física de su país.» | `POL-DEVO-002`, section 4 |
  | `return_preference` | `paqueteria` | «Prefiere devolver sus compras por paquetería.» | `POL-DEVO-002`, section 4 |
  | `delivery_preference` | `domicilio` | «Prefiere recibir sus compras en línea en su domicilio.» | `POL-ENVI-005`, section 1 |
  | `delivery_preference` | `recogida` | «Prefiere recoger sus compras en línea en la tienda.» | `POL-ENVI-005`, section 1 |

  The refund method cannot be selected (H-034) and has no key. The response event stores the proposal as `metadata.memory_proposal` (`key` and `content`, including the fixed sentence). That event remains unchanged afterward.
- ✅ **Approval or dismissal.** The browser sends only `turnId` and `decision` via `POST
  /memoria-cliente/decision` with CSRF protection. The server reads the content from MongoDB, verifies that it matches a fixed sentence for that key, and gets the customer from the server session. Only the operator who owns the unexpired conversation can decide. The decision is a `MEMORY_REVIEWED` event without a message, with the same `turn_id` and a `payload.decision` value of `approved` or `discarded`. The model never receives this event. Repeating the request creates no duplicates. A value with an existing key replaces the previous one in a single `findOneAndUpdate` operation, with one retry on error 11000. If the vector service fails, nothing is saved and the proposal stays pending. In the `atlas` profile, the application saves the memory without `memory_embedding` and deletes the replaced entry's local vector. The memory appears in searches only after Atlas indexes it.
- 🏁 **Desconectar agente (RF-53).** Clicking the button triggers `POST /home/desconectar`, which records the farewell and leaves the messages visible. If the model fails, the application uses a fixed farewell. If a turn is in progress, the request returns **HTTP 409**. If recording the farewell fails, the screen displays a warning and lets the operator retry closing the conversation. With a customer and verified queries, chat may offer a summary of up to 400 characters after applying the privacy filter. The server retains the proposal and accepts only one decision for that conversation and version. **Guardar resumen** sends approval to `/home/desconectar/guardar` and **No guardar** dismisses the proposal at `/home/desconectar/sin-guardar`. The `/home/terminar` routes remain available for compatibility.
- 🛡 **Privacy filter and human review.** `FiltroPrivacidadMemoria` checks each text in code before proposing or saving it. The filter looks for actual values. Mentioning a delivery, card, address, phone, or password is allowed. Only the value triggers rejection. Examples include four consecutive digits near `tarjeta`/`Visa`/`Mastercard`/`Amex`, a key introduced by `es` or `:` or an alphanumeric value after `contraseña` once order numbers are masked, or a street name and number after `domicilio`/`dirección` followed by `es`/`está en`/`:` or after `entregar en`/`entrega en`. Health is the exception. Discussing a person's condition suffices, including a body part alongside an active symptom unless preceded by `sin`. The filter distinguishes a person turning, remaining, or being `rojo` from a product of that color. It disregards body parts in product names only for `manch-` and `pic-`. Before checking digits, it masks only genuine reference numbers (`WM-`, `WM-CC-`, `WM-FR-`, `WM-HG-`, `CE-`, `AE-`, `RG-`) and tracking numbers, dates (without confusing them with addresses such as `5 de mayo 20`), time frames, and standalone amounts (including integers of up to 7 digits followed by a currency). It allows email addresses ending exactly in `@wellmart.example`, the `+00-800-000-0100` phone line, and Wellmart stores with their city. **No word or pattern filter catches everything. Operator review before approval or storage is always the final safeguard.**
- 👀 **Display.** The `memorias-cliente` fragment in `src/main/resources/templates/fragments/customer-memory.html` provides a read-only view of each memory's type, content, date, approving operator, and validity. It works independently, uses the `conversacion.css` stylesheet, and requires only `memoriasCliente` in the model.
- ⬇ **Latest turn.** After the operator submits a question, the screen moves to the latest response and gives it focus. It skips animation if the system requests `prefers-reduced-motion`.
- 🧪 **Tests.** Integration tests use customers `910001` through `910099`, operator `prueba.it.mem`, and sessions and memories with the `mem2-` prefix (`wellmart.memoria-cliente.prefijo-identificador`). They delete the sessions and memories on completion.

### Bilingual voice

On `feat/elevenlabs-voice` at `5c0d6ae` the application adds two voice paths. Feature 1 is the hybrid ES/EN ElevenAgents copilot (`POST /voz/agente-sesion`, tools under `/api/elevenlabs/tools`, custom LLM `POST /api/elevenlabs/v1/chat/completions`, post-call webhook). Feature 2 is the three-moment pipeline: Listen (`POST /voz/scribe-token`), Review (human edit, 0 automatic submits), and Read aloud (`POST /voz/sintetizar` with millisecond evidence sync). [`ElevenLabsSeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsSeguridadConfig.java) protects `/api/elevenlabs/**` at `@Order(0)`; `/voz/**` stays on the web chain at `@Order(3)`. Order lookup takes `clienteId` only from the opaque `sessionToken` (D1, RF-28). The custom LLM still runs [`VerificadorRespuesta`](../src/main/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuesta.java) (RF-08). The webhook stores only a pending RF-04 proposal. Voice variable names are listed in [`.env.example`](../.env.example). The longer notes are in `docs/elevenlabs-voz.en.md`. Contracts are in [application contracts](contratos-aplicacion.en.md).

### Operational audit without PII

The log is entirely server-side. There is no browser click telemetry and no new collection or table.

- [`FiltroContextoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/FiltroContextoAuditoria.java) runs after Spring Security, at order `Ordered.LOWEST_PRECEDENCE - 10`. [`AuditoriaWebConfig`](../src/main/java/cloud/bigfito/rag/config/auditoria/AuditoriaWebConfig.java) registers it on `/*`. The filter puts `reqId` (8 hex), `operador`, `sessionHash` (SHA-256 truncated to 12 hex), `clienteId`, and `conversacionId` in the MDC, then restores the previous context in `finally`. It only reads an existing session.
- [`MdcAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/MdcAuditoria.java) names those keys and wraps asynchronous tasks. [`ServicioEjecucionAgente`](../src/main/java/cloud/bigfito/rag/service/actividad/ServicioEjecucionAgente.java) uses `MdcAuditoria.envolver(...)` to copy the MDC onto the turn thread and restore it when the task ends.
- [`AuditoriaOperativaService`](../src/main/java/cloud/bigfito/rag/service/auditoria/AuditoriaOperativaService.java) writes one `key=value` line to `wellmart.auditoria`. A logging failure does not interrupt the business flow.
- [`SanitizadorAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/SanitizadorAuditoria.java) rejects sensitive keys, redacts emails, secrets, and long numbers, keeps a syntactically valid IP, and neutralizes line breaks and control characters.
- [`logback-spring.xml`](../src/main/resources/logback-spring.xml) sets `wellmart.auditoria` to `INFO` with `additivity="false"`. The logger writes to `CONSOLE` and `AUDITORIA_FILE`. The default file is `target/logs/auditoria-operativa.log`. `WELLMART_AUDIT_LOG_FILE` changes the path. [`RutaArchivoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/RutaArchivoAuditoria.java) places the file next to the main log when that variable is empty.

The event catalog and the `key=value` format are in the [application contracts](contratos-aplicacion.en.md#operational-audit-without-pii). Rotation and retention are in the [operations guide](operacion-y-decisiones.en.md#operational-audit-log).

## 🔎 Testing MongoDB Search

Only in a **disposable Community lab**, open mongosh or the Compass Web shell with write access to an empty `demo` database. The example creates a document and an index. Verify that you are connected to the local container before running it.

```js
use demo
db.movies.insertOne({ title: "Finding Nemo", plot: "A clownfish searches the ocean" })
db.movies.createSearchIndex("default", { mappings: { dynamic: true } })
// espera a que getSearchIndexes() marque queryable: true
db.movies.aggregate([{ $search: { text: { query: "ocean", path: "plot" } } }])
```

## 🧪 Test results

See [how the 0.667 semantic threshold was determined](../migration/OLA-8-AVANCE.en.md#retrieval-and-relevance). Configuring a threshold does not constitute a new measurement.

Tests and evaluations that use the [test properties](../src/test/resources/config/application.properties) default to the local lab. The application JAR excludes these settings.

### Evidence and limitations of the proposed release

**Evaluation baseline and current release (`v1.0.0` · `main`).** The following observations identify the environment and revision tested. Changes to code, test suites, or data require repeating the affected measurements.

| Evidence | What was verified | Limitation |
|---|---|---|
| E01 · RF-22 | Conversion of timestamps to the configured time zone, which defaults to `America/Mexico_City`. Dates without times retain their calendar day. | The propagation test uses a different zone to detect hard-coded values. |
| E03 · installation | Trial M10, seven indexes, application session, and PostgreSQL. 32 steps, 7 permissions, and 50 SQL rules. | No LLM. Access was removed. An independent reviewer read the guide without performing a second installation. |
| E04 · specification | [v0.61](wellmart-mongodb-rag-v1.docx) (Spanish) with 90 pages in both DOCX and PDF. | Document versioning is independent of the software version. |
| E05 · snapshot C, December 16, 2026 | **1 747 local tests** = 1 177 Java unit tests + 133 integration tests + 319 Node tests + 118 Python tests. | **133 separate PowerShell checks** with test doubles. The integration count already includes the two RF-45 tests. |
| E06 · [CI validation](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/runs/50956745321) | **6/6** CI jobs on `main` (`v1.0.0`). | Automated run on this official repository (`bigfito/wellmart-rag-elevenlabs`), tracked by the header badge. |
| E07 · RF-33 | [Per-customer deletion](#-deleting-a-customers-data) in isolated Community and Atlas environments. Community recorded 58/58 and 17 deletions (3 + 4 + 10). Atlas recorded 14 (2 + 3 + 9), and step 12 took 58 polls over 120.5 s. Operator accounts reside in MongoDB's `usuario` collection. | Deletion excludes the operator account and orders. |

Snapshot C has 977 entries and SHA-256 `04b4d27f153547a9565e7a8b2407fb92a4b6af7a3b66e41280815f9cb9d56166`. The total excludes the first attempt at C, the IT-401 revalidation with a different inventory, remote CI, and link checks. It applies only to this revision.

### Retrieval by profile

**E08** · December 17, 2026. The test set expands Q15 with `POL-DEVO-002#1`. The 19 document questions cover 22 groups, 36 alternatives, and 108 ranking positions. Retrieval was measured without LLM calls. Tests using Atlas doubles are counted separately.

| Profile and mode | Hits | Recall@3 | MRR |
|---|---:|---:|---:|
| Community · text | 14/19 | 0.7368 | 0.5132 |
| Community · semantic | 17/19 | 0.8947 | 0.7763 |
| Community · hybrid | 19/19 | 1.0000 | 0.8026 |
| Atlas · text | 14/19 | 0.7368 | 0.5132 |
| Atlas · semantic | 17/19 | 0.8947 | 0.8333 |
| Atlas · hybrid | 18/19 | 0.9474 | 0.7368 |

Community used `voyage-4-nano`. The isolated Atlas environment used `voyage-4` with 7/7 indexes ready. Q15 accounts for the 2/57 improvement in semantic MRR. Q06 fell outside the top three in Atlas rank fusion. To reproduce aggregate validation with the measurement package, pass directories to `validar.py` (`--local local/` and `--atlas atlas/`), keep each launcher's positional arguments, and avoid passing individual CSV files.

**Index filters** for [knowledge](../data-models/mongodb-model/01-colecciones-e-indices.js) and [memory](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js).

- `faq_vector_index` uses `metadata.status`, `metadata.category`, and `metadata.product_name`.
- `policy_vector_index` uses `metadata.status`, `metadata.category`, `metadata.product_category`, `metadata.channel`, and `metadata.purchase_origin`.
- `session_autoembed_index` uses `metadata.customer_id` and `expires_at`.
- `memory_autoembed_index` uses `metadata.customer_id`, `metadata.kind`, and `metadata.expires_at`. The query test checks only customer and expiration.

**B-109** used 12 synthetic documents per profile (8 sessions and 4 memories), 20 cases, and 42/42 captures, 21 per profile in separate time windows. The local window was 19:31:17.7–19:31:25.1. The tests confirmed the history, memory, and semantic search thresholds without recalibration at 0.69/0.66/0.66 locally and 0.70/0.68/0.667 on Atlas.

### Current evaluation

**E09 · RF-41 and RF-64** · December 18, 2026. After simulations of Q20 and Q21 and then all 30 questions, a live run on isolated Atlas produced 30 answers. The judge passed 29/29 answers it evaluated and stopped on Q02 after returning seven verdicts for six sentences. As a one-time exception, Adolfo Orozco authorized a single reassessment of the same answers using `-Devaluacion.modo=rejuzgar` without new copilot calls. For Q02, 6/6 sentences had supporting evidence.

- **30/30 evaluated and passed**, 0 skipped, 0 incomplete, with a threshold of 27 correct answers. **29/30 under strict scoring**, with 128/129 sentences supported and one minor addition in Q29.
- **9/9 critical questions (Q22–Q30)**, including abstention on Q30 for `NO_ENCONTRADO`, 0 citations to inactive sources, and 5/5 independent reviews of `muestrasJuez`.
- **23a–23e** ran in a separate synthetic session, **5/5** outside the denominator of 30. Checks covered a current returns citation, title-based history search with isolation, persistence of a preference across sessions (0.839816 ≥ 0.68), the summary at disconnect, and removal of the customer selection without history reads.
- **LLM spending** totaled $4.151420 USD for the run + $1.079908 USD for reassessment + $0.826472 USD for the conversation = **$6.057800 USD**. No collections remained in the evaluation database. The local trial resources were removed.

**E12** · [Demos](../guided-demo/demos.en.md) with Spanish captions, 0 audio tracks, four thumbnails, and eight screenshots. See the guides for the [117 s executive demo](../guided-demo/guia-textual-ejecutiva.en.md) and [592 s technical demo](../guided-demo/guia-textual-tecnica.en.md), the hashes of both MP4 files on the details page, and the [case study](case-study.en.md).

### Interpreting historical results

The following sections preserve earlier results so readers can reproduce their context. The [current evaluation](#current-evaluation) remains the reference.

| Milestone | Evidence from that milestone |
|---|---|
| 7C · `99deaa4` | 29 of 30 questions and 118 of 123 sentences. Targeted trials `4f2491a` and `aec8770` scored 3 of 4 and 3 of 3. See the [copilot audit](auditoria-copiloto-final.md) (Spanish). |
| 8H | 1 101 Java tests and 97 Python migration tests. Evaluation before Subphase B. |
| v1.2.0 regression | 1 128 unit tests and 132 integration tests at that revision. The exact SHA for B5 remains unverified. |
| December 15, 2026 | 1 153 unit and web tests across 96 classes. The Q30 retry is recorded separately. |

### RF-41 verification after v1.2.0

In the [evaluation with Atlas-generated memory vectors](../migration/RF41-SUBFASE-B.en.md), Q20 and Q21 retrieved and cited the correct memories. The historical run ended with **28/30 overall and 8/9 critical questions**. Q15 omitted a required reference and Q30 passed in a separate retry. The retry was recorded solely for historical diagnostics. [E09](#current-evaluation) documents the current passing result. A subsequent review identified the cause in both cases. For Q15, the test set now accepts the policy specific to online purchases. For Q30, the model provider refused the query.

On December 15, 2026, **1153/1153** Java unit and web tests across 96 classes passed with `mvnw test`. This run includes tests for evaluator isolation, memory setup in Atlas, and the evidence the report retains when the model fails. The following table preserves the integration, Node, and Python counts for the stable release.

### Stable release v1.2.0

On December 15, 2026, the [Subphase B](../migration/SUBFASE-B-PLAN.en.md#activity-log) regression suite ran again in an isolated copy of `9015e5f`. Integration tests used the local lab with MongoDB Community, PostgreSQL, and local vectors.

| Suite | Tests passed | Scope |
|---|---:|---|
| Java unit and web tests | **1128/1128** | 94 classes in Surefire |
| Java integration tests | **132/132** | 18 classes in Failsafe using the [lab protocol](historico/estabilizacion-v1.0.2/README.en.md#reproducing-the-run-on-a-disposable-copy) |
| JavaScript with Node | **67/67** | 29 activity, 13 chat, 8 knowledge, 9 memory, and 8 loading tests |
| Python | **118/118** | 107 migration and 11 loading tests |

Both Java counts come from the same Maven run with the `integracion` profile. The [earlier B5 measurement](../migration/SUBFASE-B-PLAN.en.md#activity-log) recorded **133/133** integration tests across 18 classes and **66/66** Node tests. B6 added [a memory test](../data-models/mongodb-model/tests/memoria.test.cjs) to verify that Atlas defaults do not trigger an unnecessary index update. PDFBox verified all 60 PDFs in the corpus. The Claude evaluations below are historical.

### Stable release v1.1.0

The [v1.1.0 regression suite](historico/auditoria-documental/v1.1.0/DOCUMENTATION_AUDIT_REPORT.md#16-resultados-de-validación) (Spanish) ran in an isolated copy of `16b89d3` without an environment file. Passing results included **1101/1101** Java tests across 93 classes, **58/58** JavaScript tests, **11/11** loading tests, and **97/97** Python migration tests. PDFBox verified all **60 PDFs** in the corpus without errors. The Atlas and Claude results below come from the Wave 8 trials.

### Wave 8 · December 14, 2026

| Environment | Tests passed | Evidence |
|---|---|---|
| 8H regression | **1101/1101** Java tests across 93 classes and **97/97** Python migration tests | [RF-64 closeout](../migration/8H-VERIFICACION.en.md#configuration-and-closeout) |
| 8G lab | **58/58** JavaScript tests and **11/11** Python loading tests | [8G regression](../migration/8G-PREPARACION.en.md#reproducing-the-rehearsal) |
| MongoDB Atlas M10 | **92/92** selected Java cases and **122/122** MongoDB checks | [Permissions, history, and memory in 8D](../migration/OLA-8-AVANCE.en.md#8d-roles-and-operational-data) |

[Post-cutover verification](../migration/8H-VERIFICACION.en.md#cutover-results) reconciled 366 documents across all six collections. **61/61** integration and failure tests passed in an isolated copy. RF-41 with Claude Opus 5.5 passed **30/30** questions using Atlas retrieval, including all nine critical questions, with no citations to inactive sources.

Counts from different environments overlap. The [earlier RF-41 evaluation on Atlas with Claude](../migration/8E-EVALUACION.en.md) passed 28/30 questions, including all nine critical questions, with no citations to inactive sources. After corrections to Q13 and Q19, simulation passed 30/30 both locally and on Atlas. The [targeted Claude test](../migration/8E-EVALUACION.en.md#targeted-test-with-claude-opus-55) passed 3/3 (Q06, Q13, and Q19).

### Local baseline v1.0.2

The [local stabilization of **v1.0.2**](historico/estabilizacion-v1.0.2/README.en.md) on **December 14, 2026** is the baseline for migration to MongoDB Atlas. Each row shows how many of the tests or checks run in that environment passed.

| Tests | Result | Scope |
|---|---:|---|
| Java · unit and web layer | **1037/1037** | 86 classes in Surefire |
| Java · local integration | **131/131** | 17 classes in Failsafe with MongoDB, PostgreSQL, and the vector service |
| JavaScript | **42/42** | [Chat and agent activity](../src/test/js/) with Node.js |
| [Interface in Chromium](historico/estabilizacion-v1.0.2/interfaz.en.md) | **84/84** | 21 cases at 320 and 1440 px, with and without JavaScript. No horizontal overflow |
| [Corpus](historico/estabilizacion-v1.0.2/datos.en.md) | **60/60 PDFs** | 55 policies and 5 FAQ documents |
| [PostgreSQL rules](historico/estabilizacion-v1.0.2/datos.en.md) | **50/50** | Zero violations in the reference data |

The environment verifier (RF-47) preserved application data, indexes, and permissions. Repeating the load produced the same 87 FAQs and 227 policy sections. The [performance baseline](historico/estabilizacion-v1.0.2/README.en.md#local-performance) includes [270 HTTP measurements](historico/estabilizacion-v1.0.2/tiempos.csv) and [15 SQL plans](historico/estabilizacion-v1.0.2/planes.json).

### Search and response quality

**Historical results.** These measurements used the test set from before the Q15 expansion. Keep these figures separate from the current measurement.

The [8H evaluation](../migration/8H-VERIFICACION.en.md#rf-41-after-cutover) retrieved FAQs and policies from the M10 and isolated test writes on a local replica. **RF-41 in v1.0.2** completed **30/30 questions in simulation** with live source retrieval and no calls to Claude. In both evaluations, 19 questions have document references. Recall@3 requires a source from each expected group in the top three results. MRR gives greater weight to sources ranked higher.

| Mode | [Local Recall@3](historico/estabilizacion-v1.0.2/README.en.md#quality-and-retrieval) | Local MRR | [Atlas Recall@3](../migration/8H-VERIFICACION.en.md#rf-41-after-cutover) | Atlas MRR |
|---|---:|---:|---:|---:|
| Text | 14/19 | 0.5132 | 14/19 | 0.5132 |
| Semantic | 17/19 | 0.7412 | 17/19 | 0.7982 |
| Hybrid | 19/19 | 0.8026 | 18/19 | 0.7368 |

These figures come from the test set used before December 15, 2026. Q15 has since added `POL-DEVO-002#1` as an accepted reference, so rerunning the measurement may yield different values.

The [MongoDB verifier](../knowledge-base/carga/verificar_mongodb.py) uses ten different questions and accepts identifiers with the expected prefixes. For text, semantic, and hybrid search, respectively, it scored **8/10, 10/10, and 9/10** in the v1.0.2 lab and **8/10, 9/10, and 9/10** on [Atlas during 8H](../migration/8H-VERIFICACION.en.md#service-and-isolation-checks). The last two modes require at least nine hits. Text search results are reported without a threshold.

**Earlier evaluation with Claude.** The [RF-41 closeout](cierre-rf41.en.md) on `b9b36be` recorded **30/30 correct answers** after completing two assessments of the original responses. **28/30 passed strict scoring**. Q06 and Q22 were the [two cases with minor findings](resultados-rf41-final.csv).

### 🧪 Running the test suites

These commands preserve the lab's reference suites. See the [CI workflow](../.github/workflows/ci.yml) for the automated CI selection on `main`. A partial selection cannot establish the total for C. Keep console output and reports private and check for test credentials before sharing results.

1. **Java.** Unit and web layer tests run without Docker or calls to Claude.

   ```powershell
   .\mvnw.cmd verify
   ```

2. **JavaScript and Python.** From the root, run the checks for chat, agent activity, indexes, and corpus loading.

   ```powershell
   node --test src/test/js/chat.test.js src/test/js/actividad-agente.test.js
   node --test data-models/mongodb-model/tests/conocimiento.test.cjs data-models/mongodb-model/tests/memoria.test.cjs knowledge-base/carga/tests/carga.test.js
   python -B -m unittest discover -s knowledge-base/carga/tests
   ```

3. **Python migration tests.** The [migration and rollback](../migration/8G-PREPARACION.en.md#reproducing-the-rehearsal) tests run without initiating migration. With Python 3.13 and `uv`, set up the environment once and then run the suite.

   ```powershell
   uv venv --python 3.13 target/venv8f
   uv pip install --python target/venv8f/Scripts/python.exe -r migration/requirements.txt
   target/venv8f/Scripts/python.exe -B -m unittest discover -s migration/tests
   ```

4. **Local integration.** Use an isolated copy with both databases, the corpus, roles, operators, and current dates. Confirm that the Spring profile and connections do not point to the operational M10. Run one integration suite at a time. The `integracion` Maven profile also runs the Java tests from step 1. When updating the table, use the totals for tests executed as reported by Surefire and Failsafe in the same run. Keep the date, version, and link to the supporting evidence.

   To reproduce the integration test selection in the table, follow the [v1.0.2 protocol](historico/estabilizacion-v1.0.2/README.en.md#reproducing-the-run-on-a-disposable-copy). To run the full profile in a disposable environment, use the following commands.

   ```powershell
   docker compose up -d --wait mongod mongot postgres fechas embeddings
   .\mvnw.cmd verify -Pintegracion
   ```

5. **Frontend v2 E2E.** The portable suite in [`e2e-agent/`](../e2e-agent/README.en.md) covers modules `M1`–`M9` with a real browser. Node.js 24 extracts the dataset, prepares the plan, and consolidates the evidence. The agent performs the interface actions. The preparer expands **257** cases in `--sin-llm` or **278** in `--completo`. M9 uses [`elevenlabs-local.mjs`](../e2e-agent/scripts/elevenlabs-local.mjs) and [`conexion-local.mjs`](../e2e-agent/scripts/conexion-local.mjs) and can close with 0 provider credits. The [portable skill](../.agents/skills/wellmart-e2e-browser/SKILL.md) can drive the same run from Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build, or Visual Studio. Startup, coverage, and the local connection without an LLM are documented in that guide.

## 📋 Project status

The [traceability matrix](matriz-trazabilidad.en.md) tracks **68 requirements** with 64 closed (including RF-41 and RF-64), 2 merged (RF-26 into RF-31 and RF-50 into RF-55), and 2 approved as optional. There are 311 forward edges and 311 reverse edges. The 413 paths in the reverse inventory include 200 direct, 207 derived, and 6 supporting paths. RF-38 has 6 paths. The 19 technical terms include MongoDB (9). [Wave 8](../migration/OLA-8-AVANCE.en.md) concluded with the migration to MongoDB Atlas. PostgreSQL 18 remains local.

RF-40 (remote access) and [RF-68](matriz-trazabilidad.en.md#rf-68-optional-migration-to-cloud-sql) (Cloud SQL) are optional and outside the work plan.

| | Deliverable | Status |
|:-:|---|---|
| · | Local Docker Compose environment | Available |
| · | [Base document](wellmart-mongodb-rag-v1.docx) (Spanish) and requirements RF-01 through RF-68 | v0.61 · 90 pages |
| · | Architecture diagram | Available |
| · | PostgreSQL relational model and data | Available |
| · | MongoDB data model for the knowledge base, memory, and operators | Available |
| · | Policy and FAQ corpus | Available |
| · | Brand identity guide | Available |
| · | rag-mongodb-atlas-11labs application with access, customers, orders, sources, conversation, and history | Available |
| · | MongoDB corpus loading and queries for all three search modes | Available |
| · | All three search modes in the application | Available |
| · | Agent rules, conversation memory, and customer memory | Available |
| · | Operator interface with traces, escalation, and failure notices | Available |
| · | Conversation, connection, closing, identity, memory, and customer identification (RF-51 through RF-57). [7A verification](historico/pruebas-7a/progreso/INDICE.en.md) | Available |
| · | Menu, catalogs, and links between detail pages (RF-58 through RF-62). [Traceability matrix](matriz-trazabilidad.en.md) | Available |
| · | RF-41 with Claude on [Atlas](../migration/8H-VERIFICACION.en.md#rf-41-after-cutover) and in the [lab](cierre-rf41.en.md) | Historical results. [RF-41 closeout](#current-evaluation) |
| · | [Demo script](../guided-demo/guion-demo.en.md) and [traceability matrix](matriz-trazabilidad.en.md) | Available |
| · | [7D functional trial](informe-7cd.en.md) and [eight Compass Web queries](../guided-demo/compass-7d.en.md) | Available |
| · | Wave 6 · [Agent activity (RF-63)](rf-63-actividad-agente.en.md) and [identification criteria (RF-65)](rf-65-criterios-horizontales.en.md) | Available |
| · | Wave 7 · [Query sources (RF-66)](rf-66-fuentes-consulta.en.md) and [identified customer (RF-67)](rf-67-cliente-identificado.en.md) | Available |
| · | Wave 8 · [Migration to MongoDB Atlas (RF-64)](rf-64-mongodb-atlas.en.md) | Migration verified in Wave 8. [RF-64 closed with evaluation and final accounting](#current-evaluation) |

## ⚠ Notes and limitations

> [!WARNING]
> Limit cleanup to disposable resources you own. Confirm authorization and recovery before removing data. The Docker and Compass Web notes apply to the local lab. The connection between `mongod` and `mongot` runs without TLS. Compose publishes ports on `127.0.0.1`. The mongot gRPC port (27028) stays unpublished. The Java application runs outside Compose. Use `--server.address=127.0.0.1` as shown in the startup instructions to listen only on the local machine.

1. **Lab versions.** The locally tested combination was MongoDB Community Server 9.0.8 with `mongot` 1.79.1. The M10 cluster uses Atlas search services.
2. **Compass Web is unofficial.** This community port of Compass runs in the browser. It supports data exploration, aggregations, and shell access. The "Search and Vector Search" section of the Indexes tab does not work with MongoDB Community. Manage search indexes from the shell using the *Open MongoDB shell* button. The official Compass Desktop client connects with the parameters above and includes that interface.
3. **Passwords in the URI.** Compass Web inserts passwords directly into its URI. Avoid the characters `@ : / ? # %`. Compass Web connects as an administrator and its shell can execute any command. It is published only on `127.0.0.1`. To have the browser prompt for a username and password, set `COMPASS_USERNAME` and `COMPASS_PASSWORD` in the environment file. To disable the shell, set `COMPASS_ENABLE_SHELL=false`.
4. **MongoDB data in project directories.** `./data/mongo` stores the database and `./data/mongot` stores the Search indexes. To delete the data, stop the services and empty both directories. Emptying only `data/mongo` would leave the indexes in `data/mongot` pointing to collections that no longer exist.
5. **PostgreSQL data in `./data/postgres`.** Starting with version 18, the image uses `/var/lib/postgresql/<versión>/docker`, so Compose mounts `/var/lib/postgresql` instead of `/var/lib/postgresql/data`.
6. **MongoDB secrets in a volume.** The keyfile and mongot password reside in the `mongo-secrets` volume because they require mode 400, which a Windows directory cannot preserve. `docker compose down -v` deletes the volume. The next `up` generates a new keyfile without affecting the data.

### Troubleshooting Atlas startup

Check the [launcher](../scripts/iniciar-atlas.ps1) from the root only on an authorized installation.

| Symptom | Checks and recovery |
|---|---|
| Port 8081 in use | Identify the local instance listening on the port before starting another. Stop only your own process. |
| Missing value or target mismatch | Review the required keys in the template. Use only the service DNS name in `WELLMART_ATLAS_HOST` and cross-check `HostAtlas`. Abort startup if the values differ. |
| User or role rejected | Check `wellmart_app` and the `wellmart_copilot` read-only role. Maintain least privilege. |
| Build error or multiple JARs | Verify Java 25 and repeat the build in a clean copy with a single artifact. |
| Service failure | Check Docker and the status of `postgres` and `fechas`. Preserve the volumes. |
| Empty input or error exit | Use the protected prompt only when both startup conditions hold. Check the exit code and target before retrying. |

See the [v1.3.0 audit](historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md) (Spanish).
