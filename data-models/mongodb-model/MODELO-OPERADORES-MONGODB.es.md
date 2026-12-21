# Modelo de datos de MongoDB — operadores de Wellmart ROC

[English](MODELO-OPERADORES-MONGODB.md) · **Español (México)**

En la base `wellmart`, la colección `usuario` contiene a los operadores que inician sesión (RF-29 y
RF-38).

La base de conocimiento está en [MODELO-DATOS-MONGODB.md](MODELO-DATOS-MONGODB.es.md) y la
memoria, en [MODELO-MEMORIA-MONGODB.md](MODELO-MEMORIA-MONGODB.es.md).

Son los usuarios **de la aplicación**. Los usuarios **de MongoDB** (`wellmart_app` y los
demás) no están aquí: los crea [07-usuarios-y-roles.js](07-usuarios-y-roles.js).

## Actualizar una base anterior

MongoDB distingue mayúsculas de minúsculas. Si ya existe `USUARIO`, el script 08 se detiene para evitar una segunda colección vacía. Detén la aplicación y el alta, confirma la base de destino y conserva un respaldo. Si existen ambos nombres, concilia los datos antes de continuar.

Con una cuenta administradora conectada únicamente al destino, ejecuta `db.getSiblingDB("wellmart").getCollection("USUARIO").renameCollection("usuario", false)`. El segundo argumento impide sustituir otra colección. En Atlas, cambia el recurso de ambos roles personalizados a `wellmart.usuario` con las acciones de la sección de permisos. En Community, vuelve a ejecutar el script 07. Comprueba el conteo, el validador y el índice único `usuario_username` antes de iniciar la versión actualizada y probar el acceso.

Para revertir el cambio con la aplicación detenida, invierte el renombrado y restaura los recursos de los roles y la versión previa de la aplicación. El [respaldo histórico](../../data-backup/README.es.md) conserva el nombre anterior. Sus comandos de restauración traducen el nombre durante la carga.

## Colección `usuario`

Un documento por operador.

| Campo | Tipo | Oblig. | Notas |
|---|---|:-:|---|
| `_id` | ObjectId | sí | |
| `username` | texto | sí | Nombre de usuario único con el que el operador inicia sesión. De 3 a 64 caracteres: letras sin acento en minúsculas, números, punto, guion y guion bajo. Empieza con letra o número |
| `passwordHash` | texto | sí | Hash BCrypt con factor de costo 12, sin el prefijo `{bcrypt}`. Nunca la contraseña |
| `displayName` | texto | sí | Nombre que se muestra en pantalla |

```json
{
  "_id": "… ObjectId …",
  "username": "ana.operadora",
  "passwordHash": "… hash BCrypt de 60 caracteres …",
  "displayName": "Ana Operadora"
}
```

El documento es **cerrado**: el validador rechaza cualquier otro campo. Eso incluye un campo
`password` y el campo `_class` que Spring Data agrega de forma predeterminada.

## Relación con la memoria

El campo `username` identifica al responsable de cada conversación y a quien aprueba cada memoria.

| Campo | Colección |
|---|---|
| `metadata.principal_name` | `session` |
| `metadata.approved_by` | `customer_memory` |

El diagrama con las cuatro colecciones es [modelo-memoria.html](modelo-memoria.html).

La aplicación convierte lo que escribe el operador a minúsculas y le quita los espacios de
los extremos antes de buscarlo. MongoDB no comprueba esta relación: si se borra un operador,
sus conversaciones siguen hasta que caducan.

## Índice

| Colección | Índice | Para qué |
|---|---|---|
| `usuario` | `usuario_username`: `username`, único | Buscar al operador al iniciar sesión y evitar nombres de usuario duplicados |

## Quién puede hacer qué

| Usuario de MongoDB | En `usuario` puede | Para qué |
|---|---|---|
| `wellmart_app` | Leer | Verificar la contraseña al iniciar sesión |
| `wellmart_alta` | Leer, agregar y modificar | El alta de operadores (perfil `seed`) |
| Un administrador | Todo | Crear la colección y borrar operadores |

La aplicación habitual solo lee `usuario`. El alta utiliza `wellmart_alta` en un proceso separado. En Atlas se combina `atlas,seed` con `MONGODB_ATLAS_ALTA_URI`. En Community se usa `local,seed` con `MONGODB_ALTA_URI`. Nunca suministres la credencial de alta de Atlas al proceso habitual. Consulta la [configuración por perfil](../../migration/8G-CONFIGURACION.es.md#perfiles-de-ejecución).

## Scripts

El script `09` elimina y recrea la base de prueba. Confirma que `WELLMART_PRUEBA_DB`
designa una base desechable y exclusiva (`wellmart_prueba` de forma predeterminada) y usa `wellmart_pruebas`.

| Archivo | Qué hace |
|---|---|
| [08-operadores-coleccion-e-indices.js](08-operadores-coleccion-e-indices.js) | Crea la colección con su validador y su índice. Se puede repetir: no borra documentos. No registra operadores |
| [07-usuarios-y-roles.js](07-usuarios-y-roles.js) | Da a `wellmart_app` la lectura de `usuario` y crea `wellmart_alta` |
| [09-prueba-operadores.js](09-prueba-operadores.js) | Prueba la colección en la base desechable `wellmart_prueba` y la borra |

```text
mongosh "<uri de administrador>" 08-operadores-coleccion-e-indices.js
mongosh "<uri>" 09-prueba-operadores.js
```

## Qué está comprobado y qué no

Comprobado en MongoDB Community 9.0.8, en un contenedor aparte y vacío:

- `08` se ejecuta dos veces sin error y no borra operadores.
- `09` pasa sus 20 comprobaciones con el usuario `wellmart_pruebas`.
- `wellmart_app` lee `usuario`, pero no puede agregar, modificar ni borrar.
- `wellmart_alta` lee, agrega y modifica. No puede borrar ni leer otras colecciones.

En la instalación inicial, `08` y `07` dejaron `usuario` vacía. El contenido depende de las
altas posteriores. El script `09` valida la forma de los hashes con datos simulados.
[OperadoresYAltaTests](../../src/test/java/cloud/bigfito/rag/service/acceso/OperadoresYAltaTests.java)
comprueba por separado la codificación BCrypt con contraseñas generadas durante la prueba.

## Construido después

- El alta de operadores (RF-38) y el inicio de sesión (RF-29) ya están programados y cerrados: `AltaOperadoresService` y `SeguridadConfig`.
