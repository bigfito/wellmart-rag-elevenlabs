**English** · [Español (México)](Como-Funciona.md)

# How It Works

## Follow a return question

1. **Choose a language.** Use `ES | EN` on the login screen, in the header on narrow screens or in the desktop sidebar. Switching mid-conversation keeps the customer and thread. Past messages stay in their original language.
2. **Find the rule.** Hybrid search combines exact words and meaning. It filters FAQs and policy sections by `metadata.locale` and checks which rules are current. A new English turn uses English sources even if the previous turn was in Spanish.
3. **Check the order if needed.** For a private request without a selected customer, the app asks for identification before searching or calling Claude. Once identified, the application limits the order lookup to that customer.
4. **Draft and check.** Claude Opus 5.5 receives dedicated Spanish or English instructions. The deterministic `RF-08` verifier checks quotations and figures in both languages. See [Safety, Privacy, and Trust](Safety-Privacy-and-Trust.md).
5. **Open the evidence.** Select a sentence in the **Evidence Thread**. The cited passage appears alongside it on desktop or underneath on small screens. A `producto:<SKU>` button opens the supporting product details.

[View the architecture diagram](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/img/arquitectura.png) · [Explore the v2 design guidelines](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/branding/BRANDING.md)

## How the app selects a language

The `ES | EN` selector sends `POST /idioma` with CSRF protection. The `wellmart_lang` cookie stores `es` or `en` for 30 days. Without a valid cookie, the first positive browser preference in `Accept-Language` selects English if it is `en` or `en-*`. Otherwise the app uses Spanish.

`GET /js/i18n/{es|en}.js` supplies browser messages. Each language has 769 UI keys and 50 validation keys. The [traceability matrix](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/matriz-trazabilidad.md) maps the bilingual implementation (`78a47be`) to its tests.

## Where the evidence lives

MongoDB's `wellmart` database has **six collections** and **15 application-defined regular and TTL indexes** (21 including the six `_id_` indexes). The seven Atlas Search and Vector Search indexes are separate.

| Collections | Contents | Search and Vector Search indexes |
|---|---|---|
| `faq` | 174 FAQs (87 ES + 87 EN) | `faq_search_index`, `faq_vector_index` |
| `policy` | 454 sections (227 ES + 227 EN) from 55 policies | `policy_search_index`, `policy_vector_index` |
| `session`, `session_event` | Threads and their events | `session_text_index`, `session_autoembed_index` on `session` |
| `customer_memory` | Approved customer memories | `memory_autoembed_index` |
| `usuario` | Operator accounts | None |

In Community, the two memory vector indexes are named `session_vector_index` and `memory_vector_index`, as shown in the [memory script](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-models/mongodb-model/04-memoria-colecciones-e-indices.js).

Text search uses `lucene.spanish` by default and `lucene.english` through `multi.en`. For semantic search, Atlas generates vectors with `autoEmbed` and `voyage-4`. The local lab uses `voyage-4-nano`.

**PostgreSQL 18.7** keeps orders and catalog data. The `pais`, `categoria` and `producto` tables have `*_en` columns. Four of the six read-only views expose 11 English columns in total. The [snapshot](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.md) passed 56/56 integrity checks.

[Next · Watch the Demos →](Watch-the-Demos.md)
