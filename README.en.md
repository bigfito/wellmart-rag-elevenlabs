# Wellmart ROC

[Español (México)](README.md) · **English (US)**

[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml) [![Version v1.0.0](https://img.shields.io/badge/version-v1.0.0-294F72)](https://github.com/bigfito/wellmart-rag-elevenlabs/releases/tag/v1.0.0)

> **"Bought 35 days ago. Delivered 21 days ago. Can I still request a return?"**
> Yes. The 30 calendar days start at delivery, not purchase. Final eligibility still depends on the item and its condition.

## The problem

In retail customer support, an operator has to cross-check three separate sources in seconds to give a reliable answer: current store policies, up-to-date FAQs, and the customer's actual orders. When those live in separate tools, two risks show up quickly: citing an outdated rule or exposing another customer's order data by mistake.

**Wellmart ROC** (*Retail Operations Copilot*) is a **demonstration copilot** built for a fictional retailer with synthetic data that brings that workflow into a single screen. It combines hybrid document retrieval, read-only transactional lookups, automated citation checks, optional bilingual voice, and a PII-free operational audit log.

[Case study](docs/case-study.en.md) · [Wiki (Non-technical guide)](https://github.com/bigfito/wellmart-rag-elevenlabs/wiki/Home-EN) · [Executive demo](guided-demo/demos.en.md#video-1--executive-demo-117-s) · [Technical demo](guided-demo/demos.en.md#video-2--technical-demo-592-s--9-min-52-s) · [Quick start](#quick-start) · [Language ES / EN](#language-es--en) · [E2E tests](e2e-agent/README.en.md)

[Interactive architecture (Spanish)](docs/wellmart-roc-architecture.html) · [Technical guide](docs/guia-tecnica.en.md) · [Test results](docs/guia-tecnica.en.md#-test-results) · [Database snapshots](data-backup/README.en.md) · [Atlas setup](docs/guia-tecnica.en.md#setting-up-atlas-m10-from-scratch)

![The cited passage starts the return window at delivery](guided-demo/img/demo-01-plazo-politica.png)

## How an answer is built

1. **Mandatory customer identification.** The operator searches for and selects the customer before connecting the agent. The server binds that customer to the session and never lets a chat message query another customer's orders.
2. **Hybrid search over current policies and FAQs.** MongoDB Atlas combines lexical and semantic search (`voyage-4` with `autoEmbed`), filtering by language and effective date so superseded documents are excluded.
3. **Server-controlled order and product lookups.** When a question needs order or price details, the model requests a tool, but the application executes fixed read-only SQL over six PostgreSQL views strictly scoped to the session customer.
4. **Verified drafting with literal citations.** Spring AI with Claude Opus 5.5 drafts the reply and a deterministic verifier checks every citation and figure before showing it to the operator, who can inspect the exact source passage in the **Evidence Thread**.
5. **Approved memory, voice, and PII-free audit trail.** Any long-term customer preference requires explicit operator approval. The operator can dictate live with **ElevenLabs Scribe v3 Live** and listen to verified replies with **ElevenLabs Text-to-Speech** (with millisecond evidence sync and optional **ElevenAgents** support), and the server records all operations in a structured log free of personal data.

[![Architecture of a support request](docs/img/arquitectura.png)](docs/img/arquitectura.png)

[Open the full diagram](docs/img/arquitectura.png) · [Read the technical steps](docs/guia-tecnica.en.md#-how-a-turn-works)

### Key architecture choices

- **PostgreSQL for orders and products:** the model never connects to the database; the application controls the read-only queries and customer isolation ([details](docs/operacion-y-decisiones.en.md#d1--postgresql-as-an-agent-tool)).
- **Spring AI on Java 25 and Spring Boot:** orchestrates each turn and its tools in a single typed application without adding unnecessary multi-agent graph overhead ([details](docs/operacion-y-decisiones.en.md#d6--spring-ai-instead-of-langgraph)).
- **MongoDB Atlas for knowledge and memory:** keeps policies, FAQs, conversation history, approved memories, and text/vector indexes in one store, with a local Community profile for lab runs ([details](docs/operacion-y-decisiones.en.md#d7--mongodb-atlas-for-memory-and-knowledge)).

<a name="-modelo-de-datos-en-mongodb"></a><a name="-el-flujo-de-un-turno"></a>[Walk through a turn](docs/guia-tecnica.en.md#-how-a-turn-works) · [Knowledge (Spanish)](data-models/mongodb-model/modelo-documental.html) · [Memory (Spanish)](data-models/mongodb-model/modelo-memoria.html) · [Orders (Spanish)](data-models/postgresql-model/modelo-relacional.html) · [Requirements matrix](docs/matriz-trazabilidad.en.md) · [MongoDB data model](docs/guia-tecnica.en.md#-mongodb-data-model)

## What was measured (`v1.0.0` · `main`)

All measurements were collected on synthetic data from the demonstration store (not live retail traffic):

- **Answer quality and retrieval:** on a synthetic 30-question evaluation bank, the copilot reached [**30/30 passed cases**](docs/guia-tecnica.en.md#current-evaluation) (`29/30` strict, `9/9` critical cases, `0` outdated citations, and `5/5` conversation checks; total LLM spend of `6.06 USD`). On the 19 measurable document questions, [top-3 hybrid retrieval](docs/guia-tecnica.en.md#retrieval-by-profile) reached **19/19** in the local lab and **18/19** on Atlas (compared to `14/19` lexical and `17/19` semantic).
- **Automated regression on `v1.0.0` (`main`):**
  - **Java (Surefire):** **1,839** tests across **130** classes with `0` failures, errors, or skipped tests (`323` covering the PII-free operational audit log).
  - **Node/JS:** **459** cases across **21** files (`138` frontend tests across `6` files: `actividad-agente`, `agente-voz`, `chat`, `conexion-agente`, `evidencia`, and `voz`).
  - **PowerShell and Python:** **133** PowerShell contract checks with test doubles and **121** Python tests (`13` corpus + `108` migration), verifying ES↔EN parity across **87/87** FAQs and **55/55** policies (**227/227** sections).
  - **Continuous integration in this repository:** **6/6** green jobs on `main` for release `v1.0.0` ([run `50956745321`](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/runs/50956745321)).
- **Real-browser E2E suite:** [M1–M9](e2e-agent/README.en.md) covers **257** cases in `--sin-llm` and **278** in `--completo` with `claude-opus-5-5` (M8 passed `21/21` offline and `26/26` full; voice suite M9 passed `8/8` offline with `0` credits). The [portable skill](.agents/skills/wellmart-e2e-browser/SKILL.md) can drive the same run from Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build, or Visual Studio.
- **Operations and customer data deletion:** <a name="️-eliminar-los-datos-de-un-cliente"></a>the [customer data deletion procedure](docs/guia-tecnica.en.md#-deleting-a-customers-data) was verified in isolated Community and Atlas environments while preserving operator accounts, PostgreSQL orders, and other customers' records. The Atlas M10 setup trial covered 32 steps, 7 permission checks, and 56 SQL rules; the full 90-page specification is available in [PDF](docs/wellmart-mongodb-rag-v1.pdf) (Spanish).

## Demos in Spanish

2 silent MP4s with Spanish captions and 0 audio tracks. The [demo page](guided-demo/demos.en.md) includes stills and verified checksums. The videos are distributed separately.

[Executive text guide · 117 s](guided-demo/guia-textual-ejecutiva.en.md) · [Technical text guide · 592 s](guided-demo/guia-textual-tecnica.en.md)

[![Executive demo · the answer](guided-demo/img/miniatura-ejecutiva-respuesta.png)](guided-demo/demos.en.md#video-1--executive-demo-117-s)

[![Technical demo · seven steps](guided-demo/img/miniatura-tecnica-siete-pasos.png)](guided-demo/demos.en.md#video-2--technical-demo-592-s--9-min-52-s)

<picture>
  <source media="(max-width: 720px)" srcset="docs/img/rf-66-movil.png">
  <img src="docs/img/rf-66-escritorio.png" alt="The Spanish source panel marks the cited return policy and lists related FAQs">
</picture>

[Mobile view](docs/img/rf-66-movil.png) · [How sources are selected](docs/rf-66-fuentes-consulta.en.md)

## Operational audit log without PII

The application writes access, customer, conversation, voice, memory, order, history, and catalog events to the `wellmart.auditoria` logger. Each line uses `key=value` and goes to the console and the rotating file `target/logs/auditoria-operativa.log`. `FiltroContextoAuditoria` correlates `reqId`, the operator, a `sessionHash`, and, when present, `clienteId` and `conversacionId`. `SanitizadorAuditoria` drops personal data, secrets, and line breaks. The log stays on the server: it stores no browser click telemetry and no new MongoDB or PostgreSQL documents. The full contract is in [application contracts](docs/contratos-aplicacion.en.md#operational-audit-without-pii).

## Language ES / EN

The interface, catalogs, copilot, and corpus run in Spanish or English.

- **Initial detection.** Without a valid cookie, `IdiomaLocaleResolver` reads `Accept-Language`. If the first preference with a positive weight is `en` or an `en-*` variant (`en`, `en-US`, `en-GB`, and so on), the app serves **EN**. Any other language, a missing header, or an invalid header falls back to **ES**.
- **Persistence.** The `wellmart_lang` cookie stores `es` or `en` for 30 days (`Max-Age=2592000`, `Path=/`, `HttpOnly`, `SameSite=Lax`; `Secure` follows `wellmart.acceso.cookie-segura`). An invalid cookie is ignored. The cookie takes priority over `Accept-Language` and also applies on `/login`.
- **`ES | EN` selector.** The `fragments/header.html` fragment posts to `POST /idioma` with CSRF. It appears in `.home-topbar` on `/login`, in `.app-topbar` below `64rem`, and in the `80px` `.carril` rail from `64rem`, above `.cuenta` and clear of `.app-nav`. The native buttons work with mouse and keyboard.
- **Switching during an active conversation.** `POST /idioma` accepts only `lang` in `{es, en}` and redirects with `303` to a safe internal path. The view reloads and keeps the thread and the identified customer. Messages already shown stay in their original language; new turns use the active language.
- **Corpus and data.** `knowledge-base/fuentes/` and `knowledge-base/fuentes-en/` cover 87 FAQs and 55 policies / 227 sections per language. MongoDB stores 174 FAQs and 454 sections, with `metadata.locale` and an `@en` suffix on English `_id` values. PostgreSQL exposes catalog `_en` columns through the read-only views.

**Load and reindex.** Locally, `python knowledge-base\carga\cargar_base_conocimiento.py` reads the TXT files in both languages, applies `01-colecciones-e-indices.js`, and leaves 174 FAQs and 454 sections. On an empty Atlas cluster the same load uses `CARGA_EMBEDDINGS=atlas_autoembed` and requires both `faq` and `policy` to be empty. If `wellmart` already holds all 628 documents, verify with `--skip-repeat`. If it still holds only the Spanish corpus, the expansion inserts the `@en` translations without emptying the collections. Details are in [knowledge-base/README.en.md](knowledge-base/README.en.md). The document model is in [MODELO-DATOS-MONGODB.en.md](data-models/mongodb-model/MODELO-DATOS-MONGODB.en.md) and the relational model is in [MODELO-DATOS-POSTGRESQL.en.md](data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.en.md).

## Bilingual voice (ElevenLabs)

On `/home`, after identifying the customer and clicking **Connect agent**, the application integrates three **ElevenLabs** services in Spanish and English on top of the verified copilot:

- **ElevenLabs Scribe v3 Live (real-time STT):** live dictation with manual commit and PII-free dynamic ES/EN keyterms (`POST /voz/scribe-token`, model `scribe_v3_live`), letting the operator review the transcript before submitting it.
- **ElevenLabs Text-to-Speech with timestamps:** reads each verified answer aloud (`POST /voz/sintetizar`, model `eleven_flash_v2_5` or optional `eleven_v4_turbo` with W3C PLS 1.0 ES/EN pronunciation dictionaries) using an interactive progress bar synced to the millisecond with the **Evidence Thread**.
- **ElevenAgents (optional conversational agent):** hybrid ES/EN voice agent backed by a Custom LLM (`POST /api/elevenlabs/v1/chat/completions`), server-side tools (`/api/elevenlabs/tools/*`), and a post-call webhook (`/api/elevenlabs/webhooks/post-call`). Its UI panel stays hidden by default (`wellmart.voz.agente-conversacional.habilitado=false`).

The `/api/elevenlabs/**` endpoints use a dedicated `@Order(0)` security chain, while `/voz/**` stays on the operator web session. Order tools resolve the customer solely from an opaque voice `sessionToken`, answers still pass citation verification, and any post-call summary remains a pending proposal awaiting operator approval. Technical details live in [docs/elevenlabs-voz.en.md](docs/elevenlabs-voz.en.md).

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
