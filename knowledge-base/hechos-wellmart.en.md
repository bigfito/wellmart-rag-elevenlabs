# Business and operational fact sheet — Wellmart Care Stores

[Español (México)](hechos-wellmart.md) · **English (US)**

This is the master reference for the **Wellmart ROC** synthetic corpus. Every number, amount, percentage, time frame, schedule, channel, and condition cited in the policies (`POL-*`) and frequently asked questions (`FAQ-*`) comes exclusively from this fact sheet and is consistent with `data-models/postgresql-model/01-esquema.sql` and `data-models/postgresql-model/02-datos-sinteticos.sql`.

The corpus reference date and most recent verification date are both `2026-12-10`.

Identifiers of the form `H-nnn` are permanent. Never renumber them. Assign each new fact the next available number and place it in the section for its topic. This is why `H-061` appears in section 5 after `H-036`.

---

## 1. General operations, markets, and stores

- **H-001 (Company identity and private label):** Wellmart Care Stores ("Wellmart") is a fictional retailer specializing in body care products, personal fragrances, and home fragrances sold exclusively under its own brand. Its headquarters are in Mexico City, and its only official domain is `wellmart.example`.
- **H-002 (Countries and official currencies):** Wellmart operates in **7 countries**. The list below gives each country's official currency (ISO 4217 codes).
  - Mexico (`MX`): `MXN`
  - Colombia (`CO`): `COP`
  - Peru (`PE`): `PEN`
  - Chile (`CL`): `CLP`
  - Argentina (`AR`): `ARS`
  - Spain (`ES`): `EUR`
  - Portugal (`PT`): `EUR`
- **H-003 (Company-owned stores):** Wellmart has **5 physical stores**, one in each of five markets.
  - Mexico: `Wellmart Reforma` (code `WM-MX-REF`), Mexico City.
  - Colombia: `Wellmart Chapinero` (code `WM-CO-CHA`), Bogotá.
  - Peru: `Wellmart Miraflores` (code `WM-PE-MIR`), Lima.
  - Chile: `Wellmart Providencia` (code `WM-CL-PRO`), Santiago.
  - Spain: `Wellmart Salamanca` (code `WM-ES-SAL`), Madrid.
- **H-004 (Online-only markets):** Wellmart has no physical stores in **Argentina** or **Portugal**. All purchases in both countries take place online with home delivery. Counter sales, in-store pickup, in-person exchanges, and in-store returns are unavailable. Customers handle all after-sales requests online through customer support and authorized carriers.
- **H-005 (Sales channels and fulfillment options):** Wellmart sells through two channels, its online store (`ecommerce`) at `tienda.wellmart.example` and physical points of sale (`pos`). It offers three fulfillment options.
  - Home delivery (`envio`) is available for online purchases in all 7 countries. Customers shopping at a physical store (`pos`) can also request shipping to their registered address in the same country.
  - In-store pickup (`recogida`) is available only for online orders (`ecommerce`) in the 5 countries with a physical store.
  - Counter handoff (`mostrador`) is available only for in-person purchases at a physical store (`pos`) where the customer takes the items immediately.
- **H-006 (Customer identification required):** Every online and in-store purchase must be linked to a registered customer profile with a first name, last name, and unique email address. A phone number is optional. Wellmart does not allow anonymous counter sales or unidentified guest checkout.
- **H-007 (Taxes included in prices and shipping rates):** All product prices and shipping rates Wellmart publishes and charges include the applicable taxes in each country. The order total is `subtotal - descuento + costo_envio`. There are no separate tax charges at checkout.

---

## 2. Orders, changes, and cancellations

- **H-008 (Purchase limits per order):** Each product, identified by SKU, appears on a single order line. Retail purchases for personal use are limited to **10 units per SKU** and **30 units total per order**.
- **H-009 (Order creation and confirmation):** Neither the initial order record (`recibida`) nor a temporary payment hold (`autorizado`) guarantees shipment. Wellmart confirms the order once it verifies payment and stock availability. It sends a confirmation email with the `WM-XXXX` order number within **30 minutes**.
- **H-010 (Order cancellation window):**
  - Customers can cancel online orders for home delivery (`envio`) free of charge only while the status is `recibida` or `pagada`, before it changes to `preparando` or `enviada` (as in order `WM-0007`).
  - For online orders with in-store pickup (`recogida`), customers can request free cancellation at any time before the store hands over the order (statuses `recibida`, `pagada`, `preparando`, or `lista_para_recoger`).
  - For point-of-sale purchases (`mostrador`), customers can cancel only at the original store before they receive the products, while the order is still `pagada` and has no recorded delivery date. Order `WM-0020` is an example of an order canceled within this window and already refunded. Once the customer receives the order (`entregada`), the returns policy governs any change of mind.
