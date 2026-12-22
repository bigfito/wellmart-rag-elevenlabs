# Wellmart ROC application contracts

[Español (México)](contratos-aplicacion.md) · **English (US)**

This guide covers the 32 Wellmart ROC MVC routes and the two form submissions
that Spring Security handles. The browser uses forms and Thymeleaf HTML views,
plus JSON and server-sent events (SSE) to track a turn. Table inputs are form
or query parameters except for path segments in braces and the headers
specified below. Both profiles use the same HTTP contract.

The [shared configuration](../src/main/resources/application.yml) selects
[`atlas`](../src/main/resources/application-atlas.yml) by default. To use
Community, select [`local`](../src/main/resources/application-local.yml).
The [tests](../src/test/resources/config/application.properties) use the lab by default.

## Sign-in and sessions

[SeguridadConfig](../src/main/java/cloud/bigfito/rag/config/acceso/SeguridadConfig.java)
and [LoginController](../src/main/java/cloud/bigfito/rag/controller/acceso/LoginController.java) implement RF-29, RF-36, and RF-39.

Spring Security applies the first chain that matches the request.

| Order | Chain | Access |
|---|---|---|
| `@Order(0)` | `ElevenLabsSeguridadConfig.elevenLabsFilterChain` | `/api/elevenlabs/**` requires the integration secret and runs without an HTTP session. |
| `@Order(1)` | `recursosEstaticosFilterChain` | `/css/**`, `/js/**`, and `/assets/**` are public. |
| `@Order(2)` | `saludActuatorFilterChain` | `GET` and `HEAD` on `/actuator/health` and `/actuator/health/**` are public, with no HTTP session or internal details. Other methods return `403`. |
| `@Order(3)` | `aplicacionFilterChain` | `/login` and `POST /idioma` are public. Business screens, `/voz/**`, and all remaining `/actuator/**` routes, including `/actuator/info`, require authentication. |

Spring Boot Actuator 4.2.1 exposes only `health` and `info` over HTTP. Other endpoints remain unavailable even with an authenticated session.

POST forms include the
CSRF token. The local session uses the `JSESSIONID` cookie with `HttpOnly` and
`SameSite=Lax`. The session ID changes at sign-in. The session expires after eight hours of inactivity.
The `Secure` attribute is configurable and defaults to off for local HTTP.
The `wellmart_lang` cookie stores `es` or `en` for 30 days (`Path=/`, `HttpOnly`,
`SameSite=Lax`; `Secure` follows `wellmart.acceso.cookie-segura`) and takes priority
over `Accept-Language`, including on `/login`.

| Request | Inputs | Typical result |
|---|---|---|
| `GET /login` | Flags `error`, `locked`, `expired`, or `logout` | Sign-in form and the corresponding notice. |
| `POST /login` | `username`, `password` | Redirects to `/home` or returns to sign-in with `error` or `locked`. |
| `POST /logout` | Session | Invalidates the session, deletes the cookie, and redirects to `/login?logout`. |
| `GET /` | None | Redirects to `/home`. |
| `POST /idioma` | `lang` (`es` or `en`), optional `redirect` | Public. Requires CSRF, writes `wellmart_lang`, and returns `303` to a safe internal path, or to `/home` or `/login`. |
| `GET /js/i18n/{idioma}.js` | `idioma` equal to `es` or `en` | Public JavaScript dictionary for the interface. |

Unauthenticated browsers go to the sign-in page. If the session expired, the
redirect includes `expired`. Background requests identified by
`Accept: application/json` or a nonempty `X-Requested-With` receive 401 when authentication
is required. A submission without CSRF protection may return 403. A 401 response or a
redirect to sign-in does not indicate a completed turn. See
[SeguridadBaseTests](../src/test/java/cloud/bigfito/rag/config/acceso/SeguridadBaseTests.java) and
[SesionSeguridadTests](../src/test/java/cloud/bigfito/rag/config/acceso/SesionSeguridadTests.java).
Language switching and the dictionary live in
[IdiomaController](../src/main/java/cloud/bigfito/rag/controller/idioma/IdiomaController.java),
[MensajesCliente](../src/main/java/cloud/bigfito/rag/controller/idioma/MensajesCliente.java), and
[IdiomaWebTests](../src/test/java/cloud/bigfito/rag/controller/idioma/IdiomaWebTests.java).

