# MongoDB data model — Wellmart ROC memory

[Español (México)](MODELO-MEMORIA-MONGODB.md) · **English (US)**

The `wellmart` database uses three collections. The `session` and `session_event` collections store the current conversation, and `customer_memory` stores what the copilot remembers about a customer across conversations.

For the knowledge base (`faq` and `policy`), see [MODELO-DATOS-MONGODB.en.md](MODELO-DATOS-MONGODB.en.md). For operators, see [MODELO-OPERADORES-MONGODB.en.md](MODELO-OPERADORES-MONGODB.en.md).

In the lab, titles and memories use local `voyage-4-nano` vectors. In the `atlas` profile with `wellmart.memoria.modo-vector: atlas-auto-embed`, Atlas embeds them with `voyage-4` through `autoEmbed` ([Subphase B](../../migration/SUBFASE-B-PLAN.en.md)). The Wave 8 migration preserved `title_embedding` and `memory_embedding`. Phase B9 of that plan removed both fields from `wellmart` on December 15, 2026, along with the `session_vector_index` and `memory_vector_index` indexes. Vector indexes exclude messages in `session_event`. See [RF-64](../../docs/rf-64-mongodb-atlas.en.md).

## The requirement and how the system meets it

> The assistant should remember the current conversation, retain useful information about the
> customer across sessions, and retrieve relevant policy or product knowledge by meaning
> instead of relying on exact keyword matches.

| Part of the requirement | Implementation | Requirement |
|---|---|---|
| Remember the current conversation | `session` and `session_event` | RF-03 |
| Retain useful customer information across sessions | `customer_memory` | RF-04 |
| Retrieve knowledge by meaning | `faq` and `policy` using `$vectorSearch` | RF-05 and RF-23 |
| Search a customer's previous conversations | Text, semantic, or hybrid search on the title in `session` | RF-30 |

Product knowledge currently consists of 20 FAQs covering 4 of the 15 products in the catalog. PostgreSQL stores the full catalog without vectors.

## Design decisions

| Topic | Decision |
|---|---|
| Current conversation | Spring AI Session Memory with a custom MongoDB store. Spring AI 2.1.0 ships with a store for SQL databases only. |
| When to save the question | Before calling the model. The application saves the response when the turn ends. |
| Failed turn | The question and a `TURN_FAILED` event remain, with no response. Approved December 11, 2026. |
| Context sent to the model | The active view. Once it exceeds 20 turns, compaction retains the 10 most recent turns and a size-limited summary generated locally without calling the model. Approved December 11, 2026. |
| Customer associated with the conversation | The operator identifies the customer before connecting the agent. Legacy threads without a customer are read-only. |
| What the copilot remembers about the customer | Individual facts and preferences, plus one summary per completed conversation. |
| When a conversation ends | When the operator clicks «Terminar conversación». The copilot then proposes a summary. |
| Who decides what to save | The copilot proposes a memory and the operator approves it. Nothing is saved without approval. |
| Retrieval | Semantic vector search, always filtered by customer. |
| Conversation expiration | 30 days after the last message. |
| Customer memory expiration | 12 months after last use, or earlier if the customer requests deletion. |
| Data excluded from storage | Health and payment information. |

The examples show dates as strings for readability. MongoDB stores them as date values, as required by the expiration indexes.

## The `session` collection

Each conversation has one document that identifies the operator handling it, the customer it belongs to, and the state of its event log.

