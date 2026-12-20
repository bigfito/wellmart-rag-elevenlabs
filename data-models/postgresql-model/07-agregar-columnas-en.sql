-- Migración incremental e idempotente de E6: catálogo bilingüe ES/EN.
-- Añade y puebla las columnas _en y reemplaza solo las vistas; no borra ni altera pedidos.
-- Reejecutable sobre una base existente. No requiere recrear_esquema=si.

\set ON_ERROR_STOP on

BEGIN;

ALTER TABLE retail.pais ADD COLUMN IF NOT EXISTS nombre_en text;
UPDATE retail.pais SET nombre_en = CASE codigo
    WHEN 'MX' THEN 'Mexico'
    WHEN 'CO' THEN 'Colombia'
    WHEN 'PE' THEN 'Peru'
    WHEN 'CL' THEN 'Chile'
    WHEN 'AR' THEN 'Argentina'
    WHEN 'ES' THEN 'Spain'
    WHEN 'PT' THEN 'Portugal'
    ELSE nombre
END
WHERE nombre_en IS NULL OR nombre_en = '';
ALTER TABLE retail.pais ALTER COLUMN nombre_en SET NOT NULL;

ALTER TABLE retail.categoria ADD COLUMN IF NOT EXISTS nombre_en text;
UPDATE retail.categoria SET nombre_en = CASE nombre
    WHEN 'Cuidado corporal' THEN 'Body Care'
    WHEN 'Fragancia' THEN 'Fragrance'
    WHEN 'Hogar' THEN 'Home'
    ELSE nombre
END
WHERE nombre_en IS NULL OR nombre_en = '';
ALTER TABLE retail.categoria ALTER COLUMN nombre_en SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS categoria_nombre_en_uk ON retail.categoria (nombre_en);

ALTER TABLE retail.producto ADD COLUMN IF NOT EXISTS nombre_en text;
ALTER TABLE retail.producto ADD COLUMN IF NOT EXISTS linea_en text;
ALTER TABLE retail.producto ADD COLUMN IF NOT EXISTS tamano_en text;

UPDATE retail.producto SET
    nombre_en = CASE sku
        WHEN 'WM-CC-2401' THEN 'Orange Blossom Moon'
        WHEN 'WM-CC-2402' THEN 'Night Cedar'
        WHEN 'WM-CC-2403' THEN 'Salty Tide'
        WHEN 'WM-CC-2404' THEN 'Fig Garden'
        WHEN 'WM-CC-2405' THEN 'Orange Blossom'
        WHEN 'WM-FR-3101' THEN 'Market Amber'
        WHEN 'WM-FR-3102' THEN 'Andean White Tea'
        WHEN 'WM-FR-3103' THEN 'Patio Rose'
        WHEN 'WM-FR-3104' THEN 'Lisbon Citrus'
        WHEN 'WM-FR-3105' THEN 'Pine Forest'
        WHEN 'WM-HG-4201' THEN 'Cloud Vanilla'
        WHEN 'WM-HG-4202' THEN 'Clean Linen'
        WHEN 'WM-HG-4203' THEN 'Olive Wood'
        WHEN 'WM-HG-4204' THEN 'Jungle Cacao'
        WHEN 'WM-HG-4205' THEN 'Cotton Blossom'
        ELSE nombre
    END,
    linea_en = CASE linea
        WHEN 'Crema Corporal Seda' THEN 'Silk Body Cream'
        WHEN 'Gel de Ducha' THEN 'Shower Gel'
        WHEN 'Loción de Manos' THEN 'Hand Lotion'
        WHEN 'Bálsamo' THEN 'Balm'
        WHEN 'Bruma Perfumada' THEN 'Perfumed Mist'
        WHEN 'Vela de Hogar' THEN 'Home Candle'
        WHEN 'Difusor de Ambiente' THEN 'Room Diffuser'
        WHEN 'Sachet de Cajón' THEN 'Drawer Sachet'
        ELSE linea
    END,
    tamano_en = CASE
        WHEN tamano = '3 piezas' THEN '3 pieces'
        ELSE tamano
    END
WHERE nombre_en IS NULL OR nombre_en = ''
   OR linea_en IS NULL OR linea_en = ''
   OR tamano_en IS NULL OR tamano_en = '';

ALTER TABLE retail.producto ALTER COLUMN nombre_en SET NOT NULL;
ALTER TABLE retail.producto ALTER COLUMN linea_en SET NOT NULL;
ALTER TABLE retail.producto ALTER COLUMN tamano_en SET NOT NULL;

-- Las columnas nuevas se agregan al final de cada SELECT para conservar los nombres
-- y el orden de las columnas existentes y permitir CREATE OR REPLACE VIEW.
CREATE OR REPLACE VIEW retail.v_detalle_orden
WITH (security_invoker = false) AS
SELECT
    d.detalle_orden_id,
    d.orden_id,
    o.numero_orden,
    o.cliente_id,
    d.producto_id,
    p.sku,
    p.nombre,
    p.linea,
    p.tamano,
    d.cantidad,
    d.precio_unitario,
    d.descuento,
    (d.cantidad * d.precio_unitario) - d.descuento AS importe,
    p.nombre_en,
    p.linea_en,
    p.tamano_en
  FROM retail.detalle_orden d
  JOIN retail.orden o ON o.orden_id = d.orden_id
  JOIN retail.producto p ON p.producto_id = d.producto_id;

