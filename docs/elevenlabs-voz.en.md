# Wellmart ROC · Bilingual voice

[Español (México)](elevenlabs-voz.md) · **English (US)**

This guide describes the bilingual voice interface in Wellmart ROC. The public repository is [https://github.com/bigfito/wellmart-rag-elevenlabs](https://github.com/bigfito/wellmart-rag-elevenlabs). The application uses a MongoDB Atlas cluster (`<your-cluster>.mongodb.net`, `voyage-4` autoEmbed, collection `usuario`) configured in `.env`.

Related pages: [project overview](../README.en.md), [technical guide](guia-tecnica.en.md), [application contracts](contratos-aplicacion.en.md), [M9 suite](../e2e-agent/suites/M9-voz-elevenlabs.md), [environment template](../.env.example), and the [interactive architecture](wellmart-roc-architecture.html) (Spanish).

## Contents

- [Architecture of the two features](#architecture-of-the-two-features)
- [Security · `@Order(0)` and `@Order(2)`](#security--order0-and-order2)
- [Customer isolation · D1 and RF-28](#customer-isolation--d1-and-rf-28)
- [Answer verification · RF-08](#answer-verification--rf-08)
- [Human approval · RF-04](#human-approval--rf-04)
- [Pronunciation dictionaries and keyterms](#pronunciation-dictionaries-and-keyterms)
- [Configuration](#configuration)
- [Live demo over an HTTPS tunnel](#live-demo-over-an-https-tunnel)
- [Offline M9 suite](#offline-m9-suite)
- [Voice audit without PII](#voice-audit-without-pii)

## Architecture of the two features

Voice adds two operator paths on top of the existing copilot. Both reuse the current knowledge search, the read-only order views, and the RF-08 checker. The operator interface lives in [`home.html`](../src/main/resources/templates/home.html) (`#voz-agente`), [`agente-voz.js`](../src/main/resources/static/js/agente-voz.js), [`voz.js`](../src/main/resources/static/js/voz.js), [`evidencia.js`](../src/main/resources/static/js/evidencia.js), [`iconos.js`](../src/main/resources/static/js/iconos.js), and [`voz.css`](../src/main/resources/static/css/voz.css). The stylesheet uses only `--wm-*` tokens and 0 literal colors. `evidencia.js` adds `resaltarFuente`, `mostrarProducto`, and `mostrarAlertaEscalamiento`.

[`ElevenLabsProperties`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsProperties.java) binds `wellmart.voz.*`. The default TTS model is `eleven_flash_v2_5` and can be set to `eleven_v4_turbo`. Scribe uses `scribe_v3_live` with manual commit. The default output format is `mp3_44100_128`. [`ElevenLabsApiClient`](../src/main/java/cloud/bigfito/rag/service/voz/ElevenLabsApiClient.java), [`ElevenLabsHttpClient`](../src/main/java/cloud/bigfito/rag/service/voz/ElevenLabsHttpClient.java), and [`LectorTts`](../src/main/java/cloud/bigfito/rag/service/voz/LectorTts.java) send `?output_format=` and accept closing TTS chunks whose `alignment` is `null` or whose `audio_base64` is empty.

On `/home`, identifying a customer enables the available chat and voice connection buttons. The operator chooses when to click them. Legacy threads without a customer remain read-only. **Connect agent** starts the conversation with Spring AI and Claude Opus 5.5. The operator can dictate, review and send a query, then choose **Read aloud** on each verified turn. The ElevenAgents panel and its script load only when both `wellmart.voz.habilitado` and `wellmart.voz.agente-conversacional.habilitado` are enabled. The latter defaults to `false`. Hiding the panel leaves the integration endpoints available.

### Feature 1 · ElevenAgents hybrid ES/EN

The conversational agent is configured via `ELEVENLABS_AGENT_ID` (placeholder in `.env.example`: `agent_xxxxxxxxxxxxxxxxxxxxxxxxxxxx`). It uses `eleven_flash_v2_5`, starts in Spanish, and can switch to English on each turn. Example premade voices are `EXAVITQu4vr4xnSDxMaL` (Sarah, ES) and `XrExE9yKIg1WjnnlVkGX` (Matilda, EN, fine-tuned for `eleven_v2_5_flash`). They consume 0 voice slots.

1. The signed-in operator starts a session with [`POST /voz/agente-sesion`](../src/main/java/cloud/bigfito/rag/controller/voz/VozAgenteSesionController.java). The web chain (`@Order(2)`) requires `JSESSIONID` and CSRF. If the server cannot verify the session customer, it returns 409 `cliente_requerido` without requesting a signed URL or issuing a session. The browser stays disconnected. On success the JSON body is `{signedUrl, locale, dynamicVariables:{session_token, locale, has_customer}}`. It does not include a raw `clienteId`, PII, or secrets.
2. ElevenAgents calls the custom LLM at [`POST /api/elevenlabs/v1/chat/completions`](../src/main/java/cloud/bigfito/rag/controller/voz/CustomLlmController.java). The default stream is OpenAI-style SSE: `Content-Type: text/event-stream; charset=UTF-8`, `X-Accel-Buffering: no`, `data: {json}\n\n`, then `data: [DONE]\n\n`. The turn runs through [`CopilotoService`](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) and [`VerificadorRespuesta`](../src/main/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuesta.java).
3. Server tools live under [`/api/elevenlabs/tools`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenAgentsToolsController.java):
   - `POST /api/elevenlabs/tools/politicas` runs hybrid bilingual search (`es`/`en`) in [`BusquedaConocimientoService`](../src/main/java/cloud/bigfito/rag/service/busqueda/BusquedaConocimientoService.java) under `Mensajes.conIdioma`.
   - `POST /api/elevenlabs/tools/pedido` reads the order for the customer bound to the opaque `sessionToken` in [`RegistroSesionVoz`](../src/main/java/cloud/bigfito/rag/service/voz/RegistroSesionVoz.java).
   - `POST /api/elevenlabs/tools/precio` returns the list price with reference `producto:<SKU>` from [`CopilotoPedidoRepository`](../src/main/java/cloud/bigfito/rag/repository/copiloto/herramientas/CopilotoPedidoRepository.java).
4. After the call, [`POST /api/elevenlabs/webhooks/post-call`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenLabsWebhookController.java) revokes the session token and may store a pending memory proposal.

### Feature 2 · Modular three-moment pipeline

This is the default voice workflow. [`VozPipelineController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozPipelineController.java) exposes the two web endpoints. The three moments are Escuchar / Listen, Revisar / Review, and Leer la respuesta / Read aloud.

1. **Listen.** `POST /voz/scribe-token` ([`VozPipelineController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozPipelineController.java) and [`KeytermsClienteService`](../src/main/java/cloud/bigfito/rag/service/voz/KeytermsClienteService.java), `@Order(2)` with `JSESSIONID` and CSRF) returns a `realtime_scribe` token, the base ES/EN keyterms, and the active customer's `WM-*` folios, SKUs, and localized product names. A whitelist and an anti-PII filter keep 0 PII in that list. The browser uses Scribe v3 Live with `CommitStrategy.MANUAL` and `update_keyterms`. The browser opens the WebSocket with `audio_format=pcm_16000` and sends `input_audio_chunk` messages with Base64-encoded mono PCM16 little-endian audio, `sample_rate: 16000` and `commit: false`. **Finish and review** collects any pending PCM audio (less than 128 ms), stops the microphone and sends that audio in the final `input_audio_chunk` with `commit: true`. The `audio_base_64` field is empty only when no samples remain.
2. **Review.** The operator reviews the `committed_transcript` text in `#customer-query`, or the latest partial transcript if the wait times out. Only **Send** submits the query to the copilot.
3. **Read aloud.** `POST /voz/sintetizar` ([`VozPipelineService`](../src/main/java/cloud/bigfito/rag/service/voz/VozPipelineService.java) and [`AlineadorAudioEvidencia`](../src/main/java/cloud/bigfito/rag/service/voz/AlineadorAudioEvidencia.java)) checks RF-44 ownership with `obtenerConversacionVigentePropia`, synthesizes the verified sentences with TTS Stream with Timestamps (`voiceId[locale]`, model, and the PLS of that language), and returns exact `[inicioMs, finMs]` per sentence. When a PLS expansion changes the spoken text, a deterministic proportional fallback still yields those intervals. `voz.js` keeps millisecond sync on `WellmartEvidencia` and click-to-seek on desktop and on a `390x844` viewport. The response fragment is [`copilot-response.html`](../src/main/resources/templates/fragments/copilot-response.html).

The playback bar (`#voz-lectura-barra`) includes the `#voz-leer-progreso` control and the `#voz-leer-tiempo` timer. The green slider shows elapsed and total time (`m:ss / m:ss`). Dragging it updates the sentence and its evidence even while paused. The bar closes 1200 ms after playback ends without taking focus away from the query box. Pausing displays **Playback paused** and switches the icon from `player-pause` to `player-play`. Moving the slider during the **Playback finished** message keeps the bar open and playback paused until you choose **Resume**.

## Security · `@Order(0)` and `@Order(2)`

[`ElevenLabsSeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsSeguridadConfig.java) registers a `@Order(0)` chain with `securityMatcher("/api/elevenlabs/**")`. The chain is stateless, CSRF is off, and the shared secret is compared in constant time with `MessageDigest.isEqual` from `Authorization: Bearer` or `X-ElevenLabs-Secret`. A missing or wrong secret returns 401 JSON and fails closed. [`SeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/acceso/SeguridadConfig.java) keeps its `@Order(1)` and `@Order(2)` chains. Operator routes under `/voz/**` stay on the web chain (`@Order(2)`): `JSESSIONID`, CSRF, and the signed-in operator.

## Customer isolation · D1 and RF-28

Orders stay in PostgreSQL (D1). `POST /api/elevenlabs/tools/pedido` takes `clienteId` only from the opaque `sessionToken` stored in `RegistroSesionVoz`. A free `customer_id` from the model is ignored. Without a valid voice session the tool returns `REQUIERE_CLIENTE` and no order rows. Lookups use the read-only `*_en` views through `CopilotoPedidoRepository`. `POST /voz/agente-sesion` never returns the raw customer id.

## Answer verification · RF-08

`POST /api/elevenlabs/v1/chat/completions` does not stream an unchecked draft. `CopilotoService` produces the turn and `VerificadorRespuesta` applies RF-08 in Spanish and in English before any sentence is emitted on the SSE stream. Courtesy turns can resolve locally. The M9 security case expects `text/event-stream`, assistant content, `finish_reason` `stop`, and the closing `data: [DONE]`.

## Human approval · RF-04

[`PropuestasVozService`](../src/main/java/cloud/bigfito/rag/service/voz/PropuestasVozService.java) handles the post-call summary. The webhook atomically revokes the `sessionToken`. Privacy uses [`MemoriaClienteService.motivoDeRechazoDelResumen`](../src/main/java/cloud/bigfito/rag/service/memoriacliente/MemoriaClienteService.java). A stored result is only a pending proposal (`guardadaEnMemoria: false`). The voice path makes 0 calls to `guardarAprobada`. Long-term memory still requires the operator's later approval.

## Pronunciation dictionaries and keyterms

[`pronunciacion-es.pls`](../src/main/resources/voz/pronunciacion-es.pls) and [`pronunciacion-en.pls`](../src/main/resources/voz/pronunciacion-en.pls) are W3C PLS 1.0 lexicons with 24 lexemes each. [`keyterms-es.txt`](../src/main/resources/voz/keyterms-es.txt) and [`keyterms-en.txt`](../src/main/resources/voz/keyterms-en.txt) hold 36 terms each and 0 PII. The catalogs add 38 `voz.*` keys in `messages*.properties` (809 unique keys per language). [`MensajesCliente`](../src/main/java/cloud/bigfito/rag/controller/idioma/MensajesCliente.java) exports 192 keys in `/js/i18n/{es|en}.js`.

## Configuration

Copy names from [`.env.example`](../.env.example). Do not commit real values. Keep credentials in a private environment file.

| Variable | Role |
|---|---|
| `WELLMART_VOZ_HABILITADO` | Turns the voice paths on or off. |
| `WELLMART_VOZ_AGENTE_CONVERSACIONAL_HABILITADO` | Shows ElevenAgents on `/home` when voice is enabled. Defaults to `false`. |
| `ELEVENLABS_SCRIBE_MODEL` | Transcription model. Defaults to `scribe_v3_live` with manual commit. |
| `ELEVENLABS_APIKEY` | Outbound ElevenLabs API key. |
| `ELEVENLABS_WEBHOOK_SECRET` | Shared secret for `/api/elevenlabs/**`. |
| `ELEVENLABS_BASE_URL` | Provider base URL. The template default is `https://api.elevenlabs.io`. |
| `ELEVENLABS_AGENT_ID` | Agent ID from your ElevenLabs account (see `.env.example`). |
| `ELEVENLABS_TTS_MODEL` | `eleven_flash_v2_5` by default; `eleven_v4_turbo` is also accepted. |
| `ELEVENLABS_VOICE_ID_ES` | Spanish voice id. The provisioned premade voice is `EXAVITQu4vr4xnSDxMaL`. |
| `ELEVENLABS_VOICE_ID_EN` | English voice id. The provisioned premade voice is `XrExE9yKIg1WjnnlVkGX`. |
| `ELEVENLABS_DICT_ID_ES` / `ELEVENLABS_DICT_VER_ES` | Spanish pronunciation dictionary id and version. |
| `ELEVENLABS_DICT_ID_EN` / `ELEVENLABS_DICT_VER_EN` | English pronunciation dictionary id and version. |

Without an API key, outbound calls stay blocked. Without a webhook secret, inbound `/api/elevenlabs/**` calls are rejected.

## Live demo over an HTTPS tunnel

ElevenLabs must reach the local application over HTTPS. A temporary `cloudflared` or `ngrok` tunnel can expose `127.0.0.1:8081`. Use this only on a disposable test instance.

1. Start the application on loopback as in the [technical guide](guia-tecnica.en.md#-starting-the-application). Confirm `http://127.0.0.1:8081/login`.
2. Set `ELEVENLABS_AGENT_ID` and the other voice variables in your private `.env` file (following `.env.example`). Never commit secrets, environment-specific IDs, signed URLs, or tunnel hostnames that embed credentials.
3. Open a short-lived HTTPS tunnel to `127.0.0.1:8081`, for example `cloudflared tunnel --url http://127.0.0.1:8081` or `ngrok http 8081`. Point the agent's custom LLM, tools, and post-call webhook at that HTTPS origin plus the paths in [application contracts](contratos-aplicacion.en.md).
4. Stop the tunnel and the application when the demo ends. Do not leave a public URL attached to a lab that holds operator sessions.

A live call consumes provider credits. Prefer the offline M9 suite unless a separate authorization covers that spend.

## Offline M9 suite

[`M9-voz-elevenlabs.md`](../e2e-agent/suites/M9-voz-elevenlabs.md) runs with 0 ElevenLabs credits and 0 Anthropic credits. Start [`conexion-local.mjs`](../e2e-agent/scripts/conexion-local.mjs) and [`elevenlabs-local.mjs`](../e2e-agent/scripts/elevenlabs-local.mjs) on loopback, then follow the suite's isolated startup. `--sin-llm` expands 8 M9 cases; `--completo` adds a ninth live smoke case that still requires independent authorization.

In the earlier run on `5c0d6ae`, M9 closed **8/8 PASA** in a real browser (Chromium Headless Shell 159 / Playwright 1.66.1) at `1440x900` and `390x844`, with 0 console or network errors. The preparer expands **257** cases in `--sin-llm` (249 for M1–M8 + 8 for M9) and **278** in `--completo` (269 for M1–M8 + 9 for M9). See the [E2E guide](../e2e-agent/README.en.md).

On `main` (`v1.0.0`), Java passed **1,828** tests in **129** classes and Node passed **459** cases in **21** files, with zero failures. The **138** tests in six frontend files include the playback slider and automatic close behavior in `voz.js`. Python passed **121** tests (13 corpus and 108 migration) and PowerShell completed **133** checks (2/2 contracts).

## Voice audit without PII

The six `AUD-05` events go to `wellmart.auditoria`: `VOZ_SCRIBE_TOKEN`, `VOZ_TTS_SINTETIZADO`, `VOZ_AGENTE_SESION_INICIADA`, `VOZ_AGENTE_SESION_RECHAZADA`, `VOZ_WEBHOOK_PROCESADO`, and `VOZ_TOOL_EJECUTADA`. Without a valid customer, `POST /voz/agente-sesion` records `VOZ_AGENTE_SESION_RECHAZADA` with `motivo=cliente_requerido`. The log stores no Scribe tokens, `signedUrl`, `sessionToken`, Base64 audio, post-call summaries, ElevenLabs headers, or signatures. The line format is in the [application contracts](contratos-aplicacion.en.md#operational-audit-without-pii).
