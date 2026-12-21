// Colección, validador e índice de los operadores que inician sesión en Wellmart ROC
// (RF-29 y RF-38). Se puede ejecutar más de una vez: no borra documentos.
//
//   mongosh "<uri de administrador>" 08-operadores-coleccion-e-indices.js
//
// La base se toma de la variable de entorno WELLMART_DB (por omisión, "wellmart").
//
//   usuario  Un operador. Son los usuarios de la aplicación, no los de MongoDB:
//            esos los crea 07-usuarios-y-roles.js.
//
// Este script no da de alta a nadie: MongoDB no calcula hashes BCrypt. De eso se
// encarga la aplicación, con el perfil seed.
//
// El validador es cerrado: rechaza cualquier campo que no esté en la lista. Así, una
// contraseña en texto plano no cabe ni en passwordHash ni en un campo aparte.
// Los patrones terminan en \z y no en $, que admite un salto de línea al final.

const NOMBRE_BASE_OPERADORES = process.env.WELLMART_DB || "wellmart";
const baseOperadores = db.getSiblingDB(NOMBRE_BASE_OPERADORES);

const validadorUsuario = {
  $jsonSchema: {
    bsonType: "object",
    required: ["_id", "username", "passwordHash", "displayName"],
    additionalProperties: false,
    properties: {
      _id: { bsonType: "objectId" },
      username: {
        bsonType: "string",
        pattern: "^[a-z0-9][a-z0-9._-]{2,63}\\z",
        description: "Ya normalizado: en minúsculas y sin espacios. Es el principal_name de session",
      },
      passwordHash: {
        bsonType: "string",
        pattern: "^\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}\\z",
        description: "Hash BCrypt con factor de costo 12. Nunca la contraseña",
      },
      displayName: {
        bsonType: "string",
        pattern: "\\S",
        description: "Nombre que se muestra en pantalla",
      },
    },
  },
};

const coleccionesOperadores = baseOperadores.getCollectionNames();
if (coleccionesOperadores.includes("USUARIO")) {
  throw new Error("Existe la colección anterior USUARIO. Migra los operadores antes de aprovisionar usuario. Consulta MODELO-OPERADORES-MONGODB.es.md.");
}
if (coleccionesOperadores.includes("usuario")) {
  baseOperadores.runCommand({ collMod: "usuario", validator: validadorUsuario, validationLevel: "strict", validationAction: "error" });
} else {
  baseOperadores.createCollection("usuario", { validator: validadorUsuario, validationLevel: "strict", validationAction: "error" });
}

baseOperadores.usuario.createIndex({ username: 1 }, { name: "usuario_username", unique: true });

print("Base: " + NOMBRE_BASE_OPERADORES);
print("Colección usuario lista, con " + baseOperadores.usuario.countDocuments({}) + " operadores.");
