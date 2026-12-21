# Policy corpus for the knowledge base — Wellmart ROC

[Español (México)](reglas-politicas.md) · **English (US)**

This document sets out the full specification for Wellmart's policy corpus.
Requirements RF-16 through RF-21 in the base document refer to this specification.
It complements the [FAQ guidelines](reglas-faqs.en.md).

## Project-specific changes

The team agreed on six changes to the original specification for the demo.

- **Wellmart's own policies.** Wellmart is a fictional company. Its policies are
  synthetic and written for this project. A real retailer in the same industry serves
  only as a guide to topic coverage. The project does not copy its wording, time frames,
  or trade names.
- **Policies as the authoritative source.** There are no public URLs. Each policy
  sets out Wellmart's official rules, and FAQs cite it as a source (RF-14).
- **One PDF per policy** in `src/main/resources/policies/`.
- **Metadata in the PDF** as labeled fields, just as in the FAQs.
- **Global scope and neutral Spanish.** One set of policies covers all markets
  (`market` = `global`, `locale` = `es`). The scope fields allow for country-specific
  policies in the future.
- **All three priority levels are included in the first release** (section 27).

The agent rules (sections 18 through 20) form part of the system instructions and apply
independently of the corpus the system retrieves to answer questions.

## 1. Purpose

Build a corpus of policy documents that complements the frequently asked questions
(FAQs) and serves as a knowledge source for a retrieval-augmented generation (RAG) system.

The corpus contains Wellmart's official policies and rules on products, the purchase
process, orders, payments, shipping and delivery, store pickup, returns, exchanges,
refunds, discounts and promotions, the loyalty program, gift cards, security and fraud
prevention, privacy, accessibility, and customer service.

Policies and FAQs serve different purposes.

- **FAQs** are common questions phrased from the customer's perspective.
- **Policies** are the official rules, conditions, restrictions, and criteria that
  determine how to resolve a situation.

## 2. Reference sources

Wellmart issues the policies that serve as the authoritative source for the corpus.
Each policy identifies the department that issues it.

The corpus must cover topics typical of retailers in this industry. These include
returns and exchanges, refunds and adjustments, shipping, order status and tracking,
online purchases with store pickup, offers and promotions, gift cards, the loyalty
program, product use, privacy and security, terms of use, accessibility, and customer service.

## 3. Returns, exchanges, and refunds

Document the general return policy and how to return purchases made online, in a store,
or from authorized sellers. Cover returns with a receipt, with a gift receipt, or without
a receipt, product and fragrance exchanges, defective, damaged, or incorrect products,
and returns by mail or in a store. Include refunds, refund methods, price adjustments,
how discounts, promotions, and free items affect refunds, and any restrictions and exceptions.

These policies let the RAG system distinguish among `return`, `exchange`, `refund`, and
`price_adjustment`.

## 4. Shipping, delivery, and pickup

Document shipping options, free shipping requirements, available destinations, order
preparation and shipping, order status, tracking, address changes, delayed or lost orders,
packages that never arrived, missing items, and products damaged in transit. Cover store
pickup, online purchases with store pickup, pickup requirements, unclaimed orders,
and delivery issues.

The policies distinguish among `shipping`, `delivery`, `tracking`, `store_pickup`, and
`delivery_issue`.

## 5. Orders and the purchase process

Document order creation, the shopping cart, checkout, order confirmation, cancellations,
order changes, product availability, problems placing orders, incomplete orders,
and how to handle order issues.

Only treat payment authorization as order completion if the policy explicitly says so.

Order policies relate to payment, shipping, promotion, loyalty, and return policies.

## 6. Payments

Document accepted payment methods, credit and debit cards, gift cards, digital wallets,
supported payment services, installment payments where available, payment authorization,
declined payments, billing issues, restrictions on payment methods, combining payment
methods, problems with charges, and payment fraud prevention.

Never infer payment methods or mechanisms that the policy does not document.

## 7. Discounts, promotions, and coupons

