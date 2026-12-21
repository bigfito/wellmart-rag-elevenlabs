# Cómo usar el snapshot de MongoDB Community para crear el modelo en un clúster nuevo de MongoDB Atlas

[English](ATLAS-MIGRATION-GUIDE.md) · **Español (México)**

[Resumen de snapshots](README.es.md) · [Guía técnica](../docs/guia-tecnica.es.md) · [Migración RF-64 a Atlas](../docs/rf-64-mongodb-atlas.es.md)

Esta guía está pensada para alguien que usa **MongoDB Atlas** por primera vez y quiere aprovechar los datos ya cargados en [`mongodb-snapshot-20261220.archive.gz`](mongodb-snapshot-20261220.archive.gz) en lugar de empezar desde cero.

---

## 1. La idea clave: por qué NO basta con hacer `mongorestore --drop` hacia Atlas

El snapshot en `data-backup/` viene de **MongoDB Community Server**, donde los vectores se calculan en local con **`voyage-4-nano`** (arreglos de 1 024 números guardados en `faq_embedding`, `policy_embedding`, `title_embedding` y `memory_embedding`).

En **MongoDB Atlas**, Wellmart ROC funciona de forma distinta:
- Atlas usa **Automated Embedding (`autoEmbed`)** con **`voyage-4`**, calculando los vectores automáticamente dentro de Atlas a partir de los campos de texto (`content` y `metadata.title`).
- Ambos modelos (`voyage-4-nano` y `voyage-4`) viven en **espacios vectoriales distintos**. Nunca deben mezclarse.

Por eso se sigue esta secuencia segura de **4 pasos**:

1. **Crear primero el esquema de Atlas** (6 colecciones, validadores JSON Schema bilingües de Atlas, 15 índices ordinarios/TTL y **7 índices de Atlas Search / Vector Search** con `autoEmbed`).
2. **Restaurar únicamente los documentos** del snapshot (`--noOptionsRestore --noIndexRestore`), para no sobrescribir los validadores ni índices propios de Atlas.
3. **Eliminar los campos vectoriales locales obsoletos** (`faq_embedding`, `policy_embedding`, `title_embedding`, `memory_embedding`) para dejar los documentos limpios y que Atlas genere sus vectores `voyage-4`.
4. **Esperar a que los 7 índices de búsqueda muestren `READY` (`queryable: true`)** y luego borrar el usuario temporal de aprovisionamiento.

> **Camino alternativo:** también puedes construir Atlas desde los 60 PDF originales y las fuentes en inglés con `knowledge-base/carga/cargar_base_conocimiento.py` (usando `CARGA_EMBEDDINGS=atlas_autoembed`) o sincronizar una base local viva con `migration/traslado.py`. Restaurar desde `mongodb-snapshot-20261220.archive.gz` es el camino más rápido para explorar datos que ya funcionan.

---

## 2. Requisitos y configuración del clúster en Atlas (lo que suele olvidarse)

Antes de ejecutar cualquier script, prepara el clúster cuidando estos puntos:

| Ajuste | Recomendación para Wellmart ROC | Por qué importa |
|---|---|---|
| **Nivel del clúster (Tier)** | **`M10` dedicado** (o superior). Wellmart ROC usa `M10` en Google Cloud (`CENTRAL_US`). | El nivel gratuito `M0` limita los índices de Search (3 frente a los **7 requeridos**) y tiene restricciones para `autoEmbed`. |
| **Autoescalado de almacenamiento** | **Activado** | Evita quedarse sin espacio mientras se construyen los índices de búsqueda. |
| **Autoescalado de nivel (Tier)** | **Desactivado** (mientras exploras) | Protege tu presupuesto de incrementos automáticos inesperados. |
| **Versión de MongoDB** | **MongoDB 8.0 o superior** | Necesaria para búsqueda híbrida con `$rankFusion` y `autoEmbed`. |
| **Automated Embedding** | Autorizar **`voyage-4`** en Atlas | `autoEmbed` se factura aparte del cómputo y almacenamiento, según el texto vectorizado. |
| **Acceso de red (IP Access List)** | Agregar **solo tu IP pública actual** con caducidad (ej. 6 h o 24 h). **Nunca uses `0.0.0.0/0`.** | Reduce la exposición. Actualiza la regla si tu ISP cambia tu IP. Tu firewall debe permitir consultas DNS SRV (puerto 53) y salida TCP `27017`. |
| **PostgreSQL 18** | **Se queda en local** (en Docker Compose) | Atlas solo reemplaza a MongoDB. Pedidos y productos siguen corriendo en local con `postgres` y `fechas`. |

> **Consejo de costos:** un clúster `M10` genera cargos por hora mientras está encendido. Páusalo o bórralo desde la consola de Atlas al terminar. También conviene configurar una **alerta de presupuesto** en *Organization → Billing*.

