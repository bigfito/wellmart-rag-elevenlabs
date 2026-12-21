# RF-64 · Migrar los datos y las búsquedas de Wellmart ROC a MongoDB Atlas

[English](rf-64-mongodb-atlas.md) · **Español (México)**

**Ola 8 · Requerimiento funcional obligatorio · Aprobado el 14 de diciembre de 2026 · Cerrado**

[Documento base, sección 7](wellmart-mongodb-rag-v1.docx) · [Matriz de trazabilidad](matriz-trazabilidad.es.md) · [Plan de migración](../migration/MIGRATION-TO-ATLAS.es.md)

## Objetivo y punto de partida

Migrar las seis colecciones de MongoDB Community Server a Atlas y resolver allí las búsquedas de texto completo, semántica e híbrida. Mantener PostgreSQL 18 y la aplicación en el entorno local. La ola 8 es independiente de RF-63.

La referencia técnica es la [estabilización local v1.0.2](historico/estabilizacion-v1.0.2/README.es.md). El [cierre de RF-41 con Claude](cierre-rf41.es.md) y el [ensayo de RF-42](informe-7cd.es.md) se conservan como evidencia histórica de la versión anterior. Conservar el corpus, las consultas y las métricas de esa versión para repetir la comparación.

## Destino confirmado

El 14 de diciembre de 2026 se confirmó el uso exclusivo del clúster M10 de Google Cloud (`CENTRAL_US`) para Wellmart ROC. La base `wellmart` de Atlas es el destino operativo desde el corte definitivo. La base local del mismo nombre se conserva para comparación y reversión. Las pruebas que borran o recrean datos utilizarán únicamente `wellmart_prueba`.

