# M3 · Pedidos y aislamiento

Usar los titulares y folios del dataset, en una sesión de prueba. El cliente 1 es el titular de `WM-0016` y el 3 lo es de `WM-0002`. No buscar el folio ajeno en el identificador de cliente durante el control de acceso porque cambiaría el titular.

| ID | Recorrido | Resultado esperado |
|---|---|---|
| M3-01 | Quitar cliente. Abrir Pedidos desde el carril y luego `/pedidos/WM-0016` en la barra del navegador. Pulsar Identificar cliente. | En ambos destinos se solicita identificar al cliente, sin lista ni detalle. El enlace vuelve a `/home`. |
| M3-02 | Identificar al cliente 1 según [M2](M2-clientes-identificacion.md). Pulsar Pedidos en su banda. Comparar el total con `foliosPropios` y recorrer la tabla. | Con la semilla base hay seis pedidos, sin duplicados ni folios ajenos. Comprobar folio enlazado, fecha, estado y entrega en insignias con texto. Cotejar importe y moneda de cada fila con `pedidos[].total` y `pedidos[].moneda`. |
| M3-03 | Pulsar `WM-0016`. Leer desde el comienzo y luego Volver a pedidos. | En `/pedidos/WM-0016` se ve primero el recorrido de envío `.recorrido`, con envío registrado, estimada y entrega pendiente. Verificar estado enviada, Centro Envíos y guía según `pedidos`. Contrastar artículos, totales y pago. Regresa al mismo cliente. |
| M3-04 | Mantener al cliente 1 y abrir `/pedidos/WM-0002`. Registrar el aviso y volver a la lista. | «No encontramos ese pedido para el cliente identificado.» Sin detalles, pistas sobre el titular ni cambio de cliente. |
| M3-05 | En la misma sesión abrir `/pedidos/WM-9999`, negativo del [test RF-44](../../src/test/java/cloud/bigfito/rag/controller/pedido/PedidoControllerTests.java). | Comparar texto, estado HTTP, presentación y acciones con M3-04. RF-32/RF-44 exigen el mismo aviso y ninguna revelación de existencia. |

Para M3-03 calcular por línea `cantidad × precio − descuento`. La línea de `WM-FR-3101` da 296.10, con subtotal 329.00, descuento 32.90 y envío 99.00. La lista, el detalle y el pago deben concordar en 395.10 MXN. No capturar domicilio ni referencias de pago.
