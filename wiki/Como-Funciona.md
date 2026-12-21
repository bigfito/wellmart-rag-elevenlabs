[English](How-It-Works.md) · **Español (México)**

# Cómo funciona

## Sigue una consulta de devolución

1. **Elige el idioma.** Usa `ES | EN` en el inicio de sesión, en el encabezado de pantallas estrechas o en la barra lateral de escritorio. Cambiar de idioma conserva el cliente y el hilo. Los mensajes previos mantienen su idioma original.
2. **Busca la regla.** La búsqueda híbrida combina palabras exactas y significado. Filtra preguntas frecuentes y secciones de políticas por `metadata.locale` y comprueba la vigencia. Un turno nuevo en inglés usa fuentes en inglés aunque el anterior haya sido en español.
3. **Comprueba el pedido si hace falta.** Ante una consulta privada sin cliente seleccionado, la aplicación pide identificarlo antes de buscar o llamar a Claude. Una vez identificado, la aplicación puede listar todos los pedidos de ese cliente. Por defecto, el turno permite consultas sin tope de llamadas. Un valor positivo en `wellmart.copiloto.maximo-herramientas` fija un máximo compartido.
4. **Redacta y comprueba.** Claude Opus 5.5 recibe instrucciones específicas en español o inglés. El verificador determinista `RF-08` comprueba citas y cifras en ambos idiomas. Consulta [Seguridad, privacidad y confianza](Seguridad-Privacidad-y-Confianza.md).
5. **Abre la evidencia.** Selecciona una frase en el **Hilo de Evidencia**. El pasaje citado aparece a un lado en escritorio o debajo en pantallas pequeñas. Un botón `producto:<SKU>` abre los detalles del producto que respaldan la respuesta.

[Ver el diagrama de arquitectura](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/img/arquitectura.png) · [Explorar la guía de diseño v2](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/branding/BRANDING.es.md)

La página interactiva de arquitectura está en `docs/wellmart-roc-architecture.html` del repositorio e incluye ahora la capa de voz ElevenLabs debajo del turno existente.

## Cómo elige el idioma la aplicación

El selector `ES | EN` envía `POST /idioma` con protección CSRF. La cookie `wellmart_lang` guarda `es` o `en` durante 30 días. Sin una cookie válida, se elige inglés si la primera preferencia de peso positivo del navegador en `Accept-Language` es `en` o `en-*`. En los demás casos se usa español.

`GET /js/i18n/{es|en}.js` entrega los mensajes al navegador. Cada idioma tiene 809 claves únicas en `messages*.properties`, incluidas 38 claves `voz.*`, más 48 de validación. La [matriz de trazabilidad](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/matriz-trazabilidad.es.md) relaciona la implementación bilingüe con sus pruebas.

## Cómo funciona la voz bilingüe

La voz está implementada en español e inglés. El operador permanece en la misma conversación v2.

En `/home`, identificar al cliente habilita los botones de conexión de chat y voz disponibles. El operador elige cuándo pulsarlos. Los hilos antiguos sin cliente se consultan en modo de solo lectura. **Conectar agente** inicia la conversación con Spring AI y Claude Opus 5.5. El operador puede dictar, revisar y enviar la consulta, y pedir **Leer la respuesta** en cada turno verificado. El panel de ElevenAgents y su script solo se cargan si `wellmart.voz.habilitado` y `wellmart.voz.agente-conversacional.habilitado` están activos. El segundo vale `false` por defecto. Ocultar el panel conserva los endpoints de integración.

**Sesión híbrida de ElevenAgents.** `Iniciar agente` / `Start agent` envía `POST /voz/agente-sesion` con la sesión web del operador y CSRF. El servidor emite un `sessionToken` opaco y una URL firmada. ElevenAgents llama después a las herramientas de servidor `politicas`, `pedido` y `precio`, y al Custom LLM en `/api/elevenlabs/v1/chat/completions`, que transmite por SSE las frases verificadas del copiloto. El webhook posterior a la llamada solo guarda una propuesta pendiente de `RF-04`. El identificador de agente configurado es `agent_7801mabftmemff2se2rhv8tzqjnz`.

**Flujo de tres momentos.** **Escuchar** / **Listen** abre Scribe v3 Live con cierre manual. El navegador abre el WebSocket con `audio_format=pcm_16000` y envía mensajes `input_audio_chunk` con audio mono PCM16 little-endian en Base64, `sample_rate: 16000` y `commit: false`. **Terminar y revisar** detiene el micrófono y envía un último `input_audio_chunk` con `audio_base_64: ""` y `commit: true`. **Revisar** / **Review** muestra la transcripción confirmada para que el operador la corrija; no se consulta nada hasta que el operador la envía. **Leer la respuesta** / **Read aloud** sintetiza un turno verificado con el modelo `eleven_flash_v2_5`, marcas de tiempo y sincronía con el Hilo de Evidencia. El español usa la voz Sarah y el inglés usa Matilda. Hay diccionarios PLS para ES y EN. Los keyterms no llevan PII.

La consulta de pedidos en las herramientas de voz usa el `sessionToken` opaco. Un `customer_id` libre enviado por el modelo se ignora (D1 / RF-28). Consulta [Seguridad, privacidad y confianza](Seguridad-Privacidad-y-Confianza.md).

## Dónde se guarda la evidencia

La base `wellmart` de MongoDB tiene **seis colecciones** y **15 índices regulares y TTL propios** (21 con los seis índices `_id_`). Los siete índices de Search y Vector Search de Atlas se cuentan aparte. El host de Atlas sigue siendo `cluster-gcp-mx.dehxap.mongodb.net`.

| Colecciones | Contenido | Índices de Search y Vector Search |
|---|---|---|
| `faq` | 174 preguntas frecuentes (87 ES + 87 EN) | `faq_search_index`, `faq_vector_index` |
| `policy` | 454 secciones (227 ES + 227 EN) de 55 políticas | `policy_search_index`, `policy_vector_index` |
| `session`, `session_event` | Hilos y sus eventos | `session_text_index`, `session_autoembed_index` en `session` |
| `customer_memory` | Memorias aprobadas del cliente | `memory_autoembed_index` |
| `usuario` | Cuentas de operadores | Ninguno |

En Community, los dos índices vectoriales de memoria se llaman `session_vector_index` y `memory_vector_index`, como muestra el [script de memoria](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-models/mongodb-model/04-memoria-colecciones-e-indices.js).

La búsqueda textual usa `lucene.spanish` por defecto y `lucene.english` mediante `multi.en`. Para la búsqueda semántica, Atlas genera vectores con `autoEmbed` y `voyage-4`. El laboratorio local usa `voyage-4-nano`.

**PostgreSQL 18.7** conserva pedidos y datos del catálogo. Las tablas `pais`, `categoria` y `producto` tienen columnas `*_en`. Cuatro de las seis vistas de solo lectura exponen 11 columnas en inglés en total. El [snapshot](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.es.md) superó 56/56 controles de integridad.

[Siguiente · Ver las demos →](Ver-las-Demos.md)
