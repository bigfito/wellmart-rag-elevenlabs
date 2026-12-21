# RF-63 · Actividad del agente en tiempo real

[English](rf-63-actividad-agente.md) · **Español (México)**

**Cerrado · Opcional · Prioridad alta · Ola 6**

[Documento base, sección 7](wellmart-mongodb-rag-v1.docx) · [Matriz de trazabilidad](matriz-trazabilidad.es.md)

El operador de soporte puede seguir el turno en el chat. La respuesta aparece completa tras superar RF-08. RF-63 se aprobó el 13 de diciembre de 2026 y se activó como opcional en la ola 6.

**Dependencias funcionales**

RF-02, RF-03, RF-07, RF-08, RF-10, RF-24, RF-28, RF-36, RF-44, RF-49, RF-51, RF-52 y RF-53.

## Maqueta de la interfaz de chat

| Vista | Qué se puede comprobar |
|---|---|
| [Trabajando](../frontend-mockups/v2/home-actividad-trabajando.html) | La vista compacta muestra la actividad actual. |
| [Expandido](../frontend-mockups/v2/home-actividad-expandido.html) | Se distingue lo que terminó, el paso en curso y la comprobación pendiente. |
| [Actividad fallida](../frontend-mockups/v2/home-actividad-fallida.html) | Un fallo recuperable queda marcado mientras el turno continúa. |
| [Cancelado](../frontend-mockups/v2/home-actividad-cancelado.html) | La pregunta conserva su marca. Se puede volver a escribir. |
| [Reconectando](../frontend-mockups/v2/home-actividad-reconectando.html) | Se conserva el último estado confirmado mientras se recupera el canal. |

Las vistas son ejemplos estáticos con controles locales. El folio del ejemplo solo aparece en el mensaje del operador. Ninguna actividad incluye el folio.

## Flujo del turno

1. Al enviar un mensaje, el chat muestra de inmediato que el agente está trabajando.
2. El servidor ejecuta el turno y envía un evento por cada operación real, por Server-Sent Events (SSE).
3. El chat actualiza las actividades sin recargar la página.
4. La respuesta aparece **completa, después de pasar la comprobación de RF-08**.
5. Al terminar, la lista en vivo se cierra y queda el rastro de siempre, «Cómo se obtuvo la respuesta» (RF-10).

El componente tiene dos vistas. La vista **compacta** es la predeterminada y muestra solo la actividad actual. La **expandida** muestra todas con su estado. Cambiar de vista no interrumpe al agente.

Por ejemplo, el operador pregunta «¿Dónde está el pedido WM-0016 y qué puede hacer si ya se retrasó?». En la [vista expandida](../frontend-mockups/v2/home-actividad-expandido.html) se ve la consulta del pedido terminada mientras se redacta la respuesta. La comprobación aún está pendiente.

## Actividades

Se usan los identificadores del [rastro de RF-10](../src/main/java/cloud/bigfito/rag/service/memoria/ConversacionMemoriaService.java). La redacción solo se muestra en vivo.

| Actividad | Paso del rastro | Cuándo aparece |
|---|---|---|
| Leyendo la conversación | `short_term_memory` | Siempre |
| Buscando memorias del cliente | `long_term_memory` | Con cliente identificado |
| Consultando políticas y preguntas frecuentes | `knowledge_search` | Siempre que se busque |
| Redactando la respuesta | `drafting`, solo en vivo | Cuando se llama al modelo |
| Consultando pedidos o productos | `order_tool` | Solo si el modelo pide una herramienta |
| Comprobando la respuesta | `validity_check` | Cuando hay respuesta del modelo |

Los estados son `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`, `SKIPPED` y `CANCELLED`. Solo los pasos fijos pueden anunciarse como pendientes. La búsqueda de conocimiento se anuncia al comenzar. Si el agente responde localmente sin buscar, se omite también en el rastro guardado. Una búsqueda sin coincidencias conserva «Sin resultados». Una herramienta se muestra cuando el modelo la solicita. Las llamadas sucesivas se distinguen por actividad.

## Eventos del servidor

El contrato implementado incluye `AGENT_STARTED`, `AGENT_ACTIVITY`, `RESPONSE_COMPLETED`, `AGENT_COMPLETED`, `AGENT_FAILED` y `AGENT_CANCELLED`. Cada evento lleva `eventId`, `executionId`, `conversationId`, `eventType` y `timestamp` en UTC. Los de actividad añaden `activityId`, `activityType`, `status` y `message`.

```json
{
  "eventId": "12",
  "executionId": "3ef0ba01-f169-4346-85fa-8292785619dc",
  "conversationId": "a777bd64-8fe3-4f9c-a172-542a75a4f578",
  "eventType": "AGENT_ACTIVITY",
  "activityId": "knowledge_search",
  "activityType": "knowledge_search",
  "status": "COMPLETED",
  "message": "Políticas y preguntas frecuentes consultadas",
  "timestamp": "2026-12-13T16:42:05Z"
}
```

### Rutas y recuperación

Todas las rutas requieren sesión de operador. Los POST incluyen la protección CSRF. El servidor
valida el operador, la conversación y el cliente antes de permitir el acceso.

