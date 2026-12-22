# Using the Local Community Snapshot to Build Wellmart ROC on a New MongoDB Atlas Cluster

[Español (México)](ATLAS-MIGRATION-GUIDE.md) · **English (US)**

[Snapshots overview](README.en.md) · [Technical guide](../docs/guia-tecnica.en.md) · [RF-64 Atlas migration](../docs/rf-64-mongodb-atlas.en.md)

This guide is written for someone setting up **MongoDB Atlas** for the first time who wants to reuse the preloaded data in [`mongodb-snapshot-20261220.archive.gz`](mongodb-snapshot-20261220.archive.gz) instead of starting from an empty database.

---

## 1. The Big Idea: Why You Cannot Just Run `mongorestore --drop` into Atlas

The snapshot in `data-backup/` comes from **MongoDB Community Server**, where vectors are precomputed locally with **`voyage-4-nano`** (1,024-element arrays stored in `faq_embedding`, `policy_embedding`, `title_embedding`, and `memory_embedding`).

In **MongoDB Atlas**, Wellmart ROC works differently:
- Atlas uses **Automated Embedding (`autoEmbed`)** with **`voyage-4`**, computing vectors automatically inside Atlas from the text fields (`content` and `metadata.title`).
- Those two models (`voyage-4-nano` and `voyage-4`) produce **different vector spaces**. They must never be mixed.

That is why we follow this safe **4-step sequence**:

1. **Create the Atlas schema first** (6 collections, Atlas bilingual JSON Schema validators, 15 ordinary/TTL indexes, and **7 Atlas Search / Vector Search indexes** using `autoEmbed`).
2. **Restore only the documents** from the snapshot (`--noOptionsRestore --noIndexRestore`), so Atlas keeps its own validators and indexes intact.
3. **Remove the obsolete local vector fields** (`faq_embedding`, `policy_embedding`, `title_embedding`, `memory_embedding`) so the documents are clean and Atlas generates fresh `voyage-4` vectors.
4. **Wait for all 7 Search / Vector Search indexes to show `READY` (`queryable: true`)**, then remove your temporary setup account.

> **Alternative path:** You can also build Atlas directly from the 60 source PDFs and English corpus sources using `knowledge-base/carga/cargar_base_conocimiento.py` (with `CARGA_EMBEDDINGS=atlas_autoembed`), or synchronize a live local database with `migration/traslado.py`. Restoring from `mongodb-snapshot-20261220.archive.gz` is faster when you just want to explore the working dataset.

---

## 2. Cluster Prerequisites & Decisions Beginners Often Miss

Before touching any script, configure your Atlas cluster carefully:

| Setting | Recommendation for Wellmart ROC | Why it matters |
|---|---|---|
| **Cluster Tier** | **Dedicated `M10`** (or higher). Wellmart ROC uses `M10` on Google Cloud (`CENTRAL_US`). | The free `M0` tier caps Atlas Search indexes (3 vs. **7 required**) and has strict limitations for `autoEmbed`. |
| **Storage Auto-Scaling** | **Enabled** | Prevents running out of disk while search indexes build. |
| **Cluster Tier Auto-Scaling** | **Disabled** (while learning) | Protects your budget from unexpected tier upgrades. |
| **MongoDB Version** | **MongoDB 8.0+** | Required for `$rankFusion` hybrid search and `autoEmbed`. |
| **Automated Embedding** | Authorize **`voyage-4`** in Atlas | `autoEmbed` is billed separately from cluster compute/storage based on tokens embedded. |
| **Network Access (IP Access List)** | Add **only your current public IP** with an expiration (e.g., 6h or 24h). **Never use `0.0.0.0/0`.** | Limits exposure. Remember to update the rule if your ISP changes your IP. Your firewall must allow DNS SRV lookups (port 53) and outbound TCP `27017`. |
| **PostgreSQL 18** | **Stays local** (in Docker Compose) | Atlas only replaces MongoDB. Orders and products still run locally via `postgres` and `fechas`. |