---

## 3. Usuarios requeridos y roles de privilegios mínimos en MongoDB Atlas

> **Diferencia crucial con Community:** MongoDB Atlas **prohíbe** crear usuarios o roles por `mongosh` (`db.createUser()` / `db.createRole()`). El script local `07-usuarios-y-roles.js` **no funciona en Atlas**. Debes crear los roles y usuarios en la **consola web de Atlas (Database Access)** o con **Atlas CLI**.

### Usuarios recomendados

| Usuario | Vigencia | Privilegios exactos (base `wellmart`) | Uso |
|---|---|---|---|
| **`wellmart_app`** | Permanente | Rol personalizado `wellmart_app`: `find` en `faq`, `policy`, `usuario`; `find`, `insert`, `update`, `remove` en `session`, `session_event`, `customer_memory`. | Aplicación Spring Boot (`MONGODB_ATLAS_URI`). No puede alterar políticas, FAQ, contraseñas de operadores, esquemas ni índices. |
| **`wellmart_alta`** | Permanente | Rol personalizado `wellmart_alta`: `find`, `insert`, `update` **solo** en `usuario` (sin `remove`). | Exclusivamente el perfil `atlas,seed` para alta de operadores (`MONGODB_ATLAS_ALTA_URI`). Debe quedar vacía en operación normal. |
| **`wellmart_setup`** *(admin temporal)* | **Temporal — borrar al terminar** | `readWrite` + `dbAdmin` en `wellmart` (o `atlasAdmin` temporal si Atlas lo pide para crear índices Search). | Ejecutar scripts `01`, `04`, `08`, `mongorestore` y la limpieza `$unset`. **Nunca** ponerlo en el `.env` de la app. |
| **`wellmart_pruebas`** *(opcional)* | Temporal | `readWrite` + `dbAdmin` restringidos **solo** a la base desechable `wellmart_prueba`. | Pruebas de humo opcionales (`03`, `06`, `09`). Sin acceso a `wellmart`. |
| **`wellmart_migracion`** *(solo para `migration/traslado.py`)* | Temporal | `find`, `listIndexes`, `listSearchIndexes` en las 6 colecciones + `insert` solo en `usuario`, `session`, `session_event`, `customer_memory`. | No es necesario si sigues esta guía con el snapshot. Se elimina tras el corte. |

### Higiene de contraseñas

- Usa una contraseña aleatoria **distinta** para cada usuario (16+ caracteres).
- Evita caracteres especiales reservados de URL (`@ : / ? # %`) para que funcionen directo en las URI — o codifícalos para URL antes de usarlos.
- Nunca subas contraseñas, `.env` ni URI de Atlas a Git.

### Opción A — Crear roles y usuarios con Atlas CLI

```powershell
# 1. Crear los dos roles personalizados (equivalentes a 07-usuarios-y-roles.js)
atlas customDbRoles create wellmart_app `
  --privilege FIND@wellmart.faq `
  --privilege FIND@wellmart.policy `
  --privilege FIND@wellmart.usuario `
  --privilege FIND@wellmart.session --privilege INSERT@wellmart.session --privilege UPDATE@wellmart.session --privilege REMOVE@wellmart.session `
  --privilege FIND@wellmart.session_event --privilege INSERT@wellmart.session_event --privilege UPDATE@wellmart.session_event --privilege REMOVE@wellmart.session_event `
  --privilege FIND@wellmart.customer_memory --privilege INSERT@wellmart.customer_memory --privilege UPDATE@wellmart.customer_memory --privilege REMOVE@wellmart.customer_memory

atlas customDbRoles create wellmart_alta `
  --privilege FIND@wellmart.usuario --privilege INSERT@wellmart.usuario --privilege UPDATE@wellmart.usuario

