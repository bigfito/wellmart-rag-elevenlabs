# Hoja de hechos comerciales y operativos — Wellmart Care Stores

**Español (México)** · [English (US)](hechos-wellmart.en.md)

Documento maestro de referencia del corpus sintético de **Wellmart ROC**. Todo número, importe, porcentaje, plazo, horario, canal o condición citado en las políticas (`POL-*`) y preguntas frecuentes (`FAQ-*`) proviene exclusivamente de esta hoja de hechos y es consistente con `data-models/postgresql-model/01-esquema.sql` y `data-models/postgresql-model/02-datos-sinteticos.sql`.

Fecha de referencia y última verificación del corpus: `2026-12-10`.

Los identificadores `H-nnn` son estables: no se renumeran. Un hecho agregado después toma el siguiente número libre y se coloca en la sección de su tema. Por eso `H-061` está en la sección 5, después de `H-036`.

---

## 1. Operación general, mercados y tiendas

- **H-001 (Identidad y marca propia):** Wellmart Care Stores ("Wellmart") es una empresa minorista ficticia dedicada a productos de cuidado corporal, fragancias personales y aromas para el hogar, comercializados exclusivamente bajo su propia marca. Su casa matriz se ubica en la Ciudad de México y su único dominio digital oficial es `wellmart.example`.
- **H-002 (Países y monedas oficiales):** Wellmart opera en **7 países** con las siguientes monedas oficiales (códigos ISO 4217):
  - México (`MX`): `MXN`
  - Colombia (`CO`): `COP`
  - Perú (`PE`): `PEN`
  - Chile (`CL`): `CLP`
  - Argentina (`AR`): `ARS`
  - España (`ES`): `EUR`
  - Portugal (`PT`): `EUR`
- **H-003 (Tiendas físicas propias):** Wellmart cuenta con **5 tiendas físicas** en total, distribuidas en cinco mercados con una sucursal por mercado:
  - México: `Wellmart Reforma` (código `WM-MX-REF`), Ciudad de México.
  - Colombia: `Wellmart Chapinero` (código `WM-CO-CHA`), Bogotá.
  - Perú: `Wellmart Miraflores` (código `WM-PE-MIR`), Lima.
  - Chile: `Wellmart Providencia` (código `WM-CL-PRO`), Santiago.
  - España: `Wellmart Salamanca` (código `WM-ES-SAL`), Madrid.
- **H-004 (Mercados exclusivamente en línea):** **Argentina** y **Portugal** no cuentan con tiendas físicas. En ambos países todas las compras se realizan en línea con envío a domicilio, y no están disponibles los servicios de compra en mostrador, recolección en tienda, cambio presencial ni devolución en tienda; toda gestión posventa se tramita en línea con atención a clientes y mediante paquetería autorizada.
- **H-005 (Canales de venta y modalidades de entrega):** Wellmart vende por dos canales: comercio electrónico (`ecommerce`) en `tienda.wellmart.example` y punto de venta físico (`pos`). Existen tres modalidades de entrega:
  - Envío a domicilio (`envio`): disponible en compras en línea en los 7 países y también disponible al comprar desde una tienda física (`pos`) solicitando despacho al domicilio registrado del cliente dentro del mismo país.
  - Recolección en tienda (`recogida`): disponible únicamente para pedidos realizados en línea (`ecommerce`) en los 5 países con sucursal física.
  - Entrega en mostrador (`mostrador`): exclusiva para compras presenciales en tienda física (`pos`) donde el cliente retira los artículos en el momento.
- **H-006 (Cliente identificado obligatorio):** Toda compra en línea o en tienda física debe asociarse a un perfil de cliente registrado con nombre, apellido y correo electrónico único (y teléfono opcional). No se permiten ventas anónimas en mostrador ni compras como invitado sin identificación.
- **H-007 (Impuestos incluidos en precios y envíos):** Todos los precios de productos y tarifas de envío publicados y cobrados por Wellmart incluyen los impuestos aplicables de cada país. El total a pagar de un pedido se calcula como `subtotal - descuento + costo_envio`, sin cargos fiscales añadidos por separado al finalizar la compra.

---

## 2. Pedidos, modificación y cancelación

- **H-008 (Límites de compra por pedido):** Cada producto identificado por su SKU ocupa una sola línea dentro del pedido, con un máximo permitido de **10 unidades por SKU** y **30 unidades totales por pedido** para compras minoristas de uso personal.
- **H-009 (Creación y confirmación del pedido):** El registro inicial del pedido (`recibida`) o la retención temporal del pago (`autorizado`) no constituyen confirmación definitiva de despacho. El pedido queda confirmado cuando Wellmart valida el cobro y la disponibilidad de inventario, enviando un correo de confirmación con el folio `WM-XXXX` en un plazo máximo de **30 minutos**.
- **H-010 (Ventana de cancelación de pedidos):**
  - En pedidos en línea con envío a domicilio (`envio`), el pedido puede cancelarse sin costo únicamente mientras se encuentre en estado `recibida` o `pagada`, antes de pasar a `preparando` o `enviada` (como el pedido `WM-0007`).
  - En pedidos en línea con recolección en tienda (`recogida`), la cancelación sin costo puede solicitarse en cualquier momento previo a la entrega física en sucursal (estados `recibida`, `pagada`, `preparando` o `lista_para_recoger`).
  - En compras de punto de venta (`mostrador`), la cancelación solo procede en la misma sucursal antes de que los productos se entreguen al cliente (mientras el pedido permanezca en `pagada` sin fecha de entrega registrada; el pedido `WM-0020` es un ejemplo ya cancelado dentro de esa ventana, con su pago reembolsado); una vez entregado (`entregada`), cualquier desistimiento se rige por la política de devoluciones.
