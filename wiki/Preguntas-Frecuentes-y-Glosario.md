[English](FAQ-and-Glossary.md) · **Español (México)**

# Preguntas frecuentes y glosario

## Preguntas frecuentes

**¿Es una tienda real?**

Wellmart Care Stores es ficticia. Los clientes, productos, pedidos y políticas son sintéticos. Las 23 vistas v2 están integradas en la aplicación. La voz sigue como concepto de diseño.

**¿Puedo cambiar de idioma a mitad de una conversación?**

Sí. Elige `ES | EN` al iniciar sesión, en el encabezado o en la barra lateral. La cookie `wellmart_lang` recuerda tu elección durante 30 días. Los mensajes previos conservan su idioma. El cliente sigue seleccionado y el turno siguiente usa fuentes en el nuevo idioma.

**¿Por qué hay 174 preguntas frecuentes si veo 87 por idioma?**

Las mismas 87 preguntas están disponibles en español e inglés. Las 55 políticas también tienen 227 secciones por idioma, para un total de 454. El copiloto filtra por idioma y vigencia.

**¿Qué tiene costo?**

Las maquetas, el acceso local, los catálogos, los pedidos y la búsqueda local funcionan sin llamadas de pago a la IA. El alojamiento en Atlas y el uso de Claude en vivo pueden generar cargos. La [guía de navegador](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.es.md) explica cómo aislar al proveedor en modo `--sin-llm`.

**¿Qué significa 30/30?**

Es el resultado histórico de `RF-41` en `v1.3.0`, incluidos 9/9 casos críticos. La ejecución, el rejuicio y la conversación separada costaron 6.057800 USD en consumo del modelo. Para la cobertura actual de `main` (249 o 269 casos de navegador), consulta [Resultados y evidencia](Resultados-y-Evidencia.md).

**¿Por qué dos bases de datos?**

PostgreSQL expone los registros comerciales mediante vistas de solo lectura. MongoDB guarda fuentes consultables, cuentas de operadores, historial y memorias aprobadas. Consulta la [guía técnica](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.es.md).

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

← [Volver al inicio](Inicio.md)
