-- Volumen sintético de Wellmart. Se ejecuta después de 02-datos-sinteticos.sql.
-- Determinista: no usa random(). Dos ejecuciones el mismo día dejan los mismos datos.
-- "Hoy" y las horas son de la Ciudad de México (RF-22), sin importar la zona del servidor.
-- Hoja de hechos: knowledge-base/hechos-wellmart.md
-- Los parámetros de abajo son el único lugar de este script donde viven tarifas,
-- umbrales, porcentajes y vigencias. Cada uno cita su hecho.

BEGIN;

SET LOCAL TIME ZONE 'America/Mexico_City';

DELETE FROM retail.devolucion dv
 USING retail.detalle_orden d, retail.orden o
 WHERE dv.detalle_orden_id = d.detalle_orden_id
   AND d.orden_id = o.orden_id
   AND o.numero_orden >= 'WM-0036';

DELETE FROM retail.pago p
 USING retail.orden o
 WHERE p.orden_id = o.orden_id
   AND o.numero_orden >= 'WM-0036';

DELETE FROM retail.detalle_orden d
 USING retail.orden o
 WHERE d.orden_id = o.orden_id
   AND o.numero_orden >= 'WM-0036';

DELETE FROM retail.orden WHERE numero_orden >= 'WM-0036';

DELETE FROM retail.direccion
 WHERE cliente_id IN (
     SELECT cliente_id FROM retail.cliente WHERE correo ~ '^vol[0-9]+@correo\.demo$'
 );

DELETE FROM retail.cliente WHERE correo ~ '^vol[0-9]+@correo\.demo$';

CREATE TEMP TABLE param_negocio (
    hecho text NOT NULL,
    clave text NOT NULL,
    pais text,
    valor numeric,
    nota text
) ON COMMIT DROP;

INSERT INTO param_negocio (hecho, clave, pais, valor, nota) VALUES
    ('H-015', 'tarifa_envio', 'MX', 99.00, 'tarifa única'),
    ('H-015', 'tarifa_envio', 'CO', 12000.00, 'tarifa única'),
    ('H-015', 'tarifa_envio', 'PE', 15.00, 'tarifa única'),
    ('H-015', 'tarifa_envio', 'CL', 3990.00, 'tarifa única'),
    ('H-015', 'tarifa_envio', 'AR', 4500.00, 'tarifa única'),
    ('H-015', 'tarifa_ligera', 'ES', 3.95, 'hasta 300 g y sin vela ni difusor'),
    ('H-015', 'tarifa_regular', 'ES', 4.50, 'más de 300 g, o con vela o difusor'),
    ('H-015', 'tarifa_ligera', 'PT', 3.95, 'hasta 300 g y sin vela ni difusor'),
    ('H-015', 'tarifa_regular', 'PT', 4.50, 'más de 300 g, o con vela o difusor'),
    ('H-016', 'umbral_envio_gratis', 'MX', 900.00, NULL),
    ('H-016', 'umbral_envio_gratis', 'CO', 250000.00, NULL),
    ('H-016', 'umbral_envio_gratis', 'PE', 180.00, NULL),
    ('H-016', 'umbral_envio_gratis', 'CL', 45000.00, NULL),
    ('H-016', 'umbral_envio_gratis', 'AR', 65000.00, NULL),
    ('H-016', 'umbral_envio_gratis', 'ES', 50.00, NULL),
    ('H-016', 'umbral_envio_gratis', 'PT', 50.00, NULL),
    ('H-038', 'bienvenida_tasa', NULL, 0.10, '10 % en Cuidado corporal, un uso por cliente, solo ecommerce'),
    ('H-040', 'trio3x2', NULL, 1, '3 o mas unidades de cuidado o fragancia: una unidad del mas barato'),
    ('H-039', 'nubes15_tasa', NULL, 0.10, '10 % en Bruma Perfumada, solo ecommerce'),
    ('H-042', 'sol20_tasa', NULL, 0.20, '20 % en Gel de Ducha y Loción de Manos; vigencia cerrada'),
    ('H-008', 'max_unidades_sku', NULL, 10, 'el generador no pasa de 3'),
    ('H-008', 'max_unidades_pedido', NULL, 30, 'el generador no pasa de 15'),
    ('H-026', 'plazo_devolucion_dias', NULL, 30, NULL);

-- El peso sale de producto.peso_gramos (H-015): 1 ml cuenta como 1 g y el sachet
-- de 3 piezas cuenta 90 g.
-- Vela de Hogar y Difusor de Ambiente fuerzan el tramo regular de H-015.

