# 7A technical closeout

[Español (México)](INDICE.md) · **English (US)**

**37 of 37 applicable cases passed across the runs.** On December 14, 2026, the project owner removed C08 from scope. The table combines the [initial run](informe-7A-b5e9204-01.en.md) and the [targeted retest](informe-7A.1-real-01.en.md). The original reports retain the evidence for each version.

| Block | Passed | Failed | Blocked |
|---|---:|---:|---:|
| Setup | 4 | 0 | 0 |
| General conversation | 10 | 0 | 0 |
| Customer, orders, and customer memory | 10 | 0 | 0 |
| UI and catalogs | 7 | 0 | 0 |
| Exclusive checks and closeout | 6 | 0 | 0 |
| **Total** | **37** | **0** | **0** |

## 7A.1 verification · December 14, 2026

The same conversation, customer, and UI subagents fixed [INC-004, INC-005, and INC-006](../../../incidencias.en.md), respectively. The coordinator reviewed the code and confirmed that the eleven modified source and test files matched the tested copy.

| Check | Result |
|---|---|
| Surefire | 1,020 of 1,020 |
| Failsafe | 131 of 131 across 17 classes. Same operator registration exclusion as in 7A |
| Node | 42 of 42 |
| Chromium with MVC templates and simulated transport | 14 of 14 at 320 and 1440 px. Reproduced the original defect and verified rejection of a tampered response |
| Chromium connected to Spring Boot with a simulated model | Sign-in, customer identification, escalation, capabilities, induced vector service failure, text fallback, hybrid retrieval, and reload without duplicates |

The first Java run revealed two tests that depended on fixed event numbers and a session that skipped customer revalidation. The test doubles now generate controlled events, and the test requires rejection when the customer is missing. We restored the missing question document to the working copy. Setup failed on the first integration run because the four demo accounts were missing. We created synthetic accounts and reran the entire block.

We used separate test databases and the local embedding service for normal queries. We induced the failure in the test application. We removed temporary resources and left the regular process running on 8081. We made **zero additional calls to Claude**.

## Targeted retest with the live model

The subsequent run `7A.1-real-01` used the 10 additional authorized requests. A05, B07, and S04 passed. No cases remain blocked within the current scope.

## Coordinator’s assessment · December 14, 2026

**7A is closed and 7B begins.** The baseline version is `cb0fb48`. The hashes of the eleven modified source and test files match those from the targeted retest. The RF-47 environment check, all 1,020 Java tests, and all 42 Node tests passed on a clean checkout of that version. The results for the 131 integration tests on the same code and the live verification of the three corrected workflows still stand.

The 37 results are cumulative. We did not rerun the entire matrix in a single attempt. This closeout covers the local application. RF-64 remains outside active work. The formal RF-41 evaluation and the RF-42 test are recorded separately in 7B.

[Instructions and log](../README.en.md) · [Test matrix](../CASOS.en.md) · [Template](_PLANTILLA.en.md)
