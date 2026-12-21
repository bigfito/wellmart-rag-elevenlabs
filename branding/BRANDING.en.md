# Wellmart ROC — Brand guidelines

[Español (México)](BRANDING.md) · **English (US)**

**Version** 1.4 · **Interface language** Spanish or English · **Mode** Light only

These guidelines are mandatory. Pixel values assume `1 rem = 16 px`. Never round them or substitute approximate values. Section 17 lists all CSS variables.

## 1. Purpose and scope

This guide defines the visual identity and voice of **Wellmart ROC (Retail Operations Copilot)**, the internal site where Customer Support uses an AI copilot to look up orders, policies, and FAQs. The copilot cites its sources.

- **Scope** covers Thymeleaf templates, custom CSS with variables, and all current and future Wellmart ROC components.
- **Audience** includes designers, developers, content authors, QA teams, and any agent implementing screens.
- **Users** are support operators who work full shifts and divide their attention between the screen and phone calls, chats, or email.
- **Exclusions** include the public storefront, marketing communications, dark mode, native apps, and print materials.
- **Priority** goes to finding and verifying data accurately. Branding must never compromise readability, useful information density, or traceability.

## 2. Brand identity

### Attributes

| Attribute | What it means | What to avoid |
|---|---|---|
| **Warm** | Ivory, earth tones, and terracotta give operators a workspace that feels welcoming and avoids a clinical look. | Loud backgrounds, excessive orange, or sales language. |
| **Botanical** | Soft greens, an editorial serif typeface, and gentle curves evoke care and fragrance. | Decorative leaves, textures, droplets, or illustrations that compete with the data. |
| **Clear** | A clear hierarchy, direct sentences, and aligned numbers make information easy to scan. | Ambiguity, metaphors, justified text, and promotional headlines. |
| **Practical** | Balanced information density, predictable actions, and persistent states support extended use. | Decorative animations, unnecessary cards, and large empty spaces. |
| **Trustworthy** | Sources are visible, uncertainty is explicit, and escalation is unambiguous. | Inventing data, hiding the source of an answer, or presenting AI as a human authority. |

### Decision principles

1. **Put readability first.** Remove any visual element that reduces contrast or slows reading.
2. **Lead with the answer and keep the evidence available.** Give the conclusion first, followed by conditions and citations. Always cite sources explicitly.
3. **Use one primary action per context.** Use primary green for the action that moves the task forward. Rank the others by importance.
4. **Keep dense layouts easy to scan.** Group related information, align columns, and try dividers before adding cards.
5. **Status = color + icon + text.** Never rely on color, position, or animation alone to communicate a business condition.
6. **Keep the interface calm and responsive.** Controls respond immediately, motion is brief, and text appears without simulated typing.
7. **Preserve the data.** Never change order numbers, amounts, dates, statuses, or policy wording for visual appeal.
8. **Treat escalation as part of resolving a case.** Explain the reason, the destination if known, and the next step in the escalation notice. Avoid blaming the operator.

## 3. Interface voice and tone

**Voice** should be human, precise, and calm. Address the operator as **tú** in Spanish and as **you** in English. Use the active interface language (`es` or `en`) and express one idea per sentence. An answer intended to be read aloud to the customer may appear in a separate block quote. Keep the facts intact.

| Context | Rule | Correct | Incorrect |
|---|---|---|---|
| Titles | Use a noun or a specific question in sentence case. | `Resumen del pedido` | `GESTIÓN INTEGRAL DE TU EXPERIENCIA` |
| Buttons | Start with a verb and add the object if unclear. Use up to 4 words. | `Buscar pedido`, `Copiar respuesta` | `Hacer clic aquí`, `Enviar información` |
| Help text | Explain the format or consequence without repeating the label. | `Escribe el folio, correo o teléfono del titular.` | `Introduce un valor válido.` |
| Field error | Explain the problem and how to fix it next to the field. | `Escribe un folio como WM-0010.` | `Dato incorrecto.` |
| System error | Preserve the operator’s work, explain how to recover, and avoid blame. | `No pudimos consultar el pedido. Tu consulta se conservó; inténtalo de nuevo.` | `Fallo crítico del servidor.` |
| Initial empty state | Guide the first action. | `Busca un pedido o escribe la consulta del cliente para comenzar.` | `Aquí aparecerán tus resultados.` |
| No results | State the search criteria and suggest an action. | `No encontramos pedidos para “WM-0099”. Revisa el folio o busca por correo.` | `0 resultados.` |
| Information unavailable | Acknowledge the limitation. Avoid suggesting a policy that does not exist. | `No tengo información suficiente para confirmar esta condición.` | `Probablemente no sea posible.` |
| Escalation | Give the reason and the action a person needs to take. Include the destination only if documented. | `Este caso debe escalarse por una discrepancia en el reembolso.` | `La IA no puede hacer nada.` |
| Confirmation | Describe the outcome without forced enthusiasm. | `Respuesta copiada.` | `¡Perfecto! Lo lograste.` |

**Additional rules** apply to all visible copy. Avoid database jargon (`orden_id`, `NULL`). Don’t start every message with “Wellmart” or substitute emoji for icons. Only promise time frames, availability, or refunds backed by a current source. Show internal values only in technical details and always alongside their labels in the active language.

## 4. Logo

The logo is **entirely typographic**. Do not create a new symbol or image file.

| Version | Exact specifications | Use |
|---|---|---|
| **Full** | Set `Wellmart` in Fraunces 600, `--wm-tamano-logotipo` (24 px), `--wm-interlineado-logotipo` (28 px), `--wm-color-primario-800`. Leave a gap of `--wm-espacio-2` (8 px). Set `ROC` in Source Sans 3 700, 16 px/24 px, `--wm-tracking-mayusculas`, `--wm-color-acento-700`. Use a total height of 32 px and automatic width. | Sign-in and screens below 1024 px, on `--wm-color-fondo-superficie`. |
| **Compact** | Set `W` in Fraunces 600, 24 px/28 px, centered in a 32 × 32 px square with background `--wm-color-primario-900`, letter color `--wm-color-texto-invertido`, and radius `--wm-radio-md`. | Desktop rail (`≥ 1024 px`), typographic favicon, or spaces too small for the full logo. |

- **Proportions** must match the type metrics. Never stretch the logo or force a different aspect ratio. In the full version, `ROC` is 2/3 the size of `Wellmart` and shares its baseline.
- **Clear space** on all four sides must be at least `--wm-espacio-2` (8 px), preferably `--wm-espacio-4` (16 px). Keep borders, icons, and text out of this area.
- **Minimum size** is 24 px high for the full logo and 24 × 24 px for the compact version. If the logo acts as a control, its interactive area remains 44 × 44 px.
- **Permitted backgrounds** are white `--wm-color-neutro-0` for the full version and the `--wm-color-primario-900` container for the reversed compact version. Use only these combinations. Never place the logo on photos, gradients, alerts, or semantic backgrounds.
- **Misuse** includes adding leaves or droplets, changing font families or weights, using all caps, skewing, rotating, outlining, adding shadows, changing colors, recreating the logo with system fonts, splitting `Wellmart` and `ROC` across two lines, or using `WM` as the compact version.

## 5. Color palette

Use shades 50–400 for backgrounds, illustrations, or supporting graphics. Never use them for text on white. Reserve the 500 shades for large icons or other non-text elements. Use the combinations verified in Section 16 for actions and brand text.

### 5.1 Primary — Leaf green

**Rationale** — Muted forest green conveys care in the brand identity and primary actions without resembling a success indicator.

| Shade | HEX | Variable | Use |
|---|---|---|---|
| 50 | `#F1F6F2` | `--wm-color-primario-50` | Secondary buttons on hover and supporting surfaces. |
| 100 | `#DFEDE2` | `--wm-color-primario-100` | Shipping badge and subtly highlighted surfaces. |
| 200 | `#C0DCC6` | `--wm-color-primario-200` | Supporting botanical illustrations. |
| 300 | `#96BEA1` | `--wm-color-primario-300` | Active rail indicator and noncritical charts. Never use for text. |
| 400 | `#6A9B79` | `--wm-color-primario-400` | Large decorative icons. |
| 500 | `#4B7D5C` | `--wm-color-primario-500` | Large icons on white. Avoid small text. |
| 600 | `#39654A` | `--wm-color-primario-600` | Default primary button and selected controls. |
| 700 | `#2D523D` | `--wm-color-primario-700` | Button on hover, links, and the active rail item. |
| 800 | `#254232` | `--wm-color-primario-800` | Pressed button, logo, operator question, and text on primary 100. |
| 900 | `#1F362A` | `--wm-color-primario-900` | Desktop rail, compact logo, and dark brand surfaces. |
| 950 | `#102018` | `--wm-color-primario-950` | High-contrast illustrations only. Never use as a screen background. |

### 5.2 Secondary — Sage

**Rationale** — Grayish green organizes information and sources without competing with primary actions.

| Shade | HEX | Variable | Use |
|---|---|---|---|
| 50 | `#F7F8F1` | `--wm-color-secundario-50` | Background for citations and metadata groups. |
| 100 | `#EDF1E2` | `--wm-color-secundario-100` | Badges for pickup and refunded returns. |
| 200 | `#DCE4C9` | `--wm-color-secundario-200` | Illustrations and optional decorative dividers. |
| 300 | `#C2D0A6` | `--wm-color-secundario-300` | Noncritical charts only. Never use for text. |
| 400 | `#A4B782` | `--wm-color-secundario-400` | Large decorative icons. |
| 500 | `#879C67` | `--wm-color-secundario-500` | Supporting illustration details only. Avoid text and controls. |
| 600 | `#697E4E` | `--wm-color-secundario-600` | Large icons. Never use for the primary button. |
| 700 | `#52633D` | `--wm-color-secundario-700` | Emphasized text on white in large headings only. |
| 800 | `#434F34` | `--wm-color-secundario-800` | Text and icons on secondary 100. |
| 900 | `#38422D` | `--wm-color-secundario-900` | High-contrast illustration details. |
| 950 | `#1C2217` | `--wm-color-secundario-950` | Illustrations only. Never use as the overall background. |

### 5.3 Accent — Terracotta

**Rationale** — This warm accent draws on clay and spices. Use it sparingly to prevent confusion with warnings and errors.

| Shade | HEX | Variable | Use |
|---|---|---|---|
| 50 | `#FDF5EE` | `--wm-color-acento-50` | Occasional welcome background. Never use for alerts. |
| 100 | `#F9E5D5` | `--wm-color-acento-100` | Order preparation, counter service, and partial refunds. |
| 200 | `#F1C7A8` | `--wm-color-acento-200` | Text selection and illustrations. |
| 300 | `#E6A277` | `--wm-color-acento-300` | Decorative details only. Never use for text. |
| 400 | `#D77E4F` | `--wm-color-acento-400` | Large decorative icons. |
| 500 | `#C26337` | `--wm-color-acento-500` | Non-text brand graphics. Never use for buttons. |
| 600 | `#A74E2D` | `--wm-color-acento-600` | Large icons. Never use for warnings. |
| 700 | `#863E26` | `--wm-color-acento-700` | `ROC`, visible focus, and brand details on white. |
| 800 | `#6B3322` | `--wm-color-acento-800` | Text and icons on accent 100. |
| 900 | `#552A1E` | `--wm-color-acento-900` | High-contrast illustration details. |
| 950 | `#2E160F` | `--wm-color-acento-950` | Illustrations only. Never use as the overall background. |

### 5.4 Warm neutrals and functional roles

**Rationale** — Ivory and charcoal brown soften the starkness of pure white while preserving contrast.