- **H-011 (Imposibilidad de editar artículos o cupones en pedidos creados):** Una vez generado el folio del pedido, no es posible agregar ni eliminar productos, modificar cantidades, cambiar el método de pago ni aplicar códigos promocionales omitidos. Si el pedido aún se encuentra dentro de la ventana de cancelación de **H-010**, debe cancelarse para realizar una nueva compra.
- **H-012 (Cambio de dirección de entrega):** El pedido guarda una copia fija de la dirección seleccionada al momento de la compra; editar la libreta de direcciones del perfil no modifica pedidos ya registrados. Atención a clientes solo puede corregir o actualizar la dirección de entrega dentro del **mismo país de compra** mientras el pedido esté en estado `recibida` o `pagada` (antes de `preparando`). En ningún caso se permite cambiar el país de destino de un pedido.

---

## 3. Envíos, entregas y recolección en tienda

- **H-013 (Modalidad de envío vigente y ámbito territorial):** Wellmart opera únicamente **envío estándar a domicilio** dentro del territorio del mismo país donde se realiza la compra; no existen envíos internacionales entre países. *(Nota: la propuesta de envío exprés `POL-ENVI-006` se encuentra en estado `under_review` y no está vigente).*
- **H-014 (Paqueterías autorizadas):** Wellmart despacha sus envíos a domicilio exclusivamente a través de tres operadores logísticos autorizados:
  - **Centro Envíos**: envíos nacionales en México.
  - **Andes Express**: envíos nacionales en Colombia, Perú y Chile.
  - **Rio Guía**: envíos nacionales en Argentina, España y Portugal.
- **H-015 (Tarifas de envío estándar por país):** El costo del envío estándar a domicilio (con impuestos incluidos) por pedido cuando no alcanza el umbral de envío gratuito es:
  - México (`MXN`): `99.00`
  - Colombia (`COP`): `12000.00`
  - Perú (`PEN`): `15.00`
  - Chile (`CLP`): `3990.00`
  - Argentina (`ARS`): `4500.00`
  - España (`EUR`): `3.95` en tramo ligero (pedidos con peso neto total de productos de hasta **300 g** que no incluyan velas de hogar ni difusores de ambiente) y `4.50` en tramo regular o frágil (pedidos con peso neto superior a **300 g** o que incluyan velas de hogar o difusores de ambiente).
  - Portugal (`EUR`): `3.95` en tramo ligero (pedidos con peso neto total de productos de hasta **300 g** que no incluyan velas de hogar ni difusores de ambiente, como `WM-0007` con un bálsamo de `15 g`) y `4.50` en tramo regular o frágil (pedidos con peso neto superior a **300 g** o que incluyan velas de hogar o difusores de ambiente, como `WM-0019` con una vela de hogar de `411 g`).
  - Peso que cuenta en España y Portugal: el peso del pedido es la suma del peso neto de sus productos. Un producto que se vende por mililitros cuenta **1 g por cada mililitro** y el juego de 3 sachets de cajón cuenta **90 g**. En PostgreSQL es la columna `producto.peso_gramos`.
- **H-016 (Umbrales de envío estándar gratuito):** El envío estándar a domicilio es gratuito (`0.00`) únicamente cuando el importe neto de los productos del pedido (subtotal menos descuentos promocionales) es igual o superior a los siguientes umbrales por país:
  - México (`MXN`): `900.00`
  - Colombia (`COP`): `250000.00`
  - Perú (`PEN`): `180.00`
  - Chile (`CLP`): `45000.00`
  - Argentina (`ARS`): `65000.00`
  - España (`EUR`): `50.00`
  - Portugal (`EUR`): `50.00`
- **H-017 (Tiempo de preparación y despacho):** Los pedidos con envío a domicilio se preparan y entregan a la paquetería en un plazo de **1 a 2 días naturales** tras confirmarse el pago, momento en que el pedido cambia a estado `enviada` y recibe su número de guía.
- **H-018 (Plazo estimado de entrega a domicilio):** El plazo total estimado de entrega del envío estándar es de **2 a 8 días naturales** contados desde la fecha de compra (incluyendo el tiempo de preparación), según la ciudad o región de destino.
- **H-019 (Pedidos retrasados, extraviados o con incidencias de entrega):**
  - Un pedido se considera con retraso de tránsito cuando permanece en estado `enviada` una vez superada su `fecha_entrega_estimada` (como el pedido `WM-0016`).
  - El cliente o el operador pueden abrir un reporte de seguimiento con la paquetería a partir de **1 día natural** después de vencida la fecha estimada de entrega; Wellmart emite respuesta sobre la investigación logística en un máximo de **5 días hábiles**.
  - Si un envío acumula **10 días naturales** sin actualización de rastreo o la paquetería confirma su pérdida dentro de los **5 días hábiles** de investigación, Wellmart ofrece al cliente elegir entre el reenvío sin costo de los productos disponibles o el reembolso íntegro del pedido (incluyendo el costo de envío pagado) mediante escalamiento a Supervisión de Operaciones.
  - Para paquetes marcados como entregados por la paquetería que el cliente declara no haber recibido, o pedidos con artículos faltantes en la caja, el reporte debe presentarse dentro de los **7 días naturales** siguientes a la fecha de entrega registrada. Para productos con daño en tránsito aplica el plazo general de devolución de **30 días naturales** (**H-026**).
- **H-020 (Condiciones y plazos de recolección en tienda):**
  - La recolección en tienda (`recogida`) no tiene costo (`0.00`) y está disponible únicamente para pedidos en línea en México, Colombia, Perú, Chile y España.
  - El pedido queda preparado y cambia a `lista_para_recoger` entre **el mismo día de la compra (en un máximo de 4 horas dentro del horario de la sucursal)** y **2 días naturales** después de la confirmación del pago.
  - La tienda conserva el pedido durante **7 días naturales** contados desde el aviso de `lista_para_recoger`. Si no se retira en ese plazo, el pedido se cancela automáticamente y se reembolsa al medio de pago original.
  - Para retirar el pedido en mostrador es obligatorio presentar el folio `WM-XXXX` y una identificación oficial vigente del titular, o de una persona autorizada previamente ante atención a clientes.