| Solicitud | Resultado |
|---|---|
| `POST /home/ejecuciones` | Recibe `consulta`, `modo`, `conversacionId` y `envioId`. Devuelve 202 con `executionId`, `conversationId`, `envioId`, `estado` y `repetido`. Un inicio nuevo indica `RUNNING`. Un duplicado activo puede indicar `EN_CURSO`. |
| `GET /home/ejecuciones/{executionId}/eventos` | Flujo SSE. Al reconectar, `Last-Event-ID` indica el último evento recibido. Con 410, consultar la ejecución por su identificador. |
| `GET /home/ejecuciones/{executionId}` | Mientras trabaja devuelve 202 con `executionId` y `estado=RUNNING`. Al finalizar devuelve 200 con `COMPLETADA`, `FALLIDA` o `CANCELADA`. Incluye `turno` si está disponible, o `marca` tras cancelar. Si fallan los vectores, devuelve `motivo=VECTORES_NO_DISPONIBLES` y `mensaje` sin turno. |
| `POST /home/ejecuciones/{executionId}/cancelacion` | Un 202 confirma la cancelación. Ante un 409 por decisión pendiente o resultado ya registrado, consultar la ejecución. Si cambió el contexto, descartar el canal anterior. |

Al iniciar, una consulta vacía devuelve 400. Un identificador de ejecución desconocido devuelve
404 en las rutas de seguimiento. Si el servidor detecta a otro operador, devuelve 403. Un cambio
de contexto, una desconexión o un turno concurrente pueden devolver 409. Si no se puede
validar la conversación en MongoDB o iniciar el trabajo, la respuesta es 503. Consulta los
[contratos de la aplicación](contratos-aplicacion.es.md) para la autenticación y los reintentos.

El chat usa `fetch` para leer eventos nombrados y consultar el estado HTTP. Un corte de red
conserva el turno. Al agotar los reintentos automáticos, **Reintentar recuperación** consulta
la misma ejecución. Al actualizar la vista, el chat verifica la conversación y compara pregunta, instante
y resultado. Si hay varias coincidencias indistinguibles, ofrece recuperar el turno y evita
atribuirle otra respuesta.

Si hay escalamiento, la tarjeta incluye dos textos copiables. Para recuperar el turno se
comprueba que exista un único texto marcado con `data-copia-respuesta` y que coincida con
el resultado de la ejecución. El resumen para el equipo de destino se copia por separado.

Cuando la búsqueda requiere vectores y el servicio falla, el GET de estado devuelve
`estado=FALLIDA`, `motivo=VECTORES_NO_DISPONIBLES` y un mensaje para el operador.
El chat ofrece **Buscar en texto**. Al elegirlo se envía la consulta original en el mismo
contexto con `modo=texto` y un `envioId` nuevo. Un borrador editado se conserva y la
siguiente consulta mantiene su modalidad habitual. Los fallos de red, del modelo y de una
búsqueda por texto no activan esta alternativa.

## Criterios de aceptación

Las marcas indican comprobaciones locales con modelo simulado. El [seguimiento de 7A](historico/pruebas-7a/progreso/INDICE.es.md) recoge los recorridos con el modelo real.

- [x] El indicador aparece al enviar, antes de que responda el servidor.
- [x] Cada actividad corresponde a una operación ejecutada. No hay actividades simuladas ni con tiempos inventados.
- [x] Se cotejaron los pasos comunes con el rastro de RF-10 en consultas reales de capacidades, políticas y pedidos. La redacción solo se muestra en vivo.
- [x] Una actividad que falla se muestra como fallida. Si el turno puede seguir, sigue.
- [x] La respuesta nunca se muestra, ni en parte, antes de pasar la comprobación.
- [x] El operador puede expandir y contraer la lista con el mouse y el teclado.
- [x] Un evento repetido no duplica una actividad.
- [x] Si se corta la conexión, el chat se reconecta y recibe los eventos que faltaron. Si ya no están disponibles, muestra el resultado guardado.
- [x] Al cancelar, no se ejecutan los pasos siguientes, la respuesta se descarta y la pregunta queda guardada con su marca.
- [x] Un segundo mensaje durante un turno se rechaza, como hasta ahora.
- [x] Un operador no puede escuchar ni cancelar la ejecución de otro.
- [x] Los eventos no llevan datos personales, folios, contenido de herramientas, consultas, instrucciones ni razonamiento del modelo.
- [x] Sin JavaScript, enviar sigue funcionando con recarga de página.
- [x] Funciona desde 320 px de ancho y respeta la preferencia de movimiento reducido.

## Límites

El modelo entrega datos estructurados. Una cifra sin respaldo puede invalidar toda la respuesta. Para evitar que el operador comunique información que después haya que retirar, se conserva la entrega completa de RF-51 tras la comprobación de RF-08. Se excluyen el envío parcial de texto, `RESPONSE_STARTED`, `RESPONSE_CHUNK` y el razonamiento del modelo.

RF-10 sigue siendo el único rastro guardado. Quedan fuera HTTPS local (RF-40), las consultas de ventas u otros datos no disponibles y los cambios destinados a reducir la latencia.

## Implementación y comprobaciones

- [ServicioEjecucionAgente](../src/main/java/cloud/bigfito/rag/service/actividad/ServicioEjecucionAgente.java)
  conserva hasta 128 eventos por ejecución durante el trabajo y hasta tres minutos después.
  Los índices tienen un límite de 48 entradas que puede superarse mientras todas estén activas.
  Las referencias de los 20 envíos recientes de la sesión permiten recuperar por `turnId`
  el resultado persistido tras retirar una ejecución del índice.
- [ConversacionController](../src/main/java/cloud/bigfito/rag/controller/conversacion/ConversacionController.java)
  mantiene el POST clásico. [chat.js](../src/main/resources/static/js/chat.js) controla la vista
  compacta, los pasos, la cancelación y la reconexión de [home.html](../src/main/resources/templates/home.html).
- [ActividadAgenteTests](../src/test/java/cloud/bigfito/rag/service/actividad/ActividadAgenteTests.java)
  y [actividad-agente.test.js](../src/test/js/actividad-agente.test.js) cubren el contrato, la
  concurrencia y la recuperación. La [matriz](matriz-trazabilidad.es.md) recoge las comprobaciones
  en el navegador y los resultados con el modelo real.
