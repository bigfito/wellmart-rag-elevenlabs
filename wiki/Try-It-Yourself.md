[Español (México)](Pruebalo-Tu-Mismo.md) · **English (US)**

# Try It Yourself

## Preview the screens without an account

Open [frontend-mockups/v2/index.html](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/frontend-mockups/v2/index.html) from a local copy of the project. Pick any of the 23 v2 views. The [mockup guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/frontend-mockups/README.en.md) explains which interactions work offline.

## Run the bilingual app locally

Use Docker Compose, Java 25 and PowerShell at the project root. Follow the [configuration guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.en.md#-getting-started) to set up your private environment. Choose the `local` profile for Community. Atlas is the default. Voice keys belong in a private copy of [`.env.example`](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/.env.example); leave them empty if you only need the text copilot.

**Use an isolated lab.** Restoring with `--clean` or `--drop` can replace existing data. Check the destination and compare SHA-256 values with the [snapshot inventory](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.en.md#inventory) before restoring. Skip restoration if your lab is ready.

| Snapshot · 20261220 | What to expect |
|---|---|
| `postgresql-snapshot-20261220.dump` | PostgreSQL 18.7 · 12 tables, **5,773 rows**, bilingual `*_en` columns, 6 views and **56/56** integrity rules |
| `mongodb-snapshot-20261220.archive.gz` | MongoDB Community 9.0.8 · **859 documents** in 6 collections, including 174 FAQs and 454 policy sections across ES/EN and 12 operator accounts in `usuario` |

1. [Restore PostgreSQL](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.en.md#restore-postgresql-18-docker-compose). Reapply the read-only role and view permissions, then start `fechas` to update order dates.
2. [Restore MongoDB Community](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.en.md#restore-mongodb-community-server-docker-compose) directly into `wellmart`. The archive already uses lowercase `usuario`, so omit `--nsFrom` and `--nsTo`. Recreate the database users and seven search indexes. If you need operator access, follow the `local,seed` instructions in that guide.
3. Start the prepared lab from PowerShell.

```powershell
$env:SPRING_PROFILES_ACTIVE='local'
docker compose up -d --wait
```

Open `http://127.0.0.1:8081/login`. Switch languages, open the FAQ catalog and check an order for the selected customer. These steps and local vector search work without external keys. Live generative answers require an authorized `ANTHROPIC_API_KEY` and can incur charges. Live voice requires authorized ElevenLabs credentials and can incur charges. When finished, use `docker compose stop` in your dedicated lab.

The local configuration files are [docker/mongod.conf](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docker/mongod.conf) and [docker/mongot.conf](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docker/mongot.conf). Earlier evidence, including the [v1.3.0 audit](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md), is under `docs/historico/`.

## Test in a real browser

Follow the [E2E guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.en.md) with Node.js 24 and the [portable browser skill](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/.agents/skills/wellmart-e2e-browser/SKILL.md). Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build or Visual Studio can drive the test with browser control. Node prepares the cases and consolidates the evidence.

- **M1–M9 · `--sin-llm`** covers 257 cases. Use the isolated local service for M7 and the M8 chat cases because greetings and farewells can call the provider. Offline M9 uses the local ElevenLabs simulator and **0 credits**. The suite lives at `e2e-agent/suites/M9-voz-elevenlabs.md`.
- **M1–M9 · `--completo`** covers 278 cases. Get explicit authorization to use Claude and save decisions in the lab. The optional M9 live smoke needs a separate authorization and a verified credit cap; it stays out of the default `--sin-llm` path.

## Try Atlas

Follow the [Atlas migration guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/ATLAS-MIGRATION-GUIDE.en.md) for an M10 cluster, roles, network access and `autoEmbed`. The Atlas host remains `cluster-gcp-mx.dehxap.mongodb.net`. PostgreSQL stays local.

[Next · FAQ and Glossary →](FAQ-and-Glossary.md)
