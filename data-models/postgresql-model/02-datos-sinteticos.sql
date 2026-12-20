-- Datos sintéticos de Wellmart. Ningún nombre, SKU o folio es de una marca real.
-- Reejecutable sobre el esquema retail ya creado por 01-esquema.sql.
-- Las fechas salen de current_date para que el conjunto siga siendo reciente.
-- El pedido entregado hace 4 días queda dentro de un plazo de devolución de 30 días.
-- Ese plazo no es una regla de la base: solo ubica este dato.
-- "Hoy" es el día de la Ciudad de México (RF-22), sin importar la zona del servidor.
-- Los códigos BIENVENIDA, NUBES15 y TRIO3X2 tienen vigencia fija: este script deja
-- datos coherentes si se carga entre el 2026-10-16 y el 2027-05-31.
-- 05-verificar-datos.sql avisa si se carga fuera de ese periodo.

BEGIN;

SET LOCAL TIME ZONE 'America/Mexico_City';

TRUNCATE
    retail.devolucion,
    retail.pago,
    retail.detalle_orden,
    retail.orden,
    retail.direccion,
    retail.cliente,
    retail.precio_producto,
    retail.producto,
    retail.categoria,
    retail.tienda,
    retail.pais
RESTART IDENTITY CASCADE;

INSERT INTO retail.pais (codigo, nombre, nombre_en, moneda) VALUES
    ('MX', 'México', 'Mexico', 'MXN'),
    ('CO', 'Colombia', 'Colombia', 'COP'),
    ('PE', 'Perú', 'Peru', 'PEN'),
    ('CL', 'Chile', 'Chile', 'CLP'),
    ('AR', 'Argentina', 'Argentina', 'ARS'),
    ('ES', 'España', 'Spain', 'EUR'),
    ('PT', 'Portugal', 'Portugal', 'EUR');

INSERT INTO retail.tienda (codigo, nombre, pais, ciudad) VALUES
    ('WM-MX-REF', 'Wellmart Reforma', 'MX', 'Ciudad de México'),
    ('WM-CO-CHA', 'Wellmart Chapinero', 'CO', 'Bogotá'),
    ('WM-PE-MIR', 'Wellmart Miraflores', 'PE', 'Lima'),
    ('WM-CL-PRO', 'Wellmart Providencia', 'CL', 'Santiago'),
    ('WM-ES-SAL', 'Wellmart Salamanca', 'ES', 'Madrid');

INSERT INTO retail.categoria (nombre, nombre_en) VALUES
    ('Cuidado corporal', 'Body Care'),
    ('Fragancia', 'Fragrance'),
    ('Hogar', 'Home');

-- peso_gramos: 1 ml cuenta como 1 g; el sachet de 3 piezas cuenta 90 g (H-015).
INSERT INTO retail.producto (categoria_id, sku, nombre, nombre_en, linea, linea_en, tamano, tamano_en, peso_gramos) VALUES
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Cuidado corporal'), 'WM-CC-2401', 'Luna de Azahar', 'Orange Blossom Moon', 'Crema Corporal Seda', 'Silk Body Cream', '226 g', '226 g', 226),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Cuidado corporal'), 'WM-CC-2402', 'Cedro Nocturno', 'Night Cedar', 'Crema Corporal Seda', 'Silk Body Cream', '226 g', '226 g', 226),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Cuidado corporal'), 'WM-CC-2403', 'Marea Salada', 'Salty Tide', 'Gel de Ducha', 'Shower Gel', '295 ml', '295 ml', 295),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Cuidado corporal'), 'WM-CC-2404', 'Jardín de Higo', 'Fig Garden', 'Loción de Manos', 'Hand Lotion', '88 ml', '88 ml', 88),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Cuidado corporal'), 'WM-CC-2405', 'Naranja en Flor', 'Orange Blossom', 'Bálsamo', 'Balm', '15 g', '15 g', 15),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Fragancia'), 'WM-FR-3101', 'Ámbar de Mercado', 'Market Amber', 'Bruma Perfumada', 'Perfumed Mist', '236 ml', '236 ml', 236),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Fragancia'), 'WM-FR-3102', 'Té Blanco Andino', 'Andean White Tea', 'Bruma Perfumada', 'Perfumed Mist', '236 ml', '236 ml', 236),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Fragancia'), 'WM-FR-3103', 'Rosa de Patio', 'Patio Rose', 'Bruma Perfumada', 'Perfumed Mist', '236 ml', '236 ml', 236),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Fragancia'), 'WM-FR-3104', 'Cítricos de Lisboa', 'Lisbon Citrus', 'Bruma Perfumada', 'Perfumed Mist', '100 ml', '100 ml', 100),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Fragancia'), 'WM-FR-3105', 'Bosque de Pino', 'Pine Forest', 'Bruma Perfumada', 'Perfumed Mist', '236 ml', '236 ml', 236),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Hogar'), 'WM-HG-4201', 'Vainilla de Nube', 'Cloud Vanilla', 'Vela de Hogar', 'Home Candle', '411 g', '411 g', 411),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Hogar'), 'WM-HG-4202', 'Lino Limpio', 'Clean Linen', 'Vela de Hogar', 'Home Candle', '411 g', '411 g', 411),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Hogar'), 'WM-HG-4203', 'Madera de Olivo', 'Olive Wood', 'Difusor de Ambiente', 'Room Diffuser', '100 ml', '100 ml', 100),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Hogar'), 'WM-HG-4204', 'Cacao de Selva', 'Jungle Cacao', 'Difusor de Ambiente', 'Room Diffuser', '100 ml', '100 ml', 100),
    ((SELECT categoria_id FROM retail.categoria WHERE nombre = 'Hogar'), 'WM-HG-4205', 'Flor de Algodón', 'Cotton Blossom', 'Sachet de Cajón', 'Drawer Sachet', '3 piezas', '3 pieces', 90);

