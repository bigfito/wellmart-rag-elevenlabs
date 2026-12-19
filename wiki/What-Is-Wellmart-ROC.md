**English** · [Español (México)](Que-Es-Wellmart-ROC.md)

# What Is Wellmart ROC?

Imagine a customer walks up to a support desk and asks:

> *"I bought a product online **35 days ago**, and it arrived **21 days ago**. Can I still return it?"*

A basic chatbot often spots the first number (35), compares it with the "30-day return window," and wrongly says **no**.

**The right answer is yes**—provided the item meets return conditions—because Wellmart's current policy counts the 30 calendar days from the **delivery date**, not the purchase date. Even then, saying yes does not automatically promise a refund: packaging, product condition, and exclusions still apply.

Wellmart ROC was built to help a human support agent get that exact distinction right every time—fast, consistently, and with proof.

## What Wellmart ROC Does

- **Finds the current rule.** Searches 87 frequently asked questions and 227 sections across 55 store policies, ignoring outdated versions when answering.
- **Checks the right customer's order.** Reads orders, deliveries, payments, returns, and catalog prices—but only for the customer currently selected by the staff member.
- **Shows its proof.** Places the exact quoted passage next to every policy claim so the employee can double-check in seconds.
- **Remembers responsibly.** Keeps the current chat context for 30 days and only saves long-term customer preferences when a human operator clicks **Approve**.
- **Knows when to stop.** Refuses prohibited actions (like modifying an order or revealing someone else's order) and flags situations that require a human specialist (like unrecognized card charges).

## What Wellmart ROC Does NOT Do

- It is **not** a public customer storefront. It is a tool for support staff.
- It **cannot** modify, cancel, or refund an order. It is strictly read-only.
- It **cannot** guarantee a refund without human judgment on the item's physical condition.
- It is **not** a live retail deployment. Wellmart Care Stores is fictional, and every customer and order is synthetic.

## Three Design Choices by Adolfo Orozco

To keep the assistant reliable, Adolfo made three intentional decisions:

1. **Keep orders in a separate, read-only database (PostgreSQL).** Instead of copying orders into the AI's document library, orders stay in their own vault. The AI can *ask* for an order; the application controls *which* order is returned and hides private contact fields (email, phone, address).
2. **Use one clear, predictable workflow (Spring AI in Java).** Instead of building a complex web of multiple autonomous AI agents, every question follows one orderly, inspectable sequence.
3. **Store policies and memory together in a searchable document hub (MongoDB Atlas).** Policies, FAQs, short-term chats, and approved customer memories live side by side with both exact keyword search and meaning-based search.

Next: [How It Works →](How-It-Works.md)