> **Cost tip:** An `M10` cluster incurs hourly charges while running. Pause or delete it from the Atlas Console when you finish exploring. Also set a **Billing Budget Alert** in Atlas Organization → Billing.

---

## 3. Required Users & Least-Privilege Roles in MongoDB Atlas

> **Crucial difference from Community:** MongoDB Atlas **forbids** creating users or roles through `mongosh` (`db.createUser()` / `db.createRole()`). The local script `07-usuarios-y-roles.js` does **not** work on Atlas. You must create roles and users in the **Atlas Web Console (Database Access)** or with **Atlas CLI**.

### Recommended Users

| User | Lifetime | Exact Privileges (Database `wellmart`) | Used By |
|---|---|---|---|
| **`wellmart_app`** | Permanent | Custom role `wellmart_app`: `find` on `faq`, `policy`, `usuario`; `find`, `insert`, `update`, `remove` on `session`, `session_event`, `customer_memory`. | Spring Boot app (`MONGODB_ATLAS_URI`). Cannot alter policies, FAQs, operator passwords, schemas, or indexes. |
| **`wellmart_alta`** | Permanent | Custom role `wellmart_alta`: `find`, `insert`, `update` **only** on `usuario` (no `remove`). | Only the one-shot operator-seeding profile `atlas,seed` (`MONGODB_ATLAS_ALTA_URI`). Keep empty in normal operation. |
| **`wellmart_setup`** *(temporary admin)* | **Temporary — delete after setup** | Built-in `readWrite` + `dbAdmin` on `wellmart` (or temporary `atlasAdmin` if needed to create Search indexes). | Running scripts `01`, `04`, `08`, `mongorestore`, and the `$unset` cleanup. **Never** put this in the app's `.env`. |
| **`wellmart_pruebas`** *(optional)* | Temporary | Built-in `readWrite` + `dbAdmin` restricted **only** to disposable database `wellmart_prueba`. | Optional smoke tests (`03`, `06`, `09`). Never granted access to `wellmart`. |
| **`wellmart_migracion`** *(only for `migration/traslado.py`)* | Temporary | `find`, `listIndexes`, `listSearchIndexes` on all 6 collections + `insert` only on `usuario`, `session`, `session_event`, `customer_memory`. | Not needed if you use the snapshot guide below. Delete immediately after cutover. |

### Password Hygiene

- Generate a **different** strong random password for every user (16+ characters).
- Avoid URL-reserved characters (`@ : / ? # %`) so connection strings work directly without encoding issues — or URL-encode them first.
- Never commit passwords, `.env`, or Atlas URIs to Git. Store them in a password manager or your local `.env` (already in `.gitignore`).

### Option A — Create Roles & Users with Atlas CLI

```powershell
# 1. Create the two custom least-privilege roles (mirrors 07-usuarios-y-roles.js)
atlas customDbRoles create wellmart_app `
  --privilege FIND@wellmart.faq `
  --privilege FIND@wellmart.policy `
  --privilege FIND@wellmart.usuario `
  --privilege FIND@wellmart.session --privilege INSERT@wellmart.session --privilege UPDATE@wellmart.session --privilege REMOVE@wellmart.session `
  --privilege FIND@wellmart.session_event --privilege INSERT@wellmart.session_event --privilege UPDATE@wellmart.session_event --privilege REMOVE@wellmart.session_event `
  --privilege FIND@wellmart.customer_memory --privilege INSERT@wellmart.customer_memory --privilege UPDATE@wellmart.customer_memory --privilege REMOVE@wellmart.customer_memory

atlas customDbRoles create wellmart_alta `
  --privilege FIND@wellmart.usuario --privilege INSERT@wellmart.usuario --privilege UPDATE@wellmart.usuario

