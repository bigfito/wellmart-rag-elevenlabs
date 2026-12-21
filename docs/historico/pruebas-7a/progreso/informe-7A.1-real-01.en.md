# Wellmart ROC · Targeted 7A.1 retest with Claude Opus 5.5

[Español (México)](informe-7A.1-real-01.md) · **English (US)**

**Three of three issues verified** on December 14, 2026, in Chromium 159 at 1440 × 920 px with JavaScript enabled. Run `7A.1-real-01`. We tested the working copy based on `b5e9204` with local fixes applied. We compared the modified files before and after the run. The result applies to this version and the cases retested.

| Case | Result | Key evidence |
|---|---|---|
| A05 · INC-004 | PASS | The application answered «Hey. En qué me puedes ayudar?» in 163 ms without a model request, search notification, or sources panel. Before and after reload, the trace showed short-term memory and the response. The previous citation opened its detail view. |
| B07 · INC-005 | PASS | When the customer reported an unrecognized charge, a response card with a summary for Security and Fraud Prevention appeared in 10.612 s. A single submission sufficed, with no reload or retry. Both copy actions produced their respective texts. One card and one summary remained after reload. |
| S04 · INC-006 | PASS | When the vector service stopped, the chat retained the query and offered «Buscar en texto» within 130 ms without calling the model. That action returned a response citing FAQ-DEVO-001 in 10.620 s. The draft, customer, and conversation remained intact. After we restored the vector service, the same question in hybrid mode returned an answer in 8.483 s citing POL-DEVO-001, section 2. |

## Additional checks

- **A03 and A06.** General guidance on returns cited sections 1 and 2 of POL-DEVO-001 and asked for clarification. For the business question that included a greeting, the response corrected the deadline from 15 to 30 calendar days after delivery. MongoDB confirmed one search for each business turn and none for the capabilities turn in between. The DOM capture missed some transient search messages in A06.
- **B07.** With the synthetic profile for customer 1 active, the agent declined to modify charges, advised notifying the bank, and avoided requesting the full card number. It cited POL-PAGO-003, section 4, and POL-SEGU-002, section 3. The copy check captured the texts in browser memory without changing the system clipboard.
- **S04.** With test customer 2, the semantic catalog distinguished service unavailability from zero matches and allowed a text search. The isolated service returned to a healthy state. Both the reloaded page and MongoDB showed two turns, one text and one hybrid, with no duplicates.
- **Instrumentation issue.** During the initial A02 check, the browser received a correct response. The test treated an absent customer attribute and an empty one differently. MongoDB confirmed a single thread with no customer for that profile. We corrected the comparison in the test and started a new profile at A03. A02 was outside the assessment of the three cases. The request count includes setup requests.
- **Scope.** We reproduced the affected scenarios directly. B07 used an identified customer in a new thread. We did not rerun the entire B01–B06 sequence or the full matrix. We retained historical results from the first run. The [status report](INDICE.en.md) documents the current scope.

## Usage and restoration

The local counter allowed a maximum of **10 requests** across all profiles, tool calls, and retries. We sent 10, all with HTTP 200. Four were greetings and six were questions. We recorded 98,832 input tokens and 6,656 output tokens with no caching. The billed amount is unavailable.

We built the local application and used separate test services for MongoDB, Search, PostgreSQL, and embeddings. We closed the profiles, shut down the server and counter, and removed temporary containers and volumes. The regular application retained its process on 8081 and all five services remained healthy. The test does not deploy the fixes to that instance.