-- Precio de lista explícito por país. Sale del precio de México por un cociente,
-- con redondeo comercial: COP al millar, CLP a la decena, ARS a la centena,
-- PEN y EUR al décimo.
-- Cocientes: CO 270.52, PE 0.313, CL 58.7, AR 71.5, ES y PT 0.0633.
-- Dos productos de la misma línea y tamaño cuestan lo mismo dentro de un país,
-- para que el cambio directo de fragancia de H-033 sea posible.
-- España y Portugal comparten moneda y precio.
INSERT INTO retail.precio_producto (producto_id, pais, precio_lista)
SELECT p.producto_id, v.pais, v.precio_lista
  FROM retail.producto p
  JOIN (
      VALUES
          ('WM-CC-2401', 'MX', 349.00),
          ('WM-CC-2402', 'MX', 349.00),
          ('WM-CC-2403', 'MX', 189.00),
          ('WM-CC-2404', 'MX', 149.00),
          ('WM-CC-2405', 'MX', 79.00),
          ('WM-FR-3101', 'MX', 329.00),
          ('WM-FR-3102', 'MX', 329.00),
          ('WM-FR-3103', 'MX', 329.00),
          ('WM-FR-3104', 'MX', 259.00),
          ('WM-FR-3105', 'MX', 329.00),
          ('WM-HG-4201', 'MX', 289.00),
          ('WM-HG-4202', 'MX', 189.00),
          ('WM-HG-4203', 'MX', 399.00),
          ('WM-HG-4204', 'MX', 399.00),
          ('WM-HG-4205', 'MX', 129.00),
          ('WM-CC-2401', 'CO', 94000.00),
          ('WM-CC-2402', 'CO', 94000.00),
          ('WM-CC-2403', 'CO', 45000.00),
          ('WM-CC-2404', 'CO', 40000.00),
          ('WM-CC-2405', 'CO', 21000.00),
          ('WM-FR-3101', 'CO', 89000.00),
          ('WM-FR-3102', 'CO', 89000.00),
          ('WM-FR-3103', 'CO', 89000.00),
          ('WM-FR-3104', 'CO', 70000.00),
          ('WM-FR-3105', 'CO', 89000.00),
          ('WM-HG-4201', 'CO', 78000.00),
          ('WM-HG-4202', 'CO', 51000.00),
          ('WM-HG-4203', 'CO', 108000.00),
          ('WM-HG-4204', 'CO', 108000.00),
          ('WM-HG-4205', 'CO', 35000.00),
          ('WM-CC-2401', 'PE', 109.20),
          ('WM-CC-2402', 'PE', 109.20),
          ('WM-CC-2403', 'PE', 59.90),
          ('WM-CC-2404', 'PE', 46.60),
          ('WM-CC-2405', 'PE', 24.70),
          ('WM-FR-3101', 'PE', 103.00),
          ('WM-FR-3102', 'PE', 103.00),
          ('WM-FR-3103', 'PE', 103.00),
          ('WM-FR-3104', 'PE', 81.10),
          ('WM-FR-3105', 'PE', 103.00),
          ('WM-HG-4201', 'PE', 90.50),
          ('WM-HG-4202', 'PE', 59.20),
          ('WM-HG-4203', 'PE', 124.90),
          ('WM-HG-4204', 'PE', 124.90),
          ('WM-HG-4205', 'PE', 39.90),
          ('WM-CC-2401', 'CL', 20490.00),
          ('WM-CC-2402', 'CL', 20490.00),
          ('WM-CC-2403', 'CL', 11090.00),
          ('WM-CC-2404', 'CL', 8750.00),
          ('WM-CC-2405', 'CL', 4640.00),
          ('WM-FR-3101', 'CL', 19310.00),
          ('WM-FR-3102', 'CL', 19310.00),
          ('WM-FR-3103', 'CL', 19310.00),
          ('WM-FR-3104', 'CL', 15200.00),
          ('WM-FR-3105', 'CL', 19310.00),
          ('WM-HG-4201', 'CL', 18990.00),
          ('WM-HG-4202', 'CL', 11090.00),
          ('WM-HG-4203', 'CL', 23420.00),
          ('WM-HG-4204', 'CL', 23420.00),
          ('WM-HG-4205', 'CL', 7570.00),
          ('WM-CC-2401', 'AR', 28500.00),
          ('WM-CC-2402', 'AR', 28500.00),
          ('WM-CC-2403', 'AR', 13500.00),
          ('WM-CC-2404', 'AR', 10700.00),
          ('WM-CC-2405', 'AR', 5600.00),
          ('WM-FR-3101', 'AR', 23500.00),
          ('WM-FR-3102', 'AR', 23500.00),
          ('WM-FR-3103', 'AR', 23500.00),
          ('WM-FR-3104', 'AR', 18500.00),
          ('WM-FR-3105', 'AR', 23500.00),
          ('WM-HG-4201', 'AR', 20700.00),
          ('WM-HG-4202', 'AR', 13500.00),
          ('WM-HG-4203', 'AR', 28500.00),
          ('WM-HG-4204', 'AR', 28500.00),
          ('WM-HG-4205', 'AR', 9200.00),
          ('WM-CC-2401', 'ES', 22.10),
          ('WM-CC-2402', 'ES', 22.10),
          ('WM-CC-2403', 'ES', 12.00),
          ('WM-CC-2404', 'ES', 9.40),
          ('WM-CC-2405', 'ES', 5.00),
          ('WM-FR-3101', 'ES', 20.80),
          ('WM-FR-3102', 'ES', 20.80),
          ('WM-FR-3103', 'ES', 20.80),
          ('WM-FR-3104', 'ES', 18.50),
          ('WM-FR-3105', 'ES', 20.80),
          ('WM-HG-4201', 'ES', 18.30),
          ('WM-HG-4202', 'ES', 12.00),
          ('WM-HG-4203', 'ES', 25.30),
          ('WM-HG-4204', 'ES', 25.30),
          ('WM-HG-4205', 'ES', 8.20),
          ('WM-CC-2401', 'PT', 22.10),
          ('WM-CC-2402', 'PT', 22.10),
          ('WM-CC-2403', 'PT', 12.00),
          ('WM-CC-2404', 'PT', 9.40),
          ('WM-CC-2405', 'PT', 5.00),
          ('WM-FR-3101', 'PT', 20.80),
          ('WM-FR-3102', 'PT', 20.80),
          ('WM-FR-3103', 'PT', 20.80),
          ('WM-FR-3104', 'PT', 18.50),
          ('WM-FR-3105', 'PT', 20.80),
          ('WM-HG-4201', 'PT', 18.30),
          ('WM-HG-4202', 'PT', 12.00),
          ('WM-HG-4203', 'PT', 25.30),
          ('WM-HG-4204', 'PT', 25.30),
          ('WM-HG-4205', 'PT', 8.20)
  ) AS v (sku, pais, precio_lista) ON v.sku = p.sku;