---

## 4. Métodos de pago y tarjetas de regalo

- **H-021 (Métodos de pago aceptados por canal):**
  - En tienda en línea (`ecommerce`): **tarjeta de crédito o débito**, **PayPal** y **tarjeta de regalo** Wellmart (`gift_card`). No se acepta efectivo ni pago contra entrega.
  - En tienda física (`pos`): **tarjeta de crédito o débito**, **tarjeta de regalo** Wellmart (`gift_card`) y **efectivo en tienda** (`efectivo_tienda`). PayPal no se acepta en tienda física.
  - Wellmart no ofrece planes de financiamiento, pagos a plazos con terceros ni otros monederos digitales.
- **H-022 (Combinación permitida de métodos de pago):** En un mismo pedido solo se permite combinar **una tarjeta de regalo Wellmart** con **una tarjeta de crédito o débito** (o, en tienda física, una tarjeta de regalo con efectivo en tienda) cuando el saldo de la tarjeta de regalo no cubre el total. Se aplica primero el saldo de la tarjeta de regalo. La diferencia se cobra al segundo medio de pago (como en el pedido `WM-0010`). No se permite dividir el pago entre dos tarjetas bancarias ni combinar PayPal con otro método de pago.
- **H-023 (Autorización, captura y protección de datos de pago):**
  - En compras en línea con tarjeta, el banco realiza una preautorización (`autorizado`) y Wellmart ejecuta el cobro definitivo (`capturado`) al confirmar el pedido para preparación. Si un pedido se cancela en estado `pendiente` no existe cargo; si se cancela en estado `autorizado`, la liberación de la retención bancaria tarda entre **3 y 5 días hábiles** según la entidad emisora.
  - Wellmart nunca almacena números completos de tarjeta, códigos de seguridad (CVV) ni fechas de vencimiento; solo conserva el folio de autorización del procesador (`referencia`).
- **H-024 (Incidencias de cobro y cargos desconocidos):** Las aclaraciones por cobro duplicado o error de importe deben reportarse dentro de los **30 días naturales** posteriores a la transacción. Cualquier reporte de **cargo desconocido o sospecha de fraude** debe escalarse de inmediato al equipo de Seguridad y Prevención de Fraude.
- **H-025 (Tarjetas de regalo Wellmart):**
  - Se emiten en versión digital (en línea en los 7 países) y física (en las 5 tiendas físicas), siempre en la moneda local del país de compra, y solo pueden canjearse en compras dentro de ese mismo país y moneda.
  - Importes mínimos y máximos de compra por tarjeta de regalo:
    - México (`MXN`): mínimo `100.00`, máximo `5000.00`
    - Colombia (`COP`): mínimo `30000.00`, máximo `1200000.00`
    - Perú (`PEN`): mínimo `30.00`, máximo `1000.00`
    - Chile (`CLP`): mínimo `10000.00`, máximo `300000.00`
    - Argentina (`ARS`): mínimo `15000.00`, máximo `450000.00`
    - España (`EUR`): mínimo `10.00`, máximo `250.00`
    - Portugal (`EUR`): mínimo `10.00`, máximo `250.00`
  - Las tarjetas de regalo **no tienen fecha de vencimiento** ni cargos por mantenimiento.
  - No son reembolsables, no pueden canjearse por efectivo, no admiten códigos de descuento al adquirirlas, no pueden usarse para comprar otras tarjetas de regalo y no generan Puntos Aura al comprarse (los puntos se generan cuando se usan para adquirir productos elegibles). En caso de pérdida o robo, solo puede bloquearse el saldo remanente no utilizado si el titular acredita el folio de compra original; Wellmart no repone saldos ya consumidos.

---

## 5. Devoluciones, cambios, ajustes de precio y reembolsos

- **H-026 (Plazo y requisito de entrega para devolución):** El plazo oficial para solicitar una devolución o cambio es de **30 días naturales** contados a partir de la `fecha_entrega` del pedido. Únicamente pueden devolverse pedidos ya entregados (estados `entregada` o `parcialmente_devuelta`); no se tramitan devoluciones sobre pedidos en preparación o en tránsito. *(Nota histórica: la política sustituida `POL-DEVO-011`, en estado `superseded`, establecía un plazo anterior de **15 días naturales**).*
- **H-027 (Condiciones físicas de los artículos devueltos):** Para devoluciones por `cambio_de_opinion` o cambios de fragancia, el producto debe conservar su envase original sin daños y mantener al menos el **80 % de su contenido original** (permitiendo únicamente una prueba mínima). No admiten devolución por cambio de opinión las tarjetas de regalo, los artículos con menos del 80 % de contenido ni los paquetes multipieza incompletos (como el Sachet de Cajón de 3 piezas si faltan unidades).
- **H-028 (Motivos válidos de devolución):** Toda devolución se registra bajo uno de cuatro motivos oficiales:
  - `cambio_de_opinion`: el cliente decide no conservar el producto sin que exista falla.
  - `producto_defectuoso`: falla de origen en fórmula, envase, atomizador o mecha.
  - `producto_equivocado`: recepción de un SKU distinto al facturado en el pedido.
  - `dano_en_transito`: rotura, derrame o alteración térmica severa ocurrida durante el envío.
- **H-029 (Vías de devolución según el país):**
  - En México, Colombia, Perú, Chile y España, tanto las compras en línea como las compras en tienda física pueden devolverse de forma presencial **en la tienda física del mismo país** o **por paquetería** previa solicitud a atención a clientes.
  - En **Argentina** y **Portugal** (donde no hay tiendas físicas), toda devolución se gestiona exclusivamente en línea a través de atención a clientes y se envía mediante la paquetería autorizada `Rio Guía`.
