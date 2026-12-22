[Español (México)](Resultados-y-Evidencia.md) · **English (US)**

# Results and Evidence

**What did the tests measure?** The current checks cover the software, the bilingual interface, bilingual voice, and the operational audit log without PII. The earlier `RF-41` evaluation measured answer quality on a fixed set of synthetic questions. Neither measures resolution times or sales in a live store.

## Current checks · `feat/auditoria-operativa-sin-pii` · `4b43ed1`

| Area | Evidence |
|---|---|
| Java | 129 classes, **1,828 tests**, 0 failures, errors or skipped tests. **323** cover the operational audit without PII |
| Node/JS | 21 files, **459 tests**, including 138 frontend tests in 6 files |
| Python | 13 corpus tests + 108 migration tests = **121 tests** |
| PowerShell | **133/133** contract checks with test doubles |
| PostgreSQL | **56/56** integrity rules satisfied, 0 violations |
| Real browser · M1–M9 | **257** cases in `--sin-llm` or **278** in `--completo` |

The [browser suite](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.en.md) covers sign-in, customer identification, orders, FAQs, policies, history, conversation, language switching and voice. The two plans overlap. Live tests used Claude Opus 5.5 for conversation (M7) and bilingual turns (M8). M8 passed **21/21** without the model and **26/26** in full mode. M9 covers the ElevenAgents session, the Listen / Review / Read aloud pipeline and the `/api/elevenlabs` contracts. Offline M9 uses local simulators and **0 credits**. The live smoke case is optional, needs separate authorization and stays out of the default `--sin-llm` path. The suite text is in `e2e-agent/suites/M9-voz-elevenlabs.md`.

**Test environment.** Java 25, Spring Boot 4.2.1, Spring AI 2.1.1, Claude Opus 5.5 (`claude-opus-5-5`) and PostgreSQL 18.7. MongoDB Atlas M10 runs MongoDB 8.0 with `voyage-4` via `autoEmbed` on `cluster-gcp-mx.dehxap.mongodb.net`. The local lab uses Community 9.0.8, `mongot` 1.79.1 and `voyage-4-nano`. Voice uses ElevenLabs with model `eleven_flash_v2_5`.

## Historical baseline · `v1.3.0`

| Measure | Result on the frozen dataset |
|---|---|
| Answer quality · `RF-41` | **30/30 passed**, **29/30 strict**. Q29 refused the prohibited action but added a minor remark. |
| Critical cases · Q22–Q30 | **9/9 passed**, with **0 outdated citations** across the evaluation |
| Independent reviews and separate conversation | **5/5** reviews and **5/5** conversation checks (23a–23e) |
| Hybrid retrieval without the model | Required sources in the top three for **19/19** questions locally and **18/19** on Atlas |
| Regression and CI | 1,747 local tests plus 133 separate PowerShell checks. CI passed 6/6 jobs at `b5b01e7`. |
| Model usage | **USD 6.057800** for the run, one reassessment and the conversation. Database hosting excluded. |

**Why did Q06 pass despite the search miss?** On Atlas, text and semantic search each ranked a different valid source third. Combining the rankings pushed both below the cutoff. The final answer still passed its own checks.

**Why reassess Q02?** The grader returned seven judgments for six sentences. One reassessment of the saved answers confirmed all six sentences had support. The copilot generated no new answers.

For the methods and limits, see the [case study](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/case-study.en.md) and [68-requirement matrix](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/matriz-trazabilidad.en.md). A live deployment would still need operator feedback, independent grading and monitoring of latency and costs.

[Next · Try It Yourself →](Try-It-Yourself.md)
