# RF-64 · Subfase B · Vectores de historial y memoria en Atlas

[English](SUBFASE-B-PLAN.md) · **Español (México)**

**15 de diciembre de 2026 · Subfase B terminada, fases B0 a B9**

[Plan de migración, §2.3, §2.4, §3.2 y Fase 3](MIGRATION-TO-ATLAS.es.md) · [Avance de la ola 8](OLA-8-AVANCE.es.md) · [Encargos](SUBFASE-B-ENCARGOS.es.md)

## Objetivo

Antes de la Subfase B, en el perfil `atlas`, el servicio local `voyage-4-nano` calculaba tres vectores: el título de cada conversación (`session.title_embedding`), cada memoria aprobada (`customer_memory.memory_embedding`) y la pregunta que se usa para buscarlos. Es la opción B que se eligió en la ola 8.

La Subfase B añade en Atlas dos índices `autoEmbed` con `voyage-4` para esos textos, como ya ocurre con `faq` y `policy`. Así, el perfil `atlas` deja de depender del contenedor `embeddings`. El perfil `local` no cambia.

## Decisiones de diseño

| # | Decisión | Motivo |
|---|---|---|
| D1 | Nueva propiedad `wellmart.memoria.modo-vector` con los valores `local` y `atlas-auto-embed`. El valor predeterminado es `local`. Reutiliza el enum `ModoVector` de `BusquedaProperties`. | Separa la activación de la Subfase B de la búsqueda de conocimiento. Permite desplegar el código antes de cambiar los índices. |
| D2 | En `atlas-auto-embed`, las búsquedas envían `query.text` en NFC. Se usa ANN con `numCandidates = max(100, limite)` y se conservan el filtro y el `$match` posterior por `customer_id` y vigencia. | No depende de que `autoEmbed` admita `exact: true`. Cada cliente tiene pocos documentos, así que 100 candidatos los cubren. |
| D3 | En `atlas-auto-embed` la aplicación no calcula ni guarda vectores. El título se guarda con `ponerTitulo(id, titulo, null)` y la memoria se guarda sin `memory_embedding`. Si se reemplaza un dato, se borra el vector anterior. | Atlas genera el vector de `metadata.title` y de `content`. Un vector local sobrante quedaría desactualizado. |
| D4 | Un fallo del proveedor de Atlas produce `ExcepcionEmbeddings` mediante el mecanismo de detección que ya usa `MongoConocimientoBusquedaRepository`. | El historial muestra el aviso habitual y el turno continúa sin memorias, igual que cuando hoy falla el servicio local. |
| D5 | Los umbrales del perfil `atlas` (`historial.puntaje-minimo` y `memoria-cliente.puntaje-minimo`) se fijan en `application-atlas.yml` después de medirlos en B2. El perfil `local` conserva 0,69 y 0,66. | Los puntajes de `voyage-4` y de `voyage-4-nano` no son comparables. |
| D6 | La reversión a Community usa `rehidratar_locales.py`, que ya reconstruye `title_embedding` y `memory_embedding` a partir del texto. | El regreso al entorno de laboratorio no depende de los vectores de Atlas. B5 debe confirmar que se procesan documentos sin vector. |
| D7 | Los índices `autoEmbed` son nuevos: `session_autoembed_index` sobre `metadata.title` y `memory_autoembed_index` sobre `content`. `session_vector_index` y `memory_vector_index` no se modifican ni se borran hasta B9. | El código de `main` busca en los índices actuales con vectores locales. Modificar esos índices provocaría fallos en `main` aunque el código siguiera igual. El M10 no tiene un límite rígido de índices: pasa de 7 a 9. |
| D8 | En modo Atlas, el validador admite `title_embedding` y `memory_embedding`, pero no los exige. Los vectores existentes no se borran hasta B9. | `main` sigue escribiendo y leyendo vectores locales hasta que se fusione la rama. |

## Rama y aislamiento

