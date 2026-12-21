# MongoDB data model — Wellmart ROC operators

[Español (México)](MODELO-OPERADORES-MONGODB.md) · **English (US)**

The `wellmart` database has one collection for operators who sign in, `usuario` (RF-29 and RF-38).

See [MODELO-DATOS-MONGODB.en.md](MODELO-DATOS-MONGODB.en.md) for the knowledge base and [MODELO-MEMORIA-MONGODB.en.md](MODELO-MEMORIA-MONGODB.en.md) for memory.

These are **application users**. The `wellmart_app` account and other **MongoDB users** are created separately by [07-usuarios-y-roles.js](07-usuarios-y-roles.js).

## Upgrading an existing database

MongoDB collection names are case-sensitive. Script 08 stops if it finds `USUARIO` to avoid creating a second, empty collection. Stop the application and operator provisioning, confirm the target database and retain a backup. If both names exist, reconcile the records before proceeding.

With an administrator connected only to the target, run `db.getSiblingDB("wellmart").getCollection("USUARIO").renameCollection("usuario", false)`. The second argument prevents replacing an existing collection. In Atlas, point both custom roles at `wellmart.usuario` and retain their documented actions. On Community, rerun script 07. Check the count, validator and unique `usuario_username` index before starting the updated application and testing sign-in.

To roll back, stop the application, reverse the rename and restore the previous role resources and application version. The [historical snapshot](../../data-backup/README.en.md) retains the original name. The restore commands map it to the new name during import.

## The `usuario` collection

One document per operator.

| Field | Type | Required | Notes |
|---|---|:-:|---|
| `_id` | ObjectId | yes | |
| `username` | string | yes | Unique username the operator uses to sign in. Must be 3 to 64 characters long and start with a letter or digit. Allowed characters are lowercase unaccented letters, digits, periods, hyphens, and underscores |
| `passwordHash` | string | yes | BCrypt hash with a cost factor of 12, without the `{bcrypt}` prefix. Never store the password itself |
| `displayName` | string | yes | Name displayed on screen |

```json
{
  "_id": "… ObjectId …",
  "username": "ana.operadora",
  "passwordHash": "… hash BCrypt de 60 caracteres …",
  "displayName": "Ana Operadora"
}
```

The document has a **closed schema**. The validator rejects all other fields, including `password` and the `_class` field that Spring Data adds by default.

## Relationship to memory

The `username` identifies the owner of each conversation and the operator who approved each memory.

| Field | Collection |
|---|---|
| `metadata.principal_name` | `session` |
| `metadata.approved_by` | `customer_memory` |

See [modelo-memoria.html](modelo-memoria.html) (Spanish) for a diagram of all four collections.

Before looking up the operator, the application converts the input to lowercase and trims leading and trailing spaces. MongoDB does not enforce this relationship. If an operator is deleted, their conversations remain until they expire.

## Index

| Collection | Index | Purpose |
|---|---|---|
| `usuario` | `usuario_username` (unique) on `username` | Look up the operator at sign-in and prevent duplicate usernames |

## Who can do what

| MongoDB user | Permissions on `usuario` | Purpose |
|---|---|---|
| `wellmart_app` | Read | Verify the password at sign-in |
| `wellmart_alta` | Read, insert, and update | Provision operators (`seed` profile) |
| Administrator | Full access | Create the collection and delete operators |

The application normally has read-only access to `usuario`. Operator provisioning runs in a separate process as `wellmart_alta`. On Atlas, use `atlas,seed` with `MONGODB_ATLAS_ALTA_URI`. On Community, use `local,seed` with `MONGODB_ALTA_URI`. Never pass the Atlas provisioning credential to the regular application process. See [configuration by profile](../../migration/8G-CONFIGURACION.en.md#runtime-profiles).

## Scripts

Script `09` drops and recreates the test database. Confirm that `WELLMART_PRUEBA_DB` points to a dedicated, disposable database (default `wellmart_prueba`) and use `wellmart_pruebas`.

| File | Description |
|---|---|
| [08-operadores-coleccion-e-indices.js](08-operadores-coleccion-e-indices.js) | Creates the collection, validator, and index. You can rerun it without deleting documents. It does not provision any operators |
| [07-usuarios-y-roles.js](07-usuarios-y-roles.js) | Grants `wellmart_app` read access to `usuario` and creates `wellmart_alta` |
| [09-prueba-operadores.js](09-prueba-operadores.js) | Tests the collection in the disposable `wellmart_prueba` database, then drops the database |

```text
mongosh "<uri de administrador>" 08-operadores-coleccion-e-indices.js
mongosh "<uri>" 09-prueba-operadores.js
```

## Scope of verification

The following checks ran on MongoDB Community 9.0.8 in a separate, empty container.

- `08` runs twice without errors and preserves existing operators.
- `09` passes all 20 checks as `wellmart_pruebas`.
- `wellmart_app` can read `usuario` but cannot insert, update, or delete documents.
- `wellmart_alta` can read, insert, and update documents. It cannot delete documents or read other collections.

During initial setup, `08` and `07` left `usuario` empty. Its contents depend on the operators provisioned later. Script `09` validates the hash format using mock data. [OperadoresYAltaTests](../../src/test/java/cloud/bigfito/rag/service/acceso/OperadoresYAltaTests.java) separately verifies BCrypt encoding with passwords generated during the test.

## Subsequent implementation

- Operator provisioning (RF-38) and sign-in (RF-29) are implemented and closed. See `AltaOperadoresService` and `SeguridadConfig`.
