# Hallazgos de Wellmart ROC v1.2.0

[Auditoría documental](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de corrección](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

Línea base `47e6052` del 15 de diciembre de 2026. Las ubicaciones corresponden a esa revisión. Los identificadores continúan en la serie 100 para no coincidir con los de la edición v1.1.0. Los códigos R1 a R4 remiten a los revisores y los V, a los [controles de validación](DOCUMENTATION_AUDIT_REPORT.md#16-resultados-de-validación).

## H-101 · Estado anterior a la Subfase B descrito como vigente

| Campo | Detalle |
|---|---|
| Categoría y severidad | Consistencia y correspondencia con el código · HIGH |
| Documento, ubicación y versión | `MODELO-DATOS-MONGODB.md` 10, 53, 71 y 79-82; `MIGRATION-TO-ATLAS.md` 135, 301-316 y 413; `8G-CONFIGURACION.md` 3 y 35; `.env.example` 53; `knowledge-base/README.md` 129 |
| Afirmación y discrepancia observada | Decían que los títulos y las memorias usan el servicio local de vectores en ambos perfiles y que la Subfase B era una alternativa descartada. |
| Evidencia reproducible y fuentes en conflicto | `application-atlas.yml` 19-30 fija `atlas-auto-embed` para búsqueda y memoria. Los servicios de historial y memoria no llaman al proveedor local en ese perfil. El [registro de la Subfase B](https://github.com/bigfito/wellmart-roc/blob/v1.2.0/migration/SUBFASE-B-PLAN.md#registro) documenta su aplicación. |
| Impacto y carácter bloqueante | Un lector concluiría que el perfil `atlas` necesita el contenedor `embeddings` y vectores locales. Contradecía el README y el modelo de memoria. No bloqueante tras la corrección. |
| Recomendación y criterio de cierre | Describir cada perfil por separado y marcar como histórico el estado del corte de 8H. Cerrado cuando ningún documento vigente atribuya vectores locales al perfil `atlas`. |
| Estado y confianza justificada | FIXED. Confianza alta: tres revisores lo señalaron por separado y se contrastó con la configuración. V5. |
| Requisito, brecha, acción y cambio asociados | RF-34 y RF-64 · A-100 · C-101 a C-105 |

## H-102 · Estado de RF-41 y RF-64 sin respaldo tras la Subfase B

| Campo | Detalle |
|---|---|
| Categoría y severidad | Trazabilidad · MEDIUM |
| Documento, ubicación y versión | `docs/matriz-trazabilidad.md` filas RF-41 y RF-64; `README.md`, tabla «Estado del proyecto» |
| Afirmación y discrepancia observada | La matriz los marca «Probado / Cerrado» y el README, «Listo». La corrida con la configuración vigente quedó en 28 de 30 y 8 de 9 críticos. |
| Evidencia reproducible y fuentes en conflicto | [Informe de RF-41 tras la Subfase B](../../../../migration/RF41-SUBFASE-B.md): «La aprobación formal queda pendiente». `docs/rf-64-mongodb-atlas.md` 53 exige al menos 27 aciertos y cero fallos críticos. |
| Impacto y carácter bloqueante | El cierre declarado se apoya en la corrida de 8H, anterior al cambio. La documentación no lo oculta: lo dice al inicio de la matriz y en el README. Condición de entrega. |
| Recomendación y criterio de cierre | Decidir entre repetir la corrida completa hasta aprobarla o registrar la aceptación del balance combinado. Reflejar la decisión en la matriz y en el README. |
| Estado y confianza justificada | NEEDS_DECISION. Confianza alta: dos revisores coinciden y el informe lo dice de forma expresa. |
| Requisito, brecha, acción y cambio asociados | RF-41 y RF-64 · A-101 |

## H-103 · Borrado de los datos de un cliente sin ruta en Atlas

| Campo | Detalle |
|---|---|
| Categoría y severidad | Seguridad y operación · MEDIUM |
| Documento, ubicación y versión | `README.md` 283-301; `docs/operacion-y-decisiones.md` 26-32 |
| Afirmación y discrepancia observada | El procedimiento de RF-33 opera solo sobre el `mongod` del laboratorio. No hay procedimiento para el M10, que es el destino operativo. |
| Evidencia reproducible y fuentes en conflicto | `scripts/eliminar-datos-cliente.ps1` 51 ejecuta dentro del contenedor local. La comprobación posterior de `10-eliminar-datos-cliente.js` 34-36 busca en `memory_vector_index`, que ya no existe en Atlas. |
| Impacto y carácter bloqueante | Las conversaciones y memorias operativas no se pueden eliminar con la herramienta documentada. Los datos actuales son sintéticos. Condición de entrega. |
| Recomendación y criterio de cierre | Decidir si RF-33 se adapta a Atlas o se declara fuera de alcance. El README ya dice de forma expresa que no existe procedimiento para el M10. |
| Estado y confianza justificada | NEEDS_DECISION. Confianza alta: dos revisores y lectura directa de los scripts. |
| Requisito, brecha, acción y cambio asociados | RF-33 · B-101 · A-102 · C-108 |

## H-104 · Métricas de recuperación sin identificar el banco con que se midieron

| Campo | Detalle |
|---|---|
| Categoría y severidad | Consistencia · MEDIUM |
| Documento, ubicación y versión | `README.md`, «Calidad de la búsqueda y de las respuestas»; `migration/RF41-SUBFASE-B.md` 34-42 |
| Afirmación y discrepancia observada | Recall@3 y MRR se presentaban enlazando el banco actual. Se midieron antes de ampliar las fuentes de Q15. |
| Evidencia reproducible y fuentes en conflicto | El cambio del banco (`033088f`) es posterior a la medición. La métrica usa los grupos de fuentes del banco, y `POL-DEVO-002#1` es la primera política de Q15 en la modalidad semántica según `migration/8e-latencias.csv`. |
| Impacto y carácter bloqueante | Quien repita la medición obtendrá cifras distintas sin explicación. No bloqueante. |
| Recomendación y criterio de cierre | Advertir con qué banco se midió y repetir la medición. Cerrado en lo documental con la advertencia; la medición queda como acción. |
| Estado y confianza justificada | FIXED. Confianza alta en la modalidad semántica y media en texto e híbrida. V5. |
| Requisito, brecha, acción y cambio asociados | RF-41 · A-108 · C-108 y C-111 |

## H-105 · Orden de rejuzgar con un límite de costo insuficiente

| Campo | Detalle |
|---|---|
| Categoría y severidad | Exactitud técnica · MEDIUM |
| Documento, ubicación y versión | `README.md` 370 |
| Afirmación y discrepancia observada | La orden de `rejuzgar` con el banco completo usaba un límite de 2,00 USD. |
| Evidencia reproducible y fuentes en conflicto | `EvaluacionAplicacion.java` 73-82 estima 30 llamadas por 0,088 USD, es decir 2,64 USD, y aborta si supera el límite. Las tarifas están en `configuracion.json`. |
| Impacto y carácter bloqueante | La orden documentada terminaba con error antes de llamar al modelo, sin costo. No bloqueante. |
| Recomendación y criterio de cierre | Subir el límite documentado a 2,70 USD. |
| Estado y confianza justificada | FIXED. Confianza alta por lectura y aritmética. No se ejecutó la orden. |
| Requisito, brecha, acción y cambio asociados | RF-41 · A-100 · C-108 |

## H-106 · Regresión de la versión estable sin evidencia versionada

| Campo | Detalle |
|---|---|
| Categoría y severidad | Cobertura documental · MEDIUM |
| Documento, ubicación y versión | `README.md`, «Versión estable v1.2.0»; `migration/RF41-SUBFASE-B.md` 3 y 46 |
| Afirmación y discrepancia observada | La tabla declara 1128, 132, 67 y 118 pruebas y enlaza el registro de la Subfase B. El registro no contiene esa regresión ni las cifras 132, 67 y 118. |
| Evidencia reproducible y fuentes en conflicto | Las tres cifras aparecen solo en el README. B5 registró 133 pruebas de integración y no se explica la diferencia. El informe de RF-41 no identifica el commit exacto de la corrida. |
| Impacto y carácter bloqueante | Las cifras de Node y Python coinciden con el recuento estático. La de integración no se pudo confirmar. Condición de entrega. |
| Recomendación y criterio de cierre | Añadir al registro una entrada con commit, entorno, órdenes, exclusiones y totales, y explicar el paso de 133 a 132. |
| Estado y confianza justificada | NEEDS_VERIFICATION. Confianza alta en la ausencia de la evidencia y media en su causa. |
| Requisito, brecha, acción y cambio asociados | RF-41 y RF-64 · B-104 · A-104 |

## H-107 · Diagrama de memoria anterior a la Subfase B

| Campo | Detalle |
|---|---|
| Categoría y severidad | Diagramas · MEDIUM |
| Documento, ubicación y versión | `docs/diagramas/modelo-memoria.erd.json` y `docs/img/modelo-memoria.png` |
| Afirmación y discrepancia observada | `memory_embedding` figura como obligatorio y `title_embedding`, sin marca de perfil. No aparece `autoEmbed`. |
| Evidencia reproducible y fuentes en conflicto | `04-memoria-colecciones-e-indices.js` 164-165 y 288-303. El diagrama documental sí usa las marcas «solo local» y «autoEmbed en Atlas». |
| Impacto y carácter bloqueante | En el perfil por omisión esos dos campos no existen. La imagen aparece en el README y en el modelo de memoria. Condición de entrega. |
| Recomendación y criterio de cierre | Aplicar las marcas del diagrama documental y regenerar el HTML y la imagen. |
| Estado y confianza justificada | NEEDS_DECISION al cierre de la auditoría. Confianza alta. Un diagrama no se modifica sin decisión del responsable. FIXED en el seguimiento del 15 dic 2026, con su autorización: la fuente marca `metadata.title` y `content` como «autoEmbed en Atlas» y los dos campos de vector como «solo local», y se regeneraron el HTML y la imagen. |
| Requisito, brecha, acción y cambio asociados | RF-64 · A-105 · C-117 |

## H-108 · Imprecisiones del diagrama de arquitectura

| Campo | Detalle |
|---|---|
| Categoría y severidad | Diagramas · LOW |
| Documento, ubicación y versión | `docs/diagramas/wellmart-roc.architecture.json` 30, 567-578 y 666-673 |
| Afirmación y discrepancia observada | La región de la aplicación no envuelve los pasos de herramienta y de guardado. La revisión de referencia es la de v1.1.0 y dos anclajes de código quedaron desplazados. Una flecha sugiere que la aplicación pide el vector de memoria. |
| Evidencia reproducible y fuentes en conflicto | En el perfil `atlas` la aplicación envía texto a `$vectorSearch` y Atlas lo vectoriza. |
| Impacto y carácter bloqueante | Lectura imprecisa de límites y de un flujo. No bloqueante. |
| Recomendación y criterio de cierre | Ampliar la región, actualizar la revisión y los anclajes y corregir la flecha. |
| Estado y confianza justificada | NEEDS_DECISION al cierre de la auditoría. Confianza alta en los dos primeros puntos y media en la flecha. FIXED en el seguimiento del 15 dic 2026, con autorización del responsable: dos regiones nuevas envuelven los pasos 5 y 7, la revisión de referencia es `4a4d6ca`, la flecha dice «vectoriza la consulta» y se regeneraron el HTML y la imagen. Al comparar cada anclaje con el código se encontraron diez desplazados, no dos, y se corrigieron todos. |
| Requisito, brecha, acción y cambio asociados | RF-27 y RF-64 · A-106 · C-118 |

## H-109 · Decisiones vigentes sin motivo registrado

| Campo | Detalle |
|---|---|
| Categoría y severidad | Trazabilidad y decisiones · MEDIUM |
| Documento, ubicación y versión | `docs/operacion-y-decisiones.md`, decisiones D1 a D5 |
| Afirmación y discrepancia observada | El registro no incluye la orquestación con Spring AI en lugar de LangGraph, que pedía el reto, ni el motivo de elegir Atlas como destino operativo. |
| Evidencia reproducible y fuentes en conflicto | El motivo de la primera consta solo en `docs/guion-demo.md` 71 y 141. De la segunda constan las autorizaciones en `docs/rf-64-mongodb-atlas.md` 13-17. |
| Impacto y carácter bloqueante | La desviación respecto al reto es la pregunta más previsible de la demostración. Condición de entrega. |
| Recomendación y criterio de cierre | Añadir dos decisiones con contexto, alternativa, motivo, consecuencias y estado. El motivo histórico lo confirma el responsable. |
| Estado y confianza justificada | NEEDS_DECISION al cierre de la auditoría. Confianza alta en la ausencia. Se buscó en el registro, el README, el documento base y el guion. FIXED en el seguimiento del 15 dic 2026: el responsable confirmó los dos motivos, registrados como [D6](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/operacion-y-decisiones.md#d6--spring-ai-en-lugar-de-langgraph) y [D7](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/operacion-y-decisiones.md#d7--mongodb-atlas-para-la-memoria-y-el-conocimiento). |
| Requisito, brecha, acción y cambio asociados | RF-02 y RF-64 · B-105 · A-103 · C-115 y C-116 |

## H-110 · Cambio del banco de preguntas sin registrar en todos los documentos

| Campo | Detalle |
|---|---|
| Categoría y severidad | Consistencia · LOW |
| Documento, ubicación y versión | `docs/matriz-trazabilidad.md` 12-18; `docs/revision-referencias-rf41.md` 3; documento base 0.60; `preguntas.json` |
| Afirmación y discrepancia observada | La ampliación de las fuentes de Q15 no constaba en la matriz, en la introducción de la revisión ni en el documento base. El banco conserva `"version": 1`. |
| Evidencia reproducible y fuentes en conflicto | Commit `033088f`. El documento base dice que el banco se precisó «sin modificar los criterios». |
| Impacto y carácter bloqueante | Los informes no permiten saber con qué banco se midió cada corrida. No bloqueante. |
| Recomendación y criterio de cierre | Corregidas la matriz y la revisión. Falta registrar el cambio en el documento base y decidir si se incrementa la versión del banco. |
| Estado y confianza justificada | NEEDS_DECISION. Confianza alta. El documento base y el banco quedan fuera de las correcciones seguras. |
| Requisito, brecha, acción y cambio asociados | RF-41 · A-107 · C-109 y C-110 |

## H-111 · La matriz citaba una versión anterior del documento base

| Campo | Detalle |
|---|---|
| Categoría y severidad | Consistencia · LOW |
| Documento, ubicación y versión | `docs/matriz-trazabilidad.md` 114 |
| Afirmación y discrepancia observada | Decía «versión 0.59». |
| Evidencia reproducible y fuentes en conflicto | El documento base y el README indican 0.60. |
| Impacto y carácter bloqueante | Referencia de versión equivocada. No bloqueante. |
| Recomendación y criterio de cierre | Citar 0.60. |
| Estado y confianza justificada | FIXED. Confianza alta. V5. |
| Requisito, brecha, acción y cambio asociados | A-100 · C-109 |

## H-112 · Precisiones del modelo de memoria y del plan de migración

| Campo | Detalle |
|---|---|
| Categoría y severidad | Correspondencia con el código · LOW |
| Documento, ubicación y versión | `MODELO-MEMORIA-MONGODB.md` 35, 92, 347, 430 y 439-454; `MIGRATION-TO-ATLAS.md` 54 y 173; `SUBFASE-B-PLAN.md` 9 |
| Afirmación y discrepancia observada | La compactación figuraba «sin resumen». La tabla de índices y dos ejemplos no indicaban el perfil. El plan citaba la variable inexistente `WELLMART_MEMORY_VECTOR_MODE`, presentaba como actual el inventario de partida y describía en presente el estado anterior. |
| Evidencia reproducible y fuentes en conflicto | `ConversacionMemoriaService.java` 182 usa un resumen local. La variable real es `WELLMART_VECTOR_MODE` en los scripts 01 y 04. |
| Impacto y carácter bloqueante | Detalles que confunden al aplicar el esquema en Atlas. No bloqueante. |
| Recomendación y criterio de cierre | Corregir cada pasaje y marcar el perfil. |
| Estado y confianza justificada | FIXED. Confianza alta. V5. |
| Requisito, brecha, acción y cambio asociados | RF-03, RF-04 y RF-64 · A-100 · C-102, C-106 y C-107 |

## H-113 · Requisitos y pasos omitidos en el arranque y el borrado

| Campo | Detalle |
|---|---|
| Categoría y severidad | Exactitud técnica · LOW |
| Documento, ubicación y versión | `README.md` 283-297, 1004-1012, 1029 y 1043 |
| Afirmación y discrepancia observada | Faltaban la ruta fija de Docker Desktop que exige el script de borrado, el JDK 25 en el `PATH`, el efecto de omitir `WELLMART_ATLAS_HOST` y la orden para detener `postgres` y `fechas`. |
| Evidencia reproducible y fuentes en conflicto | `eliminar-datos-cliente.ps1` 23 y 41-44; `iniciar-atlas.ps1` 37 y 50; `ValidacionAtlas.java` 28-31; `docker-compose.yml` con `restart: unless-stopped`. |
| Impacto y carácter bloqueante | Fallos evitables en un equipo nuevo y servicios que siguen activos. No bloqueante. |
| Recomendación y criterio de cierre | Añadir los cuatro datos al README. |
| Estado y confianza justificada | FIXED. Confianza alta. V5. |
| Requisito, brecha, acción y cambio asociados | RF-33 y RF-64 · A-100 · C-108 |

## H-114 · Enlaces a líneas desplazados

| Campo | Detalle |
|---|---|
| Categoría y severidad | Calidad editorial y mantenibilidad · LOW |
| Documento, ubicación y versión | `docs/auditoria-copiloto-final.md` 9, 11, 19, 35 y 37 |
| Afirmación y discrepancia observada | Siete enlaces abrían una línea distinta de la citada. |
| Evidencia reproducible y fuentes en conflicto | Comparación con el contenido del commit que introdujo cada enlace. V3. |
| Impacto y carácter bloqueante | El lector llega a una línea sin relación con la afirmación. No bloqueante. |
| Recomendación y criterio de cierre | Corregidos los siete. El riesgo se repite con cada cambio del código; conviene fijarlos a una revisión o enlazar el archivo. |
| Estado y confianza justificada | FIXED. Confianza alta. La causa estructural queda como acción. |
| Requisito, brecha, acción y cambio asociados | A-111 · C-113 |

## H-115 · Definición imprecisa de MRR

| Campo | Detalle |
|---|---|
| Categoría y severidad | Exactitud técnica · LOW |
| Documento, ubicación y versión | `migration/RF41-SUBFASE-B.md` 34 |
| Afirmación y discrepancia observada | Describía MRR como el inverso de la posición de la primera referencia. |
| Evidencia reproducible y fuentes en conflicto | El evaluador promedia por pregunta y grupo, y un grupo ausente pone la pregunta a cero. El README ya lo describía bien. |
| Impacto y carácter bloqueante | Lectura equivocada de la métrica. No bloqueante. |
| Recomendación y criterio de cierre | Usar la definición del README. |
| Estado y confianza justificada | FIXED. Confianza alta. V5. |
| Requisito, brecha, acción y cambio asociados | RF-41 · A-100 · C-111 |

## H-116 · Referencia sobrante en la matriz de coherencia

| Campo | Detalle |
|---|---|
| Categoría y severidad | Consistencia · LOW |
| Documento, ubicación y versión | `knowledge-base/matriz-coherencia.md` 49 |
| Afirmación y discrepancia observada | La fila del hecho `H-053` citaba `FAQ-PROD-015`. |
| Evidencia reproducible y fuentes en conflicto | `FAQ-PROD-015` trata de otro producto y no contiene ninguno de los tres datos. `FAQ-PROD-020` sí los contiene. |
| Impacto y carácter bloqueante | Trazabilidad numérica inexacta en una fila de 43. No bloqueante. |
| Recomendación y criterio de cierre | Retirar la referencia. |
| Estado y confianza justificada | FIXED. Confianza alta por búsqueda en el texto fuente. |
| Requisito, brecha, acción y cambio asociados | A-100 · C-112 |

## H-117 · Trazabilidad inversa y columna de pruebas incompletas

| Campo | Detalle |
|---|---|
| Categoría y severidad | Trazabilidad · INFO |
| Documento, ubicación y versión | `docs/matriz-trazabilidad.md`, filas RF-04, RF-30, RF-34, RF-53, RF-64 y RF-65 |
| Afirmación y discrepancia observada | Cinco componentes no figuran en la matriz. La fila de RF-34 cita solo pruebas del camino local y la de RF-65, pruebas que no cubren la disposición horizontal. |
| Evidencia reproducible y fuentes en conflicto | `PropuestaMemoriaController`, `HistorialService`, `ValidacionLocal`, `OperadorVistaAdvice` y las rutas `/home/terminar*`. Las pruebas de Atlas existen en `BusquedaAtlasTests` y `MongoMemoriaClienteAutoEmbedTests`. |
| Impacto y carácter bloqueante | Búsqueda más lenta al mantener el sistema. No bloqueante. |
| Recomendación y criterio de cierre | Añadir los componentes y las pruebas a sus filas y marcar la verificación manual. |
| Estado y confianza justificada | OPEN. Confianza alta en la ausencia y media en la fila que corresponde a cada componente. |
| Requisito, brecha, acción y cambio asociados | A-110 |

## H-118 · Observaciones menores sin corregir

| Campo | Detalle |
|---|---|
| Categoría y severidad | Varias · INFO |
| Documento, ubicación y versión | Documento base, RF-68; `migration/aplicar_subfase_b.ps1` 18; `04-memoria-colecciones-e-indices.js` 7-9; `application.yml` 31-33; `README.md` 272-296 |
| Afirmación y discrepancia observada | RF-68 conserva la restricción de mantener MongoDB Community. Un mensaje del lanzador nombra una rama que ya no existe. Dos comentarios de código describen el estado anterior a la fase B9. El README invoca los scripts de dos formas. Ningún documento dice si el perfil `atlas` admite `memoria.modo-vector=local`. |
| Evidencia reproducible y fuentes en conflicto | Lectura directa de cada ubicación. `PerfilesMongoTests` admite la combinación. |
| Impacto y carácter bloqueante | Ninguno bloqueante. El código y los comentarios de código quedan fuera de las correcciones de la auditoría. |
| Recomendación y criterio de cierre | Atender en el próximo cambio de cada archivo. RF-68 requiere decisión del responsable. |
| Estado y confianza justificada | OPEN. Confianza alta en las ubicaciones y media en su prioridad. |
| Requisito, brecha, acción y cambio asociados | RF-64 y RF-68 · B-110 · A-107 y A-110 |