INSERT INTO retail.cliente (nombre, apellido, correo, telefono, creado_en) VALUES
    ('Ana', 'Solís', 'ana.solis@correo.demo', '+525500010001', current_timestamp - interval '800 days'),
    ('Bruno', 'Keller', 'bruno.keller@correo.demo', '+525500010002', current_timestamp - interval '800 days'),
    ('Camila', 'Restrepo', 'camila.restrepo@correo.demo', '+57100010003', current_timestamp - interval '800 days'),
    ('Diego', 'Quispe', 'diego.quispe@correo.demo', '+51100010004', current_timestamp - interval '800 days'),
    ('Elena', 'Vargas', 'elena.vargas@correo.demo', '+56200010005', current_timestamp - interval '800 days'),
    ('Facundo', 'Pereyra', 'facundo.pereyra@correo.demo', '+541100010006', current_timestamp - interval '800 days'),
    ('Gloria', 'Nunes', 'gloria.nunes@correo.demo', '+35100010007', current_timestamp - interval '800 days'),
    ('Hugo', 'Martín', 'hugo.martin@correo.demo', '+34600010008', current_timestamp - interval '800 days'),
    ('Irene', 'Campos', 'irene.campos@correo.demo', '+525500010009', current_timestamp - interval '800 days'),
    ('Julián', 'Ortiz', 'julian.ortiz@correo.demo', '+57100010010', current_timestamp - interval '800 days');

INSERT INTO retail.direccion (
    cliente_id, linea1, linea2, ciudad, region, codigo_postal, pais, es_predeterminada
) VALUES
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'ana.solis@correo.demo'),
        'Avenida Reforma 100', 'Piso 2', 'Ciudad de México', 'Ciudad de México', '06600', 'MX', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'bruno.keller@correo.demo'),
        'Calle Palma 10', NULL, 'Ciudad de México', 'Ciudad de México', '06700', 'MX', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'bruno.keller@correo.demo'),
        'Avenida Insurgentes 200', 'Interior 4', 'Ciudad de México', 'Ciudad de México', '03100', 'MX', false),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'camila.restrepo@correo.demo'),
        'Carrera 7 45-10', NULL, 'Bogotá', 'Bogotá D.C.', '110221', 'CO', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'diego.quispe@correo.demo'),
        'Avenida Larco 500', NULL, 'Lima', 'Lima', '15074', 'PE', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'elena.vargas@correo.demo'),
        'Avenida Providencia 1200', NULL, 'Santiago', 'Región Metropolitana', '7500000', 'CL', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'facundo.pereyra@correo.demo'),
        'Avenida Santa Fe 1800', NULL, 'Buenos Aires', 'Ciudad Autónoma de Buenos Aires', 'C1425', 'AR', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'gloria.nunes@correo.demo'),
        'Rua Augusta 80', NULL, 'Lisboa', 'Lisboa', '1100-053', 'PT', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'hugo.martin@correo.demo'),
        'Calle Serrano 40', NULL, 'Madrid', 'Comunidad de Madrid', '28001', 'ES', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'irene.campos@correo.demo'),
        'Calle Durango 25', NULL, 'Ciudad de México', 'Ciudad de México', '06700', 'MX', true),
    ((SELECT cliente_id FROM retail.cliente WHERE correo = 'julian.ortiz@correo.demo'),
        'Calle 85 15-20', NULL, 'Bogotá', 'Bogotá D.C.', '110221', 'CO', true);

