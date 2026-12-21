# Modelo de datos de MongoDB — memoria de Wellmart ROC

[English](MODELO-MEMORIA-MONGODB.md) · **Español (México)**

La base `wellmart` usa tres colecciones: `session` y `session_event` para la conversación actual,
y `customer_memory` para lo que se recuerda de un cliente entre conversaciones.

La base de conocimiento (`faq` y `policy`) está en
[MODELO-DATOS-MONGODB.md](MODELO-DATOS-MONGODB.es.md). Los operadores, en
[MODELO-OPERADORES-MONGODB.md](MODELO-OPERADORES-MONGODB.es.md).

En el laboratorio, los títulos y recuerdos usan vectores locales de `voyage-4-nano`. En el perfil `atlas`, con `wellmart.memoria.modo-vector: atlas-auto-embed`, Atlas los vectoriza con `voyage-4` mediante `autoEmbed` ([Subfase B](../../migration/SUBFASE-B-PLAN.es.md)). El traspaso de la ola 8 conservó `title_embedding` y `memory_embedding`. La fase B9 de ese plan los retiró de `wellmart` el 15 de diciembre de 2026, junto con los índices `session_vector_index` y `memory_vector_index`. Los mensajes de `session_event` quedan fuera de los índices vectoriales. Véase [RF-64](../../docs/rf-64-mongodb-atlas.es.md).

## El requerimiento y dónde se cumple

> El asistente debería recordar la conversación actual, conservar información útil sobre el
> cliente entre distintas sesiones y recuperar conocimientos relevantes sobre políticas o
> productos por su significado, en lugar de depender de palabras clave exactas.

| Parte del requerimiento | Dónde se cumple | Requerimiento |
|---|---|---|
| Recordar la conversación actual | `session` y `session_event` | RF-03 |
| Conservar información útil del cliente entre sesiones | `customer_memory` | RF-04 |
| Recuperar conocimiento por su significado | `faq` y `policy`, con `$vectorSearch` | RF-05 y RF-23 |
| Buscar las conversaciones anteriores de un cliente | `session`, por su título: texto, semántica o híbrida | RF-30 |

Del conocimiento de productos hoy existen 20 FAQs sobre 4 de los 15 productos del catálogo.
El catálogo completo se almacena en PostgreSQL, sin vectores.

## Decisiones tomadas

| Tema | Decisión |
|---|---|
| Conversación actual | Session Memory de Spring AI, con un almacén propio sobre MongoDB. Spring AI 2.1.0 solo incluye un almacén para bases de datos SQL. |
| Cuándo se guarda la pregunta | Antes de llamar al modelo. La respuesta se guarda al terminar. |
| Turno que falla | Queda la pregunta y un evento `TURN_FAILED`, sin respuesta. Aprobado el 11 dic 2026. |
| Contexto que recibe el modelo | La vista activa. Se compacta al pasar de 20 turnos y conserva los 10 más recientes con un resumen local acotado, sin llamar al modelo. Aprobado el 11 dic 2026. |
| Cliente de la conversación | El operador identifica al cliente antes de conectar al agente. Los hilos históricos sin cliente solo se pueden leer. |
| Qué se recuerda del cliente | Datos y preferencias individuales, y un resumen por conversación terminada. |
| Cuándo termina una conversación | Cuando el operador hace clic en «Terminar conversación». Entonces el copiloto propone el resumen. |
| Quién decide guardar | El copiloto propone y el operador aprueba. Nada se guarda sin aprobación. |
| Cómo se recupera | Por significado, con vector, filtrando siempre por el cliente. |
| Caducidad de la conversación | 30 días después del último mensaje. |
| Caducidad de la memoria del cliente | 12 meses después de su último uso, o antes si el cliente pide eliminarla. |
| Datos que no se guardan | Datos de salud y datos de pago. |

En los ejemplos, las fechas se muestran como texto para leerlas mejor. En MongoDB son
valores de tipo fecha, que es lo que necesitan los índices de caducidad.

## Colección `session`

Un documento por conversación. Guarda quién la atiende, de qué cliente es y el estado de su
bitácora.

