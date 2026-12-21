# Continuous integration

[Español (México)](integracion-continua.md) · **English (US)**

This guide describes the [`.github/workflows/ci.yml`](../.github/workflows/ci.yml) workflow. It uses no secrets, private files, Docker, Atlas, or live model. It excludes the `integracion` and `evaluacion` Maven profiles. The former requires the lab and the latter requires an authorized run.

The workflow runs automatically on `main` (6/6 jobs green), following the historical [validation branch run](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213). The README and technical guide badges track `main`:

```markdown
[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml)
```

Branch protection for `main` should require the `Resumen` job. This job reads results and totals from the other jobs’ outputs without checking out the repository again. It prints the run URL, `github.sha`, Java classes and tests, Node files and cases for Linux and Windows, tests in each Python group, and documents checked. It fails if any job finishes with a status other than `success` or if any of those nine totals is missing, zero, or otherwise fails the positive integer check. PowerShell contracts contribute no total to the summary because they can legitimately be absent before P07. When the inventory includes P07, its contracts are mandatory. The Windows job fails if any contract fails, is missing, or reports no count.

## Inventory

All runners start with `git ls-files`. Runs exclude untracked files, even those under `scripts/ci/` or named like tests. The `scripts/ci/*.test.mjs` tests therefore run only once staged or committed. No runner assumes a fixed number of files or cases. A new suite qualifies by name as soon as Git tracks it.

## What each job runs

