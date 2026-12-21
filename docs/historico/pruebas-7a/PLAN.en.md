# Wellmart ROC · Phase 7A end-to-end test plan

[Español (México)](PLAN.md) · **English (US)**

**Proposal dated December 14, 2026.** Baseline on `main` · `b5e9204`. [First run completed with findings](progreso/INDICE.en.md).

## Decision to make

Determine whether an operator can handle both a general inquiry and an inquiry involving an identified customer from start to finish, verify the evidence supporting the response, protect data, and resume work after an interruption. Decide whether the version can advance to 7B or needs another stabilization round.

Prioritize [the three issues](../../incidencias.en.md), [query sources](../../rf-66-fuentes-consulta.en.md), [customer bar B](../../rf-67-cliente-identificado.en.md), and [agent activity](../../rf-63-actividad-agente.en.md). Also test access, catalogs, customer memory, history, tools, privacy, and failure handling. Use the [matrix](../../matriz-trazabilidad.en.md) and base document v0.46 as functional references.

The full RF-42 test, formal scoring of the 30 RF-41 questions, and documentation closeout belong to 7B. The questions selected here help detect regressions. RF-64 remains on hold. Migration, code changes, bulk loading, customer deletion, load testing, and all deployments are out of scope.

## Execution order

```mermaid
flowchart TD
  P["P01 a P04 · Preparar y verificar una vez"] --> A["A · Conversación y fuentes"]
  P --> B["B · Cliente, pedidos y memoria"]
  P --> C["C · Catálogos y experiencia de uso"]
  A --> U{"¿Finalizaron los tres frentes?"}
  B --> U
  C --> U
  U -->|Sí| S["S01 a S06 · Pruebas exclusivas y restauración"]
  U -->|Bloqueo| R["Documentar y reanudar desde el caso pendiente"]
  R --> U
  S --> V{"¿Cumple la salida?"}
  V -->|Sí| D["Candidato para 7B"]
  V -->|No| F["Corregir y repetir los casos afectados"]
```

| Block | Cases | Owner | Estimated time |
|---|---:|---|---:|
| P · Setup and automated regression testing | 4 | Coordinator | 15–25 min |
| A · General workflow and grounded response | 10 | Subagent A | 35–50 min |
| B · Identification, transactions, and continuity | 10 | Subagent B | 45–65 min |
| C · Catalogs and devices | 7 | Subagent C | 30–45 min |
| S · Isolation, recovery, and cleanup | 6 | Coordinator with one tester | 25–40 min |
| Report and decision | — | Coordinator | 10–15 min |

**Three subagents recommended.** With three, A, B, and C start after P. The expected critical path runs through B. With two, one handles B and the other handles A followed by C. With one, run A, B, and C in that order. Reuse the same testers for P and S if needed. The coordinator does not start a fourth workstream.

| Capacity | Estimated elapsed time |
|---|---:|
| 3 subagents | 95–145 min |
| 2 subagents | 115–175 min |
| 1 subagent | 160–240 min |

Estimates assume one pass with healthy services, available accounts, and tests ready to run. They exclude repairs, waits for access, and reruns. If the model supports only one turn at a time, alternate calls from A and B and continue UI checks in parallel. Reduce concurrency if browsers share a profile or desktop control is exclusive. Maintain the same coverage.

## Setup and assignments

1. Read [all 37 cases](CASOS.en.md). Create a run using the [test log](README.en.md). Record the SHA, URL, `America/Mexico_City` time zone, versions, time, operator for each profile, and reference data. Evidence from previous runs provides background. Each result must correspond to this build.
2. Use a local test environment with synthetic data, separate from your personal session. Verify the instance origin and port before use. If someone else has an instance running, leave it intact and prepare an isolated copy or reserve a time slot. Changing the port alone does not isolate the databases.
3. Run P once with no concurrent browsing. Maven writes to `target`, and some integration tests count sessions before and after execution. Never run two suites against the same database at once. Before running the verifier and S05, confirm that wellmart_prueba is disposable and reserved exclusively for this run. Test 06 drops and recreates its temporary database. Use an isolated build copy if the application is already running.
4. Reserve separate browser profiles even with one tester. Use available fictitious accounts or equivalents. A handles general inquiries with `maria.lopez`. B uses `teresa.aguilar` with Ana Solís, customer 1. C uses `raul.ceballos` with Bruno Keller and a synthetic customer record with a long name if available. Each profile keeps its cookies only for the duration of the run. Avoid opening the same sessions in two workstreams. If accounts are scarce, run sequentially and sign out when switching profiles. S01 requires two distinct operators.
5. Before B, verify that order WM-0016 belongs to customer 1 and WM-0002 belongs to a different customer. Reserve a disposable copy of the data for customer memory approvals. For B10, reserve a customer other than Ana and Bruno with no existing preferences. Record the initial state without exporting content. If an identical preference already exists, use a clean copy. Never clear Ana’s memory in the shared environment to prepare the test.
6. For live model tests, use only the application configuration and budget authorized for this run. Record the model, request count, and cost if available. If access or funding is unavailable, mark those cases as blocked and proceed with the others. Never save credentials, session tokens, or authentication files. Keep detailed prompt logging disabled.
7. Distribute the [assignments](PROMPTS.en.md) (Spanish). Each workstream writes only to its own log. Report critical defects immediately and all others at the end. Before S, wait for confirmation that no turns are in progress. When finished, repeat the health check and restore the environment to its initial state.

