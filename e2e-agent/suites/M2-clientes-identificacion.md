# M2 · Clientes e identificación

En `/home`, empezar cada búsqueda con el agente desconectado. **Consulta general** es la etiqueta de la banda sin cliente. Comprobar que **Conectar agente** está deshabilitado y el cuadro de consulta pide identificar al cliente. Tomar `A` y `B` de `clientes` con `numero` 1 y 3. Usar la semilla indicada en [la guía](../README.es.md). Verificar la identidad antes de operar. No trasladar datos de contacto al reporte.

En M2-01 a M2-05 desplegar Identificar cliente, elegir el radio `campo`, escribir el dato indicado y pulsar Identificar cliente. Esperar la recarga. Cada coincidencia única debe mostrar directamente Cliente identificado, número, nombre y conteo de pedidos de A, sin selector de candidatos. Verificar que **Conectar agente** se habilita sin abrir un hilo ni generar un saludo. Abrir los datos de contacto, comprobarlos contra A y ocultarlos. Quitar al cliente antes del siguiente criterio.

| ID | Campo | Entrada y control específico |
|---|---|---|
| M2-01 | `nombre` | Nombre completo de A con espacio y apellido acentuado. Confirmar la coincidencia parcial también con su apellido. |
| M2-02 | `correo` | `A.correo` completo. Verificar ayuda y etiqueta de correo electrónico. |
| M2-03 | `numero` | `A.numero` como entero sin prefijo. La banda muestra el mismo número. |
| M2-04 | `telefono` | `A.telefono` con prefijo internacional. Verificar normalización y selección única. |
| M2-05 | `folio` | `WM-0016` de `A.foliosPropios`. Identifica al titular y ofrece Pedidos. |
| M2-06 | `nombre` | Buscar «a», primera letra de Ana. La semilla base devuelve siete nombres completos que la contienen. Tras la respuesta, `details.cliente-identificar` debe abrirse automáticamente con varias opciones, sin seleccionar ninguna. Comparar los candidatos con los nombres que contienen la cadena. Pulsar Seleccionar a Ana y verificar la banda. |
| M2-07 | `numero` | Escribir `0` y enviar. La validación local mantiene el desplegable abierto, explica que debe ser positivo y no identifica. Cambiar a correo, comprobar etiqueta, ejemplo y ayuda, conservación del dato y retiro del resultado anterior. Enviarlo como correo inválido y verificar mensaje específico. |
| M2-08 | `folio` | Enviar `WM-9999`, negativo del [test de pedidos](../../src/test/java/cloud/bigfito/rag/controller/pedido/PedidoControllerTests.java), ausente de `pedidos`. Debe abrirse automáticamente el desplegable con aviso de cero coincidencias, sin error de formato ni selección. |
| M2-09 | Cambiar | Con A, abrir Más acciones del cliente y pulsar Cambiar cliente. Tras volver a Consulta general, identificar a B por correo. La banda, Pedidos y Memoria solo corresponden a B. |
| M2-10 | Quitar | Con B, elegir Quitar cliente y recargar. Consulta general sin contacto, memoria ni conversación anterior. Conectar agente vuelve a estar deshabilitado. Pedidos solicita identificación. |

En los casos de apertura automática, registrar el estado antes de otro clic. Para comprobar también el error del servidor en M2-07, si la herramienta permite desactivar JavaScript, repetir el envío inválido así, verificar la reapertura tras la recarga y reactivar JavaScript. Un error de conexión no prueba ausencia de coincidencias.
