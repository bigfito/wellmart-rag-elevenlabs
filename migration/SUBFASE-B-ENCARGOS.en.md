# RF-64 · Subphase B · Subagent assignments

[Español (México)](SUBFASE-B-ENCARGOS.md) · **English (US)**

Assignments from the [Subphase B plan](SUBFASE-B-PLAN.en.md). Line numbers refer to `365f5de`. An Opus 5.5 subagent handles each assignment with effort set to `high`, using its own worktree and a `subfase-b/eN-...` branch based on `atlas-embeddings`. The lead reviews each submission and merges it into `atlas-embeddings`. The team leaves `main` untouched until the B8 merge. At most two subagents write code at a time.

| Assignment | Phase | Assigned to | Start condition |
|---|---|---|---|
| E1 · Memory script | B1 | Opus 5.5 subagent · high | B0 approved |
| E4 · Measurement tool | B1 | Opus 5.5 subagent · high | B0 approved, in parallel with E1 |
| E2 · Repositories | B3 | Opus 5.5 subagent · high | B2 criteria met |
| E3 · Services and configuration | B4 | Opus 5.5 subagent · high | E2 merged and B2 thresholds set |
| E5 · Documentation | B7 | Opus 5.5 subagent · high | B6 verified |

The original Spanish prompts below preserve the exact commands, file names, and source lines. Each assignment calls for a concise, prompt response and a one-line update at the start of each step. Avoid Git writes and private configuration. For E1 through E4, stop and ask after two failures and report in six lines.

## E1 · Memory script in Atlas mode

**English assignment** · Use the line references and paths in the original prompt below. Read the Subphase B plan (17–19 and 23–24) and migration plan (207–228).

1. In the memory script, add `WELLMART_VECTOR_MODE` (local or atlas_autoembed) and `WELLMART_AUTOEMBED_MODEL` (voyage-4 only). Apply the guards from script 01. Allow only wellmart or wellmart_prueba and require the provisioning identity on wellmart. In atlas_autoembed mode make title_embedding and memory_embedding optional, still accepting 1024 dimensions. Keep additionalProperties false. Create session_autoembed_index on metadata.title and memory_autoembed_index on content using autoEmbed text and the existing filters. Leave session_vector_index and memory_vector_index untouched. Wait for the indexes selected by mode. Preserve local behavior.
2. Build the memory tests with the in-memory catalog from the knowledge tests. Without network access, verify local compatibility, optional vectors only on Atlas, unchanged customer_id, kind, and expires_at filters, idempotence, rejection of invalid modes, models, or databases before collection access, rejection of three-dimensional vectors on Atlas, preservation of existing local vector indexes, and rejection of wellmart_pruebas on wellmart.
3. Run the two Node suites listed below. Leave 05, 06, and Java unchanged. Do not use Docker or Atlas. The lead checks Atlas.

**Original prompt (Spanish)**

```markdown
RF-64 · Subfase B · Script de memoria. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-19,23-24 y migration/MIGRATION-TO-ATLAS.md:207-228. D = data-models/mongodb-model.

1. D/04-memoria-colecciones-e-indices.js:1-24,36-46,138-150,240-290. Añade WELLMART_VECTOR_MODE (local | atlas_autoembed) y WELLMART_AUTOEMBED_MODEL (solo voyage-4) con las mismas guardas de D/01-colecciones-e-indices.js:10-29: base wellmart o wellmart_prueba e identidad de aprovisionamiento en wellmart. En atlas_autoembed, title_embedding y memory_embedding dejan de ser obligatorios pero siguen admitidos con 1024 dimensiones; additionalProperties: false no cambia. En ese modo crea dos índices nuevos, session_autoembed_index (autoEmbed text sobre metadata.title) y memory_autoembed_index (autoEmbed text sobre content), con los mismos campos filter que los actuales. No crees, modifiques ni borres session_vector_index ni memory_vector_index. La espera de índices listos (275-286) usa los nombres del modo. El modo local queda idéntico.
2. Crea D/tests/memoria.test.cjs con el catálogo en memoria de D/tests/conocimiento.test.cjs:1-57, sin red. Casos: local idéntico al actual; atlas quita solo la obligatoriedad de los dos vectores; filtros customer_id, kind y expires_at intactos; segunda ejecución idempotente; modo, modelo o base inválidos fallan antes de tocar una colección; en atlas, un vector de 3 dimensiones sigue rechazado; en atlas, session_vector_index y memory_vector_index quedan intactos si ya existen; en wellmart, la identidad wellmart_pruebas se rechaza.
3. Ejecuta node --test D/tests/conocimiento.test.cjs D/tests/memoria.test.cjs. No toques 05, 06 ni Java.

Sin Git de escritura, configuración privada, Docker ni Atlas. Reporte de seis líneas. El líder verifica en Atlas.
```