# 2. Crear los usuarios (inyecta las contraseñas desde tu gestor de secretos)
atlas dbusers create --username wellmart_app   --role wellmart_app@admin   --password "<password-fuerte-app>"
atlas dbusers create --username wellmart_alta  --role wellmart_alta@admin  --password "<password-fuerte-alta>"
atlas dbusers create --username wellmart_setup --role readWrite@wellmart --role dbAdmin@wellmart --password "<password-temporal-setup>"
```

### Opción B — Crear roles y usuarios en la consola web de Atlas

1. Ve a **Security → Database Access → Custom Roles → Add New Custom Role**:
   - Nombre: `wellmart_app`
   - En la base `wellmart`: concede `find` en `faq`, `policy`, `usuario`; y `find`, `insert`, `update`, `remove` en `session`, `session_event`, `customer_memory`.
2. Repite para `wellmart_alta`:
   - Nombre: `wellmart_alta`
   - En la base `wellmart`: concede `find`, `insert`, `update` únicamente en `usuario`.
3. Ve a **Database Access → Database Users → Add New Database User** (autenticación por contraseña):
   - Crea `wellmart_app` con el rol personalizado `wellmart_app`.
   - Crea `wellmart_alta` con el rol personalizado `wellmart_alta`.
   - Crea el usuario temporal `wellmart_setup` con `readWrite` + `dbAdmin` en `wellmart` (o `atlasAdmin` si Atlas lo requiere para crear índices Search). Si está disponible, marca la expiración temporal (por ejemplo, 6 horas).

---

## 4. Paso a paso: cargar el snapshot en tu clúster nuevo de Atlas

No necesitas tener MongoDB instalado en tu equipo: puedes reutilizar `mongosh` y `mongorestore` dentro de la imagen Docker `mongod` del proyecto (o usar instalaciones locales si ya las tienes).

### Paso 1 — Crear colecciones, validadores de Atlas y los 7 índices de búsqueda

Define tus variables temporales **solo** en la sesión actual de PowerShell (reemplaza `<cluster-host>` por el host DNS de tu clúster, por ejemplo `cluster0.abcde.mongodb.net`):

```powershell
$env:ATLAS_HOST = "<cluster-host>.mongodb.net"
$env:SETUP_USER = "wellmart_setup"
$env:SETUP_PASS = "<password-temporal-setup>"
$SETUP_URI = "mongodb+srv://$($env:SETUP_USER):$($env:SETUP_PASS)@$($env:ATLAS_HOST)/wellmart?authSource=admin&tls=true"

# Ejecutar los tres scripts en modo Atlas autoEmbed (nota el GUIÓN BAJO: atlas_autoembed)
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

*(Esto crea: 6 colecciones vacías con validadores bilingües de Atlas, 15 índices ordinarios/TTL y **7 índices de Atlas Search / Vector Search**: `faq_search_index`, `faq_vector_index`, `policy_search_index`, `policy_vector_index`, `session_text_index`, `session_autoembed_index` y `memory_autoembed_index`.)*

### Paso 2 — Restaurar los 859 documentos (sin sobrescribir opciones ni índices de Atlas)

Fíjate en las dos banderas clave: **`--noOptionsRestore --noIndexRestore`**.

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

### Paso 3 — Retirar los campos vectoriales locales obsoletos (`voyage-4-nano`)

Atlas genera los vectores `voyage-4` internamente y no requiere los arreglos calculados en Community. Retíralos para dejar las colecciones limpias:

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

### Paso 4 — Verificar conteos y esperar a que los 7 índices pasen a `READY`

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

Conteos esperados: **`faq: 87`**, **`policy: 227`**, **`session: 6`**, **`session_event: 32`**, **`customer_memory: 2`**, **`usuario: 12`** (**`366` en total**).

Luego abre **Atlas Console → Clusters → Search & Vector Search** y espera a que los **7 índices** estén en estado **`ACTIVE` / `READY` (`queryable: true`)** (suele tomar un par de minutos mientras Atlas calcula los embeddings `voyage-4` de `content` y `metadata.title`).

### Paso 5 — Eliminar el usuario temporal y limpiar variables

1. En **Atlas Console → Database Access**, **elimina `wellmart_setup`** de inmediato.
2. Limpia las variables de tu sesión de PowerShell:

```powershell
Remove-Item Env:SETUP_USER, Env:SETUP_PASS, Env:ATLAS_HOST -ErrorAction SilentlyContinue
Remove-Variable SETUP_URI -ErrorAction SilentlyContinue
```

### Paso 6 — (Recomendado) Definir tus propias contraseñas de operador en `usuario`