| Name | HEX | Variable | Use |
|---|---|---|---|
| White 0 | `#FFFFFF` | `--wm-color-neutro-0` | Surfaces, reversed text, and inner focus ring. |
| Ivory 25 | `#FCFBF8` | `--wm-color-neutro-25` | Overall page background. |
| Sand 50 | `#F7F4EE` | `--wm-color-neutro-50` | Subtle surface and technical trace. |
| Sand 100 | `#EEE9E0` | `--wm-color-neutro-100` | Neutral and disabled states. |
| Sand 200 | `#DCD4C7` | `--wm-color-neutro-200` | Decorative dividers and reversed secondary text. |
| Sand 300 | `#C4B9A8` | `--wm-color-neutro-300` | Loading skeletons. Avoid control borders. |
| Stone 400 | `#9B8E7C` | `--wm-color-neutro-400` | Card borders. Meets AA non-text contrast requirements on white. |
| Stone 500 | `#7B6F60` | `--wm-color-neutro-500` | Field borders. Avoid disabled text. |
| Stone 600 | `#62574B` | `--wm-color-neutro-600` | Secondary, placeholder, and disabled text. |
| Stone 700 | `#4B4239` | `--wm-color-neutro-700` | Text and icons on neutral 100. |
| Charcoal 800 | `#352F29` | `--wm-color-neutro-800` | Icons and prominent supporting text. |
| Charcoal 900 | `#25211D` | `--wm-color-neutro-900` | Main text and inverse background. |
| Charcoal 950 | `#171411` | `--wm-color-neutro-950` | Base color for shadows. Avoid text on white. |

| Role | Value | Variable | Use |
|---|---|---|---|
| Page background | `#FCFBF8` | `--wm-color-fondo-pagina` | Entire workspace. |
| Surface | `#FFFFFF` | `--wm-color-fondo-superficie` | Top bar, forms, cards, and modals. |
| Subtle surface | `#F7F4EE` | `--wm-color-fondo-suave` | Trace, metadata, and noninteractive groups. |
| Inverse background | `#25211D` | `--wm-color-fondo-invertido` | Dark toasts. |
| Main text | `#25211D` | `--wm-color-texto` | Content and numbers. |
| Secondary text | `#62574B` | `--wm-color-texto-secundario` | Metadata and help text. Never reduce opacity. |
| Reversed text | `#FFFFFF` | `--wm-color-texto-invertido` | On primary 600–900, charcoal 900, or a strong error color. |
| Disabled text | `#62574B` | `--wm-color-texto-deshabilitado` | Disabled controls on neutral 100. |
| Border | `#9B8E7C` | `--wm-color-borde` | Cards, panels, and modals. |
| Subtle border | `#DCD4C7` | `--wm-color-borde-suave` | Redundant dividers. Never use as the only boundary of a control. |
| Control border | `#7B6F60` | `--wm-color-borde-control` | Fields, checkboxes, and radio buttons. |
| Focus | `#863E26` | `--wm-color-foco` | Outer focus ring. |
| Link | `#2D523D` | `--wm-color-enlace` | Links and tertiary actions. |
| Selection background | `#F1C7A8` | `--wm-color-seleccion-fondo` | Selected text. |
| Selection text | `#25211D` | `--wm-color-seleccion-texto` | Selected text. |
| Modal backdrop | `rgba(23, 20, 17, 0.56)` | `--wm-color-velo` | Background behind a modal. Contains no text. |

### 5.5 Semantic colors

**Rationale** — Each of the four meanings stays consistent. Pair every background with a border, text, and an icon. Never rely on color alone.

| Meaning | Background HEX / variable | Border HEX / variable | Text and icon HEX / variable | Use |
|---|---|---|---|---|
| Success | `#E5F3E8` / `--wm-color-exito-fondo` | `#568365` / `--wm-color-exito-borde` | `#205632` / `--wm-color-exito-texto` | Completed operation, current status, or confirmed payment. |
| Warning | `#FFF0D4` / `--wm-color-advertencia-fondo` | `#93600F` / `--wm-color-advertencia-borde` | `#62400A` / `--wm-color-advertencia-texto` | Pending status, review, delay, or escalation. |
| Error | `#FBE8E5` / `--wm-color-error-fondo` | `#AC5148` / `--wm-color-error-borde` | `#832A23` / `--wm-color-error-texto` | Error, rejection, or destructive action. |
| Information | `#E7EFF7` / `--wm-color-info-fondo` | `#5B7FA4` / `--wm-color-info-borde` | `#294F72` / `--wm-color-info-texto` | Contextual information, receipt, or authorization. |
| Error on hover | — | — | `#6E211C` / `--wm-color-error-hover` | Destructive button background on hover, with white text. |
| Error when pressed | — | — | `#521914` / `--wm-color-error-presionado` | Pressed destructive button background, with white text. |

### 5.6 Color distribution on screen

Measure the visible area of a representative work screen, excluding text.

| Group | Target | Allowed range | Rule |
|---|---:|---:|---|
| Warm neutrals | 80 % | 75–90 % | Page background, surfaces, and space between data elements should dominate. |
| Primary + secondary | 16 % | 8–20 % | The 80 px rail, actions, and badges. The rail is the only continuous green navigation surface. |
| Terracotta accent | 2 % | 0–4 % | Focus, logo, and brief emphasis. Never use as the page background. |
| Semantic colors | 2 % | 0–5 % | Use only for actual states. Avoid decorative use. |

## 6. Business status colors

All badges use a 16 px Tabler icon with a 2 px stroke and visible text at 12 px/16 px, weight 600. The border is `1 px solid currentColor`. Within each group, **each label and icon is unique**, so reusing a background preserves all information. Never abbreviate values or show underscores to operators.

### 6.1 Order

| Internal value | Display text (Spanish) | Background | Text and icon | Tabler icon |
|---|---|---|---|---|
| `recibida` | Recibida | `--wm-color-info-fondo` | `--wm-color-info-texto` | `inbox` |
| `pagada` | Pagada | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `credit-card` |
| `preparando` | Preparando | `--wm-color-acento-100` | `--wm-color-acento-800` | `package` |
| `enviada` | Enviada | `--wm-color-primario-100` | `--wm-color-primario-800` | `truck-delivery` |
| `lista_para_recoger` | Lista para recoger | `--wm-color-secundario-100` | `--wm-color-secundario-800` | `shopping-bag` |
| `entregada` | Entregada | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `circle-check` |
| `cancelada` | Cancelada | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `circle-x` |
| `parcialmente_devuelta` | Parcialmente devuelta | `--wm-color-advertencia-fondo` | `--wm-color-advertencia-texto` | `arrow-back-up` |
| `devuelta` | Devuelta | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `rotate-2` |

### 6.2 Payment

| Internal value | Display text (Spanish) | Background | Text and icon | Tabler icon |
|---|---|---|---|---|
| `pendiente` | Pendiente | `--wm-color-advertencia-fondo` | `--wm-color-advertencia-texto` | `clock` |
| `autorizado` | Autorizado | `--wm-color-info-fondo` | `--wm-color-info-texto` | `shield-check` |
| `capturado` | Capturado | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `credit-card` |
| `parcialmente_reembolsado` | Parcialmente reembolsado | `--wm-color-acento-100` | `--wm-color-acento-800` | `arrow-back-up` |
| `reembolsado` | Reembolsado | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `rotate-2` |

### 6.3 Return

| Internal value | Display text (Spanish) | Background | Text and icon | Tabler icon |
|---|---|---|---|---|
| `solicitada` | Solicitada | `--wm-color-info-fondo` | `--wm-color-info-texto` | `file-description` |
| `aprobada` | Aprobada | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `circle-check` |
| `rechazada` | Rechazada | `--wm-color-error-fondo` | `--wm-color-error-texto` | `circle-x` |
| `reembolsada` | Reembolsada | `--wm-color-secundario-100` | `--wm-color-secundario-800` | `cash` |

### 6.4 Delivery type

| Internal value | Display text (Spanish) | Background | Text and icon | Tabler icon |
|---|---|---|---|---|
| `envio` | Envío a domicilio | `--wm-color-primario-100` | `--wm-color-primario-800` | `truck-delivery` |
| `recogida` | Recogida en tienda | `--wm-color-secundario-100` | `--wm-color-secundario-800` | `shopping-bag` |
| `mostrador` | Entrega en mostrador | `--wm-color-acento-100` | `--wm-color-acento-800` | `building-store` |

### 6.5 Channel

| Internal value | Display text (Spanish) | Background | Text and icon | Tabler icon |
|---|---|---|---|---|
| `ecommerce` | Tienda en línea | `--wm-color-info-fondo` | `--wm-color-info-texto` | `world` |
| `pos` | Tienda física | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `building-store` |

### 6.6 Source validity

| Internal value | Display text (Spanish) | Background | Text and icon | Tabler icon |
|---|---|---|---|---|
| `vigente` | Vigente | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `circle-check` |
| `en_revision` | En revisión | `--wm-color-advertencia-fondo` | `--wm-color-advertencia-texto` | `eye` |
| `obsoleta` | Obsoleta | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `archive` |

**Document status mapping** — Display `active` as `Vigente`, both `under_review` and `revisión` as `En revisión`, and `expired`, `superseded`, `archived`, and `obsoleto` as `Obsoleta`. Preserve the original status in the source details. Never use a source that is no longer current to support a current answer.

> The `archive` icon is still missing from `src/main/resources/static/assets/icons/`. The application currently renders neither the `Obsoleta` state nor the disabled citation because sources that are no longer current never reach the screen (RF-43). Add the SVG before displaying this state.

### 6.7 Payment method and reason for return

These values describe attributes. They are separate from the status categories. Display them as plain text without dedicated colors or icons. Never show the internal value in the interface.

| Data item | Internal value | Interface text (Spanish) |
|---|---|---|
| Payment method | `tarjeta` | Tarjeta |
| Payment method | `paypal` | PayPal |
| Payment method | `gift_card` | Tarjeta de regalo |
| Payment method | `efectivo_tienda` | Efectivo en tienda |
| Reason for return | `cambio_de_opinion` | Cambio de opinión |
| Reason for return | `producto_defectuoso` | Producto defectuoso |
| Reason for return | `producto_equivocado` | Producto equivocado |
| Reason for return | `dano_en_transito` | Daño en tránsito |

## 7. Typography

### Font families, availability, and licensing

Host fonts locally under `src/main/resources/static/assets/fonts/`. Never request them from a CDN. Keep each license file alongside its font. Use WOFF2 with a Latin subset that includes Spanish and preserves glyphs used in order numbers and currency symbols.