## E4 · Measurement tool

**English assignment** · Read the Subphase B plan (17–24 and 53–61).

1. Build the measurement tool with pymongo and argparse following traslado.py. Read the URI from stdin and never print it. Reject any database except wellmart_prueba, direct connections, and hosts outside .mongodb.net. Reuse the host check from sincronizacion_atlas.py. Insert valid script 04 documents for two synthetic customers using IDs beginning with subb-. Use the title and memory fixtures listed below, resolving fraseDeOpcion in ClaveMemoria.java.
2. Measure seconds from insertion to visibility in `$vectorSearch` with query.text on session_autoembed_index and memory_autoembed_index. Run paraphrases, unrelated queries, retail-adjacent queries, and related queries with customer and validity filters and numCandidates 100. Record whether Atlas accepts exact: true. Under target/, export case, group, score, and rank to CSV without the URI. Summarize p50 and p95 lag, group minima and maxima, and suggested collection thresholds. Even on failure, clean up only the subb- records.
3. Add pymongo doubles following the preparation tests. Cover forbidden database or host, URI exclusion from CSV and logs, cleanup in finally, timeout reporting for invisible documents, graceful rejection of exact: true, and threshold suggestions for overlapping groups.

Avoid Docker and live connections. Run the Python suite listed below. The lead takes the Atlas measurements.

**Original prompt (Spanish)**

```markdown
RF-64 · Subfase B · Medición en Atlas. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-24,53-61. M = migration.

1. Crea M/medicion_subfase_b.py con pymongo (M/requirements.txt) y argparse como M/traslado.py:113-150. Lee la URI de la entrada estándar y nunca la imprime. Rechaza cualquier base distinta de wellmart_prueba, la conexión directa y los hosts que no terminen en .mongodb.net (reutiliza M/sincronizacion_atlas.py:20-27). Inserta documentos válidos según data-models/mongodb-model/04-memoria-colecciones-e-indices.js:25-60,138-175, para dos clientes sintéticos y con _id que empiece por subb-. Usa los títulos de src/test/resources/historial/casos-puntaje-semantico.json y las memorias de src/test/java/cloud/bigfito/rag/MemoriaClienteMedicionIT.java:51-100; resuelve fraseDeOpcion en src/main/java/cloud/bigfito/rag/model/memoriacliente/ClaveMemoria.java.
2. Mide los segundos desde la inserción hasta que cada documento aparece en $vectorSearch con query.text, en session_autoembed_index y memory_autoembed_index. Después lanza las paráfrasis, las preguntas ajenas, las cercanas al comercio y las relacionadas, con filtro por cliente y vigencia y numCandidates 100. Intenta una consulta con exact: true y anota si Atlas la acepta. Escribe un CSV en target/ (caso, grupo, puntaje y posición, sin la URI) y un resumen: p50 y p95 del retraso, mínimos y máximos por grupo y el umbral sugerido para cada colección. Al terminar borra solo los subb-, también si hubo error.
3. Crea M/tests/test_medicion_subfase_b.py con dobles de pymongo, al estilo de M/tests/test_preparacion_traslado.py. Casos: base o host no permitidos, URI ausente del CSV y de los registros, borrado en el bloque finally, documento que nunca aparece (agota el tiempo y lo informa), exact: true rechazado sin abortar, y umbral sugerido con grupos que se solapan.

Sin Git de escritura, configuración privada, Docker ni conexión real. Al final ejecuta python -B -m unittest discover -s migration/tests. Reporte de seis líneas. El líder ejecuta la medición en Atlas.
```

## E2 · Repositories

**English assignment** · Read the Subphase B plan (17–20 and 23). Limit changes to repositories and tests.

