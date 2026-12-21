[Español (México)](Que-Es-Wellmart-ROC.md) · **English (US)**

# What Is Wellmart ROC?

> I bought an item online **35 days ago** and received it **21 days ago**. Can I still request a return?

**Yes, the request is still within the window.** Wellmart counts 30 calendar days from delivery. The operator still needs to check the item's condition, packaging and any exclusions before promising a refund.

## What the operator can verify

1. **Which date counts?** Open the cited passage in the Evidence Thread. Each language has 87 FAQs and 227 sections from 55 policies. The copilot uses current sources in the selected language.
2. **When did this order arrive?** Identify the customer and check the delivery record. The app limits private lookups to that customer. Identify a customer before connecting to the agent even for general policy questions.
3. **What if the customer switches to English?** Select `EN`. The conversation and customer stay in place. Earlier messages keep their original wording and new answers use English sources.
4. **Can the turn use voice?** Yes. The operator can start a bilingual ElevenAgents session or dictate with **Listen**, correct the transcript in **Review**, then **Read aloud** a verified answer while the Evidence Thread follows each sentence.

## Who makes the decision?

The v2 workspace is for support staff at a fictional retailer. The copilot can look up a price or payment, but it cannot change an order, cancel it or issue a refund. An operator decides whether to save a preference or escalate an issue such as an unrecognized charge. A post-call voice summary becomes only a pending memory proposal until a person approves it.

## Three design choices

Adolfo Orozco kept commercial records in **PostgreSQL** behind read-only views (D1), used **Spring AI** for one traceable sequence of steps in Java (D6) and chose **MongoDB Atlas** for searchable policies, conversation history and approved memories (D7). Voice reuses that same verified turn: citations still go through `RF-08`, and order lookup still uses the customer bound to the session.

[Read the design decisions](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/operacion-y-decisiones.en.md)

[Next · How It Works →](How-It-Works.md)
