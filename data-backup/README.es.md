# Wellmart ROC · Snapshots de bases de datos (`data-backup/`)

[English](README.md) · **Español (México)**

Este directorio guarda snapshots verificados y portables de **PostgreSQL 18.7** (esquema `retail`) y **MongoDB Community Server 9.0.8** (base `wellmart`) para que cualquier usuario nuevo pueda explorar Wellmart ROC con datos sintéticos listos y comprobados.

> **¿Quieres cargar estos datos en un clúster nuevo de MongoDB Atlas?** Sigue la guía paso a paso para principiantes: [ATLAS-MIGRATION-GUIDE.es.md](ATLAS-MIGRATION-GUIDE.es.md) (cubre `autoEmbed` / `voyage-4`, usuarios y roles requeridos en Atlas, tamaño del clúster, lista de IPs y solución de problemas).

> **Nota de seguridad:** No se incluye ningún archivo `.env`, contraseña de administrador ni volcado de roles del clúster (`pg_dumpall` / `admin` de MongoDB). Los comandos de restauración usan las credenciales definidas en tu propio `.env` local.

## Inventario

| Archivo | Motor / Base | Bytes | SHA-256 | Contenido restaurado (verificado) |
|---|---|---:|---|---|
| `postgresql-snapshot-2022612.dump` | PostgreSQL 18.7 (`wellmart` / `retail`) | `129485` | `d42733ea8573745304bcca8527dbf77874d62530ccfa00eea8cc38c3a90a76f1` | `12` tablas (`5 773` filas), `6` vistas, `9` secuencias, `1` función trigger (`fn_devolucion_no_excede`) |
| `mongodb-snapshot-2022612.archive.gz` | MongoDB Community 9.0.8 (`wellmart`) | `3529036` | `1e423cd3443dff09cbbd5377905a54db2f7b06070a0d0f1c92e38f6fbee89e23` | `6` colecciones (`366` docs: `faq` 87, `policy` 227, `session` 6, `session_event` 32, `customer_memory` 2, `USUARIO` 12), `20` índices ordinarios/TTL, `6/6` validadores JSON Schema |

### Conteo exacto de filas en PostgreSQL (esquema `retail`)

`categoria` (3), `cliente` (200), `control_fechas` (1), `detalle_orden` (2 895), `devolucion` (54), `direccion` (391), `orden` (1 000), `pago` (1 097), `pais` (7), `precio_producto` (105), `producto` (15), `tienda` (5).

---

## Restaurar PostgreSQL 18 (Docker Compose)

1. Inicia `postgres` desde la raíz del repositorio:

   ```powershell
   docker compose up -d --wait postgres
   ```

2. Copia el dump dentro del contenedor y restáuralo (sin sentencias de dueño ni privilegios):

   ```powershell
   docker compose cp data-backup/postgresql-snapshot-2022612.dump postgres:/tmp/postgresql-snapshot-2022612.dump
   docker compose exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner --no-privileges --exit-on-error /tmp/postgresql-snapshot-2022612.dump && rm -f /tmp/postgresql-snapshot-2022612.dump'
   ```

3. Reaplica el rol de solo lectura del copiloto y los permisos sobre las vistas con tu contraseña elegida (ver [03-rol-solo-lectura.sql](../data-models/postgresql-model/03-rol-solo-lectura.sql)):

   ```powershell
   $env:POSTGRES_COPILOT_PASSWORD = "<password-del-rol-copilot>"
   docker compose cp data-models/postgresql-model/03-rol-solo-lectura.sql postgres:/tmp/03-rol-solo-lectura.sql
   docker compose exec -T -e "POSTGRES_COPILOT_PASSWORD=$($env:POSTGRES_COPILOT_PASSWORD)" postgres sh -c 'psql -X -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v copilot_password="$POSTGRES_COPILOT_PASSWORD" -f /tmp/03-rol-solo-lectura.sql && rm -f /tmp/03-rol-solo-lectura.sql'
   Remove-Item Env:POSTGRES_COPILOT_PASSWORD -ErrorAction SilentlyContinue
   ```

   *(Nota: pasa `POSTGRES_COPILOT_PASSWORD` al contenedor mediante `-e`, porque el servicio `postgres` no la incluye por omisión. Usa esa misma contraseña en tu `.env` local.)*

4. Inicia `fechas` para mantener al día las fechas de los pedidos recientes en `America/Mexico_City`:

   ```powershell
   docker compose up -d --wait fechas
   ```

---

## Restaurar MongoDB Community Server (Docker Compose)

1. Inicia los servicios locales de MongoDB (`mongod`, `mongot` y `embeddings`):

   ```powershell
   docker compose up -d --wait mongod mongot embeddings
   ```