1. Add buscarSemanticaTexto and buscarHibridaTexto with the signatures below. Use `$vectorSearch` on session_autoembed_index, metadata.title, query.text, and numCandidates = max(100, limite). Omit queryVector and exact. Retain the filter and final stages. Leave existing methods unchanged.
2. Add buscarRelevantesTexto on memory_autoembed_index using content, query.text, the same candidate rule, and the existing downstream `$match`. In guardar, omit memory_embedding for an empty memoria.vector() and remove the field with `$unset` when replacing a fact. Move provider error detection from MongoConocimientoBusquedaRepository into a shared repository class. All three new methods must throw ExcepcionEmbeddings with SERVICIO_NO_DISPONIBLE for provider failures.
3. Test history and memory pipelines. Keep query.text and queryVector mutually exclusive. Check customer and validity filters during and after search, absence of exact and projected vectors, existing methods’ original vector indexes, limits above 100, replacement of a previously embedded fact, and provider failures versus unrelated MongoDB errors. Keep BusquedaAtlasTests passing.

Run focused tests, then the Maven command below once. Leave Docker, Atlas, and integration testing to the lead.

**Original prompt (Spanish)**

```markdown
RF-64 · Subfase B · Repositorios. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-20,23. J = src/main/java/cloud/bigfito/rag y T = src/test/java/cloud/bigfito/rag.

1. J/repository/historial/{HistorialRepository.java:18-32,MongoHistorialRepository.java:149-190,229-240}. Añade buscarSemanticaTexto(clienteId, consulta, limite, ahora) y buscarHibridaTexto(clienteId, consulta, limite, porBusqueda, puntajeMinimoSemantico, ahora): $vectorSearch sobre el índice session_autoembed_index con path metadata.title, query.text, sin queryVector ni exact, numCandidates = max(100, limite), el mismo filtro y el mismo cierre. Los métodos actuales no cambian.
2. J/repository/memoriacliente/{MemoriaClienteRepository.java:29-33,MongoMemoriaClienteRepository.java:63-100,122-145}. Añade buscarRelevantesTexto(clienteId, pregunta, limite, ahora) sobre el índice memory_autoembed_index con path content, query.text, numCandidates = max(100, limite) y el $match posterior intacto. En guardar, si memoria.vector() está vacío no escribas memory_embedding, y en el reemplazo de un dato quítalo con $unset. Mueve la detección de fallos del proveedor de J/repository/busqueda/MongoConocimientoBusquedaRepository.java:478-510 a una clase compartida del paquete repository y úsala en los tres métodos nuevos: lanzan ExcepcionEmbeddings SERVICIO_NO_DISPONIBLE.
3. Pruebas de las pipelines en T/repository/historial/MongoHistorialRepositoryTests.java y en una clase nueva para memoria. Casos: nunca query.text junto con queryVector; filtro de cliente y vigencia dentro de la búsqueda y después; sin exact; proyección sin vectores; los métodos actuales siguen usando session_vector_index y memory_vector_index; límite mayor que 100; reemplazo de un dato que tenía vector; fallo de proveedor frente a otro error de MongoDB. T/repository/busqueda/BusquedaAtlasTests.java sigue en verde.

Solo repositorios y pruebas. Ejecuta las pruebas dirigidas y, al final, una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Atlas ni integración. Reporte de seis líneas. El líder verifica la integración.
```

## E3 · Services and configuration

**English assignment** · Read the Subphase B plan (17–21). Limit changes to services, configuration, and tests. Use E2’s *Texto methods.

1. Add modoVector to MemoriaProperties using the BusquedaProperties enum and `@DefaultValue("local")`. Require the local mode in ValidacionLocal and accept both values in ValidacionAtlas. Add commented-out mode and B2 thresholds to application-atlas.yml (history 0.72, customer memory 0.68). The lead enables them in B8.
2. In atlas-auto-embed mode, use NFC-normalized queries and the *Texto methods without calling EmbeddingsService. Save titles with ponerTitulo(id, titulo, null) and approved memories with an empty vector. Preserve AVISO_VECTORES in history and RecuperacionMemorias.conError() during the turn on ExcepcionEmbeddings. Keep local behavior unchanged.
3. Update the four suites listed below. Check zero calls to EmbeddingsService on Atlas even during an outage, provider failure, combining characters normalized to NFC, unchanged local behavior, local profile rejection of Atlas mode, and approval on Atlas without VECTOR_NO_DISPONIBLE.

