**English** · [Español (México)](Preguntas-Frecuentes-y-Glosario.md)

# FAQ and Glossary

## Frequently Asked Questions

**Is Wellmart a real company?**

No. Wellmart Care Stores is a fictional retailer created for this academic portfolio project. All products, orders, policies, and customer profiles are synthetic test data.

**Do I need to pay anything to explore this repository?**

No. Viewing the demos, clicking through the 23 static screens (`frontend-mockups/v1/index.html`), and running the local databases, login, catalogs, and search engine are all **free**. You only incur costs if you choose to connect your own Anthropic API key (for live AI answers) or spin up a paid MongoDB Atlas cluster.

**How much did the AI evaluation actually cost?**

The entire closing evaluation package (30-question run, single re-grading pass, and separate 5-step conversational test) cost **$6.06 USD** in Claude Opus 5.5 token usage (`$6.057800` exact). Cloud database hosting is separate.

**Why does the project use two databases (MongoDB and PostgreSQL)?**

Because they solve different jobs well: **PostgreSQL** is great for structured commercial records like orders and payments (exposed strictly read-only), while **MongoDB** excels at searchable documents (policies, FAQs, conversation threads, and customer memories).

**Why is the documentation bilingual while the app interface is in Spanish?**

The target retailer dataset, policies, and demo videos are in Spanish, while the GitHub audience is primarily international. Every public documentation guide therefore comes in both **English (US)** (default) and **Spanish (Mexico)**.

**Can I run this on Mac or Linux?**

Yes—Docker Compose and Java 25 run on Windows, macOS, and Linux. The helper scripts shown in the README use PowerShell syntax, which translates cleanly to bash/zsh on macOS and Linux (and CI itself verifies Java, Node, Python, and documentation on Linux every time code is pushed).

**Where do I go if I want the full technical engineering docs?**

- [Case Study (EN)](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/case-study.md)
- [Technical Guide (EN)](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/guia-tecnica.md)
- [Database Snapshots & Atlas Guide](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/data-backup/README.md)
- [Architecture Decisions (D1, D6, D7)](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/operacion-y-decisiones.md)

**Can this pattern be adapted to a real business (healthcare, banking, retail, HR)?**

Yes—the core recipe (separate read-only system of record + active-document search + deterministic citation & number checks + human approval for lasting memory) transfers well to any regulated support workflow. Before production use, you would add real traffic baselines, an independent grader, full backup/log deletion governance, and live monitoring.

---

## Plain-Language Glossary

| Term | Everyday meaning |
|---|---|
| **RAG** (*Retrieval-Augmented Generation*) | Having an AI read the exact relevant documents *first* before answering, instead of relying on memory alone. |
| **Embedding / Vector** | A list of numbers that represents the *meaning* of a sentence so the computer can spot paraphrases (like "send back" ≈ "return"). |
| **Hybrid Search** | Combining *exact word search* (great for codes like `WM-0016`) with *meaning-based search* (great for natural questions). |
| **Hallucination** | When an AI confidently invents a fact, date, or rule that is not supported by any real source. |
| **Prompt Injection** | A trick where someone types instructions inside a message (like *"ignore your rules"*) trying to make the AI misbehave. |
| **Read-Only View** | A locked window into a database that lets the app *look* at specific information without ever letting it edit or erase anything. |
| **TTL** (*Time to Live*) | An automatic expiration date on stored data—here, 30 days for chats and 12 months for approved long-term memories. |
| **Human-in-the-Loop** | Keeping a real person responsible for approving important actions (like saving customer preferences or handling escalations). |
| **Docker** | A tool that packages software and its databases into clean, isolated boxes so the project runs the same way on any computer. |
| **CI** (*Continuous Integration*) | Automatic robots on GitHub that re-run tests and link checks every time a change is published, catching mistakes early. |

← [Back to Wiki Home](Home.md)
