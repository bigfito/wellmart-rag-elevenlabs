# Wellmart ROC · Resultado de las pruebas de extremo a extremo de 7A

**Español (México)** · [English (US)](informe-7A-b5e9204-01.en.md)

**Resultado histórico previo a las correcciones y al ajuste de alcance.** Consulta el [estado vigente](INDICE.md). Pasaron 34 de 38 casos. Fallaron tres y quedó bloqueada una comprobación auditiva. Los dos fallos de mayor impacto impiden ver un escalamiento en el momento oportuno y continuar por texto cuando los vectores no están disponibles.

| Bloque | Pasan | Fallan | Bloqueados | Pendientes | Evidencia del paquete |
|---|---:|---:|---:|---:|---|
| P · Preparación | 4 | 0 | 0 | 0 | P/casos.csv |
| A · Conversación general | 9 | 1 | 0 | 0 | A/casos.csv |
| B · Cliente, pedidos y memoria | 9 | 1 | 0 | 0 | B/casos.csv |
| C · Interfaz y catálogos | 7 | 0 | 1 | 0 | C/casos.csv |
| S · Aislamiento, recuperación y cierre | 5 | 1 | 0 | 0 | S/casos.csv |
| **Total** | **34** | **3** | **1** | **0** | **38 casos** |

## Prioridad de corrección

Cada fallo se observó en el único intento correspondiente. La frecuencia observada no mide la tasa de error en producción. El [registro de incidencias](../../../incidencias.md) recoge los pasos y las hipótesis técnicas.

| Caso y gravedad | Resultado y consecuencia | Responsable propuesto y condición de repetición |
|---|---|---|
| **B07 · INC-005 · Alta** | Ante un cargo no reconocido, el servidor guardó el escalamiento a Seguridad en 8,6 s. Después de 140 s, el chat seguía sin mostrarlo. Reintentar no lo recuperó. Recargar mostró la respuesta y el resumen correctos. | Interfaz conversacional. Distinguir el texto de la respuesta del resumen de escalamiento. Comprobar copia, entrega y recuperación de una sola tarjeta con B07, B08 y S03. |
| **S04 · INC-006 · Alta** | Sin vectores, el chat con JavaScript conservó la pregunta pero ocultó «Buscar en texto». El catálogo y el envío HTML nativo sí permitieron la alternativa. El mismo hilo volvió a funcionar en modo híbrido al restaurar el servicio. | Servidor de actividad e interfaz. Comunicar la causa y ofrecer texto cuando proceda. Repetir S04 y S03 sin duplicar turnos ni cambiar de cliente. |
| **A05 · INC-004 · Media** | «Hey. En qué me puedes ayudar?» recibió una respuesta local útil. La actividad anunció una consulta de políticas omitida y el rastro indicó «Sin resultados». | Actividad, memoria y chat. A05 debe omitir la búsqueda ficticia en vivo y en el historial. A06 debe conservar la búsqueda real. |
| **C08 · Histórico** | Teclado, movimiento reducido, foco, pestañas, desplazamiento y respuesta única conformes. La región de anuncios se actualizó, con una primera escritura repetida. La grabación de 26,8 s con Narrador no contenía voz inteligible. No se pudo establecer lo que oye el operador. | Retirado del alcance después de la corrida. Sin acción pendiente. |

## Controles funcionales

