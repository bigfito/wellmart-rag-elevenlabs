# Registro de hallazgos

14 de diciembre de 2026. Base `02c8b83`. Revisión local v0.53. [Informe](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Cambios](DOCUMENTATION_CHANGELOG.md)

Las ubicaciones iniciales remiten a la revisión base. FIXED significa que la discrepancia descrita se corrigió y pasó la comprobación indicada. La corrección de una guía de migración se verifica por contraste técnico. Las pruebas en la nube pertenecen a las olas 8 y 9. V1–V10 remiten al apartado 16 del informe.

## H-001 · El verificador usa una base desechable

| Campo | Detalle |
|---|---|
| Categoría y severidad | Alta · Operación (HIGH) |
| Documento, ubicación y versión | Word v0.52, RF-47, restricciones. README § Comprobar el entorno. Cabecera de scripts/verificar-entorno.ps1 en `02c8b83` |
| Afirmación y discrepancia observada | La promesa de solo lectura ocultaba que se elimina la base de prueba al comenzar y al finalizar. |
| Evidencia reproducible y fuentes en conflicto | verificar-entorno.ps1 etapas 3E–3G. 03-prueba-indices.js:18,231, 06-prueba-memoria.js:16,394 y 09-prueba-operadores.js:15,78 usan dropDatabase. |
| Impacto y carácter bloqueante | Un destino compartido podría perder datos. Impedía recomendar el procedimiento original. |
| Recomendación y criterio de cierre | Limitar las escrituras a una base de prueba exclusiva y advertir de la eliminación antes de cada recorrido. V2 y V7. Restricción explícita y código ejecutable del script sin cambios. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-47 · B-001 · A-001 · C-001 |

## H-002 · La carga del corpus puede eliminar documentos

| Campo | Detalle |
|---|---|
| Categoría y severidad | Alta · Integridad (HIGH) |
| Documento, ubicación y versión | knowledge-base/README.md § Carga. README § Crear las colecciones. Plan de Atlas, fases 0, 2 y 5 y reversión en `02c8b83` |
| Afirmación y discrepancia observada | La comprobación de repetibilidad se presentaba como verificación sin explicar que repite la sincronización. El plan de vuelta exponía cambios posteriores a la copia. |
| Evidencia reproducible y fuentes en conflicto | cargar_mongodb.js:6,70–92 fija wellmart, reemplaza y elimina. verificar_mongodb.py:580–626 repite salvo --skip-repeat. |
| Impacto y carácter bloqueante | Pérdida de documentos o cambios que solo existan en destino. Impedía recomendar el procedimiento original. |
| Recomendación y criterio de cierre | Identificar la base efectiva, separar la repetición en una copia y reconciliar antes de reabrir. V7. Cada corte identifica el destino, el efecto y la prueba omitida. Sin ejecutar la carga. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. La comprobación se limita a la documentación del piloto. |
| Requisito, brecha, acción y cambio asociados | RF-06, RF-15, RF-19, RF-64 · B-002 · A-002 · C-002 |

## H-003 · El puerto del proxy interfería con Compose

| Campo | Detalle |
|---|---|
| Categoría y severidad | Alta · Migración (HIGH) |
| Documento, ubicación y versión | migration/MIGRATION-TO-CLOUDSQL.md §4.3 y fases 2–4 en `02c8b83` |
| Afirmación y discrepancia observada | Se reutilizaba POSTGRES_PORT en el archivo común y se suponía que la restauración reponía los privilegios. El retorno no separaba las escrituras posteriores. |
| Evidencia reproducible y fuentes en conflicto | docker-compose.yml:133 y application.yml leen POSTGRES_PORT. La ruta B usa --no-privileges. 03-rol-solo-lectura.sql configura el rol. |
| Impacto y carácter bloqueante | Colisión entre origen y proxy, permisos incompletos o sobrescritura durante el retorno. Impedía recomendar el procedimiento original. |
| Recomendación y criterio de cierre | Aislar la configuración del proceso, restaurar en destino vacío y verificar el rol después de ambas rutas. V7. Puerto del proxy separado del origen, verificación de rol y retorno condicionado al estado de los datos. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. La comprobación se limita a la documentación del piloto. |
| Requisito, brecha, acción y cambio asociados | RF-68, RF-09 · B-003 · A-003 · C-003 |

## H-004 · El recorrido de instalación omitía pasos necesarios