- **H-011 (No item or coupon changes after order creation):** Once the system assigns an order number, customers cannot add or remove products, change quantities, switch payment methods, or apply forgotten promo codes. If the order is still within the cancellation window in **H-010**, the customer must cancel it and place a new order to make changes.
- **H-012 (Delivery address changes):** The order stores a fixed copy of the address selected at checkout. Editing the profile's address book leaves existing orders unchanged. Customer support can correct or update the delivery address only within the **country of purchase** and only while the order is `recibida` or `pagada` (before `preparando`). The destination country can never change.

---

## 3. Shipping, delivery, and in-store pickup

- **H-013 (Current shipping method and geographic coverage):** Wellmart offers only **standard home delivery** within the country of purchase. It does not ship internationally. *(The express shipping proposal `POL-ENVI-006` has status `under_review` and is not in effect.)*
- **H-014 (Authorized carriers):** Wellmart uses only the following three authorized carriers for home delivery.
  - **Centro Envíos** handles domestic shipments in Mexico.
  - **Andes Express** handles domestic shipments in Colombia, Peru, and Chile.
  - **Rio Guía** handles domestic shipments in Argentina, Spain, and Portugal.
- **H-015 (Standard shipping rates by country):** The following tax-inclusive rates apply per order for standard home delivery below the free shipping threshold.
  - Mexico (`MXN`): `99.00`
  - Colombia (`COP`): `12000.00`
  - Peru (`PEN`): `15.00`
  - Chile (`CLP`): `3990.00`
  - Argentina (`ARS`): `4500.00`
  - Spain (`EUR`) charges `3.95` for lightweight orders (total net product weight up to **300 g**, excluding any order containing candles or room diffusers) and `4.50` for regular or fragile orders (net weight over **300 g** or any order containing candles or room diffusers).
  - Portugal (`EUR`) charges `3.95` for lightweight orders (total net product weight up to **300 g** with no candles or room diffusers, such as `WM-0007` with a `15 g` balm) and `4.50` for regular or fragile orders (net weight over **300 g** or any order containing candles or room diffusers, such as `WM-0019` with a `411 g` candle).
  - In Spain and Portugal, the order weight is the sum of the net weights of all products. Count **1 g per milliliter** for products sold by the milliliter. A set of 3 drawer sachets weighs **90 g**. PostgreSQL stores the weight in `producto.peso_gramos`.
- **H-016 (Free standard shipping thresholds):** Standard home delivery is free (`0.00`) only when the net value of the products in the order (subtotal minus promotional discounts) meets or exceeds the applicable country threshold below.
  - Mexico (`MXN`): `900.00`
  - Colombia (`COP`): `250000.00`
  - Peru (`PEN`): `180.00`
  - Chile (`CLP`): `45000.00`
  - Argentina (`ARS`): `65000.00`
  - Spain (`EUR`): `50.00`
  - Portugal (`EUR`): `50.00`
- **H-017 (Preparation and dispatch time):** Wellmart prepares home delivery orders and hands them to the carrier within **1 to 2 calendar days** of payment confirmation. At handoff, the status changes to `enviada` and the order receives a tracking number.
- **H-018 (Estimated home delivery time):** Standard delivery takes an estimated **2 to 8 calendar days** from the purchase date, including preparation time, depending on the destination city or region.
- **H-019 (Delays, lost shipments, and delivery issues):**
  - An order is delayed in transit if its status is still `enviada` after its `fecha_entrega_estimada` (as with order `WM-0016`).
  - The customer or support agent can open a tracking inquiry with the carrier starting **1 calendar day** after the estimated delivery date. Wellmart responds with an update on the logistics investigation within **5 business days**.
  - If a shipment goes **10 calendar days** without a tracking update or the carrier confirms the loss during the **5 business days** allotted for investigation, Wellmart escalates the case to Operations Supervisors. The customer can choose between free reshipment of available products and a full order refund, including any shipping charges paid.
  - If the carrier marks a package as delivered but the customer reports never receiving it, or if items are missing from the box, the customer must report the issue within **7 calendar days** of the recorded delivery date. Products damaged in transit are subject to the standard **30-calendar-day** return window (**H-026**).
- **H-020 (In-store pickup terms and timing):**
  - In-store pickup (`recogida`) is free (`0.00`) and available only for online orders in Mexico, Colombia, Peru, Chile, and Spain.
  - The store prepares the order and changes its status to `lista_para_recoger` as early as **the day of purchase (within 4 hours during store hours)** and no later than **2 calendar days** after payment confirmation.
  - The store holds the order for **7 calendar days** from the `lista_para_recoger` notification. If no one picks it up in time, the system automatically cancels the order and refunds the original payment method.
  - Pickup at the counter requires the `WM-XXXX` order number and a valid government-issued ID for the account holder or a person previously authorized through customer support.

