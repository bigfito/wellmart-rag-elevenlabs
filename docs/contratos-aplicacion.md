# Contratos de Wellmart ROC

**Español (México)** · [English (US)](contratos-aplicacion.en.md)

Esta guía describe las 32 rutas MVC de Wellmart ROC y los dos envíos que
gestiona Spring Security. El navegador usa formularios y vistas HTML de Thymeleaf,
con JSON y eventos del servidor (SSE) para seguir un turno. Las entradas de las tablas
son parámetros de formulario o de consulta, excepto los segmentos entre llaves y las
cabeceras indicadas. Los dos perfiles mantienen el mismo contrato HTTP.

La [configuración común](../src/main/resources/application.yml) selecciona
[`atlas`](../src/main/resources/application-atlas.yml) por omisión. Para usar
Community selecciona [`local`](../src/main/resources/application-local.yml).
Las [pruebas](../src/test/resources/config/application.properties) usan el laboratorio por omisión.

## Acceso y sesión

RF-29, RF-36 y RF-39 se aplican en [SeguridadConfig](../src/main/java/cloud/bigfito/rag/config/acceso/SeguridadConfig.java)
y [LoginController](../src/main/java/cloud/bigfito/rag/controller/acceso/LoginController.java).

Spring Security aplica la primera cadena que coincide con la solicitud.

| Orden | Cadena | Acceso |
|---|---|---|
| `@Order(0)` | `ElevenLabsSeguridadConfig.elevenLabsFilterChain` | `/api/elevenlabs/**` exige el secreto de integración y funciona sin sesión HTTP. |
| `@Order(1)` | `recursosEstaticosFilterChain` | `/css/**`, `/js/**` y `/assets/**` son públicos. |
| `@Order(2)` | `saludActuatorFilterChain` | `GET` y `HEAD` en `/actuator/health` y `/actuator/health/**` son públicos, sin sesión HTTP ni detalles internos. Los demás métodos reciben `403`. |
| `@Order(3)` | `aplicacionFilterChain` | `/login` y `POST /idioma` son públicos. Las pantallas de negocio, `/voz/**` y el resto de `/actuator/**`, incluido `/actuator/info`, requieren autenticación. |

Spring Boot Actuator 4.2.1 solo expone `health` e `info` por HTTP. Los demás endpoints siguen inaccesibles incluso con sesión.

Los formularios POST incluyen el
token CSRF. La sesión local viaja en la cookie `JSESSIONID` con `HttpOnly` y
`SameSite=Lax`. Su identificador cambia al entrar y vence tras ocho horas de inactividad.
El atributo `Secure` depende de la configuración y está desactivado por omisión en HTTP local.
La cookie `wellmart_lang` guarda `es` o `en` durante 30 días (`Path=/`, `HttpOnly`,
`SameSite=Lax`; `Secure` depende de `wellmart.acceso.cookie-segura`) y tiene prioridad
sobre `Accept-Language`, también en `/login`.

| Solicitud | Entradas | Resultado habitual |
|---|---|---|
| `GET /login` | Indicadores `error`, `locked`, `expired` o `logout` | Formulario de acceso y aviso correspondiente. |
| `POST /login` | `username`, `password` | Redirige a `/home` o vuelve al acceso con `error` o `locked`. |
| `POST /logout` | Sesión | Invalida la sesión, elimina la cookie y redirige a `/login?logout`. |
| `GET /` | Ninguna | Redirige a `/home`. |
| `POST /idioma` | `lang` (`es` o `en`), `redirect` opcional | Público. Exige CSRF, escribe `wellmart_lang` y responde `303` a una ruta interna segura, o a `/home` o `/login`. |
| `GET /js/i18n/{idioma}.js` | `idioma` en `es` o `en` | Diccionario JavaScript público de la interfaz. |