- **H-030 (Tratamiento del costo de envío y montos reembolsables):**
  - En devoluciones por **`cambio_de_opinion`**: se reembolsa únicamente el importe neto pagado por las unidades devueltas (`precio_unitario` menos el descuento proporcional de la línea) y **no se reembolsa el costo de envío original** del pedido (como en el pedido `WM-0009`, donde se cobraron `101000.00 COP`, se devolvió el único artículo de `89000.00 COP` sin reembolsar los `12000.00 COP` de envío, con lo que el pedido quedó en `devuelta` y el pago en `parcialmente_reembolsado`). La entrega del artículo devuelto en tienda física es gratuita; si el cliente opta por enviarlo por paquetería (incluidos Argentina y Portugal), cubre por separado el costo del envío de regreso, sin que se descuente del importe del producto.
  - En devoluciones por **`producto_defectuoso`**, **`producto_equivocado`** o **`dano_en_transito`**: Wellmart proporciona una guía de retorno prepagada sin costo para el cliente (incluidos Argentina y Portugal) y reembolsa el **importe neto pagado por cada unidad devuelta** (como en el pedido `WM-0008`, donde se devolvió 1 de las 2 unidades de `WM-CC-2402` por defecto y se reembolsaron `349.00 MXN`), o bien gestiona el envío de una unidad de reemplazo sin cargo de envío. Si todas las unidades de un pedido con envío resultan afectadas por defecto, error o daño en tránsito y el cliente requiere además el reintegro del flete inicial, el operador escala el ajuste complementario a Supervisión de Operaciones.
- **H-031 (Compras en vendedores externos autorizados):** Los artículos de marca Wellmart adquiridos en tiendas departamentales o comercios externos autorizados están sujetos exclusivamente a las políticas de devolución, cambio y reembolso del establecimiento donde se efectuó la compra; Wellmart no recibe ni reembolsa en sus tiendas o canales en línea compras facturadas por terceros, salvo reportes de seguridad o calidad de producto que se escalan para control de lote.
- **H-032 (Comprobante de compra, recibo de regalo y casos sin recibo):**
  - **Con comprobante o búsqueda del cliente**: como toda compra se asocia a un cliente registrado (**H-006**), basta presentar el folio `WM-XXXX` o localizar el pedido con el correo electrónico o teléfono del titular para reembolsar al método de pago original el importe neto registrado en la línea.
  - **Con recibo de regalo**: dentro de los **30 días naturales** desde la entrega, quien recibió un obsequio con recibo de regalo puede cambiar el producto en tienda o recibir el importe neto pagado de la línea en una **tarjeta de regalo** Wellmart del mismo país, sin que se reembolse dinero al comprador ni al destinatario.
  - **Sin recibo ni datos del comprador**: no se emiten reembolsos en efectivo, tarjeta ni PayPal. Únicamente en las 5 tiendas físicas, previa verificación de que el producto es auténtico, está vigente y conserva al menos el **80 %** de su contenido, puede autorizarse un cambio físico directo por otra fragancia de la **misma línea y tamaño**, limitado a **1 cambio sin comprobante cada 90 días** con identificación oficial. En Argentina y Portugal es indispensable indicar el folio `WM-XXXX` o el correo del comprador para tramitar cualquier devolución.
- **H-033 (Cambios de producto y de fragancia):**
  - En las 5 tiendas físicas, dentro del plazo de **30 días naturales** desde la entrega, el cliente puede realizar un **cambio directo de fragancia** sin ajuste de pago siempre que el nuevo artículo pertenezca a la **misma línea y mismo tamaño** y tenga igual precio de lista vigente.
  - Si el cambio es por un artículo de distinto precio, o si se gestiona por paquetería en línea (incluidos todos los casos en Argentina y Portugal), se tramita primero la devolución con reembolso del artículo original y el cliente realiza un nuevo pedido del artículo deseado.
- **H-034 (Plazos y medios de emisión del reembolso):**
  - Una vez recibido e inspeccionado el artículo devuelto (o validada la evidencia aprobada por soporte), Wellmart resuelve y emite el reembolso en un plazo de **1 a 3 días naturales** desde la solicitud aprobada (consistente con `WM-0008` y `WM-0009`, resueltos en **1 día**).
  - Tras la emisión por parte de Wellmart, la institución bancaria o PayPal puede demorar entre **3 y 10 días hábiles** adicionales en reflejar los fondos al cliente.
  - Todo reembolso se emite al **mismo método de pago original**. En pedidos pagados con combinación de `gift_card` y `tarjeta` (como `WM-0010`), un reembolso parcial se abona primero a la **tarjeta de crédito o débito** hasta cubrir el monto cargado en ella y cualquier remanente se restituye a la **tarjeta de regalo**; un reembolso total devuelve a cada medio su importe exacto. Los pagos con `efectivo_tienda` se reembolsan en efectivo en la sucursal del país (o en tarjeta de regalo si la devolución se envió por paquetería).