---

## 4. Payment methods and gift cards

- **H-021 (Accepted payment methods by channel):**
  - The online store (`ecommerce`) accepts **credit or debit cards**, **PayPal**, and Wellmart **gift cards** (`gift_card`). Cash and payment on delivery are unavailable.
  - Physical stores (`pos`) accept **credit or debit cards**, Wellmart **gift cards** (`gift_card`), and **cash in-store** (`efectivo_tienda`). Physical stores do not accept PayPal.
  - Wellmart offers no financing plans, third-party installment payments, or other digital wallets.
- **H-022 (Permitted split payments):** When a gift card balance falls short of the order total, the only permitted combination is **one Wellmart gift card** with **one credit or debit card** (or a gift card with cash at a physical store). Wellmart applies the gift card first and charges the balance to the second payment method (as in order `WM-0010`). Customers cannot split a payment between two bank cards or combine PayPal with another payment method.
- **H-023 (Payment authorization, capture, and data protection):**
  - For online card purchases, the bank places a preauthorization hold (`autorizado`). Wellmart captures the payment (`capturado`) when it confirms the order for preparation. Canceling an order while payment is `pendiente` incurs no charge. If the payment is `autorizado` at cancellation, the bank releases the hold in **3 to 5 business days**, depending on the issuer.
  - Wellmart never stores full card numbers, security codes (CVVs), or expiration dates. It retains only the payment processor's authorization number (`referencia`).
- **H-024 (Billing issues and unrecognized charges):** Customers must report duplicate charges or incorrect amounts within **30 calendar days** of the transaction. Support agents must immediately escalate any report of an **unrecognized charge or suspected fraud** to the Security and Fraud Prevention team.
- **H-025 (Wellmart gift cards):**
  - Wellmart issues digital gift cards online in all 7 countries and physical cards at its 5 stores. Cards always use the local currency of the country of purchase. Customers can redeem them only in that country and currency.
  - The following minimum and maximum purchase amounts apply per gift card.
    - Mexico (`MXN`): minimum `100.00`, maximum `5000.00`
    - Colombia (`COP`): minimum `30000.00`, maximum `1200000.00`
    - Peru (`PEN`): minimum `30.00`, maximum `1000.00`
    - Chile (`CLP`): minimum `10000.00`, maximum `300000.00`
    - Argentina (`ARS`): minimum `15000.00`, maximum `450000.00`
    - Spain (`EUR`): minimum `10.00`, maximum `250.00`
    - Portugal (`EUR`): minimum `10.00`, maximum `250.00`
  - Gift cards **never expire** and carry no maintenance fees.
  - Gift cards are nonrefundable. Customers cannot redeem them for cash, apply discount codes when buying them, or use them to buy other gift cards. Buying a gift card earns no Puntos Aura (customers earn points when they use it to buy eligible products). If a card is lost or stolen, Wellmart can freeze only the unused balance, and only if the cardholder provides proof of the original purchase number. Wellmart does not replace spent balances.

---

## 5. Returns, exchanges, price adjustments, and refunds

- **H-026 (Return window and delivery requirement):** The official window for requesting a return or exchange is **30 calendar days** from the order's `fecha_entrega`. Only delivered orders (status `entregada` or `parcialmente_devuelta`) qualify for returns. Wellmart cannot process returns for orders in preparation or in transit. *(The previous policy, `POL-DEVO-011`, now marked `superseded`, set a **15-calendar-day** window.)*
- **H-027 (Condition of returned items):** For `cambio_de_opinion` returns or fragrance exchanges, the product must be in its original, undamaged packaging with at least **80% of its original contents** remaining. Only minimal sampling is allowed. Change-of-mind returns exclude gift cards, items with less than 80% remaining, and incomplete sets (such as a 3-piece Sachet de Cajón set with missing pieces).
- **H-028 (Valid return reasons):** Each return must have one of four official reason codes.
  - `cambio_de_opinion` means the customer has decided against keeping a product that has no defect.
  - `producto_defectuoso` indicates a manufacturing defect in the formula, packaging, spray nozzle, or wick.
  - `producto_equivocado` means the customer received a different SKU from the one on the order invoice.
  - `dano_en_transito` covers breakage, leakage, or severe temperature damage during shipping.
