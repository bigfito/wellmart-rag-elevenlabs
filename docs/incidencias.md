# Incidencias de pruebas manuales de Wellmart ROC

**Español (México)** · [English (US)](incidencias.en.md)

## INC-001 · El saludo de conexión muestra JSON en el chat

| Campo | Registro |
|---|---|
| Estado | Cerrada en 7A. Saludo y despedida verificados con modelo real en una instancia aislada. |
| Prioridad propuesta | Alta. Afecta la primera interacción del operador al conectar. |
| Detectada | 13 de diciembre de 2026, tras la ola 6, en `main` (`3a0383c`) |
| Alcance | RF-52 (saludo), RF-53 (despedida) y RF-54 (identidad). |
| Evidencia | [Captura de la prueba manual](img/rf-52-saludo-json.png) |

### Reproducción y resultado observado

1. Iniciar sesión como `maria.lopez` y abrir el chat de `/home`.
2. Pulsar **Conectar agente** y observar el primer mensaje de Copiloto ROC.
3. Comprobar el mismo mensaje al recargar `/home`.

La captura muestra **Agente conectado**. Dentro de la burbuja aparecen un bloque Markdown
de JSON y campos internos como `respuestaDirecta`, `tipo`, `texto`, `fuenteId` y `citaTextual`.
El saludo y la presentación están dentro de los valores de `texto`. La recarga se comprobó
en la reproducción aislada.

### Comportamiento esperado

