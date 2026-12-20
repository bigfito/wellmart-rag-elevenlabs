# Modelo de datos de MongoDB — base de conocimiento de Wellmart ROC

[English](MODELO-DATOS-MONGODB.md) · **Español (México)**

La base `wellmart` organiza el conocimiento en `faq` y `policy`. Cada colección tiene un índice de texto y otro vectorial. El perfil de ejecución determina dónde se calcula el vector para las búsquedas semántica e híbrida.

| Perfil | Documento de conocimiento | Indexación y consulta |
|---|---|---|
| `atlas` (predeterminado) | `_id`, `content` y `metadata` | Atlas genera los vectores de `content` con `autoEmbed` y `voyage-4`. La consulta envía `query.text`. |
| `local` (laboratorio) | Los campos anteriores más `faq_embedding` o `policy_embedding` | El servicio local calcula vectores de 1024 dimensiones con `voyage-4-nano`. La consulta envía `queryVector`. |

En el laboratorio, los títulos y recuerdos usan el servicio local. En el perfil `atlas`, desde la [Subfase B de RF-64](../../migration/SUBFASE-B-PLAN.es.md#registro), Atlas los vectoriza con `autoEmbed` mediante `session_autoembed_index` y `memory_autoembed_index`, como describe el [modelo de memoria](MODELO-MEMORIA-MONGODB.es.md).

Este documento cubre solo la base de conocimiento. La memoria de corto y de largo plazo
(RF-03 y RF-04) está en [MODELO-MEMORIA-MONGODB.md](MODELO-MEMORIA-MONGODB.es.md) y los
operadores que inician sesión, en [MODELO-OPERADORES-MONGODB.md](MODELO-OPERADORES-MONGODB.es.md).

## Decisiones tomadas

| Tema | Decisión |
|---|---|
| Colecciones | `faq` y `policy`. Las fichas de producto no se cargan: las FAQs de producto ya contienen su información. |
| Un documento de `faq` | Una pregunta frecuente en un idioma. Hoy son 174: 87 en `es` y 87 en `en`. |
| Un documento de `policy` | Una sección de una política en un idioma. Hoy son 454: 227 en `es` y 227 en `en`, de 55 políticas por idioma. |
| Forma del documento | La [carga](../../knowledge-base/carga/cargar_mongodb.js) crea un documento por identificador e idioma según el modo seleccionado. |
| Vector | En Atlas lo administra el índice. El laboratorio lo guarda en el documento. |
| Similitud | En el laboratorio se usa coseno sin cuantización. En Atlas la definición de `autoEmbed` especifica texto, campo y modelo. |
| Filtros | Estado, idioma (`metadata.locale` en `es` o `en`), categoría, producto, categoría de producto, canal y origen de la compra. El mercado sigue siendo `global`. Toda búsqueda, catálogo y detalle filtra por el idioma activo. |
| Búsqueda | Texto, semántica e híbrida con fusión de resultados por posición. Los resultados se presentan en dos listas, una por colección. |
| Documentos no vigentes | Se cargan y el filtro de estado los excluye de toda búsqueda. |
| Tipos de datos | Fechas en formato de texto `AAAA-MM-DD`. Los campos sí/no, como booleanos. |

## Forma del documento

Además de `_id`, el cargador escribe los campos siguientes.

- **`content`**: el texto. De él se calcula el vector y es lo que recibe el modelo de lenguaje.
- **`metadata`**: todos los demás campos, anidados.
- **Vector explícito** solo en el laboratorio. Los ejemplos JSON de esta guía corresponden a ese perfil. En Atlas se omite el campo de vector manual.

Por eso los campos se consultan con el prefijo `metadata.`, por ejemplo `metadata.status`.

Un campo opcional sin valor **no se escribe**. No se guarda vacío ni como `null`. Las
búsquedas lo aprovechan: "sin origen de compra" significa "vale para cualquier origen".
El validador lo exige: rechaza un texto opcional vacío y un arreglo opcional sin elementos.

Los documentos son **cerrados**: el validador rechaza cualquier campo que no esté en las
tablas de abajo, en la raíz y en `metadata`. Eso incluye el campo `_class` que `MongoTemplate`
agrega de forma predeterminada: quien escriba en estas colecciones desde Java debe hacerlo sin él.

## Cómo se calcula un vector

En Atlas la indexación y la consulta del conocimiento se realizan en el motor. El [repositorio Java](../../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java) envía el texto a la etapa vectorial. Los dos perfiles comparten el filtro de vigencia.

El siguiente contrato de RF-34 se aplica al servicio local `embeddings` (llama.cpp). Cubre todos los vectores del laboratorio (perfil `local`): el conocimiento, los títulos y los recuerdos. En el perfil `atlas` no interviene.

| Paso | Qué se hace |
|---|---|
| Texto | Normalizar a Unicode NFC |
| Prefijo de un documento | Anteponer `Represent the document for retrieval: ` |
| Prefijo de una pregunta | Anteponer `Represent the query for retrieving supporting documents: ` |
| Dimensiones | El servidor entrega 2048; se toman las primeras 1024 |
| Norma | Se vuelve a normalizar a 1 después de recortar |

Reglas que se derivan:

- El componente de embeddings de la aplicación vectoriza un documento o una pregunta, y es
  el único que antepone el prefijo (RF-34).
- Cada índice debe usar el mismo modelo al indexar y consultar. Dos índices distintos pueden usar modelos distintos.

### Evolución y regeneración de vectores

Los validadores son cerrados. Los índices de conocimiento en Atlas fijan el modelo sobre `content`. Si se cambia ese modelo, hay que reindexar y comprobar la recuperación antes de aceptar consultas. En Atlas, los índices de historial y memoria también fijan `voyage-4`. Los vectores manuales de memoria e historial existen solo en el laboratorio.

Para cambiar el modelo local, su cuantización, prefijo o dimensión, trabajar primero sobre un laboratorio aislado y regenerar los campos afectados.

1. Actualizar el modelo del servicio `embeddings` (y, si cambia la dimensión, la constante de
   `01-colecciones-e-indices.js` y `04-memoria-colecciones-e-indices.js`).
2. Solo en Community, regenerar `faq` y `policy` ejecutando `python knowledge-base\carga\cargar_base_conocimiento.py`,
   que vuelve a vectorizar el corpus bilingüe desde `knowledge-base/fuentes/` y `knowledge-base/fuentes-en/` y reemplaza cada documento por `_id`.
3. Solo en el laboratorio, volver a vectorizar `customer_memory` leyendo `content` de cada memoria vigente con el prefijo de
   documento (`Represent the document for retrieval: `) y actualizando `memory_embedding` antes
   de habilitar consultas con el modelo nuevo.
4. Solo en el laboratorio, regenerar también `session.title_embedding` a partir de los títulos existentes y comprobar la búsqueda de historial. En Atlas no se escribe ninguno de los dos campos: los índices `autoEmbed` vectorizan el texto.

## Colección `faq`

Un documento por FAQ e idioma. En español el `_id` conserva el identificador (`FAQ-DEVO-009`). En inglés el `_id` añade el sufijo `@en` (`FAQ-DEVO-009@en`). `metadata.faq_id` permanece igual en ambos idiomas. Repetir la carga reemplaza el documento y no lo duplica.

| Campo | Campo en el TXT | Tipo | Oblig. | Notas |
|---|---|---|:-:|---|
| `_id` | ID | texto | sí | `FAQ-DEVO-009` en `es`; `FAQ-DEVO-009@en` en `en` |
| `content` | — | texto | sí | Pregunta, preguntas alternativas y respuesta, una por línea |
| `faq_embedding` | — | arreglo de 1024 números | solo local | Vector de `content`. Se omite en Atlas. |
| `metadata.faq_id` | ID | texto | sí | Identificador de negocio, sin sufijo `@en` |
| `metadata.category` | Categoría | texto | sí | `product`, `purchase`, `returns`, `discounts`, `loyalty` |
| `metadata.subcategory` | Subcategoría | texto | sí | |
| `metadata.intent` | Intención | texto | sí | Una por FAQ |
| `metadata.scope` | Ámbito | texto | sí | `general`, `categoría`, `producto` |
| `metadata.product_name` | Producto | texto | no | Solo si el ámbito es `producto` |
| `metadata.question` | Pregunta | texto | sí | |
| `metadata.alt_questions` | Preguntas alternativas | arreglo de cadenas | no | Separadas por ` \| ` en el TXT |
| `metadata.answer` | Respuesta | texto | sí | Incluye los campos propios de la categoría (Detalles, Pasos, Excepciones y demás), cada uno en su línea con su etiqueta |
| `metadata.conditions` | Condiciones | texto | no | Se excluye del vector, pero se incluye en la búsqueda de texto y se envía al modelo |
| `metadata.keywords` | Palabras clave | arreglo de cadenas | sí | |
| `metadata.source` | Fuente | texto | sí | Tal como está en el TXT |
| `metadata.source_refs` | — | arreglo de cadenas | no | **Derivado.** Cada fuente como identificador de sección (`POL-DEVO-002#5`) o como SKU de la ficha (`WM-CC-2401`). El sufijo `@en` no entra en esta lista. |
| `metadata.locale` | Idioma (del documento) | texto | sí | `es` o `en` |
| `metadata.is_time_sensitive` | Sensible al tiempo | booleano | sí | |
| `metadata.last_verified` | Última verificación | texto, fecha | sí | |
| `metadata.status` | Estado | texto | sí | `activo`, `revisión`, `obsoleto` |

Ejemplo, con contenido real del corpus. El vector se muestra abreviado:

```json
{
  "_id": "FAQ-DEVO-009",
  "content": "¿Me reembolsan el costo de envío original cuando devuelvo un pedido?\n¿Se devuelve lo que pagué de envío a domicilio al regresar mi compra?\n¿Qué pasa con el cargo de envío inicial en una devolución por cambio de opinión?\nNo, el costo de envío original pagado al comprar no se reembolsa en devoluciones por cambio de opinión ni en devoluciones parciales donde conservas otros artículos del pedido.\nExcepciones: Debido a que el flete inicial no se reintegra en esos casos, el pago original figura como parcialmente reembolsado incluso si devolviste todas las unidades por cambio de opinión. Si todas las unidades de un pedido con envío resultaron afectadas por defecto, producto equivocado o daño en tránsito y solicitas recuperar también el envío inicial, soporte escala el ajuste a Supervisión de Operaciones.",
  "metadata": {
    "faq_id": "FAQ-DEVO-009",
    "category": "returns",
    "subcategory": "reembolso",
    "intent": "return_original_shipping_cost",
    "scope": "general",
    "question": "¿Me reembolsan el costo de envío original cuando devuelvo un pedido?",
    "alt_questions": [
      "¿Se devuelve lo que pagué de envío a domicilio al regresar mi compra?",
      "¿Qué pasa con el cargo de envío inicial en una devolución por cambio de opinión?"
    ],
    "answer": "No, el costo de envío original pagado al comprar no se reembolsa en devoluciones por cambio de opinión ni en devoluciones parciales donde conservas otros artículos del pedido.\nExcepciones: Debido a que el flete inicial no se reintegra en esos casos, el pago original figura como parcialmente reembolsado incluso si devolviste todas las unidades por cambio de opinión. Si todas las unidades de un pedido con envío resultaron afectadas por defecto, producto equivocado o daño en tránsito y solicitas recuperar también el envío inicial, soporte escala el ajuste a Supervisión de Operaciones.",
    "conditions": "El pedido debe cumplir la revisión correspondiente al motivo de devolución dentro del plazo de 30 días naturales desde la entrega.",
    "keywords": [
      "costo de envío original",
      "flete inicial",
      "parcialmente reembolsado",
      "cambio de opinión"
    ],
    "source": "POL-DEVO-001, sección 2; POL-DEVO-001, sección 6; POL-DEVO-002, sección 5; POL-DEVO-007, sección 4",
    "source_refs": [
      "POL-DEVO-001#2",
      "POL-DEVO-001#6",
      "POL-DEVO-002#5",
      "POL-DEVO-007#4"
    ],
    "locale": "es",
    "is_time_sensitive": false,
    "last_verified": "2026-12-10",
    "status": "activo"
  },
  "faq_embedding": ["… 1024 números …"]
}
```

## Colección `policy`

Un documento por sección e idioma. Cada uno repite los metadatos del encabezado de su política y
agrega el número y el título de la sección. En español el `_id` une el identificador de la política y
el número de sección: `POL-DEVO-002#5`. En inglés añade `@en`: `POL-DEVO-002#5@en`.

| Campo | Campo en el TXT | Tipo | Oblig. | Notas |
|---|---|---|:-:|---|
| `_id` | — | texto | sí | `policy_id`, `#` y número de sección; sufijo `@en` solo en inglés |
| `content` | — | texto | sí | Nombre de la política, título de la sección y texto de la sección, uno por línea |
| `policy_embedding` | — | arreglo de 1024 números | solo local | Vector de `content`. Se omite en Atlas. |
| `metadata.policy_id` | ID de política | texto | sí | |
| `metadata.policy_name` | Nombre | texto | sí | |
| `metadata.policy_type` | Tipo | texto | sí | `policy`, `terms`, `promotion`, `operational` |
| `metadata.category` | Categoría | texto | sí | 15 valores, uno por prefijo del catálogo. El validador solo acepta esos 15 |
| `metadata.subcategory` | Subcategoría | texto | no | |
| `metadata.market` | Mercado | texto | sí | `global` |
| `metadata.locale` | Idioma | texto | sí | `es` o `en` |
| `metadata.channel` | Canal | texto | no | `online`, `store`, `all`. Si se omite, equivale a `all` |
| `metadata.customer_type` | Tipo de cliente | texto | no | |
| `metadata.purchase_origin` | Origen de la compra | texto | no | `online`, `store`, `authorized_seller` |
| `metadata.product_category` | Categoría de producto | texto | no | |
| `metadata.effective_date` | Vigente desde | texto, fecha | no | |
| `metadata.expiration_date` | Vigente hasta | texto, fecha | no | |
| `metadata.last_verified` | Última verificación | texto, fecha | sí | |
| `metadata.version` | Versión | entero | sí | |
| `metadata.supersedes` | Sustituye a | texto | no | `policy_id` de la política sustituida |
| `metadata.source` | Fuente | texto | sí | Área que emite la política |
| `metadata.source_type` | Tipo de fuente | texto | sí | `official_policy` |
| `metadata.authority_level` | Nivel de autoridad | entero | sí | 1 a 4; menor número, mayor autoridad |
| `metadata.is_time_sensitive` | Sensible al tiempo | booleano | sí | |
| `metadata.requires_human_escalation` | Requiere escalamiento | booleano | sí | Se aplica a toda la política. Consulta «Escalamiento» |
| `metadata.related_policy_ids` | Políticas relacionadas | arreglo de cadenas | no | |
| `metadata.related_faq_ids` | — | arreglo de cadenas | no | **Derivado.** FAQs que citan esta sección; la carga lo calcula con `source_refs` |
| `metadata.status` | Estado | texto | sí | `active`, `under_review`, `expired`, `superseded`, `archived` |
| `metadata.section_number` | línea `Sección N.` | entero | sí | |
| `metadata.section_title` | línea `Sección N.` | texto | sí | |

Ejemplo, con contenido real del corpus. El vector se muestra abreviado:

```json
{
  "_id": "POL-DEVO-002#5",
  "content": "Devolución de compras en línea\nDevoluciones parciales y cambio de estado del pedido\nEn un pedido en línea compuesto por varios artículos o por más de una unidad de la misma referencia puedes devolver únicamente las unidades que necesites sin obligación de regresar el resto de la compra. Mientras la devolución se encuentra solicitada o aprobada, el pedido conserva su estado de orden entregada, y únicamente cambia a orden parcialmente devuelta o a orden devuelta cuando la devolución queda reembolsada. Wellmart reembolsa exclusivamente el importe neto pagado por las unidades devueltas; el costo de envío original no se reembolsa en devoluciones parciales ni por cambio de opinión, dejando el pago como parcialmente reembolsado.",
  "metadata": {
    "policy_id": "POL-DEVO-002",
    "policy_name": "Devolución de compras en línea",
    "policy_type": "policy",
    "category": "returns",
    "subcategory": "compra en línea",
    "market": "global",
    "locale": "es",
    "channel": "online",
    "purchase_origin": "online",
    "effective_date": "2026-01-01",
    "last_verified": "2026-12-10",
    "version": 1,
    "source": "Dirección de Atención a Clientes de Wellmart",
    "source_type": "official_policy",
    "authority_level": 1,
    "is_time_sensitive": false,
    "requires_human_escalation": false,
    "related_policy_ids": [
      "POL-DEVO-001",
      "POL-DEVO-007",
      "POL-DEVO-008"
    ],
    "related_faq_ids": [
      "FAQ-DEVO-007",
      "FAQ-DEVO-009"
    ],
    "status": "active",
    "section_number": 5,
    "section_title": "Devoluciones parciales y cambio de estado del pedido"
  },
  "policy_embedding": ["… 1024 números …"]
}
```

## Relación entre las dos colecciones

No hay claves foráneas. La relación se guarda en los dos sentidos, como listas de
identificadores:

- De la FAQ a sus fuentes: `faq.metadata.source_refs` contiene identificadores de sección (`POL-DEVO-002#5`) o SKU. En inglés el `_id` físico añade `@en`, pero la referencia de negocio no.
- De la sección a sus FAQs: `policy.metadata.related_faq_ids` contiene `metadata.faq_id`, sin sufijo `@en`.

Hoy 122 de las 227 secciones de cada idioma están citadas por alguna FAQ. Las 20 FAQs de producto citan
una ficha y su `source_refs` lleva el SKU, que no existe como documento en MongoDB.

## Vigencia

Cada corpus conserva su vocabulario de estado. Solo un valor de cada uno aparece en las
búsquedas:

| Colección | Valor vigente | Valores que no se buscan |
|---|---|---|
| `faq` | `activo` | `revisión`, `obsoleto` |
| `policy` | `active` | `under_review`, `expired`, `superseded`, `archived` |

Las tres búsquedas aplican ese filtro siempre, sin que el operador lo pida, y además exigen `metadata.locale` igual al idioma activo. El corpus incluye
14 documentos no vigentes por idioma, para probarlo: 2 FAQs y las 12 secciones de 3
políticas (una sustituida, una en revisión y una vencida).

## Escalamiento

`requires_human_escalation` es un dato del encabezado de la política, así que vale para
todas sus secciones. Hoy lo tienen en «sí» 7 políticas: las que tratan por completo de
fraude, seguridad o salud. Otras políticas son mixtas: solo una de sus secciones ordena
escalar, por ejemplo un paquete perdido o una discrepancia de puntos. Esas quedan en «no».

Por eso el campo no basta para decidir la alerta «Este caso debe escalarse». La regla es
(RF-21):

1. Si alguna fuente citada tiene `requires_human_escalation` en «sí», el caso se escala.
2. Si no, lo decide el modelo con las reglas del agente: reconoce las situaciones de RF-21
   leyendo la sección recuperada y lo declara en su respuesta, con el canal.

El resultado se guarda en `metadata.escalation` del evento de la respuesta
([MODELO-MEMORIA-MONGODB.md](MODELO-MEMORIA-MONGODB.es.md)), y de ahí lo lee la pantalla.

## Índices

Los crea [01-colecciones-e-indices.js](01-colecciones-e-indices.js).

**Índices normales**

| Colección | Índice | Para qué |
|---|---|---|
| `faq` | `faq_id_idioma`: `metadata.faq_id` + `metadata.locale`, único | Impide dos documentos para la misma FAQ e idioma |
| `policy` | `policy_seccion_idioma`: `policy_id` + `section_number` + `locale`, único | Impide dos documentos para la misma sección e idioma |
| `policy` | `policy_estado_categoria` | Listar políticas vigentes por categoría sin buscar |
| `faq` | `faq_estado_categoria` | Listar FAQs vigentes por categoría sin buscar |
| `faq` | `faq_fuentes`: `source_refs` | Encontrar las FAQs que citan una sección |

**Índices vectoriales** (`vectorSearch`)

| Índice | Vector | Campos de filtro |
|---|---|---|
| `faq_vector_index` | Atlas usa `content` con `autoEmbed`. Local usa `faq_embedding`, 1024 dimensiones, coseno. | `status`, `locale`, `category`, `product_name` |
| `policy_vector_index` | Atlas usa `content` con `autoEmbed`. Local usa `policy_embedding`, 1024 dimensiones, coseno. | `status`, `locale`, `category`, `product_category`, `channel`, `purchase_origin` |

**Índices de texto** (`search`), con analizador `lucene.spanish` por defecto y subcampo `multi.en` con `lucene.english`

| Índice | Campos de texto | Campos exactos |
|---|---|---|
| `faq_search_index` | `content`, `question`, `alt_questions`, `answer`, `keywords`, `conditions` | `locale`, `faq_id`, `status`, `category`, `product_name` |
| `policy_search_index` | `content`, `policy_name`, `section_title` | `locale`, `policy_id`, `section_number` (número), `status`, `category`, `product_category`, `channel`, `purchase_origin` |

Las consultas en español usan `lucene.spanish`. Las consultas en inglés usan `{ value: ruta, multi: "en" }` y `lucene.english`. Los campos exactos
sirven para filtrar y para encontrar un documento por su identificador completo. Toda consulta de texto o vectorial incluye el filtro `metadata.locale`.

**Validadores.** Cada colección tiene un validador `$jsonSchema` en modo estricto.
Rechaza un documento sin sus campos obligatorios, con un valor fuera de su lista, con un
campo que no esté en el modelo, con un opcional vacío, con una FAQ de ámbito `producto` sin
producto (o con producto sin serlo) o con un vector manual de longitud incorrecta. La definición local exige ese vector. En el modo `atlas_autoembed` el validador deja de exigirlo y el cargador lo omite.

## Los tres tipos de búsqueda

Las consultas están en [02-consultas-busqueda.js](02-consultas-busqueda.js). Cada búsqueda se
ejecuta por separado en `faq` y en `policy`, y el operador ve dos listas.

| Tipo | Etapa de MongoDB | Atlas | Laboratorio local |
|---|---|---|---|
| Texto | `$search` | Palabras | Palabras |
| Semántica | `$vectorSearch` | Texto en `query.text` | Vector en `queryVector` |
| Híbrida | `$rankFusion` | Texto para ambas ramas | Palabras y vector |

- **Texto.** Busca las palabras en `content` y, en `faq`, también en palabras clave y
  condiciones. Si la consulta es un identificador completo, ese documento sale primero:
  `FAQ-DEVO-001`, `POL-DEVO-002` (todas sus secciones) o `POL-DEVO-002#5` (esa sección).
- **Semántica.** Compara el vector de la consulta con los vectores de la colección. Examina
  200 candidatos y devuelve los más cercanos. La consulta se vectoriza como pregunta y los
  documentos, como documento (ver «Cómo se calcula un vector»).
- **Híbrida.** Ejecuta las dos y las fusiona por posición (reciprocal rank fusion), con el
  mismo peso. Cada resultado incluye el campo `origen`, con su posición en cada búsqueda; `0`
  significa que esa búsqueda no lo devolvió. Es el tipo de búsqueda predeterminado.

`$rankFusion` exige que todas sus búsquedas sean sobre la misma colección. Por eso no hay un
orden único entre FAQs y políticas.

Las tres búsquedas son agregaciones propias, no llamadas al almacén de vectores de Spring
AI. Se comprobó en el JAR de Spring AI 2.1.0 que su filtro (`Filter.Expression`) solo
admite `$eq`, `$ne`, `$gt`, `$gte`, `$lt`, `$lte`, `$in`, `$nin`, `$and` y `$or`: no puede
expresar «el campo no existe», que los filtros de `policy` necesitan.

**Filtros**

| Filtro | Colección | Regla |
|---|---|---|
| Estado | las dos | Siempre: solo el valor vigente |
| Idioma | las dos | Siempre: `metadata.locale` igual al idioma activo (`es` o `en`) |
| Categoría | las dos | Igualdad |
| Producto | `faq` | Igualdad con `product_name` |
| Categoría de producto | `policy` | El valor pedido, o políticas sin ese campo |
| Canal | `policy` | El valor pedido, o `all`, o políticas sin ese campo |
| Origen de la compra | `policy` | El valor pedido, o políticas sin ese campo |

Canal y origen no existen en las FAQs. En las políticas, 47 de 55 se aplican a todos los
canales y 48 no restringen el origen: un filtro por igualdad simple las dejaría fuera.

## Scripts

El script `03` elimina y recrea la base de prueba. Confirma que `WELLMART_PRUEBA_DB`
designa una base desechable y exclusiva (`wellmart_prueba` de forma predeterminada) y usa `wellmart_pruebas`.
La carga del laboratorio local reemplaza documentos de `faq` y `policy` y elimina los identificadores
ajenos al corpus. Confirma que puedes reemplazar el contenido del destino antes de cargar. Para verificar
sin una segunda carga, usa `verificar_mongodb.py --skip-repeat`. La prueba completa de
repetibilidad requiere una copia aislada. En Atlas la carga inicial de `wellmart` exige ambas colecciones vacías. El [traslado](../../migration/8H-VERIFICACION.es.md) ya terminó. No repitas la carga sobre la base operativa.

| Archivo | Qué hace |
|---|---|
| [01-colecciones-e-indices.js](01-colecciones-e-indices.js) | Crea las colecciones con sus validadores, los cinco índices normales y los cuatro de búsqueda. Se puede repetir: no borra documentos |
| [02-consultas-busqueda.js](02-consultas-busqueda.js) | Define las tres búsquedas como funciones. No ejecuta nada |
| [03-prueba-indices.js](03-prueba-indices.js) | Prueba validadores, índices, filtros y las tres búsquedas en la base desechable `wellmart_prueba`, y la borra |
| [07-usuarios-y-roles.js](07-usuarios-y-roles.js) | Crea el usuario de la aplicación (`wellmart_app`), el de las pruebas (`wellmart_pruebas`) y el del alta de operadores (`wellmart_alta`), con privilegios mínimos |
| [modelo-documental.html](modelo-documental.html) | Diagrama interactivo de las dos colecciones. [Fuente editable](../../docs/diagramas/modelo-documental.erd.json) |

Los scripts de laboratorio se ejecutan con las identidades separadas del [procedimiento local](../../docs/guia-tecnica.es.md#-modelo-de-datos-en-mongodb). `01` usa `WELLMART_DB` con `wellmart` como valor predeterminado. `03` usa `wellmart_pruebas` en la base desechable. `07` requiere administración local. En Atlas usa los [roles del proyecto](../../migration/MIGRATION-TO-ATLAS.es.md#34-seguridad-roles-de-privilegios-mínimos-y-usuarios-en-atlas-07-usuarios-y-rolesjs). Evita poner credenciales en argumentos.

## Qué está comprobado y qué no

En Atlas, el [informe de 8H](../../migration/8H-VERIFICACION.es.md) documenta la carga histórica de 314 documentos en español. El corpus bilingüe vigente deja 174 FAQs y 454 secciones. La reindexación local y de Atlas se describe en [knowledge-base/README.es.md](../../knowledge-base/README.es.md).

Comprobado en MongoDB Community 9.0.8 con mongot 1.79.1:

- `01` se ejecuta dos veces sin error y deja los cuatro índices de búsqueda consultables.
- `03` pasa sus 52 comprobaciones en `local` y 50 en `atlas_autoembed`: los validadores rechazan lo inválido, los tres tipos de
  búsqueda responden, los filtros incluyen y excluyen lo esperado y ningún documento no
  vigente aparece. Pasa igual con el usuario `wellmart_pruebas`.
- La carga (`knowledge-base/carga/cargar_base_conocimiento.py`) deja 174 FAQs y 454
  secciones (87 y 227 por idioma) con estos validadores, y su verificación bilingüe pasa completa. Con `voyage-4-nano` y
  diez preguntas escritas con otras palabras, el documento esperado quedó entre los tres
  primeros en 10 de 10 con la búsqueda semántica y en 9 de 10 con la híbrida.
- El vector se guarda como arreglo de números de doble precisión, como exige el validador.

## Construido después

- Ya se implementó la clase que conecta la aplicación con el servicio `embeddings`: `VoyageLocalEmbeddingsService` (RF-34, cerrado).
