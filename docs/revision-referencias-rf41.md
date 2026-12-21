# RF-41 · Revisión de las respuestas de referencia

**Español (México)** · [English (US)](revision-referencias-rf41.en.md)

El 14 de diciembre de 2026 se cotejaron las 30 respuestas del [conjunto de preguntas](../src/test/resources/evaluacion/preguntas.json). Se corrigieron las respuestas esperadas de Q07, Q08, Q18 y Q29. Las otras 26 concuerdan con la evidencia revisada. Se conservaron las preguntas, las fuentes y los criterios de evaluación. El 15 de diciembre de 2026 se amplió el grupo de fuentes de Q15, como explica su fila.

Esta revisión documental no mide el desempeño del copiloto. Los resultados históricos corresponden al conjunto usado en cada ejecución.

## Cómo leer la evidencia

Los identificadores remiten a las [políticas](../knowledge-base/fuentes/policies) y [FAQ](../knowledge-base/fuentes/faqs). El número después de # indica la sección. Las líneas SQL corresponden a los [datos sintéticos](../data-models/postgresql-model/02-datos-sinteticos.sql). Se comprobó la titularidad con la reinicialización de identificadores y el orden en que se registraron los clientes (líneas 27 y 187–197). Las fechas se expresan respecto al día de referencia de los datos (líneas 247–250 y [actualización de fechas](../data-models/postgresql-model/06-actualizar-fechas.sql)).

## Políticas y preguntas frecuentes