La colección `usuario` restaurada contiene 12 cuentas sintéticas de demostración y prueba (`maria.lopez`, `teresa.aguilar`, `raul.ceballos`, `ines.molinari` y 8 cuentas `prueba.it.*`) únicamente con hashes BCrypt. Para iniciar sesión con contraseñas conocidas por ti:
- Sigue el procedimiento `atlas,seed` de la [guía técnica](../docs/guia-tecnica.es.md#atlas-m10-desde-cero) usando **`wellmart_alta`** (`MONGODB_ATLAS_ALTA_URI`) y un JSON temporal ubicado **fuera** del repositorio.
- Borra el JSON temporal y deja `MONGODB_ATLAS_ALTA_URI=` **vacía** en `.env` al terminar (`ValidacionAtlas` impide arrancar la app normal si tiene valor).

### Paso 7 — Conectar Wellmart ROC a Atlas

Copia `.env.example` a `.env` y llena tus secretos (nunca subas `.env`):

```ini
WELLMART_ATLAS_HOST=<cluster-host>.mongodb.net
MONGODB_ATLAS_USERNAME=wellmart_app
MONGODB_ATLAS_PASSWORD=<password-fuerte-app>
MONGODB_ATLAS_URI=mongodb+srv://${MONGODB_ATLAS_USERNAME}:${MONGODB_ATLAS_PASSWORD}@${WELLMART_ATLAS_HOST}/wellmart?authSource=admin&tls=true
MONGODB_ATLAS_ALTA_URI=
POSTGRES_COPILOT_PASSWORD=<password-del-rol-copilot>
ANTHROPIC_API_KEY=<tu-clave-de-anthropic>
```

Restaura PostgreSQL localmente (ver [README.es.md](README.es.md#restaurar-postgresql-18-docker-compose)) y levanta la app dockerizada en el perfil predeterminado `atlas`:

```powershell
docker compose up -d --wait app
```

Abre `http://127.0.0.1:8081/login` e inicia sesión con tu cuenta de operador.

---

## 5. Consideraciones adicionales de MongoDB Atlas que suelen pasarse por alto

- **Validación estricta al arranque (`ValidacionAtlas`):** el perfil `atlas` exige `mongodb+srv://`, un host `*.mongodb.net`, `tls=true`, ausencia de `directConnection=true`, base `wellmart`, usuario `wellmart_app` y `MONGODB_ATLAS_ALTA_URI` **vacía** fuera del perfil `seed`.
- **Ojo con guion bajo vs. guion medio:** los scripts de `mongosh` (`01`, `04`) usan `WELLMART_VECTOR_MODE=atlas_autoembed` (**guion bajo**). Spring Boot (`application-atlas.yml`) usa `atlas-auto-embed` (**guiones medios**). No los mezcles.
- **Umbrales ya calibrados para Atlas:** `application-atlas.yml` ya define los umbrales de `voyage-4` (`0,667` conocimiento, `0,70` historial, `0,68` memoria). No copies los umbrales locales de Community (`0,66` / `0,69` / `0,66`) hacia Atlas.
- **Caducidad automática TTL en sesiones restauradas:** `session` y `session_event` tienen índice TTL de 30 días sobre `expires_at`, y `customer_memory` vence a los 12 meses. Como las conversaciones de ejemplo conservan la fecha del snapshot, el monitor TTL de Atlas las eliminará automáticamente pasados 30 días; es comportamiento esperado, no pérdida de datos.
- **Sin índice Search en `session_event` ni en `usuario`:** es intencional por privacidad e higiene del modelo.
- **Respaldos y recuperación:** para un entorno académico, los respaldos continuos en la nube son opcionales. Si borras o pausas el clúster, conserva los archivos de `data-backup/` para reconstruirlo rápidamente en cualquier momento.

## 6. Solución rápida de problemas

| Síntoma | Causa probable | Solución |
|---|---|---|
| `ServerSelectionTimeout` / conexión rechazada | Tu IP pública cambió o falta en la lista de Atlas | Actualiza **Network Access** en Atlas con tu IP actual (con caducidad temporal). |
| `MongoSecurityException` / fallo de auth | Carácter especial (`@ : / ? # %`) sin codificar en la contraseña o usuario incorrecto | Usa una contraseña segura para URL o codifícala en `.env`; verifica `authSource=admin`. |
| `Revisa MONGODB_ATLAS_URI` al arrancar | Falta `mongodb+srv://`, `tls=true`, o tiene `directConnection=true` | Usa el formato exacto mostrado en el Paso 7 (`ValidacionAtlas`). |
| `Reserva MONGODB_ATLAS_ALTA_URI para el perfil atlas,seed` | `MONGODB_ATLAS_ALTA_URI` quedó con valor en modo normal | Déjala vacía (`MONGODB_ATLAS_ALTA_URI=`) en `.env` tras dar de alta operadores. |
| Búsquedas vacías justo tras restaurar | Los 7 índices de Atlas Search siguen construyéndose (`PENDING` / `BUILDING`) | Espera en **Search & Vector Search** hasta ver los 7 en `READY` / `queryable: true`. |
| `Document failed validation` durante `mongorestore` | Un script corrió sin `WELLMART_VECTOR_MODE=atlas_autoembed`, o falta una bandera | Repite el Paso 1 con `WELLMART_VECTOR_MODE=atlas_autoembed` y restaura con `--noOptionsRestore --noIndexRestore`. |

---

## Lecturas adicionales

- [Guía de restauración del snapshot local (Community y PostgreSQL)](README.es.md)
- [Guía técnica — Atlas M10 desde cero](../docs/guia-tecnica.es.md#atlas-m10-desde-cero)
- [Plan y resultados completos de migración RF-64](../migration/MIGRATION-TO-ATLAS.es.md)
- [Documentación de Automated Embedding en MongoDB Atlas](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/)
- [Roles personalizados en MongoDB Atlas](https://www.mongodb.com/docs/atlas/security-add-mongodb-roles/)
