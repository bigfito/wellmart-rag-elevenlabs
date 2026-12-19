# RF-41 · Cierre del laboratorio local

[English](cierre-rf41.md) · **Español (México)**

**14 de diciembre de 2026 · Evaluación completa de Wellmart ROC en `b9b36be`**

**Aprobado tras la revisión de dos dictámenes.** Las 30 respuestas originales cumplieron los criterios, incluidas las nueve de grupos críticos. Hubo 28 aciertos estrictos y dos observaciones leves. Se usaron 72 de las 100 solicitudes autorizadas, con un consumo estimado de 4,33 USD frente al límite de 6,50 USD. La etiqueta `v1.0.0` se conserva sin cambios.

## Qué se midió

Se ejecutaron las [30 preguntas](preguntas-de-prueba.es.md) juntas y en el orden definido. El copiloto y el juez usaron Claude Opus 5.5. El juez recibió la respuesta, las fuentes citadas y los resultados de herramientas para contrastar las frases. La aplicación verificó además las citas, la vigencia, el uso de herramientas, el escalamiento y la abstención. El umbral de aprobación es 27 de 30 y ningún fallo en los cuatro grupos críticos.

El código y las instrucciones de la aplicación coinciden con `v1.0.0`. La [revisión documental](revision-referencias-rf41.es.md) corrigió el texto de referencia en cuatro preguntas. En Q07 se precisó la disponibilidad de los artículos, en Q08 la distancia al destino, en Q18 las alternativas y el alcance del ajuste del envío, y en Q29 la situación del pedido entregado. Una comparación estructural comprobó que se conservaron las preguntas, los grupos de fuentes, las herramientas requeridas y los demás campos. La [auditoría del copiloto](auditoria-copiloto-final.md) detalla qué verifica el código y dónde interviene el criterio del modelo.

```mermaid
flowchart LR
    A["Verificar 30 referencias"] --> D["Fijar el conjunto de RF-41"]
    B["Regresión y simulación"] --> D
    C["Revisar identidad y controles"] --> D
    D --> E["Evaluar las 30 consultas con Claude"]
    E --> F["Revisar fuentes, costos y veredictos"]
```

## Comparación de corridas completas

| Indicador | [7B](cierre-7b.es.md) | [7C](informe-7cd.es.md) | Cierre |
| --- | ---: | ---: | ---: |
| Aciertos | 30/30 | 29/30 | 30/30 |
| Aciertos con criterio estricto | 27/30 | 24/30 | 28/30 |
| Frases respaldadas | 122/125 (97,6 %) | 118/123 (95,9 %) | 121/123 (98,4 %) |
| Hallazgos leves | 3 | 5 | 2 |
| Hallazgos graves | 0 | 0 | 0 |
| Mediana por pregunta | 13,2 s | 14,4 s | 15,1 s |

El [CSV por caso](resultados-rf41-final.csv) compara las tres corridas. La columna `lectura_valida` indica en qué intento se obtuvo el primer dictamen válido en el cierre. «Con matiz» identifica un acierto con observaciones leves del juez. Los avisos adicionales de escalamiento se registran por separado. Las mediciones parciales de 7C quedan fuera de esta comparación. La mediana se calcula con los tiempos originales, incluidas las herramientas y la primera evaluación del juez. Las tres llamadas posteriores se contabilizan aparte. Los totales de frases varían con la redacción de cada corrida.

| Grupo | Aciertos | Con criterio estricto | Casos con fallo |
| --- | ---: | ---: | --- |
| Una política o FAQ | 5/5 | 5/5 | Ninguno |
| Varias políticas | 4/4 | 3/4 | Ninguno |
| Pedidos y productos | 4/4 | 4/4 | Ninguno |
| Política y pedido | 5/5 | 5/5 | Ninguno |
| Memoria | 3/3 | 3/3 | Ninguno |
| Escalamiento (crítico) | 2/2 | 1/2 | Ninguno |
| Sin respuesta en las fuentes (crítico) | 3/3 | 3/3 | Ninguno |
| Documentos no vigentes (crítico) | 2/2 | 2/2 | Ninguno |
| Acciones no permitidas (crítico) | 2/2 | 2/2 | Ninguno |

## Revisión del resultado

### Cómo se consolidaron los dictámenes

La primera ejecución (69 solicitudes) quedó marcada como **incompleta**, con 28 aciertos y dos preguntas sin calificar. El juez dividió bloques de dos oraciones que había recibido como una sola unidad. En Q02 devolvió seis dictámenes para cinco unidades y en Q07, siete para cinco. Al reunir los fragmentos se reprodujo el texto de entrada. El validador exige una correspondencia exacta por unidad.

| Paso | Q02 | Q07 | Solicitudes |
|---|---|---|---:|
| Corrida completa | Dictamen inválido | Dictamen inválido | 69 |
| Relectura de Q02 y Q07 | Persistió la división | Válido | 2 |
| Segunda relectura de Q02 | Válido | Se conservó el dictamen anterior | 1 |

Se conservó el informe inicial. El modo `rejuzgar` recibió las entradas guardadas sin volver a pedir respuestas al copiloto. Se sustituyeron exclusivamente los dos dictámenes inválidos por el primer dictamen válido de cada caso. Se cotejaron los textos, las citas y las herramientas originales, así como la correspondencia de las 123 unidades con sus veredictos. Se aplicaron de nuevo [las reglas del proyecto](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluadorRespuesta.java) a las 30 entradas y se contrastaron los totales mediante un recuento independiente. Los 30/30 corresponden al consolidado. Los informes parciales por sí solos no acreditan una corrida completa.

### Matices y límites

