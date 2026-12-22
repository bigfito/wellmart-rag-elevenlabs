# Running Wellmart ROC on Atlas or in the local lab

[Español (México)](operacion-y-decisiones.md) · **English (US)**

The [Atlas cutover](../migration/8H-VERIFICACION.en.md#cutover-results) made the M10 the operational target. The [v1.0.2 lab](historico/estabilizacion-v1.0.2/README.en.md) provides the pre-migration baseline. Follow the [technical guide](guia-tecnica.en.md#-getting-started) to set up a new machine. See the [MVC and SSE contracts](contratos-aplicacion.en.md) for parameters, HTTP status codes, and turn events.

## Choosing the target

Start the application from the repository root so it can read the environment file. Check the active profile and the target before you proceed. Both databases are named `wellmart`. Switching profiles does not synchronize their data.

| Run | MongoDB | Compose services |
|---|---|---|
| Application without an explicit profile or with `atlas` | M10 over TLS. The [configuration](../docs/guia-tecnica.en.md#-getting-started) builds `MONGODB_ATLAS_URI` from the Atlas DNS name, username, and password. | `postgres` and `fechas`. Atlas generates embeddings with `autoEmbed` |
| Application with `local` | Community through `MONGODB_URI`. | `postgres`, `fechas`, `embeddings`, `mongod`, and `mongot` |
| [Tests and evaluations](../src/test/resources/config/application.properties) | Local by default. Check any explicit profile selection. | Depends on test scope |

The [launcher](../scripts/iniciar-atlas.ps1) prompts for the password if MONGODB_ATLAS_PASSWORD is empty and the URI still contains its placeholder. A direct start requires the password to be available beforehand. Do not combine the two profiles. Reserve `atlas,seed` or `local,seed` for authorized registration with the corresponding account. See the [configuration guide](../migration/8G-CONFIGURACION.en.md#runtime-profiles). To resume operation on Community after writing to Atlas, follow the [rollback procedure](../migration/MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes).

## Profiles, indexes, and thresholds

The table distinguishes combinations that pass startup validation from those with verified support. See `application.yml`, `application-atlas.yml`, and `application-local.yml` for effective values. See `ValidacionLocal`, `ValidacionAtlas`, and `PerfilesMongoTests` for startup behavior. Those tests check whether the context starts or rejects the configuration. They neither connect to MongoDB nor measure retrieval.

[Per-profile measurements](guia-tecnica.en.md#retrieval-by-profile) confirmed the thresholds. The following sources document each measured value at revision `4d1aea6a6d31706a6ebd6b1ef7e8d6f221d529c1`.

| Threshold | Profile | Evidence |
|---|---|---|
| History 0.70 | `atlas` | [Subphase B log](../migration/SUBFASE-B-PLAN.en.md) and `application-atlas.yml` |
| Customer memory 0.68 | `atlas` | The same subphase B log and `application-atlas.yml` |
| Semantic and hybrid 0.667 | `atlas` | [Retrieval and relevance](../migration/OLA-8-AVANCE.en.md#retrieval-and-relevance). The lowest business score was 0.66803 and the highest unrelated score was 0.66544 |
| History 0.69, memory 0.66, and copilot 0.66 | `local` | Measurements from December 11, 2026 in `application.yml` |

| Profile | Search | Title and customer memory | Indexes the mode ensures are present | History threshold | Memory threshold | Semantic and hybrid threshold | Command |
|---|---|---|---|---|---|---|---|
| `local` | `local` | `local` | `faq_search_index`, `faq_vector_index`, `policy_search_index`, `policy_vector_index`, `session_text_index`, `session_vector_index`, `memory_vector_index` | 0.69 | 0.66 | 0.66 | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"` |
| `atlas` (default) | `atlas-auto-embed` | `atlas-auto-embed` | `faq_search_index`, `faq_vector_index` and `policy_search_index`, `policy_vector_index` with an `autoEmbed` definition on `content`, plus `session_text_index`, `session_autoembed_index`, `memory_autoembed_index` | 0.70 | 0.68 | 0.667 | `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"` or `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=atlas" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"` |

The copilot’s text search threshold remains 0 in both profiles. The local model is `voyage-4-nano`. Atlas uses `voyage-4`.

The commands in the table bind only to the local machine, as in the [technical guide](guia-tecnica.en.md#mongodb-community--local-lab) for the `local` profile. The default profile is already `atlas`, so the first Atlas command omits the profile and sets `--server.address=127.0.0.1`. The second specifies it with `-Dspring-boot.run.profiles=atlas`. The [launcher](../scripts/iniciar-atlas.ps1) starts the JAR directly with `SPRING_PROFILES_ACTIVE=atlas` and `SERVER_ADDRESS=127.0.0.1` instead of using the wrapper.

**Verified configurations.** The lab uses the `local` profile with both modes set to `local`. The `atlas` profile with both modes set to `atlas-auto-embed` matches the subphase B deployment, including the B9 cleanup. In that mode, script `04` does not recreate `session_vector_index` or `memory_vector_index`. The validator still accepts `title_embedding` and `memory_embedding` for compatibility. The application omits both fields on write.

**Allowed at startup but unverified.** Under the `atlas` profile, `PerfilesMongoTests` allows `wellmart.memoria.modo-vector=local` and `atlas-auto-embed` to start. `ValidacionAtlas` accepts the value `local`. After B9 the operational database lacks the local vector indexes, so this combination cannot retrieve titles or memories by local vector. Using it again would require rebuilding those indexes and repopulating the vectors, as documented in subphase B. Do not use it for normal operation.

**Rejected.** The `local` profile does not allow `atlas-auto-embed` for search or memory. Activating `local` and `atlas` together also prevents startup. If `WELLMART_ATLAS_HOST` is set, the `atlas` profile must use `atlas-auto-embed` for search.

The memory script runs independently of the Spring profile. In the lab, the [technical guide](guia-tecnica.en.md#-creating-and-testing-the-collections) runs it through mongosh inside Compose without setting `WELLMART_VECTOR_MODE` (the effective value is `local`). On Atlas, `migration/aplicar_subfase_b.ps1` sets `WELLMART_VECTOR_MODE=atlas_autoembed` without opening an application session.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\migration\aplicar_subfase_b.ps1 -Base wellmart_prueba
```

The launcher defaults to `wellmart_prueba`. `wellmart` requires explicit confirmation. The launcher does not replace an old `04` script. Before connecting, it checks that the file in this checkout defines `session_autoembed_index`.

## Before a demo

1. Identify the checkout with `git rev-parse --short HEAD`. Check that `docker context show` points to the intended engine. From the root, inspect `docker compose ps -a` and `docker compose config --services`. Never publish the expanded configuration because it may contain credentials.
2. Determine whether this is a fresh installation or a restart. On restart, preserve local data, users, and secrets. The [Compose file](../docker-compose.yml) defines project `rag-mongodb-atlas-11labs`. A different branch or worktree does not isolate its ports, databases, or volumes.
3. Check the write target in the table below. Reserve an isolated environment with no concurrent activity for integration tests. If you cannot confirm the target, stop before running the command.
4. For an existing installation, start services as described in the [technical guide](guia-tecnica.en.md#-starting-the-application). Bind the application to the local machine only. Check sign-in and both catalogs before connecting the agent. The greeting and provider requests consume quota. For a demo without new calls, use [historical results](cierre-rf41.en.md).

## What each operation can change

Administration scripts select their target independently of the Spring profile. RF-47 uses Compose. [RF-33](guia-tecnica.en.md#-deleting-a-customers-data) requires an explicit local or Atlas target and a restricted identity. Tests ran in isolated Community and Atlas environments without authorization to delete operational data. MongoDB stores operators in usuario. Business access in PostgreSQL is read-only through 6 SQL views. [8H](../migration/8H-VERIFICACION.en.md#service-and-isolation-checks) verified RF-33 on Atlas by count only and tested deletion on an isolated copy. For [loading](../knowledge-base/carga/mongosh_runner.py), check `CARGA_MONGODB_URI`, `WELLMART_DB`, and `CARGA_EMBEDDINGS` separately. On Atlas, the last value must be `atlas_autoembed`.

| Operation | Affected data and precautions | Verification |
|---|---|---|
| [RF-47](../scripts/verificar-entorno.ps1) | Preserves application data. Tests [03](../data-models/mongodb-model/03-prueba-indices.js), [06](../data-models/mongodb-model/06-prueba-memoria.js), and [09](../data-models/mongodb-model/09-prueba-operadores.js) create and drop a dedicated disposable database, including at startup. This permission excludes all other data. | In the container, confirm the effective value of `WELLMART_PRUEBA_DB` or its default `wellmart_prueba`. Reserve a database separate from the application with no data to retain. Check each stage and compare business data before and after the run in the isolated copy. |
| [Corpus](../knowledge-base/README.en.md) | Loading replaces documents and removes missing entries in `wellmart.faq` and `wellmart.policy`. The repeatability check reloads by default. | Compare PDFs without MongoDB using `python knowledge-base/verificar_corpus.py`. Use `python knowledge-base/carga/verificar_mongodb.py --skip-repeat` to skip reloading. This leaves repeatability untested. |
| [RF-33 deletion](../scripts/eliminar-datos-cliente.ps1) | Counting and deleting have different effects. Remain in count mode until you confirm the customer, instance, and authorization. | Check the receipt, counts, indexes, and lock. For code 3 or 4, use -SoloVerificar without repeating deletion. Verify that other customers’ conversations and order data remain unchanged. |
| [Dates](../data-models/postgresql-model/06-actualizar-fechas.sql) | The `fechas` service adjusts order dates. A concurrent update can distort comparisons between copies. | Compare the same snapshot of `retail.control_fechas` and run the [56 rules](../data-models/postgresql-model/05-verificar-datos.sql) with the verification account. |

RF-47 requires operational isolation. A configurable name alone cannot guarantee an empty database. An interruption can leave test data behind. If the target is uncertain, do not rerun the command to clean up.

## Troubleshooting and recovery

| Symptom | Check first | Confirm recovery |
|---|---|---|
| Sign-in fails | On Atlas check DNS, network access, TLS, and the application account. Locally check `mongod`. In both cases check operator registration and the lockout or expiration message. Diagnose before repeating registration or sign-in attempts. | The authorized operator can open the conversation screen and sign out. |
| No greeting | Provider configuration, availability, and permission to use the service. Keep the key and local file private. | The catalog works independently. With authorization, verify that connecting and reloading produce only one greeting. |
| Semantic search fails | On Atlas inspect the `autoEmbed` indexes for FAQs, policies, history, and memories. A Voyage failure affects knowledge, history, and memory together. On Community check `embeddings`, `mongot`, and the indexes. Distinguish service unavailability from an empty list. | Try text search and repeat the semantic query once the service recovers. |
| Customer or order lookups fail | PostgreSQL status and permissions on all six views. The copilot account has read-only access. | Repeat the query with a synthetic customer and confirm that the context persists. |
| Events stop arriving | Check the existing execution as described in [RF-63](rf-63-actividad-agente.en.md). Avoid resubmitting the turn. | Retrieve the result once and verify that there are no duplicates. |

The [log](../src/main/resources/application.yml) goes to `target/logs/rag-mongodb-atlas-11labs.log`. The operational audit log is separate, in `target/logs/auditoria-operativa.log`. Before cleanup, keep only the evidence you need outside the repository, without personal information or credentials. When reporting a failure, include the revision, time, stage, error category, and verification result. Omit the customer’s question and debug profile contents.

## Health probes and metadata (Spring Boot Actuator)

The Spring Boot Actuator 4.2.1 [configuration](../src/main/resources/application.yml) exposes only `health` and `info`. With `probes.enabled: true` and `show-details: never`, health routes allow public `GET` and `HEAD` requests without creating an HTTP session or revealing internal details.

| Route | Purpose |
|---|---|
| `/actuator/health` | Check the overall health of the application. |
| `/actuator/health/liveness` | Check whether the application is alive. Docker’s `HEALTHCHECK` uses this probe. |
| `/actuator/health/readiness` | Check whether the application is ready to receive traffic. |
| `/actuator/info` | View the build metadata that `build-info` generates. Requires an authenticated session. |

Actuator does not expose `env`, `beans`, `configprops`, `heapdump`, `mappings`, `loggers`, or `threaddump` over HTTP.

## Operational audit log

The audit runs entirely on the server and does not persist events in MongoDB or PostgreSQL. [`logback-spring.xml`](../src/main/resources/logback-spring.xml) writes the `wellmart.auditoria` logger to the console and to the rotating file `target/logs/auditoria-operativa.log`. `WELLMART_AUDIT_LOG_FILE` changes the path. If it is empty, [`RutaArchivoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/RutaArchivoAuditoria.java) places the file next to the main log.

Rotation combines size and day: each file reaches `10MB`, history lasts `14` days, and the total cap is `100MB`. Rotated files use the pattern `auditoria-operativa.log.%d{yyyy-MM-dd}.%i.gz`. The main application log keeps its own 7-day retention in `application.yml`.

Each line uses `key=value`. [`SanitizadorAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/SanitizadorAuditoria.java) keeps an IP address only when it is a syntactically valid IPv4 or IPv6 value (`ofuscarIp`) and redacts other sensitive values. Do not copy names, emails, phones, queries, model answers, tokens, or signed URLs from the log: those values must not appear. The field and event contract is in [application contracts](contratos-aplicacion.en.md#operational-audit-without-pii).

Stop the application from the console or run configuration that started it. In a dedicated copy, run `docker compose down` from its root without deleting volumes. Check with `docker compose ps -a` and confirm that the application port is free. Keep the data directories and secrets volume for the next session.

## Current decisions and diagram scope

This record summarizes decisions documented in the repository. The original references preserve the historical details.

| Decision | Need and alternative | Consequence and source |
|---|---|---|
| D1. Orders in PostgreSQL | Show how the agent decides whether to call an external tool to answer a question. Avoid duplicating orders and the relational catalog in MongoDB. | Parameterized queries and a role limited to views. The [order model](../data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.en.md) describes the eleven business tables and the auxiliary table. The [rationale](#d1--postgresql-as-an-agent-tool) explains the intent. |
| D2. Retrieval by profile | Combine text and meaning with per-collection indexes. The generic single-collection vector store cannot cover all four fields. | Atlas uses `voyage-4` with `autoEmbed` for knowledge, titles, and memories ([subphase B](../migration/SUBFASE-B-PLAN.en.md)). The lab uses `voyage-4-nano` locally for all four fields. [Knowledge queries](../data-models/mongodb-model/MODELO-DATOS-MONGODB.en.md) and [memory queries](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.en.md) use different filters for different purposes. A model change requires reviewing indexes and thresholds. |
| D3. Data separation | Separate screen views from results available to model tools. | The application preserves operator-entered free text and can send it to the model. [RF-28](matriz-trazabilidad.en.md) does not automatically anonymize that text. |
| D4. Independent migrations | Change one engine at a time to identify the cause of observed differences. | [RF-64](rf-64-mongodb-atlas.en.md) keeps the application and PostgreSQL 18 local after the Atlas migration. |
| D5. Optional RF-68 (December 14, 2026) | Focus the project on MongoDB services. | [RF-68](matriz-trazabilidad.en.md#rf-68-optional-migration-to-cloud-sql) is approved as optional, with no implementation planned. The team removed the wave 9 preparation resources. |
| D6. Spring AI orchestration (December 15, 2026) | Add an agent with retrieval to a Java and Spring Boot application while limiting complexity. The challenge requested LangGraph as the alternative. | A turn follows a fixed sequence with an optional tool call limit and no agent graph. The [rationale](#d6--spring-ai-instead-of-langgraph) covers the choice and when to revisit it. |
| D7. MongoDB Atlas for memory and knowledge (December 15, 2026) | Manage semistructured data, conversation memory, and business knowledge with text and vector search. The original local Community Server remains available as a lab. | Memory and knowledge share a platform, and Atlas generates embeddings. Orders stay in PostgreSQL (D1). See the [rationale](#d7--mongodb-atlas-for-memory-and-knowledge). |

The [architecture diagram](wellmart-roc-architecture.html) (Spanish) shows a turn that calls the model. Greetings, locally resolved turns, and the activity channel follow different paths. Data diagrams show selected fields and relationships. For all validators and constraints, see the scripts linked from each model.

### D1 · PostgreSQL as an agent tool

Current decision. The project owner confirmed the intent on December 15, 2026.

- **Intent.** The relational order and product catalog database illustrates how an agent works. The model reasons about the customer’s question and decides whether it needs an external tool. PostgreSQL provides that extra source of information to help answer the question accurately.
- **Implementation.** The [copilot service](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) makes four order and product tools available to the model during a turn. The [configuration](../src/main/java/cloud/bigfito/rag/config/copiloto/CopilotoAiConfig.java) leaves the choice to the model. When it requests a tool, the application runs a fixed, parameterized query with a read-only role and returns the result to the model.
- **Scope.** This example uses one read-only external source with no call limit by default. The model decides when to ask. The application controls which tools exist, which SQL runs, and which customer owns the order.

### D6 · Spring AI instead of LangGraph

Current decision. The project owner confirmed the rationale on December 15, 2026.

- **Context.** Wellmart ROC adds agentic RAG capabilities to an enterprise architecture built on Java and Spring Boot. The challenge called for agent orchestration with LangGraph.
- **Alternative.** LangGraph offers advanced orchestration, state persistence, and multi-agent coordination. The initial requirements did not call for that level of sophistication.
- **Rationale.** For this use case, Spring AI offered a better balance of functionality, integration with the existing stack, architectural simplicity, and maintainability. The decision makes no claim of general superiority over LangGraph.
- **Implementation.** Spring AI 2.1.1 provides the [model client and tool loop](../src/main/java/cloud/bigfito/rag/config/copiloto/CopilotoAiConfig.java), with a per-turn limit only when `wellmart.copiloto.maximo-herramientas` is positive. Its annotations declare the four [order](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/PedidoHerramientas.java) and [product](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/ProductoHerramientas.java) tools that read PostgreSQL. Its session module manages conversation memory, which a [custom repository](../src/main/java/cloud/bigfito/rag/repository/memoria/MongoSessionRepository.java) stores in MongoDB. Knowledge, history, and customer memory retrieval use the custom aggregations from D2. The Spring AI vector store is disabled.
- **Consequences.** The [copilot service](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) runs turn steps in a fixed order. There is no declared graph, multi-agent coordination, or branch-specific state. MongoDB retains state between turns.
- **When to revisit.** Reconsider if the use case comes to require multi-agent coordination or the state persistence available in LangGraph.

### D7 · MongoDB Atlas for memory and knowledge

Current decision. The project owner confirmed the rationale on December 15, 2026. [RF-64](rf-64-mongodb-atlas.en.md#confirmed-target) records target authorizations.

- **Context.** The agentic RAG system manages semistructured data, conversation memory, and business knowledge. It needs a platform for document storage and knowledge retrieval.
- **Rationale.** This design combines document flexibility, persistent context, and semantic retrieval in a coherent, maintainable architecture. The document model stores conversations, messages, customer preferences, FAQs, and policies without imposing a rigid relational schema. Atlas supports text and vector search for both keyword matches and semantic similarity.
- **Alternative.** Before the cutover, the application used MongoDB Community Server with a local search engine. That setup remains available as a lab. It supports the same search modes and requires local maintenance of the search engine and embedding service.
- **Implementation.** The `wellmart` database has six collections covering knowledge (`faq` and `policy`), conversations (`session` and `session_event`), customer memories (`customer_memory`), and operators (`usuario`). Each document collection has a schema validator defined in the [knowledge](../data-models/mongodb-model/01-colecciones-e-indices.js), [memory](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js), and [operator](../data-models/mongodb-model/08-operadores-coleccion-e-indices.js) scripts. Searches under D2 use `$search`, `$vectorSearch`, and `$rankFusion`. Atlas generates embeddings with `autoEmbed`. Application repositories use Spring Data MongoDB and the MongoDB driver. The custom repository from D6 stores Spring AI conversation memory.
- **Consequences.** Memory and knowledge share one platform. With the `atlas` profile, the application needs neither a local search engine nor a local embedding service. Orders and the product catalog remain in PostgreSQL (D1). The application depends on connectivity to Atlas. The local lab remains available for comparison and [rollback](../migration/MIGRATION-TO-ATLAS.en.md#5-rollback-to-the-local-environment-without-losing-changes).

### Monitoring the Atlas history threshold

On December 15, 2026, the title threshold remained at **0.70**. The team recalculated [B2 results](../migration/b2-puntajes.csv) and the [two-topic title measurements](../migration/umbral-historial-dos-temas.csv) by comparing each score to the inclusive minimum. The data is synthetic.

| Query type | Single-topic titles | Two-topic titles |
|---|---:|---:|
| Valid paraphrases | 20/20 | 20/20 |
| Valid short searches | 10/10 | 9/10 |
| Unrelated to retail | 0/20 | 0/20 |
| Retail-related with no expected match | 2/15 | 0/15 |

The fractions show how many queries reached the semantic threshold. The short query “puntos Aura” fell below it with a two-topic title. Hybrid search recovered the match through text search. See the [subphase B log](../migration/SUBFASE-B-PLAN.en.md#activity-log) for the decision and other values tested.

The threshold still needs comparison against actual usage. When reviewing history searches, distinguish search mode, query length, and whether the title covers one or several topics. Count irrelevant results and missing expected conversations separately. Keep only aggregates, excluding questions, titles, identifiers, and customer data. Compare both errors on the same cases before adjusting the threshold. RF-41 evaluates copilot answers and customer memory, whose Atlas threshold is **0.68**. History requires a separate measurement.

### Editable diagram sources

| Diagram | Editable source | Interactive view |
|---|---|---|
| Architecture | [wellmart-roc.architecture.json](diagramas/wellmart-roc.architecture.json) | [Turn flow](wellmart-roc-architecture.html) (Spanish) |
| MongoDB | [modelo-documental.erd.json](diagramas/modelo-documental.erd.json) | [Policies and FAQs](../data-models/mongodb-model/modelo-documental.html) (Spanish) |
| MongoDB | [modelo-memoria.erd.json](diagramas/modelo-memoria.erd.json) | [Memory and operators](../data-models/mongodb-model/modelo-memoria.html) (Spanish) |
| PostgreSQL | [modelo-relacional.erd.json](diagramas/modelo-relacional.erd.json) | [Orders](../data-models/postgresql-model/modelo-relacional.html) (Spanish) |

Edit the corresponding JSON and regenerate the view from the repository root. The `meta.output` field identifies the target HTML. Git ignores the `.archify/` working directory and generation receipts, which may contain local paths. Check staged files with `git diff --cached --name-only` before publishing.

## Maintaining evidence

When a path or rule changes, update the contracts, tests, and [matrix](matriz-trazabilidad.en.md) in the same delivery. Link approved scope changes to the specification. Retain the commit, exclusions, and environment for every run. If a diagram changes, update its editable source and verify that the HTML view, README image, and copy in the specification all reflect the same revision.