CREATE OR REPLACE VIEW retail.v_devolucion
WITH (security_invoker = false) AS
SELECT
    dv.devolucion_id,
    d.orden_id,
    o.numero_orden,
    o.cliente_id,
    d.detalle_orden_id,
    p.sku,
    p.nombre AS producto,
    dv.cantidad,
    dv.motivo,
    dv.estado,
    dv.monto_reembolsado,
    dv.fecha_solicitud,
    dv.fecha_resolucion,
    p.nombre_en AS producto_en
  FROM retail.devolucion dv
  JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
  JOIN retail.orden o ON o.orden_id = d.orden_id
  JOIN retail.producto p ON p.producto_id = d.producto_id;

CREATE OR REPLACE VIEW retail.v_orden_resumen
WITH (security_invoker = false) AS
SELECT
    o.orden_id,
    o.numero_orden,
    o.estado,
    o.canal,
    o.pais,
    o.moneda,
    o.tipo_entrega,
    o.tienda_id,
    t.codigo AS tienda_codigo,
    t.nombre AS tienda_nombre,
    t.ciudad AS tienda_ciudad,
    t.pais AS tienda_pais,
    o.codigo_promocion,
    o.fecha_orden,
    o.fecha_envio,
    o.paqueteria,
    o.numero_guia,
    o.fecha_entrega_estimada,
    o.fecha_entrega,
    o.costo_envio,
    o.envio_linea1,
    o.envio_linea2,
    o.envio_ciudad,
    o.envio_region,
    o.envio_codigo_postal,
    o.envio_pais,
    c.cliente_id,
    c.nombre,
    c.apellido,
    c.correo,
    c.telefono,
    lin.subtotal,
    lin.descuento,
    lin.subtotal - lin.descuento + o.costo_envio AS total,
    dev.unidades_devueltas,
    dev.unidades_en_devolucion,
    dev.monto_reembolsado,
    pag.pagos,
    po.nombre_en AS pais_en,
    pe.nombre_en AS envio_pais_en
  FROM retail.orden o
  JOIN retail.cliente c ON c.cliente_id = o.cliente_id
  JOIN retail.pais po ON po.codigo = o.pais
  LEFT JOIN retail.pais pe ON pe.codigo = o.envio_pais
  LEFT JOIN retail.tienda t ON t.tienda_id = o.tienda_id
  LEFT JOIN LATERAL (
      SELECT
          COALESCE(SUM(d.cantidad * d.precio_unitario), 0) AS subtotal,
          COALESCE(SUM(d.descuento), 0) AS descuento
        FROM retail.detalle_orden d
       WHERE d.orden_id = o.orden_id
  ) lin ON true
  LEFT JOIN LATERAL (
      SELECT
          COALESCE(SUM(dv.cantidad) FILTER (WHERE dv.estado = 'reembolsada'), 0) AS unidades_devueltas,
          COALESCE(SUM(dv.cantidad) FILTER (WHERE dv.estado IN ('solicitada', 'aprobada')), 0) AS unidades_en_devolucion,
          COALESCE(SUM(dv.monto_reembolsado), 0) AS monto_reembolsado
        FROM retail.devolucion dv
        JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
       WHERE d.orden_id = o.orden_id
  ) dev ON true
  LEFT JOIN LATERAL (
      SELECT string_agg(
                 p.forma_pago || ' ' || p.estado || ' ' || p.monto::text,
                 ', ' ORDER BY p.pago_id
             ) AS pagos
        FROM retail.pago p
       WHERE p.orden_id = o.orden_id
  ) pag ON true;

CREATE OR REPLACE VIEW retail.v_precio_producto
WITH (security_invoker = false) AS
SELECT
    p.sku,
    p.nombre,
    p.linea,
    p.tamano,
    p.peso_gramos,
    c.nombre AS categoria,
    pp.pais,
    pa.moneda,
    pp.precio_lista,
    c.nombre_en AS categoria_en,
    pa.nombre_en AS pais_en,
    p.nombre_en,
    p.linea_en,
    p.tamano_en
  FROM retail.precio_producto pp
  JOIN retail.producto p ON p.producto_id = pp.producto_id
  JOIN retail.categoria c ON c.categoria_id = p.categoria_id
  JOIN retail.pais pa ON pa.codigo = pp.pais
 WHERE p.activo;

-- CREATE OR REPLACE VIEW conserva los grants; se reafirma el contrato de solo lectura.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'wellmart_copilot') THEN
        REVOKE ALL ON ALL TABLES IN SCHEMA retail FROM wellmart_copilot;
        GRANT SELECT ON
            retail.v_cliente,
            retail.v_orden_resumen,
            retail.v_detalle_orden,
            retail.v_pago,
            retail.v_devolucion,
            retail.v_precio_producto
        TO wellmart_copilot;
    END IF;
END
$$;

COMMIT;
