# Wellmart ROC synthetic document corpus (`knowledge-base/`)

[Español (México)](README.md) · **English (US)**

This directory contains the master fact sheet, editable plain-text sources, deterministic scripts that generate and verify PDFs with **Apache PDFBox 3.0.4**, and the numerical consistency matrix for the **Wellmart Care Stores** RAG corpus.

## Directory structure

- `hechos-wellmart.en.md` is the single source of truth for all numbered business and operational facts (`H-001` through `H-061`). It also sets the reference date for the entire corpus (`2026-12-10`) and includes a glossary that maps internal values from `01-esquema.sql` to customer-facing terms.
- `fichas-producto.en.md` contains detailed product sheets for the 4 products referenced in `faq-producto.pdf` (`WM-CC-2401`, `WM-CC-2403`, `WM-FR-3101`, and `WM-HG-4201`). The sheets match `02-datos-sinteticos.sql`.
- `fuentes/policies/*.txt` contains 55 editable policy source files (52 active catalog policies + 3 test policies). The test policies are `pol-devo-011.txt` (`superseded`), `pol-prom-006.txt` (`expired`), and `pol-envi-006.txt` (`under_review`).
- `fuentes/faqs/*.txt` contains 5 editable FAQ source files (`faq-producto.txt`, `faq-proceso-de-compra.txt`, `faq-devoluciones.txt`, `faq-descuentos.txt`, and `faq-programa-de-fidelidad.txt`).
- `fuentes-en/faqs/*.txt` contains the same 5 counterpart files with the **87 FAQs** in English (`Idioma: en`), in 1:1 parity with `fuentes/faqs/`.
- `fuentes-en/policies/*.txt` contains the same 55 counterpart files with **227 sections** in English, in 1:1 parity with `fuentes/policies/`. They keep IDs (`FAQ-*`, `POL-*`), `#1..#N` anchors, time frames, figures, countries, and editorial statuses. Parser field labels (`ID`, `Categoría`, `Fuente`, `Sección N.`) remain in Spanish.
- `verificar_paridad_en.py` checks counts, structural identity, figures, currencies, UTF-8 without BOM and with LF, and leftover Spanish in translatable content.
- `tools/PdfBoxHelper.java` uses Apache PDFBox 3.0.4 to render single-column PDFs with an embedded, freely licensed Unicode font (**Liberation Sans**, **Noto Sans**, or **DejaVu Sans**). It disables ligatures and hyphenation, excludes local paths and usernames from the metadata, and extracts the exact text with `PDFTextStripper`.
- `generar_pdfs.py` compiles `PdfBoxHelper.java` and deterministically regenerates all PDFs in `src/main/resources/policies/` and `src/main/resources/faqs/`.
- `verificar_corpus.py` uses Apache PDFBox to extract text and metadata directly from each generated PDF without reading `fuentes/`. It runs all structural, referential integrity, and content checks.
- `matriz-coherencia.en.md` maps each numerical fact to the policy sections and FAQs where it appears.
- `carga/` contains scripts that read the TXT files in `fuentes/` and `fuentes-en/`, generate local embeddings with `voyage-4-nano`, load both languages transactionally into MongoDB (`cargar_base_conocimiento.py`), and verify the `wellmart` database end to end (`verificar_mongodb.py`).
- `.gitignore` excludes the local directories for tools and intermediate vector files (`.tools/`, `.carga/`).

## Requirements

- **Java 25** (`java` and `javac` on `PATH`).
- **Python 3.13** (`python` on `PATH`). The scripts use only the standard library.
- A freely licensed Unicode TrueType font installed on the system (`LiberationSans-Regular.ttf`, `NotoSans-Regular.ttf`, or `DejaVuSans.ttf`).
- On the first run, if `knowledge-base/.tools/pdfbox-app.jar` is missing, the scripts automatically download `pdfbox-app-3.0.4.jar` from Maven Central to `knowledge-base/.tools/`.

## Regenerate the PDFs

Run this command from the project root.

```powershell
python knowledge-base\generar_pdfs.py
```

The generator removes orphaned PDFs from `src/main/resources/policies/` and `src/main/resources/faqs/`, preserves `.gitkeep`, and produces deterministic binary output from `knowledge-base/fuentes/`.

## Verify the corpus

Run this command from the project root.

```powershell
python knowledge-base\verificar_corpus.py
```

The script also supports the following options.

```powershell
# Imprimir en consola el texto íntegro devuelto por Apache PDFBox para uno o más PDF:
python knowledge-base\verificar_corpus.py --print-extracted src\main\resources\policies\pol-devo-001.pdf

# Evaluar el corpus contra una fecha de referencia distinta sin editar código:
python knowledge-base\verificar_corpus.py --reference-date 2026-12-10
```