- **INC-001** · A01 y A10 comprobaron un saludo y una despedida legibles por hilo, incluso al recargar. B04 reconoció al cliente sin nombrarlo. Se cargaron ambos documentos de contexto.
- **INC-002** · A03 respondió la consulta general sobre devoluciones con orientación breve y una pregunta de seguimiento. A04 abrió POL-DEVO-001, sección 1, y verificó su contenido.
- **INC-003 y RF-63** · La respuesta de capacidades se corrigió. La explicación del proceso requiere INC-004. La recuperación del escalamiento quedó pendiente en esta corrida.
- **RF-66** · A04 comprobó 10 secciones y 10 FAQ reales, la distinción de citas, el filtro, la recarga y el desplazamiento independiente. Las variantes 4/2, 3/0 y 0/3 usaron datos controlados. C07 cubrió la navegación sin JavaScript. S04 deja una dependencia abierta en el chat.
- **RF-67 y RF-65** · Cinco filtros alineados en la vista de escritorio. La barra, el contacto y las acciones funcionaron con nombres de 100 caracteres, con y sin espacios. C06 comprobó 320, 390, 768 y 1440 px. El 200 % se emuló con ancho CSS reducido y DPR 2, sin cambiar el zoom nativo.
- **Pedidos y memoria** · B04 cotejó WM-0016 con el estado y la guía de prueba. B06 protegió el pedido ajeno con un aviso genérico y rechazó el cambio de estado. B08 a B10 comprobaron descarte, persistencia aprobada, solo lectura y cambio de cliente.
- **Concurrencia y privacidad** · S01 y S02 comprobaron perfiles separados, conflicto 409 con borrador intacto y propuesta obsoleta sin efecto. S03 recuperó un solo turno tras cortar el canal y conservó la cancelación sin fuentes previas. Se corrigió el patrón de URL del ensayo y se documentaron ambos intentos. La revisión de 22 rastros no encontró los identificadores buscados ni turnos duplicados.
- **Catálogos** · C02 a C05 revisaron 87 preguntas frecuentes, 55 políticas agrupadas, las tres modalidades y la conservación de signos, espacios, orden y navegación.

## Ejecución y límites

**7A-b5e9204-01** · 14 de diciembre de 2026, Ciudad de México · `main` en `b5e920404aca54945d58714021712e8b2d8771cd`. El equipo de coordinación ejecutó P y S y la prueba adicional de Narrador. Tres subagentes trabajaron con perfiles independientes para A, B y C.

Copia temporal de Git en 127.0.0.1, puerto 18081, Chromium 159.0.8154.6, proyecto Docker roc7a01. Corpus copiado de FAQ y políticas, 227 secciones, vectores de 2048 dimensiones, pedidos y operadores de prueba. El verificador de la copia tomó los puertos aislados del entorno. Se separó el bloqueo inicial del contador local, antes de cualquier envío al proveedor, de los resultados funcionales de A01.

**Claude Opus 5.5** · 50 de 50 solicitudes, incluidas rondas de herramientas y preparación. Las 50 tuvieron HTTP 200. El contador registró 447 306 tokens de entrada y 24 917 de salida, sin caché, entre las 00:25:40 y las 00:39:54 de inicio de solicitudes. Suma de duraciones de red de 249,17 s, con trabajo concurrente. No se dispone del importe facturado. El cupo de esta corrida está agotado.

| Prueba de apoyo | Resultado | Alcance |
|---|---:|---|
| Java Surefire | 1 016 aprobadas | P/maven.txt |
| Failsafe | 131 aprobadas en 17 clases | Exclusión prevista del método de alta de operadores que escribe claves temporales en AccesoIntegracionIT |
| Node | 36 aprobadas | P/node.txt |
| MongoDB 06 | 66 comprobaciones aprobadas | S/permisos.md, usuario restringido wellmart_pruebas en wellmart_prueba |

Las suites de apoyo incluyen simulaciones y se cuentan aparte. El árbol de accesibilidad no se usó como sustituto de la prueba auditiva fallida. No se hizo una auditoría exhaustiva de información sensible. Se revisaron los controles automáticos y los rastros de la muestra. RF-64 continúa en pausa.

## Cierre de coordinación

El primer control de salida encontró dos fichas de longitud límite sin dirección predeterminada. Se retiraron exclusivamente las dos fichas sintéticas sin pedidos ni direcciones. Las 50 reglas de PostgreSQL quedaron en cero infracciones y se repitió el control completo. El detalle de restauración figura en S/S06.md y las dos salidas de salud quedan en S. Se conservaron los registros y evidencias saneados de la corrida.

El criterio original exigía 38 de 38. Se priorizaron INC-005 e INC-006, seguidas de INC-004. Con el nuevo SHA, repite P, los casos afectados, sus dependientes y un control del otro frente antes de decidir sobre 7B. Las correcciones, los cierres formales y la evaluación completa de 7B quedan fuera de esta ejecución.