## Customers and orders

[ClienteController](../src/main/java/cloud/bigfito/rag/controller/cliente/ClienteController.java)
and [PedidoController](../src/main/java/cloud/bigfito/rag/controller/pedido/PedidoController.java)
read the customer from the session. All four POST requests return to `/home`.

| Request | Inputs | Effect or response |
|---|---|---|
| `POST /clientes/identificar` | `campo` and `criterio` | Searches only by `nombre`, `correo`, `numero`, `telefono`, or `folio`. A single match selects the customer. Multiple matches produce a list. |
| `POST /clientes/seleccionar` | `clienteId` | Revalidates the number before switching context. A connection failure preserves the previous context. |
| `POST /clientes/cambiar` | Session | Clears the customer, active and completed conversations, and pending close proposal. |
| `POST /clientes/quitar` | Session | Performs the same cleanup and leaves the agent disconnected until the operator identifies a customer and clicks Connect. |
| `GET /pedidos` | Session | Lists orders for the revalidated customer or displays an identification prompt or error notice. |
| `GET /pedidos/{folio}` | Order number and session | Returns order details for the customer. The same notice covers an unknown order number and an order belonging to someone else. |

For tests of RF-25, RF-32, RF-44, and RF-57, see
[ClienteControllerTests](../src/test/java/cloud/bigfito/rag/controller/cliente/ClienteControllerTests.java) and
[PedidoControllerTests](../src/test/java/cloud/bigfito/rag/controller/pedido/PedidoControllerTests.java).

## Conversation and memory

[ConversacionController](../src/main/java/cloud/bigfito/rag/controller/conversacion/ConversacionController.java)
manages connection and closure. Per-turn memory decisions go through
[PropuestaMemoriaController](../src/main/java/cloud/bigfito/rag/controller/memoriacliente/PropuestaMemoriaController.java).

| Request | Inputs | Effect or response |
|---|---|---|
| `GET /home` | Optional `conversacionId`, `cierre`, `cierreInline` | Displays the chat. Only the user’s own current, open conversation can resume. Completed conversations and legacy threads without a customer remain read-only. |
| `POST /home/conectar` | Session | Checks the session customer before reserving a connection or calling the model. If verification fails, shows a notice and stays disconnected. Otherwise reserves the connection and confirms the greeting before activating the conversation. If the greeting fails, the agent stays disconnected. |
| `POST /home` | `consulta`, `modo`, `conversacionId`, `envioId` | Standard submission with an HTML view. Without a valid customer, clears the active thread and displays a notice without processing the turn. Send the active conversation ID. A blank query triggers a notice. A concurrent turn or stale context may return 409. |
| `POST /home/desconectar` | `conversacionId` | Records the farewell and closes the conversation. Returns to `/home?cierreInline=1` if a summary awaits approval. Allows a retry if recording fails. |
| `POST /home/desconectar/guardar` | `conversacionId`, `version` | Approves and saves the pending summary for that version. A stale or previously processed proposal cannot authorize a different save. |
| `POST /home/desconectar/sin-guardar` | `conversacionId`, `version` | Discards the matching proposal without saving the summary. |
| `POST /home/terminar` | Session | Compatibility route. Prepares to close and may redirect to `/home?cierre=1`. |
| `POST /home/terminar/guardar` | Proposal in session | Compatibility route for approving the summary and completing closure. |
| `POST /home/terminar/sin-guardar` | Session | Compatibility route for closing without saving. |
| `POST /memoria-cliente/decision` | `turnId`, `decision` | `approved` or `discarded` resolves a memory proposal. Redirects to `/home` with the result or notice. |

Chat uses hybrid search except when `modo=texto` applies. Retries must preserve the
`envioId` UUID, query, mode, and conversation. If the UUID is missing or
invalid, the server assigns a new one. The current close buttons must submit the version
of the card the operator saw, even if another tab switches conversations.