Document promo codes, coupons, offers, discounts, volume promotions, free items,
mix-and-match promotions, free shipping, members-only promotions, minimum purchase
requirements, eligible and excluded products, combining promotions, restrictions,
incorrectly applied promotions, codes that do not work, expiration, geographic scope,
online promotions, and store-specific promotions.

Treat promotions as potentially temporary. Each promotion policy should make it possible
to identify the start date, end date, eligible products, excluded products, channel,
market, customer type, requirements, and restrictions wherever the policy specifies them.

Never turn a temporary promotion into a permanent product rule.

## 8. Loyalty program

Document enrollment in Wellmart's loyalty program, eligibility, account management,
earning points, qualifying purchases, purchases that do not earn points, linking purchases
to an account, missing points, points history, rewards, redemption, birthday rewards,
exclusive offers, cancellations and returns that affect points or rewards, expiration,
restrictions, account suspension and closure, and changes to or termination of the program.

The documentation distinguishes four concepts.

1. Legal terms and conditions of the program.
2. Operating rules for the program.
3. FAQs that explain the program.
4. Temporary promotions for members.

A members-only promotion does not automatically qualify as a permanent loyalty program benefit.

## 9. Gift cards

Document gift card purchases, use, restrictions, online and in-store use, combining gift
cards with other payment methods, balances, lost or stolen cards, problems using cards,
scam prevention, and refunds for purchases paid for with a gift card.

## 10. Product use and safety

Document directions for use, precautions, warnings, storage, product care, exposure to
heat and cold, products that arrive melted or frozen, damaged products, proper use,
and situations that call for contacting customer service.

The system distinguishes descriptive product information from safety and usage policies.

## 11. Product ingredients and formulation

Document ingredients, key ingredients, formulation, documented changes in formulation,
claims about excluded ingredients, dermatological testing, claims about animal testing,
and any sensitivity or allergy information that Wellmart provides.

The corpus lets the agent report on ingredients and claims that Wellmart publishes.
The RAG system must never use this information to make a medical diagnosis, provide
personalized medical advice, guarantee that no reaction will occur, or guarantee that
a product is suitable for a particular person.

## 12. Product availability and life cycle

Document online and in-store availability, online exclusives, seasonal products,
temporarily out-of-stock products, discontinued products, returning products or
fragrances, substitutions, and related products.

Treat inventory and availability as dynamic information.

## 13. Privacy and personal data

Cover policies on privacy, collection and use of personal data, cookies, tracking
technologies, privacy preferences, marketing communications, account and loyalty program
data, access to personal information, correction and deletion of that information,
and applicable privacy rights.

Each policy retains the geographic scope in which it applies.

## 14. Security and fraud prevention

Document account protection, payment fraud, gift card fraud, scams, credential protection,
official support channels, reporting security issues, and situations that require
contacting customer service.

Security policies take precedence over general FAQs when the two conflict.

## 15. Terms of use

Document the terms governing the website, applications, user accounts, digital services,
intellectual property, and user-generated content. Cover usage restrictions,
responsibilities, dispute resolution, and updates to the terms.

The agent should locate and summarize information published by Wellmart and must avoid
giving legal advice.

## 16. Accessibility

Describe site accessibility, documented compatibility with assistive technologies,
accessibility support channels, ways to request assistance, and known accessibility issues.

## 17. Customer service and escalation

Document official support procedures. Readers must be able to determine the following.

- When customers can resolve a request through self-service
- When to use automated support
- When to contact customer service
- Which official channels are available
- Which types of issues support handles
- Which specific support paths to follow

Escalation paths connect to other policies. Examples include the following.

- `return` → `customer_support`
- `payment_issue` → `customer_support`
- `missing_reward` → `loyalty_support`
- `security_issue` → `security_support`

These relationships represent only paths documented in a policy.

## 18. Agent behavior rules

A separate set of system rules governs the RAG agent's behavior. Keep these rules
distinct from Wellmart's business policies.

