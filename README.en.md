# Wellmart ROC

[Español (México)](README.md) · **English (US)**

[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml) [![Version v0.1.0](https://img.shields.io/badge/version-v0.1.0-294F72)](pom.xml)

**Bought 35 days ago. Delivered 21 days ago. Can I still request a return?** Yes. The 30 calendar days start at delivery. Eligibility still depends on the item and its condition.

Wellmart ROC (Retail Operations Copilot) helps support staff at a fictional retailer check the policy and the order. **Adolfo Orozco chose PostgreSQL for orders (D1)**. The application restricts each lookup to the customer in the session. MongoDB supplies the current policy. On synthetic data, **30/30 cases passed** after the judge reassessed the original answers once.

[Case study](docs/case-study.en.md) · [Wiki (Non-technical guide)](https://github.com/bigfito/wellmart-rag-elevenlabs/wiki/Home-EN) · [Executive demo](guided-demo/demos.en.md#video-1--executive-demo-117-s) · [Technical demo](guided-demo/demos.en.md#video-2--technical-demo-592-s--9-min-52-s) · [Quick start](#quick-start) · [Language ES / EN](#language-es--en) · [E2E tests](e2e-agent/README.en.md)

[Interactive architecture (Spanish)](docs/wellmart-roc-architecture.html) · [Technical guide](docs/guia-tecnica.en.md) · [Test results](docs/guia-tecnica.en.md#-test-results) · [Database snapshots](data-backup/README.en.md) · [UI mockups](frontend-mockups/README.en.md) · [Atlas setup](docs/guia-tecnica.en.md#setting-up-atlas-m10-from-scratch)

![The cited passage starts the return window at delivery](guided-demo/img/demo-01-plazo-politica.png)

## Demos in Spanish

2 silent MP4s with Spanish captions and 0 audio tracks. The [demo page](guided-demo/demos.en.md) includes stills and checksums. The videos are distributed separately.

[Executive text guide · 117 s](guided-demo/guia-textual-ejecutiva.en.md) · [Technical text guide · 592 s](guided-demo/guia-textual-tecnica.en.md)

[![Executive demo · the answer](guided-demo/img/miniatura-ejecutiva-respuesta.png)](guided-demo/demos.en.md#video-1--executive-demo-117-s)

[![Technical demo · seven steps](guided-demo/img/miniatura-tecnica-siete-pasos.png)](guided-demo/demos.en.md#video-2--technical-demo-592-s--9-min-52-s)

<picture>
  <source media="(max-width: 720px)" srcset="docs/img/rf-66-movil.png">
  <img src="docs/img/rf-66-escritorio.png" alt="The Spanish source panel marks the cited return policy and lists related FAQs">
</picture>

[Mobile view](docs/img/rf-66-movil.png) · [How sources are selected](docs/rf-66-fuentes-consulta.en.md)

## How an answer is built

Text and vector search bring back current policies and FAQs. The operator can open the cited passage and inspect other matches. The application asks for operator approval before storing long-term customer memory.

[![Architecture of a support request](docs/img/arquitectura.png)](docs/img/arquitectura.png)

[Open the full diagram](docs/img/arquitectura.png) · [Read the steps](docs/guia-tecnica.en.md#-how-a-turn-works)

**Adolfo Orozco** made three architecture decisions.

- [D1 · PostgreSQL](docs/operacion-y-decisiones.en.md#d1--postgresql-as-an-agent-tool) keeps orders and products in relational tables. The model can request a tool. The application controls the SQL and customer scope.
- [D6 · Spring AI](docs/operacion-y-decisiones.en.md#d6--spring-ai-instead-of-langgraph) integrates the tool loop into Java and Spring Boot. This workflow did not require multi-agent coordination with LangGraph.
- [D7 · MongoDB Atlas](docs/operacion-y-decisiones.en.md#d7--mongodb-atlas-for-memory-and-knowledge) stores documents and conversation context alongside text and vector indexes. The local lab uses its own embedding service.

<a name="-modelo-de-datos-en-mongodb"></a><a name="-el-flujo-de-un-turno"></a>[Walk through a turn](docs/guia-tecnica.en.md#-how-a-turn-works) · [Knowledge (Spanish)](data-models/mongodb-model/modelo-documental.html) · [Memory (Spanish)](data-models/mongodb-model/modelo-memoria.html) · [Orders (Spanish)](data-models/postgresql-model/modelo-relacional.html) · [68 requirements](docs/matriz-trazabilidad.en.md) · [MongoDB data model](docs/guia-tecnica.en.md#-mongodb-data-model)

[Documentation audit (Spanish)](docs/historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md)

## Evidence for the v1.3.0 release

- **Time display** converts timestamps to the configured time zone and preserves date-only values.
- **The setup trial** covered an isolated M10 installation without an LLM. The 32 steps included 7 permission checks and 50 SQL rules. Temporary access was removed.
- [Specification v0.61 (Spanish)](docs/wellmart-mongodb-rag-v1.docx), 90 pages in DOCX and [PDF (Spanish)](docs/wellmart-mongodb-rag-v1.pdf). [68 requirements](docs/matriz-trazabilidad.en.md) = 64 closed + 2 merged + 2 approved as optional. The audit matched 311 forward and 311 reverse edges across an inventory of 413 paths.
- **The regression suite** recorded **1,747 local tests** on the frozen test snapshot. Another **133 PowerShell checks** used test doubles and are counted separately.
- **Continuous integration** recorded the historical [6/6 validation run](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213) on `b5b01e7`. The badge now tracks `main`, where CI passes 6/6.
- <a name="️-eliminar-los-datos-de-un-cliente"></a>**[Customer data deletion](docs/guia-tecnica.en.md#-deleting-a-customers-data)** covered deletion in isolated Community and Atlas environments. Operator accounts in MongoDB's `usuario` collection and orders in PostgreSQL are outside its scope. Commercial access is read-only through 6 SQL views. Deleting one customer’s memory preserved the other customer’s records.
- [Top 3 retrieval](docs/guia-tecnica.en.md#retrieval-by-profile) on 19 questions. Text and semantic search found the expected sources in 14/19 and 17/19 on both profiles. Hybrid search reached 19/19 on Community and 18/19 on Atlas.
- **Answer quality** · [30/30 evaluated and passed](docs/guia-tecnica.en.md#current-evaluation), 29/30 strict, 9/9 critical (Q22–Q30), 0 outdated citations and 5/5 independent reviews. Separate conversation checks (23a–23e) passed 5/5. Total LLM spend including the conversation and rejudging was 6.057800 USD.

## Operational audit log without PII

The application writes access, customer, conversation, voice, memory, order, history, and catalog events to the `wellmart.auditoria` logger. Each line uses `key=value` and goes to the console and the rotating file `target/logs/auditoria-operativa.log`. `FiltroContextoAuditoria` correlates `reqId`, the operator, a `sessionHash`, and, when present, `clienteId` and `conversacionId`. `SanitizadorAuditoria` drops personal data, secrets, and line breaks. The log stays on the server: it stores no browser click telemetry and no new MongoDB or PostgreSQL documents. The contract is in [application contracts](docs/contratos-aplicacion.en.md#operational-audit-without-pii).

## Current verified state on `feat/auditoria-operativa-sin-pii` · `4b43ed1`

The historical `v1.3.0` cut remains in [docs/auditoria-documental/v1.3.0/](docs/historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md). The figures below belong to branch `feat/auditoria-operativa-sin-pii` at commit `4b43ed1`. No new release tag is claimed.

- **Java.** Surefire ran **1,828** tests in **129** classes, with 0 failures. Of those, **323** cover the operational audit.
- **Node/JS.** **459** cases in **21** files. The **6** frontend files cover **138** tests across `actividad-agente`, `agente-voz`, `chat`, `conexion-agente`, `evidencia` and `voz`. The total includes tests in `e2e-agent/scripts/`.
- **PowerShell.** **133** contract checks with test doubles (2/2 contracts).
- **Python.** **121** tests (**13** corpus + **108** migration) and ES↔EN parity of **87/87** FAQs and **55/55** policies (**227/227** sections).
- **E2E suite.** [M1–M9](e2e-agent/README.en.md) ran in a real browser. M8 closed **21/21** in `--sin-llm` and **26/26** in `--completo` with the configured model `claude-opus-5-5` (Claude Opus 5.5). M9 closed **8/8** in `--sin-llm` with 0 ElevenLabs or Anthropic credits. The preparer expands 257 cases in `--sin-llm` and 278 in `--completo`.

The [portable skill](.agents/skills/wellmart-e2e-browser/SKILL.md) can drive the same run from Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build, or Visual Studio.

## Language ES / EN

The interface, catalogs, copilot, and corpus run in Spanish or English.

- **Initial detection.** Without a valid cookie, `IdiomaLocaleResolver` reads `Accept-Language`. If the first preference with a positive weight is `en` or an `en-*` variant (`en`, `en-US`, `en-GB`, and so on), the app serves **EN**. Any other language, a missing header, or an invalid header falls back to **ES**.
- **Persistence.** The `wellmart_lang` cookie stores `es` or `en` for 30 days (`Max-Age=2592000`, `Path=/`, `HttpOnly`, `SameSite=Lax`; `Secure` follows `wellmart.acceso.cookie-segura`). An invalid cookie is ignored. The cookie takes priority over `Accept-Language` and also applies on `/login`.
- **`ES | EN` selector.** The `fragments/header.html` fragment posts to `POST /idioma` with CSRF. It appears in `.home-topbar` on `/login`, in `.app-topbar` below `64rem`, and in the `80px` `.carril` rail from `64rem`, above `.cuenta` and clear of `.app-nav`. The native buttons work with mouse and keyboard.
- **Switching during an active conversation.** `POST /idioma` accepts only `lang` in `{es, en}` and redirects with `303` to a safe internal path. The view reloads and keeps the thread and the identified customer. Messages already shown stay in their original language; new turns use the active language.
- **Corpus and data.** `knowledge-base/fuentes/` and `knowledge-base/fuentes-en/` cover 87 FAQs and 55 policies / 227 sections per language. MongoDB stores 174 FAQs and 454 sections, with `metadata.locale` and an `@en` suffix on English `_id` values. PostgreSQL exposes catalog `_en` columns through the read-only views.

**Load and reindex.** Locally, `python knowledge-base\carga\cargar_base_conocimiento.py` reads the TXT files in both languages, applies `01-colecciones-e-indices.js`, and leaves 174 FAQs and 454 sections. On an empty Atlas cluster the same load uses `CARGA_EMBEDDINGS=atlas_autoembed` and requires both `faq` and `policy` to be empty. If `wellmart` already holds all 628 documents, verify with `--skip-repeat`. If it still holds only the Spanish corpus, the expansion inserts the `@en` translations without emptying the collections. Details are in [knowledge-base/README.en.md](knowledge-base/README.en.md). The document model is in [MODELO-DATOS-MONGODB.en.md](data-models/mongodb-model/MODELO-DATOS-MONGODB.en.md) and the relational model is in [MODELO-DATOS-POSTGRESQL.en.md](data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.en.md).

## Bilingual voice

On `/home`, identify the customer and click **Connect agent**. The Spring AI chat with Claude Opus 5.5 supports dictation, review and reading answers aloud. The ElevenAgents panel is hidden by default (`wellmart.voz.agente-conversacional.habilitado=false`). `/api/elevenlabs/**` uses a dedicated `@Order(0)` chain. `/voz/**` stays on the web session. Order tools take the customer only from the opaque voice `sessionToken` (D1, RF-28). Answers still pass RF-08, and a post-call summary becomes only a pending RF-04 proposal. The longer notes are in `docs/elevenlabs-voz.en.md`. Offline M9 uses the local simulators and spends 0 credits.

## Quick start

Use Java 25, Docker Compose and PostgreSQL 18. Start at the repository root with the [configuration guide](docs/guia-tecnica.en.md#-getting-started). Keep credentials private. Use only an authorized test environment. The application and PostgreSQL run locally.

- <a name="mongodb-atlas--entorno-operativo"></a>**Atlas** is the default. [Prepare an empty M10](docs/guia-tecnica.en.md#setting-up-atlas-m10-from-scratch), [seed Atlas from the Community snapshot](data-backup/ATLAS-MIGRATION-GUIDE.en.md), or [start an existing installation](docs/guia-tecnica.en.md#mongodb-atlas--operational-environment) with its indexes, operator and read-only SQL role already in place.
- <a name="-puesta-en-marcha"></a>**Community** uses the `local` profile. [Restore the preloaded snapshots](data-backup/README.en.md) (fastest), [set up a fresh lab from scratch](docs/guia-tecnica.en.md#-getting-started), or [resume an existing one](docs/guia-tecnica.en.md#mongodb-community--local-lab). Setup can replace data. Check the destination first.

<a name="️-cómo-arrancar-la-aplicación"></a>[Run the tests](docs/guia-tecnica.en.md#-running-the-test-suites) · [E2E tests](e2e-agent/README.en.md) · [Evaluation](docs/guia-tecnica.en.md#-evaluation) · [Limitations and precautions](docs/guia-tecnica.en.md#-notes-and-limitations) · [Start the application](docs/guia-tecnica.en.md#-starting-the-application)

On a **prepared** installation, run only the block for your profile from PowerShell. You can run the application **Dockerized** (slim Java 25 `jlink` image in `docker-compose.yml`, startup order `postgres` → `fechas` → `app`) or directly on the host with Maven:

**Atlas (Docker, default profile)**

```powershell
docker compose up -d --wait app
```

**Atlas (host launcher)** — reads the private root configuration file and prompts only when `MONGODB_ATLAS_PASSWORD` is empty and the URI template still contains `${MONGODB_ATLAS_PASSWORD}`.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\iniciar-atlas.ps1
```

**Community (Docker, full local stack)** · [Review the lab checks](docs/guia-tecnica.en.md#-checking-the-environment). The smoke tests recreate the disposable database.

```powershell
$env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait
```

**Community (host Maven run)**

```powershell
docker compose up -d --wait mongod mongot postgres fechas embeddings
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

Open `http://127.0.0.1:8081/login`. Sign-in, catalogs, order views, and local vector search (`voyage-4-nano`) run without external API keys. Live generative answers from the copilot require your own `ANTHROPIC_API_KEY` and separate authorization. Keep the explicit loopback binding for direct starts. Stop with `Ctrl+C` and shut down only services you started.