- **H-035 (Ajustes de precio):** Si el precio de lista regular de un artículo disminuye en el mismo país dentro de los **7 días naturales** siguientes a la fecha de compra (`fecha_orden`), el cliente puede solicitar por única vez un ajuste por la diferencia, el cual se abona en una **tarjeta de regalo** Wellmart. No aplica a reducciones derivadas de códigos promocionales, promociones por cantidad, ofertas relámpago menores a **48 horas** ni pedidos comprados originalmente con descuento.
- **H-036 (Descuentos y artículos gratuitos durante un reembolso):** En cualquier devolución, el monto máximo reembolsable de una línea es el importe neto efectivamente pagado (`cantidad * precio_unitario - descuento`). Los cupones de un solo uso no se restauran en devoluciones por cambio de opinión. En compras con promoción por cantidad como Trío Aromático 3x2 (que bonifica 1 sola unidad de menor precio al llevar 3 o más unidades elegibles), si se devuelven todas las unidades dentro del plazo se reembolsa el neto total pagado. En una devolución parcial, cada unidad pagada se reembolsa a su precio y la unidad bonificada no genera reembolso. Si la devolución parcial es por `cambio_de_opinion` y el pedido conserva menos de **3 unidades elegibles**, del reembolso se descuenta el precio de la unidad bonificada, porque el pedido deja de cumplir la promoción. Por eso una devolución reembolsada puede tener importe `0.00` (por ejemplo, al devolver 1 de 3 unidades iguales).
- **H-061 (Estado del pedido durante el ciclo de una devolución):** Un pedido cambia su estado a `parcialmente_devuelta` o a `devuelta` únicamente cuando la devolución queda en estado `reembolsada`. Mientras una devolución se encuentra en estado `solicitada` o `aprobada` (como en los pedidos `WM-0022` y `WM-0023`), o si resulta `rechazada` (como en `WM-0021`), el pedido conserva su estado `entregada` (o `parcialmente_devuelta` si ya tenía otra devolución reembolsada previa).

---

## 6. Descuentos, promociones y cupones

- **H-037 (Reglas generales y límite de un código por pedido):** Cada pedido admite como máximo **1 código promocional**. Los códigos y descuentos promocionales se aplican únicamente sobre el precio de los productos elegibles, nunca sobre el costo de envío ni sobre la compra de tarjetas de regalo, y no son acumulables entre sí ni con promociones automáticas por cantidad. Toda promoción es temporal y está sujeta a sus fechas de inicio y fin.
- **H-038 (Código promocional activo `BIENVENIDA`):**
  - **Mecánica**: otorga **10 % de descuento** sobre productos de la categoría **Cuidado corporal** a precio de lista.
  - **Exclusiones**: no aplica a productos de las categorías **Fragancia** ni **Hogar**, ni al costo de envío, ni a tarjetas de regalo. *(Explica el pedido `WM-0010`: descontó `34.90 MXN` = 10 % en `WM-CC-2401` Luna de Azahar de `349.00 MXN`, categoría Cuidado corporal, y `0.00 MXN` en `WM-HG-4202` Lino Limpio de `189.00 MXN`, categoría Hogar).*
  - **Canal y elegibilidad**: exclusivo para tienda en línea (`ecommerce`), limitado a **1 solo uso por cliente registrado**, sin exigir que sea su primera compra (puede aplicarse en cualquier compra elegible mientras el cliente no lo haya utilizado antes, como en `WM-0010` tres días después de `WM-0016`).
  - **Vigencia**: desde `2026-01-01` hasta `2027-12-31`.
- **H-039 (Código promocional activo `NUBES15`):**
  - **Mecánica**: otorga **10 % de descuento** sobre productos de la categoría **Fragancia** (línea **Bruma Perfumada**) a precio de lista. *(Inconsistencia de nombre documentada: aunque el código lleva el sufijo "15" por la clave interna de la campaña, su descuento oficial vigente es del **10 %**, tal como consta en el pedido `WM-0016` con un descuento de `32.90 MXN` sobre `329.00 MXN` en `WM-FR-3101` Ámbar de Mercado).*
  - **Exclusiones**: no aplica a productos de las categorías **Cuidado corporal** ni **Hogar**, ni al costo de envío, ni a tarjetas de regalo.
  - **Canal**: exclusivo para tienda en línea (`ecommerce`).
  - **Vigencia**: desde `2026-09-01` hasta `2027-06-30`.
- **H-040 (Promoción activa por cantidad — Trío Aromático 3x2):**
  - **Mecánica**: la promoción **cuenta unidades, no productos distintos** (pueden ser unidades del mismo SKU o de distintos productos elegibles). Con **3 o más unidades elegibles** de las categorías **Cuidado corporal** o **Fragancia** a precio de lista en el pedido y **sin otro código promocional**, se bonifica automáticamente **1 sola unidad por pedido: la de menor precio** (100 % del valor de esa única unidad, aunque el pedido incluya más de 3 unidades).
  - **Registro en el pedido e incompatibilidad con códigos**: aunque la promoción es automática, todo pedido que recibe este beneficio queda registrado con el identificador **`TRIO3X2`** en el campo de código de promoción (`codigo_promocion`). Por ello solo aplica cuando el pedido no lleva otro código y permite identificar siempre qué promoción explica el descuento.
  - **Exclusiones**: excluye todos los productos de la categoría **Hogar** y las tarjetas de regalo.
  - **Canal**: aplica en comercio electrónico (`ecommerce`) y en tienda física (`pos`).
  - **Vigencia**: desde `2026-10-01` hasta `2027-05-31`.
- **H-041 (Promoción activa exclusiva para miembros — Doble Puntaje de Temporada en Hogar):**
  - **Mecánica**: los clientes inscritos en el programa **Círculo Aura** obtienen **doble acumulación base de Puntos Aura (`2x`)** al comprar cualquier artículo de la categoría **Hogar** (velas de hogar, difusores de ambiente y sachets de cajón). Es una campaña promocional temporal y no un beneficio fijo del programa.
  - **Canal**: tienda en línea (`ecommerce`) y tiendas físicas (`pos`).
  - **Vigencia**: desde `2026-11-01` hasta `2027-04-30`.
- **H-042 (Promoción vencida de prueba `POL-PROM-006`, estado `expired`):**
  - **Campaña**: **Verano Botánico** con código **`SOL20`**, que otorgó **20 % de descuento** en productos de las líneas **Gel de Ducha** y **Loción de Manos** en compras en línea.
  - **Vigencia concluida**: desde `2026-06-01` hasta `2026-08-31` (expirada; no aplicable a pedidos actuales).

