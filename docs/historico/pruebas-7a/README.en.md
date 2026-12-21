# Running Wellmart ROC tests · 7A

[Español (México)](README.md) · **English (US)**

The [7A technical closeout](progreso/INDICE.en.md) covers the 37 applicable cases and cumulative results from December 2026. The identifiers below are examples from that phase. For a rerun, use an isolated test copy and a new identifier. The environment check drops and recreates the disposable smoke test database.

1. Read [PLAN.en.md](PLAN.en.md) and [CASOS.en.md](CASOS.en.md). If using the ZIP, extract it from the repository root at the agreed version. Links to the corpus and records require a local copy of the project.
2. From the root, reserve a new ID for each version and attempt. The script manages the test log. It does not run Maven, the application, or model tests.

```powershell
$run = '7A-b5e9204-01'
.\docs\pruebas-7a\registro.ps1 -Accion Preparar -Corrida $run
.\docs\pruebas-7a\registro.ps1 -Accion Resumen -Corrida $run
```

3. Fill in the header in `target/pruebas-7a/<ID>/informe.md`. Record the versions of the instance and its services separately. Run P and distribute the [prompts](PROMPTS.en.md) (Spanish) to new chats based on the selected capacity.
4. Each block has a run folder named P, A, B, C, or S with its own `casos.csv`. Preserve the columns, row order, UTF-8 encoding, and semicolon delimiter. Close the CSV before handing control to another tester. Keep this work out of Git. Do not run `mvn clean` or delete `target` during a run. Copy the sanitized report to permanent storage before cleaning the build.
5. The owner of each case updates the log and saves a text file or screenshot with sanitized evidence alongside it. For multiple items, use an index such as `A04.md`. For each blocked case, also record the reason and the action needed to unblock it. Avoid login details, real people’s names, and strings that spreadsheet software might interpret as formulas.
6. To resume, run only `Resumen` with the same ID. Confirm that the SHA, sessions, and data are unchanged. If context was lost, restore the preconditions and document this in the notes. If the SHA changed, start a new run. Preserve previous results.
7. After block S, run `Resumen` again. The script checks log integrity and file presence. The coordinator reviews the contents, validates the actual results, and signs the assessment in `informe.md`.

| Editable field | Contents |
|---|---|
| Estado | PENDIENTE, PASA, FALLA, or BLOQUEADA |
| Ejecutor | Case owner’s alias |
| Medio | REAL, AUTOMATICA, AISLADA, MIXTA, or SIN_ACCESO. MIXTA must include the live workflow and distinguish supporting evidence. SIN_ACCESO applies only to blocked cases. |
| Observado | Specific result, variations, and deviation from the expected outcome |
| Evidencia | Name of a nonempty file in the same folder, such as `B04.md` |
| Incidencia | Existing ID or provisional reference, such as `7A-B04-01`, required on failure |
| Gravedad | CRITICA, ALTA, MEDIA, or BAJA on failure |

**Closeout deliverable.** Identify the version, date, testers, model, and environment. Break down results by block and report live runs, simulations, omissions, and available cost figures separately. Include the status of INC-001 through INC-003 and RF-66/67, defects by severity with evidence, restoration status, the owner of the next step, and the assessment. The template is under [progress](progreso/_PLANTILLA.en.md).