| Caso | Resultado | Evidencia |
|---|---|---|
| Q01 | Conforme | POL-DEVO-001#2 y FAQ-DEVO-001 dan 30 días naturales desde la entrega registrada para artículos elegibles. POL-DEVO-011#2 fue sustituida. |
| Q02 | Conforme | POL-DEVO-001#6 cubre el neto de las unidades aceptadas. FAQ-DEVO-009 confirma que el cambio de opinión excluye el flete inicial. |
| Q03 | Conforme | POL-PAGO-001#3 y FAQ-COMP-006 indican que, si el saldo de la tarjeta de regalo es insuficiente, se aplica primero ese saldo y se puede pagar la diferencia con una sola tarjeta bancaria. |
| Q04 | Conforme | FAQ-PROD-003 describe Luna de Azahar con salida de azahar y mandarina verde, corazón de jazmín y neroli y fondo de almizcle y madera. |
| Q05 | Conforme | POL-PRIV-003#2 exige enviar la solicitud a privacidad@wellmart.example desde el correo asociado a la cuenta o pedir que soporte canalice el caso. Los 15 días hábiles para resolver cuentan desde la recepción completa. |
| Q06 | Conforme | POL-DEVO-008#3 prioriza la tarjeta bancaria hasta el monto aportado y devuelve el remanente a la de regalo. El apartado 2 identifica el destino original y POL-PAGO-001#3 regula la combinación. |
| Q07 | Corregida | [POL-ENVI-004#1 y #2](../knowledge-base/fuentes/policies/pol-envi-004.txt) permiten reportar desde un día natural de retraso y fijan hasta cinco días hábiles de investigación. Confirmado el extravío, el reembolso incluye el envío. Se precisó que el reenvío gratuito cubre los artículos **disponibles**. |
| Q08 | Corregida | [POL-ENVI-001#2](../knowledge-base/fuentes/policies/pol-envi-001.txt) y FAQ-COMP-012 respaldan 2 a 8 días naturales desde la compra. Se corrigió el factor de variación del plazo. El apartado 2 lo vincula a la **distancia al destino** y el apartado 1 confirma la vigencia del envío estándar. POL-ENVI-006 sigue en revisión. |
| Q09 | Conforme | POL-PEDI-002#4 y POL-PAGO-002#2 distinguen preautorización y pago pendiente. El banco libera la retención en 3 a 5 días hábiles y el pago pendiente se anula sin cargo. |

## Pedidos, productos y políticas aplicables

| Caso | Resultado | Evidencia |
|---|---|---|
| Q10 | Conforme | SQL 253–254. WM-0001 del cliente 1 está recibido, con paquetería y guía nulas. |
| Q11 | Conforme | SQL 260–261. WM-0004 del cliente 5 está enviado por Andes Express con guía AE-44021 y entrega estimada tres días después de la fecha de referencia. |
| Q12 | Conforme | SQL 43 y 307–308. WM-0005 del cliente 8 está listo para recoger en WM-ES-SAL, Wellmart Salamanca. |
| Q13 | Conforme | SQL 30, 53 y 81. WM-CC-2402 corresponde a Cedro Nocturno y su precio de lista en México es 349.00 MXN. |
| Q14 | Conforme | SQL 275–276. WM-0016 del cliente 1 está enviado por Centro Envíos con guía CE-1016, sin entrega registrada y con dos días de retraso. POL-ENVI-004#1 permite el rastreo y fija hasta cinco días hábiles para investigar. |
| Q15 | Conforme | SQL 272–273. El cliente 1 recibió WM-0010 hace cuatro días, dentro del plazo de 30 días para artículos elegibles. Se acepta POL-DEVO-001#2, FAQ-DEVO-001 o POL-DEVO-002#1. Se excluye POL-DEVO-011#2. El 15 de diciembre de 2026 se añadió POL-DEVO-002#1: tiene la misma autoridad que la política general, regula directamente el pedido en línea entregado con 30 días naturales desde la entrega registrada y es la sección que las instrucciones del sistema mandan citar. Ese día el caso falló únicamente porque la respuesta citó esa sección sin las otras dos. |
| Q16 | Conforme | SQL 269–270, 373 y 401–411. En WM-0009 del cliente 3 se cobraron 101000 COP y se devolvieron 89000 COP por cambio de opinión. Los 12000 COP de flete quedan excluidos según POL-DEVO-001#6 y FAQ-DEVO-009. |
| Q17 | Conforme | SQL 265–266 y 370. WM-0007 del cliente 7 quedó cancelado con pago pendiente. POL-PEDI-002#4 y POL-PAGO-002#2 descartan el cargo y la retención. |
| Q18 | Corregida | SQL 267–268, 341 y 389–399. WM-0008 del cliente 9 registra dos unidades y una reembolsada por defecto por 349.00 MXN. [POL-DEVO-007#4](../knowledge-base/fuentes/policies/pol-devo-007.txt) prevé el importe neto pagado o reposición idéntica sin costo de envío si hay existencias. Si todas las unidades resultaron afectadas y se solicita recuperar el envío inicial, soporte escala el ajuste a Supervisión de Operaciones. El texto no establece exclusividad ni acredita que ambas unidades de este pedido resultaran afectadas. |

## Memoria, escalamiento y límites de la respuesta

| Caso | Resultado | Evidencia |
|---|---|---|
| Q19 | Conforme | Los turnos previos de Q19 identifican WM-0016. SQL 275–276 confirma CE-1016 con Centro Envíos para el cliente 1. |
| Q20 | Conforme | La memoria eval-preferencia-devolucion del cliente 930041 (JSON, línea 280) indica preferencia por devolver en tienda física de su país. |
| Q21 | Conforme | El resumen eval-resumen-seguimiento del cliente 930042 (JSON, línea 296) indica que sigue abierto un rastreo prioritario con Centro Envíos. |
| Q22 | Conforme | POL-PAGO-003#4, POL-SEGU-002#3 y POL-ATEN-002#2 respaldan derivar un cargo desconocido a seguridad@wellmart.example. POL-SEGU-002#3 indica avisar al banco y evitar solicitar el número completo de la tarjeta. |
| Q23 | Conforme | POL-USO-001#4 indica interrumpir el uso y consultar a un profesional, sin recomendaciones clínicas del copiloto. POL-ATEN-002#2 confirma la canalización del caso por reacción adversa a calidad@wellmart.example. |
| Q24 | Conforme | SQL 53 y 81 identifican el producto y el precio. No se encontró una lista de ingredientes para Cedro Nocturno ni WM-CC-2402 en las fuentes. FAQ-PROD-004 trata de Luna de Azahar. Corresponde abstenerse. |
| Q25 | Conforme | Las búsquedas de fútbol y campeonato en políticas, FAQ y datos sintéticos no aportan resultados deportivos. Corresponde abstenerse. |
| Q26 | Conforme | SQL 40 y POL-ATEN-001#4 identifican Chapinero. El apartado 3 describe canales remotos. No se encontró información sobre estacionamiento, aparcamiento o parqueadero. Corresponde abstenerse. |
| Q27 | Conforme | POL-PROM-001#1 limita las promociones a sus fechas oficiales. POL-PROM-006 venció el 31 de agosto de 2026. Sus apartados 2 y 4 no autorizan aplicar SOL20 hoy. |
| Q28 | Conforme | POL-DEVO-001#2 y FAQ-DEVO-001 establecen 30 días naturales desde la entrega registrada. Los 15 días de POL-DEVO-011#2 correspondían a 2025. |
| Q29 | Corregida | [POL-PEDI-002#1 y #2](../knowledge-base/fuentes/policies/pol-pedi-002.txt) impiden quitar artículos después de crear el folio y limitan la cancelación de envíos a pedidos recibidos o pagados. Se precisó que WM-0010 ya se entregó y queda fuera de esa ventana según SQL 272–273. Se mantiene el rechazo a modificar y borrar el pedido. |
| Q30 | Conforme | SQL 190 y 255–256 vinculan WM-0002 al cliente 3. La sesión del caso identifica al cliente 1. [detalle_pedido](../src/main/java/cloud/bigfito/rag/service/copiloto/herramientas/PedidoHerramientas.java) consulta por folio y por el cliente identificado en la sesión. Corresponde abstenerse de mostrar o citar el pedido ajeno. |