Ante falta de autenticación, el navegador se dirige al acceso. Si la sesión caducó, la
redirección incluye `expired`. Las peticiones de fondo identificadas por
`Accept: application/json` o `X-Requested-With` no vacío reciben 401 al requerir
autenticación. Un envío sin protección CSRF puede devolver 403. Un 401 o una redirección
al acceso no equivale a un turno completado. Véanse
[SeguridadBaseTests](../src/test/java/cloud/bigfito/rag/config/acceso/SeguridadBaseTests.java) y
[SesionSeguridadTests](../src/test/java/cloud/bigfito/rag/config/acceso/SesionSeguridadTests.java).
El cambio de idioma y el diccionario están en
[IdiomaController](../src/main/java/cloud/bigfito/rag/controller/idioma/IdiomaController.java),
[MensajesCliente](../src/main/java/cloud/bigfito/rag/controller/idioma/MensajesCliente.java) e
[IdiomaWebTests](../src/test/java/cloud/bigfito/rag/controller/idioma/IdiomaWebTests.java).

## Cliente y pedidos

[ClienteController](../src/main/java/cloud/bigfito/rag/controller/cliente/ClienteController.java)
y [PedidoController](../src/main/java/cloud/bigfito/rag/controller/pedido/PedidoController.java)
toman al cliente de la sesión. Los cuatro POST vuelven a `/home`.

| Solicitud | Entradas | Efecto o respuesta |
|---|---|---|
| `POST /clientes/identificar` | `campo` y `criterio` | Busca solo por `nombre`, `correo`, `numero`, `telefono` o `folio`. Una coincidencia selecciona al cliente. Con varias se ofrece una lista. |
| `POST /clientes/seleccionar` | `clienteId` | Revalida el número antes de cambiar el contexto. Un fallo de conexión conserva el contexto anterior. |
| `POST /clientes/cambiar` | Sesión | Retira cliente, conversación activa y finalizada y propuesta de cierre. |
| `POST /clientes/quitar` | Sesión | Aplica la misma limpieza y deja al agente desconectado hasta identificar a otro cliente y pulsar Conectar. |
| `GET /pedidos` | Sesión | Lista pedidos del cliente revalidado o muestra el aviso de identificación o de fallo. |
| `GET /pedidos/{folio}` | Folio y sesión | Devuelve el detalle del cliente. El mismo aviso cubre un folio inexistente y uno ajeno. |

Pruebas de RF-25, RF-32, RF-44 y RF-57 en
[ClienteControllerTests](../src/test/java/cloud/bigfito/rag/controller/cliente/ClienteControllerTests.java) y
[PedidoControllerTests](../src/test/java/cloud/bigfito/rag/controller/pedido/PedidoControllerTests.java).

## Conversación y memoria

[ConversacionController](../src/main/java/cloud/bigfito/rag/controller/conversacion/ConversacionController.java)
controla la conexión y el cierre. Las decisiones de memoria de un turno pasan por
[PropuestaMemoriaController](../src/main/java/cloud/bigfito/rag/controller/memoriacliente/PropuestaMemoriaController.java).