For tests of RF-04 and RF-51 through RF-53, see
[ConexionAgenteControllerTests](../src/test/java/cloud/bigfito/rag/controller/conversacion/ConexionAgenteControllerTests.java)
and [MemoriaClientePantallaTests](../src/test/java/cloud/bigfito/rag/controller/conversacion/MemoriaClientePantallaTests.java).

### Activity and recovery

| Request | Inputs | Result |
|---|---|---|
| `POST /home/ejecuciones` | Standard submission parameters | 202 with IDs, status, and a repeat flag. Without a valid customer returns 409 `cliente_requerido` without starting SSE. |
| `GET /home/ejecuciones/{executionId}/eventos` | Optional `Last-Event-ID` header | 200 with `text/event-stream`. A 410 requires fetching the result. |
| `GET /home/ejecuciones/{executionId}` | Execution | 202 while running. 200 with the final status and available result. |
| `POST /home/ejecuciones/{executionId}/cancelacion` | Execution | 202 when the server acknowledges the flag. On 409, check context and status. |

Tracking routes accept `conversacionId`. Authorization uses execution
and session data. The [RF-63 contract](rf-63-actividad-agente.en.md#server-events)
describes events, expiration, and errors. Activity updates contain no
answer fragments. See [ActividadAgenteTests](../src/test/java/cloud/bigfito/rag/service/actividad/ActividadAgenteTests.java).

## Sources and history

The catalogs share `consulta`, `tipo`, `orden`, `direccion`, `tamano`, and `pagina`.
Detail views accept the same parameters to preserve navigation. Listings
include documents outside their validity period. Retrieval for answers uses only
current sources. History accepts the same parameters except `direccion`. It reads the customer
from the session even when the URL contains `cliente`.

| Request | Response | Implementation |
|---|---|---|
| `GET /fuentes` | Redirects to `/faqs` without running a search. | [FuentesController](../src/main/java/cloud/bigfito/rag/controller/fuentes/FuentesController.java) |
| `GET /faqs` | FAQ list or search. | [FaqsController](../src/main/java/cloud/bigfito/rag/controller/catalogo/FaqsController.java) |
| `GET /faqs/{id}` | FAQ details or a notice. | FaqsController |
| `GET /politicas` | Policy list or search. | [PoliticasController](../src/main/java/cloud/bigfito/rag/controller/catalogo/PoliticasController.java) |
| `GET /politicas/{id}` | Policy details with sections or a notice. | PoliticasController |
| `GET /historial` | List or search for the selected customer. | [HistorialController](../src/main/java/cloud/bigfito/rag/controller/historial/HistorialController.java) |
| `GET /historial/panel` | HTML history fragment. | HistorialController |
| `GET /historial/{conversacionId}` | Displays turns and traces. Shows a notice if no customer is selected. Returns 404 if a customer is selected and the conversation cannot be found. | HistorialController |

For tests of RF-23, RF-30, and RF-58 through RF-62, see
[FaqsControllerTests](../src/test/java/cloud/bigfito/rag/controller/catalogo/FaqsControllerTests.java),
[PoliticasControllerTests](../src/test/java/cloud/bigfito/rag/controller/catalogo/PoliticasControllerTests.java)
and [HistorialControllerTests](../src/test/java/cloud/bigfito/rag/controller/historial/HistorialControllerTests.java).

## Constraints on copilot answers

1. [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
   loads the [identity](../src/main/resources/prompts/identidad-agente.md) and
   [rules](../src/main/resources/prompts/instrucciones-sistema.txt) at startup.
   The service requests plain text for greetings and farewells. If the farewell fails, it uses
   a local fallback. Only model queries include the structured output contract.
2. The application can handle pleasantries, capability questions, and clarification requests locally
   without searching policies or FAQs. This also applies to recall requests when there are no earlier turns
   in the conversation. The application may already have read memory.
3. Only current sources qualify. For semantic and hybrid search, the document
   relevance threshold is **0.667 on Atlas** and **0.66 locally**. Hybrid search checks
   the source’s semantic score. If only the contextualized question reaches
   the threshold, the system must detect a follow-up before accepting that signal. Other signals include
   relevant memories, recall requests with prior history, and a query matching the
   ID of a current retrieved source or document. A price lookup by SKU
   or a request for the previous order’s tracking number may proceed through tools
   even when the document score is too low. See the [8E cases](../migration/8E-EVALUACION.en.md#targeted-test-with-claude-opus-55).
4. The [order](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/PedidoHerramientas.java)
   and [product](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/ProductoHerramientas.java) tools
   have no per-turn cap with `wellmart.copiloto.maximo-herramientas=0` (default)
   or a negative value. A positive integer sets a shared cap. The customer associated with an order
   comes from server-controlled context.
5. [VerificadorRespuesta](../src/main/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuesta.java)
   checks supporting evidence, citations, and figures before displaying the answer. These
   programmatic checks complement the behavioral instructions. See
   [CopilotoServiceTests](../src/test/java/cloud/bigfito/rag/service/copiloto/CopilotoServiceTests.java)
   and [VerificadorRespuestaTests](../src/test/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuestaTests.java).

## Voice · `/api/elevenlabs/**` and `/voz/**`

[`ElevenLabsSeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsSeguridadConfig.java) owns `/api/elevenlabs/**` at `@Order(0)`: stateless, CSRF off, constant-time comparison of `Authorization: Bearer` or `X-ElevenLabs-Secret`, and 401 JSON when the secret is missing or wrong. Operator routes under `/voz/**` stay on the web chain at `@Order(3)` with `JSESSIONID` and CSRF.

| Request | Inputs | Typical result |
|---|---|---|
| `POST /api/elevenlabs/tools/politicas` | Query and locale | Hybrid bilingual search (`es`/`en`) under `Mensajes.conIdioma`. |
| `POST /api/elevenlabs/tools/pedido` | Folio and opaque `sessionToken` | Order rows for the customer bound to that token. A free `customer_id` is ignored (D1, RF-28). Without a valid voice session the body is `REQUIERE_CLIENTE`. Reads use `CopilotoPedidoRepository` and the read-only `*_en` views. |
| `POST /api/elevenlabs/tools/precio` | SKU and country | List price with reference `producto:<SKU>`. |
| `POST /api/elevenlabs/v1/chat/completions` | OpenAI-style messages; optional `stream` | Default SSE: `Content-Type: text/event-stream; charset=UTF-8`, `X-Accel-Buffering: no`, `data: {json}` chunks, then `data: [DONE]`. The turn uses `CopilotoService` and RF-08 verification in ES/EN. |
| `POST /voz/agente-sesion` | Operator session and CSRF | Without a valid customer returns 409 `cliente_requerido` without requesting a URL or issuing a session. On success returns `{signedUrl, locale, dynamicVariables:{session_token, locale, has_customer}}` without a raw `clienteId`, PII, or secrets. |
| `POST /voz/scribe-token` | Operator session and CSRF | `realtime_scribe` token, base ES/EN keyterms, and the active customer's `WM-*` folios, SKUs, and localized product names, with 0 PII. |
| `POST /voz/sintetizar` | Conversation id and turn index | RF-44 ownership via `obtenerConversacionVigentePropia`. Verified sentences plus `[inicioMs, finMs]` from TTS Stream with Timestamps, with a deterministic proportional fallback when PLS expands the spoken text. |
| `POST /api/elevenlabs/webhooks/post-call` | Conversation id, session token, summary | Atomically revokes the `sessionToken`. Privacy uses `MemoriaClienteService.motivoDeRechazoDelResumen`. Stores only a pending RF-04 proposal (`guardadaEnMemoria: false`) and makes 0 calls to `guardarAprobada`. |

See [`ElevenAgentsToolsController`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenAgentsToolsController.java), [`CustomLlmController`](../src/main/java/cloud/bigfito/rag/controller/voz/CustomLlmController.java), [`VozAgenteSesionController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozAgenteSesionController.java), [`VozPipelineController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozPipelineController.java), and [`ElevenLabsWebhookController`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenLabsWebhookController.java). The longer notes are in `docs/elevenlabs-voz.en.md`.

## Operational audit without PII

[`AuditoriaOperativaService`](../src/main/java/cloud/bigfito/rag/service/auditoria/AuditoriaOperativaService.java) writes one event per line to the `wellmart.auditoria` logger. [`logback-spring.xml`](../src/main/resources/logback-spring.xml) prefixes `fecha` and keeps the message on a single line. The fixed order is `fecha`, `evento`, `categoria`, `resultado`, `operador`, `reqId`, `sessionHash`, `clienteId`, and `conversacionId`. Extra attributes follow in alphabetical order. A missing value is written as `-`.

| Field | Source |
|---|---|
| `fecha` | ISO-8601 timestamp with milliseconds in `wellmart.zona-horaria` (`America/Mexico_City` by default). |
| `evento` | Name from [`EventoAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/EventoAuditoria.java). |
| `categoria` | [`CategoriaAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/CategoriaAuditoria.java): `ACCESO`, `IDIOMA`, `CLIENTE`, `CONVERSACION`, `VOZ`, `MEMORIA`, `PEDIDOS`, `CATALOGOS`, or `HISTORIAL`. |
| `resultado` | [`ResultadoAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/ResultadoAuditoria.java): `OK`, `RECHAZADO`, `BLOQUEADO`, or `ERROR`. |
| `operador` | Authenticated name, or the operator forced on anonymous access. |
| `reqId` | 8 hexadecimal characters per request, assigned by [`FiltroContextoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/FiltroContextoAuditoria.java). |
| `sessionHash` | SHA-256 of the session id, truncated to 12 hex characters. The raw `JSESSIONID` is not logged. |
| `clienteId` / `conversacionId` | Technical session identifiers, when present. |

| Category | Events |
|---|---|
| Access and language (`AUD-02`) | `LOGIN_OK`, `LOGIN_FAIL`, `LOGIN_BLOQUEADO`, `LOGOUT_OK`, `ACCESO_NO_AUTENTICADO`, `SESION_EXPIRADA`, `IDIOMA_CAMBIADO` |
| Customer (`AUD-03`) | `CLIENTE_BUSCADO`, `CLIENTE_IDENTIFICADO`, `CLIENTE_SELECCIONADO`, `CLIENTE_CAMBIADO`, `CLIENTE_QUITADO` |
| Agent and conversation (`AUD-04`) | `AGENTE_CONECTADO`, `AGENTE_CONEXION_RECHAZADA_SIN_CLIENTE`, `AGENTE_DESCONECTADO`, `TURNO_INICIADO`, `TURNO_CANCELADO`, `TURNO_RECUPERADO` |
| Voice (`AUD-05`) | `VOZ_SCRIBE_TOKEN`, `VOZ_TTS_SINTETIZADO`, `VOZ_AGENTE_SESION_INICIADA`, `VOZ_AGENTE_SESION_RECHAZADA`, `VOZ_WEBHOOK_PROCESADO`, `VOZ_TOOL_EJECUTADA` |
| Memory (`AUD-06`) | `MEMORIA_APROBADA`, `MEMORIA_DESCARTADA`. `MEMORIA_ELIMINADA` is reserved on the enum. Deleting `customer_memory` has no web endpoint: it lives in the RF-33 operational script and in TTL expiry. |
| Orders, history, and catalogs (`AUD-07`) | `PEDIDOS_LISTADOS`, `PEDIDO_DETALLE_CONSULTADO`, `HISTORIAL_BUSCADO`, `HISTORIAL_CONVERSACION_ABIERTA`, `CATALOGO_FAQ_CONSULTADO`, `CATALOGO_POLITICA_CONSULTADA` |

Without a valid customer, orders, history, the chat turn, and `POST /voz/agente-sesion` record `motivo=cliente_requerido`. [`SanitizadorAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/SanitizadorAuditoria.java) rejects sensitive keys and redacts emails, secrets, and long numeric sequences. The log does not include passwords, the raw `JSESSIONID`, customer names, emails, phones, or addresses, query or search text, model answers, RAG snippets, memory phrases or summaries, Scribe tokens, `signedUrl`, `sessionToken`, Base64 audio, or ElevenLabs headers or signatures.