- Todo el trabajo se hace en la rama `atlas-embeddings`, que se crea a partir de `main` en `365f5de`. Su carpeta de trabajo es `trabajo-atlas-embeddings/`, excluida en `.git/info/exclude`. La carpeta principal sigue en `main`, y desde ella se ejecuta la aplicación.
- Cada encargo usa una rama `subfase-b/eN-...` que se crea a partir de `atlas-embeddings` y se integra en ella. Git no admite una rama `atlas-embeddings/eN` mientras exista `atlas-embeddings`.
- `main` recibe una sola fusión, en B8.
- La rama no protege los datos: las dos versiones de la aplicación usan la base `wellmart` del M10. Por eso, hasta B8, la aplicación de la rama solo se prueba contra `wellmart_prueba`. Si escribiera en `wellmart`, crearía títulos y memorias sin vector local, y `main` no los encontraría mediante la búsqueda semántica.
- Compose usa un solo proyecto, `mongodb-search`. La carpeta de la rama comparte puertos, bases y volúmenes locales con `main`. No se ejecutan a la vez las pruebas de integración local de ambas carpetas.

## Fases

| Fase | Qué se hace | Responsable | Para pasar a la siguiente |
|---|---|---|---|
| **B0** Aprobación | Aprobar que los títulos y las memorias se envíen a Voyage a través de Atlas (DPA). Decidir si los folios `WM-####` se enmascaran en el título antes de guardarlo. Autorizar el consumo de tokens. | Responsable del proyecto | Decisión registrada en este documento |
| **B1** Herramientas | Encargos E1 (script `04` con modo Atlas y sus pruebas) y E4 (herramienta de medición), en paralelo. | Subagentes Opus 5.5 (high) | Pruebas aprobadas y revisión del líder |
| **B2** Medición en Atlas | Aplicar el script `04` en modo Atlas sobre `wellmart_prueba`. Medir el retraso de indexación y los puntajes, y proponer los dos umbrales. Comprobar si `exact: true` funciona con `autoEmbed`; el resultado es solo informativo, por D2. Borrar los datos de prueba. | Líder, con autorización | Criterios de B2 cumplidos. Si no se cumplen, se mantiene la opción B, se descarta la rama y el plan se cierra aquí. |
| **B3** Repositorios | Encargo E2. | Subagente Opus 5.5 (high) | `mvnw test` sin fallos y revisión completa |
| **B4** Servicios y configuración | Encargo E3, con los umbrales de B2. | Subagente Opus 5.5 (high) | `mvnw test` sin fallos y revisión completa |
| **B5** Regresión en la rama | `mvnw verify`, pruebas Node y Python, y la integración local con `-Pintegracion`. Ensayo con dos operadores y dos clientes contra `wellmart_prueba` en Atlas. Comprobar `rehidratar_locales.py` con documentos sin vector. | Líder | Todas las pruebas aprobadas |
| **B6** Índices nuevos en `wellmart` | Aplicar el script `04` en modo Atlas sobre `wellmart`: crea los dos índices de D7 y aplica el validador de D8. Esperar a que estén en `READY`. Comprobar con consultas de solo lectura que encuentran los títulos y las memorias existentes. Comprobar que `main` sigue funcionando. | Líder, con autorización | Índices consultables y `main` sin cambios |
| **B7** Documentación | Encargo E5, en la rama. | Subagente Opus 5.5 (high) | Revisión del líder |
| **B8** Fusión y activación | Activar `wellmart.memoria.modo-vector: atlas-auto-embed` y los umbrales en `application-atlas.yml`. Fusionar `atlas-embeddings` en `main`. Verificar historial y memoria por cliente con la aplicación de `main`. | Líder, con autorización | Verificación posterior satisfactoria |
| **B9** Retirada | Borrar `session_vector_index` y `memory_vector_index` de `wellmart` y quitar `title_embedding` y `memory_embedding` con `$unset`. | Líder, con autorización aparte | Conteos y búsquedas según lo previsto |