| Field | Type | Required | Notes |
|---|---|:-:|---|
| `_id` | string | yes | Session identifier |
| `created_at` | date and time | yes | |
| `expires_at` | date and time | yes | 30 days after the last message. Updated on every turn |
| `event_version` | long integer | yes | Increments with each write to the event log |
| `last_seq` | long integer | yes | Last sequence number assigned to an event |
| `metadata.principal_name` | string | yes | Operator who owns the conversation, identified by the `username` in `usuario` |
| `metadata.customer_id` | long integer | Yes, at session creation | Positive PostgreSQL `cliente_id`. The application requires a Java `Long` for every new conversation. The JSON validator keeps the field optional solely for read-only access to legacy threads without a customer and rejects 32-bit integers. |
| `metadata.title` | string | no | Beginning of the first question. Set once using `ponerTitulo` |
| `title_embedding` | array of 1024 numbers | no | Title vector computed using the document prefix (RF-34) and stored with the title. In Atlas mode, the application neither computes nor stores it. Atlas embeds `metadata.title` |
| `metadata._created_nanos` and `metadata._expires_nanos` | integer | no | Internal timestamps. MongoDB stores milliseconds and Spring AI compares nanoseconds. These fields serve no other purpose. Approved December 11, 2026 |

The document root has a closed schema and accepts no additional fields. The `metadata` object remains open so Spring AI can add its own internal fields.

The application retrieves a customer's conversation history from this collection using the `session_cliente` index. It sorts by `created_at` in ascending or descending order. Page sizes are 50, 75, or 100 conversations, so each call to `sesionesDeCliente` returns at most 100.

Operators can also search history by title using the same search selector they use for sources (RF-23 and RF-30).

| Search | Function | How it works |
|---|---|---|
| Text | `busquedaTextoDeHistorial` | `$search` on `metadata.title` with Spanish analysis. «devoluciones» matches «Devolución» |
| Semantic | `busquedaSemanticaDeHistorial` | Exact `$vectorSearch` on `title_embedding`. The question is embedded as a query. Atlas mode uses approximate search on `session_autoembed_index` with the question in `query.text` |
| Hybrid | `busquedaHibridaDeHistorial` | `$rankFusion` combines both searches with equal weights, just as `busquedaHibrida` does for sources |

All three searches filter by `customer_id` and `expires_at > ahora` within the search, enforce both conditions again with `$match`, and omit the vector from the results. They return 50 results by default and at most 100, sorted by `score`. Only conversations with a title qualify.
Semantic search always returns the nearest matches, even if none are particularly similar. Tests with real vectors established the minimum scores for displaying results at 0.69 with `voyage-4-nano` and 0.70 with `voyage-4` in the `atlas` profile.

Search covers only the title, which is what the operator sees in the list. Excluding the full message text keeps each conversation to a single vector.

This example uses the `local` profile. On Atlas, the document omits the vector.

```json
{
  "_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "created_at": "2026-12-10T23:41:07Z",
  "expires_at": "2027-01-09T23:44:52Z",
  "event_version": 2,
  "last_seq": 4,
  "title_embedding": [0.0213, -0.0087, "… 1024 números"],
  "metadata": { "principal_name": "ana.operadora", "customer_id": 7, "title": "¿Dónde está el pedido WM-0016?" }
}
```

## The `session_event` collection

The conversation log contains one document per event. Events include operator messages, copilot responses, tool results, compactions, failed turns, and review, connection, and cancellation markers. **The log is append-only.** Event content remains unchanged and cannot be deleted while the conversation exists.

The only exception is `expires_at`. This model adds it as a storage field outside the Spring AI event so MongoDB can delete events along with their conversation. Each turn sets the same expiration date on all events in the conversation. The identifier, sequence number, type, text, `payload`, and `metadata` never change. Test `06` verifies this.

Why give each event an expiration date? Spring AI uses a scheduled task (`deleteExpiredSessions`) to delete expired sessions. In SQL, deletion cascades to the events. MongoDB has no cascading deletes, and a TTL index checks only the date on each document. Each event therefore carries its conversation's expiration date. The cost of one update per event on each turn is low because a conversation has only a few dozen events.