| Campo | Tipo | Oblig. | Notas |
|---|---|:-:|---|
| `_id` | texto | sí | Identificador de la sesión |
| `created_at` | fecha y hora | sí | |
| `expires_at` | fecha y hora | sí | 30 días después del último mensaje; se actualiza en cada turno |
| `event_version` | entero largo | sí | Aumenta con cada escritura en la bitácora |
| `last_seq` | entero largo | sí | Último número de secuencia asignado a un evento |
| `metadata.principal_name` | texto | sí | Operador dueño de la conversación: el `username` de `usuario` |
| `metadata.customer_id` | entero largo | Sí, al crear la sesión | `cliente_id` positivo de PostgreSQL. La aplicación exige un `Long` en cada conversación nueva. El validador JSON mantiene el campo opcional únicamente para leer hilos históricos sin cliente y rechaza enteros de 32 bits. |
| `metadata.title` | texto | no | El inicio de la primera pregunta. Se pone una sola vez, con `ponerTitulo` |
| `title_embedding` | arreglo de 1024 números | no | Vector del título, calculado como documento (RF-34). Se guarda junto con el título. En el modo Atlas no se calcula ni se guarda: Atlas vectoriza `metadata.title` |
| `metadata._created_nanos` y `metadata._expires_nanos` | entero | no | Marcas técnicas. MongoDB guarda milisegundos y Spring AI compara nanosegundos. No se usan para nada más. Aprobado el 11 dic 2026 |

La raíz del documento es cerrada: no admite otros campos. `metadata` queda abierto, porque
Spring AI puede agregar ahí sus propias marcas.

El historial de conversaciones de un cliente sale de esta colección, con el índice
`session_cliente`: se ordena por `created_at` de forma ascendente o descendente.
El tamaño de página puede ser de 50, 75 o 100 conversaciones, por lo que cada llamada a
`sesionesDeCliente` devuelve como máximo 100.

El operador también puede buscar en el historial por el título, con el mismo selector que
las fuentes (RF-23 y RF-30):

| Búsqueda | Función | Cómo |
|---|---|---|
| Texto | `busquedaTextoDeHistorial` | `$search` sobre `metadata.title`, en español: «devoluciones» encuentra «Devolución» |
| Semántica | `busquedaSemanticaDeHistorial` | `$vectorSearch` exacta sobre `title_embedding`. La pregunta se vectoriza como consulta. En el modo Atlas, búsqueda aproximada sobre `session_autoembed_index` con la pregunta en `query.text` |
| Híbrida | `busquedaHibridaDeHistorial` | `$rankFusion` de las dos, con el mismo peso, como `busquedaHibrida` de las fuentes |

Las tres filtran dentro de la búsqueda por `customer_id` y `expires_at > ahora`, lo vuelven a
exigir después con `$match` y no devuelven el vector. Devuelven 50 resultados de forma predeterminada y
100 como máximo, ordenados por `score`. Solo encuentran conversaciones que ya tienen título.
La semántica siempre devuelve las más cercanas, aunque ninguna se parezca mucho: el puntaje
mínimo para mostrar un resultado se decide al probar con vectores reales: 0.69 con
`voyage-4-nano` y 0.70 con `voyage-4` en el perfil `atlas`.

La búsqueda usa solo el título, no el texto de todos los mensajes: es lo que el operador ve
en la lista, y así cada conversación tiene un solo vector.

Ejemplo del perfil `local`. En Atlas el documento no lleva el vector.

```json
{
  "_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "created_at": "2026-12-10T23:41:07Z",
  "expires_at": "2027-01-09T23:44:52Z",
  "event_version": 2,
  "last_seq": 4,
  "title_embedding": [0.0213, -0.0087, "… 1024 números"],
  "metadata": { "principal_name": "ana.operadora", "customer_id": 7, "title": "¿Dónde está el pedido WM-0016?" }
}
```

## Colección `session_event`

La bitácora de la conversación. Un documento por evento: un mensaje del operador, una
respuesta del copiloto, el resultado de una herramienta, una compactación o un turno
fallido, además de las marcas de revisión, conexión y cancelación. **Solo se agregan eventos**. El contenido de un evento no se modifica ni se borra mientras su
conversación exista.

La única excepción es `expires_at`. No es parte del evento de Spring AI: es un campo de
almacenamiento que este modelo agrega para que MongoDB borre los eventos junto con su
conversación. En cada turno se mueve a la misma fecha en todos los eventos de la
conversación. Identificador, orden, tipo, texto, `payload` y `metadata` no cambian nunca;
la prueba `06` lo comprueba.

¿Por qué no dejar los eventos sin fecha? Spring AI borra las sesiones caducadas con una
tarea programada (`deleteExpiredSessions`), y en SQL los eventos se van en cascada. MongoDB
no borra en cascada: un índice TTL solo mira la fecha de cada documento. Por eso cada evento
lleva la fecha de su conversación. El costo es una actualización por evento en cada turno,
que es pequeño: una conversación tiene decenas de eventos.

