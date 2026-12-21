// Prueba de humo de la colección usuario: validador e índice único.
// Trabaja en una base desechable y la borra al terminar. No toca la base "wellmart".
// La base desechable es "wellmart_prueba"; se cambia con WELLMART_PRUEBA_DB.
//
//   mongosh "<uri>" 09-prueba-operadores.js
//
// Permisos: basta un usuario con readWrite y dbAdmin sobre la base desechable
// (el rol wellmart_pruebas de 07-usuarios-y-roles.js).
//
// Los hashes son inventados: tienen la forma de BCrypt, pero no salen de ninguna contraseña.

const BASE_DE_PRUEBA_O = process.env.WELLMART_PRUEBA_DB || "wellmart_prueba";
if (BASE_DE_PRUEBA_O === "wellmart") throw new Error("La prueba no se ejecuta sobre la base wellmart.");
process.env.WELLMART_DB = BASE_DE_PRUEBA_O;
db.getSiblingDB(BASE_DE_PRUEBA_O).dropDatabase();
load(__dirname + "/08-operadores-coleccion-e-indices.js");

const po = db.getSiblingDB(BASE_DE_PRUEBA_O);
const HASH_O = "$2a$12$" + "A".repeat(53);

let fallosO = 0;
let totalO = 0;
function comprobarO(nombre, condicion, detalle) {
  totalO++;
  if (!condicion) fallosO++;
  print((condicion ? "  ok     " : "  FALLA  ") + nombre + (condicion ? "" : "  ->  " + detalle));
}
function codigoO(operacion) {
  try {
    operacion();
    return 0;
  } catch (e) {
    return e.code || (e.writeErrors && e.writeErrors[0] && e.writeErrors[0].code) || -1;
  }
}
// Un operador válido con los cambios indicados. Un valor undefined quita el campo.
function operador(cambios) {
  const o = Object.assign({ username: "prueba.operador", passwordHash: HASH_O, displayName: "Operador de Prueba" }, cambios);
  Object.keys(o).forEach((k) => o[k] === undefined && delete o[k]);
  return o;
}
function insertar(cambios) {
  return codigoO(() => po.usuario.insertOne(operador(cambios)));
}

const RECHAZADO = 121;
const DUPLICADO = 11000;

print("\nAlta");
comprobarO("acepta un operador válido", insertar({ username: "ana.operadora", displayName: "Ana Operadora" }) === 0, "lo rechazó");
comprobarO("rechaza un username repetido", insertar({ username: "ana.operadora" }) === DUPLICADO, "lo aceptó");
comprobarO("encuentra al operador por su username", (po.usuario.findOne({ username: "ana.operadora" }) || {}).displayName === "Ana Operadora", "no lo encontró");

print("\nContraseña");
comprobarO("rechaza una contraseña en texto plano", insertar({ passwordHash: "una-contraseña" }) === RECHAZADO, "la aceptó");
comprobarO("rechaza un hash BCrypt con un costo distinto de 12", insertar({ passwordHash: "$2a$10$" + "A".repeat(53) }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un hash con el prefijo {bcrypt}", insertar({ passwordHash: "{bcrypt}" + HASH_O }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un hash incompleto", insertar({ passwordHash: HASH_O.slice(0, -1) }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un hash con un salto de línea al final", insertar({ passwordHash: HASH_O + "\n" }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un operador sin passwordHash", insertar({ passwordHash: undefined }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un campo password aparte", insertar({ password: "una-contraseña" }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza cambiar el hash por texto plano", codigoO(() => po.usuario.updateOne({ username: "ana.operadora" }, { $set: { passwordHash: "una-contraseña" } })) === RECHAZADO, "lo aceptó");

print("\nNombre de usuario y nombre visible");
comprobarO("rechaza un username con mayúsculas", insertar({ username: "Ana.Operadora" }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un username con espacios en los extremos", insertar({ username: " luis.operador " }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un username con un salto de línea al final", insertar({ username: "luis.operador\n" }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un operador sin username", insertar({ username: undefined }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un operador sin nombre visible", insertar({ displayName: undefined }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza un nombre visible en blanco", insertar({ displayName: "   " }) === RECHAZADO, "lo aceptó");
comprobarO("rechaza el campo _class que agrega Spring Data", insertar({ _class: "cloud.bigfito.rag.model.Usuario" }) === RECHAZADO, "lo aceptó");

print("\nEstructura");
comprobarO("los operadores usan solo el nombre en minúsculas",
  po.getCollectionNames().includes("usuario") && !po.getCollectionNames().includes("USUARIO"),
  "nombre de colección inesperado");
comprobarO("el índice de username es único", po.usuario.getIndexes().some((i) => i.name === "usuario_username" && i.unique === true), "no existe o no es único");
load(__dirname + "/08-operadores-coleccion-e-indices.js");
comprobarO("repetir el script no borra operadores", po.usuario.countDocuments({}) === 1, "cambió el número de operadores");

po.usuario.renameCollection("USUARIO", false);
let rechazoAnterior = false;
try {
  load(__dirname + "/08-operadores-coleccion-e-indices.js");
} catch (error) {
  rechazoAnterior = String(error).includes("Existe la colección anterior USUARIO");
}
comprobarO("evita crear dos colecciones de operadores al actualizar una base anterior",
  rechazoAnterior && !po.getCollectionNames().includes("usuario") && po.USUARIO.countDocuments({}) === 1,
  "se requiere una migración explícita");
po.dropDatabase();
print("\n" + (fallosO === 0 ? "Todas las comprobaciones pasaron (" + totalO + ")." : fallosO + " de " + totalO + " comprobaciones fallaron."));
if (fallosO > 0) quit(1);