| Family | Purpose and rationale | Weights | Verified availability and license |
|---|---|---|---|
| **Source Sans 3** | Interface copy, forms, and tables. Open letterforms make sustained reading easier. | 400, 500, 600, 700 | [Official repository](https://github.com/adobe-fonts/source-sans) and [distribution](https://github.com/google/fonts/tree/main/ofl/sourcesans3). **SIL OFL 1.1** with reserved name `Source`. |
| **Fraunces** | Logo, cover title, operator question, and h1–h3. This gently curved serif evokes the botanical identity. Use only for large text. | 600 | [Project](https://github.com/undercasetype/Fraunces) and [distribution](https://github.com/google/fonts/tree/main/ofl/fraunces). **SIL OFL 1.1**. |
| **IBM Plex Mono** | Order numbers, SKUs, tracking numbers, references, and code. Helps distinguish similar characters. | 400, 500 | [Project](https://github.com/IBM/plex) and [distribution](https://github.com/google/fonts/tree/main/ofl/ibmplexmono). **SIL OFL 1.1** with reserved name `Plex`. |

The license allows hosting and redistributing the fonts with the software as long as the copyright notice and license remain intact. Never sell the files separately or reuse reserved names in modified versions.

### Fallback fonts

| Variable | Exact font stack |
|---|---|
| `--wm-fuente-texto` | `"Source Sans 3", "Segoe UI", Arial, sans-serif` |
| `--wm-fuente-titulo` | `Fraunces, Georgia, "Times New Roman", serif` |
| `--wm-fuente-mono` | `"IBM Plex Mono", "Cascadia Mono", Consolas, monospace` |

Apply `font-display: swap` and keep text visible while fonts load. The available weights are `--wm-peso-regular: 400`, `--wm-peso-medio: 500`, `--wm-peso-seminegrita: 600`, and `--wm-peso-negrita: 700`. Never synthesize intermediate weights.

### Complete type scale

| Level | Family | Size | Weight | Line height | Tracking |
|---|---|---|---|---|---|
| Cover | `--wm-fuente-titulo` | `--wm-tamano-portada` = 40 to 64 px | 600 | `--wm-interlineado-portada` = 1.08 | `--wm-tracking-titulo` = −0.02 em |
| h1 | `--wm-fuente-titulo` | `--wm-tamano-h1` = 32 px | 600 | `--wm-interlineado-h1` = 40 px | `--wm-tracking-titulo` = −0.02 em |
| h2 | `--wm-fuente-titulo` | `--wm-tamano-h2` = 26 px | 600 | `--wm-interlineado-h2` = 34 px | `--wm-tracking-ajustado` = −0.01 em |
| h3 | `--wm-fuente-titulo` | `--wm-tamano-h3` = 22 px | 600 | `--wm-interlineado-h3` = 30 px | `--wm-tracking-ajustado` = −0.01 em |
| h4 | `--wm-fuente-texto` | `--wm-tamano-h4` = 18 px | 600 | `--wm-interlineado-h4` = 26 px | `--wm-tracking-normal` = 0 |
| h5 | `--wm-fuente-texto` | `--wm-tamano-h5` = 16 px | 600 | `--wm-interlineado-h5` = 24 px | `--wm-tracking-normal` = 0 |
| h6 | `--wm-fuente-texto` | `--wm-tamano-h6` = 14 px | 700 | `--wm-interlineado-h6` = 20 px | `--wm-tracking-etiqueta` = 0.01 em |
| Conclusion | `--wm-fuente-texto` | `--wm-tamano-conclusion` = 20 px | 400 | `--wm-interlineado-conclusion` = 30 px | `--wm-tracking-normal` = 0 |
| Body | `--wm-fuente-texto` | `--wm-tamano-cuerpo` = 16 px | 400 | `--wm-interlineado-cuerpo` = 24 px | `--wm-tracking-normal` = 0 |
| Small body | `--wm-fuente-texto` | `--wm-tamano-cuerpo-sm` = 14 px | 400 | `--wm-interlineado-cuerpo-sm` = 20 px | `--wm-tracking-normal` = 0 |
| Supporting text | `--wm-fuente-texto` | `--wm-tamano-auxiliar` = 12 px | 500 | `--wm-interlineado-auxiliar` = 16 px | `--wm-tracking-etiqueta` = 0.01 em |
| Label | `--wm-fuente-texto` | `--wm-tamano-etiqueta` = 14 px | 600 | `--wm-interlineado-etiqueta` = 20 px | `--wm-tracking-etiqueta` = 0.01 em |
| Numeric data | `--wm-fuente-mono` | `--wm-tamano-dato` = 14 px | 500 | `--wm-interlineado-dato` = 20 px | `--wm-tracking-normal` = 0 |
| Code | `--wm-fuente-mono` | `--wm-tamano-codigo` = 13 px | 400 | `--wm-interlineado-codigo` = 20 px | `--wm-tracking-normal` = 0 |
| Logo | `--wm-fuente-titulo` | `--wm-tamano-logotipo` = 24 px | 600 | `--wm-interlineado-logotipo` = 28 px | `--wm-tracking-normal` = 0 |

**Cover** — Use the 40 to 64 px title only on sign-in and the welcome screen. Work screens keep the 32 px h1.

**Operator question** — Set it in Fraunces at 26 px/34 px in `--wm-color-primario-800`. Below 768 px, use 22 px/30 px.

**Conclusion** — The copilot’s direct answer uses 20 px/30 px. Remaining body text stays at 16 px/24 px.

**Short all-caps text** is limited to supporting category labels of up to 20 characters and `ROC`. Use 12 px/16 px, weight 700, and `--wm-tracking-mayusculas` = 0.08 em. Avoid all caps in buttons, headings, and messages.

### Typesetting rules

- Use one h1 per screen. Keep heading levels sequential even when you need a different visual size.
- Limit line length to **65 characters (`65ch`)** for continuous reading and **72ch** for copilot answers. Tables and forms follow the grid.
- Left-align text. Never justify or center long paragraphs. Center text only in empty states of up to 3 lines.
- Right-align numbers in tables, apply `font-variant-numeric: tabular-nums lining-nums`, and use the same number of decimal places throughout each column. Right-align whole quantities as well.
- Set order numbers, SKUs, tracking numbers, and references in mono 500 with `white-space: nowrap`. Never insert spaces or translate characters.
- Use bold weight 600 only for a value or condition the reader needs to find. Avoid highlighting entire paragraphs. Reserve italics for short direct quotes. Never italicize help text or errors.

## 8. Spacing and grid

### Spacing scale

Use a 4 px base. Stay within this scale except for borders, icons, and explicitly defined functional dimensions.

| Variable | rem | px | Typical use |
|---|---:|---:|---|
| `--wm-espacio-0` | 0 | 0 | Reset spacing. |
| `--wm-espacio-1` | 0.25 | 4 | Tight icon-to-text spacing and internal dividers. |
| `--wm-espacio-2` | 0.5 | 8 | Labels, buttons, and minimum clear space around the logo. |
| `--wm-espacio-3` | 0.75 | 12 | Compact fields and metadata groups. |
| `--wm-espacio-4` | 1 | 16 | Control padding and group spacing. |
| `--wm-espacio-5` | 1.25 | 20 | Dense card padding and medium grid gaps. |
| `--wm-espacio-6` | 1.5 | 24 | Panel padding and desktop grid gaps. |
| `--wm-espacio-8` | 2 | 32 | Section spacing and wide margins. |
| `--wm-espacio-10` | 2.5 | 40 | Larger gaps and empty states. |
| `--wm-espacio-12` | 3 | 48 | Page headers and large empty states. |
| `--wm-espacio-16` | 4 | 64 | Extra space between regions in exceptional cases. |
| `--wm-espacio-20` | 5 | 80 | Welcome screen empty state on wide displays. |
| `--wm-espacio-24` | 6 | 96 | Initial layout only, before data appears. |

### Functional dimensions

| Variable | Value | Use |
|---|---:|---|
| `--wm-ancho-maximo` | 90 rem / 1440 px | Maximum width of the centered workspace. |
| `--wm-ancho-lectura` | 46.25 rem / 740 px | Reading container. Text retains its line length limit in `ch`. |
| `--wm-ancho-carril` | 5 rem / 80 px | Vertical desktop rail. |
| `--wm-ancho-nav` | 15 rem / 240 px | Historical reserve for expanded navigation. |
| `--wm-ancho-nav-compacta` | 4.5 rem / 72 px | Historical reserve. Current navigation uses the 80 px rail. |
| `--wm-ancho-evidencia` | 27 rem / 432 px | Maximum width of the `.lateral` side panel. |
| `--wm-ancho-panel` | 22.5 rem / 360 px | Historical reserve for the order or sources panel. |
| `--wm-ancho-campo` | 32 rem / 512 px | Maximum form field width. |
| `--wm-ancho-tabla-min` | 48 rem / 768 px | Minimum width before horizontal scrolling starts. |
| `--wm-ancho-modal` | 36 rem / 576 px | Standard modal, also limited to `calc(100vw - 32px)`. |
| `--wm-ancho-toast` | 24 rem / 384 px | Toast, limited to `calc(100vw - 32px)`. |
| `--wm-alto-topbar` | 4 rem / 64 px | Historical reserve. Below 1024 px the bar is 56 px high. |
| Catalog search | 3.5 rem / 56 px | Primary search field on FAQs, Policies, and Sources. Radius `--wm-radio-xl`. |
| `--wm-alto-control` | 2.75 rem / 44 px | Standard buttons and fields. |
| `--wm-toque-min` | 2.75 rem / 44 px | Minimum target size along both axes. |
| `--wm-logo-completo-min` | 7.5 rem / 120 px | Minimum horizontal space to reserve while preserving the logo’s natural width. |
| `--wm-logo-reducido` | 2 rem / 32 px | Standard side length of the compact logo. |

### Grid and breakpoints

Breakpoint variables document the values. CSS does not support variables in `@media`, so write the literal number in the query.

| Name | Variable and value | Margin | Columns / gap | Layout |
|---|---|---|---|---|
| Mobile | `--wm-bp-sm`: 640 px | 16 px | 4 / 16 px | For `< 768 px`, use one column, a green navigation drawer, and evidence below the sentence. |
| Tablet | `--wm-bp-md`: 768 px | 24 px | 8 / 20 px | For `768–1023 px`, use a 56 px bar and a green drawer. The `.lateral` panel opens over the content. |
| Desktop | `--wm-bp-lg`: 1024 px | 24 px | 12 / 24 px | For `≥ 1024 px`, use the 80 px rail and a `.lateral` panel up to 432 px. |
| Wide | `--wm-bp-xl`: 1280 px | 32 px | 12 / 24 px | For `≥ 1280 px`, keep the same rail and place the evidence panel beside the thread. |
| Maximum | `--wm-bp-2xl`: 1536 px | 32 px | 12 / 24 px | Limit content to 1440 px. Keep text lines within their reading limits. |

### Screen layout

1. **Desktop rail** — From 1024 px, use a fixed 80 px column in `--wm-color-primario-900`. Place the compact `W` at the top, each area’s icon and label below it, and the `ES | EN` selector plus the operator account at the bottom. Keep promotions out of the rail.
2. **Navigation** — Use items with a 20 px icon and a label. Order the items as `Conversación`, `Pedidos`, `FAQs`, `Políticas`, `Historial`. On the rail, inactive text uses `--wm-color-neutro-200`. The active section uses background `--wm-color-primario-700`, white text, and a 3 px indicator in `--wm-color-primario-300`. Below 1024 px, a 56 px white bar shows the full logo and opens a 16 rem green drawer.
3. **Workspace** — Use the page background. Include an h1, description, and actions in the header. Use a 24 px gap between content elements. Cap the width at 1440 px and exempt tables from the 65ch limit.
4. **Side panel** — On wide screens, use `.lateral` up to 432 px (`--wm-ancho-evidencia`) with background `--wm-color-fondo-suave`, a 1 px left border, and 24 px padding. On `/home` it holds Evidence, History, and Memory. Below 1024 px it opens over the content or, in conversation, the evidence appears under the sentence.
5. **Responsive layout order** — Show the task and conversation first, followed by evidence, the order, and metadata. Limit horizontal scrolling to tables. At 320 px wide, the page must fit without horizontal scrolling.

### Stacking order

| Variable | z-index | Use |
|---|---:|---|
| `--wm-z-nav` | 20 | Navigation and drawers. |
| `--wm-z-fija` | 30 | Top bar and sticky headers. |
| `--wm-z-modal` | 1000 | Backdrop and modal dialog. |
| `--wm-z-toast` | 1100 | Toasts. |

## 9. Shapes and elevation

Use subtle curves to give controls and cards a friendly look. Avoid organic or irregular shapes.

| Element | Variable and value | Use |
|---|---|---|
| XS radius | `--wm-radio-xs`: 4 px | Checkboxes, indicators, and small code containers. |
| SM radius | `--wm-radio-sm`: 6 px | Thumbnails and compact fields. |
| MD radius | `--wm-radio-md`: 8 px | Buttons, fields, badges, and compact logo. |
| LG radius | `--wm-radio-lg`: 12 px | Cards, messages, and panels. |
| XL radius | `--wm-radio-xl`: 16 px | Modals, alerts, and prominent empty states. |
| Pill radius | `--wm-radio-pill`: 999 px | Compact pagination and badges, provided they contain no long icons. |
| Thin border | `--wm-borde-1`: 1 px | Controls, cards, tables, and dividers. |
| Thick border | `--wm-borde-2`: 2 px | Error indicators and side borders on alerts. |
| Elevation 1 | `--wm-sombra-sm`: `0 1px 2px rgba(23,20,17,0.08)` | Interactive cards on hover. Optional at rest. |
| Elevation 2 | `--wm-sombra-md`: `0 4px 12px rgba(23,20,17,0.10)` | Drawers, menus, and sticky elements. |
| Elevation 3 | `--wm-sombra-lg`: `0 16px 40px rgba(23,20,17,0.16)` | Modals. Never apply to every card. |
| Focus | `--wm-sombra-foco`: `0 0 0 2px #FFFFFF, 0 0 0 4px #863E26` | Double outer ring without resizing the element. |

**Rules** — Never use a shadow as the sole focus indicator. Nest at most two elevation levels. Except for pills, keep the radius at or below half the shorter side. Subtle borders are redundant and must never replace a control border.

## 10. Iconography

**Icon set** — Use the **outline** variant of [Tabler Icons](https://github.com/tabler/tabler-icons), verified under the **MIT license**. Host only the necessary SVGs in `src/main/resources/static/assets/icons/` and retain the copyright notice and license. The 24 px grid and rounded strokes suit the warm interface.

| Variable | Value | Use |
|---|---:|---|
| `--wm-icono-sm` | 16 × 16 px | Badges, metadata, help, and inline status. |
| `--wm-icono-md` | 20 × 20 px | Buttons, navigation, fields, and alerts. |
| `--wm-icono-lg` | 24 × 24 px | Empty states, panel headings, and prominent actions. |
| `--wm-icono-trazo` | 2 px | All sizes, with rounded caps and joins. |

- Use `currentColor` with inline SVGs or local files. Avoid icon fonts, emoji, payment brand symbols, and icons from other sets.
- Leave 8 px between an icon and its text, or 4 px in dense badges. Align the icon with the optical center of the first line.
- Give icons next to text the attribute `aria-hidden="true"`. Icon-only buttons require an accessible name and visible help on hover or focus.
- Never rotate, distort, fill, or change the stroke of an icon. Never use an icon alone to indicate error, success, channel, source validity, or escalation.
- Reserve the following names for functional icons — `search`, `x`, `chevron-down`, `chevron-left`, `chevron-right`, `copy`, `external-link`, `alert-triangle`, `alert-circle`, `info-circle`, `loader-2`, `send`, `paperclip`, `bookmark`, `brain`, `tool`, `book-2`, `arrow-up-right`, `user`, `sparkles`, `message-circle`, `package`, `help-circle`, `clock`, and those defined in Section 6. The `sparkles` icon identifies the copilot. On its own, it never means “correct answer.”
- The `microphone` icon stays outside version 1.3. It belongs to the future voice concept and remains a pending proposal for that phase.

## 11. Images and illustration

- **Source** — Use only assets that Wellmart produced or commissioned and for which it has documented rights. Avoid third-party photos, textures, illustrations, and logos.
- **Wellmart product photography** — Use a `--wm-color-neutro-0` or `--wm-color-neutro-50` background, diffuse light, and accurate color. Show one item with the entire package visible and no hands or models. Crop order thumbnails to a 48 × 48 px square with `--wm-radio-sm` and border `--wm-color-borde-suave`.
- **Treatment** — Avoid warm filters that change the product’s appearance, transparent overlays on data, gradients, and harsh shadows. Always include the name, SKU, size, and quantity alongside the image.
- **Alt text** — Use `Producto [nombre], presentación [tamaño]`. If the thumbnail repeats adjacent information, use `alt=""`. Avoid describing fragrances that cannot be verified visually.
- **Illustrations** — Use 2 px lines, simple abstract botanical shapes, and up to three colors from the primary, secondary, and accent scales. Limit empty-state illustrations to 160 × 160 px. Never place them behind text or use them as watermarks.
- **Avoid** stock images, generated photorealistic images that pass for real products, medical outcomes, people, body comparisons, illegible labels, animated flames, decorative leaves around every panel, and any image that slows the task.

## 12. Components

### 12.1 Shared component contract

- Every interactive target must be at least `--wm-toque-min` (44 × 44 px), even if its icon is smaller.
- Use `:focus-visible` with the `--wm-sombra-foco` focus ring. Never remove the outline without a replacement. Focus must always work independently of `:hover`.
- Apply the hover state (`Sobre`) only on devices that truly support hovering. The pressed state (`presionado`) must leave the layout in place. Follow Section 15 for transitions.
- Disabled (`Deshabilitado`) — Use background `--wm-color-neutro-100`, text `--wm-color-texto-deshabilitado`, border `--wm-color-neutro-100`, no additional opacity, and the native `disabled` attribute. Explain the reason nearby if it is unclear.
- Loading (`Cargando`) — Preserve the width, show `loader-2` with a verb describing the action in progress, and set `aria-busy="true"`. Block only the action that could be duplicated. Keep previous content visible and avoid disabled styling.
- `Error` — Show an icon and a specific message in `role="alert"`. Preserve valid data and offer a retry. A red border alone is insufficient.
- Static components mark inapplicable states as **N/A**. If they become interactive, they must follow the full contract.

### 12.2 Rail, bar, and navigation

**Purpose** — Help operators stay oriented and reach all five areas while preserving space for the query.

**Anatomy** — From 1024 px, use the `.carril` rail at `--wm-ancho-carril` (80 px) in `--wm-color-primario-900`, with the compact `W`, a 20 px icon, and a 12 px/16 px label. Below 1024 px, use a 56 px white bar with the full logo, the menu trigger, and the account control. The green drawer is 16 rem wide. Use `--wm-ancho-carril`, `--wm-color-primario-900`, `--wm-color-neutro-200`, `--wm-color-primario-700`, `--wm-color-primario-300`, `--wm-espacio-4`, `--wm-radio-md`, `--wm-z-fija`, and `--wm-z-nav`.

### 12.2.1 `ES | EN` language selector

**Purpose** — Change the interface language without altering the brand, navigation, or account control.

**Anatomy** — A `.selector-idioma` form with two native `ES` and `EN` buttons separated by `|`. Each `.selector-idioma-opcion` button is at least `--wm-espacio-8` wide (`32 px`) and `--wm-toque-min` high (`44 px`), that is `32 × 44 px`, uses `--wm-tamano-auxiliar` (12 px/16 px) and weight 600, and sets `aria-pressed`. The form posts to `POST /idioma` with CSRF. Styles live in `base.css` and use only `--wm-*` tokens.

| Surface | Where it appears | Relationship to the rest of the chrome |
|---|---|---|
| `.home-topbar` | `/login` | To the right of the full logo, on the surface background. Text `--wm-color-enlace`; hover background `--wm-color-primario-50`; active background `--wm-color-primario-100`. |
| `.carril` (`80px`) | Desktop `≥ 64rem` | Above `.cuenta`, with `margin-top: auto`. Text `--wm-color-neutro-200`; hover background `--wm-color-primario-600`; active background `--wm-color-primario-700` and reversed text. Only the selector, the logo, and `.cuenta` receive pointer events. |
| `.app-topbar` | Mobile `< 64rem` | In the top bar, between the logo and `.cuenta`, with compact spacing. |

The selector is separate from `.app-nav` and `.cuenta`. It uses no literal colors. The active language is also reflected in `<html lang="es">` or `<html lang="en">`.

| State | Specification |
|---|---|
| Default | Green rail with text and icons in `--wm-color-neutro-200`. On narrow screens, use a white bar and the same green drawer. |
| Hover | Item with background `--wm-color-primario-800` and text `--wm-color-texto-invertido`. |
| Focus | Double ring `--wm-sombra-foco`. Restrict clipping to the inside of the item. Never let `overflow` hide the ring. |
| Pressed | Background `--wm-color-primario-800`. The drawer stays in place. |
| Active | Background `--wm-color-primario-700`, white text, a 3 px indicator in `--wm-color-primario-300`, and `aria-current="page"`. |
| Disabled | Use only for unavailable features. Apply neutral 100 and explain why. Keep the current page enabled. |
| Loading | Existing navigation stays usable. |
| Error | Show an error alert in the workspace. Preserve navigation and the query. |

**Variants** — Use the 80 px rail from 1024 px, or a modal drawer below 1024 px. Pressing `Escape` closes the drawer, returns focus to the trigger, and preserves the active section. Keep the full logo on sign-in and below 1024 px.

### 12.3 Buttons

**Anatomy** — Use a height of 44 px, 16 px horizontal padding, an 8 px gap, radius `--wm-radio-md`, a 14 px/20 px label at weight 600, and an optional 20 px icon. Allow at most one primary action per group.

| Variant | Default | Hover | Pressed |
|---|---|---|---|
| Primary | Background `--wm-color-primario-600`, text `--wm-color-texto-invertido`, no border. | Primary 700 background. | Primary 800 background. |
| Secondary | White background, text `--wm-color-enlace`, 1 px primary 600 border. | Primary 50 background. | Primary 100 background. |
| Tertiary | Transparent background, link text color, no border. Underline inline links only. | Primary 50 background. | Primary 100 background. |
| Destructive | Background `--wm-color-error-texto`, white text. | Background `--wm-color-error-hover`. | Background `--wm-color-error-presionado`. |
| Icon only | 44 × 44 px, transparent background, 20 px icon in `--wm-color-enlace`. An accessible name is mandatory. | Primary 50 background. | Primary 100 background. |

**States shared by all five variants** — Use `--wm-sombra-foco` for focus. Follow the shared contract for the disabled state. While loading, show a spinner in the text color with a label such as `Buscando…`, `Copiando…`, or `Enviando…`. If an action fails, preserve the variant, restore the control, and show a specific alert. Destructive buttons require confirmation for irreversible actions. Use a standard button for `Cancelar` when canceling an edit has no destructive consequences.

### 12.4 Form fields

**Shared anatomy** — Use a visible 14 px/20 px label at weight 600, a 4 px gap, a 44 px control, and 14 px/20 px help text 4 px away. Apply border `--wm-borde-1`, radius `--wm-radio-md`, and maximum width `--wm-ancho-campo`. Associate the label, help text, and error using `for`, `aria-describedby`, and, on error, `aria-invalid="true"`.

| Type | Anatomy and variants |
|---|---|
| Text | White background, 10 px 12 px padding, 16 px/24 px text. Use the secondary text color for placeholders and always provide a separate label. Variants include standard, required with explicit `obligatorio` text, and optional with `opcional`. |
| Search | Place the `search` icon 12 px from the left edge, indent text by 40 px, and give the `x` clear button an accessible name. Accept an order number, email address, or phone number. Wait at least 300 ms after a keystroke before searching. On FAQs, Policies, and Sources, the primary search field is 56 px high, uses radius `--wm-radio-xl` (16 px), and 18 px text. Other fields keep 44 px and an 8 px radius. |
| Select | Prefer a native `select` element with the `chevron-down` icon and a height of 44 px. A placeholder is never a valid option. Support simple lists and grouped options. |
| Checkbox | Use a 20 × 20 px box inside a 44 px target. When checked, show a primary 600 background, a white `check` icon, and charcoal 900 label text. Support checked, unchecked, and indeterminate states. Use a white line and a textual explanation for the indeterminate state. |
| Radio button | Use a 20 × 20 px circle inside a 44 px target. When selected, use a primary 600 ring and a primary 600 center dot. Always group radio buttons with `fieldset` and `legend`. |
| Text area | Minimum height 96 px, padding 12 px, vertical resizing only up to 40vh. Show a counter only if an actual limit applies. Variants cover operator queries and internal notes. |

| State | Text, search, select, and text area | Checkbox and radio button |
|---|---|---|
| Default | Border `--wm-color-borde-control`, text `--wm-color-texto`. | Control border, white background, and visible label. |
| Hover | Border `--wm-color-neutro-800`. | Primary 50 background and primary 700 border. |
| Focus | Primary 700 border plus `--wm-sombra-foco`. Keep the text caret visible. | Double ring around the visual target. A ring around the label alone is insufficient. |
| Pressed | The active field keeps its size. An expanded select retains focus. | Primary 100 background. Show a white check icon or green dot as appropriate when selected. |
| Disabled | Neutral 100, disabled text color, and legible value. Never substitute a placeholder for the value. | Neutral 100, neutral 600 mark, and neutral 600 label. |
| Loading | Search shows a spinner on the right and `aria-busy`. Other fields remain editable unless a real dependency prevents editing. | Show `Cargando opciones…` and a skeleton for the group. Avoid dummy checkboxes. |
| Error | Use a 2 px `--wm-color-error-texto` border, the `alert-circle` icon, and a message below. Preserve the input. | Show an error message below the group and set `aria-describedby` on the group. Individual borders alone are insufficient. |

### 12.5 Status badges

**Purpose** — Display the 26 business values and source validity without relying on color.

**Anatomy** — Use a minimum height of 28 px, 4 px 8 px padding, a 4 px gap, a 16 px icon, 12 px/16 px text at weight 600, radius `--wm-radio-md`, and a 1 px `currentColor` border. Use the exact colors and icons in Section 6. Keep `Parcialmente reembolsado` intact by allowing it to wrap or widening the container.

**Variants** — Use read-only badges by default or link to details with `chevron-right` and the accessible text `Ver detalle`. **States** — Follow the table for the default state. On hover, underline the text only for links. Use a double ring for focus and `box-shadow: inset 0 0 0 2px currentColor` when pressed. When disabled, use neutral 100, neutral 600 text, the `minus` icon, and the original label. While loading, show `loader-2` and `Actualizando estado`. On error, show the error background, the `alert-circle` icon, and `Estado no disponible`. In the last three states, never invent a status or leave a previous status visible as if it were current.

### 12.6 Data tables

**Purpose** — Compare orders, line items, payments, and returns in a compact layout with unambiguous numbers.

**Anatomy** — Use a white container with border `--wm-color-borde` and radius `--wm-radio-lg`. The 40 px sticky header uses background `--wm-color-fondo-suave` and 12 px/16 px text at weight 700. Rows are 44 px high on desktop and 52 px on mobile. Use 8 px 12 px cell padding, 14 px/20 px text, and a bottom divider in `--wm-color-borde-suave`. Set the minimum width to `--wm-ancho-tabla-min` and keep scrolling inside the container.

- Show the order number or primary identifier in mono 500 in the first column. Never set the entire row in monospace.
- Right-align numbers and amounts using `--wm-fuente-mono` and `tabular-nums`. Left-align text and statuses. Right-align actions.
- Use a header button for sorting, with the `chevron-up` or `chevron-down` icon, accessible text `Ordenar por…`, and `aria-sort`. Keep filters visible above the table and announce their values as text.
- Use checkboxes and a count such as `3 pedidos seleccionados` for multiple selection. A background change alone is insufficient.

| State | Specification |
|---|---|
| Default | White rows without striping, subtle dividers, and a subtle header. |
| Hover | Apply `--wm-color-primario-50` to the row. Keep the row at its original elevation and the cells in place. |
| Focus | Use a double ring on the cell or link. A row focused via `:focus-within` gets a 2 px primary 700 outline. |
| Pressed | Use primary 100 for rows that open an order. Restore context on return. |
| Selected | Primary 100 background, checked checkbox, and `aria-selected="true"`. |
| Disabled | Neutral 100 background, disabled text color, and a written reason. Actions in the row cannot receive focus. |
| Loading | Retain previous data with the notice `Actualizando…`. On initial load, show 5 neutral 300 skeleton rows and the accessible text `Cargando pedidos`. |
| Error | Show an alert above the table with the cause and `Reintentar`. Retain previous data labeled `Datos no actualizados`. |
| Empty | Use a single 160 px row with the empty-state pattern. Avoid dummy headers and never show `0` as an amount. |

### 12.7 Cards and panels

**Purpose** — Group an order, an answer, or a set of related actions. Avoid creating a separate card for every data point.

**Anatomy** — Use a white background, 1 px `--wm-color-borde` border, and radius `--wm-radio-lg`. Use 20 px padding for dense cards and 24 px for panels. Include an h2/h3, metadata, and actions in the header. Use a 16 px gap in the body. The variables are `--wm-espacio-5`, `--wm-espacio-6`, `--wm-ancho-evidencia`, and `--wm-sombra-sm`.

**Variants** — Static card, fully interactive card with one link covering the entire card, side panel, and metadata panel with a subtle background. **States** — Show a border by default. On hover, apply `--wm-sombra-sm` only to interactive cards. On focus, place a double ring around the full link. Use a primary 50 background when pressed, and neutral 100 with an explanation when disabled. While loading, show an internal skeleton and keep the title in place. On error, show an alert inside the panel and preserve valid content. Hover, focus, and pressed states are **N/A** for static panels.

### 12.8 Alerts and notices

**Anatomy** — Use radius `--wm-radio-xl`, a 1 px border in the semantic color, a 2 px left border, 16 px padding, a 20 px icon, a 16 px/24 px title at weight 600, and 14 px/20 px body text. Leave 12 px between the icon and text and 12 px between the body and actions.

| Variant | Colors and icon | Use |
|---|---|---|
| Success | `--wm-color-exito-fondo`, `--wm-color-exito-borde`, `--wm-color-exito-texto` with `circle-check`. | Nonblocking confirmation. |
| Warning | `--wm-color-advertencia-fondo`, `--wm-color-advertencia-borde`, `--wm-color-advertencia-texto` with `alert-triangle`. | Risk, delay, or incomplete information. |
| Error | `--wm-color-error-fondo`, `--wm-color-error-borde`, `--wm-color-error-texto` with `alert-circle`. | Failure requiring correction or a retry. |
| Information | `--wm-color-info-fondo`, `--wm-color-info-borde`, `--wm-color-info-texto` with `info-circle`. | Context that requires no action. |
| **Escalation** | Warning with the `arrow-up-right` icon and a 2 px left border. | Use the exact title **Este caso debe escalarse**. |

The escalation notice lists the **reason**, **verified facts**, **destination** only if documented in a policy, **next step**, and **sources**, in that order. Omit the `Resolver` button and require a note before the operator can dismiss the reason.

**States** — Follow the table for the default state. Hover and pressed states are **N/A** except on buttons. Use a double focus ring on links and actions. The disabled state is **N/A** for the notice itself. Its actions follow the shared contract. While loading, add `loader-2` and `Comprobando fuentes…` without replacing the previous notice. The error variant displays `No pudimos comprobar el estado del caso. Conserva la consulta y escala con la información disponible.` as its error message. New notices use `role="status"`. Blocking errors use `role="alert"`.

### 12.9 Modal dialogs and toasts

**Modal dialogs** confirm destructive actions or handle brief tasks that require blocking interaction with the underlying page. Avoid using them to read lengthy orders.

- **Anatomy** — Use backdrop `--wm-color-velo` and a white container with width `--wm-ancho-modal`, radius `--wm-radio-xl`, shadow `--wm-sombra-lg`, and 24 px padding. Include an h2 title, description, content, and a footer with actions spaced 16 px apart. Limit height to `calc(100vh - 32px)` and allow internal scrolling.
- **Behavior** — Set `role="dialog"` and `aria-modal="true"`, associate the title, and place initial focus on the first field or safe action. Keep focus inside the dialog and the background inert. Allow `Escape` to close the dialog unless an irreversible operation is in progress. Return focus to the trigger. Use a 44 px `x` button.
- **States** — Follow the anatomy above by default. Actions support hover and pressed states. Use a double ring for focus. Disable only actions and explain why. While loading, show a spinner and block dismissal only if doing so prevents duplication. On error, show an alert at the top and keep the dialog open with fields intact.

**Toasts** provide brief, nonessential confirmation. Use width `--wm-ancho-toast`, background `--wm-color-fondo-invertido`, reversed text, metadata in `--wm-color-neutro-200`, radius `--wm-radio-lg`, 16 px padding, a 20 px icon, and a 44 px action. Position the toast at the bottom right on desktop and bottom center on mobile using `--wm-z-toast`.

- **Variants** — Use `circle-check` for success and `info-circle` for information. For errors, replace the inverse background treatment with `alert-circle`, surface `--wm-color-error-fondo`, and text `--wm-color-error-texto`.
- **States** — Use shadow `--wm-sombra-md` by default. Hover pauses the timer. Focus pauses the timer and shows a ring. Only the action has a pressed state. The disabled state is **N/A**. While loading, show a spinner and `Procesando…`. Errors persist with `Reintentar`. Success and information toasts last 6 s, pause on hover or focus, and also appear in the activity history if they contain useful information. Errors never disappear automatically.

### 12.10 Pagination and tabs

**Pagination** lets operators browse results without losing filters. Include `Anterior`, numbered pages, `Siguiente`, and a summary such as `1–25 de 248`. Use 44 × 44 px buttons, 20 px icons, and a 4 px gap. Mark the current page with a primary 600 background, white text, and `aria-current="page"`. Use a noninteractive ellipsis with the accessible text `Páginas omitidas`.

**Tabs** switch between views in the same context, such as `Resumen`, `Pagos`, `Envío`, and `Devoluciones`. Use a height of 44 px, 8 px 16 px padding, and 14 px/20 px text at weight 600. Give the tab list a bottom border in `--wm-color-borde`. The active tab uses primary 800 text, a 3 px primary 600 bottom indicator, and `aria-selected="true"`. Arrow keys move between tabs. `Home` and `End` jump to the first and last tabs. Associate the panel using `aria-controls`.

| State | Pagination | Tabs |
|---|---|---|
| Default | Transparent background and link text color. | Secondary text and transparent indicator. |
| Hover | Primary 50 background. | Primary 50 background and primary 800 text. |
| Focus | Double ring with no change in size. | Double ring with the active indicator still visible. |
| Pressed | Primary 100 background. | Primary 100 background. |
| Disabled | Neutral 100, neutral 600 icon, and `disabled`. Keep `Anterior` visible on the first page. | Disable only unavailable views and give an accessible reason. |
| Loading | Keep the controls, set `aria-busy` on the results, and show `Cargando página…`. | Keep the tab in place and display a spinner only in its panel. Leave all tab labels intact. |
| Error | Alert above the results. Preserve the page and filters. | Alert inside the active panel. Other tabs remain available. |

### 12.11 Empty, loading, and error states

| Pattern | Anatomy | Variants and states |
|---|---|---|
| Initial empty state | Use a 24 px icon or a Wellmart illustration up to 160 px, an h2, an explanation of up to 3 lines, one primary action, and 48 px 24 px padding. | Default state with focus and pressed states on the action. Loading is **N/A**. Disable only when the action is unavailable. Switch to the error pattern on failure. |
| No results | Use the `search` icon, the title `No encontramos resultados`, the search criteria in text, and `Limpiar filtros` or `Revisar búsqueda`. | Preserve filters. Never report a query error as zero results. |
| Initial load | Show the actual header and neutral 300 skeletons on neutral 100, without shimmer or endless progress bars. Include accessible text `Cargando…`. | Use skeletons for tables, cards, and conversations. If loading takes more than 10 s, add `La consulta está tardando más de lo habitual` and offer `Reintentar` when safe. |
| Incremental load | Show the `loader-2` spinner and a verb describing the action in progress in the control or at the end of the list. | Prevent duplicate requests. Preserve the previous content and scroll position. |
| Recoverable error | Show an error alert, an explanation, and `Reintentar`. Keep valid data visible. | Default state. Focus the retry action only at the user’s request. Show loading during a retry. Disable the action while an incompatible operation is in progress. |
| Order lookup error | Show a panel with `No pudimos consultar el pedido`, preserve the query, and offer `Reintentar` and `Buscar otro pedido`. | Distinguish this error from `pedido inexistente`, which uses the no-results pattern. |

## 13. Copilot-specific components

### 13.1 Conversation

**Purpose** — Resolve a query while keeping the question, answer, evidence, and actions in one thread. Make the conversation the main region. Avoid floating chat windows.

**Structure** — Include the customer line, a header with the title and a text description of the connection status, a single-column history, and a message field at the end. Use a vertical gap of 16 px, padding of 24 px, and a maximum reading width of 72ch. When new messages arrive while the operator is reading earlier messages, preserve the scroll position and show `Hay una respuesta nueva` with the `Ir a la respuesta` button.

| Element | Anatomy and variables | Variants and states |
|---|---|---|
| Operator question | Set it as a Fraunces heading at 26 px/34 px, weight 600, `--wm-tracking-ajustado`, and `--wm-color-primario-800`, limited to 34em. Below 768 px, use 22 px/30 px. Keep metadata at 12 px/16 px in `--wm-color-texto-secundario`. | Default state. Show a double focus ring on actions. Disabled is **N/A**. While loading, show `Enviando consulta…`. On error, preserve the message and show `No se envió. Reintentar`. |
| Copilot answer | Left-align the answer without a bubble. The direct conclusion uses `--wm-tamano-conclusion` (20 px/30 px). Remaining body text stays at 16 px/24 px in `--wm-color-texto`. A sentence with evidence may be highlighted next to its citation. | Keep `Copiar respuesta` and `Guardar` visible at all times. Actions have default, focus, and pressed states. Disable an action only if it does not apply. Follow the loading pattern below. On error, preserve the question and valid sources. |
| Answer in progress | Use the same surface with the `loader-2` icon, the message `Consultando pedidos y fuentes…`, a text description of the current stage, and `aria-live="polite"`. | Never animate individual characters or invent a percentage. After 10 s, show `La consulta está tardando más de lo habitual`. Offer `Cancelar consulta` only if the operation supports cancellation. |
| Message field | Use a `textarea` with the visible label `Consulta del cliente`, a minimum height of 96 px, and a maximum height of 40vh. Show help text `No incluyas contraseñas, CVV ni números completos de tarjeta.` and a primary `Enviar consulta` button with `send`. | Follow the form rules for default, focus, and error states. `Enter` sends the message and `Shift+Enter` inserts a line break, except during IME composition. When empty, disable sending and use the accessible name `Escribe una consulta para enviar`. Preserve text while loading and restore it in full on error. |
| Conversation error | Place an error alert after the question. Never present it as a copilot answer. | Show `No pudimos generar una respuesta. Tu consulta se conservó.` and `Reintentar`. If sources are incomplete, flag them as partial and avoid drawing a definitive conclusion. |

**Answer order** — **Direct answer → details → conditions or limitations → sources → actions**. Leave 8 px between list items and 16 px between paragraphs. Use tables only for comparable data. Never portray the copilot as a person, use `creo` or `probablemente`, or make unsupported claims.

### 13.2 Source citation

**Purpose** — Verify which policy, FAQ, or product sheet supports each claim.

**Anatomy** — Place citations immediately after the paragraph or condition they support. Each citation is a link at least 44 px high with the identifier `POL-DEVO-002, sección 3` or `FAQ-DEVO-001`. Use `--wm-fuente-mono` for the identifier. Underline the link and use `--wm-color-enlace` for its color.

**Evidence thread** — Selecting a sentence with evidence highlights it with background `--wm-color-primario-100`. On desktop, a 2 px line in `--wm-color-primario-600` connects the sentence to the passage in the `.lateral` panel. The passage marks the quote with `mark` on `--wm-color-primario-100`. Below 1024 px, the passage opens under the sentence with a 3 px left border in `--wm-color-primario-600`. The full record keeps the current dialog.

Opening the full record shows the following details in order.

1. **Official title** of the source.
2. **Exact identifier and section**. Preserve the original section numbering.
3. **Quoted excerpt** with a 2 px secondary 600 left border, background `--wm-color-secundario-50`, and text `--wm-color-secundario-800`.
4. **Available metadata** including type, version, market, language, last verification, and validity badge. For missing fields, use `No registrado`. Never infer a date.
5. **Return link** labeled `Volver a la respuesta` that restores focus and scroll position.

**Variants** — Policy, FAQ, and product sheet by SKU. **States** — Default, an underline on hover, a double ring on focus, and a primary 100 background on the active sentence. When disabled, show the `archive` icon with `Fuente no disponible`. While loading, show `Abriendo fuente…`. On error, show `No pudimos abrir la fuente. El identificador citado es…`. For sources marked `En revisión` or `Obsoleta`, display the badge and a warning. Never cite them as current evidence. If `evidencia.js` is missing, the citation opens the full-record dialog.

### 13.3 Answer trace

**Purpose** — Audit the operations performed without exposing internal reasoning, private instructions, or sensitive content in full.

**Anatomy** — Place the `details` element below the answer with background `--wm-color-fondo-suave`, radius `--wm-radio-md`, and 12 px 16 px padding. Set its `summary` to `Cómo se obtuvo la respuesta` with a `chevron-right` icon that rotates 90° when expanded. Show the steps in an ordered list with a time and a status in text.

| Step | Visible text and data |
|---|---|
| Memory | Show `Memoria consultada` and the actual scope (`historial de esta conversación`). If no memory exists, show `Sin memoria previa disponible`. |
| Tool | Show `Herramienta usada: consulta de pedido`, the masked order number when applicable, and the result (`1 pedido encontrado`, `sin resultados`, or `error`). Use the `tool` icon. |
| Sources | Show `Fuentes consultadas` with identifiers and sections. Link each source to its citation. Use the `book-2` icon. |
| Verification | Show `Vigencia comprobada` only if the check took place. Give the date of the source check without implying legal validation. |

**Rules** — Record observable operations. Never show a chain of thought, prompts, keys, full SQL statements, tokens, addresses, email addresses, or phone numbers. **States** — Collapse the trace by default. Use primary 800 text in the `summary` on hover and a ring on focus. Press to expand or collapse. Disabled is **N/A**. While loading, show `Registrando pasos…`. On error, show `El rastro no está disponible; las fuentes citadas siguen visibles`. If the trace is missing, display that message and never reconstruct the trace.

### 13.4 Order summary

**Purpose** — Check the answer against transaction data without leaving the conversation.

**Anatomy** — On the order detail page, the summary uses the available page width. `--wm-ancho-panel` remains a historical reserve. On small screens, place the summary after the main content. Use a white background, border `--wm-color-borde`, radius `--wm-radio-lg`, and 16 px between sections.

1. **Header** — Include an h2 with `Pedido` and the order number in mono 500, the `Copiar folio` button, a status badge, and the order date.
2. **Context** — Show channel, delivery type, country, and currency with Spanish labels. Include the store only when applicable.
3. **Customer** — Show the name. Include email and phone only if the task requires them. Place the full address inside a collapsed `details` element titled `Mostrar dirección de entrega`. Exclude it from citations, the trace, and the copied answer.
4. **Line items** — Use a table with product, SKU, size, quantity, unit price, discount, and amount. An optional 48 px Wellmart thumbnail may accompany the product name. Always show the name.
5. **Totals** — Right-align the subtotal, discount, shipping cost, and total. Use weight 700 and a 2 px primary 600 top border for the total row. Include the note `Impuestos incluidos`. Never add a tax row or recalculate using another formula.
6. **Payments** — Show method, status, amount, date, and reference. Never show the PAN, CVV, or expiration date.
7. **Shipping** — Show carrier, tracking number in monospace, ship date, estimated delivery, and actual delivery. Use `No registrado` for missing values. Include `Copiar guía` with the tracking number.
8. **Returns** — Show product, translated reason, quantity, status, amount refunded, and dates. If there are no returns, show `No hay devoluciones registradas`.

**Variants** — Full, compact for conversations, and read-only for history. **States** — In addition to the default state, actions and rows support hover, focus, and pressed states. Disable unavailable actions and explain why. While loading, preserve the order number and show a skeleton in pending sections. For a partial failure, identify the affected section (`No pudimos actualizar los pagos`) and keep the others visible. If the order cannot be found, use an empty state. Never display an order with blank values.

### 13.5 Insufficient information and escalation

**Answer with insufficient information** — Use a warning panel with the `info-circle` icon, the title `No tengo información suficiente`, an explanation of what is missing, the sources consulted, and an appropriate action (`Añadir el folio del pedido`, `Precisar el país`, or `Reformular la consulta`). Never present a tentative answer as confirmed.

- **Standard wording** — `No tengo información suficiente para confirmar [condición]. Las fuentes consultadas no documentan [dato].`
- **States** — Default, with focus and pressed states on the action. Disable only if a prerequisite is missing. Show loading when repeating the query. If the new query fails, show an error and keep the original notice.

**Answer requiring escalation** — Follow the escalation alert in Section 12.8 with a summary that operators can copy. Include `Consulta`, `Pedido relacionado` if applicable, `Datos comprobados`, `Motivo`, `Fuentes`, and `Datos que faltan`.

- **Standard wording** — `Este caso debe escalarse porque [motivo documentado]. No confirmes al cliente una excepción, plazo o importe que no conste en las fuentes.`
- **Destination** — Show the team and channel only if the current policy provides them. Otherwise, show `Canal de escalamiento no disponible en las fuentes consultadas`. Never invent an email address or hours of operation.
- **Actions** — Use `Copiar resumen para escalar` as the primary action and `Ver fuentes` as the secondary action. Never use `Resolver automáticamente`.
- **States** — Keep the default notice visible. Actions support hover, focus, and pressed states. Disable copying until content is available. While loading, show `Preparando resumen…`. On error, display `No se pudo copiar. Selecciona el resumen manualmente.` as the message. Keep the notice visible after copying.

## 14. Data formatting

| Data item | Exact rule | Example |
|---|---|---|
| Date | Use `D MMM AAAA` with no leading zero on the day and a lowercase abbreviated month. Include `AAAA-MM-DD` in the heading or accessible help text. | `10 dic 2026` (`2026-12-10`) |
| Date and time | Store the instant in UTC and convert it to `America/Mexico_City`. Show the date, time in 24-hour format, and the fixed label `CST (UTC−06:00)`. | `10 dic 2026, 14:35:08 CST (UTC−06:00)` |
| Date only | Preserve the stored business date without converting time zones or adding a time. | `fecha_entrega`: `12 dic 2026` |
| Range | Repeat the year if it changes. Use the word `a` with spaces on both sides. | `10 dic 2026 a 2 ene 2027` |
| Amount | Use `,` as the thousands separator and `.` as the decimal separator. Insert a nonbreaking space before the ISO 4217 code. Always keep two decimal places. | `1,234.56 MXN` |
| Decimal places | Always use 2 for MXN, COP, PEN, CLP, ARS, and EUR. Never round before calculating the total. | `12,000.00 COP`, `3,990.00 CLP` |
| Negative value | Prefix the amount with the typographic minus sign U+2212. Avoid parentheses and never rely on red alone. | `−349.00 MXN` |
| Zero | Display the actual zero and its currency. Never substitute `Gratis` in accounting tables. | `0.00 EUR`, `0.00 CLP` |
| Order number | Show the exact value in IBM Plex Mono 500 without justification or line breaks. | `WM-0010` |
| SKU | Follow the order number rules. Preserve uppercase letters and hyphens. | `WM-CC-2401` |
| Tracking number | Use the exact string in mono 500 with no added spaces. Provide a separate copy button. | `CE-00042` |
| Quantity | Right-align the integer and use `,` as the thousands separator when applicable. Show the unit if the header omits it. | `1,250 unidades` |
| Percentage | Use a decimal point and a space before `%`. Never infer extra precision. | `10 %`, `2.5 %` |
| Missing value | Use `No registrado` in details and `—` in tables with the accessible name `Sin dato`. Never convert a missing value to zero. | `Paquetería: No registrado` |

**Allowed currencies** are `MXN`, `COP`, `PEN`, `CLP`, `ARS`, and `EUR`. Never replace the code with ambiguous symbols such as `$`, `S/`, or `€`. Never convert currencies or combine amounts from different orders. Show the total formula as `subtotal − descuento + costo de envío`, including tax.

**Time zones** — The entire application uses `America/Mexico_City` regardless of country, store, or user. Store instants in UTC and convert them to that time zone for display, always with the label `CST (UTC−06:00)`. Mexico City does not observe daylight saving time. Preserve date-only values (`date`) without conversion.

## 15. Motion

Motion confirms changes and helps operators stay oriented. Keep text readable immediately and avoid decorative effects while users wait.

| Variable | Value | Use |
|---|---|---|
| `--wm-duracion-rapida` | 120 ms | Color, border, icon, and background on hover. |
| `--wm-duracion-base` | 180 ms | Buttons, tabs, accordions, and focus. |
| `--wm-duracion-lenta` | 240 ms | Drawers, modals, and panels. |
| `--wm-duracion-giro` | 800 ms | One full rotation of the `loader-2` spinner. |
| `--wm-duracion-pulso` | 1200 ms | Optional skeleton opacity change between 1 and 0.75 without movement. |
| `--wm-curva-estandar` | `cubic-bezier(0.2, 0, 0, 1)` | State changes. |
| `--wm-curva-entrada` | `cubic-bezier(0, 0, 0.2, 1)` | Drawer, modal, or toast entrance. |
| `--wm-curva-salida` | `cubic-bezier(0.4, 0, 1, 1)` | Drawer, modal, or toast exit. |
| `--wm-curva-lineal` | `linear` | Spinner only. |

- Animate only `opacity`, `color`, `background-color`, `border-color`, `box-shadow`, and `transform`. Never animate table dimensions or text wrapping.
- When a modal opens, animate opacity from 0→1 and `translateY(8px)`→0 over 240 ms. Reverse the animation on exit. Use `translateY(8px)`→0 for toasts. Limit side drawer movement to 16 px.
- Avoid parallax, bounce effects, automatic zoom, carousels, confetti, typewriter effects, and forced smooth scrolling. Never animate numbers or order statuses.
- **`prefers-reduced-motion: reduce`** — Remove nonessential transitions and transforms, pulsing, and smooth scrolling. Apply state changes immediately. Replace the spinner with a static `loader-2` icon and the text `Cargando…`. Keep information visible and preserve functional wait times.

## 16. Accessibility

**Minimum target** — WCAG 2.2 AA. Contrast calculations used WCAG relative luminance and `(L1 + 0.05) / (L2 + 0.05)` without opacity adjustments or color blending.

### 16.1 Text contrast

All 37 text combinations exceed 4.5:1. The minimum is **5.82:1**, including the disabled state even though WCAG exempts it.

| # | Text / background | Text HEX | Background HEX | Ratio |
|---:|---|---|---|---:|
| 1 | Main text / page | `#25211D` | `#FCFBF8` | 15.44:1 |
| 2 | Main text / surface | `#25211D` | `#FFFFFF` | 15.98:1 |
| 3 | Main text / subtle surface | `#25211D` | `#F7F4EE` | 14.56:1 |
| 4 | Secondary text / page | `#62574B` | `#FCFBF8` | 6.80:1 |
| 5 | Secondary text / surface | `#62574B` | `#FFFFFF` | 7.04:1 |
| 6 | Secondary text / subtle surface | `#62574B` | `#F7F4EE` | 6.41:1 |
| 7 | Link / surface | `#2D523D` | `#FFFFFF` | 8.80:1 |
| 8 | Link or tertiary action / primary 50 | `#2D523D` | `#F1F6F2` | 8.05:1 |
| 9 | White / primary 600 | `#FFFFFF` | `#39654A` | 6.70:1 |
| 10 | White / primary 700 | `#FFFFFF` | `#2D523D` | 8.80:1 |
| 11 | White / primary 800 | `#FFFFFF` | `#254232` | 11.03:1 |
| 12 | White / primary 900 | `#FFFFFF` | `#1F362A` | 12.97:1 |
| 13 | White / charcoal 900 | `#FFFFFF` | `#25211D` | 15.98:1 |
| 14 | Neutral 200 / charcoal 900 | `#DCD4C7` | `#25211D` | 10.87:1 |
| 15 | Primary 800 / primary 100 | `#254232` | `#DFEDE2` | 9.11:1 |
| 16 | Primary 700 / primary 100 | `#2D523D` | `#DFEDE2` | 7.27:1 |
| 17 | Secondary 800 / secondary 100 | `#434F34` | `#EDF1E2` | 7.60:1 |
| 18 | Accent 800 / accent 100 | `#6B3322` | `#F9E5D5` | 8.10:1 |
| 19 | Neutral 700 / neutral 100 | `#4B4239` | `#EEE9E0` | 8.12:1 |
| 20 | Disabled / neutral 100 | `#62574B` | `#EEE9E0` | 5.82:1 |
| 21 | Selection / accent 200 | `#25211D` | `#F1C7A8` | 10.26:1 |
| 22 | Success text / background | `#205632` | `#E5F3E8` | 7.51:1 |
| 23 | Warning text / background | `#62400A` | `#FFF0D4` | 8.27:1 |
| 24 | Error text / background | `#832A23` | `#FBE8E5` | 7.66:1 |
| 25 | Information text / background | `#294F72` | `#E7EFF7` | 7.37:1 |
| 26 | White / destructive action error color | `#FFFFFF` | `#832A23` | 9.05:1 |
| 27 | White / error on hover | `#FFFFFF` | `#6E211C` | 11.07:1 |
| 28 | White / error when pressed | `#FFFFFF` | `#521914` | 13.93:1 |
| 29 | Primary 800 / primary 50 | `#254232` | `#F1F6F2` | 10.09:1 |
| 30 | Row text / primary 50 | `#25211D` | `#F1F6F2` | 14.62:1 |
| 31 | Row text / primary 100 | `#25211D` | `#DFEDE2` | 13.20:1 |
| 32 | Citation / secondary 50 | `#434F34` | `#F7F8F1` | 8.17:1 |
| 33 | Citation link / secondary 50 | `#2D523D` | `#F7F8F1` | 8.24:1 |
| 34 | Secondary 700 heading / white | `#52633D` | `#FFFFFF` | 6.54:1 |
| 35 | Welcome text / accent 50 | `#25211D` | `#FDF5EE` | 14.82:1 |
| 57 | Neutral 200 / primary 900 | `#DCD4C7` | `#1F362A` | 8.82:1 |
| 58 | Primary 800 / surface | `#254232` | `#FFFFFF` | 11.03:1 |

### 16.2 Non-text contrast

All 22 essential interface combinations exceed 3:1. The minimum is **3.10:1**.

| # | Element / background | Element HEX | Background HEX | Ratio |
|---:|---|---|---|---:|
| 36 | Control border / surface | `#7B6F60` | `#FFFFFF` | 4.90:1 |
| 37 | Control border / page | `#7B6F60` | `#FCFBF8` | 4.74:1 |
| 38 | Card border / surface | `#9B8E7C` | `#FFFFFF` | 3.20:1 |
| 39 | Card border / page | `#9B8E7C` | `#FCFBF8` | 3.10:1 |
| 40 | Focus and `ROC` / surface | `#863E26` | `#FFFFFF` | 7.69:1 |
| 41 | Focus / page | `#863E26` | `#FCFBF8` | 7.43:1 |
| 42 | Error border / surface | `#832A23` | `#FFFFFF` | 9.05:1 |
| 43 | Selected control / surface | `#39654A` | `#FFFFFF` | 6.70:1 |
| 44 | Active indicator / primary 50 | `#39654A` | `#F1F6F2` | 6.13:1 |
| 45 | Border on hover / surface | `#352F29` | `#FFFFFF` | 13.21:1 |
| 46 | Success border / background | `#568365` | `#E5F3E8` | 3.79:1 |
| 47 | Warning border / background | `#93600F` | `#FFF0D4` | 4.76:1 |
| 48 | Error border / background | `#AC5148` | `#FBE8E5` | 4.42:1 |
| 49 | Information border / background | `#5B7FA4` | `#E7EFF7` | 3.61:1 |
| 50 | Success border / page | `#568365` | `#FCFBF8` | 4.20:1 |
| 51 | Warning border / page | `#93600F` | `#FCFBF8` | 5.18:1 |
| 52 | Error border / page | `#AC5148` | `#FCFBF8` | 5.04:1 |
| 53 | Information border / page | `#5B7FA4` | `#FCFBF8` | 4.05:1 |
| 54 | Primary 500 icon / white | `#4B7D5C` | `#FFFFFF` | 4.79:1 |
| 55 | Secondary 600 icon / white | `#697E4E` | `#FFFFFF` | 4.47:1 |
| 56 | Accent 600 icon / white | `#A74E2D` | `#FFFFFF` | 5.57:1 |
| 59 | Active indicator / primary 900 | `#96BEA1` | `#1F362A` | 6.28:1 |

**Verification covered 59 combinations with an overall minimum ratio of 3.10:1.** The `--wm-color-borde-suave` dividers and skeletons are decorative or redundant. They never serve as the sole boundary of a control or convey status on their own.

### 16.3 Interaction and reading requirements

- **Keyboard** — Use a logical focus order and a `Saltar al contenido` link. Never trap focus outside a modal. Pressing `Escape` closes drawers and dismissible modals. Every mouse action must have a keyboard equivalent.
- **Focus** — Use a 2 px + 2 px double ring. Keep it visible around sticky containers. Move and restore focus predictably when panels open and close.
- **Targets** — Use a minimum size of 44 × 44 px with 8 px between adjacent targets. This exceeds the WCAG 2.2 minimum of 24 × 24 px.
- **Zoom and reflow** — Support 200% zoom without loss and 400% zoom in a 1280 px viewport (equivalent to 320 CSS px) without horizontal page scrolling. Only tables and code may scroll within their own regions.
- **Semantics** — Use `header`, `nav`, `main`, `aside`, sequential heading levels, native lists, and `table` with `caption` and `scope`. Never simulate buttons with `div`.
- **Forms** — Provide persistent labels, associated help text, specific errors, `aria-invalid`, and a linked error summary when multiple errors occur. Preserve valid data during validation.
- **Updates** — Use `aria-live="polite"` for answer generation and results. Reserve `role="alert"` for urgent errors. Avoid announcing each fragment as the answer is generated.
- **States** — Combine color, icon, and text. Also indicate selection with a checkbox or `aria-selected`. Underline links in running text.
- **Motion** — Follow Section 15. Nothing may flash more than three times per second.
- **Content** — Set the language to `lang="es"` or `lang="en"` for the active language. Match accessible names to visible labels. Give instructions that work independently of position, shape, or sound.
- **Privacy** — Give screen readers access to the same necessary data that appears on screen. Keep secrets and hidden personal information out of the trace. The `Copiar` buttons announce the result without reading sensitive data in full.
- **Required implementation checks** — Test keyboard use, zoom, reflow, actual browser contrast, and touch targets. These tests remain mandatory even with the calculations in this guide.

## 17. CSS variables

This is the frozen `:root` block from `wellmart.css`. Copy it in full into that stylesheet. Never create variables with other prefixes or redefine colors per screen. Dimensions in `rem` match the documented pixel values at a root font size of 16 px. Version 1.3 extensions are declared in `base.css` and listed after this block.

```css
:root {
  /* Color: primario */
  --wm-color-primario-50: #F1F6F2;
  --wm-color-primario-100: #DFEDE2;
  --wm-color-primario-200: #C0DCC6;
  --wm-color-primario-300: #96BEA1;
  --wm-color-primario-400: #6A9B79;
  --wm-color-primario-500: #4B7D5C;
  --wm-color-primario-600: #39654A;
  --wm-color-primario-700: #2D523D;
  --wm-color-primario-800: #254232;
  --wm-color-primario-900: #1F362A;
  --wm-color-primario-950: #102018;

  /* Color: secundario */
  --wm-color-secundario-50: #F7F8F1;
  --wm-color-secundario-100: #EDF1E2;
  --wm-color-secundario-200: #DCE4C9;
  --wm-color-secundario-300: #C2D0A6;
  --wm-color-secundario-400: #A4B782;
  --wm-color-secundario-500: #879C67;
  --wm-color-secundario-600: #697E4E;
  --wm-color-secundario-700: #52633D;
  --wm-color-secundario-800: #434F34;
  --wm-color-secundario-900: #38422D;
  --wm-color-secundario-950: #1C2217;

  /* Color: acento */
  --wm-color-acento-50: #FDF5EE;
  --wm-color-acento-100: #F9E5D5;
  --wm-color-acento-200: #F1C7A8;
  --wm-color-acento-300: #E6A277;
  --wm-color-acento-400: #D77E4F;
  --wm-color-acento-500: #C26337;
  --wm-color-acento-600: #A74E2D;
  --wm-color-acento-700: #863E26;
  --wm-color-acento-800: #6B3322;
  --wm-color-acento-900: #552A1E;
  --wm-color-acento-950: #2E160F;

  /* Color: neutros */
  --wm-color-neutro-0: #FFFFFF;
  --wm-color-neutro-25: #FCFBF8;
  --wm-color-neutro-50: #F7F4EE;
  --wm-color-neutro-100: #EEE9E0;
  --wm-color-neutro-200: #DCD4C7;
  --wm-color-neutro-300: #C4B9A8;
  --wm-color-neutro-400: #9B8E7C;
  --wm-color-neutro-500: #7B6F60;
  --wm-color-neutro-600: #62574B;
  --wm-color-neutro-700: #4B4239;
  --wm-color-neutro-800: #352F29;
  --wm-color-neutro-900: #25211D;
  --wm-color-neutro-950: #171411;

  /* Color: roles */
  --wm-color-fondo-pagina: #FCFBF8;
  --wm-color-fondo-superficie: #FFFFFF;
  --wm-color-fondo-suave: #F7F4EE;
  --wm-color-fondo-invertido: #25211D;
  --wm-color-texto: #25211D;
  --wm-color-texto-secundario: #62574B;
  --wm-color-texto-invertido: #FFFFFF;
  --wm-color-texto-deshabilitado: #62574B;
  --wm-color-borde: #9B8E7C;
  --wm-color-borde-suave: #DCD4C7;
  --wm-color-borde-control: #7B6F60;
  --wm-color-foco: #863E26;
  --wm-color-enlace: #2D523D;
  --wm-color-seleccion-fondo: #F1C7A8;
  --wm-color-seleccion-texto: #25211D;
  --wm-color-velo: rgba(23, 20, 17, 0.56);

  /* Color: semánticos */
  --wm-color-exito-fondo: #E5F3E8;
  --wm-color-exito-borde: #568365;
  --wm-color-exito-texto: #205632;
  --wm-color-advertencia-fondo: #FFF0D4;
  --wm-color-advertencia-borde: #93600F;
  --wm-color-advertencia-texto: #62400A;
  --wm-color-error-fondo: #FBE8E5;
  --wm-color-error-borde: #AC5148;
  --wm-color-error-texto: #832A23;
  --wm-color-info-fondo: #E7EFF7;
  --wm-color-info-borde: #5B7FA4;
  --wm-color-info-texto: #294F72;
  --wm-color-error-hover: #6E211C;
  --wm-color-error-presionado: #521914;

  /* Tipografía */
  --wm-fuente-texto: "Source Sans 3", "Segoe UI", Arial, sans-serif;
  --wm-fuente-titulo: Fraunces, Georgia, "Times New Roman", serif;
  --wm-fuente-mono: "IBM Plex Mono", "Cascadia Mono", Consolas, monospace;
  --wm-peso-regular: 400;
  --wm-peso-medio: 500;
  --wm-peso-seminegrita: 600;
  --wm-peso-negrita: 700;
  --wm-tamano-h1: 2rem;
  --wm-tamano-h2: 1.625rem;
  --wm-tamano-h3: 1.375rem;
  --wm-tamano-h4: 1.125rem;
  --wm-tamano-h5: 1rem;
  --wm-tamano-h6: 0.875rem;
  --wm-tamano-cuerpo: 1rem;
  --wm-tamano-cuerpo-sm: 0.875rem;
  --wm-tamano-auxiliar: 0.75rem;
  --wm-tamano-etiqueta: 0.875rem;
  --wm-tamano-dato: 0.875rem;
  --wm-tamano-codigo: 0.8125rem;
  --wm-tamano-logotipo: 1.5rem;
  --wm-interlineado-h1: 2.5rem;
  --wm-interlineado-h2: 2.125rem;
  --wm-interlineado-h3: 1.875rem;
  --wm-interlineado-h4: 1.625rem;
  --wm-interlineado-h5: 1.5rem;
  --wm-interlineado-h6: 1.25rem;
  --wm-interlineado-cuerpo: 1.5rem;
  --wm-interlineado-cuerpo-sm: 1.25rem;
  --wm-interlineado-auxiliar: 1rem;
  --wm-interlineado-etiqueta: 1.25rem;
  --wm-interlineado-dato: 1.25rem;
  --wm-interlineado-codigo: 1.25rem;
  --wm-interlineado-logotipo: 1.75rem;
  --wm-tracking-titulo: -0.02em;
  --wm-tracking-ajustado: -0.01em;
  --wm-tracking-normal: 0;
  --wm-tracking-etiqueta: 0.01em;
  --wm-tracking-mayusculas: 0.08em;

  /* Espaciado */
  --wm-espacio-0: 0;
  --wm-espacio-1: 0.25rem;
  --wm-espacio-2: 0.5rem;
  --wm-espacio-3: 0.75rem;
  --wm-espacio-4: 1rem;
  --wm-espacio-5: 1.25rem;
  --wm-espacio-6: 1.5rem;
  --wm-espacio-8: 2rem;
  --wm-espacio-10: 2.5rem;
  --wm-espacio-12: 3rem;
  --wm-espacio-16: 4rem;
  --wm-espacio-20: 5rem;
  --wm-espacio-24: 6rem;

  /* Dimensiones y retícula */
  --wm-ancho-maximo: 90rem;
  --wm-ancho-lectura: 46.25rem;
  --wm-ancho-nav: 15rem;
  --wm-ancho-nav-compacta: 4.5rem;
  --wm-ancho-panel: 22.5rem;
  --wm-ancho-campo: 32rem;
  --wm-ancho-tabla-min: 48rem;
  --wm-ancho-modal: 36rem;
  --wm-ancho-toast: 24rem;
  --wm-alto-topbar: 4rem;
  --wm-alto-control: 2.75rem;
  --wm-toque-min: 2.75rem;
  --wm-logo-completo-min: 7.5rem;
  --wm-logo-reducido: 2rem;
  --wm-bp-sm: 40rem;
  --wm-bp-md: 48rem;
  --wm-bp-lg: 64rem;
  --wm-bp-xl: 80rem;
  --wm-bp-2xl: 96rem;
  --wm-z-nav: 20;
  --wm-z-fija: 30;
  --wm-z-modal: 1000;
  --wm-z-toast: 1100;

  /* Formas y elevación */
  --wm-radio-xs: 0.25rem;
  --wm-radio-sm: 0.375rem;
  --wm-radio-md: 0.5rem;
  --wm-radio-lg: 0.75rem;
  --wm-radio-xl: 1rem;
  --wm-radio-pill: 999px;
  --wm-borde-1: 1px;
  --wm-borde-2: 2px;
  --wm-sombra-sm: 0 1px 2px rgba(23, 20, 17, 0.08);
  --wm-sombra-md: 0 4px 12px rgba(23, 20, 17, 0.10);
  --wm-sombra-lg: 0 16px 40px rgba(23, 20, 17, 0.16);
  --wm-sombra-foco: 0 0 0 2px #FFFFFF, 0 0 0 4px #863E26;

  /* Iconografía */
  --wm-icono-sm: 1rem;
  --wm-icono-md: 1.25rem;
  --wm-icono-lg: 1.5rem;
  --wm-icono-trazo: 2px;

  /* Movimiento */
  --wm-duracion-rapida: 120ms;
  --wm-duracion-base: 180ms;
  --wm-duracion-lenta: 240ms;
  --wm-duracion-giro: 800ms;
  --wm-duracion-pulso: 1200ms;
  --wm-curva-estandar: cubic-bezier(0.2, 0, 0, 1);
  --wm-curva-entrada: cubic-bezier(0, 0, 0.2, 1);
  --wm-curva-salida: cubic-bezier(0.4, 0, 1, 1);
  --wm-curva-lineal: linear;
}
```

**Version 1.3 extensions in `base.css`.** These six variables are not part of the frozen `wellmart.css` block. They add no colors.

```css
:root {
  --wm-tamano-portada: clamp(2.5rem, 1.5rem + 2.6vw, 4rem);
  --wm-interlineado-portada: 1.08;
  --wm-tamano-conclusion: 1.25rem;
  --wm-interlineado-conclusion: 1.875rem;
  --wm-ancho-evidencia: 27rem;
  --wm-ancho-carril: 5rem;
}
```

## 18. Correct and incorrect usage

| Topic | Correct | Incorrect |
|---|---|---|
| Color | Ivory background, white surface, the 80 px rail, and one green primary button per context. | An entirely green page or several competing primary buttons. |
| Accent | Small areas of terracotta for focus and `ROC`. | Terracotta as an error background or on every heading. |
| Typography | Fraunces for the cover, the operator question, and h1–h3; Source Sans 3 for everyday tasks; the conclusion at 20/30 px. | Fraunces in tables or 12 px text, or more than two interface font families. |
| Data | `1,234.56 MXN`, right-aligned with tabular figures. | `$1.234,56`, left-aligned or missing a currency code. |
| Headings | One h1 and consecutive heading levels even when visual styles change. | Choosing h4 solely for its size or using bold text as a heading. |
| Spacing | Use the scale to leave 32 px between sections and 16 px between groups within sections. | Arbitrary values of 7 px, 19 px, or 31 px. |
| Shapes | An 8 px radius on controls and 12 px on cards. | Organic shapes, sharp points, or one card per data point. |
| Icons | Tabler outline, 20 px, 2 px stroke, `currentColor`, and text. | Emoji, mixed icon families, or an icon alone for a critical status. |
| Badges | `Enviada` + `truck-delivery` + the specified colors. | A green dot without text or the value `lista_para_recoger`. |
| Tables | Visible header, monospaced order number, right-aligned numbers, and compact rows. | Turning rows into stacked cards on desktop or hiding headers. |
| Forms | Persistent label, specific help text, and an error next to the field. | A placeholder as a label or `Campo inválido` without explanation. |
| Answer | Conclusion, conditions, sources, actions, and explicit limitations. | A long sales pitch or a condition without a citation. |
| Citations | `POL-DEVO-002, sección 3` linked to the exact excerpt, with an evidence thread from the sentence to the passage. | `Fuente: documento interno` or a list of citations unrelated to the text. |
| Trace | Tool, memory scope, and sources consulted. | Displaying prompts, full SQL statements, or a chain of thought. |
| Escalation | Reason, verified facts, next step, and documented destination. | Inventing an email address, promising an exception, or hiding the notice. |
| Empty state | Explain the criteria and offer to review the order number or filters. | Reporting a connection failure as `0 pedidos`. |
| Motion | Transitions of 120–240 ms and a spinner with text. | Typewriter effects, animated numbers, or motion that ignores the reduced motion preference. |
| Accessibility | Double focus ring, 44 px targets, and status conveyed by color + icon + text. | `outline: none`, 20 px targets, or estimating contrast by eye. |
| Images | A Wellmart thumbnail alongside the name and SKU. | Third-party photography or identifying a product solely by its image. |
| Privacy | Address in a collapsible details section and a trace that omits full personal details. | Automatically copying an address or phone number into an escalation summary. |

## 19. Pending decisions

All visual decisions are final. The remaining decisions depend on information or agreements outside the scope of this guide.

| Open item | Required owners | Safe interim rule |
|---|---|---|
| **Official QA matrix for browsers and assistive technologies.** Target versions and screen readers are unspecified. | Product + QA + Accessibility. | Use semantic HTML and meet WCAG 2.2 AA. Wait until the team has run the test matrix before claiming certified compatibility. |
| **Production and ownership of product photos.** No in-house image library or SKU coverage information was provided. | Brand + Catalog + Legal. | Omit thumbnails and avoid third-party images. Always show the full name, SKU, and size. |
| **`microphone` icon and voice concept.** The current backend has no voice. | Product + Brand. | Keep `microphone` out of the version 1.3 icon reserve. `concepto-voz.html` remains a future proposal without a backend. |

## 20. Version history

| Version | Date | Change |
|---|---|---|
| 1.2 | Before v2 | Guide in force before the v2 frontend: top bar, 72 or 240 px navigation, and a 360 px panel. |
| 1.3 | 19 Dec 2026 | Adds the eight approved extensions: 80 px rail, compact desktop logo, 40 to 64 px cover title, operator question, 20/30 px conclusion, evidence thread, `.lateral` panel up to 432 px, and 56 px catalog search. `microphone` stays out. |
| 1.4 | 20 Dec 2026 | Documents the `ES \| EN` selector in `.home-topbar`, `.carril` (`80px`), and `.app-topbar`, using `--wm-*` tokens without interfering with `.app-nav` or `.cuenta`. The interface supports Spanish and English. |
