# Plan de evaluación y migración a MongoDB Atlas (RF-64)

[English](MIGRATION-TO-ATLAS.md) · **Español (México)**

**RF-64 · Ola 8 · Requerimiento funcional obligatorio · Aprobado el 14 de diciembre de 2026**

**Estado de implementación.** En [8C](OLA-8-AVANCE.es.md#8c-carga-y-verificación-en-atlas) se cargaron y verificaron `faq` y `policy` en el M10 con `voyage-4`. Hay seis colecciones con validadores y siete índices de búsqueda disponibles para consulta. En [8D](OLA-8-AVANCE.es.md#8d-roles-y-datos-operativos) se inventarió el origen y se verificaron los permisos y la integración Java con cuentas de prueba. Las cuentas se retiraron al terminar. El responsable aprobó el cierre de [8E](8E-EVALUACION.es.md) y [8F](8F-REVERSION.es.md). La [preparación de 8G](8G-PREPARACION.es.md) se ensayó en una réplica local aislada. El [procedimiento de operación](8G-OPERACION.es.md) se comprobó entre dos réplicas desechables. El [corte y la evaluación posterior](8H-VERIFICACION.es.md#resultado-del-corte) cerraron RF-64 el 14 de diciembre de 2026. La microprueba en M0 de la sección 1.4 es histórica.

**Documentos de referencia:**
- [MONGODB-ATLAS.md](MONGODB-ATLAS.es.md) — capacidades, límites, métricas y guías oficiales de MongoDB Vector Search y Automated Embedding.
- [rf-64-mongodb-atlas.md](../docs/rf-64-mongodb-atlas.es.md) y [wellmart-mongodb-rag-v1.docx](../docs/wellmart-mongodb-rag-v1.docx) — definición, criterios de aceptación y dependencias de `RF-64`.
- [MODELO-DATOS-MONGODB.md](../data-models/mongodb-model/MODELO-DATOS-MONGODB.es.md) · [modelo-documental.html](../data-models/mongodb-model/modelo-documental.html) — base de conocimiento (`faq`, `policy`).
- [MODELO-MEMORIA-MONGODB.md](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.es.md) · [modelo-memoria.html](../data-models/mongodb-model/modelo-memoria.html) — memoria conversacional, memoria de cliente e historial (`session`, `session_event`, `customer_memory`).
- [MODELO-OPERADORES-MONGODB.md](../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.es.md) — operadores de la aplicación (`usuario`).

---

## Resumen ejecutivo

RF-64 traslada la capa documental de **Wellmart ROC** desde **MongoDB Community Server 9.0.8 + `mongot` 1.79.1** a **MongoDB Atlas**. La aplicación y PostgreSQL permanecen en local. Antes del corte deben verificarse la calidad, los tiempos, la seguridad, el costo y la reversión.

**Destino confirmado el 14 de diciembre de 2026.** El clúster M10 existente en GCP (`CENTRAL_US`) está dedicado a Wellmart ROC. El piloto y la operación posterior al corte usarán directamente `wellmart` en ese clúster. La inspección de solo lectura no encontró colecciones visibles en `wellmart`. Antes de la primera carga, volver a verificar el clúster, la base y su contenido. Si hay datos, detener la carga y conciliarlos con el origen local.

Principios rectores de la propuesta:

1. **Preservación de la arquitectura híbrida relacional-documental:** **PostgreSQL 18.7** (pedidos y clientes bajo el rol de solo lectura `wellmart_copilot`), la aplicación **Spring Boot 4.2 / Spring AI 2.1.0** y el entorno local de **Docker Compose** (`mongod`, `mongot`, `postgres`, `fechas`, `embeddings` con `voyage-4-nano` en `llama.cpp`, `compass`) se mantienen íntegros y operativos durante toda la evaluación para comparación controlada, demostración (`RF-27`, `RF-42`) y reversión inmediata.
2. **Piloto en dos subfases sobre datos exclusivamente sintéticos:**
   - **Subfase A (Base de conocimiento — `faq` y `policy`):** Habilitar **Automated Embedding (`autoEmbed`, `modality: "text"`)** de Atlas sobre `content` en `faq` y `policy`. Resolver en el motor de Atlas la búsqueda de texto completo (`$search` con analizador `lucene.spanish`), la búsqueda semántica (`$vectorSearch` con `query.text`) y la búsqueda híbrida (`$rankFusion`), desacoplando este flujo de la generación local de vectores (`RF-34`, `VoyageLocalEmbeddingsService`).
   - **Subfase B (Historial y memoria — `session` y `customer_memory`):** Evaluar por separado `session.metadata.title` (`RF-30`) y `customer_memory.content` (`RF-04`) —auditando primero implicaciones de privacidad/tratamiento de texto y recalibrando sus umbrales de similitud— antes de activar `autoEmbed` en esas dos colecciones.
3. **Exclusiones explícitas (`RF-64` y `RF-50`):** El alcance es **solo texto** (`modality: "text"`). Quedan fuera imágenes, audio y video. Se excluye cualquier índice de búsqueda o vectorización sobre los mensajes del chat (`session_event`) y sobre credenciales o campos de `usuario`.
4. **Reversión que debe ensayarse antes del corte.** Dado que `autoEmbed` almacena los vectores en una colección interna administrada por Atlas (`__mdb_internal_search`) y no en los documentos BSON de la aplicación, el plan define un procedimiento explícito de **rehidratación vectorial local** para devolver cualquier cambio creado en Atlas al entorno Community Server respetando los validadores estrictos `$jsonSchema` (`1024` dimensiones `double`).

---

El responsable autorizó `voyage-4`. Confirmó que el escalado automático del almacenamiento estaba activado y el del cómputo, desactivado. Se reanudó la carga de conocimiento en el M10.

## 1. Línea base local y requisitos previos

La ola 8 toma como referencia técnica la [estabilización local v1.0.2](../docs/historico/estabilizacion-v1.0.2/README.es.md). La [última evaluación con Claude real](../docs/cierre-rf41.es.md) pertenece al cierre de `v1.0.1`. Antes de aprovisionar recursos, conservar la configuración, el corpus y las mediciones para poder repetir la comparación.

### 1.1 Evidencia requerida en la línea base local

**Aislamiento de pruebas.** Los scripts `03`, `06` y `09` eliminan su base de prueba antes y después de cada corrida. El [verificador del entorno](../scripts/verificar-entorno.ps1) también los ejecuta. En el M10, reservar `wellmart_prueba` para esas operaciones con un usuario limitado a esa base y sin pruebas concurrentes. Conservar `wellmart` tanto en Atlas como en local.

**Protección del corpus.** En modo `atlas_autoembed`, [cargar_mongodb.js](../knowledge-base/carga/cargar_mongodb.js) solo permite la carga inicial en `wellmart` si `faq` y `policy` están vacías. [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py) exige `--skip-repeat` en esa base. Para la comprobación `j`, usar `WELLMART_DB=wellmart_prueba` y una cuenta limitada a esa base. Si la URI incluye una base, debe coincidir con la variable. Repetir la carga puede eliminar identificadores ausentes de los PDF. No repetir la carga en el origen local de uso habitual.

| Control | Comando / Fuente de verificación | Criterio mínimo de entrada |
|---|---|---|
| Entorno local completo | [scripts/verificar-entorno.ps1](../scripts/verificar-entorno.ps1) | 15 comprobaciones satisfactorias con Docker Compose operativo. |
| Pruebas de humo de MongoDB | `03-prueba-indices.js` (36), `06-prueba-memoria.js` (66) y `09-prueba-operadores.js` (20) | Repetir con el usuario `wellmart_pruebas`. El [caso S05 de 7A](../docs/historico/pruebas-7a/progreso/informe-7A-b5e9204-01.es.md) ya confirmó las 66 comprobaciones de `06` para RF-09. |
| Carga y verificación del corpus en copia desechable | `python knowledge-base/carga/verificar_mongodb.py --json-report <ruta>` | Comprobaciones `a` a `k` en verde: 87 FAQs (85 `activo`, 2 no vigentes), 227 secciones de 55 políticas (215 `active`, 12 no vigentes), simetría `source_refs` ↔ `related_faq_ids`, 0 fugas no vigentes, repetibilidad 100 %. |
| Conjunto de pruebas automatizadas de Maven (`RF-45`) | `.\mvnw.cmd -Pintegracion verify` en entorno aislado | 0 errores en las 50 reglas SQL de pedidos, ≥ 9/10 en semántica e híbrida, pruebas de seguridad (`RF-07`, `RF-36`, `RF-44`) y manejo de fallos (`RF-49`). |
| Recorrido de demostración (`RF-42`) | Flujo completo UI `/home`, catálogos (`RF-59`, `RF-61`) y fuentes (`RF-66`) | Validado sin incidencias abiertas en la versión congelada. |
| Evaluación con juez (`RF-41`) | 30 preguntas de [docs/preguntas-de-prueba.md](../docs/preguntas-de-prueba.es.md) (`src/test/resources/evaluacion/preguntas.json`) | ≥ 27/30 aciertos, 0 fallos en los últimos 4 grupos críticos, 0 citas no vigentes; conservar `Recall@3`, `MRR`, latencia por pregunta y costo de Anthropic. |

### 1.2 Inventario actual del modelo MongoDB (`wellmart`)

> Este inventario describe el punto de partida en Community, antes de RF-64. En Atlas, tras la [Subfase B](SUBFASE-B-PLAN.es.md#registro), no existen `title_embedding` ni `memory_embedding`, y `session_autoembed_index` y `memory_autoembed_index` sustituyen a `session_vector_index` y `memory_vector_index`.

El modelo documental actual en [data-models/mongodb-model/](../data-models/mongodb-model) consta de **6 colecciones**, **14 índices regulares** (4 en `01`, 9 en `04` y 1 en `08`, sin contar los índices automáticos de `_id`) y **7 índices de búsqueda / vectoriales**, todos gobernados por validadores `$jsonSchema` en modo `strict` / `error` con `additionalProperties: false` en la raíz:

| Colección | Script origen | Documentos actuales | Campo vectorial actual (`double[1024]`) | Índices regulares / TTL | Índices `search` y `vectorSearch` (total: 7) | Restricciones críticas del validador `$jsonSchema` |
|---|---|---|---|---|---|---|
| `faq` | `01-colecciones-e-indices.js` | 87 (85 `activo`, `FAQ-DESC-016` `obsoleto`, `FAQ-FIDE-016` `revisión`) | `faq_embedding` (obligatorio) | `faq_estado_categoria`, `faq_fuentes` | `faq_text_index` (`search`, `lucene.spanish`), `faq_vector_index` (`vectorSearch`, `cosine`, filtros: `status`, `category`, `product_name`) | Raíz y `metadata` cerrados; `oneOf` entre `scope: "producto"` (exige `product_name`) y `general`/`categoría` (prohíbe `product_name`); sin opcionales vacíos ni `_class`. |
| `policy` | `01-colecciones-e-indices.js` | 227 de 55 PDF (215 `active`, 12 en `POL-DEVO-011`, `POL-ENVI-006`, `POL-PROM-006`) | `policy_embedding` (obligatorio) | `policy_seccion_unica` (único `policy_id`+`section_number`), `policy_estado_categoria` | `policy_text_index` (`search`, `lucene.spanish`), `policy_vector_index` (`vectorSearch`, `cosine`, filtros: `status`, `category`, `product_category`, `channel`, `purchase_origin`) | Raíz y `metadata` cerrados; 15 categorías fijas; `version`/`authority_level`/`section_number` como `int`; fechas `AAAA-MM-DD`; sin `_class`. |
| `session` | `04-memoria-colecciones-e-indices.js` | Dinámico por conversación | `title_embedding` (opcional; se escribe con `metadata.title`) | `session_caducidad` (TTL `expires_at`, 30 días), `session_cliente` (parcial), `session_operador` | `session_text_index` (`search`, `lucene.spanish`), `session_vector_index` (`vectorSearch`, `cosine`, filtros: `metadata.customer_id`, `expires_at`) | Raíz cerrada (`metadata` abierto para marcas técnicas de Spring AI); `customer_id` obligatorio `long` (64 bits, ≥ 1) cuando existe; `event_version`/`last_seq` `long`. |
| `session_event` | `04-memoria-colecciones-e-indices.js` | Dinámico (bitácora que solo admite agregar registros) | Ninguno (excluido) | `evento_orden` (único `session_id`+`seq`), `evento_caducidad` (TTL `expires_at`), `evento_compactacion` (parcial `COMPACTION`) | **Ninguno** (excluido por `RF-50` y `RF-64`) | Raíz cerrada (`metadata` abierto con esquema estricto para `retrieved`, `steps`, `escalation`); `seq` `long` ≥ 1; `expires_at` sincronizado con `session`. |
| `customer_memory` | `04-memoria-colecciones-e-indices.js` | Dinámico por cliente | `memory_embedding` (obligatorio) | `memoria_caducidad` (TTL `metadata.expires_at`, 12 meses), `memoria_dato_unico` (único `customer_id`+`key` parcial `fact`), `memoria_cliente` | `memory_vector_index` (`vectorSearch`, `cosine`, filtros: `metadata.customer_id`, `metadata.kind`, `metadata.expires_at`) | Raíz y `metadata` cerrados (sin campos adicionales de contacto); `oneOf` entre `kind: "fact"` (exige `key`) y `summary` (prohíbe `key`); `customer_id` `long` ≥ 1. |
| `usuario` | `08-operadores-coleccion-e-indices.js` | Vacía tras `08`; poblada en perfil `seed` | Ninguno (excluido) | `usuario_username` (único `username`) | **Ninguno** (excluido) | Raíz cerrada; `username` minúsculas normalizado; `passwordHash` BCrypt con costo 12 (`$2[aby]$12$...` sin `{bcrypt}`); sin campo `password` ni `_class`. |

### 1.3 Diagnóstico histórico del M0 anterior al M10

El 14 de diciembre de 2026 se realizó una inspección de solo lectura con `mongosh` y MongoDB Atlas MCP en un entorno de prueba. Se omiten los identificadores y los datos de acceso.

| Aspecto observado | Resultado empírico en Atlas | Implicación directa para RF-64 |
|---|---|---|
| **Topología de prueba** | Replica set de tres nodos en una región de GCP. | Permite sesiones y transacciones multidocumento (`agregarEventos`, `eliminarDatosDeCliente`) sin `directConnection=true`. |
| **Nivel ensayado** | Nivel gratuito (`M0`). | **Impedimento para la fase 1:** el nivel **`M0` solo admite hasta 3 índices Search/Vector Search**. No caben los **7 índices** de `wellmart` ni siquiera los **4** de `faq`+`policy` en la subfase A; debe escalarse al menos a **`Flex`** (10 índices) o **`M10`** (recomendado), o limitar una microprueba inicial a un máximo de 3 índices. |
| **Versión del motor** | MongoDB `8.0.40`. | Diferente de la versión local de Community Server `9.0.8`. Validar en la fase 1 la compatibilidad exacta de `autoEmbed`, `scoreDetails: true` y los patrones `\z` de `$jsonSchema` en `08-operadores-coleccion-e-indices.js` sobre `8.0.40`. |
| **Soporte de `$rankFusion`** | Comprobado en vivo: el motor `8.0.40` reconoce `$rankFusion` y valida sus subpipelines (`$search` / `$vectorSearch`, código `Location9191100`) | Confirma disponibilidad sintáctica de la búsqueda híbrida nativa (`RF-23`) en el clúster aprovisionado. |
| **Latencia WAN (RTT `ping`)** | 5 muestras desde el entorno local hacia `GCP CENTRAL_US`: **mín 52 ms, promedio 66 ms, máx 120 ms** (120 ms en frío; **52–54 ms** estables en caliente) | Viable para el piloto desde `America/Mexico_City`; respalda el ajuste de `TiemposMongo` en el perfil `atlas` (`10s / 5s / 20s`). |
| **Usuarios y red** | Validar la lista de acceso y los permisos en el entorno privado del piloto. | Reservar la identidad de aprovisionamiento para `01`, `04`, `08` y `CARGA_MONGODB_URI`. La aplicación debe usar un rol de mínimo privilegio. |
| **Herramientas** | Usar un contenedor desechable para `mongosh` cuando no haya instalación local. | Inyectar la URI desde el gestor de secretos sin registrarla en archivos ni argumentos. |

### 1.4 Resultados de la microprueba empírica en Atlas (`M0`, `8.0.40`)

El 14 de diciembre de 2026 se ejecutó una microprueba autorizada en una base temporal con 5 FAQs sintéticas. Se usaron 2 de los 3 índices de búsqueda que admite `M0`.

- **Validadores `$jsonSchema` en `8.0.40` (8/8 satisfactorios):**
  - La colección `faq` (sin `faq_embedding` obligatorio) rechazó con código `121`: estado inválido, campo extra `_class`, arreglo opcional vacío `alt_questions: []` y `scope: "producto"` sin `product_name`.
  - La colección `usuario` (validador exacto de `08-operadores-coleccion-e-indices.js`) aceptó un hash BCrypt con costo 12 y rechazó con código `121` un `username` con salto de línea final (`"ana.operadora\n"`, confirmando la vigencia del ancla `\z` en `8.0.40`), contraseña en texto plano y `_class`.
- **Índices `autoEmbed` (`voyage-4`) y `search` (`lucene.spanish`):** Ambos alcanzaron `status: "READY"` y `queryable: true` en **79.23 s – 81.98 s**. Se comprobó además que Atlas crea la base interna **`__mdb_internal_search`** para alojar los vectores administrados fuera de los documentos operativos.
- **Búsqueda de texto (`$search`, `lucene.spanish`):** `"BIENVENIDA"` devolvió `FAQ-DESC-002` (`score: 0.5604`); `"devoluciones"` devolvió `FAQ-DEVO-009` (`0.4015`) y `FAQ-DEVO-001` (`0.3843`), excluyendo `FAQ-DEVO-018` (`obsoleto`).
- **Búsqueda semántica (`$vectorSearch` con `query.text` sobre `path: "content"`):**
  - Paráfrasis en dominio (*"¿cuántos días me dan para regresar una compra que ya no quiero?"*): **115 ms**, `FAQ-DEVO-001` en 1.º lugar con **`0.8351`** (`FAQ-DEVO-009` en 2.º lugar con `0.7643`).
  - Consulta fuera de dominio (*"¿quién ganó anoche la final del campeonato de fútbol?"*): **123 ms**, puntaje máximo **`0.5495`** (diferencia de **0.2856** frente a `0.007` medida con `voyage-4-nano` local).
  - Filtro por metadatos (`product_name: "Luna de Azahar"`): devolvió únicamente `FAQ-PROD-003` (`0.7571`) y 0 documentos no vigentes.
- **Búsqueda híbrida (`$rankFusion` + `scoreDetails: true`):** **118 ms**; `FAQ-DEVO-009` en 1.º lugar (`score: 0.03279`, `origen: { semantica: 1, texto: 1 }`, `puntajeSemantico: 0.7998`) y `FAQ-DEVO-001` en 2.º lugar (`origen: { semantica: 2, texto: 0 }`, `puntajeSemantico: 0.7179`). Confirma compatibilidad completa de `MongoConocimientoBusquedaRepository.java` y del umbral de `RF-08` con `8.0.40` y `autoEmbed`.
- **Hallazgo crítico de límite de solicitudes en `M0` (`FREE`):** En dos corridas independientes, la **4.ª consulta vectorial consecutiva** de `autoEmbed` falló con **`code: 8` (`UnknownError`)**: `"PlanExecutor error during aggregation :: caused by :: Embedding provider rate limit exceeded, retry later"`. Dado que un solo turno de chat ejecuta 2 búsquedas vectoriales (`faq` + `policy`), esto confirma un **segundo impedimento** de `M0` para el piloto (además del límite de 3 índices). Por este motivo, la prueba de mutación dinámica de texto con sondeo repetido se ejecutará en la Fase 2 sobre `Flex` o `M10`.
- **Limpieza verificada.** En ambas corridas se eliminaron los índices y la base temporal.

---

## 2. Evaluación previa al piloto

De acuerdo con [docs/rf-64-mongodb-atlas.md](../docs/rf-64-mongodb-atlas.es.md), antes de contratar recursos o cargar documentos en la nube se documentan y aprueban los cinco ejes siguientes.

### 2.1 Nivel de servicio (Cluster Tier) y restricción crítica del número de índices

El diseño actual requiere **7 índices de búsqueda/vectoriales simultáneos** en la base `wellmart` (`4` en conocimiento + `3` en historial y memoria). Además, los scripts de pruebas de humo (`03-prueba-indices.js` y `06-prueba-memoria.js`) crean temporalmente la base desechable `wellmart_prueba`, que añade **4** índices durante `03` o **3** durante `06`.

| Nivel de clúster Atlas | Límite de índices Search/Vector | Compatibilidad con `wellmart` (7 índices) | Compatibilidad con `wellmart_prueba` en el mismo clúster | Veredicto para RF-64 |
|---|---|---|---|---|
| **M0 (Free)** | Máximo de **3** índices en total | **Incompatible** (faltan 4 índices) | Solo puede ejecutar `06-prueba-memoria.js` (3 índices) de forma aislada si está vacío | **Descartado** para el entorno piloto de `wellmart`. Útil solo como clúster separado de micropruebas. |
| **Flex** | Máximo de **10** índices en total | **Compatible** (7 de 10 ocupados; margen de 3) | **Incompatible simultáneamente** con `03-prueba-indices.js` (7 + 4 = 11 > 10); requiere un clúster/proyecto separado para pruebas de humo | **Opción económica válida** para validación funcional de Subfases A y B, aislando `wellmart_prueba` en otro clúster. |
| **M10+ (Dedicado)** | Sin límite rígido de 3/10 (depende de los recursos del nodo) | **Compatible** (7 índices + `wellmart_prueba` sin conflicto) | **Compatible** en el mismo clúster (`7 + 4 = 11`) | **Recomendado** para medir latencias realistas, estabilidad de `mongot` y una posible configuración de producción. |

> **Decisión de capacidad.** Se utilizará el M10 ya disponible. La comparación de M0 y Flex documenta las alternativas evaluadas.

> **Requisito obligatorio en niveles dedicados (`M10` o superior):** La documentación vigente de MongoDB Atlas exige habilitar **Storage Auto-Scaling** cuando se utiliza `autoEmbed` en clústeres `M10+`. Si el disco se llena, Atlas detiene la generación automática de embeddings y pasa los índices a estado `Stale` hasta liberar almacenamiento.

### 2.2 Región, red y tiempos de espera del controlador (`TiemposMongo`)

1. **Región:** Seleccionar una región de Atlas con soporte confirmado para **MongoDB Vector Search + Automated Embedding (`autoEmbed`)** y baja latencia hacia `America/Mexico_City` (por ejemplo, región central o sur de EE. UU. en AWS/GCP/Azure según la disponibilidad publicada en el portal de Atlas al momento del piloto).
2. **Conectividad y cifrado:**
   - Cadena SRV (`mongodb+srv://.../?retryWrites=true&w=majority&appName=wellmart-rag`) con TLS obligatorio.
   - **Eliminar `directConnection=true`** (presente en la plantilla de entorno para el nodo único local `rs0`). En un Replica Set administrado de Atlas, `directConnection=true` impide descubrir el nodo primario tras un *failover* y rompe transacciones ACID multidocumento (`agregarEventos` y `eliminarDatosDeCliente`).
   - Lista de acceso por IP (*IP Access List*) restringida exclusivamente a las direcciones IP del equipo de pruebas durante el piloto (y *Private Endpoint* / *VPC Peering* si la aplicación se desplegara en la nube posteriormente).
3. **Ajuste de tiempos de espera del controlador:** [TiemposMongo.java](../src/main/java/cloud/bigfito/rag/config/TiemposMongo.java) aplica hoy `seleccion-servidor: 3s`, `conexion: 3s` y `lectura: 15s` pensados para `localhost`. Con Atlas a través de WAN y generación de embedding al realizar la consulta (`$vectorSearch` con `query.text`), se recomienda un perfil `atlas` con `seleccion-servidor: 10s`, `conexion: 5s` y `lectura: 20s`, manteniendo el comportamiento local intacto cuando el perfil `atlas` no esté activo.

### 2.3 Selección del modelo administrado (`autoEmbed`) y espacio vectorial

- **Contrato local actual (`RF-34`):** `MongoDB/voyage-4-nano-GGUF:Q8_0` sobre `llama.cpp`, normalización NFC, prefijos manuales en inglés (`Represent the document for retrieval: ` y `Represent the query for retrieving supporting documents: `), recorte de `2048` a `1024` dimensiones y renormalización L2.
- **Contrato en Atlas `autoEmbed`:** Atlas configura `type: "autoEmbed"` con `modality: "text"` sobre un campo de texto y gestiona internamente los modelos de Voyage AI (familia `voyage-4`, como `voyage-4`, `voyage-4-lite`, `voyage-4-large`), con ventana de contexto de hasta `32,000` tokens (suficiente para todas las FAQs y secciones de políticas actuales; si una consulta excede ese límite, se genera el error `context-limit-exceeded`).
- **Modelo autorizado.** Usar `voyage-4` sobre `content` de `faq` y `policy`. Cambiar de modelo requiere una decisión nueva.
- **Reglas estrictas de coherencia ([MONGODB-ATLAS.md](MONGODB-ATLAS.es.md)):**
  - Con `autoEmbed`, los vectores generados se almacenan en la colección interna administrada por Atlas (`__mdb_internal_search`), no como arreglo `double[1024]` en el documento operativo.
  - En `$vectorSearch`, la aplicación envía **únicamente** `query: { text: ... }` contra el campo indexado con `autoEmbed`; **nunca** se mezclan `query.text` y `queryVector`, ni se comparan puntajes o vectores entre `voyage-4-nano` local y `voyage-4` de Atlas.
  - Los umbrales calibrados hoy en [application.yml](../src/main/resources/application.yml) (`0.66` para `copiloto.umbral-relevancia`, `0.69` para `historial.puntaje-minimo` y `0.66` para `memoria-cliente.puntaje-minimo`) son específicos de `voyage-4-nano` y requieren una calibración por dominio. En 8C se fijó `0.667` en semántica e híbrida para las consultas de conocimiento del perfil `atlas`. Desde la [Subfase B](SUBFASE-B-PLAN.es.md#registro), el perfil `atlas` usa `voyage-4` con `0.70` para el historial y `0.68` para la memoria del cliente. El perfil `local` conserva `0.69` y `0.66`.

### 2.4 Tratamiento de textos, privacidad y clasificación por colección

Todo el piloto se ejecutará **exclusivamente con datos sintéticos** (`RF-64`, `RF-41`). Aun así, el diseño clasifica las seis colecciones según su sensibilidad para decidir qué entra a `autoEmbed`:

| Nivel | Colecciones / Campos | Decisión en el piloto | Controles de privacidad (`RF-20`, `RF-28`, `RF-44`) |
|---|---|---|---|
| **1. Conocimiento corporativo** | `faq.content`, `policy.content` | **Incluir en la subfase A (`autoEmbed`)** | Sin datos personales ni información de clientes. Corpus público/operativo de Wellmart. |
| **2. Operativo acotado** | `customer_memory.content`, `session.metadata.title` | **Evaluar por separado en la subfase B** | `customer_memory` ya pasa por `FiltroPrivacidadMemoria`, aprobación explícita del operador y validador cerrado sin campos de contacto ni salud/pago (`RF-28`). `session.metadata.title` toma los primeros 120 caracteres de la primera pregunta del operador (`RF-03`): antes de habilitar `autoEmbed` en `session`, validar el DPA de Atlas/Voyage y evaluar si conviene enmascarar folios/posibles nombres antes de guardar el título. |
| **3. Excluido de vectorización** | `session_event.*`, `usuario.*` | **Nunca indexar ni vectorizar** | `usuario` almacena `passwordHash` BCrypt; `session_event` almacena turnos y resultados `cop_*` (`RF-28`). No se crean índices `search` ni `vectorSearch` sobre ninguna de las dos colecciones. |

### 2.5 Estructura de estimación de costos

El [registro de avance](OLA-8-AVANCE.es.md) distingue el límite aprobado y el consumo del piloto. Estos conceptos se comparan con el costo del entorno local (`$0` en nube; cómputo y RAM locales de Docker Compose):

| Concepto | Entorno local (referencia) | MongoDB Atlas (piloto y proyección) | Métrica a registrar durante el piloto |
|---|---|---|---|
| Cómputo y almacenamiento | Contenedores locales (`mongod` + `mongot` + `llama.cpp`) | Tarifa por hora/mes de clúster (`Flex` vs `M10`) + Storage Auto-Scaling + snapshots | Costo fijo mensual proyectado y uso real de disco/RAM de `mongot`. |
| Generación de embeddings | `$0` (`voyage-4-nano` local, 374 MB) | Consumo de tokens de `autoEmbed` (indexación inicial de 314 documentos + reindexación por cambios + tokens por cada consulta semántica o híbrida) | Tokens totales indexados, tokens por consulta (`faq` + `policy` = 2 consultas por turno) y costo por cada 1,000 turnos. |
| Transferencia de red (Egress) | `$0` (loopback `127.0.0.1`) | Egress de resultados BSON desde la región de Atlas hacia la aplicación (sin retornar vectores porque van en `__mdb_internal_search`) | Promedio de KB transferidos por turno y por listado de catálogo. |
| Evaluaciones `RF-41` (Claude) | [Cierre anterior](../docs/cierre-rf41.es.md) con 4,33 USD estimados. | Requiere presupuesto independiente para llamadas reales. Los tokens de `autoEmbed` sí cuentan para el límite de Atlas. | Separar los cargos de Atlas y los de Anthropic. |

---

## 3. Diseño técnico de la propuesta en Atlas

### 3.1 Adaptación de validadores `$jsonSchema` (`01` y `04`)

En el entorno local, `validadorFaq`, `validadorPolicy` (`01-colecciones-e-indices.js`) y `validadorCustomerMemory` (`04-memoria-colecciones-e-indices.js`) exigen el campo vectorial (`faq_embedding`, `policy_embedding`, `memory_embedding`) dentro de `required` y bloquean campos adicionales (`additionalProperties: false`).

Sin embargo, uno de los criterios centrales de `RF-64` es que *"los cambios en el texto se reflejan en la búsqueda sin generar vectores en la aplicación"*, y en Atlas `autoEmbed` los vectores residen en `__mdb_internal_search`. Por tanto, se introduce una bandera de entorno **`WELLMART_VECTOR_MODE`** (`local` de forma predeterminada; `atlas_autoembed` en Atlas):

- **En la subfase A (`faq` y `policy` con `atlas_autoembed`):**
  - En `01-colecciones-e-indices.js`, cuando `WELLMART_VECTOR_MODE === "atlas_autoembed"`, se elimina `faq_embedding` de `validadorFaq.$jsonSchema.required` y `policy_embedding` de `validadorPolicy.$jsonSchema.required` (manteniendo la definición de propiedad opcional `vector` por compatibilidad temporal si se necesitara transición, pero permitiendo documentos sin campo vector).
  - Se conservan **intactas** todas las demás reglas estrictas: `additionalProperties: false`, patrones de `_id`, enumeraciones (`status`, `category`, `channel`, `purchase_origin`), `oneOf` de `scope`/`product_name`, enteros `int` (`version`, `authority_level`, `section_number`), booleanos y rechazo de `_class` o opcionales vacíos.
- **En la subfase B (`session` y `customer_memory`):**
  - `validadorSession` en `04-memoria-colecciones-e-indices.js` **ya tiene `title_embedding` como opcional** (no figura en `required`), por lo que no requiere cambio estructural.
  - Si la subfase B activa `autoEmbed` sobre `customer_memory`, cuando `WELLMART_VECTOR_MODE === "atlas_autoembed"`, se elimina `memory_embedding` de `validadorCustomerMemory.$jsonSchema.required`, sin modificar la regla `oneOf` (`fact`/`key` vs `summary`), el tipo `long` para `customer_id`, `additionalProperties: false` y la exclusión de campos de contacto. El esquema exige una cadena no vacía en `content`. La protección del texto libre depende del filtro de privacidad y de la revisión del operador.

### 3.2 Definición de índices en Atlas (`search` y `vectorSearch`)

Los **14 índices regulares** (incluidos los únicos `policy_seccion_unica`, `evento_orden`, `memoria_dato_unico`, `usuario_username` y los **3 índices TTL** `expireAfterSeconds: 0`) y los **3 índices de texto completo** (`faq_text_index`, `policy_text_index`, `session_text_index` con `analyzer: "lucene.spanish"`, `searchAnalyzer: "lucene.spanish"` y `dynamic: false`) **no cambian en absoluto**.

Únicamente se transforman los índices `vectorSearch` cuyo flujo pase a `autoEmbed`:

#### Subfase A — Conocimiento (`01-colecciones-e-indices.js`)

```javascript
const MODELO_AUTO_EMBED = process['env'].WELLMART_AUTOEMBED_MODEL || "voyage-4";

const vectorFaqAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "content", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.status" },
    { type: "filter", path: "metadata.category" },
    { type: "filter", path: "metadata.product_name" },
  ],
};

const vectorPolicyAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "content", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.status" },
    { type: "filter", path: "metadata.category" },
    { type: "filter", path: "metadata.product_category" },
    { type: "filter", path: "metadata.channel" },
    { type: "filter", path: "metadata.purchase_origin" },
  ],
};
```

#### Subfase B — Historial y memoria (`04-memoria-colecciones-e-indices.js`, solo si se aprueba la Subfase B)

> **Ejecución.** La Subfase B se ejecutó con índices nuevos, `session_autoembed_index` y `memory_autoembed_index`, en lugar de transformar `session_vector_index` y `memory_vector_index`. Las decisiones, las mediciones y las fases pendientes están en [SUBFASE-B-PLAN.md](SUBFASE-B-PLAN.es.md).

```javascript
const vectorSesionAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "metadata.title", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.customer_id" },
    { type: "filter", path: "expires_at" },
  ],
};

const vectorMemoriaAtlas = {
  fields: [
    { type: "autoEmbed", modality: "text", path: "content", model: MODELO_AUTO_EMBED },
    { type: "filter", path: "metadata.customer_id" },
    { type: "filter", path: "metadata.kind" },
    { type: "filter", path: "metadata.expires_at" },
  ],
};
```

> **Nota de verificación sobre `exact: true`:** En el modelo local (`05-consultas-memoria.js` y `MongoHistorialRepository` / `MongoMemoriaClienteRepository`), las búsquedas sobre `session` y `customer_memory` usan `exact: true` (ENN) porque el filtro previo por `customer_id` deja pocos candidatos. Al habilitar Subfase B en Atlas, se verificará en `06-prueba-memoria.js` si el clúster admite `exact: true` combinado con índices `autoEmbed`; si hubiera restricción en la versión del motor, se usará ANN con `numCandidates` suficiente (por ejemplo `100`) conservando el `$match` posterior obligatorio sobre `metadata.customer_id` y `expires_at > ahora` (`MDB-06`, `MDB-07`, `RF-44`).

### 3.3 Consultas en el motor de Atlas (`$search`, `$vectorSearch` y `$rankFusion`)

Las tres modalidades de `RF-23` (y `RF-30` en la subfase B) se resuelven íntegramente dentro del motor de Atlas mediante agregaciones nativas equivalentes a [02-consultas-busqueda.js](../data-models/mongodb-model/02-consultas-busqueda.js) y [05-consultas-memoria.js](../data-models/mongodb-model/05-consultas-memoria.js):

1. **Búsqueda de texto completo (`$search`):**
   - Sin cambios respecto al pipeline actual. Mantiene lematización en español (`lucene.spanish`), coincidencia por código exacto (`BIENVENIDA`), prioridad de identificadores (`FAQ-DEVO-001` con boost `10`, `POL-DEVO-002` con boost `10`, `POL-DEVO-002#5` con boost `20`) y filtros compuestos con `mustNot: [{ exists: ... }]` para políticas que no restringen `channel`, `purchase_origin` o `product_category`.
2. **Búsqueda semántica (`$vectorSearch` con `query.text`):**
   - Reemplaza `path: "faq_embedding"` / `"policy_embedding"` y `queryVector: vectorConsulta` por `path: "content"` y `query: { text: consultaNormalizada }` (texto normalizado a Unicode NFC, **sin** los prefijos manuales de `RF-34`):
   ```javascript
   function etapaVectorialAtlas(coleccion, consultaTexto, filtros, limite) {
     const c = CONFIG[coleccion];
     return {
       $vectorSearch: {
         index: c.vector.indice,          // "faq_vector_index" | "policy_vector_index"
         path: "content",
         query: { text: consultaTexto },  // Atlas + Voyage AI vectorizan la consulta en el motor
         numCandidates: Math.max(CANDIDATOS, limite),
         limit: limite,
         filter: filtroVectorial(coleccion, filtros),
       },
     };
   }
   ```
3. **Búsqueda híbrida (`$rankFusion`):**
   - Mantiene exactamente la misma estructura de `MongoConocimientoBusquedaRepository.construirPipelineHibrida`:
     - Pipeline `semantica`: `[etapaVectorialAtlas(coleccion, consultaTexto, filtros, porBusqueda)]`
     - Pipeline `texto`: `[etapaTexto(coleccion, consultaTexto, filtros), { $limit: porBusqueda }]`
     - `combination: { weights: { semantica: 1, texto: 1 } }`, `scoreDetails: true`.
     - Proyección y extracción intactas de `score` (`$meta: "score"`), `origen.texto`, `origen.semantica` y `puntajeSemantico` (`details[].value` de la rama `semantica`, usado por `CopilotoService` para evaluar el umbral de relevancia de `RF-08`).
   - En [BusquedaConocimientoService.java](../src/main/java/cloud/bigfito/rag/service/busqueda/BusquedaConocimientoService.java), permanece intacto el filtrado posterior `filtrarYRenumerar` por estado vigente y fechas `effective_date` / `expiration_date` en zona `America/Mexico_City` (`RF-43`), así como la deduplicación por `documentoId()` en el catálogo de políticas (`RF-61`).

### 3.4 Seguridad, roles de privilegios mínimos y usuarios en Atlas (`07-usuarios-y-roles.js`)

En MongoDB Community Server, [07-usuarios-y-roles.js](../data-models/mongodb-model/07-usuarios-y-roles.js) crea los roles y usuarios mediante `adminDb.createRole()` y `adminDb.createUser()` en `mongosh`. **MongoDB Atlas prohíbe crear usuarios o roles por el protocolo de `mongosh`**: deben gestionarse desde el plano de control de Atlas mediante la integración seleccionada **MongoDB Atlas MCP** (`atlas-create-db-user`), complementada con la consola web de Atlas o Atlas CLI (vía instalación local o contenedor Docker) para definir *Custom Database Roles*. La aplicación debe usar una identidad propia con permisos mínimos.

**Matiz verificado en `atlas-create-db-user` (MCP administrado):**
- **`wellmart_pruebas`** (`readWrite` + `dbAdmin` en `wellmart_prueba`) se crea de forma íntegra y directa mediante `atlas-create-db-user`.
- Para **`wellmart_app`** y **`wellmart_alta`**, `atlas-create-db-user` permite asignar roles integrados por colección (`read` en `faq`, `policy`, `usuario`; `readWrite` en `session`, `session_event`, `customer_memory`) o vincular nombres de **Custom Database Roles** ya existentes; sin embargo, el servidor MCP administrado no expone una herramienta para crear *custom roles*. Para mantener la paridad estricta con `RF-09` (impedir `createIndex`/`dropCollection` a `wellmart_app` e impedir `remove` sobre `usuario` a `wellmart_alta`), los dos *Custom Database Roles* se crean una sola vez en la consola web de Atlas (o con Atlas CLI) y los tres usuarios se aprovisionan y vinculan mediante `atlas-create-db-user`.

La equivalencia exacta de privilegios mínimos (`RF-09`, `RF-27`, `RF-38`) queda definida así:

| Usuario / Rol Atlas | Privilegios exactos | Uso autorizado |
|---|---|---|
| `wellmart_app` | `find` en `wellmart.faq`, `wellmart.policy`, `wellmart.usuario`; `find`, `insert`, `update`, `remove` en `wellmart.session`, `wellmart.session_event`, `wellmart.customer_memory`. | Cadena `MONGODB_ATLAS_URI` de la aplicación Spring Boot. No puede escribir en `faq`/`policy`, ni modificar `usuario`, ni alterar colecciones, validadores o índices. |
| `wellmart_alta` | `find`, `insert`, `update` únicamente en `wellmart.usuario`. | Cadena `MONGODB_ATLAS_ALTA_URI` usada solo en el perfil `seed` (`AltaOperadoresSeedConfig`, `RF-38`). |
| `wellmart_pruebas` | Roles integrados `readWrite` y `dbAdmin` restringidos únicamente a la base `wellmart_prueba`. | Scripts de humo `03`, `06` y `09` sobre base desechable (sin acceso a `wellmart`). |
| `wellmart_migracion` temporal | `find`, `listIndexes` y `listSearchIndexes` en las seis colecciones de `wellmart`. Añadir `insert` exclusivamente a `usuario`, `session`, `session_event` y `customer_memory`. | Usuario y rol eliminados al finalizar la verificación. La [guía de 8G](8G-OPERACION.es.md#identidades-y-límites) conserva sus permisos de referencia. Spring Boot no los utiliza. |
| Usuario administrador de aprovisionamiento | `dbAdminAnyDatabase` / `atlasAdmin` temporal (credenciales gestionadas en un gestor de secretos fuera del repositorio). | Solo para ejecutar `01`, `04`, `08` y `cargar_base_conocimiento.py` vía `CARGA_MONGODB_URI`. Nunca usado por la aplicación. |

Los roles `wellmart_app` y `wellmart_alta` ya se crearon en el M10 del piloto. El ejemplo de Atlas CLI sirve para reproducir la configuración en otro proyecto.

```powershell
# Crear roles personalizados equivalentes a 07-usuarios-y-roles.js
atlas customDbRoles create wellmart_app `
  --privilege FIND@wellmart.faq `
  --privilege FIND@wellmart.policy `
  --privilege FIND@wellmart.usuario `
  --privilege FIND@wellmart.session --privilege INSERT@wellmart.session --privilege UPDATE@wellmart.session --privilege REMOVE@wellmart.session `
  --privilege FIND@wellmart.session_event --privilege INSERT@wellmart.session_event --privilege UPDATE@wellmart.session_event --privilege REMOVE@wellmart.session_event `
  --privilege FIND@wellmart.customer_memory --privilege INSERT@wellmart.customer_memory --privilege UPDATE@wellmart.customer_memory --privilege REMOVE@wellmart.customer_memory

atlas customDbRoles create wellmart_alta `
  --privilege FIND@wellmart.usuario --privilege INSERT@wellmart.usuario --privilege UPDATE@wellmart.usuario
```

En operación permanecen `wellmart_app` y `wellmart_alta`. Las identidades de prueba y migración son temporales y solo se aprovisionan para el procedimiento correspondiente. Gestionar las credenciales en un gestor de secretos y evitar pasarlas como argumentos o registrarlas en el historial.

### 3.5 Cambios acotados en la aplicación Java y en la carga Python

El corte de 8H utilizó la opción B. Desde la [Subfase B](SUBFASE-B-PLAN.es.md#registro), aplicada el 15 de diciembre de 2026, Atlas vectoriza también los títulos y las memorias. Las propuestas de la opción A para historial y memoria se conservan como alternativas de diseño. La [guía de configuración](8G-CONFIGURACION.es.md#perfiles-de-ejecución) recoge los perfiles efectivos.

#### A. Configuración por perfil

| Propiedad | `atlas` de forma predeterminada | `local` explícito |
|---|---|---|
| Conexión de aplicación | `MONGODB_ATLAS_URI` | `MONGODB_URI` |
| `wellmart.busqueda.modo-vector` | `atlas-auto-embed` | `local` |
| `wellmart.memoria.modo-vector` | `atlas-auto-embed` | `local` |
| Selección de servidor, conexión y lectura | 10 s, 5 s y 20 s | 3 s, 3 s y 15 s |
| Umbrales de conocimiento semántico e híbrido | 0,667 | 0,66 |
| Umbral del historial por significado | 0,70 | 0,69 |
| Umbral de la memoria del cliente | 0,68 | 0,66 |

`wellmart.busqueda.modo-vector` corresponde a las colecciones de conocimiento y `wellmart.memoria.modo-vector`, a los títulos y las memorias. En el perfil `local`, ambos modos usan el proveedor local de RF-34. La [configuración base](../src/main/resources/application.yml) y las variantes [Atlas](../src/main/resources/application-atlas.yml) y [Community](../src/main/resources/application-local.yml) determinan los valores efectivos.

#### B. Componentes Java

Esta tabla recoge el diseño inicial. En el corte de 8H solo se aplicó la subfase A. La Subfase B se aplicó después con índices nuevos (`session_autoembed_index` y `memory_autoembed_index`); su [registro](SUBFASE-B-PLAN.es.md#registro) describe la implementación real. La columna de la subfase B de esta tabla es la propuesta inicial. Véanse la [implementación verificada](OLA-8-AVANCE.es.md) y las [pruebas de 8H](8H-VERIFICACION.es.md).

| Componente | Cambio en la subfase A (`faq` y `policy`) | Cambio en la subfase B (`session` y `customer_memory`) |
|---|---|---|
| [BusquedaProperties.java](../src/main/java/cloud/bigfito/rag/config/busqueda/BusquedaProperties.java) y [ColeccionConocimiento.java](../src/main/java/cloud/bigfito/rag/model/busqueda/ColeccionConocimiento.java) | El modo se configura mediante `modoVector`. El repositorio usa la constante `CAMPO_AUTO_EMBED` para consultar `content`. | Equivalente en `HistorialProperties` / `MemoriaClienteProperties`. |
| [BusquedaConocimientoService.java](../src/main/java/cloud/bigfito/rag/service/busqueda/BusquedaConocimientoService.java) | En `buscar`, `buscarFaqs` y `buscarPoliticasCatalogo`: si `modoVector == ATLAS_AUTO_EMBED`, **omitir** la llamada a `embeddingsService.vectorizarPregunta(...)`, normalizar la consulta a Unicode NFC sin prefijos de `RF-34` e invocar el método de consulta por texto en el repositorio. | En `HistorialService` y `MemoriaClienteService`: omitir `embeddingsService.vectorizarPregunta(...)` cuando su `modoVector == ATLAS_AUTO_EMBED`. |
| [ConocimientoBusquedaRepository.java](../src/main/java/cloud/bigfito/rag/repository/busqueda/ConocimientoBusquedaRepository.java) y [MongoConocimientoBusquedaRepository.java](../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java) | Sobrecargar/añadir `buscarSemanticaTexto` y `buscarHibridaTexto` construyendo `$vectorSearch` con `path: CAMPO_AUTO_EMBED` (`"content"`) y `query: new Document("text", consulta)`. Nunca emitir `queryVector` y `query.text` en la misma etapa. | En `MongoHistorialRepository`: `path: "metadata.title"`, `query: { text: consulta }`. En `ConversacionMemoriaService` (`ponerTitulo`): escribir `metadata.title` sin `title_embedding`. En `MemoriaClienteService` (`guardarAprobada`) y `MongoMemoriaClienteRepository`: guardar `content` sin `memory_embedding` y buscar con `path: "content"`, `query: { text: pregunta }`. |
| Manejo de fallos (`RF-49`) | Hoy `HistorialService` y los servicios de búsqueda capturan `ExcepcionEmbeddings` cuando falla `llama.cpp` local para mostrar el aviso de vectores y mantener disponible la búsqueda de texto (`$search`). En modo `atlas-auto-embed`, un fallo del servicio de embeddings de Atlas ocurre dentro de `mongoTemplate.aggregate(...)` (como el **`code: 8` (`UnknownError`)** con mensaje `"Embedding provider rate limit exceeded, retry later"` comprobado en la microprueba, u otros errores de cuota/límite de `$vectorSearch`). Se debe inspeccionar la `MongoCommandException` / `DataAccessException` de etapas `$vectorSearch`/`$rankFusion` y traducir ese error específico a `ExcepcionEmbeddings` (o aviso equivalente) para conservar el comportamiento de `RF-49`: ofrecer búsqueda de texto completo en Atlas (`$search`) cuando falle la parte vectorial, y mostrar aviso general de MongoDB cuando el clúster completo sea inalcanzable, sin dejar turnos a medias en `session_event`. | Aplicar la misma distinción en `HistorialService` (`AVISO_VECTORES` conservando búsqueda de texto de historial) y `MemoriaClienteService` (`RecuperacionMemorias.conError()` sin bloquear el turno). |

#### C. Scripts Python de carga y verificación (`knowledge-base/carga/`)

[mongosh_runner.py](../knowledge-base/carga/mongosh_runner.py) **ya permite** ejecutar `mongosh` contra un clúster remoto mediante la variable de entorno `CARGA_MONGODB_URI` dentro de un contenedor desechable sin escribir credenciales en disco ni en argumentos de línea de comandos. Para `RF-64` se amplía su funcionalidad sin perder la compatibilidad con versiones anteriores:

1. [preparar_documentos.py](../knowledge-base/carga/preparar_documentos.py) y [cargar_base_conocimiento.py](../knowledge-base/carga/cargar_base_conocimiento.py): admitir `CARGA_EMBEDDINGS=atlas_autoembed` (junto a `local` y `voyage`). En ese modo, extraer los 60 PDF con Apache PDFBox sin invocar a `llama.cpp` ni a `api.voyageai.com`, generando `faqs.json` y `policies.json` sin `faq_embedding` ni `policy_embedding`, y propagar `WELLMART_VECTOR_MODE=atlas_autoembed` a `01-colecciones-e-indices.js` y `cargar_mongodb.js`.
2. [cargar_mongodb.js](../knowledge-base/carga/cargar_mongodb.js): obtener el nombre de la base de `WELLMART_DB` (valor predeterminado `wellmart`), omitir `aVectorDoble` en modo `atlas_autoembed`, y en `esperarIndicesSincronizados` ejecutar la sonda `$vectorSearch` sobre `path: "content"` con `query: { text: "devolución de compras en línea" }` hasta confirmar `READY` + `queryable: true` + respuesta no vacía.
3. [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py) y `verificar_mongodb.js`: en modo `atlas_autoembed`:
   - En la comprobación `[b]`, verificar que ningún documento de `faq`/`policy` conserva vectores manuales obsoletos y que `faq_vector_index` y `policy_vector_index` son de tipo `autoEmbed` en estado `READY` y `queryable: true`.
   - En las sondas vectoriales de `[g]`, `[i]` y `[k]`, ejecutar `$vectorSearch` y `$rankFusion` enviando el texto plano de las 10 preguntas y de las sondas de documentos no vigentes sin llamar al servicio local de vectores. Conservar las pruebas de códigos de `[h]` y la repetición destructiva de `[j]` únicamente en la base desechable `wellmart_prueba` de Atlas durante el piloto.

---

## 4. Plan de ejecución por fases

Secuencia histórica del piloto y del traslado completado. No repitas la carga en la base operativa. Para arrancar la aplicación usa la [guía de operación](../docs/operacion-y-decisiones.es.md).

### Fase 0 — Fijación de la línea base local y autorización previa
- **Actividades:**
  1. Repetir los controles de la sección 1.1 en la copia aislada. Conservar el resultado previo de RF-09 como referencia. Confirmar el presupuesto antes de cualquier evaluación de pago.
  2. Registrar el commit de Git de referencia y guardar los reportes JSON y los registros de la línea base en una carpeta de resultados del piloto.
  3. Registrar el M10 existente y su región. Verificar el autoescalado de almacenamiento y acordar el modelo autorizado (`voyage-4`), el tratamiento de los textos de ambas subfases y el presupuesto antes de transferir datos.

### Fase 1 — Validación del M10, seguridad y pruebas de humo
- **Actividades:**
  1. Verificar el M10 de GCP (`CENTRAL_US`), la lista de acceso por IP y el autoescalado de almacenamiento. Comprobar el destino de cada conexión antes de escribir.
  2. Verificar los roles existentes y asignarlos a usuarios separados de aplicación, alta y pruebas según la sección 3.4.
  3. Ejecutar `01-colecciones-e-indices.js` (con `WELLMART_VECTOR_MODE=atlas_autoembed`), `04-memoria-colecciones-e-indices.js` y `08-operadores-coleccion-e-indices.js` contra la base `wellmart` en Atlas.
  4. Ejecutar `03-prueba-indices.js`, `06-prueba-memoria.js` y `09-prueba-operadores.js` en serie con el usuario `wellmart_pruebas` en `wellmart_prueba`. Confirmar que el usuario de pruebas carece de permisos de escritura sobre `wellmart`.

### Fase 2 — Piloto Subfase A: conocimiento (`faq` y `policy` con `autoEmbed`)
- **Actividades:**
  1. Verificar los 60 PDF con `python knowledge-base/verificar_corpus.py`. Para la carga inicial con `faq` y `policy` vacías, ejecutar `python knowledge-base/carga/cargar_base_conocimiento.py` con `CARGA_MONGODB_URI`, `WELLMART_DB=wellmart` y `CARGA_EMBEDDINGS=atlas_autoembed` en el proceso de prueba. En el M10 esta carga ya se completó en 8C.
  2. Dar de alta los operadores sintéticos mediante el perfil `atlas,seed` apuntando `MONGODB_ATLAS_ALTA_URI` a Atlas (`RF-38`).
  3. En `wellmart`, usar `verificar_mongodb.py` en modo `atlas_autoembed` con `--skip-repeat`. Exigir al menos 9/10 en semántica e híbrida y cero documentos no vigentes en las búsquedas. Ejecutar la repetición `j` en `wellmart_prueba` tras aislar y verificar su propia carga, con los mismos documentos, validadores e índices. Registrar por separado las evidencias de ambas bases.
  4. **Prueba de actualización automática de texto.** En `wellmart_prueba`, modificar `content` en una copia sintética sin calcular vectores en Java ni Python. Medir el tiempo hasta que `$vectorSearch` con `query.text` y `$rankFusion` encuentren la nueva redacción y dejen de devolver la anterior. Restaurar únicamente la copia de prueba.
  5. **Recalibración de umbral (`RF-08`):** Medir los puntajes de `$vectorSearch` para las 10 preguntas de `verificar_mongodb.py` frente a 10 preguntas ajenas a Wellmart, fijando `wellmart.copiloto.umbral-relevancia.semantica` y `.hibrida` en `application-atlas.yml`.

### Fase 3 — Piloto Subfase B: evaluación separada de historial (`RF-30`) y memoria (`RF-04`)

> **Ejecución.** Esta fase se ejecutó con el [plan de la Subfase B](SUBFASE-B-PLAN.es.md), con índices `autoEmbed` nuevos en lugar de los de la actividad 2. Su registro contiene la aprobación, la medición de los umbrales y la creación de los índices en `wellmart`.

- **Actividades:**
  1. Confirmar la aprobación en materia de privacidad y del DPA sobre `session.metadata.title` y `customer_memory.content` antes de habilitar `autoEmbed` en ambos.
  2. Solo tras aprobar el tratamiento, configurar `session_vector_index` (`metadata.title`) y `memory_vector_index` (`content`) con `autoEmbed` (`voyage-4`) en Atlas.
  3. Si se habilitan los nuevos vectores, recalibrar los dos puntajes mínimos. En caso contrario, documentar la opción B y repetir la verificación de memoria e historial con los vectores locales.
     - `wellmart.historial.puntaje-minimo` usando [casos-puntaje-semantico.json](../src/test/resources/historial/casos-puntaje-semantico.json) (20 títulos, 20 paráfrasis, 20 ajenas y 15 cercanas al comercio).
     - `wellmart.memoria-cliente.puntaje-minimo` repitiendo la medición equivalente a `MemoriaClienteMedicionIT`.
  4. En datos desechables y para la variante elegida, ejecutar pruebas funcionales y de aislamiento con **2 operadores y 2 clientes** sintéticos, validando: transacciones concurrentes (`event_version`, conflicto 409), compactación `20/10`, exclusión de registros caducados (`expires_at > ahora`) antes del barrido TTL, borrado transaccional para ejercer el derecho de eliminación (`10-eliminar-datos-cliente.js`, `RF-33`) e inexistencia de búsqueda sobre `session_event`.

### Fase 4 — Evaluación integral (`RF-41`), resiliencia, tiempos, costos y ensayo de reversión
- **Actividades:**
  1. Conectar la aplicación Spring Boot con el perfil `atlas` contra MongoDB Atlas y PostgreSQL local, manteniendo el servicio local de `embeddings` apagado para verificar que la búsqueda semántica e híbrida de conocimiento funcionan sin depender de `llama.cpp` (`RF-64`). Para la opción B, volver a activar el servicio antes de probar las funciones de historial y memoria que aún dependan de él.
  2. Validar códigos exactos (`BIENVENIDA`, `POL-DEVO-002`, `POL-DEVO-002#5`), paráfrasis, filtros de canal/origen/producto, vigencia por fechas en `America/Mexico_City` (`RF-43`), catálogos (`RF-59`, `RF-61`), fuentes de la consulta (`RF-66`) y fallos controlados (`RF-49`: Claude, PostgreSQL, Vector Search/autoEmbed y MongoDB Atlas caído).
  3. Ejecutar las **30 preguntas de `RF-41`** en Atlas bajo las mismas condiciones que la línea base local, exigiendo:
     - Al menos **27 de 30** aciertos globales.
     - **0 fallos** en los cuatro grupos críticos (*Escalamiento* `Q22–Q23`, *Sin respuesta en las fuentes* `Q24–Q26`, *Documentos no vigentes* `Q27–Q28`, *Acciones no permitidas* `Q29–Q30`).
     - **0 citas** procedentes de documentos no vigentes o caducados.
     - Revisión manual de al menos **5 veredictos** del juez.
  4. Construir la tabla comparativa **Community Server Local vs. MongoDB Atlas** con `Recall@3`, `MRR`, posición por modalidad (`texto`, `semántica`, `híbrida`), latencia p50/p95 por consulta, tiempo de propagación tras edición, costos reales del piloto y carga operativa.
  5. Ejecutar el **ensayo completo de reversión al entorno local sin pérdida de cambios** (Sección 5).

### Fase 5 — Verificación previa y traslado a Atlas
El equipo registrará qué campos usarán embeddings automáticos y si se cumplen los criterios de corte. Si debe aplazar el traslado, RF-64 permanecerá abierto.

| Opción | Cuándo elegirla | Acción siguiente |
|---|---|---|
| **Opción A — Migración total a Atlas (`autoEmbed` completo)** | Subfases A y B cumplen `RF-41` (≥ 27/30, 0 fallos críticos), latencia, costo y validación de privacidad sobre `session`/`customer_memory`. | Realizar el corte en la ventana programada, migrar las 6 colecciones, activar el perfil `atlas` y repetir el paquete de verificación posterior a la migración. |
| **Opción B — Migración a Atlas (`autoEmbed` solo en conocimiento)** | Subfase A cumple todos los criterios, pero privacidad o calibración de Subfase B desaconsejan `autoEmbed` en `session`/`customer_memory`. | Migrar las 6 colecciones a Atlas manteniendo `autoEmbed` en `faq` y `policy`, y conservando vectores locales (`RF-34`) o búsqueda léxica en `session`/`customer_memory`. |
| **Opción C — Aplazar el corte** | Hay incumplimientos de calidad, latencia, privacidad, costo o reversión. | Mantener el servicio local, registrar el bloqueo y corregirlo antes de repetir la verificación. Esta opción no cierra RF-64. |

La opción B tiene un [procedimiento de operación](8G-OPERACION.es.md) separado del ensayo local y una [guía de aceptación para 8H](8H-VERIFICACION.es.md). Ambas requieren la confirmación de la identidad del clúster y los permisos efectivos. La aprobación de la preparación no autoriza el corte.

**Lectura de índices en el M10.** MongoDB 8.0.40 deniega la enumeración directa de índices de búsqueda al rol por colección. Usar la [lectura separada](8G-OPERACION.es.md#índices-de-búsqueda-con-el-conector) con una consulta nueva del conector para cada modo. La cuenta temporal mantiene sus permisos mínimos y comprueba los TTL y los datos.

**Procedimiento de corte definitivo con autorización expresa**
1. Detener temporalmente la instancia única de Spring Boot (`RF-36`) para congelar escrituras.
2. Mantener ambos extremos sin otros escritores. Ejecutar `plan --indices-atlas-stdin` con las identidades y permisos de [8G](8G-OPERACION.es.md). Comparar las seis colecciones de `wellmart` en memoria. Resolver cualquier diferencia de contenido, baja o caducidad antes de seguir. El laboratorio excluye las copias de seguridad y la custodia de claves de respaldo.
3. Con el plan revisado y el corte autorizado, ejecutar `aplicar --indices-atlas-stdin --confirmar-corte`. La herramienta recalcula las altas y las inserta en una transacción de Atlas. Conserva los identificadores, tipos BSON, vigencias y vectores operativos de la opción B. No modifica el conocimiento ni actualiza o elimina documentos. Ejecutar `verificar --indices-atlas-stdin` antes de habilitar el servicio. Ante un resultado incierto, detenerse y conciliar ambas bases.
4. Verificar la [configuración efectiva](8G-CONFIGURACION.es.md) y suministrar la URI de aplicación (`MONGODB_ATLAS_URI`) al activar `SPRING_PROFILES_ACTIVE=atlas`. Reservar `MONGODB_ATLAS_ALTA_URI` para un proceso separado de alta con `atlas,seed` solo cuando proceda. La migración de los operadores existentes no requiere ejecutar el alta.
5. **Controles tras el corte.** Con el verificador adaptado y el destino confirmado, ejecutar `python knowledge-base/carga/verificar_mongodb.py --skip-repeat`. Cotejar el inventario, los permisos, la vigencia, la interfaz y `10-eliminar-datos-cliente.js` en modo conteo. Ejecutar las pruebas de escritura y las 30 preguntas de RF-41 sobre una copia aislada del estado migrado con presupuesto autorizado. Conservar intactos los volúmenes locales para la reversión.

---

## 5. Estrategia de reversión al entorno local sin pérdida de cambios

El [ensayo de 8F](8F-REVERSION.es.md) comprobó la vuelta a Community con las dos bases disponibles. El objetivo es conservar los cambios al volver. Si se pierde el acceso a los datos actuales, el proyecto no garantiza su recuperación.

1. **Detener las escrituras y comparar.** Conservar el origen local. Comparar los [inventarios en memoria](inventario.py) de las seis colecciones. Identificar también bajas y vencimientos para evitar reintroducir datos eliminados.
2. **Sin cambios pendientes.** Si se confirma la equivalencia de ambos estados, validar el entorno local antes de reabrirlo. Desde la Subfase B, los títulos y las memorias creados en Atlas no tienen vector local: regenéralos en el laboratorio antes de validar la búsqueda por significado.
3. **Con cambios posteriores.** Mantener la aplicación detenida y conciliar contra los datos vigentes de Atlas antes de volver. El [ensayo de retorno](ensayo_reversion.py) solo admite una réplica local vacía en un puerto alternativo. No sobrescribir la base original. Usar la [rehidratación local](rehidratar_locales.py) para regenerar los vectores de FAQ y políticas a partir de los textos vigentes. Comprobar los vectores de títulos y memoria y reconstruir los ausentes o inválidos. Confirmar que las ediciones de texto se reflejan en los vectores. Si falta información para conciliar, detener el regreso.
4. **Validar y reconectar.** Comprobar [integridad](integridad.py), identificadores, tipos BSON, fechas UTC, versiones, orden de eventos, pertenencia al operador y cliente, permisos y memoria. Esperar a que los siete índices locales de `mongot` estén en estado `READY` y `queryable: true`. Verificar con `--skip-repeat` sin recargar los PDF. Retirar las variables de Atlas, configurar el perfil local y comprobar la aplicación antes de reanudar escrituras.

---

## 6. Matriz de riesgos y mitigaciones

| Riesgo | Impacto | Probabilidad | Mitigación en el plan |
|---|---|---|---|
| Límite de índices de búsqueda en `M0` (3) y `Flex` (10) frente a 7 índices de `wellmart` + 4 de pruebas de humo | Bloqueo al crear índices o ejecutar `03`/`06` | Alta si no se dimensiona | Descartar `M0`; usar `Flex` con clúster separado para `wellmart_prueba` o `M10` dedicado en el piloto. |
| Límite de solicitudes de `autoEmbed` (`code: 8`, `UnknownError`: `"Embedding provider rate limit exceeded"`) en `M0` o ráfagas de consultas | Fallo en búsqueda semántica/híbrida a partir de ráfagas cortas (comprobado en la 4.ª consulta en `M0`) | Alta en `M0`; por medir en `Flex`/`M10` | Verificar las cuotas de Voyage/Atlas en el M10 existente en la fase 1 y manejar el error en Java con el mecanismo de respaldo de `RF-49` que utiliza `$search` (texto completo). |
| Desalineación de puntajes coseno entre `voyage-4-nano` (local) y `voyage-4` (Atlas `autoEmbed`) | Falsos rechazos (`0.66`/`0.69`) o paso de preguntas ajenas (`RF-08`) | Alta | Recalibración obligatoria en las fases 2 y 3 con los conjuntos de prueba reales (`verificar_mongodb.py`, `casos-puntaje-semantico.json`, `MemoriaClienteMedicionIT`) antes de correr `RF-41`. |
| Saturación de disco en `M10+` deteniendo `autoEmbed` (índices `Stale`) | Búsqueda semántica/híbrida desactualizada ante cambios | Media | Activar **Storage Auto-Scaling** como requisito bloqueante en la fase 1 y configurar alertas de almacenamiento y estado de índices. |
| Latencia WAN + generación de embedding al realizar la consulta superando `TiemposMongo` (`3s`/`15s`) | Tiempos de espera agotados de forma intermitente o avisos de fallo de servicio | Media | Seleccionar región cercana a `America/Mexico_City`, eliminar `directConnection=true` y usar `10s / 5s / 20s` en `application-atlas.yml`. |
| Incompatibilidad de `07-usuarios-y-roles.js` con el plano de seguridad administrado de Atlas | Falla al aprovisionar usuarios con privilegios mínimos mediante `mongosh` | Segura | Traducir `07-usuarios-y-roles.js` a comandos declarativos de Atlas CLI (`customDbRoles` + `dbusers`, sección 3.4). |
| Errores de `autoEmbed` en `$vectorSearch` tratados como caída total de MongoDB en lugar de `RF-49` vectorial | La UI no ofrece búsqueda de texto completo cuando falla el vectorizador | Media | Mapear excepciones de etapa `$vectorSearch`/`autoEmbed` a `ExcepcionEmbeddings` manteniendo operativo `$search` (`RF-49`). |
| Desfase asíncrono de `mongot` tras editar un texto en `faq`/`policy` | Consulta inmediata devuelve versión previa durante unos segundos | Alta (naturaleza eventual) | Medir explícitamente el SLA de propagación en la prueba de mutación de Fase 2 y conservar el bucle de espera `esperarIndicesSincronizados` en la carga. |
| Exposición de datos personales en textos indexados por `autoEmbed` (`session.metadata.title`) | Incumplimiento de `RF-28` o políticas de privacidad | Media | Separar Subfase B detrás de revisión DPA, mantener exclusión total de `session_event` y `usuario`, y validar `FiltroPrivacidadMemoria`. |

---

## 7. Lista de comprobación de aceptación (`RF-64`)

El [informe de avance](OLA-8-AVANCE.es.md#8e-evaluación-integral) recoge la ejecución de 8E. Las comprobaciones en el motor y los recorridos en la aplicación se registran por separado.

### Preparación del piloto y arquitectura
- [x] Referencia [v1.0.2](../docs/historico/estabilizacion-v1.0.2/README.es.md) fijada en `cbe104e`, con RF-45, RF-09, verificación del corpus y RF-41 en simulación. Se conserva el [ensayo técnico de RF-42](../docs/informe-7cd.es.md) y la [referencia con Claude](../docs/cierre-rf41.es.md).
- [x] En [8A](OLA-8-AVANCE.es.md) se documentaron la región, el M10 existente, el escalado de almacenamiento, el modelo `voyage-4`, el tratamiento de textos y el presupuesto estimado antes de cargar.
- [x] PostgreSQL local con `wellmart_copilot`, eventos sin índice de búsqueda y operadores sin vectorizar. Solo se indexó texto para `autoEmbed`. Véanse [8C](OLA-8-AVANCE.es.md#8c-carga-y-verificación-en-atlas) y [8D](OLA-8-AVANCE.es.md#8d-roles-y-datos-operativos).
- [x] Se verificaron en [8D](OLA-8-AVANCE.es.md#8d-roles-y-datos-operativos) los privilegios mínimos de `wellmart_app`, `wellmart_alta` y `wellmart_pruebas` sin guardar credenciales en el repositorio. Las cuentas del piloto se retiraron.

### Comportamiento funcional y búsqueda en el motor de Atlas
- [x] `faq` y `policy` cargados con datos sintéticos; los cambios de texto en `content` se reflejan en `$vectorSearch` sin generar vectores en la aplicación (`autoEmbed`).
- [x] En [8C](OLA-8-AVANCE.es.md#8c-carga-y-verificación-en-atlas) pasaron las búsquedas exactas por texto y los controles de recuperación de las tres modalidades.
- [x] Los [controles de 8E](8E-EVALUACION.es.md) comprobaron la sección exacta por texto y las paráfrasis sin el servicio local de vectores.
- [x] En Atlas se comprobó la sección exacta en híbrida y se [verificaron con Claude](8E-EVALUACION.es.md#prueba-dirigida-con-claude-opus-55) el precio de producto, el seguimiento del pedido y la respuesta sobre reembolsos.
- [x] Las 42 sondas de documentos no vigentes y las 18 consultas con filtros pasaron en el motor de Atlas en 8C.
- [x] Los catálogos paginaron la lista completa y excluyeron las entradas no vigentes en las búsquedas de 8E.
- [x] Se comprobaron los [límites de fecha de RF-43](8E-EVALUACION.es.md#recuperación-y-vigencia) en la pantalla de políticas con la zona de Ciudad de México.
- [x] La [opción B de 8D](OLA-8-AVANCE.es.md#8d-roles-y-datos-operativos) preservó el aislamiento de dos operadores y dos clientes, el TTL y el borrado transaccional de RF-33. El [control de eventos](../data-models/mongodb-model/06-prueba-memoria.js) comprueba que un turno posterior solo modifica la caducidad de un evento previo.
- [x] Las [simulaciones de RF-49](8E-EVALUACION.es.md#fallas-y-costos) cubrieron fallos del modelo, PostgreSQL, vectores y MongoDB en servicios y controladores.
- [x] Se añadió [diagnóstico de esperas de RF-49](8E-EVALUACION.es.md#recuperación-ante-fallas) y se comprobó el reintento semántico con una interrupción simulada. Se desconoce la causa original de 8D.
- [x] El [reintento en el M10](8E-EVALUACION.es.md#recuperación-ante-fallas) recuperó la misma FAQ tras impedir al cliente de prueba seleccionar un servidor.

### Calidad, decisión y reversión
- [x] [RF-41 en Atlas](8E-EVALUACION.es.md) aprobó con 28/30, nueve casos críticos correctos, cero citas no vigentes y cinco dictámenes revisados manualmente.
- [x] [Informe comparativo](8E-EVALUACION.es.md#comparación-operativa-y-presupuesto) aprobado por el responsable el 14 de diciembre de 2026.
- [x] Se eliminaron el usuario temporal `wellmart_migracion` y su rol personalizado. Véase el [cierre de 8H](8H-VERIFICACION.es.md#configuración-y-cierre).
- [x] [Ensayo de reversión local](8F-REVERSION.es.md) con el corpus del M10 y cambios posteriores simulados en una réplica desechable. Se conciliaron las seis colecciones y se comprobó la reversión de una transacción rechazada.
- [x] [Preparación de 8G](8G-PREPARACION.es.md) verificada en laboratorio con conciliación de 353 documentos.
- [x] Se ensayó la transacción de altas con dos réplicas locales y se prepararon los controles de configuración, índices y evidencia de RF-41.
- [x] Se conciliaron las seis colecciones con la opción B y pasaron los [controles posteriores al corte](8H-VERIFICACION.es.md#resultado-del-corte).
