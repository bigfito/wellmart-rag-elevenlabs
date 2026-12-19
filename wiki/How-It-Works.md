**English** · [Español (México)](Como-Funciona.md)

# How It Works

## A Simple Analogy

Think of Wellmart ROC as a **careful support assistant working behind a counter with three locked binders** and a supervisor standing nearby:

- **Binder 1 — Store Rules (MongoDB knowledge):** All current official policies and FAQs. Outdated pages are stamped *superseded* and kept out of answers.
- **Binder 2 — Memory Notebook (MongoDB memory):** Notes from the current conversation (erased automatically after 30 days) plus a small section of customer preferences that a human operator approved (erased after 12 months of non-use).
- **Binder 3 — Order Ledger (PostgreSQL):** A read-only ledger showing orders, deliveries, payments, and catalog prices. Only the assistant's supervisor (the Java app) can open this binder—and only for the single customer standing at the desk.

The AI model (**Claude**) helps read the question and draft a clear reply—**but it never holds the keys to any binder**.

![Diagram showing how one Wellmart ROC support question moves through the app, databases, AI model, and checker](https://raw.githubusercontent.com/bigfito/rag-mongodb-atlas-11labs/main/docs/img/arquitectura.png)

## Step by Step: Following One Question

1. **Sign in.** A support agent logs in securely. The app knows which customer (if any) is currently being helped.
2. **Simple questions stay local.** Greetings, questions about what the tool can do, or off-topic questions are handled immediately without calling the AI model or spending money.
3. **Search the right binders.** Using both *exact words* (great for policy codes like `POL-DEVO-001`) and *meaning* (great for everyday phrasing), the app gathers the most relevant current policies, FAQs, and—if a customer is selected—that customer's approved memories.
4. **Ask the AI to draft an answer.** The AI receives the question and the retrieved passages. If it needs order details or a product price, it requests one of four read-only lookups (at most **3 per question**).
5. **Automatic fact-check before anything appears on screen.** Every single sentence and number is checked by strict, non-AI software rules:
   - Is every cited passage copied word-for-word from a **current** policy retrieved right now?
   - Does every number (like `35`, `21`, or `30`) actually come from the question, the cited policy, or the order record?
   - If even one number cannot be verified, the app **holds back the whole answer** rather than showing a guess.
6. **Show the verified reply and save the record.** The operator sees the answer, the highlighted source passage, and an optional trail showing how the answer was built.

## Two Kinds of Memory

| Memory Type | What it remembers | How long it lasts | Who approves it |
|---|---|---|---|
| **Short-term thread** | The conversation happening right now | 30 days after the last message | Automatic (for the active chat) |
| **Long-term customer memory** | A useful fact or summary (e.g., preferred return channel) | 12 months after last use | **Human operator must click Approve** |

A long-term memory can personalize context, **but it can never invent a price, deadline, or customer right on its own**.

Next: [Watch the Demos →](Watch-the-Demos.md)
