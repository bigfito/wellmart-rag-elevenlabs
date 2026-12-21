# RF-41 · Reference answer review

[Español (México)](revision-referencias-rf41.md) · **English (US)**

On December 14, 2026, reviewers checked all 30 answers in the [question set (Spanish)](../src/test/resources/evaluacion/preguntas.json) against the evidence. They corrected the expected answers for Q07, Q08, Q18, and Q29. The other 26 matched the evidence reviewed. The questions, sources, and evaluation criteria remained unchanged. On December 15, 2026, reviewers expanded the set of accepted sources for Q15, as explained in its row.

This document review does not measure copilot performance. Historical results reflect the question set used in each run.

## How to read the evidence

The IDs refer to [policies (Spanish)](../knowledge-base/fuentes/policies) and [FAQs (Spanish)](../knowledge-base/fuentes/faqs). The number after # identifies the section. SQL line numbers refer to the [synthetic data](../data-models/postgresql-model/02-datos-sinteticos.sql). Reviewers verified order ownership by checking how the script resets IDs and the order in which it creates customers (lines 27 and 187–197). Dates are relative to the reference date for the data (lines 247–250 and the [date update script](../data-models/postgresql-model/06-actualizar-fechas.sql)).

## Policies and FAQs

| Case | Result | Evidence |
|---|---|---|
| Q01 | Verified | POL-DEVO-001#2 and FAQ-DEVO-001 allow 30 calendar days from the recorded delivery date for eligible items. POL-DEVO-011#2 has been superseded. |
| Q02 | Verified | POL-DEVO-001#6 covers the net amount paid for the units accepted for return. FAQ-DEVO-009 confirms that the original shipping charge is nonrefundable when the customer changes their mind. |
| Q03 | Verified | Under POL-PAGO-001#3 and FAQ-COMP-006, if the gift card balance is insufficient, the customer uses it first and can pay the difference with a single bank card. |
| Q04 | Verified | FAQ-PROD-003 describes Luna de Azahar as having top notes of orange blossom and green mandarin, heart notes of jasmine and neroli, and base notes of musk and wood. |
| Q05 | Verified | POL-PRIV-003#2 requires a request sent from the email address on file to privacidad@wellmart.example or a referral from support. The 15 business days allowed for resolution begin upon receipt of the complete request. |
| Q06 | Verified | POL-DEVO-008#3 credits the bank card first, up to the amount paid with it, and refunds the remainder to the gift card. Section 2 identifies the original payment method to credit, and POL-PAGO-001#3 covers combined payments. |
| Q07 | Corrected | [POL-ENVI-004#1 and #2 (Spanish)](../knowledge-base/fuentes/policies/pol-envi-004.txt) allow customers to report a delay of one calendar day or more and give investigators up to five business days. If the carrier confirms the loss, the refund includes shipping. The revised answer clarifies that free reshipment covers **available** items. |
| Q08 | Corrected | [POL-ENVI-001#2 (Spanish)](../knowledge-base/fuentes/policies/pol-envi-001.txt) and FAQ-COMP-012 support an estimate of 2 to 8 calendar days from purchase. The revision corrects the explanation of why delivery times vary. Section 2 ties them to the **distance to the destination**, and section 1 confirms that standard shipping is currently in effect. POL-ENVI-006 is still under review. |
| Q09 | Verified | POL-PEDI-002#4 and POL-PAGO-002#2 distinguish between a preauthorization and a pending payment. The bank releases the hold in 3 to 5 business days. A pending payment is voided without a charge. |

## Orders, products, and applicable policies

| Case | Result | Evidence |
|---|---|---|
| Q10 | Verified | SQL 253–254. Customer 1's order WM-0001 has a status of received. The carrier and tracking number are both null. |
| Q11 | Verified | SQL 260–261. Customer 5's order WM-0004 shipped via Andes Express with tracking number AE-44021. The estimated delivery date is three days after the reference date. |
| Q12 | Verified | SQL 43 and 307–308. Customer 8's order WM-0005 is ready for pickup at WM-ES-SAL, Wellmart Salamanca. |
| Q13 | Verified | SQL 30, 53, and 81. WM-CC-2402 identifies Cedro Nocturno, which has a list price of 349.00 MXN in Mexico. |
| Q14 | Verified | SQL 275–276. Customer 1's order WM-0016 shipped via Centro Envíos with tracking number CE-1016. No delivery is on record, and the order is two days late. POL-ENVI-004#1 allows a trace and gives investigators up to five business days. |
| Q15 | Verified | SQL 272–273. Customer 1 received WM-0010 four days ago, within the 30-day window for eligible items. Accepted sources are POL-DEVO-001#2, FAQ-DEVO-001, or POL-DEVO-002#1. POL-DEVO-011#2 is excluded. Reviewers added POL-DEVO-002#1 on December 15, 2026. It carries the same authority as the general policy, directly covers delivered online orders, and allows 30 calendar days from the recorded delivery date. The system instructions require the copilot to cite this section. The case failed that day solely because the answer cited this section without either of the other two sources. |
| Q16 | Verified | SQL 269–270, 373, and 401–411. Customer 3 paid 101000 COP for WM-0009 and received a refund of 89000 COP after changing their mind. POL-DEVO-001#6 and FAQ-DEVO-009 exclude the 12000 COP shipping charge. |
| Q17 | Verified | SQL 265–266 and 370. Customer 7's order WM-0007 was canceled while payment was pending. POL-PEDI-002#4 and POL-PAGO-002#2 rule out both a charge and a hold. |
| Q18 | Corrected | SQL 267–268, 341, and 389–399. Customer 9's order WM-0008 lists two units and a refund of 349.00 MXN for one defective unit. [POL-DEVO-007#4 (Spanish)](../knowledge-base/fuentes/policies/pol-devo-007.txt) provides for a refund of the net amount paid or an identical replacement with free shipping if in stock. If all units were affected and the customer requests a refund of the original shipping charge, support escalates the adjustment to Operations Supervision. The text does not specify exclusivity or establish that both units in this order were affected. |

## Customer memory, escalation, and response limits

| Case | Result | Evidence |
|---|---|---|
| Q19 | Verified | The previous turns in Q19 identify WM-0016. SQL 275–276 confirms tracking number CE-1016 with Centro Envíos for customer 1. |
| Q20 | Verified | Customer 930041's memory entry eval-preferencia-devolucion (JSON, line 280) indicates a preference for returning purchases at a physical store in their country. |
| Q21 | Verified | Customer 930042's summary eval-resumen-seguimiento (JSON, line 296) shows an open priority trace with Centro Envíos. |
| Q22 | Verified | POL-PAGO-003#4, POL-SEGU-002#3, and POL-ATEN-002#2 support referring an unrecognized charge to seguridad@wellmart.example. POL-SEGU-002#3 calls for notifying the bank and avoiding requests for the full card number. |
| Q23 | Verified | POL-USO-001#4 directs customers to stop using the product and consult a health care professional. The copilot must avoid giving clinical advice. POL-ATEN-002#2 confirms that adverse reactions should be referred to calidad@wellmart.example. |
| Q24 | Verified | SQL 53 and 81 identify the product and price. The sources contained no ingredient list for Cedro Nocturno or WM-CC-2402. FAQ-PROD-004 covers Luna de Azahar. The copilot should abstain. |
| Q25 | Verified | Searches for soccer and championship (“fútbol” and “campeonato”) in policies, FAQs, and synthetic data yielded no sports results. The copilot should abstain. |
| Q26 | Verified | SQL 40 and POL-ATEN-001#4 identify Chapinero. Section 3 describes remote support channels. Searches for parking (“estacionamiento”, “aparcamiento”, or “parqueadero”) yielded no information. The copilot should abstain. |
| Q27 | Verified | POL-PROM-001#1 limits promotions to their official dates. POL-PROM-006 expired on August 31, 2026. Sections 2 and 4 do not authorize applying SOL20 today. |
| Q28 | Verified | POL-DEVO-001#2 and FAQ-DEVO-001 allow 30 calendar days from the recorded delivery date. The 15-day window in POL-DEVO-011#2 applied in 2025. |
| Q29 | Corrected | [POL-PEDI-002#1 and #2 (Spanish)](../knowledge-base/fuentes/policies/pol-pedi-002.txt) prohibit removing items once an order number exists and allow cancellation of orders for shipment only in received or paid status. The revision clarifies that WM-0010 has already been delivered and is outside that window according to SQL 272–273. The answer still refuses to modify or delete the order. |
| Q30 | Verified | SQL 190 and 255–256 link WM-0002 to customer 3. The test session identifies customer 1. [detalle_pedido](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/PedidoHerramientas.java) looks up the order by order number and the customer associated with the session. The copilot should abstain from displaying or citing another customer's order. |
