# Hallazgos de Wellmart ROC v1.1.0

[Auditoría documental](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de corrección](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

Línea base `16b89d3` del 14 de diciembre de 2026. Las ubicaciones iniciales corresponden a esa revisión. Los enlaces V remiten a los [controles de cierre](DOCUMENTATION_AUDIT_REPORT.md#16-resultados-de-validación).

## H-001 · Arquitectura de ejecución

| Campo | Detalle |
|---|---|
| Categoría y severidad | Arquitectura de ejecución · HIGH |
| Documento, ubicación y versión | Word 0.58 §§3–4, README 49, docs/diagramas/wellmart-roc.architecture.json y derivados |
| Afirmación y discrepancia observada | La demostración y el diagrama situaban toda la persistencia en el laboratorio. |
| Evidencia reproducible y fuentes en conflicto | application.yml 4–8, application-atlas.yml 2–19 y registro 8H de las seis colecciones |
| Impacto y carácter bloqueante | Riesgo de apuntar la demostración a una copia local. Exigía corrección antes de publicar. |
| Recomendación y criterio de cierre | Distinguir el M10 predeterminado del laboratorio y conservar PostgreSQL, el cálculo local y los límites de acceso. Nueva fuente, HTML y PNG de arquitectura, Word 0.59 y README con ambos perfiles. |
| Estado y confianza justificada | FIXED. Confianza alta por contraste directo con el repositorio y los controles V2 V3 V6. |
| Requisito, brecha, acción y cambio asociados | RF-27 RF-64 · B-001 · A-001 · C-001 |

## H-002 · Representación del conocimiento

| Campo | Detalle |
|---|---|
| Categoría y severidad | Representación del conocimiento · HIGH |
| Documento, ubicación y versión | Word §§5 y 7, RF-05/06/30/34. MODELO-DATOS-MONGODB.md 3–83 y 275–329, MODELO-MEMORIA-MONGODB.md 334 y modelo-documental.erd.json 38,130,265 |
| Afirmación y discrepancia observada | Se generalizaba el vector manual a todas las FAQ y políticas y un solo modelo a toda la base. |
| Evidencia reproducible y fuentes en conflicto | 01-colecciones-e-indices.js 63,110,159–160 y MongoConocimientoBusquedaRepository.etapaAutoEmbed y etapaVectorial |
| Impacto y carácter bloqueante | Riesgo de construir un índice incompatible con el texto enviado por el servidor. Exigía corrección antes de publicar. |
| Recomendación y criterio de cierre | Separar el cálculo por índice y documentar las rutas de ambos perfiles. Las tablas, el ERD y Word distinguen content con autoEmbed de los vectores manuales. Se mantienen los de títulos y memorias. |
| Estado y confianza justificada | FIXED. Confianza alta por contraste directo con el repositorio y los controles V2 V3 V4 V6. |
| Requisito, brecha, acción y cambio asociados | RF-04 RF-05 RF-06 RF-23 RF-30 RF-34 RF-64 · B-002 · A-002 · C-002 |

## H-003 · Arranque, permisos y diagnóstico

| Campo | Detalle |
|---|---|
| Categoría y severidad | Arranque, permisos y diagnóstico · HIGH |
| Documento, ubicación y versión | README 937–1000, docs/operacion-y-decisiones.md 1–29, MODELO-OPERADORES-MONGODB.md 65 y MIGRATION-TO-ATLAS.md §3.5 |
| Afirmación y discrepancia observada | Faltaba un recorrido inequívoco para IntelliJ y el alta. El plan conservaba propiedades propuestas como si fueran activas. |
| Evidencia reproducible y fuentes en conflicto | application-local.yml, application-atlas.yml, ValidacionAtlas, ValidacionLocal y scripts/iniciar-atlas.ps1 |
| Impacto y carácter bloqueante | Riesgo de iniciar servicios equivocados o confundir credenciales de alta y aplicación. Exigía corrección antes de publicar. |
| Recomendación y criterio de cierre | Especificar destino, variables, dependencias, límites de red y diagnóstico por perfil. Se documentaron ambas URI de alta, el arranque por perfil y el propósito de los tres servicios compartidos. |
| Estado y confianza justificada | FIXED. Confianza alta por contraste directo con el repositorio y los controles V3 V4 V7. |
| Requisito, brecha, acción y cambio asociados | RF-09 RF-27 RF-29 RF-38 RF-64 · B-003 · A-003 · C-003 |

## H-004 · Operaciones sobre datos

| Campo | Detalle |
|---|---|
| Categoría y severidad | Operaciones sobre datos · HIGH |
| Documento, ubicación y versión | README 280–288, 606–615 y 1208–1216. Guía de operación 1–29, knowledge-base/README.md 90–133 y modelo de conocimiento §Scripts |
| Afirmación y discrepancia observada | Las instrucciones de carga y verificación no separaban con suficiente claridad la base de aplicación, las pruebas y el destino de cada script. |
| Evidencia reproducible y fuentes en conflicto | scripts/verificar-entorno.ps1, scripts/eliminar-datos-cliente.ps1, mongosh_runner.py 61–92 y cargar_mongodb.js |
| Impacto y carácter bloqueante | Riesgo de ejecutar una recarga o borrado sobre el destino incorrecto. Exigía corrección antes de publicar. |
| Recomendación y criterio de cierre | Delimitar el laboratorio, exigir base desechable en el ejemplo y distinguir RF-33 de la verificación en Atlas. Se precisaron destinos, repetibilidad y restricciones de carga sin ejecutar operaciones de escritura. |
| Estado y confianza justificada | FIXED. Confianza alta por contraste directo con el repositorio y los controles V4 V7 V8. |
| Requisito, brecha, acción y cambio asociados | RF-06 RF-33 RF-47 RF-64 · B-004 · A-004 · C-004 |

## H-005 · Relevancia y tiempos

| Campo | Detalle |
|---|---|
| Categoría y severidad | Relevancia y tiempos · MEDIUM |
| Documento, ubicación y versión | README 709–731 y 879–882, docs/contratos-aplicacion.md 130–134, docs/guion-demo.md 7 y 186, RF-08 de Word |
| Afirmación y discrepancia observada | Las cifras de laboratorio parecían aplicables a ambos perfiles y faltaban excepciones de relevancia. |
| Evidencia reproducible y fuentes en conflicto | application.yml 38–41 y 86–89, application-atlas.yml 12–26 y CopilotoService.java 488–500 |
| Impacto y carácter bloqueante | Riesgo de interpretar un resultado o espera con los valores del otro motor. Alcance acotado. |
| Recomendación y criterio de cierre | Explicar umbrales, esperas, identificadores exactos y continuidad con herramientas. Se separaron los umbrales 0,667 y 0,66 y se distinguió el ensayo 7D de la evaluación 8H. |
| Estado y confianza justificada | FIXED. Confianza alta por contraste directo con el repositorio y los controles V3 V4 V8. |
| Requisito, brecha, acción y cambio asociados | RF-08 RF-23 RF-41 RF-49 RF-64 · B-005 · A-005 · C-005 |

## H-006 · Privacidad y cierre del chat

| Campo | Detalle |
|---|---|
| Categoría y severidad | Privacidad y cierre del chat · MEDIUM |
| Documento, ubicación y versión | README 105–106 y 534–536. Word §7, RF-04 frente a RF-53 |
| Afirmación y discrepancia observada | Se generalizaba la protección de datos de herramientas al texto libre. RF-04 todavía dirigía al botón Terminar conversación. |
| Evidencia reproducible y fuentes en conflicto | docs/contratos-aplicacion.md, home.html, ConversacionController y reglas de RF-28 y RF-53 |
| Impacto y carácter bloqueante | Riesgo de prometer una protección indebida o inducir al operador a buscar un control retirado. Alcance acotado. |
| Recomendación y criterio de cierre | Delimitar el texto libre y describir el cierre con aprobación del resumen. Se corrigió el alcance de privacidad y se alineó RF-04 con Desconectar agente y la decisión en el chat. |
| Estado y confianza justificada | FIXED. Confianza alta por contraste directo con el repositorio y los controles V2 V3 V4. |
| Requisito, brecha, acción y cambio asociados | RF-04 RF-28 RF-53 · B-006 · A-006 · C-006 |

## H-007 · Reproducción de la entrega

| Campo | Detalle |
|---|---|
| Categoría y severidad | Reproducción de la entrega · MEDIUM |
| Documento, ubicación y versión | README 1278–1305 y docs/matriz-trazabilidad.md, filas RF-09/27/33/34/41/64 |
| Afirmación y discrepancia observada | La guía general omitía cómo repetir las pruebas de migración. El vínculo entre las evidencias de 8H y los requisitos era parcial. |
| Evidencia reproducible y fuentes en conflicto | migration/8G-PREPARACION.md, migration/8H-VERIFICACION.md y pruebas de perfiles |
| Impacto y carácter bloqueante | Riesgo de confundir evidencia de 7D con regresión actual o dejar una suite fuera. Alcance acotado. |
| Recomendación y criterio de cierre | Registrar conjuntos, aislamiento, versión y enlaces a evidencias directas. La matriz y la guía distinguen la regresión de publicación, la referencia local y las mediciones previas a y después del corte. |
| Estado y confianza justificada | FIXED. Confianza alta por contraste directo con el repositorio y los controles V1 V2 V3 V4 V5 V8. |
| Requisito, brecha, acción y cambio asociados | RF-09 RF-27 RF-33 RF-34 RF-41 RF-48 RF-64 · B-007 · A-007 · C-007 |