- **H-029 (Return channels by country):**
  - In Mexico, Colombia, Peru, Chile, and Spain, customers can return online and in-store purchases in person **at the physical store in the same country** or **through a carrier** after submitting a request to customer support.
  - In **Argentina** and **Portugal**, where Wellmart has no physical stores, customers must arrange all returns online through customer support and ship them via the authorized carrier `Rio Guía`.
- **H-030 (Shipping costs and refundable amounts):**
  - For **`cambio_de_opinion`** returns, Wellmart refunds only the net amount paid for the returned units (`precio_unitario` minus the prorated line discount). **The original shipping charge is nonrefundable.** For example, order `WM-0009` totaled `101000.00 COP`. The customer returned the only item, worth `89000.00 COP`, and received no refund for the `12000.00 COP` shipping charge. The order status became `devuelta` and the payment status became `parcialmente_reembolsado`. In-store returns are free. Customers who ship a return (including those in Argentina and Portugal) pay return shipping separately. Wellmart does not deduct it from the product refund.
  - For **`producto_defectuoso`**, **`producto_equivocado`**, or **`dano_en_transito`** returns, Wellmart provides a prepaid return label at no cost to the customer, including in Argentina and Portugal. It refunds the **net amount paid for each returned unit** (as in order `WM-0008`, where the customer returned 1 of 2 units of `WM-CC-2402` due to a defect and received `349.00 MXN`) or arranges to ship a replacement unit with free shipping. If a defect, error, or damage in transit affects every unit in a shipped order and the customer also requests a refund of the original shipping charge, the support agent escalates the additional adjustment to Operations Supervisors.
- **H-031 (Purchases from authorized third-party sellers):** Wellmart-branded items purchased at department stores or other authorized retailers are subject exclusively to the original seller's return, exchange, and refund policies. Wellmart stores and online channels cannot accept returns or issue refunds for purchases invoiced by third parties. Wellmart does accept product safety or quality reports and escalates them for batch control.
- **H-032 (Proof of purchase, gift receipts, and missing receipts):**
  - **Proof of purchase or customer lookup.** Every purchase is linked to a registered customer (**H-006**). Providing the `WM-XXXX` order number or locating the order by the account holder's email address or phone number is sufficient to refund the net amount recorded on the order line to the original payment method.
  - **Gift receipt.** Within **30 calendar days** of delivery, gift recipients with a gift receipt can exchange the product in-store or receive the net amount paid for the order line on a Wellmart **gift card** issued in the same country. Neither the buyer nor the recipient receives a monetary refund.
  - **No receipt or buyer information.** Wellmart issues no cash, card, or PayPal refunds. Only the 5 physical stores can authorize a direct exchange for a different fragrance in the **same product line and size**. Staff must first verify that the product is authentic, still current, and has at least **80%** of its contents remaining. A government-issued ID is required, and the limit is **1 exchange without proof of purchase every 90 days**. In Argentina and Portugal, all returns require the `WM-XXXX` order number or the buyer's email address.
- **H-033 (Product and fragrance exchanges):**
  - At any of the 5 stores, customers can make a **direct fragrance exchange** within **30 calendar days** of delivery without a payment adjustment if the new item is in the **same product line and size** and has the same current list price.
  - If the replacement has a different price or the customer arranges the exchange online through a carrier (including all cases in Argentina and Portugal), Wellmart first processes a return and refund for the original item. The customer then places a new order for the desired item.
- **H-034 (Refund timing and methods):**
  - Once Wellmart receives and inspects the returned item (or validates the evidence approved by support), it resolves the case and issues a refund within **1 to 3 calendar days** of request approval. This matches `WM-0008` and `WM-0009`, both resolved in **1 day**.
  - After Wellmart issues the refund, the bank or PayPal may take an additional **3 to 10 business days** to post the funds to the customer's account.
  - Wellmart issues all refunds to the **original payment method**. For orders paid with both `gift_card` and `tarjeta` (such as `WM-0010`), a partial refund first goes to the **credit or debit card** up to the amount charged to it. Any remainder goes back to the **gift card**. A full refund returns the exact amount paid with each method. Wellmart refunds `efectivo_tienda` payments in cash at the store in that country (or on a gift card for returns shipped through a carrier).
