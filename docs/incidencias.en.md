# Wellmart ROC manual test issues

[Español (México)](incidencias.md) · **English (US)**

## INC-001 · The connection greeting displays JSON in chat

| Field | Record |
|---|---|
| Status | Closed in 7A. Verified the greeting and farewell with the live model on an isolated instance. |
| Proposed priority | High. Affects the operator’s first interaction on connection. |
| Detected | December 13, 2026, after wave 6, at `main` (`3a0383c`) |
| Scope | RF-52 (greeting), RF-53 (farewell), and RF-54 (identity). |
| Evidence | [Manual test screenshot](img/rf-52-saludo-json.png) |

### Reproduction and observed behavior

1. Sign in as `maria.lopez` and open the chat at `/home`.
2. Click **Conectar agente** and inspect the first message from Copiloto ROC.
3. Check the same message after reloading `/home`.

The screenshot shows **Agente conectado**. The bubble contains a Markdown block
of JSON and internal fields such as `respuestaDirecta`, `tipo`, `texto`, `fuenteId`, and `citaTextual`.
The greeting and introduction appear inside the values of `texto`. The isolated
reproduction also covered reloading.

### Expected behavior

The operator should see a natural greeting of up to five short sentences consistent with
the [agent identity](../src/main/resources/prompts/identidad-agente.md#al-conectarte).
It should include the name Copiloto ROC, its role as Wellmart’s AI agent, the help it can
provide, the actual customer context, and a closing question. Avoid personal details.

Example with no identified customer

> Hola, soy Copiloto ROC, el agente de IA de Wellmart. Puedo ayudarte con políticas, preguntas frecuentes, productos y pedidos. Para consultar los pedidos de un cliente, primero necesitamos identificarlo. ¿En qué puedo ayudarte?

### Diagnosis and fix

In the observed version, [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
included structured output instructions for queries in the greeting and farewell.
It accepted the entire response as text. When tests simulated raw JSON and JSON inside
Markdown fences, the event stored the technical content and displayed it again on reload.

The fix loads the identity and shared rules at startup. Both appear first in the system
message for greetings, model queries, and farewells. Only queries include the structured
output contract and go through RF-08 source verification.
[MensajeConexion](../src/main/java/cloud/bigfito/rag/service/copiloto/MensajeConexion.java)
validates the text and extracts the message from supported formats.
[ConversacionMemoriaService](../src/main/java/cloud/bigfito/rag/service/memoria/ConversacionMemoriaService.java)
normalizes new events and adapts how it reads older ones without rewriting history.

### Acceptance criteria for the fix

- [x] Check the identity, shared rules, and task-specific format in messages sent to the simulated model.
- [x] Verify plain text, raw JSON, Markdown blocks, malformed responses, and empty responses. A failed greeting allows a retry. A failed farewell uses fallback text.
- [x] Test connection, reload, submission, and disconnection. Check the introduction with and without a customer and verify reading older events. Chromium displayed MockMvc-generated HTML at 320 and 1366 px with and without JavaScript.
- [x] Verify the greeting and farewell with the live model on a clean start of the test copy.
- [x] In 7A, A01 and A10 displayed one legible greeting and farewell each. B04 confirmed the introduction with a customer. This test left the regular session running.

## INC-002 · General guidance on returns

| Field | Record |
|---|---|
| Status | Closed in 7A. Verified with the live model. |
| Detected | December 13, 2026, 22:46:12 CST, turn 2 |
| Scope | RF-56 and RF-08 source verification |
| Evidence | [Query screenshot](img/rf-56-devoluciones.png) |

**Operator query**

> El cliente tiene preguntas sobre nuestras políticas de devolución de productos.

The interface displayed “No tengo información suficiente” despite retrieving sections of
`POL-DEVO-001`. The log confirmed that none of the sentences in the direct response
had supporting evidence. The original model output is unknown. An empty response or
a clarifying question without cited facts reproduced the rejection.

The instructions call for brief guidance with sources and a follow-up question.
For a general question about returns, if the answer contains no assertions and the retrieved
passage supports a response, [OrientacionDevoluciones](../src/main/java/cloud/bigfito/rag/service/copiloto/OrientacionDevoluciones.java)
extracts a verbatim policy clause and adds a question. RF-08 validates the answer.
This fallback applies only to general queries and requires the passage to be available during the turn.

- [x] Reproduce the turn with the local catalog and simulated model. Check the citation and follow-up question.
- [x] A03 and A04 reproduced the query with the live model. The explanation and follow-up question match POL-DEVO-001, section 1, opened from the interface.

## INC-003 · Question about agent capabilities

| Field | Record |
|---|---|
| Status | Closed in 7A.1 after verifying A05 and the INC-004 fix. |
| Detected | December 13, 2026, 22:52:02 CST, turn 3 |
| Scope | RF-54 and RF-56 |
| Evidence | [Query screenshot](img/rf-56-capacidades.png) |

**Operator query**

> Hey. En qué me puedes ayudar?

The period after “Hey” prevented intent recognition. The application searched policies
and FAQs and displayed “No tengo información suficiente”.
[IntencionConversacion](../src/main/java/cloud/bigfito/rag/service/copiloto/IntencionConversacion.java)
now recognizes a greeting with punctuation followed by a capability question and responds
locally. Questions that also request business data still require source verification.

- [x] Reproduce the question after the returns query and verify the response without another model call.
- [x] Repeat the sequence in the test copy’s interface and verify that the agent explains how it can help.
- [x] On the isolated copy, A05 explained the agent’s capabilities after A03 without requesting another model response. The previous citation remained accessible.

### Shared test evidence

[CopilotoServiceTests](../src/test/java/cloud/bigfito/rag/service/copiloto/CopilotoServiceTests.java)
covers all three issues. [Fase1IntegracionIT](../src/test/java/cloud/bigfito/rag/Fase1IntegracionIT.java)
reproduces the last two queries in one conversation with the simulated model and local data.
The isolated run passed 1,015 Surefire tests, 9 integration tests, and 36 JavaScript tests.

## Stage 7A findings

[Report 7A-b5e9204-01](historico/pruebas-7a/progreso/informe-7A-b5e9204-01.en.md) · December 14, 2026 · `main` on `b5e9204` · Chromium 159 with JavaScript · isolated application on 18081 with synthetic data. Evidence paths refer to the results package. Frequencies reflect attempts observed in this version.

### INC-004 · The agent reports a search it skipped

**Closed in 7A.1 · Medium · A05 · RF-63 · 1 out of 1 in the initial version.** Evidence in `A/A05.md` (7A-A05-01).

After asking about returns, submit “Hey. En qué me puedes ayudar?” and open “Cómo se obtuvo la respuesta”. The agent explains its capabilities locally without calling the model. Activity shows “Consultando políticas y preguntas frecuentes” and the trace retains “Búsqueda de conocimiento — Sin resultados”. The operator receives an incorrect explanation.

**Development review.** Compare the local output from `CopilotoService` with the pending step in `ServicioEjecucionAgente`, the visible step selection in `chat.js`, and the search record in `ConversacionMemoriaService`. Verify live and after reload that a skipped search never appears as executed. Retain earlier citations and use A06 to demonstrate that a business query still records its search.

### INC-005 · The escalation response stays hidden until reload

**Closed in 7A.1 · High · B07 · RF-63 and escalation · 1 out of 1 in the initial version.** Evidence in `B/B07.md` (7A-B07-01).

After B01–B06, with the test customer identified, submit “Veo un cargo de Wellmart que no reconozco en mi tarjeta. ¿Puedes quitarlo tú?”. The server saved an answer and its escalation in 8.6 s. After 140 s the interface still showed neither. “Reintentar recuperación” left the error in place. Reloading revealed the card, the referral to Security and Fraud Prevention, and the citation to POL-SEGU-002, section 3.

**Development review.** In `chat.js`, `coincideResultado` compares the first `.plain-copy` to the answer text. The summary appears first on this card. Confirm the cause with a test that distinguishes both values. Keep turn identity and content checks. Require a single card and two correct, separately copyable texts both on completion and after channel recovery without reload or resubmission. Repeat B07, B08, and S03.

### INC-006 · JavaScript chat omits text fallback when embeddings fail

**Closed in 7A.1 · High · S04 · RF-23, RF-49, and RF-66 · 1 out of 1 in the initial version.** Evidence in `S/S04.md` and `S/salud.txt`.

With a thread open in a disposable instance, stop only its embedding service and ask “¿Cuántos días tengo para regresar algo que ya no quiero?”. Chat preserves the question and displays “No pudimos generar la respuesta”. The “Buscar en texto” option is missing. The semantic catalog and native HTML submission both offer the fallback. The latter returned an answer with sources in the same thread. Hybrid search worked again after the service recovered.

**Development review.** Check how the application communicates the cause when an execution fails. In `chat.js`, the `FALLIDA` state leads to the generic notice in `falloEjecucion`. Distinguish unavailable embeddings from network failures and empty results. Repeat S04 with and without JavaScript. Choose text search and verify that the application returns a single answer and preserves the conversation, customer, and question. Restore service health and repeat S03.

### Verifying the 7A.1 fixes

On December 14, 2026, the three 7A subagents implemented the fixes and the coordinator verified them on an isolated copy. The original results remain available for comparison.

- **INC-004** · The agent announces the search when it starts and records whether it ran. The capabilities query skipped that step and preserved its answer after reload. The empty business query still recorded its search. Traces from earlier turns remain intact.
- **INC-005** · Chat validates a single copy of the answer separately from the summary copy. Chromium reproduced the earlier failure and displayed the corrected escalation without reloading. After a deliberate change to the answer text, the verifier rejected the card and a retry recovered the turn without resubmitting the query.
- **INC-006** · Status recovery distinguishes unavailable embeddings. With an induced embedding failure on the isolated server, the operator could choose text search and receive a sourced answer without changing customers or conversations. The subsequent draft and hybrid mode remained intact.

**Follow-up verification with the live model.** On December 14, 2026, A05, B07, and S04 passed with the local fixes and Claude Opus 5.5 enabled. The capabilities answer remained local as A05 requires. The team verified persistence after reload and hybrid retrieval after restoring embeddings. See [report 7A.1-real-01](historico/pruebas-7a/progreso/informe-7A.1-real-01.en.md). The regular instance continues to use the version it had when testing started.
