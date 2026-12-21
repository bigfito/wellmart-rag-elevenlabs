# Wellmart ROC · Frontend v2 E2E tests

[Español (México)](README.md) · **English (US)**

The same run can be driven by Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build, or Visual Studio with a tool that can control a real browser. Node.js 24 prepares data and matrices and consolidates the evidence. The agent performs the interface actions. There are no npm dependencies, no mandatory browser driver, and no application changes.

## Startup

Work from the repository root. Use a test instance with the [SQL seed](../data-models/postgresql-model/02-datos-sinteticos.sql), loaded catalogs and indexes, history titles with citations, and secure operator access. See the [project startup](../README.en.md). The usual URL is `http://127.0.0.1:8081/login`. Tell the agent the authorized origin if it is different. Do not reinitialize shared data.

1. Give the agent the [portable skill](../.agents/skills/wellmart-e2e-browser/SKILL.md) and the [contract](AGENTS.md). If the environment does not discover skills automatically, ask it to read both files by path from the root. Choose a new run, mode, and modules.
2. Run these commands once for the run. Omit the module codes to include all nine.

```sh
node e2e-agent/scripts/extraer-datos.mjs
node e2e-agent/scripts/preparar-corrida.mjs revision-v2 --sin-llm M1 M2 M3
```

3. Example of a common instruction for the six agents, with the previous run prepared.

> Read `.agents/skills/wellmart-e2e-browser/SKILL.md` and `e2e-agent/AGENTS.md`. Execute the pending cases of plan revision-v2 in the local test environment through the active browser. Respect the plan mode, record evidence by ID, and consolidate when finished.

4. The agent generates both reports with the following command. Open `target/e2e-agent/revision-v2/INFORME.md` and review the counts against the plan.

```sh
node e2e-agent/scripts/consolidar-reporte.mjs revision-v2
```

The run name accepts ASCII letters, numbers, hyphens, and underscores. It must start with a letter or number and be at most 64 characters. The preparer refuses to reuse a folder. To resume, use its existing plan and execute only pending IDs. For an independent repetition, prepare another name.

## Coverage

| Module | Cases | Data and checks |
|---|---:|---|
| [M1 · Access](suites/M1-acceso-sesion.md) | 7 | Login, session, navigation, and errors |
| [M2 · Identification](suites/M2-clientes-identificacion.md) | 10 | Five criteria, ambiguity, validation, and change |
| [M3 · Orders](suites/M3-pedidos.md) | 5 | Ownership, amounts, and unified notice |
| [M4 · FAQs](suites/M4-faqs.md) | 63 | Three types, seven sort orders, two directions, sizes, and validity |
| [M5 · Policies](suites/M5-politicas.md) | 96 | Three types, twelve sort orders, validity, and anchors |
| [M6 · History](suites/M6-historial-fuentes.md) | 39 | Two surfaces, 36 combinations, reading, and evidence |
| [M7 · Conversation](suites/M7-conversacion-ia.md) | 8 or 23 | Two viewports and, in complete mode, 14 submissions and closing |
| [M8 · Internationalization](suites/M8-internacionalizacion.md) | 21 or 26 | Detection, selector, persistence, catalogs, orders, and ES ↔ EN conversation |
| [M9 · ElevenLabs voice](suites/M9-voz-elevenlabs.md) | 8 or 9 | Hybrid agent ES/EN, Listen/Review, Read aloud with millisecond sync, and integration security. Offline run uses 0 credits. |

The [preparer](scripts/preparar-corrida.mjs) expands 257 cases in `--sin-llm` or 278 in `--completo`. The second mode requires explicit authorization to use Claude and persist decisions in the lab. Use an instance with the real provider configured securely. Turns, greetings, and farewells may incur charges. To limit the paid run to the conversational module, use `node e2e-agent/scripts/preparar-corrida.mjs conversacion-v2 --completo M7`.

## Internationalization