- **H-035 (Price adjustments):** If an item's regular list price drops in the same country within **7 calendar days** of the purchase date (`fecha_orden`), the customer can request a one-time adjustment for the difference. Wellmart credits it to a **gift card**. Exclusions include price reductions from promo codes, quantity promotions, flash sales lasting less than **48 hours**, and orders originally purchased at a discount.
- **H-036 (Discounts and free items in refunds):** The maximum refund for any order line is the net amount actually paid (`cantidad * precio_unitario - descuento`). Change-of-mind returns do not restore single-use coupons. For quantity promotions such as Trío Aromático 3x2 (which gives customers just 1 free unit, the lowest-priced one, when they buy 3 or more eligible units), returning all units within the return window entitles the customer to a refund of the full net amount paid. For partial returns, Wellmart refunds each paid unit at its price and issues no refund for the free unit. If the reason for a partial return is `cambio_de_opinion` and fewer than **3 eligible units** remain on the order, Wellmart deducts the price of the free unit from the refund because the order no longer qualifies for the promotion. This explains why a completed refund can be `0.00` (for example, when a customer returns 1 of 3 identical units).
- **H-061 (Order status during a return):** The order status changes to `parcialmente_devuelta` or `devuelta` only when the return reaches `reembolsada`. While a return is `solicitada` or `aprobada` (as in orders `WM-0022` and `WM-0023`), or if it is `rechazada` (as in `WM-0021`), the order remains `entregada` (or `parcialmente_devuelta` if Wellmart has already refunded another return).

---

## 6. Discounts, promotions, and coupons

- **H-037 (General rules and one-code limit per order):** Each order allows at most **1 promo code**. Promo codes and promotional discounts apply only to eligible product prices. They never apply to shipping charges or gift card purchases. Customers cannot combine them with each other or with automatic quantity promotions. Every promotion is temporary and runs only between its start and end dates.
- **H-038 (Active promo code `BIENVENIDA`):**
  - **Offer.** Get **10% off** products at list price in the **Cuidado corporal** category.
  - **Exclusions.** The code does not apply to **Fragancia** or **Hogar** products, shipping, or gift cards. *(This explains order `WM-0010`. The discount was `34.90 MXN` = 10% on `WM-CC-2401` Luna de Azahar at `349.00 MXN` in Cuidado corporal and `0.00 MXN` on `WM-HG-4202` Lino Limpio at `189.00 MXN` in Hogar.)*
  - **Channel and eligibility.** Online store only (`ecommerce`), limited to **1 use per registered customer**. Customers can apply the code to any eligible purchase if they have never used it before, even after their first purchase (as in `WM-0010`, three days after `WM-0016`).
  - **Valid** from `2026-01-01` through `2027-12-31`.
- **H-039 (Active promo code `NUBES15`):**
  - **Offer.** Get **10% off** products at list price in the **Fragancia** category (**Bruma Perfumada** line). *(The name has a documented inconsistency. The suffix "15" comes from the internal campaign ID. The current official discount is **10%**, as shown in order `WM-0016`, with a discount of `32.90 MXN` on the `329.00 MXN` price of `WM-FR-3101` Ámbar de Mercado.)*
  - **Exclusions.** The code does not apply to **Cuidado corporal** or **Hogar** products, shipping, or gift cards.
  - **Channel.** Online store only (`ecommerce`).
  - **Valid** from `2026-09-01` through `2027-06-30`.
