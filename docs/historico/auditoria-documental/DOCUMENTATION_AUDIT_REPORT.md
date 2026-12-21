# Auditoría documental de Wellmart ROC

14 de diciembre de 2026. Base `02c8b83`. Revisión local v0.53. [Informe](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Cambios](DOCUMENTATION_CHANGELOG.md)

## 1. Resumen ejecutivo

La revisión identificó **16 causas documentales y visuales**, cinco de prioridad alta. Se corrigieron y verificaron las 16. Los riesgos principales eran confundir una comprobación con una operación que elimina datos, mezclar los puertos de origen y destino, omitir pasos de instalación y atribuir al modelo decisiones que toma el servidor. La confianza es alta para el alcance documental del laboratorio y limitada para el comportamiento de infraestructura futura.

El [documento base v0.53](../../wellmart-mongodb-rag-v1.docx) conserva los 68 requisitos. La aclaración aprobada para RF-47 exige preservar los datos de la aplicación y reservar una base desechable exclusiva para 03, 06 y 09. RF-64 y RF-68 siguen aprobados y sin implementar.

## 2. Alcance

La entrega está dirigida a operadores, desarrolladores, responsables de datos y evaluadores del laboratorio académico. Se examinó si pueden identificar componentes, preparar y detener una instancia, entender contratos y límites, relacionar datos con pruebas y distinguir resultados históricos de propuestas. Se revisaron los árboles de fuentes, modelos, vistas, maquetas, informes de olas, demostración y planes de migración. La aplicación y los contenedores permanecieron apagados.

## 3. Línea base del repositorio

Rama `main`, commit `02c8b835ca3c81cb6686107f12470b2f7bd1a470`, un commit después de `v1.0.1` (`188fec0`). El punto de partida documental fue v0.52. Al comenzar no había cambios en archivos versionados. El IDE dejó seis archivos locales sin seguimiento bajo `.idea/`. Quedan fuera de la entrega.

## 4. Metodología

Se enumeró el árbol completo y se identificaron los archivos que pertenecían al commit. El contraste incluyó los 68 estados del Word y la matriz, cada enlace de implementación y prueba, las rutas de nueve controladores, dos envíos de seguridad, los flujos de decisión del copiloto y el inventario de esquemas. Para el código se usaron los puntos de entrada y las clases vinculadas, sin presumir una lectura línea por línea de todas las dependencias. La revisión visual abarcó las láminas y sus leyendas, las páginas modificadas de Word y los componentes CSS afectados.

### Audit Execution Governance

La etapa preliminar fue personal. El máximo autorizado y empleado fue de **tres subagentes distintos**, sin delegación adicional. La coordinación principal revisó el riesgo de pérdida de datos, resolvió las discrepancias con la matriz y el código, verificó las salidas, integró los cambios y asumió la puntuación y el dictamen.

| Momento | Decisión | Máximo | Asignación | Estado | Evidencia |
|---|---|---:|---|---|---|
| Preauditoría | Lectura e inventario personal | 0 | Coordinación | Cerrada | Conteo de árbol y commit |
| Autorización del 14 dic | Tres revisores, correcciones y publicación | 3 | R1 arquitectura y datos, R2 backend y contratos, R3 interfaz y operación | Completada | Informes de contraste y diferencias por área |
| Revisión cruzada | Tras la lectura, edición por áreas delimitadas | 3 | R1 modelos y planes, R2 contratos y reglas, R3 README, fichas y guion | Completada | Pruebas dirigidas, archivos y símbolos |
| Aclaración RF-47 y extensión CSS | Datos de aplicación protegidos y tres declaraciones CSS | 3 | Coordinación en Word y matriz. Mismo R3 en CSS | Completada | Diferencia de la fila 47 y medidas Chromium |
| Integración | Verificación y entrega | 3 | Coordinación | Completada | V1 a V10 y cinco anexos |

## 5. Inventario documental

