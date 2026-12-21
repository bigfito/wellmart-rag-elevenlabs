# MongoDB Atlas para búsqueda semántica y vectorial multimodal

**Español (México)** · [English (US)](MONGODB-ATLAS.en.md)

## Resumen ejecutivo

MongoDB Atlas puede funcionar como base de datos vectorial mediante **MongoDB Vector Search**. Permite almacenar los documentos de la aplicación y sus embeddings en el mismo modelo documental, crear índices vectoriales, recuperar vecinos semánticos y combinar la búsqueda vectorial con búsqueda de texto completo y filtros sobre metadatos.

Atlas también ofrece **Automated Embedding**: al indexar campos de texto con `autoEmbed`, un modelo Voyage AI genera embeddings durante la indexación y genera el embedding del texto de la consulta durante la búsqueda. La documentación consultada muestra esta capacidad con modalidad `text` y modelos Voyage AI. Para imágenes, audio o video no se debe asumir que `autoEmbed` los procesa directamente: la ruta general es generar embeddings multimodales con un modelo compatible y almacenar esos vectores en Atlas con un índice `vector`.

Para el índice vectorial actual, la documentación muestra las métricas `cosine`, `euclidean` y `dotProduct`. La métrica elegida debe ser compatible con las características del modelo que genera los vectores. Atlas aporta almacenamiento, indexación, filtrado y recuperación; el modelo de embeddings aporta la representación semántica de cada modalidad.

## 1. Atlas como base de datos vectorial

MongoDB Vector Search integra los vectores en las colecciones BSON junto con los datos operativos. La aplicación puede conservar en un mismo documento el contenido original, los metadatos, las referencias a medios y los embeddings. El índice vectorial permite consultar los elementos más próximos a un vector de consulta.

Entre las capacidades útiles para una aplicación están:

- Búsqueda semántica por similitud del contenido representado en embeddings.
- Filtrado de resultados por campos del documento, como categoría, idioma, permisos, fecha o tipo de medio.
- Búsqueda híbrida que combina resultados de `$vectorSearch` y `$search` (texto completo), y fusiona sus clasificaciones o puntuaciones con `$rankFusion` o `$scoreFusion`.
- Uso de una sola plataforma para los documentos de la aplicación y la recuperación vectorial, lo que reduce la necesidad de sincronizar una base operativa con un almacén vectorial separado.

La búsqueda vectorial depende de un índice `vectorSearch`. En la definición convencional, el campo vectorial declara su ruta, número de dimensiones y métrica de similitud. Las dimensiones del vector almacenado y del vector de consulta deben corresponder a las que espera el índice y el modelo.

## 2. Búsqueda semántica y vectorial

La búsqueda vectorial compara la representación numérica de la consulta con las representaciones almacenadas. Así puede recuperar elementos relacionados por significado aunque no compartan exactamente las mismas palabras. Cuando la aplicación gestiona sus propios embeddings, obtiene el embedding de la consulta y lo envía como `queryVector` a `$vectorSearch`.

Con Automated Embedding, la documentación de Atlas muestra una modalidad de consulta con texto (`query.text`): Atlas genera el embedding de consulta para el campo configurado con `autoEmbed`. El modo `queryVector` se usa con embeddings ya generados. Son rutas distintas y no deben mezclarse en una misma consulta.

La búsqueda híbrida resulta útil cuando se necesitan simultáneamente:

- Coincidencia semántica, que tolera paráfrasis y vocabulario diferente.
- Coincidencia léxica, que prioriza palabras, nombres propios, códigos o términos exactos.

La fusión de puntuaciones permite combinar ambas listas de candidatos; `$rerank` puede volver a ordenar un conjunto reducido de resultados cuando el caso lo justifique. Para una experiencia de producción conviene evaluar la calidad de la recuperación con consultas representativas y ajustar los pesos, los filtros y el tamaño del conjunto de candidatos.

