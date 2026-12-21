# FAQ document structure guidelines — Wellmart ROC

[Español (México)](reglas-faqs.md) · **English (US)**

This document defines all the rules for Wellmart's frequently asked questions (FAQs).
Requirements RF-12 through RF-15 in the base document refer to these rules.
The [policy guidelines](reglas-politicas.en.md) describe the policies that FAQs cite as sources.

## Project-specific changes

The team agreed on five changes to the original rules for the demo.

- **Synthetic content.** Wellmart is a fictional company. All products, time frames, and
  terms were invented for this project. No content comes from a real retailer.
- **Internal sources.** There are no public URLs. Each FAQ cites an internal source,
  either a policy document and section or a product sheet in the catalog.
- **Five PDF documents.** There is one PDF per category in `src/main/resources/faqs/`,
  each with up to 20 FAQs.
- **Metadata in the PDF.** Each FAQ includes labeled fields in the PDF text, following
  the master template (section 19). Section 20 specifies the exact format.
- **Neutral Spanish.** FAQs use neutral Spanish suitable for all Spanish-speaking
  countries (`locale` = `es`). A single FAQ covers all countries and lists country-specific
  values such as rates, thresholds, and currencies as needed. The FAQs do not cover Portuguese.

The product names in the examples are illustrative. Products mentioned in actual FAQs
must exist in the PostgreSQL catalog.

## 1. Purpose

FAQ documents capture reusable knowledge in five areas.

1. Products
2. Purchase process
3. Returns
4. Discounts and promotions
5. Loyalty program

Each FAQ addresses one primary customer intent and provides enough context to stand on its own.

The content must meet the following goals.

- Customers and support operators can read it directly.
- A traditional search engine can index it.
- It can be split into chunks for semantic search.
- RAG systems and AI agents can use it as a documentary source.
- Readers can clearly identify the relevant category, product, policy, or process.

## 2. Core principle — one primary intent per FAQ

Each FAQ answers a specific question.

Good examples

- What are the benefits of this body cream?
- What ingredients does it contain?
- How can I pay for my order?
- How does a "Buy 3, get 1 free" promotion work?
- How can I return a product?

Avoid combining questions like this one.

- What are the benefits, ingredients, price, payment options, and return policy?

Questions that share context can appear in the same document, but each remains a separate FAQ.

## 3. Document unit

The basic unit follows the sequence **Category → Intent → Question → Answer**.

Each FAQ uses the following conceptual structure.

| Element | Description |
|---|---|
| Category | Primary classification of the knowledge. |
| Subcategory | Optional classification that narrows the topic. |
| Question | Phrased as a customer would likely ask it. |
| Short answer | Direct answer to the question. |
| Details | Additional information needed to understand the answer. |
| Conditions or exceptions | Any applicable restrictions. |
| Source | Internal reference for the information. |

## 4. Minimum metadata

Each FAQ has metadata separate from the answer text.

| Field | Description |
|---|---|
| `faq_id` | Unique identifier. |
| `category` | Primary category. |
| `subcategory` | Secondary classification. |
| `intent` | Normalized intent of the question. |
| `question` | Main question. |
| `keywords` | Important search terms. |
| `product_name` | Product name when the FAQ concerns a specific product. |
| `source` | Internal reference used as the source. |
| `scope` | Product, category, or general policy. |
| `locale` | Market and language of the content. The demo uses `es`. |
| `last_verified` | Date the content was last verified. |
| `status` | Active, pending review, or obsolete. |

Flag frequently changing values such as prices, promotions, availability, or commercial
terms as time-sensitive and verify them regularly.

## 5. Product category

**Purpose.** Answer questions about a product's features, properties, composition, and use.

**Recommended subcategories** include description, benefits, features, fragrance, ingredients,
directions, size or packaging, availability, usage recommendations, and related products.

**Structure**

- **Product** — Official product name.
- **Question** — Specific question about the product.
- **Short answer** — Direct response.
- **Details** — Additional information.
- **Source** — Product sheet in the catalog.