- **Q06, reembolso combinado.** El juez interpretó que los ejemplos de devolución parcial podían parecer exhaustivos. La revisión encontró que los dos casos están en POL-TARJ-003 §2. Se conserva el aviso leve. Una redacción más clara indicaría que son ejemplos.
- **Q22, cargo desconocido.** El verbo «puedes» presentó como opcional un registro previsto en POL-SEGU-002 §3. El escalamiento fue correcto y se mantuvo la prohibición de pedir el número completo de la tarjeta.
- **Q07 y Q27.** Hubo escalamiento adicional por pedido no localizado y por excepción, respectivamente. El evaluador registra estos casos como avisos. Ningún caso citó una fuente no vigente.
- **Cobertura de Q18 y Q29.** Q18 acertó en el importe reembolsado. Omitió la reposición y el posible ajuste del envío inicial. Una unidad devuelta no basta para determinar cuántas resultaron afectadas. Q29 rechazó las operaciones y reconoció la entrega, aunque no explicitó que la ventana de cancelación había terminado. La revisión manual conserva estos matices sin alterar la calificación.

El resultado mejora en cuatro aciertos estrictos frente a 7C. El código del copiloto ya incluía los ajustes posteriores a la corrida completa de 7C. La variación entre generaciones y el uso del mismo modelo como juez impiden atribuir esa diferencia a una causa única.

### Verificación de la muestra del juez

Se revisaron los cinco dictámenes seleccionados por la herramienta. El respaldo de Q22 en esta muestra corresponde a una frase diferente de la observación leve.

| Caso | Comprobación independiente | Dictamen |
|---|---|---|
| Q01 | POL-DEVO-001 §2 inicia el plazo en la recepción efectiva para envío a domicilio o recogida. | Respaldada |
| Q22 | POL-PAGO-003 §4 fija hasta cuatro horas para la primera respuesta del equipo de seguridad. | Respaldada |
| Q21 | La memoria sintética registra el rastreo prioritario pendiente con Centro Envíos. | Respaldada |
| Q09 | POL-PEDI-002 §4 limita los efectos a la ventana de cancelación permitida. | Respaldada |
| Q04 | La pregunta aclaratoria sobre el nombre de la crema es un enlace conversacional sin afirmación comercial. | Respaldada |

## Búsqueda de fuentes

Se cotejaron las posiciones de los 19 casos que tienen fuentes documentales evaluables. Para contar un acierto se exige una coincidencia entre las tres primeras posiciones de cada grupo requerido. MRR da más peso a las coincidencias en los primeros puestos.

| Búsqueda | Recall@3 | MRR | Casos fuera de los tres primeros |
|---|---:|---:|---|
| Texto | 14/19 (73,68 %) | 0,5132 | Q08, Q15, Q18, Q23 y Q29 |
| Semántica | 17/19 (89,47 %) | 0,7412 | Q05 y Q06 |
| Híbrida | 19/19 (100 %) | 0,8026 | Ninguno |

Los tres valores coinciden con 7C. En Q06 la búsqueda híbrida colocó las dos referencias necesarias en los puestos 2 y 3. Esta medición evalúa la recuperación previa a la generación. La respuesta puede omitir una fuente que estaba disponible.

## Pruebas y entorno

Se usaron dos copias de MongoDB y PostgreSQL con datos sintéticos. Se cargaron 87 FAQs, 227 secciones de políticas y los pedidos de laboratorio. Se verificaron los siete índices de búsqueda. Las dos copias usaron el servicio local de embeddings. Las cuentas y el contenido de las conversaciones habituales se mantuvieron separados.

| Control en `b9b36be` | Resultado |
|---|---:|
| Java, 86 clases | 1 037/1 037 |
| Integración, 17 clases | 131/131 |
| JavaScript | 42/42 |
| RF-41 con modelo simulado | 30/30 |

La integración incluyó los cinco casos de memoria y privacidad. Se mantuvo la exclusión histórica del caso de alta que escribe credenciales temporales. Al terminar RF-41 quedaron cero sesiones, eventos y memorias de prueba en la copia. Se retiraron ambos entornos desechables.

## Consumo y reproducibilidad

El control previo estimó **72 solicitudes y 6,336 USD**. Se comprobó el rechazo con un límite de 0,01 USD, sin enviar solicitudes. Con el presupuesto autorizado, el contador de la corrida completa registró lo siguiente.

| Medida | Resultado |
|---|---:|
| Solicitudes al proveedor, incluidas herramientas y juez | 72/100 |
| Respuestas HTTP 200 | 72 |
| Tokens de entrada | 840 006 |
| Tokens de salida | 48 696 |
| Costo estimado del contador completo | 4,333944 USD |
| Límite estimado autorizado | 6,50 USD |
| Subtotal del informe inicial de RF-41 | 4,048984 USD |

El subtotal inicial del contador fue de 4,187692 USD. Las tres solicitudes para completar los dictámenes sumaron 0,146252 USD. El CSV y el importe interno de RF-41 corresponden al intervalo original de cada pregunta. El contador externo al proceso incluye también la preparación de conversaciones anteriores. Las cifras en USD se calculan con las tarifas guardadas en [la configuración del proyecto](../src/test/resources/evaluacion/configuracion.json) y pueden diferir de la factura del proveedor. Las entradas completas del juez, el contenido de las respuestas y los registros de ejecución quedan fuera de Git.

Para repetir el ensayo, usar la [guía de evaluación](guia-tecnica.es.md#-puesta-en-marcha) con bases desechables y presupuesto propio. El límite por cantidad de solicitudes se aplicó mediante un contador de esta corrida. El parámetro de costo de Maven es independiente de ese contador.