The guide `suites/M8-internacionalizacion.md` details the 21 common cases and the five exclusive to `--completo`. To run only M8 without consumption, generate the dataset and prepare `node e2e-agent/scripts/preparar-corrida.mjs idiomas-01 --sin-llm M8`. Use fresh profiles for the three detection tests and the isolated service for language changes with the agent connected.

## Voice without provider credits

The guide `suites/M9-voz-elevenlabs.md` details the eight common cases and the ninth exclusive to `--completo`. Keep the first eight local in both modes. Start [`conexion-local.mjs`](scripts/conexion-local.mjs) and [`elevenlabs-local.mjs`](scripts/elevenlabs-local.mjs) on loopback. That pair covers the greeting, the farewell, and the local ElevenLabs HTTP and WebSocket stand-ins. The offline M9 run spends 0 ElevenLabs credits and 0 Anthropic credits. To prepare only M9, generate the dataset and run `node e2e-agent/scripts/preparar-corrida.mjs voz-m9-01 --sin-llm M9`. The longer notes are in `docs/elevenlabs-voz.en.md`.

## Local connection without an LLM

For `--sin-llm` use local services and indexes without billing. M7 and the M8 conversation cases require isolating the provider because the application requests a greeting and a farewell even with zero queries. The [connection service](scripts/conexion-local.mjs) listens only on loopback, accepts those two operations, and rejects other messages. It does not test Claude responses. Do not direct traffic from shared instances to this service.

With the project's local dependencies already available, start the service in one terminal.

```sh
node e2e-agent/scripts/conexion-local.mjs
```

In another terminal, start a **dedicated instance** of the application from the host with these arguments. The value `local` is an inert marker so configuration validation allows the connection. Do not use provider credentials. Keep the service address and the marker together in this run. If the port is occupied, do not reuse an instance of unknown configuration.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --spring.ai.anthropic.base-url=http://127.0.0.1:18081 --spring.ai.anthropic.api-key=local"
```

On other systems use `./mvnw` with the same arguments. Stop only your own processes with Ctrl+C when finished. Without verifiable isolation, follow the M7 and M8 blocks. Read-only suites can run separately.

## Data, evidence, and CI

The [extractor](scripts/extraer-datos.mjs) reads the [FAQ TXT files](../knowledge-base/fuentes/faqs), [policy TXT files](../knowledge-base/fuentes/policies), the [English catalogs](../knowledge-base/fuentes-en/), the seed, and the [evaluation questions](../src/test/resources/evaluacion/preguntas.json). In `target/e2e-agent/dataset.json`, search by ID or number, not by position. For M8 use `faqsEn`, `politicasEn`, `productosEn`, and `paisesEn` with the same business keys as their Spanish counterparts.

- `faqs` contains 87 records with questions, alternatives, keywords, and status. `politicas` contains 55 documents with 227 anchors. `vigente` reflects editorial status in the reference snapshot. Verify environment dates separately.
- `clientes` associates 10 numbers by insertion order after `RESTART IDENTITY` with own and foreign order numbers. `pedidos` includes holder, lines, shipping, and calculated total for the 35 order numbers. `productos` contains 15 SKUs and prices by `paises` code with currency.
- `preguntas` keeps 30 complete cases, including abstentions and forbidden sources. Additional adverse entries in the suites cite the original repository cases.

Outputs remain under `target/e2e-agent/<run>/`, ignored by Git. The [consolidator](scripts/consolidar-reporte.mjs) validates the [individual JSON files](plantillas/caso-resultado.schema.json), the screenshots, and plan coverage. Exit codes are `0` if everything passes, `1` if there are failures or blocks with a report, and `2` for invalid or incomplete data. Without a plan it accepts a manual collection and declares coverage unverified. The JSON report includes every case and count. Mixed failures appear in both improvement sections and are counted once.

To check the infrastructure without a browser or provider, run the self-tests. The link checker uses the Git inventory. Include new files with `git add -N -- e2e-agent .agents/skills/wellmart-e2e-browser` if they are not yet listed.

```sh
node e2e-agent/scripts/extraer-datos.mjs
node --test e2e-agent/scripts/*.test.mjs
node scripts/ci/verificar-enlaces.mjs
```