---

## 7. Programa de fidelidad: Círculo Aura

- **H-043 (Nombre y arquitectura operativa del programa):** El programa oficial de fidelidad de Wellmart se denomina **Círculo Aura** y su unidad de acumulación son los **Puntos Aura**. La base de pedidos de PostgreSQL no almacena saldos de puntos ni bonos; por ello, el copiloto y los operadores de primera línea informan las reglas documentadas y **escalan obligatoriamente** cualquier consulta de saldo faltante, ajuste o discrepancia a Soporte de Fidelidad.
- **H-044 (Elegibilidad e inscripción):** La inscripción a **Círculo Aura** es gratuita, voluntaria, personal e intransferible para personas físicas mayores de **18 años** residentes en cualquiera de los 7 países donde opera Wellmart. Solo se admite **1 cuenta por persona** asociada a su correo electrónico y al país de registro.
- **H-045 (Tasas de acumulación base por país):** Los miembros acumulan **Puntos Aura** sobre el importe neto pagado en productos (después de descuentos y excluyendo costos de envío y compra de tarjetas de regalo; sí acumulan las compras de productos pagadas con tarjeta de regalo), redondeando al entero inferior por pedido, conforme a la siguiente equivalencia:
  - México (`MXN`): **1 Punto Aura** por cada `10.00`
  - Colombia (`COP`): **1 Punto Aura** por cada `2500.00`
  - Perú (`PEN`): **1 Punto Aura** por cada `2.00`
  - Chile (`CLP`): **1 Punto Aura** por cada `500.00`
  - Argentina (`ARS`): **1 Punto Aura** por cada `750.00`
  - España (`EUR`): **1 Punto Aura** por cada `0.50`
  - Portugal (`EUR`): **1 Punto Aura** por cada `0.50`
  Los puntos se acreditan en la cuenta del miembro **24 horas** después de que el pedido alcanza el estado `entregada`.
- **H-046 (Niveles del programa Círculo Aura):** El nivel del miembro se determina por los puntos base acumulados dentro de un año calendario:
  - **Nivel Brisa**: de **0 a 499 Puntos Aura** en el año calendario; otorga acumulación estándar (`1x`) y regalo anual de cumpleaños.
  - **Nivel Esencia**: desde **500 Puntos Aura** en el año calendario; otorga un **bono adicional permanente del 25 %** sobre los puntos base de cada compra, acceso anticipado de **24 horas** a colecciones de temporada y beneficio de cumpleaños superior. Una vez alcanzado, el Nivel Esencia se mantiene por el resto del año en curso y todo el año calendario siguiente.
- **H-047 (Emisión y canje de Bonos Aura):** Al acumular **100 Puntos Aura**, se descuentan esos 100 puntos y se emite automáticamente **1 Bono Aura** en la moneda del país de la cuenta, con el siguiente valor de descuento en productos:
  - México (`MXN`): `100.00`
  - Colombia (`COP`): `25000.00`
  - Perú (`PEN`): `20.00`
  - Chile (`CLP`): `5000.00`
  - Argentina (`ARS`): `7500.00`
  - España (`EUR`): `5.00`
  - Portugal (`EUR`): `5.00`
  Se pueden canjear hasta **2 Bonos Aura por pedido**, siempre que el subtotal de productos antes de envío sea igual o mayor al valor de los bonos aplicados. Los Bonos Aura no cubren costos de envío, no aplican para adquirir tarjetas de regalo y no son canjeables por efectivo.
- **H-048 (Beneficio de cumpleaños):** Todo miembro activo que haya registrado su fecha de nacimiento al menos **30 días naturales** antes del inicio de su mes de cumpleaños y haya realizado al menos **1 compra elegible en los últimos 12 meses** recibe el día 1 de su mes de cumpleaños un beneficio válido por **30 días naturales** que acredita **50 Puntos Aura** adicionales (Nivel Brisa) o **100 Puntos Aura** adicionales (Nivel Esencia) en su primera compra del mes.
- **H-049 (Vigencia de puntos y bonos):**
  - Los **Puntos Aura** vencen en su totalidad si transcurren **12 meses consecutivos** sin que el miembro registre al menos una compra elegible entregada.
  - Cada **Bono Aura** emitido tiene una vigencia fija de **90 días naturales** desde su fecha de emisión para ser utilizado.
- **H-050 (Impacto de cancelaciones, devoluciones y reporte de puntos faltantes):**
  - Un pedido cancelado antes de entregarse no acredita puntos; si en él se aplicó un Bono Aura vigente, el bono se restituye a la cuenta en un máximo de **48 horas** conservando su fecha de vencimiento original.
  - Al reembolsarse una devolución, se deducen de la cuenta los Puntos Aura generados por las unidades devueltas, pudiendo quedar el saldo en negativo si los puntos ya se habían convertido en bono. Un Bono Aura utilizado en una compra devuelta por `cambio_de_opinion` no se reemite; si la devolución obedece a `producto_defectuoso`, `producto_equivocado` o `dano_en_transito`, el operador escala la reposición del bono a Soporte de Fidelidad.
  - Los reportes por puntos faltantes o discrepancias deben realizarse dentro de los **45 días naturales** posteriores a la entrega del pedido y siempre se escalan a **Soporte de Fidelidad** con respuesta en un máximo de **3 días hábiles**.
- **H-051 (Suspensión de cuenta y cambios al programa):** Wellmart puede suspender o cancelar una cuenta de Círculo Aura con pérdida de puntos acumulados cuando detecte fraude, creación de cuentas duplicadas o reventa comercial. Cualquier modificación sustancial a las reglas de acumulación, niveles o terminación del programa se notifica a los miembros con al menos **30 días naturales** de anticipación por correo electrónico.

---