-- Envío de e-commerce: sin tienda. Los enteros son días respecto de current_date
-- (positivo = pasado, negativo = futuro).
-- La hora de compra es fija por pedido, entre las 12:00 y las 18:59 de la Ciudad de
-- México: dentro del horario de las tiendas (H-056). Un pedido de hoy nunca queda
-- en el futuro.
INSERT INTO retail.orden (
    numero_orden, cliente_id, canal, tienda_id, tipo_entrega, direccion_id,
    envio_linea1, envio_linea2, envio_ciudad, envio_region, envio_codigo_postal, envio_pais,
    pais, moneda, codigo_promocion, estado, fecha_orden,
    fecha_envio, paqueteria, numero_guia, costo_envio,
    fecha_entrega_estimada, fecha_entrega
)
SELECT
    v.numero_orden, c.cliente_id, 'ecommerce', NULL, 'envio', d.direccion_id,
    d.linea1, d.linea2, d.ciudad, d.region, d.codigo_postal, d.pais,
    v.pais, v.moneda, v.codigo_promocion, v.estado,
    LEAST(
        current_timestamp,
        date_trunc('day', current_timestamp) - make_interval(days => v.dias_orden)
            + make_interval(hours => 12 + right(v.numero_orden, 2)::integer % 7,
                            mins => (right(v.numero_orden, 2)::integer * 7) % 60)
    ),
    CASE WHEN v.dias_envio IS NULL THEN NULL ELSE current_date - v.dias_envio END,
    v.paqueteria, v.numero_guia, v.costo_envio,
    current_date - v.dias_eta,
    CASE WHEN v.dias_entrega IS NULL THEN NULL ELSE current_date - v.dias_entrega END
  FROM (
      VALUES
          ('WM-0001', 'ana.solis@correo.demo', 'MX', 'MXN', NULL::text,
              'recibida', 0, NULL::integer, NULL::text, NULL::text, 99.00, -6, NULL::integer),
          ('WM-0002', 'camila.restrepo@correo.demo', 'CO', 'COP', NULL,
              'pagada', 1, NULL, NULL, NULL, 12000.00, -5, NULL),
          ('WM-0003', 'diego.quispe@correo.demo', 'PE', 'PEN', NULL,
              'preparando', 2, NULL, NULL, NULL, 15.00, -4, NULL),
          -- En tránsito, entrega estimada todavía por delante.
          ('WM-0004', 'elena.vargas@correo.demo', 'CL', 'CLP', NULL,
              'enviada', 2, 1, 'Andes Express', 'AE-44021', 3990.00, -3, NULL),
          -- Código vencido SOL20 (H-042). Sus fechas se fijan más abajo: 20 de agosto de 2026.
          ('WM-0006', 'facundo.pereyra@correo.demo', 'AR', 'ARS', 'SOL20',
              'entregada', 40, 38, 'Rio Guía', 'RG-18820', 4500.00, 35, 35),
          ('WM-0007', 'gloria.nunes@correo.demo', 'PT', 'EUR', NULL,
              'cancelada', 3, NULL, NULL, NULL, 3.95, -4, NULL),
          ('WM-0008', 'irene.campos@correo.demo', 'MX', 'MXN', NULL,
              'parcialmente_devuelta', 14, 12, 'Centro Envíos', 'CE-1008', 99.00, 12, 12),
          ('WM-0009', 'camila.restrepo@correo.demo', 'CO', 'COP', NULL,
              'devuelta', 20, 19, 'Andes Express', 'AE-22009', 12000.00, 18, 18),
          -- Entregada hace 4 días: dentro de un plazo de devolución de 30 días.
          ('WM-0010', 'ana.solis@correo.demo', 'MX', 'MXN', 'BIENVENIDA',
              'entregada', 7, 5, 'Centro Envíos', 'CE-1010', 99.00, 4, 4),
          -- Enviada con la fecha prometida ya vencida.
          ('WM-0016', 'ana.solis@correo.demo', 'MX', 'MXN', 'NUBES15',
              'enviada', 10, 8, 'Centro Envíos', 'CE-1016', 99.00, 2, NULL),
          ('WM-0018', 'facundo.pereyra@correo.demo', 'AR', 'ARS', NULL,
              'enviada', 1, 0, 'Rio Guía', 'RG-19002', 4500.00, -4, NULL),
          ('WM-0019', 'gloria.nunes@correo.demo', 'PT', 'EUR', NULL,
              'pagada', 0, NULL, NULL, NULL, 4.50, -7, NULL)
  ) AS v (
      numero_orden, correo, pais, moneda, codigo_promocion, estado, dias_orden,
      dias_envio, paqueteria, numero_guia, costo_envio, dias_eta, dias_entrega
  )
  JOIN retail.cliente c ON c.correo = v.correo
  JOIN retail.direccion d ON d.cliente_id = c.cliente_id AND d.es_predeterminada;