| Campo | Detalle |
|---|---|
| Categoría y severidad | Alta · Puesta en marcha (HIGH) |
| Documento, ubicación y versión | README § Puesta en marcha, pruebas y arranque en `02c8b83` |
| Afirmación y discrepancia observada | La secuencia abreviada saltaba la carga del corpus, los operadores, servicios y el ajuste inicial de fechas. No distinguía reinstalación y reanudación. |
| Evidencia reproducible y fuentes en conflicto | docker-compose.yml, scripts/verificar-entorno.ps1:86–97 y 288–292, SeguridadRf09IT, perfil seed y 06-actualizar-fechas.sql. |
| Impacto y carácter bloqueante | Una instalación nueva podía arrancar sin datos o sin acceso. Repetir una carga era arriesgado. Impedía recomendar el procedimiento original. |
| Recomendación y criterio de cierre | Ordenar dependencias y distinguir la primera preparación de la reanudación. Incluir JavaScript y el límite de escucha local. V3, V4 y V7. Se contrastaron dependencias, rutas y sintaxis. El arranque limpio no se ensayó en vivo. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-27, RF-38, RF-45, RF-47 · B-004 · A-004 · C-004 |

## H-005 · El flujo no siempre consulta al modelo

| Campo | Detalle |
|---|---|
| Categoría y severidad | Alta · Arquitectura (HIGH) |
| Documento, ubicación y versión | README § El flujo de un turno, umbral y memoria. Word §§3–4 en `02c8b83` |
| Afirmación y discrepancia observada | Se afirmaba que siempre había búsqueda y llamada al modelo. El diagrama simplifica la privacidad y omite el canal de actividad. |
| Evidencia reproducible y fuentes en conflicto | CopilotoService.java:321–340, 411–491 y 778–783. RF-28 distingue herramientas y texto libre. ConversacionController.java:401–430. |
| Impacto y carácter bloqueante | Diagnósticos de ausencia de llamadas incorrectos y confianza excesiva en el filtrado de texto libre. Impedía recomendar el procedimiento original. |
| Recomendación y criterio de cierre | Separar las respuestas locales, las excepciones al umbral, el saludo y el flujo externo. Identificar el alcance de la privacidad. V2, V3, V6 y V8. Condiciones cotejadas en ramas de código y pruebas de servicio. La figura se lee con su explicación. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-02, RF-08, RF-28, RF-56 · B-005 · A-005 · C-005 |

## H-006 · El modelo de memoria omitía eventos y confundía fechas

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Esquemas (MEDIUM) |
| Documento, ubicación y versión | MODELO-MEMORIA-MONGODB.md, eventos y pruebas. MODELO-OPERADORES-MONGODB.md, comprobaciones en `02c8b83` |
| Afirmación y discrepancia observada | Faltaban conexión, cierre, cancelación y turno local. Las pruebas del usuario restringido y el alta aparecían pendientes o sin corte temporal. |
| Evidencia reproducible y fuentes en conflicto | ConversacionMemoriaService:84–110, 571–605 y 886–943. MongoSessionRepository:346–371. S05 del informe de 7A y OperadoresYAltaTests. |
| Impacto y carácter bloqueante | Un lector podía interpretar un evento válido como anomalía o asumir que la colección sigue vacía. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Distinguir los eventos, la caducidad de los documentos y el momento de las pruebas. V2, V3 y V7. Los tipos de evento y plazos tienen respaldo en código y las pruebas previas están fechadas. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-03, RF-09, RF-38, RF-53, RF-63 · B-006 · A-006 · C-006 |

## H-007 · El diagrama relacional es una vista de negocio

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Datos (MEDIUM) |
| Documento, ubicación y versión | MODELO-DATOS-POSTGRESQL.md, diagrama. Plan de Cloud SQL, tabla orden en `02c8b83` |
| Afirmación y discrepancia observada | La figura muestra 11 tablas y 14 relaciones. La guía requería explicar también la clave de envío y los recuentos físicos indicados en las tarjetas del HTML. |
| Evidencia reproducible y fuentes en conflicto | 01-esquema.sql, tablas orden y control_fechas y seis vistas. El DDL contiene 12 tablas y 15 claves foráneas. |
| Impacto y carácter bloqueante | Un inventario tomado solo del dibujo quedaría incompleto. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Distinguir el modelo de negocio del esquema físico y corregir el recuento de restricciones de orden. V6 y V7. Recuento directo en el DDL con las exclusiones indicadas. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-07, RF-32, RF-68 · B-007 · A-007 · C-007 |

