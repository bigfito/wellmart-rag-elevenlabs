# RF-64 · Subfase B · Encargos para los subagentes

**Español (México)** · [English (US)](SUBFASE-B-ENCARGOS.en.md)

Encargos del [plan de la Subfase B](SUBFASE-B-PLAN.md). Los números de línea corresponden a `365f5de`. Un subagente de Opus 5.5 ejecuta cada encargo con un nivel de esfuerzo `high`, en su propio árbol de trabajo y en una rama `subfase-b/eN-...` que se crea a partir de `atlas-embeddings`. El líder revisa cada entrega y la integra en `atlas-embeddings`. `main` no se toca hasta la fusión de B8. Como máximo, dos subagentes escriben código al mismo tiempo.

| Encargo | Fase | Ejecuta | Empieza cuando |
|---|---|---|---|
| E1 · Script de memoria | B1 | Subagente Opus 5.5 · high | B0 aprobada |
| E4 · Herramienta de medición | B1 | Subagente Opus 5.5 · high | B0 aprobada, en paralelo con E1 |
| E2 · Repositorios | B3 | Subagente Opus 5.5 · high | B2 cumple sus criterios |
| E3 · Servicios y configuración | B4 | Subagente Opus 5.5 · high | E2 integrado y umbrales de B2 fijados |
| E5 · Documentación | B7 | Subagente Opus 5.5 · high | B6 verificada |

## E1 · Script de memoria en modo Atlas

```markdown
RF-64 · Subfase B · Script de memoria. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-19,23-24 y migration/MIGRATION-TO-ATLAS.md:207-228. D = data-models/mongodb-model.

1. D/04-memoria-colecciones-e-indices.js:1-24,36-46,138-150,240-290. Añade WELLMART_VECTOR_MODE (local | atlas_autoembed) y WELLMART_AUTOEMBED_MODEL (solo voyage-4) con las mismas guardas de D/01-colecciones-e-indices.js:10-29: base wellmart o wellmart_prueba e identidad de aprovisionamiento en wellmart. En atlas_autoembed, title_embedding y memory_embedding dejan de ser obligatorios pero siguen admitidos con 1024 dimensiones; additionalProperties: false no cambia. En ese modo crea dos índices nuevos, session_autoembed_index (autoEmbed text sobre metadata.title) y memory_autoembed_index (autoEmbed text sobre content), con los mismos campos filter que los actuales. No crees, modifiques ni borres session_vector_index ni memory_vector_index. La espera de índices listos (275-286) usa los nombres del modo. El modo local queda idéntico.
2. Crea D/tests/memoria.test.cjs con el catálogo en memoria de D/tests/conocimiento.test.cjs:1-57, sin red. Casos: local idéntico al actual; atlas quita solo la obligatoriedad de los dos vectores; filtros customer_id, kind y expires_at intactos; segunda ejecución idempotente; modo, modelo o base inválidos fallan antes de tocar una colección; en atlas, un vector de 3 dimensiones sigue rechazado; en atlas, session_vector_index y memory_vector_index quedan intactos si ya existen; en wellmart, la identidad wellmart_pruebas se rechaza.
3. Ejecuta node --test D/tests/conocimiento.test.cjs D/tests/memoria.test.cjs. No toques 05, 06 ni Java.

Sin Git de escritura, configuración privada, Docker ni Atlas. Reporte de seis líneas. El líder verifica en Atlas.
```

## E4 · Herramienta de medición

```markdown
RF-64 · Subfase B · Medición en Atlas. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-24,53-61. M = migration.

1. Crea M/medicion_subfase_b.py con pymongo (M/requirements.txt) y argparse como M/traslado.py:113-150. Lee la URI de la entrada estándar y nunca la imprime. Rechaza cualquier base distinta de wellmart_prueba, la conexión directa y los hosts que no terminen en .mongodb.net (reutiliza M/sincronizacion_atlas.py:20-27). Inserta documentos válidos según data-models/mongodb-model/04-memoria-colecciones-e-indices.js:25-60,138-175, para dos clientes sintéticos y con _id que empiece por subb-. Usa los títulos de src/test/resources/historial/casos-puntaje-semantico.json y las memorias de src/test/java/cloud/bigfito/rag/MemoriaClienteMedicionIT.java:51-100; resuelve fraseDeOpcion en src/main/java/cloud/bigfito/rag/model/memoriacliente/ClaveMemoria.java.
2. Mide los segundos desde la inserción hasta que cada documento aparece en $vectorSearch con query.text, en session_autoembed_index y memory_autoembed_index. Después lanza las paráfrasis, las preguntas ajenas, las cercanas al comercio y las relacionadas, con filtro por cliente y vigencia y numCandidates 100. Intenta una consulta con exact: true y anota si Atlas la acepta. Escribe un CSV en target/ (caso, grupo, puntaje y posición, sin la URI) y un resumen: p50 y p95 del retraso, mínimos y máximos por grupo y el umbral sugerido para cada colección. Al terminar borra solo los subb-, también si hubo error.
3. Crea M/tests/test_medicion_subfase_b.py con dobles de pymongo, al estilo de M/tests/test_preparacion_traslado.py. Casos: base o host no permitidos, URI ausente del CSV y de los registros, borrado en el bloque finally, documento que nunca aparece (agota el tiempo y lo informa), exact: true rechazado sin abortar, y umbral sugerido con grupos que se solapan.

Sin Git de escritura, configuración privada, Docker ni conexión real. Al final ejecuta python -B -m unittest discover -s migration/tests. Reporte de seis líneas. El líder ejecuta la medición en Atlas.
```

## E2 · Repositorios