# 2. Create the users (provide passwords interactively or from your secret manager)
atlas dbusers create --username wellmart_app   --role wellmart_app@admin   --password "<strong-password-app>"
atlas dbusers create --username wellmart_alta  --role wellmart_alta@admin  --password "<strong-password-alta>"
atlas dbusers create --username wellmart_setup --role readWrite@wellmart --role dbAdmin@wellmart --password "<strong-temp-password>"
```

### Option B — Create Roles & Users in the Atlas Web Console

1. Go to **Security → Database Access → Custom Roles → Add New Custom Role**:
   - Name: `wellmart_app`
   - Under `wellmart` database: add `find` on `faq`, `policy`, `usuario`; add `find`, `insert`, `update`, `remove` on `session`, `session_event`, `customer_memory`.
2. Repeat for `wellmart_alta`:
   - Name: `wellmart_alta`
   - Under `wellmart` database: add `find`, `insert`, `update` on `usuario` only.
3. Go to **Database Access → Database Users → Add New Database User** (Password authentication):
   - Create `wellmart_app` assigned to Custom Role `wellmart_app`.
   - Create `wellmart_alta` assigned to Custom Role `wellmart_alta`.
   - Create temporary `wellmart_setup` assigned to `readWrite` + `dbAdmin` on `wellmart` (or `atlasAdmin` if Atlas requires it for creating Search indexes). Check the **temporary user** expiration option if available (e.g., 6 hours).

---

## 4. Step-by-Step: Load the Snapshot into Your New Atlas Cluster

You do **not** need MongoDB installed locally — you can reuse `mongosh` and `mongorestore` inside the project's `mongod` Docker image (or use local installs if you already have them).

### Step 1 — Create Collections, Atlas Validators, and the 7 Search / Vector Search Indexes

Set your temporary variables in the current PowerShell session **only** (replace `<cluster-host>` with your Atlas DNS host, e.g. `cluster0.abcde.mongodb.net`):

```powershell
$env:ATLAS_HOST = "<cluster-host>.mongodb.net"
$env:SETUP_USER = "wellmart_setup"
$env:SETUP_PASS = "<strong-temp-password>"
$SETUP_URI = "mongodb+srv://$($env:SETUP_USER):$($env:SETUP_PASS)@$($env:ATLAS_HOST)/wellmart?authSource=admin&tls=true"

# Run the three schema scripts in Atlas autoEmbed mode (note UNDERSCORE: atlas_autoembed)
docker compose run --rm --no-deps --entrypoint sh `
  -v "${PWD}/data-models/mongodb-model:/scripts:ro" `
  -e "WELLMART_DB=wellmart" `
  -e "WELLMART_VECTOR_MODE=atlas_autoembed" `
  -e "WELLMART_AUTOEMBED_MODEL=voyage-4" `
  -e "SETUP_URI=$SETUP_URI" `
  mongod -c '
    set -eu
    mongosh --quiet "$SETUP_URI" /scripts/01-colecciones-e-indices.js
    mongosh --quiet "$SETUP_URI" /scripts/04-memoria-colecciones-e-indices.js
    mongosh --quiet "$SETUP_URI" /scripts/08-operadores-coleccion-e-indices.js
  '
```

*(What this creates: 6 empty collections with Atlas bilingual validators, 15 ordinary/TTL indexes, and **7 Atlas Search / Vector Search indexes**: `faq_search_index`, `faq_vector_index`, `policy_search_index`, `policy_vector_index`, `session_text_index`, `session_autoembed_index`, and `memory_autoembed_index`.)*

### Step 2 — Restore the 859 Documents (Without Overwriting Atlas Options or Indexes)

Notice the two crucial flags: **`--noOptionsRestore --noIndexRestore`**.

```powershell
docker compose run --rm --no-deps --entrypoint sh `
  -v "${PWD}/data-backup:/backup:ro" `
  -e "SETUP_URI=$SETUP_URI" `
  mongod -c '
    set -eu
    mongorestore --uri="$SETUP_URI" \
      --gzip \
      --archive=/backup/mongodb-snapshot-20261220.archive.gz \
      --nsInclude="wellmart.*" \
      --noOptionsRestore \
      --noIndexRestore
  '
```

### Step 3 — Remove Obsolete Local `voyage-4-nano` Vector Fields