E1 y E4 son independientes. E2 empieza después de B2, y E3 empieza después de E2, porque usa sus métodos. E5 empieza después de B6.

**Reversión.** Antes de B8 basta con no fusionar: `main` no ha cambiado y los dos índices nuevos se pueden borrar. Entre B8 y B9, se vuelve a `wellmart.memoria.modo-vector: local`; los documentos creados en ese intervalo no tienen vector local y hay que reconstruirlo con `rehidratar_locales.py`. Después de B9 hay que recrear los dos índices y rehidratar todos los vectores.

## Criterios de B2

| Medición | Criterio |
|---|---|
| Retraso de indexación: desde que se inserta un documento hasta que aparece en `$vectorSearch` | Percentil 95 de 120 s o menos, en 10 títulos y 4 memorias |
| Historial ([casos-puntaje-semantico.json](../src/test/resources/historial/casos-puntaje-semantico.json)) | Hay un umbral con el que pasan al menos 18 de 20 paráfrasis y ninguna de las 20 preguntas ajenas. Se reportan los resultados de las preguntas cercanas al comercio. |
| Memoria (casos de [MemoriaClienteMedicionIT](../src/test/java/cloud/bigfito/rag/MemoriaClienteMedicionIT.java)) | Hay un umbral con el que pasan las 10 preguntas relacionadas y ninguna de las 10 ajenas |
| Aislamiento | En la prueba con dos clientes sintéticos no se recuperan resultados vencidos ni de otro cliente |
| Costo | Se registra el consumo de tokens de la medición y se estima por turno con cliente, por búsqueda de historial y por cada título o memoria nuevos. |

## Impacto conocido

- **Privacidad.** El título se forma con los primeros 120 caracteres de la primera pregunta. La memoria es texto aprobado por el operador. `session_event` y `usuario` siguen sin vectorizarse (§2.4).
- **Retraso.** Una memoria recién aprobada o una conversación nueva no aparecen en la búsqueda semántica hasta que Atlas las indexa. La búsqueda por texto del historial las encuentra al instante.
- **Dependencia.** Sin `embeddings`, el perfil `atlas` sigue funcionando. Un fallo de Voyage afecta a la vez al conocimiento, al historial y a la memoria.
- **Costo desde B6.** Los índices nuevos vectorizan los textos existentes y los que `main` siga creando, aunque la rama aún no se haya fusionado.
- **Mantenimiento.** Habrá dos rutas de ejecución: `local` con vectores manuales y `atlas` con `autoEmbed`.
- **Controles de la ola 8.** `integridad.py`, `inventario.py` y `verificacion_posterior.py` exigen los vectores locales. Son evidencia histórica de 8H y no se modifican. Una nueva verificación posterior tendría que usar el contrato de la Subfase B.

## Fuera de alcance

Vectorizar `session_event`, cambiar el modelo `voyage-4` o modificar el perfil `local`, el servicio `embeddings` y la carga del corpus.

## Registro

