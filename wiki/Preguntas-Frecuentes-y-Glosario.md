**Español (México)** · [English (US)](FAQ-and-Glossary.md)

# Preguntas frecuentes y glosario

## Preguntas frecuentes

**¿Es una tienda real?**

Wellmart Care Stores es ficticia. Los clientes, productos, pedidos y políticas son sintéticos. Las 23 vistas v2 están integradas en la aplicación. La voz bilingüe está implementada: el operador puede iniciar una sesión de ElevenAgents o usar **Escuchar**, **Revisar** y **Leer la respuesta**.

**¿Puedo cambiar de idioma a mitad de una conversación?**

Sí. Elige `ES | EN` al iniciar sesión, en el encabezado o en la barra lateral. La cookie `wellmart_lang` recuerda tu elección durante 30 días. Los mensajes previos conservan su idioma. El cliente sigue seleccionado y el turno siguiente usa fuentes en el nuevo idioma. La voz sigue el mismo idioma: el español usa Sarah y el inglés usa Matilda.

**¿Por qué hay 174 preguntas frecuentes si veo 87 por idioma?**

Las mismas 87 preguntas están disponibles en español e inglés. Las 55 políticas también tienen 227 secciones por idioma, para un total de 454. El copiloto filtra por idioma y vigencia.

**¿Qué tiene costo?**

Las maquetas, el acceso local, los catálogos, los pedidos y la búsqueda local funcionan sin llamadas de pago a la IA. El alojamiento en Atlas, el uso de Claude en vivo y la voz ElevenLabs en vivo pueden generar cargos. El M9 sin conexión usa simuladores locales y 0 créditos. La [guía de navegador](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.md) explica cómo aislar al proveedor en modo `--sin-llm`.

**¿Qué significa 30/30?**

Es el resultado de la evaluación de línea base sobre 30 preguntas sintéticas, incluidos 9/9 casos críticos. La ejecución, el rejuicio y la conversación separada costaron 6.057800 USD en consumo del modelo. Para la cobertura actual (257 o 278 casos de navegador, incluido M9), consulta [Resultados y evidencia](Resultados-y-Evidencia.md).

**¿Por qué dos bases de datos?**

PostgreSQL expone los registros comerciales mediante vistas de solo lectura. MongoDB guarda fuentes consultables, cuentas de operadores, historial y memorias aprobadas (en el clúster de Atlas configurado en `.env` o en el perfil local). Consulta la [guía técnica](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.md).

**¿La voz omite la comprobación de citas?**

No. El Custom LLM transmite las mismas frases verificadas del copiloto. `RF-08` sigue comprobando las citas. El resumen posterior a la llamada solo deja una propuesta de memoria pendiente hasta que un operador la aprueba.

## Glosario

| Término | Significado en Wellmart |
|---|---|
| RAG | Recuperar evidencia pertinente antes de pedir al modelo que redacte una respuesta. |
| Hilo de Evidencia | Enlace interactivo entre una afirmación y el pasaje o registro que la respalda. |
| Embedding | Representación numérica que permite relacionar expresiones similares como «mandar de vuelta» y «devolver». |
| Búsqueda híbrida | Clasificación que combina coincidencias por palabras y por significado. |
| Alucinación | Afirmación que el modelo inventa sin evidencia. |
| Inyección de instrucciones | Intento de alterar las instrucciones mediante un mensaje. |
| Vista de solo lectura | Conjunto limitado de campos que el copiloto puede consultar sin modificarlos. |
| TTL | Plazo tras el cual caducan los datos almacenados. |
| Aprobación humana | El operador decide si guarda una memoria propuesta. |
| Docker Compose | Herramienta que inicia la aplicación junto con los servicios que necesita. |
| CI | Comprobaciones automáticas que se ejecutan cuando cambia el código. |
| E2E | Prueba de extremo a extremo que sigue las acciones del usuario en un navegador real. |
| ElevenAgents | Sesión de voz híbrida ES/EN que llama a las herramientas de servidor de Wellmart y al Custom LLM. |
| Scribe v3 Live | Transcripción de voz que usa **Escuchar**, con cierre manual antes de **Revisar**. |
| sessionToken | Valor opaco de la sesión de voz. La consulta de pedidos lo usa en lugar de un identificador libre de cliente enviado por el modelo. |
| Keyterms | Palabras públicas del catálogo enviadas a Scribe. No llevan PII. |

← [Volver al inicio](Home.md)