| Field | Type | Required | Notes |
|---|---|:-:|---|
| `_id` | string | yes | Event identifier, unique across all conversations |
| `session_id` | string | yes | The conversation's `_id` |
| `seq` | long integer | yes | Sequence within the conversation (1, 2, 3…) |
| `timestamp` | date and time | yes | |
| `event_type` | string | yes | `MESSAGE`, `COMPACTION`, or another Spring AI type. The application adds `TURN_FAILED`, `TURN_CANCELLED`, `MEMORY_REVIEWED`, `AGENT_CONNECTED`, and `AGENT_DISCONNECTED`. |
| `message_type` | string | no | `USER`, `ASSISTANT`, `SYSTEM`, or `TOOL`. Present only for events that contain a message |
| `message_content` | string | no | Message text in a separate field so Spring AI can search a conversation (`searchEvents`) without opening the `payload`. It has no dedicated index. The `evento_orden` index limits the search to one conversation |
| `payload` | object | yes | Message parts, tool calls and results, or connection text. The restrictions on free-form input described below apply |
| `metadata.turn_id` | string | no | Shared by all events in a turn, including the question, tool calls, and response |
| `metadata.search_type` | string | no | `text`, `semantic`, or `hybrid`, the search type for this turn (RF-23) |
| `metadata.sources` | array of strings | no | Sources **cited** in the response, stored as `_id` values from `faq` or `policy` |
| `metadata.retrieved` | array of objects | no | Sources **consulted**, whether cited or not. Each entry includes `id`, `collection`, `rank_text` and `rank_semantic` (rank in each search, 0 if absent), `status`, and `last_verified` |
| `metadata.memory_ids` | array of strings | no | Customer memories used in the response |
| `metadata.agent_connection` | boolean | no | Set to `true` for the greeting and farewell. The text is in `payload.texto`. |
| `metadata.memory_proposal` | object | no | Response only. The copilot's proposed memory includes `key` and `content`. The application supplies a fixed phrase for `content` without using the model. The proposal never changes. A separate event records the decision (see “Reviewing a proposed memory”). Approved December 12, 2026 |
| `metadata.steps` | array of objects | no | Steps in the turn, in order. Each includes `step`, `at` (date and time), `status` (`ok`, `empty`, or `error`), `count`, and `detail` |
| `metadata.escalation` | object | no | `required` (yes or no), `channel`, and `reason` indicate whether the case requires escalation (RF-21) |
| `metadata.ui_turn` | string (JSON) | no | Response only. Verified statements and their citations as the operator saw them, so the UI can display earlier turns with citations. Stores only **cited** sources. If a turn lacks sufficient information, it stores the sources consulted without their excerpts. Personal data from screen views is excluded. Approved December 11, 2026 |
| `metadata._ts_nanos` | integer | no | Internal marker for `timestamp`, as in `session` |
| `expires_at` | date and time | yes | Same expiration date as the conversation. This is the only field that changes |

The allowed `steps.step` values are `short_term_memory`, `long_term_memory`, `knowledge_search`, `order_tool`, `validity_check`, and `answer`. The `detail` field contains operator-facing text with the order number already masked.

The document root has a closed schema. The `metadata` object remains open. The table lists the application's keys, and Spring AI adds its own, such as those for compaction.