- **B0 · 14 de diciembre de 2026.** El responsable aprobó la fase B0. Los títulos de las conversaciones y las memorias aprobadas pueden enviarse a Voyage a través de Atlas, y se autoriza el consumo de tokens de Automated Embedding. No se pidió enmascarar los folios `WM-####` en los títulos, así que se guardan como hasta ahora. Los datos siguen siendo sintéticos.
- **B1 · 14 de diciembre de 2026.** Comienzan E1 y E4 en las ramas `subfase-b/e1-script-memoria` y `subfase-b/e4-medicion`.
- **B1 · 15 de diciembre de 2026.** E1 y E4 revisados e integrados en `atlas-embeddings`. E1: el script `04` tiene el modo `atlas_autoembed`, que crea `session_autoembed_index` y `memory_autoembed_index` sin tocar los índices actuales; pasan 16 de 16 pruebas de Node. E4: `medicion_subfase_b.py` con sus casos en `casos_subfase_b.json`; pasan 107 de 107 pruebas de Python de `migration/tests`. Ninguna prueba se conectó a Atlas. Queda por comprobar en B2 que el M10 acepta `autoEmbed` sobre `metadata.title` y que las sesiones sin título no bloquean el índice.
- **B2 · 15 de diciembre de 2026.** Medición autorizada y ejecutada con el conector de Atlas sobre `wellmart_prueba` del clúster M10. Los criterios se cumplen. Los puntajes están en [b2-puntajes.csv](b2-puntajes.csv).

  | Medición | Resultado |
  |---|---|
  | Índices | Atlas aceptó `autoEmbed` con `voyage-4` sobre `metadata.title` y sobre `content`. Los dos índices pasaron a `READY` en unos minutos. Una sesión sin título no se indexa y no bloquea el índice. |
  | Retraso de indexación | Los 31 títulos y las 9 memorias aparecieron en el primer sondeo, unos 5 s después de insertarlos. El criterio era un percentil 95 de 120 s. |
  | Historial | Paráfrasis: 20 de 20 en primera posición, puntajes de 0,7612 a 0,8541. Ajenas: de 0,5691 a 0,6605. Cercanas al comercio: de 0,5934 a 0,7191. |
  | Memoria | Relacionadas: 10 de 10 en primera posición, de 0,7063 a 0,8328. Ajenas: de 0,5693 a 0,6458. |
  | Aislamiento | Ninguna de las dos colecciones devolvió resultados vencidos ni de otro cliente. |
  | `exact: true` | Atlas lo acepta con `autoEmbed` en las dos colecciones. Se mantiene D2 (ANN con 100 candidatos). |

  **Umbrales para el perfil `atlas`:** `historial.puntaje-minimo` = **0,72** (pasan 20 de 20 paráfrasis, ninguna ajena y ninguna cercana) y `memoria-cliente.puntaje-minimo` = **0,68** (pasan 10 de 10 relacionadas y ninguna ajena). Con `voyage-4-nano` y 0,69, el historial pasaba 18 de 20 paráfrasis y 2 cercanas.

  **Diferencias con lo planeado.** El conector no ejecuta `mongosh` ni la herramienta de E4, así que las colecciones se crearon sin validadores y los índices con la misma definición que usa el script `04` en modo Atlas. Se insertaron los mismos casos de E4 con los campos que leen los índices. El retraso se midió con un solo sondeo por colección, con una resolución de unos 5 s. El script `04` en modo Atlas y `medicion_subfase_b.py` siguen sin ejecutarse contra Atlas. Se estimaron unos 40 textos cortos indexados y unas 85 consultas, lo que equivale a unos 2 000 tokens.

  **Estado de `wellmart_prueba`.** Quedan las colecciones `session` y `customer_memory`, vacías, con `session_autoembed_index` y `memory_autoembed_index`, para el ensayo de B5. La base `wellmart` no se modificó.
