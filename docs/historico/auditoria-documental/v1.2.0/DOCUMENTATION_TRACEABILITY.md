# Trazabilidad de Wellmart ROC v1.2.0

[Auditoría documental](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de corrección](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

Línea base `47e6052` del 15 de diciembre de 2026 y documento base 0.60. La [matriz del proyecto](../../../matriz-trazabilidad.md) cubre los 68 requisitos, y sus 284 enlaces a archivos existen. Esta tabla recoge la muestra de 16 requisitos examinada a fondo, más RF-33 por su hallazgo, y la trazabilidad inversa.

«Existe» indica que el archivo de prueba está en el repositorio. Solo las pruebas unitarias tienen una ejecución registrada en esta edición: 1153 de 1153 en el control V6. Las demás no se ejecutaron.

| Requisito e ID | Diseño o ADR | Implementación y estado | Prueba y resultado | Documento y sección | Vínculos pendientes | Clasificación y hallazgo |
|---|---|---|---|---|---|---|
| RF-02 · Orquestación del turno | Documento base | Implementada; orden comprobado en `CopilotoService` | Existe | README, «El flujo de un turno» | Motivo de no usar LangGraph, ausente al cierre. Registrado después como [D6](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/operacion-y-decisiones.md#d6--spring-ai-en-lugar-de-langgraph) | Decisión registrada tras la entrega · H-109 · C-115 |
| RF-04 · Memoria del cliente | Documento base | Implementada | Existe | Contratos y modelo de memoria | `PropuestaMemoriaController` sin fila en la matriz | Falta de evidencia · H-117 |
| RF-08 · Umbral de relevancia | Documento base | Implementada | Existe | Contratos | Ninguno | Conforme |
| RF-09 · Acciones limitadas del agente | Documento base | Roles en SQL y JavaScript | `SeguridadRf09IT` existe; no ejecutada | Documento base y README | En Atlas, solo la evidencia de 8D | Conforme, con evidencia histórica |
| RF-29 y RF-36 · Acceso y sesión | Documento base | `SeguridadConfig` | Existen | Contratos | Ninguno | Conforme |
| RF-30 · Historial | Documento base | Implementada | Existe | README, «Historial» | `HistorialService` sin fila en la matriz | Falta de evidencia · H-117 |
| RF-33 · Borrado de datos del cliente | Documento base | Implementada para el laboratorio | Existe; en Atlas, solo recuento en 8H | README y guía operativa | Sin procedimiento para el M10 | Decisión pendiente · H-103 |
| RF-34 · Vectores | Documento base | `VoyageLocalEmbeddingsService` | Solo pruebas del camino local citadas | Matriz y modelos | Pruebas de Atlas sin citar | Falta de evidencia · H-117 |
| RF-41 · Evaluación | Documento base | Evaluador en el código de pruebas | Unitarias ejecutadas; corrida completa en 28 de 30 | Matriz, README e informe de la Subfase B | Aprobación formal pendiente; cambio del banco sin registrar en el documento base | Decisión pendiente · H-102 y H-110 |
| RF-42 · Guion de la demostración | Documento base | `guion-demo.md` | Ensayo manual de 7D | Informe de 7D | El guion vigente con Atlas no tiene ensayo registrado | No verificado · H-118 |
| RF-49 · Fallos de servicios | Documento base | Implementada | Existe | README, «Fallos de servicios» | Ninguno | Conforme |
| RF-63 · Actividad del agente | Documento base | Servidor y cliente | Existen | Ficha de RF-63 | Ninguno | Conforme |
| RF-64 · Traslado a Atlas | Documento base y plan de la Subfase B | Perfiles, validación e índices | Existen | Ficha de RF-64 | Cierre condicionado por RF-41 | Decisión pendiente · H-102 |
| RF-65 · Criterios horizontales | Documento base | Estilos | Las pruebas citadas no cubren la disposición | Ficha de RF-65 | Verificación manual sin marcar en la matriz | Falta de evidencia · H-117 |
| RF-66 · Fuentes de consulta | Documento base | Fragmento, controlador y cliente | Existen | Ficha de RF-66 | Ninguno | Conforme |
| RF-67 · Cliente identificado | Documento base | Fragmento, estilos y cliente | Existen | Ficha de RF-67 | Ninguno | Conforme |
| RF-68 · Migración opcional | Documento base, opcional | Sin implementación prevista | No aplica | Matriz | Restricción desfasada en el documento base | Decisión pendiente · H-118 |

## Funciones sin requisito identificable en la matriz

| Componente | Función | Dónde está documentado | Fila propuesta | Hallazgo |
|---|---|---|---|---|
| `PropuestaMemoriaController` | Decisión sobre una propuesta de memoria | Contratos, con RF-04 | RF-04 | H-117 |
| Rutas `/home/terminar*` | Compatibilidad con el cierre anterior | Contratos | RF-53 | H-117 |
| `HistorialService` | Búsqueda en el historial | README | RF-30 | H-117 |
| `ValidacionLocal` | Validación del perfil `local` | Guía 8G | RF-64 | H-117 |
| `OperadorVistaAdvice` | Datos del operador en las vistas | Sin documento propio | RF-53, por confirmar | H-117 |