```json
{
  "_id": "e2",
  "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "seq": 2,
  "timestamp": "2026-12-10T23:41:15Z",
  "event_type": "MESSAGE",
  "message_type": "ASSISTANT",
  "message_content": "Va retrasado; la entrega estimada ya venció.",
  "payload": { "parts": [{ "type": "text", "text": "Va retrasado; la entrega estimada ya venció." }] },
  "metadata": {
    "turn_id": "t1",
    "search_type": "hybrid",
    "sources": ["POL-ENVI-004#1"],
    "retrieved": [
      { "id": "POL-ENVI-004#1", "collection": "policy", "rank_text": 1, "rank_semantic": 2, "status": "active", "last_verified": "2026-12-10" },
      { "id": "FAQ-COMP-011", "collection": "faq", "rank_text": 0, "rank_semantic": 1, "status": "activo", "last_verified": "2026-12-10" }
    ],
    "steps": [
      { "step": "short_term_memory", "at": "2026-12-10T23:41:08Z", "status": "empty", "count": 0 },
      { "step": "order_tool", "at": "2026-12-10T23:41:10Z", "status": "ok", "count": 1, "detail": "Pedido WM-••16: 1 pedido encontrado" },
      { "step": "knowledge_search", "at": "2026-12-10T23:41:12Z", "status": "ok", "count": 2 },
      { "step": "validity_check", "at": "2026-12-10T23:41:12Z", "status": "ok", "detail": "Fuentes vigentes, verificadas el 2026-12-10" }
    ],
    "escalation": { "required": false }
  },
  "expires_at": "2027-01-09T23:44:52Z"
}
```

This model preserves the four fields Spring AI uses to store an event in SQL, namely `event_type`, `message_type`, `message_content`, and `payload`. Spring AI defines the exact contents of `payload` through `SessionEventCodec`. These include message parts, tool calls, tool results, and provider-signed reasoning. The system stores that reasoning but never displays it to the operator.

**This is where the RF-10 trace comes from.** The response event's `metadata` records each step with its time and status, sources consulted and cited, each source's origin in hybrid search and its validity, memories used, and whether the case is escalated. The `eventosDeTurno` function gathers all events in a turn by `turn_id`. No additional collection is needed.

### Keeping personal data out of the event log

Spring AI stores the full result of each tool call in `payload`. If a tool returned a name, email address, phone number, or street address, that information would be copied to MongoDB and sent to the language model. The application therefore enforces the rule at the source.

- Model tools use only the `cop_*` queries in `data-models/postgresql-model/04-consultas-copiloto.sql`. These return order data and `cliente_id` without contact information or addresses.
- The `pan_*` queries send the personal data the operator sees directly from PostgreSQL to the UI. It never passes through the model or MongoDB.
- The application does store the operator's question verbatim. Any personal data the operator enters stays in the conversation and is deleted with it after 30 days.

MongoDB cannot recognize a name embedded in text, so the application enforces this rule (RF-28). The validator rejects extra fields in `customer_memory`, including email addresses.

### Agent greeting and farewell

For RF-52 and RF-53, [ConversacionMemoriaService](../../src/main/java/cloud/bigfito/rag/service/memoria/ConversacionMemoriaService.java) records `AGENT_CONNECTED` and `AGENT_DISCONNECTED` without a user message or an extra turn. On reload, the UI retrieves the validated text of both events. The farewell marks the conversation as closed. Neither event enters the model's context.
The [diagram](modelo-memoria.html) (Spanish) summarizes the main fields. The table above also details `metadata.agent_connection`, `metadata.memory_proposal`, and `metadata.ui_turn`.

### The active view

The model does not always receive the entire event log. As a conversation grows, Spring AI compacts it by appending a `COMPACTION` event that lists the IDs of the events at the start of the view. Nothing is deleted or edited.

- Without compaction, the view contains the entire log.
- After compaction, the view contains the events listed in the latest compaction, in the specified order, followed by everything appended since then.

`vistaActiva` reads this view, and `ultimosEventos` reads the full log. The `evento_compactacion` index locates the latest compaction.

Under the approved window settings, a view that exceeds 20 turns is compacted to keep the 10 most recent turns without a model-generated summary (`TurnCountTrigger` and `WindowCompactionStrategy`). A turn consists of the operator's question, tool calls, and response. Both settings are in `application.yml`. Compaction runs at the end of the turn and makes no calls to Claude.

### Canceled turn

In RF-63, `marcarPreguntaCancelada` keeps a single copy of the question and appends `TURN_CANCELLED` with the same `turn_id`, `metadata.cancelled = true`, and `metadata.mark = pregunta_cancelada`. If the question has not yet been saved, the operation adds it with those markers in the same batch. The operator can identify the canceled turn after reloading. Transient activity from the SSE stream is excluded from the conversation log.

