[Español (México)](Home.md) · **English (US)**

# Wellmart ROC · Project guide

**Wellmart ROC** (*Retail Operations Copilot*) helps support staff answer questions like “Can I still return this order?” The operator can open the policy passage, check the delivery date and decide what to tell the customer.

Wellmart Care Stores is fictional. Adolfo Orozco built this academic portfolio project with **synthetic customers, orders and conversations**.

## Choose your path

| I want to… | Start here |
|---|---|
| Understand the return example | [What Is Wellmart ROC?](What-Is-Wellmart-ROC.md) |
| Follow a question from search to citation | [How It Works](How-It-Works.md) |
| Explore v2 screens or watch the historical videos | [Watch the Demos](Watch-the-Demos.md) |
| Check who can see an order or save a preference | [Safety, Privacy, and Trust](Safety-Privacy-and-Trust.md) |
| Compare current tests with the original evaluation | [Results and Evidence](Results-and-Evidence.md) |
| Run the app or the browser tests | [Try It Yourself](Try-It-Yourself.md) |
| Check costs or look up a term | [FAQ and Glossary](FAQ-and-Glossary.md) |

## What you can try today

The app includes **23 operational v2 views** and **bilingual voice**. Switch between Spanish and English during a conversation and open the **Evidence Thread** to check a citation. By default, `/home` shows one agent with **Listen**, **Review** and **Read aloud**. Set `WELLMART_VOZ_AGENTE_CONVERSACIONAL_HABILITADO=true` to enable the optional ElevenAgents hybrid session. The [real-browser suite](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.en.md) covers 257 cases without the model or 278 in full mode, including M9 voice.

The server also writes an **operational audit log without PII** to `wellmart.auditoria` and `target/logs/auditoria-operativa.log`. Each line records the event, the result, and the request correlation, without queries, model answers, or customer personal data.

**Historical benchmark · `v1.3.0`** — `RF-41` passed **30/30** questions, including **9/9** critical cases, with zero outdated citations. Model usage for the evaluation, reassessment and separate conversation cost USD 6.06, excluding hosting.

[Example of a cited return policy](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/guided-demo/img/demo-01-plazo-politica.png) · [Case study](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/case-study.en.md) · [Technical guide](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.en.md)
