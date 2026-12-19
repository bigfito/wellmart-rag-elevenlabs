// Usuarios de MongoDB con privilegios mínimos (RF-09, RF-27 y RF-38).
// Lo ejecuta un administrador. Se puede repetir: actualiza los roles y, si se da una
// contraseña, la del usuario.
//
//   WELLMART_APP_PASSWORD=... WELLMART_PRUEBAS_PASSWORD=... WELLMART_ALTA_PASSWORD=... mongosh "<uri de administrador>" 07-usuarios-y-roles.js
//
// Las contraseñas llegan por variables de entorno: no se escriben en este archivo ni
// en la línea de comandos. Usa contraseñas sin los caracteres @ : / ? # %.
//
//   wellmart_app      La aplicación. Lee faq, policy y USUARIO. Lee y escribe session,
//                     session_event y customer_memory. No crea ni borra colecciones
//                     ni índices, y no puede escribir en la base de conocimiento ni
//                     cambiar la contraseña de un operador.
//   wellmart_pruebas  Las pruebas de humo 03, 06 y 09. Todo, pero solo en la base
//                     desechable (wellmart_prueba). No ve la base wellmart.
//   wellmart_alta     El alta de operadores (perfil seed). Solo lee, agrega y modifica
//                     documentos de USUARIO. La aplicación nunca corre con él.
//
// La carga de la base de conocimiento y los scripts 01, 04 y 08 crean colecciones,
// validadores e índices: se ejecutan con un administrador, no con estos usuarios.

const BASE = process.env.WELLMART_DB || "wellmart";
const BASE_PRUEBA = process.env.WELLMART_PRUEBA_DB || "wellmart_prueba";
const adminDb = db.getSiblingDB("admin");

const lectura = ["find"];
const lecturaYEscritura = ["find", "insert", "update", "remove"];

const privilegiosApp = [
  { resource: { db: BASE, collection: "faq" }, actions: lectura },
  { resource: { db: BASE, collection: "policy" }, actions: lectura },
  { resource: { db: BASE, collection: "USUARIO" }, actions: lectura },
  { resource: { db: BASE, collection: "session" }, actions: lecturaYEscritura },
  { resource: { db: BASE, collection: "session_event" }, actions: lecturaYEscritura },
  { resource: { db: BASE, collection: "customer_memory" }, actions: lecturaYEscritura },
];

const privilegiosAlta = [
  { resource: { db: BASE, collection: "USUARIO" }, actions: ["find", "insert", "update"] },
];

function asegurarRol(nombre, privilegios, roles) {
  if (adminDb.getRole(nombre)) {
    adminDb.updateRole(nombre, { privileges: privilegios, roles: roles });
  } else {
    adminDb.createRole({ role: nombre, privileges: privilegios, roles: roles });
  }
}

function asegurarUsuario(nombre, contrasena, rol) {
  const roles = [{ role: rol, db: "admin" }];
  if (adminDb.getUser(nombre)) {
    const cambio = { roles: roles };
    if (contrasena) cambio.pwd = contrasena;
    adminDb.updateUser(nombre, cambio);
    return contrasena ? "actualizado, con contraseña nueva" : "actualizado, sin cambiar la contraseña";
  }
  if (!contrasena) return "no creado: falta la contraseña";
  adminDb.createUser({ user: nombre, pwd: contrasena, roles: roles });
  return "creado";
}

asegurarRol("wellmart_app", privilegiosApp, []);
asegurarRol("wellmart_alta", privilegiosAlta, []);
asegurarRol("wellmart_pruebas", [], [
  { role: "readWrite", db: BASE_PRUEBA },
  { role: "dbAdmin", db: BASE_PRUEBA },
]);

print("Rol wellmart_app: lectura de faq, policy y USUARIO; lectura y escritura de la memoria en " + BASE + ".");
print("Rol wellmart_alta: alta de operadores en USUARIO de " + BASE + ".");
print("Rol wellmart_pruebas: readWrite y dbAdmin solo en " + BASE_PRUEBA + ".");
print("Usuario wellmart_app: " + asegurarUsuario("wellmart_app", process.env.WELLMART_APP_PASSWORD, "wellmart_app"));
print("Usuario wellmart_pruebas: " + asegurarUsuario("wellmart_pruebas", process.env.WELLMART_PRUEBAS_PASSWORD, "wellmart_pruebas"));
print("Usuario wellmart_alta: " + asegurarUsuario("wellmart_alta", process.env.WELLMART_ALTA_PASSWORD, "wellmart_alta"));
