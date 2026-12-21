# Plan de corrección de Wellmart ROC v1.2.0

[Auditoría documental](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de corrección](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

Línea base `47e6052` del 15 de diciembre de 2026. Las acciones se ordenan por su efecto en la entrega. Las tres primeras son decisiones del responsable y condicionan otras. No se indican plazos porque no hay base para estimarlos.

| ID | Actividad | Hallazgo o brecha | Prioridad | Dependencias | Resultado esperado | Criterio de aceptación y método | Estado |
|---|---|---|---|---|---|---|---|
| A-100 | Aplicar las correcciones documentales seguras | H-101, H-104, H-105 y H-111 a H-116 | 1 | Ninguna | Documentación vigente coherente con la Subfase B | Controles V1, V3, V5 y V7 del informe | Completado |
| A-101 | Decidir el estado de RF-41 y RF-64 | H-102 | 1 | Decidir si un rechazo del proveedor admite un reintento en la misma corrida | Estado respaldado en la matriz y el README | Corrida completa aprobada, con al menos 27 aciertos y los nueve críticos, o aceptación registrada del balance | Pendiente de decisión |
| A-102 | Decidir el alcance de RF-33 en Atlas | H-103 y B-101 | 1 | Ninguna | Procedimiento para el M10 o exclusión declarada | Si se adapta: borrado probado en una base aislada y comprobación sobre `memory_autoembed_index` | Pendiente de decisión |
| A-103 | Registrar las decisiones sobre Spring AI y sobre Atlas | H-109 y B-105 | 1 | Motivo confirmado por el responsable | Dos entradas nuevas en el registro de decisiones | Cada una con contexto, alternativa, motivo, consecuencias y estado | Completado tras la entrega, el 15 dic 2026: D6 (C-115) y D7 (C-116) |
| A-104 | Registrar la regresión de v1.2.0 | H-106, B-104 y B-108 | 2 | Ninguna | Entrada versionada en el registro de la Subfase B | Commit, entorno, órdenes, exclusiones y totales; explicación del paso de 133 a 132 | Pendiente |
| A-105 | Regenerar el diagrama de memoria | H-107 | 2 | Autorización para modificar el diagrama | Fuente, HTML e imagen con las marcas de perfil | Las cuatro comprobaciones del diagrama conformes | Completado tras la entrega, el 15 dic 2026 (C-117) |
| A-106 | Actualizar el diagrama de arquitectura | H-108 | 3 | Autorización para modificar el diagrama | Región, revisión, anclajes y flecha corregidos | Las cuatro comprobaciones del diagrama conformes | Completado tras la entrega, el 15 dic 2026 (C-118) |
| A-107 | Publicar el documento base 0.61 | H-110 y H-118 | 2 | A-101 y A-103 | Historial con el cambio del banco y la restricción de RF-68 revisada | El documento, la matriz y el README citan la misma versión | Pendiente de decisión |
| A-108 | Repetir la medición de recuperación con el banco vigente | H-104 | 3 | Laboratorio local y acceso al M10 | Recall@3 y MRR actualizados en el README y en el informe | Valores medidos con el banco que incluye `POL-DEVO-002#1` | Pendiente |
| A-109 | Documentar la preparación del M10 y el alta de operadores en Atlas | B-102, B-103 y B-106 | 3 | A-102 | Un procedimiento operativo con sus órdenes | Una persona nueva prepara un M10 sin consultar el plan de migración | Pendiente |
| A-110 | Completar la matriz y atender las observaciones menores | H-117, H-118, B-107, B-109 y B-110 | 3 | Ninguna | Componentes y pruebas en sus filas; mensajes y comentarios al día | Revisión de las ubicaciones citadas en cada hallazgo | Pendiente |
| A-111 | Evitar la deriva de enlaces y de hechos repetidos | H-101 y H-114 | 3 | Ninguna | Enlaces a líneas fijados a una revisión y una fuente única para el hecho que cambia por perfil | Comprobación de enlaces repetible antes de cada publicación | Pendiente |
