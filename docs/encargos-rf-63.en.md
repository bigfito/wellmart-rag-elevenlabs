# RF-63 · Real-time agent activity

[Español (México)](encargos-rf-63.md) · **English (US)**

**Historical wave 6 assignments.** The server changes landed in `44931ba` and the UI changes in
`1b206da`. The original line numbers refer to `d1cb301`. See the
[implemented contract](rf-63-actividad-agente.en.md#server-events) and the
[traceability matrix](matriz-trazabilidad.en.md) to review the delivery.

## 1. Server events

The blocks preserve the original Spanish assignments verbatim. Both asked for a prompt, concise response regardless of effort. For the server, read lines 37–85 and 97–104 of the RF-63 specification. The source references below use the Java package root as `J`.

1. Start a turn with POST, return `executionId`, stream SSE via GET and `SseEmitter`, and cancel with POST. Capture the operator, customer, and conversation before delegation. Reserve one thread per turn until it ends, fails, or is canceled. Keep the standard POST. Reject duplicate submissions and prevent other operators from accessing or canceling a turn.
2. Emit only real operations through an interface. Retain `.call()`, RF-08, and the RF-10 trace. Exclude partial text, sensitive data, and new dependencies. Use a bounded in-memory queue and resume with `Last-Event-ID`. Disconnection does not cancel a turn. On cancellation, retain the flagged question, discard the result, and skip subsequent steps.
3. Test duplicates, reconnection, two tabs, isolation, failures, cancellation during a model call, and unsupported figures. Supply the routes, payloads, and saved result to the UI team.

Limit changes to server code and tests. Run focused tests first and the test command below once at the end. Avoid Git writes, private configuration, Docker, live Claude, and integration runs. Report in six lines. The lead checks deliberate breakages and integration.

```markdown
RF-63 · Ola 6 · Servidor. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo.
Lee docs/rf-63-actividad-agente.md:37-85,97-104. J = src/main/java/cloud/bigfito/rag.

1. J/controller/conversacion/ConversacionController.java:313-385,561 y J/service/memoria/{ControlConcurrenciaConversacion.java:24-46,TurnoMemoriaSessionService.java:49}. POST inicia y devuelve executionId, GET abre SSE con SseEmitter, POST cancela. Captura operador, cliente y conversación antes de delegar. Un hilo por turno y reserva hasta terminar, fallar o cancelar. Conserva el POST clásico. Rechaza un segundo envío y el acceso o cancelación por otro operador.
2. J/service/copiloto/{CopilotoService.java:269-463,838-859,herramientas/EjecutorHerramientas.java:48-66,VerificadorRespuesta.java:158-183}. Emite solo operaciones reales mediante una interfaz. Mantén .call(), RF-08 y el rastro RF-10. Sin texto parcial, datos sensibles ni dependencias nuevas. Cola acotada en memoria y reanudación con Last-Event-ID. Un corte no cancela. Al cancelar conserva la pregunta marcada, descarta el resultado y detén los pasos siguientes.
3. Prueba duplicados, reconexión, dos pestañas, aislamiento, fallos, cancelación durante el modelo y cifras sin respaldo. Entrega rutas, payloads y resultado guardado para el segundo encargo.

Solo servidor y pruebas. Dirigidas y al final una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Claude real ni integración. Reporte de seis líneas. El líder verifica las roturas y la integración.
```

## 2. Chat component

Use the routes and contract verified when the first assignment was accepted.

Read lines 13–35, 52–85, and 106–119 of the RF-63 specification. The original assignment lists the visual references and uses `R` for the resources directory.

1. Show activity immediately on submission. Connect to the first assignment’s SSE contract. Default to the compact view and support expansion by mouse or keyboard. Announce only changes. Drive all five mockup states with actual events, without timers.
2. Deduplicate by `eventId` and update by `activityId`. Recover events or the saved result on reconnection. Distinguish a dropped connection from cancellation and prevent a second submission. Display the complete answer only after RF-08 and retain the RF-10 trace. Preserve submission without JavaScript, focus, reduced motion, and support for widths down to 320 px.
3. Test both views, duplicate events, recoverable errors, cancellation, and rejected answers. Check that activities expose neither customer data nor partial text.

Limit changes to the UI and tests. Follow the same testing and reporting restrictions as the server team. The lead checks deliberate breakages and browser behavior.

```markdown
RF-63 · Ola 6 · Chat. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo.
Lee docs/rf-63-actividad-agente.md:13-35,52-85,106-119. R = src/main/resources.
Referencia visual en frontend-mockups/chat.html:116-132, js/chat.js:364-443 y css/actividad-agente.css.

1. R/templates/home.html:96,156-191, R/templates/fragments/copilot-response.html:5-82 y recursos del chat de RF-51. Al enviar indica trabajo de inmediato. Conecta al contrato SSE del primer encargo. Vista compacta por omisión, expandible con ratón o teclado. Anuncia solo los cambios. Refleja los cinco estados de la maqueta con eventos reales y sin temporizadores.
2. Deduplica por eventId y actualiza por activityId. Recupera eventos o el resultado guardado al reconectar. Distingue corte y cancelación. Bloquea el segundo envío. Muestra la respuesta íntegra solo tras RF-08 y deja el rastro de RF-10. Conserva el envío sin JavaScript, el foco, el movimiento reducido y la vista desde 320 px.
3. Prueba ambas vistas, eventos repetidos, fallo recuperable, cancelación y respuesta rechazada. Comprueba que una actividad no expone datos del cliente ni texto parcial.

Solo interfaz y pruebas. Dirigidas y al final una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Claude real ni integración. Reporte de seis líneas. El líder verifica las roturas y el navegador.
```