-- Recogida: e-commerce que se entrega en tienda. Mostrador: se llevó el producto.
INSERT INTO retail.orden (
    numero_orden, cliente_id, canal, tienda_id, tipo_entrega,
    pais, moneda, estado, fecha_orden, costo_envio, fecha_entrega_estimada, fecha_entrega
)
SELECT
    v.numero_orden, c.cliente_id, v.canal, t.tienda_id, v.tipo_entrega,
    v.pais, v.moneda, v.estado,
    LEAST(
        current_timestamp,
        date_trunc('day', current_timestamp) - make_interval(days => v.dias_orden)
            + make_interval(hours => 12 + right(v.numero_orden, 2)::integer % 7,
                            mins => (right(v.numero_orden, 2)::integer * 7) % 60)
    ),
    0,
    current_date - v.dias_eta,
    CASE WHEN v.dias_entrega IS NULL THEN NULL ELSE current_date - v.dias_entrega END
  FROM (
      VALUES
          ('WM-0005', 'hugo.martin@correo.demo', 'ecommerce', 'recogida', 'WM-ES-SAL', 'ES', 'EUR',
              'lista_para_recoger', 1, -1, NULL::integer),
          ('WM-0011', 'bruno.keller@correo.demo', 'pos', 'mostrador', 'WM-MX-REF', 'MX', 'MXN',
              'entregada', 1, 1, 1),
          ('WM-0012', 'julian.ortiz@correo.demo', 'pos', 'mostrador', 'WM-CO-CHA', 'CO', 'COP',
              'entregada', 2, 2, 2),
          ('WM-0013', 'diego.quispe@correo.demo', 'pos', 'mostrador', 'WM-PE-MIR', 'PE', 'PEN',
              'pagada', 1, 1, NULL),
          ('WM-0014', 'elena.vargas@correo.demo', 'pos', 'mostrador', 'WM-CL-PRO', 'CL', 'CLP',
              'entregada', 6, 6, 6),
          ('WM-0015', 'hugo.martin@correo.demo', 'pos', 'mostrador', 'WM-ES-SAL', 'ES', 'EUR',
              'entregada', 3, 3, 3),
          ('WM-0017', 'bruno.keller@correo.demo', 'ecommerce', 'recogida', 'WM-MX-REF', 'MX', 'MXN',
              'lista_para_recoger', 0, 0, NULL),
          ('WM-0020', 'irene.campos@correo.demo', 'pos', 'mostrador', 'WM-MX-REF', 'MX', 'MXN',
              'cancelada', 4, 4, NULL)
  ) AS v (
      numero_orden, correo, canal, tipo_entrega, tienda_codigo, pais, moneda,
      estado, dias_orden, dias_eta, dias_entrega
  )
  JOIN retail.cliente c ON c.correo = v.correo
  JOIN retail.tienda t ON t.codigo = v.tienda_codigo;

INSERT INTO retail.detalle_orden (orden_id, producto_id, cantidad, precio_unitario, descuento)
SELECT o.orden_id, p.producto_id, v.cantidad, v.precio_unitario, v.descuento
  FROM (
      VALUES
          ('WM-0001', 'WM-CC-2401', 1, 349.00, 0),
          ('WM-0002', 'WM-FR-3101', 1, 89000.00, 0),
          ('WM-0003', 'WM-CC-2403', 1, 59.90, 0),
          ('WM-0004', 'WM-HG-4201', 1, 18990.00, 0),
          ('WM-0005', 'WM-FR-3104', 1, 18.50, 0),
          ('WM-0006', 'WM-CC-2403', 1, 13500.00, 2700.00),
          ('WM-0007', 'WM-CC-2405', 1, 5.00, 0),
          ('WM-0008', 'WM-CC-2402', 2, 349.00, 0),
          ('WM-0009', 'WM-FR-3102', 1, 89000.00, 0),
          ('WM-0010', 'WM-CC-2401', 1, 349.00, 34.90),
          ('WM-0010', 'WM-HG-4202', 1, 189.00, 0),
          ('WM-0011', 'WM-FR-3103', 1, 329.00, 0),
          ('WM-0012', 'WM-CC-2403', 1, 45000.00, 0),
          ('WM-0013', 'WM-HG-4205', 2, 39.90, 0),
          ('WM-0014', 'WM-FR-3105', 1, 19310.00, 0),
          ('WM-0015', 'WM-HG-4204', 1, 25.30, 0),
          ('WM-0016', 'WM-FR-3101', 1, 329.00, 32.90),
          ('WM-0017', 'WM-CC-2404', 1, 149.00, 0),
          ('WM-0018', 'WM-CC-2401', 1, 28500.00, 0),
          ('WM-0019', 'WM-HG-4201', 1, 18.30, 0),
          ('WM-0020', 'WM-FR-3105', 1, 329.00, 0)
  ) AS v (numero_orden, sku, cantidad, precio_unitario, descuento)
  JOIN retail.orden o ON o.numero_orden = v.numero_orden
  JOIN retail.producto p ON p.sku = v.sku;

INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
SELECT o.orden_id, v.forma_pago, v.estado, v.monto, v.referencia,
       CASE WHEN v.pagado THEN o.fecha_orden ELSE NULL END
  FROM (
      VALUES
          ('WM-0001', 'tarjeta', 'pendiente', 448.00, NULL::text, false),
          ('WM-0002', 'tarjeta', 'capturado', 101000.00, 'AUT-2002', true),
          ('WM-0003', 'tarjeta', 'autorizado', 74.90, 'AUT-2003', false),
          ('WM-0004', 'tarjeta', 'capturado', 22980.00, 'AUT-2004', true),
          ('WM-0005', 'tarjeta', 'capturado', 18.50, 'AUT-2005', true),
          ('WM-0006', 'tarjeta', 'capturado', 15300.00, 'AUT-2006', true),
          ('WM-0007', 'paypal', 'pendiente', 8.95, NULL, false),
          ('WM-0008', 'tarjeta', 'parcialmente_reembolsado', 797.00, 'AUT-2008', true),
          -- Se cobraron 101000 y se devolvieron 89000: el pago no está reembolsado por completo.
          ('WM-0009', 'tarjeta', 'parcialmente_reembolsado', 101000.00, 'AUT-2009', true),
          ('WM-0010', 'gift_card', 'capturado', 200.00, 'GC-5010', true),
          ('WM-0010', 'tarjeta', 'capturado', 402.10, 'AUT-2010', true),
          ('WM-0011', 'efectivo_tienda', 'capturado', 329.00, 'POS-3011', true),
          ('WM-0012', 'tarjeta', 'capturado', 45000.00, 'POS-3012', true),
          ('WM-0013', 'efectivo_tienda', 'capturado', 79.80, 'POS-3013', true),
          ('WM-0014', 'tarjeta', 'capturado', 19310.00, 'POS-3014', true),
          ('WM-0015', 'tarjeta', 'capturado', 25.30, 'POS-3015', true),
          ('WM-0016', 'tarjeta', 'capturado', 395.10, 'AUT-2016', true),
          ('WM-0017', 'tarjeta', 'capturado', 149.00, 'AUT-2017', true),
          ('WM-0018', 'tarjeta', 'capturado', 33000.00, 'AUT-2018', true),
          ('WM-0019', 'paypal', 'capturado', 22.80, 'AUT-2019', true),
          ('WM-0020', 'efectivo_tienda', 'reembolsado', 329.00, 'POS-3020', true)
  ) AS v (numero_orden, forma_pago, estado, monto, referencia, pagado)
  JOIN retail.orden o ON o.numero_orden = v.numero_orden;

