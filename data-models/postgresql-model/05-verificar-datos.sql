-- Coherencia de los pedidos con knowledge-base/hechos-wellmart.md.
-- Cada fila es una regla y el número de violaciones. Todas deben ser 0.
-- Toda línea, incluidos WM-0001 a WM-0020, cobra el precio de lista del país.
-- El peso sale de producto.peso_gramos.
-- Los días se cuentan en la zona de la Ciudad de México (RF-22), igual que en 02 y 02b.

SET TIME ZONE 'America/Mexico_City';

WITH lineas AS (
    SELECT d.orden_id,
           d.producto_id,
           d.detalle_orden_id,
           d.cantidad,
           d.precio_unitario,
           d.descuento,
           p.sku,
           p.linea,
           p.tamano,
           c.nombre AS categoria,
           p.peso_gramos AS gramos,
           c.nombre IN ('Cuidado corporal', 'Fragancia') AS elegible,
           p.linea IN ('Vela de Hogar', 'Difusor de Ambiente') AS fragil
      FROM retail.detalle_orden d
      JOIN retail.producto p ON p.producto_id = d.producto_id
      JOIN retail.categoria c ON c.categoria_id = p.categoria_id
),
pedido AS (
    SELECT o.orden_id, o.numero_orden, o.canal, o.tipo_entrega, o.pais, o.estado,
           o.tienda_id, o.costo_envio, o.codigo_promocion, o.fecha_orden::date AS dia,
           o.fecha_envio, o.fecha_entrega, o.fecha_entrega_estimada, o.paqueteria,
           COALESCE(SUM(l.cantidad), 0) AS unidades,
           COALESCE(SUM(l.cantidad) FILTER (WHERE l.elegible), 0) AS elegibles,
           COALESCE(MIN(l.precio_unitario) FILTER (WHERE l.elegible), 0) AS precio_bonificado,
           COALESCE(SUM(l.cantidad * l.precio_unitario - l.descuento), 0) AS neto,
           COALESCE(SUM(l.cantidad * l.gramos), 0) AS gramos,
           COALESCE(bool_or(l.fragil), false) AS fragil
      FROM retail.orden o
      LEFT JOIN lineas l ON l.orden_id = o.orden_id
     GROUP BY o.orden_id
),
tarifa AS (
    SELECT p.orden_id,
           CASE
               WHEN p.tipo_entrega <> 'envio' THEN 0
               WHEN p.neto >= u.umbral THEN 0
               WHEN p.pais IN ('ES', 'PT') AND (p.fragil OR p.gramos > 300) THEN r.regular
               WHEN p.pais IN ('ES', 'PT') THEN r.ligera
               ELSE f.plana
           END AS esperado
      FROM pedido p
      JOIN (VALUES
          ('MX', 900.00), ('CO', 250000.00), ('PE', 180.00), ('CL', 45000.00),
          ('AR', 65000.00), ('ES', 50.00), ('PT', 50.00)
      ) AS u (pais, umbral) ON u.pais = p.pais
      LEFT JOIN (VALUES
          ('MX', 99.00), ('CO', 12000.00), ('PE', 15.00), ('CL', 3990.00), ('AR', 4500.00)
      ) AS f (pais, plana) ON f.pais = p.pais
      LEFT JOIN (VALUES
          ('ES', 3.95, 4.50), ('PT', 3.95, 4.50)
      ) AS r (pais, ligera, regular) ON r.pais = p.pais
),
pagos AS (
    SELECT orden_id, count(*) AS n, COALESCE(SUM(monto), 0) AS suma,
           count(*) FILTER (WHERE forma_pago = 'gift_card') AS gifts,
           count(*) FILTER (WHERE forma_pago = 'paypal') AS paypals,
           count(*) FILTER (WHERE forma_pago = 'efectivo_tienda') AS efectivos,
           count(*) FILTER (WHERE estado IN ('capturado', 'parcialmente_reembolsado', 'reembolsado') AND pagado_en IS NULL) AS sin_fecha
      FROM retail.pago
     GROUP BY orden_id
),
devs AS (
    SELECT d.orden_id,
           COALESCE(SUM(dv.monto_reembolsado), 0) AS reembolso,
           COALESCE(SUM(dv.cantidad) FILTER (WHERE dv.estado = 'reembolsada'), 0) AS unidades
      FROM retail.detalle_orden d
      LEFT JOIN retail.devolucion dv ON dv.detalle_orden_id = d.detalle_orden_id
     GROUP BY d.orden_id
)
SELECT regla, violaciones
  FROM (
      SELECT 'precio unitario igual al de lista'::text AS regla,
             count(*) AS violaciones
        FROM lineas l
        JOIN retail.orden o ON o.orden_id = l.orden_id
        JOIN retail.precio_producto pp ON pp.producto_id = l.producto_id AND pp.pais = o.pais
       WHERE l.precio_unitario <> pp.precio_lista
      UNION ALL
      SELECT 'descuento solo con codigo',
             count(*)
        FROM lineas l
        JOIN retail.orden o ON o.orden_id = l.orden_id
       WHERE o.codigo_promocion IS NULL
         AND l.descuento <> 0
      UNION ALL
      SELECT 'BIENVENIDA 10 por ciento en cuidado corporal',
             count(*)
        FROM lineas l
        JOIN pedido o ON o.orden_id = l.orden_id
       WHERE o.codigo_promocion = 'BIENVENIDA'
         AND (
             (l.categoria = 'Cuidado corporal' AND l.descuento <> round(l.precio_unitario * l.cantidad * 0.10, 2))
             OR (l.categoria <> 'Cuidado corporal' AND l.descuento <> 0)
             OR o.canal <> 'ecommerce'
             OR o.dia < DATE '2026-01-01' OR o.dia > DATE '2027-12-31'
         )
      UNION ALL
      SELECT 'NUBES15 10 por ciento en bruma',
             count(*)
        FROM lineas l
        JOIN pedido o ON o.orden_id = l.orden_id
       WHERE o.codigo_promocion = 'NUBES15'
         AND (
             (l.linea = 'Bruma Perfumada' AND l.descuento <> round(l.precio_unitario * l.cantidad * 0.10, 2))
             OR (l.linea <> 'Bruma Perfumada' AND l.descuento <> 0)
             OR o.canal <> 'ecommerce'
             OR o.dia < DATE '2026-09-01' OR o.dia > DATE '2027-06-30'
         )
      UNION ALL
      SELECT 'SOL20 solo en su vigencia y lineas',
             count(*)
        FROM lineas l
        JOIN pedido o ON o.orden_id = l.orden_id
       WHERE o.codigo_promocion = 'SOL20'
         AND (
             (l.linea IN ('Gel de Ducha', 'Loción de Manos') AND l.descuento <> round(l.precio_unitario * l.cantidad * 0.20, 2))
             OR (l.linea NOT IN ('Gel de Ducha', 'Loción de Manos') AND l.descuento <> 0)
             OR o.canal <> 'ecommerce'
             OR o.dia < DATE '2026-06-01' OR o.dia > DATE '2026-08-31'
         )
      UNION ALL
      SELECT 'codigo de promocion conocido',
             count(*)
        FROM retail.orden
       WHERE codigo_promocion IS NOT NULL
         AND codigo_promocion NOT IN ('BIENVENIDA', 'NUBES15', 'SOL20', 'TRIO3X2')
      UNION ALL
      SELECT 'costo de envio segun tarifa y umbral',
             count(*)
        FROM pedido p
        JOIN tarifa t ON t.orden_id = p.orden_id
       WHERE p.costo_envio <> t.esperado
      UNION ALL
      SELECT 'pagos suman el total si no esta cancelada',
             count(*)
        FROM pedido p
        JOIN pagos g ON g.orden_id = p.orden_id
       WHERE p.estado <> 'cancelada'
         AND g.suma <> p.neto + p.costo_envio
      UNION ALL
      SELECT 'cada pedido tiene al menos un pago',
             count(*)
        FROM retail.orden o
        LEFT JOIN pagos g ON g.orden_id = o.orden_id
       WHERE g.orden_id IS NULL
      UNION ALL
      SELECT 'dos pagos son gift card mas otro medio',
             count(*)
        FROM pagos g
        JOIN retail.orden o ON o.orden_id = g.orden_id
       WHERE g.n = 2
         AND (g.gifts <> 1 OR g.paypals > 0 OR (o.canal = 'ecommerce' AND g.efectivos > 0))
      UNION ALL
      SELECT 'paypal solo en ecommerce',
             count(*)
        FROM retail.pago p
        JOIN retail.orden o ON o.orden_id = p.orden_id
       WHERE p.forma_pago = 'paypal' AND o.canal <> 'ecommerce'
      UNION ALL
      SELECT 'efectivo solo en pos',
             count(*)
        FROM retail.pago p
        JOIN retail.orden o ON o.orden_id = p.orden_id
       WHERE p.forma_pago = 'efectivo_tienda' AND o.canal <> 'pos'
      UNION ALL
      SELECT 'pos solo en pais con tienda',
             count(*)
        FROM retail.orden
       WHERE canal = 'pos' AND pais IN ('AR', 'PT')
      UNION ALL
      SELECT 'envio ecommerce sin tienda',
             count(*)
        FROM retail.orden
       WHERE canal = 'ecommerce' AND tipo_entrega = 'envio' AND tienda_id IS NOT NULL
      UNION ALL
      SELECT 'paqueteria del pais',
             count(*)
        FROM retail.orden
       WHERE paqueteria IS NOT NULL
         AND paqueteria IS DISTINCT FROM (
             CASE pais
                 WHEN 'MX' THEN 'Centro Envíos'
                 WHEN 'CO' THEN 'Andes Express'
                 WHEN 'PE' THEN 'Andes Express'
                 WHEN 'CL' THEN 'Andes Express'
                 ELSE 'Rio Guía'
             END
         )
      UNION ALL
      SELECT 'formato de guia',
             count(*)
        FROM retail.orden
       WHERE numero_guia IS NOT NULL
         AND numero_guia !~ '^(CE|AE|RG)-[0-9]+$'
      UNION ALL
      SELECT 'devolucion dentro de 30 dias',
             count(*)
        FROM retail.devolucion dv
        JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
        JOIN retail.orden o ON o.orden_id = d.orden_id
       WHERE o.fecha_entrega IS NULL
          OR dv.fecha_solicitud::date > o.fecha_entrega + 30
          OR dv.fecha_solicitud::date < o.fecha_entrega
      UNION ALL
      -- H-030: neto de la línea repartido entre sus unidades. No aplica a una
      -- devolución parcial de un pedido TRIO3X2, que tiene su propia regla.
      SELECT 'reembolso igual al neto de las unidades',
             count(*)
        FROM retail.devolucion dv
        JOIN lineas l ON l.detalle_orden_id = dv.detalle_orden_id
        JOIN pedido o ON o.orden_id = l.orden_id
        JOIN devs v ON v.orden_id = o.orden_id
       WHERE dv.estado = 'reembolsada'
         AND (o.codigo_promocion IS DISTINCT FROM 'TRIO3X2' OR v.unidades = o.unidades)
         AND dv.monto_reembolsado <> round((l.cantidad * l.precio_unitario - l.descuento) * dv.cantidad / l.cantidad, 2)
      UNION ALL
      -- H-036: devolución parcial en TRIO3X2. La unidad bonificada no genera reembolso.
      -- Una unidad pagada se reembolsa a su precio; por cambio de opinión, si quedan
      -- menos de 3 unidades elegibles, se descuenta el precio de la unidad bonificada.
      SELECT 'reembolso parcial en TRIO3X2',
             count(*)
        FROM retail.devolucion dv
        JOIN lineas l ON l.detalle_orden_id = dv.detalle_orden_id
        JOIN pedido o ON o.orden_id = l.orden_id
        JOIN devs v ON v.orden_id = o.orden_id
       WHERE dv.estado = 'reembolsada'
         AND o.codigo_promocion = 'TRIO3X2'
         AND v.unidades < o.unidades
         AND (
             dv.cantidad <> 1
             OR dv.monto_reembolsado <> CASE
                 WHEN l.descuento > 0 AND l.cantidad = 1 THEN 0
                 WHEN dv.motivo = 'cambio_de_opinion' AND l.elegible AND o.elegibles - 1 < 3
                     THEN l.precio_unitario - o.precio_bonificado
                 ELSE l.precio_unitario
             END
         )
      UNION ALL
      SELECT 'hay devolucion parcial en TRIO3X2',
             CASE WHEN count(*) = 0 THEN 1 ELSE 0 END
        FROM retail.devolucion dv
        JOIN lineas l ON l.detalle_orden_id = dv.detalle_orden_id
        JOIN pedido o ON o.orden_id = l.orden_id
        JOIN devs v ON v.orden_id = o.orden_id
       WHERE dv.estado = 'reembolsada'
         AND o.codigo_promocion = 'TRIO3X2'
         AND v.unidades < o.unidades
      UNION ALL
      -- H-061: el pedido cambia de estado solo con devoluciones reembolsadas.
      SELECT 'estado del pedido segun unidades reembolsadas',
             count(*)
        FROM pedido o
        JOIN devs v ON v.orden_id = o.orden_id
       WHERE (v.unidades = 0 AND o.estado IN ('parcialmente_devuelta', 'devuelta'))
          OR (v.unidades > 0 AND v.unidades < o.unidades AND o.estado <> 'parcialmente_devuelta')
          OR (v.unidades > 0 AND v.unidades = o.unidades AND o.estado <> 'devuelta')
      UNION ALL
      -- H-027: solo un cambio de opinión puede rechazarse.
      SELECT 'rechazo solo en cambio de opinion',
             count(*)
        FROM retail.devolucion
       WHERE estado = 'rechazada' AND motivo <> 'cambio_de_opinion'
      UNION ALL
      -- H-034: con tarjeta de regalo y otro medio, el reembolso parcial va primero al otro medio.
      SELECT 'reembolso parcial primero al medio que no es gift card',
             count(*)
        FROM retail.pago g
        JOIN retail.pago otro ON otro.orden_id = g.orden_id AND otro.forma_pago <> 'gift_card'
        JOIN devs v ON v.orden_id = g.orden_id
       WHERE g.forma_pago = 'gift_card'
         AND (
             (v.reembolso <= otro.monto AND g.estado <> 'capturado')
             OR (v.reembolso > 0 AND v.reembolso < otro.monto AND otro.estado <> 'parcialmente_reembolsado')
             OR (v.reembolso >= otro.monto AND otro.estado <> 'reembolsado')
         )
         AND EXISTS (SELECT 1 FROM retail.orden o WHERE o.orden_id = g.orden_id AND o.estado <> 'cancelada')
      UNION ALL
      SELECT 'hay devolucion reembolsada en pedido de dos pagos',
             CASE WHEN count(*) = 0 THEN 1 ELSE 0 END
        FROM pagos g
        JOIN devs v ON v.orden_id = g.orden_id
       WHERE g.n = 2 AND v.reembolso > 0
      UNION ALL
      -- H-010 y H-021: en tienda se cobra en caja.
      SELECT 'pago en tienda nunca pendiente ni autorizado',
             count(*)
        FROM retail.pago p
        JOIN retail.orden o ON o.orden_id = p.orden_id
       WHERE o.canal = 'pos' AND p.estado IN ('pendiente', 'autorizado')
      UNION ALL
      SELECT 'pedido de tienda nunca en recibida',
             count(*)
        FROM retail.orden
       WHERE canal = 'pos' AND estado = 'recibida'
      UNION ALL
      SELECT 'referencia del cobro segun medio y canal',
             count(*)
        FROM retail.pago p
        JOIN retail.orden o ON o.orden_id = p.orden_id
       WHERE p.referencia IS NOT NULL
         AND p.referencia NOT LIKE CASE
                 WHEN p.forma_pago = 'gift_card' THEN 'GC-%'
                 WHEN o.canal = 'pos' THEN 'POS-%'
                 ELSE 'AUT-%'
             END
      UNION ALL
      -- H-056: las tiendas abren de 11:00 a 20:00.
      SELECT 'venta en tienda dentro del horario',
             count(*)
        FROM retail.orden
       WHERE canal = 'pos'
         AND fecha_orden::time NOT BETWEEN time '11:00' AND time '19:59:59'
      UNION ALL
      SELECT 'ninguna fecha en el futuro',
             count(*)
        FROM retail.orden
       WHERE fecha_orden > now()
          OR fecha_envio > current_date
          OR fecha_entrega > current_date
      UNION ALL
      -- H-018 y H-020: envío de 2 a 8 días, recogida de 0 a 2 días y mostrador el mismo día.
      SELECT 'entrega estimada segun tipo de entrega',
             count(*)
        FROM pedido o
       WHERE o.fecha_entrega_estimada IS NULL
          OR (o.tipo_entrega = 'envio' AND o.fecha_entrega_estimada - o.dia NOT BETWEEN 2 AND 8)
          OR (o.tipo_entrega = 'recogida' AND o.fecha_entrega_estimada - o.dia NOT BETWEEN 0 AND 2)
          OR (o.tipo_entrega = 'mostrador' AND o.fecha_entrega_estimada <> o.dia)
      UNION ALL
      SELECT 'folios del volumen en orden cronologico',
             count(*)
        FROM (
            SELECT fecha_orden, lag(fecha_orden) OVER (ORDER BY numero_orden) AS anterior
              FROM retail.orden
             WHERE numero_orden >= 'WM-0036'
        ) AS f
       WHERE f.fecha_orden < f.anterior
      UNION ALL
      SELECT 'casos curados de TRIO3X2 y SOL20',
             2 - count(DISTINCT codigo_promocion)
        FROM retail.orden
       WHERE numero_orden < 'WM-0036'
         AND codigo_promocion IN ('TRIO3X2', 'SOL20')
      UNION ALL
      SELECT 'reembolso cero si no esta reembolsada',
             count(*)
        FROM retail.devolucion
       WHERE estado <> 'reembolsada' AND monto_reembolsado <> 0
      UNION ALL
      SELECT 'pago capturado o reembolsado con fecha',
             count(*)
        FROM pagos
       WHERE sin_fecha <> 0
      UNION ALL
      SELECT 'BIENVENIDA un solo uso por cliente',
             count(*)
        FROM (
            SELECT cliente_id
              FROM retail.orden
             WHERE codigo_promocion = 'BIENVENIDA'
             GROUP BY cliente_id
            HAVING count(*) > 1
        ) AS repetido
      UNION ALL
      SELECT 'TRIO3X2 bonifica una unidad del mas barato',
             count(*)
        FROM pedido o
       WHERE o.codigo_promocion = 'TRIO3X2'
         AND (
             o.dia < DATE '2026-10-01' OR o.dia > DATE '2027-05-31'
             OR (
                 SELECT COALESCE(SUM(d.cantidad), 0)
                   FROM retail.detalle_orden d
                   JOIN retail.producto p ON p.producto_id = d.producto_id
                   JOIN retail.categoria c ON c.categoria_id = p.categoria_id
                  WHERE d.orden_id = o.orden_id
                    AND c.nombre IN ('Cuidado corporal', 'Fragancia')
             ) < 3
             OR (
                 SELECT count(*)
                   FROM retail.detalle_orden d
                  WHERE d.orden_id = o.orden_id
                    AND d.descuento <> 0
             ) <> 1
             OR EXISTS (
                 SELECT 1
                   FROM retail.detalle_orden d
                   JOIN retail.producto p ON p.producto_id = d.producto_id
                   JOIN retail.categoria c ON c.categoria_id = p.categoria_id
                  WHERE d.orden_id = o.orden_id
                    AND d.descuento <> 0
                    AND (
                        c.nombre NOT IN ('Cuidado corporal', 'Fragancia')
                        OR d.descuento <> d.precio_unitario
                        OR d.precio_unitario <> (
                            SELECT min(d2.precio_unitario)
                              FROM retail.detalle_orden d2
                              JOIN retail.producto p2 ON p2.producto_id = d2.producto_id
                              JOIN retail.categoria c2 ON c2.categoria_id = p2.categoria_id
                             WHERE d2.orden_id = o.orden_id
                               AND c2.nombre IN ('Cuidado corporal', 'Fragancia')
                        )
                    )
             )
         )
      UNION ALL
      SELECT 'hay pedidos TRIO3X2',
             CASE WHEN count(*) = 0 THEN 1 ELSE 0 END
        FROM retail.orden
       WHERE numero_orden >= 'WM-0036'
         AND codigo_promocion = 'TRIO3X2'
      UNION ALL
      SELECT 'trio faltante dentro de vigencia',
             count(*)
        FROM pedido o
       WHERE o.dia BETWEEN DATE '2026-10-01' AND DATE '2027-05-31'
         AND COALESCE(o.codigo_promocion, '') NOT IN ('BIENVENIDA', 'NUBES15', 'SOL20', 'TRIO3X2')
         AND (
             SELECT COALESCE(SUM(d.cantidad), 0)
               FROM retail.detalle_orden d
               JOIN retail.producto p ON p.producto_id = d.producto_id
               JOIN retail.categoria c ON c.categoria_id = p.categoria_id
              WHERE d.orden_id = o.orden_id
                AND c.nombre IN ('Cuidado corporal', 'Fragancia')
         ) >= 3
      UNION ALL
      SELECT 'sku vendido en cada pais y canal',
             count(*)
        FROM retail.producto p
        CROSS JOIN retail.pais pa
        CROSS JOIN (VALUES ('ecommerce'), ('pos')) AS c (canal)
       WHERE NOT (c.canal = 'pos' AND pa.codigo IN ('AR', 'PT'))
         AND NOT EXISTS (
             SELECT 1
               FROM retail.detalle_orden d
               JOIN retail.orden o ON o.orden_id = d.orden_id
              WHERE o.numero_orden >= 'WM-0036'
                AND o.pais = pa.codigo
                AND o.canal = c.canal
                AND d.producto_id = p.producto_id
         )
      UNION ALL
      SELECT 'canastas distintas en volumen',
             CASE WHEN count(DISTINCT canasta) >= 30 THEN 0 ELSE 1 END
        FROM (
            SELECT string_agg(p.sku, ',' ORDER BY p.sku) AS canasta
              FROM retail.detalle_orden d
              JOIN retail.producto p ON p.producto_id = d.producto_id
              JOIN retail.orden o ON o.orden_id = d.orden_id
             WHERE o.numero_orden >= 'WM-0036'
             GROUP BY d.orden_id
        ) AS canastas
      UNION ALL
      SELECT 'cancelada con pago capturado',
             count(*)
        FROM retail.orden o
        JOIN retail.pago p ON p.orden_id = o.orden_id
       WHERE o.estado = 'cancelada'
         AND p.estado = 'capturado'
      UNION ALL
      SELECT 'mostrador en estado imposible',
             count(*)
        FROM retail.orden
       WHERE tipo_entrega = 'mostrador'
         AND (
             estado IN ('recibida', 'preparando', 'enviada', 'lista_para_recoger')
             OR (estado = 'pagada' AND fecha_entrega IS NOT NULL)
         )
      UNION ALL
      SELECT 'pedido anterior al alta del cliente',
             count(*)
        FROM retail.orden o
        JOIN retail.cliente c ON c.cliente_id = o.cliente_id
       WHERE o.fecha_orden < c.creado_en
      UNION ALL
      SELECT 'enviada fuera de 2 a 8 dias o con retraso largo',
             count(*)
        FROM retail.orden
       WHERE estado = 'enviada'
         AND (
             fecha_entrega_estimada IS NULL
             OR (fecha_entrega_estimada - fecha_orden::date) NOT BETWEEN 2 AND 8
             OR (current_date - fecha_entrega_estimada) > 6
         )
      UNION ALL
      SELECT 'hay retrasos de 1 a 6 dias',
             CASE
                 WHEN count(*) BETWEEN 6 AND 14 THEN 0
                 ELSE 1
             END
        FROM retail.orden
       WHERE estado = 'enviada'
         AND (current_date - fecha_entrega_estimada) BETWEEN 1 AND 6
      UNION ALL
      SELECT 'motivos de devolucion en volumen',
             4 - count(DISTINCT dv.motivo)
        FROM retail.devolucion dv
        JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
        JOIN retail.orden o ON o.orden_id = d.orden_id
       WHERE o.numero_orden >= 'WM-0036'
      UNION ALL
      SELECT 'estados de devolucion en volumen',
             4 - count(DISTINCT dv.estado)
        FROM retail.devolucion dv
        JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
        JOIN retail.orden o ON o.orden_id = d.orden_id
       WHERE o.numero_orden >= 'WM-0036'
      UNION ALL
      -- H-034: una devolución abierta se resuelve en 1 a 3 días. El volumen deja a
      -- propósito 2 atrasadas (de 4 a 8 días), para probar el escalamiento. Las de los
      -- casos curados (WM-0022 y WM-0023) están dentro del plazo.
      SELECT 'devolucion abierta resuelta en 3 dias',
             (
                 SELECT count(*)
                   FROM retail.devolucion dv
                  WHERE dv.estado IN ('solicitada', 'aprobada')
                    AND (current_date - dv.fecha_solicitud::date) NOT BETWEEN 0 AND 8
             )
             + (
                 SELECT GREATEST(count(*) - 2, 0)
                   FROM retail.devolucion dv
                  WHERE dv.estado IN ('solicitada', 'aprobada')
                    AND (current_date - dv.fecha_solicitud::date) BETWEEN 4 AND 8
             )
             + (
                 SELECT count(*)
                   FROM retail.devolucion dv
                   JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
                   JOIN retail.orden o ON o.orden_id = d.orden_id
                  WHERE o.numero_orden < 'WM-0036'
                    AND dv.estado IN ('solicitada', 'aprobada')
                    AND (current_date - dv.fecha_solicitud::date) > 3
             )
      UNION ALL
      SELECT 'mayoria de devoluciones reembolsadas',
             CASE
                 WHEN count(*) FILTER (WHERE dv.estado = 'reembolsada') * 2 > count(*) THEN 0
                 ELSE 1
             END
        FROM retail.devolucion dv
        JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
        JOIN retail.orden o ON o.orden_id = d.orden_id
       WHERE o.numero_orden >= 'WM-0036'
      UNION ALL
      SELECT 'una direccion predeterminada por cliente',
             count(*)
        FROM (
            SELECT c.cliente_id
              FROM retail.cliente c
              LEFT JOIN retail.direccion d ON d.cliente_id = c.cliente_id AND d.es_predeterminada
             GROUP BY c.cliente_id
            HAVING count(d.direccion_id) <> 1
        ) AS mal
  ) AS reglas
 ORDER BY regla;


