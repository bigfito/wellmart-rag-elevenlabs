# RF-66 · Query sources

[Español (México)](rf-66-fuentes-consulta.md) · **English (US)**

**Closed · Approved December 13, 2026 · Wave 7**

[Base document, sections 6.2 and 7 (Spanish)](wellmart-mongodb-rag-v1.docx) · [Traceability matrix](matriz-trazabilidad.en.md) · [v2 mockup (Spanish)](../frontend-mockups/v2/home.html)

## Objective

The operator can check why a source appears in the Evidence tab of the `/home` side panel, how it relates to the question, and whether it supports the agent's answer. From 1024 px the panel sits to the right of the thread. Below that width, the sources remain in that panel. The operator can browse one collection without losing their place in the other.

## Acceptance criteria

1. The panel identifies the query and explains in plain language how the system found sources that are still valid. The explanation reflects the search mode used for the turn, whether text, semantic, or hybrid.
2. Policies and FAQs have separate headings, counts, scroll areas, and navigation controls. The lists preserve retrieval order and may differ in length. Each collection has its own message when empty.
3. The «Citada» label and the «Solo las citadas» filter use the citations in the current answer. Sources the agent consulted but did not cite remain available for context. If a turn has no citations, the panel does not indicate that any document supports the answer.
4. The operator can identify related terms, read the full passage, and check its ID, validity, verification status, and score. Hybrid search displays the available text and semantic rankings. The score measures relevance to the search.
5. On mobile devices, the operator can switch between collections. Keyboard access remains available, and the essential content is readable without JavaScript.
6. Submitting a query with a page reload or with real-time activity displays the same information. When the operator returns to the conversation, the panel uses only the sources available for that turn. A new turn with no sources clears the previous results.

The mockup uses a sample query, rankings, and citations. The application uses data from the turn and preserves list order and source verification. Locally handled greetings, questions about capabilities, and requests for clarification skip document retrieval. This redesign is independent of the Atlas evaluation.

## Visual reference

[Desktop](img/rf-66-escritorio.png) · [Mobile](img/rf-66-movil.png)

## Verification

The sources view underwent 152 checks in Chromium across eight widths from 320 to 1440 px, with and without JavaScript. The tests used application templates and test data. They covered all three search modes, eight sections versus five questions, an empty collection, turns with no citations, the detail view, keyboard navigation, and scroll position restoration after clearing the filter. With JavaScript enabled, the tests simulated the event stream and verified that the view updated when the turn ended.

Reloading the page reuses the view from the last authorized turn in the active conversation if it is still available in the session or execution. If the view has expired, the history retains the citations. The application neither reruns the search nor reconstructs scores from incomplete data.

Screenshots of the implementation with test data on [desktop](img/rf-66-escritorio.png) and [mobile](img/rf-66-movil.png).

The [7A closeout report](historico/pruebas-7a/progreso/INDICE.en.md) supplements these checks. [Test cases](historico/pruebas-7a/CASOS.en.md) A04, A05, A08, C07, S03, and S04 cover RF-66.