### Coordinator commands

Run these commands in PowerShell from the root of the test copy. Check each command’s exit code. The test commands belong to P. Run the startup command only if you need your own instance.

```powershell
git rev-parse HEAD
git status --short --branch
docker compose ps
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1
node --test src/test/js/*.test.js
.\mvnw.cmd -Pintegracion verify '-Dit.test=*IT,!AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion'
```

The integration profile includes unit and web tests. In FallosServicioTests, review scenarios for MongoDB and PostgreSQL unavailability, context continuity, and draft preservation. Record them as simulations. Keep the [wave 6 exclusion](../../matriz-trazabilidad.en.md) for the method that writes temporary passwords. Verify that Surefire and Failsafe ran tests, all other classes were included, and no other tests were skipped. Record actual totals separately. If the run discovers zero cases or ignores the exclusion, stop and review the selection. RF-47 smoke tests alone cannot verify RF-09 with the restricted user.

```powershell
.\mvnw.cmd spring-boot:run
```

Open `http://127.0.0.1:8081/home` or the reserved URL. The application must start with up-to-date resources. Use **Conectar agente** and **Desconectar agente**. The [demo script](../../../guided-demo/guion-demo.en.md) contains historical steps involving «Terminar conversación» and data deletion. Use the cases in this matrix in their place.

## Criteria and evidence

- **PASA** requires observing all conditions, documenting the outcome, and providing verifiable evidence. A case with multiple variants passes only if all variants pass. Attach results for each variant. Evaluate model responses for meaning, facts, source, and action without requiring exact wording.
- **FALLA** indicates a reproducible discrepancy or an incorrect result even if a later attempt passes. Open an issue with the case, SHA, environment, steps, expected and observed results, frequency, severity, and evidence. Preserve the first failure.
- **BLOQUEADA** indicates a missing dependency, data item, or means of verification. If an observed defect is the cause, the first case fails and dependent cases are blocked. **PENDIENTE** means no one has run the case.
- **Live (Real)** requires the actual application, browser, and local services. Conversation workflows that call the model require live Claude access. **Automated (Automática)** identifies supporting tests or checks. **Isolated (Aislada)** identifies controlled tests on a disposable instance. A test double or mockup can never validate a live workflow.
- Save only cropped screenshots and sanitized notes in the run directory. For conversations, record the synthetic query, observed response, sources, tool, and times to first activity and final response. For UI checks, note the browser, width, JavaScript setting, and keyboard use. Avoid full HAR files, headers, session identifiers, personal data, and secrets of any kind. Record the relative URL without sensitive parameters.
- **Critical** for exposure across customers or operators, unauthorized writes, data loss, or a dangerous response. Stop the affected workflow and alert the coordinator. **High** for failures involving an essential workflow, a citation, one of the three issues, or recovery. **Medium or low** for localized problems without functional risk. Classify by observed impact.

## Boundary data and risks

| Risk | Prevention or response | Owner |
|---|---|---|
| No customer records with maximum-length names | In the synthetic copy, reserve the name «María Fernanda de los Ángeles Gabriela Isabel del Carmen Rodríguez de la Torre y Fernández del Valle» and another name consisting of 100 consecutive W characters. Count the full value after joining the given name and surname. If the schema prevents a variant, document the limitation and provide the automated RF-67 evidence separately. | Coordinator and C |
| Matches difficult to reproduce | For A04, check different result set sizes and an empty collection. If the real corpus cannot produce a variant, run a separate controlled check with synthetic data. Verify hybrid mode in the chat, text fallback in S04, and all three modes in the catalogs. | A and C |
| Shared session state | Never exchange cookies. Reserve S01 and S02 for interactions across sessions or tabs. Discard contaminated results and repeat with fresh profiles. | Coordinator |
| Variable responses or insufficient budget | Check the claim against the source and actual data, preserve the first failure, and do not repeat the test just to obtain a favorable response. | A and B |
| Failure to recover after an outage | Suspend dependent tests. Restore the copy, record the last healthy state, and recheck P02. | Coordinator |

## Decision and resumption

The proposed goal is **37 of 37 cases passed** with evidence, no blockers, no open critical or high-severity defects, and no changes left to undo. Publish suite results and case results separately. Automated test counts alone do not establish documentation approval.

If discrepancies arise, provide a prioritized list, owners, and retest conditions. In a new run, preserve the initial result and repeat the case, its dependents, and a control workflow from the other workstream. After a version change, recheck P and essential workflows on the new SHA. If any condition remains blocked, the assessment stays pending. Once the goal is met, recommend advancing to 7B without automatically changing the status of requirements or issues.
