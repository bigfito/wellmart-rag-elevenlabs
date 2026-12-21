**English** · [Español (México)](Pruebalo-Tu-Mismo.md)

# Try It Yourself

Pick whichever option matches how much time you have.

---

## Option 1 · Click Through the Screens (30 seconds, no install)

If you just want to see what Wellmart ROC looks and feels like:

1. Go to [github.com/bigfito/rag-mongodb-atlas-11labs](https://github.com/bigfito/rag-mongodb-atlas-11labs), click **Code → Download ZIP**, and unzip it.
2. Double-click `frontend-mockups/v1/index.html` to open it in your browser.
3. Click any of the **23 interactive sample screens** (sign-in, Ana Solís's conversation, order `WM-0016`, cited policies, agent activity, and error states).

> **Note:** Option 1 uses static sample screens—no databases or accounts needed.

---

## Option 2 · Run the Real App on Your Computer (Docker + Preloaded Data)

The repository ships with **ready-to-use database snapshots** in [`data-backup/`](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/data-backup/README.md) so you can start the real app locally with PostgreSQL 18 and MongoDB Community Server—**no cloud account required**.

### What You Need
- **Git** (or the downloaded ZIP)
- **Docker Desktop** running on your computer
- **Java 25** *(only needed for the optional step that sets your own operator password)*
- *(Optional)* An **Anthropic API key** (`ANTHROPIC_API_KEY`) — **only** if you want the AI to generate live answers. Sign-in, catalogs, order lookups, and local keyword/meaning search work **completely free without any API key**.

### Step-by-Step (Windows PowerShell, from the project folder)

1. **Create your private settings file (`.env`):**
   ```powershell
   Copy-Item .env.example .env
   ```
   Open `.env` and replace the example passwords (`cambiaEstaPassword...`) with your own simple local passwords (avoid `@ : / ? # %`). Add `ANTHROPIC_API_KEY` only if you want live AI answers.

2. **Start the local databases and search/vector services:**
   ```powershell
   docker compose up -d --wait mongod mongot postgres embeddings compass
   ```
   *(The first run downloads the Docker images and the 374 MB local embedding model—grab a coffee for a couple of minutes!)*

3. **Load the prebuilt PostgreSQL 18 orders snapshot (5,773 rows):**
   ```powershell
   docker compose cp data-backup/postgresql-snapshot-2022612.dump postgres:/tmp/pg.dump
   docker compose exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner --no-privileges --exit-on-error /tmp/pg.dump && rm -f /tmp/pg.dump'

   $env:POSTGRES_COPILOT_PASSWORD = "<same-password-as-in-.env>"
   docker compose cp data-models/postgresql-model/03-rol-solo-lectura.sql postgres:/tmp/03.sql
   docker compose exec -T -e "POSTGRES_COPILOT_PASSWORD=$($env:POSTGRES_COPILOT_PASSWORD)" postgres sh -c 'psql -X -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v copilot_password="$POSTGRES_COPILOT_PASSWORD" -f /tmp/03.sql && rm -f /tmp/03.sql'
   Remove-Item Env:POSTGRES_COPILOT_PASSWORD -ErrorAction SilentlyContinue

   docker compose up -d --wait fechas
   ```

4. **Load the prebuilt MongoDB Community snapshot (366 documents), users, and 7 search indexes:**
   ```powershell
   docker compose cp data-backup/mongodb-snapshot-2022612.archive.gz mongod:/tmp/mdb.archive.gz
   docker compose exec -T mongod sh -c 'mongorestore --host=localhost --port=27017 -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase=admin --gzip --archive=/tmp/mdb.archive.gz --nsFrom=wellmart.USUARIO --nsTo=wellmart.usuario --drop && rm -f /tmp/mdb.archive.gz'

   $env:WELLMART_APP_PASSWORD = "<same-password-as-in-MONGODB_URI>"
   $env:WELLMART_ALTA_PASSWORD = "<same-password-as-in-MONGODB_ALTA_URI>"
   $env:WELLMART_PRUEBAS_PASSWORD = "<another-local-password>"
   docker compose cp data-models/mongodb-model/07-usuarios-y-roles.js mongod:/tmp/07.js
   docker compose exec -T -e "WELLMART_APP_PASSWORD=$($env:WELLMART_APP_PASSWORD)" -e "WELLMART_ALTA_PASSWORD=$($env:WELLMART_ALTA_PASSWORD)" -e "WELLMART_PRUEBAS_PASSWORD=$($env:WELLMART_PRUEBAS_PASSWORD)" mongod sh -c 'mongosh --quiet --norc -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin /tmp/07.js && rm -f /tmp/07.js'
   Remove-Item Env:WELLMART_APP_PASSWORD, Env:WELLMART_ALTA_PASSWORD, Env:WELLMART_PRUEBAS_PASSWORD -ErrorAction SilentlyContinue

   docker compose run --rm --no-deps --entrypoint sh -v "${PWD}/data-models/mongodb-model:/scripts:ro" -e "WELLMART_DB=wellmart" -e "WELLMART_VECTOR_MODE=local" mongod -c 'set -eu; mongosh --quiet --norc "mongodb://${MONGO_ROOT_USERNAME}:${MONGO_ROOT_PASSWORD}@mongod:27017/admin?authSource=admin&directConnection=true" /scripts/01-colecciones-e-indices.js; mongosh --quiet --norc "mongodb://${MONGO_ROOT_USERNAME}:${MONGO_ROOT_PASSWORD}@mongod:27017/admin?authSource=admin&directConnection=true" /scripts/04-memoria-colecciones-e-indices.js'
   ```

5. **Give yourself a login password (example: `maria.lopez`):**
   ```powershell
   $seedFile = Join-Path $env:TEMP "wellmart-operadores-seed.json"
   '[{"username":"maria.lopez","displayName":"María López","password":"<choose-12-plus-chars>"}]' | Set-Content -Encoding UTF8 -Path $seedFile
   $env:WELLMART_ALTA_ARCHIVO = $seedFile
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,seed"
   Remove-Item $seedFile -Force -ErrorAction SilentlyContinue
   Remove-Item Env:WELLMART_ALTA_ARCHIVO -ErrorAction SilentlyContinue
   ```

6. **Start the app in Docker:**
   ```powershell
   $env:SPRING_PROFILES_ACTIVE='local'; docker compose up -d --wait
   ```

7. **Open the app!**
   Visit `http://127.0.0.1:8081/login` and sign in as `maria.lopez`.

   *(Bonus: inspect MongoDB visually in Compass Web at `http://127.0.0.1:8080`.)*

### Stopping When You're Done
```powershell
docker compose stop
```

---

## Option 3 · Connect to Your Own MongoDB Atlas Cluster (Cloud)
Want to try the cloud setup? Follow our beginner-friendly step-by-step guide: [ATLAS-MIGRATION-GUIDE.md](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/data-backup/ATLAS-MIGRATION-GUIDE.md).

Next: [FAQ and Glossary →](FAQ-and-Glossary.md)
