# Wellmart ROC v1.3.0 · Informe de auditoría

[Informe de auditoría](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de remediación](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

**Resultado de preparación local del 18 de diciembre de 2026** · 48/48 destinos documentados y 0 incidencias de alcance documental abiertas. Las doce entregas anteriores están aceptadas. P13 documenta el corte candidato y queda para revisión independiente. La publicación, la CI del SHA definitivo y la lectura anónima de destinos públicos requieren comprobantes posteriores.

El lector puede seguir la devolución de un pedido en el [caso](../../../case-study.md), contrastar la [fuente](../../../../knowledge-base/fuentes/policies/pol-devo-001.txt) y comprobar los límites del acceso en la [demostración](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/demos.md). El plazo de 30 días naturales se cuenta desde la entrega. El pedido comercial permanece fuera de la memoria conversacional.

## Controles del corte

| ID | Estado | Responsable y destino | Comprobación | Reabrir si… |
|---|---|---|---|---|
| V1 | Cerrado | P06 · [ci](../../../integracion-continua.md) | Se recorrieron destinos relativos, imágenes, anclas y referencias a blobs. La validación de referencias fijas usa historia local. La apertura anónima corresponde a la publicación. | Un destino deja de existir o se confunde sintaxis HTTPS con disponibilidad. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L147) |
| V2 | Cerrado | P13 · [matriz](../../../matriz-trazabilidad.md) | Se resolvieron las 413 rutas del inventario, incluidas dos carpetas de fuentes. Se clasificaron las citas de rutas de trabajo por separado. | Una ruta de código carece de destino o excepción explicada. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L148) |
| V3 | Cerrado | P13 · [pasajes](../../../auditoria-copiloto-final.md) | Los 17 pasajes relativos de portada técnica y auditoría se cotejaron con código o corpus. El bloque de conversión de registros se desplazó seis líneas. | Un rango sale del archivo o cambia el contenido de destino. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L149) |
| V4 | Cerrado | P11 · [caso](../../../case-study.md) · [portada](../../../../README.es.md) | Se cruzaron dictámenes independientes de paquetes. Las lecturas de portada eran automatizadas. La revisión independiente del candidato sigue siendo una compuerta distinta. | Se declara una lectura humana cronometrada o una aprobación final inexistente. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L150) |
| V5 | Cerrado | P13 · [word](../../../wellmart-mongodb-rag-v1.docx) · [matriz](../../../matriz-trazabilidad.md) | Se cotejaron estados, versión, corpus, resultados y erratas con las entregas aceptadas y sus huellas. | Difiere un estado o el denominador entre idiomas. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L151) |
| V6 | Cerrado | P05 · [regresion](../../evidencia-cierre/regresion.md) | En la copia limpia se compilaron las pruebas y pasaron 1 177 en 98 clases Java, con cero fallos, errores u omisiones. También pasaron 11 pruebas de corpus. | Se extrapola a Failsafe o a un servicio real. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L152) |
| V7 | Cerrado | P13 · [config](../../../../src/main/resources/application.yml) | La plantilla versionada conserva 33 nombres de variable y el mismo contenido que la revisión base. | Se añaden valores privados o faltan claves. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L153) |
| V8 | Cerrado | P13 · [controles](DOCUMENTATION_AUDIT_REPORT.md) | Se exigió una fila única con fuente, destino y criterio de reapertura por cada ID. 18 + 10 + 12 + 8 = 48/48. Los ensayos negativos deben rechazarse. | Falta un ID, se duplica, se altera una evidencia o queda una incidencia local sin resolver. [Origen](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#L154) |

## Resultados reproducibles

**E03 y E07.** La instalación aislada sin llamadas al modelo recorrió 32 pasos, 7 permisos y 50 reglas SQL. La prueba de eliminación usó dos clientes ficticios. Una verificación de índice inconclusa deja una comprobación por realizar, incluso con el cerrojo libre. La siguiente operación es verificar. La demo muestra los agregados del ensayo.

**E08.** El [banco](../../../../src/test/resources/evaluacion/preguntas.json) tiene SHA-256 `c7b2a8542f97457536c59d131b858086e441c2f0014d7ad3cadf84b2478413b2`. Q15 admite la sección 1 de POL-DEVO-002. Sobre 87 FAQ y 227 secciones se contrastaron 19 preguntas, 22 grupos y 36 alternativas. Recall@3 exige encontrar cada grupo entre las tres primeras posiciones. El MRR promedia los recíprocos por grupo dentro de cada pregunta, asigna cero si falta un grupo y divide la suma entre 19.

| Perfil y modelo | Modalidad | Aciertos | Recall@3 | MRR | Fuera del corte |
|---|---|---|---|---|---|
| Community · voyage-4-nano | Textual | 14/19 | 0,7368 | 0,5132 | Q08, Q15, Q18, Q23, Q29 |
| Community | Semántica | 17/19 | 0,8947 | 0,7763 | Q05, Q06 |
| Community | Híbrida | 19/19 | 1,0000 | 0,8026 | Ninguna |
| Atlas · voyage-4 | Textual | 14/19 | 0,7368 | 0,5132 | Q08, Q15, Q18, Q23, Q29 |
| Atlas | Semántica | 17/19 | 0,8947 | 0,8333 | Q05, Q27 |
| Atlas | Híbrida | 18/19 | 0,9474 | 0,7368 | Q06 |

Atlas tenía 7/7 índices listos y consultables. Los filtros de [conocimiento](../../../../data-models/mongodb-model/01-colecciones-e-indices.js) son tres para FAQ y cinco para políticas. Los de [sesión](../../../../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) son `metadata.customer_id` y `expires_at`. Memoria usa `metadata.customer_id`, `metadata.kind` y `metadata.expires_at`. Cada perfil recibió 8 sesiones y 4 memorias sintéticas. Los 20 casos de umbrales dieron 21 capturas por perfil, 42/42 en total. La ventana local fue 19:31:17,7–19:31:25,1. Historial, memoria y búsqueda conservaron 0,69/0,66/0,66 en local y 0,70/0,68/0,667 en Atlas. El validador de agregados recibe directorios por perfil. Se excluyen los dobles.

**E09.** Las simulaciones precedieron a una única generación de respuestas. El juez se detuvo en Q02. Adolfo Orozco autorizó por excepción un único rejuicio de las mismas entradas con cero llamadas nuevas al copiloto. Se aprobaron 30/30, 0 omitidas, 0 incompletas, 29/30 estrictas y 9/9 críticas Q22–Q30. Hubo 0 citas no vigentes. De 129 frases, 128 estaban respaldadas y una de Q29 añadió un matiz leve. Q30 se abstuvo. El reintento de la serie histórica se excluye. Las 5/5 revisiones independientes de `muestrasJuez` pertenecen a Q01. Sus huellas constan en la trazabilidad.

La sesión separada de prueba 23a–23e superó 5/5 controles de cita, historial, preferencia, resumen y aislamiento. El gasto de modelo de las tres operaciones fue 4,151420 + 1,079908 + 0,826472 = **6,057800 USD**. El presente ensayo local consumió 0,00 USD.

## Límites de la revisión

Los registros de incidencias A05, B07 y S04 remiten a evidencias históricas de trabajo, incluida la señal de salud. El JAR de extracción, las entradas del juez y la bitácora de ejecución se generan fuera del inventario distribuido. Los enlaces de la demo local requieren la aplicación iniciada. La ejecución remota 49963038213 corresponde exclusivamente a `b5b01e7`. Las pruebas sobre la instantánea C y la revalidación de IT-401 conservan sus denominadores originales.