El recorrido inicial contó 7 910 archivos y 951 subdirectorios, sin errores de lectura de estructura. Git controlaba 859 archivos en 162 directorios por debajo de la raíz. Las cantidades por formato se solapan con las familias siguientes. Los informes de esta auditoría quedan fuera de la línea base y de su calificación.

| ID y documento | Ruta y versión | Propósito | Estado | Relaciones | Problemas o límites |
|---|---|---|---|---|---|
| I01. Documento maestro | [Word](../../wellmart-mongodb-rag-v1.docx), v0.52 a v0.53 | Alcance y criterios | Actualizado | [Matriz](../../matriz-trazabilidad.md) | Las notas históricas corresponden a su corte |
| I02. Guías de entrada | [README](../../../README.md), [operación](../../operacion-y-decisiones.md) y [contratos](../../contratos-aplicacion.md) | Preparación y mantenimiento | Dos guías nuevas | Scripts, Java y Compose | H-001 a H-005 y H-011 |
| I03. Documentos Markdown de partida | 46, incluidos 29 en docs, 4 en data-models, 4 en knowledge-base, 3 en migration, 2 en frontend-mockups, 2 en src, 1 en branding y README | Referencias, licencias, identidad y procedimientos | Clasificados | I01, I04 e I07 | La identidad forma parte del comportamiento del modelo y se conservó |
| I04. Diagramas | Cuatro HTML con cuatro fuentes JSON y cuatro bloques Mermaid | Arquitectura, esquemas y secuencias | V6 | 12 imágenes en Word, vistas PNG del repositorio | La exportación estática pierde notas |
| I05. Aplicación | 201 archivos Java principales, 116 Java de pruebas y apoyo y un auxiliar Java del corpus | Correspondencia técnica | Inspección por flujos y pruebas | 30 rutas MVC más seguridad | No se ejecutaron IT |
| I06. Interfaz | 57 HTML en total, 23 de maqueta, 29 plantillas principales, 1 de prueba y 4 diagramas. 22 CSS, 41 JS y 99 SVG | Contratos visuales | V4 y V6 | RF-24 y RF-51 a RF-67 | No se reprodujo una sesión con datos reales |
| I07. Corpus | [Fuentes](../../../knowledge-base/README.md), 60 TXT y 60 PDF | 55 políticas y cinco documentos con 87 FAQ | V5 | 227 secciones y reglas de carga | Sin reindexar bases |
| I08. Datos y operación | Siete SQL, scripts MongoDB, siete Python y tres PowerShell | Preparación, comparación y control | Inspección y validación selectiva | SQL, BSON, roles y Compose | Los scripts que escriben datos no se ejecutaron |
| I09. Evidencias | [7A](../pruebas-7a/progreso/INDICE.md), [7B](../../cierre-7b.md), [7C y 7D](../../informe-7cd.md), [cierre RF-41](../../cierre-rf41.md) y dos CSV | Historia de pruebas | Fechadas | RF-41, RF-42, incidencias y matriz | La referencia final prevalece para el resultado consolidado |
| I10. Propuestas | [Plan de Atlas](../../../migration/MIGRATION-TO-ATLAS.md) y [plan de Cloud SQL](https://github.com/bigfito/wellmart-roc/blob/f896349e4a17e320ed564e243ff7a76a509be9bc/migration/MIGRATION-TO-CLOUDSQL.md) | Olas independientes | Diseño | RF-64 y RF-68 | Sin autorización de gasto ni despliegue |
| I11. Locales | Auditoría anterior sobre v0.33, salidas generadas y cachés | Antecedentes y derivados | Fuera de Git | Se revisaron temas anteriores como puertos, corpus, permisos y memoria | Sin publicar notas privadas, PDF externo, archivos de entorno, bases, credenciales ni copias del IDE |

## 6. Evaluación global

El resultado documental pasó de **51,48 a 99,06 sobre 100**. La banda final del evaluador es *Excellent*. La nota mide la muestra de documentación, no la calidad del modelo ni la disponibilidad de los entornos. Los controles se fijaron por área y se conservaron en ambos cortes. Cada uno vale 1 si pasa y 0 si falla. La nota por dimensión es 100 por la fracción aprobada. El total usa los pesos originales sin redistribución y se clasifica antes del redondeo.

| Dimensión | Peso | Antes, pasan / total | Después, pasan / total | Fallos antes → después | Notas antes → después | Evidencia |
|---|---|---|---|---|---|---|
| Exactitud técnica | 20 % | 2/8 | 8/8 | 6 → 0 | 25,00 → 100,00 | V3, V5, V7 y V9. H-002 a H-004, H-008 y H-012 |
| Correspondencia con código | 20 % | 6/12 | 12/12 | 6 → 0 | 50,00 → 100,00 | V3, V4 y V8. H-005, H-006, H-011 y H-016 |
| Consistencia transversal | 15 % | 4/11 | 11/11 | 7 → 0 | 36,36 → 100,00 | V2, V6, V7 y V9. H-006 a H-009 y H-012 |
| Cobertura documental | 15 % | 4/9 | 9/9 | 5 → 0 | 44,44 → 100,00 | V1 y V7. H-001 a H-004, H-009 y H-014 |
| Diagramas | 10 % | 29/32 | 29/32 | 3 → 3 | 90,62 → 90,62 | V6 y apartado 10. H-005 a H-007 |
| Trazabilidad y decisiones | 10 % | 69/72 | 72/72 | 3 → 0 | 95,83 → 100,00 | V2 y V9. H-013. Apartados 11 y 12 |
| Calidad editorial | 5 % | 3/7 | 7/7 | 4 → 0 | 42,86 → 100,00 | V1 y V2. H-002, H-009, H-012 y H-015 |
| Mantenibilidad | 5 % | 5/7 | 7/7 | 2 → 0 | 71,43 → 100,00 | V1, V2 y V8. H-011 a H-014 |

Se evaluaron 158 criterios. No se excluyeron criterios del denominador ni quedaron comprobaciones pendientes dentro de esa población. Las pruebas en vivo, los precios vigentes y el funcionamiento futuro de la nube no forman parte de la puntuación. Las tres láminas que requieren notas complementarias siguen perdiendo el punto de fidelidad autónoma aunque los documentos y los HTML ya expliquen esos límites.

### Clave de reproducción

Los controles siguen este orden dentro de cada dimensión. La fidelidad autónoma de diagramas se evaluó sobre la lámina sin tarjetas en ambos cortes. Los números indicados identifican los fallos del primer corte. Los demás controles pasaron en ambos.

- **Exactitud técnica**. 1. Versiones de Java y Spring, 2. Servicios necesarios para arrancar, 3. Efectos de inicializar el corpus, 4. Pruebas JS en el recorrido, 5. RF-41 con referencia de cierre, 6. Separación de los dos motores, 7. Efectos de la comprobación de Atlas, 8. Restauración y rol en Cloud SQL. Fallaban 2, 3, 4, 5, 7, 8. Se corrigieron.
- **Correspondencia con código**. 1. Acceso por sesión, 2. Identificación por un criterio, 3. Pedidos de lectura, 4. Turno local y externo, 5. Eventos de cierre, 6. Recuperación SSE, 7. Catálogo FAQ, 8. Políticas, 9. Memoria y caducidad, 10. Abstención con excepciones, 11. Escalamiento, 12. Variables CSS de la guía. Fallaban 4, 5, 6, 9, 10, 12. Se corrigieron.
- **Consistencia transversal**. 1. Estado de chat, 2. Estado de catálogos, 3. RF-40 opcional, 4. Resultados de 7A como históricos, 5. 7D y cierre final, 6. Recuento de RF-41, 7. Plan Atlas e índices, 8. Plan Cloud SQL y puertos, 9. Límite de la figura SQL, 10. Eventos BSON, 11. Versión de matriz y Word. Fallaban 1, 2, 5, 7, 8, 9, 10. Se corrigieron.
- **Cobertura documental**. 1. Secuencia de arranque, 2. Aislamiento de pruebas de humo, 3. Diagnóstico de fallos, 4. Retorno tras escrituras en nube, 5. Borrado de cliente, 6. Límites del entorno local, 7. Prueba automatizada de interfaz, 8. Separación de maquetas, 9. Separación de pilotos. Fallaban 1, 2, 4, 7, 8. Se corrigieron.
- **Diagramas**. Para cada G1 a G8, en orden, sintaxis, renderizado, lectura visual y fidelidad como pieza aislada. Fallaban 4, 12, 16. Se mantienen 4, 12 y 16 al valorar las figuras sin leyenda complementaria.
- **Trazabilidad y decisiones**. RF-01 a RF-68 por número y cuatro motivos de decisión D1 a D4. En cada RF se exige estado coincidente, ruta de implementación y prueba aplicables o una excepción identificada. Fallaban 42, 47, 48. Se corrigieron.
- **Calidad editorial**. 1. Enlaces a archivos con destino, 2. Anclas de lectura válidas, 3. Vallas Markdown emparejadas, 4. Nombre vigente de Fuentes, 5. Excepción de recarga visible, 6. Corte temporal de estados, 7. Jerarquía de títulos legible. Fallaban 2, 4, 5, 6. Se corrigieron.
- **Mantenibilidad**. 1. Origen de las figuras identificable, 2. Versión de referencia identificada, 3. Registro de cambios, 4. Regla de mantenimiento de la matriz, 5. Rutas de evidencia directa en cierres, 6. Resumen único de contratos, 7. Límites del proceso manual. Fallaban 5, 6. Se corrigieron.

## 7. Hallazgos por severidad

| Severidad | Iniciales | Corregidos | Abiertos |
|---|---:|---:|---:|
| CRITICAL | 0 | 0 | 0 |
| HIGH | 5 | 5 | 0 |
| MEDIUM | 9 | 9 | 0 |
| LOW | 2 | 2 | 0 |

El [registro de hallazgos](DOCUMENTATION_FINDINGS.md) reúne las discrepancias por causa. Las limitaciones de una imagen sin sus notas están ligadas a H-005, H-006 y H-007. Se corrige su interpretación en las guías sin sustituir la imagen histórica por un modelo físico nuevo.

## 8. Concordancia arquitectónica

El navegador consume HTML de Thymeleaf con formularios, JSON y SSE. Spring Security protege la sesión. Spring AI coordina el turno cuando hace falta el modelo. El servidor puede producir respuestas locales. MongoDB conserva conocimiento, sesiones, eventos, memoria y operadores. PostgreSQL aporta consultas parametrizadas y vistas de lectura. El servidor de embeddings local y el proveedor de lenguaje son dependencias distintas. La aplicación local sigue usando un servicio externo para ciertas respuestas.

La [arquitectura](../../wellmart-roc-architecture.html) representa el recorrido con búsqueda y modelo. Las tarjetas actualizadas explican las excepciones. La conexión y cancelación se distinguen de la generación de una respuesta. Los perfiles futuros, la generación automática de vectores y el proxy de Cloud SQL pertenecen a los planes.

## 9. Correspondencia con el código

Los [contratos](../../contratos-aplicacion.md) separan los formularios, el inicio de una ejecución, su canal de eventos y la recuperación del resultado. Se compararon el umbral, la recuperación de memoria y el saludo con `CopilotoService`. El saludo depende del proveedor, aunque el catálogo siga disponible. El estado de un servicio caído se distingue de una búsqueda sin resultados. La configuración del cliente y el control de la consulta los fija el servidor. Para los caminos inversos véase la [tabla por RF](DOCUMENTATION_TRACEABILITY.md).

## 10. Evaluación de diagramas

Las columnas de fidelidad valoran la pieza aislada, además de indicar dónde se recupera el contexto. La validación de sintaxis del JSON, la carga en Chromium, la inspección visual y el contraste semántico son operaciones diferentes.

| Fuente y propósito | Sintaxis | Renderizado | Inspección visual | Fidelidad al sistema | Evidencia y límites |
|---|---|---|---|---|---|
| G1 [Arquitectura](../../wellmart-roc-architecture.html) | JSON válido | Archify y Chromium | Recorrido y tarjetas legibles | Parcial sin tarjetas | 17 componentes y 22 conexiones. La lámina no explica por sí sola la vía local ni SSE. H-005 |
| G2 [Corpus](../../../data-models/mongodb-model/modelo-documental.html) | JSON válido | Chromium | Campos y referencia visibles | Conforme al alcance lógico | FAQ y política, enlace documental. Validadores en 01 |
| G3 [Memoria](../../../data-models/mongodb-model/modelo-memoria.html) | JSON válido | Archify y Chromium | Cuatro entidades y notas legibles | Parcial sin tarjetas | Campos seleccionados. `ui_turn` y `memory_proposal` se explican aparte. H-006 |
| G4 [Pedidos](../../../data-models/postgresql-model/modelo-relacional.html) | JSON válido | Chromium | Diagrama completo mediante desplazamiento | Parcial sin leyenda | 11 tablas y 14 relaciones en la imagen. La nota identifica la tabla auxiliar y la FK de envío. H-007 |
| G5 [Plan 7A](../pruebas-7a/PLAN.md) | Mermaid válido | SVG local | Bifurcaciones visibles | Conforme al plan histórico | P, A/B/C y S. Usar el índice para conocer el cierre |
| G6 [Secuencia 7C y 7D](../../informe-7cd.md) | Mermaid válido | SVG local | Dos ramas legibles | Conforme al ensayo | Integración antes de pruebas finales |
| G7 [Cierre RF-41](../../cierre-rf41.md) | Mermaid válido | SVG local | Convergencia visible | Conforme a la corrida | Revisión de referencias y respuestas originales |
| G8 [Destino propuesto](https://github.com/bigfito/wellmart-roc/blob/f896349e4a17e320ed564e243ff7a76a509be9bc/migration/MIGRATION-TO-CLOUDSQL.md) | Mermaid válido | SVG local | Diferenciación local y futura | Conforme al plan | Proxy en 5433 y MongoDB local. Cloud Run queda fuera de la ola |

## 11. Trazabilidad de requisitos

Las 68 filas coinciden en identificador y estado. Hay 63 cerrados, dos unidos y tres aprobados. RF-26 se incorporó a RF-31 y RF-50 a RF-55. RF-40 permanece opcional sin implementación prevista. Los otros dos aprobados son RF-64 y RF-68. Se añadieron pruebas o registros explícitos para RF-42, RF-47 y RF-48. Véase la [matriz completa](DOCUMENTATION_TRACEABILITY.md).

## 12. Evaluación de ADR

No se encontró una colección formal de decisiones arquitectónicas (ADR). Se consolidaron las siguientes razones ya documentadas en la [guía de operación](../../operacion-y-decisiones.md). Se evita atribuir al equipo motivos históricos sin evidencia.

| Decisión y estado | Contexto y problema | Alternativas | Motivo acreditado | Consecuencia y riesgo | Evidencia |
|---|---|---|---|---|---|
| D1 vigente | Pedidos y consistencia | Duplicar o consultar el origen | Evitar dos copias | Dependencia de PostgreSQL | README y 04-consultas-copiloto.sql |
| D2 vigente | Cuatro usos de vectores | Almacén genérico o consultas propias | Diferentes campos y filtros | Recalibración al migrar | application.yml y modelo de memoria |
| D3 vigente | Privacidad del cliente | Una proyección o vistas separadas | Limitar datos de herramientas | El texto libre requiere precaución | RF-28 y PrivacidadHerramientasTests |
| D4 aprobada | Atribuir cambios a cada motor | Traslados combinados o independientes | Comparación aislada y trabajo paralelo | Dos verificaciones y retornos | Fichas RF-64 y RF-68 |

## 13. Seguridad y operación

| Control o procedimiento | Documentado | Implementado | Comprobado | Riesgo residual |
|---|---|---|---|---|
| Sesión y CSRF | Contratos, acceso | SeguridadConfig | Clases de seguridad en V3 | No se probó una exposición pública |
| Aislamiento | Modelos y RF-44 | Filtros de titularidad y fechas | V3 y revisión de repositorios | El TTL no sustituye el filtro lógico |
| Datos de herramientas | RF-28 | Proyecciones y formateadores | V3 y SQL estático | El texto libre puede contener datos personales |
| Eliminación y diagnóstico | Guía operativa | Scripts de cliente y entorno | V7 y evidencia 7A | Confirmar destino y aislamiento antes de operar |
| Secretos y publicación | Guía y exclusiones | Variables fuera del índice | V10 | Una inspección del cambio no certifica todo el historial |


## 14. Brechas documentales

El [análisis de brechas](DOCUMENTATION_GAP_ANALYSIS.md) distingue las precauciones imprescindibles para operar de los ajustes de mantenimiento. Las brechas con mayor riesgo afectaban al destino de las escrituras y a la reproducibilidad del laboratorio. El alcance de la auditoría no incluye desplegar servicios, certificar producción ni probar una migración.

## 15. Correcciones aplicadas

La [bitácora](DOCUMENTATION_CHANGELOG.md) vincula cada cambio con el hallazgo, su fundamento y su comprobación. Además del Word, las fichas y las instrucciones, se regeneraron las tarjetas de dos diagramas desde sus JSON. No cambiaron los nodos ni las coordenadas. La única extensión a la interfaz, autorizada expresamente, fueron tres declaraciones de estilo.

## 16. Resultados de validación

| ID | Comando o procedimiento | Entorno y revisión | Método | Resultado y evidencia | Límites |
|---|---|---|---|---|---|
| V1 | Recorrido, enlaces y referencias | Árbol inicial y final | Escaneo por rutas, anclas y relaciones DOCX | 925 referencias relativas iniciales y 1 453 al cierre, incluidas repeticiones y anexos. Se sustituyó una referencia de línea por una de sección. Cierre sin vínculos locales rotos en la población analizada. 16 referencias públicas de GitHub y proveedores respondieron a HEAD | Sin evaluar imágenes de insignias, correo o enlaces dinámicos. Un HTTP 200 no certifica versiones o precios |
| V2 | Comparación de DOCX, XML y matriz | Versiones 0.52 y 0.53 | Extracción de tablas, renderizado y diferencias visuales | 68/68 estados, 85 páginas por versión, 12 con cambios revisados y 73 idénticas a la escala comparada. Siete enlaces externos al paquete resuelven en el proyecto | Las 12 imágenes incrustadas siguen siendo referencias del diseño |
| V3 | `mvnw.cmd -o test` | Copia aislada sin archivo de entorno. Base y cambios CSS | Ejecución local | 1 037/1 037 en 86 clases en cada pasada, sin fallos ni omisiones, salida 0 | Sin perfil de integración o evaluación externa |
| V4 | `node --test src/test/js/chat.test.js src/test/js/actividad-agente.test.js` y Chromium 159 | Antes y después, recursos locales | Ejecución y estilos computados | 42/42, salida 0. Cinco selectores por cuatro anchos, 320, 390, 768 y 1440 px. Error #832A23, peso 400 y superficies blancas. Se preservó el fondo específico de la propuesta. 22 hojas sin variables de marca huérfanas | Fragmentos con estructura de plantilla, sin sesión real |
| V5 | `python -B knowledge-base/verificar_corpus.py` | Corpus de trabajo sin cambios | PDFBox local y cotejo independiente | Salida 0, 55 políticas y cinco PDF de FAQ con 87 preguntas. Las 102 páginas concuerdan con los 60 TXT tras normalizar espacios y Unicode. 161 referencias de política y sección comprobadas | No ejecuta el cargador ni prueba el índice |
| V6 | Archify, Chromium y Mermaid local | G1 a G8 | JSON, recibos, render e inspección | Cuatro pares fuente y HTML con huellas verificadas. G1 y G3 pasan validate, deliver, check y browser-check. Cuatro bloques Mermaid analizados y renderizados | La imagen exportada no incluye tarjetas de detalle |
| V7 | Scripts, ejemplos y esquemas | Base y revisión | Inspección estática y análisis de sintaxis | Recuento de tablas, vistas, índices, eventos y permisos. Comprobación de bloques PowerShell seleccionados. En RF-47 solo cambió el comentario inicial | Sin arrancar Compose, cargar datos, aplicar SQL o ejecutar Terraform |
| V8 | Inventario MVC, Spring Security y SSE | Código local y guía de contratos | Comparación de métodos, rutas y ejemplo de evento | 30/30 rutas y 2/2 envíos de seguridad. Se rastrearon 175 enlaces Java en la matriz de partida y se comprobó el ejemplo de evento | La coincidencia de rutas no equivale a repetir cada respuesta HTTP |
| V9 | Recuento de resultados y antecedentes | CSV final y cierres 7A a 7D | Lectura de evidencia histórica | 28 aciertos estrictos y dos matices, Q06 y Q22. 121 de 123 frases respaldadas y cero graves. [RF-41](../../cierre-rf41.md) documenta 30/30 consolidados y 131/131 integraciones con una exclusión histórica | Sin nuevas llamadas a Claude ni pruebas en bases compartidas |
| V10 | `git diff --cached --check`, lista permitida e inspección de contenido | Índice de entrega | Control previo a la publicación | Sin errores de espacios ni patrones de credenciales en los cambios. Excluidos datos, recibos, configuración del IDE y archivos de entorno | Solo se revisa el conjunto que se publica |

## 17. Limitaciones conocidas

No se repitió el arranque con bases reales, la eliminación de clientes, la prueba de humo que recrea bases, la integración con Docker, la evaluación de pago ni la conmutación a servicios en la nube. Se inspeccionaron rutas y configuración del repositorio, no la cuenta privada del operador. Las verificaciones de los proveedores no constituyen una garantía de precio, capacidad o compatibilidad futura. El alcance académico se conserva, incluidos los retiros registrados en 7A y 7D.

## 18. Riesgos restantes

El nombre configurable de una base de pruebas no impide por sí solo seleccionar un destino incorrecto. Debe existir una copia desechable realmente aislada. La repetición del corpus puede eliminar documentos ajenos. Las vistas estáticas pierden contexto si se distribuyen sin sus notas. Los tiempos, la reversión y los permisos efectivos de una migración solo pueden comprobarse en su propio piloto.

## 19. Acciones recomendadas

La secuencia y los criterios de cierre figuran en el [plan](DOCUMENTATION_REMEDIATION_PLAN.md). Al distribuir diagramas, entregar los HTML o las secciones completas del documento. Antes de volver a ejecutar RF-47, confirmar la base exclusiva y conservar prueba de que los datos de negocio permanecieron intactos. Para cada migración, registrar por separado versión de origen, presupuesto, destino, controles posteriores al cambio y restauración ensayada.

## 20. Veredicto de preparación documental

**READY WITH CONDITIONS**. La documentación puede entregarse para el laboratorio con las guías y los diagramas contextualizados. La repetición operativa requiere un destino desechable confirmado y la conservación de los datos de aplicación. Esta conclusión cierra la revisión documental. Las olas 8 y 9 siguen en pausa y cada una necesitará su propia validación.
