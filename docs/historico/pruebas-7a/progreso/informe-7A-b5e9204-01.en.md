# Wellmart ROC · 7A end-to-end test results

[Español (México)](informe-7A-b5e9204-01.md) · **English (US)**

**Historical results before the fixes and scope change.** See the [current status](INDICE.en.md). 34 of 38 cases passed. Three failed and one listening check was blocked. The two highest-impact failures prevent users from seeing an escalation in time and continuing with text search when vectors are unavailable.

| Block | Passed | Failed | Blocked | Pending | Evidence in the package |
|---|---:|---:|---:|---:|---|
| P · Setup | 4 | 0 | 0 | 0 | P/casos.csv |
| A · General conversation | 9 | 1 | 0 | 0 | A/casos.csv |
| B · Customer, orders, and customer memory | 9 | 1 | 0 | 0 | B/casos.csv |
| C · UI and catalogs | 7 | 0 | 1 | 0 | C/casos.csv |
| S · Isolation, recovery, and closeout | 5 | 1 | 0 | 0 | S/casos.csv |
| **Total** | **34** | **3** | **1** | **0** | **38 cases** |

## Fix priorities

Each failure occurred on the only attempt for that case. The observed frequency does not measure the production error rate. The [issue log](../../../incidencias.en.md) records the steps and technical hypotheses.

| Case and severity | Result and impact | Proposed owner and retest criteria |
|---|---|---|
| **B07 · INC-005 · High** | After a report of an unrecognized charge, the server saved the escalation to Security in 8.6 s. After 140 s, the chat still had not displayed it. Retrying failed to retrieve it. Reloading displayed the correct response and summary. | Conversation UI. Distinguish the response text from the escalation summary. Use B07, B08, and S03 to verify copying, delivery, and recovery of a single card. |
| **S04 · INC-006 · High** | When vectors were unavailable, the JavaScript chat retained the question but hid «Buscar en texto». The catalog and native HTML submission both offered the fallback. Hybrid mode worked again in the same thread after service restoration. | Activity server and UI. Explain the cause and offer text search when appropriate. Repeat S04 and S03 without duplicating turns or switching customers. |
| **A05 · INC-004 · Medium** | «Hey. En qué me puedes ayudar?» received a useful local response. The activity view announced a policy search that the application had skipped, and the trace showed «Sin resultados». | Activity, memory, and chat. A05 must omit the nonexistent search both live and in history. A06 must retain the actual search. |
| **C08 · Historical** | Keyboard navigation, reduced motion, focus, tabs, scrolling, and a single response all met expectations. The announcement region updated, with a repeated initial write. The 26.8 s Narrator recording contained no intelligible speech. We could not determine what the operator hears. | Removed from scope after the run. No action pending. |

## Functional checks

- **INC-001** · A01 and A10 confirmed one readable greeting and farewell per thread, including after reload. B04 acknowledged the customer without using their name. Both context documents loaded.
- **INC-002** · A03 answered the general returns query with brief guidance and a follow-up question. A04 opened POL-DEVO-001, section 1, and verified its contents.
- **INC-003 and RF-63** · The capabilities response was corrected. Explaining the process requires the INC-004 fix. Escalation recovery remained pending in this run.
- **RF-66** · A04 verified 10 actual sections and 10 actual FAQs, differentiation of citations, filtering, reload, and independent scrolling. The 4/2, 3/0, and 0/3 variants used controlled data. C07 covered navigation without JavaScript. S04 leaves an unresolved dependency in the chat.
- **RF-67 and RF-65** · Five filters aligned on desktop. The bar, contact details, and actions worked with 100-character names, with and without spaces. C06 checked 320, 390, 768, and 1440 px. We emulated 200% using a reduced CSS width and DPR 2 without changing native zoom.
- **Orders and customer memory** · B04 checked WM-0016 against the test status and tracking number. B06 protected another customer’s order with a generic notice and rejected the status change. B08 through B10 verified discard, approved persistence, read-only access, and customer switching.
- **Concurrency and privacy** · S01 and S02 verified separate profiles, a 409 conflict with the draft intact, and a stale proposal that had no effect. S03 recovered a single turn after a channel disconnect and preserved the cancellation without previous sources. We corrected the test URL pattern and documented both attempts. A review of 22 traces found none of the identifiers under review and no duplicate turns.
- **Catalogs** · C02 through C05 covered 87 frequently asked questions, 55 grouped policies, all three modes, and preservation of punctuation, spaces, ordering, and navigation.

## Execution and limitations

**7A-b5e9204-01** · December 14, 2026, Mexico City · `main` at `b5e920404aca54945d58714021712e8b2d8771cd`. The coordinator ran P and S and the additional Narrator test. Three subagents used independent profiles for A, B, and C.

Temporary Git checkout on 127.0.0.1, port 18081, Chromium 159.0.8154.6, Docker project roc7a01. The setup included a copy of the FAQ and policy corpus, 227 sections, 2048-dimensional vectors, test orders, and test operators. The verifier in the checkout read the isolated ports from the environment. We recorded the initial local counter blockage, which occurred before any request reached the provider, separately from the functional results for A01.

**Claude Opus 5.5** · 50 of 50 requests, including tool rounds and setup. All 50 returned HTTP 200. The counter recorded 447,306 input tokens and 24,917 output tokens without caching. Request start times ranged from 00:25:40 to 00:39:54. Network durations totaled 249.17 s with concurrent work. The billed amount is unavailable. This run has exhausted its quota.

| Supporting test | Result | Scope |
|---|---:|---|
| Java Surefire | 1,016 passed | P/maven.txt |
| Failsafe | 131 passed across 17 classes | Planned exclusion of the operator registration method in AccesoIntegracionIT that writes temporary passwords |
| Node | 36 passed | P/node.txt |
| MongoDB 06 | 66 checks passed | S/permisos.md, restricted user wellmart_pruebas in wellmart_prueba |

Supporting suites include simulations and count separately. We did not use the accessibility tree as a substitute for the unsuccessful listening check. The review of sensitive information was limited to automated controls and the sample traces. RF-64 remains on hold.

## Coordinator’s closeout

The first exit check found two profiles with maximum-length names and no default address. We removed only those two synthetic profiles, which had no orders or addresses. All 50 PostgreSQL rules showed zero violations, and we repeated the full check. S/S06.md contains restoration details, and S holds both health check outputs. We retained the sanitized logs and evidence from the run.

The original criterion required 38 of 38. INC-005 and INC-006 took priority, followed by INC-004. On the new SHA, repeat P, the affected cases, their dependents, and one check from the other workstream before deciding on 7B. Fixes, formal closeouts, and the full 7B evaluation fall outside this run.
