[English](Try-It-Yourself.md) · **Español (México)**

# Pruébalo tú mismo

Elige la opción que mejor se ajuste al tiempo que tengas disponible.

---

## Opción 1 · Recorrer las pantallas interactivas (30 segundos, sin instalar)

Si solo quieres ver cómo se siente Wellmart ROC:

1. Entra a [github.com/bigfito/rag-mongodb-atlas-11labs](https://github.com/bigfito/rag-mongodb-atlas-11labs), haz clic en **Code → Download ZIP** y descomprime la carpeta.
2. Haz doble clic en `frontend-mockups/v2/index.html` para abrirlo en tu navegador.
3. Explora cualquiera de las **23 pantallas de ejemplo** (acceso, conversación de Ana Solís, pedido `WM-0016`, políticas citadas, estados de actividad y pantallas de error).

> **Nota:** Esta opción usa pantallas estáticas de ejemplo — no requiere bases de datos ni cuentas.

---

## Opción 2 · Levantar la aplicación real en tu computadora (Docker + datos precargados)

El repositorio incluye **snapshots listos para usar** en [`data-backup/`](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/data-backup/README.es.md) para que arranques la aplicación real en local con PostgreSQL 18 y MongoDB Community Server — **sin necesitar una cuenta en la nube**.

### Qué necesitas
- **Git** (o el archivo ZIP descargado)
- **Docker Desktop** instalado y encendido
- **Java 25** *(solo para el paso opcional que asigna tu contraseña de operador)*
- *(Opcional)* Una clave de **Anthropic** (`ANTHROPIC_API_KEY`) — **únicamente** si quieres que la IA genere respuestas en vivo. El inicio de sesión, los catálogos, las consultas de pedidos y la búsqueda local por texto/significado funcionan **gratis y sin ninguna clave externa**.

### Paso a paso (Windows PowerShell, desde la carpeta del proyecto)

1. **Crea tu archivo privado de configuración (`.env`):**
   ```powershell
   Copy-Item .env.example .env
   ```
   Abre `.env` y reemplaza las contraseñas de ejemplo (`cambiaEstaPassword...`) por tus propias contraseñas locales (evita `@ : / ? # %`). Solo agrega `ANTHROPIC_API_KEY` si deseas respuestas generativas en vivo.

2. **Levanta las bases de datos y los servicios locales de búsqueda/vectores:**
   ```powershell
   docker compose up -d --wait mongod mongot postgres embeddings compass
   ```
   *(La primera vez descarga las imágenes de Docker y el modelo local de 374 MB — puede tardar un par de minutos.)*

3. **Carga el snapshot de PostgreSQL 18 (5 773 filas):**
   ```powershell
   docker compose cp data-backup/postgresql-snapshot-2022612.dump postgres:/tmp/pg.dump
   docker compose exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner --no-privileges --exit-on-error /tmp/pg.dump && rm -f /tmp/pg.dump'

   $env:POSTGRES_COPILOT_PASSWORD = "<misma-contraseña-que-en-.env>"
   docker compose cp data-models/postgresql-model/03-rol-solo-lectura.sql postgres:/tmp/03.sql
   docker compose exec -T -e "POSTGRES_COPILOT_PASSWORD=$($env:POSTGRES_COPILOT_PASSWORD)" postgres sh -c 'psql -X -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v copilot_password="$POSTGRES_COPILOT_PASSWORD" -f /tmp/03.sql && rm -f /tmp/03.sql'
   Remove-Item Env:POSTGRES_COPILOT_PASSWORD -ErrorAction SilentlyContinue

   docker compose up -d --wait fechas
   ```

4. **Carga el snapshot de MongoDB Community (366 documentos), usuarios y los 7 índices de búsqueda:**
   ```powershell
   docker compose cp data-backup/mongodb-snapshot-2022612.archive.gz mongod:/tmp/mdb.archive.gz
   docker compose exec -T mongod sh -c 'mongorestore --host=localhost --port=27017 -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase=admin --gzip --archive=/tmp/mdb.archive.gz --nsFrom=wellmart.USUARIO --nsTo=wellmart.usuario --drop && rm -f /tmp/mdb.archive.gz'

   $env:WELLMART_APP_PASSWORD = "<misma-contraseña-que-en-MONGODB_URI>"
   $env:WELLMART_ALTA_PASSWORD = "<misma-contraseña-que-en-MONGODB_ALTA_URI>"
   $env:WELLMART_PRUEBAS_PASSWORD = "<otra-contraseña-local>"
   docker compose cp data-models/mongodb-model/07-usuarios-y-roles.js mongod:/tmp/07.js
   docker compose exec -T -e "WELLMART_APP_PASSWORD=$($env:WELLMART_APP_PASSWORD)" -e "WELLMART_ALTA_PASSWORD=$($env:WELLMART_ALTA_PASSWORD)" -e "WELLMART_PRUEBAS_PASSWORD=$($env:WELLMART_PRUEBAS_PASSWORD)" mongod sh -c 'mongosh --quiet --norc -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin /tmp/07.js && rm -f /tmp/07.js'
   Remove-Item Env:WELLMART_APP_PASSWORD, Env:WELLMART_ALTA_PASSWORD, Env:WELLMART_PRUEBAS_PASSWORD -ErrorAction SilentlyContinue

   docker compose run --rm --no-deps --entrypoint sh -v "${PWD}/data-models/mongodb-model:/scripts:ro" -e "WELLMART_DB=wellmart" -e "WELLMART_VECTOR_MODE=local" mongod -c 'set -eu; mongosh --quiet --norc "mongodb://${MONGO_ROOT_USERNAME}:${MONGO_ROOT_PASSWORD}@mongod:27017/admin?authSource=admin&directConnection=true" /scripts/01-colecciones-e-indices.js; mongosh --quiet --norc "mongodb://${MONGO_ROOT_USERNAME}:${MONGO_ROOT_PASSWORD}@mongod:27017/admin?authSource=admin&directConnection=true" /scripts/04-memoria-colecciones-e-indices.js'
   ```

5. **Asigna tu propia contraseña de acceso (ejemplo: `maria.lopez`):**
   ```powershell
   $seedFile = Join-Path $env:TEMP "wellmart-operadores-seed.json"
   '[{"username":"maria.lopez","displayName":"María López","password":"<mínimo-12-caracteres>"}]' | Set-Content -Encoding UTF8 -Path $seedFile
   $env:WELLMART_ALTA_ARCHIVO = $seedFile
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,seed"
   Remove-Item $seedFile -Force -ErrorAction SilentlyContinue
   Remove-Item Env:WELLMART_ALTA_ARCHIVO -ErrorAction SilentlyContinue
   ```

6. **Inicia la aplicación en Docker:**
   ```powershell
   $env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait
   ```

7. **¡Abre la aplicación!**
   Entra a `http://127.0.0.1:8081/login` e inicia sesión como `maria.lopez`.

   *(Extra: puedes ver MongoDB de forma visual en Compass Web en `http://127.0.0.1:8080`.)*

### Cómo detener todo al terminar
```powershell
docker compose stop
```

---

## Opción 3 · Conectar a tu propio clúster de MongoDB Atlas (en la nube)
¿Prefieres probar la versión en la nube? Sigue nuestra guía paso a paso para principiantes: [ATLAS-MIGRATION-GUIDE.es.md](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/data-backup/ATLAS-MIGRATION-GUIDE.es.md).

Siguiente: [Preguntas frecuentes y glosario →](Preguntas-Frecuentes-y-Glosario.md)