Run focused tests and the Maven command below once. Leave Docker, Atlas, and integration testing to the lead.

**Original prompt (Spanish)**

```markdown
RF-64 · Subfase B · Servicios. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-21. J = src/main/java/cloud/bigfito/rag y T = src/test/java/cloud/bigfito/rag. Usa los métodos *Texto que E2 añadió a los repositorios.

1. J/config/memoria/MemoriaProperties.java:16-42: añade modoVector con @DefaultValue("local") y el enum de J/config/busqueda/BusquedaProperties.java:42. En J/config/ValidacionLocal.java:21-35, el perfil local exige wellmart.memoria.modo-vector=local. En J/config/ValidacionAtlas.java:50-75, el perfil atlas acepta los dos valores. En src/main/resources/application-atlas.yml:9-26 añade, comentados, modo-vector y los umbrales medidos en B2: wellmart.historial.puntaje-minimo 0.72 y wellmart.memoria-cliente.puntaje-minimo 0.68; el líder los activa en B8.
2. J/service/historial/HistorialService.java:89-112, J/service/memoriacliente/MemoriaClienteService.java:74-96,176-196 y J/service/memoria/ConversacionMemoriaService.java:318-340. En atlas-auto-embed no llames a EmbeddingsService: usa los métodos *Texto con la consulta en NFC, como J/service/busqueda/BusquedaConocimientoService.java:210-218. Guarda el título con ponerTitulo(id, titulo, null) y la memoria aprobada con vector vacío. Un ExcepcionEmbeddings conserva AVISO_VECTORES en el historial y RecuperacionMemorias.conError() en el turno. El modo local queda idéntico.
3. Pruebas en T/service/historial/HistorialServiceTests.java, T/service/memoriacliente/MemoriaClienteTurnoTests.java, T/service/memoria/TurnosMemoriaTests.java y T/config/PerfilesMongoTests.java. Casos: en atlas, EmbeddingsService no recibe ninguna llamada, ni siquiera si está caído; fallo del proveedor; consulta con caracteres combinados normalizada a NFC; local sin cambios; perfil local con modo atlas rechazado; aprobar una memoria en atlas no falla con VECTOR_NO_DISPONIBLE.

Solo servicios, configuración y pruebas. Ejecuta las pruebas dirigidas y, al final, una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Atlas ni integración. Reporte de seis líneas. El líder verifica la integración.
```

## E5 · Documentation

**English assignment** · Read the complete Subphase B plan and the lead’s B6 log at the end.

1. Update only the paragraphs on Atlas title and memory vectors in the README, MongoDB memory model, RF-64 guide, and operations record at the references below. Leave local behavior descriptions intact.
2. In the architecture JSON, change only Atlas history and memory labels. Add one line to RF-64 in the traceability matrix documenting Subphase B and its evidence.
3. Verify links and require a source in the B6 log for every changed figure.

Limit changes to documentation. Run no services. Report in four lines. The lead regenerates the diagram images.

**Original prompt (Spanish)**

```markdown
RF-64 · Subfase B · Documentación. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto.
Lee migration/SUBFASE-B-PLAN.md completo y el registro de B6 que el líder añada al final.

1. Actualiza solo los párrafos que describen los vectores de títulos y memorias en el perfil atlas: README.md (busca voyage-4-nano), data-models/mongodb-model/MODELO-MEMORIA-MONGODB.md:398-410, docs/rf-64-mongodb-atlas.md:25 y docs/operacion-y-decisiones.md:43,58. Deja intacta la descripción del perfil local.
2. En docs/diagramas/wellmart-roc.architecture.json, cambia solo las etiquetas de historial y memoria del perfil atlas. Añade a docs/matriz-trazabilidad.md, en RF-64, una línea con la Subfase B y su evidencia.
3. Comprueba que ningún enlace se rompa y que ninguna cifra cambie sin una fuente en el registro de B6.

Solo documentación. Sin Git de escritura, configuración privada ni ejecución de servicios. Reporte de cuatro líneas. El líder regenera las imágenes de los diagramas.
```