The script exits with code `0` only if all **55 policy PDFs** and **5 FAQ PDFs** pass every check. It checks file counts and names, required tags and their order, types and authority levels, effective dates, word counts per section (60 to 150), and the integrity of references to `active` policies and `02-datos-sinteticos.sql`. It verifies that each PDF embeds a freely licensed font, uses no ligatures or hyphenation, and contains only domains under `wellmart.example`. It also checks for prohibited real-world brands (PayPal is exempt) and verifies the exact number of test documents in each status.

## English corpus parity

Run this command from the project root.

```powershell
python knowledge-base\verificar_paridad_en.py
```

The script requires 87 FAQs and 55 policies / 227 sections in each language, with matching file names. It exits with code `0` only when parity is complete.

## Load and verify the corpus in MongoDB (`wellmart`)

In local mode, the scripts in `knowledge-base/carga/` read the TXT files in `knowledge-base/fuentes/` and `knowledge-base/fuentes-en/`. They compute 1024-dimensional unit vectors (`double`) using the local `embeddings` container (`voyage-4-nano` at `http://127.0.0.1:8082/v1/embeddings`) and use `data-models/mongodb-model/01-colecciones-e-indices.js` to ensure that validators and indexes are in place. They then synchronize the `faq` (174 documents) and `policy` (454 sections) collections in the `wellmart` database in a single, repeatable, atomic operation. The scripts do not read an environment file. Each language contributes 87 FAQs and 227 sections. Spanish `_id` values stay unchanged; English documents use the `@en` suffix. Every query filters on `metadata.locale`.

> **Local synchronization replaces data.** `WELLMART_DB` selects the database and defaults to `wellmart`.
> [The loader](carga/cargar_mongodb.js) replaces documents by ID and deletes documents from `faq` and `policy`
> if they are missing from the corpus. The transaction covers the documents.
> The loader prepares indexes and validators beforehand. Confirm the target server and keep a restorable backup of any changes you need to preserve.

To load the local environment from PowerShell at the project root, first verify
that your shell is using the local target and the local provider.

```powershell
if ($env:CARGA_MONGODB_URI -or ($env:CARGA_EMBEDDINGS -and $env:CARGA_EMBEDDINGS -ne 'local')) {
    throw 'Revisa el destino y el proveedor de vectores antes de cargar.'
}
docker compose up -d --wait mongod mongot embeddings
if ($LASTEXITCODE -ne 0) { throw 'Los servicios locales no están listos.' }
python knowledge-base\carga\cargar_base_conocimiento.py
```

The loader runs `preparar_documentos.py`, `data-models/mongodb-model/01-colecciones-e-indices.js`, and `cargar_mongodb.js` in that order. The pre-check requires 174 FAQs and 454 sections.

Use `--skip-repeat` to check the content without rewriting the collections.
The verifier checks counts by language, vector norms, BSON types, relationships, consistency
with the TXT sources, validity periods, indexes, the `metadata.locale` filter, and all three search modes.
It also computes vectors for the test queries.

```powershell
python knowledge-base\carga\verificar_mongodb.py --skip-repeat
```

To check repeatability on a target you can safely overwrite, omit
`--skip-repeat`. The [verifier](carga/verificar_mongodb.py) reruns the full load,
including deletions, and compares the results.

### Prepare the corpus for Atlas without uploading data

The [RF-64 log](../migration/OLA-8-AVANCE.en.md) documents the migration to Atlas. The initial Atlas load is complete. Avoid rerunning it on `wellmart`.
To check extraction in a separate process, run this command from the repository root.

```powershell
python -B -c "import os, runpy, sys; os.environ['CARGA_EMBEDDINGS']='atlas_autoembed'; sys.path.insert(0, 'knowledge-base/carga'); runpy.run_module('preparar_documentos', run_name='__main__')"
```

The preparation step regenerates the intermediate files in `knowledge-base/.carga/` without manually computed vectors. Expect 174 FAQs and 454 sections. This step creates no indexes and runs no queries. The `content` indexes in Atlas generate embeddings with `voyage-4`.

In `atlas_autoembed` mode, the initial load requires both `faq` and `policy` to be empty in `wellmart`. Verifying that database requires `--skip-repeat`. Run repeatability checks and make test changes only in `wellmart_prueba`, with permissions limited to that database.

### Load the corpus on another MongoDB server

Spring profiles and application variables do not select the server that the Python scripts use. The following steps apply only to an authorized lab environment. For Atlas, this example requires `atlas_autoembed` and a dedicated, disposable database, even on the same cluster.

For another server, use a secrets manager to set the variables in the process environment.
Keep URIs that contain credentials out of your command history.

| Variable | Purpose |
|---|---|
| `CARGA_MONGODB_URI` | Target URI. Required for Atlas. Use an identity authorized to access the collections and indexes in the intended database. Local mode uses the `mongod` container when no URI is set. |
| `CARGA_EMBEDDINGS` | Defaults to `local`. Use `atlas_autoembed` for Atlas-managed indexes. The experimental `voyage` mode calls an external service. RF-64 does not use it. |
| `WELLMART_DB` | Defaults to `wellmart`. Use `wellmart_prueba` exclusively for disposable tests. |
| `CARGA_EMBEDDINGS_URL` | Set this only if the local service uses a port other than 8082. Use `http://127.0.0.1:<puerto>/v1/embeddings`. |

