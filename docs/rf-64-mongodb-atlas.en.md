# RF-64 · Migrate Wellmart ROC data and search to MongoDB Atlas

[Español (México)](rf-64-mongodb-atlas.md) · **English (US)**

**Wave 8 · Mandatory functional requirement · Approved December 14, 2026 · Closed**

[Base document, section 7 (Spanish)](wellmart-mongodb-rag-v1.docx) · [Traceability matrix](matriz-trazabilidad.en.md) · [Migration plan](../migration/MIGRATION-TO-ATLAS.en.md)

## Objective and baseline

Migrate all six collections from MongoDB Community Server to Atlas and run full-text, semantic, and hybrid searches there. Keep PostgreSQL 18 and the application running locally. Wave 8 is independent of RF-63.

The technical baseline is the [local v1.0.2 stabilization release](historico/estabilizacion-v1.0.2/README.en.md). The [RF-41 closeout report with Claude](cierre-rf41.en.md) and the [RF-42 trial](informe-7cd.en.md) remain available as historical evidence from the previous release. Retain that release's corpus, queries, and metrics to repeat the comparison.

## Confirmed target

On December 14, 2026, the team confirmed that the M10 cluster on Google Cloud (`CENTRAL_US`) was dedicated to Wellmart ROC. The `wellmart` database in Atlas has been the operational target since the final cutover. The local database of the same name remains available for comparison and rollback. Tests that delete or recreate data will use only `wellmart_prueba`.

