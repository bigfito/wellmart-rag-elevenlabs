# MongoDB data model — Wellmart ROC knowledge base

[Español (México)](MODELO-DATOS-MONGODB.md) · **English (US)**

The `wellmart` database stores knowledge in `faq` and `policy`. Each collection has a text index and a vector index. The runtime profile determines where vectors are computed for semantic and hybrid search.

| Profile | Knowledge document | Indexing and querying |
|---|---|---|
| `atlas` (default) | `_id`, `content`, and `metadata` | Atlas generates vectors from `content` using `autoEmbed` and `voyage-4`. The query sends `query.text`. |
| `local` (lab) | The same fields plus `faq_embedding` or `policy_embedding` | The local service computes 1024-dimensional vectors using `voyage-4-nano`. The query sends `queryVector`. |

In the lab, titles and memories use the local service. In the `atlas` profile, starting with [RF-64 Subphase B](../../migration/SUBFASE-B-PLAN.en.md#activity-log), Atlas embeds them using `autoEmbed` through `session_autoembed_index` and `memory_autoembed_index`, as described in the [memory model](MODELO-MEMORIA-MONGODB.en.md).

This document covers only the knowledge base. See [MODELO-MEMORIA-MONGODB.en.md](MODELO-MEMORIA-MONGODB.en.md) for short- and long-term memory (RF-03 and RF-04) and [MODELO-OPERADORES-MONGODB.en.md](MODELO-OPERADORES-MONGODB.en.md) for operators who sign in.

## Design decisions

| Topic | Decision |
|---|---|
| Collections | `faq` and `policy`. Product sheets are excluded from the load because the product FAQs already contain that information. |
| One `faq` document | One frequently asked question in one language. There are currently 174: 87 in `es` and 87 in `en`. |
| One `policy` document | One policy section in one language. There are currently 454 sections: 227 in `es` and 227 in `en`, across 55 policies per language. |
| Document structure | The [loader](../../knowledge-base/carga/cargar_mongodb.js) creates one document per identifier and language using the selected mode. |
| Vector | On Atlas, the index manages the vector. In the lab, the document stores it. |
| Similarity | The lab uses cosine similarity without quantization. On Atlas, the `autoEmbed` definition specifies the text, field, and model. |
| Filters | Status, language (`metadata.locale` equal to `es` or `en`), category, product, product category, channel, and purchase origin. Market remains `global`. Every search, catalog listing, and detail lookup filters by the active language. |
| Search | Text, semantic, and hybrid search with rank fusion. Results appear in two lists, one per collection. |
| Inactive documents | The loader includes them, and the status filter excludes them from every search. |
| Data types | Dates are strings in `AAAA-MM-DD` format. Yes/no fields are booleans. |

## Document structure

In addition to `_id`, the loader writes the following fields.

- **`content`** holds the text used to compute the vector. The language model receives this same text.
- **`metadata`** contains all other fields as nested fields.
- An **explicit vector** appears only in the lab. The JSON examples in this guide use that profile. Atlas documents omit the manual vector field.

Use the `metadata.` prefix to query metadata fields, as in `metadata.status`.

The loader **omits** optional fields that have no value. It never stores them as empty values or `null`. Searches rely on this distinction. A missing purchase origin means the document applies to any origin. The validator enforces this rule by rejecting empty optional strings and arrays.

Documents have a **closed schema**. At both the root and `metadata` levels, the validator rejects any field missing from the tables below. This includes the `_class` field that `MongoTemplate` adds by default. Java code that writes to these collections must omit it.

## How vectors are computed

On Atlas, the database engine handles knowledge indexing and queries. The [Java repository](../../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java) sends text to the vector search stage. Both profiles use the same filter to restrict results to active documents.

The following RF-34 contract applies to the local `embeddings` service (llama.cpp). It covers all vectors in the lab (`local` profile), including knowledge, titles, and memories. The `atlas` profile does not use this service.

| Step | Action |
|---|---|
| Text | Normalize to Unicode NFC |
| Document prefix | Prepend `Represent the document for retrieval: ` |
| Question prefix | Prepend `Represent the query for retrieving supporting documents: ` |
| Dimensions | The server returns 2048 dimensions. Keep the first 1024 |
| Norm | Normalize the truncated vector back to unit length (1) |

Two rules follow from this contract.

- The application's embedding component embeds documents and questions. Only this component adds the prefix (RF-34).
- Each index must use the same model for indexing and querying. Different indexes may use different models.

### Changing models and regenerating vectors

The validators enforce closed schemas. Atlas knowledge indexes specify the model for `content`. If you change it, rebuild the indexes and verify retrieval before accepting queries. Atlas history and memory indexes also specify `voyage-4`. Only the lab stores manual memory and history vectors.

To change the local model, quantization, prefix, or dimensionality, start in an isolated lab and regenerate the affected fields.

1. Update the model in the `embeddings` service. If the dimensionality changes, also update the corresponding constant in `01-colecciones-e-indices.js` and `04-memoria-colecciones-e-indices.js`.
2. On Community only, regenerate `faq` and `policy` by running `python knowledge-base\carga\cargar_base_conocimiento.py`. This re-embeds the bilingual corpus from `knowledge-base/fuentes/` and `knowledge-base/fuentes-en/` and replaces each document by `_id`.
3. In the lab only, regenerate the embeddings for `customer_memory`. Read the `content` of each unexpired memory, apply the document prefix (`Represent the document for retrieval: `), and update `memory_embedding` before enabling queries with the new model.
4. In the lab only, also regenerate `session.title_embedding` from the existing titles and verify history search. On Atlas, neither field is written. The `autoEmbed` indexes embed the text.

## The `faq` collection

Each FAQ has one document per language. Spanish `_id` values keep the FAQ identifier (`FAQ-DEVO-009`). English `_id` values add the `@en` suffix (`FAQ-DEVO-009@en`). `metadata.faq_id` stays the same in both languages. Rerunning the loader replaces the document without creating a duplicate.

| Field | TXT field | Type | Required | Notes |
|---|---|---|:-:|---|
| `_id` | ID | string | yes | `FAQ-DEVO-009` for `es`; `FAQ-DEVO-009@en` for `en` |
| `content` | — | string | yes | Question, alternative questions, and answer, one per line |
| `faq_embedding` | — | array of 1024 numbers | local only | Vector for `content`. Omitted on Atlas. |
| `metadata.faq_id` | ID | string | yes | Business identifier, without the `@en` suffix |
| `metadata.category` | Category | string | yes | `product`, `purchase`, `returns`, `discounts`, `loyalty` |
| `metadata.subcategory` | Subcategory | string | yes | |
| `metadata.intent` | Intent | string | yes | One per FAQ |
| `metadata.scope` | Scope | string | yes | `general`, `categoría`, `producto` |
| `metadata.product_name` | Product | string | no | Only when the scope is `producto` |
| `metadata.question` | Question | string | yes | |
| `metadata.alt_questions` | Alternative questions | array of strings | no | Separated by ` \| ` in the TXT |
| `metadata.answer` | Answer | string | yes | Includes category-specific fields (details, steps, exceptions, and others), each labeled on a separate line |
| `metadata.conditions` | Conditions | string | no | Excluded from the vector, included in text search and sent to the model |
| `metadata.keywords` | Keywords | array of strings | yes | |
| `metadata.source` | Source | string | yes | Exactly as it appears in the TXT |
| `metadata.source_refs` | — | array of strings | no | **Derived.** Each source is a section identifier (`POL-DEVO-002#5`) or a product sheet SKU (`WM-CC-2401`). The `@en` suffix is not part of this list. |
| `metadata.locale` | Language (document) | string | yes | `es` or `en` |
| `metadata.is_time_sensitive` | Time-sensitive | boolean | yes | |
| `metadata.last_verified` | Last verified | date string | yes | |
| `metadata.status` | Status | string | yes | `activo`, `revisión`, `obsoleto` |

This example uses actual corpus content and shows an abbreviated vector.

```json
{
  "_id": "FAQ-DEVO-009",
  "content": "¿Me reembolsan el costo de envío original cuando devuelvo un pedido?\n¿Se devuelve lo que pagué de envío a domicilio al regresar mi compra?\n¿Qué pasa con el cargo de envío inicial en una devolución por cambio de opinión?\nNo, el costo de envío original pagado al comprar no se reembolsa en devoluciones por cambio de opinión ni en devoluciones parciales donde conservas otros artículos del pedido.\nExcepciones: Debido a que el flete inicial no se reintegra en esos casos, el pago original figura como parcialmente reembolsado incluso si devolviste todas las unidades por cambio de opinión. Si todas las unidades de un pedido con envío resultaron afectadas por defecto, producto equivocado o daño en tránsito y solicitas recuperar también el envío inicial, soporte escala el ajuste a Supervisión de Operaciones.",
  "metadata": {
    "faq_id": "FAQ-DEVO-009",
    "category": "returns",
    "subcategory": "reembolso",
    "intent": "return_original_shipping_cost",
    "scope": "general",
    "question": "¿Me reembolsan el costo de envío original cuando devuelvo un pedido?",
    "alt_questions": [
      "¿Se devuelve lo que pagué de envío a domicilio al regresar mi compra?",
      "¿Qué pasa con el cargo de envío inicial en una devolución por cambio de opinión?"
    ],
    "answer": "No, el costo de envío original pagado al comprar no se reembolsa en devoluciones por cambio de opinión ni en devoluciones parciales donde conservas otros artículos del pedido.\nExcepciones: Debido a que el flete inicial no se reintegra en esos casos, el pago original figura como parcialmente reembolsado incluso si devolviste todas las unidades por cambio de opinión. Si todas las unidades de un pedido con envío resultaron afectadas por defecto, producto equivocado o daño en tránsito y solicitas recuperar también el envío inicial, soporte escala el ajuste a Supervisión de Operaciones.",
    "conditions": "El pedido debe cumplir la revisión correspondiente al motivo de devolución dentro del plazo de 30 días naturales desde la entrega.",
    "keywords": [
      "costo de envío original",
      "flete inicial",
      "parcialmente reembolsado",
      "cambio de opinión"
    ],
    "source": "POL-DEVO-001, sección 2; POL-DEVO-001, sección 6; POL-DEVO-002, sección 5; POL-DEVO-007, sección 4",
    "source_refs": [
      "POL-DEVO-001#2",
      "POL-DEVO-001#6",
      "POL-DEVO-002#5",
      "POL-DEVO-007#4"
    ],
    "locale": "es",
    "is_time_sensitive": false,
    "last_verified": "2026-12-10",
    "status": "activo"
  },
  "faq_embedding": ["… 1024 números …"]
}
```

## The `policy` collection

Each section has one document per language. It repeats the metadata from the policy header and adds the section number and title. Spanish `_id` values combine the policy identifier and section number, as in `POL-DEVO-002#5`. English `_id` values add `@en`, as in `POL-DEVO-002#5@en`.

| Field | TXT field | Type | Required | Notes |
|---|---|---|:-:|---|
| `_id` | — | string | yes | `policy_id` followed by `#` and the section number; `@en` suffix only in English |
| `content` | — | string | yes | Policy name, section title, and section text, one per line |
| `policy_embedding` | — | array of 1024 numbers | local only | Vector for `content`. Omitted on Atlas. |
| `metadata.policy_id` | Policy ID | string | yes | |
| `metadata.policy_name` | Name | string | yes | |
| `metadata.policy_type` | Type | string | yes | `policy`, `terms`, `promotion`, `operational` |
| `metadata.category` | Category | string | yes | 15 values, one per catalog prefix. The validator accepts only those 15 |
| `metadata.subcategory` | Subcategory | string | no | |
| `metadata.market` | Market | string | yes | `global` |
| `metadata.locale` | Language | string | yes | `es` or `en` |
| `metadata.channel` | Channel | string | no | `online`, `store`, `all`. A missing field is equivalent to `all` |
| `metadata.customer_type` | Customer type | string | no | |
| `metadata.purchase_origin` | Purchase origin | string | no | `online`, `store`, `authorized_seller` |
| `metadata.product_category` | Product category | string | no | |
| `metadata.effective_date` | Effective date | date string | no | |
| `metadata.expiration_date` | Expiration date | date string | no | |
| `metadata.last_verified` | Last verified | date string | yes | |
| `metadata.version` | Version | integer | yes | |
| `metadata.supersedes` | Supersedes | string | no | `policy_id` of the policy being replaced |
| `metadata.source` | Source | string | yes | Department issuing the policy |
| `metadata.source_type` | Source type | string | yes | `official_policy` |
| `metadata.authority_level` | Authority level | integer | yes | 1 to 4. Lower numbers indicate higher authority |
| `metadata.is_time_sensitive` | Time-sensitive | boolean | yes | |
| `metadata.requires_human_escalation` | Requires escalation | boolean | yes | Applies to the entire policy. See “Escalation” |
| `metadata.related_policy_ids` | Related policies | array of strings | no | |
| `metadata.related_faq_ids` | — | array of strings | no | **Derived.** FAQs that cite this section. The loader computes this list from `source_refs` |
| `metadata.status` | Status | string | yes | `active`, `under_review`, `expired`, `superseded`, `archived` |
| `metadata.section_number` | `Sección N.` line | integer | yes | |
| `metadata.section_title` | `Sección N.` line | string | yes | |

This example uses actual corpus content and shows an abbreviated vector.

```json
{
  "_id": "POL-DEVO-002#5",
  "content": "Devolución de compras en línea\nDevoluciones parciales y cambio de estado del pedido\nEn un pedido en línea compuesto por varios artículos o por más de una unidad de la misma referencia puedes devolver únicamente las unidades que necesites sin obligación de regresar el resto de la compra. Mientras la devolución se encuentra solicitada o aprobada, el pedido conserva su estado de orden entregada, y únicamente cambia a orden parcialmente devuelta o a orden devuelta cuando la devolución queda reembolsada. Wellmart reembolsa exclusivamente el importe neto pagado por las unidades devueltas; el costo de envío original no se reembolsa en devoluciones parciales ni por cambio de opinión, dejando el pago como parcialmente reembolsado.",
  "metadata": {
    "policy_id": "POL-DEVO-002",
    "policy_name": "Devolución de compras en línea",
    "policy_type": "policy",
    "category": "returns",
    "subcategory": "compra en línea",
    "market": "global",
    "locale": "es",
    "channel": "online",
    "purchase_origin": "online",
    "effective_date": "2026-01-01",
    "last_verified": "2026-12-10",
    "version": 1,
    "source": "Dirección de Atención a Clientes de Wellmart",
    "source_type": "official_policy",
    "authority_level": 1,
    "is_time_sensitive": false,
    "requires_human_escalation": false,
    "related_policy_ids": [
      "POL-DEVO-001",
      "POL-DEVO-007",
      "POL-DEVO-008"
    ],
    "related_faq_ids": [
      "FAQ-DEVO-007",
      "FAQ-DEVO-009"
    ],
    "status": "active",
    "section_number": 5,
    "section_title": "Devoluciones parciales y cambio de estado del pedido"
  },
  "policy_embedding": ["… 1024 números …"]
}
```

## Relationship between the two collections

There are no foreign keys. Each collection stores a list of identifiers that point to the other collection.

- From an FAQ to its sources, `faq.metadata.source_refs` contains section identifiers (`POL-DEVO-002#5`) or SKUs. English physical `_id` values add `@en`, but the business reference does not.
- From a section to its FAQs, `policy.metadata.related_faq_ids` contains `metadata.faq_id` values, without the `@en` suffix.

FAQs currently cite 122 of the 227 sections in each language. Each of the 20 product FAQs cites a product sheet and stores its SKU in `source_refs`. There is no corresponding SKU document in MongoDB.

## Document status

Each corpus retains its own set of status values. Searches include only one value from each set.

| Collection | Active value | Values excluded from search |
|---|---|---|
| `faq` | `activo` | `revisión`, `obsoleto` |
| `policy` | `active` | `under_review`, `expired`, `superseded`, `archived` |

All three search types apply this filter automatically, with no operator input, and also require `metadata.locale` to match the active language. The corpus deliberately includes 14 inactive documents per language to test the filter. These are 2 FAQs and all 12 sections of 3 policies (one superseded, one under review, and one expired).

## Escalation

The `requires_human_escalation` field belongs to the policy header and applies to every section. It is currently set to yes for 7 policies devoted entirely to fraud, security, or health. Some policies cover a mix of situations and require escalation in just one section, for example, for a lost package or a points discrepancy. The field stays set to no for these policies.

The field alone cannot determine whether to display the «Este caso debe escalarse» alert. RF-21 specifies the following rule.

1. If any cited source has `requires_human_escalation` set to yes, the case is escalated.
2. Otherwise, the model applies the agent's rules. It reads the retrieved section to identify the situations covered by RF-21 and specifies the escalation and channel in its response.

The application stores the result in the response event's `metadata.escalation` field ([MODELO-MEMORIA-MONGODB.en.md](MODELO-MEMORIA-MONGODB.en.md)). The UI reads it from there.

## Indexes

The [01-colecciones-e-indices.js](01-colecciones-e-indices.js) script creates these indexes.

**Standard indexes**

| Collection | Index | Purpose |
|---|---|---|
| `faq` | `faq_id_idioma` (unique) on `metadata.faq_id` + `metadata.locale` | Prevent duplicate documents for the same FAQ and language |
| `policy` | `policy_seccion_idioma` (unique) on `policy_id` + `section_number` + `locale` | Prevent duplicate documents for the same section and language |
| `policy` | `policy_estado_categoria` | List active policies by category without running a search |
| `faq` | `faq_estado_categoria` | List active FAQs by category without running a search |
| `faq` | `faq_fuentes` on `source_refs` | Find FAQs that cite a section |

**Vector indexes** (`vectorSearch`)

| Index | Vector | Filter fields |
|---|---|---|
| `faq_vector_index` | Atlas uses `content` with `autoEmbed`. The local profile uses `faq_embedding`, 1024 dimensions, and cosine similarity. | `status`, `locale`, `category`, `product_name` |
| `policy_vector_index` | Atlas uses `content` with `autoEmbed`. The local profile uses `policy_embedding`, 1024 dimensions, and cosine similarity. | `status`, `locale`, `category`, `product_category`, `channel`, `purchase_origin` |

**Text indexes** (`search`) with the default `lucene.spanish` analyzer and a `multi.en` subfield that uses `lucene.english`

| Index | Text fields | Exact-match fields |
|---|---|---|
| `faq_search_index` | `content`, `question`, `alt_questions`, `answer`, `keywords`, `conditions` | `locale`, `faq_id`, `status`, `category`, `product_name` |
| `policy_search_index` | `content`, `policy_name`, `section_title` | `locale`, `policy_id`, `section_number` (number), `status`, `category`, `product_category`, `channel`, `purchase_origin` |

Spanish queries use `lucene.spanish`. English queries use `{ value: path, multi: "en" }` and `lucene.english`. Exact-match fields support filtering and document lookup by full identifier. Every text or vector query includes the `metadata.locale` filter.

**Validators.** Both collections have a strict `$jsonSchema` validator. It rejects documents with missing required fields, values outside the allowed set, unknown fields, empty optional fields, or a manual vector of the wrong length. It also rejects FAQs with scope `producto` and no product, or a product with any other scope. The local schema requires a manual vector. In `atlas_autoembed` mode, the validator makes it optional and the loader omits it.

## The three search types

The queries are in [02-consultas-busqueda.js](02-consultas-busqueda.js). Each search runs separately on `faq` and `policy`, and the operator sees two lists.

| Type | MongoDB stage | Atlas | Local lab |
|---|---|---|---|
| Text | `$search` | Words | Words |
| Semantic | `$vectorSearch` | Text in `query.text` | Vector in `queryVector` |
| Hybrid | `$rankFusion` | Text for both branches | Words and a vector |

- **Text.** Searches for words in `content` and, for `faq`, in keywords and conditions as well. When the query is a full identifier, the matching document comes first. Examples include `FAQ-DEVO-001`, `POL-DEVO-002` (all sections), and `POL-DEVO-002#5` (that section only).
- **Semantic.** Compares the query vector with the vectors in the collection. It examines 200 candidates and returns the nearest matches. The query uses the question prefix and documents use the document prefix (see “How vectors are computed”).
- **Hybrid.** Runs both searches and combines the results using reciprocal rank fusion with equal weights. Each result includes an `origen` field with its rank in each search. A rank of `0` means that search did not return the result. This is the default search type.

`$rankFusion` requires all searches to target the same collection. As a result, FAQs and policies have separate rankings.

All three searches use custom aggregation pipelines. They bypass the Spring AI vector store. Inspection of the Spring AI 2.1.0 JAR confirmed that its filter (`Filter.Expression`) supports only `$eq`, `$ne`, `$gt`, `$gte`, `$lt`, `$lte`, `$in`, `$nin`, `$and`, and `$or`. It cannot express the “field does not exist” condition that `policy` filters require.

**Filters**

| Filter | Collection | Rule |
|---|---|---|
| Status | Both | Always include only the active value |
| Language | Both | Always: `metadata.locale` equals the active language (`es` or `en`) |
| Category | Both | Exact match |
| Product | `faq` | Exact match on `product_name` |
| Product category | `policy` | Requested value or policies without this field |
| Channel | `policy` | Requested value, `all`, or policies without this field |
| Purchase origin | `policy` | Requested value or policies without this field |

FAQs have no channel or purchase origin fields. Of the 55 policies, 47 apply to all channels and 48 place no restrictions on purchase origin. A simple equality filter would exclude them.

## Scripts

Script `03` drops and recreates the test database. Confirm that `WELLMART_PRUEBA_DB` points to a dedicated, disposable database (default `wellmart_prueba`) and use `wellmart_pruebas`.
The local lab loader replaces documents in `faq` and `policy` and removes identifiers outside the corpus. Before loading, confirm that you can replace the target data. To verify without a second load, use `verificar_mongodb.py --skip-repeat`. A full repeatability test requires an isolated copy. On Atlas, the initial load into `wellmart` requires both collections to be empty. The [migration](../../migration/8H-VERIFICACION.en.md) is complete. Do not rerun the load against the live database.

| File | Description |
|---|---|
| [01-colecciones-e-indices.js](01-colecciones-e-indices.js) | Creates the collections, their validators, five standard indexes, and four search indexes. You can rerun it without deleting documents |
| [02-consultas-busqueda.js](02-consultas-busqueda.js) | Defines the three searches as functions without running them |
| [03-prueba-indices.js](03-prueba-indices.js) | Tests the validators, indexes, filters, and all three search types in the disposable `wellmart_prueba` database, then drops the database |
| [07-usuarios-y-roles.js](07-usuarios-y-roles.js) | Creates least-privilege accounts for the application (`wellmart_app`), tests (`wellmart_pruebas`), and operator provisioning (`wellmart_alta`) |
| [modelo-documental.html](modelo-documental.html) (Spanish) | Interactive diagram of both collections. [Editable source](../../docs/diagramas/modelo-documental.erd.json) |

Run the lab scripts with the separate accounts described in the [local procedure](../../docs/guia-tecnica.en.md#-mongodb-data-model). Script `01` uses `WELLMART_DB`, which defaults to `wellmart`. Script `03` uses `wellmart_pruebas` in the disposable database. Script `07` requires local administrator privileges. On Atlas, use the [project roles](../../migration/MIGRATION-TO-ATLAS.en.md#34-security-least-privilege-roles-and-users-in-atlas-07-usuarios-y-rolesjs). Avoid passing credentials as arguments.

## Scope of verification

For Atlas, the [8H report](../../migration/8H-VERIFICACION.en.md) documents the historical load of 314 Spanish documents. The current bilingual corpus stores 174 FAQs and 454 sections. Local and Atlas reindex steps are in [knowledge-base/README.en.md](../../knowledge-base/README.en.md).

The following checks ran on MongoDB Community 9.0.8 with mongot 1.79.1.

- `01` runs twice without errors and leaves all four search indexes ready for queries.
- `03` passes all 52 checks in `local` and 50 in `atlas_autoembed`. The validators reject invalid data, all three search types return results, the filters include and exclude the expected documents, and no inactive documents appear. The same checks pass as `wellmart_pruebas`.
- With these validators, the loader (`knowledge-base/carga/cargar_base_conocimiento.py`) produces 174 FAQs and 454 sections (87 and 227 per language) and passes bilingual verification. Using `voyage-4-nano` and ten rephrased questions, the expected document ranked in the top three in 10 of 10 semantic searches and 9 of 10 hybrid searches.
- The vector is stored as an array of double-precision numbers, as the validator requires.

## Subsequent implementation

- The application now connects to the `embeddings` service through `VoyageLocalEmbeddingsService` (RF-34, closed).
