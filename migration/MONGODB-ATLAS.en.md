# MongoDB Atlas for Multimodal Semantic and Vector Search

[Español (México)](MONGODB-ATLAS.md) · **English (US)**

## Executive Summary

MongoDB Atlas can serve as a vector database through **MongoDB Vector Search**. You can store application documents and their embeddings in the same document model, create vector indexes, retrieve semantic neighbors, and combine vector search with full-text search and metadata filters.

Atlas also offers **Automated Embedding**. When you index text fields with `autoEmbed`, a Voyage AI model generates embeddings at index time and embeds query text at search time. The documentation reviewed here describes this feature for the `text` modality with Voyage AI models. For images, audio, or video, do not assume that `autoEmbed` processes these inputs directly. The general approach is to generate multimodal embeddings with a compatible model and store the vectors in Atlas using a `vector` index.

The documentation lists `cosine`, `euclidean`, and `dotProduct` as the metrics for the current vector index. Choose a metric that matches the model that generates the vectors. Atlas handles storage, indexing, filtering, and retrieval. The embedding model supplies the semantic representation for each modality.

## 1. Atlas as a Vector Database

MongoDB Vector Search stores vectors alongside operational data in BSON collections. An application can keep the original content, metadata, media references, and embeddings in a single document. A vector index lets you find the items closest to a query vector.

Useful capabilities for applications include the following:

- Semantic search based on the similarity of content represented by embeddings.
- Filtering results by document fields such as category, language, permissions, date, or media type.
- Hybrid search that combines results from `$vectorSearch` and `$search` (full-text search) using `$rankFusion` or `$scoreFusion` to fuse the rankings or scores.
- A single platform for application documents and vector retrieval, reducing the need to synchronize an operational database with a separate vector store.

Vector search requires a `vectorSearch` index. In a conventional index definition, the vector field specifies its path, dimension count, and similarity metric. Both the stored vector and the query vector must have the number of dimensions the index and model expect.

## 2. Semantic and Vector Search

Vector search compares the numerical representation of a query with stored representations. It can retrieve items related by meaning even when the wording differs. When an application manages embeddings itself, it obtains the query embedding and passes it as `queryVector` to `$vectorSearch`.

For Automated Embedding, the Atlas documentation describes a text query mode (`query.text`). Atlas generates a query embedding for the field configured with `autoEmbed`. Use `queryVector` mode for precomputed embeddings. Never combine the two modes in a single query.

Hybrid search is useful when you need both types of matching:

- Semantic matching accommodates paraphrases and different vocabulary.
- Lexical matching prioritizes exact words, proper names, codes, or terms.

Score fusion combines the two candidate lists. Where appropriate, `$rerank` can reorder a smaller set of results. Before deploying to production, evaluate retrieval quality with representative queries and tune the weights, filters, and candidate pool size.

## 3. Automated Embeddings and Modalities

### Automated Embedding as Documented

Atlas describes `autoEmbed` as a managed way to enable semantic search on **text** fields. The service generates embeddings for indexed content and text queries and keeps representations in sync as data changes. The official examples reviewed here use Voyage AI models such as `voyage-4` and explicitly set `modality: "text"`.

This simplifies integration for text search because the application no longer has to generate and maintain each vector manually for this workflow. Choose an available model compatible with your Atlas configuration and check requirements, regional availability, and current costs before deployment.

### Multimodal Search

Multimodal search requires embeddings that can be compared across modalities. For example, a shared-space model could represent an image and a text query in the same vector space, allowing a text query to find images by content. The model must explicitly support the intended modalities and task.

The `autoEmbed` configuration shown in the Atlas documentation reviewed here specifies `modality: "text"`. Do not assume that Automated Embedding can ingest images, audio, and video and automatically generate embeddings for them on its own. A common architecture for these modalities uses the following steps:

1. Process the file or its segments with an external multimodal model or a compatible embedding service.
2. Store the resulting vector in a document field alongside the media URI or identifier and metadata.
3. Create a `vectorSearch` index of type `vector` with the appropriate dimensions and metric.
4. Generate the query vector using the same model and vector space, then run `$vectorSearch`.

Long video or audio files may need to be split into clips, frames, or time segments with their timestamps preserved. The exact strategy depends on the model and how you want to retrieve content.

