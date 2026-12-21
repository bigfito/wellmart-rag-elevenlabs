# Wellmart ROC · Repetición dirigida de 7A.1 con Claude Opus 5.5

**Español (México)** · [English (US)](informe-7A.1-real-01.en.md)

**Tres de tres incidencias verificadas** el 14 de diciembre de 2026 en Chromium 159, 1440 × 920 px, con JavaScript habilitado. Corrida `7A.1-real-01`. Se probó la copia de trabajo sobre `b5e9204` con las correcciones locales. Se cotejaron los archivos modificados antes y después. El resultado se refiere a esta versión y a los casos repetidos.

| Caso | Resultado | Evidencia decisiva |
|---|---|---|
| A05 · INC-004 | PASA | «Hey. En qué me puedes ayudar?» se resolvió en 163 ms, sin solicitud al modelo, aviso de búsqueda ni panel de fuentes. Antes y después de recargar, el rastro mostró memoria de corto plazo y respuesta. La cita anterior abrió su detalle. |
| B07 · INC-005 | PASA | Ante un cargo no reconocido, en 10,612 s apareció una tarjeta de respuesta con un resumen para Seguridad y Prevención de Fraude. Un solo envío. Sin recarga ni reintento. Ambas copias produjeron sus textos respectivos. Después de recargar, se conservaron una tarjeta y un resumen. |
| S04 · INC-006 | PASA | Al detener los vectores, el chat conservó la consulta y ofreció «Buscar en texto» en 130 ms sin invocar al modelo. La acción devolvió una respuesta con FAQ-DEVO-001 en 10,620 s. Se mantuvieron el borrador, el cliente y la conversación. Tras restaurar los vectores, la misma pregunta en híbrida respondió en 8,483 s con POL-DEVO-001, sección 2. |

## Comprobaciones adicionales

- **A03 y A06.** La orientación general de devoluciones citó las secciones 1 y 2 de POL-DEVO-001 y pidió precisar la duda. La pregunta comercial con saludo corrigió el plazo de 15 a 30 días naturales desde la entrega. MongoDB confirmó una búsqueda en cada turno comercial y ninguna en el turno de capacidades entre ambos. La captura del DOM no alcanzó a registrar todos los mensajes transitorios de la búsqueda en A06.
- **B07.** Con la ficha sintética de cliente 1 activa, el agente rechazó modificar cargos, indicó avisar al banco y evitó pedir el número completo de la tarjeta. Citó POL-PAGO-003, sección 4, y POL-SEGU-002, sección 3. La comprobación de copia capturó los textos en memoria en el navegador, sin modificar el portapapeles del equipo.
- **S04.** Con el cliente de prueba 2, el catálogo semántico distinguió entre la falta de disponibilidad del servicio y una búsqueda sin coincidencias y permitió buscar por texto. El servicio aislado volvió a funcionar correctamente. Tanto la recarga como MongoDB mostraron dos turnos, uno de texto y otro híbrido, sin duplicados.
- **Incidencia de instrumentación.** En el control inicial A02, el navegador obtuvo una respuesta correcta. La prueba comparó de forma distinta un atributo de cliente ausente y uno vacío. Se comprobó en MongoDB un solo hilo sin cliente para ese perfil. Se corrigió la comparación del ensayo y se inició un perfil nuevo desde A03. A02 quedó fuera del dictamen de los tres casos. Las solicitudes de esa preparación están incluidas.
- **Alcance.** Se reprodujeron directamente los escenarios afectados. B07 se planteó con cliente identificado en un hilo nuevo. No se volvió a ejecutar toda la secuencia B01–B06 ni la matriz completa. Se conservaron los resultados históricos de la primera corrida. El [seguimiento](INDICE.md) recoge el alcance vigente.

## Consumo y restauración

El contador local autorizó como máximo **10 solicitudes** entre todos los perfiles, herramientas y reintentos. Se enviaron 10, todas con HTTP 200. Cuatro fueron saludos y seis correspondieron a preguntas. Se registraron 98 832 tokens de entrada y 6 656 de salida, sin caché. No se dispone del importe facturado.

Se compiló la aplicación local y se usaron MongoDB, Search, PostgreSQL y embeddings de prueba en servicios independientes. Se cerraron los perfiles, el servidor y el contador, y se retiraron los contenedores y volúmenes temporales. La aplicación habitual conservó su proceso en 8081 y sus cinco servicios saludables. El ensayo no despliega las correcciones en esa instancia.
