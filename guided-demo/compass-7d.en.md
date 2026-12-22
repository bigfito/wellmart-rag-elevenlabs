# Wellmart ROC · Compass Web for the 7D demo

[Español (México)](compass-7d.md) · **English (US)**

**Read-only access to the synthetic copy of `wellmart`.** These views accompany the [demo script](guion-demo.en.md). The [7B rehearsal](../docs/cierre-7b.en.md) queried the database directly. The [7D technical rehearsal](../docs/informe-7cd.en.md) verified C01 through C08 in Compass Web. The queries target the local lab. For M10, use the [Atlas variant](#mongodb-atlas-variant).

## Private setup

1. Confirm the isolated copy, synthetic customer **1**, and the initial counts from the script. If this customer has existing data or concurrent activity, skip the persistence views.
2. Open Compass Web on the copy’s port (default `http://127.0.0.1:8080`). Connect without sharing your screen. The connection may contain credentials and the profile may have administrative permissions.
3. In **Aggregations**, select the collection named in the heading and load the entire array in text mode. Disable stage previews if available. Run the aggregation privately and review the **final** result. Intermediate stages and the document view may contain complete records.
4. Share only the cropped final output. Hide the connection, history, editor, tabs, session IDs, and operator details. If you cannot isolate the output, return to the application. When finished, stop sharing, close the connection, and discard drafts.

| When | Views | What to explain |
|---|---|---|
| Before sharing | C01 | Search indexes are available when marked ready and queryable. |
| Segment 3 | C02 and C03 | An FAQ occupies one document. A policy splits into sections. |
| Segment 4b | C07 | The conversation records the sequence of events for the order lookup. |
| Segment 4d | C08 and C07 again | The approved preference and the summary are separate documents. The new thread can cite customer memory. |
| Segment 6 | C04 through C06, optional | Text, meaning, and fusion. Use the **FAQs** totals for the spoken walkthrough. |

## Indexes and knowledge

The `usuario` collection holds operator accounts. Point to the collection name only and keep its documents hidden.

Each language has 87 FAQs and 227 sections from 55 policies. In `faq` and `policy`, `metadata.locale` distinguishes `es` from `en`. English document IDs append `@en`, as in `FAQ-DEVO-007@en` and `POL-ENVI-004#1@en`. Lexical search uses `lucene.spanish` and `lucene.english` according to the language. The views filter on `es`. To compare C02 and C03, change the filter to `en` and append `@en` only to the C02 `_id`. C03 keeps the same `metadata.policy_id`.

### C01 · faq

Run the query on `faq` and repeat it on `policy`, `session`, and `customer_memory`. The [knowledge model](../data-models/mongodb-model/01-colecciones-e-indices.js) and [memory model](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) define these seven search indexes. Check standard indexes such as `evento_orden` on `session_event` separately under **Indexes**.

```json
[
  { "$listSearchIndexes": {} },
  { "$project": { "_id": 0, "name": 1, "status": 1, "queryable": 1 } },
  { "$sort": { "name": 1 } }
]
```

| Collection | Text | Vector |
|---|---|---|
| `faq` | `faq_text_index` | `faq_vector_index` |
| `policy` | `policy_text_index` | `policy_vector_index` |
| `session` | `session_text_index` | `session_vector_index` |
| `customer_memory` | — | `memory_vector_index` |

Look for `status = READY` and `queryable = true`. The search tab may be inaccessible in Community Edition. If C01 is also unavailable, use the results of the private index check in the script. Leave the indexes unchanged.

### C02 · faq

The synthetic FAQ about partial returns should show a question, status `activo`, and 1024 dimensions. The query calculates only the array size.

```json
[
  { "$match": { "_id": "FAQ-DEVO-007", "metadata.status": "activo", "metadata.locale": "es" } },
  { "$project": {
    "_id": 0, "faq": "$metadata.faq_id", "pregunta": "$metadata.question",
    "estado": "$metadata.status", "dimensiones": { "$size": "$faq_embedding" }
  } }
]
```

### C03 · policy

Distinguish a delay (§1) from a confirmed loss (§2) in [POL-ENVI-004](../knowledge-base/fuentes/policies/pol-envi-004.txt) (Spanish). Expect two rows in section order. The status value for an active policy is `active`.

```json
[
  { "$match": {
    "metadata.policy_id": "POL-ENVI-004", "metadata.status": "active", "metadata.locale": "es",
    "metadata.section_number": { "$in": [1, 2] }
  } },
  { "$sort": { "metadata.section_number": 1 } },
  { "$project": {
    "_id": 0, "politica": "$metadata.policy_id", "seccion": "$metadata.section_number",
    "titulo": "$metadata.section_title", "estado": "$metadata.status",
    "dimensiones": { "$size": "$policy_embedding" }
  } }
]
```

## Compare search modes

All three queries use `me arrepentí` and display up to five rows. They illustrate [the search stages](../data-models/mongodb-model/02-consultas-busqueda.js) with a status filter. The application also checks effective dates. The 7B catalog returned 0, 50, and 20 results, respectively. These totals come from the **FAQs** header before the sample size limit applies.

### C04 · faq

**Full-text search.** Expect an empty list for the reference corpus. To verify that the index finds a literal match, change only `query` to `devolución parcial`. Look for IDs and scores in the output.

```json
[
  { "$search": {
    "index": "faq_text_index",
    "compound": {
      "must": [{ "text": {
        "query": "me arrepentí", "path": ["content", "metadata.keywords", "metadata.conditions"]
      } }],
      "filter": [{ "equals": { "path": "metadata.status", "value": "activo" } }, { "equals": { "path": "metadata.locale", "value": "es" } }]
    }
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntaje": { "$meta": "searchScore" } } }
]
```

### C05 · faq

**Semantic search template.** In C05 and C06, `"<VECTOR_CONSULTA_1024>"` is a placeholder. Before execution, a local client must replace it in memory with the actual numeric array for the query, without quotation marks. The placeholder alone cannot run. Never display the vector to the audience, paste it into the document, or save it.

Follow the [application contract](../src/main/java/cloud/bigfito/rag/service/embeddings/VoyageLocalEmbeddingsService.java) for `me arrepentí` with NFC normalization, the query prefix, truncation to 1024 dimensions, and L2 normalization. If no client can make the substitution privately, go directly to **FAQs → Semántica** and **FAQs → Híbrida**. The application generates the vector internally.

```json
[
  { "$vectorSearch": {
    "index": "faq_vector_index", "path": "faq_embedding",
    "queryVector": "<VECTOR_CONSULTA_1024>", "numCandidates": 200, "limit": 50,
    "filter": { "metadata.status": "activo", "metadata.locale": "es" }
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntaje": { "$meta": "vectorSearchScore" } } }
]
```

Expect semantic matches, including questions about returns. The search considers 200 candidates and returns up to 50 matches before limiting the displayed sample. Record the order you observe.

### C06 · faq

**Hybrid search template.** Use the same actual parameter value as in C05. The full-text and semantic branches each contribute up to 100 documents with equal weights. If full-text search finds no matches, only the semantic branch contributes.

```json
[
  { "$rankFusion": {
    "input": { "pipelines": {
      "texto": [
        { "$search": {
          "index": "faq_text_index",
          "compound": {
            "must": [{ "text": {
              "query": "me arrepentí", "path": ["content", "metadata.keywords", "metadata.conditions"]
            } }],
            "filter": [{ "equals": { "path": "metadata.status", "value": "activo" } }, { "equals": { "path": "metadata.locale", "value": "es" } }]
          }
        } },
        { "$limit": 100 }
      ],
      "semantica": [
        { "$vectorSearch": {
          "index": "faq_vector_index", "path": "faq_embedding",
          "queryVector": "<VECTOR_CONSULTA_1024>", "numCandidates": 200, "limit": 100,
          "filter": { "metadata.status": "activo", "metadata.locale": "es" }
        } }
      ]
    } },
    "combination": { "weights": { "texto": 1, "semantica": 1 } },
    "scoreDetails": true
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntajeFusion": { "$meta": "score" } } }
]
```

Compare the ranks of the IDs. Text, vector, and fusion scores use different scales. If the editor rejects a search stage, keep using the corresponding mode in **FAQs** and record that Compass validation remains pending.

## Case persistence

### C07 · session

Every new conversation in `session` requires `metadata.customer_id`. The JSON validator allows the field to be absent solely for read-only access to legacy threads. Those threads cannot be resumed.

On the clean copy, run the query after the order lookup turn and again after retrieving the preference in the new thread. Set `metadata.customer_id` to **1**. The query selects the most recent unexpired conversation and joins it internally to `session_event`. It displays only the last eight events in ascending order.

```json
[
  { "$match": { "metadata.customer_id": 1, "$expr": { "$gt": ["$expires_at", "$$NOW"] } } },
  { "$sort": { "created_at": -1, "_id": -1 } },
  { "$limit": 1 },
  { "$lookup": {
    "from": "session_event", "localField": "_id", "foreignField": "session_id",
    "pipeline": [
      { "$match": { "$expr": { "$gt": ["$expires_at", "$$NOW"] } } },
      { "$sort": { "seq": -1 } },
      { "$limit": 8 },
      { "$sort": { "seq": 1 } },
      { "$project": {
        "_id": 0, "seq": 1, "rol": "$message_type", "modalidad": "$metadata.search_type",
        "pasos": { "$map": {
          "input": { "$ifNull": ["$metadata.steps", []] }, "as": "paso",
          "in": { "paso": "$$paso.step", "estado": "$$paso.status" }
        } },
        "memoriasCitadas": { "$size": { "$ifNull": ["$metadata.memory_ids", []] } }
      } }
    ],
    "as": "eventos"
  } },
  { "$project": { "_id": 0, "eventos": 1 } }
]
```

Expand only `eventos`. Check the second thread immediately after the memory question, before later turns push the citation out of the eight visible events. In 4b, look for the `TOOL` role and the `order_tool` step in the response. In 4d, check for `long_term_memory` and verify that `memoriasCitadas` is greater than zero if the response cited the preference. The query hides the text and internal keys of each event. If the join fails, use **Historial** and **Cómo se obtuvo la respuesta**.

### C08 · customer_memory

Run the query before approval, after saving the preference, and after saving the summary. Expect zero rows initially, then one `fact` preference, then two rows, one per type. If the operator discarded the suggestion or summary, explain why the corresponding type is missing.

```json
[
  { "$match": {
    "metadata.customer_id": 1,
    "$expr": { "$gt": ["$metadata.expires_at", "$$NOW"] },
    "$or": [
      { "metadata.kind": "fact", "metadata.key": "return_preference" },
      { "metadata.kind": "summary" }
    ]
  } },
  { "$group": { "_id": "$metadata.kind", "cantidad": { "$sum": 1 } } },
  { "$sort": { "_id": 1 } },
  { "$project": {
    "_id": 0, "tipo": "$_id", "cantidad": 1,
    "clave": { "$cond": [{ "$eq": ["$_id", "fact"] }, "return_preference", "$$REMOVE"] }
  } }
]
```

If Compass does not support the aggregation, check the **Memoria** tab in the application. Use the script’s private count for the final check. C07 and C08 filter out expired records, so they cannot establish that deletion was complete.

## MongoDB Atlas variant

**Read-only access to the `wellmart` database on M10.** On December 15, 2026, the team ran all eight queries against Atlas after the technical rehearsal of the script. C01, C04, C07, and C08 work unchanged. Use the versions of C02, C03, C05, and C06 in this section because Atlas documents do not store vectors. The `autoEmbed` indexes generate vectors from text using `voyage-4`.

Use the Atlas M10 cluster configured in `.env`. The bilingual examples use current filters and up to 100 results per hybrid branch. The historical rehearsal retains its original measurements.

Run the queries with a read-only account and follow the precautions in [Private setup](#private-setup). Vector searches send query text to Atlas for vectorization. Use only synthetic queries.

### Search indexes in Atlas

C01 returns seven indexes with `status = READY` and `queryable = true`. Two names differ from the lab configuration.

| Collection | Text | Vector |
|---|---|---|
| `faq` | `faq_text_index` | `faq_vector_index` (`autoEmbed` on `content`) |
| `policy` | `policy_text_index` | `policy_vector_index` (`autoEmbed` on `content`) |
| `session` | `session_text_index` | `session_autoembed_index` (`autoEmbed` on `metadata.title`) |
| `customer_memory` | — | `memory_autoembed_index` (`autoEmbed` on `content`) |

### C02-A · faq

The lab version calculates the size of `faq_embedding` and fails in Atlas because that field does not exist. This version checks for its absence. Expect one row with status `activo` and `tieneVectorLocal` set to `false`.

```json
[
  { "$match": { "_id": "FAQ-DEVO-007", "metadata.status": "activo", "metadata.locale": "es" } },
  { "$project": {
    "_id": 0, "faq": "$metadata.faq_id", "pregunta": "$metadata.question",
    "estado": "$metadata.status",
    "tieneVectorLocal": { "$eq": [{ "$type": "$faq_embedding" }, "array"] }
  } }
]
```

### C03-A · policy

Expect sections 1 and 2 of `POL-ENVI-004` in order, with status `active` and no local vector.

```json
[
  { "$match": {
    "metadata.policy_id": "POL-ENVI-004", "metadata.status": "active", "metadata.locale": "es",
    "metadata.section_number": { "$in": [1, 2] }
  } },
  { "$sort": { "metadata.section_number": 1 } },
  { "$project": {
    "_id": 0, "politica": "$metadata.policy_id", "seccion": "$metadata.section_number",
    "titulo": "$metadata.section_title", "estado": "$metadata.status",
    "tieneVectorLocal": { "$eq": [{ "$type": "$policy_embedding" }, "array"] }
  } }
]
```

### C05-A · faq

**Semantic search.** The query sends text in `query.text` against the `content` field and Atlas vectorizes it. There is no need to prepare a vector. During the rehearsal, the top five results were `FAQ-DEVO-002`, `FAQ-DEVO-007`, `FAQ-DEVO-001`, `FAQ-DEVO-008`, and `FAQ-DEVO-004`, in the same order as **FAQs → Semántica**.

```json
[
  { "$vectorSearch": {
    "index": "faq_vector_index", "path": "content",
    "query": { "text": "me arrepentí" }, "numCandidates": 200, "limit": 50,
    "filter": { "metadata.status": "activo", "metadata.locale": "es" }
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntaje": { "$meta": "vectorSearchScore" } } }
]
```

### C06-A · faq

**Hybrid search.** The text branch finds no matches for `me arrepentí`, so the order matches C05-A. Fusion scores use a different scale.

```json
[
  { "$rankFusion": {
    "input": { "pipelines": {
      "texto": [
        { "$search": {
          "index": "faq_text_index",
          "compound": {
            "must": [{ "text": {
              "query": "me arrepentí", "path": ["content", "metadata.keywords", "metadata.conditions"]
            } }],
            "filter": [{ "equals": { "path": "metadata.status", "value": "activo" } }, { "equals": { "path": "metadata.locale", "value": "es" } }]
          }
        } },
        { "$limit": 100 }
      ],
      "semantica": [
        { "$vectorSearch": {
          "index": "faq_vector_index", "path": "content",
          "query": { "text": "me arrepentí" }, "numCandidates": 200, "limit": 100,
          "filter": { "metadata.status": "activo", "metadata.locale": "es" }
        } }
      ]
    } },
    "combination": { "weights": { "texto": 1, "semantica": 1 } },
    "scoreDetails": true
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntajeFusion": { "$meta": "score" } } }
]
```

### Case persistence in Atlas

Use C07 and C08 unchanged. Run C07 immediately after asking about the preference. It shows only the last eight events in the most recent thread. In the rehearsal, the team ran it three turns later, by which time the memory citation had fallen outside that window. The `order_tool` step and `TOOL` role were still visible.

Customer 1 already has data in Atlas, so C08 counts start above zero, unlike the clean lab copy. After the rehearsal, the query returned one `return_preference` preference and four summaries.
