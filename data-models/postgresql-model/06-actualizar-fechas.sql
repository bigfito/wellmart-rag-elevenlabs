-- Actualización automática de las fechas de los pedidos recientes de Wellmart.
-- Lo ejecuta el servicio fechas de Docker Compose: al levantar el entorno y cada hora.
-- También se puede ejecutar a mano.
-- Todo ocurre en una sola transacción y en la zona America/Mexico_City (RF-22).
-- Solo mueve los pedidos con fecha_orden en los 60 días anteriores a la fecha de
-- referencia, o después. Los pedidos más antiguos (incluidos WM-0006 y los de SOL20)
-- no se tocan. No mueve fechas más allá del 2027-05-31, fin de vigencia de TRIO3X2.

BEGIN;

SET LOCAL TIME ZONE 'America/Mexico_City';

DO $fechas$
DECLARE
    c_limite constant date := DATE '2027-05-31';
    v_ahora timestamptz;
    v_hoy date;
    v_destino date;
    v_ref date;
    v_dias integer;
    v_movidos bigint := 0;
    v_con_n bigint := 0;
    v_con_n_menos_1 bigint := 0;
    v_retenidos_futuro bigint := 0;
BEGIN
    IF to_regnamespace('retail') IS NULL OR to_regclass('retail.orden') IS NULL THEN
        RAISE NOTICE 'fechas: el esquema retail o la tabla retail.orden todavía no existen; sin cambios.';
        RETURN;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM retail.orden LIMIT 1) THEN
        RAISE NOTICE 'fechas: todavía no hay pedidos cargados en retail.orden; sin cambios.';
        RETURN;
    END IF;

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
        IF has_table_privilege(
               'wellmart_copilot',
               'retail.control_fechas',
               'SELECT, INSERT, UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER'
           )
        THEN
            EXECUTE 'REVOKE ALL ON TABLE retail.control_fechas FROM wellmart_copilot';
        END IF;
    END IF;

    LOCK TABLE retail.control_fechas IN EXCLUSIVE MODE;

    v_ahora := now();
    v_hoy := current_date;

    SELECT cf.fecha_referencia
      INTO v_ref
      FROM retail.control_fechas cf
     WHERE cf.id;

    IF NOT FOUND THEN
        SELECT MAX(o.fecha_orden::date)
          INTO v_ref
          FROM retail.orden o;

        INSERT INTO retail.control_fechas (id, fecha_referencia, actualizado_en)
        VALUES (true, v_ref, v_ahora);
    END IF;

    IF v_hoy > c_limite THEN
        RAISE NOTICE 'fechas: aviso: el 2027-05-31 terminó TRIO3X2; no se mueven las fechas más allá del 2027-05-31 (hoy es %).', v_hoy;
        v_destino := c_limite;
    ELSE
        v_destino := v_hoy;
    END IF;

    v_dias := v_destino - v_ref;

    IF v_dias <= 0 THEN
        IF v_hoy > c_limite THEN
            RAISE NOTICE 'fechas: límite 2027-05-31 alcanzado (fecha de referencia %); 0 pedidos movidos.', v_ref;
        ELSE
            RAISE NOTICE 'fechas: los pedidos ya estaban al día (fecha de referencia %).', v_ref;
        END IF;
        RETURN;
    END IF;

    CREATE TEMP TABLE tmp_movimiento_fechas (
        orden_id bigint PRIMARY KEY,
        dias     integer NOT NULL
    ) ON COMMIT DROP;

    INSERT INTO tmp_movimiento_fechas (orden_id, dias)
    SELECT o.orden_id,
           CASE
               WHEN o.fecha_orden + make_interval(days => v_dias) > v_ahora
                    OR COALESCE(o.fecha_envio + v_dias > v_hoy, false)
                    OR COALESCE(o.fecha_entrega + v_dias > v_hoy, false)
               THEN v_dias - 1
               ELSE v_dias
           END AS dias
      FROM retail.orden o
     WHERE o.fecha_orden::date >= v_ref - 60;

    SELECT count(*) FILTER (WHERE dias > 0),
           count(*) FILTER (WHERE dias = v_dias),
           count(*) FILTER (WHERE dias = v_dias - 1 AND dias > 0),
           count(*) FILTER (WHERE dias = 0)
      INTO v_movidos, v_con_n, v_con_n_menos_1, v_retenidos_futuro
      FROM tmp_movimiento_fechas;

    UPDATE retail.orden o
       SET fecha_orden = o.fecha_orden + make_interval(days => m.dias),
           fecha_envio = o.fecha_envio + m.dias,
           fecha_entrega_estimada = o.fecha_entrega_estimada + m.dias,
           fecha_entrega = o.fecha_entrega + m.dias
      FROM tmp_movimiento_fechas m
     WHERE o.orden_id = m.orden_id
       AND m.dias > 0;

    UPDATE retail.pago p
       SET pagado_en = p.pagado_en + make_interval(days => m.dias)
      FROM tmp_movimiento_fechas m
     WHERE p.orden_id = m.orden_id
       AND m.dias > 0
       AND p.pagado_en IS NOT NULL;

    UPDATE retail.devolucion dv
       SET fecha_solicitud = dv.fecha_solicitud + make_interval(days => m.dias),
           fecha_resolucion = dv.fecha_resolucion + make_interval(days => m.dias)
      FROM retail.detalle_orden d
      JOIN tmp_movimiento_fechas m ON m.orden_id = d.orden_id
     WHERE dv.detalle_orden_id = d.detalle_orden_id
       AND m.dias > 0;

    UPDATE retail.control_fechas
       SET fecha_referencia = v_destino,
           actualizado_en = v_ahora
     WHERE id;

    IF v_con_n_menos_1 > 0 THEN
        RAISE NOTICE 'fechas: se movieron % pedidos (% +% días y % +% % para no quedar en el futuro); referencia % -> %.',
            v_movidos,
            v_con_n,
            v_dias,
            v_con_n_menos_1,
            v_dias - 1,
            CASE WHEN v_dias - 1 = 1 THEN 'día' ELSE 'días' END,
            v_ref,
            v_destino;
    ELSIF v_retenidos_futuro > 0 THEN
        RAISE NOTICE 'fechas: se movieron % pedidos +% % (% quedaron sin mover para no quedar en el futuro); referencia % -> %.',
            v_movidos,
            v_dias,
            CASE WHEN v_dias = 1 THEN 'día' ELSE 'días' END,
            v_retenidos_futuro,
            v_ref,
            v_destino;
    ELSE
        RAISE NOTICE 'fechas: se movieron % pedidos +% %; referencia % -> %.',
            v_movidos,
            v_dias,
            CASE WHEN v_dias = 1 THEN 'día' ELSE 'días' END,
            v_ref,
            v_destino;
    END IF;
END
$fechas$;

COMMIT;
