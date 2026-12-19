# Auditoría final del copiloto · 7C

**14 de diciembre de 2026 · Revisión estática de v1.0.0 (`f17d447`)**

En 7C, RF-41 cumplió el criterio en la corrida completa de `99deaa4`. La última repetición de esa serie abarcó tres casos. El control de citas deja al modelo la interpretación del pasaje y la selección de la regla aplicable.

## Qué recibe el modelo

- **Identidad.** [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java#L256) combina [identidad](../src/main/resources/prompts/identidad-agente.md) y [reglas comunes](../src/main/resources/prompts/instrucciones-sistema.txt). Saludo y despedida añaden una tarea breve. El saludo indica si hay cliente. `MensajeConexion` (86–93) filtra formato, longitud y privacidad. Las consultas añaden reglas de fundamentación y salida estructurada.
- **Conversación.** Con historial, fuentes, memorias y reglas de herramientas van en el mensaje de sistema. El asesor incorpora el historial. Sin historial, el contexto adicional acompaña la pregunta en el mensaje de usuario. Ambas rutas pasan la consulta con `trim()` (servicio, 544–587). La instrucción de ignorar órdenes incrustadas en documentos y consultas depende del modelo.
- **Selección y vigencia.** Hasta cinco políticas y cinco FAQ, con cupo inicial de tres por lista para la pregunta sola cuando se combina con otra contextualizada. Se envían identificadores, fragmentos, autoridad, fechas disponibles y condiciones de FAQ (servicio, 895–943 y 1184–1270). [La búsqueda](../src/main/java/cloud/bigfito/rag/service/busqueda/BusquedaConocimientoService.java#L159) exige estado vigente y, para políticas, fechas opcionales inclusivas válidas. Al verificar la cita se vuelve a evaluar la copia recuperada con la fecha del día (servicio, 697–713). Un cambio de estado en origen durante el turno podría pasar inadvertido.

## Controles y riesgos de diseño de v1.0.0

Las posibilidades descritas aquí son riesgos inferidos del código. Los fallos observados figuran en la tabla histórica.

1. **Privacidad · Herramientas.** El servidor limita el pedido por folio y cliente de sesión. Q30 recibe el mismo aviso ante un pedido ajeno o inexistente. En un acierto, [detalle_pedido](https://github.com/bigfito/wellmart-roc/blob/4d1aea6a6d31706a6ebd6b1ef7e8d6f221d529c1/src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/PedidoHerramientas.java#L40) entrega `PedidoDetalle` completo. [El formateador](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/FormateadorDatosHerramienta.java#L52-L58) incluye [clienteId](../src/main/java/cloud/bigfito/rag/model/pedido/PedidoDetalle.java#L10) en el resultado y el registro de cifras. [RF-28](wellmart-mongodb-rag-v1.docx) permite expresamente ese número de cliente sin datos de contacto. Como mejora opcional, seleccionar los campos necesarios para evitar que futuras ampliaciones del registro expongan datos ajenos a la consulta.
2. **Respaldo · Verificación.** [VerificadorRespuesta](../src/main/java/cloud/bigfito/rag/service/copiloto/VerificadorRespuesta.java#L543) exige referencia y cifras del resultado para `DATO`. Para `FUENTE` comprueba origen, vigencia y cita normalizada de al menos tres palabras. Las cifras admitidas se agrupan entre consulta, documentos y datos citados (590–618). Podrían pasar un estado invertido o un plazo tomado de la pregunta. La precedencia, la sección más pertinente y los matices dependen del modelo. Contrastar estados y cantidades con el campo o pasaje de cada frase.
3. **Texto libre · Respuestas.** Con una conclusión respaldada pueden quedar enlaces sin cifras ni correcciones detectadas (verificador, 281–289 y 481–491). Fuera de los avisos específicos de pedido, [la explicación de información insuficiente](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java#L995) admite texto no vacío sin dígitos. Una afirmación sin sustento o un nombre podrían pasar. Preferir avisos controlados y revisar privacidad de entrada y salida.

## Resultados históricos de 7C y fallos observados

Recuento del [CSV](resultados-7c.csv) cotejado con el [informe](https://github.com/bigfito/wellmart-roc/blob/v1.0.2/docs/informe-7cd.md#rf-41--evaluación-completa). Esta auditoría estática no produjo nuevas mediciones.

| Versión | Aciertos | Frases respaldadas | Observaciones |
|---|---:|---:|---|
| Completa `99deaa4` | 29/30 | 118/123 | Q08 omitió el grupo exigido pese a recuperar la FAQ en segunda posición. Leves en Q04, Q09, Q14, Q15 y Q22. Q27 tuvo un aviso por escalamiento adicional. |
| Dirigida `4f2491a` | 3/4 | 23/23 | Q09 omitió la política de cancelación. Q18 mantuvo la condición sin exclusividad. |
| Dirigida `aec8770` | 3/3 | 16/17 | Q09 citó ambas reglas y Q14 distinguió retraso de extravío. Q08 abrevió alternativas. |

## Uso de `respuestaEsperada` en RF-41

El cambio de Q07, Q08 y Q29 en `52c48c2` y el de Q18 en `f2cf386` afectan solo a `respuestaEsperada` en el conjunto de datos. Se conserva el criterio de evaluación real. En Q18 se eliminó la exclusividad y se añadió la opción de reposición conforme a [POL-DEVO-007 §4](../knowledge-base/fuentes/policies/pol-devo-007.txt#L35).

- **Corrida real.** [EvaluacionAplicacion](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java#L293) llama al copiloto con pregunta, modalidad, cliente y conversación. [El juez](../src/test/java/cloud/bigfito/rag/evaluacion/JuezEvaluacion.java#L59) recibe pregunta, fuentes citadas, frases, eventos y respuesta. Ninguno recibe la referencia. [El evaluador](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluadorRespuesta.java#L111) comprueba escalamiento, citas, vigencia, herramientas, abstención y veredictos. Exige corrida completa, al menos 27 aciertos y cero fallos críticos.
- **Simulación y documentación.** [ModeloSimulado](../src/test/java/cloud/bigfito/rag/evaluacion/ModeloSimulado.java#L92) usa la referencia como explicación sin frases o como texto por defecto (140–164). Puede cambiar las frases documentales simuladas de Q07, Q08 y Q29. Q18 tiene frases propias. [DocumentoPreguntas](../src/test/java/cloud/bigfito/rag/evaluacion/DocumentoPreguntas.java#L49) la publica en Markdown.
- **Prueba manual del juez.** Con [`evaluacion.rejuzgar=true`](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java#L407), el juez real recibe la referencia como una frase junto a otra alterada deliberadamente. El [modo `rejuzgar`](../src/test/java/cloud/bigfito/rag/evaluacion/RejuzgarEvaluacion.java#L93) reutiliza los datos guardados de la corrida real.
