# Wellmart ROC · Voz bilingüe

**Español (México)** · [English (US)](elevenlabs-voz.en.md)

Esta guía describe la interfaz de voz bilingüe de Wellmart ROC. El repositorio público es [https://github.com/bigfito/wellmart-rag-elevenlabs](https://github.com/bigfito/wellmart-rag-elevenlabs). La aplicación usa un clúster operativo de MongoDB Atlas (`<tu-cluster>.mongodb.net`, `voyage-4` autoEmbed, colección `usuario`) configurado en `.env`.

Páginas relacionadas: [portada del proyecto](../README.md), [guía técnica](guia-tecnica.md), [contratos de la aplicación](contratos-aplicacion.md), [suite M9](../e2e-agent/suites/M9-voz-elevenlabs.md), [plantilla de entorno](../.env.example) y la [arquitectura interactiva](wellmart-roc-architecture.html).

## Contenido

- [Arquitectura de las dos funciones](#arquitectura-de-las-dos-funciones)
- [Seguridad · `@Order(0)` y `@Order(2)`](#seguridad--order0-y-order2)
- [Aislamiento del cliente · D1 y RF-28](#aislamiento-del-cliente--d1-y-rf-28)
- [Verificación de la respuesta · RF-08](#verificación-de-la-respuesta--rf-08)
- [Aprobación humana · RF-04](#aprobación-humana--rf-04)
- [Diccionarios de pronunciación y keyterms](#diccionarios-de-pronunciación-y-keyterms)
- [Configuración](#configuración)
- [Demostración en vivo con un túnel HTTPS](#demostración-en-vivo-con-un-túnel-https)
- [Suite M9 sin conexión al proveedor](#suite-m9-sin-conexión-al-proveedor)
- [Auditoría de voz sin PII](#auditoría-de-voz-sin-pii)

## Arquitectura de las dos funciones

La voz añade dos recorridos del operador sobre el copiloto existente. Ambos reutilizan la búsqueda de conocimiento, las vistas de pedidos de solo lectura y el verificador de RF-08. La interfaz está en [`home.html`](../src/main/resources/templates/home.html) (`#voz-agente`), [`agente-voz.js`](../src/main/resources/static/js/agente-voz.js), [`voz.js`](../src/main/resources/static/js/voz.js), [`evidencia.js`](../src/main/resources/static/js/evidencia.js), [`iconos.js`](../src/main/resources/static/js/iconos.js) y [`voz.css`](../src/main/resources/static/css/voz.css). La hoja de estilos usa solo tokens `--wm-*` y 0 colores literales. `evidencia.js` incorpora `resaltarFuente`, `mostrarProducto` y `mostrarAlertaEscalamiento`.

[`ElevenLabsProperties`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsProperties.java) enlaza `wellmart.voz.*`. El modelo TTS predeterminado es `eleven_flash_v2_5` y puede configurarse a `eleven_v4_turbo`. Scribe usa `scribe_v3_live` con cierre manual. El formato de salida predeterminado es `mp3_44100_128`. [`ElevenLabsApiClient`](../src/main/java/cloud/bigfito/rag/service/voz/ElevenLabsApiClient.java), [`ElevenLabsHttpClient`](../src/main/java/cloud/bigfito/rag/service/voz/ElevenLabsHttpClient.java) y [`LectorTts`](../src/main/java/cloud/bigfito/rag/service/voz/LectorTts.java) envían `?output_format=` y aceptan fragmentos de cierre de TTS con `alignment` en `null` o con `audio_base64` vacío.

En `/home`, identificar al cliente habilita los botones de conexión de chat y voz disponibles. El operador elige cuándo pulsarlos. Los hilos antiguos sin cliente se consultan en modo de solo lectura. **Conectar agente** inicia la conversación con Spring AI y Claude Opus 5.5. El operador puede dictar, revisar y enviar la consulta, y pedir **Leer la respuesta** en cada turno verificado. El panel de ElevenAgents y su script solo se cargan si `wellmart.voz.habilitado` y `wellmart.voz.agente-conversacional.habilitado` están activos. El segundo vale `false` por defecto. Ocultar el panel conserva los endpoints de integración.

### Función 1 · ElevenAgents híbrido ES/EN

El agente conversacional se configura mediante `ELEVENLABS_AGENT_ID` (ejemplo en `.env.example`: `agent_xxxxxxxxxxxxxxxxxxxxxxxxxxxx`). Usa `eleven_flash_v2_5`, parte del español y puede cambiar a inglés en cada turno. Las voces premade de ejemplo son `EXAVITQu4vr4xnSDxMaL` (Sarah, ES) y `XrExE9yKIg1WjnnlVkGX` (Matilda, EN, afinada para `eleven_v2_5_flash`). Consumen 0 cupos de voz.

1. El operador autenticado inicia la sesión con [`POST /voz/agente-sesion`](../src/main/java/cloud/bigfito/rag/controller/voz/VozAgenteSesionController.java). La cadena web (`@Order(2)`) exige `JSESSIONID` y CSRF. Si el servidor no puede confirmar al cliente de la sesión, devuelve 409 `cliente_requerido` sin solicitar una URL firmada ni emitir sesión. El navegador permanece desconectado. En caso de éxito el JSON es `{signedUrl, locale, dynamicVariables:{session_token, locale, has_customer}}`. No incluye un `clienteId` en claro, PII ni secretos.
2. ElevenAgents llama al LLM propio en [`POST /api/elevenlabs/v1/chat/completions`](../src/main/java/cloud/bigfito/rag/controller/voz/CustomLlmController.java). El flujo predeterminado es SSE al estilo OpenAI: `Content-Type: text/event-stream; charset=UTF-8`, `X-Accel-Buffering: no`, `data: {json}\n\n` y cierre `data: [DONE]\n\n`. El turno pasa por [`CopilotoService`](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) y [`VerificadorRespuesta`](../src/main/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuesta.java).
3. Las herramientas de servidor viven bajo [`/api/elevenlabs/tools`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenAgentsToolsController.java):
   - `POST /api/elevenlabs/tools/politicas` ejecuta la búsqueda híbrida bilingüe (`es`/`en`) de [`BusquedaConocimientoService`](../src/main/java/cloud/bigfito/rag/service/busqueda/BusquedaConocimientoService.java) bajo `Mensajes.conIdioma`.
   - `POST /api/elevenlabs/tools/pedido` lee el pedido del cliente ligado al `sessionToken` opaco de [`RegistroSesionVoz`](../src/main/java/cloud/bigfito/rag/service/voz/RegistroSesionVoz.java).
   - `POST /api/elevenlabs/tools/precio` devuelve el precio de lista con la referencia `producto:<SKU>` desde [`CopilotoPedidoRepository`](../src/main/java/cloud/bigfito/rag/repository/copiloto/herramientas/CopilotoPedidoRepository.java).
4. Al terminar la llamada, [`POST /api/elevenlabs/webhooks/post-call`](../src/main/java/cloud/bigfito/rag/controller/voz/ElevenLabsWebhookController.java) revoca el token de sesión y puede registrar una propuesta de memoria pendiente.

### Función 2 · Pipeline modular de tres momentos

Este es el flujo predeterminado de voz. [`VozPipelineController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozPipelineController.java) expone los dos endpoints web. Los tres momentos son Escuchar, Revisar y Leer la respuesta.

1. **Escuchar.** `POST /voz/scribe-token` ([`VozPipelineController`](../src/main/java/cloud/bigfito/rag/controller/voz/VozPipelineController.java) y [`KeytermsClienteService`](../src/main/java/cloud/bigfito/rag/service/voz/KeytermsClienteService.java), `@Order(2)` con `JSESSIONID` y CSRF) devuelve un token `realtime_scribe`, los keyterms base ES/EN y los folios `WM-*`, SKU y nombres localizados del cliente activo. Una lista blanca y un filtro anti-PII dejan 0 PII en esa lista. El navegador usa Scribe v3 Live con `CommitStrategy.MANUAL` y `update_keyterms`. El navegador abre el WebSocket con `audio_format=pcm_16000` y envía mensajes `input_audio_chunk` con audio mono PCM16 little-endian en Base64, `sample_rate: 16000` y `commit: false`. **Terminar y revisar** reúne el audio PCM pendiente (menos de 128 ms), detiene el micrófono y envía ese audio en el último `input_audio_chunk` con `commit: true`. El campo `audio_base_64` queda vacío solo si no quedan muestras.
2. **Revisar.** El operador revisa en `#customer-query` el texto de `committed_transcript` o el último parcial si vence el plazo de espera. Solo **Enviar** consulta al copiloto.
3. **Leer la respuesta.** `POST /voz/sintetizar` ([`VozPipelineService`](../src/main/java/cloud/bigfito/rag/service/voz/VozPipelineService.java) y [`AlineadorAudioEvidencia`](../src/main/java/cloud/bigfito/rag/service/voz/AlineadorAudioEvidencia.java)) comprueba la propiedad RF-44 con `obtenerConversacionVigentePropia`, sintetiza las oraciones verificadas con TTS Stream with Timestamps (`voiceId[locale]`, modelo y el PLS del idioma) y devuelve `[inicioMs, finMs]` exactos por oración. Si la expansión del PLS cambia el texto hablado, un respaldo proporcional determinista sigue entregando esos intervalos. `voz.js` mantiene la sincronía al milisegundo sobre `WellmartEvidencia` y el salto por clic en escritorio y en el viewport `390x844`. El fragmento de respuesta es [`copilot-response.html`](../src/main/resources/templates/fragments/copilot-response.html).

La barra `#voz-lectura-barra` incluye el control `#voz-leer-progreso` y el contador `#voz-leer-tiempo`. El deslizador verde muestra el tiempo transcurrido y el total (`m:ss / m:ss`). Al moverlo, la frase y su evidencia se actualizan incluso en pausa. Al terminar, la barra se oculta tras 1200 ms sin quitar el foco al cuadro de consulta. Al pausar, aparece **Lectura en pausa** y el icono cambia de `player-pause` a `player-play`. Si mueves el control durante el aviso **Lectura completada**, la barra permanece abierta en pausa hasta que elijas **Reanudar**.

## Seguridad · `@Order(0)` y `@Order(2)`

[`ElevenLabsSeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/voz/ElevenLabsSeguridadConfig.java) registra una cadena `@Order(0)` con `securityMatcher("/api/elevenlabs/**")`. La cadena es stateless, CSRF está desactivado y el secreto compartido se compara en tiempo constante con `MessageDigest.isEqual` desde `Authorization: Bearer` o `X-ElevenLabs-Secret`. Un secreto ausente o incorrecto responde 401 JSON y falla cerrado. [`SeguridadConfig`](../src/main/java/cloud/bigfito/rag/config/acceso/SeguridadConfig.java) conserva sus cadenas `@Order(1)` y `@Order(2)`. Las rutas del operador bajo `/voz/**` siguen en la cadena web (`@Order(2)`): `JSESSIONID`, CSRF y operador autenticado.

## Aislamiento del cliente · D1 y RF-28

Los pedidos permanecen en PostgreSQL (D1). `POST /api/elevenlabs/tools/pedido` toma `clienteId` solo del `sessionToken` opaco guardado en `RegistroSesionVoz`. Un `customer_id` libre enviado por el modelo se ignora. Sin una sesión de voz válida la herramienta responde `REQUIERE_CLIENTE` y no entrega filas del pedido. Las consultas usan las vistas `*_en` de solo lectura mediante `CopilotoPedidoRepository`. `POST /voz/agente-sesion` nunca devuelve el identificador del cliente en claro.

## Verificación de la respuesta · RF-08

`POST /api/elevenlabs/v1/chat/completions` no transmite un borrador sin revisar. `CopilotoService` produce el turno y `VerificadorRespuesta` aplica RF-08 en español y en inglés antes de emitir cualquier oración en el flujo SSE. Las cortesías pueden resolverse en local. El caso de seguridad de M9 exige `text/event-stream`, contenido del asistente, `finish_reason` igual a `stop` y el cierre `data: [DONE]`.

## Aprobación humana · RF-04

[`PropuestasVozService`](../src/main/java/cloud/bigfito/rag/service/voz/PropuestasVozService.java) trata el resumen posterior a la llamada. El webhook revoca de forma atómica el `sessionToken`. La privacidad usa [`MemoriaClienteService.motivoDeRechazoDelResumen`](../src/main/java/cloud/bigfito/rag/service/memoriacliente/MemoriaClienteService.java). Si se guarda algo, es solo una propuesta pendiente (`guardadaEnMemoria: false`). El recorrido de voz hace 0 llamadas a `guardarAprobada`. La memoria de largo plazo sigue exigiendo la aprobación posterior del operador.

## Diccionarios de pronunciación y keyterms

[`pronunciacion-es.pls`](../src/main/resources/voz/pronunciacion-es.pls) y [`pronunciacion-en.pls`](../src/main/resources/voz/pronunciacion-en.pls) son léxicos W3C PLS 1.0 con 24 lexemas cada uno. [`keyterms-es.txt`](../src/main/resources/voz/keyterms-es.txt) y [`keyterms-en.txt`](../src/main/resources/voz/keyterms-en.txt) tienen 36 términos cada uno y 0 PII. Los catálogos añaden 38 claves `voz.*` en `messages*.properties` (809 claves únicas por idioma). [`MensajesCliente`](../src/main/java/cloud/bigfito/rag/controller/idioma/MensajesCliente.java) exporta 192 claves en `/js/i18n/{es|en}.js`.

## Configuración

Copia los nombres desde [`.env.example`](../.env.example). No versiones valores reales. Conserva las credenciales en un archivo de entorno privado.

| Variable | Función |
|---|---|
| `WELLMART_VOZ_HABILITADO` | Activa o desactiva los recorridos de voz. |
| `WELLMART_VOZ_AGENTE_CONVERSACIONAL_HABILITADO` | Muestra ElevenAgents en `/home` si la voz está activa. Por defecto vale `false`. |
| `ELEVENLABS_SCRIBE_MODEL` | Modelo de transcripción. Por defecto se usa `scribe_v3_live` con cierre manual. |
| `ELEVENLABS_APIKEY` | Clave de la API saliente de ElevenLabs. |
| `ELEVENLABS_WEBHOOK_SECRET` | Secreto compartido de `/api/elevenlabs/**`. |
| `ELEVENLABS_BASE_URL` | URL base del proveedor. El valor de la plantilla es `https://api.elevenlabs.io`. |
| `ELEVENLABS_AGENT_ID` | Identificador del agente en tu cuenta de ElevenLabs (ver `.env.example`). |
| `ELEVENLABS_TTS_MODEL` | `eleven_flash_v2_5` por omisión; también se admite `eleven_v4_turbo`. |
| `ELEVENLABS_VOICE_ID_ES` | Identificador de la voz en español. La voz premade aprovisionada es `EXAVITQu4vr4xnSDxMaL`. |
| `ELEVENLABS_VOICE_ID_EN` | Identificador de la voz en inglés. La voz premade aprovisionada es `XrExE9yKIg1WjnnlVkGX`. |
| `ELEVENLABS_DICT_ID_ES` / `ELEVENLABS_DICT_VER_ES` | Identificador y versión del diccionario de pronunciación en español. |
| `ELEVENLABS_DICT_ID_EN` / `ELEVENLABS_DICT_VER_EN` | Identificador y versión del diccionario de pronunciación en inglés. |

Sin clave de API, las llamadas salientes permanecen bloqueadas. Sin secreto de webhook, se rechazan las llamadas entrantes a `/api/elevenlabs/**`.

## Demostración en vivo con un túnel HTTPS

ElevenLabs debe alcanzar la aplicación local por HTTPS. Un túnel temporal de `cloudflared` o `ngrok` puede exponer `127.0.0.1:8081`. Úsalo solo en una instancia de prueba desechable.

1. Arranca la aplicación en loopback como indica la [guía técnica](guia-tecnica.md#-cómo-arrancar-la-aplicación). Confirma `http://127.0.0.1:8081/login`.
2. Define `ELEVENLABS_AGENT_ID` y el resto de variables de voz en tu archivo de entorno privado `.env` (siguiendo `.env.example`). Nunca versiones secretos, identificadores privados, URL firmadas ni nombres de túnel que incrusten credenciales.
3. Abre un túnel HTTPS de corta duración hacia `127.0.0.1:8081`, por ejemplo `cloudflared tunnel --url http://127.0.0.1:8081` o `ngrok http 8081`. Apunta el LLM propio, las herramientas y el webhook posterior a la llamada de ese origen HTTPS más las rutas de los [contratos de la aplicación](contratos-aplicacion.md).
4. Detén el túnel y la aplicación al terminar. No dejes una URL pública unida a un laboratorio con sesiones de operador.

Una llamada en vivo consume créditos del proveedor. Prefiere la suite M9 sin conexión salvo que exista una autorización aparte para ese gasto.

## Suite M9 sin conexión al proveedor

[`M9-voz-elevenlabs.md`](../e2e-agent/suites/M9-voz-elevenlabs.md) se ejecuta con 0 créditos de ElevenLabs y 0 créditos de Anthropic. Arranca [`conexion-local.mjs`](../e2e-agent/scripts/conexion-local.mjs) y [`elevenlabs-local.mjs`](../e2e-agent/scripts/elevenlabs-local.mjs) en loopback y sigue el arranque aislado de la suite. `--sin-llm` expande 8 casos de M9; `--completo` añade un noveno caso de humo en vivo que sigue exigiendo autorización independiente.

En la ejecución histórica de `5c0d6ae`, M9 cerró **8/8 PASA** en un navegador real (Chromium Headless Shell 159 / Playwright 1.66.1) a `1440x900` y `390x844`, con 0 errores de consola o de red. El preparador expande **257** casos en `--sin-llm` (249 de M1–M8 + 8 de M9) y **278** en `--completo` (269 de M1–M8 + 9 de M9). Consulta la [guía E2E](../e2e-agent/README.md).

En `main` (`v1.0.0`), Java pasó **1 828** pruebas en **129** clases y Node pasó **459** casos en **21** archivos, sin fallos. Las **138** pruebas de los seis archivos de frontend incluyen el deslizador y el cierre automático de `voz.js`. Python pasó **121** pruebas (13 de corpus y 108 de migración) y PowerShell completó **133** comprobaciones (2/2 contratos).

## Auditoría de voz sin PII

Los seis eventos `AUD-05` quedan en `wellmart.auditoria`: `VOZ_SCRIBE_TOKEN`, `VOZ_TTS_SINTETIZADO`, `VOZ_AGENTE_SESION_INICIADA`, `VOZ_AGENTE_SESION_RECHAZADA`, `VOZ_WEBHOOK_PROCESADO` y `VOZ_TOOL_EJECUTADA`. Sin cliente válido, `POST /voz/agente-sesion` registra `VOZ_AGENTE_SESION_RECHAZADA` con `motivo=cliente_requerido`. La bitácora no guarda tokens Scribe, `signedUrl`, `sessionToken`, audio en Base64, resúmenes posteriores a la llamada, cabeceras ni firmas de ElevenLabs. El detalle del formato está en los [contratos de la aplicación](contratos-aplicacion.md#auditoría-operativa-sin-pii).
