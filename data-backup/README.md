# Wellmart ROC · Database snapshots (`data-backup/`)

**English** · [Español (México)](README.es.md)

This directory stores verified, portable snapshots of the local **PostgreSQL 18.7** (`retail` schema) and **MongoDB Community Server 9.0.8** (`wellmart` database) instances so a new developer can start exploring Wellmart ROC with working synthetic data.

> **Moving to a brand-new MongoDB Atlas cluster?** Follow the beginner step-by-step guide: [ATLAS-MIGRATION-GUIDE.md](ATLAS-MIGRATION-GUIDE.md) (covers `autoEmbed` / `voyage-4`, required Atlas users and custom roles, cluster sizing, IP access list, and troubleshooting).

> **Security note:** No `.env` file, database administrator password, or cluster role dump (`pg_dumpall` / MongoDB `admin`) is included. Restore commands use the credentials you define in your own local `.env`.

## Inventory

| File | Engine / Database | Bytes | SHA-256 | Restored contents (verified) |
|---|---|---:|---|---|
| `postgresql-snapshot-2022612.dump` | PostgreSQL 18.7 (`wellmart` / `retail`) | `129485` | `d42733ea8573745304bcca8527dbf77874d62530ccfa00eea8cc38c3a90a76f1` | `12` tables (`5,773` rows), `6` views, `9` sequences, `1` trigger function (`fn_devolucion_no_excede`) |
| `mongodb-snapshot-2022612.archive.gz` | MongoDB Community 9.0.8 (`wellmart`) | `3529036` | `1e423cd3443dff09cbbd5377905a54db2f7b06070a0d0f1c92e38f6fbee89e23` | `6` collections (`366` docs: `faq` 87, `policy` 227, `session` 6, `session_event` 32, `customer_memory` 2, `USUARIO` 12), `20` ordinary/TTL indexes, `6/6` JSON Schema validators |

### Exact PostgreSQL row counts (`retail` schema)

`categoria` (3), `cliente` (200), `control_fechas` (1), `detalle_orden` (2,895), `devolucion` (54), `direccion` (391), `orden` (1,000), `pago` (1,097), `pais` (7), `precio_producto` (105), `producto` (15), `tienda` (5).

---

## Restore PostgreSQL 18 (Docker Compose)

1. Start `postgres` from the repository root:

   ```powershell
   docker compose up -d --wait postgres
   ```

2. Copy the dump into the container and restore it cleanly (without owner or privilege statements):

   ```powershell
   docker compose cp data-backup/postgresql-snapshot-2022612.dump postgres:/tmp/postgresql-snapshot-2022612.dump
   docker compose exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner --no-privileges --exit-on-error /tmp/postgresql-snapshot-2022612.dump && rm -f /tmp/postgresql-snapshot-2022612.dump'
   ```

3. Re-apply the read-only copilot role and view grants with your chosen password (see [03-rol-solo-lectura.sql](../data-models/postgresql-model/03-rol-solo-lectura.sql)):

   ```powershell
   $env:POSTGRES_COPILOT_PASSWORD = "<your-copilot-db-password>"
   docker compose cp data-models/postgresql-model/03-rol-solo-lectura.sql postgres:/tmp/03-rol-solo-lectura.sql
   docker compose exec -T -e "POSTGRES_COPILOT_PASSWORD=$($env:POSTGRES_COPILOT_PASSWORD)" postgres sh -c 'psql -X -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v copilot_password="$POSTGRES_COPILOT_PASSWORD" -f /tmp/03-rol-solo-lectura.sql && rm -f /tmp/03-rol-solo-lectura.sql'
   Remove-Item Env:POSTGRES_COPILOT_PASSWORD -ErrorAction SilentlyContinue
   ```

   *(Note: pass `POSTGRES_COPILOT_PASSWORD` into the container via `-e`, because the `postgres` service does not carry it by default. Use the same password in your local `.env`.)*

4. Start `fechas` so recent synthetic order dates stay anchored to `America/Mexico_City`:

   ```powershell
   docker compose up -d --wait fechas
   ```

---

## Restore MongoDB Community Server (Docker Compose)

1. Start the local MongoDB services (`mongod`, `mongot`, and `embeddings`):

   ```powershell
   docker compose up -d --wait mongod mongot embeddings
   ```