-- E6: cobertura bilingüe de catálogos y exposición de las columnas _en en vistas.
WITH esperadas (vista, columna) AS (
    VALUES
        ('v_detalle_orden', 'nombre_en'),
        ('v_detalle_orden', 'linea_en'),
        ('v_detalle_orden', 'tamano_en'),
        ('v_devolucion', 'producto_en'),
        ('v_orden_resumen', 'pais_en'),
        ('v_orden_resumen', 'envio_pais_en'),
        ('v_precio_producto', 'categoria_en'),
        ('v_precio_producto', 'pais_en'),
        ('v_precio_producto', 'nombre_en'),
        ('v_precio_producto', 'linea_en'),
        ('v_precio_producto', 'tamano_en')
)
SELECT 'columnas _en presentes en vistas'::text AS regla,
       count(*) AS violaciones
  FROM esperadas e
 WHERE NOT EXISTS (
     SELECT 1
       FROM information_schema.columns c
      WHERE c.table_schema = 'retail'
        AND c.table_name = e.vista
        AND c.column_name = e.columna
 )
UNION ALL
SELECT 'pais nombre_en completo y unico',
       (SELECT count(*) FROM retail.pais WHERE btrim(nombre_en) = '')
       + (SELECT count(*) FROM (SELECT nombre_en FROM retail.pais GROUP BY nombre_en HAVING count(*) > 1) repetidos)
       + (SELECT CASE WHEN count(*) = 7 THEN 0 ELSE 1 END FROM retail.pais)
