[Español (México)](Preguntas-Frecuentes-y-Glosario.md) · **English (US)**

# FAQ and Glossary

## Frequently asked questions

**Is this a real store?**

Wellmart Care Stores is fictional. Customers, products, orders and policies are synthetic. The 23 v2 views are integrated into the app. Bilingual voice is implemented: the operator can start an ElevenAgents session or use **Listen**, **Review** and **Read aloud**.

**Can I change languages halfway through a conversation?**

Yes. Choose `ES | EN` at sign-in, in the header or in the sidebar. The `wellmart_lang` cookie remembers your choice for 30 days. Earlier messages keep their language. The customer stays selected and the next turn uses sources in the new language. Voice follows the same language: Spanish uses Sarah and English uses Matilda.

**Why are there 174 FAQs if I see 87 per language?**

The same 87 FAQs are available in Spanish and English. The 55 policies likewise have 227 sections per language, or 454 sections altogether. The copilot filters by language and validity.

**What costs money?**

The mockups, local sign-in, catalog, orders and local search need no paid AI calls. Atlas hosting, live Claude usage and live ElevenLabs voice can incur charges. Offline M9 uses local simulators and 0 credits. The [browser guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.en.md) explains how to isolate the provider in `--sin-llm` mode.

**What does 30/30 mean?**

It is the baseline evaluation score on 30 synthetic questions, including 9/9 critical cases. The run, reassessment and separate conversation cost USD 6.057800 in model usage. For current coverage (257 or 278 browser cases, including M9), see [Results and Evidence](Results-and-Evidence.md).

**Why two databases?**

PostgreSQL exposes commercial records through read-only views. MongoDB stores searchable sources, operator accounts, conversation history and approved memories (on the Atlas cluster configured in `.env` or in the local profile). See the [technical guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.en.md).

**Does voice skip the citation check?**

No. The Custom LLM streams the same verified copilot sentences. `RF-08` still checks citations. A post-call summary becomes only a pending memory proposal until an operator approves it.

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
| ElevenAgents | The hybrid ES/EN voice session that calls Wellmart server tools and the Custom LLM. |
| Scribe v3 Live | Speech-to-text used by **Listen**, with a manual commit before **Review**. |
| sessionToken | An opaque voice-session value. Order lookup uses it instead of a free customer id from the model. |
| Keyterms | Public catalog words sent to Scribe. They contain 0 PII. |

← [Back to the wiki home](Home-EN.md)