INSERT INTO retail.devolucion (
    detalle_orden_id, cantidad, motivo, estado, monto_reembolsado, fecha_solicitud, fecha_resolucion
)
SELECT d.detalle_orden_id, 1, 'producto_defectuoso', 'reembolsada', 349.00,
       o.fecha_entrega::timestamptz + interval '1 day',
       o.fecha_entrega::timestamptz + interval '2 days'
  FROM retail.detalle_orden d
  JOIN retail.orden o ON o.orden_id = d.orden_id
  JOIN retail.producto p ON p.producto_id = d.producto_id
 WHERE o.numero_orden = 'WM-0008'
   AND p.sku = 'WM-CC-2402';

INSERT INTO retail.devolucion (
    detalle_orden_id, cantidad, motivo, estado, monto_reembolsado, fecha_solicitud, fecha_resolucion
)
SELECT d.detalle_orden_id, 1, 'cambio_de_opinion', 'reembolsada', 89000.00,
       o.fecha_entrega::timestamptz + interval '1 day',
       o.fecha_entrega::timestamptz + interval '2 days'
  FROM retail.detalle_orden d
  JOIN retail.orden o ON o.orden_id = d.orden_id
  JOIN retail.producto p ON p.producto_id = d.producto_id
 WHERE o.numero_orden = 'WM-0009'
   AND p.sku = 'WM-FR-3102';