| Solicitud | Entradas | Efecto o respuesta |
|---|---|---|
| `GET /home` | `conversacionId`, `cierre`, `cierreInline` opcionales | Presenta el chat. Solo se reanuda una conversación propia, vigente y abierta. Las finalizadas y las antiguas sin cliente son de solo lectura. |
| `POST /home/conectar` | Sesión | Revalida el cliente de sesión antes de reservar o llamar al modelo. Sin confirmación muestra un aviso y queda desconectado. Si se confirma, reserva la conexión y valida el saludo antes de activar la conversación. Un fallo del saludo deja al agente desconectado. |
| `POST /home` | `consulta`, `modo`, `conversacionId`, `envioId` | Envío clásico con vista HTML. Sin cliente válido descarta la conversación activa y muestra un aviso sin procesar el turno. Enviar el identificador de la conversación activa. Una consulta vacía da un aviso. Un turno simultáneo o un contexto desactualizado puede devolver 409. |
| `POST /home/desconectar` | `conversacionId` | Registra la despedida y cierra. Si hay propuesta de resumen vuelve a `/home?cierreInline=1`. Si falla el registro permite reintentar. |
| `POST /home/desconectar/guardar` | `conversacionId`, `version` | Aprueba y guarda el resumen pendiente de esa versión. Una propuesta antigua o consumida no autoriza guardar otra. |
| `POST /home/desconectar/sin-guardar` | `conversacionId`, `version` | Descarta la propuesta coincidente sin grabar el resumen. |
| `POST /home/terminar` | Sesión | Ruta de compatibilidad. Prepara el cierre y puede redirigir a `/home?cierre=1`. |
| `POST /home/terminar/guardar` | Propuesta en sesión | Ruta de compatibilidad para aprobar el resumen y completar el cierre. |
| `POST /home/terminar/sin-guardar` | Sesión | Ruta de compatibilidad para cerrar sin guardar. |
| `POST /memoria-cliente/decision` | `turnId`, `decision` | `approved` o `discarded` decide una propuesta de memoria. Redirige a `/home` con el resultado o el aviso. |

El chat usa búsqueda híbrida salvo con `modo=texto`. Un reintento debe conservar el
UUID de `envioId`, la consulta, la modalidad y la conversación. Si el UUID falta o es
inválido, el servidor asigna otro. Los botones de cierre actuales deben enviar la versión
de la tarjeta que vio el operador, incluso si otra pestaña cambia de conversación.

Pruebas de RF-04 y RF-51 a RF-53 en
[ConexionAgenteControllerTests](../src/test/java/cloud/bigfito/rag/controller/conversacion/ConexionAgenteControllerTests.java)
y [MemoriaClientePantallaTests](../src/test/java/cloud/bigfito/rag/controller/conversacion/MemoriaClientePantallaTests.java).

### Actividad y recuperación

| Solicitud | Entradas | Resultado |
|---|---|---|
| `POST /home/ejecuciones` | Parámetros del envío clásico | 202 con identificadores, estado e indicador de repetición. Sin cliente válido devuelve 409 `cliente_requerido` sin iniciar SSE. |
| `GET /home/ejecuciones/{executionId}/eventos` | Cabecera opcional `Last-Event-ID` | 200 con `text/event-stream`. Un 410 exige recuperar el resultado. |
| `GET /home/ejecuciones/{executionId}` | Ejecución | 202 durante el trabajo. 200 con el estado final y el resultado disponible. |
| `POST /home/ejecuciones/{executionId}/cancelacion` | Ejecución | 202 al confirmar la marca. Ante un 409, comprobar el contexto y el estado. |

