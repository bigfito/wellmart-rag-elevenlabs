**English** · [Español (México)](Preguntas-Frecuentes-y-Glosario.md)

# FAQ and Glossary

## Frequently asked questions

**Is this a real store?**

Wellmart Care Stores is fictional. Customers, products, orders and policies are synthetic. The 23 v2 views are integrated into the app. Voice remains a design concept.

**Can I change languages halfway through a conversation?**

Yes. Choose `ES | EN` at sign-in, in the header or in the sidebar. The `wellmart_lang` cookie remembers your choice for 30 days. Earlier messages keep their language. The customer stays selected and the next turn uses sources in the new language.

**Why are there 174 FAQs if I see 87 per language?**

The same 87 FAQs are available in Spanish and English. The 55 policies likewise have 227 sections per language, or 454 sections altogether. The copilot filters by language and validity.

**What costs money?**

The mockups, local sign-in, catalog, orders and local search need no paid AI calls. Atlas hosting and live Claude usage can incur charges. The [browser guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.md) explains how to isolate the provider in `--sin-llm` mode.

**What does 30/30 mean?**

It is the historical `v1.3.0` score for `RF-41`, including 9/9 critical cases. The run, reassessment and separate conversation cost USD 6.057800 in model usage. For current `main` coverage (249 or 269 browser cases), see [Results and Evidence](Results-and-Evidence.md).

**Why two databases?**

PostgreSQL exposes commercial records through read-only views. MongoDB stores searchable sources, operator accounts, conversation history and approved memories. See the [technical guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.md).

## Glossary

| Term | Meaning in Wellmart |
|---|---|
| RAG | Retrieve relevant evidence before asking the model to draft an answer. |
| Evidence Thread | An interactive link from a statement to its supporting passage or record. |
| Embedding | A numeric representation that helps match similar phrases such as “send back” and “return.” |
| Hybrid search | A ranking that combines matches by wording and meaning. |
| Hallucination | A claim the model invents without evidence. |
| Prompt injection | An attempt to override instructions through a message. |
| Read-only view | A limited set of database fields the copilot can inspect but cannot edit. |
| TTL | A time limit after which stored data expires. |
| Human approval | An operator decides whether to save a proposed memory. |
| Docker Compose | A tool that starts the application and its supporting services together. |
| CI | Automated checks that run when code changes. |
| E2E | An end-to-end test that follows a user's actions in a real browser. |

← [Back to the wiki home](Home.md)
