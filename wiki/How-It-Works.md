[Español (México)](Como-Funciona.md) · **English (US)**

# How It Works

## Follow a return question

1. **Choose a language.** Use `ES | EN` on the login screen, in the header on narrow screens or in the desktop sidebar. Switching mid-conversation keeps the customer and thread. Past messages stay in their original language.
2. **Find the rule.** Hybrid search combines exact words and meaning. It filters FAQs and policy sections by `metadata.locale` and checks which rules are current. A new English turn uses English sources even if the previous turn was in Spanish.
3. **Check the customer’s orders.** The operator identifies the customer first and clicks **Connect agent**. Once connected, the copilot can look up all orders for that customer. The default `wellmart.copiloto.maximo-herramientas: 0` allows unlimited tool calls. A positive value sets a shared cap per turn.
4. **Draft and check.** Claude Opus 5.5 receives dedicated Spanish or English instructions. The deterministic `RF-08` verifier checks quotations and figures in both languages. See [Safety, Privacy, and Trust](Safety-Privacy-and-Trust.md).
5. **Open the evidence.** Select a sentence in the **Evidence Thread**. The cited passage appears alongside it on desktop or underneath on small screens. A `producto:<SKU>` button opens the supporting product details.

[View the architecture diagram](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/img/arquitectura.png) · [Explore the v2 design guidelines](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/branding/BRANDING.en.md)

The interactive architecture page lives at `docs/wellmart-roc-architecture.html` in the repository and includes the ElevenLabs voice layer and the operational audit log without PII under the existing turn.

## How operations leave a trail

After Spring Security, `FiltroContextoAuditoria` puts a `reqId`, the operator, a `sessionHash`, and, when present, the customer and conversation in the MDC. `AuditoriaOperativaService` writes one `key=value` line to `wellmart.auditoria`. `SanitizadorAuditoria` removes personal data, secrets, and line breaks. The rotating file is `target/logs/auditoria-operativa.log`. The log does not store the query text or the copilot answer.

## How the app selects a language

The `ES | EN` selector sends `POST /idioma` with CSRF protection. The `wellmart_lang` cookie stores `es` or `en` for 30 days. Without a valid cookie, the first positive browser preference in `Accept-Language` selects English if it is `en` or `en-*`. Otherwise the app uses Spanish.

`GET /js/i18n/{es|en}.js` serves the 192 keys exported by `MensajesCliente` to the browser. Each language has 809 unique keys in `messages*.properties`, including 38 `voz.*` keys, plus 48 validation keys. The [traceability matrix](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/matriz-trazabilidad.en.md) maps the bilingual implementation to its tests.

## How bilingual voice works

Voice is implemented in Spanish and English. The operator stays in the same v2 conversation.

On `/home`, identifying a customer enables the available chat and voice connection buttons. The operator chooses when to click them. Legacy threads without a customer remain read-only. **Connect agent** starts the conversation with Spring AI and Claude Opus 5.5. The operator can dictate, review and send a query, then choose **Read aloud** on each verified turn. The ElevenAgents panel and its script load only when both `wellmart.voz.habilitado` and `wellmart.voz.agente-conversacional.habilitado` are enabled. The latter defaults to `false`. Hiding the panel leaves the integration endpoints available.

**ElevenAgents hybrid session.** `Start agent` / `Iniciar agente` posts `POST /voz/agente-sesion` with the operator web session and CSRF. The server issues an opaque `sessionToken` and a signed URL. ElevenAgents then calls server tools `politicas`, `pedido` and `precio`, plus the Custom LLM at `/api/elevenlabs/v1/chat/completions`, which streams verified copilot sentences as SSE. The post-call webhook stores only a pending `RF-04` proposal. The agent ID is configured via `ELEVENLABS_AGENT_ID` in the private `.env` file.

**Three-moment pipeline.** **Listen** / **Escuchar** opens Scribe v3 Live with a manual commit. The browser opens the WebSocket with `audio_format=pcm_16000` and sends `input_audio_chunk` messages with Base64-encoded mono PCM16 little-endian audio, `sample_rate: 16000` and `commit: false`. **Finish and review** collects any pending PCM audio (less than 128 ms), stops the microphone and sends that audio in the final `input_audio_chunk` with `commit: true`. The `audio_base_64` field is empty only when no samples remain.

**Review** lets the operator edit the transcript before sending it. **Read aloud** synthesizes verified sentences with `eleven_flash_v2_5` and synchronizes their timestamps with the Evidence Thread. The green slider shows elapsed and total time (`m:ss / m:ss`). Dragging it updates the sentence and its evidence even while paused. The bar closes 1200 ms after playback ends without taking focus away from the query box. Spanish uses Sarah and English uses Matilda. Both languages have PLS dictionaries and keyterms without personal data.

Order lookup on the voice tools uses the opaque `sessionToken`. A free `customer_id` from the model is ignored (D1 / RF-28). See [Safety, Privacy, and Trust](Safety-Privacy-and-Trust.md).

## Where the evidence lives

MongoDB's `wellmart` database has **six collections** and **15 application-defined regular and TTL indexes** (21 including the six `_id_` indexes). The seven Atlas Search and Vector Search indexes are separate, hosted on the Atlas cluster configured in `.env`.

| Collections | Contents | Search and Vector Search indexes |
|---|---|---|
| `faq` | 174 FAQs (87 ES + 87 EN) | `faq_search_index`, `faq_vector_index` |
| `policy` | 454 sections (227 ES + 227 EN) from 55 policies | `policy_search_index`, `policy_vector_index` |
| `session`, `session_event` | Threads and their events | `session_text_index`, `session_autoembed_index` on `session` |
| `customer_memory` | Approved customer memories | `memory_autoembed_index` |
| `usuario` | Operator accounts | None |

In Community, the two memory vector indexes are named `session_vector_index` and `memory_vector_index`, as shown in the [memory script](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-models/mongodb-model/04-memoria-colecciones-e-indices.js).

Text search uses `lucene.spanish` by default and `lucene.english` through `multi.en`. For semantic search, Atlas generates vectors with `autoEmbed` and `voyage-4`. The local lab uses `voyage-4-nano`.

**PostgreSQL 18.7** keeps orders and catalog data. The `pais`, `categoria` and `producto` tables have `*_en` columns. Four of the six read-only views expose 11 English columns in total. The [snapshot](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.en.md) passed 56/56 integrity checks.

[Next · Watch the Demos →](Watch-the-Demos.md)