At startup, [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
reads the [agent identity (Spanish)](../src/main/resources/prompts/identidad-agente.md) and
[system instructions (Spanish)](../src/main/resources/prompts/instrucciones-sistema.txt).
The greeting, closing message, and model queries include the identity and shared rules.
Only queries include the additional block that starts with `=== REGLAS PARA CONSULTAS ===`.
Restart the application after changing these resources. The application neither stores
these rules in MongoDB nor retrieves them through search.

### 18.1. Precedence

When multiple sources address the same question, prefer the official source that
states the applicable rule currently in effect. The following order of precedence
also defines the `authority_level` field.

1. Official policies
2. Specific terms and conditions
3. Promotions and their specific terms
4. Operational documentation
5. FAQs
6. Descriptive product documentation
7. Historical content

Actual precedence also depends on the nature of the question.

### 18.2. No unsupported inferences

The agent must never invent time frames, amounts, percentages, requirements, exceptions,
eligibility, availability, dates, promotions, support channels, or return conditions.

If the retrieved information does not answer the question, the system says it
lacks sufficient information.

### 18.3. Scope

Each policy defines its scope along the dimensions `market`, `locale`, `channel`,
`customer_type`, `purchase_origin`, `product_category`, `effective_date`, and
`expiration_date`.

Never automatically apply a rule from one market to a question about another.

## 19. Time-sensitive information

Prices, promotions, inventory, availability, free shipping, promo codes, temporary
benefits, member offers, and pickup availability are particularly time-sensitive.

Documents containing this information include `effective_date`, `expiration_date`,
`last_verified`, and `status`. Never invent a start or end date if the policy omits it.

## 20. Escalation

The RAG system must avoid trying to resolve a request solely from the documentation
in the following situations.

- Suspected fraud
- Unrecognized charges
- Security issues
- An order that cannot be located
- Conflicting policies
- A request for a policy exception
- A refund discrepancy
- A discrepancy in points or rewards
- Health concerns related to product use
- Cases where the retrieved documentation is insufficient

The response identifies the official escalation channel only when the system can
retrieve that channel from a customer service policy.

## 21. Metadata structure

Each policy document includes enough metadata to support filtering, retrieval,
traceability, and checks that the policy is still in effect. The first column shows
the exact Spanish PDF label and its English meaning.

| PDF field | Metadata | Values | Required |
|---|---|---|---|
| ID de política (Policy ID) | `policy_id` | Unique identifier (section 31) | Yes |
| Nombre (Name) | `policy_name` | Official policy name | Yes |
| Tipo (Type) | `policy_type` | `policy`, `terms`, `promotion`, `operational` | Yes |
| Categoría (Category) | `category` | Taxonomy in section 30 | Yes |
| Subcategoría (Subcategory) | `subcategory` | Specific classification | No |
| Mercado (Market) | `market` | `global` in the demo | Yes |
| Idioma (Language) | `locale` | `es` in the demo | Yes |
| Canal (Channel) | `channel` | `online`, `store`, `all` | No |
| Tipo de cliente (Customer type) | `customer_type` | For example, loyalty program member | No |
| Origen de la compra (Purchase origin) | `purchase_origin` | `online`, `store`, `authorized_seller` | No |
| Categoría de producto (Product category) | `product_category` | When only one category applies | No |
| Vigente desde (Effective date) | `effective_date` | Date in `AAAA-MM-DD` format | No |
| Vigente hasta (Expiration date) | `expiration_date` | Date in `AAAA-MM-DD` format | No |
| Última verificación (Last verified) | `last_verified` | Date in `AAAA-MM-DD` format | Yes |
| Versión (Version) | `version` | Version number | Yes |
| Sustituye a (Supersedes) | `supersedes` | `policy_id` of the previous version | No |
| Fuente (Source) | `source` | Wellmart department issuing the policy | Yes |
| Tipo de fuente (Source type) | `source_type` | `official_policy` | Yes |
| Nivel de autoridad (Authority level) | `authority_level` | 1 through 4, per section 18.1 | Yes |
| Sensible al tiempo (Time-sensitive) | `is_time_sensitive` | `sí`, `no` | Yes |
| Requiere escalamiento (Escalation required) | `requires_human_escalation` | `sí`, `no` | Yes |
| Políticas relacionadas (Related policies) | `related_policy_ids` | List of `policy_id` values | No |
| Estado (Status) | `status` | Section 22 | Yes |

Leave fields blank if the policy does not provide enough information to determine
their values. Never infer values.

The policy type determines the authority level. The mapping is `policy` = 1, `terms` = 2,
`promotion` = 3, and `operational` = 4.

Omit the `related_faq_ids` metadata field from the PDF. The ingestion process computes
it from the Fuente (Source) field in the FAQs so the relationship only needs to be
maintained in one place.

## 22. Document statuses

| Status | Meaning |
|---|---|
| `active` | In effect. Only documents with this status are retrieved for current answers. |
| `under_review` | Under review. |
| `expired` | Past its end date. |
| `superseded` | Replaced by another policy. |
| `archived` | Withdrawn. |

The system does not automatically delete historical policies. Superseded policies can
remain available for historical reference. Keep them clearly separate from current
policies to prevent retrieval for current answers.

FAQs use their own status vocabulary (`activo`, `revisión`, `obsoleto`). In both
corpora, searches return only documents currently in effect.

## 23. Relationships between FAQs and policies

FAQs and policies form logically separate but related collections.

For example, the FAQ "¿Puedo devolver un producto que compré en línea?" (Can I return
a product I bought online?) links to the return policy for online purchases.

- The FAQ explains the policy in customer-friendly language.
- The policy states the official rule.

When a question involves conditions, restrictions, or exceptions, the RAG system can
retrieve both documents.

Define the relationship in one place, the FAQ's Fuente (Source) field. Include the
policy ID and section number, as in `POL-DEVO-002, sección 3`.

## 24. Document granularity

Split long policies into chunks for vector search, grouping rules that belong
together semantically. Avoid treating an entire long policy as a single chunk.

For example, a return policy yields separate units covering eligibility, online
purchases, in-store purchases, returns with a receipt, returns without a receipt,
defective products, refund methods, how promotions affect refunds, and exceptions.

Each chunk retains the metadata that identifies its source policy.

## 25. Traceability

Every policy preserves the chain **chunk → policy document → official source**.

At a minimum, retain `policy_id`, `source`, `last_verified`, `version`, and `status`.

This makes it possible to determine later why the RAG system generated a particular
answer and which document it used as evidence.

## 26. Document quality requirements

Before publishing a document in the knowledge base, check each of the following points.

- An authorized Wellmart department issued the document.
- It applies to the correct market.
- Its category is correct.
- It does not duplicate another policy.
- It preserves the dates accurately.
- Temporary promotions remain separate from permanent rules.
- No one added conditions by inference.
- The document retains its source.
- Its content makes sense outside the original document.
- The resulting chunks remain traceable to the parent document.

## 27. Prioritization

The first release includes all three priority levels. The order determines what to draft first.

**Priority 1** covers returns, exchanges, refunds, shipping, tracking and delivery issues,
store pickup, discounts, promotions and coupons, the loyalty program, payments, and
order cancellations.

**Priority 2** covers gift cards, product safety, ingredients, availability and
discontinued products, customer service, and escalation.

**Priority 3** covers privacy, terms of use, security and fraud, accessibility, and
other relevant documents that set out official rules.

## 28. Acceptance criteria

The requirement is met when all of the following conditions hold.

- Policies use a consistent taxonomy.
- Policies are separate from FAQs.
- Each document remains traceable to its official source.
- Stable knowledge is distinguishable from time-sensitive information.
- Superseded or obsolete policies are identifiable.
- Promotions and prices never become permanent knowledge.
- Policies can be filtered by channel, purchase origin, and product category. Market and language each have a single value and are excluded from filtering.
- Documents can be split into chunks for vector search without losing context.
- FAQs link to policies.
- The RAG system can retrieve the policy that supports an answer.
- There is a strategy for handling situations that require escalation.
- Missing information never causes the system to invent rules.

## 29. Expected result

The knowledge base has three distinct layers.

| Layer | Content | Location |
|---|---|---|
| 1. FAQs | Questions and answers in the customer's language. | PDFs in `faqs/`, loaded into MongoDB. |
| 2. Policies | Official rules, conditions, restrictions, and exceptions. | PDFs in `policies/`, loaded into MongoDB. |
| 3. Agent rules | How the system selects sources, handles time-sensitive information, avoids inferences, resolves conflicts, and escalates cases. | Agent identity and system instructions (section 18). |

Identifiers and metadata link the three layers without duplicating content.

## 30. Taxonomy and initial policy catalog

The proposed catalog draws on the topics in sections 3 through 17. Each policy row
corresponds to one PDF. The catalog can change during drafting. The category taxonomy
remains fixed.

| Category | `category` | Prefix | Priority |
|---|---|---|---|
| Returns, exchanges, and refunds | `returns` | `POL-DEVO` | 1 |
| Shipping, delivery, and pickup | `shipping` | `POL-ENVI` | 1 |
| Orders and the purchase process | `orders` | `POL-PEDI` | 1 |
| Payments | `payments` | `POL-PAGO` | 1 |
| Discounts, promotions, and coupons | `discounts` | `POL-PROM` | 1 |
| Loyalty program | `loyalty` | `POL-FIDE` | 1 |
| Gift cards | `gift_cards` | `POL-TARJ` | 2 |
| Product use and safety | `product_safety` | `POL-USO` | 2 |
| Product ingredients and formulation | `product_ingredients` | `POL-INGR` | 2 |
| Availability and life cycle | `product_availability` | `POL-DISP` | 2 |
| Customer service and escalation | `customer_care` | `POL-ATEN` | 2 |
| Privacy and personal data | `privacy` | `POL-PRIV` | 3 |
| Security and fraud prevention | `security` | `POL-SEGU` | 3 |
| Terms of use | `terms` | `POL-TERM` | 3 |
| Accessibility | `accessibility` | `POL-ACCE` | 3 |

### Priority 1

| ID | Policy |
|---|---|
| `POL-DEVO-001` | General return policy |
| `POL-DEVO-002` | Returns of online purchases |
| `POL-DEVO-003` | Returns of in-store purchases |
| `POL-DEVO-004` | Returns of purchases from authorized sellers |
| `POL-DEVO-005` | Returns with a receipt, with a gift receipt, or without a receipt |
| `POL-DEVO-006` | Product and fragrance exchanges |
| `POL-DEVO-007` | Defective, damaged, or incorrect products |
| `POL-DEVO-008` | Refunds and refund methods |
| `POL-DEVO-009` | Price adjustments |
| `POL-DEVO-010` | How discounts, promotions, and free items affect refunds |
| `POL-ENVI-001` | Shipping options, destinations, and costs |
| `POL-ENVI-002` | Order preparation, status, and tracking |
| `POL-ENVI-003` | Delivery address changes |
| `POL-ENVI-004` | Delivery issues |
| `POL-ENVI-005` | Store pickup |
| `POL-PEDI-001` | Order creation and confirmation |
| `POL-PEDI-002` | Order changes and cancellations |
| `POL-PEDI-003` | Availability and issues when placing orders |
| `POL-PAGO-001` | Accepted payment methods and how to combine them |
| `POL-PAGO-002` | Payment authorization, declines, and capture |
| `POL-PAGO-003` | Billing and payment collection issues |
| `POL-PROM-001` | General rules for promotions and discounts |
| `POL-PROM-002` | Promo codes and coupons |
| `POL-PROM-003` | Volume promotions and free items |
| `POL-PROM-004` | Combining promotions, exclusions, and restrictions |
| `POL-PROM-005` | Members-only promotions |
| `POL-FIDE-001` | Loyalty program terms and conditions |
| `POL-FIDE-002` | Enrollment, eligibility, and account management |
| `POL-FIDE-003` | Earning points |
| `POL-FIDE-004` | Rewards and redemption |
| `POL-FIDE-005` | How cancellations and returns affect points |
| `POL-FIDE-006` | Account suspension and closure, and program changes |

### Priority 2

| ID | Policy |
|---|---|
| `POL-TARJ-001` | Buying and using gift cards |
| `POL-TARJ-002` | Gift card balances and lost or stolen cards |
| `POL-TARJ-003` | Refunds for purchases paid for with gift cards |
| `POL-USO-001` | Product use, precautions, and warnings |
| `POL-USO-002` | Storage and exposure to heat or cold |
| `POL-INGR-001` | Ingredients and formulation |
| `POL-INGR-002` | Claims about testing, excluded ingredients, and sensitivity |
| `POL-DISP-001` | Online and in-store availability |
| `POL-DISP-002` | Seasonal, out-of-stock, and discontinued products |
| `POL-ATEN-001` | Customer service channels and self-service |
| `POL-ATEN-002` | Escalation paths |

### Priority 3

| ID | Policy |
|---|---|
| `POL-PRIV-001` | Privacy notice and use of personal data |
| `POL-PRIV-002` | Cookies and communication preferences |
| `POL-PRIV-003` | Personal data rights |
| `POL-SEGU-001` | Account and credential protection |
| `POL-SEGU-002` | Payment and gift card fraud |
| `POL-SEGU-003` | Reporting security incidents |
| `POL-TERM-001` | Website and app terms of use |
| `POL-TERM-002` | Accounts, user-generated content, and intellectual property |
| `POL-ACCE-001` | Accessibility and assistance channels |

The catalog totals 52 policies (32 at priority 1, 11 at priority 2, and 9 at priority 3).

## 31. PDF file format

**Files.** Store one PDF per policy in `src/main/resources/policies/`. Use the lowercase
identifier as the file name, as in `pol-devo-002.pdf`.

**Identifier.** Combine the category prefix and a three-digit number, as in `POL-DEVO-002`.
The identifier stays the same even if the text changes.

**Versions.** Each identifier has one file and one set of documents in MongoDB.
Write a new version to the same file, keep the identifier, and increment the Versión
(Version) field. During ingestion, the new sections replace the previous ones.
The database cannot store two versions under the same identifier because a section's
`_id` consists only of the identifier and section number, without the version.

To preserve earlier text for reference or auditing, publish it as a separate policy
with its own identifier and the status `superseded`. The current version identifies
it in "Sustituye a" (Supersedes). For example, `POL-DEVO-011` preserves the 2025
version of `POL-DEVO-001`.

**Header.** The PDF starts with the fields in section 21, one per line. Each line
contains the label, a colon, and the value. The header applies to every section of
the document.

- Always include every field in the order shown in section 21. If an optional field
  does not apply, include the label and leave the value blank.
- In "Políticas relacionadas", separate IDs with commas.
- "Sensible al tiempo" and "Requiere escalamiento" take the values `sí` or `no`.
- "Requiere escalamiento" is a header field that applies to the entire policy.
  Set it to `sí` only if the entire policy deals with a case that always requires
  escalation (fraud, security, or health). For a mixed policy where only one section
  requires escalation, set it to `no`. The agent recognizes the need to escalate
  when it reads that section (RF-21).

**Sections.** After the header, divide the content into numbered sections.
Each section must meet the following requirements.

- It starts with a line in the form `Sección N. Título`.
- It contains one rule or a group of conditions on the same topic.
- It makes sense without reading the other sections.

The ingestion process splits the document at lines beginning with `Sección N.`.
Each section becomes a chunk identified by the `policy_id` and section number.

**Amounts by country.** When a rule requires an amount, use a list with one line
per country, for example `México (MXN): 99.00`. Do not use tables.

**Extraction rules.** The application extracts text from the PDF and reads it line
by line. The PDF must meet the following requirements.

- Use selectable text with correct accents and ñ. Avoid images of text.
- Use a single column that reads from top to bottom.
- Omit tables, repeated headers and footers, and page numbers.
- Disable end-of-line hyphenation and typographic ligatures.
- Never start a content line with a header label followed by a colon or with the
  word "Sección" followed by a number.