## H-008 · El plan confundía índices locales y capacidades futuras

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Planificación (MEDIUM) |
| Documento, ubicación y versión | migration/MIGRATION-TO-ATLAS.md §§1 y 3. knowledge-base/README.md en `02c8b83` |
| Afirmación y discrepancia observada | El plan enumeraba 13 índices ordinarios y mezclaba controles actuales con adaptaciones para Atlas. La guía confundía el proveedor local y las opciones remotas. |
| Evidencia reproducible y fuentes en conflicto | Scripts MongoDB 01, 04 y 08 declaran 4 + 9 + 1 índices. preparar_documentos.py:36–38,84–99,122–126. Perfil actual de application.yml. |
| Impacto y carácter bloqueante | Dimensionamiento erróneo y comandos no disponibles en la versión local. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Separar índices ordinarios, de búsqueda y cambios aún pendientes del piloto. V7. Inventario de 14 índices ordinarios explícitos y estado de implementación distinguido de la propuesta. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. La comprobación se limita a la documentación del piloto. |
| Requisito, brecha, acción y cambio asociados | RF-34, RF-64 · B-008 · A-008 · C-008 |

## H-009 · Las maquetas parecían rutas vigentes

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Interfaz (MEDIUM) |
| Documento, ubicación y versión | Word §6 y RF-23, RF-31. frontend-mockups/README.md en `02c8b83` |
| Afirmación y discrepancia observada | Persistían el selector en el chat y una pantalla única de fuentes, sustituidos por requisitos posteriores. |
| Evidencia reproducible y fuentes en conflicto | home.html:274, FuentesController:25–27 y controladores de catálogos. RF-51 y RF-58 documentan la sustitución. |
| Impacto y carácter bloqueante | El operador buscaría controles retirados. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Indicar el uso de híbrida en el chat, la redirección y los dos catálogos. Mantener imágenes históricas con su contexto. V2, V3 y V8. Las rutas apuntan a los controladores reales y se conserva la decisión posterior. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-23, RF-31, RF-51, RF-58 a RF-62 · B-009 · A-009 · C-009 |

## H-010 · La guía describía un único archivo por petición

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Reglas (MEDIUM) |
| Documento, ubicación y versión | docs/reglas-politicas.md §§18–20 y resumen en `02c8b83` |
| Afirmación y discrepancia observada | La fuente y el momento de carga diferían del comportamiento efectivo. |
| Evidencia reproducible y fuentes en conflicto | CopilotoService:255–265 y CopilotoServiceTests. Recursos identidad-agente.md e instrucciones-sistema.txt. |
| Impacto y carácter bloqueante | Una edición podía darse por activa sin reiniciar y confundirse el contrato de consulta con el saludo. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Precisar la lectura inicial y la composición por tipo de interacción. V3 y V8. Se identifican los dos recursos y el bloque reservado a consultas. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-20, RF-52, RF-54 · B-010 · A-010 · C-010 |

## H-011 · Faltaba una vista de las rutas y la recuperación de turnos

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Contratos (MEDIUM) |
| Documento, ubicación y versión | README, docs y ficha de RF-63, ejemplo y rutas SSE en `02c8b83` |
| Afirmación y discrepancia observada | Las rutas, entradas y respuestas estaban dispersas. La ficha de actividad no distinguía algunos resultados de fallo y recuperación. |
| Evidencia reproducible y fuentes en conflicto | Nueve controladores de producción, SeguridadConfig y ServicioEjecucionAgente:596,703. ConversacionController:949–1139. |
| Impacto y carácter bloqueante | Un consumidor podía reintentar enviando un turno adicional. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Inventariar cada método y ruta con sus entradas, restricciones y salidas. Contrastar el ejemplo SSE. V4 y V8. Coinciden las 32 combinaciones y se analiza el ejemplo JSON. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-29, RF-36, RF-49, RF-63 · B-011 · A-011 · C-011 |

