**Español (México)** · [English (US)](What-Is-Wellmart-ROC.md)

# ¿Qué es Wellmart ROC?

> Compré un artículo en línea **hace 35 días** y lo recibí **hace 21 días**. ¿Aún puedo solicitar una devolución?

**Sí, la solicitud sigue dentro del plazo.** Wellmart cuenta 30 días naturales desde la entrega. Antes de prometer un reembolso, el operador aún debe revisar el estado del artículo, el empaque y las exclusiones aplicables.

## Qué puede comprobar el operador

1. **¿Qué fecha cuenta?** Abre el pasaje citado en el Hilo de Evidencia. Cada idioma cuenta con 87 preguntas frecuentes y 227 secciones de 55 políticas. El copiloto usa fuentes vigentes en el idioma seleccionado.
2. **¿Cuándo llegó este pedido?** Identifica al cliente y revisa el registro de entrega. La aplicación limita las consultas privadas a ese cliente. También debes identificarlo antes de conectar al agente para preguntas generales sobre políticas.
3. **¿Qué pasa si el cliente cambia al inglés?** Selecciona `EN`. Se conservan la conversación y el cliente. Los mensajes anteriores mantienen su redacción original y las respuestas nuevas usan fuentes en inglés.
4. **¿El turno puede usar voz?** Sí. El operador puede iniciar una sesión bilingüe de ElevenAgents o dictar con **Escuchar**, corregir la transcripción en **Revisar** y **Leer la respuesta** verificada mientras el Hilo de Evidencia sigue cada frase.

## ¿Quién toma la decisión?

La interfaz v2 está dirigida al personal de atención de una tienda ficticia. El copiloto puede consultar un precio o un pago, pero no puede modificar un pedido, cancelarlo ni emitir un reembolso. El operador decide si guarda una preferencia o escala un problema como un cargo no reconocido. El resumen de una llamada de voz solo deja una propuesta de memoria pendiente hasta que una persona la aprueba.

## Tres decisiones de diseño

Adolfo Orozco mantuvo los registros comerciales en **PostgreSQL** con vistas de solo lectura (D1), usó **Spring AI** para seguir una sola secuencia de pasos en Java (D6) y eligió **MongoDB Atlas** para buscar políticas, historial de conversaciones y memorias aprobadas (D7). La voz reutiliza ese mismo turno verificado: las citas siguen pasando por `RF-08` y la consulta de pedidos sigue usando el cliente ligado a la sesión.

[Leer las decisiones de diseño](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/operacion-y-decisiones.md)

[Siguiente · Cómo funciona →](Como-Funciona.md)