2. Copy the gzipped archive into `mongod` and restore the `wellmart` database:

   ```powershell
   docker compose cp data-backup/mongodb-snapshot-2022612.archive.gz mongod:/tmp/mongodb-snapshot-2022612.archive.gz
   docker compose exec -T mongod sh -c 'mongorestore --host=localhost --port=27017 -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase=admin --gzip --archive=/tmp/mongodb-snapshot-2022612.archive.gz --nsFrom=wellmart.USUARIO --nsTo=wellmart.usuario --drop && rm -f /tmp/mongodb-snapshot-2022612.archive.gz'
   ```

   The historical archive contains `wellmart.USUARIO`. The `--nsFrom` and `--nsTo` options restore its 12 operators into `wellmart.usuario`. Start with an empty database to avoid keeping both collections.

3. Create or refresh the least-privilege MongoDB users (`wellmart_app`, `wellmart_alta`, `wellmart_pruebas`) using [07-usuarios-y-roles.js](../data-models/mongodb-model/07-usuarios-y-roles.js) with passwords supplied only for this command:

   ```powershell
   $env:WELLMART_APP_PASSWORD = "<strong-password-app>"
   $env:WELLMART_ALTA_PASSWORD = "<strong-password-alta>"
   $env:WELLMART_PRUEBAS_PASSWORD = "<strong-password-pruebas>"
   docker compose cp data-models/mongodb-model/07-usuarios-y-roles.js mongod:/tmp/07-usuarios-y-roles.js
   docker compose exec -T `
     -e "WELLMART_APP_PASSWORD=$($env:WELLMART_APP_PASSWORD)" `
     -e "WELLMART_ALTA_PASSWORD=$($env:WELLMART_ALTA_PASSWORD)" `
     -e "WELLMART_PRUEBAS_PASSWORD=$($env:WELLMART_PRUEBAS_PASSWORD)" `
     mongod sh -c 'mongosh --quiet --norc -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin /tmp/07-usuarios-y-roles.js && rm -f /tmp/07-usuarios-y-roles.js'
   Remove-Item Env:WELLMART_APP_PASSWORD, Env:WELLMART_ALTA_PASSWORD, Env:WELLMART_PRUEBAS_PASSWORD -ErrorAction SilentlyContinue
   ```

4. Recreate the 7 MongoDB Search / Vector Search indexes in `mongot` over the restored documents (which already include their `voyage-4-nano` embeddings):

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

   *(Uses [01-colecciones-e-indices.js](../data-models/mongodb-model/01-colecciones-e-indices.js) for `faq`/`policy` and [04-memoria-colecciones-e-indices.js](../data-models/mongodb-model/04-memoria-colecciones-e-indices.js) for `session`/`customer_memory`, without needing local MongoDB tools.)*

5. **Optional — reset operator login passwords:** The restored `usuario` collection contains 12 synthetic test/demo accounts (`maria.lopez`, `teresa.aguilar`, `raul.ceballos`, `ines.molinari`, and 8 `prueba.it.*` integration accounts) with BCrypt hashes only. To assign your own local password (for example, to `maria.lopez`), create a temporary JSON file **outside** the repository and run the one-shot `local,seed` profile:

   ```powershell
   $seedFile = Join-Path $env:TEMP "wellmart-operadores-seed.json"
   '[{"username":"maria.lopez","displayName":"María López","password":"<password-min-12-chars>"}]' | Set-Content -Encoding UTF8 -Path $seedFile
   $env:WELLMART_ALTA_ARCHIVO = $seedFile
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,seed"
   Remove-Item $seedFile -Force -ErrorAction SilentlyContinue
   Remove-Item Env:WELLMART_ALTA_ARCHIVO -ErrorAction SilentlyContinue
   ```

   *(See the [technical guide](../docs/guia-tecnica.md) for additional operator options.)*

6. Start the Dockerized application in `local` mode (brings up `app` alongside `postgres`, `fechas`, `mongod`, `mongot`, `embeddings`, and `compass`):

   ```powershell
   $env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait
   ```

   Open `http://127.0.0.1:8081/login`. Sign-in, catalogs, order views, and local vector search (`voyage-4-nano`) work without any external API key; live generative answers from the copilot require your own `ANTHROPIC_API_KEY` in `.env`.
