# RF-65 · Align customer search criteria horizontally

[Español (México)](rf-65-criterios-horizontales.md) · **English (US)**

**Closed · Approved December 13, 2026 · Wave 6 · Priority to be determined**

[Base document, section 7 (Spanish)](wellmart-mongodb-rag-v1.docx) · [Traceability matrix](matriz-trazabilidad.en.md)

## Manual test observation

In the Wave 5 build (`b285dc6`), the «Identifica al cliente» panel stacks all five criteria vertically even though there is room for a single row. This places the input field farther from the first criterion and makes the panel taller.

![Before the change, all five criteria under «Buscar por» appeared in a single column.](img/rf-65-antes.png)

## Expected behavior

Under «Buscar por», display **Nombre**, **Correo**, **Número de cliente**, **Teléfono**, and **Folio de pedido** in a single row from left to right. Keep the input field below the options. The change affects only the visual layout of the RF-57 group.

## Acceptance criteria

1. At the width shown in the screenshot, all five radio buttons line up horizontally, each next to its label. The group fits on a single row whenever space permits.
2. If space is limited, each option wraps as a unit to the next line, preserving the original order without clipping, overlap, or horizontal scrolling.
3. The RF-57 single-selection behavior remains in place. Nombre is selected when the panel opens. The operator can choose any criterion with the mouse or keyboard. Focus stays visible.
4. The interface preserves the entered value, labels, help text, validation rules, and search limited to the selected field. The horizontal layout also works without JavaScript.

## Verification on the integration branch

All 18 combinations of viewport width and JavaScript settings passed in Chromium. With JavaScript enabled and disabled, all five criteria fit on one row at 768, 1024, 1279, 1280, 1281, 1422, and 1440 px. They occupied three rows at 375 px and four at 320 px. The checks covered how each option fit, the order of the options, the absence of overflow, field placement, focus, arrow-key selection, and clicks on each label. The entered value remained intact as the selection changed.

The [7A closeout report](historico/pruebas-7a/progreso/INDICE.en.md) supplements these checks. [Test cases](historico/pruebas-7a/CASOS.en.md) B01, B02, and C06 cover RF-65.