## H-012 · El estado publicado mezclaba cortes

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Estado (MEDIUM) |
| Documento, ubicación y versión | README § Estado, fichas, guion y guía 7A en `02c8b83` |
| Afirmación y discrepancia observada | Algunos cierres seguían en curso o aprobados. El guion no remitía al cierre consolidado de la evaluación. |
| Evidencia reproducible y fuentes en conflicto | Documento base, matriz, progreso de 7A, resultados-rf41-final.csv y cierre-rf41.md. |
| Impacto y carácter bloqueante | Confusión entre los 28 aciertos estrictos y el resultado consolidado, o repetición de tareas terminadas. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Mantener cifras históricas y señalar el último corte y la evidencia de cierre. V2 y V9. Estados y totales coinciden. Las corridas se distinguen por versión. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-41, RF-42, RF-51 a RF-63, RF-65 a RF-67 · B-012 · A-012 · C-012 |

## H-013 · Tres requisitos cerrados carecían de enlace en Prueba

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Trazabilidad (MEDIUM) |
| Documento, ubicación y versión | docs/matriz-trazabilidad.md, columna Prueba en `02c8b83` |
| Afirmación y discrepancia observada | Había guiones incluso cuando existía evidencia manual o de proceso. |
| Evidencia reproducible y fuentes en conflicto | Informe 7CD, P02 y S06 en CASOS y cierre técnico en INDICE. El estado de una fila no acredita por sí solo todas las entregas. |
| Impacto y carácter bloqueante | Un lector no podía repetir el recorrido de comprobación desde la columna prevista. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Vincular la evidencia y distinguir ejecución histórica de prueba automática. V2 y V9. Las 63 filas cerradas tienen relación verificable con evidencias o pruebas. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-42, RF-47, RF-48 · B-013 · A-013 · C-013 |

## H-014 · Faltaba una guía de recuperación y decisiones

| Campo | Detalle |
|---|---|
| Categoría y severidad | Media · Operación (MEDIUM) |
| Documento, ubicación y versión | README, scripts, docs y planes de migración en `02c8b83` |
| Afirmación y discrepancia observada | Había instrucciones parciales de diagnóstico, pero no una secuencia unificada que separase acciones de lectura, cargas, fallos y parada. |
| Evidencia reproducible y fuentes en conflicto | Compose, scripts, application.yml y contratos. No había un directorio formal de ADR o una guía transversal de recuperación. |
| Impacto y carácter bloqueante | Un operador podía repetir una carga ante un fallo o confundir una rama con aislamiento de datos. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Reunir comprobaciones antes de operar, respuesta por síntoma, parada y motivos de las decisiones. V1 y V7. Los escenarios y decisiones enlazan fuentes concretas. No se atribuye a esta revisión una restauración real. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-27, RF-33, RF-47, RF-49, RF-64, RF-68 · B-014 · A-014 · C-014 |

## H-015 · Una referencia al informe dependía de un número de línea

| Campo | Detalle |
|---|---|
| Categoría y severidad | Baja · Referencias (LOW) |
| Documento, ubicación y versión | docs/auditoria-copiloto-final.md, resultados de 7C en `02c8b83` |
| Afirmación y discrepancia observada | El fragmento L44 no identifica una sección en la vista Markdown renderizada. |
| Evidencia reproducible y fuentes en conflicto | El apartado RF-41 de informe-7cd.md contiene la comparación. La vista de código admite números de línea, la referencia de lectura es distinta. |
| Impacto y carácter bloqueante | Se pierde el contexto del recuento al navegar. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Usar el ancla del encabezado de la evaluación. V1. El fragmento corresponde al encabezado actual. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-41 · B-015 · A-015 · C-015 |

## H-016 · Cuatro variables CSS no tenían definición

| Campo | Detalle |
|---|---|
| Categoría y severidad | Baja · Estilos (LOW) |
| Documento, ubicación y versión | rastro.css:72, identificar-cliente.css:76 y frontend-mockups/css/mockups.css:1923 en `02c8b83` |
| Afirmación y discrepancia observada | Tres declaraciones usaban cuatro nombres ajenos a las hojas cargadas, incluido el valor alternativo del error. |
| Evidencia reproducible y fuentes en conflicto | Guía de marca, wellmart.css en ambos árboles y clases de los fragmentos de interfaz. |
| Impacto y carácter bloqueante | El color de error o fondo podía heredarse y el peso quedaba implícito. No bloquea la lectura actual. |
| Recomendación y criterio de cierre | Usar los tokens de peso regular, error de texto y fondo de superficie aprobados. V4. Sin referencias huérfanas y estilos computados comprobados en 20 casos. |
| Estado y confianza justificada | FIXED. Confianza alta por el contraste directo señalado. |
| Requisito, brecha, acción y cambio asociados | RF-10, RF-24, RF-57 · B-016 · A-016 · C-016 |
