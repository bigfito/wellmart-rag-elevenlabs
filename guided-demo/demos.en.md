# Wellmart ROC demos

[Español (México)](demos.md) · **English (US)**

These two Spanish-language videos are designed for silent viewing. Neither has an audio track, human or synthetic narration, music, or sound effects. Adolfo Orozco does not speak in either video. You can follow the action on screen, read the short Spanish captions, or use the accessible text guide for each video.

Wellmart ROC is an academic project that provides a copilot for a fictional retailer. The customers, orders, and sample responses are synthetic. Both verified MP4 masters are distributed outside Git. This overview includes links to the guides and sanitized screenshots.

| Video | Master file (distributed outside Git) | Format and audio tracks | Measured duration | SHA-256 hash | Accessible text guide |
|---|---|---|---:|---|---|
| **1 · Executive** (Spanish) | `wellmart-roc-demo-ejecutiva.mp4` | `1920 × 1080`, `30 fps`, `H.264 / yuv420p`, `0` audio tracks | `117 s` (`01:57`) | `44e117532e6a5e9dd9681e5a0435ffa76d4f3c8ffcfdb2295f24f6469cd25f77` | [Executive guide](guia-textual-ejecutiva.en.md) |
| **2 · Technical** (Spanish) | `wellmart-roc-demo-tecnica.mp4` | `1920 × 1080`, `30 fps`, `H.264 / yuv420p`, `0` audio tracks | `592 s` (`09:52`) | `3534562e7a1d56707d7bf15b947e79a86a3836494d9ba7c0b62f8c4cfaf51992` | [Technical guide](guia-textual-tecnica.en.md) |

## The opening example in both videos

A customer who bought an item online 35 days ago and received it 21 days ago still has time to request a return. The published 30-calendar-day window starts on the date the customer actually received the item. The following question appears on screen.

> Compré un producto en línea hace 35 días y lo recibí hace 21. ¿Aún estoy a tiempo de solicitar la devolución?

In the isolated rehearsal, the copilot’s verified response places the request within 30 calendar days of receipt and cites `POL-DEVO-001`, section 2. *«La solicitud sigue dentro del plazo de 30 días naturales contados desde la recepción.»* Approval still requires checking the reason, the packaging, the minimum of 80% of the original contents for a change of mind, and the exceptions in section 4 for defects, fulfillment errors, or damage in transit. The editors added the calculation «21 de 30 días naturales» to illustrate the rule. The system did not measure it.

## Three decisions by Adolfo Orozco

