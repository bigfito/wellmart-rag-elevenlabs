# Wellmart ROC · Static screen catalog

**English** · [Español (México)](README.es.md)

Open the [catalog](index.html) directly in your browser. Its 23 Spanish-language views cover sign-in, conversation states, agent activity, orders, history, FAQs, policies, search results and a controlled error. To serve them locally, run `npm run dev` from this directory.

## Explore a conversation

In [Ana Solís’s conversation](home.html), open **Contacto**, select a citation, expand **Cómo se obtuvo la respuesta** and toggle **Solo las citadas**. Switch between **Historial** and **Memoria** in the customer panel. On mobile, use **Historial y memoria** to open the panel.

The order [WM-0016](pedido-detalle.html) and all other examples use synthetic data. Forms display a static-mode notice. They cannot authenticate users, save memory, run searches or send requests. The five RF-63 views show fixed points in a turn.

## Regenerate

From the repository root, use Java 25 and the Maven wrapper.

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```

The exporter in `src/test/java/cloud/bigfito/rag/mockups/` uses MockMvc with isolated services, the production Thymeleaf templates and the synthetic Wellmart corpus. The live `/fuentes` route redirects to FAQs. For [the hybrid search example](fuentes.html), the exporter checks that redirect and renders the existing sources template with sample results. It fills the activity area without opening an event stream.

Regeneration replaces the HTML, CSS, assets and browser script. Edit the source templates or test fixtures to change the output. The catalog template and the single static adapter live under `src/test/resources/`. The exporter checks local links, anchors, resources and key states before reporting success.

CSS and assets come directly from `src/main/resources/static/`. License notices accompany [Source Sans 3](assets/fonts/SourceSans3-OFL.md), [Fraunces](assets/fonts/Fraunces-OFL.txt), [IBM Plex Mono](assets/fonts/IBMPlexMono-OFL.txt) and the [icons](assets/icons/LICENSE).
