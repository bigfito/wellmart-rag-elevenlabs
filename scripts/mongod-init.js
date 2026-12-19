// Healthcheck de mongod que además inicializa el entorno (idempotente):
//   1. Inicia el replica set rs0 (vía localhost exception si aún no hay usuarios).
//   2. Crea el usuario root.
//   3. Crea/actualiza el usuario de mongot con el rol searchCoordinator.
//   4. Crea el administrador adicional (root + searchCoordinator) si se definió.
// Termina con código 0 solo cuando el nodo es PRIMARY y todo está listo.
//
// Los pasos 1 a 4 se ejecutan una vez por contenedor. Al terminar se deja una marca
// en /tmp y, desde entonces, el healthcheck solo comprueba que el nodo sea PRIMARY:
// no vuelve a autenticarse ni a escribir usuarios cada 10 segundos.
// La marca desaparece al recrear el contenedor (`docker compose up -d` después de
// cambiar .env), y entonces los usuarios se sincronizan de nuevo.

const fs = require('fs');
const MARCA = '/tmp/mongod-init.listo';

const env = process.env;
const rsName = env.MONGO_REPLSET_NAME;
const rsHost = env.MONGO_REPLSET_HOST;
const rootUser = env.MONGO_ROOT_USERNAME;
const rootPwd = env.MONGO_ROOT_PASSWORD;
const mongotUser = env.MONGOT_USERNAME;
const mongotPwd = env.MONGOT_PASSWORD;

const admin = db.getSiblingDB('admin');

if (fs.existsSync(MARCA)) {
  // hello no pide autenticación.
  if (!admin.runCommand({ hello: 1 }).isWritablePrimary) throw new Error('el nodo no es PRIMARY');
  print('ok');
  quit(0);
}

function tryAuth() {
  try {
    admin.auth(rootUser, rootPwd);
    return true;
  } catch (e) {
    return false;
  }
}

function waitForPrimary(seconds) {
  for (let i = 0; i < seconds; i++) {
    if (admin.runCommand({ hello: 1 }).isWritablePrimary) return true;
    sleep(1000);
  }
  return false;
}

if (!tryAuth()) {
  // Primer arranque: sin usuarios, se usa la localhost exception.
  const res = admin.runCommand({
    replSetInitiate: { _id: rsName, members: [{ _id: 0, host: rsHost }] },
  });
  if (!res.ok && (res.codeName === 'Unauthorized' || res.code === 13)) {
    // Ya hay usuarios y la contraseña de .env no es la del usuario root de la base.
    throw new Error(
      'MONGO_ROOT_PASSWORD no coincide con la contraseña del usuario root en la base. ' +
        'Cámbiala primero en la base con db.changeUserPassword y después en .env, ' +
        'o restaura en .env el valor anterior.'
    );
  }
  if (!res.ok && res.codeName !== 'AlreadyInitialized') {
    throw new Error('replSetInitiate falló: ' + JSON.stringify(res));
  }
  if (!waitForPrimary(30)) throw new Error('rs0 aún no tiene PRIMARY');

  admin.createUser({ user: rootUser, pwd: rootPwd, roles: [{ role: 'root', db: 'admin' }] });
  print('usuario root creado');
  if (!tryAuth()) throw new Error('no se pudo autenticar como root');
}

if (!waitForPrimary(5)) throw new Error('el nodo no es PRIMARY');

if (admin.getUser(mongotUser)) {
  // Mantiene la password sincronizada con .env. Una vez por contenedor.
  admin.updateUser(mongotUser, { pwd: mongotPwd, roles: [{ role: 'searchCoordinator', db: 'admin' }] });
} else {
  admin.createUser({ user: mongotUser, pwd: mongotPwd, roles: [{ role: 'searchCoordinator', db: 'admin' }] });
  print('usuario de mongot creado');
}

// Administrador adicional (opcional). Solo se crea si no existe, para no
// sobrescribir cambios de password hechos a mano en la base.
const adminUser = env.MONGO_ADMIN_USERNAME;
const adminPwd = env.MONGO_ADMIN_PASSWORD;
if (adminUser && adminPwd && !admin.getUser(adminUser)) {
  admin.createUser({
    user: adminUser,
    pwd: adminPwd,
    roles: [
      { role: 'root', db: 'admin' },
      { role: 'searchCoordinator', db: 'admin' },
    ],
  });
  print('usuario ' + adminUser + ' creado');
}

fs.writeFileSync(MARCA, new Date().toISOString());
print('ok');