```markdown
RF-64 · Subfase B · Repositorios. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-20,23. J = src/main/java/cloud/bigfito/rag y T = src/test/java/cloud/bigfito/rag.

1. J/repository/historial/{HistorialRepository.java:18-32,MongoHistorialRepository.java:149-190,229-240}. Añade buscarSemanticaTexto(clienteId, consulta, limite, ahora) y buscarHibridaTexto(clienteId, consulta, limite, porBusqueda, puntajeMinimoSemantico, ahora): $vectorSearch sobre el índice session_autoembed_index con path metadata.title, query.text, sin queryVector ni exact, numCandidates = max(100, limite), el mismo filtro y el mismo cierre. Los métodos actuales no cambian.
2. J/repository/memoriacliente/{MemoriaClienteRepository.java:29-33,MongoMemoriaClienteRepository.java:63-100,122-145}. Añade buscarRelevantesTexto(clienteId, pregunta, limite, ahora) sobre el índice memory_autoembed_index con path content, query.text, numCandidates = max(100, limite) y el $match posterior intacto. En guardar, si memoria.vector() está vacío no escribas memory_embedding, y en el reemplazo de un dato quítalo con $unset. Mueve la detección de fallos del proveedor de J/repository/busqueda/MongoConocimientoBusquedaRepository.java:478-510 a una clase compartida del paquete repository y úsala en los tres métodos nuevos: lanzan ExcepcionEmbeddings SERVICIO_NO_DISPONIBLE.
3. Pruebas de las pipelines en T/repository/historial/MongoHistorialRepositoryTests.java y en una clase nueva para memoria. Casos: nunca query.text junto con queryVector; filtro de cliente y vigencia dentro de la búsqueda y después; sin exact; proyección sin vectores; los métodos actuales siguen usando session_vector_index y memory_vector_index; límite mayor que 100; reemplazo de un dato que tenía vector; fallo de proveedor frente a otro error de MongoDB. T/repository/busqueda/BusquedaAtlasTests.java sigue en verde.

Solo repositorios y pruebas. Ejecuta las pruebas dirigidas y, al final, una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Atlas ni integración. Reporte de seis líneas. El líder verifica la integración.
```

## E3 · Servicios y configuración

```markdown
RF-64 · Subfase B · Servicios. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto. Si algo falla dos veces, detente y pregunta.
Lee migration/SUBFASE-B-PLAN.md:17-21. J = src/main/java/cloud/bigfito/rag y T = src/test/java/cloud/bigfito/rag. Usa los métodos *Texto que E2 añadió a los repositorios.

1. J/config/memoria/MemoriaProperties.java:16-42: añade modoVector con @DefaultValue("local") y el enum de J/config/busqueda/BusquedaProperties.java:42. En J/config/ValidacionLocal.java:21-35, el perfil local exige wellmart.memoria.modo-vector=local. En J/config/ValidacionAtlas.java:50-75, el perfil atlas acepta los dos valores. En src/main/resources/application-atlas.yml:9-26 añade, comentados, modo-vector y los umbrales medidos en B2: wellmart.historial.puntaje-minimo 0.72 y wellmart.memoria-cliente.puntaje-minimo 0.68; el líder los activa en B8.
2. J/service/historial/HistorialService.java:89-112, J/service/memoriacliente/MemoriaClienteService.java:74-96,176-196 y J/service/memoria/ConversacionMemoriaService.java:318-340. En atlas-auto-embed no llames a EmbeddingsService: usa los métodos *Texto con la consulta en NFC, como J/service/busqueda/BusquedaConocimientoService.java:210-218. Guarda el título con ponerTitulo(id, titulo, null) y la memoria aprobada con vector vacío. Un ExcepcionEmbeddings conserva AVISO_VECTORES en el historial y RecuperacionMemorias.conError() en el turno. El modo local queda idéntico.
3. Pruebas en T/service/historial/HistorialServiceTests.java, T/service/memoriacliente/MemoriaClienteTurnoTests.java, T/service/memoria/TurnosMemoriaTests.java y T/config/PerfilesMongoTests.java. Casos: en atlas, EmbeddingsService no recibe ninguna llamada, ni siquiera si está caído; fallo del proveedor; consulta con caracteres combinados normalizada a NFC; local sin cambios; perfil local con modo atlas rechazado; aprobar una memoria en atlas no falla con VECTOR_NO_DISPONIBLE.

Solo servicios, configuración y pruebas. Ejecuta las pruebas dirigidas y, al final, una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Atlas ni integración. Reporte de seis líneas. El líder verifica la integración.
```

## E5 · Documentación

```markdown
RF-64 · Subfase B · Documentación. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo. Un aviso de una línea al empezar cada punto.
Lee migration/SUBFASE-B-PLAN.md completo y el registro de B6 que el líder añada al final.

1. Actualiza solo los párrafos que describen los vectores de títulos y memorias en el perfil atlas: README.md (busca voyage-4-nano), data-models/mongodb-model/MODELO-MEMORIA-MONGODB.md:398-410, docs/rf-64-mongodb-atlas.md:25 y docs/operacion-y-decisiones.md:43,58. Deja intacta la descripción del perfil local.
2. En docs/diagramas/wellmart-roc.architecture.json, cambia solo las etiquetas de historial y memoria del perfil atlas. Añade a docs/matriz-trazabilidad.md, en RF-64, una línea con la Subfase B y su evidencia.
3. Comprueba que ningún enlace se rompa y que ninguna cifra cambie sin una fuente en el registro de B6.

Solo documentación. Sin Git de escritura, configuración privada ni ejecución de servicios. Reporte de cuatro líneas. El líder regenera las imágenes de los diagramas.
```