### Failed turn

The application saves the question before calling the model. If the call fails, the model refuses to answer, the response is truncated, or the request times out, the application saves no response. It appends a `TURN_FAILED` event with the same `turn_id` as the question. This records what happened without fabricating an answer.

- The event has no `message_type` or `message_content`. It carries no message and is never sent to the model.
- `payload.reason` records the reason without technical details. Possible values are `model_error`, `refusal`, `truncated`, and `timeout`.
- For tracing (RF-10), `metadata.steps` ends with the `answer` step in the `error` state.
- The application writes the event using `agregarEventos` like any other event.

The validator needs no changes because `event_type` already accepts any string.

```json
{
  "_id": "e5",
  "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "seq": 5,
  "timestamp": "2026-12-10T23:46:03Z",
  "event_type": "TURN_FAILED",
  "payload": { "reason": "timeout" },
  "metadata": {
    "turn_id": "t3",
    "steps": [
      { "step": "knowledge_search", "at": "2026-12-10T23:45:01Z", "status": "ok", "count": 4 },
      { "step": "answer", "at": "2026-12-10T23:46:03Z", "status": "error", "detail": "El copiloto no respondió a tiempo" }
    ]
  },
  "expires_at": "2027-01-09T23:46:03Z"
}
```

### Reviewing a proposed memory

When the operator approves or discards a proposal for a turn (RF-04), the application appends a `MEMORY_REVIEWED` event with the same `turn_id` as the response.

- The event has no `message_type` or `message_content`. It carries no message and is never sent to the model.
- `payload.decision` is either `approved` or `discarded`.
- The application saves the approved memory in `customer_memory`. Repeating the same decision does not create a duplicate.

The validator needs no changes here either.

```json
{
  "_id": "e7",
  "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "seq": 7,
  "timestamp": "2026-12-10T23:47:30Z",
  "event_type": "MEMORY_REVIEWED",
  "payload": { "decision": "approved" },
  "metadata": { "turn_id": "t4" },
  "expires_at": "2027-01-09T23:47:30Z"
}
```

### Concurrent writes

When two requests write to the same conversation, the second must preserve the first request's changes. Each writer supplies the version it read and follows these steps.

1. Update `session` only if `event_version` still matches the version read. In the same operation, increment the version, reserve sequence numbers, and extend the expiration date.
2. If no other writer intervened, insert the events with their reserved sequence numbers.
3. Set the expiration date on all earlier events in the conversation to the same date.

If the version has already changed at step 1, the operation writes nothing and returns false.

A unique index on `session_id` and `seq` prevents two events from sharing a sequence number. All three steps run in a single transaction, so either all writes succeed or none take effect. The `agregarEventos` function already implements this behavior.

Spring AI saves the question without checking the version. The application therefore processes only one turn at a time per conversation. If another question arrives during a turn, the application rejects it with 409 and writes nothing. The single application instance enforces this limit (RF-36).

## The `customer_memory` collection

Each approved memory has one document with the same structure as `faq` and `policy`. It contains `content`, `metadata`, and the vector.

| Field | Type | Required | Notes |
|---|---|:-:|---|
| `_id` | string | yes | |
| `content` | string | yes | What to remember, in one sentence. This text is used to compute the vector |
| `memory_embedding` | array of 1024 numbers | local only | `voyage-4-nano` vector computed from `content` with the document prefix (`Represent the document for retrieval: `). In Atlas mode, the application skips this computation. The validator allows the field but makes it optional, and Atlas embeds `content` using `voyage-4` |
| `metadata.customer_id` | long integer | yes | Positive PostgreSQL `cliente_id` |
| `metadata.kind` | string | yes | `fact` for a fact or preference. `summary` for a conversation summary |
| `metadata.key` | string | `fact` only | Identifies the fact, for example `return_preference`. One per customer |
| `metadata.session_id` | string | yes | Conversation in which the copilot proposed the memory |
| `metadata.approved_by` | string | yes | Operator who approved saving the memory |
| `metadata.approved_at` | date and time | yes | |
| `metadata.last_used_at` | date and time | yes | Updated when a response uses the memory |
| `metadata.expires_at` | date and time | yes | 12 months after `last_used_at` |