- **B3 · 15 de diciembre de 2026.** E2 revisado e integrado en `atlas-embeddings`. `HistorialRepository` tiene `buscarSemanticaTexto` y `buscarHibridaTexto`, y `MemoriaClienteRepository` tiene `buscarRelevantesTexto`. Las tres consultan los índices `autoEmbed` con `query.text` y ANN. Una memoria con vector vacío se guarda sin `memory_embedding`, y al reemplazar un dato se borra el vector anterior. La detección de fallos del proveedor está en `repository/ConsultaAutoEmbed`. Los métodos existentes no cambian. `mvnw test`: 1112 pruebas, sin fallos (11 nuevas). Para E3: los repositorios no normalizan a NFC, y el servicio guarda sin vector pasando un vector vacío en `NuevaMemoria`.
- **B4 · 15 de diciembre de 2026.** E3 revisado e integrado en `atlas-embeddings`. `MemoriaProperties` tiene `modoVector` (`wellmart.memoria.modo-vector`, `local` de forma predeterminada). En `atlas-auto-embed`, `HistorialService`, `MemoriaClienteService` y `ConversacionMemoriaService` no llaman a `EmbeddingsService`: envían la consulta en NFC a los métodos `...Texto`, guardan la memoria con vector vacío y el título sin vector. `ValidacionLocal` rechaza ese modo en el perfil `local`. El modo y los umbrales 0,72 y 0,68 quedan comentados en `application-atlas.yml` hasta B8, y deben activarse a la vez. `mvnw test`: 1128 pruebas, sin fallos (16 nuevas).
- **Pendiente para B5.** `ValidacionAtlas` solo permite iniciar el perfil `atlas` con la base `wellmart`, así que la aplicación de la rama no puede apuntar a `wellmart_prueba` sin un cambio o una prueba dedicada. Falta comprobar en Atlas que la búsqueda híbrida del historial recibe el puntaje semántico de la rama `autoEmbed` dentro de `$rankFusion`; para eso hace falta `session_text_index` en `wellmart_prueba`.
- **B5 · 15 de diciembre de 2026 · parcial.** Regresión en `atlas-embeddings` (`1a2a937`).

  | Comprobación | Resultado |
  |---|---|
  | `mvnw verify` | 1128 pruebas Java, sin fallos. JAR generado. |
  | Node | 66 de 66: chat, actividad del agente, conocimiento, memoria y carga. |
  | Python | 107 de 107 en `migration/tests` y 11 de 11 en `knowledge-base/carga/tests`. |
  | `rehidratar_locales.py` (D6) | Un título o una memoria sin vector válido entra en la lista de pendientes y se recalcula. Lo cubre `test_repara_solo_operativos_ausentes_o_invalidos`. |
  | Consultas del código en Atlas | Con el conector, sobre `wellmart_prueba`, se ejecutaron las consultas que generan `pipelineSemanticaTexto`, `pipelineHibridaTexto` y `pipelineRelevantesTexto`. Devuelven solo documentos vigentes del cliente consultado. Los documentos no tenían vector local. |
  | Híbrida del historial | `$rankFusion` entrega el puntaje semántico de la rama `autoEmbed` en `scoreDetails` (0,789 y 0,821). El filtro de 0,72 descarta los resultados que solo llegan por significado con puntaje menor. |

  **Sin ejecutar.** La integración local con `-Pintegracion` exige una instancia exclusiva y desechable con el laboratorio completo ([protocolo de v1.0.2](../docs/historico/estabilizacion-v1.0.2/README.es.md#repetición-en-una-copia-desechable)). No se preparó. En Docker hay un contenedor de PostgreSQL de otro proyecto, que no se tocó. La ruta de ejecución `local` no cambió y las pruebas unitarias la cubren.

  **Sin cubrir.** La aplicación completa en modo `atlas-auto-embed` no se ha ejecutado contra Atlas, porque `ValidacionAtlas` solo admite la base `wellmart`. Se probaron las consultas, no los servicios en ejecución. La primera ejecución completa será en B8.

  **Requisito de B6.** El conector de Atlas no puede cambiar validadores (`collMod`). Sin el validador del modo Atlas, `customer_memory` rechaza una memoria sin `memory_embedding` (código 121). B6 necesita ejecutar el script `04` con `mongosh` y una identidad de aprovisionamiento sobre `wellmart`.

  **Estado de `wellmart_prueba`.** Colecciones `session` y `customer_memory` vacías, con `session_text_index`, `session_autoembed_index` y `memory_autoembed_index`. Sin validadores.
- **B5 · 15 de diciembre de 2026 · integración local.** Se preparó una copia desechable del laboratorio en `trabajo-atlas-embeddings/`, con el proyecto de Compose `wellmart-subfase-b`, puertos propios (MongoDB 27117, PostgreSQL 5532, embeddings 8182), datos en la carpeta `data/` de la rama y un archivo de entorno con claves generadas para la copia. Se siguieron las instrucciones de instalación del README: esquema, datos y rol de PostgreSQL (1000 pedidos, 50 reglas en 0), scripts `01`, `04`, `08` y `07` de MongoDB, carga del corpus (87 FAQ y 227 secciones) y alta de cuatro operadores de prueba.

  | Comprobación | Resultado |
  |---|---|
  | `verificar-entorno.ps1` (RF-47) | `RESULTADO: OK` en las 16 etapas, incluidas las pruebas de humo 03, 06 y 09 |
  | `mvnw verify -Pintegracion` | 1128 pruebas unitarias y **133 de 133 de integración en 18 clases**, sin fallos. La referencia de v1.0.2 era 131 en 17 clases |
  | Script `04` de E1 | Ejecutado en modo `local` contra MongoDB Community 9.0.8, sin errores |

  La copia quedó detenida con `docker compose down`. Sus datos siguen en `trabajo-atlas-embeddings/data/` y su volumen de secretos en Docker. El laboratorio de `main` no se tocó. Con esto se completa B5, salvo la ejecución de la aplicación entera en modo `atlas-auto-embed` contra Atlas, que se hará en B8.
- **B6 · 15 de diciembre de 2026 · preparación.** El responsable autorizó B6. Como el conector no cambia validadores, el script `04` se aplica con [aplicar_subfase_b.ps1](aplicar_subfase_b.ps1): pide la URI de una cuenta de aprovisionamiento sin mostrarla, rechaza las cuentas `wellmart_app`, `wellmart_alta` y `wellmart_pruebas` y cualquier host que no sea de Atlas, y ejecuta `mongosh` en un contenedor desechable. Sin parámetros actúa sobre `wellmart_prueba`; con `-Base wellmart` solicita una confirmación por escrito. El script `04` ya no reenvía un índice cuando Atlas solo le agregó valores predeterminados, como `numPartitions`, de modo que `session_text_index` no se reconstruye. Orden previsto: ensayo en `wellmart_prueba`, verificación de solo lectura con el conector, aplicación en `wellmart` y nueva verificación.
- **B6 · 15 de diciembre de 2026 · ensayo en `wellmart_prueba`.** El responsable ejecutó `aplicar_subfase_b.ps1` sin parámetros. Verificación con el conector:

  | Comprobación | Resultado |
  |---|---|
  | Colecciones | `session`, `session_event` y `customer_memory`. El script creó `session_event`, que no existía. |
  | Índices estándar | Los nueve del script: tres por colección, incluidos los TTL. |
  | Índices de búsqueda | `session_text_index`, `session_autoembed_index` y `memory_autoembed_index` en `READY`, con la definición esperada. El script no creó `session_vector_index` ni `memory_vector_index`. |
  | Validador de `customer_memory` | Acepta una memoria sin `memory_embedding`. Rechaza un vector de 3 dimensiones y un campo fuera del modelo. |
  | Búsqueda | La memoria sin vector, con `customer_id` de 64 bits, se encuentra con la consulta del código (puntaje 0,83). |

  El documento de prueba se borró. Es la primera ejecución del script `04` en modo `atlas_autoembed` contra Atlas.
- **B6 · 15 de diciembre de 2026 · aplicación en `wellmart`.** El responsable ejecutó `aplicar_subfase_b.ps1 -Base wellmart`. Verificación de solo lectura con el conector:

  | Comprobación | Resultado |
  |---|---|
  | Índices nuevos | `session_autoembed_index` y `memory_autoembed_index` en `READY`, con `autoEmbed` de `voyage-4` y los filtros esperados |
  | Índices actuales | `session_text_index`, `session_vector_index` y `memory_vector_index` en `READY`, con la misma definición (vectores de 1024 dimensiones, coseno) |
  | Índices estándar | Los cuatro de `session` y los cuatro de `customer_memory`, sin cambios |
  | Conteos | `faq` 87, `policy` 227, `usuario` 12, `session` 6, `session_event` 32 y `customer_memory` 2: los 366 documentos del corte. Los 6 títulos y las 2 memorias conservan su vector local |
  | Búsqueda por significado | Los 6 títulos y las 2 memorias existentes aparecen en los índices nuevos. Una pregunta sobre envíos a domicilio, filtrada por cliente y vigencia, devuelve los tres títulos de envíos con puntajes de 0,78 a 0,79; los demás quedan bajo 0,72 |

  `main` sigue usando los índices actuales y no cambió. Desde este momento Atlas vectoriza los títulos y memorias que cree `main`. No se tomó un conteo justo antes de la aplicación; la comparación es contra el corte de 8H.
- **B7 · 15 de diciembre de 2026.** E5 revisado e integrado en `atlas-embeddings`. Actualiza `README.md`, `MODELO-MEMORIA-MONGODB.md`, `rf-64-mongodb-atlas.md`, `operacion-y-decisiones.md`, `matriz-trazabilidad.md`, dos notas de ejecución en `MIGRATION-TO-ATLAS.md` y el JSON del diagrama de arquitectura. Los documentos describen el perfil `atlas` con el modo activo, que es como quedará en B8: hasta entonces, `application-atlas.yml` mantiene comentadas las tres propiedades. El perfil `local` y los documentos históricos de la ola 8 no cambian. Quedan por regenerar el HTML y la imagen del diagrama a partir del JSON, y el lanzador `iniciar-atlas.ps1` sigue iniciando `embeddings`, que el perfil `atlas` ya no usará.
- **B8 · 15 de diciembre de 2026.** El responsable autorizó la fase. En la rama se activaron `wellmart.memoria.modo-vector: atlas-auto-embed` y los umbrales 0,72 y 0,68 en `application-atlas.yml` (1128 pruebas Java, sin fallos). `atlas-embeddings` se fusionó en `main` en local (`27e3612`), sin publicar en `origin`. El responsable inició la aplicación desde `main` con el perfil `atlas` e hizo un recorrido con el cliente 1: una conversación con una pregunta, cierre y aprobación del resumen.

  | Comprobación | Resultado |
  |---|---|
  | Registro de la aplicación | Sin errores ni avisos. El turno recuperó 2 memorias con un puntaje superior al mínimo de 0,68 y respondió con 2 citas verificadas |
  | Conversación nueva | Tiene título y no tiene `title_embedding`. Las 6 anteriores conservan su vector |
  | Memoria nueva | Resumen guardado sin `memory_embedding`. Las 2 anteriores conservan su vector |
  | Conteos | `session` 7, `session_event` 38 y `customer_memory` 3. `faq` 87, `policy` 227 y `usuario` 12, sin cambios |
  | Búsqueda por significado, con el conector | La memoria nueva se recupera con un puntaje de 0,82. El título nuevo aparece en `session_autoembed_index` con 0,7216 para «reglas para mandar productos a casa» |

  **Sin cubrir en el recorrido.** El registro no muestra ninguna búsqueda en el historial desde la aplicación. La consulta equivalente se comprobó con el conector.

  **Observación.** El título nuevo combina dos temas (envíos y estado de pedidos) y quedó apenas por encima del umbral de 0,72. Los títulos de un solo tema obtuvieron de 0,75 a 0,76 con la misma pregunta. La medición de B2 usó títulos de un solo tema; conviene vigilar este umbral con títulos compuestos.
- **Pendientes posteriores a B8 · 15 de diciembre de 2026.** Se regeneraron el [HTML del diagrama](../docs/wellmart-roc-architecture.html) y su [imagen](../docs/img/arquitectura.png) a partir del JSON actualizado en B7. La generación pasó las comprobaciones automáticas de la herramienta; la imagen conserva el tamaño de la anterior. Siguen pendientes la prueba de búsqueda en el historial desde la interfaz y la fase B9.
- **Prueba del historial · 15 de diciembre de 2026.** El responsable buscó en el historial desde la aplicación. El registro muestra una búsqueda semántica y una híbrida con 4 resultados cada una, sin errores ni avisos.
- **B9 · 15 de diciembre de 2026.** El responsable autorizó la retirada después de esa prueba. Se ejecutó con el conector sobre `wellmart`.

  | Operación | Resultado |
  |---|---|
  | Borrar `session_vector_index` y `memory_vector_index` | Borrados |
  | Quitar `title_embedding` de `session` | 6 documentos modificados; no queda ninguno con ese campo |
  | Quitar `memory_embedding` de `customer_memory` | 2 documentos modificados; no queda ninguno con ese campo |
  | Conteos antes y después | Iguales: `faq` 87, `policy` 227, `usuario` 12, `session` 7, `session_event` 38 y `customer_memory` 3 |
  | Índices restantes | `session_text_index`, `session_autoembed_index` y `memory_autoembed_index` en `READY`; los índices estándar, sin cambios |
  | Búsqueda tras la retirada | Los títulos y las memorias del cliente 1 se recuperan con los mismos puntajes que antes |

  Desde B9, volver al modo `local` en el perfil `atlas` exige recrear los dos índices vectoriales y reconstruir los vectores con `rehidratar_locales.py`. El laboratorio local conserva sus índices y vectores.
- **Revisión del umbral del historial con títulos de dos temas · 15 de diciembre de 2026.** Medición con el conector en `wellmart_prueba`, sobre `session_autoembed_index`: 10 títulos que combinan dos temas de los casos de B2, con 20 paráfrasis (una por tema) y 10 búsquedas cortas de dos o tres palabras. Como referencia, las mismas búsquedas cortas contra 10 títulos de un solo tema. Los puntajes están en [umbral-historial-dos-temas.csv](umbral-historial-dos-temas.csv). Los 20 documentos de prueba se borraron.

  | Grupo | Títulos de dos temas | Títulos de un solo tema |
  |---|---|---|
  | Paráfrasis (20) | De 0,7243 a 0,8175; media 0,772. Todas en primera posición | De 0,7612 a 0,8541; media 0,810 (B2) |
  | Búsquedas cortas (10) | De 0,6913 a 0,8256; media 0,758 | De 0,7255 a 0,8458; media 0,785 |
  | Ajenas (20), mejor puntaje | 0,6720 | 0,6605 (B2) |
  | Cercanas al comercio (15), mejor puntaje | 0,6909 | 0,7191 (B2) |

  | Umbral | Válidas con dos temas (30) | Válidas con un tema (30) | Ajenas (40) | Cercanas, un tema (15) | Cercanas, dos temas (15) |
  |---|---:|---:|---:|---:|---:|
  | 0,72 (vigente) | 29 | 30 | 0 | 0 | 0 |
  | 0,71 | 29 | 30 | 0 | 1 | 0 |
  | 0,70 | 29 | 30 | 0 | 2 | 0 |
  | 0,69 | 30 | 30 | 0 | 2 | 1 |

  Los títulos con dos temas obtienen unas 3 o 4 centésimas menos que los de un solo tema. Con 0,72 no entra ninguna pregunta ajena ni cercana, pero cuatro búsquedas válidas quedan a menos de una centésima del umbral y una búsqueda corta («puntos Aura», 0,6913) queda fuera en la modalidad semántica. La modalidad híbrida la recupera por coincidencia de palabras. La muestra es pequeña y sintética.
- **Cambio del umbral del historial · 15 de diciembre de 2026.** Con base en esa medición, el responsable decidió bajar `wellmart.historial.puntaje-minimo` del perfil `atlas` de 0,72 a **0,70**. Con 0,70 pasan las mismas búsquedas válidas de la muestra con unas dos centésimas más de margen, no entra ninguna pregunta ajena y entran 2 de las 15 cercanas al comercio sobre títulos de un solo tema. El umbral de la memoria del cliente sigue en 0,68 y el perfil `local` conserva 0,69. Los valores 0,72 que aparecen en las fases B2 a B9 de este registro son los vigentes en su momento.