INSERT INTO retail.cliente (nombre, apellido, correo, telefono, creado_en)
SELECT
    (ARRAY['Valeria', 'Mateo', 'Renata', 'Iván', 'Regina', 'Gael', 'Ximena', 'Leo',
           'Camila', 'Diego', 'Sofía', 'Martín', 'Lucía', 'Andrés', 'Paula', 'Javier',
           'Elena', 'Hugo', 'Nora', 'Óscar', 'Irene', 'Bruno', 'Aitana', 'Sergio'])[1 + abs(hashtext('nom:' || g.i)) % 24],
    (ARRAY['Solano', 'Ibarra', 'Noriega', 'Paredes', 'Cifuentes', 'Holguín', 'Belmonte', 'Arce',
           'Quintero', 'Salinas', 'Roldán', 'Espinoza', 'Montoya', 'Ferrer', 'Cabrera', 'Duarte',
           'Nieves', 'Palacios', 'Godoy', 'Prieto', 'Ledesma', 'Ocampo', 'Benítez', 'Serrano'])[1 + abs(hashtext('ape:' || g.i)) % 24],
    'vol' || lpad(g.i::text, 4, '0') || '@correo.demo',
    CASE g.pais
        WHEN 'MX' THEN '+525500' || lpad(g.i::text, 6, '0')
        WHEN 'CO' THEN '+573100' || lpad(g.i::text, 6, '0')
        WHEN 'PE' THEN '+519100' || lpad(g.i::text, 6, '0')
        WHEN 'CL' THEN '+569100' || lpad(g.i::text, 6, '0')
        WHEN 'AR' THEN '+549110' || lpad(g.i::text, 6, '0')
        WHEN 'ES' THEN '+346100' || lpad(g.i::text, 6, '0')
        ELSE '+351910' || lpad(g.i::text, 6, '0')
    END,
    current_timestamp - make_interval(days => 800 + g.i)
  FROM (
      SELECT i,
             CASE
                 WHEN (i * 37 % 100) < 40 THEN 'MX'
                 WHEN (i * 37 % 100) < 55 THEN 'CO'
                 WHEN (i * 37 % 100) < 67 THEN 'PE'
                 WHEN (i * 37 % 100) < 79 THEN 'CL'
                 WHEN (i * 37 % 100) < 89 THEN 'AR'
                 WHEN (i * 37 % 100) < 95 THEN 'ES'
                 ELSE 'PT'
             END AS pais
        FROM generate_series(1, 190) AS i
  ) AS g;