This example uses the `local` profile. On Atlas, the document omits the vector.

```json
{
  "_id": "m1",
  "content": "Prefiere devolver en la tienda.",
  "metadata": {
    "customer_id": 7,
    "kind": "fact",
    "key": "return_preference",
    "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
    "approved_by": "ana.operadora",
    "approved_at": "2026-12-10T23:44:52Z",
    "last_used_at": "2026-12-10T23:44:52Z",
    "expires_at": "2027-12-10T23:44:52Z"
  },
  "memory_embedding": ["… 1024 números …"]
}
```

- **Facts (`fact`).** Each fact has a key, and each customer can have only one fact per key. Saving another fact with the same key replaces the previous one in a single operation. This satisfies RF-04, which requires each memory to have a scope (the customer), a key, and a date.
- **Only preferences allowed by policy.** The example shows a valid preference. In countries with stores, customers can return items in a store or by shipping them back (H-029). Customers cannot choose the refund method. Refunds go back to the original payment method (H-034).
- **Summaries (`summary`).** Summaries have no key, and a customer can have many.
- **Approval required.** The copilot's proposal stays in the conversation. The application creates a memory only when the operator approves it and records who approved it.
- **No contact information.** Only `customer_id` identifies the customer. Names, email addresses, and phone numbers stay in PostgreSQL. The document has a closed schema. The validator rejects any field absent from the table.

## How a turn uses memory

1. The operator identifies the customer and clicks **Connect agent**. The server verifies the customer in PostgreSQL before generating the greeting and creating the conversation. If verification fails, the agent stays disconnected.
2. The operator enters a question.
3. The application reads the active conversation view from `session_event`.
4. The application searches `customer_memory` for up to 50 current memories belonging to that customer and filters them by relevance.
5. For questions that require document retrieval, the application searches `faq` and `policy` using the selected search type. [CopilotoService](../../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) handles pleasantries, questions about capabilities, and requests for clarification locally. When conversation memory is available, it also handles recall requests locally if there are no prior messages. In these cases, it logs the local turn without searching the corpus or running steps 6 and 7 of the model workflow.
6. The application appends the question to the log and calls the model with all of this context.
7. It appends the tool calls and response with its trace, then extends the expiration dates of the memories used. Only memories listed in the response's `metadata.memory_ids` count as used. Retrieval alone does not extend a memory's lifetime. If the model failed, the application appends a `TURN_FAILED` event instead.
8. If the view exceeds 20 turns, the application compacts it.
9. If the copilot proposes a memory and the operator approves it, the application saves it in `customer_memory`.

## Memory search

The application runs `$vectorSearch` on `memory_embedding` with filters for `customer_id` and `expires_at > ahora`. It embeds the question for the turn with the query prefix (`Represent the query for retrieving supporting documents: `), following the contract in [MODELO-DATOS-MONGODB.en.md](MODELO-DATOS-MONGODB.en.md). The search is exact (`exact: true`). Each customer has few memories, and the filter leaves very few candidates. Comparing all of them is fast and ensures none are missed.

In Atlas mode, the application sends the NFC-normalized question in `query.text` to `memory_autoembed_index`. Atlas embeds it using `voyage-4`. The approximate search sets `numCandidates` to at least 100. Each customer has few memories, so 100 candidates cover them all. The minimum score is 0.68.

