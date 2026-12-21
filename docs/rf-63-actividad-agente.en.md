# RF-63 · Real-time agent activity

[Español (México)](rf-63-actividad-agente.md) · **English (US)**

**Closed · Optional · High priority · Wave 6**

[Base document, section 7 (Spanish)](wellmart-mongodb-rag-v1.docx) · [Traceability matrix](matriz-trazabilidad.en.md)

The support operator can follow each turn in the chat. The full answer appears once it passes RF-08. RF-63 was approved on December 13, 2026, and enabled as an optional feature in Wave 6.

**Functional dependencies**

RF-02, RF-03, RF-07, RF-08, RF-10, RF-24, RF-28, RF-36, RF-44, RF-49, RF-51, RF-52, and RF-53.

## Chat interface mockup

| View | What to check |
|---|---|
| [Working (Spanish)](../frontend-mockups/v2/home-actividad-trabajando.html) | The compact view shows the current activity. |
| [Expanded (Spanish)](../frontend-mockups/v2/home-actividad-expandido.html) | The view distinguishes completed steps, the step in progress, and the pending check. |
| [Failed activity (Spanish)](../frontend-mockups/v2/home-actividad-fallida.html) | A recoverable failure stays flagged as the turn continues. |
| [Canceled (Spanish)](../frontend-mockups/v2/home-actividad-cancelado.html) | The question retains its cancellation marker. The operator can type again. |
| [Reconnecting (Spanish)](../frontend-mockups/v2/home-actividad-reconectando.html) | The last confirmed state remains visible while the connection recovers. |

These views are static examples with local controls. The sample order number appears only in the operator's message. No activity includes the order number.

## Turn flow

1. As soon as the operator sends a message, the chat indicates that the agent is working.
2. The server processes the turn and sends one event per actual operation using Server-Sent Events (SSE).
3. The chat updates the activities without reloading the page.
4. The answer appears **in full after it passes the RF-08 check**.
5. When the turn ends, the live list closes and the usual trace, «Cómo se obtuvo la respuesta» (RF-10), remains.

The component has two views. The default **compact** view shows only the current activity. The **expanded** view shows all activities and their statuses. Switching views does not interrupt the agent.

For example, the operator asks «¿Dónde está el pedido WM-0016 y qué puede hacer si ya se retrasó?». The [expanded view (Spanish)](../frontend-mockups/v2/home-actividad-expandido.html) shows that the order lookup is complete while the agent drafts the answer. Validation is still pending.

## Activities

Activities use the identifiers from the [RF-10 trace](../src/main/java/cloud/bigfito/rag/service/memoria/ConversacionMemoriaService.java). Drafting appears only in the live view.

| Activity | Trace step | When it appears |
|---|---|---|
| Reading the conversation | `short_term_memory` | Always |
| Retrieving customer memories | `long_term_memory` | When the customer has been identified |
| Looking up policies and FAQs | `knowledge_search` | Whenever a search runs |
| Drafting the answer | `drafting`, live only | When the model is called |
| Looking up orders or products | `order_tool` | Only when the model requests a tool |
| Validating the answer | `validity_check` | When the model returns an answer |

The statuses are `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`, `SKIPPED`, and `CANCELLED`. Only fixed steps can appear as pending. Knowledge retrieval appears when it starts. If the agent answers locally without searching, the saved trace also omits that step. A search that runs but finds no matches retains «Sin resultados». A tool appears when the model requests it. Successive calls appear as separate activities.

## Server events

The implemented contract includes `AGENT_STARTED`, `AGENT_ACTIVITY`, `RESPONSE_COMPLETED`, `AGENT_COMPLETED`, `AGENT_FAILED`, and `AGENT_CANCELLED`. Each event carries `eventId`, `executionId`, `conversationId`, `eventType`, and a UTC `timestamp`. Activity events also include `activityId`, `activityType`, `status`, and `message`.

```json
{
  "eventId": "12",
  "executionId": "3ef0ba01-f169-4346-85fa-8292785619dc",
  "conversationId": "a777bd64-8fe3-4f9c-a172-542a75a4f578",
  "eventType": "AGENT_ACTIVITY",
  "activityId": "knowledge_search",
  "activityType": "knowledge_search",
  "status": "COMPLETED",
  "message": "Políticas y preguntas frecuentes consultadas",
  "timestamp": "2026-12-13T16:42:05Z"
}
```

### Routes and recovery

All routes require an operator session. POST requests include CSRF protection. The server validates the operator, conversation, and customer before granting access.