| Campo | Tipo | Oblig. | Notas |
|---|---|:-:|---|
| `_id` | texto | sí | Identificador del evento, único entre todas las conversaciones |
| `session_id` | texto | sí | `_id` de su conversación |
| `seq` | entero largo | sí | Orden dentro de la conversación: 1, 2, 3… |
| `timestamp` | fecha y hora | sí | |
| `event_type` | texto | sí | `MESSAGE`, `COMPACTION` u otro tipo de Spring AI. La aplicación agrega `TURN_FAILED`, `TURN_CANCELLED`, `MEMORY_REVIEWED`, `AGENT_CONNECTED` y `AGENT_DISCONNECTED`. |
| `message_type` | texto | no | `USER`, `ASSISTANT`, `SYSTEM` o `TOOL`; solo si el evento lleva un mensaje |
| `message_content` | texto | no | Texto del mensaje, en su propio campo. Así la búsqueda de Spring AI dentro de una conversación (`searchEvents`) no abre el `payload`. No tiene índice propio: la búsqueda se acota por conversación con `evento_orden` |
| `payload` | objeto | sí | Partes del mensaje, llamadas y resultados de herramientas o texto de conexión. Aplican los límites sobre la entrada libre que se explican más abajo |
| `metadata.turn_id` | texto | no | El mismo en todos los eventos de un turno: pregunta, herramientas y respuesta |
| `metadata.search_type` | texto | no | `text`, `semantic` o `hybrid`: el tipo de búsqueda del turno (RF-23) |
| `metadata.sources` | arreglo de cadenas | no | Fuentes **citadas** en la respuesta, como `_id` de `faq` o `policy` |
| `metadata.retrieved` | arreglo de objetos | no | Fuentes **consultadas**, se hayan citado o no. Cada una: `id`, `collection`, `rank_text` y `rank_semantic` (posición en cada búsqueda; 0 si no salió), `status` y `last_verified` |
| `metadata.memory_ids` | arreglo de cadenas | no | Memorias del cliente que se usaron en la respuesta |
| `metadata.agent_connection` | booleano | no | Vale `true` en el saludo y la despedida. El texto se encuentra en `payload.texto`. |
| `metadata.memory_proposal` | objeto | no | Solo en la respuesta: la memoria que propuso el copiloto, con `key` y `content`. `content` es una frase fija que escribe la aplicación, no el modelo. No cambia después; la decisión va en otro evento (ver «Decisión sobre una memoria propuesta»). Aprobado el 12 dic 2026 |
| `metadata.steps` | arreglo de objetos | no | Pasos del turno, en orden. Cada uno: `step`, `at` (fecha y hora), `status` (`ok`, `empty` o `error`), `count` y `detail` |
| `metadata.escalation` | objeto | no | `required` (sí o no), `channel` y `reason`: si el caso debe escalarse (RF-21) |
| `metadata.ui_turn` | texto (JSON) | no | Solo en la respuesta: las frases ya verificadas, con su cita, como las vio el operador. Permite mostrar los turnos anteriores con sus citas. Guarda solo las fuentes **citadas**. En un turno sin información suficiente guarda las consultadas, sin su fragmento. Se excluyen los datos personales de las vistas de pantalla. Aprobado el 11 dic 2026 |
| `metadata._ts_nanos` | entero | no | Marca técnica de `timestamp`, igual que en `session` |
| `expires_at` | fecha y hora | sí | El mismo que el de su conversación. Es el único campo que se actualiza |

Valores de `steps.step`: `short_term_memory`, `long_term_memory`, `knowledge_search`,
`order_tool`, `validity_check` y `answer`. `detail` es un texto para el operador y lleva el
folio ya ofuscado.

La raíz del documento es cerrada. `metadata` queda abierto: las claves de la tabla son las
de la aplicación, y Spring AI agrega las suyas (por ejemplo, las de una compactación).

```json
{
  "_id": "e2",
  "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "seq": 2,
  "timestamp": "2026-12-10T23:41:15Z",
  "event_type": "MESSAGE",
  "message_type": "ASSISTANT",
  "message_content": "Va retrasado; la entrega estimada ya venció.",
  "payload": { "parts": [{ "type": "text", "text": "Va retrasado; la entrega estimada ya venció." }] },
  "metadata": {
    "turn_id": "t1",
    "search_type": "hybrid",
    "sources": ["POL-ENVI-004#1"],
    "retrieved": [
      { "id": "POL-ENVI-004#1", "collection": "policy", "rank_text": 1, "rank_semantic": 2, "status": "active", "last_verified": "2026-12-10" },
      { "id": "FAQ-COMP-011", "collection": "faq", "rank_text": 0, "rank_semantic": 1, "status": "activo", "last_verified": "2026-12-10" }
    ],
    "steps": [
      { "step": "short_term_memory", "at": "2026-12-10T23:41:08Z", "status": "empty", "count": 0 },
      { "step": "order_tool", "at": "2026-12-10T23:41:10Z", "status": "ok", "count": 1, "detail": "Pedido WM-••16: 1 pedido encontrado" },
      { "step": "knowledge_search", "at": "2026-12-10T23:41:12Z", "status": "ok", "count": 2 },
      { "step": "validity_check", "at": "2026-12-10T23:41:12Z", "status": "ok", "detail": "Fuentes vigentes, verificadas el 2026-12-10" }
    ],
    "escalation": { "required": false }
  },
  "expires_at": "2027-01-09T23:44:52Z"
}
```