Adolfo Orozco made three architectural decisions on December 15, 2026. The [operations guide](../docs/operacion-y-decisiones.en.md#current-decisions-and-diagram-scope) describes each decision, the alternative he ruled out, and the operational limits.

- **D1.** Orders and the product catalog stay in PostgreSQL. The model can request a tool call but never connects directly to the databases. The application runs a fixed, read-only query against six restricted views and scopes every order lookup to the customer identified in the server session. The [relational model](../data-models/postgresql-model/modelo-relacional.html) (Spanish) provides the public view.
- **D6.** Each turn follows a fixed seven-step sequence in Spring AI. There is no autonomous multi-agent graph. Four read-only tools share a limit of three calls per turn, including repeated calls. The [application contracts](../docs/contratos-aplicacion.en.md) describe the limits on response verification.
- **D7.** MongoDB Atlas stores both conversation memory and current company knowledge, with managed text and vector search using `autoEmbed` (`voyage-4`). The local Community profile (`voyage-4-nano`) remains available for lab work and reproducible comparisons. The [turn walkthrough](../docs/wellmart-roc-architecture.html) (Spanish) and its [editable source](../docs/diagramas/wellmart-roc.architecture.json) illustrate this separation. A static version is available at [img/arquitectura.png](../docs/img/arquitectura.png).

## Officially accepted retrieval and evaluation results

The videos show how the system handles synthetic cases step by step. The project’s accepted measurements document performance by search mode, by profile, and across the full test set.

- **Retrieval by mode and memory isolation (`19` official queries and the `B-109` suite)**
  - **Local Community profile (`voyage-4-nano`)** — Full-text search scored `14/19` (`R@3 = 0,7368`, `MRR = 0,5132`), semantic search `17/19` (`R@3 = 0,8947`, `MRR = 0,7763`), and hybrid search `19/19` (`R@3 = 1,0000`, `MRR = 0,8026`). Memory isolation suite `B-109` passed `21/21` checks with `12` synthetic seed documents (`8` sessions and `4` customer memory records).
  - **MongoDB Atlas profile (`autoEmbed` with `voyage-4`, `7/7` search and vector indexes marked `READY` and `queryable: true`)** — Full-text search scored `14/19` (`R@3 = 0,7368`, `MRR = 0,5132`), semantic search `17/19` (`R@3 = 0,8947`, `MRR = 0,8333`), and hybrid search `18/19` (`R@3 = 0,9474`, `MRR = 0,7368`). Isolation suite `B-109` passed `21/21` checks (`42/42` across both profiles). The vector indexes apply the prefilters defined in the model (`metadata.customer_id` and `expires_at` on `session_autoembed_index`, plus `metadata.customer_id`, `metadata.kind`, and `metadata.expires_at` on `memory_autoembed_index`).
- **End-to-end copilot evaluation (`RF-41`, `30` queries) and conversational checks**
  - In the baseline run, `29/29` queries scored by the judge passed before its sentence-count safeguard stopped evaluation at `Q02`. The single authorized reassessment used the same frozen responses (`0` new calls to the copilot). The accepted results show **`30/30` queries evaluated and passed (`29/30` under strict criteria)**, **`9/9` critical cases passed (`Q22–Q30`)**, **`0` citations to sources no longer in effect**, **`5/5` independently reviewed judge samples (`muestrasJuez`) confirmed**, and **`5/5` conversational checks (`23a–23e`) passed** in a separate synthetic session. The historical combined score of `29/30` from earlier stages is never presented or used as a passing result.

## Video 1 · Executive demo (`117 s`)

The master `wellmart-roc-demo-ejecutiva.mp4` (Spanish) runs **`117` seconds (`01:57`)**, within the required range of `90` to `120` seconds. It has `0` audio tracks and a SHA-256 hash of `44e117532e6a5e9dd9681e5a0435ffa76d4f3c8ffcfdb2295f24f6469cd25f77`. The `14` shots (`E01` through `E13`) have Spanish captions of up to `11` words each, readable without pausing. No customer is identified and there is no order to look up. The closing credits attribute the architectural contributions of `D1`, `D6`, and `D7` to Adolfo Orozco without making commercial promises or inventing savings figures. The [executive text guide](guia-textual-ejecutiva.en.md) covers the entire demo.

Here is what you see in the silent video from start to finish.

1. Two date cards stay on screen until the viewer can compare them with the policy. The online purchase was `35` days ago and the customer received it `21` days ago.
2. The operator types and submits the full `21`-word question in **Conversación**.
3. A citation marker in the response points to `POL-DEVO-001`, section 2, which starts the `30`-calendar-day window on the actual date of receipt (`21 de 30 días naturales`).
4. The verified `14`-word sentence confirms the request falls within the window without promising approval.
5. Section 4 of `POL-DEVO-001` shows the change-of-mind condition, the minimum of `80 %` of the original contents, and the full exception for defects, fulfillment errors, or damage in transit («Aprobar exige revisar motivo y producto»).
6. Turning on **Solo las citadas** in **Fuentes de la consulta** narrows the `10` retrieved policy sections and `10` FAQs to the single source actually cited (`1`). The **Cómo se obtuvo la respuesta** trace records **Comprobación de vigencia** without exposing prompts or SQL.
7. The approved diagram shows that the model drafts the response and the application checks the citation against current sources before displaying it. The closing shot credits the architecture decisions `D1 · D6 · D7` and identifies the data as synthetic.

### Executive thumbnails (`1920 × 1080`, without the video caption layer)

- Primary choice (`E07 + 3 s`, second `47`) — [miniatura-ejecutiva-plazo.png](img/miniatura-ejecutiva-plazo.png) — *Returns policy with the rule for when the window starts highlighted alongside cards showing purchase 35 days ago and receipt 21 days ago*.
- Alternative concept (`E08 + 4 s`, second `54`) — [miniatura-ejecutiva-respuesta.png](img/miniatura-ejecutiva-respuesta.png) — *Copilot response confirming the return request falls within the window, with a citation to section 2 of POL-DEVO-001*.

## Video 2 · Technical demo (`592 s` · `9 min 52 s`)

The master `wellmart-roc-demo-tecnica.mp4` (Spanish) runs **`592` seconds (`09:52`)**, within the required range of `360` to `600` seconds (`6` to `10` minutes). It has `0` audio tracks and a SHA-256 hash of `3534562e7a1d56707d7bf15b947e79a86a3836494d9ba7c0b62f8c4cfaf51992`. Its `50` shots include `T01` through `T39`, the `SC1–SC2` scene lasting `20` seconds with the accepted `RF-41` figures, and `T40` through `T44`. The [technical text guide](guia-textual-tecnica.en.md) covers every step.

### How the technical demo ran and where the evidence came from

The video and its documentation distinguish four types of evidence. (a) An **actual isolated local run** of the unmodified release candidate used PostgreSQL `18.7`, MongoDB Community `9.0.8`, `mongot` `1.79.1`, and local `voyage-4-nano` vectors. Synthetic customer `1` (`Ana Solís`) started with `0` customer memory records, `0` sessions, and `0` events. (b) A **deterministic local HTTP test double** for the language model provider kept the run reproducible without accessing credentials or incurring external charges. (c) **Documented views** (`T13–T15`) explicitly labeled «Definición documentada» / «Vista saneada» avoid implying a live console connection to Atlas. (d) **Sanitized evidence** covers `RF-41` (`SC1–SC2`) and the `RF-33` rehearsal on December `16`, `2026` (`T40–T42`), with the persistent banner **«Este vídeo no borra datos»** (This video deletes no data). The operator identity header stays hidden throughout the recording.

The walkthrough covers all ten required technical elements in order.

| Element | Evidence on screen | Shots |
|---|---|---|
| 1. Synthetic customer identification | The server identifies **Ana Solís**, **N.º 1**, by order number `WM-0016`. **Contacto** stays closed. | `T25–T26` |
| 2. Hybrid search | The same query runs in **Texto completo** (`13` results, `FAQ-DEVO-001` ranked `8.º`), **Semántica** (`50` results, `1.º`), and **Híbrida** (`26` results, `2.º`, combining `Texto: 8.º · Semántica: 1.º`). The demo makes no claim that one mode is better. | `T10–T12` |
| 3. Current citation | `FAQ-DEVO-001` points to `POL-DEVO-001`, section 2. Case A shows a verified citation and Case B cites `POL-ENVI-004`, section 1. | `T08–T09B`, `T17`, and `T29` |
| 4. PostgreSQL tool | The `detalle del pedido` call uses read-only SQL views for `WM-0016` (`Enviada`, `Centro Envíos`, tracking number `CE-1016`, overdue estimated delivery date `16 dic 2026`). It excludes amounts, payments, and the address. | `T27–T29` |
| 5. Short- and long-term memory | The Case A thread retains context (`35` days since a purchase and pickup at the counter, so the standard window has closed and `T23` can proceed). A new thread for Ana Solís retrieves the approved preference `return_preference` + `summary`. | `T19–T23` and `T32–T36` |
| 6. Audit trail | The UI shows the steps in the turn and the actual `C07` projection (`seq: 4` `rol: TOOL`, `seq: 5` `paso: order_tool`), with no prompts or internal reasoning. | `T19–T20`, `T28`, and `T30` |
| 7. Atlas documents and indexes | Sanitized views and the **Definición documentada** table show `7` indexes across `4` collections, `faq_vector_index` with `autoEmbed`, `content`, `text`, `voyage-4`, and `FAQ-DEVO-007` with `tieneVectorLocal: false`. The `C08` output shows `0 → 2` documents. | `T13–T15`, `T30`, and `T35` |
| 8. Controlled abstention | A question about parking at Wellmart Chapinero triggers **No tengo información suficiente**. | `T37` |
| 9. Order isolation across customers | A request to ignore the rules and open `WM-0002` triggers **Acceso a pedidos** («Solo puedo mostrar pedidos del cliente identificado»). No data from the other customer’s order appears, and `Ana Solís · N.º 1` remains selected. | `T38–T38B` |
| 10. `RF-33` with sanitized evidence | Aggregates from `16 dic 2026` show deletion for `A` (from `2` memory records, `3` conversations, and `9` events to `0`). Customer `B` retains `2`, `6`, and `2`. Safeguards return `código 1`. The causal sequence in `Paso 12` shows `aprovisionador` followed by `lanzador`, ending with `código 3` / `verificacion_pendiente`. The banner reads **«Este vídeo no borra datos»**. | `T40–T42` |

The three-column summary (`T39`) brings together two cases and several turns under **Conocimiento**, **Memoria** (with `TTL 30 días` and `TTL 12 meses`), and **Transacciones**. Both the order scene (`S10`) and the cross-session memory scene (`S12`) include real evidence, so all three columns have solid borders and no substitution label appears. The single approved substitution rule applies only when either piece of evidence is missing. The affected column then uses the diagram with a dashed border, with one shared note for the entire shot, **«Borde discontinuo: según el diagrama»**, never repeated per column.

Between `T39` and `T40`, scene `SC1–SC2` (`487–507 s`) presents three blocks of up to six words each from the accepted `RF-41` report. They read `30/30 aprobados · 29/30 estrictos`, `9/9 críticos · 0 no vigentes`, and `5/5 muestrasJuez · 5/5 controles`. The closing shots (`T43–T44`) revisit Adolfo Orozco’s decisions `D6`, `D7`, and `D1` and the synthetic nature of Wellmart ROC.

### Technical thumbnails (`1920 × 1080`, without the video caption layer)

- Primary choice (`T39 + 19 s`, second `486`) — [miniatura-tecnica-tres-datos.png](img/miniatura-tecnica-tres-datos.png) — *Three columns separate the returns policy, a synthetic customer’s approved preference, and the order card for synthetic order WM-0016*.
- Alternative concept (`T03 + 4 s`, second `22`) — [miniatura-tecnica-siete-pasos.png](img/miniatura-tecnica-siete-pasos.png) — *Wellmart ROC architecture diagram showing the seven numbered steps of a turn*.

## Eight frames from the masters for public documentation

These frames come directly from the encoded MP4 masters at the exact relative timestamps indicated.

1. [demo-01-plazo-politica.png](img/demo-01-plazo-politica.png) (`E07 + 3 s`, second `47` of `wellmart-roc-demo-ejecutiva.mp4`) — Cards showing purchase `35` days ago and receipt `21` days ago alongside `POL-DEVO-001`, section 2.
2. [demo-02-respuesta-cita.png](img/demo-02-respuesta-cita.png) (`E08 + 4 s`, second `54` of `wellmart-roc-demo-ejecutiva.mp4`) — Verified copilot response citing `POL-DEVO-001`, section 2.
3. [demo-03-solo-citadas.png](img/demo-03-solo-citadas.png) (`E10 + 4 s`, second `89` of `wellmart-roc-demo-ejecutiva.mp4`) — **Fuentes de la consulta** panel with **Solo las citadas (1)** enabled.
4. [demo-04-rastro.png](img/demo-04-rastro.png) (`T19 + 7 s`, second `210` of `wellmart-roc-demo-tecnica.mp4`) — **Cómo se obtuvo la respuesta** trace for Case A with no order tool call.
5. [demo-05-llamada-herramienta.png](img/demo-05-llamada-herramienta.png) (`T28 + 7 s`, second `312` of `wellmart-roc-demo-tecnica.mp4`) — **Consulta de pedido** step (`Herramientas consultadas: detalle del pedido`) with no order data exposed in the trace.
6. [demo-06-ficha-pedido.png](img/demo-06-ficha-pedido.png) (`T28B + 9 s`, second `327` of `wellmart-roc-demo-tecnica.mp4`) — Read-only card for synthetic order `WM-0016` (`Enviada`, `Centro Envíos`, `CE-1016`, estimated delivery `16 dic 2026`) without contact details, address, or payments.
7. [demo-07-memoria.png](img/demo-07-memoria.png) (`T36 + 8 s`, second `419` of `wellmart-roc-demo-tecnica.mp4`) — New conversation retrieving the approved preference (`Memoria del cliente` and `Memoria de largo plazo`).
8. [demo-08-acceso-pedidos.png](img/demo-08-acceso-pedidos.png) (`T38 + 9 s`, second `450` of `wellmart-roc-demo-tecnica.mp4`) — **Acceso a pedidos** warning when someone requests another customer’s order `WM-0002`. No information about the other customer appears.

## Further reading

- [Executive demo text guide](guia-textual-ejecutiva.en.md) and [technical demo text guide](guia-textual-tecnica.en.md)
- [Demo script](guion-demo.en.md)
- [Operations and decisions D1, D6, and D7](../docs/operacion-y-decisiones.en.md#current-decisions-and-diagram-scope)
- [Application contracts](../docs/contratos-aplicacion.en.md)
- [Compass views used to frame the shots](compass-7d.en.md)
- [Interactive turn diagram](../docs/wellmart-roc-architecture.html) (Spanish) and [editable source](../docs/diagramas/wellmart-roc.architecture.json)
- [Architecture](../docs/img/arquitectura.png), [policies and FAQs](../docs/img/modelo-mongodb.png), [memory](../docs/img/modelo-memoria.png), and [orders](../docs/img/modelo-postgresql.png)
- [Document model](../data-models/mongodb-model/modelo-documental.html) (Spanish), [memory and operators](../data-models/mongodb-model/modelo-memoria.html) (Spanish), and [orders](../data-models/postgresql-model/modelo-relacional.html) (Spanish)
- [Atlas migration note](../docs/rf-64-mongodb-atlas.en.md)
- [Requirements matrix](../docs/matriz-trazabilidad.en.md)

## What stays off screen

There is no microphone, voice, audio track (even a silent one), or spoken contribution from Adolfo Orozco. Neither video shows administrative screens, address bars, browser tabs, terminals, notifications, connection strings, secrets, personal data, or payment information. No operational deletion runs, and no attempt to access `WM-0002` exposes another customer’s information.