| Request | Result |
|---|---|
| `POST /home/ejecuciones` | Accepts `consulta`, `modo`, `conversacionId`, and `envioId`. Returns 202 with `executionId`, `conversationId`, `envioId`, `estado`, and `repetido`. A new execution reports `RUNNING`. An active duplicate may report `EN_CURSO`. |
| `GET /home/ejecuciones/{executionId}/eventos` | SSE stream. On reconnection, `Last-Event-ID` indicates the last event received. On 410, look up the execution by ID. |
| `GET /home/ejecuciones/{executionId}` | While running, returns 202 with `executionId` and `estado=RUNNING`. When finished, returns 200 with `COMPLETADA`, `FALLIDA`, or `CANCELADA`. Includes `turno` if available, or `marca` after cancellation. If vector retrieval fails, returns `motivo=VECTORES_NO_DISPONIBLES` and `mensaje` without a turn. |
| `POST /home/ejecuciones/{executionId}/cancelacion` | A 202 confirms cancellation. On a 409 due to a pending decision or a result already recorded, check the execution. If the context has changed, discard the previous channel. |

Submitting an empty query to start an execution returns 400. An unknown execution ID returns 404 on tracking routes. If the server detects a different operator, it returns 403. A context change, disconnection, or concurrent turn may return 409. If the server cannot validate the conversation in MongoDB or start processing, it returns 503. See the [application contracts](contratos-aplicacion.en.md) for authentication and retries.

The chat uses `fetch` to read named events and check the HTTP status. It preserves the turn across network outages. Once automatic retries run out, **Reintentar recuperación** checks the same execution. When rendering again, the chat verifies the conversation and compares the question, timestamp, and result. If multiple matches are indistinguishable, it offers to recover the turn and avoids assigning it another answer.

For escalations, the card contains two sections of text that can be copied. To recover a turn, the chat verifies that exactly one text element is marked with `data-copia-respuesta` and that it matches the execution result. The summary for the receiving team can be copied separately.

When a search requires vectors and the service fails, the status GET returns `estado=FALLIDA`, `motivo=VECTORES_NO_DISPONIBLES`, and a message for the operator. The chat offers **Buscar en texto**. Selecting it sends the original query in the same context with `modo=texto` and a new `envioId`. The chat preserves any edits to the draft, and the next query uses its usual search mode. Network, model, and text search failures do not trigger this option.

## Acceptance criteria

The check marks indicate local checks with a simulated model. The [7A progress log](historico/pruebas-7a/progreso/INDICE.en.md) covers workflows with the real model.

- [x] The indicator appears on submission, before the server responds.
- [x] Each activity corresponds to an actual operation. The interface never simulates activities or invents durations.
- [x] The team compared the shared steps against the RF-10 trace for real queries about capabilities, policies, and orders. Drafting appears only in the live view.
- [x] A failed activity appears as failed. The turn continues if possible.
- [x] No part of the answer appears until it passes validation.
- [x] The operator can expand and collapse the list with the mouse or keyboard.
- [x] A duplicate event does not duplicate an activity.
- [x] If the connection drops, the chat reconnects and receives the missing events. If they are no longer available, it displays the saved result.
- [x] Cancellation prevents subsequent steps from running, discards the answer, and saves the question with its cancellation marker.
- [x] The chat continues to reject a second message during a turn.
- [x] Operators cannot subscribe to events from another operator's execution or cancel it.
- [x] Events contain no personal data, order numbers, tool content, queries, instructions, or model reasoning.
- [x] Without JavaScript, submission still works with a page reload.
- [x] The interface works at widths of 320 px and above and respects the reduced motion preference.

## Limitations

The model returns structured data. A single unsupported figure can invalidate the entire answer. To prevent the operator from sharing information that would later need to be retracted, RF-51 continues to deliver the full answer after the RF-08 check. Partial text delivery, `RESPONSE_STARTED`, `RESPONSE_CHUNK`, and model reasoning are excluded.

RF-10 remains the only saved trace. Local HTTPS (RF-40), queries about sales or other unavailable data, and changes aimed at reducing latency are outside the scope of this requirement.

## Implementation and checks

- [ServicioEjecucionAgente](../src/main/java/cloud/bigfito/rag/service/actividad/ServicioEjecucionAgente.java) retains up to 128 events per execution while it runs and for up to three minutes afterward. The indexes have a limit of 48 entries, which they may exceed while all entries are active. References to the 20 most recent submissions in the session allow retrieval of the persisted result by `turnId` after an execution leaves the index.
- [ConversacionController](../src/main/java/cloud/bigfito/rag/controller/conversacion/ConversacionController.java) retains the traditional POST route. [chat.js](../src/main/resources/static/js/chat.js) controls the compact view, steps, cancellation, and reconnection in [home.html](../src/main/resources/templates/home.html).
- [ActividadAgenteTests](../src/test/java/cloud/bigfito/rag/service/actividad/ActividadAgenteTests.java) and [actividad-agente.test.js](../src/test/js/actividad-agente.test.js) cover the contract, concurrency, and recovery. The [matrix](matriz-trazabilidad.en.md) records browser checks and results with the real model.