Los cuatro campos `event_type`, `message_type`, `message_content` y `payload` son la forma en
que Spring AI guarda un evento en su almacén SQL. Este modelo la conserva. El contenido
exacto de `payload` lo define Spring AI (`SessionEventCodec`): las partes del mensaje, con
las llamadas a herramientas, sus resultados y el razonamiento firmado por el proveedor. Ese
razonamiento se guarda pero no se muestra al operador.

**El rastro de RF-10 sale de aquí.** Está en `metadata` del evento de la respuesta: los
pasos con su hora y su estado, las fuentes consultadas y las citadas, el origen de cada
fuente en la búsqueda híbrida, su vigencia, las memorias usadas y si el caso se escala.
`eventosDeTurno` reúne los eventos de un turno por su `turn_id`. No hace falta otra
colección.

### Sin datos personales en la bitácora

Spring AI guarda en `payload` el resultado completo de cada herramienta. Si una
herramienta devolviera nombre, correo, teléfono o dirección, quedarían copiados en MongoDB
y, además, viajarían al modelo de lenguaje. Por eso la regla se aplica antes, en el origen:

- Las herramientas del modelo solo usan las consultas `cop_*` de
  `data-models/postgresql-model/04-consultas-copiloto.sql`. Traen datos del pedido y el
  `cliente_id`, sin datos de contacto ni dirección.
- Los datos personales que ve el operador salen de las consultas `pan_*`, directo de
  PostgreSQL a la pantalla. No pasan por el modelo ni por MongoDB.
- Lo que el operador escribe en su pregunta sí se guarda tal cual. Si escribe un dato
  personal, queda en la conversación y se borra con ella a los 30 días.

MongoDB no puede reconocer un nombre dentro de un texto: esta regla la cumple la
aplicación (RF-28). El validador sí rechaza cualquier campo extra en `customer_memory`,
por ejemplo un correo.

### Saludo y despedida del agente

En RF-52 y RF-53, [ConversacionMemoriaService](../../src/main/java/cloud/bigfito/rag/service/memoria/ConversacionMemoriaService.java)
registra `AGENT_CONNECTED` y `AGENT_DISCONNECTED` sin mensaje de usuario ni turno adicional.
Al recargar, la interfaz recupera el texto validado de ambos eventos. La despedida marca
la conversación como cerrada. Estos eventos quedan fuera del contexto del modelo.
El [diagrama](modelo-memoria.html) resume los campos principales. La tabla anterior detalla
también `metadata.agent_connection`, `metadata.memory_proposal` y `metadata.ui_turn`.

### La vista activa

Lo que se envía al modelo no es siempre la bitácora completa. Cuando una conversación
crece, Spring AI la compacta: agrega un evento `COMPACTION` que nombra, por su
identificador, los eventos con los que empieza la vista. Nada se borra ni se edita.

- Sin compactación, la vista es toda la bitácora.
- Con compactación, la vista son los eventos que nombra la más reciente, en ese orden, y
  después todo lo agregado desde ella.

`vistaActiva` hace esa lectura y `ultimosEventos` lee el registro completo. El índice
`evento_compactacion` encuentra la compactación más reciente.

La ventana aprobada: cuando la vista pasa de 20 turnos, se compacta y conserva los 10 más
recientes, sin resumen hecho por el modelo (`TurnCountTrigger` y
`WindowCompactionStrategy`). Un turno es una pregunta del operador con sus herramientas y su
respuesta. Los dos valores van en `application.yml`. La compactación corre al terminar el
turno y no cuesta llamadas a Claude.

### Turno cancelado

En RF-63, `marcarPreguntaCancelada` conserva una sola copia de la pregunta y agrega
`TURN_CANCELLED` con el mismo `turn_id`, `metadata.cancelled = true` y
`metadata.mark = pregunta_cancelada`. Si la pregunta aún no se había guardado, se añade
con esas marcas en el mismo lote. El operador puede identificar el turno cancelado
al recargar. La actividad transitoria del flujo SSE no se guarda como conversación.