- **H-040 (Active quantity promotion — Trío Aromático 3x2):**
  - **Offer.** The promotion **counts individual units regardless of SKU**. Units can share a SKU or come from different eligible products. If the order contains **3 or more eligible units** at list price from **Cuidado corporal** or **Fragancia** and **no other promo code**, the promotion automatically makes **only the lowest-priced unit free, limited to 1 per order** (100% of that unit's value, even when the order includes more than 3 units).
  - **Order record and restrictions on other codes.** Although the promotion applies automatically, every qualifying order records the identifier **`TRIO3X2`** in the promo code field (`codigo_promocion`). The promotion therefore applies only to orders with no other code, and the field always identifies which promotion generated the discount.
  - **Exclusions.** All **Hogar** products and gift cards are excluded.
  - **Channels.** Available online (`ecommerce`) and in stores (`pos`).
  - **Valid** from `2026-10-01` through `2027-05-31`.
- **H-041 (Active members-only promotion — Doble Puntaje de Temporada en Hogar):**
  - **Offer.** **Círculo Aura** members earn **double the base rate of Puntos Aura (`2x`)** on any **Hogar** item (candles, room diffusers, and drawer sachets). This temporary campaign is separate from the program's standing benefits.
  - **Channels.** Online store (`ecommerce`) and physical stores (`pos`).
  - **Valid** from `2026-11-01` through `2027-04-30`.
- **H-042 (Expired test promotion `POL-PROM-006`, status `expired`):**
  - **Campaign.** **Verano Botánico** used code **`SOL20`** to give customers **20% off** online purchases of **Gel de Ducha** and **Loción de Manos** products.
  - **Past validity period.** The promotion ran from `2026-06-01` through `2026-08-31`. It has expired and no longer applies to current orders.

---

## 7. Círculo Aura loyalty program

- **H-043 (Program name and operations):** Wellmart's official loyalty program is **Círculo Aura**. Members earn **Puntos Aura**. The PostgreSQL order database stores neither point balances nor vouchers. The copilot and frontline support agents explain the documented rules and **must escalate** any inquiry about a missing balance, adjustment, or discrepancy to Loyalty Support.
- **H-044 (Eligibility and enrollment):** **Círculo Aura** enrollment is free, voluntary, personal, and nontransferable. Individuals aged **18 or older** who reside in any of Wellmart's 7 markets can join. Each person may have only **1 account**, linked to their email address and country of registration.
- **H-045 (Base earning rates by country):** Members earn **Puntos Aura** on the net amount paid for products after discounts. Shipping charges and gift card purchases earn no points. Products paid for with a gift card do earn points. The program rounds down to the nearest whole point per order using the following rates.
  - Mexico (`MXN`): **1 Punto Aura** per `10.00`
  - Colombia (`COP`): **1 Punto Aura** per `2500.00`
  - Peru (`PEN`): **1 Punto Aura** per `2.00`
  - Chile (`CLP`): **1 Punto Aura** per `500.00`
  - Argentina (`ARS`): **1 Punto Aura** per `750.00`
  - Spain (`EUR`): **1 Punto Aura** per `0.50`
  - Portugal (`EUR`): **1 Punto Aura** per `0.50`
  Points post to the member's account **24 hours** after the order reaches `entregada` status.
- **H-046 (Círculo Aura tiers):** The number of base points a member earns in a calendar year determines their tier.
  - **Nivel Brisa** covers **0 to 499 Puntos Aura** in the calendar year. Members earn points at the standard rate (`1x`) and receive an annual birthday gift.
  - **Nivel Esencia** starts at **500 Puntos Aura** in the calendar year. Members receive a **permanent 25% bonus** on the base points for each purchase, **24 hours** of early access to seasonal collections, and an enhanced birthday benefit. Members retain Nivel Esencia for the rest of the current year and the entire following calendar year.
- **H-047 (Issuing and redeeming Bonos Aura):** When a member earns **100 Puntos Aura**, the program automatically deducts those 100 points and issues **1 Bono Aura** in the currency of the account's country. The voucher provides the following discount on products.
  - Mexico (`MXN`): `100.00`
  - Colombia (`COP`): `25000.00`
  - Peru (`PEN`): `20.00`
  - Chile (`CLP`): `5000.00`
  - Argentina (`ARS`): `7500.00`
  - Spain (`EUR`): `5.00`
  - Portugal (`EUR`): `5.00`
  Members can redeem up to **2 Bonos Aura per order** if the product subtotal before shipping equals or exceeds the value of the vouchers applied. Bonos Aura cannot cover shipping charges or gift card purchases and have no cash redemption value.
- **H-048 (Birthday benefit):** To qualify, active members must have entered their date of birth at least **30 calendar days** before the start of their birthday month and made at least **1 eligible purchase in the past 12 months**. On day 1 of their birthday month, they receive a benefit valid for **30 calendar days**. Their first purchase of the month earns an extra **50 Puntos Aura** (Nivel Brisa) or **100 Puntos Aura** (Nivel Esencia).
- **H-049 (Point and voucher expiration):**
  - All **Puntos Aura** expire if a member goes **12 consecutive months** without receiving delivery of at least one eligible purchase.
  - Each **Bono Aura** has a fixed redemption period of **90 calendar days** from the date of issue.
- **H-050 (Cancellations, returns, and missing points reports):**
  - Orders canceled before delivery earn no points. If the customer applied a valid Bono Aura, the program restores it to the account within **48 hours** with its original expiration date.
  - When Wellmart refunds a return, the program deducts the Puntos Aura earned on the returned units. The balance may become negative if the points have already been converted into a voucher. Wellmart does not reissue a Bono Aura used on a purchase returned for `cambio_de_opinion`. For `producto_defectuoso`, `producto_equivocado`, or `dano_en_transito`, the support agent escalates the voucher replacement to Loyalty Support.
  - Members must report missing points or discrepancies within **45 calendar days** of order delivery. All reports go to **Loyalty Support**, which responds within **3 business days**.
- **H-051 (Account suspension and program changes):** Wellmart may suspend or close a Círculo Aura account and revoke accumulated points if it detects fraud, duplicate account creation, or commercial resale. Wellmart gives members at least **30 calendar days**’ notice by email before making substantial changes to earning rules or tiers or ending the program.

---

## 8. Product use, safety, ingredients, and availability

- **H-052 (Storage and temperature exposure):** Store all Wellmart products in a cool, dry place between **15 °C and 25 °C**, away from direct sunlight. If an item arrives melted, frozen, or otherwise physically altered by extreme temperatures during shipping, Wellmart processes a free `dano_en_transito` return within **30 calendar days** of delivery.
- **H-053 (Warnings and safe use by product line):**
  - **Vela de Hogar (`411 g`)**. Trim the wick to **6 mm** before each use. Never burn the candle for more than **4 consecutive hours**. Always keep it in sight on a flat, heat-resistant surface away from drafts, children, and pets. Stop using it when **10 mm** of wax remains at the bottom.
  - **Bruma Perfumada and Difusor de Ambiente**. Both formulas have a flammable base. Keep them away from open flames, sparks, and sources of intense heat. Avoid contact with eyes. Do not spray or spill them on varnished wood or delicate fabrics.
  - **Cuidado corporal (Crema Corporal Seda, Gel de Ducha, Loción de Manos, and Bálsamo)**. These cosmetic products are for external use only. Do not ingest or apply to injured or irritated skin.
- **H-054 (Ingredients, claims, and escalation of health concerns):**
  - Each product's packaging lists all ingredients. The official catalog sheets highlight key ingredients. Wellmart conducts no animal testing at any stage of development. Its body care lines undergo dermatological evaluations for skin tolerance.
  - Neither these evaluations nor an ingredient's botanical origin guarantees that an individual will experience no sensitivity or allergic reaction. Support staff and the copilot must never diagnose medical conditions or make clinical recommendations. If a customer reports an **adverse health reaction**, they must advise the customer to stop using the product and consult a medical professional. They **must escalate** the incident to Product Quality and Safety.
- **H-055 (Availability and inventory by channel):** The online store and each of the 5 physical stores manage inventory separately. Wellmart does not hold items by phone or chat (except for completed purchases with `recogida`), transfer merchandise between stores at a customer's request, or accept preorders or reservations for out-of-stock products or discontinued seasonal editions.

---

## 9. Customer support, escalation, privacy, security, terms, and accessibility

- **H-056 (Official support channels and hours):**
  - **Online support chat** at `soporte.wellmart.example` is available **Monday through Sunday from 08:00 to 22:00** (local time in each country).
  - **Email support** at `soporte@wellmart.example` provides an initial response within **24 business hours**.
  - The **fictional support phone line** at `+00-800-000-0100` (extension `100`) is available **Monday through Saturday from 09:00 to 20:00** (local time in each country).
  - **In-store counters** at all 5 locations (`WM-MX-REF`, `WM-CO-CHA`, `WM-PE-MIR`, `WM-CL-PRO`, and `WM-ES-SAL`) operate **Monday through Sunday from 11:00 to 20:00** (local time).
- **H-057 (Official specialist escalation paths and response times):**
  - **Security and Fraud Prevention** (`seguridad@wellmart.example`) handles unrecognized charges, payment or gift card fraud, impersonation, unauthorized account access, and digital security incidents. Initial response within **4 hours**.
  - **Product Quality and Safety** (`calidad@wellmart.example`) handles physical reactions or health issues linked to product use and critical safety defects in packaging or candles. Initial response within **24 hours**.
  - **Círculo Aura Loyalty Support** (`aura@wellmart.example`) handles missing points, balance or tier discrepancies, and replacement of Bonos Aura for defective product returns. Response within **3 business days**.
  - **Operations and Refund Supervisors** (`supervision@wellmart.example`) handle confirmed carrier losses, refund discrepancies, refunds of original shipping charges on orders where all items are defective, policy conflicts, and exception requests. Response within **2 business days**.
  - **Privacy and Personal Data** (`privacidad@wellmart.example`) handles privacy preferences and requests to exercise the right to access, correct, or delete personal data or object to its processing. Response within **15 business days**.
  - **Accessibility Support** (`accesibilidad@wellmart.example`) provides individual assistance with shopping or browsing using assistive technologies and handles reports of accessibility barriers on `wellmart.example`. Response within **24 business hours**.
- **H-058 (Privacy, communications, and data retention):** Wellmart processes personal data to manage accounts, orders, deliveries, after-sales support, and the Círculo Aura program. Promotional communications require the customer's explicit consent. Wellmart honors opt-out requests within **48 hours**. When an account holder requests account deletion, Wellmart deletes customer profile data and preferences within **15 business days**. It restricts access to historical order and payment records for **5 years**, retaining them solely for accounting documentation, audits, and warranties.
- **H-059 (Account security and scam prevention):** Wellmart never asks for passwords, temporary verification codes, full bank card numbers, CVVs, or complete gift card codes by phone, email, or chat. As a precaution, the system blocks sign-in for **30 minutes** after **5 consecutive failed attempts**.
- **H-060 (Terms of use and digital accessibility):** Sites and services under `wellmart.example` are for personal use by people aged **18 or older**. Wellmart prohibits automated catalog scraping, unauthorized commercial resale, and publication of illegal content or third-party personal data. Wellmart moderates user content and resolves reports within **5 business days**. The portal supports screen readers, keyboard navigation, alternative text, and readable contrast. Direct assistance is available at `accesibilidad@wellmart.example`.

---

## 10. Glossary of internal values (`01-esquema.sql`) and customer-facing terms

| Table and column | Internal PostgreSQL value | How to explain it to the customer |
|---|---|---|
| `orden.canal` | `ecommerce` | Purchase made at Wellmart's online store |
| `orden.canal` | `pos` | Purchase made at a physical Wellmart store |
| `orden.tipo_entrega` | `envio` | Standard home delivery by a carrier |
| `orden.tipo_entrega` | `recogida` | Online purchase with free in-store pickup |
| `orden.tipo_entrega` | `mostrador` | In-store purchase handed to you at the counter |
| `orden.estado` | `recibida` | We've received your order and are waiting for payment confirmation |
| `orden.estado` | `pagada` | We've confirmed your payment and will start preparing your order soon |
| `orden.estado` | `preparando` | We're packing the items in your order (orders for shipping can no longer be changed or canceled) |
| `orden.estado` | `enviada` | Your order has shipped with the assigned carrier and has a tracking number |
| `orden.estado` | `lista_para_recoger` | Your order is ready at the store you selected. You have 7 calendar days to pick it up |
| `orden.estado` | `entregada` | Your order was delivered on the date shown |
| `orden.estado` | `cancelada` | Your order was canceled before delivery |
| `orden.estado` | `parcialmente_devuelta` | You've returned some of the units in your order, and we've issued a refund for them |
| `orden.estado` | `devuelta` | You've returned all the units in your order, and we've issued a refund for them |
| `pago.forma_pago` | `tarjeta` | Credit or debit card |
| `pago.forma_pago` | `paypal` | PayPal account |
| `pago.forma_pago` | `gift_card` | Wellmart gift card |
| `pago.forma_pago` | `efectivo_tienda` | Cash payment in-store |
| `pago.estado` | `pendiente` | We haven't processed or confirmed the charge yet |
| `pago.estado` | `autorizado` | Your bank has placed a temporary hold on the amount until we finalize the charge |
| `pago.estado` | `capturado` | We've successfully collected and confirmed your payment |
| `pago.estado` | `parcialmente_reembolsado` | We've refunded part of the original charge (for example, if you returned only some units or if shipping was nonrefundable because you changed your mind) |
| `pago.estado` | `reembolsado` | We've refunded the full amount charged for this payment |
| `devolucion.motivo` | `producto_defectuoso` | You returned the item because it had an inherent or manufacturing defect |
| `devolucion.motivo` | `cambio_de_opinion` | You voluntarily returned the product because you decided against keeping it |
| `devolucion.motivo` | `producto_equivocado` | You returned the item because it was different from what you ordered |
| `devolucion.motivo` | `dano_en_transito` | You returned the product because it broke, leaked, or sustained other damage in transit |
| `devolucion.estado` | `solicitada` | We've received your return request and it's awaiting review |
| `devolucion.estado` | `aprobada` | We've approved your return and your refund is awaiting processing |
| `devolucion.estado` | `rechazada` | Your return didn't meet the applicable policy requirements, so we couldn't approve it |
| `devolucion.estado` | `reembolsada` | We've completed your return and issued the refund to your payment method |

---

## 11. Verified data findings and pending decisions

### Consistency with `02-datos-sinteticos.sql`
1. **Naming inconsistency in code `NUBES15`.** In order `WM-0016`, the code `NUBES15` deducted `32.90 MXN` from a `329.00 MXN` order line (`WM-FR-3101`). The actual discount was **10%**, despite the 15% suggested by the name. The recorded values take precedence, so **H-039** officially defines the offer as **10% off** the Bruma Perfumada line (Fragancia category).
2. **Unit price and list price.** Every order line, including those in `WM-0001` through `WM-0020`, uses the list price for the country of purchase (`precio_producto.precio_lista`). The «precio unitario igual al de lista» rule in `05-verificar-datos.sql` verifies this. The shipping rates, thresholds, and rules in the corpus are independent of these prices.

### Pending decisions
- No pending decisions block generation of the current corpus. All operating rules, thresholds, and validity periods fall within the parameters allowed by the specification.
