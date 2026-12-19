**English** · [Español (México)](Resultados-y-Evidencia.md)

# Results and Evidence

We tested Wellmart ROC like an auditor—measuring **finding the right source**, **giving the right answer**, **staying safe**, and **tracking the real AI bill** separately instead of hiding everything behind one number.

> **Important scope note:** Every result below was measured on **synthetic data** for a fictional retailer. These numbers prove technical discipline in a controlled benchmark—they are **not** claims about live store traffic or real revenue.

## Scorecard at a Glance

| What we checked | Verified result | Plain-language meaning |
|---|---|---|
| **30-question exam (`RF-41`)** | **30/30 passed** (`29/30` strict) | All 30 synthetic customer scenarios passed; one mild wording remark appeared on `Q29`, while still refusing the prohibited action. |
| **Critical safety questions (`Q22–Q30`)** | **9/9 passed** | Every escalation, missing-info, outdated-rule, and prompt-injection check succeeded. |
| **Outdated policy citations** | **0** | The assistant never cited a replaced or expired rule. |
| **Conversational check (`23a–23e`)** | **5/5 passed** | Separate test confirming greetings, history isolation, approved memory recall, summary decline, and customer clearing. |
| **Finding the right document (19 Qs)** | **19/19** local · **18/19** Atlas (hybrid, top 3) | In 19 policy questions with zero AI calls, hybrid search placed every required source in the top 3 results 19 times locally and 18 times on Atlas. |
| **Automated software tests** | **1,747** local tests + **133** PowerShell checks | Comprehensive automated test coverage on the frozen closing snapshot. |
| **Continuous Integration (CI)** | **6/6 green on `main`** | GitHub Actions checks Java, Node, Python, documentation links, and Windows scripts automatically on every push. |
| **Total final AI cost (Claude Opus 5.5)** | **$6.06 USD** (`$6.057800` exact) | Tracks AI model tokens for the initial 30-question run, the single re-grading pass, and the 5-step walkthrough *(excludes cloud database hosting)*. |

## Two Honest Stories Behind the Numbers

### 1. Why the Atlas search test scored 18/19—and why that was useful
On one question (`Q06`), Atlas's keyword search found one valid rule in 3rd place while its meaning-based search found a *different* valid rule in 3rd place. When the two lists were blended with equal weights, both dropped just past 3rd place. Inspecting that single miss taught us how hybrid blending behaves at the cutoff. Interestingly, the assistant still **passed `Q06` end-to-end** in the 30-question exam—showing why you should always measure search separately from final answers.

### 2. Why one question (`Q02`) was re-graded once—without regenerating answers
During the initial 30-question run, our software verifier had already confirmed `Q02` (`6/6` sentences backed by sources). However, the automated grading model split one two-sentence paragraph into **7 grades for 6 sentences**. Instead of quietly re-running the assistant until we got a cleaner score, we stopped immediately, saved the original answers, and authorized **one single re-grade** of those exact saved answers (with **zero** new assistant calls). It confirmed `6/6` supported sentences and `30/30` passed.

## What Would Still Be Needed for a Real Store?
Before using this approach with real shoppers, a business would add:
- Measurements on real operator traffic and real resolution times.
- Human review panels or a second, independent AI model family as the grader.
- Production backup and log deletion policies beyond the MongoDB deletion command.
- Live monitoring of cloud database costs, uptime, and latency.

Want the full audit trail? See the [Case Study](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/case-study.md) or [68-requirement traceability matrix](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/matriz-trazabilidad.md).

Next: [Try It Yourself →](Try-It-Yourself.md)