## 8. Productos: uso, seguridad, ingredientes y disponibilidad

- **H-052 (Conservación y exposición térmica):** Todos los productos Wellmart deben conservarse en un lugar fresco y seco, a una temperatura entre **15 °C y 25 °C**, protegidos de la luz solar directa. Si un artículo llega derretido, congelado o con alteración física causada por temperaturas extremas durante el envío, se gestiona sin costo como devolución por `dano_en_transito` dentro de los **30 días naturales** posteriores a la entrega.
- **H-053 (Advertencias y uso seguro por línea de producto):**
  - **Vela de Hogar (`411 g`)**: recortar la mecha a **6 mm** antes de cada uso, no mantenerla encendida por más de **4 horas seguidas**, colocarla siempre a la vista sobre una superficie plana resistente al calor, lejos de corrientes de aire, niños y mascotas, y dejar de utilizarla cuando resten **10 mm** de cera en la base.
  - **Bruma Perfumada y Difusor de Ambiente**: fórmulas con base inflamable; mantener alejadas de llamas abiertas, chispas y fuentes de calor intenso, evitar el contacto con los ojos y no rociar ni derramar sobre madera barnizada o textiles delicados.
  - **Cuidado corporal (Crema Corporal Seda, Gel de Ducha, Loción de Manos y Bálsamo)**: productos cosméticos exclusivamente para uso externo; no ingerir ni aplicar sobre piel lesionada o irritada.
- **H-054 (Ingredientes, declaraciones y escalamiento por salud):**
  - La lista íntegra de ingredientes figura en el envase físico de cada producto y los ingredientes destacados se documentan en las fichas oficiales del catálogo. Wellmart no realiza pruebas en animales en ninguna etapa de desarrollo y somete sus líneas de cuidado corporal a evaluaciones dermatológicas de tolerancia cosmética.
  - Ni dichas pruebas ni el origen botánico de un ingrediente garantizan la ausencia de sensibilidad o reacción alérgica en una persona concreta. El personal de soporte y el copiloto tienen prohibido emitir diagnósticos médicos o recomendaciones clínicas; ante cualquier reporte de **reacción adversa de salud**, se indica suspender el uso, consultar a un profesional médico y **escalar obligatoriamente** el incidente a Calidad y Seguridad de Producto.
- **H-055 (Disponibilidad e inventario por canal):** El inventario de la tienda en línea y el de cada una de las 5 tiendas físicas se administran por separado. No se realizan apartados por teléfono o chat (salvo la compra formal con modalidad `recogida`), no existen transferencias de mercancía entre tiendas a petición del cliente y no hay preventas ni reservas sobre productos agotados o ediciones de temporada descontinuadas.

---

## 9. Atención al cliente, escalamiento, privacidad, seguridad, términos y accesibilidad

- **H-056 (Canales oficiales y horarios de atención):**
  - **Chat de soporte en línea**: en `soporte.wellmart.example`, disponible de **lunes a domingo de 08:00 a 22:00** (hora local de cada país).
  - **Correo electrónico de atención**: `soporte@wellmart.example`, con tiempo máximo de primera respuesta de **24 horas hábiles**.
  - **Línea telefónica ficticia de atención**: `+00-800-000-0100` (extensión `100`), disponible de **lunes a sábado de 09:00 a 20:00** (hora local de cada país).
  - **Mostrador en tiendas físicas**: en las 5 sucursales (`WM-MX-REF`, `WM-CO-CHA`, `WM-PE-MIR`, `WM-CL-PRO` y `WM-ES-SAL`), de **lunes a domingo de 11:00 a 20:00** (hora local).
- **H-057 (Rutas oficiales de escalamiento especializado y tiempos de respuesta):**
  - **Seguridad y Prevención de Fraude** (`seguridad@wellmart.example`): cargos desconocidos, fraude en pagos o tarjetas de regalo, suplantación o acceso no autorizado a cuentas e incidentes de seguridad digital. Primera respuesta en **4 horas**.
  - **Calidad y Seguridad de Producto** (`calidad@wellmart.example`): reacciones físicas o de salud vinculadas al uso de un producto y fallas críticas de seguridad en envases o velas. Primera respuesta en **24 horas**.
  - **Soporte de Fidelidad Círculo Aura** (`aura@wellmart.example`): puntos faltantes, discrepancias de saldo o nivel y reposición de Bonos Aura en devoluciones por defecto. Respuesta en **3 días hábiles**.
  - **Supervisión de Operaciones y Reembolsos** (`supervision@wellmart.example`): extravío confirmado en paquetería, discrepancias en reembolsos, reintegro de envío inicial en pedidos totalmente defectuosos, conflictos entre políticas o solicitudes de excepción. Respuesta en **2 días hábiles**.
  - **Privacidad y Datos Personales** (`privacidad@wellmart.example`): ejercicio de derechos de acceso, corrección, eliminación u oposición sobre datos personales y preferencias de privacidad. Respuesta en **15 días hábiles**.
  - **Soporte de Accesibilidad** (`accesibilidad@wellmart.example`): asistencia personalizada para comprar o navegar con tecnologías de asistencia y reporte de barreras de accesibilidad en `wellmart.example`. Respuesta en **24 horas hábiles**.