INSERT INTO retail.direccion (
    cliente_id, linea1, ciudad, region, codigo_postal, pais, es_predeterminada
)
SELECT c.cliente_id,
       CASE g.pais
           WHEN 'MX' THEN (ARRAY['Avenida Reforma', 'Calle Durango', 'Avenida Insurgentes', 'Calle Morelos'])[1 + abs(hashtext('calle:' || g.i || ':' || a.n)) % 4]
           WHEN 'CO' THEN (ARRAY['Carrera 7', 'Calle 72', 'Avenida El Poblado', 'Carrera 43'])[1 + abs(hashtext('calle:' || g.i || ':' || a.n)) % 4]
           WHEN 'PE' THEN (ARRAY['Avenida Larco', 'Jirón de la Unión', 'Avenida Arequipa', 'Calle Santa Catalina'])[1 + abs(hashtext('calle:' || g.i || ':' || a.n)) % 4]
           WHEN 'CL' THEN (ARRAY['Avenida Providencia', 'Calle Estado', 'Avenida Libertad', 'Calle Prat'])[1 + abs(hashtext('calle:' || g.i || ':' || a.n)) % 4]
           WHEN 'AR' THEN (ARRAY['Avenida Santa Fe', 'Calle Florida', 'Avenida Colón', 'Calle San Martín'])[1 + abs(hashtext('calle:' || g.i || ':' || a.n)) % 4]
           WHEN 'ES' THEN (ARRAY['Calle de Alcalá', 'Passeig de Gràcia', 'Calle Colón', 'Avenida de la Constitución'])[1 + abs(hashtext('calle:' || g.i || ':' || a.n)) % 4]
           ELSE (ARRAY['Avenida da Liberdade', 'Rua de Santa Catarina', 'Rua Ferreira Borges', 'Avenida Central'])[1 + abs(hashtext('calle:' || g.i || ':' || a.n)) % 4]
       END || ' ' || (20 + abs(hashtext('num:' || g.i || ':' || a.n)) % 400),
       CASE g.pais
           WHEN 'MX' THEN (ARRAY['Ciudad de México', 'Guadalajara', 'Monterrey', 'Puebla'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'CO' THEN (ARRAY['Bogotá', 'Medellín', 'Cali', 'Barranquilla'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'PE' THEN (ARRAY['Lima', 'Arequipa', 'Cusco', 'Trujillo'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'CL' THEN (ARRAY['Santiago', 'Valparaíso', 'Concepción', 'La Serena'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'AR' THEN (ARRAY['Buenos Aires', 'Córdoba', 'Rosario', 'Mendoza'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'ES' THEN (ARRAY['Madrid', 'Barcelona', 'Valencia', 'Sevilla'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           ELSE (ARRAY['Lisboa', 'Porto', 'Coimbra', 'Braga'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
       END,
       CASE g.pais
           WHEN 'MX' THEN (ARRAY['Ciudad de México', 'Jalisco', 'Nuevo León', 'Puebla'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'CO' THEN (ARRAY['Bogotá D.C.', 'Antioquia', 'Valle del Cauca', 'Atlántico'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'PE' THEN (ARRAY['Lima', 'Arequipa', 'Cusco', 'La Libertad'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'CL' THEN (ARRAY['Región Metropolitana', 'Valparaíso', 'Biobío', 'Coquimbo'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'AR' THEN (ARRAY['Ciudad Autónoma de Buenos Aires', 'Córdoba', 'Santa Fe', 'Mendoza'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           WHEN 'ES' THEN (ARRAY['Comunidad de Madrid', 'Cataluña', 'Comunidad Valenciana', 'Andalucía'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
           ELSE (ARRAY['Lisboa', 'Porto', 'Coimbra', 'Braga'])[1 + abs(hashtext('cd:' || g.i::text)) % 4]
       END,
       lpad((10000 + g.i)::text, 5, '0'),
       g.pais,
       a.n = 1
  FROM (
      SELECT i,
             CASE
                 WHEN (i * 37 % 100) < 40 THEN 'MX'
                 WHEN (i * 37 % 100) < 55 THEN 'CO'
                 WHEN (i * 37 % 100) < 67 THEN 'PE'
                 WHEN (i * 37 % 100) < 79 THEN 'CL'
                 WHEN (i * 37 % 100) < 89 THEN 'AR'
                 WHEN (i * 37 % 100) < 95 THEN 'ES'
                 ELSE 'PT'
             END AS pais
        FROM generate_series(1, 190) AS i
  ) AS g
  JOIN retail.cliente c ON c.correo = 'vol' || lpad(g.i::text, 4, '0') || '@correo.demo'
  JOIN generate_series(1, 3) AS a (n) ON a.n <= 1 + (g.i % 3);

DO $vol$
#variable_conflict use_variable
DECLARE
    n integer;
    cliente bigint;
    pais text;
    moneda text;
    tienda bigint;
    direccion bigint;
    canal text;
    tipo text;
    estado text;
    edad integer;
    base date;
    pedido_ts timestamptz;
    fecha_envio date;
    fecha_entrega date;
    fecha_eta date;
    paqueteria text;
    guia text;
    costo numeric(12, 2);
    folio text;
    orden bigint;
    nlineas integer;
    linea integer;
    prod bigint;
    precio numeric(12, 2);
    cantidad integer;
    categoria text;
    linea_nombre text;
    descuento numeric(12, 2);
    codigo text;
    neto numeric(12, 2);
    umbral numeric(12, 2);
    tarifa numeric(12, 2);
    gramos numeric;
    fragil boolean;
    total numeric(12, 2);
    gift numeric(12, 2);
    segundo numeric(12, 2);
    forma2 text;
    tasa numeric;
    reembolso numeric(12, 2);
    unidades_vendidas integer;
    unidades_devueltas integer;
    motivo text;
    sin_bienvenida boolean;
    elegibles integer;
    intentos integer;
    dev_estado text;
    sku_turno integer;
    dias_solicitud integer;
    abiertas_tarde integer;
    tiene_cuidado boolean;
    tiene_bruma boolean;
    tiene_sol boolean;
    dia date;
    es_trio boolean;
    bonificada bigint;
    precio_bonificado numeric(12, 2);
    dev_linea bigint;
    dev_cantidad integer;
    dev_precio numeric(12, 2);
    dev_descuento numeric(12, 2);
    dev_elegible boolean;
BEGIN
    abiertas_tarde := 0;
    CREATE TEMP TABLE vol_prod ON COMMIT DROP AS
    SELECT p.producto_id, p.sku, p.linea, c.nombre AS categoria,
           p.peso_gramos AS gramos,
           p.linea IN ('Vela de Hogar', 'Difusor de Ambiente') AS fragil,
           row_number() OVER (ORDER BY p.sku) AS rn
      FROM retail.producto p
      JOIN retail.categoria c ON c.categoria_id = p.categoria_id;

    CREATE TEMP TABLE vol_cobertura (
        vpais text NOT NULL,
        vcanal text NOT NULL,
        turno integer NOT NULL,
        PRIMARY KEY (vpais, vcanal)
    ) ON COMMIT DROP;

    CREATE TEMP TABLE vol_cliente ON COMMIT DROP AS
    SELECT row_number() OVER (ORDER BY cliente_id) AS rn, cliente_id, pais_dir AS pais
      FROM (
          SELECT c.cliente_id, d.pais AS pais_dir
            FROM retail.cliente c
            JOIN retail.direccion d ON d.cliente_id = c.cliente_id AND d.es_predeterminada
           WHERE c.correo ~ '^vol[0-9]+@correo\.demo$'
      ) q;

    FOR n IN 1..965 LOOP
        folio := 'WM-' || lpad((35 + n)::text, 4, '0');
        SELECT vc.cliente_id, vc.pais, pa.moneda
          INTO cliente, pais, moneda
          FROM vol_cliente vc
          JOIN retail.pais pa ON pa.codigo = vc.pais
         WHERE vc.rn = ((n - 1) % 190) + 1;

        IF pais IN ('AR', 'PT') OR abs(hashtext(n::text || ':canal')) % 100 < 60 THEN
            canal := 'ecommerce';
        ELSE
            canal := 'pos';
        END IF;

        IF canal = 'pos' THEN
            tipo := CASE WHEN abs(hashtext(n::text || ':tipo')) % 10 = 0 THEN 'envio' ELSE 'mostrador' END;
            SELECT t.tienda_id INTO tienda FROM retail.tienda t WHERE t.pais = pais;
        ELSIF pais IN ('AR', 'PT') OR abs(hashtext(n::text || ':tipo')) % 10 < 7 THEN
            tipo := 'envio';
            tienda := NULL;
        ELSE
            tipo := 'recogida';
            SELECT t.tienda_id INTO tienda FROM retail.tienda t WHERE t.pais = pais;
        END IF;

        SELECT d.direccion_id INTO direccion
          FROM retail.direccion d
         WHERE d.cliente_id = cliente AND d.es_predeterminada;

        IF (n % 100) <= 2 THEN
            estado := 'cancelada';
        ELSIF (n % 100) <= 6 THEN
            estado := 'recibida';
        ELSIF (n % 100) <= 10 THEN
            estado := 'pagada';
        ELSIF (n % 100) <= 16 THEN
            estado := 'preparando';
        ELSIF (n % 100) <= 26 THEN
            estado := 'enviada';
        ELSE
            estado := 'entregada';
        END IF;

        IF estado = 'enviada' AND tipo <> 'envio' THEN
            estado := 'entregada';
        END IF;
        IF estado = 'lista_para_recoger' THEN
            estado := 'entregada';
        END IF;
        IF tipo = 'recogida' AND abs(hashtext(n::text || ':recoge')) % 20 = 0 THEN
            estado := 'lista_para_recoger';
        END IF;
        -- En tienda se cobra en caja: un pedido de POS nunca queda con el pago pendiente.
        IF canal = 'pos' AND estado = 'recibida' THEN
            estado := 'pagada';
        END IF;
        IF tipo = 'mostrador' AND estado IN ('recibida', 'preparando', 'enviada', 'lista_para_recoger') THEN
            IF abs(hashtext(n::text || ':most')) % 8 = 0 THEN
                estado := 'pagada';
            ELSE
                estado := 'entregada';
            END IF;
        END IF;

        edad := CASE
            WHEN n % 100 < 40 THEN (n * 3) % 30
            WHEN n % 100 < 75 THEN 30 + (n * 7) % 151
            ELSE 181 + (n * 11) % 360
        END;
        IF estado = 'entregada' AND edad < 2 THEN
            edad := 2 + abs(hashtext(n::text || ':mindias')) % 6;
        ELSIF estado = 'enviada' AND abs(hashtext(n::text || ':retraso')) % 6 = 0 THEN
            edad := (1 + abs(hashtext(n::text || ':diasretraso')) % 6)
                  + (2 + abs(hashtext(n::text || ':transito')) % 7);
        ELSIF estado = 'enviada' THEN
            edad := abs(hashtext(n::text || ':edadenvio')) % 6;
        ELSIF estado IN ('recibida', 'pagada', 'preparando', 'lista_para_recoger') AND edad > 3 THEN
            edad := abs(hashtext(n::text || ':reciente')) % 3;
        END IF;
        -- El volumen no tiene pedidos de hoy: su hora podría quedar en el futuro.
        IF edad < 1 THEN
            edad := 1;
        END IF;

        base := current_date - edad;
        -- Hora de la Ciudad de México. En tienda, dentro del horario de 11:00 a 20:00 (H-056).
        IF canal = 'pos' THEN
            pedido_ts := (base + make_time(11 + abs(hashtext(n::text || ':hora')) % 9,
                                           abs(hashtext(n::text || ':min')) % 60, 0)) AT TIME ZONE 'America/Mexico_City';
        ELSE
            pedido_ts := (base + make_time(7 + abs(hashtext(n::text || ':hora')) % 16,
                                           abs(hashtext(n::text || ':min')) % 60, 0)) AT TIME ZONE 'America/Mexico_City';
        END IF;
        fecha_envio := NULL;
        fecha_entrega := NULL;
        -- Entrega estimada: envío de 2 a 8 días (H-018), recogida de 0 a 2 días (H-020)
        -- y mostrador el mismo día.
        fecha_eta := CASE tipo
            WHEN 'envio' THEN base + 2 + abs(hashtext(n::text || ':eta')) % 7
            WHEN 'recogida' THEN base + abs(hashtext(n::text || ':eta')) % 3
            ELSE base
        END;
        paqueteria := NULL;
        guia := NULL;

        IF tipo = 'envio' AND estado IN ('enviada', 'entregada') THEN
            fecha_envio := base + 1;
            paqueteria := CASE pais
                WHEN 'MX' THEN 'Centro Envíos'
                WHEN 'CO' THEN 'Andes Express'
                WHEN 'PE' THEN 'Andes Express'
                WHEN 'CL' THEN 'Andes Express'
                ELSE 'Rio Guía'
            END;
            guia := CASE pais
                WHEN 'MX' THEN 'CE-'
                WHEN 'CO' THEN 'AE-'
                WHEN 'PE' THEN 'AE-'
                WHEN 'CL' THEN 'AE-'
                ELSE 'RG-'
            END || lpad(n::text, 5, '0');
        END IF;
        IF estado = 'entregada' AND tipo = 'envio' THEN
            fecha_entrega := base + 2 + abs(hashtext(n::text || ':entrega')) % LEAST(7, GREATEST(edad - 1, 1));
            fecha_eta := fecha_entrega;
        ELSIF estado = 'entregada' THEN
            fecha_entrega := base;
            fecha_eta := base;
        ELSIF estado = 'enviada' AND abs(hashtext(n::text || ':retraso')) % 6 = 0 THEN
            fecha_eta := current_date - (1 + abs(hashtext(n::text || ':diasretraso')) % 6);
        ELSIF estado = 'enviada' THEN
            fecha_eta := base + GREATEST(edad, 2)
                + abs(hashtext(n::text || ':margen')) % GREATEST(9 - GREATEST(edad, 2), 1);
            IF fecha_eta > base + 8 THEN
                fecha_eta := base + 8;
            END IF;
            IF fecha_eta < current_date THEN
                fecha_eta := current_date;
            END IF;
        ELSIF estado = 'lista_para_recoger' THEN
            -- Ya está lista: la fecha estimada no puede ser posterior a hoy.
            fecha_eta := base + abs(hashtext(n::text || ':eta')) % (LEAST(edad, 2) + 1);
        END IF;

        INSERT INTO retail.orden (
            numero_orden, cliente_id, canal, tienda_id, tipo_entrega, direccion_id,
            envio_linea1, envio_linea2, envio_ciudad, envio_region, envio_codigo_postal, envio_pais,
            pais, moneda, estado, fecha_orden, fecha_envio, paqueteria, numero_guia,
            costo_envio, fecha_entrega_estimada, fecha_entrega
        )
        SELECT folio, cliente, canal, tienda, tipo,
               CASE WHEN tipo = 'envio' THEN d.direccion_id END,
               CASE WHEN tipo = 'envio' THEN d.linea1 END,
               CASE WHEN tipo = 'envio' THEN d.linea2 END,
               CASE WHEN tipo = 'envio' THEN d.ciudad END,
               CASE WHEN tipo = 'envio' THEN d.region END,
               CASE WHEN tipo = 'envio' THEN d.codigo_postal END,
               CASE WHEN tipo = 'envio' THEN d.pais END,
               pais, moneda, estado, pedido_ts, fecha_envio, paqueteria, guia,
               0, fecha_eta, fecha_entrega
          FROM retail.direccion d
         WHERE d.direccion_id = direccion
        RETURNING orden_id INTO orden;

        nlineas := 1 + abs(hashtext(n::text || ':nlineas')) % 5;
        codigo := NULL;
        es_trio := false;
        bonificada := NULL;
        precio_bonificado := 0;
        tiene_cuidado := false;
        tiene_bruma := false;
        tiene_sol := false;
        dia := base;

        SELECT NOT EXISTS (
            SELECT 1 FROM retail.orden o
             WHERE o.cliente_id = cliente
               AND o.orden_id <> orden
               AND o.codigo_promocion = 'BIENVENIDA'
        ) INTO sin_bienvenida;

        FOR linea IN 0..nlineas - 1 LOOP
            IF linea = 0 THEN
                INSERT INTO vol_cobertura (vpais, vcanal, turno)
                VALUES (pais, canal, 1)
                ON CONFLICT (vpais, vcanal) DO UPDATE
                    SET turno = vol_cobertura.turno + 1
                RETURNING vol_cobertura.turno INTO sku_turno;
                SELECT vp.producto_id, vp.categoria, vp.linea, pp.precio_lista
                  INTO prod, categoria, linea_nombre, precio
                  FROM vol_prod vp
                  JOIN retail.precio_producto pp
                    ON pp.producto_id = vp.producto_id AND pp.pais = pais
                 WHERE vp.rn = 1 + ((sku_turno - 1) % 15);
            ELSE
                intentos := 0;
                LOOP
                    SELECT vp.producto_id, vp.categoria, vp.linea, pp.precio_lista
                      INTO prod, categoria, linea_nombre, precio
                      FROM vol_prod vp
                      JOIN retail.precio_producto pp
                        ON pp.producto_id = vp.producto_id AND pp.pais = pais
                     WHERE vp.rn = 1 + abs(hashtext(n::text || ':prod:' || linea::text || ':' || intentos::text)) % 15;
                    EXIT WHEN NOT EXISTS (
                        SELECT 1 FROM retail.detalle_orden d
                         WHERE d.orden_id = orden AND d.producto_id = prod
                    );
                    intentos := intentos + 1;
                    EXIT WHEN intentos > 20;
                END LOOP;
                IF EXISTS (
                    SELECT 1 FROM retail.detalle_orden d
                     WHERE d.orden_id = orden AND d.producto_id = prod
                ) THEN
                    SELECT vp.producto_id, vp.categoria, vp.linea, pp.precio_lista
                      INTO prod, categoria, linea_nombre, precio
                      FROM vol_prod vp
                      JOIN retail.precio_producto pp
                        ON pp.producto_id = vp.producto_id AND pp.pais = pais
                     WHERE NOT EXISTS (
                         SELECT 1 FROM retail.detalle_orden d
                          WHERE d.orden_id = orden AND d.producto_id = vp.producto_id
                     )
                     ORDER BY vp.rn
                     LIMIT 1;
                END IF;
            END IF;
            cantidad := 1 + abs(hashtext(n::text || ':qty:' || linea::text)) % 3;
            IF categoria = 'Cuidado corporal' THEN
                tiene_cuidado := true;
            END IF;
            IF linea_nombre = 'Bruma Perfumada' THEN
                tiene_bruma := true;
            END IF;
            IF linea_nombre IN ('Gel de Ducha', 'Loción de Manos') THEN
                tiene_sol := true;
            END IF;
            INSERT INTO retail.detalle_orden (orden_id, producto_id, cantidad, precio_unitario, descuento)
            VALUES (orden, prod, cantidad, precio, 0);
        END LOOP;

        tasa := NULL;
        IF canal = 'ecommerce' AND sin_bienvenida AND tiene_cuidado
           AND dia BETWEEN DATE '2026-01-01' AND DATE '2027-12-31' THEN
            codigo := 'BIENVENIDA';
            tasa := 0.10;
        ELSIF canal = 'ecommerce' AND tiene_bruma
           AND dia BETWEEN DATE '2026-09-01' AND DATE '2027-06-30' THEN
            codigo := 'NUBES15';
            tasa := 0.10;
        ELSIF canal = 'ecommerce' AND tiene_sol
           AND dia BETWEEN DATE '2026-06-01' AND DATE '2026-08-31' THEN
            codigo := 'SOL20';
            tasa := 0.20;
        END IF;

        IF codigo IS NOT NULL THEN
            UPDATE retail.detalle_orden d
               SET descuento = round(d.precio_unitario * d.cantidad * tasa, 2)
              FROM retail.producto p
              JOIN retail.categoria c ON c.categoria_id = p.categoria_id
             WHERE d.orden_id = orden
               AND d.producto_id = p.producto_id
               AND (
                   (codigo = 'BIENVENIDA' AND c.nombre = 'Cuidado corporal')
                   OR (codigo = 'NUBES15' AND p.linea = 'Bruma Perfumada')
                   OR (codigo = 'SOL20' AND p.linea IN ('Gel de Ducha', 'Loción de Manos'))
               );
            UPDATE retail.orden SET codigo_promocion = codigo WHERE orden_id = orden;
        ELSIF dia BETWEEN DATE '2026-10-01' AND DATE '2027-05-31' THEN
            SELECT COALESCE(SUM(d.cantidad), 0)
              INTO elegibles
              FROM retail.detalle_orden d
              JOIN retail.producto p ON p.producto_id = d.producto_id
              JOIN retail.categoria c ON c.categoria_id = p.categoria_id
             WHERE d.orden_id = orden
               AND c.nombre IN ('Cuidado corporal', 'Fragancia');
            IF elegibles >= 3 THEN
                SELECT d2.detalle_orden_id, d2.precio_unitario
                  INTO bonificada, precio_bonificado
                  FROM retail.detalle_orden d2
                  JOIN retail.producto p2 ON p2.producto_id = d2.producto_id
                  JOIN retail.categoria c2 ON c2.categoria_id = p2.categoria_id
                 WHERE d2.orden_id = orden
                   AND c2.nombre IN ('Cuidado corporal', 'Fragancia')
                 ORDER BY d2.precio_unitario, d2.detalle_orden_id
                 LIMIT 1;
                UPDATE retail.detalle_orden d
                   SET descuento = d.precio_unitario
                 WHERE d.detalle_orden_id = bonificada;
                UPDATE retail.orden SET codigo_promocion = 'TRIO3X2' WHERE orden_id = orden;
                es_trio := true;
            END IF;
        END IF;

        SELECT COALESCE(SUM(d.cantidad * d.precio_unitario - d.descuento), 0)
          INTO neto
          FROM retail.detalle_orden d
         WHERE d.orden_id = orden;

        costo := 0;
        IF tipo = 'envio' THEN
            SELECT valor INTO umbral
              FROM param_negocio
             WHERE clave = 'umbral_envio_gratis' AND param_negocio.pais = pais;
            IF neto < umbral THEN
                SELECT COALESCE(SUM(d.cantidad * vp.gramos), 0), bool_or(vp.fragil)
                  INTO gramos, fragil
                  FROM retail.detalle_orden d
                  JOIN vol_prod vp ON vp.producto_id = d.producto_id
                 WHERE d.orden_id = orden;
                IF pais IN ('ES', 'PT') AND (fragil OR gramos > 300) THEN
                    SELECT valor INTO tarifa
                      FROM param_negocio
                     WHERE clave = 'tarifa_regular' AND param_negocio.pais = pais;
                ELSIF pais IN ('ES', 'PT') THEN
                    SELECT valor INTO tarifa
                      FROM param_negocio
                     WHERE clave = 'tarifa_ligera' AND param_negocio.pais = pais;
                ELSE
                    SELECT valor INTO tarifa
                      FROM param_negocio
                     WHERE clave = 'tarifa_envio' AND param_negocio.pais = pais;
                END IF;
                costo := tarifa;
            END IF;
            UPDATE retail.orden SET costo_envio = costo WHERE orden_id = orden;
        END IF;

        total := neto + costo;

        -- La referencia definitiva se escribe al final, con el folio ya renumerado.
        IF estado = 'cancelada' AND canal = 'pos' THEN
            -- En tienda el cobro ya se hizo en caja: cancelar es reembolsar (como WM-0020).
            INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
            VALUES (orden, CASE WHEN n % 3 = 0 THEN 'efectivo_tienda' ELSE 'tarjeta' END,
                    'reembolsado', total, 'x', pedido_ts);
        ELSIF estado = 'cancelada' THEN
            IF abs(hashtext(n::text || ':cancelpago')) % 3 = 0 THEN
                INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
                VALUES (orden, 'tarjeta', 'pendiente', total, NULL, NULL);
            ELSIF abs(hashtext(n::text || ':cancelpago')) % 3 = 1 THEN
                INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
                VALUES (orden, 'tarjeta', 'autorizado', total, 'x', NULL);
            ELSE
                INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
                VALUES (orden, 'tarjeta', 'reembolsado', total, 'x', pedido_ts);
            END IF;
        ELSIF estado = 'recibida' THEN
            -- Solo e-commerce llega aquí: el cobro con tarjeta sigue pendiente (H-009).
            INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
            VALUES (orden, 'tarjeta', 'pendiente', total, NULL, NULL);
        ELSIF n % 10 = 8 AND total > 1 THEN
            -- Dos pagos: tarjeta de regalo y otro medio (H-022). n % 10 = 8 coincide con
            -- pedidos entregados hace 24 días, así que algunos tienen además una devolución.
            gift := round(total * 0.40, 2);
            segundo := total - gift;
            forma2 := CASE
                WHEN canal = 'pos' AND n % 20 = 8 THEN 'efectivo_tienda'
                ELSE 'tarjeta'
            END;
            INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
            VALUES
                (orden, 'gift_card', 'capturado', gift, 'x', pedido_ts),
                (orden, forma2, 'capturado', segundo, 'x', pedido_ts);
        ELSE
            INSERT INTO retail.pago (orden_id, forma_pago, estado, monto, referencia, pagado_en)
            VALUES (
                orden,
                CASE
                    WHEN canal = 'pos' AND n % 3 = 0 THEN 'efectivo_tienda'
                    WHEN canal = 'ecommerce' AND n % 5 = 0 THEN 'paypal'
                    ELSE 'tarjeta'
                END,
                'capturado', total, 'x', pedido_ts
            );
        END IF;

        IF estado = 'entregada' AND edad BETWEEN 8 AND 28
           AND abs(hashtext(n::text || ':devuelve')) % 4 = 0 THEN
            motivo := (ARRAY['cambio_de_opinion', 'producto_defectuoso', 'producto_equivocado', 'dano_en_transito'])[1 + abs(hashtext(n::text || ':motivo')) % 4];
            dev_estado := CASE abs(hashtext(n::text || ':devestado')) % 10
                WHEN 7 THEN 'solicitada'
                WHEN 8 THEN 'aprobada'
                WHEN 9 THEN 'rechazada'
                ELSE 'reembolsada'
            END;
            -- Un rechazo solo se explica en un cambio de opinión: producto usado o sin
            -- su envase (H-027). Defecto, error y daño en tránsito no se rechazan.
            IF dev_estado = 'rechazada' THEN
                motivo := 'cambio_de_opinion';
            END IF;
            reembolso := 0;
            IF dev_estado = 'reembolsada' AND abs(hashtext(n::text || ':devtodas')) % 5 = 0 THEN
                INSERT INTO retail.devolucion (
                    detalle_orden_id, cantidad, motivo, estado, monto_reembolsado, fecha_solicitud, fecha_resolucion
                )
                SELECT d.detalle_orden_id, d.cantidad, motivo, 'reembolsada',
                       d.cantidad * d.precio_unitario - d.descuento,
                       (fecha_entrega + 1)::timestamptz,
                       (fecha_entrega + 2)::timestamptz
                  FROM retail.detalle_orden d
                 WHERE d.orden_id = orden
                 ORDER BY d.detalle_orden_id;
            ELSIF dev_estado = 'reembolsada' THEN
                -- Devolución parcial: una unidad de la primera línea.
                SELECT d.detalle_orden_id, d.cantidad, d.precio_unitario, d.descuento,
                       c.nombre IN ('Cuidado corporal', 'Fragancia')
                  INTO dev_linea, dev_cantidad, dev_precio, dev_descuento, dev_elegible
                  FROM retail.detalle_orden d
                  JOIN retail.producto p ON p.producto_id = d.producto_id
                  JOIN retail.categoria c ON c.categoria_id = p.categoria_id
                 WHERE d.orden_id = orden
                 ORDER BY d.detalle_orden_id
                 LIMIT 1;
                IF NOT es_trio THEN
                    -- Neto de la línea repartido entre sus unidades (H-030).
                    reembolso := round((dev_cantidad * dev_precio - dev_descuento) / dev_cantidad, 2);
                ELSIF dev_linea = bonificada AND dev_cantidad = 1 THEN
                    -- Se devuelve la unidad bonificada: no se pagó nada por ella (H-036).
                    reembolso := 0;
                ELSE
                    -- Se devuelve una unidad pagada, a su precio.
                    reembolso := dev_precio;
                    SELECT COALESCE(SUM(d.cantidad), 0)
                      INTO elegibles
                      FROM retail.detalle_orden d
                      JOIN retail.producto p ON p.producto_id = d.producto_id
                      JOIN retail.categoria c ON c.categoria_id = p.categoria_id
                     WHERE d.orden_id = orden
                       AND c.nombre IN ('Cuidado corporal', 'Fragancia');
                    -- H-036: por cambio de opinión, si quedan menos de 3 unidades elegibles
                    -- el pedido deja de cumplir la promoción y se descuenta la bonificación.
                    IF motivo = 'cambio_de_opinion' AND dev_elegible AND elegibles - 1 < 3 THEN
                        reembolso := dev_precio - precio_bonificado;
                    END IF;
                END IF;
                INSERT INTO retail.devolucion (
                    detalle_orden_id, cantidad, motivo, estado, monto_reembolsado, fecha_solicitud, fecha_resolucion
                )
                VALUES (dev_linea, 1, motivo, 'reembolsada', reembolso,
                        (fecha_entrega + 1)::timestamptz, (fecha_entrega + 2)::timestamptz);
            ELSIF dev_estado = 'rechazada' THEN
                INSERT INTO retail.devolucion (
                    detalle_orden_id, cantidad, motivo, estado, monto_reembolsado, fecha_solicitud, fecha_resolucion
                )
                SELECT d.detalle_orden_id, 1, motivo, 'rechazada', 0,
                       (fecha_entrega + 1)::timestamptz,
                       (fecha_entrega + 2)::timestamptz
                  FROM retail.detalle_orden d
                 WHERE d.orden_id = orden
                 ORDER BY d.detalle_orden_id
                 LIMIT 1;
            ELSE
                IF abiertas_tarde < 2 AND current_date - fecha_entrega >= 4 THEN
                    dias_solicitud := 4 + abs(hashtext(n::text || ':atrasodev')) % 5;
                    IF dias_solicitud > current_date - fecha_entrega THEN
                        dias_solicitud := current_date - fecha_entrega;
                    END IF;
                    abiertas_tarde := abiertas_tarde + 1;
                ELSE
                    dias_solicitud := LEAST(
                        abs(hashtext(n::text || ':soldias')) % 4,
                        GREATEST(current_date - fecha_entrega, 0)
                    );
                END IF;
                INSERT INTO retail.devolucion (
                    detalle_orden_id, cantidad, motivo, estado, monto_reembolsado, fecha_solicitud, fecha_resolucion
                )
                SELECT d.detalle_orden_id, 1, motivo, dev_estado, 0,
                       (current_date - dias_solicitud)::timestamp + time '12:00',
                       NULL
                  FROM retail.detalle_orden d
                 WHERE d.orden_id = orden
                 ORDER BY d.detalle_orden_id
                 LIMIT 1;
            END IF;

            SELECT COALESCE(SUM(dv.monto_reembolsado), 0)
              INTO reembolso
              FROM retail.devolucion dv
              JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
             WHERE d.orden_id = orden;

            SELECT COALESCE(SUM(d.cantidad), 0) INTO unidades_vendidas
              FROM retail.detalle_orden d WHERE d.orden_id = orden;
            SELECT COALESCE(SUM(dv.cantidad), 0) INTO unidades_devueltas
              FROM retail.devolucion dv
              JOIN retail.detalle_orden d ON d.detalle_orden_id = dv.detalle_orden_id
             WHERE d.orden_id = orden AND dv.estado = 'reembolsada';

            IF dev_estado = 'reembolsada' AND unidades_devueltas > 0 THEN
                UPDATE retail.orden
                   SET estado = CASE
                       WHEN unidades_devueltas >= unidades_vendidas THEN 'devuelta'
                       ELSE 'parcialmente_devuelta'
                   END
                 WHERE orden_id = orden;
            END IF;

            -- H-034: el reembolso parcial abona primero el medio que no es gift card.
            UPDATE retail.pago p
               SET estado = CASE
                   WHEN aplicado = 0 THEN p.estado
                   WHEN aplicado = p.monto THEN 'reembolsado'
                   ELSE 'parcialmente_reembolsado'
               END
              FROM (
                  SELECT p2.pago_id,
                         CASE
                             WHEN p2.forma_pago = 'gift_card' THEN GREATEST(reembolso - COALESCE((
                                 SELECT SUM(px.monto) FROM retail.pago px
                                  WHERE px.orden_id = orden AND px.forma_pago <> 'gift_card'
                             ), 0), 0)
                             ELSE LEAST(reembolso, p2.monto)
                         END AS aplicado
                    FROM retail.pago p2
                   WHERE p2.orden_id = orden
              ) AS a
             WHERE p.pago_id = a.pago_id;
        END IF;
    END LOOP;
END
$vol$;

-- Folios del volumen en orden cronológico: un folio mayor nunca es más antiguo.
-- Los 35 casos curados conservan su folio fijo.
UPDATE retail.orden o
   SET numero_orden = 'TMP-' || q.k
  FROM (
      SELECT orden_id, 35 + row_number() OVER (ORDER BY fecha_orden, orden_id) AS k
        FROM retail.orden
       WHERE numero_orden >= 'WM-0036'
  ) AS q
 WHERE o.orden_id = q.orden_id;

UPDATE retail.orden
   SET numero_orden = 'WM-' || lpad(substr(numero_orden, 5), 4, '0')
 WHERE numero_orden LIKE 'TMP-%';

UPDATE retail.orden
   SET numero_guia = split_part(numero_guia, '-', 1) || '-' || lpad(substr(numero_orden, 4), 5, '0')
 WHERE numero_orden >= 'WM-0036'
   AND numero_guia IS NOT NULL;

-- Referencia del cobro: GC- en tarjeta de regalo, POS- en tienda y AUT- en línea.
UPDATE retail.pago p
   SET referencia = CASE
           WHEN p.forma_pago = 'gift_card' THEN 'GC-'
           WHEN o.canal = 'pos' THEN 'POS-'
           ELSE 'AUT-'
       END || o.numero_orden
  FROM retail.orden o
 WHERE o.orden_id = p.orden_id
   AND o.numero_orden >= 'WM-0036'
   AND p.referencia IS NOT NULL;

ANALYZE retail.cliente;
ANALYZE retail.direccion;
ANALYZE retail.orden;
ANALYZE retail.detalle_orden;
ANALYZE retail.pago;
ANALYZE retail.devolucion;
ANALYZE retail.precio_producto;

COMMIT;