The project owner confirmed that *Storage Scaling* was enabled and *Cluster Tier Scaling* was disabled, and authorized `voyage-4`. The [8C log](../migration/OLA-8-AVANCE.en.md#8c-loading-and-verifying-data-in-atlas) documents how the team loaded 314 documents and tested retrieval. The [8D log](../migration/OLA-8-AVANCE.en.md#8d-roles-and-operational-data) documents how the team validated permissions, isolation, expiration, and deletion using synthetic data. All three accounts were removed after the trial. On December 14, 2026, the owner approved the closure of [8E](../migration/8E-EVALUACION.en.md) and [8F](../migration/8F-REVERSION.en.md) and authorized [preparation for 8G](../migration/8G-PREPARACION.en.md). At the end of the wave, the team removed the temporary user `wellmart_migracion` and its custom role. The team ran the [synchronization procedure](../migration/8G-OPERACION.en.md) and [post-cutover verification](../migration/8H-VERIFICACION.en.md) after receiving authorization. The [read-only plan](../migration/OLA-8-AVANCE.en.md#read-only-plan-for-december-14-2026) projected 52 inserts. The cutover confirmed all 52 inserts, and all 30 cases passed the RF-41 evaluation. The team tested [reading indexes through the connector](../migration/8G-OPERACION.en.md#search-indexes-through-the-connector) in all three modes without granting additional permissions.

**Lab scope (v0.57).** Data backups and custody of backup keys are out of scope. The cutover procedure compares all six collections in memory and keeps the local service available for rollback. If writes occurred in Atlas, reconcile the changes before reactivating the local service.

## Post-cutover configuration

The application selects [`atlas`](../src/main/resources/application-atlas.yml) by default. The lab requires [`local`](../src/main/resources/application-local.yml). [Tests and evaluations](../src/test/resources/config/application.properties) use the lab by default. See the [operations guide](operacion-y-decisiones.en.md#choosing-the-target) before switching targets.

Atlas uses **option B**. In RF-06, the [loader](../knowledge-base/carga/cargar_base_conocimiento.py) sends the contents of `faq` and `policy` to Atlas, which generates vectors for the `content` field using `voyage-4`. In RF-05, the [search repository](../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java) sends the query text to Atlas for vectorization with the same model. During Wave 8, the RF-34 local component still computed vectors for titles and customer memories using `voyage-4-nano` in both profiles. [Subphase B](../migration/SUBFASE-B-PLAN.en.md) moves that work to Atlas. With `wellmart.memoria.modo-vector: atlas-auto-embed`, the `session_autoembed_index` (`metadata.title`) and `memory_autoembed_index` (`content`) indexes use `voyage-4`, and the `atlas` profile stops calling the local `embeddings` service. In the lab, RF-34 computes all vectors. Each index uses the same model for documents and queries.

## Pilot scope

Use fictional data and compare the same workflows in both environments. Before purchasing resources or transferring data, document the region, service tier, supported models, how text is processed, and the estimated cost. Agree on the budget before the pilot and the cutover window before the migration.

| Area | What to verify |
|---|---|
| Knowledge | Test `autoEmbed` on `content` in `faq` and `policy`. Atlas must generate embeddings for both the indexed text and the query and update a document's representation when its content changes. |
| History and memory | Evaluate `session` titles and approved `customer_memory` text separately before enabling automatic embedding generation for those fields. Preserve isolation, expiration, and deletion. Maintain the order and integrity of `session_event` without adding search over chat messages. [Subphase B](../migration/SUBFASE-B-PLAN.en.md#activity-log) measured both fields in B2 and created their `autoEmbed` indexes in B6. |
| Operators and data | Preserve `usuario` permissions, identifiers, relationships, validators, and required indexes. Keep credentials and personal data out of fields used to generate vectors. |
| Application | Keep PostgreSQL for customers and orders. Preserve answer validation, citations, the trace, and failure notifications. The local environment remains available for demos and rollback. |

## Testing search in Atlas

| Mode | Proposed operation | Expected evidence |
|---|---|---|
| Full-text | MongoDB Search with `$search` | Retrieve identifiers, codes, and Spanish words without relying on vectors. |
| Semantic | MongoDB Vector Search with `$vectorSearch` and `query.text` on the field configured with `autoEmbed` | Retrieve the expected source for a paraphrased query. Verify that the application sends text and bypasses the local embedding service for that field. |
| Hybrid | Combine both result sets in Atlas, evaluating `$rankFusion` first | Retain exact and semantic matches, avoid duplicates, and check rankings in each result set. |

Verify that retrieval queries return only authorized documents that are currently valid. Catalog listings still include documents that are no longer valid. During the pilot, change a test passage and verify that the new version appears in search results and the previous version disappears once the index updates.

For fields managed by Atlas, keep automatic embedding generation separate from local generation in RF-34. Validate the model, language, dimensions, and similarity metric. Rebuild the corresponding index if the vector space changes. Avoid mixing incompatible vectors or sending `query.text` and `queryVector` together. Images, audio, and video are out of scope.

## Acceptance criteria

1. **Verify the data.** Compare counts, identifiers, and content against the source. Test access, conversations, orders, memory, and history with two operators and two customers. Verify expiration, deletion, and recovery after a failure. Rehearse rolling back to the local environment while preserving changes made in Atlas.
2. **Measure quality.** Repeat RF-41 under the same conditions. At least 27 of 30 cases must pass, with zero failures in the groups covering escalation, missing information, documents that are no longer valid, and prohibited actions. All citations must come from currently valid sources. Also compare whether the correct source appears in the top three, its rank, and differences across search modes.
3. **Compare timing and costs.** Record per-query latency and index update time. Compare storage, search compute, embedding generation, and data transfer for the same usage volume. Document the cost and operational effort of each alternative.
4. **Verify the migration.** Define when to stop writes, synchronize the final changes, and repeat the checks in Atlas. If any criterion fails, keep the local service running or restore it and correct the problem. The team rehearsed the [8F rollback](../migration/8F-REVERSION.en.md) on an isolated copy, and the [8H cutover](../migration/8H-VERIFICACION.en.md#cutover-results) confirmed all six counts.

## Evaluation references

The supplied material, *MongoDB Atlas para búsqueda semántica y vectorial multimodal*, recommends these MongoDB guides. Before the pilot, confirm that the guides are current and that the selected region supports the features.

[Automated Embedding](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/) · [Hybrid search](https://www.mongodb.com/docs/vector-search/hybrid-search/vector-search-with-full-text-search/) · [Vector indexes](https://www.mongodb.com/docs/vector-search/indexes/vector-search-type/) · [Vector queries](https://www.mongodb.com/docs/vector-search/query/aggregation-stages/vector-search-stage/)