## 3. Embeddings automáticos y modalidades

### Automated Embedding documentado

Atlas documenta `autoEmbed` como una forma administrada de habilitar búsqueda semántica sobre campos de **texto**. El servicio genera embeddings para el contenido indexado, genera el embedding de la consulta de texto y mantiene las representaciones sincronizadas cuando cambian los datos. Los ejemplos oficiales consultados usan modelos Voyage AI, por ejemplo `voyage-4`, y configuran explícitamente `modality: "text"`.

Esto reduce el trabajo de integración para la búsqueda de texto: no hace falta que la aplicación genere y mantenga manualmente cada vector para ese flujo. Hay que elegir el modelo disponible y compatible con la configuración de Atlas, y verificar requisitos, disponibilidad por región y costos vigentes antes del despliegue.

### Búsqueda multimodal

La búsqueda multimodal requiere embeddings cuyas representaciones sean comparables entre modalidades. Por ejemplo, un modelo de espacio compartido podría representar una imagen y una consulta textual en el mismo espacio vectorial; entonces una consulta de texto puede encontrar imágenes por su contenido. El modelo debe admitir explícitamente las modalidades y la tarea deseada.

En la documentación de Atlas consultada, la configuración ilustrada de `autoEmbed` especifica `modality: "text"`. Por ello, no se debe interpretar Automated Embedding como un servicio que, por sí solo, ingiere y genera automáticamente embeddings de imagen, audio y video. Para esas modalidades, una arquitectura habitual es:

1. Procesar el archivo o sus segmentos con un modelo multimodal externo o un servicio de embeddings compatible.
2. Guardar el vector generado en un campo del documento, junto con el URI o identificador del medio y sus metadatos.
3. Crear un índice `vectorSearch` de tipo `vector` con dimensiones y métrica adecuadas.
4. Generar el vector de consulta en el mismo espacio vectorial con el mismo modelo. Después, ejecutar `$vectorSearch`.

Para archivos de video o audio de larga duración, puede ser necesario dividir el contenido en clips, fotogramas o fragmentos temporales y conservar sus marcas de tiempo. La estrategia exacta depende del modelo y de cómo se quiera recuperar contenido.

## 4. Métricas de similitud

La documentación actual de índices Vector Search presenta estas opciones:

| Métrica | Qué compara | Cuándo considerarla |
| --- | --- | --- |
| `cosine` | Ángulo entre vectores; no escala la similitud por la magnitud. | Opción frecuente para embeddings semánticos cuando importa la orientación. No admite vectores de magnitud cero. |
| `euclidean` | Distancia geométrica entre los extremos de los vectores. | Cuando la distancia absoluta en el espacio del modelo tiene significado y el modelo recomienda esta métrica. |
| `dotProduct` | Producto escalar; considera tanto orientación como magnitud. | Cuando el modelo se entrenó para ordenar los resultados por producto escalar o se recomienda este método para el modelo. Con vectores normalizados, el resultado es muy parecido al de la similitud del coseno. |

En lugar de elegir una métrica por preferencia personal, conviene seguir la recomendación del modelo de embeddings y validar la elección con datos de evaluación. En especial, no se deben comparar vectores generados por modelos o espacios distintos como si fueran directamente compatibles.

## 5. ¿Por qué elegir Atlas para un proyecto de búsqueda semántica y vectorial multimodal?

Atlas es una opción atractiva cuando el proyecto ya utiliza MongoDB o necesita guardar contenido heterogéneo en documentos:

1. **Datos y vectores juntos.** El documento, sus metadatos y el vector se almacenan en la misma colección. Esto facilita relacionar los resultados recuperados con el contenido que la aplicación debe presentar.
2. **Recuperación contextual.** La búsqueda vectorial se combina con filtros de metadatos, por ejemplo permisos, tenant, idioma, fecha o tipo de medio, para acotar resultados semánticos.
3. **Búsqueda híbrida.** Se puede equilibrar la relevancia semántica con la coincidencia textual exacta, importante para consultas que incluyen nombres, identificadores o términos precisos.
4. **Ruta sencilla para texto.** Automated Embedding puede reducir la infraestructura y el código necesarios para implementar la búsqueda semántica de texto, al generar embeddings de texto durante la indexación y la consulta.
5. **Flexibilidad multimodal.** Aunque no se debe asumir generación automática multimodal nativa a partir de la configuración `autoEmbed` documentada, Atlas puede almacenar y buscar embeddings multimodales generados por modelos compatibles. La aplicación puede conservar juntos los vectores de medios y sus metadatos.
6. **Menos componentes que administrar.** Si MongoDB ya es la base principal, usar Vector Search puede evitar mantener y sincronizar un almacén vectorial separado. Si el proyecto ya usa una plataforma vectorial especializada o requiere procesamiento multimodal administrado de principio a fin, conviene comparar esa arquitectura y su costo antes de decidir.

En síntesis, Atlas conviene cuando se valora la integración entre datos de aplicación, filtros, búsqueda semántica y búsqueda textual dentro de MongoDB. Para un caso multimodal, es especialmente viable si el equipo acepta gestionar o integrar el modelo que genera embeddings para cada medio y mantener un único espacio vectorial coherente para consultas y documentos.

## 6. Límites y decisiones de diseño

- **Automated Embedding no equivale a multimodalidad automática.** La guía consultada configura `autoEmbed` con modalidad de texto; validar las modalidades que admite el modelo en cuestión antes de basar el diseño en generación administrada.
- **Atlas no sustituye la selección del modelo.** Calidad semántica, idiomas, modalidades, dimensiones y compatibilidad entre consultas y documentos dependen del modelo de embeddings.
- **Dimensionamiento y costo.** Revisar requisitos de clúster, límites del servicio, tamaño de índices, volumen de vectores y costos del modelo/servicio con la documentación y calculadora vigentes antes de producción.
- **Calidad medible.** Evaluar Recall@k, nDCG u otra métrica adecuada con un conjunto representativo, incluyendo consultas exactas, paráfrasis, filtros de autorización y cada modalidad usada.
- **Seguridad por filtro.** Aplicar filtros de acceso en la consulta vectorial cuando existan usuarios, tenants o documentos con distintos permisos; no depender solo de instrucciones en la aplicación generativa.

## Fuentes oficiales consultadas vía Context7

Documentación de MongoDB Atlas y MongoDB. Consultada el 12 de diciembre de 2026; la disponibilidad de funciones, modelos, regiones y requisitos puede cambiar.

- [MongoDB Vector Search](https://www.mongodb.com/docs/vector-search/) — descripción general, búsqueda semántica, filtros y búsqueda híbrida.
- [Automated Embedding](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/) — generación administrada de embeddings.
- [Hybrid Search: Vector Search with Full-Text Search](https://www.mongodb.com/docs/vector-search/hybrid-search/vector-search-with-full-text-search/) — `autoEmbed`, `$vectorSearch`, búsqueda textual y fusión de resultados.
- [Vector Search Indexes](https://www.mongodb.com/docs/vector-search/indexes/vector-search-type/) — definición del índice vectorial y configuración de campos.
- [Vector Search Query](https://www.mongodb.com/docs/vector-search/query/aggregation-stages/vector-search-stage/) — consultas `$vectorSearch`.
- [knnVector field type](https://www.mongodb.com/docs/atlas/atlas-search/field-types/knn-vector/) — definiciones de métricas cosine, euclidean y dot product en Atlas Search.

> Nota: la página `knnVector` pertenece al esquema de campos de Atlas Search; para implementaciones nuevas de Vector Search, revisar el tipo de índice vectorial actual y confirmar en su guía la métrica admitida por el modelo y la configuración seleccionados.
