# Auditoría documental de Wellmart ROC v1.2.0

[Auditoría documental](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de corrección](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

## 1. Resumen ejecutivo

El 15 de diciembre de 2026 se revisó la documentación de Wellmart ROC posterior a **v1.2.0**. Una persona nueva puede arrancar, comprobar y detener el sistema en los dos perfiles con el [README](../../../../README.md). Los contratos, los modelos de datos y las cifras publicadas coinciden con el código y con los archivos de evidencia.

La revisión registró 18 hallazgos, ninguno crítico. El principal era que siete documentos describían como vigente el estado anterior a la Subfase B de RF-64. Se corrigieron nueve hallazgos con 45 ediciones en 13 archivos. Quedan nueve pendientes, y seis de ellos requieren una decisión del responsable. La confianza es alta en lo contrastado por lectura y media en lo que solo una ejecución confirmaría.

**Veredicto: READY WITH CONDITIONS.** Las condiciones están en el [apartado 20](#20-veredicto-de-preparación-documental).

## 2. Alcance

Entrega académica para operadores, desarrolladores y responsables de la demostración. Se revisaron el arranque y la operación, los modelos de datos y la memoria, los requisitos RF-01 a RF-68, los contratos, la arquitectura, las decisiones, la evaluación RF-41 y las evidencias de pruebas.

Quedaron fuera el corpus sintético, las maquetas de interfaz, el material de marca y las dos auditorías anteriores, que no cuentan como evidencia. Los informes de corridas pasadas se revisaron por vigencia y no se reescribieron. No se ejecutaron las pruebas de integración ni la evaluación con Claude, y no se consultó Atlas.

## 3. Línea base del repositorio

Rama `main` en [`47e6052`](https://github.com/bigfito/wellmart-roc/commit/47e60526faad656153454e0dc4da577444a4cf5c), sincronizada con el remoto y sin cambios locales. Son cuatro commits posteriores a la etiqueta `v1.2.0` (`59b392f`), todos de RF-41. Desde `v1.1.0` hay 33 commits, con 37 archivos de código y 15 de documentación modificados.

El inventario de `git ls-files` registró 942 archivos: 334 Java, 71 Markdown, 42 JavaScript, 30 Python, 7 SQL y 5 PowerShell. Las correcciones de esta auditoría están en la rama local `auditoria-documental-v1.2.0`.

## 4. Metodología

Cada afirmación relevante se contrastó con una fuente independiente: scripts, configuración, clases Java, pruebas o archivos CSV. Los recuentos de pruebas se obtuvieron por inspección estática. Los cuatro revisores entregaron 100 comprobaciones atómicas con resultado binario. El responsable principal comprobó todos los enlaces del repositorio y validó contra los archivos cada hallazgo antes de aceptarlo.

### Audit Execution Governance

Auditoría con subagentes. El responsable autorizó un máximo de cuatro y participaron cuatro revisores distintos, todos de solo lectura. El responsable principal fijó la línea base, validó los hallazgos, aplicó todas las correcciones, verificó el resultado, calculó la puntuación y decidió el veredicto.

| Momento | Decisión o cambio de autorización | Máximo vigente | Asignación, responsable y alcance | Estado o cancelación | Evidencia recibida |
|---|---|---:|---|---|---|
| Análisis preliminar | Propuesta de cuatro revisores, pendiente de autorización | 0 | Responsable principal: inventario y reparto | Completo | Inventario y línea base |
| Autorización | El responsable autorizó cuatro subagentes | 4 | Sin cambios posteriores | Vigente hasta el cierre | Respuesta expresa |
| En paralelo | Mismo alcance | 4 | R1: arranque, configuración, operación y seguridad operativa | Completo | 25 criterios y 12 observaciones |
| En paralelo | Mismo alcance | 4 | R2: modelos de datos, memoria y diagramas de datos | Completo | 25 criterios y 12 observaciones |
| En paralelo | Mismo alcance | 4 | R3: requisitos, contratos, arquitectura y decisiones | Completo | 25 criterios y 14 observaciones |
| En paralelo | Mismo alcance | 4 | R4: evaluación, pruebas, evidencias y base de conocimiento | Completo | 25 criterios y 12 observaciones |
| Integración | Sin ampliaciones | 4 | Responsable principal: enlaces, validación, correcciones, puntuación e informes | Cuatro participantes distintos | V1 a V8 |

## 5. Inventario documental

| ID y documento | Ruta y versión | Propósito | Estado | Relaciones | Problemas o límites |
|---|---|---|---|---|---|
| D01 Entrada y requisitos | [README](../../../../README.md), [documento base 0.60](../../../wellmart-mongodb-rag-v1.docx) y [matriz](../../../matriz-trazabilidad.md) | Instalación, operación y 68 requisitos | Corregido en parte | D02 a D06 | H-102, H-103, H-104, H-105, H-110, H-111, H-113 |
| D02 Contratos y decisiones | [Contratos](../../../contratos-aplicacion.md) y [operación](../../../operacion-y-decisiones.md) | Rutas, seguridad y decisiones D1 a D5 | Contratos conformes | Controladores y configuración | H-109 |
| D03 Diagramas | [Cuatro fuentes](../../../diagramas/) con sus imágenes en [`docs/img`](../../../img/) | Arquitectura y tres modelos de datos | Dos conformes y dos desfasados | D01 y D04 | H-107, H-108 |
| D04 Datos y memoria | [Conocimiento](../../../../data-models/mongodb-model/MODELO-DATOS-MONGODB.md), [memoria](../../../../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.md), [operadores](../../../../data-models/mongodb-model/MODELO-OPERADORES-MONGODB.md) y [pedidos](../../../../data-models/postgresql-model/MODELO-DATOS-POSTGRESQL.md) | Campos, validadores, índices y consultas | Corregido | Scripts de esquema y repositorios | H-101, H-112 |
| D05 Traslado a Atlas | [RF-64](../../../rf-64-mongodb-atlas.md), [plan](../../../../migration/MIGRATION-TO-ATLAS.md), [Subfase B](../../../../migration/SUBFASE-B-PLAN.md) y [guía 8G](../../../../migration/8G-CONFIGURACION.md) | Perfiles, vectores, permisos y reversión | Corregido | D01 y D04 | H-101, H-112 |
| D06 Evaluación y evidencias | [RF-41 tras la Subfase B](../../../../migration/RF41-SUBFASE-B.md), [preguntas](../../../preguntas-de-prueba.md), [referencias](../../../revision-referencias-rf41.md) y [cierres](../../../cierre-rf41.md) | Resultados por corrida | Corregido en parte | Banco y CSV | H-104, H-106, H-110, H-115 |
| D07 Base de conocimiento | [Guía](../../../../knowledge-base/README.md), [hechos](../../../../knowledge-base/hechos-wellmart.md) y [matriz de coherencia](../../../../knowledge-base/matriz-coherencia.md) | Corpus, reglas y hechos numéricos | Corregido | 55 políticas y 87 FAQ | H-101, H-116 |
| D08 Soporte | [Guion](https://github.com/bigfito/wellmart-roc/blob/v1.2.0/docs/guion-demo.md), [incidencias](../../../incidencias.md) y [auditoría del copiloto](../../../auditoria-copiloto-final.md) | Demostración y revisiones anteriores | Corregido | D01 | H-114 |

Se inventariaron 71 Markdown con unas 13 000 líneas, un DOCX, cuatro fuentes de diagramas y diez CSV de evidencia. Los 12 Markdown de las auditorías anteriores se excluyeron de la evaluación.

## 6. Evaluación global

La unidad es un criterio binario. La población de cada dimensión se fijó con los criterios de los revisores y los controles del responsable principal. Ningún criterio se contó en dos dimensiones.

| Dimensión | Peso | Criterios y evidencia | Aprobados / evaluados | Pendientes o excluidos | Nota y justificación |
|---|---:|---|---|---|---|
| Exactitud técnica | 20 | Arranque, variables, versiones, comandos, recuentos y aritmética de los CSV. Fallaban cuatro criterios. V4, V6 y V7 | 35/39 → 39/39 | 1 pendiente | 89,7 → 100. Falta confirmar las 132 pruebas de integración |
| Correspondencia con código | 20 | Colecciones, validadores, índices, consultas, retención, roles y 30 rutas. Fallaban cinco criterios de datos. V4 y V5 | 19/24 → 24/24 | 0 | 79,2 → 100 |
| Consistencia transversal | 15 | Vigencia de la Subfase B, versiones, estados y banco entre documentos. Fallaban 14 criterios | 7/21 → 18/21 | 0 | 33,3 → 85,7. Quedan el estado de RF-41 y RF-64, el documento base y RF-68 |
| Cobertura documental | 15 | 21 artefactos esenciales del recorrido de operación | 16/21 → 17/21 | 0 | 76,2 → 81,0. Faltan cuatro procedimientos o evidencias |
| Diagramas | 10 | Sintaxis, imagen, inspección y exactitud de cuatro diagramas | 14/16 → 14/16 | 0 | 87,5. Dos diagramas no reflejan la Subfase B |
| Trazabilidad y decisiones | 10 | Filas, enlaces, muestra de 16 requisitos y decisiones | 6/11 → 7/11 | 0 | 54,5 → 63,6. Faltan dos decisiones y dos controles de la matriz |
| Calidad editorial | 5 | Enlaces, anclas, rutas, ejemplos y vigencia. V1 a V3 | 4/8 → 7/8 | 0 | 50,0 → 87,5 |
| Mantenibilidad | 5 | Fuentes editables, sincronía y control de duplicados | 4/8 → 4/8 | 0 | 50,0. Sin cambios estructurales en esta edición |

La media ponderada pasó de **69,4 a 87,0**, en la banda «Very Good». La cifra es provisional: el [evaluador local](DOCUMENTATION_AUDIT_REPORT.md#16-resultados-de-validación) no emite una nota global definitiva mientras quede un criterio pendiente en exactitud. La nota mide los criterios definidos para esta edición.

## 7. Hallazgos por severidad

| Severidad | Registrados | Corregidos | Pendientes |
|---|---:|---:|---:|
| CRITICAL | 0 | 0 | 0 |
| HIGH | 1 | 1 | 0 |
| MEDIUM | 7 | 2 | 5 |
| LOW | 8 | 6 | 2 |
| INFO | 2 | 0 | 2 |

El [registro](DOCUMENTATION_FINDINGS.md) detalla cada uno. De los nueve pendientes, seis esperan una decisión, uno espera una verificación y dos son observaciones menores.

## 8. Concordancia arquitectónica

El orden del turno, los perfiles y el reparto entre Atlas, PostgreSQL y el modelo coinciden con el código. El servicio local de vectores no aparece en el camino del perfil `atlas`. El [diagrama de arquitectura](../../../img/arquitectura.png) tiene tres imprecisiones acotadas (H-108): una región que no envuelve todos los pasos de la aplicación, una revisión de referencia anterior a la Subfase B y una flecha que sugiere que la aplicación pide el vector de memoria.

La orquestación usa Spring AI. El reto pedía LangGraph y la documentación lo declara como no implementado. El motivo no figura en el registro de decisiones (H-109).

## 9. Correspondencia con el código

Las 30 rutas documentadas coinciden con las 30 del código, con sus parámetros, códigos de estado y reglas de seguridad. Los validadores, los índices, las consultas, la retención y los roles de los modelos de datos coinciden con los scripts de esquema y con los repositorios Java.

Antes de corregir, tres documentos atribuían al perfil `atlas` vectores locales de títulos y memorias (H-101). La configuración fija `wellmart.memoria.modo-vector: atlas-auto-embed` y los servicios no llaman al proveedor local en ese perfil.

## 10. Evaluación de diagramas

| Fuente y propósito | Sintaxis | Renderizado | Inspección visual | Fidelidad al sistema | Evidencia y límites |
|---|---|---|---|---|---|
| [Modelo documental](../../../diagramas/modelo-documental.erd.json) | Válida | La imagen corresponde | Legible | Conforme | R2. Usa las marcas «solo local» y «autoEmbed en Atlas» |
| [Modelo de memoria](../../../diagramas/modelo-memoria.erd.json) | Válida | La imagen corresponde | Legible | **No conforme** | H-107. Muestra `memory_embedding` obligatorio y sin perfil |
| [Modelo relacional](../../../diagramas/modelo-relacional.erd.json) | Válida | La imagen corresponde | Denso y legible | Conforme | R2. Columnas y claves frente a la DDL |
| [Arquitectura](../../../diagramas/wellmart-roc.architecture.json) | Válida | Imagen y HTML corresponden | Legible | **No conforme en parte** | H-108. El HTML se cotejó por texto y no se renderizó |

## 11. Trazabilidad de requisitos

La [matriz del proyecto](../../../matriz-trazabilidad.md) tiene una fila por requisito y sus 284 enlaces existen. La [muestra de 16 requisitos](DOCUMENTATION_TRACEABILITY.md) encontró implementación y prueba en todos los implementados. Quedan tres vínculos inciertos: el estado de RF-41 y RF-64 tras la Subfase B (H-102), cinco componentes sin fila y dos filas cuya columna de pruebas no cubre todo lo que afirma (H-117).

## 12. Evaluación de ADR

El proyecto registra sus decisiones en la [guía operativa](https://github.com/bigfito/wellmart-roc/blob/v1.2.0/docs/operacion-y-decisiones.md#decisiones-vigentes-y-alcance-de-los-diagramas) y en el [plan de la Subfase B](../../../../migration/SUBFASE-B-PLAN.md).

| Decisión y estado | Contexto y problema | Alternativas | Motivo acreditado | Consecuencias y riesgos | Evidencia o vacío |
|---|---|---|---|---|---|
| D1 · Pedidos en PostgreSQL · vigente | Documentado | Documentadas | Sí | Documentadas | README y guía operativa |
| D2 · Recuperación por perfil · vigente | Documentado | Documentadas | Sí | Documentadas | Guía operativa |
| Subfase B · `autoEmbed` y umbrales · vigente | Documentado | Documentadas | Sí, con medición | Documentadas | Decisiones D1 a D8 del plan y CSV |
| Spring AI en lugar de LangGraph · vigente | Solo en el guion oral | No registradas | **No** | No registradas | H-109 |
| Atlas como destino operativo · vigente | Constan las autorizaciones | No registradas | **No** | Parciales | H-109 |

## 13. Seguridad y operación

| Control o procedimiento | Documentado | Implementado | Comprobado | Riesgo residual |
|---|---|---|---|---|
| Acceso, bloqueos, sesión y CSRF | Sí | Sí | Por lectura y pruebas existentes | Bajo |
| Roles mínimos en MongoDB y PostgreSQL | Sí | Sí | Por lectura | Bajo |
| Validaciones de arranque del perfil `atlas` | Sí, ampliado en esta edición | Sí | Por lectura | Bajo |
| Secretos fuera del repositorio | Sí | Sí | Sin material sensible versionado en lo revisado | Bajo |
| Borrado de los datos de un cliente | Solo para el laboratorio | Solo para el laboratorio | En 8H por recuento | **Medio**. Sin procedimiento en Atlas (H-103) |
| Reversión al laboratorio | Sí, corregido | Sí | Por lectura | Bajo |

## 14. Brechas documentales

El [análisis de brechas](DOCUMENTATION_GAP_ANALYSIS.md) registra diez. Una es obligatoria para la entrega: el motivo de la desviación respecto al reto (B-105). Cuatro son recomendadas y cinco, opcionales.

## 15. Correcciones aplicadas

La [bitácora](DOCUMENTATION_CHANGELOG.md) registra 14 cambios en 13 archivos. Todos son documentales; el único archivo de configuración tocado es la plantilla de variables, y solo en un comentario. No se modificaron el código, el documento base ni los diagramas. Las propuestas sin aplicar están en el [plan](DOCUMENTATION_REMEDIATION_PLAN.md).

## 16. Resultados de validación

| ID | Comando o procedimiento saneado | Entorno y revisión | Método | Resultado y evidencia | Límites |
|---|---|---|---|---|---|
| V1 | Comprobación de enlaces y anclas de los 71 Markdown | Copia de trabajo, antes y después | Ejecución de un script local | 1 698 enlaces antes y 1 707 después, ninguno roto | No sigue enlaces externos |
| V2 | Rutas de archivo citadas como código | Copia de trabajo | Ejecución de un script local | 347 rutas; 13 sin archivo, todas artefactos de ejecución | Inspección de las 13 |
| V3 | Enlaces a líneas frente al commit que los introdujo | Copia de trabajo | Ejecución de un script local | 7 de 19 desplazados; corregidos y verificados | Solo dos documentos los usan |
| V4 | Revisión por cuatro revisores | `47e6052` | Inspección estática | 100 criterios: 77 conformes, 19 no conformes, 3 con resultado mixto y 1 pendiente | Sin ejecutar pruebas |
| V5 | Validación de cada hallazgo y de cada pasaje corregido | Copia de trabajo | Inspección estática | Hallazgos aceptados confirmados contra su fuente | — |
| V6 | `mvnw test` | Copia aislada con el contenido de `b725325` | Ejecución anterior a la auditoría | 1153/1153 en 96 clases | No se repitió tras las correcciones documentales |
| V7 | Claves de la plantilla de variables antes y después | Copia de trabajo | Ejecución de un script local | Las mismas 33 claves | — |
| V8 | Evaluador local de la guía de auditoría | Datos de criterios | Ejecución | Notas por dimensión; global no definitiva | Un criterio pendiente |

## 17. Limitaciones conocidas

- No se ejecutaron las pruebas de integración, las de Node ni las de Python. Sus totales se contrastaron por recuento estático.
- No se ejecutó la evaluación con Claude ni la medición de recuperación.
- No se consultó Atlas. El estado posterior a la fase B9 se toma del registro del proyecto.
- El documento base se leyó por muestreo de sus afirmaciones técnicas.
- El README se leyó completo entre los cuatro revisores, por secciones.

## 18. Riesgos restantes

- **Aprobación de RF-41 con la configuración vigente.** La corrida posterior a la Subfase B quedó en 28 de 30. Un rechazo del proveedor en Q30 puede repetirse.
- **Datos de clientes en Atlas sin procedimiento de borrado.** Los datos actuales son sintéticos.
- **Desviación del reto sin motivo registrado.** Es la pregunta más probable en la demostración.
- **Deriva futura.** El hecho de dónde se generan los vectores se repite en al menos nueve documentos sin fuente única.

No hay riesgos aceptados formalmente.

## 19. Acciones recomendadas

El [plan](DOCUMENTATION_REMEDIATION_PLAN.md) ordena once acciones. Las tres primeras son decisiones del responsable: el estado de RF-41 y RF-64, el borrado en Atlas y el registro de las dos decisiones sin motivo.

## 20. Veredicto de preparación documental

**READY WITH CONDITIONS.** Los criterios esenciales están demostrados: el arranque en los dos perfiles, los contratos, los modelos de datos y las cifras publicadas coinciden con sus fuentes, y no queda ningún hallazgo crítico ni alto abierto. La auditoría está completa en el alcance acordado, con las limitaciones del apartado 17.

| Condición | Acción | Responsable | Criterio de cierre |
|---|---|---|---|
| Estado de RF-41 y RF-64 | A-101 | Por confirmar | Corrida completa aprobada o aceptación registrada del balance |
| Borrado en Atlas | A-102 | Por confirmar | Procedimiento para el M10 o exclusión declarada |
| Motivo de la desviación del reto | A-103 | Por confirmar | Decisión registrada con contexto, alternativa y motivo |
| Evidencia de la regresión vigente | A-104 | Por confirmar | Entrada versionada con commit, entorno y totales |
| Diagramas de memoria y arquitectura | A-105 y A-106 | Por confirmar | Fuente, HTML e imagen regenerados |
| Documento base | A-107 | Por confirmar | Versión 0.61 con el cambio del banco |

**Seguimiento del 15 de diciembre de 2026.** Después de la entrega, el responsable confirmó el motivo de usar Spring AI en lugar de LangGraph y el de elegir MongoDB Atlas. Quedaron registrados como decisiones [D6](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/operacion-y-decisiones.md#d6--spring-ai-en-lugar-de-langgraph) (C-115) y [D7](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/operacion-y-decisiones.md#d7--mongodb-atlas-para-la-memoria-y-el-conocimiento) (C-116). Con ellas se cumple la condición A-103 y se cierra H-109. Con su autorización se corrigieron y regeneraron los diagramas de memoria (C-117) y de arquitectura (C-118), lo que cumple la condición de A-105 y A-106 y cierra H-107 y H-108. Los apartados anteriores describen el estado al cierre de la auditoría. La puntuación y el veredicto no se recalcularon.