Atlas generates `voyage-4` vectors internally and ignores/does not need the old Community arrays. Remove them cleanly:

```powershell
docker compose run --rm --no-deps --entrypoint sh `
  -e "SETUP_URI=$SETUP_URI" `
  mongod -c '
    mongosh --quiet "$SETUP_URI" --eval "
      const w = db.getSiblingDB(\"wellmart\");
      print(\"faq unset:\", w.faq.updateMany({}, { \$unset: { faq_embedding: \"\" } }).modifiedCount);
      print(\"policy unset:\", w.policy.updateMany({}, { \$unset: { policy_embedding: \"\" } }).modifiedCount);
      print(\"session unset:\", w.session.updateMany({}, { \$unset: { title_embedding: \"\" } }).modifiedCount);
      print(\"customer_memory unset:\", w.customer_memory.updateMany({}, { \$unset: { memory_embedding: \"\" } }).modifiedCount);
    "
  '
```

### Step 4 — Verify Document Counts & Wait for All 7 Indexes to Become `READY`

```powershell
docker compose run --rm --no-deps --entrypoint sh `
  -e "SETUP_URI=$SETUP_URI" `
  mongod -c '
    mongosh --quiet "$SETUP_URI" --eval "
      const w = db.getSiblingDB(\"wellmart\");
      [\"faq\",\"policy\",\"session\",\"session_event\",\"customer_memory\",\"usuario\"].forEach(c => {
        print(c + \": \" + w.getCollection(c).countDocuments());
      });
    "
  '
```

Expected counts: **`faq: 87`**, **`policy: 227`**, **`session: 6`**, **`session_event: 32`**, **`customer_memory: 2`**, **`usuario: 12`** (**`366` total**).

Now open **Atlas Console → Clusters → Search & Vector Search** and wait until all **7 indexes** show status **`ACTIVE` / `READY` (`queryable: true`)** (usually a couple of minutes while Atlas generates `voyage-4` embeddings for `content` and `metadata.title`).

### Step 5 — Delete the Temporary Setup User & Clear Shell Secrets

1. In **Atlas Console → Database Access**, **delete `wellmart_setup`** immediately.
2. Clear the PowerShell variables:

```powershell
Remove-Item Env:SETUP_USER, Env:SETUP_PASS, Env:ATLAS_HOST -ErrorAction SilentlyContinue
Remove-Variable SETUP_URI -ErrorAction SilentlyContinue
```

### Step 6 — (Recommended) Set Your Own Operator Passwords in `usuario`