### Turno fallido

La pregunta se guarda antes de llamar al modelo. Si el modelo falla (error, rechazo,
respuesta cortada o tiempo agotado), no se guarda ninguna respuesta: se agrega un evento
`TURN_FAILED` con el mismo `turn_id` de la pregunta. Así la bitácora dice qué pasó, sin
inventar una respuesta.

- No lleva `message_type` ni `message_content`: no es un mensaje y no se envía al modelo.
- `payload.reason` dice el motivo, sin detalles técnicos: `model_error`, `refusal`,
  `truncated` o `timeout`.
- `metadata.steps` termina con el paso `answer` en `error`, para el rastro (RF-10).
- Se escribe con `agregarEventos`, como cualquier otro evento.

El validador no cambia: `event_type` ya admite cualquier texto.

```json
{
  "_id": "e5",
  "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "seq": 5,
  "timestamp": "2026-12-10T23:46:03Z",
  "event_type": "TURN_FAILED",
  "payload": { "reason": "timeout" },
  "metadata": {
    "turn_id": "t3",
    "steps": [
      { "step": "knowledge_search", "at": "2026-12-10T23:45:01Z", "status": "ok", "count": 4 },
      { "step": "answer", "at": "2026-12-10T23:46:03Z", "status": "error", "detail": "El copiloto no respondió a tiempo" }
    ]
  },
  "expires_at": "2027-01-09T23:46:03Z"
}
```

### Decisión sobre una memoria propuesta

Cuando el operador aprueba o descarta la propuesta de un turno (RF-04), se agrega un evento
`MEMORY_REVIEWED` con el mismo `turn_id` de la respuesta.

- No lleva `message_type` ni `message_content`: no es un mensaje y nunca se envía al modelo.
- `payload.decision` es `approved` o `discarded`.
- La memoria aprobada se guarda en `customer_memory`. Repetir la misma decisión no la duplica.

El validador tampoco cambia.

```json
{
  "_id": "e7",
  "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
  "seq": 7,
  "timestamp": "2026-12-10T23:47:30Z",
  "event_type": "MEMORY_REVIEWED",
  "payload": { "decision": "approved" },
  "metadata": { "turn_id": "t4" },
  "expires_at": "2027-01-09T23:47:30Z"
}
```

### Dos escrituras a la vez

Si dos peticiones escriben en la misma conversación, la segunda no debe sobrescribir los cambios de la primera.
Quien escribe indica la versión que leyó:

1. Actualiza `session` solo si `event_version` sigue siendo la que leyó. En esa misma
   operación sube la versión, reserva los números de orden y mueve la caducidad.
2. Si nadie más escribió, inserta los eventos con los números reservados.
3. Mueve la caducidad de los eventos anteriores de la conversación a la misma fecha.

Si en el paso 1 la versión ya cambió, no escribe nada y devuelve "falso".

Un índice único sobre `session_id` y `seq` impide dos eventos con el mismo orden. Los tres
pasos van dentro de una transacción: o se escriben todos o ninguno. `agregarEventos` ya lo
hace así.

Spring AI guarda la pregunta sin comprobar la versión. Por eso la aplicación atiende un
solo turno a la vez por conversación: si llega otra pregunta mientras un turno está en
curso, la rechaza con 409 sin escribir nada. Ese control se aplica en la única instancia de la
aplicación (RF-36).

## Colección `customer_memory`

Un documento por memoria aprobada. Tiene la misma forma que `faq` y `policy`: `content`,
`metadata` y el vector.

| Campo | Tipo | Oblig. | Notas |
|---|---|:-:|---|
| `_id` | texto | sí | |
| `content` | texto | sí | Lo que se recuerda, en una frase. De él se calcula el vector |
| `memory_embedding` | arreglo de 1024 números | solo en local | `voyage-4-nano`, calculado sobre `content` con el prefijo de documento (`Represent the document for retrieval: `). En el modo Atlas no se calcula: el validador lo admite sin exigirlo y Atlas vectoriza `content` con `voyage-4` |
| `metadata.customer_id` | entero largo | sí | `cliente_id` de PostgreSQL, mayor que cero |
| `metadata.kind` | texto | sí | `fact`: dato o preferencia. `summary`: resumen de una conversación |
| `metadata.key` | texto | solo en `fact` | Qué dato es, por ejemplo `return_preference`. Uno por cliente |
| `metadata.session_id` | texto | sí | Conversación en la que se propuso |
| `metadata.approved_by` | texto | sí | Operador que aprobó guardarla |
| `metadata.approved_at` | fecha y hora | sí | |
| `metadata.last_used_at` | fecha y hora | sí | Se renueva cuando la memoria se usa en una respuesta |
| `metadata.expires_at` | fecha y hora | sí | 12 meses después de `last_used_at` |

