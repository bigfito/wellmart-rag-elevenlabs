-- Consultas de solo lectura del copiloto (JdbcClient).
-- En la aplicación los $1 son parámetros (:numeroOrden, :correo, :telefono...).
-- Aquí se preparan para poder explicar el plan con un valor concreto.
-- Los planes de abajo son los del optimizador con el volumen de la demo,
-- sin forzar índices.
--
-- Hay dos grupos, y la diferencia importa:
--   pan_*  Para la pantalla del operador. Traen datos personales (nombre, correo,
--          teléfono, dirección). Su resultado se muestra en pantalla y NO se envía
--          al modelo de lenguaje ni se guarda en MongoDB.
--   cop_*  Para las herramientas del modelo. No traen datos personales: solo datos
--          del pedido. Su resultado sí viaja al modelo y queda en session_event.

DEALLOCATE ALL;

-- =====================================================================
-- Pantalla: identificar al cliente (RF-25)
-- Devuelven al cliente aunque todavía no tenga pedidos.
-- =====================================================================

-- Por correo. Índice: cliente_correo_lower_uk.
PREPARE pan_cliente_por_correo (text) AS
SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
       (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
  FROM retail.v_cliente c
 WHERE lower(c.correo) = lower($1);

EXPLAIN (COSTS OFF) EXECUTE pan_cliente_por_correo('ana.solis@correo.demo');

-- Por teléfono celular. Índice: cliente_telefono_idx. Puede devolver más de uno.
PREPARE pan_cliente_por_telefono (text) AS
SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
       (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
  FROM retail.v_cliente c
 WHERE c.telefono = $1
 ORDER BY c.cliente_id;

EXPLAIN (COSTS OFF) EXECUTE pan_cliente_por_telefono('+525500010001');

-- Por número de cliente. Índice: cliente_pkey.
PREPARE pan_cliente_por_numero (bigint) AS
SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
       (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
  FROM retail.v_cliente c
 WHERE c.cliente_id = $1;

EXPLAIN (COSTS OFF) EXECUTE pan_cliente_por_numero(1);

-- Por nombre o apellido, sin distinguir mayúsculas. Sí distingue acentos.
-- Lee la tabla completa: son 200 clientes. Devuelve como máximo 50.
PREPARE pan_cliente_por_nombre (text) AS
SELECT c.cliente_id, c.nombre, c.apellido, c.correo, c.telefono,
       (SELECT count(*) FROM retail.v_orden_resumen o WHERE o.cliente_id = c.cliente_id) AS pedidos
  FROM retail.v_cliente c
 WHERE (c.nombre || ' ' || c.apellido) ILIKE '%' || $1 || '%'
 ORDER BY c.apellido, c.nombre, c.cliente_id
 LIMIT 50;

EXPLAIN (COSTS OFF) EXECUTE pan_cliente_por_nombre('solís');

-- Por folio de pedido: lleva del folio a su cliente. Índice: orden_numero_uk.
PREPARE pan_cliente_por_folio (text) AS
SELECT cliente_id, nombre, apellido, correo, telefono, numero_orden
  FROM retail.v_orden_resumen
 WHERE numero_orden = $1;

EXPLAIN (COSTS OFF) EXECUTE pan_cliente_por_folio('WM-0010');

-- =====================================================================
-- Pantalla: pedidos del cliente y resumen de un pedido (guía de marca, 13.4)
-- =====================================================================

-- Pedidos de un cliente, del más reciente al más antiguo.
-- Índice: orden_cliente_fecha_idx.
PREPARE pan_pedidos_de_cliente (bigint) AS
SELECT numero_orden, estado, canal, tipo_entrega, fecha_orden, moneda, total,
       unidades_devueltas, unidades_en_devolucion
  FROM retail.v_orden_resumen
 WHERE cliente_id = $1
 ORDER BY fecha_orden DESC;

EXPLAIN (COSTS OFF) EXECUTE pan_pedidos_de_cliente(1);

-- Resumen completo de un pedido del cliente identificado, con dirección de entrega.
-- Exige que el folio pertenezca a ese cliente ($2) para impedir acceso cruzado (PG-03).
-- Índice: orden_numero_uk.
PREPARE pan_resumen_de_pedido (text, bigint) AS
SELECT numero_orden, estado, canal, pais, pais_en, moneda, tipo_entrega, fecha_orden,
       cliente_id, nombre, apellido, correo, telefono,
       tienda_codigo, tienda_nombre, tienda_ciudad,
       envio_linea1, envio_linea2, envio_ciudad, envio_region, envio_codigo_postal, envio_pais, envio_pais_en,
       subtotal, descuento, costo_envio, total, codigo_promocion, pagos,
       paqueteria, numero_guia, fecha_envio, fecha_entrega_estimada, fecha_entrega,
       unidades_devueltas, unidades_en_devolucion, monto_reembolsado
  FROM retail.v_orden_resumen
 WHERE numero_orden = $1
   AND cliente_id = $2;

EXPLAIN (COSTS OFF) EXECUTE pan_resumen_de_pedido('WM-0010', 1);

-- =====================================================================
-- Herramientas del modelo: sin datos personales
-- En todas las consultas de un pedido concreto, $2 (:clienteId) lo fija el backend a
-- partir del cliente identificado en la sesión (nunca el modelo). Si el folio pertenece
-- a otro cliente, la consulta devuelve cero filas (PG-03).
-- =====================================================================

-- Pedido por folio del cliente de la conversación, con fecha_orden para los plazos
-- (ajuste de precio, H-035). Índice: orden_numero_uk.
PREPARE cop_por_numero (text, bigint) AS
SELECT numero_orden, cliente_id, estado, canal, pais, pais_en, moneda, tipo_entrega, fecha_orden,
       tienda_codigo, tienda_nombre, tienda_ciudad,
       subtotal, descuento, costo_envio, total, codigo_promocion, pagos,
       paqueteria, numero_guia, fecha_envio, fecha_entrega_estimada, fecha_entrega,
       unidades_devueltas, unidades_en_devolucion, monto_reembolsado
  FROM retail.v_orden_resumen
 WHERE numero_orden = $1
   AND cliente_id = $2;

EXPLAIN (COSTS OFF) EXECUTE cop_por_numero('WM-0010', 1);

-- Pedidos del cliente de la conversación. Índice: orden_cliente_fecha_idx.
PREPARE cop_pedidos_de_cliente (bigint) AS
SELECT numero_orden, estado, canal, tipo_entrega, fecha_orden, moneda, total
  FROM retail.v_orden_resumen
 WHERE cliente_id = $1
 ORDER BY fecha_orden DESC
 LIMIT 20;

EXPLAIN (COSTS OFF) EXECUTE cop_pedidos_de_cliente(1);

-- ¿Dónde está mi pedido? Índice: orden_numero_uk.
PREPARE cop_envio (text, bigint) AS
SELECT numero_orden, estado, tipo_entrega, paqueteria, numero_guia,
       fecha_orden, fecha_envio, fecha_entrega_estimada, fecha_entrega, costo_envio,
       tienda_nombre, tienda_ciudad
  FROM retail.v_orden_resumen
 WHERE numero_orden = $1
   AND cliente_id = $2;

EXPLAIN (COSTS OFF) EXECUTE cop_envio('WM-0004', 5);

-- Líneas de esa orden (tamaño, precio y descuento). Índice: detalle_orden_producto_uk.
PREPARE cop_lineas (text, bigint) AS
SELECT sku, nombre, nombre_en, linea, linea_en, tamano, tamano_en, cantidad, precio_unitario, descuento, importe
  FROM retail.v_detalle_orden
 WHERE numero_orden = $1
   AND cliente_id = $2
 ORDER BY detalle_orden_id;

EXPLAIN (COSTS OFF) EXECUTE cop_lineas('WM-0010', 1);

-- Devoluciones, incluido el reclamo por defecto. Índices: orden_numero_uk,
-- detalle_orden_producto_uk y devolucion_detalle_idx.
PREPARE cop_devolucion (text, bigint) AS
SELECT devolucion_id, numero_orden, sku, producto, producto_en, cantidad, motivo, estado,
       monto_reembolsado, fecha_solicitud, fecha_resolucion
  FROM retail.v_devolucion
 WHERE numero_orden = $1
   AND cliente_id = $2
 ORDER BY fecha_solicitud;

EXPLAIN (COSTS OFF) EXECUTE cop_devolucion('WM-0008', 9);

-- Formas de pago de la orden. Índice: pago_orden_idx, llegando por orden_numero_uk.
PREPARE cop_pagos (text, bigint) AS
SELECT forma_pago, estado, monto, referencia, pagado_en
  FROM retail.v_pago
 WHERE numero_orden = $1
   AND cliente_id = $2
 ORDER BY pago_id;

EXPLAIN (COSTS OFF) EXECUTE cop_pagos('WM-0010', 1);

-- Precio de lista vigente de un SKU en un país. Índice: producto_sku_uk y precio_producto_pk.
PREPARE cop_precio (text, text) AS
SELECT sku, nombre, nombre_en, linea, linea_en, tamano, tamano_en, peso_gramos, categoria, categoria_en, pais, pais_en, moneda, precio_lista
  FROM retail.v_precio_producto
 WHERE sku = $1
   AND pais = $2;

EXPLAIN (COSTS OFF) EXECUTE cop_precio('WM-CC-2401', 'MX');

-- Catálogo de un país: los 15 productos con su precio. Para preguntas de producto
-- que las FAQs no cubren. Lee precio_producto completo: son 105 filas.
PREPARE cop_catalogo (text) AS
SELECT sku, nombre, nombre_en, linea, linea_en, tamano, tamano_en, peso_gramos, categoria, categoria_en, pais_en, moneda, precio_lista
  FROM retail.v_precio_producto
 WHERE pais = $1
 ORDER BY categoria, linea, nombre;

EXPLAIN (COSTS OFF) EXECUTE cop_catalogo('MX');