- **H-058 (Privacidad, comunicaciones y conservación de datos):** Wellmart trata los datos personales para gestionar cuentas, pedidos, entregas, atención posventa y el programa Círculo Aura. El envío de comunicaciones promocionales requiere aceptación expresa del cliente y cualquier solicitud de baja se aplica en un plazo máximo de **48 horas**. Cuando un titular solicita la eliminación de su cuenta, los datos de perfil comercial y preferencias se eliminan en **15 días hábiles**, mientras que los registros históricos de pedidos y pagos se mantienen bloqueados durante **5 años** exclusivamente para respaldo contable, auditoría y garantías.
- **H-059 (Seguridad de cuentas y prevención de estafas):** Wellmart jamás solicita por teléfono, correo ni chat contraseñas de acceso, códigos temporales de verificación, números completos de tarjeta bancaria, CVV ni códigos completos de tarjetas de regalo. El sistema bloquea preventivamente el inicio de sesión durante **30 minutos** tras **5 intentos fallidos consecutivos**.
- **H-060 (Términos de uso y accesibilidad digital):** Los sitios y servicios bajo `wellmart.example` están destinados al uso personal de mayores de **18 años**; se prohíbe la extracción automatizada de catálogo, la reventa comercial no autorizada y la publicación de contenido ilícito o con datos personales de terceros (Wellmart modera y resuelve reportes sobre contenido de usuarios en un máximo de **5 días hábiles**). El portal mantiene compatibilidad con lectores de pantalla, navegación por teclado, textos alternativos y contraste legible, brindando apoyo directo en `accesibilidad@wellmart.example`.

---

## 10. Glosario de valores internos (`01-esquema.sql`) al lenguaje del cliente

| Tabla y columna | Valor interno en PostgreSQL | Cómo se le explica al cliente |
|---|---|---|
| `orden.canal` | `ecommerce` | Compra realizada en la tienda en línea de Wellmart |
| `orden.canal` | `pos` | Compra realizada en una tienda física de Wellmart |
| `orden.tipo_entrega` | `envio` | Envío estándar a domicilio por paquetería |
| `orden.tipo_entrega` | `recogida` | Compra en línea con recolección sin costo en tienda física |
| `orden.tipo_entrega` | `mostrador` | Compra en tienda física entregada directamente en mostrador |
| `orden.estado` | `recibida` | Registramos tu pedido y estamos en espera de la confirmación del pago |
| `orden.estado` | `pagada` | Tu pago fue confirmado y tu pedido pasará pronto a preparación |
| `orden.estado` | `preparando` | Estamos empacando los productos de tu pedido (ya no admite cambios ni cancelación en envíos) |
| `orden.estado` | `enviada` | Tu pedido ya salió con la paquetería asignada y cuenta con número de guía |
| `orden.estado` | `lista_para_recoger` | Tu pedido ya está disponible en la tienda elegida; tienes 7 días naturales para recogerlo |
| `orden.estado` | `entregada` | Tu pedido fue entregado en la fecha registrada |
| `orden.estado` | `cancelada` | Tu pedido fue cancelado antes de su entrega |
| `orden.estado` | `parcialmente_devuelta` | Devolviste parte de tu pedido y ya te reembolsamos el importe correspondiente |
| `orden.estado` | `devuelta` | Devolviste todas las unidades de tu pedido y ya te reembolsamos el importe correspondiente |
| `pago.forma_pago` | `tarjeta` | Tarjeta de crédito o débito |
| `pago.forma_pago` | `paypal` | Cuenta de PayPal |
| `pago.forma_pago` | `gift_card` | Tarjeta de regalo Wellmart |
| `pago.forma_pago` | `efectivo_tienda` | Pago en efectivo en tienda física |
| `pago.estado` | `pendiente` | El cobro aún no se ha procesado ni confirmado |
| `pago.estado` | `autorizado` | El banco reservó el importe de forma preventiva, pendiente del cobro definitivo |
| `pago.estado` | `capturado` | El pago fue cobrado y confirmado correctamente |
| `pago.estado` | `parcialmente_reembolsado` | Se reembolsó una parte del monto cobrado originalmente (por ejemplo, al devolver solo algunas unidades o cuando no se reembolsa el envío en una devolución por cambio de opinión) |
| `pago.estado` | `reembolsado` | Se devolvió la totalidad del monto cobrado en ese pago |
| `devolucion.motivo` | `producto_defectuoso` | Devolución porque el artículo presentó un defecto de origen o fabricación |
| `devolucion.motivo` | `cambio_de_opinion` | Devolución voluntaria porque decidiste no quedarte con el producto |
| `devolucion.motivo` | `producto_equivocado` | Devolución porque recibiste un artículo diferente al que pediste |
| `devolucion.motivo` | `dano_en_transito` | Devolución porque el producto llegó roto, derramado o dañado durante el transporte |
| `devolucion.estado` | `solicitada` | Tu solicitud de devolución fue registrada y está pendiente de revisión |
| `devolucion.estado` | `aprobada` | Autorizamos tu devolución y el reembolso está pendiente de procesamiento |
| `devolucion.estado` | `rechazada` | La devolución no procedió por no cumplir las condiciones de la política aplicable |
| `devolucion.estado` | `reembolsada` | Concluimos tu devolución y ya emitimos el reembolso al método de pago que usaste |

---

## 11. Observaciones verificadas en los datos y decisiones pendientes

### Observaciones de consistencia con `02-datos-sinteticos.sql`
1. **Inconsistencia de nombre en el código `NUBES15`:** En el pedido `WM-0016` el código `NUBES15` descontó `32.90 MXN` sobre una línea de `329.00 MXN` (`WM-FR-3101`), equivalente a un **10 %** y no a un 15 %. Como los datos reales tienen prioridad, en **H-039** se documenta oficialmente como un beneficio del **10 %** en la línea Bruma Perfumada (categoría Fragancia).
2. **Precio unitario y precio de lista:** Toda línea de pedido, incluidas las de `WM-0001` a `WM-0020`, cobra el precio de lista de su país (`precio_producto.precio_lista`). Lo comprueba la regla «precio unitario igual al de lista» de `05-verificar-datos.sql`. Las tarifas de envío, umbrales y reglas del corpus no dependen de esos precios.

### Decisiones pendientes
- Ninguna decisión pendiente impide generar el corpus actual. Todas las reglas operativas, umbrales y vigencias quedaron definidos dentro de los parámetros permitidos por la especificación.
