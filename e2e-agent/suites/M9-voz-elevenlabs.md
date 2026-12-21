# M9 · Voz ElevenLabs ES y EN

Seguir el [contrato de ejecución](../AGENTS.md) y el [arranque](../README.es.md#arranque). Ejecutar los ocho casos comunes en orden, en navegador real y con **0 créditos**. `--completo` añade un noveno caso sujeto a autorización independiente. Mantener los ocho primeros en local en ambos modos. Las dimensiones de la tabla son las del viewport en píxeles CSS.

## Arranque aislado

Desde la raíz, usar la semilla y el dataset de pruebas. Generar el dataset solo si falta. Elegir un nombre de corrida nuevo y leer `target/e2e-agent/voz-m9-01/plan.json` antes de navegar.

```sh
node e2e-agent/scripts/extraer-datos.mjs
node e2e-agent/scripts/preparar-corrida.mjs voz-m9-01 --sin-llm M9
```

Usar PostgreSQL y MongoDB de pruebas en loopback con la semilla sintética, un operador de laboratorio y MongoDB en réplica de un nodo. Antes de invocar Compose fijar `COMPOSE_DISABLE_ENV_FILE=1` y usar exclusivamente variables de proceso. En un laboratorio con los servicios `postgres` y `mongodb`, levantar ambos con `docker compose up -d postgres mongodb`. Si se proporciona el manifiesto por entrada estándar, usar el mismo proyecto y manifiesto al arrancar y al detener, por ejemplo `docker compose -p wellmart-e7-m9 -f - up -d postgres mongodb`. El Compose de la raíz llama al servicio `mongod` y monta datos persistentes. Para una ejecución desechable usar un proyecto separado, almacenamiento temporal y puertos 5432 y 27017 publicados solo en `127.0.0.1`.

Arrancar cada servicio Node en una terminal propia y verificar que solo escucha en `127.0.0.1`.

```sh
node e2e-agent/scripts/conexion-local.mjs
```

```sh
node e2e-agent/scripts/elevenlabs-local.mjs
```

[Conexión local](../scripts/conexion-local.mjs) atiende el saludo y la despedida en el puerto 18081. [ElevenLabs local](../scripts/elevenlabs-local.mjs) atiende HTTP y WebSocket en el 18082. Bloquear salidas a proveedores tanto de la app como del navegador. Si un puerto pertenece a una instancia desconocida o no se comprueba el aislamiento, marcar BLOQUEADA la prueba afectada.

En otra terminal desechable, iniciar Spring Boot con variables de proceso. Los marcadores del ejemplo son ficticios. Usar un destino inexistente para la importación opcional de configuración y el acceso de pruebas provisto por el entorno. En otros sistemas exportar las mismas variables y usar `./mvnw`.

```powershell
$env:WELLMART_ENV_FILE = 'target/e2e-agent/voz-m9-01/sin-configuracion-local'
$env:SPRING_AI_ANTHROPIC_BASE_URL = 'http://127.0.0.1:18081'
$env:ANTHROPIC_API_KEY = 'local'
$env:WELLMART_VOZ_HABILITADO = 'true'
$env:WELLMART_VOZ_AGENTE_CONVERSACIONAL_HABILITADO = 'true'
$env:WELLMART_VOZ_BASE_URL = 'http://127.0.0.1:18082'
$env:ELEVENLABS_BASE_URL = $env:WELLMART_VOZ_BASE_URL
$env:ELEVENLABS_APIKEY = 'clave-local-e7'
$env:ELEVENLABS_WEBHOOK_SECRET = 'secreto-local-e7'
$env:ELEVENLABS_AGENT_ID = 'agent-local-e7'
$env:ELEVENLABS_VOICE_ID_ES = 'voz-es-local'
$env:ELEVENLABS_VOICE_ID_EN = 'voz-en-local'
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8081"
```

Abrir `http://127.0.0.1:8081/login` en un perfil limpio y acceder a `/home` con un operador de prueba. Cambiar ES o EN por el selector y verificar `document.documentElement.lang`. Sin cliente comprobar que Conectar e Iniciar agente están deshabilitados y el aviso está localizado. Un POST local directo a `/voz/agente-sesion` con CSRF debe devolver 409 `cliente_requerido` sin URL firmada ni WebSocket. Identificar un cliente de prueba por [M2](M2-clientes-identificacion.md) antes de cada conexión y comprobar que no hay inicio automático. Para el dictado y la lectura pulsar Conectar agente. Descartar borradores entre casos y desconectar al terminar sin guardar resúmenes.

### WebSockets del navegador

La dirección de Spring Boot solo gobierna las peticiones del servidor. Scribe construye su propia URL en el navegador. Antes de iniciar voz, aplicar en la página estos puntos de extensión después de cada carga o cambio de idioma. El agente comprueba su destino y Scribe abre directamente el socket local con el idioma activo. La captura vacía evita grabar al operador.

```js
const origenVoz = "ws://127.0.0.1:18082";
WellmartAgenteVoz.configurar({
  crearWebSocket(destino) {
    const url = new URL(destino);
    if (url.origin !== origenVoz || url.pathname !== "/ws/convai") throw Error("Destino no permitido");
    return new WebSocket(url);
  }
});
WellmartVoz.configurar({
  crearWebSocket(destino) {
    const parametros = new URL(destino).searchParams;
    const idioma = parametros.get("language_code");
    if (!["es", "en"].includes(idioma)) throw Error("Idioma inesperado");
    if (parametros.get("audio_format") !== "pcm_16000" || parametros.get("commit_strategy") !== "manual") {
      throw Error("Formato o cierre inesperado");
    }
    return new WebSocket(origenVoz + "/v1/speech-to-text/realtime?language_code=" + idioma
      + "&audio_format=pcm_16000&commit_strategy=manual");
  },
  capturarMicrofono: () => new MediaStream()
});
```

## Casos comunes

| ID | Viewport | Acción y aceptación |
|---|---|---|
| M9-agente-es | 1440x900 | En `lang="es"` pulsar Iniciar agente. Exigir `POST /voz/agente-sesion` 200, aviso de transcripción, intervención y respuesta ES. Comprobar las tres herramientas de ElevenAgents, el precio bajo «Precio de lista» y el cierre limpio. |
| M9-agente-en | 1440x900 | En `lang="en"` repetir con Start agent y Stop agent. Exigir sesión y respuesta EN, etiquetas, aviso y alerta en inglés, las tres herramientas y «List price» sin «Precio de lista». |
| M9-agente-error | 1440x900 | Provocar `503 voz_no_configurada` en `POST /voz/agente-sesion`. Exigir aviso localizado, estado desconectado, inicio disponible y cero sockets nuevos. Comprobar edición del chat y todo [M1-04](M1-acceso-sesion.md). |
| M9-escuchar-revisar-es | 1440x900 | En ES pulsar Escuchar al cliente. Exigir `POST /voz/scribe-token` 200, `languageCode` igual a `es` y parcial en español. Pulsar Terminar y revisar, cotejar el texto final editable y el panel de revisión con cero envíos automáticos. |
| M9-escuchar-revisar-en | 1440x900 | En EN repetir con Listen to the customer y Finish and review. Verificar `languageCode` igual a `en`, parcial y final ingleses, Review what was understood y cero envíos automáticos. Sin mezcla ES. |
| M9-leer-sync-escritorio | 1440x900 | Pulsar Leer la respuesta en un turno verificado. Exigir `POST /voz/sintetizar` 200, tiempos en milisegundos, selección documental y de producto en el panel de evidencia, salto por clic, pausa, reanudación y detención. |
| M9-leer-sync-movil | 390x844 | Repetir la lectura y el salto por toque a otra frase. Verificar B-01 en la cita y el producto. La evidencia en línea permanece abierta tras un único toque, sin doble alternancia ni desbordamiento horizontal. |
| M9-seguridad-api | 1440x900 | Desde el navegador comprobar los cuatro contratos de integración descritos abajo. Registrar únicamente estados, resultado de las aserciones y cierre del flujo. |

### Agente y degradación

Observar desde el inicio el panel de evidencia, los mensajes de `#voz-agente-transcripcion` y los tipos de evento. Confirmar idioma de `conversation_initiation_client_data`, metadatos, `ping`/`pong` y `user_transcript`. Antes de `agent_response` verificar los efectos transitorios de cada `client_tool_call` y tres `client_tool_result` con `is_error: false`.

1. `resaltar_fuente` muestra `POL-DEVO-001#2`.
2. `mostrar_producto` muestra `producto:WM-CC-2401`, país MX e importe equivalente a 349.00 MXN.
3. `mostrar_alerta_escalamiento` hace visible `#voz-agente-alerta` en el idioma activo.

Pulsar `#voz-agente-detener`. Confirmar socket cerrado, `WellmartAgenteVoz.estado()` igual a `desconectado` y `#voz-agente-iniciar` habilitado. Para la prueba negativa deshabilitar la voz solo en una instancia temporal o interceptar únicamente esa respuesta en el navegador con estado 503 y JSON `{"error":"voz_no_configurada"}`. Anotar el método y retirar la intervención al terminar. En M1-04 visitar Conversación, Pedidos, FAQs, Políticas e Historial con un solo `aria-current=page` por destino. Abrir y cerrar la cuenta también con teclado sin perder la sesión.

### Momento 1 · Scribe y revisión

En ES esperar «¿Puedo devolver» y luego «¿Puedo devolver este producto?». En EN esperar «Can I return» y después «Can I return this product?».

Antes de `#voz-escuchar` contar eventos `submit` del `#query-form`, solicitudes de envío del chat y turnos del hilo. Exigir `audio_format=pcm_16000`, `CommitStrategy.MANUAL` (valor `manual`), `update_keyterms` y `partial_transcript` visible en `#voz-escucha-parcial`. Pulsar `#voz-terminar-revisar` una vez. Confirmar el cierre manual con `{"message_type":"input_audio_chunk","audio_base_64":"","sample_rate":16000,"commit":true}` y la recepción de `committed_transcript`, cierre del socket, estado `revision`, `#voz-revisar-panel` visible y texto final en `#customer-query`. Editar sin enviar y comprobar que los tres contadores permanecen iguales. El respaldo por espera agotada no demuestra recepción del mensaje final.

### Momento 3 · Lectura sincronizada

Usar una conversación vigente del operador y un turno con dos frases verificadas, una cita documental y un producto. Verificar sus referencias según [M6](M6-historial-fuentes.md). El saludo por sí solo carece de esa evidencia. Si está autorizada la siembra en un laboratorio desechable, preparar previamente un turno con la sección 2 de POL-DEVO-001 y la ficha de WM-CC-2401 por medio de `VerificadorRespuesta` y `ConversacionMemoriaService.registrarRespuestaVerificada`. Recuperarlo desde el historial del operador. Si falta el turno, registrar el impedimento. Conservar el POST real, la respuesta con tiempos y los controladores reales `WellmartVoz` y `WellmartEvidencia`.

1. Activar `button[data-voz-leer][data-turno-indice]`. Comprobar audio no vacío, `frases` con intervalos ordenados dentro de `duracionTotalMs` y correspondencia entre `inicioMs` y `data-voz-inicio-ms`. Para medir el tiempo se puede conservar una referencia al reproductor con `WellmartVoz.configurar({ crearAudio })`. Declarar cualquier reloj de prueba utilizado.
2. Durante la reproducción cotejar `currentTime * 1000` con el intervalo, `WellmartVoz.estado().fraseActiva`, `.voz-frase-activa` y la cita `.cite-inline[data-cite]` seleccionada. Pausar con `#voz-leer-pausar` y verificar «Lectura en pausa», el icono de reproducción y el tiempo transcurrido y total en `#voz-leer-tiempo`. Mover `#voz-leer-progreso` y comprobar que la frase y la evidencia cambian sin reanudar la lectura. Hacer clic en otra frase o cita (click-to-seek), medir el salto al milisegundo con `Math.round(currentTime * 1000) === inicioMs` y comprobar el cambio de evidencia.
3. En móvil comprobar tras el toque y el siguiente cuadro que hay una sola `.evidencia-linea` visible junto a la cita activa, `aria-expanded="true"` y `document.documentElement.scrollWidth <= document.documentElement.clientWidth`. Alternar entre documento y producto con un toque por destino. Reanudar, comprobar avance y detener con `#voz-leer-detener`. Exigir barra oculta, sin frase activa y foco devuelto al botón de lectura.
4. Repetir la lectura y dejarla terminar. Verificar «Lectura completada», progreso al 100 % y tiempo total a ambos lados. La barra debe ocultarse tras 1,2 segundos sin quitar el foco a `#customer-query` si se está escribiendo. En otra reproducción, mover el control durante ese intervalo y comprobar que la barra permanece abierta en pausa y permite reanudar.

### Seguridad de la integración

Desde el origen local ejecutar POST JSON bajo `/api/elevenlabs`. Mostrar en el navegador un resumen saneado de los resultados. Desde el segundo paso usar únicamente el marcador efímero de integración en `X-ElevenLabs-Secret`.

1. Sin secreto, exigir 401 JSON `unauthorized` en `/tools/pedido` incluso con la sesión del operador abierta.
2. Con `{"folio":"WM-0016","customer_id":1}` en `/tools/pedido` y sin sesión de voz válida exigir 200 `REQUIERE_CLIENTE`. El identificador libre se ignora. Ningún dato del pedido, líneas, pagos o devoluciones (D1 y RF-28).
3. En `/v1/chat/completions` enviar `{"stream":true,"messages":[{"role":"user","content":"Hola"}]}`. Esta cortesía se resuelve localmente. Exigir 200 `text/event-stream`, contenido del asistente, `finish_reason` igual a `stop` y cierre SSE `data: [DONE]`.
4. En `/webhooks/post-call` usar un `conversation_id` y un `summary` sintéticos sin sesión de cliente. Exigir 200 `SIN_CLIENTE` y `guardadaEnMemoria: false` (RF-04). No aprobar propuestas.

## Solo `--completo`

| ID | Viewport | Acción y aceptación |
|---|---|---|
| M9-humo-vivo | 1440x900 | Exclusivamente con autorización expresa del usuario para el proveedor y un tope verificable de **≤ 3,000 créditos**. En un entorno de prueba separado iniciar una sesión breve, comprobar respuesta localizada a un saludo sintético y detener. Registrar consumo antes y después. Sin permiso o sin control del límite, marcar BLOQUEADA sin llamar al proveedor. |

## Evidencia y cierre

Limitar cada espera de UI a 30 s. Para cada ID guardar `casos/<ID>.json` conforme al [esquema](../plantillas/caso-resultado.schema.json) y `capturas/<ID>.png` saneada. Anotar idioma, viewport, acciones, medidas, códigos previstos y resultados. Revisar consola y red por caso, distinguiendo el 503 y el 401 previstos de los errores inesperados. Omitir cabeceras, cookies, credenciales, tokens, URL firmadas, datos privados, grabaciones y trazas completas. Enmascarar antes de guardar y revisar los píxeles. Sin evidencia verificable aplicar los criterios de bloqueo del contrato.

Consolidar con `node e2e-agent/scripts/consolidar-reporte.mjs voz-m9-01` y cotejar los ocho resultados en `INFORME.md` y `resultados.json`. Cerrar la sesión, detener la aplicación y ambos servicios Node con Ctrl+C y parar los contenedores temporales con `docker compose stop postgres mongodb`. Conservar volúmenes y comprobar que se liberaron los puertos 8081, 18081, 18082, 5432 y 27017.
