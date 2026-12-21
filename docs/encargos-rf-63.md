# RF-63 · Actividad del agente en tiempo real

**Español (México)** · [English (US)](encargos-rf-63.en.md)

**Encargos históricos de la ola 6.** El servidor se integró en `44931ba` y la interfaz en
`1b206da`. Las líneas de los encargos originales corresponden a `d1cb301`. Consulta el
[contrato implementado](rf-63-actividad-agente.md#eventos-del-servidor) y la
[matriz de trazabilidad](matriz-trazabilidad.md) para revisar la entrega.

## 1. Eventos del servidor

```markdown
RF-63 · Ola 6 · Servidor. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo.
Lee docs/rf-63-actividad-agente.md:37-85,97-104. J = src/main/java/cloud/bigfito/rag.

1. J/controller/conversacion/ConversacionController.java:313-385,561 y J/service/memoria/{ControlConcurrenciaConversacion.java:24-46,TurnoMemoriaSessionService.java:49}. POST inicia y devuelve executionId, GET abre SSE con SseEmitter, POST cancela. Captura operador, cliente y conversación antes de delegar. Un hilo por turno y reserva hasta terminar, fallar o cancelar. Conserva el POST clásico. Rechaza un segundo envío y el acceso o cancelación por otro operador.
2. J/service/copiloto/{CopilotoService.java:269-463,838-859,herramientas/EjecutorHerramientas.java:48-66,VerificadorRespuesta.java:158-183}. Emite solo operaciones reales mediante una interfaz. Mantén .call(), RF-08 y el rastro RF-10. Sin texto parcial, datos sensibles ni dependencias nuevas. Cola acotada en memoria y reanudación con Last-Event-ID. Un corte no cancela. Al cancelar conserva la pregunta marcada, descarta el resultado y detén los pasos siguientes.
3. Prueba duplicados, reconexión, dos pestañas, aislamiento, fallos, cancelación durante el modelo y cifras sin respaldo. Entrega rutas, payloads y resultado guardado para el segundo encargo.

Solo servidor y pruebas. Dirigidas y al final una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Claude real ni integración. Reporte de seis líneas. El líder verifica las roturas y la integración.
```

## 2. Componente del chat

Usar las rutas y el contrato verificados al aceptar el primer encargo.

```markdown
RF-63 · Ola 6 · Chat. Prioriza ahorrar tokens y responde rápido con cualquier esfuerzo.
Lee docs/rf-63-actividad-agente.md:13-35,52-85,106-119. R = src/main/resources.
Referencia visual en frontend-mockups/chat.html:116-132, js/chat.js:364-443 y css/actividad-agente.css.

1. R/templates/home.html:96,156-191, R/templates/fragments/copilot-response.html:5-82 y recursos del chat de RF-51. Al enviar indica trabajo de inmediato. Conecta al contrato SSE del primer encargo. Vista compacta por omisión, expandible con ratón o teclado. Anuncia solo los cambios. Refleja los cinco estados de la maqueta con eventos reales y sin temporizadores.
2. Deduplica por eventId y actualiza por activityId. Recupera eventos o el resultado guardado al reconectar. Distingue corte y cancelación. Bloquea el segundo envío. Muestra la respuesta íntegra solo tras RF-08 y deja el rastro de RF-10. Conserva el envío sin JavaScript, el foco, el movimiento reducido y la vista desde 320 px.
3. Prueba ambas vistas, eventos repetidos, fallo recuperable, cancelación y respuesta rechazada. Comprueba que una actividad no expone datos del cliente ni texto parcial.

Solo interfaz y pruebas. Dirigidas y al final una vez .\mvnw.cmd test. Sin Git de escritura, configuración privada, Docker, Claude real ni integración. Reporte de seis líneas. El líder verifica las roturas y el navegador.
```
