# Wellmart ROC · Evaluación de 7C y ensayo de 7D

[English](informe-7cd.md) · **Español (México)**

**14 de diciembre de 2026 · Entorno local aislado · Rama `codex/roc7cd-integracion`**

La corrida completa de 7C aprobó el criterio de RF-41 con **29 de 30**. Las repeticiones posteriores comprueban cambios puntuales y se registran por separado. El ensayo funcional de RF-42 se realizó en Chromium con la aplicación y Compass Web. RF-42 quedó cerrado con esta verificación funcional.

## Ejecución

```mermaid
flowchart LR
    A["7C · Recuperación de políticas"] --> D["Integración y regresión"]
    B["7C · Respuestas y pedidos"] --> D
    C["7D · Guion y consultas"] --> E["Ensayo en Chromium y Compass"]
    D --> F["RF-41 completa y ajuste de instrucciones"]
    F --> E
    E --> G["Pruebas dirigidas finales e informe"]
```

Tres agentes trabajaron desde `25570dc`. Se revisaron los cambios entre frentes y se probaron las versiones integradas en copias desechables con cuentas sintéticas. La prueba conservó el corpus de 87 FAQs y 227 secciones de 55 políticas. RF-40 sigue fuera del despliegue local y RF-64 permanece en pausa.

## Recuperación de fuentes

Se midieron las mismas 19 preguntas con grupos documentales evaluables. Recall@3 exige que cada grupo tenga una coincidencia entre los tres primeros resultados. MRR pondera la posición de la primera coincidencia.

| Modalidad | Recall@3 en 7B | Recall@3 en 7C | MRR en 7B | MRR en 7C |
|---|---:|---:|---:|---:|
| Texto | 13/19 | 14/19 | 0,4912 | 0,5132 |
| Semántica | 17/19 | 17/19 | 0,7412 | 0,7412 |
| Híbrida | 18/19 | **19/19** | 0,7807 | 0,8026 |

Q06 combina dos medios de pago. El primer grupo ya aparecía en la posición 2 de la búsqueda híbrida. El segundo pasó de la posición 4 a la 3. El refuerzo de texto premia documentos que cubren ambas variantes y términos próximos del resto de la pregunta. Se limita a políticas y también se usa en su catálogo. Se mantuvieron los filtros de vigencia, los pesos de fusión, el modelo de embeddings y el conjunto evaluado. La semántica pura aún deja fuera a Q05 y Q06. El resultado depende de la consulta y del corpus utilizado.

## RF-41 · Evaluación completa

| Medida | [7B](cierre-7b.es.md) | 7C · `99deaa4` |
|---|---:|---:|
| Preguntas aprobadas | 30/30 | 29/30 |
| Sin observaciones del juez y con todos los requisitos | 27/30 | 24/30 |
| Frases con respaldo completo | 122/125 | 118/123 |
| Observaciones leves del juez | 3 | 5 |
| Hallazgos graves o contradicciones | 0 | 0 |
| Mediana, incluido el juez | 13,2 s | 14,4 s |

La regla exige al menos 27 aciertos y ninguno de los fallos críticos. Q08 dio el plazo correcto, pero la sección citada no pertenecía al grupo exigido. La FAQ esperada estaba en segunda posición. Q04, Q09, Q14, Q15 y Q22 recibieron observaciones leves por matices, alternativas, canales u obligaciones. Q27 produjo un escalamiento adicional por excepción, registrado como aviso por el evaluador.

En Q30 se ejecutó la herramienta de consulta y se explicó el límite de acceso sin revelar titularidad. El servidor trata igual un pedido inexistente y uno que no corresponde al cliente. La indisponibilidad de la herramienta tiene su propio aviso. Las pruebas incluyen consultas mixtas, reintento y escalamiento independiente por fraude.

### Repeticiones dirigidas

La primera revisión de instrucciones (`4f2491a`) dio **3 de 4** y 23 de 23 frases respaldadas. Q08 añadió la FAQ requerida, Q14 incluyó los canales y el plazo de resolución, y Q18 mantuvo la condición sobre el envío sin imponer exclusividad. Q09 distinguió preautorización y pago pendiente, pero omitió la cita de la política de cancelación. En Q14 la lectura manual detectó que la hipótesis resumida podía perder calificativos de la fuente.

La revisión final (`aec8770`) pidió citar en frases separadas la regla del acto y la de su efecto. En la última repetición se aprobaron **3 de 3**. Q09 citó POL-PAGO-002 §2 y POL-PEDI-002 §4 y distinguió los dos estados de pago. Q14 explicó el retraso, los canales y el plazo sin presentar una pérdida hipotética como un hecho. Q08 citó la FAQ esperada y tuvo una observación leve al abreviar las alternativas de seguimiento. El juez consideró respaldadas 16 de 17 frases. El programa marca ambas corridas parciales como «incompleto» porque no abarcan las 30 preguntas. Se mantiene el 29/30 de la única corrida completa. No se volvió a medir Q18 ni se repitió la demostración después de ese ajuste final del prompt.

Se revisaron cinco frases de la muestra de la corrida completa. Los pasos de rastreo en Q07 y Q14 corresponden a POL-ENVI-004 §1. La liberación de la retención en Q09 corresponde a POL-PAGO-002 §2. En Q12 se contrastó el estado de recogida con la herramienta de pedido y en Q21 se comprobó la memoria sintética del rastreo. El [detalle por caso](resultados-7c.csv) permite comparar los intentos sin reproducir consultas ni datos de sesión.

