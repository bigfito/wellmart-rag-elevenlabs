# Wellmart ROC v1.3.0 · Registro de cambios

[Informe de auditoría](DOCUMENTATION_AUDIT_REPORT.md) · [Hallazgos](DOCUMENTATION_FINDINGS.md) · [Brechas](DOCUMENTATION_GAP_ANALYSIS.md) · [Plan de remediación](DOCUMENTATION_REMEDIATION_PLAN.md) · [Trazabilidad](DOCUMENTATION_TRACEABILITY.md) · [Registro de cambios](DOCUMENTATION_CHANGELOG.md)

El punto de partida es la etiqueta v1.2.0 (`59b392f`). Antes del corte de integración `4d1aea6` se actualizaron la evidencia de fallos del modelo, la referencia Q15, los diagramas, los motivos de arquitectura, el guion y las consultas de Compass. Los [seis informes históricos](../v1.2.0/DOCUMENTATION_AUDIT_REPORT.md) conservan su contenido.

| Paquete | Estado | Cambio | Destino | Prueba o límite |
|---|---|---|---|---|
| P01 | Aceptado | Zona horaria e instantes | [zona](../../../src/main/java/cloud/bigfito/rag/model/conversacion/FormateadorMarcaWellmart.java) · [config](../../../src/main/resources/application.yml) | E01 · RF-22 distingue fechas civiles y marcas de tiempo. |
| P02 | Aceptado | Matriz e inversa | [matriz](../../matriz-trazabilidad.md) | 68 fichas, 311 relaciones en cada dirección y 413 rutas. |
| P03 | Aceptado | Instalación aislada | [instalacion](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/guia-tecnica.md#atlas-m10-desde-cero) | E03 · lectura independiente y una instalación sin LLM. |
| P04 | Aceptado | Especificación | [word](../../wellmart-mongodb-rag-v1.docx) · [pdf](../../wellmart-mongodb-rag-v1.pdf) | E04 · 0.61, 90 páginas, 61 versiones documentales. |
| P05 | Aceptado | Regresión | [regresion](../../evidencia-cierre/regresion.md) | E05 y E05T · IT-401 corregida en el candidato, separada de C. |
| P06 | Aceptado | Integración continua | [ci](../../integracion-continua.md) | E06 · 6/6 en b5b01e7. Se retira el disparador temporal. |
| P07 | Aceptado | Borrado por cliente | [prueba](../../evidencia-cierre/rf33/README.md) · [borrado](../../rf-33-borrado.md) | E07 · operadores en USUARIO y acceso comercial por seis vistas. |
| P08 | Aceptado | Recuperación | [recuperacion](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/guia-tecnica.md#recuperación-por-perfil) | E08 · las tres modalidades se miden por separado. |
| P09 | Aceptado | Evaluación | [evaluacion](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/guia-tecnica.md#evaluación-vigente) | E09 · se separan generación, rejuicio y conversación. |
| P10 | Aceptado | Estudio en inglés | [caso](../../case-study.md) | Se distinguen plazo de entrega, evidencia e incertidumbre. |
| P11 | Aceptado | Portadas y guía | [portada](../../../README.es.md) · [guia](../../guia-tecnica.md) | Se indican los idiomas de destino y el alcance de la insignia. |
| P12 | Aceptado | Demostraciones | [navegacion](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/demos.md) · [demo](https://github.com/bigfito/wellmart-roc/blob/v1.3.0/docs/guia-textual-tecnica.md) | E12 · 117 s y 592 s, 0 pistas de audio, cuatro miniaturas y ocho capturas. |
| P13 | Preparado | Auditoría y preparación | [controles](../../auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md) | Cotejo local. Requiere dictamen y permisos externos. |

## Decisiones editoriales

Se conservan la guía de borrado saneada y los dos agregados de Community. Se corrige la ubicación de los operadores en la fila de exclusiones. Se distinguen nueve menciones técnicas de MongoDB de las seis rutas de RF-38. El caso nombra a los clientes ficticios en inglés. Los filtros, el tamaño de la siembra y la unidad de entrada del validador se cotejaron con los ensayos. T39 muestra tres bordes continuos. La guía reserva el borde discontinuo para una sustitución sin evidencia en vivo. Las guías textuales acompañan a los vídeos, distribuidos por separado.

Las correcciones de privacidad para las copias de distribución no cambian estados, denominadores ni decisiones. El informe de regresión remite al apartado histórico de la guía. Las revisiones remotas y la visibilidad pública se verifican por separado.
