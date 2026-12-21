[English](How-It-Works.md) · **Español (México)**

# Cómo funciona

## Sigue una consulta de devolución

1. **Elige el idioma.** Usa `ES | EN` en el inicio de sesión, en el encabezado de pantallas estrechas o en la barra lateral de escritorio. Cambiar de idioma conserva el cliente y el hilo. Los mensajes previos mantienen su idioma original.
2. **Busca la regla.** La búsqueda híbrida combina palabras exactas y significado. Filtra preguntas frecuentes y secciones de políticas por `metadata.locale` y comprueba la vigencia. Un turno nuevo en inglés usa fuentes en inglés aunque el anterior haya sido en español.
3. **Comprueba el pedido si hace falta.** Ante una consulta privada sin cliente seleccionado, la aplicación pide identificarlo antes de buscar o llamar a Claude. Una vez identificado, la aplicación limita la consulta de pedidos a ese cliente.
4. **Redacta y comprueba.** Claude Opus 5.5 recibe instrucciones específicas en español o inglés. El verificador determinista `RF-08` comprueba citas y cifras en ambos idiomas. Consulta [Seguridad, privacidad y confianza](Seguridad-Privacidad-y-Confianza.md).
5. **Abre la evidencia.** Selecciona una frase en el **Hilo de Evidencia**. El pasaje citado aparece a un lado en escritorio o debajo en pantallas pequeñas. Un botón `producto:<SKU>` abre los detalles del producto que respaldan la respuesta.

[Ver el diagrama de arquitectura](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/img/arquitectura.png) · [Explorar la guía de diseño v2](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/branding/BRANDING.es.md)

## Cómo elige el idioma la aplicación

El selector `ES | EN` envía `POST /idioma` con protección CSRF. La cookie `wellmart_lang` guarda `es` o `en` durante 30 días. Sin una cookie válida, se elige inglés si la primera preferencia de peso positivo del navegador en `Accept-Language` es `en` o `en-*`. En los demás casos se usa español.

`GET /js/i18n/{es|en}.js` entrega los mensajes al navegador. Cada idioma tiene 769 claves de interfaz y 50 de validación. La [matriz de trazabilidad](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/matriz-trazabilidad.es.md) relaciona la implementación bilingüe (`78a47be`) con sus pruebas.

## Dónde se guarda la evidencia

La base `wellmart` de MongoDB tiene **seis colecciones** y **15 índices regulares y TTL propios** (21 con los seis índices `_id_`). Los siete índices de Search y Vector Search de Atlas se cuentan aparte.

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