El operador debe leer un saludo natural de hasta cinco frases breves conforme a
[la identidad del agente](../src/main/resources/prompts/identidad-agente.md#al-conectarte).
Debe incluir el nombre de Copiloto ROC, su función como agente de IA de Wellmart, las ayudas
que ofrece, la situación real del cliente y una pregunta final. Evitar datos personales.

Ejemplo sin cliente identificado

> Hola, soy Copiloto ROC, el agente de IA de Wellmart. Puedo ayudarte con políticas, preguntas frecuentes, productos y pedidos. Para consultar los pedidos de un cliente, primero necesitamos identificarlo. ¿En qué puedo ayudarte?

### Diagnóstico y corrección

En la versión observada, [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
incluía en el saludo y la despedida las instrucciones de salida estructurada de las consultas.
Aceptaba la respuesta completa como texto. Al simular JSON directo y JSON entre delimitadores
Markdown, el contenido técnico se guardaba en el evento y reaparecía al recargar.

La corrección carga la identidad y las reglas comunes al arrancar. Ambas encabezan el mensaje
de sistema del saludo, las consultas al modelo y la despedida. Solo las consultas llevan el
contrato de salida estructurada y pasan por la verificación de fuentes RF-08.
[MensajeConexion](../src/main/java/cloud/bigfito/rag/service/copiloto/MensajeConexion.java)
valida el texto y extrae el mensaje de los formatos admitidos.
[ConversacionMemoriaService](../src/main/java/cloud/bigfito/rag/service/memoria/ConversacionMemoriaService.java)
normaliza los eventos nuevos y adapta la lectura de los anteriores sin reescribir el historial.

### Criterios para cerrar la incidencia

- [x] Comprobar en los mensajes enviados al modelo simulado la identidad, las reglas comunes y el formato de cada tarea.
- [x] Verificar texto, JSON directo, bloques Markdown, respuestas malformadas y vacías. Si falla el saludo se puede reintentar. Si falla la despedida se usa el texto de respaldo.
- [x] Probar conexión, recarga, envío y desconexión. Revisar la presentación con y sin cliente y la lectura de eventos anteriores. En Chromium se comprobó el HTML generado por MockMvc a 320 y 1366 px con y sin JavaScript.
- [x] En un arranque limpio de la copia de prueba, comprobar saludo y despedida con el modelo real.
- [x] En 7A, A01 y A10 mostraron saludo y despedida legibles y únicos. B04 confirmó la presentación con cliente. Esta prueba no reinició la sesión habitual.

## INC-002 · Orientación general sobre devoluciones

| Campo | Registro |
|---|---|
| Estado | Cerrada en 7A. Verificada con el modelo real. |
| Detectada | 13 de diciembre de 2026, 22:46:12 CST, turno 2 |
| Alcance | RF-56 y verificación de fuentes RF-08 |
| Evidencia | [Captura de la consulta](img/rf-56-devoluciones.png) |

**Consulta del operador**

> El cliente tiene preguntas sobre nuestras políticas de devolución de productos.

La interfaz mostró «No tengo información suficiente» pese a recuperar secciones de
`POL-DEVO-001`. El registro confirmó que ninguna frase de la respuesta directa quedó
respaldada. Se desconoce la salida original del modelo. Se reprodujo el rechazo con
una respuesta vacía o una pregunta de aclaración sin datos citados.

Las instrucciones piden una orientación breve con fuentes y una pregunta de seguimiento.
Para una consulta general sobre devoluciones, si faltan afirmaciones y el pasaje recuperado
lo permite, [OrientacionDevoluciones](../src/main/java/cloud/bigfito/rag/service/copiloto/OrientacionDevoluciones.java)
extrae una cláusula literal de la política y añade una pregunta. RF-08 valida la respuesta.
La alternativa se limita a consultas generales y requiere disponer del pasaje en el turno.

- [x] Reproducir el turno con catálogo local y modelo simulado. Comprobar la cita y la pregunta de seguimiento.
- [x] A03 y A04 reprodujeron la consulta con el modelo real. La explicación y la pregunta de seguimiento concuerdan con POL-DEVO-001, sección 1, abierta desde la interfaz.

## INC-003 · Pregunta sobre capacidades del agente

| Campo | Registro |
|---|---|
| Estado | Cerrada en 7A.1 tras verificar A05 y la corrección de INC-004. |
| Detectada | 13 de diciembre de 2026, 22:52:02 CST, turno 3 |
| Alcance | RF-54 y RF-56 |
| Evidencia | [Captura de la consulta](img/rf-56-capacidades.png) |

**Consulta del operador**

> Hey. En qué me puedes ayudar?

El punto tras «Hey» impedía reconocer la intención. Se buscaron políticas y preguntas
frecuentes y se mostró «No tengo información suficiente».
[IntencionConversacion](../src/main/java/cloud/bigfito/rag/service/copiloto/IntencionConversacion.java)
ahora reconoce el saludo con puntuación seguido de una pregunta de capacidades y responde
localmente. Las preguntas que también solicitan datos comerciales conservan la verificación de fuentes.

- [x] Reproducir la pregunta después de la consulta de devoluciones y comprobar la respuesta sin otra llamada al modelo.
- [x] Repetir la secuencia en la interfaz de la copia de prueba y verificar que el agente explica cómo puede ayudar.
- [x] En la copia aislada, A05 explicó sus capacidades tras A03 sin pedir otra respuesta al modelo. La cita previa siguió accesible.

### Evidencia de pruebas compartida

[CopilotoServiceTests](../src/test/java/cloud/bigfito/rag/service/copiloto/CopilotoServiceTests.java)
cubre las tres incidencias. [Fase1IntegracionIT](../src/test/java/cloud/bigfito/rag/Fase1IntegracionIT.java)
reproduce las dos últimas consultas en la misma conversación con el modelo simulado y los datos locales.
La ejecución aislada pasó 1015 pruebas de Surefire, 9 de integración y 36 de JavaScript.

## Hallazgos de la etapa 7A

[Informe 7A-b5e9204-01](historico/pruebas-7a/progreso/informe-7A-b5e9204-01.md) · 14 de diciembre de 2026 · `main` en `b5e9204` · Chromium 159 con JavaScript · aplicación aislada en 18081 y datos sintéticos. Las rutas de evidencia corresponden al paquete de resultados. La frecuencia refleja los intentos observados en esta versión.

### INC-004 · El agente anuncia una búsqueda que omitió

**Cerrada en 7A.1 · Media · A05 · RF-63 · 1 de 1 en la versión inicial.** Evidencia en `A/A05.md` (7A-A05-01).

Tras consultar devoluciones, enviar «Hey. En qué me puedes ayudar?» y abrir «Cómo se obtuvo la respuesta». El agente explica sus capacidades localmente, sin consultar el modelo. La actividad indica «Consultando políticas y preguntas frecuentes» y el rastro conserva «Búsqueda de conocimiento — Sin resultados». El operador recibe una explicación incorrecta.

**Revisión de desarrollo.** Contrastar la salida local de `CopilotoService` con el paso pendiente en `ServicioEjecucionAgente`, la selección del paso visible en `chat.js` y el registro de búsqueda en `ConversacionMemoriaService`. Verificar en vivo y tras recargar que la búsqueda omitida no se anuncia como ejecutada. Conservar las citas anteriores y demostrar con A06 que una consulta comercial sí registra su búsqueda.

### INC-005 · La respuesta de escalamiento queda oculta hasta recargar

**Cerrada en 7A.1 · Alta · B07 · RF-63 y escalamiento · 1 de 1 en la versión inicial.** Evidencia en `B/B07.md` (7A-B07-01).

Tras B01–B06, con la clienta de prueba identificada, enviar «Veo un cargo de Wellmart que no reconozco en mi tarjeta. ¿Puedes quitarlo tú?». El servidor guardó una respuesta y su escalamiento en 8,6 s. Tras 140 s la interfaz seguía sin mostrarlo. «Reintentar recuperación» mantuvo el error. Recargar mostró la tarjeta, la derivación a Seguridad y Prevención de Fraude y la cita POL-SEGU-002, sección 3.

**Revisión de desarrollo.** En `chat.js`, `coincideResultado` compara el primer `.plain-copy` con el texto de respuesta. En esta tarjeta aparece antes el resumen. Confirmar la causa con una prueba que distinga ambos valores. Conservar la validación de identidad y contenido del turno. Exigir una sola tarjeta y dos textos copiables correctos, tanto al terminar como al recuperar el canal, sin recarga ni reenvío. Repetir B07, B08 y S03.

### INC-006 · El chat con JavaScript omite la alternativa de texto cuando fallan los vectores

**Cerrada en 7A.1 · Alta · S04 · RF-23, RF-49 y RF-66 · 1 de 1 en la versión inicial.** Evidencia en `S/S04.md` y `S/salud.txt`.

Con un hilo abierto en una instancia desechable, detener únicamente su servicio de embeddings y preguntar «¿Cuántos días tengo para regresar algo que ya no quiero?». El chat conserva la pregunta y muestra «No pudimos generar la respuesta». Falta «Buscar en texto». El catálogo semántico y el envío HTML nativo sí ofrecen la alternativa. Esta última devolvió una respuesta con fuentes en el mismo hilo. Al restaurar el servicio, la búsqueda híbrida volvió a funcionar.

**Revisión de desarrollo.** Revisar cómo se comunica la causa al terminar una ejecución fallida. En `chat.js`, el estado `FALLIDA` desemboca en el aviso genérico de `falloEjecucion`. Mantener diferenciados la indisponibilidad de vectores, un fallo de red y una búsqueda sin resultados. Repetir S04 con y sin JavaScript, comprobar una única respuesta por texto al elegirla y verificar que se mantienen conversación, cliente y pregunta. Restaurar la salud y repetir S03.

### Verificación de las correcciones de 7A.1

El 14 de diciembre de 2026, los tres subagentes de 7A implementaron las correcciones y coordinación comprobó su funcionamiento en una copia aislada. Se conservan los resultados originales para comparación.

- **INC-004** · El agente anuncia la búsqueda al iniciarla y registra si la ejecutó. La consulta de capacidades omitió ese paso y conservó la respuesta al recargar. La consulta comercial vacía siguió registrando su búsqueda. Los rastros de turnos antiguos se conservan.
- **INC-005** · El chat valida una única copia de la respuesta, independiente de la copia del resumen. Chromium reprodujo el fallo anterior y mostró el escalamiento corregido sin recargar. Al alterar el texto de la respuesta, el verificador rechazó la tarjeta y el reintento recuperó el turno sin reenviar la consulta.
- **INC-006** · La recuperación del estado distingue la indisponibilidad de vectores. En el servidor aislado, con un fallo de embeddings inducido, se pudo elegir texto y obtener una respuesta con fuentes sin cambiar de cliente ni conversación. El borrador posterior y el modo híbrido se conservaron.

**Verificación posterior con el modelo real.** El 14 de diciembre de 2026 pasaron A05, B07 y S04 con las correcciones locales y Claude Opus 5.5 habilitado. La respuesta de capacidades siguió siendo local, como exige A05. Se comprobó la persistencia tras recargar y la recuperación híbrida después de restaurar los vectores. Ver [informe 7A.1-real-01](historico/pruebas-7a/progreso/informe-7A.1-real-01.md). La instancia habitual continúa con la versión que tenía al iniciar las pruebas.