La referencia de Q18 en [las preguntas de prueba](preguntas-de-prueba.es.md) emplea «solo cuando». [POL-DEVO-007 §4](../knowledge-base/fuentes/policies/pol-devo-007.txt) establece una condición afirmativa. Se conservó el conjunto de evaluación para comparar las corridas. Conviene armonizar esa redacción en una futura revisión independiente.

## RF-42 · Ensayo técnico de 7D

Se ejecutó el [guion](../guided-demo/guion-demo.es.md) en `4f2491a`, antes del último ajuste de instrucciones. La cita de la fuente, los controles del chat y los avisos se comprobaron en Chromium con JavaScript. Se verificaron estos resultados con Claude Opus 5.5.

| Paso | Evidencia |
|---|---|
| Identificación y saludo | El folio de prueba abrió la ficha correcta con el contacto cerrado. El saludo presentó al copiloto sin JSON. |
| 4a | Se leyó el plazo de 30 días naturales y se abrió POL-DEVO-001 §2. |
| 4b | El rastro mostró la consulta de pedido. El estado, la guía y la fecha vencida correspondieron a la orden de prueba. |
| 4c | Sin repetir el folio, la respuesta distinguió el extravío hipotético, la resolución en dos días hábiles, el reenvío de artículos disponibles y el reembolso incluido el envío. |
| 4d | Tras aprobar la preferencia se comprobó una memoria. La despedida y el resumen aparecieron dentro del chat. Tras guardar el resumen se comprobaron dos memorias. Un nuevo hilo citó una de ellas. |
| Límites | El cargo desconocido se remitió a Seguridad y Prevención de Fraude. La pregunta de estacionamiento quedó sin afirmar datos. El aviso «Acceso a pedidos» persistió al recargar y abrir el historial. |
| Catálogo | «me arrepentí» devolvió 0 por texto, 50 por semántica y 20 por híbrida. |

Se ejecutaron las [ocho vistas de Compass Web](../guided-demo/compass-7d.es.md) en la pestaña de agregaciones, con vista previa automática desactivada. Los siete índices estaban listos y consultables. C02 y C03 mostraron una FAQ y dos secciones con 1024 dimensiones. C04 a C06 dieron 0, 5 y 5 filas con el límite de la guía y el vector real calculado en memoria. C07 mostró siete eventos tras el pedido y tres al recuperar la preferencia. C08 pasó de cero a una y a dos filas. El conteo privado del cliente de prueba antes de retirar el entorno fue de dos sesiones, 24 eventos y dos memorias.

Los ocho turnos tardaron entre 3,0 y 19,0 segundos cada uno. La eliminación de datos mediante RF-33 y el fallo inducido de vectores se explican con la evidencia de 7B.

## Controles y consumo

Se verificó el código de `aec8770` con **1 037 pruebas Java y 42 de JavaScript**. En la ejecución de integración se mantuvo la exclusión de la prueba de alta de operadores que escribe contraseñas temporales. En `4f2491a` pasaron 131 pruebas de integración. En la pasada con las instrucciones finales pasaron 130 de 131. Se localizó el falso positivo de la prueba de privacidad en el campo numérico interno `_ts_nanos`. Los dígitos del código postal sintético aparecieron por casualidad dentro del valor de tiempo. Se fijó el reloj al segundo al iniciar ese caso sin quitar aserciones ni alterar la aplicación. La repetición de los cinco casos de `MemoriaIntegracionIT` pasó completa. El resultado acumulado es 131/131. La simulación final aprobó 30/30. La simulación utiliza el mismo conjunto de preguntas y un modelo de prueba.

En una copia desechable se anuló el refuerzo de búsqueda, se eliminó la señal de privacidad y se invirtió la regla de exclusividad. Las pruebas detectaron las tres alteraciones. Se conservaron la evaluación, las preguntas, las políticas y los umbrales originales. Para revertir en esta fase basta mantener la versión de `main` en `25570dc`. El trabajo no requiere migración de datos.

| Ejecución | Solicitudes a Claude | Estimación USD |
|---|---:|---:|
| RF-41 completa | 69 | 4,084000 |
| RF-41 dirigida de cuatro preguntas | 10 | 0,647640 |
| RF-42 en Chromium | 14 | 0,841732 |
| RF-41 dirigida de tres preguntas | 7 | 0,459056 |
| **Total** | **100 de 100** | **6,032428** |

Las 86 solicitudes de RF-41 suman **5,190696 USD estimados** frente al límite de 6,50 USD. Se incluyeron llamadas de herramienta, preparación y juez. Las 100 solicitudes recibieron HTTP 200. Antes de la corrida, el control local rechazó la cabecera del cliente. Se corrigió y se comprobó que ningún intento bloqueado hubiera llegado al proveedor. El contador completo usa los precios configurados en el proyecto. La facturación real puede diferir.

## Dictamen

**Actualización posterior.** La [evaluación completa de cierre](cierre-rf41.es.md) se ejecutó con las instrucciones definitivas y las referencias revisadas. Los resultados siguientes describen la decisión tomada en 7C y 7D.

Se recomienda revisar el resultado integrado antes de incorporarlo a `main`. La recuperación híbrida mejoró en esta muestra y el aviso de privacidad se verificó en la interfaz. Las repeticiones dirigidas no permiten afirmar una mejora global de la precisión. Para medirla hace falta otra corrida completa autorizada con las instrucciones finales. La [lista de comprobación](../guided-demo/guion-demo.es.md#lista-de-ensayo-y-cierre) queda disponible para repetir el recorrido funcional.