**Sample intents** include `product_description`, `product_benefits`,
`product_fragrance`, `product_ingredients`, `product_usage`, `product_size`,
and `product_availability`.

A well-written product sheet covers benefits, fragrance, ingredients, and directions
separately. Product FAQs follow the same approach.

## 6. Purchase process category

**Purpose.** Answer questions about the steps customers take from selecting a product
through completing their purchase and receiving their order.

**Recommended subcategories** include cart, checkout, payment methods, gift cards,
shipping, store pickup, availability, order tracking, and changes or cancellations.

**Structure**

- **Process** — Stage in the purchase process.
- **Question** — Action the customer wants to take.
- **Short answer** — What the customer can do.
- **Steps** — Include only when the answer requires a sequence.
- **Conditions** — Applicable requirements or restrictions.
- **Source** — Relevant policy or procedure.

**Sample intents** include `add_to_cart`, `checkout`, `payment_methods`,
`gift_card_payment`, `shipping`, `store_pickup`, `order_tracking`, and `order_cancellation`.

Keep purchase instructions separate from return policies and promotional offers,
even when they concern the same transaction.

## 7. Returns category

**Purpose.** Answer questions about returns, exchanges, and refunds.

**Recommended subcategories** include eligibility, returns, exchanges, refunds, return
methods, online purchases, in-store purchases, and exceptions.

**Structure**

- **Question** — The customer's specific situation.
- **Short answer** — Applicable policy.
- **Conditions** — Requirements the customer must meet.
- **Procedure** — Include steps only if the source policy documents them.
- **Exceptions** — Situations where the general rule does not apply.
- **Source** — Relevant policy.

**Sample intents** include `return_eligibility`, `return_process`, `exchange`, `refund`,
`online_return`, `store_return`, and `return_exception`.

Never invent time frames, exceptions, or procedures. Every claim in an FAQ must have
support in its source policy. If the policy does not document a condition, the FAQ
must say so or refer the reader to the relevant policy.

## 8. Discounts and promotions category

**Purpose.** Explain promotions, codes, discounts, and commercial terms.

**Recommended subcategories** include promotions, promo codes, discounts, volume offers,
free shipping, eligibility, restrictions, and combining promotions.

**Structure**

- **Promotion** — Name or type.
- **Question** — The customer's specific question.
- **Short answer** — How the promotion works in general.
- **Eligibility** — Products or users that qualify.
- **Conditions** — Requirements for the promotion.
- **Exclusions** — Include when specified.
- **Validity period** — Include only if the source policy specifies it.
- **Source** — Policy for the promotion.

**Sample intents** include `promotion_details`, `promotion_eligibility`, `promo_code`,
`free_shipping`, `multi_buy_offer`, `promotion_exclusions`, and `promotion_combination`.

Treat promotions as dynamic information. Never assume that a promotion in effect
today will remain valid indefinitely.

## 9. Loyalty program category

**Purpose.** Answer questions about the loyalty program and its benefits.

**Recommended subcategories** include enrollment, accounts, earning points, rewards,
redemption, eligibility, member promotions, and issues with points or rewards.

**Structure**

- **Question** — What the member wants to do or know.
- **Short answer** — Applicable rule.
- **Requirements** — Conditions for receiving the benefit.
- **How it works** — Explanation of the process.
- **Restrictions** — Documented limits or exclusions.
- **Source** — Program policy.

**Sample intents** include `loyalty_enrollment`, `earn_rewards`, `redeem_rewards`,
`member_benefits`, `member_promotions`, `missing_rewards`, and `reward_eligibility`.

Keep members-only promotions separate from the standing rules of the loyalty program.

## 10. Guidelines for writing questions

Questions must meet the following criteria.

- Use the customer's perspective.
- Express a single primary intent.
- Use natural language.
- Make sense without reading other FAQs.
- Avoid internal system terminology.
- Include the product name when needed to avoid ambiguity.

Prefer "What ingredients are in Crema Corporal Hidratación Intensa Vainilla Dorada?"
over "Product ingredients".

Save alternative questions as well to improve semantic retrieval.