| Job | Platform | Checks | Command |
|---|---|---|---|
| Java 25.0.5 | `ubuntu-24.04`, Temurin 25.0.5, Node 24.23.0 | The script clears `target/surefire-reports`, runs `./mvnw -B verify -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF` with a fresh `-Dci.invocacion=<uuid>`, and requires that ID in each class’s XML. Reports from other runs fail even if newer than the source. Classes follow Surefire conventions (`Test*.java`, `*Test.java`, `*Tests.java`, `*TestCase.java`) and contain test annotations. The job excludes `*IT`. Missing classes, zero tests, `Skipped` above zero, failures, errors, and nonzero Maven exit codes all fail the job. | `node scripts/ci/exigir-surefire.mjs -- ./mvnw -B verify -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF` |
| Node 24.23.0 | `ubuntu-24.04` | Tracked `*.test.js`, `*.test.cjs`, `*.test.mjs`, and `*.spec.js` files that call neither `powershell` nor `pwsh`. Each file runs separately. Its cases come from the `test:summary` that `node:test` emits for that file. The runner counts registered and executed cases without scanning for a specific function name (`import prueba from "node:test"` is valid). A file that registers no cases fails even if `node:test` lists the file itself as a passing test. Any `skip`, `todo`, cancellation, or failure fails the file. | `node scripts/ci/ejecutar-node.mjs --plataforma linux` |
| Python 3.13.14 and uv 0.13.13 | `ubuntu-24.04` | Each tracked `test_*.py` runs separately. The module name must match exactly. `test_uno` does not cover `test_uno_dos`. Neither `skipped=` nor an untracked file counts. | `node scripts/ci/ejecutar-python.mjs corpus` and `migracion` |
| Public documentation | `ubuntu-24.04`, full history | Tracked Markdown outside private coordination files. Checks relative links, paths starting with `/`, angle-bracket destinations, HTML anchors, GitHub numbering, tracked images present on disk, and `blob/<commit>` with a valid anchor or range. Links to `blob/main` use tracked files in the checkout under review. A pinned link fails for lack of evidence if the commit is missing locally. | `node scripts/ci/verificar-enlaces.mjs` |
| PowerShell contracts and Node on Windows | `windows-2022`, Node 24.23.0 | First, tracked Node files that call `powershell` or `pwsh`. Next, tracked `*.Tests.ps1` and `*.pruebas.ps1` files that pass the inclusion rules and the declared mandatory contracts described under [Preparing a P07 contract](#preparing-a-p07-contract). | `node scripts/ci/ejecutar-node.mjs --plataforma windows` and `scripts/ci/contratos.ps1` |

Linux and Windows split a single Node inventory. Each file runs on exactly one platform and together they cover the entire inventory. On Windows, running `ejecutar-node.mjs` without `--plataforma` processes the full inventory once. The Node totals in the summary group cases by platform and combine product suites with `scripts/ci` regression tests.

The Java job suppresses Spring’s temporary password notice, validates Surefire counts, and prints only the verified summary. It discards raw Maven output. If the run fails, reproduce the command locally. After a successful run, the job checks text files and publishes only the `target/surefire-reports/*.txt` reports for 14 days. A password notice or an unreadable file fails the job before it publishes the artifact.

## Running the checks locally

From the root of a checkout where Git tracks all files, use JDK 25, Node 24, and Python 3.13.

```powershell
node scripts/ci/exigir-surefire.mjs -- .\mvnw.cmd -B verify -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF
node scripts/ci/ejecutar-node.mjs
node scripts/ci/ejecutar-python.mjs corpus
uv venv --python 3.13.14 target/venv-ci
uv pip install --python target/venv-ci/Scripts/python.exe -r migration/requirements.txt
node scripts/ci/ejecutar-python.mjs migracion target/venv-ci/Scripts/python.exe
node scripts/ci/verificar-enlaces.mjs
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/ci/contratos.ps1
```

New files remain outside the inventory until staged. To try the full suite without touching your working repository, clone the branch into a temporary directory, copy the new files there, and stage them in that copy with `git add`. No commit is necessary.

On Ubuntu, the virtual environment’s Python interpreter is `target/venv-ci/bin/python`. The link checker compares paths against the Git inventory, so case mismatches fail even on Windows.

## Troubleshooting

| Symptom | What to check | What to avoid |
|---|---|---|
| `Informe ajeno a la invocación vigente` | Whether `target/surefire-reports` contains reports from a different Maven invocation | Do not launch Maven separately and reuse its reports |
| A class is missing or reports `Skipped` | That class’s Surefire report | Do not add classes from another run or count `*IT` |
| `Archivo vacío` in Node | Whether the file registers a case at load time. A `test()` inside an untaken `if` branch, a comment, or a reference without a call does not count | Do not count the filename as a case or insist that the function be called `test` |
| Node omits a case or marks it `skip` or `todo` | The file’s `test:summary`. Executed cases equal passes plus failures | Do not track only part of the file or move it to the other platform |
| Python returns a nonzero exit code or `skipped=` | Output from that exact `test_*.py` module, rather than a longer name containing it | Avoid directory discovery because it would include untracked files |
| CI rejects a link that exists on disk | The path must be tracked and still present on disk with identical case | Do not resolve private files, ignored files, or private coordination material, or interpret a relative link from the repository root |
| Duplicate headings | The algorithm checks the entire set of used IDs. `X`, `X-1`, `X` produce `x`, `x-1`, and `x-2` | Do not number only repeated occurrences of identical text |
| `Contrato fallido` | The `orden fallida` or `error` line in its output | Do not append `exit 0` to mask an earlier failure |
| `Declaracion invalida` | Whether `scripts/ci/contratos-declarados.json` is missing, untracked, invalid JSON, empty, or missing part of the P07 specification | Do not clear or edit the declaration just to pass the job |
| `Contrato obligatorio de P07 no ejecutable` | Whether the file is missing in Git or on disk, is empty, omits the dependency load via `Join-Path $PSScriptRoot`, fails to override the entry point, executes dependency code at load time, or might spawn processes | Do not remove it from the declaration just to pass the job |
| `Contrato sin recuento efectivo` or `bloqueada por la barrera` | Whether the contract exited successfully without printing `Todas las comprobaciones pasaron (N).` or tried to start an undeclared application or script | Do not replace the entry point with a live call |
| `Arnes excluido` | The reported reason may be a service, another script’s path, a dynamic name, dynamic execution, or an indeterminate interpreter call | Do not disguise the command to evade analysis. Write the inner command as a literal string |
| The summary job does not pass | Which result differs from `success` or which total was blank or zero | Do not rerun Actions without authorization |

The initial rejection of the two `Memoria` sections on README lines 579 and 1154 was a false positive. GitHub assigns `#-memoria` to the first and `#-memoria-1` to the second. Both headings remain.

## Preparing a P07 contract

A service-free contract is a tracked `*.Tests.ps1` or `*.pruebas.ps1` file whose name does not end in `.IT.ps1` and which is absent from the mandatory list. Before running it, `contratos.ps1` uses the PowerShell parser to inspect it without executing it. Every command must have a fixed name. The following are ineligible.

- A service such as `docker`, `podman`, `kubectl`, `mongosh`, `mongod`, `psql`, or `ollama`, even inside an assignment, subexpression, expandable string, or block.
- A path to another script or executable, or a name with a script extension.
- Dynamic execution through `& $variable`, `Invoke-Expression`, `Start-Process`, `Invoke-Command`, jobs, or `System.Diagnostics.Process`.
- An interpreter call that cannot be verified statically.

For `powershell`, `pwsh`, `cmd`, `bash`, `sh`, and `wsl`, each argument must be a literal string or, in PowerShell, a `{ … }` block. A variable, a string containing `$variable` or `$( … )`, splatting, a subexpression, or a parameter with a dynamic value makes the invocation indeterminate. In PowerShell, the command passed to `-Command` follows the same rules. The parser treats `-File`, `-EncodedCommand`, a missing command, and unknown parameters as indeterminate. For `cmd` it requires `/c` and a command without `%`, `!`, or `^`. For `bash`, `sh`, and `wsl`, the command must contain no `$`, backticks, or `\`. No word in these commands may be a service, path, script, or another interpreter. The selector always treats `wscript` and `cscript` as harnesses. It lists indeterminate files as harnesses and skips them.

Docker may appear in a comment or an inert string. If a file fails analysis, the selector lists it as a harness with the reason and skips execution. Empty files and syntax errors fail the check. `powershell -File scripts/ci/contratos.ps1 -Clasificar <archivo o carpeta>` displays the classification without executing any files.

Each contract runs in a separate Windows PowerShell process with `ErrorActionPreference` set to `Stop`. It fails if any native command returns a nonzero code, even if the next succeeds, if it writes an unhandled error even after lowering the preference to `Continue`, if it throws an exception, or if it exits with a nonzero `exit`. A native command that writes to stderr but exits with zero can pass. So can an error handled by `try`/`catch`.

### Declared mandatory contracts

The P07 contracts dot-source an operational script and replace its only Docker entry point with a test double. General analysis correctly rejects them because of dynamic names. For that reason, [`scripts/ci/contratos-declarados.json`](../scripts/ci/contratos-declarados.json) lists each contract with its dependency and entry point. The name or suffix alone grants no exemption. The PowerShell parser must establish all of the following without executing code.

- Git tracks both the contract and its dependency, both are present, and the contract contains code.
- The contract loads the declared dependency exactly once using `. (Join-Path $PSScriptRoot '<ruta fija>')`, then overrides the entry point.
- The contract makes no fixed-name calls to services, interpreters, or other scripts.
- At load time the dependency only defines functions, assigns constants (its only commands are `Join-Path` and `Split-Path`), and guards its `main` with `if ($MyInvocation.InvocationName -ne '.')`. It has no mandatory parameters or `begin` or `process` blocks.
- Neither file uses `Start-Process`, `Invoke-Expression`, `Invoke-Command`, jobs, `Add-Type`, or `System.Diagnostics.Process`.

The process then enforces a strict boundary. It blocks every native application and any script other than the contract or its dependency with an error that fails the contract. The standard failure rules still apply. In addition, the contract must exit with zero and print a `Todas las comprobaciones pasaron (N).` line where N is positive. The selector prints N for each contract and the sum without comparing them to a fixed total.

Git must track the declaration. It must contain valid JSON and match the P07 specification built into `contratos.ps1`, including exactly one `P07` package, both contracts with the exact dependencies and entry points, ten markers, and the function marker. No duplicate packages, duplicate contracts, or missing fields are allowed. A missing, untracked, invalid, empty, incomplete, renamed, or duplicate declaration fails selection with `Declaracion invalida: <motivo>`. Even then, the selector evaluates P07 contracts against the built-in specification. A broken declaration cannot disable the requirement or prevent eligible checks from running.

P07 has ten file markers, corresponding to the paths it added. They are `data-models/mongodb-model/tests/rf33.test.cjs`, `docs/rf-33-borrado.en.md`, the two contracts, `scripts/tests/rf33-laboratorio.ps1`, `scripts/tests/rf33-laboratorio.js`, `scripts/tests/rf33-laboratorio.test.cjs`, and the three Java files for deletion exclusion (`ClienteEnEliminacionException`, `ExclusionBorradoCliente`, and their test). The selector also looks for `Invoke-DockerRf33` inside `scripts/eliminar-datos-cliente.ps1`, a function specific to P07. A single tracked marker makes both contracts mandatory. The job fails if either is missing. If no markers are present and the declaration is correct, the message reports a legitimate absence.

To repeat selection, run the following command in a checkout that tracks P07 or in a test copy with the new files staged. `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/ci/contratos.ps1`. The output lists declaration issues, each decision, the reason for each exclusion, and the count for each mandatory contract. Tests in `scripts/ci/contratos.test.mjs` exercise each marker separately and every broken declaration variant using harmless doubles at the actual P07 paths.

If there are no contracts or P07 markers and the declaration is correct, the absence message means P07 has not run. If all files present are harnesses and none are mandatory, the message says so. This also does not count as a P07 run.

## Remote run

On December 16, 2026 (Mexico City time), an authorized push to `codex/validacion-c` triggered the workflow. The push trigger included this branch specifically for the trial. The delivered workflow retains standard `main` events, pull requests, and manual dispatch. Verification of the final revision will have a separate record.

[Run 49963038213](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213) corresponds to commit `b5b01e749a7517a574f7767229fe81c640d0d164` on the validation branch. Java ran 1,177 tests across 98 classes. Node ran 149 cases in 11 files on Linux and 170 cases in 2 files on Windows. Python ran 11 loading tests and 107 migration tests. The checker examined 80 documents. Windows also verified two PowerShell contracts with 100 and 33 checks. The Maven integration profile runs separately in a local lab.
