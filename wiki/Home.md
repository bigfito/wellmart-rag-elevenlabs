**Español (México)** · [English (US)](Home-EN.md)

# Wellmart ROC · Guía del proyecto

**Wellmart ROC** (*Retail Operations Copilot*) ayuda al personal de atención a responder preguntas como «¿Todavía puedo devolver este pedido?». El operador puede abrir el pasaje de la política, comprobar la fecha de entrega y decidir qué comunicar al cliente.

Wellmart Care Stores es una tienda ficticia. Adolfo Orozco creó este proyecto de portafolio académico con **clientes, pedidos y conversaciones sintéticos**.

## Elige tu recorrido

| Quiero… | Empieza aquí |
|---|---|
| Entender el ejemplo de devolución | [¿Qué es Wellmart ROC?](Que-Es-Wellmart-ROC.md) |
| Seguir una consulta desde la búsqueda hasta la cita | [Cómo funciona](Como-Funciona.md) |
| Explorar las pantallas v2 o ver los videos históricos | [Ver las demos](Ver-las-Demos.md) |
| Saber quién puede consultar un pedido o guardar una preferencia | [Seguridad, privacidad y confianza](Seguridad-Privacidad-y-Confianza.md) |
| Comparar las pruebas actuales con la evaluación original | [Resultados y evidencia](Resultados-y-Evidencia.md) |
| Ejecutar la aplicación o las pruebas de navegador | [Pruébalo tú mismo](Pruebalo-Tu-Mismo.md) |
| Consultar costos o aclarar un término | [Preguntas frecuentes y glosario](Preguntas-Frecuentes-y-Glosario.md) |

## Qué puedes probar hoy

La aplicación integra **23 vistas operativas v2** y **voz bilingüe**. Cambia entre español e inglés durante la conversación y abre el **Hilo de Evidencia** para comprobar una cita. Por defecto, `/home` muestra un solo agente con **Escuchar**, **Revisar** y **Leer la respuesta**. La sesión híbrida de ElevenAgents es opcional y se habilita con `WELLMART_VOZ_AGENTE_CONVERSACIONAL_HABILITADO=true`. La [suite de navegador real](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.md) cubre 257 casos sin modelo o 278 en modo completo, incluido M9 de voz.

El servidor también escribe una **bitácora de auditoría operativa sin PII** en `wellmart.auditoria` y en `target/logs/auditoria-operativa.log`. Cada línea registra el evento, el resultado y la correlación de la petición, sin consultas, respuestas del modelo ni datos personales del cliente.

**Evaluación histórica · `v1.3.0`** — `RF-41` aprobó **30/30** preguntas, incluidos **9/9** casos críticos, con cero citas no vigentes. El consumo del modelo para la evaluación, el rejuicio y la conversación separada costó 6.06 USD, sin alojamiento.

[Ejemplo de una política de devolución citada](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/guided-demo/img/demo-01-plazo-politica.png) · [Caso de estudio](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/case-study.md) · [Guía técnica](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.md)