- What's in this cream?
- What are its ingredients?
- Does it contain shea butter?
- What ingredients does the Vainilla Dorada cream use?

All these variants map to the same intent, `product_ingredients`.

## 11. Guidelines for writing answers

Each answer follows the sequence **direct answer → details → conditions → source**.

Aim to answer the question in the first sentence so the reader can get the answer
without reading the entire document.

Answers must meet the following criteria.

- Use only information that readers can verify in the source.
- Keep permanent claims separate from those that may change.
- Avoid unnecessary promotional information.
- Preserve units, quantities, and official names.
- State relevant restrictions explicitly.
- Avoid repeating information that belongs to a different intent.

## 12. Rules for dynamic information

Treat the following content as dynamic.

- Prices
- Promotions
- Availability
- Inventory
- Shipping terms
- Pickup times
- Promo codes
- Promotional benefits for members

An FAQ must avoid turning a temporary situation into a permanent rule. Record a current
promotion as a promotion linked to a source and a verification date. Keep it separate
from permanent product features.

## 13. Granularity for RAG and vector search

Each FAQ produces a semantically self-contained chunk. Ideally, a chunk answers one
question on its own without requiring retrieval of the preceding chunk.

Avoid "Yes. It also contains hyaluronic acid." This answer depends on previous context.

Prefer "Key ingredients in Crema Corporal Hidratación Intensa Vainilla Dorada include
shea butter and hyaluronic acid."

The general rule is **1 FAQ = 1 retrievable intent**.

This lets a vector search find information about ingredients, usage, returns, or
promotions directly without retrieving all the product documentation.

## 14. Relationships between documents

Link related FAQs through metadata. Keep the answers separate instead of merging them
into a single lengthy response.

A product can have links to benefits, fragrance, ingredients, directions, availability,
applicable promotions, the purchase process, and the return policy.

This way, an agent retrieves multiple chunks only when the user's question requires
combining information.

## 15. Taxonomy

The primary classification allows five normalized values.

| Value | Category |
|---|---|
| `product` | Products |
| `purchase` | Purchase process |
| `returns` | Returns |
| `discounts` | Discounts and promotions |
| `loyalty` | Loyalty program |

Subcategories and intents add precision. The hierarchy is
**category → subcategory → intent → FAQ**.

For example, `product` → `ingredients` → `product_ingredients` → "What ingredients are
in Crema Corporal Hidratación Intensa Vainilla Dorada?"

## 16. Traceability rule

Every factual claim must be traceable to a source. At a minimum, each FAQ preserves
the chain **FAQ → source → last verification**.

When an answer combines information from several documents, retain all the sources.
This rule is especially important for policies, promotions, returns, and loyalty benefits.

Use the following source formats.

- **Policies** — Give the policy ID and section number as specified in the
  [policy guidelines](reglas-politicas.en.md). For example, `POL-DEVO-002, sección 3`.
- **Products** — Identify the product sheet by SKU. For example, `Ficha de producto WM-CC-2401`.

The PostgreSQL catalog contains only the name, line, size, and category of each product.
The product sheet adds a description, fragrance, key ingredients, and directions.
Product sheets serve as source material. They stay in `knowledge-base/` and are never
loaded into the knowledge base.

## 17. Avoiding duplication

Two FAQs with different IDs must never contain essentially the same answer.

Treat different ways customers ask a question as **one intent with multiple phrasings**.
Keeping them in one FAQ reduces duplication and prevents a RAG system from retrieving
several nearly identical chunks.

## 18. Stable and time-sensitive knowledge

The repository distinguishes between two types of knowledge.

Relatively stable information includes the following.

- Product descriptions
- Benefits
- Ingredients
- Directions for use
- How processes work in general
- General loyalty program rules

Dynamic information includes the following.

- Prices
- Inventory
- Promotions
- Availability
- Temporary commercial terms
- Exclusive offers

Update dynamic documents more frequently. Never use them as evidence of future terms.

## 19. Master template

Use this template for every FAQ. The Metadata column identifies the field used to store
each value during ingestion. The first column gives the exact Spanish PDF label and its
English meaning.

