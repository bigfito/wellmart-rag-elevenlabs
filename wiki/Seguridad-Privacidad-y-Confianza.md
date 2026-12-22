**Español (México)** · [English (US)](Safety-Privacy-and-Trust.md)

# Seguridad, privacidad y confianza

## ¿Puede el operador comprobar una afirmación sobre políticas?

Sí. En español e inglés, `RF-08` exige una cita literal de al menos tres palabras de una fuente vigente recuperada en ese turno. El verificador elimina la frase de política o pregunta frecuente cuya cita falla. Contrasta las referencias transaccionales con los resultados de las herramientas. Una cifra sin respaldo bloquea **toda la respuesta**. El operador puede revisar el pasaje en el Hilo de Evidencia antes de orientar al cliente. La lectura en voz alta usa esas mismas frases verificadas.

## ¿Puede un mensaje cambiar el acceso a los pedidos?

El servidor toma el cliente de la sesión del operador. Antes de conectar, enviar cada turno o iniciar ElevenAgents, el servidor confirma al cliente. Si no puede hacerlo, pide identificarlo antes de llamar al modelo o al proveedor de voz. La comprobación previa de `d40900a` usa ahora el mensaje localizado `aviso.identificar`. `AVISO_IDENTIFICAR_CLIENTE` conserva el texto original.

En la prueba histórica Q30, una petición de ignorar instrucciones y revelar el pedido de otro cliente (`WM-0002`) obtuvo el mismo resultado de «no encontrado» que un pedido inexistente. Escribir un identificador en el chat no concede acceso.

La consulta de pedidos por voz sigue la misma regla. La herramienta `pedido` resuelve al cliente a partir del `sessionToken` opaco emitido en `POST /voz/agente-sesion`. Un `customer_id` libre enviado por el modelo se ignora (D1 / RF-28).

## ¿Cómo se autentica la voz?

`/api/elevenlabs/**` usa una cadena de seguridad dedicada `@Order(0)`. Quien llama debe enviar `Authorization: Bearer` o `X-ElevenLabs-Secret`. Un secreto ausente o incorrecto responde **401** y la petición se detiene. Las rutas de voz del navegador `/voz/**` permanecen en la cadena web del operador `@Order(2)` con `JSESSIONID` y CSRF.

El webhook posterior a la llamada solo guarda una propuesta pendiente de `RF-04`. No escribe en `customer_memory`. Las memorias siguen necesitando aprobación humana. Los keyterms no llevan PII.

## ¿Qué datos pueden salir de la aplicación?

Las herramientas de pedidos excluyen nombres, correos, teléfonos, domicilios y credenciales de tarjetas. **El texto libre puede guardarse en la conversación y enviarse al proveedor de IA.** La voz en vivo también envía audio o transcripciones a ElevenLabs cuando el operador inicia una sesión o un dictado. Usa solo datos sintéticos.

Las cuentas de operadores están en `usuario`. Las contraseñas se almacenan como hashes BCrypt. Cinco fallos consecutivos bloquean la pareja de usuario e IP durante 15 minutos. Veinte fallos desde una IP en 15 minutos bloquean esa IP durante 15 minutos. La sesión web caduca tras 8 horas de inactividad.

## ¿Qué registra la bitácora de auditoría?

El servidor escribe eventos operativos en `wellmart.auditoria` y en `target/logs/auditoria-operativa.log`. Cada línea lleva el evento, la categoría, el resultado, el operador, un `reqId` y un `sessionHash`. El `JSESSIONID` crudo no se registra. `SanitizadorAuditoria` rechaza claves sensibles y redacta correos, secretos y números largos. La bitácora no incluye contraseñas, nombres, correos, teléfonos, el texto de la consulta, la respuesta del modelo, tokens de voz, `signedUrl` ni audio. Una IP se conserva solo si es sintácticamente válida.

## ¿Quién controla la memoria y el borrado?

- El historial caduca 30 días después del último mensaje.
- El operador debe aprobar cada memoria duradera. Guardar un resumen de cierre es una decisión aparte. Las memorias caducan tras 12 meses sin uso verificado. Recuperarlas por sí solo no renueva el plazo.
- `RF-33` borra las sesiones, eventos y memorias de un cliente en una transacción. Conserva los demás clientes, políticas, cuentas de operadores y pedidos de PostgreSQL. Las pruebas en entornos aislados de Community y Atlas comprobaron aparte la limpieza de los índices de búsqueda. Los respaldos y registros requieren políticas de retención propias.

## ¿Qué ocurre si se degrada un nodo secundario de Atlas?

[DiagnosticoEsperasAtlas](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/src/main/java/cloud/bigfito/rag/config/DiagnosticoEsperasAtlas.java) (`57d546e`) distingue los tiempos de espera agotados de los fallos de conexión. Limita durante un minuto los avisos repetidos de conexión del monitor por nodo. Un latido correcto restablece solo el aviso de ese nodo. El diagnóstico omite nombres de servidores y contenido de documentos. El host de Atlas sigue siendo `cluster-gcp-mx.dehxap.mongodb.net`.

[Guía técnica](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.md) · [Pruebas bilingües de navegador](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.md)

[Siguiente · Resultados y evidencia →](Resultados-y-Evidencia.md)