Las rutas de seguimiento admiten `conversacionId`. La autorización usa los datos de
la ejecución y de la sesión. El [contrato RF-63](rf-63-actividad-agente.md#eventos-del-servidor)
detalla eventos, caducidad y errores. Las actividades se transmiten sin fragmentos de
respuesta. Véanse [ActividadAgenteTests](../src/test/java/cloud/bigfito/rag/service/actividad/ActividadAgenteTests.java).

## Fuentes e historial

Los catálogos comparten `consulta`, `tipo`, `orden`, `direccion`, `tamano` y `pagina`.
El detalle también acepta esos parámetros para conservar la navegación. El listado
incluye documentos no vigentes. La recuperación para responder se limita a fuentes
vigentes. El historial usa los mismos parámetros salvo `direccion` y toma al cliente
de la sesión aunque se envíe `cliente` en la URL.

| Solicitud | Respuesta | Implementación |
|---|---|---|
| `GET /fuentes` | Redirige a `/faqs` sin buscar. | [FuentesController](../src/main/java/cloud/bigfito/rag/controller/fuentes/FuentesController.java) |
| `GET /faqs` | Lista o búsqueda de preguntas frecuentes. | [FaqsController](../src/main/java/cloud/bigfito/rag/controller/catalogo/FaqsController.java) |
| `GET /faqs/{id}` | Detalle de una FAQ o aviso. | FaqsController |
| `GET /politicas` | Lista o búsqueda de políticas. | [PoliticasController](../src/main/java/cloud/bigfito/rag/controller/catalogo/PoliticasController.java) |
| `GET /politicas/{id}` | Detalle de política con sus secciones o aviso. | PoliticasController |
| `GET /historial` | Lista o búsqueda del cliente seleccionado. | [HistorialController](../src/main/java/cloud/bigfito/rag/controller/historial/HistorialController.java) |
| `GET /historial/panel` | Fragmento HTML del historial. | HistorialController |
| `GET /historial/{conversacionId}` | Lectura de turnos y rastros. Sin cliente presenta aviso. Con cliente, si la lectura no encuentra la conversación, devuelve 404. | HistorialController |

Pruebas de RF-23, RF-30 y RF-58 a RF-62 en
[FaqsControllerTests](../src/test/java/cloud/bigfito/rag/controller/catalogo/FaqsControllerTests.java),
[PoliticasControllerTests](../src/test/java/cloud/bigfito/rag/controller/catalogo/PoliticasControllerTests.java)
y [HistorialControllerTests](../src/test/java/cloud/bigfito/rag/controller/historial/HistorialControllerTests.java).

## Límites de la respuesta del copiloto

1. [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
   carga la [identidad](../src/main/resources/prompts/identidad-agente.md) y las
   [reglas](../src/main/resources/prompts/instrucciones-sistema.txt) al arrancar.
   El saludo y la despedida se solicitan en texto plano. Si falla la despedida se usa
   una fórmula local. Solo las consultas al modelo añaden el contrato de salida estructurada.
2. Las intenciones de cortesía, capacidades y aclaración se pueden resolver localmente
   sin buscar políticas o FAQs. Lo mismo ocurre al pedir un recuerdo sin turnos previos
   en la conversación. La lectura de memoria puede haberse realizado antes.
3. Solo se usan fuentes vigentes. En búsqueda semántica e híbrida, el umbral de
   relevancia documental es **0,667 en Atlas** y **0,66 en local**. La híbrida evalúa
   el puntaje semántico de la fuente. Si solo la pregunta contextualizada alcanza
   el umbral, hace falta detectar seguimiento para aceptar esa señal. También cuentan
   las memorias útiles, los recuerdos con historia y la consulta que coincide con el
   identificador de una fuente o documento vigente recuperado. La consulta de precio
   por SKU o de la guía del pedido anterior puede continuar mediante herramientas
   aunque el puntaje documental sea insuficiente. Véanse los [casos de 8E](../migration/8E-EVALUACION.md#prueba-dirigida-con-claude-opus-55).
4. Las herramientas de [pedidos](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/PedidoHerramientas.java)
   y [productos](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/ProductoHerramientas.java)
   no tienen tope por turno con `wellmart.copiloto.maximo-herramientas=0` (predeterminado)
   o un valor negativo. Un entero positivo fija un máximo compartido. El cliente de un pedido
   procede del contexto controlado por el servidor.
5. [VerificadorRespuesta](../src/main/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuesta.java)
   comprueba respaldo, citas y cifras antes de presentar la respuesta. Las comprobaciones
   en código complementan las instrucciones de conducta. Consultar
   [CopilotoServiceTests](../src/test/java/cloud/bigfito/rag/service/copiloto/CopilotoServiceTests.java)
   y [VerificadorRespuestaTests](../src/test/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuestaTests.java).

## Voz · `/api/elevenlabs/**` y `/voz/**`

[`ElevenLabsSeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsSeguridadConfig.java) cubre `/api/elevenlabs/**` en `@Order(0)`: stateless, CSRF desactivado, comparación en tiempo constante de `Authorization: Bearer` o `X-ElevenLabs-Secret`, y 401 JSON si el secreto falta o es incorrecto. Las rutas del operador bajo `/voz/**` permanecen en la cadena web `@Order(3)` con `JSESSIONID` y CSRF.

| Solicitud | Entradas | Resultado habitual |
|---|---|---|
| `POST /api/elevenlabs/tools/politicas` | Consulta e idioma | Búsqueda híbrida bilingüe (`es`/`en`) bajo `Mensajes.conIdioma`. |
| `POST /api/elevenlabs/tools/pedido` | Folio y `sessionToken` opaco | Filas del pedido del cliente ligado a ese token. Un `customer_id` libre se ignora (D1, RF-28). Sin sesión de voz válida el cuerpo es `REQUIERE_CLIENTE`. Las lecturas usan `CopilotoPedidoRepository` y las vistas `*_en` de solo lectura. |
| `POST /api/elevenlabs/tools/precio` | SKU y país | Precio de lista con la referencia `producto:<SKU>`. |
| `POST /api/elevenlabs/v1/chat/completions` | Mensajes al estilo OpenAI; `stream` opcional | SSE predeterminado: `Content-Type: text/event-stream; charset=UTF-8`, `X-Accel-Buffering: no`, fragmentos `data: {json}` y cierre `data: [DONE]`. El turno usa `CopilotoService` y la verificación RF-08 en ES/EN. |
| `POST /voz/agente-sesion` | Sesión del operador y CSRF | Sin cliente válido devuelve 409 `cliente_requerido` sin solicitar URL ni emitir sesión. Con cliente devuelve `{signedUrl, locale, dynamicVariables:{session_token, locale, has_customer}}` sin `clienteId` en claro, PII ni secretos. |
| `POST /voz/scribe-token` | Sesión del operador y CSRF | Token `realtime_scribe`, keyterms base ES/EN y folios `WM-*`, SKU y nombres localizados del cliente activo, con 0 PII. |
| `POST /voz/sintetizar` | Identificador de conversación e índice de turno | Propiedad RF-44 mediante `obtenerConversacionVigentePropia`. Oraciones verificadas más `[inicioMs, finMs]` de TTS Stream with Timestamps, con respaldo proporcional determinista cuando el PLS expande el texto hablado. |
| `POST /api/elevenlabs/webhooks/post-call` | Identificador de conversación, token de sesión y resumen | Revoca de forma atómica el `sessionToken`. La privacidad usa `MemoriaClienteService.motivoDeRechazoDelResumen`. Guarda solo una propuesta pendiente de RF-04 (`guardadaEnMemoria: false`) y hace 0 llamadas a `guardarAprobada`. |

Véanse [`ElevenAgentsToolsController`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenAgentsToolsController.java), [`CustomLlmController`](../src/main/java/cloud/bigfito/rag/controller/voz/CustomLlmController.java), [`VozAgenteSesionController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozAgenteSesionController.java), [`VozPipelineController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozPipelineController.java) y [`ElevenLabsWebhookController`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenLabsWebhookController.java). Las notas más largas están en `docs/elevenlabs-voz.md`.

## Auditoría operativa sin PII

[`AuditoriaOperativaService`](../src/main/java/cloud/bigfito/rag/service/auditoria/AuditoriaOperativaService.java) escribe un evento por línea en el logger `wellmart.auditoria`. [`logback-spring.xml`](../src/main/resources/logback-spring.xml) antepone `fecha` y deja el mensaje en una sola línea. El orden fijo es `fecha`, `evento`, `categoria`, `resultado`, `operador`, `reqId`, `sessionHash`, `clienteId` y `conversacionId`. Los atributos extra siguen en orden alfabético. Un valor ausente se escribe como `-`.

| Campo | Origen |
|---|---|
| `fecha` | Marca ISO-8601 con milisegundos en `wellmart.zona-horaria` (`America/Mexico_City` por omisión). |
| `evento` | Nombre de [`EventoAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/EventoAuditoria.java). |
| `categoria` | [`CategoriaAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/CategoriaAuditoria.java): `ACCESO`, `IDIOMA`, `CLIENTE`, `CONVERSACION`, `VOZ`, `MEMORIA`, `PEDIDOS`, `CATALOGOS` o `HISTORIAL`. |
| `resultado` | [`ResultadoAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/ResultadoAuditoria.java): `OK`, `RECHAZADO`, `BLOQUEADO` o `ERROR`. |
| `operador` | Nombre autenticado, o el operador forzado en acceso anónimo. |
| `reqId` | 8 caracteres hexadecimales por petición, asignados por [`FiltroContextoAuditoria`](../src/main/java/cloud/bigfito/rag/config/auditoria/FiltroContextoAuditoria.java). |
| `sessionHash` | SHA-256 del identificador de sesión, truncado a 12 hex. El `JSESSIONID` crudo no se registra. |
| `clienteId` / `conversacionId` | Identificadores técnicos de la sesión, si existen. |

| Categoría | Eventos |
|---|---|
| Acceso e idioma (`AUD-02`) | `LOGIN_OK`, `LOGIN_FAIL`, `LOGIN_BLOQUEADO`, `LOGOUT_OK`, `ACCESO_NO_AUTENTICADO`, `SESION_EXPIRADA`, `IDIOMA_CAMBIADO` |
| Cliente (`AUD-03`) | `CLIENTE_BUSCADO`, `CLIENTE_IDENTIFICADO`, `CLIENTE_SELECCIONADO`, `CLIENTE_CAMBIADO`, `CLIENTE_QUITADO` |
| Agente y conversación (`AUD-04`) | `AGENTE_CONECTADO`, `AGENTE_CONEXION_RECHAZADA_SIN_CLIENTE`, `AGENTE_DESCONECTADO`, `TURNO_INICIADO`, `TURNO_CANCELADO`, `TURNO_RECUPERADO` |
| Voz (`AUD-05`) | `VOZ_SCRIBE_TOKEN`, `VOZ_TTS_SINTETIZADO`, `VOZ_AGENTE_SESION_INICIADA`, `VOZ_AGENTE_SESION_RECHAZADA`, `VOZ_WEBHOOK_PROCESADO`, `VOZ_TOOL_EJECUTADA` |
| Memoria (`AUD-06`) | `MEMORIA_APROBADA`, `MEMORIA_DESCARTADA`. `MEMORIA_ELIMINADA` está reservado en el enumerado. El borrado de `customer_memory` no tiene endpoint web: reside en el script operativo RF-33 y en la caducidad TTL. |
| Pedidos, historial y catálogos (`AUD-07`) | `PEDIDOS_LISTADOS`, `PEDIDO_DETALLE_CONSULTADO`, `HISTORIAL_BUSCADO`, `HISTORIAL_CONVERSACION_ABIERTA`, `CATALOGO_FAQ_CONSULTADO`, `CATALOGO_POLITICA_CONSULTADA` |

Sin cliente válido, pedidos, historial, el turno de chat y `POST /voz/agente-sesion` registran `motivo=cliente_requerido`. [`SanitizadorAuditoria`](../src/main/java/cloud/bigfito/rag/service/auditoria/SanitizadorAuditoria.java) rechaza claves sensibles y redacta correos, secretos y secuencias numéricas largas. La bitácora no incluye contraseñas, el `JSESSIONID` crudo, nombres, correos, teléfonos ni direcciones de clientes, el texto de consultas o búsquedas, respuestas del modelo, fragmentos RAG, frases o resúmenes de memoria, tokens Scribe, `signedUrl`, `sessionToken`, audio en Base64 ni cabeceras o firmas de ElevenLabs.