The restored `usuario` collection has 12 synthetic demo/test accounts (`maria.lopez`, `teresa.aguilar`, `raul.ceballos`, `ines.molinari`, and 8 `prueba.it.*` accounts) with BCrypt hashes only. To log in with passwords you know:
- Follow the `atlas,seed` instructions in the [technical guide](../docs/guia-tecnica.en.md#setting-up-atlas-m10-from-scratch) using **`wellmart_alta`** (`MONGODB_ATLAS_ALTA_URI`) and a temporary JSON file stored **outside** the repository.
- Delete the temporary JSON file and leave `MONGODB_ATLAS_ALTA_URI=` **empty** in `.env` afterwards (`ValidacionAtlas` refuses to start the normal app if it is populated!).

### Step 7 — Connect Wellmart ROC to Atlas

Copy `.env.example` to `.env`, fill in your own secrets (never commit `.env`):

```ini
WELLMART_ATLAS_HOST=<cluster-host>.mongodb.net
MONGODB_ATLAS_USERNAME=wellmart_app
MONGODB_ATLAS_PASSWORD=<strong-password-app>
MONGODB_ATLAS_URI=mongodb+srv://${MONGODB_ATLAS_USERNAME}:${MONGODB_ATLAS_PASSWORD}@${WELLMART_ATLAS_HOST}/wellmart?authSource=admin&tls=true
MONGODB_ATLAS_ALTA_URI=
POSTGRES_COPILOT_PASSWORD=<your-copilot-db-password>
ANTHROPIC_API_KEY=<your-anthropic-key>
```

Restore PostgreSQL locally (see [README.en.md](README.en.md#restore-postgresql-18-docker-compose)), then start the Dockerized app in the default `atlas` profile:

```powershell
docker compose up -d --wait app
```

Open `http://127.0.0.1:8081/login` and sign in with your operator account.

---

## 5. Additional Atlas Considerations Beginners Often Overlook

- **Strict startup validation (`ValidacionAtlas`):** The Spring Boot `atlas` profile enforces `mongodb+srv://`, a `*.mongodb.net` host, `tls=true`, no `directConnection=true`, database name `wellmart`, user `wellmart_app`, and an **empty** `MONGODB_ATLAS_ALTA_URI` outside the `seed` profile.
- **Underscore vs. hyphen gotcha:** `mongosh` scripts (`01`, `04`) expect `WELLMART_VECTOR_MODE=atlas_autoembed` (**underscore**). Spring Boot (`application-atlas.yml`) expects `atlas-auto-embed` (**hyphens**). Do not mix them.
- **Pre-calibrated Atlas thresholds:** `application-atlas.yml` already sets Atlas-specific `voyage-4` thresholds (`0.667` knowledge, `0.70` history, `0.68` memory). Do not copy Community thresholds (`0.66` / `0.69` / `0.66`) into Atlas.
- **Automatic TTL expiration on restored sample chats:** `session` and `session_event` carry a 30-day TTL index on `expires_at`, and `customer_memory` expires after 12 months. Because the restored sample sessions keep their original timestamps, Atlas's TTL monitor will naturally remove them once they pass 30 days—this is expected, not data loss.
- **No Search index on `session_event` or `usuario`:** Keep it that way by design. Messages and operator records are excluded from Atlas Search for privacy and schema hygiene.
- **Backups & snapshot hygiene:** Continuous Cloud Backups are optional for a demonstration sandbox. If you delete or pause the cluster, keep your local `data-backup/` snapshots so you can rebuild quickly anytime.

## 6. Quick Troubleshooting

| Symptom | Likely Cause | Fix |
|---|---|---|
| `ServerSelectionTimeout` / connection refused | Your public IP changed or is missing from Atlas IP Access List | Update **Network Access** in Atlas with your current IP (temporary expiration). |
| `MongoSecurityException` / auth failed | Special char (`@ : / ? # %`) unencoded in password, or wrong user | Rotate to a URL-safe password or URL-encode it in `.env`; verify `authSource=admin`. |
| `Revisa MONGODB_ATLAS_URI` on startup | Missing `mongodb+srv://`, `tls=true`, or `directConnection=true` present | Match the exact URI format shown in Step 7 (`ValidacionAtlas`). |
| `Reserva MONGODB_ATLAS_ALTA_URI para el perfil atlas,seed` | `MONGODB_ATLAS_ALTA_URI` is non-empty in normal mode | Clear `MONGODB_ATLAS_ALTA_URI=` in `.env` after seeding operators. |
| Empty search results right after restore | The 7 Atlas Search indexes are still building (`PENDING` / `BUILDING`) | Wait in **Search & Vector Search** UI until all 7 show `READY` / `queryable: true`. |
| `Document failed validation` during `mongorestore` | A script was run without `WELLMART_VECTOR_MODE=atlas_autoembed`, or an unexpected field exists | Re-run Step 1 with `WELLMART_VECTOR_MODE=atlas_autoembed` and restore with `--noOptionsRestore --noIndexRestore`. |

---

## Further Reading

- [Snapshot restore guide (Community & PostgreSQL)](README.en.md)
- [Technical guide — Atlas M10 from scratch](../docs/guia-tecnica.en.md#setting-up-atlas-m10-from-scratch)
- [Full RF-64 Atlas migration plan & results](../migration/MIGRATION-TO-ATLAS.en.md)
- [MongoDB Atlas Automated Embedding docs](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/)
- [MongoDB Atlas Custom Database Roles](https://www.mongodb.com/docs/atlas/security-add-mongodb-roles/)
