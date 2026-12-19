# Wellmart ROC · v2 mockups

**English** · [Español (México)](README.es.md)

The v2 proposal covers the 23 v1 views and adds a voice concept. Open the [catalog](index.html) in a browser. It needs no server or connection. The interface is in Spanish.

One idea organizes the interface: **every statement is read next to its evidence**. Selecting a sentence in the answer shows the supporting passage in the right panel, with the exact quote highlighted. Below 1024 px, the evidence opens under the sentence.

| Group | Views | What changes from v1 |
|---|---|---|
| Conversation | [Answer](home.html), [no customer](home-sin-cliente.html), [escalation](home-escalamiento.html), [insufficient information](home-abstencion.html), [another customer's order](home-acceso-pedidos.html) | A narrow navigation rail and one customer line replace the three top bars. The question heads each turn. Evidence, History, and Memory share the panel |
| Agent activity | [Working](home-actividad-trabajando.html), [steps](home-actividad-expandido.html), [failed](home-actividad-fallida.html), [canceled](home-actividad-cancelado.html), [reconnecting](home-actividad-reconectando.html) | Progress takes the place of the answer being prepared |
| Customers | [Orders](pedidos.html), [order detail](pedido-detalle.html), [history](historial.html), [past conversation](historial-detalle.html) | An order opens with its shipping progress. A past conversation is read with its evidence |
| Knowledge | [FAQs](faqs.html), [FAQ detail](faq-detalle.html), [policies](politicas.html), [policy detail](politica-detalle.html), [sources](fuentes.html) | Search is the main action. The cited section is highlighted on arrival |
| Access and errors | [Sign-in](login.html), [wrong credentials](login-error.html), [locked account](login-bloqueado.html), [error](error.html) | Sign-in explains the product with one statement and its policy |
| Future proposal | [Voice concept](concepto-voz.html) | The current backend has no voice, and the mockup uses no audio or microphone |

The v2 brand changes are incorporated in [BRANDING.md](../../branding/BRANDING.md) version 1.3. The Spanish notes for those extensions remain in [AMPLIACIONES-MARCA.es.md](AMPLIACIONES-MARCA.es.md).

## Backend connection

- **Preserved:** routes, methods, form fields, identifiers, and the `data-*` attributes the scripts use.
- **Unmodified production scripts:** `iconos`, `interfaz`, `fuentes-consulta`, `acceso`, `catalogo`, `identificar-cliente`, `clientes-pedidos`, `conexion-agente`, and `memoria-cliente` are exact copies from `src/main/resources/static/js/`. So is `css/wellmart.css`.
- **New application script:** [evidencia.js](js/evidencia.js). It reads data the templates already emit and never calls the server. Without it, a citation opens the current dialog.
- **Mockups only:** [estatico.js](js/estatico.js) stops submissions and [voz.js](js/voz.js) drives the voice concept.

`chat.js` and `historial.js` need the server and are not loaded here.

## Integration

The 23 operational views and [evidencia.js](js/evidencia.js) are already integrated in `src/main/resources/`. The templates use the rail, the `lateral` panel, the Evidence tab, the account menu, and the collapsible customer identification form. The current stylesheets are `wellmart.css`, `base.css`, `conversacion.css`, `paginas.css`, `pedido.css`, and `acceso.css`.

`concepto-voz.html` remains a future concept, with no backend, audio, or microphone.

Integration required no changes to controllers, services, or databases.

## Data

All data is synthetic. The answers' statements were written for the mockup, and their quotes are literal sentences from `POL-DEVO-001` and `POL-ENVI-004` in the [knowledge base](../../knowledge-base/README.md). The catalogs show real rows from that corpus: 55 policies and 87 FAQs. Only `POL-DEVO-001` and `FAQ-DEVO-001` have a detail page. Source positions and scores are examples.

Fonts and icons keep their licenses: [Source Sans 3](assets/fonts/SourceSans3-OFL.md), [Fraunces](assets/fonts/Fraunces-OFL.txt), [IBM Plex Mono](assets/fonts/IBMPlexMono-OFL.txt), and [Tabler Icons](assets/icons/LICENSE).