The search applies the customer filter internally and enforces it again afterward with `$match`. It never compares or returns expired memories or memories belonging to another customer. The `renovarUso` function also requires a matching `customer_id` and an unexpired memory to prevent extending another customer's memory or one that has already expired.

## Expiration and deletion

| Data | When it is deleted | How |
|---|---|---|
| Conversation and its events | 30 days after the last message | TTL index on `expires_at` in both collections |
| Customer memory | 12 months after last use | TTL index on `metadata.expires_at` |
| A customer's memory | On authorized request (POL-PRIV-003) | [RF-33](../../docs/guia-tecnica.en.md#-deleting-a-customers-data) coordinates the transaction across session, session_event, and customer_memory. It verifies the receipt, indexes, and lock. It excludes operators in MongoDB's usuario collection and PostgreSQL business data, which is accessible only through 6 read-only SQL views. |

Each turn sets the same expiration date on the conversation and all its events. The two collections' TTL indexes operate independently. An event may remain on disk after its session is deleted until the next sweep.

MongoDB's TTL monitor runs in the background (~60 s) and does not delete documents at the exact millisecond they expire. All reads and writes in [05-consultas-memoria.js](05-consultas-memoria.js) therefore also require `expires_at > ahora`. This prevents the application from reading or reviving expired conversations or memories. Script 05 coordinates deletion in the local and atlas profiles. Tests for both profiles ran only on isolated copies.
Its local vector queries and [06-prueba-memoria.js](06-prueba-memoria.js) are for the lab.

**Sensitive data.** Long-term memory must exclude health and payment information. The database cannot interpret the meaning of text. The agent's rules (RF-20) prevent it from proposing this information, and the operator must decline to approve it.

## Indexes

The [04-memoria-colecciones-e-indices.js](04-memoria-colecciones-e-indices.js) script creates these indexes. It creates the two vector indexes in the table only when `local` is the selected mode for `WELLMART_VECTOR_MODE`.

| Collection | Index | Purpose |
|---|---|---|
| `session` | `session_caducidad`, TTL on `expires_at` | Delete expired conversations |
| `session` | `session_cliente` on `customer_id` + `created_at` | Find a customer's conversations. Only conversations with a customer are indexed |
| `session` | `session_operador` on `principal_name` + `created_at` | Find an operator's conversations |
| `session` | `session_text_index`, Spanish text index on `title` with filters for `customer_id` and `expires_at` | Search history by words in the title |
| `session` | `session_vector_index` (`local` only), 1024-dimensional vector index with cosine similarity and filters for `customer_id` and `expires_at` | Search history by title meaning |
| `session_event` | `evento_orden` on `session_id` + `seq`, unique | Read the log in order and prevent duplicate sequence numbers |
| `session_event` | `evento_caducidad`, TTL on `expires_at` | Delete expired events through their own index |
| `session_event` | `evento_compactacion` on `session_id` + `seq`, restricted to `COMPACTION` events | Find the latest compaction, which defines the start of the active view |
| `customer_memory` | `memoria_caducidad`, TTL on `metadata.expires_at` | Delete unused memories |
| `customer_memory` | `memoria_dato_unico` on `customer_id` + `key`, unique for `fact` only | Enforce one fact per customer and key |
| `customer_memory` | `memoria_cliente` on `customer_id` + `kind` + `approved_at` | List and delete a customer's memories |
| `customer_memory` | `memory_vector_index` (`local` only), 1024-dimensional vector index with cosine similarity and filters for `customer_id`, `kind`, and `expires_at` | Retrieve unexpired customer memories by meaning |

On Atlas, `WELLMART_VECTOR_MODE=atlas_autoembed` creates two `autoEmbed` indexes using `voyage-4` and leaves `session_vector_index` and `memory_vector_index` untouched. Phase B9 of [Subphase B](../../migration/SUBFASE-B-PLAN.en.md) removed those two existing indexes from `wellmart`. The local lab retains them.