UNION ALL
SELECT 'categoria nombre_en completo y unico',
       (SELECT count(*) FROM retail.categoria WHERE btrim(nombre_en) = '')
       + (SELECT count(*) FROM (SELECT nombre_en FROM retail.categoria GROUP BY nombre_en HAVING count(*) > 1) repetidas)
       + (SELECT CASE WHEN count(*) = 3 THEN 0 ELSE 1 END FROM retail.categoria)
UNION ALL
SELECT 'producto columnas _en completas',
       (SELECT count(*)
          FROM retail.producto
         WHERE btrim(nombre_en) = '' OR btrim(linea_en) = '' OR btrim(tamano_en) = '')
       + (SELECT CASE WHEN count(*) = 15 THEN 0 ELSE 1 END FROM retail.producto)
UNION ALL
SELECT 'vistas accesibles solo lectura para wellmart_copilot',
       CASE WHEN count(DISTINCT table_name) = 6 THEN 0 ELSE 1 END
  FROM information_schema.role_table_grants
 WHERE grantee = 'wellmart_copilot'
   AND table_schema = 'retail'
   AND table_name IN (
       'v_cliente', 'v_orden_resumen', 'v_detalle_orden',
       'v_pago', 'v_devolucion', 'v_precio_producto'
   )
   AND privilege_type = 'SELECT'
UNION ALL
SELECT 'wellmart_copilot sin escritura ni acceso a tablas base',
       (
           SELECT count(*)
             FROM information_schema.role_table_grants
            WHERE grantee = 'wellmart_copilot'
              AND table_schema = 'retail'
              AND table_name NOT IN (
                  'v_cliente', 'v_orden_resumen', 'v_detalle_orden',
                  'v_pago', 'v_devolucion', 'v_precio_producto'
              )
       )
       + (
           SELECT count(*)
             FROM information_schema.role_table_grants
            WHERE grantee = 'wellmart_copilot'
              AND table_schema = 'retail'
              AND privilege_type IN ('INSERT', 'UPDATE', 'DELETE', 'TRUNCATE', 'TRIGGER', 'REFERENCES')
       )
 ORDER BY regla;