-- Casos curados WM-0021 a WM-0035. Importes de envío y descuento salen de
-- knowledge-base/hechos-wellmart.md (H-015, H-016, H-026, H-030). El precio
-- unitario es el de precio_producto. No altera WM-0001..WM-0020.
INSERT INTO retail.orden (
    numero_orden, cliente_id, canal, tienda_id, tipo_entrega, direccion_id,
    envio_linea1, envio_linea2, envio_ciudad, envio_region, envio_codigo_postal, envio_pais,
    pais, moneda, estado, fecha_orden, fecha_envio, paqueteria, numero_guia,
    costo_envio, fecha_entrega_estimada, fecha_entrega
)
SELECT
    v.numero_orden, c.cliente_id, v.canal, t.tienda_id, v.tipo_entrega,
    CASE WHEN v.tipo_entrega = 'envio' THEN d.direccion_id END,
    CASE WHEN v.tipo_entrega = 'envio' THEN d.linea1 END,
    CASE WHEN v.tipo_entrega = 'envio' THEN d.linea2 END,
    CASE WHEN v.tipo_entrega = 'envio' THEN d.ciudad END,
    CASE WHEN v.tipo_entrega = 'envio' THEN d.region END,
    CASE WHEN v.tipo_entrega = 'envio' THEN d.codigo_postal END,
    CASE WHEN v.tipo_entrega = 'envio' THEN d.pais END,
    v.pais, v.moneda, v.estado,
    LEAST(
        current_timestamp,
        date_trunc('day', current_timestamp) - make_interval(days => v.dias_orden)
            + make_interval(hours => 12 + right(v.numero_orden, 2)::integer % 7,
                            mins => (right(v.numero_orden, 2)::integer * 7) % 60)
    ),
    CASE WHEN v.dias_envio IS NULL THEN NULL ELSE current_date - v.dias_envio END,
    v.paqueteria, v.numero_guia, v.costo_envio,
    current_date - v.dias_eta,
    CASE WHEN v.dias_entrega IS NULL THEN NULL ELSE current_date - v.dias_entrega END
  FROM (
      VALUES
          -- Rechazada. Irene, MX, entrega hace 6 días. H-026.
          ('WM-0021', 'irene.campos@correo.demo', 'ecommerce', NULL::text, 'envio', NULL::text,
              'MX', 'MXN', 'entregada', 10, 9, 'Centro Envíos', 'CE-0021', 99.00, 6, 6),
          -- Solicitada, todavía sin reembolso.
          ('WM-0022', 'bruno.keller@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'MX', 'MXN', 'entregada', 12, 11, 'Centro Envíos', 'CE-0022', 99.00, 9, 9),
          -- Aprobada, todavía sin reembolso. La crema CO queda bajo el umbral: tarifa H-015.
          ('WM-0023', 'camila.restrepo@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'CO', 'COP', 'entregada', 8, 7, 'Andes Express', 'AE-0023', 12000.00, 5, 5),
          -- producto_equivocado. PE, tarifa H-015 porque el neto no llega a H-016.
          ('WM-0024', 'diego.quispe@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'PE', 'PEN', 'devuelta', 14, 12, 'Andes Express', 'AE-0024', 15.00, 8, 8),
          -- dano_en_transito. CL.
          ('WM-0025', 'elena.vargas@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'CL', 'CLP', 'devuelta', 16, 14, 'Andes Express', 'AE-0025', 3990.00, 10, 10),
          -- Entregada hace 45 días: fuera del plazo H-026. Sin devolución.
          ('WM-0026', 'facundo.pereyra@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'AR', 'ARS', 'entregada', 50, 48, 'Rio Guía', 'RG-0026', 4500.00, 45, 45),
          -- Envío gratuito: 2 x 349 + 289 = 987 >= 900 (H-016 MX). Dos unidades elegibles.
          ('WM-0027', 'bruno.keller@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'MX', 'MXN', 'entregada', 20, 18, 'Centro Envíos', 'CE-0027', 0.00, 15, 15),
          -- España, tramo ligero H-015: bálsamo 15 g, sin vela ni difusor.
          ('WM-0028', 'hugo.martin@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'ES', 'EUR', 'entregada', 9, 8, 'Rio Guía', 'RG-0028', 3.95, 6, 6),
          -- España, tramo regular: vela de hogar.
          ('WM-0029', 'hugo.martin@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'ES', 'EUR', 'entregada', 11, 10, 'Rio Guía', 'RG-0029', 4.50, 7, 7),
          -- Portugal, tramo ligero.
          ('WM-0030', 'gloria.nunes@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'PT', 'EUR', 'entregada', 9, 8, 'Rio Guía', 'RG-0030', 3.95, 6, 6),
          -- Portugal, tramo regular.
          ('WM-0031', 'gloria.nunes@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'PT', 'EUR', 'pagada', 1, NULL, NULL, NULL, 4.50, -6, NULL),
          -- POS con envío a domicilio. H-005.
          ('WM-0032', 'ana.solis@correo.demo', 'pos', 'WM-MX-REF', 'envio', NULL,
              'MX', 'MXN', 'entregada', 12, 11, 'Centro Envíos', 'CE-0032', 99.00, 8, 8),
          -- Cancelada después de pagada, reembolso del total. Bruma CO bajo el umbral: tarifa H-015.
          ('WM-0033', 'julian.ortiz@correo.demo', 'ecommerce', NULL, 'envio', NULL,
              'CO', 'COP', 'cancelada', 6, NULL, NULL, NULL, 12000.00, -2, NULL),
          -- Ana llega a pedidos en ambos canales.
          ('WM-0034', 'ana.solis@correo.demo', 'pos', 'WM-MX-REF', 'mostrador', NULL,
              'MX', 'MXN', 'entregada', 2, NULL, NULL, NULL, 0.00, 2, 2),
          ('WM-0035', 'ana.solis@correo.demo', 'pos', 'WM-MX-REF', 'mostrador', NULL,
              'MX', 'MXN', 'entregada', 15, NULL, NULL, NULL, 0.00, 15, 15)
  ) AS v (
      numero_orden, correo, canal, tienda_codigo, tipo_entrega, sin_uso,
      pais, moneda, estado, dias_orden, dias_envio, paqueteria, numero_guia,
      costo_envio, dias_eta, dias_entrega
  )
  JOIN retail.cliente c ON c.correo = v.correo
  JOIN retail.direccion d ON d.cliente_id = c.cliente_id AND d.es_predeterminada
  LEFT JOIN retail.tienda t ON t.codigo = v.tienda_codigo;

INSERT INTO retail.detalle_orden (orden_id, producto_id, cantidad, precio_unitario, descuento)
SELECT o.orden_id, p.producto_id, v.cantidad, pp.precio_lista, 0
  FROM (
      VALUES
          ('WM-0021', 'WM-CC-2401', 1),
          ('WM-0022', 'WM-FR-3103', 1),
          ('WM-0023', 'WM-CC-2401', 1),
          ('WM-0024', 'WM-CC-2403', 1),
          ('WM-0025', 'WM-HG-4201', 1),
          ('WM-0026', 'WM-CC-2401', 1),
          ('WM-0027', 'WM-CC-2401', 2),
          ('WM-0027', 'WM-HG-4201', 1),
          ('WM-0028', 'WM-CC-2405', 1),
          ('WM-0029', 'WM-HG-4201', 1),
          ('WM-0030', 'WM-CC-2405', 1),
          ('WM-0031', 'WM-HG-4201', 1),
          ('WM-0032', 'WM-CC-2401', 1),
          ('WM-0033', 'WM-FR-3101', 1),
          ('WM-0034', 'WM-CC-2404', 1),
          ('WM-0035', 'WM-FR-3105', 3)
  ) AS v (numero_orden, sku, cantidad)
  JOIN retail.orden o ON o.numero_orden = v.numero_orden
  JOIN retail.producto p ON p.sku = v.sku
  JOIN retail.precio_producto pp ON pp.producto_id = p.producto_id AND pp.pais = o.pais;

-- WM-0035: Trío Aromático 3x2 en tienda (H-040). Tres brumas iguales: se bonifica una.
UPDATE retail.detalle_orden d
   SET descuento = d.precio_unitario
  FROM retail.orden o
 WHERE o.orden_id = d.orden_id
   AND o.numero_orden = 'WM-0035';

UPDATE retail.orden SET codigo_promocion = 'TRIO3X2' WHERE numero_orden = 'WM-0035';

-- WM-0006: compra del 20 de agosto de 2026, dentro de la vigencia de SOL20 (H-042).
-- Es el único pedido curado con fechas fijas.
UPDATE retail.orden
   SET fecha_orden = TIMESTAMPTZ '2026-08-20 13:10 America/Mexico_City',
       fecha_envio = DATE '2026-08-21',
       fecha_entrega_estimada = DATE '2026-08-25',
       fecha_entrega = DATE '2026-08-25'
 WHERE numero_orden = 'WM-0006';

UPDATE retail.pago p
   SET pagado_en = o.fecha_orden
  FROM retail.orden o
 WHERE o.orden_id = p.orden_id
   AND o.numero_orden = 'WM-0006';

-- Pagos de los casos curados: el monto es el total del pedido.
INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
SELECT o.orden_id, v.forma_pago, v.estado,
       (SELECT COALESCE(SUM(d.cantidad * d.precio_unitario - d.descuento), 0) + o.costo_envio
          FROM retail.detalle_orden d WHERE d.orden_id = o.orden_id),
       v.referencia,
       CASE WHEN v.pagado THEN o.fecha_orden END
  FROM (
      VALUES
          ('WM-0021', 'tarjeta', 'capturado', 'AUT-0021', true),
          ('WM-0022', 'tarjeta', 'capturado', 'AUT-0022', true),
          ('WM-0023', 'tarjeta', 'capturado', 'AUT-0023', true),
          ('WM-0024', 'tarjeta', 'parcialmente_reembolsado', 'AUT-0024', true),
          ('WM-0025', 'tarjeta', 'parcialmente_reembolsado', 'AUT-0025', true),
          ('WM-0026', 'tarjeta', 'capturado', 'AUT-0026', true),
          ('WM-0027', 'tarjeta', 'capturado', 'AUT-0027', true),
          ('WM-0028', 'tarjeta', 'capturado', 'AUT-0028', true),
          ('WM-0029', 'paypal', 'capturado', 'AUT-0029', true),
          ('WM-0030', 'tarjeta', 'capturado', 'AUT-0030', true),
          ('WM-0031', 'paypal', 'capturado', 'AUT-0031', true),
          ('WM-0032', 'tarjeta', 'capturado', 'POS-0032', true),
          ('WM-0033', 'tarjeta', 'reembolsado', 'AUT-0033', true),
          ('WM-0034', 'efectivo_tienda', 'capturado', 'POS-0034', true),
          ('WM-0035', 'tarjeta', 'capturado', 'POS-0035', true)
  ) AS v (numero_orden, forma_pago, estado, referencia, pagado)
  JOIN retail.orden o ON o.numero_orden = v.numero_orden;

INSERT INTO retail.devolucion (
    detalle_orden_id, cantidad, motivo, estado, monto_reembolsado, fecha_solicitud, fecha_resolucion
)
SELECT d.detalle_orden_id, v.cantidad, v.motivo, v.estado,
       CASE
           WHEN v.reembolsa_linea THEN d.cantidad * d.precio_unitario - d.descuento
           ELSE 0
       END,
       CASE
           WHEN v.dias_solicitud IS NULL THEN o.fecha_entrega::timestamptz + interval '1 day'
           ELSE (current_date - v.dias_solicitud)::timestamp + time '12:00'
       END,
       CASE WHEN v.con_resolucion THEN o.fecha_entrega::timestamptz + interval '2 days' END
  FROM (
      VALUES
          ('WM-0021', 1, 'cambio_de_opinion', 'rechazada', false, true, NULL::integer),
          -- Abiertas y dentro del plazo de resolución de 1 a 3 días (H-034):
          -- solicitada ayer y aprobada hace 2 días.
          ('WM-0022', 1, 'cambio_de_opinion', 'solicitada', false, false, 1),
          ('WM-0023', 1, 'cambio_de_opinion', 'aprobada', false, false, 2),
          ('WM-0024', 1, 'producto_equivocado', 'reembolsada', true, true, NULL),
          ('WM-0025', 1, 'dano_en_transito', 'reembolsada', true, true, NULL)
  ) AS v (numero_orden, cantidad, motivo, estado, reembolsa_linea, con_resolucion, dias_solicitud)
  JOIN retail.orden o ON o.numero_orden = v.numero_orden
  JOIN retail.detalle_orden d ON d.orden_id = o.orden_id;

-- Fecha de referencia de la carga. Crea la tabla si la base es anterior a ese cambio.
DO $$
BEGIN
    IF to_regclass('retail.control_fechas') IS NULL THEN
        CREATE TABLE retail.control_fechas (
            id                boolean PRIMARY KEY DEFAULT true,
            fecha_referencia  date NOT NULL,
            actualizado_en    timestamptz NOT NULL DEFAULT now(),
            CONSTRAINT control_fechas_unica_fila_ck CHECK (id)
        );

        COMMENT ON TABLE retail.control_fechas IS
            'Única fila con el día de la Ciudad de México para el que están hechas las fechas de los pedidos. El copiloto no tiene acceso.';
        COMMENT ON COLUMN retail.control_fechas.fecha_referencia IS
            'Último día (America/Mexico_City) al que se alinearon las fechas de los pedidos recientes.';

        REVOKE ALL ON TABLE retail.control_fechas FROM PUBLIC;
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'wellmart_copilot') THEN
        EXECUTE 'REVOKE ALL ON TABLE retail.control_fechas FROM wellmart_copilot';
    END IF;
END
$$;

INSERT INTO retail.control_fechas (id, fecha_referencia, actualizado_en)
VALUES (true, current_date, now())
ON CONFLICT (id) DO UPDATE
    SET fecha_referencia = EXCLUDED.fecha_referencia,
        actualizado_en = EXCLUDED.actualizado_en;

COMMIT;