| Collection | Index | Purpose |
|---|---|---|
| `session` | `session_autoembed_index` uses `autoEmbed` on `metadata.title` with filters for `customer_id` and `expires_at` | Search history by title meaning in Atlas mode |
| `customer_memory` | `memory_autoembed_index` uses `autoEmbed` on `content` with filters for `customer_id`, `kind`, and `expires_at` | Retrieve unexpired customer memories in Atlas mode |

All three collections have strict `$jsonSchema` validators. Among other checks, they reject conversations without an operator, memories without an approving operator, facts without a key, vectors with a dimension count other than 1024, customer IDs that are not positive long integers, and trace steps with unknown statuses. They also reject fields outside the schema at the root of all three collections and in the metadata of `customer_memory`. In Atlas mode, the validator for `customer_memory` accepts a memory without `memory_embedding`.

## Scripts

Before running `06`, confirm that `WELLMART_PRUEBA_DB` points to a dedicated, disposable database (default `wellmart_prueba`). The script drops it at the beginning and end of the run. Use the restricted `wellmart_pruebas` role and avoid concurrent runs.

| File | Description |
|---|---|
| [04-memoria-colecciones-e-indices.js](04-memoria-colecciones-e-indices.js) | Creates all three collections with their validators and indexes. You can rerun it without deleting documents |
| [05-consultas-memoria.js](05-consultas-memoria.js) | Defines memory operations as functions without running them |
| [06-prueba-memoria.js](06-prueba-memoria.js) | Runs all tests in the disposable `wellmart_prueba` database, then drops the database. Takes about a minute |
| [07-usuarios-y-roles.js](07-usuarios-y-roles.js) | Creates least-privilege accounts for the application (`wellmart_app`), tests (`wellmart_pruebas`), and operator provisioning (`wellmart_alta`) |
| [modelo-memoria.html](modelo-memoria.html) (Spanish) | Interactive diagram of all three collections and `usuario`. [Editable source](../../docs/diagramas/modelo-memoria.erd.json) |

```text
mongosh "<uri>" 04-memoria-colecciones-e-indices.js
mongosh "<uri>" 06-prueba-memoria.js
```

## Scope of verification

The following checks ran on MongoDB Community 9.0.8 with mongot 1.79.1.

- `04` runs twice without errors alongside `01` and leaves its three search indexes ready for queries.
- `06` passes all 66 checks. These include verifying that a stale version prevents all writes and that a later turn leaves earlier events unchanged. Expired conversations and memories cannot be read or revived even while still on disk before the TTL sweep. Searches and renewals never touch another customer's memories. A fact with the same key replaces the previous fact. A turn's trace is assembled by `turn_id`. MongoDB automatically deletes an expired conversation and its events.
- The 16 history checks (RF-30) verify that the title is set only once. All three search types return the expected matches and exclude other customers' conversations, expired conversations, and conversations without titles. Hybrid search ranks the conversation found by both searches first.
- [Case S05 in 7A](../../docs/historico/pruebas-7a/progreso/informe-7A-b5e9204-01.en.md) confirmed all 66 checks in `06`, including the history checks, with the restricted `wellmart_pruebas` role on `wellmart_prueba` (RF-09).
- The `wellmart_app` user can create a conversation, append events, save and search memories, and delete a customer's data. It cannot write to `faq` or `policy`, drop collections, create indexes, or change validators.
- The Spring AI store (`MongoSessionRepository`) passes all 57 Session Memory contract checks with these collections, and compaction preserves the active view.
- Tests with real `voyage-4-nano` vectors established minimum scores of 0.69 for history search (RF-30) and 0.66 for using a memory in a turn (RF-04). Both values are in `application.yml`.
- `FiltroPrivacidadMemoria` checks each text before the application proposes or saves it. It rejects 15 of the 597 sentences in active FAQs and policies, all because they contain health information. No filter catches everything, so operator review is the final safeguard.