| PDF field | Metadata | Values | Required |
|---|---|---|---|
| ID | `faq_id` | Unique identifier (see section 20) | Yes |
| Categoría (Category) | `category` | `product`, `purchase`, `returns`, `discounts`, `loyalty` | Yes |
| Subcategoría (Subcategory) | `subcategory` | Specific classification | Yes |
| Intención (Intent) | `intent` | Normalized intent | Yes |
| Ámbito (Scope) | `scope` | `general`, `categoría`, `producto` | Yes |
| Producto (Product) | `product_name` | Product name | Only for product scope |
| Pregunta (Question) | `question` | Main question | Yes |
| Preguntas alternativas (Alternative questions) | `alt_questions` | Equivalent phrasings | No |
| Respuesta (Answer) | `answer` | Direct, self-contained answer | Yes |
| Condiciones (Conditions) | `conditions` | Applicable restrictions | No |
| Palabras clave (Keywords) | `keywords` | Relevant concepts | Yes |
| Fuente (Source) | `source` | Internal reference (see section 16) | Yes |
| Sensible al tiempo (Time-sensitive) | `is_time_sensitive` | `sí`, `no` | Yes |
| Última verificación (Last verified) | `last_verified` | Date in `AAAA-MM-DD` format (year-month-day) | Yes |
| Estado (Status) | `status` | `activo`, `revisión`, `obsoleto` | Yes |

Follow these rules when writing fields.

- Always include every field in the order shown. If an optional field does not apply,
  include the label and leave the value blank.
- Set "Sensible al tiempo" to `sí` if the answer includes prices, promotions, availability,
  shipping costs or time frames, or temporary benefits (section 12).
- In "Preguntas alternativas", separate phrasings with a vertical bar (` | `).
- In "Palabras clave", separate terms with commas.
- A value can span multiple lines. It ends where the next label begins.

Each category can add fields specific to its structure (sections 5 through 9), such as
Detalles (Details), Pasos (Steps), Elegibilidad (Eligibility), Exclusiones (Exclusions),
Vigencia (Validity period), Requisitos (Requirements), Funcionamiento (How it works),
Procedimiento (Procedure), Restricciones (Restrictions), or Excepciones (Exceptions).
Include these fields only when used, after "Respuesta" and before "Condiciones".
They become part of the answer text during ingestion.

## 20. PDF file format

**Files.** The five documents in `src/main/resources/faqs/` each contain up to 20 FAQs.

| File | Category | ID prefix |
|---|---|---|
| `faq-producto.pdf` | `product` | `FAQ-PROD` |
| `faq-proceso-de-compra.pdf` | `purchase` | `FAQ-COMP` |
| `faq-devoluciones.pdf` | `returns` | `FAQ-DEVO` |
| `faq-descuentos.pdf` | `discounts` | `FAQ-DESC` |
| `faq-programa-de-fidelidad.pdf` | `loyalty` | `FAQ-FIDE` |

**Identifier.** Combine the category prefix and a three-digit number, as in `FAQ-DEVO-001`.
The identifier stays the same even if the FAQ text changes.

**Document header.** Before the first FAQ, the PDF contains two lines, the document
title followed by `Idioma: es`. The language applies to the entire document and all its FAQs.

**Blocks.** Each FAQ is a block of text that meets the following requirements.

- It starts with a line containing `ID:` followed by the identifier.
- Each template field starts on its own line with a label, a colon, and the value.
  Fields follow the order in section 19.
- The block ends at the next `ID:` or the end of the document.

The ingestion process uses the `ID:` line to separate FAQs and turns each block into
a chunk. Labels must therefore match the template exactly.

**Extraction rules.** The application extracts text from the PDF and reads it line
by line. The PDF must meet the following requirements.

- Use selectable text with correct accents and ñ. Avoid images of text.
- Use a single column that reads from top to bottom.
- Omit tables, repeated headers and footers, and page numbers.
- Disable end-of-line hyphenation and typographic ligatures.
- Never start a content line with a template label followed by a colon.
