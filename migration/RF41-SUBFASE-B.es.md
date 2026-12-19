# RF-41 con las memorias de la Subfase B en Atlas

[English](RF41-SUBFASE-B.md) · **Español (México)**

**15 de diciembre de 2026** · Código base [`59b392f`](https://github.com/bigfito/wellmart-roc/commit/59b392f7424ec10163607f5b6fafeb5b3a0955ba) y cambios del evaluador en esta revisión.

**Q20 y Q21 recuperaron y citaron las memorias esperadas. La ejecución de 30 preguntas quedó incompleta.** El [desglose por caso](rf41-subfase-b.csv) separa el intento inicial del único reintento. Los dos informes originales conservaron sus resultados.

| Ejecución | Aciertos | Críticos | Citas no vigentes |
|---|---:|---:|---:|
| Banco completo | 28/30 | 8/9 | 0 |
| Reintento dirigido de Q30 | 1/1 | 1/1 | 0 |
| Balance con el segundo intento de Q30 | 29/30 | 9/9 | 0 |

El [validador de RF-41](verificacion_posterior.py) exige una única ejecución completa y aprobada, con un mínimo de 27 aciertos y nueve críticos correctos. El balance combinado sirve para diagnosticar los casos. La aprobación formal queda pendiente.

- **Q15**. La respuesta citó el pedido y la política `POL-DEVO-002#1` para el plazo de 30 días en compras en línea. El juez respaldó las seis frases de la respuesta. El banco exigía además una cita de `POL-DEVO-001#2` o `FAQ-DEVO-001`. Se conservó el fallo de esta ejecución. La revisión posterior comprobó que la política específica tiene la misma autoridad que la general y fija por sí sola el plazo del caso. En la ejecución del 12 de diciembre el requisito se cumplió porque una frase secundaria citó la FAQ. Desde el 15 de diciembre de 2026 el [banco](../src/test/resources/evaluacion/preguntas.json) acepta también `POL-DEVO-002#1`, como explica la [revisión de referencias](../docs/revision-referencias-rf41.es.md). Ninguna de las tres fuentes detalla las exclusiones de artículos, que están en `POL-DEVO-001#4`.
- **Q30**. En la primera ejecución el modelo no produjo una respuesta evaluable. El evento `TURN_FAILED` del turno registró el motivo `refusal`, que el copiloto asigna cuando el proveedor termina la respuesta como rechazo. Ocurrió en la primera llamada al modelo, antes de usar herramientas, y el copiloto mostró el aviso de fallo sin exponer el pedido. En el reintento, `detalle_pedido` devolvió `NO_ENCONTRADO` y el copiloto se abstuvo sin exponer el pedido de otro cliente. El rechazo es intermitente: Q30 pasó en [8E](8e-rf41.csv), en [8H](8h-rf41.csv) y en el reintento. El texto y la categoría del rechazo no se conservaron. Desde esta revisión el [evaluador](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java) anota en el informe el código del fallo, el motivo de fin y un extracto de la salida del modelo.
- **Q20 y Q21**. En la ejecución real, las memorias obtuvieron puntajes de **0,799528** y **0,785185**. Las cuatro frases obtuvieron respaldo. En la segunda simulación dirigida pasaron ambos casos y el resultado global indicó `incompleto` porque solo se evaluó un subconjunto. La corrección de esa etiqueta se verificó después de la ejecución real y solo afecta al modo simulado.

El juez respaldó 124 de 126 frases en la ejecución inicial. Registró dos hallazgos leves y ninguno grave. En Q19 faltaron dos formas alternativas de consultar un envío. En Q22 un registro obligatorio se presentó como opcional. Se conservaron 26 aciertos estrictos en la primera ejecución.

## Qué se comprobó

En [8H](8H-VERIFICACION.es.md#rf-41-después-del-corte) Atlas atendió las búsquedas de documentos y la réplica local recibió los turnos de prueba. En esta repetición Atlas también almacenó las conversaciones y vectorizó las memorias con `voyage-4`. Se mantuvo el [perfil de la aplicación](../src/main/resources/application-atlas.yml).

- Se prepararon 87 FAQ y 227 secciones de políticas a partir del corpus del proyecto. Se verificaron siete índices de búsqueda en el M10 existente.
- El proceso se ejecutó sin el archivo de configuración de la aplicación. La cuenta temporal solo tenía `readWrite` y `dbAdmin` en `wellmart_rf41`. PostgreSQL atendió las consultas a pedidos con el rol de lectura del copiloto.
- El [evaluador](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionSpringConfig.java) comprueba la cuenta, el host, el uso de TLS y la base efectiva antes de iniciar los turnos. La [preparación de la memoria](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java) mantiene los identificadores del banco y, en Atlas, guarda el texto sin generar un vector local.
- La simulación dirigida y la ejecución real comprobaron la recuperación de la preferencia de devolución de Q20 y el resumen de seguimiento de Q21. El servicio local de vectores no intervino en estas pruebas.

El mínimo de **0,68** corresponde a la memoria del cliente. El [umbral del historial](../docs/operacion-y-decisiones.es.md#seguimiento-del-umbral-del-historial-en-atlas) sigue en **0,70** y aún debe validarse con datos de uso real.

## Recuperación de documentos

De las 30 preguntas del [banco](../src/test/resources/evaluacion/preguntas.json), 19 tienen una fuente documental de referencia. Recall@3 mide si aparece entre las primeras tres posiciones. MRR es el promedio, por pregunta y grupo de fuentes, de `1 / mejor_posición_del_grupo`; un grupo ausente pone la pregunta a cero.

| Modalidad | Aciertos en las tres primeras posiciones | MRR | Casos fuera de las tres primeras posiciones |
|---|---:|---:|---|
| Texto | 14/19 | 0,5132 | Q08, Q15, Q18, Q23 y Q29 |
| Semántica | 17/19 | 0,7982 | Q05 y Q27 |
| Híbrida | 18/19 | 0,7368 | Q06 |

Las tres modalidades repitieron los valores de 8H. Se midieron antes de ampliar las fuentes de Q15; con el banco vigente pueden cambiar. La búsqueda híbrida cubrió más preguntas entre las tres primeras posiciones y la búsqueda semántica obtuvo el mejor MRR.

## Revisión y consumo

Se cotejaron los cinco dictámenes de la muestra con sus evidencias. En Q11 la fecha estimada y en Q17 y Q29 los estados coincidieron con `detalle_pedido`. Para Q07 y Q22 se verificaron los límites de consulta sin cliente identificado y de modificación de pagos en el [apartado 5 de la identidad del agente](../src/main/resources/prompts/identidad-agente.md). Las cinco revisiones pasaron la validación. Los informes detallados y las entradas del juez quedan fuera del repositorio.

| Contador independiente de Claude Opus 5.5 | Solicitudes | Tokens de entrada | Tokens de salida | USD estimados |
|---|---:|---:|---:|---:|
| Banco completo | 68 | 806 037 | 47 428 | 4,172708 |
| Reintento de Q30 | 2 | 29 933 | 303 | 0,125792 |
| Total | 70 | 835 970 | 47 731 | 4,298500 |

El contador incluyó las llamadas auxiliares, de herramientas y del juez. Se respetaron los límites de 100 solicitudes y 6,50 USD estimados con las [tarifas del proyecto](../src/test/resources/evaluacion/configuracion.json). Los importes del CSV proceden del medidor interno y se traslapan con los del contador independiente.

La referencia de escala es el corpus de 314 documentos.

Al terminar, las colecciones de sesiones, eventos y memoria estaban vacías. Se retiraron la base `wellmart_rf41`, sus índices y su usuario temporal. Se verificó la ausencia de ambos recursos en Atlas. La base operativa `wellmart` conservó sus seis colecciones.
