# Wellmart ROC · Compass Web para la demostración 7D

**Español (México)** · [English (US)](compass-7d.en.md)

**Solo lectura en la copia sintética de `wellmart`.** Estas vistas acompañan el [guion de la demostración](guion-demo.md). El [ensayo de 7B](../docs/cierre-7b.md) consultó la base directamente. El [ensayo técnico de 7D](../docs/informe-7cd.md) verificó C01 a C08 en Compass Web. Las consultas están escritas para el laboratorio local. Para el M10 usa la [variante para Atlas](#variante-para-mongodb-atlas).

## Preparación privada

1. Confirma la copia aislada, el cliente sintético **1** y los conteos iniciales indicados en el guion. Si hay datos previos o actividad concurrente de ese cliente, omite las vistas de persistencia.
2. Abre Compass Web en el puerto de la copia (de forma predeterminada, `http://127.0.0.1:8080`). Conecta sin compartir pantalla. La conexión puede contener credenciales y el perfil puede tener permisos administrativos.
3. En **Aggregations**, elige la colección del encabezado y carga el arreglo completo en modo texto. Desactiva la vista previa de etapas si está disponible. Ejecuta en privado y revisa el resultado **final**. Las etapas intermedias y la vista de documentos pueden contener datos completos.
4. Proyecta únicamente la parte pertinente del resultado final. Oculta conexión, historial, editor, pestañas, identificadores de sesión y datos del operador. Si no puedes aislar la salida, vuelve a la aplicación. Al terminar, deja de compartir, cierra la conexión y descarta los borradores.

| Momento | Vistas | Qué explicar |
|---|---|---|
| Antes de proyectar | C01 | Los índices de búsqueda están disponibles si figuran listos y consultables. |
| Bloque 3 | C02 y C03 | Una pregunta frecuente ocupa un documento y una política se divide en secciones. |
| Bloque 4b | C07 | La secuencia del pedido queda registrada en la conversación. |
| Bloque 4d | C08 y C07 otra vez | La preferencia aprobada y el resumen son documentos distintos. El nuevo hilo puede citar memoria. |
| Bloque 6 | C04 a C06, opcionales | Texto, significado y fusión. Para el recorrido oral usa los totales de **FAQs**. |

## Índices y conocimiento

La colección `usuario` contiene las cuentas de operadores. Señala solo el nombre de la colección y mantén ocultos los documentos.

Cada idioma tiene 87 FAQ y 227 secciones de 55 políticas. En `faq` y `policy`, `metadata.locale` distingue `es` de `en`. El `_id` inglés añade `@en`, como en `FAQ-DEVO-007@en` y `POL-ENVI-004#1@en`. La búsqueda léxica usa `lucene.spanish` y `lucene.english` según el idioma. Las vistas filtran `es`. Para comparar en C02 y C03 cambia el filtro a `en` y añade `@en` solo al `_id` de C02. C03 conserva el mismo `metadata.policy_id`.

### C01 · faq

Ejecuta en `faq` y repite en `policy`, `session` y `customer_memory`. El [modelo de conocimiento](../data-models/mongodb-model/01-colecciones-e-indices.js) y el [de memoria](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) definen estos siete índices de búsqueda. Los índices ordinarios, como `evento_orden` de `session_event`, se revisan aparte en **Indexes**.

```json
[
  { "$listSearchIndexes": {} },
  { "$project": { "_id": 0, "name": 1, "status": 1, "queryable": 1 } },
  { "$sort": { "name": 1 } }
]
```

| Colección | Texto | Vector |
|---|---|---|
| `faq` | `faq_text_index` | `faq_vector_index` |
| `policy` | `policy_text_index` | `policy_vector_index` |
| `session` | `session_text_index` | `session_vector_index` |
| `customer_memory` | — | `memory_vector_index` |

Espera `status = READY` y `queryable = true`. En la edición Community, la pestaña de búsqueda puede resultar inaccesible. Si tampoco admite C01, usa el resultado de la comprobación privada de índices del guion. No modifiques los índices.

### C02 · faq

La FAQ sintética de devoluciones parciales debe mostrar una pregunta, estado `activo` y 1024 dimensiones. La consulta solo calcula el tamaño del arreglo.

```json
[
  { "$match": { "_id": "FAQ-DEVO-007", "metadata.status": "activo", "metadata.locale": "es" } },
  { "$project": {
    "_id": 0, "faq": "$metadata.faq_id", "pregunta": "$metadata.question",
    "estado": "$metadata.status", "dimensiones": { "$size": "$faq_embedding" }
  } }
]
```

### C03 · policy

Distingue retraso (§1) y extravío confirmado (§2) en [POL-ENVI-004](../knowledge-base/fuentes/policies/pol-envi-004.txt). Se esperan dos filas en orden de sección. El estado de una política activa se escribe `active`.

```json
[
  { "$match": {
    "metadata.policy_id": "POL-ENVI-004", "metadata.status": "active", "metadata.locale": "es",
    "metadata.section_number": { "$in": [1, 2] }
  } },
  { "$sort": { "metadata.section_number": 1 } },
  { "$project": {
    "_id": 0, "politica": "$metadata.policy_id", "seccion": "$metadata.section_number",
    "titulo": "$metadata.section_title", "estado": "$metadata.status",
    "dimensiones": { "$size": "$policy_embedding" }
  } }
]
```

## Comparar las búsquedas

Las tres consultas usan `me arrepentí` y muestran hasta cinco filas. Son ejemplos de [las etapas de búsqueda](../data-models/mongodb-model/02-consultas-busqueda.js) con filtro por estado. La aplicación también comprueba la vigencia por fechas. En el catálogo de 7B se observaron 0, 50 y 20 resultados respectivamente. Esas cifras corresponden al encabezado de **FAQs** antes de limitar la muestra.

### C04 · faq

Texto completo. En el corpus de referencia se espera una lista vacía. Para comprobar que el índice encuentra una consulta literal, cambia solo `query` a `devolución parcial`. Busca identificadores y puntajes en la salida.

```json
[
  { "$search": {
    "index": "faq_text_index",
    "compound": {
      "must": [{ "text": {
        "query": "me arrepentí", "path": ["content", "metadata.keywords", "metadata.conditions"]
      } }],
      "filter": [{ "equals": { "path": "metadata.status", "value": "activo" } }, { "equals": { "path": "metadata.locale", "value": "es" } }]
    }
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntaje": { "$meta": "searchScore" } } }
]
```

### C05 · faq

**Plantilla semántica.** En C05 y C06, `"<VECTOR_CONSULTA_1024>"` es un parámetro de preparación. Antes de ejecutar, un cliente local debe sustituirlo en memoria por el arreglo numérico real de la consulta, sin comillas. El marcador por sí mismo no es ejecutable. Nunca proyectes, pegues en el documento ni guardes el vector.

Usa el [contrato de la aplicación](../src/main/java/cloud/bigfito/rag/service/embeddings/VoyageLocalEmbeddingsService.java) para `me arrepentí` con normalización NFC, prefijo de consulta, recorte a 1024 y normalización L2. Si no hay un cliente que haga la sustitución privada, usa directamente **FAQs → Semántica** y **FAQs → Híbrida**. La aplicación genera el vector internamente.

```json
[
  { "$vectorSearch": {
    "index": "faq_vector_index", "path": "faq_embedding",
    "queryVector": "<VECTOR_CONSULTA_1024>", "numCandidates": 200, "limit": 50,
    "filter": { "metadata.status": "activo", "metadata.locale": "es" }
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntaje": { "$meta": "vectorSearchScore" } } }
]
```

Se esperan coincidencias semánticas, entre ellas preguntas de devoluciones. La búsqueda considera 200 candidatos y devuelve hasta 50 coincidencias antes de recortar la muestra. Anota el orden de los resultados.

### C06 · faq

**Plantilla híbrida.** Usa el mismo parámetro real que en C05. Las ramas de texto y semántica aportan hasta 100 documentos cada una, con pesos iguales. Si el texto no encuentra coincidencias, solo contribuye la rama semántica.

```json
[
  { "$rankFusion": {
    "input": { "pipelines": {
      "texto": [
        { "$search": {
          "index": "faq_text_index",
          "compound": {
            "must": [{ "text": {
              "query": "me arrepentí", "path": ["content", "metadata.keywords", "metadata.conditions"]
            } }],
            "filter": [{ "equals": { "path": "metadata.status", "value": "activo" } }, { "equals": { "path": "metadata.locale", "value": "es" } }]
          }
        } },
        { "$limit": 100 }
      ],
      "semantica": [
        { "$vectorSearch": {
          "index": "faq_vector_index", "path": "faq_embedding",
          "queryVector": "<VECTOR_CONSULTA_1024>", "numCandidates": 200, "limit": 100,
          "filter": { "metadata.status": "activo", "metadata.locale": "es" }
        } }
      ]
    } },
    "combination": { "weights": { "texto": 1, "semantica": 1 } },
    "scoreDetails": true
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntajeFusion": { "$meta": "score" } } }
]
```

Compara las posiciones de los identificadores. Los puntajes de texto, vector y fusión pertenecen a escalas distintas. Si el editor rechaza una etapa de búsqueda, conserva la modalidad correspondiente en **FAQs** y registra que faltó validarla en Compass.

## Persistencia del caso

### C07 · session

Toda conversación nueva en `session` requiere `metadata.customer_id`. El validador JSON permite omitirlo únicamente para leer hilos históricos. Esos hilos no se pueden reactivar.

En la copia limpia, ejecuta al terminar el turno de pedido y otra vez al recuperar la preferencia en el nuevo hilo. El parámetro `metadata.customer_id` vale **1**. Se selecciona la conversación vigente más reciente y se enlaza internamente con `session_event`. Solo se muestran los últimos ocho eventos en orden ascendente.

```json
[
  { "$match": { "metadata.customer_id": 1, "$expr": { "$gt": ["$expires_at", "$$NOW"] } } },
  { "$sort": { "created_at": -1, "_id": -1 } },
  { "$limit": 1 },
  { "$lookup": {
    "from": "session_event", "localField": "_id", "foreignField": "session_id",
    "pipeline": [
      { "$match": { "$expr": { "$gt": ["$expires_at", "$$NOW"] } } },
      { "$sort": { "seq": -1 } },
      { "$limit": 8 },
      { "$sort": { "seq": 1 } },
      { "$project": {
        "_id": 0, "seq": 1, "rol": "$message_type", "modalidad": "$metadata.search_type",
        "pasos": { "$map": {
          "input": { "$ifNull": ["$metadata.steps", []] }, "as": "paso",
          "in": { "paso": "$$paso.step", "estado": "$$paso.status" }
        } },
        "memoriasCitadas": { "$size": { "$ifNull": ["$metadata.memory_ids", []] } }
      } }
    ],
    "as": "eventos"
  } },
  { "$project": { "_id": 0, "eventos": 1 } }
]
```

Expande solo `eventos`. Revisa el segundo hilo justo después de la pregunta de memoria, antes de que los turnos posteriores desplacen la cita fuera de los ocho eventos visibles. En 4b busca el rol `TOOL` y el paso `order_tool` en la respuesta. En 4d comprueba `long_term_memory` y que `memoriasCitadas` sea mayor que cero si la respuesta citó la preferencia. La consulta no muestra el texto ni las claves internas de cada evento. Si falla la unión, usa **Historial** y **Cómo se obtuvo la respuesta**.

### C08 · customer_memory

Ejecuta antes de aprobar, tras guardar la preferencia y tras guardar el resumen. La salida esperada evoluciona de cero filas a una preferencia `fact` y luego a dos filas, una por tipo. Si se descartó la propuesta o el resumen, explica la ausencia del tipo correspondiente.

```json
[
  { "$match": {
    "metadata.customer_id": 1,
    "$expr": { "$gt": ["$metadata.expires_at", "$$NOW"] },
    "$or": [
      { "metadata.kind": "fact", "metadata.key": "return_preference" },
      { "metadata.kind": "summary" }
    ]
  } },
  { "$group": { "_id": "$metadata.kind", "cantidad": { "$sum": 1 } } },
  { "$sort": { "_id": 1 } },
  { "$project": {
    "_id": 0, "tipo": "$_id", "cantidad": 1,
    "clave": { "$cond": [{ "$eq": ["$_id", "fact"] }, "return_preference", "$$REMOVE"] }
  } }
]
```

Si Compass no admite la agregación, revisa la pestaña **Memoria** de la aplicación. Para el cierre usa el conteo privado del guion. C07 y C08 filtran por vigencia y por ello no acreditan un borrado completo.

## Variante para MongoDB Atlas

**Solo lectura en la base `wellmart` del M10.** El 15 de diciembre de 2026 se ejecutaron las ocho consultas contra Atlas después del ensayo técnico del guion. C01, C04, C07 y C08 funcionan sin cambios. C02, C03, C05 y C06 necesitan las versiones de este apartado, porque en Atlas los documentos no guardan vectores: los índices `autoEmbed` los generan con `voyage-4` a partir del texto.

Usa el clúster M10 de Atlas configurado en `.env`. Los ejemplos bilingües usan los filtros actuales y hasta 100 resultados por rama híbrida. El ensayo histórico conserva sus mediciones originales.

Ejecuta las consultas con una cuenta de lectura y mantén las precauciones de la [preparación privada](#preparación-privada). Las búsquedas vectoriales envían el texto de la consulta a Atlas para vectorizarlo. Usa solo consultas sintéticas.

### Índices de búsqueda en Atlas

C01 devuelve siete índices con `status = READY` y `queryable = true`. Dos nombres cambian respecto al laboratorio.

| Colección | Texto | Vector |
|---|---|---|
| `faq` | `faq_text_index` | `faq_vector_index` (`autoEmbed` sobre `content`) |
| `policy` | `policy_text_index` | `policy_vector_index` (`autoEmbed` sobre `content`) |
| `session` | `session_text_index` | `session_autoembed_index` (`autoEmbed` sobre `metadata.title`) |
| `customer_memory` | — | `memory_autoembed_index` (`autoEmbed` sobre `content`) |

### C02-A · faq

La versión del laboratorio calcula el tamaño de `faq_embedding` y en Atlas termina con error, porque ese campo no existe. Esta versión comprueba su ausencia. Se espera una fila con estado `activo` y `tieneVectorLocal` en `false`.

```json
[
  { "$match": { "_id": "FAQ-DEVO-007", "metadata.status": "activo", "metadata.locale": "es" } },
  { "$project": {
    "_id": 0, "faq": "$metadata.faq_id", "pregunta": "$metadata.question",
    "estado": "$metadata.status",
    "tieneVectorLocal": { "$eq": [{ "$type": "$faq_embedding" }, "array"] }
  } }
]
```

### C03-A · policy

Se esperan las secciones 1 y 2 de `POL-ENVI-004`, en orden, con estado `active` y sin vector local.

```json
[
  { "$match": {
    "metadata.policy_id": "POL-ENVI-004", "metadata.status": "active", "metadata.locale": "es",
    "metadata.section_number": { "$in": [1, 2] }
  } },
  { "$sort": { "metadata.section_number": 1 } },
  { "$project": {
    "_id": 0, "politica": "$metadata.policy_id", "seccion": "$metadata.section_number",
    "titulo": "$metadata.section_title", "estado": "$metadata.status",
    "tieneVectorLocal": { "$eq": [{ "$type": "$policy_embedding" }, "array"] }
  } }
]
```

### C05-A · faq

Semántica. La consulta envía el texto en `query.text` sobre el campo `content` y Atlas lo vectoriza. No hace falta preparar ningún vector. En el ensayo, las cinco primeras fueron `FAQ-DEVO-002`, `FAQ-DEVO-007`, `FAQ-DEVO-001`, `FAQ-DEVO-008` y `FAQ-DEVO-004`, el mismo orden que **FAQs → Semántica**.

```json
[
  { "$vectorSearch": {
    "index": "faq_vector_index", "path": "content",
    "query": { "text": "me arrepentí" }, "numCandidates": 200, "limit": 50,
    "filter": { "metadata.status": "activo", "metadata.locale": "es" }
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntaje": { "$meta": "vectorSearchScore" } } }
]
```

### C06-A · faq

Híbrida. La rama de texto no encuentra `me arrepentí`, así que el orden coincide con el de C05-A. Los puntajes de fusión pertenecen a otra escala.

```json
[
  { "$rankFusion": {
    "input": { "pipelines": {
      "texto": [
        { "$search": {
          "index": "faq_text_index",
          "compound": {
            "must": [{ "text": {
              "query": "me arrepentí", "path": ["content", "metadata.keywords", "metadata.conditions"]
            } }],
            "filter": [{ "equals": { "path": "metadata.status", "value": "activo" } }, { "equals": { "path": "metadata.locale", "value": "es" } }]
          }
        } },
        { "$limit": 100 }
      ],
      "semantica": [
        { "$vectorSearch": {
          "index": "faq_vector_index", "path": "content",
          "query": { "text": "me arrepentí" }, "numCandidates": 200, "limit": 100,
          "filter": { "metadata.status": "activo", "metadata.locale": "es" }
        } }
      ]
    } },
    "combination": { "weights": { "texto": 1, "semantica": 1 } },
    "scoreDetails": true
  } },
  { "$limit": 5 },
  { "$project": { "_id": 0, "faq": "$metadata.faq_id", "puntajeFusion": { "$meta": "score" } } }
]
```

### Persistencia del caso en Atlas

C07 y C08 se usan sin cambios. Ejecuta C07 justo después de la pregunta sobre la preferencia. Solo muestra los ocho últimos eventos del hilo más reciente. En el ensayo se ejecutó tres turnos más tarde y la cita de memoria ya había quedado fuera de esa ventana. El paso `order_tool` y el rol `TOOL` sí aparecieron.

El cliente 1 tiene datos anteriores en Atlas, de modo que los conteos de C08 no empiezan en cero como en la copia limpia del laboratorio. Tras el ensayo devolvió una preferencia `return_preference` y cuatro resúmenes.