2. Copia el archivo comprimido dentro de `mongod` y restaura la base `wellmart`:

   ```powershell
   docker compose cp data-backup/mongodb-snapshot-2022612.archive.gz mongod:/tmp/mongodb-snapshot-2022612.archive.gz
   docker compose exec -T mongod sh -c 'mongorestore --host=localhost --port=27017 -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase=admin --gzip --archive=/tmp/mongodb-snapshot-2022612.archive.gz --nsFrom=wellmart.USUARIO --nsTo=wellmart.usuario --drop && rm -f /tmp/mongodb-snapshot-2022612.archive.gz'
   ```

   El archivo histórico contiene `wellmart.USUARIO`. Las opciones `--nsFrom` y `--nsTo` restauran sus 12 operadores en `wellmart.usuario`. Usa una base vacía para evitar que queden las dos colecciones.

3. Crea o actualiza los usuarios de privilegios mínimos (`wellmart_app`, `wellmart_alta`, `wellmart_pruebas`) con [07-usuarios-y-roles.js](../data-models/mongodb-model/07-usuarios-y-roles.js) pasando sus contraseñas solo en este comando:

   ```powershell
   $env:WELLMART_APP_PASSWORD = "<password-fuerte-app>"
   $env:WELLMART_ALTA_PASSWORD = "<password-fuerte-alta>"
   $env:WELLMART_PRUEBAS_PASSWORD = "<password-fuerte-pruebas>"
   docker compose cp data-models/mongodb-model/07-usuarios-y-roles.js mongod:/tmp/07-usuarios-y-roles.js
   docker compose exec -T `
     -e "WELLMART_APP_PASSWORD=$($env:WELLMART_APP_PASSWORD)" `
     -e "WELLMART_ALTA_PASSWORD=$($env:WELLMART_ALTA_PASSWORD)" `
     -e "WELLMART_PRUEBAS_PASSWORD=$($env:WELLMART_PRUEBAS_PASSWORD)" `
     mongod sh -c 'mongosh --quiet --norc -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin /tmp/07-usuarios-y-roles.js && rm -f /tmp/07-usuarios-y-roles.js'
   Remove-Item Env:WELLMART_APP_PASSWORD, Env:WELLMART_ALTA_PASSWORD, Env:WELLMART_PRUEBAS_PASSWORD -ErrorAction SilentlyContinue
   ```

4. Recrea los 7 índices de búsqueda textual y vectorial en `mongot` sobre los documentos restaurados (que ya incluyen sus vectores `voyage-4-nano`):

   ```powershell
   docker compose run --rm --no-deps --entrypoint sh `
     -v "${PWD}/data-models/mongodb-model:/scripts:ro" `
     -e "WELLMART_DB=wellmart" `
     -e "WELLMART_VECTOR_MODE=local" `
     mongod -c '
       set -eu
       mongosh --quiet --norc "mongodb://${MONGO_ROOT_USERNAME}:${MONGO_ROOT_PASSWORD}@mongod:27017/admin?authSource=admin&directConnection=true" /scripts/01-colecciones-e-indices.js
       mongosh --quiet --norc "mongodb://${MONGO_ROOT_USERNAME}:${MONGO_ROOT_PASSWORD}@mongod:27017/admin?authSource=admin&directConnection=true" /scripts/04-memoria-colecciones-e-indices.js
     '
   ```

   *(Aplica [01-colecciones-e-indices.js](../data-models/mongodb-model/01-colecciones-e-indices.js) para `faq`/`policy` y [04-memoria-colecciones-e-indices.js](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) para `session`/`customer_memory`, sin necesidad de instalar herramientas de MongoDB en tu equipo.)*

5. **Opcional — restablecer contraseñas de operadores:** la colección `usuario` restaurada contiene 12 cuentas sintéticas de demostración y prueba (`maria.lopez`, `teresa.aguilar`, `raul.ceballos`, `ines.molinari` y 8 cuentas `prueba.it.*`) únicamente con hashes BCrypt. Para asignar tu propia contraseña local (por ejemplo, a `maria.lopez`), crea un JSON temporal **fuera** del repositorio y ejecuta una vez el perfil `local,seed`:

   ```powershell
   $seedFile = Join-Path $env:TEMP "wellmart-operadores-seed.json"
   '[{"username":"maria.lopez","displayName":"María López","password":"<password-min-12-caracteres>"}]' | Set-Content -Encoding UTF8 -Path $seedFile
   $env:WELLMART_ALTA_ARCHIVO = $seedFile
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,seed"
   Remove-Item $seedFile -Force -ErrorAction SilentlyContinue
   Remove-Item Env:WELLMART_ALTA_ARCHIVO -ErrorAction SilentlyContinue
   ```

   *(Consulta la [guía técnica](../docs/guia-tecnica.es.md) para más opciones de operadores.)*

6. Levanta la aplicación dockerizada en modo `local` (inicia `app` junto con `postgres`, `fechas`, `mongod`, `mongot`, `embeddings` y `compass`):

   ```powershell
   $env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait
   ```

   Abre `http://127.0.0.1:8081/login`. El inicio de sesión, los catálogos, las vistas de pedidos y la búsqueda vectorial local (`voyage-4-nano`) funcionan sin ninguna clave externa; las respuestas generativas del copiloto sí requieren tu propia `ANTHROPIC_API_KEY` en `.env`.