## 4. Similarity Metrics

The current Vector Search index documentation lists these options:

| Metric | What it compares | When to consider it |
| --- | --- | --- |
| `cosine` | The angle between vectors. Magnitude does not scale the similarity score. | A common choice for semantic embeddings when direction matters. Zero-magnitude vectors are unsupported. |
| `euclidean` | The geometric distance between vector endpoints. | When absolute distance is meaningful in the model’s vector space and the model recommends this metric. |
| `dotProduct` | The dot product takes both direction and magnitude into account. | When the model was trained for dot product ranking or recommends it. With normalized vectors, it behaves much like cosine similarity. |

Base the choice of metric on the embedding model’s recommendation and validate it with evaluation data. In particular, avoid treating vectors generated by different models or in different spaces as directly comparable.

## 5. Why Choose Atlas for Multimodal Semantic and Vector Search?

Atlas is an attractive option when a project already uses MongoDB or needs to store diverse content in documents:

1. **Data and vectors together.** The document, its metadata, and its vector reside in the same collection. This makes it easier to associate retrieved results with the content the application needs to display.
2. **Contextual retrieval.** Vector search works with metadata filters such as permissions, tenant, language, date, or media type to narrow semantic results.
3. **Hybrid search.** You can balance semantic relevance with exact text matching, which matters for queries containing names, identifiers, or precise terms.
4. **Simpler text search setup.** By generating text embeddings at index time and query time, Automated Embedding can reduce the infrastructure and code needed to get started with semantic text search.
5. **Multimodal flexibility.** The documented `autoEmbed` configuration does not establish native support for automatic multimodal embedding generation. Atlas can store and search multimodal embeddings generated by compatible models. The application can keep media vectors and their metadata together.
6. **Fewer components to operate.** If MongoDB is already the primary database, Vector Search can eliminate the need to maintain and synchronize a separate vector store. If the project already uses a specialized vector platform or requires fully managed multimodal processing, compare that architecture and its cost before deciding.

In short, Atlas is a good fit when integrating application data, filters, semantic search, and text search within MongoDB is a priority. For multimodal use cases, it works especially well when the team can manage or integrate the model that generates embeddings for each media type and can maintain a single consistent vector space for queries and documents.

## 6. Limitations and Design Decisions

- **Automated Embedding does not imply automatic multimodal support.** The guide reviewed here configures `autoEmbed` for text. Verify which modalities the specific model supports before designing around managed embedding generation.
- **Model selection still matters in Atlas.** Semantic quality, languages, modalities, dimensions, and compatibility between queries and documents depend on the embedding model.
- **Sizing and cost.** Before going into production, use the latest documentation and cost calculator to review cluster requirements, service limits, index size, vector volume, and model or service costs.
- **Measurable quality.** Evaluate Recall@k, nDCG, or another suitable metric on a representative set that includes exact queries, paraphrases, authorization filters, and each modality in use.
- **Access control through filters.** When permissions vary across users, tenants, or documents, apply access filters in the vector query. Instructions in the generative application alone are insufficient.

## Official Sources Consulted Through Context7

MongoDB Atlas and MongoDB documentation, accessed December 12, 2026. Feature and model availability, regional coverage, and requirements may change.

- [MongoDB Vector Search](https://www.mongodb.com/docs/vector-search/) — overview, semantic search, filters, and hybrid search.
- [Automated Embedding](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/) — managed embedding generation.
- [Hybrid Search: Vector Search with Full-Text Search](https://www.mongodb.com/docs/vector-search/hybrid-search/vector-search-with-full-text-search/) — `autoEmbed`, `$vectorSearch`, text search, and result fusion.
- [Vector Search Indexes](https://www.mongodb.com/docs/vector-search/indexes/vector-search-type/) — vector index definition and field configuration.
- [Vector Search Query](https://www.mongodb.com/docs/vector-search/query/aggregation-stages/vector-search-stage/) — `$vectorSearch` queries.
- [knnVector field type](https://www.mongodb.com/docs/atlas/atlas-search/field-types/knn-vector/) — definitions of the cosine, Euclidean, and dot product metrics in Atlas Search.

> Note: The `knnVector` page covers the Atlas Search field schema. For new Vector Search implementations, review the current vector index type and check its guide to confirm which metric the selected model and configuration support.