El responsable confirmó *Storage Scaling* activo y *Cluster Tier Scaling* desactivado. Autorizó `voyage-4`. El [registro de 8C](../migration/OLA-8-AVANCE.es.md#8c-carga-y-verificación-en-atlas) documenta la carga de 314 documentos y las pruebas de recuperación. El [registro de 8D](../migration/OLA-8-AVANCE.es.md#8d-roles-y-datos-operativos) documenta la validación de permisos, aislamiento, caducidad y borrado con datos sintéticos. Se retiraron las tres cuentas tras el ensayo. El 14 de diciembre de 2026 el responsable aprobó el cierre de [8E](../migration/8E-EVALUACION.es.md) y [8F](../migration/8F-REVERSION.es.md) y autorizó la [preparación de 8G](../migration/8G-PREPARACION.es.md). Al cerrar la ola se eliminaron el usuario temporal `wellmart_migracion` y su rol personalizado. El [procedimiento de sincronización](../migration/8G-OPERACION.es.md) y la [verificación posterior](../migration/8H-VERIFICACION.es.md) se ejecutaron tras la autorización. El [plan de solo lectura](../migration/OLA-8-AVANCE.es.md#plan-de-solo-lectura-del-14-de-diciembre-de-2026) calculó 52 altas. El corte confirmó las 52 altas y la evaluación de RF-41 aprobó los 30 casos. La [lectura de índices por el conector](../migration/8G-OPERACION.es.md#índices-de-búsqueda-con-el-conector) se probó en los tres modos sin ampliar los permisos.

**Alcance del laboratorio (v0.57).** Se excluyen los respaldos de datos y la custodia de claves de respaldo. El corte compara en memoria las seis colecciones y mantiene el servicio local disponible para un posible regreso. Si hubo escrituras en Atlas, se deben conciliar los cambios antes de reactivar el servicio local.

## Configuración tras el corte

La aplicación selecciona [`atlas`](../src/main/resources/application-atlas.yml) de forma predeterminada. El laboratorio requiere [`local`](../src/main/resources/application-local.yml). Las [pruebas y evaluaciones](../src/test/resources/config/application.properties) usan el laboratorio de forma predeterminada. Consulta la [guía operativa](operacion-y-decisiones.es.md#elegir-el-destino) antes de cambiar de destino.

En Atlas se adoptó la **opción B**. En RF-06, la [carga](../knowledge-base/carga/cargar_base_conocimiento.py) entrega el contenido de `faq` y `policy` a Atlas, que genera los vectores del campo `content` con `voyage-4`. En RF-05, el [repositorio de búsqueda](../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java) envía el texto de la consulta para que Atlas lo vectorice con el mismo modelo. En la ola 8, el componente local de RF-34 seguía calculando los vectores de títulos y memorias de clientes con `voyage-4-nano` en ambos perfiles. La [Subfase B](../migration/SUBFASE-B-PLAN.es.md) los pasa a Atlas: con `wellmart.memoria.modo-vector: atlas-auto-embed`, los índices `session_autoembed_index` (`metadata.title`) y `memory_autoembed_index` (`content`) usan `voyage-4`, y el perfil `atlas` deja de llamar al servicio local `embeddings`. En el laboratorio, RF-34 calcula todos los vectores. Cada índice usa el mismo modelo para sus documentos y para las consultas.

## Alcance del piloto

Usar datos ficticios y comparar los mismos recorridos en ambos entornos. Antes de contratar recursos o transferir datos, documentar la región, el nivel de servicio, los modelos compatibles, el tratamiento de los textos y el costo previsto. Acordar el presupuesto antes del piloto y la ventana de corte antes del traslado.

| Área | Qué se debe comprobar |
|---|---|
| Conocimiento | Probar `autoEmbed` sobre `content` en `faq` y `policy`. Atlas debe generar los embeddings del texto indexado y de la consulta, y actualizar la representación de un documento cuando cambie su contenido. |
| Historial y memoria | Evaluar por separado los títulos de `session` y el texto aprobado de `customer_memory` antes de habilitar la generación automática en esos campos. Mantener el aislamiento, la caducidad y el borrado. Preservar el orden y la integridad de `session_event` sin crear búsquedas sobre los mensajes del chat. La [Subfase B](../migration/SUBFASE-B-PLAN.es.md#registro) midió los dos campos en B2 y creó sus índices `autoEmbed` en B6. |
| Operadores y datos | Conservar los permisos de `usuario`, los identificadores, las relaciones, los validadores y los índices necesarios. Excluir credenciales y datos personales de los campos que se vectorizan. |
| Aplicación | Mantener PostgreSQL para clientes y pedidos. Conservar la comprobación de las respuestas, las citas, el rastro y los avisos ante fallos. El entorno local sigue disponible para la demostración y la reversión. |

## Pruebas de búsqueda en el motor de Atlas

| Modalidad | Operación propuesta | Evidencia esperada |
|---|---|---|
| Texto completo | MongoDB Search con `$search` | Recuperar identificadores, códigos y palabras en español sin depender de los vectores. |
| Semántica | MongoDB Vector Search con `$vectorSearch` y `query.text` sobre el campo configurado con `autoEmbed` | Recuperar la fuente esperada ante una paráfrasis. Comprobar que la aplicación envía texto y prescinde del servicio local de embeddings para ese campo. |
| Híbrida | Combinar los dos resultados dentro de Atlas, con `$rankFusion` como primera opción de evaluación | Conservar coincidencias exactas y semánticas, evitar duplicados y comprobar las posiciones de cada origen. |

Comprobar que las consultas de recuperación solo devuelvan documentos vigentes y autorizados. Los catálogos conservan los documentos no vigentes en sus listados de consulta. En el piloto, cambiar un texto de prueba y verificar que se encuentra la versión nueva y que la anterior deja de aparecer una vez actualizado el índice.

Para los campos administrados por Atlas, separar el flujo automático de la generación local de RF-34. Validar el modelo, el idioma, las dimensiones y la métrica de similitud. Si cambia el espacio vectorial, regenerar el índice correspondiente. Evitar mezclar vectores incompatibles o enviar a la vez `query.text` y `queryVector`. Quedan fuera imágenes, audio y video.

## Criterios de aceptación

1. **Comprobar los datos.** Comparar conteos, identificadores y contenido de origen. Probar acceso, conversación, pedidos, memoria e historial con dos operadores y dos clientes. Verificar caducidad, eliminación y recuperación tras un fallo. Ensayar el regreso al entorno local conservando los cambios realizados en Atlas.
2. **Medir la calidad.** Repetir RF-41 en las mismas condiciones. Se exigen al menos 27 aciertos de 30 y cero fallos en los grupos de escalamiento, falta de información, documentos no vigentes y acciones no permitidas. Ninguna cita puede proceder de una fuente no vigente. Comparar también la presencia de la fuente correcta entre las tres primeras, su posición y las diferencias por modalidad.
3. **Comparar tiempos y costos.** Registrar latencia por consulta y tiempo de actualización del índice. Comparar almacenamiento, cómputo de búsqueda, generación de embeddings y transferencia para el mismo volumen de uso. Documentar el costo y el trabajo operativo de cada alternativa.
4. **Verificar el traslado.** Definir el corte de escrituras, sincronizar los cambios finales y repetir los controles en Atlas. Si falla un criterio, mantener o recuperar el servicio local y corregir el problema. La [reversión de 8F](../migration/8F-REVERSION.es.md) se ensayó en una copia aislada y el [corte de 8H](../migration/8H-VERIFICACION.es.md#resultado-del-corte) confirmó los seis conteos.

## Referencias para la evaluación

El material aportado, *MongoDB Atlas para búsqueda semántica y vectorial multimodal*, propone estas guías de MongoDB. Confirmar su vigencia y la compatibilidad de las funciones en la región elegida antes del piloto.

[Automated Embedding](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/) · [Búsqueda híbrida](https://www.mongodb.com/docs/vector-search/hybrid-search/vector-search-with-full-text-search/) · [Índices vectoriales](https://www.mongodb.com/docs/vector-search/indexes/vector-search-type/) · [Consultas vectoriales](https://www.mongodb.com/docs/vector-search/query/aggregation-stages/vector-search-stage/)