Ejemplo del perfil `local`. En Atlas el documento no lleva el vector.

```json
{
  "_id": "m1",
  "content": "Prefiere devolver en la tienda.",
  "metadata": {
    "customer_id": 7,
    "kind": "fact",
    "key": "return_preference",
    "session_id": "9f2c6a1e-5b7d-4c13-8a40-2e6f0d3b7c11",
    "approved_by": "ana.operadora",
    "approved_at": "2026-12-10T23:44:52Z",
    "last_used_at": "2026-12-10T23:44:52Z",
    "expires_at": "2027-12-10T23:44:52Z"
  },
  "memory_embedding": ["… 1024 números …"]
}
```

- **Datos (`fact`).** Cada uno tiene una clave y un cliente solo puede tener un dato por
  clave. Guardar otro con la misma clave reemplaza al anterior, en una sola operación. Así se
  cumple el criterio de RF-04: cada memoria tiene alcance (el cliente), clave y fecha.
- **Solo preferencias que una política permite.** El ejemplo es una preferencia válida: en
  los países con tienda, el cliente elige devolver en tienda o por paquetería (H-029). El
  medio de reembolso, en cambio, no se elige: vuelve al método de pago original (H-034).
- **Resúmenes (`summary`).** No llevan clave y un cliente puede tener muchos.
- **Solo lo aprobado.** La propuesta del copiloto se conserva en la conversación. La memoria se
  crea cuando el operador la aprueba, y guarda quién la aprobó.
- **Sin datos de contacto.** El cliente se identifica solo por `customer_id`. Nombre, correo
  y teléfono siguen en PostgreSQL. El documento es cerrado: el validador rechaza cualquier
  campo que no esté en la tabla.

## Cómo se usa en un turno

1. El operador identifica al cliente y pulsa **Conectar agente**. El servidor revalida al cliente
   en PostgreSQL antes de generar el saludo y crear la conversación. Si no puede confirmarlo, el agente sigue desconectado.
