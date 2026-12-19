-- Rol de solo lectura del copiloto.
-- No hay contraseña en este archivo. Ejemplo:
--   psql -v copilot_password='(definir fuera del repo)' -f 03-rol-solo-lectura.sql
-- Reejecutable. Ejecutar después de 01-esquema.sql, conectado a la base destino.
-- 01 borra las vistas y con ellas estos GRANT: hay que volver a ejecutar este script.
-- El rol solo recibe SELECT sobre vistas. No recibe SELECT sobre las tablas.
-- default_transaction_read_only y statement_timeout se aplican al iniciar sesión.

\if :{?copilot_password}
\else
\echo 'ERROR: define la variable de psql copilot_password. No la escribas en este archivo.'
\quit
\endif

SELECT CASE
           WHEN EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'wellmart_copilot') THEN 1
           ELSE 0
       END AS role_exists
\gset

\if :role_exists
ALTER ROLE wellmart_copilot LOGIN PASSWORD :'copilot_password';
\else
CREATE ROLE wellmart_copilot LOGIN PASSWORD :'copilot_password';
\endif

ALTER ROLE wellmart_copilot SET search_path = retail;
ALTER ROLE wellmart_copilot SET default_transaction_read_only = on;
ALTER ROLE wellmart_copilot SET statement_timeout = '10s';

SELECT current_database() AS copilot_db \gset
GRANT CONNECT ON DATABASE :"copilot_db" TO wellmart_copilot;
GRANT USAGE ON SCHEMA retail TO wellmart_copilot;

REVOKE ALL ON ALL TABLES IN SCHEMA retail FROM wellmart_copilot;
GRANT SELECT ON
    retail.v_cliente,
    retail.v_orden_resumen,
    retail.v_detalle_orden,
    retail.v_pago,
    retail.v_devolucion,
    retail.v_precio_producto
TO wellmart_copilot;
