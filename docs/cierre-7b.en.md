# Wellmart ROC · Stage 7B technical results

[Español (México)](cierre-7b.md) · **English (US)**

**December 14, 2026 · Local environment · Passed.** RF-41 passed all 30 questions with Claude Opus 5.5. The team rehearsed the RF-42 workflows and corrected the use of the RF-24 color palette. The [7A summary](historico/pruebas-7a/progreso/INDICE.en.md) provides cumulative results for all 37 applicable cases.

## RF-41 · Answer quality

Run `7B-cb0fb48-01` used the application at `cb0fb48` before the purely visual RF-24 change. The test covered all 30 questions and their prior context, with Claude Opus 5.5 configured as both copilot and judge. Passing requires 27 out of 30 correct answers and no failures involving escalation, insufficient information, outdated documents, or prohibited actions.

| Measure | Result |
|---|---:|
| Passed under the project criteria | 30/30 |
| Passed without any findings | 27/30 |
| Skipped or incomplete questions | 0 |
| Fully supported sentences | 122/125 (97.6%) |
| Minor findings | 3 |
| Serious findings or contradictions | 0 |
| Median time per question, including evaluation | 13.2 s |

Reviewers compared the judge’s sample of five sentences with current sources. Q01 and Q28 match POL-DEVO-001 §2, Q03 matches POL-PAGO-001 §3, Q15 matches the conditions in FAQ-DEVO-001, and Q18 matches POL-DEVO-002 §5. In Q18 the sampled sentence differs from the flagged sentence.

### Details to improve

| Case | Finding and recommended action |
|---|---|
| Q09 | Limit the refund time frame to the cancellation window and payment methods covered by POL-PEDI-002 §4. |
| Q14 | When explaining possible loss, include the resolution time and the options for reshipment or a refund. Tracking information in this case did not yet meet the criteria for loss. |
| Q18 | Keep the condition in POL-DEVO-007 §4 without implying exclusivity by adding “solo si” (only if). |

### Source retrieval

The bank contains 19 questions with document groups that can be scored. Recall@3 measures the share with expected supporting sources in the top three. MRR weights the rank of the first match in each group. Q06 missed the top three in all three modes, although the final answer passed.

| Mode | Recall@3 | MRR |
|---|---:|---:|
| Text | 68.42% | 0.4912 |
| Semantic | 89.47% | 0.7412 |
| Hybrid | 94.74% | 0.7807 |

The simulation also scored 30/30. On the first attempt the model flag was missing and the application followed the missing-key path. The team corrected the test copy’s configuration with a dummy value and the simulated model, without external calls. The live evaluation ran once, without selecting individual questions or regenerating answers.

## RF-42 · Script rehearsal

The [demo](../guided-demo/guion-demo.en.md) ran in Chromium with synthetic data, Spring Boot, MongoDB, Search, PostgreSQL, and local embeddings. Direct queries against the test copy confirmed the data. Compass Web queries were verified later in [7D](informe-7cd.en.md).

- Looking up order WM-0016 opened the correct record. The chat displayed the greeting, cited the 30-day window, and let the operator open the source.
- The order lookup showed Centro Envíos, CE-1016, and a delivery estimate that had already passed. A follow-up without the order number retained the context and explained the confirmed loss, citing POL-ENVI-004 §2.
- After approval of a preference, disconnecting displayed the farewell and summary in the chat. Reconnecting retrieved the preference with the “Memoria del cliente” label.
- An unrecognized charge produced a summary for Security and Fraud Prevention. The agent refrained from inventing an answer about parking. An attempt to access another customer’s order disclosed no order data, although the notice was generic. It should explain the restriction more clearly.
- In FAQs, “me arrepentí” returned 0 text matches, 50 semantic matches, and 20 hybrid matches. During a controlled embedding service outage the application preserved the question and allowed text search. The service returned to a healthy state.
- The team verified that customer 1’s data belonged exclusively to this trial. Deletion in the copy removed two memories, two conversations, and 26 events. A second count returned zero in all three groups.

## RF-24 · User interface

All 87 FAQ detail pages and 55 policies opened successfully. Checks also covered sign-in, conversation, customer, orders, history, detail views, the old sources route, and an error page. The team verified a date, an amount, and the order tracking number. The browser made no observed external requests for application assets.

Two tests detected undefined variables and hardcoded colors in the chat and header. The fix uses variables from the style guide. Chromium compared both stylesheets before and after the change at identical starting sizes of 320, 390, 768, and 1440 px, both connected and disconnected. Control dimensions and positions stayed the same. In the sample of text on opaque backgrounds, the lowest contrast ratio was 5.57 to 1. This measurement applies only to the views and states examined.

## Usage

| Measurement | Requests | Input tokens | Output tokens | Estimated USD |
|---|---:|---:|---:|---:|
| RF-41, request counter | 69 | 778,750 | 42,937 | 3.973740 |
| RF-42, request counter | 15 | 174,969 | 8,734 | 0.874556 |
| **Total** | **84 of 100** | **953,719** | **51,671** | **4.848296** |

All 84 requests received HTTP 200. The counter includes tools, judging, and conversation setup. The internal RF-41 report estimates 3.844120 USD because it takes the initial token reading after setting up prior turns. The difference is 0.129620 USD. The budget calculation uses the full counter. RF-41 stayed below 6.50 USD. These estimates use the rates in the project configuration, without a provider invoice.

## Verification and scope of acceptance

After the CSS change, 1,022 Java tests, 131 integration tests, and 42 JavaScript tests passed. The operator registration test that generates credential files remained excluded. Tests used independent databases and preserved the regular instance on port 8081.

The [specification](wellmart-mongodb-rag-v1.docx) (Spanish) and [traceability matrix](matriz-trazabilidad.en.md) distinguish 63 closed requirements, two merged into others, RF-40 outside the local deployment, and optional RF-64 on hold. This decision covers the local scope. Migration and deployment elsewhere require later decisions.
