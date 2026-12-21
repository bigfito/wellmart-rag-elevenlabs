# Auditoría documental de Wellmart ROC v1.1.0

[Auditoría documental](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de corrección](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

## 1. Resumen ejecutivo

La documentación de **v1.1.0** distingue el entorno operativo de Atlas del laboratorio local. La [guía de inicio](../../../../README.md) y el [documento base 0.59](../../../wellmart-mongodb-rag-v1.docx) explican qué se conecta, dónde se calcula cada vector y qué herramientas pueden escribir en cada base. La revisión corrigió siete discrepancias. El comportamiento de la aplicación se conserva.

## 2. Alcance

Entrega académica para operadores, desarrolladores y responsables de la demostración. Se revisaron la instalación, los recorridos de consulta, el ciclo de vida de los datos, diagramas, contratos, decisiones, evidencias y operación de RF-01 a RF-68. La comprobación de rutas enlazadas abarcó todo el repositorio versionado. La lectura técnica se concentró en las afirmaciones vigentes y en los cambios entre perfiles. Se conservaron como históricos los ensayos y alternativas previos al corte.

## 3. Línea base del repositorio

El 14 de diciembre de 2026 se revisó `main` en `16b89d3`, sincronizada con GitHub y sin cambios locales iniciales. La etiqueta previa era `v1.0.2`. El inventario inicial de `git ls-files` registró 921 archivos, incluidos 330 Java, 42 JS, 28 Python, 7 SQL y 4 PowerShell. La publicación incorpora seis informes bajo una ruta nueva. Los archivos generados en `target`, los secretos y los datos de ejecución quedan fuera de la entrega.

## 4. Metodología

| Momento | Decisión o cambio de autorización | Máximo vigente | Asignación, responsable y alcance | Estado o cancelación | Evidencia recibida |
|---|---|---:|---|---|---|
| Inicio | El responsable aceptó la consolidación A–E y el reparto propuesto en tres frentes | 3 | Coordinación revisó el inventario y fijó la base | Completo | Revisión y versiones presentes |
| Inspección y corrección | Autorización de cambios documentales acotados tras examen inicial | 3 | A, auditoría de matriz, contratos y operaciones | Completo | Rutas, enlaces y estados |
| En paralelo | Mismo alcance | 3 | B, arquitectura y modelos | Completo | Fuentes, HTML, PNG y comprobaciones Archify |
| En paralelo | Mismo alcance | 3 | C, README, instalación y guion | Completo | Procedimientos y ejemplos |
| Integración | Sin ampliaciones | 3 | Coordinación, Word, documentos de datos y migración, arbitraje, regresión y publicación | Tres participantes distintos | V1–V10 |

Los revisores comenzaron en lectura y editaron archivos distintos. El contraste independiente de las diferencias utilizó configuraciones, scripts, clases Java y evidencias identificadas en los [hallazgos](DOCUMENTATION_FINDINGS.md). Se distinguió la vigencia de las guías de la validez histórica de los informes.

## 5. Inventario documental

| ID y documento | Ruta y versión | Propósito | Estado | Relaciones | Problemas o límites |
|---|---|---|---|---|---|
| D01 Entrada y requisitos | [README](../../../../README.md), [Word](../../../wellmart-mongodb-rag-v1.docx) y [matriz](../../../matriz-trazabilidad.md) | Instalación y 68 requisitos | Actualizados | D02–D06 | H-001 a H-007 |
| D02 Contratos y decisiones | [MVC y SSE](../../../contratos-aplicacion.md) y [operación](../../../operacion-y-decisiones.md) | Interfaz y límites del sistema | Actualizados | Controladores y filtros | H-003 a H-006 |
| D03 Arquitectura | [Índice de fuentes](https://github.com/bigfito/wellmart-roc/blob/v1.1.0/docs/operacion-y-decisiones.md#fuentes-editables-de-los-diagramas) | Cuatro JSON, cuatro HTML, cuatro PNG | Dos pares de modelos renovados | V6 y Word | H-001, H-002 |
| D04 Datos y carga | [Conocimiento](../../../../data-models/mongodb-model/MODELO-DATOS-MONGODB.md), [memoria](../../../../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.md), [operadores](../../../../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.md), [pedidos](../../../../data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.md) y [corpus](../../../../knowledge-base/README.md) | Campos, validadores y operaciones | Contrastados | SQL, Java, Python, mongosh | H-002 a H-004 |
| D05 Traslado | [RF-64](../../../rf-64-mongodb-atlas.md), [plan](../../../../migration/MIGRATION-TO-ATLAS.md) y [cierre 8H](../../../../migration/8H-VERIFICACION.md) | Opción B, verificación, permisos y reversión | Cerrado | D01–D04 | Alternativas del plan identificadas como propuestas |
| D06 Evidencias y soporte | [Referencia local](../../estabilizacion-v1.0.2/README.md), [guion](https://github.com/bigfito/wellmart-roc/blob/v1.1.0/docs/guion-demo.md), [incidencias](../../../incidencias.md) y [auditoría anterior](../DOCUMENTATION_AUDIT_REPORT.md) | Conservar los resultados por versión | Histórico, guion delimitado | D01 y D05 | H-005, H-007 |

Se inventariaron 62 Markdown de partida, un DOCX, 60 PDF con sus 60 fuentes de texto, 99 SVG, 83 PNG y 57 HTML. El recuento incluye pantallas, licencias, material de marca y maquetas. Se examinaron sus referencias, sin calificar cada pieza de diseño como diagrama técnico. El repositorio emplea contratos MVC y SSE y decisiones en la guía operativa. No se exige una especificación OpenAPI ni una carpeta ADR separada.

## 6. Evaluación global

La unidad de evaluación es un control documental binario. Cada lista indica el universo evaluado y, entre paréntesis, los controles que fallaron en la base. En diagramas se combinan cuatro controles por once piezas. La puntuación excluye los propios informes nuevos. Los controles posteriores incluyen la comprobación de los enlaces añadidos por esta revisión.

| Dimensión | Peso | Criterios y evidencia | Aprobados antes → después | Pendientes o excluidos | Nota final |
|---|---:|---|---:|---:|---:|
| Exactitud técnica | 20 | Inicio Atlas, inicio local, alta, RF-47, RF-33, carga, umbrales y esperas. Fallaban alta, RF-33, carga, umbrales y esperas. V3, V4 y V7 | 3/8 → 8/8 | 0 | 100 |
| Correspondencia con código | 20 | Inventario MVC, SSE, autorización, fallos, perfiles, TTL, privacidad y búsqueda. Fallaban alcance de privacidad y excepciones de búsqueda. V3 y V4 | 6/8 → 8/8 | 0 | 100 |
| Consistencia transversal | 15 | Word y motor, Word y modelos, ERD, altas, guion, roles finales, perfiles del plan y operación. Solo los roles finales ya coincidían. V1, V2, V6 y V8 | 1/8 → 8/8 | 0 | 100 |
| Cobertura | 15 | Dependencias de IntelliJ, pruebas de migración, pruebas de aplicación, instalación local, reversión, acceso, diagnóstico y alcance de costos. Fallaban dependencias, pruebas de migración y diagnóstico. V3, V4, V7 y V8 | 5/8 → 8/8 | 0 | 100 |
| Diagramas | 10 | Sintaxis, render, inspección y semántica. Dos fuentes representaban solo la referencia local. V6 | 42/44 → 44/44 | 0 | 100 |
| Trazabilidad y decisiones | 10 | 68 correspondencias de estado con enlaces según alcance y cinco decisiones. D2 describía solo la recuperación local. V1 y V2 | 72/73 → 73/73 | 0 | 100 |
| Calidad editorial | 5 | Enlaces, anclas, cercas, clasificación de resultados y legibilidad de Word. Faltaba distinguir resultados vigentes y anteriores en el guion. V1, V2 y V8 | 4/5 → 5/5 | 0 | 100 |
| Mantenibilidad | 5 | Cuatro fuentes, cuatro pares de derivados, historial Word, referencias de versión y reproducción aislada. Fallaban los dos últimos. V1, V2 y V6 | 9/11 → 11/11 | 0 | 100 |

La media ponderada de los porcentajes por fila pasó de **61,25 a 100/100**. La nota final corresponde a los controles definidos para esta edición. No mide el porcentaje de funciones sin defectos ni la disponibilidad futura de terceros.

## 7. Hallazgos por severidad

Se corrigieron cuatro hallazgos HIGH y tres MEDIUM. Ninguno quedó abierto. Los siete [hallazgos](DOCUMENTATION_FINDINGS.md) identifican la revisión inicial, la discrepancia, el riesgo y el control de cierre.

## 8. Concordancia arquitectónica

Spring Boot procesa la consulta y controla las herramientas. PostgreSQL sirve las vistas de pedidos. El M10 aloja seis colecciones y calcula las representaciones del conocimiento con `voyage-4`. La inferencia local mantiene los vectores de títulos y memorias en ambos perfiles. Community exige activación explícita y contiene sus propios datos. Cambiar de perfil no los sincroniza. V2, V3, V4 y V6 contrastan estas diferencias.

## 9. Correspondencia con el código

Los nueve controladores aportan 30 operaciones GET y POST. Spring Security recibe además POST de login y logout. Se cotejaron 61 parámetros, siete segmentos de ruta y una cabecera en el barrido de contratos. Las etapas `etapaAutoEmbed` y `etapaVectorial` del [repositorio de conocimiento](../../../../src/main/java/cloud/bigfito/rag/repository/busqueda/MongoConocimientoBusquedaRepository.java) distinguen texto y vector. [CopilotoService](../../../../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java) contempla herramientas e identificadores exactos. El inventario estático no implica que se invocara cada ruta en vivo.

## 10. Evaluación de diagramas

| Fuente y propósito | Sintaxis | Renderizado | Inspección visual | Fidelidad al sistema | Evidencia y límites |
|---|---|---|---|---|---|
| G1 Arquitectura | JSON válido | HTML y PNG | Revisado | Atlas y Community diferenciados | 46 referencias de procedencia. Flujo principal de un turno |
| G2 Conocimiento | JSON válido | HTML y PNG | Revisado | 49 atributos, dos colecciones y campos locales | Se separa la generación administrada |
| G3 Memoria y operadores | JSON válido | HTML y PNG | Revisado | 40 nombres cotejados con los scripts 04 y 08 | Selección de metadatos y relaciones lógicas |
| G4 Pedidos | JSON válido | HTML y PNG | Revisado | 11 tablas de negocio y 14 relaciones | Tabla auxiliar documentada por separado |
| G5 Plan 7A | Mermaid válido | Chromium | Revisado | Historial de pruebas en paralelo | [Plan original](../../pruebas-7a/PLAN.md) |
| G6 Validación 7C–7D | Mermaid válido | Chromium | Revisado | Secuencia de pruebas y demo | [Informe](../../../informe-7cd.md) |
| G7 RF-41 | Mermaid válido | Chromium | Revisado | Evaluación de la referencia local | [Cierre previo](../../../cierre-rf41.md) |
| G8 Reversión | Mermaid válido | Chromium | Revisado | Reconstrucción en copia desechable | [Ensayo 8F](../../../../migration/8F-REVERSION.md) |
| G9 Operación | Mermaid válido | Chromium | Revisado | Plan, aplicación y verificación | [Guía 8G](../../../../migration/8G-OPERACION.md) |
| G10 Preparación | Mermaid válido | Chromium | Revisado | Lectura, autorización y transacción | [Preparación 8G](../../../../migration/8G-PREPARACION.md) |
| G11 Traslado | Mermaid válido | Chromium | Revisado | Conciliación y control de calidad | [Informe 8H](../../../../migration/8H-VERIFICACION.md) |

## 11. Trazabilidad de requisitos

La [tabla directa e inversa](DOCUMENTATION_TRACEABILITY.md) conserva 64 cerrados, dos unidos y dos opcionales. Las filas cerradas de la matriz contienen 142 referencias de implementación y 125 de pruebas, incluidas las compartidas. RF-26 se consolidó en RF-31 y RF-50 en RF-55. RF-40 y RF-68 siguen fuera del plan. El documento de requisitos conserva los estados y la historia de cada decisión.

## 12. Evaluación de ADR

Las [decisiones documentadas](https://github.com/bigfito/wellmart-roc/blob/v1.1.0/docs/operacion-y-decisiones.md#decisiones-vigentes-y-alcance-de-los-diagramas) cubren origen relacional de pedidos, recuperación por perfil, privacidad de herramientas, separación de las migraciones y carácter opcional de Cloud SQL. D2 se actualizó frente a los índices y RF-64. Las propuestas descartadas del piloto no se interpretan como instrucciones de despliegue.

## 13. Seguridad y operación

La verificación distingue las credenciales de aplicación y alta, los límites de las herramientas y la responsabilidad del operador al escribir texto libre. El archivo privado queda fuera del índice. Las pruebas locales y los scripts Python tienen configuración propia. Se conservó el aislamiento respecto a la aplicación en ejecución. El usuario y el rol de migración se retiraron al cierre de 8H.

## 14. Brechas documentales

El [análisis de brechas](DOCUMENTATION_GAP_ANALYSIS.md) vincula cada necesidad con la audiencia y su riesgo. Las cuatro de prioridad P1 afectaban a la elección del destino o al contrato técnico de datos.

## 15. Correcciones aplicadas

La [bitácora](DOCUMENTATION_CHANGELOG.md) separa el estado previo del resultado. Se actualizaron 20 archivos de documentación, fuentes y representaciones de diagramas. Se añadieron los seis informes de esta revisión. Las pruebas se ejecutaron sobre el código de la línea base, idéntico al publicado.

## 16. Resultados de validación

| ID | Comando o procedimiento | Entorno | Método y resultado | Límites |
|---|---|---|---|---|
| V1 | Inventario Git y resolución de referencias | Base y revisión | 1683 referencias locales iniciales. 1955 referencias locales finales, incluidas 150 anclas Markdown y seis enlaces de Word, sin destinos rotos. Se analizaron 99 SVG y nueve JSON. 29 destinos externos respondieron HTTP 200 y cuatro referencias de Git se resolvieron en el repositorio | Enlaces externos contrastados por disponibilidad. Se excluyó un enlace de correo |
| V2 | Extracción de tablas, comparación XML y exportación PDF | Word 0.58 y 0.59, LibreOffice | 68 estados coinciden. Ambas versiones tienen 85 páginas. Inspección visual de portada, historial, diagramas y tablas modificadas. Los dos PNG incrustados coinciden byte por byte con los publicados | Los saltos de página pueden depender del procesador de texto |
| V3 | `mvnw.cmd -o verify` | Java 25, copia de `16b89d3` sin archivo de entorno | Salida 0. **1101/1101** pruebas en 93 clases. Sin errores, fallos u omisiones | Sin perfiles de integración ni llamadas al modelo |
| V4 | `node --test` con los dos archivos de src/test/js y las suites de colección y carga. `python -B -m unittest discover -s` con knowledge-base/carga/tests y migration/tests | Copia aislada, Python 3.13, dependencias de migración en entorno virtual | Cuatro salidas 0. JavaScript **42/42 y 16/16**. Python **11/11 y 97/97** | Pruebas automatizadas sin escrituras en Atlas |
| V5 | `python -B knowledge-base/verificar_corpus.py` | PDFBox 3.0.4 local | Salida 0. 55 políticas, 5 PDF de FAQ, 87 preguntas, cero errores | Verifica la fuente documental, sin cargar MongoDB |
| V6 | Validación, procedencia y comprobación en navegador con Archify 3.3. Análisis y render de Mermaid | Chromium local, recursos sin conexión | Cuatro diagramas interactivos y siete flujos verificados. Tras rechazar una opción no admitida de la CLI se repitió con `check --require-provenance` y `browser-check` | Inspección visual del contenido, sin certificar cada opción de exportación |
| V7 | PowerShell Parser y Compose | Lectura de ejemplos y validación estática | 60 bloques PowerShell en las guías y cuatro scripts sin errores de sintaxis. `docker compose config --quiet` terminó con salida 0. Comparación de dependencias y puertos de los perfiles con Compose | No se ejecutaron los comandos de carga, altas ni borrado |
| V8 | Contraste de resultados y condiciones de uso | CSV y acta publicada de 8H | RF-41 histórico de Atlas con 30/30 y nueve críticos correctos, sin citas no vigentes. Se distinguió del ensayo local y de la regresión de publicación | No se repitió la evaluación de pago |
| V9 | Inspección de secretos y exclusiones | Árbol de entrega e índice | 927 archivos versionados. Sin coincidencias de valores privados, claves reconocibles ni URI literales de Atlas con credenciales. Sin alertas de secretos abiertas al comprobar GitHub | Detección por patrones, contraste de valores en memoria y revisión de alertas. No es una garantía universal |
| V10 | `git diff --check` y alcance del cambio | Candidato de publicación | Salida 0. Se mantienen las versiones del código y la configuración de ejecución | La etiqueta identifica la entrega del repositorio |

## 17. Limitaciones conocidas

El recorrido real con agentes, la migración y la medición de latencia se sustentan en 8H. La regresión de esta versión no repitió el corte, una instalación vacía ni las llamadas a Claude. Las maquetas y capturas de iteraciones anteriores documentan diseño e incidencias. No constituyen evidencia de una sesión actual.

## 18. Riesgos restantes

Los perfiles comparten el nombre de base. Un entorno de proceso puede sobrescribir valores del archivo privado. El procedimiento de operación requiere comprobar el destino antes de cargar o modificar datos. El cambio de perfil tampoco aplica una reversión por sí mismo.

## 19. Acciones recomendadas

El [plan de corrección](DOCUMENTATION_REMEDIATION_PLAN.md) recoge las siete acciones verificadas. Cuando cambien el esquema o las reglas de recuperación, revisar en conjunto los dos perfiles, la guía de operación, los diagramas y Word.

## 20. Veredicto de preparación documental

**READY FOR DELIVERY.** Los controles de la edición se completaron. La ruta de arranque, el destino de las escrituras, la trazabilidad, los diagramas y la regresión tienen evidencia directa. No quedan bloqueos documentales en el alcance revisado.