2. El operador escribe la pregunta.
3. La aplicación lee de `session_event` la vista activa de la conversación.
4. Busca en `customer_memory` hasta 50 memorias vigentes de ese cliente y filtra por relevancia.
5. En el recorrido documental, busca en `faq` y `policy` con el tipo de búsqueda elegido.
   [CopilotoService](../../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
   responde localmente a las intenciones de cortesía, capacidades o aclaración y a la
   petición de recuerdo sin mensajes previos cuando hay memoria conversacional.
   En estos casos registra el turno local sin buscar en el corpus ni ejecutar los pasos 6 y 7 del recorrido con modelo.
6. Agrega la pregunta a la bitácora y llama al modelo con todo ese contexto.
7. Agrega las llamadas a herramientas y la respuesta con su rastro, y renueva la caducidad
   de las memorias usadas. «Usadas» son las que quedan en `metadata.memory_ids` de la
   respuesta. Una memoria que solo se recuperó, sin usarse, no se renueva. Si el modelo
   falló, agrega en su lugar el evento `TURN_FAILED`.
8. Si la vista pasa de 20 turnos, la compacta.
9. Si el copiloto propone recordar algo y el operador lo aprueba, se guarda en
   `customer_memory`.

## Búsqueda de memorias

`$vectorSearch` sobre `memory_embedding`, con filtro por `customer_id` y `expires_at > ahora`.
La pregunta del turno se vectoriza con el prefijo de consulta
(`Represent the query for retrieving supporting documents: `), siguiendo el mismo contrato de
[MODELO-DATOS-MONGODB.md](MODELO-DATOS-MONGODB.es.md). Es una búsqueda exacta (`exact: true`),
no aproximada: un cliente tiene pocas memorias y el filtro deja muy pocos candidatos, así que
comparar contra todos es rápido y no deja ninguno fuera.

En el modo Atlas, la pregunta se envía en NFC en `query.text` a `memory_autoembed_index`, y
Atlas la vectoriza con `voyage-4`. La búsqueda es aproximada, con `numCandidates` de al menos
100: cada cliente tiene pocas memorias y 100 candidatos las cubren. El puntaje mínimo es 0.68.

El filtro por cliente va dentro de la búsqueda y se refuerza después con `$match`: una memoria
de otro cliente o ya caducada nunca llega a compararse ni a devolverse. `renovarUso` exige
igualmente `customer_id` y vigencia para impedir extender memorias ajenas o ya vencidas.

## Caducidad y eliminación

| Qué | Cuándo se borra | Cómo |
|---|---|---|
| Conversación y sus eventos | 30 días después del último mensaje | Índice TTL sobre `expires_at` en las dos colecciones |
| Memoria del cliente | 12 meses después de su último uso | Índice TTL sobre `metadata.expires_at` |
| Memoria de un cliente | A petición autorizada (POL-PRIV-003) | [RF-33](../../docs/guia-tecnica.es.md#-eliminar-los-datos-de-un-cliente) coordina la transacción en session, session_event y customer_memory. Verifica el comprobante, los índices y el bloqueo. Excluye operadores en usuario de MongoDB y datos comerciales de PostgreSQL, accesibles solo en lectura mediante 6 vistas SQL. |

En cada turno, la caducidad de la conversación y la de todos sus eventos se mueven a la
misma fecha. Los índices TTL de las dos colecciones actúan por separado. Un evento
puede permanecer físicamente después de que se borre su sesión hasta que pase el barrido.

Como el monitor TTL de MongoDB se ejecuta en segundo plano (~60 s) y no borra en el milisegundo
exacto del vencimiento, todas las operaciones de lectura y escritura de
[05-consultas-memoria.js](05-consultas-memoria.js) exigen además `expires_at > ahora`. Así la
aplicación nunca lee ni resucita una conversación o memoria cuyo plazo ya expiró. El script 05 coordina el borrado en los perfiles local y atlas, ensayados solo en copias aisladas.
Sus consultas vectoriales locales y [06-prueba-memoria.js](06-prueba-memoria.js) corresponden al laboratorio.

**Datos sensibles.** La memoria de largo plazo debe excluir datos de salud y de pago. La base de datos no
puede reconocer el significado de un texto: esta regla la aplican las reglas del agente
(RF-20), que no propone esos datos, y el operador, que no los aprueba.

## Índices

Los crea [04-memoria-colecciones-e-indices.js](04-memoria-colecciones-e-indices.js). Los dos índices vectoriales de la tabla se crean solo en el modo `local` de `WELLMART_VECTOR_MODE`.

| Colección | Índice | Para qué |
|---|---|---|
| `session` | `session_caducidad`, TTL sobre `expires_at` | Borrar la conversación caducada |
| `session` | `session_cliente`: `customer_id` + `created_at` | Conversaciones de un cliente; solo indexa las que tienen cliente |
| `session` | `session_operador`: `principal_name` + `created_at` | Conversaciones de un operador |
| `session` | `session_text_index`: de texto, español, sobre `title`; filtros `customer_id` y `expires_at` | Buscar en el historial por palabras del título |
| `session` | `session_vector_index` (solo `local`): vectorial, 1024, coseno, filtros `customer_id` y `expires_at` | Buscar en el historial por el sentido del título |
| `session_event` | `evento_orden`: `session_id` + `seq`, único | Leer la bitácora en orden e impedir dos eventos con el mismo orden |
| `session_event` | `evento_caducidad`, TTL sobre `expires_at` | Borrar eventos vencidos por su propio índice |
| `session_event` | `evento_compactacion`: `session_id` + `seq`, solo eventos `COMPACTION` | Encontrar la compactación más reciente, de donde parte la vista activa |
| `customer_memory` | `memoria_caducidad`, TTL sobre `metadata.expires_at` | Borrar la memoria sin uso |
| `customer_memory` | `memoria_dato_unico`: `customer_id` + `key`, único, solo en `fact` | Un dato por cliente y clave |
| `customer_memory` | `memoria_cliente`: `customer_id` + `kind` + `approved_at` | Listar y borrar las memorias de un cliente |
| `customer_memory` | `memory_vector_index` (solo `local`): vectorial, 1024, coseno, filtros `customer_id`, `kind` y `expires_at` | Recuperar memorias vigentes del cliente por significado |

En Atlas, `WELLMART_VECTOR_MODE=atlas_autoembed` crea dos índices `autoEmbed` con `voyage-4`, sin
tocar `session_vector_index` ni `memory_vector_index`. La fase B9 de la
[Subfase B](../../migration/SUBFASE-B-PLAN.es.md) retiró esos dos de `wellmart`; el laboratorio local los conserva.

| Colección | Índice | Para qué |
|---|---|---|
| `session` | `session_autoembed_index`: `autoEmbed` sobre `metadata.title`, filtros `customer_id` y `expires_at` | Buscar en el historial por el sentido del título, en el modo Atlas |
| `customer_memory` | `memory_autoembed_index`: `autoEmbed` sobre `content`, filtros `customer_id`, `kind` y `expires_at` | Recuperar memorias vigentes del cliente, en el modo Atlas |

Las tres colecciones tienen un validador `$jsonSchema` en modo estricto. Entre otras cosas,
rechaza una conversación sin operador, una memoria sin operador que la apruebe, un dato sin
clave, un vector que no tenga 1024 dimensiones, un número de cliente que no sea un entero
largo positivo, un paso del rastro con un estado que no existe y cualquier campo fuera del
modelo en la raíz de las tres colecciones o en los metadatos de `customer_memory`. En el modo
Atlas, el validador de `customer_memory` admite una memoria sin `memory_embedding`.

## Scripts

Antes de ejecutar `06`, comprueba que `WELLMART_PRUEBA_DB` apunta a una base desechable y
exclusiva (`wellmart_prueba` de forma predeterminada). El script la elimina al empezar y al terminar.
Usa el rol restringido `wellmart_pruebas` y evita ejecuciones simultáneas.

| Archivo | Qué hace |
|---|---|
| [04-memoria-colecciones-e-indices.js](04-memoria-colecciones-e-indices.js) | Crea las tres colecciones con sus validadores y sus índices. Se puede repetir: no borra documentos |
| [05-consultas-memoria.js](05-consultas-memoria.js) | Define las operaciones de memoria como funciones. No ejecuta nada |
| [06-prueba-memoria.js](06-prueba-memoria.js) | Prueba todo en la base desechable `wellmart_prueba` y la borra. Tarda cerca de un minuto |
| [07-usuarios-y-roles.js](07-usuarios-y-roles.js) | Crea el usuario de la aplicación (`wellmart_app`), el de las pruebas (`wellmart_pruebas`) y el del alta de operadores (`wellmart_alta`), con privilegios mínimos |
| [modelo-memoria.html](modelo-memoria.html) | Diagrama interactivo de las tres colecciones y de `usuario`. [Fuente editable](../../docs/diagramas/modelo-memoria.erd.json) |

```text
mongosh "<uri>" 04-memoria-colecciones-e-indices.js
mongosh "<uri>" 06-prueba-memoria.js
```

## Qué está comprobado y qué no

Comprobado en MongoDB Community 9.0.8 con mongot 1.79.1:

- `04` se ejecuta dos veces sin error, junto con `01`, y deja consultables sus tres índices de
  búsqueda.
- `06` pasa sus 66 comprobaciones. Entre ellas: una escritura con versión vieja no escribe
  nada; un turno posterior no cambia un evento ya escrito; una conversación o memoria ya
  caducada no puede leerse ni resucitarse aunque siga en disco antes del barrido TTL; la
  búsqueda y la renovación nunca tocan memorias de otro cliente; un dato con la misma clave
  reemplaza al anterior; el rastro de un turno se reúne por su `turn_id`; y MongoDB borra por
  sí solo una conversación caducada con sus eventos.
- Las 16 comprobaciones del historial (RF-30): el título se pone una sola vez; las tres
  búsquedas encuentran lo esperado y nunca devuelven conversaciones de otro cliente,
  caducadas ni sin título; la híbrida pone primero la que sale en las dos búsquedas.
- El [caso S05 de 7A](../../docs/historico/pruebas-7a/progreso/informe-7A-b5e9204-01.es.md)
  confirmó las 66 comprobaciones de `06` con el rol restringido `wellmart_pruebas`
  sobre `wellmart_prueba` (RF-09), incluidas las del historial.
- Con el usuario `wellmart_app` se puede crear una conversación, agregar eventos, guardar y
  buscar memorias y eliminar los datos de un cliente. No se puede escribir en `faq` ni en
  `policy`, ni borrar colecciones, ni crear índices, ni cambiar validadores.
- El almacén de Spring AI (`MongoSessionRepository`) cumple las 57 comprobaciones del contrato de
  Session Memory con estas colecciones, y la compactación conserva la vista activa.
- Los puntajes mínimos se midieron con vectores reales de `voyage-4-nano`: 0.69 para buscar en el
  historial (RF-30) y 0.66 para usar una memoria en un turno (RF-04). Van en `application.yml`.
- `FiltroPrivacidadMemoria` revisa cada texto antes de proponerlo o guardarlo. Rechaza 15 de las
  597 oraciones de las FAQ y políticas vigentes, todas por datos de salud. Ningún filtro es
  completo: la revisión del operador es la última medida de protección.