```powershell
if (-not $env:CARGA_MONGODB_URI) { throw 'Falta la URI de destino.' }
if ($env:WELLMART_DB -ne 'wellmart_prueba') { throw 'Reserva wellmart_prueba para este ensayo.' }
if ($env:CARGA_MONGODB_URI -match 'mongodb\.net' -and $env:CARGA_EMBEDDINGS -ne 'atlas_autoembed') {
    throw 'Comprueba el modo de carga de Atlas.'
}
python knowledge-base\carga\cargar_base_conocimiento.py
if ($LASTEXITCODE -ne 0) { throw 'Falló la carga.' }
python knowledge-base\carga\verificar_mongodb.py --skip-repeat
```

When you set `CARGA_MONGODB_URI`, `mongosh` runs in a disposable container. The `local` provider requires the `embeddings` service for loading and querying. With `atlas_autoembed`, knowledge retrieval sends the query text to the Atlas index. Matching vector dimensions alone does not guarantee model compatibility. See the [document model](../data-models/mongodb-model/MODELO-DATOS-MONGODB.en.md) and [post-migration checks](../migration/8H-VERIFICACION.en.md).

### Bilingual reindex (local and Atlas)

Run these steps from the repository root, with a restorable backup, a confirmed target, and writers paused. The loader runs `preparar_documentos.py`, `data-models/mongodb-model/01-colecciones-e-indices.js`, and `cargar_mongodb.js` in that order. The pre-check requires 174 FAQs and 454 sections. Script 01 installs `faq_id_idioma` and `policy_seccion_idioma`, applies `collMod`, and updates `faq_search_index` and `policy_search_index` (`lucene.spanish` by default and `multi.en` with `lucene.english`). It removes the previous text indexes only after the new ones check out.

In both environments, require `READY` and `queryable` for `faq_search_index`, `policy_search_index`, `faq_vector_index`, and `policy_vector_index`. The verifier must exit 0 with 87 FAQs and 55 policies (227 sections) per language, `metadata.locale` filters on text and vector search, and no language mixing in the hybrid branches.

**Local with mongot.** The target must dedicate `faq` and `policy` to the official corpus. The loader reconciles by ID and language and deletes ES/EN documents that are outside the corpus.

```powershell
if ($env:CARGA_MONGODB_URI) { throw 'Usar una sesión local sin URI remota' }
$env:CARGA_EMBEDDINGS = 'local'
$env:CARGA_EMBEDDINGS_URL = 'http://127.0.0.1:8082/v1/embeddings'
$env:WELLMART_VECTOR_MODE = 'local'
$env:WELLMART_DB = 'wellmart'
python knowledge-base\carga\cargar_base_conocimiento.py
if ($LASTEXITCODE) { throw 'Carga interrumpida. Revisar destino e índices antes de reintentar.' }
python knowledge-base\carga\verificar_mongodb.py
if ($LASTEXITCODE) { throw 'Falló la verificación bilingüe' }
```

The verifier without options repeats the load once. Require `[j] Repetibilidad de los 628 documentos: OK`.

**Empty Atlas.** Only with cluster authorization. Inject a TLS SRV `CARGA_MONGODB_URI` with no database in the path. Rehearse first in `wellmart_prueba`. The initial load on `wellmart` requires both `faq` and `policy` to be empty.

```powershell
if (!$env:CARGA_MONGODB_URI) { throw 'Falta conexión autorizada' }
$env:CARGA_EMBEDDINGS = 'atlas_autoembed'
$env:WELLMART_VECTOR_MODE = 'atlas_autoembed'
$env:WELLMART_AUTOEMBED_MODEL = 'voyage-4'
$env:WELLMART_DB = 'wellmart'
python knowledge-base\carga\cargar_base_conocimiento.py
if ($LASTEXITCODE) { throw 'Carga interrumpida. Revisar destino e índices antes de reintentar.' }
python knowledge-base\carga\verificar_mongodb.py --skip-repeat
if ($LASTEXITCODE) { throw 'Falló la verificación bilingüe' }
```

**Atlas with `wellmart` already populated.** Do not run the initial load. Repeating [j] is forbidden here. If all 628 documents are already present and the indexes are current, `python knowledge-base\carga\verificar_mongodb.py --skip-repeat` is enough. If the database still holds only the 314 Spanish documents, the expansion is additive: it inserts only the 87 English FAQs and 227 English sections (`@en`), without emptying collections or removing validators. It requires a prior rehearsal, a restorable backup, paused writes, and operator authorization. If Spanish documents are missing, foreign IDs appear, or the English load is incomplete, stop for editorial reconciliation.

In a standalone lab environment, you can stop these services when you finish. With the `atlas` profile, the application does not use the local vector service.

```powershell
docker compose stop mongod mongot embeddings
```
