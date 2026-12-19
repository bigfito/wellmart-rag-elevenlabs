// node --test scripts/tests/rf33-laboratorio.test.cjs
// Arnés del laboratorio RF-33 (scripts/tests/rf33-laboratorio.js) con dobles, sin red ni servidor.
// Ejecuta el arnés, 05 y 10 en un contexto de mongosh simulado con dos conexiones: la de mongosh
// (local) y la que abre new Mongo(uri) (Atlas). En modo --nodb, leer db (incluso typeof db) lanza
// MongoshInvalidInputError, como mongosh 2.x con SHAPI-10004.
//
// RF33_LAB_ARNES=<ruta> ejecuta las mismas pruebas contra otra versión del arnés (por ejemplo la
// copia R2 o D0-F2 de los anexos) para acreditar el antes. Las pruebas K, L y M reproducen el saldo
// del rescate D0-F2; M-01, M-02 y M-03, el de R1-F2. M-03 necesita Windows PowerShell.
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { test } = require("node:test");
const vm = require("node:vm");

const RAIZ = join(__dirname, "..", "..");
const MODELO = join(RAIZ, "data-models", "mongodb-model");
const BIBLIOTECA = readFileSync(join(MODELO, "05-consultas-memoria.js"), "utf8");
const EJECUTOR = readFileSync(join(MODELO, "10-eliminar-datos-cliente.js"), "utf8");
const RUTA_ARNES = process.env.RF33_LAB_ARNES || join(__dirname, "rf33-laboratorio.js");
const ARNES = readFileSync(RUTA_ARNES, "utf8");
// RF33_LAB_GUIA=<ruta> comprueba otra versión de la guía (por ejemplo la copia D0-F2 del anexo).
const RUTA_GUIA = process.env.RF33_LAB_GUIA || join(RAIZ, "docs", "rf-33-borrado.md");

const HOST = "cluster-ensayo.abcde.mongodb.net";
const SECRETO = "Clave-Secreta-De-Prueba-77";
const IDENTIDAD = "wellmart_rf33_ensayo";
const URI = `mongodb+srv://${IDENTIDAD}:${SECRETO}@${HOST}/?retryWrites=true&w=majority`;
const CORRIDA = "6f1c2a3b-4d5e-4f60-8a7b-9c0d1e2f3a4b";
const OTRA_CORRIDA = "0a1b2c3d-4e5f-4a6b-8c7d-8e9fa0b1c2d3";
const COLECCIONES = ["session", "session_event", "customer_memory"];
const SINTETICOS = [910071, 910072, 910073, 910074, 910075, 910076, 910077];

// ---------------------------------------------------------------- MongoDB en memoria

const clave = (v) => (typeof v === "bigint" ? "L" + v : v instanceof Date ? "D" + v.getTime() : typeof v + ":" + String(v));
const igual = (a, b) => clave(a) === clave(b);
const valor = (doc, ruta) => ruta.split(".").reduce((v, k) => (v === null || v === undefined ? undefined : v[k]), doc);
const comparable = (v) => (v instanceof Date ? v.getTime() : typeof v === "bigint" ? Number(v) : v);
const esOperador = (c) => c !== null && typeof c === "object" && !(c instanceof Date) && typeof c !== "bigint" && !Array.isArray(c) && Object.keys(c).some((k) => k.startsWith("$"));

function cumple(doc, filtro) {
  for (const [k, cond] of Object.entries(filtro || {})) {
    if (k === "$and") {
      if (!cond.every((f) => cumple(doc, f))) return false;
      continue;
    }
    if (k === "$or") {
      if (!cond.some((f) => cumple(doc, f))) return false;
      continue;
    }
    const v = valor(doc, k);
    if (esOperador(cond)) {
      for (const [op, x] of Object.entries(cond)) {
        if (op === "$in" && !x.some((y) => igual(v, y))) return false;
        if (op === "$nin" && x.some((y) => igual(v, y))) return false;
        if (op === "$ne" && igual(v, x)) return false;
        if (op === "$exists" && (v !== undefined) !== x) return false;
        if (op === "$gt" && !(v !== undefined && comparable(v) > comparable(x))) return false;
        if (op === "$lte" && !(v !== undefined && comparable(v) <= comparable(x))) return false;
        if (op === "$size" && !(Array.isArray(v) && v.length === x)) return false;
        if (op === "$regex" && !(typeof v === "string" && new RegExp(x).test(v))) return false;
      }
    } else if (!igual(v, cond)) return false;
  }
  return true;
}

function poner(doc, ruta, v) {
  const partes = ruta.split(".");
  let d = doc;
  for (const p of partes.slice(0, -1)) d = d[p] = d[p] && typeof d[p] === "object" ? d[p] : {};
  d[partes[partes.length - 1]] = v;
}
function quitar(doc, ruta) {
  const partes = ruta.split(".");
  let d = doc;
  for (const p of partes.slice(0, -1)) if (!(d = d[p])) return;
  delete d[partes[partes.length - 1]];
}
function aplicar(doc, cambio) {
  for (const [k, v] of Object.entries(cambio.$set || {})) poner(doc, k, structuredClone(v));
  for (const [k, v] of Object.entries(cambio.$inc || {})) poner(doc, k, typeof v === "bigint" ? BigInt(valor(doc, k) || 0n) + v : (valor(doc, k) || 0) + v);
  for (const k of Object.keys(cambio.$unset || {})) quitar(doc, k);
}

// Los mensajes de error del doble llevan la URI y la clave: el arnés nunca debe mostrarlos.
function error(codeName, code, etiquetas) {
  const e = new Error(codeName + " al hablar con " + URI);
  e.code = code;
  e.codeName = codeName;
  if (etiquetas) e.errorLabels = etiquetas;
  return e;
}
const conflicto = () => error("WriteConflict", 112, ["TransientTransactionError"]);
const duplicada = () => error("DuplicateKey", 11000);

function cursor(lista) {
  let docs = lista;
  const c = {
    toArray: () => docs.map((d) => structuredClone(d)),
    sort(orden) {
      const [[campo, dir]] = Object.entries(orden);
      docs = [...docs].sort((a, b) => (String(valor(a, campo)) < String(valor(b, campo)) ? -dir : String(valor(a, campo)) > String(valor(b, campo)) ? dir : 0));
      return c;
    },
    limit(n) {
      docs = docs.slice(0, n);
      return c;
    },
    forEach(f) {
      docs.forEach((d) => f(structuredClone(d)));
    },
  };
  return c;
}

const HOLA = {
  atlas: { setName: "atlas-shard-0", hosts: ["ac-1.abcde.mongodb.net:27017", "ac-2.abcde.mongodb.net:27017"] },
  local: { setName: "rs0", hosts: ["mongod:27017"] },
};
const justos = (base, acciones = ["find", "insert", "update", "remove", "listSearchIndexes"]) => COLECCIONES.map((c) => ({ resource: { db: base, collection: c }, actions: acciones }));

function servidor(opciones = {}) {
  const o = { perfil: "atlas", ...opciones };
  const datos = { session: new Map(), session_event: new Map(), customer_memory: new Map() };
  const versiones = new Map();
  const escrituras = [];
  const filtrosDeBorrado = [];
  const accesos = { local: 0, atlas: 0 };
  const ganchos = { alOperar: null };
  const contadores = { connectionStatus: 0 };
  const indices = {};
  const nombres =
    o.perfil === "atlas"
      ? { session: ["session_text_index", "session_autoembed_index"], customer_memory: ["memory_autoembed_index"] }
      : { session: ["session_text_index", "session_vector_index"], customer_memory: ["memory_vector_index"] };
  for (const [col, lista] of Object.entries(nombres)) {
    for (const nombre of lista) indices[nombre] = { coleccion: col, existe: true, consultable: true, status: "READY", retraso: 0, congelado: null, ...(o.indices || {})[nombre] };
  }
  const vk = (col, id) => col + "/" + String(id);
  const version = (col, id) => versiones.get(vk(col, id)) || 0;
  const tocar = (col, id) => versiones.set(vk(col, id), version(col, id) + 1);

  function buscarIndice(col, etapa) {
    const def = etapa.$search || etapa.$vectorSearch;
    const indice = indices[def.index];
    if (!indice || !indice.existe || indice.coleccion !== col || !indice.consultable) return [];
    if (indice.retraso > 0) {
      indice.retraso--;
      return [];
    }
    let fuente = [...datos[col].values()];
    if (indice.congelado) {
      fuente = indice.congelado.docs;
      if (--indice.congelado.restantes <= 0) indice.congelado = null;
    }
    if (etapa.$search) {
      const f = def.compound.filter;
      const m = def.compound.must[0];
      const ruta = m.text ? m.text.path : m.exists.path;
      return fuente.filter((d) => igual(valor(d, "metadata.customer_id"), f[0].equals.value) && comparable(valor(d, f[1].range.path)) > comparable(f[1].range.gt) && valor(d, ruta) !== undefined);
    }
    return fuente.filter((d) => cumple(d, def.filter) && valor(d, def.path) !== undefined);
  }

  function coleccion(col, vista, nombreBase, tag) {
    const fuente = () => (vista ? vista.datos[col] : datos[col]);
    const operar = (op) => {
      accesos[tag]++;
      if (ganchos.alOperar) ganchos.alOperar(tag, col, op);
    };
    const comprobar = (id) => {
      if (vista && version(col, id) !== (vista.versiones.get(vk(col, id)) || 0)) throw conflicto();
    };
    const registrar = (id, op) => {
      if (vista) vista.tocados.add(col + "\u0000" + String(id));
      else {
        escrituras.push({ op: op, base: nombreBase, col: col });
        tocar(col, id);
      }
    };
    const insertOne = (doc) => {
      operar("insertOne");
      if (fuente().has(String(doc._id))) throw duplicada();
      comprobar(doc._id);
      fuente().set(String(doc._id), structuredClone(doc));
      registrar(doc._id, "insertOne");
      return { insertedId: doc._id };
    };
    const actualizar = (filtro, cambio, varios) => {
      operar(varios ? "updateMany" : "updateOne");
      const docs = [...fuente().values()].filter((d) => cumple(d, filtro));
      const elegidos = varios ? docs : docs.slice(0, 1);
      for (const d of elegidos) {
        comprobar(d._id);
        aplicar(d, cambio);
        registrar(d._id, varios ? "updateMany" : "updateOne");
      }
      return { matchedCount: elegidos.length, modifiedCount: elegidos.length };
    };
    return {
      find: (filtro) => {
        operar("find");
        return cursor([...fuente().values()].filter((d) => cumple(d, filtro)));
      },
      findOne: (filtro) => {
        operar("findOne");
        const d = [...fuente().values()].find((x) => cumple(x, filtro));
        return d ? structuredClone(d) : null;
      },
      countDocuments: (filtro) => {
        operar("countDocuments");
        return [...fuente().values()].filter((d) => cumple(d, filtro)).length;
      },
      insertOne,
      insertMany: (docs) => docs.forEach(insertOne),
      updateOne: (filtro, cambio) => actualizar(filtro, cambio, false),
      updateMany: (filtro, cambio) => actualizar(filtro, cambio, true),
      findOneAndUpdate(filtro, cambio, opts) {
        operar("findOneAndUpdate");
        const d = [...fuente().values()].find((x) => cumple(x, filtro));
        if (d) {
          comprobar(d._id);
          aplicar(d, cambio);
          registrar(d._id, "findOneAndUpdate");
          return structuredClone(d);
        }
        if (!opts || !opts.upsert) return null;
        const nuevo = { _id: (cambio.$setOnInsert || {})._id };
        aplicar(nuevo, cambio);
        insertOne(nuevo);
        return structuredClone(nuevo);
      },
      deleteOne(filtro) {
        operar("deleteOne");
        filtrosDeBorrado.push(JSON.stringify(filtro, (_, x) => (typeof x === "bigint" ? String(x) : x)));
        const d = [...fuente().values()].find((x) => cumple(x, filtro));
        if (!d) return { deletedCount: 0 };
        comprobar(d._id);
        fuente().delete(String(d._id));
        registrar(d._id, "deleteOne");
        return { deletedCount: 1 };
      },
      deleteMany(filtro) {
        operar("deleteMany");
        filtrosDeBorrado.push(JSON.stringify(filtro, (_, x) => (typeof x === "bigint" ? String(x) : x)));
        const ids = [...fuente().values()].filter((d) => cumple(d, filtro)).map((d) => d._id);
        ids.forEach(comprobar);
        ids.forEach((id) => {
          fuente().delete(String(id));
          registrar(id, "deleteMany");
        });
        return { deletedCount: ids.length };
      },
      aggregate(pipeline) {
        operar("aggregate");
        const primera = pipeline[0];
        if (primera.$search || primera.$vectorSearch) {
          const def = primera.$search || primera.$vectorSearch;
          const indice = indices[def.index];
          if (indice && indice.error) throw error(indice.error, 1);
          const limite = (pipeline.find((e) => e.$limit) || { $limit: 1000 }).$limit;
          return cursor(buscarIndice(col, primera).slice(0, limite).map((d) => ({ _id: d._id })));
        }
        if (pipeline.some((e) => e.$group) && col === "session_event") {
          const ids = new Set([...fuente().values()].filter((e) => e.event_type !== "RF33_CERROJO").map((e) => String(e.session_id)));
          const huerfanas = [...ids].filter((id) => !datos.session.has(id)).length;
          return cursor(huerfanas ? [{ total: huerfanas }] : []);
        }
        throw new Error("pipeline no simulado");
      },
      getSearchIndexes(nombre) {
        operar("getSearchIndexes");
        const lista = Object.entries(indices).filter(([n, i]) => i.existe && i.coleccion === col && (nombre === undefined || n === nombre));
        if (lista.some(([, i]) => i.sinPermiso)) throw error("Unauthorized", 13);
        return lista.map(([n, i]) => ({ name: n, queryable: i.consultable, status: i.status }));
      },
      dropSearchIndex(nombre) {
        operar("dropSearchIndex");
        indices[nombre].existe = false;
        escrituras.push({ op: "dropSearchIndex", base: nombreBase, col: col });
      },
    };
  }

  // Como mongosh, cada base conserva sus objetos de colección: un parche sobre b.session_event
  // (el fallo intermedio de los casos) se ve en las lecturas siguientes de esa base.
  function baseDe(nombre, vista, tag) {
    const cache = {};
    const col = (c) => cache[c] || (cache[c] = coleccion(c, vista, nombre, tag));
    const b = {
      getName: () => nombre,
      getCollection: (c) => col(c),
      getMongo: () => conexiones[tag],
      getSiblingDB: (n) => baseDe(n, vista, tag),
      hello: () => {
        accesos[tag]++;
        return (o.hola && o.hola[tag]) || HOLA[tag];
      },
      runCommand(comando) {
        accesos[tag]++;
        if (comando.connectionStatus) {
          contadores.connectionStatus++;
          if ((o.fallaIdentidadEn || []).includes(contadores.connectionStatus)) throw error("Unauthorized", 13);
          const auth = tag === "atlas" ? { usuario: IDENTIDAD, privilegios: justos("wellmart_prueba"), ...(o.auth || {}) } : { usuario: "root", privilegios: undefined };
          const info = { authenticatedUsers: auth.usuario ? [{ user: auth.usuario, db: "admin" }] : [] };
          if (auth.privilegios !== null) info.authenticatedUserPrivileges = auth.privilegios;
          return { authInfo: info };
        }
        if (comando.listCollections) return { cursor: { firstBatch: COLECCIONES.map((n) => ({ name: n })) } };
        escrituras.push({ op: "runCommand", base: nombre, col: Object.keys(comando)[0] });
        return { ok: 1 };
      },
    };
    for (const c of COLECCIONES) Object.defineProperty(b, c, { get: () => col(c) });
    return b;
  }

  function conexion(tag) {
    return {
      getDB: (n) => baseDe(n, null, tag),
      startSession() {
        let vista = null;
        let nombreBase = null;
        const sesion = {
          startTransaction() {
            vista = { datos: {}, versiones: new Map(versiones), tocados: new Set() };
            for (const col of COLECCIONES) vista.datos[col] = new Map([...datos[col]].map(([k, v]) => [k, structuredClone(v)]));
          },
          getDatabase: (nombre) => {
            nombreBase = nombre;
            return baseDe(nombre, vista, tag);
          },
          commitTransaction() {
            aplicarVista();
          },
          abortTransaction() {
            vista = null;
          },
          endSession() {},
          withTransaction(cuerpo) {
            for (let intento = 1; ; intento++) {
              sesion.startTransaction();
              try {
                const r = cuerpo();
                sesion.commitTransaction();
                return r;
              } catch (e) {
                if (vista) sesion.abortTransaction();
                if (intento < 3 && e.errorLabels && e.errorLabels.includes("TransientTransactionError")) continue;
                throw e;
              }
            }
          },
        };
        function aplicarVista() {
          if (!vista) return;
          for (const t of vista.tocados) {
            const [col, id] = t.split("\u0000");
            if (version(col, id) !== (vista.versiones.get(vk(col, id)) || 0)) {
              vista = null;
              throw conflicto();
            }
          }
          for (const t of vista.tocados) {
            const [col, id] = t.split("\u0000");
            if (vista.datos[col].has(id)) datos[col].set(id, structuredClone(vista.datos[col].get(id)));
            else if (datos[col].has(id)) datos[col].delete(id);
            else continue;
            escrituras.push({ op: "commit", base: nombreBase, col: col });
            tocar(col, id);
          }
          vista = null;
        }
        return sesion;
      },
    };
  }
  const conexiones = { local: conexion("local"), atlas: conexion("atlas") };

  return {
    datos, escrituras, filtrosDeBorrado, accesos, ganchos, indices, contadores, conexiones,
    huella: () => JSON.stringify(COLECCIONES.map((c) => [...datos[c].entries()].sort()), (_, x) => (typeof x === "bigint" ? "L" + x : x)),
    insertar(col, doc) {
      datos[col].set(String(doc._id), structuredClone(doc));
      tocar(col, doc._id);
    },
    modificar(col, id, cambio) {
      aplicar(datos[col].get(String(id)), cambio);
      tocar(col, id);
    },
    // Monitor TTL: retira lo caducado.
    ttl() {
      const ahora = Date.now();
      let n = 0;
      for (const col of COLECCIONES) {
        for (const [id, d] of datos[col]) {
          const v = col === "customer_memory" ? valor(d, "metadata.expires_at") : d.expires_at;
          if (v instanceof Date && v.getTime() <= ahora) {
            datos[col].delete(id);
            tocar(col, id);
            n++;
          }
        }
      }
      return n;
    },
    // mongot asíncrono: el índice sigue devolviendo el estado actual durante n búsquedas más.
    congelar(nombre, n) {
      indices[nombre].congelado = { docs: [...datos[indices[nombre].coleccion].values()].map((d) => structuredClone(d)), restantes: n };
    },
    cerrojo: (cliente) => datos.session_event.get("rf33-cerrojo-" + cliente) || null,
    cerrojos: () => [...datos.session_event.values()].filter((d) => d.event_type === "RF33_CERROJO").length,
  };
}

// ---------------------------------------------------------------- contexto de mongosh

const EJSON = { stringify: (doc) => JSON.stringify(doc, (_, x) => (typeof x === "bigint" ? { $numberLong: String(x) } : x)) };

function contexto(s, env, extra = {}) {
  let desfase = 0;
  const impresos = [];
  const archivos = {};
  const lecturasDeDb = { n: 0 };
  const llamadasMongo = [];
  const c = {
    process: { env: { ...env } },
    Mongo: function (uri) {
      llamadasMongo.push(uri);
      if (extra.fallaConexion) throw error("HostUnreachable", 6);
      return s.conexiones.atlas;
    },
    NumberLong: (t) => BigInt(String(t)),
    EJSON,
    print: (x) => impresos.push(String(x)),
    sleep: (ms) => {
      desfase += ms;
    },
    Date: class extends Date {},
    require: (m) => {
      if (m === "crypto") return crypto;
      assert.equal(m, "fs");
      return { readFileSync: (ruta) => archivos[ruta], writeFileSync: (ruta, texto) => (archivos[ruta] = String(texto)) };
    },
    load: (ruta) => {
      if (/05-consultas-memoria\.js$/.test(ruta)) vm.runInContext(BIBLIOTECA, c, { filename: ruta });
      else if (/10-eliminar-datos-cliente\.js$/.test(ruta)) vm.runInContext(EJECUTOR, c, { filename: ruta });
      else throw new Error("load no previsto: " + ruta);
    },
    __dirname: "/rf33",
  };
  c.__leerDb = () => {
    lecturasDeDb.n++;
    if (extra.nodb) throw Object.assign(new Error("[SHAPI-10004] No connected database"), { name: "MongoshInvalidInputError", code: "SHAPI-10004" });
    return s.conexiones.local.getDB("test");
  };
  c.Date.now = () => Date.now() + desfase;
  vm.createContext(c);
  // mongosh --nodb: db existe como global, pero leerlo (también con typeof) lanza. El accesor se
  // define dentro del contexto para que typeof db lo invoque.
  vm.runInContext("Object.defineProperty(globalThis, 'db', { configurable: true, get: () => __leerDb() });", c);
  return { c, impresos, lecturasDeDb, llamadasMongo };
}

function correr(s, env, extra = {}) {
  const ctx = contexto(s, env, extra);
  let fallo = null;
  try {
    vm.runInContext(ARNES, ctx.c, { filename: "rf33-laboratorio.js" });
  } catch (e) {
    fallo = e;
  }
  const salidas = ctx.impresos.filter((l) => l.startsWith("LAB_RF33=")).map((l) => JSON.parse(l.slice("LAB_RF33=".length)));
  return { ...ctx, fallo, salidas, salida: salidas[salidas.length - 1] || null, texto: ctx.impresos.join("\n") + "\n" + (fallo ? String(fallo.stack || fallo.message) : "") };
}

function exito(r) {
  if (r.fallo) assert.fail("el arnés falló: " + r.fallo.message);
  assert.ok(r.salida, "una salida LAB_RF33");
  return r.salida;
}

const ATLAS = (paso, extra = {}) => ({
  RF33_LAB_PASO: paso, RF33_LAB_PERFIL: "atlas", RF33_LAB_BASE: "wellmart_prueba", RF33_LAB_HOST: HOST,
  RF33_LAB_IDENTIDAD: IDENTIDAD, RF33_LAB_URI: URI, RF33_LAB_CORRIDA: CORRIDA, ...extra,
});
const LOCAL = (paso, extra = {}) => ({ RF33_LAB_PASO: paso, RF33_LAB_BASE: "wellmart_rf33t", ...extra });

function sinSecretos(r) {
  for (const prohibido of [SECRETO, "mongodb+srv://", "mongodb://", HOST]) assert.ok(!r.texto.includes(prohibido), "la salida o el error no deben contener " + (prohibido === SECRETO ? "la clave" : prohibido));
  assert.ok(!("RF33_LAB_URI" in r.c.process.env), "la URI sale del entorno");
}

const escriturasDe = (s) => s.escrituras.filter((w) => w.op !== "runCommand");

// Intentos de escritura, también los que no llegan a cambiar nada (M-01 exige cero).
const OPERACIONES_DE_ESCRITURA = ["insertOne", "updateOne", "updateMany", "findOneAndUpdate", "deleteOne", "deleteMany", "dropSearchIndex"];
function contarIntentos(s) {
  const r = { n: 0 };
  s.ganchos.alOperar = (tag, col, op) => {
    if (OPERACIONES_DE_ESCRITURA.includes(op)) r.n++;
  };
  return r;
}
// Operación de un cerrojo de casos, derivada de la corrida como en el arnés.
function operacionDe(corrida, letra) {
  const h = crypto.createHash("sha256").update("rf33-lab|" + corrida + "|" + letra).digest("hex");
  return h.slice(0, 8) + "-" + h.slice(8, 12) + "-4" + h.slice(13, 16) + "-" + "89ab"[parseInt(h[16], 16) & 3] + h.slice(17, 20) + "-" + h.slice(20, 32);
}
function cerrojo(s, cliente, operacion) {
  const id = "rf33-cerrojo-" + cliente;
  s.insertar("session_event", { _id: id, session_id: id, seq: 1n, timestamp: new Date(), event_type: "RF33_CERROJO", payload: {}, metadata: { rf33: { estado: "bloqueado", operacion: operacion, desde: new Date() } }, expires_at: new Date("9999-12-31T23:59:59Z") });
}
const OTRO_CLUSTER = { setName: "atlas-otro-shard-0", hosts: ["ac-7.fghij.mongodb.net:27017", "ac-8.fghij.mongodb.net:27017"] };

// Servidor Atlas sembrado por el propio arnés (perfil atlas, --nodb).
function atlasSembrado(opciones = {}) {
  const s = servidor({ perfil: "atlas", ...opciones });
  exito(correr(s, ATLAS("sembrar"), { nodb: true }));
  return s;
}

function localSembrado() {
  const s = servidor({ perfil: "local" });
  exito(correr(s, LOCAL("sembrar")));
  return s;
}

function evidencia(s, fase, referencia, extra = {}) {
  const env = ATLAS("evidencia", { RF33_LAB_FASE: fase, RF33_LAB_ESPERA: "30", ...extra });
  if (referencia) env.RF33_LAB_REFERENCIA = JSON.stringify(referencia);
  return correr(s, env, { nodb: true });
}

// Borra A como lo haría el lanzador: cerrojo, eliminación y liberación con la biblioteca.
function borrarA(s) {
  const { c } = contexto(s, {});
  vm.runInContext(BIBLIOTECA, c);
  c.base = s.conexiones.atlas.getDB("wellmart_prueba");
  vm.runInContext(
    `const op = "11111111-2222-4333-8444-555555555555";
     bloquearCliente(base, 910071, op);
     const refs = base.session.find({ "metadata.customer_id": NumberLong("910071") }).toArray().map((d) => d._id);
     eliminarDatosDeCliente(base, 910071, { operacion: op, sesionesEsperadas: refs });
     liberarCliente(base, 910071, op);`,
    c
  );
}

// ================================================================= K · arranque

test("K · Atlas con --nodb arranca con la URI sin leer db (antes: SHAPI-10004 al evaluar typeof db)", () => {
  const s = servidor({ perfil: "atlas" });
  const r = correr(s, ATLAS("huella"), { nodb: true });
  const o = exito(r);
  assert.equal(o.paso, "huella");
  assert.equal(r.lecturasDeDb.n, 0, "el perfil atlas no lee db");
  assert.deepEqual(r.llamadasMongo, [URI], "una sola conexión, con la URI privada");
  sinSecretos(r);
});

test("K · el doble reproduce mongosh --nodb: typeof db lanza MongoshInvalidInputError", () => {
  const { c } = contexto(servidor(), {}, { nodb: true });
  assert.throws(() => vm.runInContext("typeof db", c), /SHAPI-10004/);
});

test("K · Atlas positivo: la siembra escribe solo en wellmart_prueba y no muestra secretos", () => {
  const s = servidor({ perfil: "atlas" });
  const r = correr(s, ATLAS("sembrar"), { nodb: true });
  const o = exito(r);
  assert.equal(o.paso, "sembrar");
  assert.equal(r.lecturasDeDb.n, 0);
  assert.ok(escriturasDe(s).length > 0);
  assert.deepEqual([...new Set(escriturasDe(s).map((w) => w.base))], ["wellmart_prueba"]);
  assert.equal(s.accesos.local, 0, "ninguna operación por la conexión local");
  assert.ok(![...s.datos.session.values()].some((d) => d.title_embedding), "sin vectores locales en Atlas");
  sinSecretos(r);
});

test("K · Atlas sin URI se rechaza sin conexión de respaldo aunque db esté disponible", () => {
  const s = servidor({ perfil: "atlas" });
  const env = ATLAS("sembrar");
  delete env.RF33_LAB_URI;
  const r = correr(s, env);
  assert.ok(r.fallo, "debe rechazarse");
  assert.match(r.fallo.message, /RF33_LAB_URI/);
  assert.equal(r.lecturasDeDb.n, 0, "no se usa db como respaldo");
  assert.equal(escriturasDe(s).length, 0);
});

const PETICIONES_ATLAS_INVALIDAS = [
  ["URI que no es mongodb+srv", { RF33_LAB_URI: `mongodb://${IDENTIDAD}:${SECRETO}@${HOST}:27017/` }, /mongodb\+srv/],
  ["URI de otro host", { RF33_LAB_URI: URI.replace(HOST, "otro.abcde.mongodb.net") }, /host indicado/],
  ["URI que nombra otra base", { RF33_LAB_URI: URI.replace("/?", "/wellmart?") }, /otra base/],
  ["URI con conexión directa", { RF33_LAB_URI: URI + "&directConnection=true" }, /conexión directa|TLS/],
  ["URI sin TLS", { RF33_LAB_URI: URI + "&tls=false" }, /conexión directa|TLS/],
  ["otra base", { RF33_LAB_BASE: "wellmart" }, /wellmart_prueba/],
  ["base de laboratorio local", { RF33_LAB_BASE: "wellmart_rf33t" }, /wellmart_prueba/],
  ["sin host", { RF33_LAB_HOST: "" }, /RF33_LAB_HOST/],
  ["host que no es de Atlas", { RF33_LAB_HOST: "mongod.local" }, /RF33_LAB_HOST/],
  ["sin identidad", { RF33_LAB_IDENTIDAD: "" }, /RF33_LAB_IDENTIDAD/],
  ["paso local buscar", { RF33_LAB_PASO: "buscar" }, /no admitido en Atlas/],
  ["paso local usuarios", { RF33_LAB_PASO: "usuarios" }, /no admitido en Atlas/],
  ["paso local soltar_indice", { RF33_LAB_PASO: "soltar_indice" }, /no admitido en Atlas/],
  ["paso local retraso", { RF33_LAB_PASO: "retraso" }, /no admitido en Atlas/],
  ["paso desconocido", { RF33_LAB_PASO: "borrar_todo" }, /desconocido/],
  ["casos sin corrida", { RF33_LAB_PASO: "casos", RF33_LAB_CORRIDA: "" }, /RF33_LAB_CORRIDA/],
  ["corrida que no es UUID", { RF33_LAB_CORRIDA: "corrida-1" }, /RF33_LAB_CORRIDA/],
  ["perfil desconocido", { RF33_LAB_PERFIL: "nube" }, /Perfil/],
];
for (const [nombre, cambio, mensaje] of PETICIONES_ATLAS_INVALIDAS) {
  test(`K · Atlas rechaza ${nombre} sin conectar, sin escribir y sin mostrar secretos`, () => {
    const s = servidor({ perfil: "atlas" });
    const r = correr(s, ATLAS("sembrar", cambio), { nodb: true });
    assert.ok(r.fallo, "debe rechazarse");
    assert.match(r.fallo.message, mensaje);
    assert.equal(r.llamadasMongo.length, 0, "no se conecta");
    assert.equal(escriturasDe(s).length, 0);
    sinSecretos(r);
  });
}

const DESTINOS_ATLAS_INVALIDOS = [
  ["fallo de conexión", {}, { fallaConexion: true }, /No se pudo conectar con Atlas \(HostUnreachable\)/],
  ["nodos que no son de Atlas", { hola: { atlas: HOLA.local } }, {}, /nodos no son de Atlas/],
  ["destino sin replica set", { hola: { atlas: { hosts: HOLA.atlas.hosts } } }, {}, /replica set/],
  ["otra identidad autenticada", { auth: { usuario: "wellmart_app" } }, {}, /identidad autenticada/],
  ["identidad con dropDatabase", { auth: { privilegios: justos("wellmart_prueba").concat([{ resource: { db: "wellmart_prueba", collection: "" }, actions: ["dropDatabase"] }]) } }, {}, /indebidos/],
  ["identidad que escribe en wellmart", { auth: { privilegios: justos("wellmart_prueba").concat(justos("wellmart")) } }, {}, /indebidos/],
  ["identidad que escribe en otra colección", { auth: { privilegios: justos("wellmart_prueba").concat([{ resource: { db: "wellmart_prueba", collection: "faq" }, actions: ["remove"] }]) } }, {}, /indebidos/],
  ["identidad con privilegios de cluster", { auth: { privilegios: justos("wellmart_prueba").concat([{ resource: { cluster: true }, actions: ["shutdown"] }]) } }, {}, /indebidos/],
  ["identidad de solo lectura para sembrar", { auth: { privilegios: justos("wellmart_prueba", ["find"]) } }, {}, /insuficientes/],
  ["privilegios ilegibles", { auth: { privilegios: null } }, {}, /alcance/],
  ["identidad no legible", { fallaIdentidadEn: [1] }, {}, /No se pudo leer la identidad \(Unauthorized\)/],
];
for (const [nombre, opciones, extra, mensaje] of DESTINOS_ATLAS_INVALIDOS) {
  test(`K · Atlas se detiene ante ${nombre} antes de escribir y sin exponer valores`, () => {
    const s = servidor({ perfil: "atlas", ...opciones });
    const r = correr(s, ATLAS("sembrar"), { nodb: true, ...extra });
    assert.ok(r.fallo, "debe rechazarse");
    assert.match(r.fallo.message, mensaje);
    assert.equal(escriturasDe(s).length, 0);
    assert.equal(r.lecturasDeDb.n, 0);
    sinSecretos(r);
  });
}

test("K · el perfil local con una URI contradictoria no escribe ni conecta (antes: se conectaba a la URI)", () => {
  const s = servidor({ perfil: "local" });
  const r = correr(s, LOCAL("sembrar", { RF33_LAB_URI: URI }));
  assert.ok(r.fallo);
  assert.match(r.fallo.message, /Destino ambiguo/);
  assert.equal(r.llamadasMongo.length, 0);
  assert.equal(escriturasDe(s).length, 0);
  sinSecretos(r);
});

test("K · el perfil local rechaza un host o una identidad de Atlas sin escribir", () => {
  for (const cambio of [{ RF33_LAB_HOST: HOST }, { RF33_LAB_IDENTIDAD: IDENTIDAD }]) {
    const s = servidor({ perfil: "local" });
    const r = correr(s, LOCAL("sembrar", cambio));
    assert.ok(r.fallo);
    assert.match(r.fallo.message, /Destino ambiguo/);
    assert.equal(escriturasDe(s).length, 0);
  }
});

test("K · el perfil local conectado a nodos de Atlas no escribe", () => {
  const s = servidor({ perfil: "local", hola: { local: HOLA.atlas } });
  const r = correr(s, LOCAL("sembrar"));
  assert.ok(r.fallo);
  assert.match(r.fallo.message, /perfil local apunta a Atlas/);
  assert.equal(escriturasDe(s).length, 0);
});

test("K · el perfil local con --nodb se rechaza con un motivo claro y sin otra conexión", () => {
  const s = servidor({ perfil: "local" });
  const r = correr(s, LOCAL("huella"), { nodb: true });
  assert.ok(r.fallo);
  assert.match(r.fallo.message, /requiere la conexión de mongosh/);
  assert.equal(r.llamadasMongo.length, 0);
});

test("K · se conservan los rechazos previos del perfil local", () => {
  for (const [cambio, mensaje] of [[{ RF33_LAB_BASE: "wellmart" }, /Base de laboratorio no admitida/], [{ RF33_LAB_BASE: "wellmart_prueba" }, /Base de laboratorio no admitida/], [{ RF33_LAB_PASO: "otro" }, /Paso desconocido/]]) {
    const s = servidor({ perfil: "local" });
    const r = correr(s, LOCAL("sembrar", cambio));
    assert.ok(r.fallo);
    assert.match(r.fallo.message, mensaje);
    assert.equal(escriturasDe(s).length, 0);
  }
});

test("K · un error inesperado en Atlas sale sin su mensaje (que puede llevar la URI)", () => {
  const s = servidor({ perfil: "atlas" });
  s.ganchos.alOperar = (tag, col, op) => {
    if (op === "find") throw error("NetworkTimeout", 89);
  };
  const r = correr(s, ATLAS("huella"), { nodb: true });
  assert.ok(r.fallo);
  assert.match(r.fallo.message, /NetworkTimeout/);
  sinSecretos(r);
});

// ================================================================= ruta local conservada

test("Local · sembrar, huella y casos conservan las salidas que consume el laboratorio Community", () => {
  const s = localSembrado();
  const h = exito(correr(s, LOCAL("huella")));
  assert.equal(h.huella.session.a.n, 4);
  assert.equal(h.huella.session.b.n, 2);
  assert.ok(h.huella.session_event.otros && h.huella.customer_memory.a);
  const o = exito(correr(s, LOCAL("casos")));
  const k = o.casos;
  assert.ok(k.fallo_antes_de_confirmar.estado === "no_confirmado" && k.fallo_antes_de_confirmar.huella_identica);
  assert.ok(k.fallo_intermedio.estado === "no_confirmado" && k.fallo_intermedio.huella_identica);
  assert.ok(k.reasignada.estado === "propiedad_ajena" && k.reasignada.huella_identica);
  assert.ok(k.huerfana.estado === "propiedad_incierta" && k.huerfana.huella_identica);
  assert.ok(k.escritor_bloqueado.estado === "confirmado" && k.escritor_bloqueado.intentos === 1 && k.escritor_bloqueado.escritor === "rechazado");
  assert.deepEqual(k.escritor_bloqueado.restantes, { memorias: 0, conversaciones: 0, eventos: 0 });
  assert.ok(k.altas_bloqueadas.sesion === "rechazado" && k.altas_bloqueadas.memoria === "rechazado" && k.altas_bloqueadas.verificado && k.altas_bloqueadas.otro_cliente_opera);
  assert.ok(k.carrera_directa.estado === "concurrencia" && k.carrera_directa.previos_intactos);
  assert.ok(k.sin_cerrojo.estado === "sin_bloqueo" && k.sin_cerrojo.huella_identica);
  assert.ok(k.posterior.estado_verificacion === "verificado" && k.posterior.altas_posteriores >= 1);
  assert.equal(k.cerrojos_restantes, 0);
  assert.equal(s.accesos.atlas, 0, "la ruta local no usa otra conexión");
});

test("Local · la verificación con 10 usa el perfil local (modo Community conservado)", () => {
  const s = localSembrado();
  const o = exito(correr(s, LOCAL("casos")));
  assert.equal(o.casos.altas_bloqueadas.perfil_verificacion, "local");
  assert.equal(o.casos.posterior.perfil_verificacion, "local");
});

// ================================================================= L · verificación del paso 7

test("L · casos en Atlas con --nodb: 10 recibe el contexto Atlas y no cae en la ruta local", () => {
  const s = atlasSembrado();
  const accesosLocal = s.accesos.local;
  s.contadores.connectionStatus = 0;
  const r = correr(s, ATLAS("casos"), { nodb: true });
  const o = exito(r);
  assert.equal(o.estado, "completado");
  assert.equal(o.casos.altas_bloqueadas.perfil_verificacion, "atlas");
  assert.equal(o.casos.posterior.perfil_verificacion, "atlas");
  assert.ok(o.casos.altas_bloqueadas.verificado, "verificado con la exclusión activa");
  assert.equal(o.casos.posterior.estado_verificacion, "verificado");
  assert.equal(o.casos.cerrojos_restantes, 0);
  assert.equal(r.lecturasDeDb.n, 0, "sin db");
  assert.equal(s.accesos.local, accesosLocal, "ninguna operación por la conexión local");
  assert.deepEqual(r.llamadasMongo, [URI], "10 reutiliza la conexión del arnés: sin segunda conexión");
  assert.equal(s.contadores.connectionStatus, 3, "el arnés y las dos verificaciones de 10 comprueban la identidad");
  sinSecretos(r);
});

test("L · casos en Atlas con db disponible tampoco usan la conexión local (antes: 10 adoptaba el perfil local)", () => {
  const s = atlasSembrado();
  const accesosLocal = s.accesos.local;
  const r = correr(s, ATLAS("casos"));
  exito(r);
  assert.equal(s.accesos.local, accesosLocal, "10 no consulta la conexión de mongosh");
});

test("L · un fallo de autorización en la verificación de 10 detiene los casos, libera los cerrojos propios y no expone secretos", () => {
  // Lecturas de identidad: 1 siembra, 2 casos (arnés), 3 verificación de E con 10. Falla la tercera.
  const s2 = atlasSembrado({ fallaIdentidadEn: [3] });
  const r2 = correr(s2, ATLAS("casos"), { nodb: true });
  assert.ok(r2.fallo, "los casos deben detenerse");
  const o = r2.salidas.find((x) => x.estado === "detenido");
  assert.ok(o, "salida de detención");
  assert.equal(o.fase, "verificacion_e");
  assert.match(o.causa, /No se pudo leer la identidad \(Unauthorized\)/);
  assert.equal(o.cerrojos.retenidos.length, 0);
  assert.equal(o.cerrojos.liberados, 1, "se libera el cerrojo de E tomado por la corrida");
  assert.equal(s2.cerrojos(), 0, "ningún cerrojo inadvertido");
  sinSecretos(r2);
});

test("L · una identidad con privilegios de más en la verificación de 10 se rechaza: no se suaviza el control", () => {
  // La comprobación de 10 usa el mismo alcance que la del arnés; si este cambia entre ambas, 10 lo rechaza.
  const s = atlasSembrado();
  let llamadas = 0;
  const excesivos = justos("wellmart_prueba").concat([{ resource: { db: "wellmart_prueba", collection: "" }, actions: ["dropDatabase"] }]);
  const original = s.conexiones.atlas.getDB;
  s.conexiones.atlas.getDB = function (n) {
    const b = original(n);
    const run = b.runCommand;
    b.runCommand = (cmd) => {
      if (cmd.connectionStatus && ++llamadas >= 2) return { authInfo: { authenticatedUsers: [{ user: IDENTIDAD, db: "admin" }], authenticatedUserPrivileges: excesivos } };
      return run(cmd);
    };
    return b;
  };
  const r = correr(s, ATLAS("casos"), { nodb: true });
  assert.ok(r.fallo);
  const o = r.salidas.find((x) => x.estado === "detenido");
  assert.match(o.causa, /indebidos/);
  assert.equal(s.cerrojos(), 0);
});

test("L · un fallo de conexión con un cerrojo tomado detiene los casos y libera solo el cerrojo propio", () => {
  const s = atlasSembrado();
  let disparado = false;
  s.ganchos.alOperar = (tag, col, op) => {
    if (!disparado && op === "findOne" && col === "session" && s.cerrojo(910074)) {
      disparado = true;
      throw error("HostUnreachable", 6);
    }
  };
  const r = correr(s, ATLAS("casos"), { nodb: true });
  assert.ok(r.fallo);
  const o = r.salidas.find((x) => x.estado === "detenido");
  assert.equal(o.fase, "escritor");
  assert.equal(o.causa, "HostUnreachable");
  assert.equal(o.cerrojos.liberados, 1);
  assert.equal(s.cerrojo(910074), null, "el cerrojo de D no queda tomado");
  sinSecretos(r);
});

test("L · los casos no liberan cerrojos ajenos al detenerse", () => {
  const s = atlasSembrado();
  s.insertar("session_event", { _id: "rf33-cerrojo-12345", session_id: "rf33-cerrojo-12345", seq: 1n, timestamp: new Date(), event_type: "RF33_CERROJO", payload: {}, metadata: { rf33: { estado: "bloqueado", operacion: "22222222-3333-4444-8555-666666666666", desde: new Date() } }, expires_at: new Date("9999-12-31T23:59:59Z") });
  s.ganchos.alOperar = (tag, col, op) => {
    if (op === "findOne" && col === "session" && s.cerrojo(910074)) throw error("HostUnreachable", 6);
  };
  const r = correr(s, ATLAS("casos"), { nodb: true });
  assert.ok(r.fallo);
  assert.ok(s.cerrojo(12345), "el cerrojo ajeno sigue");
});

test("L · casos repetidos se detienen por la precondición sin escribir", () => {
  const s = atlasSembrado();
  exito(correr(s, ATLAS("casos"), { nodb: true }));
  const antes = escriturasDe(s).length;
  const r = correr(s, ATLAS("casos"), { nodb: true });
  assert.ok(r.fallo);
  assert.equal(r.salida.fase, "precondicion");
  assert.equal(escriturasDe(s).length, antes);
});

test("L · el TTL durante los casos no produce falsos cambios de huella", () => {
  const s = atlasSembrado();
  // El TTL actúa entre la huella previa y la posterior del primer fallo inyectado: en la segunda
  // lectura de conversaciones con el cerrojo de C (la captura), después de la huella previa.
  let retirado = false;
  let lecturas = 0;
  s.ganchos.alOperar = (tag, col, op) => {
    if (!retirado && s.cerrojo(910073) && col === "session" && op === "find" && ++lecturas === 2) {
      retirado = true;
      s.ttl();
    }
  };
  const o = exito(correr(s, ATLAS("casos"), { nodb: true }));
  assert.ok(retirado, "el TTL actuó durante los casos");
  assert.equal(o.casos.fallo_antes_de_confirmar.huella_identica, true);
  assert.equal(o.casos.fallo_intermedio.huella_identica, true);
});

// ================================================================= M · protocolo de evidencia

test("M · evidencia antes: A y B positivos en los tres índices de Atlas, sin escrituras ni datos", () => {
  const s = atlasSembrado();
  const antes = escriturasDe(s).length;
  const r = evidencia(s, "antes");
  const o = exito(r);
  assert.equal(o.estado, "ok", JSON.stringify(o.motivos));
  assert.deepEqual(o.busquedas.indices.map((i) => i.indice), ["session_text_index", "session_autoembed_index", "memory_autoembed_index"]);
  for (const i of o.busquedas.indices) assert.ok(i.a > 0 && i.b > 0 && i.estado === "ok", i.indice);
  assert.ok(o.referencia && o.referencia.v === 2);
  assert.equal(escriturasDe(s).length, antes, "solo lee");
  assert.ok(!/licuadora|microondas|Resumen sintético|lab-a-s0|910071/.test(r.texto), "sin títulos, contenidos ni identificadores");
  sinSecretos(r);
});

test("M · evidencia antes con indexación tardía: espera acotada con sondeos y resultado ok", () => {
  const s = atlasSembrado({ indices: { session_autoembed_index: { retraso: 3 } } });
  const o = exito(evidencia(s, "antes"));
  assert.equal(o.estado, "ok");
  assert.ok(o.busquedas.indices.find((i) => i.indice === "session_autoembed_index").sondeos > 1);
});

test("M · evidencia antes sin tiempo suficiente queda pendiente, nunca ok", () => {
  const s = atlasSembrado({ indices: { memory_autoembed_index: { retraso: 1000 } } });
  const o = exito(evidencia(s, "antes", null, { RF33_LAB_ESPERA: "4" }));
  assert.equal(o.estado, "pendiente");
  assert.equal(o.busquedas.indices.find((i) => i.indice === "memory_autoembed_index").estado, "sin_control");
});

test("M · índice ausente o no consultable: indisponible y pendiente", () => {
  for (const cambio of [{ existe: false }, { consultable: false }, { status: "BUILDING" }]) {
    const s = atlasSembrado({ indices: { memory_autoembed_index: cambio } });
    const o = exito(evidencia(s, "antes", null, { RF33_LAB_ESPERA: "4" }));
    assert.equal(o.estado, "pendiente", JSON.stringify(cambio));
    assert.equal(o.busquedas.indices.find((i) => i.indice === "memory_autoembed_index").estado, "indisponible");
  }
});

test("M · sin control positivo de B la ausencia de A no se acepta", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  borrarA(s);
  for (const col of COLECCIONES) for (const [id, d] of s.datos[col]) if (/^lab-b-/.test(id) || /^lab-b-/.test(String(d.session_id))) s.datos[col].delete(id);
  const o = exito(evidencia(s, "despues", antes, { RF33_LAB_ESPERA: "4" }));
  assert.equal(o.estado, "pendiente");
  for (const i of o.busquedas.indices) assert.equal(i.estado, "sin_control");
});

test("M · antes de borrar, sin B no hay control positivo: la evidencia previa queda pendiente aunque A aparezca", () => {
  const s = atlasSembrado();
  for (const col of COLECCIONES) for (const [id, d] of s.datos[col]) if (/^lab-b-/.test(id) || /^lab-b-/.test(String(d.session_id))) s.datos[col].delete(id);
  const o = exito(evidencia(s, "antes", null, { RF33_LAB_ESPERA: "4" }));
  assert.equal(o.estado, "pendiente");
  for (const i of o.busquedas.indices) assert.ok(i.a > 0 && i.b === 0 && i.estado === "sin_control", i.indice);
  assert.ok(o.motivos.includes("B no tiene datos vigentes en las tres colecciones"));
});

test("M · evidencia después: A ausente en colecciones y búsquedas, B intacto y positivo, sin cerrojos", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  exito(correr(s, ATLAS("casos"), { nodb: true }));
  borrarA(s);
  const o = exito(evidencia(s, "despues", antes));
  assert.equal(o.estado, "ok", JSON.stringify(o.motivos));
  for (const i of o.busquedas.indices) assert.ok(i.a === 0 && i.b > 0 && i.b === antes.busquedas[i.indice].b, i.indice);
  assert.equal(o.colecciones.grupos.a, undefined);
  assert.equal(o.colecciones.grupos.cerrojos, undefined);
});

test("M · retirada asíncrona en el índice: espera hasta que A desaparece; sin tiempo, con_resultados", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  s.congelar("memory_autoembed_index", 6);
  borrarA(s);
  const o = exito(evidencia(s, "despues", antes));
  assert.equal(o.estado, "ok");
  assert.ok(o.busquedas.indices.find((i) => i.indice === "memory_autoembed_index").sondeos > 1);
  const s2 = atlasSembrado();
  const antes2 = exito(evidencia(s2, "antes")).referencia;
  s2.congelar("memory_autoembed_index", 1000);
  borrarA(s2);
  const o2 = exito(evidencia(s2, "despues", antes2, { RF33_LAB_ESPERA: "4" }));
  assert.equal(o2.estado, "pendiente");
  assert.equal(o2.busquedas.indices.find((i) => i.indice === "memory_autoembed_index").estado, "con_resultados");
});

test("M · un cambio en B o en los datos no vinculados deja la evidencia pendiente", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  borrarA(s);
  s.modificar("customer_memory", "lab-b-m1", { $set: { content: "Otro contenido" } });
  s.modificar("session_event", "lab-anonima-e0", { $set: { message_content: "Otro" } });
  const o = exito(evidencia(s, "despues", antes));
  assert.equal(o.estado, "pendiente");
  assert.ok(o.motivos.includes("B cambió en recuento o huella"));
  assert.ok(o.motivos.includes("los datos no vinculados cambiaron"));
});

test("M · un documento caducado de A que queda tras el borrado no se da por ausente", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  const vencida = structuredClone(s.datos.customer_memory.get("lab-a-m-vencida"));
  borrarA(s);
  s.insertar("customer_memory", vencida);
  const o = exito(evidencia(s, "despues", antes));
  assert.equal(o.estado, "pendiente");
  assert.ok(o.motivos.includes("quedan documentos de A, vigentes o caducados"));
});

test("M · caducidad: el TTL entre dos evidencias no cambia las huellas", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  assert.ok(s.ttl() >= 3, "el TTL retira la conversación, el evento y la memoria vencidos de A");
  const o = exito(evidencia(s, "sin_cambios", antes));
  assert.equal(o.estado, "ok", JSON.stringify(o.motivos));
  assert.deepEqual(o.referencia, antes, "misma referencia: la retirada de lo caducado no es un cambio");
});

test("M · repetición y solo verificación: sin_cambios tras el borrado es estable y no escribe", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  borrarA(s);
  const despues = exito(evidencia(s, "despues", antes)).referencia;
  const escritas = escriturasDe(s).length;
  const o1 = exito(evidencia(s, "sin_cambios", despues));
  const o2 = exito(evidencia(s, "sin_cambios", despues));
  assert.equal(o1.estado, "ok");
  assert.deepEqual(o1.referencia, o2.referencia);
  assert.equal(escriturasDe(s).length, escritas);
});

test("M · índice retirado tras el borrado: colecciones ok, búsqueda indisponible y evidencia pendiente", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  borrarA(s);
  const despues = exito(evidencia(s, "despues", antes)).referencia;
  s.indices.memory_autoembed_index.existe = false;
  const o = exito(evidencia(s, "sin_cambios", despues, { RF33_LAB_ESPERA: "10" }));
  assert.equal(o.estado, "pendiente");
  assert.equal(o.colecciones.estado, "ok");
  assert.equal(o.busquedas.indices.find((i) => i.indice === "memory_autoembed_index").estado, "indisponible");
  assert.equal(o.referencia, null, "sin referencia nueva si falta una búsqueda");
});

test("M-02 · la referencia lleva huellas opacas de destino y corrida con integridad, sin datos de conexión", () => {
  const s = atlasSembrado();
  const ref = exito(evidencia(s, "antes")).referencia;
  assert.equal(ref.v, 2);
  assert.match(ref.destino, /^[0-9a-f]{32}$/);
  assert.match(ref.corrida, /^[0-9a-f]{16}$/);
  assert.match(ref.integridad, /^[0-9a-f]{64}$/);
  const texto = JSON.stringify(ref);
  for (const prohibido of [HOST, "abcde", "atlas-shard-0", "ac-1", CORRIDA, IDENTIDAD, "910071", "lab-a-", "laboratorio"]) assert.ok(!texto.includes(prohibido), "la referencia no lleva " + prohibido);
});

test("M-02 · matriz de dos corridas y dos destinos: solo la referencia de la misma corrida y el mismo clúster vale", () => {
  const d1 = atlasSembrado();
  const d2 = atlasSembrado({ hola: { atlas: OTRO_CLUSTER } });
  const c1d1 = exito(evidencia(d1, "antes")).referencia;
  const c1d2 = exito(evidencia(d2, "antes")).referencia;
  const c2d1 = exito(evidencia(d1, "antes", null, { RF33_LAB_CORRIDA: OTRA_CORRIDA })).referencia;
  assert.notEqual(c1d1.destino, c1d2.destino, "mismo perfil y base, distinto clúster: distinta huella");
  assert.notEqual(c1d1.corrida, c2d1.corrida);
  assert.equal(c1d1.destino, c2d1.destino);
  for (const [ref, mensaje] of [[c1d2, /otro destino/], [c2d1, /otra corrida/]]) {
    const intentos = contarIntentos(d1);
    const r = evidencia(d1, "sin_cambios", ref);
    assert.ok(r.fallo, "referencia cruzada rechazada");
    assert.match(r.fallo.message, mensaje);
    assert.equal(intentos.n, 0, "sin escrituras");
    sinSecretos(r);
  }
  // En el otro clúster tampoco vale la referencia del primero, aunque la corrida sea la misma.
  const r = evidencia(d2, "sin_cambios", c1d1);
  assert.match(r.fallo.message, /otro destino/);
  d1.ganchos.alOperar = null;
  assert.equal(exito(evidencia(d1, "sin_cambios", c1d1)).estado, "ok", "la propia sí");
});

test("M-02 · referencias ausentes, incompletas o manipuladas se rechazan sin escrituras", () => {
  const s = atlasSembrado();
  const ref = exito(evidencia(s, "antes")).referencia;
  const copia = () => JSON.parse(JSON.stringify(ref));
  const sin = (campo) => {
    const r = copia();
    delete r[campo];
    return r;
  };
  const casos = [
    [null, /no es una referencia válida/],
    [{ ...copia(), v: 1 }, /no es una referencia válida/],
    [sin("integridad"), /no es una referencia válida/],
    [sin("destino"), /no es una referencia válida/],
    [sin("corrida"), /no es una referencia válida/],
    [(() => { const r = copia(); delete r.busquedas.memory_autoembed_index; return r; })(), /no es una referencia válida/],
    [(() => { const r = copia(); delete r.grupos.b; return r; })(), /no es una referencia válida/],
    [(() => { const r = copia(); delete r.grupos.b.m; return r; })(), /no es una referencia válida/],
    [{ ...copia(), grupos: { "b; drop": {} } }, /no es una referencia válida/],
    [{ ...copia(), base: "wellmart" }, /otro destino/],
    [{ ...copia(), perfil: "local" }, /otro destino/],
    [(() => { const r = copia(); r.busquedas.session_text_index.b += 1; return r; })(), /manipulada/],
    [(() => { const r = copia(); r.grupos.b.s.h = "0".repeat(16); return r; })(), /manipulada/],
    [(() => { const r = copia(); r.grupos.otros.e.n += 1; return r; })(), /manipulada/],
  ];
  for (const [r, mensaje] of casos) {
    const intentos = contarIntentos(s);
    const x = evidencia(s, "despues", r);
    assert.ok(x.fallo, JSON.stringify(r).slice(0, 80));
    assert.match(x.fallo.message, mensaje);
    assert.equal(intentos.n, 0);
  }
  s.ganchos.alOperar = null;
  assert.match(evidencia(s, "otra").fallo.message, /RF33_LAB_FASE/);
  const sinCorrida = ATLAS("evidencia", { RF33_LAB_FASE: "antes" });
  delete sinCorrida.RF33_LAB_CORRIDA;
  assert.match(correr(s, sinCorrida, { nodb: true }).fallo.message, /RF33_LAB_CORRIDA/);
});

test("M-02 · recuperación con evidencia válida: tras interrumpirse, la misma referencia sirve en otro proceso aunque cambie el orden de claves", () => {
  const s = atlasSembrado();
  const antes = exito(evidencia(s, "antes")).referencia;
  borrarA(s);
  let cortes = 0;
  s.ganchos.alOperar = (tag, col, op) => {
    // Las búsquedas absorben sus errores como índice indisponible; la lectura de colecciones no.
    if (op === "find" && cortes++ === 0) throw error("NetworkTimeout", 89);
  };
  const corte = evidencia(s, "despues", antes);
  assert.ok(corte.fallo, "la primera evidencia se interrumpe");
  sinSecretos(corte);
  s.ganchos.alOperar = null;
  // PowerShell (ConvertFrom-Json y ConvertTo-Json) puede devolver las claves en otro orden.
  const invertir = (x) => (x && typeof x === "object" && !Array.isArray(x) ? Object.fromEntries(Object.entries(x).reverse().map(([k, v]) => [k, invertir(v)])) : x);
  const o = exito(evidencia(s, "despues", invertir(antes)));
  assert.equal(o.estado, "ok", JSON.stringify(o.motivos));
});

test("M · sembrar sobre restos se detiene sin escribir (repetición)", () => {
  const s = atlasSembrado();
  const antes = escriturasDe(s).length;
  const r = correr(s, ATLAS("sembrar"), { nodb: true });
  assert.ok(r.fallo);
  assert.equal(r.salida.estado, "detenido");
  assert.equal(r.salida.conciliacion.estado, "residuos");
  assert.equal(escriturasDe(s).length, antes);
});

test("M · limpiar retira solo el inventario por _id exacto, sin comodines, y es idempotente", () => {
  const s = atlasSembrado();
  exito(correr(s, ATLAS("casos"), { nodb: true }));
  borrarA(s);
  s.insertar("session", { _id: "conversacion-real", created_at: new Date(), expires_at: new Date(Date.now() + 1e9), metadata: { customer_id: 5n } });
  s.filtrosDeBorrado.length = 0;
  const o = exito(correr(s, ATLAS("limpiar"), { nodb: true }));
  assert.equal(o.estado, "limpio");
  assert.ok(o.retirados.session > 0 && o.retirados.session_event > 0 && o.retirados.customer_memory > 0);
  assert.ok(s.filtrosDeBorrado.length > 0 && s.filtrosDeBorrado.every((f) => !f.includes("$regex")), "ningún borrado por patrón");
  assert.ok(s.datos.session.has("conversacion-real"), "lo ajeno queda");
  assert.equal([...s.datos.session.keys()].filter((k) => k.startsWith("lab-")).length, 0);
  const o2 = exito(correr(s, ATLAS("limpiar"), { nodb: true }));
  assert.deepEqual(o2.retirados, { session_event: 0, customer_memory: 0, session: 0 });
  assert.equal(o2.estado, "limpio");
});

test("M · un resto desconocido con prefijo lab- detiene la limpieza sin tocar nada (antes: comodín)", () => {
  const s = atlasSembrado();
  s.insertar("session", { _id: "lab-x-ajena", created_at: new Date(), expires_at: new Date(Date.now() + 1e9), metadata: { principal_name: "otro" } });
  const huella = s.huella();
  const r = correr(s, ATLAS("limpiar"), { nodb: true });
  assert.ok(r.fallo);
  assert.equal(r.salida.estado, "detenido");
  assert.equal(r.salida.conciliacion.estado, "propiedad_incierta");
  assert.equal(s.huella(), huella, "nada cambió");
});

test("M · un dato de un cliente sintético fuera del inventario es propiedad incierta", () => {
  const s = atlasSembrado();
  s.insertar("customer_memory", { _id: "mem-de-la-app", content: "x", metadata: { customer_id: 910072n, expires_at: new Date(Date.now() + 1e9) } });
  const o = exito(correr(s, ATLAS("conciliar"), { nodb: true }));
  assert.equal(o.estado, "propiedad_incierta");
  assert.equal(o.desconocidos.customer_memory, 1);
});

test("M · tras una interrupción, limpiar con la misma corrida libera solo su cerrojo y deja la base limpia", () => {
  const s = atlasSembrado();
  // Interrupción: el proceso de casos murió con el cerrojo de D tomado (operación de la corrida).
  let op = null;
  s.ganchos.alOperar = (tag, col, o) => {
    if (op === null && s.cerrojo(910074)) {
      op = s.cerrojo(910074).metadata.rf33.operacion;
      throw Object.assign(new Error("proceso interrumpido"), { interrupcion: true });
    }
  };
  const { c } = contexto(s, ATLAS("casos"), { nodb: true });
  // Simula la muerte del proceso: la liberación del arnés no llega a ejecutarse y el cerrojo queda.
  try {
    vm.runInContext(ARNES.replace(/liberarCliente\(lab, CLIENTES\[letra\], op\);\s*cerrojos\.liberados\+\+;/, "throw new Error('muerte');"), c);
  } catch (e) {
    /* interrupción */
  }
  s.ganchos.alOperar = null;
  assert.ok(s.cerrojo(910074), "queda el cerrojo de la corrida interrumpida");
  const otra = exito(correr(s, ATLAS("conciliar", { RF33_LAB_CORRIDA: OTRA_CORRIDA }), { nodb: true }));
  assert.equal(otra.estado, "propiedad_incierta", "con otra corrida el cerrojo no es demostrablemente propio");
  const r0 = correr(s, ATLAS("limpiar", { RF33_LAB_CORRIDA: OTRA_CORRIDA }), { nodb: true });
  assert.ok(r0.fallo);
  assert.ok(s.cerrojo(910074), "otra corrida no lo libera");
  const conc = exito(correr(s, ATLAS("conciliar"), { nodb: true }));
  assert.equal(conc.cerrojos.propios, 1);
  const o = exito(correr(s, ATLAS("limpiar"), { nodb: true }));
  assert.equal(o.cerrojos_liberados, 1);
  assert.equal(o.estado, "limpio");
  assert.equal(s.cerrojos(), 0);
});

test("M-01 · documentos propios y un cerrojo ajeno simultáneos: limpiar se detiene sin intentar ninguna escritura", () => {
  const s = atlasSembrado();
  exito(correr(s, ATLAS("casos"), { nodb: true }));
  cerrojo(s, 12345, "22222222-3333-4444-8555-666666666666");
  const huella = s.huella();
  const propios = [...s.datos.session.keys()].filter((k) => k.startsWith("lab-")).length;
  const intentos = contarIntentos(s);
  const r = correr(s, ATLAS("limpiar"), { nodb: true });
  assert.ok(r.fallo, "termina con error para revisión");
  assert.equal(r.salida.estado, "detenido");
  assert.equal(r.salida.conciliacion.estado, "cerrojos_ajenos");
  assert.equal(r.salida.retirados, null);
  assert.equal(intentos.n, 0, "cero intentos de escritura");
  assert.equal(s.huella(), huella, "huellas idénticas de todos los grupos, también los propios");
  assert.equal([...s.datos.session.keys()].filter((k) => k.startsWith("lab-")).length, propios);
  assert.ok(s.cerrojo(12345), "el cerrojo ajeno sigue");
  // Cuando dirección resuelve el cerrojo ajeno, la misma corrida limpia y la limpieza es repetible.
  s.ganchos.alOperar = null;
  s.datos.session_event.delete("rf33-cerrojo-12345");
  assert.equal(exito(correr(s, ATLAS("limpiar"), { nodb: true })).estado, "limpio");
  assert.equal(exito(correr(s, ATLAS("limpiar"), { nodb: true })).estado, "limpio");
});

test("M-01 · con un cerrojo propio de la corrida y otro ajeno, tampoco se libera el propio", () => {
  const s = atlasSembrado();
  cerrojo(s, 910074, operacionDe(CORRIDA, "d"));
  cerrojo(s, 12345, "22222222-3333-4444-8555-666666666666");
  const c = exito(correr(s, ATLAS("conciliar"), { nodb: true }));
  assert.equal(c.estado, "cerrojos_ajenos");
  assert.deepEqual(c.cerrojos, { propios: 1, inciertos: 0, ajenos: 1 });
  const huella = s.huella();
  const intentos = contarIntentos(s);
  const r = correr(s, ATLAS("limpiar"), { nodb: true });
  assert.ok(r.fallo);
  assert.equal(r.salida.estado, "detenido");
  assert.equal(intentos.n, 0);
  assert.equal(s.huella(), huella);
  assert.ok(s.cerrojo(910074), "el cerrojo propio no se libera mientras haya uno ajeno");
});

test("M-01 · la guía y el arnés coinciden: limpiar se detiene sin tocar nada ante propiedad incierta o cerrojos ajenos", () => {
  const guia = readFileSync(RUTA_GUIA, "utf8");
  assert.match(guia, /`limpiar` se detiene sin tocar nada ante `propiedad_incierta` o `cerrojos_ajenos`/);
  assert.match(ARNES, /previa\.estado === "propiedad_incierta" \|\| previa\.estado === "cerrojos_ajenos"/);
});

test("M-02 · el inventario no atribuye a una corrida los documentos de otra: sin procedencia no se retira nada", () => {
  const s = atlasSembrado();
  const huella = s.huella();
  const c = exito(correr(s, ATLAS("conciliar", { RF33_LAB_CORRIDA: OTRA_CORRIDA }), { nodb: true }));
  assert.equal(c.estado, "propiedad_incierta");
  assert.ok(c.otra_corrida.session > 0 && c.otra_corrida.session_event > 0 && c.otra_corrida.customer_memory > 0);
  assert.deepEqual(c.conocidos, { session: 0, session_event: 0, customer_memory: 0 });
  for (const paso of ["limpiar", "sembrar", "casos"]) {
    const intentos = contarIntentos(s);
    const r = correr(s, ATLAS(paso, { RF33_LAB_CORRIDA: OTRA_CORRIDA }), { nodb: true });
    assert.ok(r.fallo, paso + " con otra corrida se detiene");
    assert.equal(r.salida.estado, "detenido", paso);
    assert.equal(intentos.n, 0, paso + " sin escrituras");
    assert.equal(s.huella(), huella, paso + " sin cambios");
  }
  s.ganchos.alOperar = null;
  const o = exito(correr(s, ATLAS("limpiar"), { nodb: true }));
  assert.equal(o.estado, "limpio", "la corrida que sembró sí retira lo suyo");
});

test("M-02 · un identificador del inventario con la procedencia de otra corrida detiene la limpieza", () => {
  for (const [col, id, cambio] of [
    ["customer_memory", "lab-b-m1", { $set: { "metadata.approved_by": "laboratorio.rf33:rf33lab-0123456789abcdef" } }],
    ["session", "lab-c-s0", { $set: { "metadata.principal_name": "otro.operador" } }],
    ["session_event", "lab-d-s0-e1", { $set: { payload: {} } }],
  ]) {
    const s = atlasSembrado();
    s.modificar(col, id, cambio);
    const huella = s.huella();
    const intentos = contarIntentos(s);
    const r = correr(s, ATLAS("limpiar"), { nodb: true });
    assert.ok(r.fallo, col);
    assert.equal(r.salida.conciliacion.estado, "propiedad_incierta", col);
    assert.equal(r.salida.conciliacion.otra_corrida[col], 1, col);
    assert.equal(intentos.n, 0, col);
    assert.equal(s.huella(), huella, col);
  }
});

test("M-02 · carrera tras la conciliación: un documento que otro escritor toma antes del borrado no se retira", () => {
  const s = atlasSembrado();
  let tomado = false;
  s.ganchos.alOperar = (tag, col, op) => {
    if (!tomado && op === "deleteMany") {
      tomado = true;
      s.modificar("customer_memory", "lab-b-m1", { $set: { "metadata.approved_by": "otro.escritor" } });
    }
  };
  const r = correr(s, ATLAS("limpiar"), { nodb: true });
  assert.ok(tomado);
  assert.ok(r.fallo, "la base no queda limpia");
  assert.equal(r.salida.conciliacion.estado, "propiedad_incierta");
  assert.ok(s.datos.customer_memory.has("lab-b-m1"), "el borrado filtra por la marca de la corrida");
});

test("M-02 · casos exige la procedencia de la corrida en cada colección de C a G", () => {
  for (const [col, ids, cambio] of [
    ["session", ["lab-c-s0"], { $set: { "metadata.principal_name": "otro.operador" } }],
    ["session_event", ["lab-c-s0-e0", "lab-c-s0-e1", "lab-c-s0-e2"], { $set: { payload: { rf33_lab: "rf33lab-0123456789abcdef" } } }],
    ["customer_memory", ["lab-c-m0", "lab-c-m1"], { $set: { "metadata.approved_by": "otro.operador" } }],
  ]) {
    const s = atlasSembrado();
    for (const id of ids) s.modificar(col, id, cambio);
    const huella = s.huella();
    const intentos = contarIntentos(s);
    const r = correr(s, ATLAS("casos"), { nodb: true });
    assert.ok(r.fallo, col);
    assert.equal(r.salida.fase, "precondicion", col);
    assert.ok(r.salida.motivos.some((m) => m.startsWith("c: ") && m.includes("de esta corrida")), col + ": " + JSON.stringify(r.salida.motivos));
    assert.equal(intentos.n, 0, col);
    assert.equal(s.huella(), huella, col);
  }
});

test("M-02 · la evidencia avisa de documentos de otra procedencia en los grupos sintéticos", () => {
  const s = atlasSembrado();
  s.modificar("session", "lab-b-s0", { $set: { "metadata.principal_name": "otro.operador" } });
  const o = exito(evidencia(s, "antes"));
  assert.equal(o.estado, "pendiente");
  assert.ok(o.motivos.includes("el grupo b tiene documentos de otra procedencia"), JSON.stringify(o.motivos));
});

test("M · un documento ajeno en la clave de un cliente sintético es propiedad incierta", () => {
  const s = atlasSembrado();
  s.insertar("session_event", { _id: "rf33-cerrojo-910073", session_id: "otra", seq: 1n, timestamp: new Date(), event_type: "MESSAGE", payload: {}, metadata: {}, expires_at: new Date(Date.now() + 1e9) });
  const r = correr(s, ATLAS("limpiar"), { nodb: true });
  assert.ok(r.fallo);
  assert.equal(r.salida.conciliacion.cerrojos.inciertos, 1);
  assert.ok(s.datos.session_event.has("rf33-cerrojo-910073"));
});

test("M · evidencia y conciliación también funcionan en el perfil local", () => {
  const s = localSembrado();
  const o = exito(correr(s, LOCAL("evidencia", { RF33_LAB_FASE: "antes", RF33_LAB_ESPERA: "5" })));
  assert.equal(o.estado, "ok", JSON.stringify(o.motivos));
  assert.deepEqual(o.busquedas.indices.map((i) => i.indice), ["session_text_index", "session_vector_index", "memory_vector_index"]);
  const c = exito(correr(s, LOCAL("conciliar")));
  assert.equal(c.estado, "residuos");
  assert.equal(c.cerrojos.inciertos, 0);
});

// ================================================================= M-03 y M-04 · guía del recorrido en Atlas

// Ejecuta en Windows PowerShell 5.1 los bloques de la guía con dobles sin conexión:
// - el lanzador, con su mismo bloque de parámetros (un parámetro inexistente falla al enlazar), que
//   crea y actualiza un comprobante como el real: verificaciones con momento, estado y verificación;
// - docker, que registra cada llamada al arnés y devuelve salidas como las del M10 (paso 12: listado
//   sin_permiso, memoria sin_control con A=0 y B=0, sesión ok con B=2);
// - el aprovisionador, que deja la confirmación independiente del paso 12 en la carpeta privada;
// - Read-Host, que devuelve una URI sintética.
// Los modos RF33_PASO12_* eligen la respuesta del paso 12 de cada fuente.
const { spawnSync } = require("node:child_process");
const { mkdtempSync, writeFileSync, rmSync } = require("node:fs");
const { tmpdir } = require("node:os");

const RECORRIDO_PS = String.raw`
$ErrorActionPreference = 'Stop'
# La salida va a Node en UTF-8: sin esto, Windows PowerShell 5.1 usa la página de códigos de la consola.
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
$seguridad = $false
try { Import-Module Microsoft.PowerShell.Security -ErrorAction Stop; $seguridad = [bool](Get-Command ConvertTo-SecureString -ErrorAction Stop) } catch { $seguridad = $false }
if (-not $seguridad) { [pscustomobject]@{ seguridad = $false } | ConvertTo-Json -Compress; exit 0 }
$guia = [IO.File]::ReadAllText($env:RF33_GUIA, [Text.Encoding]::UTF8)
$bloques = @([regex]::Matches($guia, '(?s)` + "```" + String.raw`powershell\r?\n(.*?)` + "```" + String.raw`') | ForEach-Object { $_.Groups[1].Value })
$config = @($bloques | Where-Object { $_ -match 'function Invoke-Rf33Atlas' })
$recorrido = @($bloques | Where-Object { $_ -match '# RF-33 · recorrido en Atlas' })
$sintaxis = 0
foreach ($b in $config + $recorrido) { $t = $null; $e = $null; [void][System.Management.Automation.Language.Parser]::ParseInput($b, [ref]$t, [ref]$e); $sintaxis += @($e).Count }
$ast = [System.Management.Automation.Language.Parser]::ParseFile($env:RF33_LANZADOR, [ref]$null, [ref]$null)
$global:llamadas = New-Object System.Collections.ArrayList
$global:dockers = New-Object System.Collections.ArrayList
$global:fallarPaso8 = ($env:RF33_FALLAR_PASO8 -eq '1')
$global:utf8 = New-Object System.Text.UTF8Encoding $false
function global:New-IndiceDoble([string]$Nombre, [string]$Estado) { [ordered]@{ indice = $Nombre; listado = 'sin_permiso'; control = $(if ($Estado -eq 'ok') { 'encontrado' } else { 'no_encontrado' }); objetivo = 0; otros = 0; estado = $Estado } }
$cuerpo = $ast.ParamBlock.Extent.Text + "` + "`" + String.raw`n" + @'
$p = @{}; foreach ($k in $PSBoundParameters.Keys) { $p[$k] = if ($PSBoundParameters[$k] -is [System.Management.Automation.SwitchParameter]) { [bool]$PSBoundParameters[$k] } else { $PSBoundParameters[$k] } }
[void]$global:llamadas.Add($p)
$codigo = 0
$ahora = [DateTime]::UtcNow.ToString('o')
if ($p.ContainsKey('Confirmar')) {
    if ($global:fallarPaso8) { $codigo = 1 } else {
        $v = [ordered]@{ momento = $ahora; estado = 'verificado'; verificacion = [ordered]@{ indices = @((New-IndiceDoble 'session_text_index' 'ok'), (New-IndiceDoble 'session_autoembed_index' 'ok'), (New-IndiceDoble 'memory_autoembed_index' 'ok')); motivos = @() } }
        $recibo = [ordered]@{ version = 2; estado = 'verificado'; bloqueo = 'liberado'; verificaciones = @($v) }
        [IO.File]::WriteAllText($p.Comprobante, ($recibo | ConvertTo-Json -Depth 8), $global:utf8)
    }
} elseif ($p.SoloVerificar) {
    $recibo = [IO.File]::ReadAllText($p.Comprobante, $global:utf8) | ConvertFrom-Json
    $modo = if ($p.EsperaBusqueda -eq 10) { if ($env:RF33_PASO12_LANZADOR) { $env:RF33_PASO12_LANZADOR } else { 'indisponible' } } else { 'verificado' }
    $sesion = 'ok'; $motivos = @('memory_autoembed_index: indisponible'); $estado = 'verificacion_pendiente'; $codigo = 3; $momento = $ahora; $escribir = $true
    switch ($modo) {
        'verificado' { $estado = 'verificado'; $motivos = @(); $codigo = 0 }
        'otra_causa' { $sesion = 'indisponible'; $motivos = @('session_text_index: indisponible', 'memory_autoembed_index: indisponible') }
        'documentos' { $motivos = @('quedan documentos capturados del cliente', 'memory_autoembed_index: indisponible') }
        'sin_nueva' { $escribir = $false }
        'anterior' { $momento = '2000-01-01T00:00:00.0000000Z' }
        'retenido' { $recibo.bloqueo = 'retenido' }
        'codigo0' { $codigo = 0 }
        'estado' { $estado = 'error' }
    }
    if ($modo -eq 'doble') { $recibo.verificaciones = @(@($recibo.verificaciones) + [ordered]@{ momento = $ahora; estado = 'verificacion_pendiente'; verificacion = [ordered]@{ indices = @(); motivos = @('otra operación') } }) }
    if ($escribir) {
        $memoria = if ($estado -eq 'verificado') { 'ok' } else { 'indisponible' }
        $filas = @((New-IndiceDoble 'session_text_index' $sesion), (New-IndiceDoble 'session_autoembed_index' 'ok'), (New-IndiceDoble 'memory_autoembed_index' $memoria))
        # CC07B · filas con identidad repetida, omitida o contradictoria; el único motivo sigue siendo la memoria.
        switch ($modo) {
            'sesion_repetida_texto' { $filas = @((New-IndiceDoble 'session_text_index' 'ok'), (New-IndiceDoble 'session_text_index' 'ok'), (New-IndiceDoble 'memory_autoembed_index' $memoria)) }
            'sesion_repetida_autoembed' { $filas = @((New-IndiceDoble 'session_autoembed_index' 'ok'), (New-IndiceDoble 'session_autoembed_index' 'ok'), (New-IndiceDoble 'memory_autoembed_index' $memoria)) }
            'sesion_contradictoria' { $filas = @($filas) + (New-IndiceDoble 'session_text_index' 'indisponible') }
            'memoria_contradictoria' { $filas = @($filas) + (New-IndiceDoble 'memory_autoembed_index' 'ok') }
        }
        if ($env:RF33_PASO12_INVERTIR -eq '1') { [array]::Reverse($filas) }
        $v = [ordered]@{ momento = $momento; estado = $estado; verificacion = [ordered]@{ indices = $filas; motivos = $motivos } }
        $recibo.estado = $estado
        $lista = @(@($recibo.verificaciones) + $v)
        if ($env:RF33_PASO12_INVERTIR -eq '1') { [array]::Reverse($lista) }
        $recibo.verificaciones = $lista
        [IO.File]::WriteAllText($p.Comprobante, ($recibo | ConvertTo-Json -Depth 8), $global:utf8)
    }
}
$global:LASTEXITCODE = $codigo
'@
Set-Item -Path function:global:Invoke-LanzadorDoble -Value ([scriptblock]::Create($cuerpo))
function global:New-GrupoBDoble { [ordered]@{ s = [ordered]@{ n = 2; c = 0; x = 0; h = '843fade190b98d4e' }; e = [ordered]@{ n = 6; c = 0; x = 0; h = '3fb4691db8c13781' }; m = [ordered]@{ n = 2; c = 0; x = 0; h = '8dd7e48c5b0e5c0e' } } }
function global:Write-ConfirmacionDoble {
    $modo = if ($env:RF33_PASO12_CONFIRMACION) { $env:RF33_PASO12_CONFIRMACION } else { 'valida' }
    if ($modo -eq 'ausente') { return }
    $c = [ordered]@{ fuente = 'aprovisionador'; base = 'wellmart_prueba'; host = $env:RF33_LAB_HOST; momento = [DateTime]::UtcNow.ToString('o'); ausentes = @('memory_autoembed_index')
        indices = @([ordered]@{ nombre = 'session_text_index'; estado = 'READY'; consultable = $true }, [ordered]@{ nombre = 'session_autoembed_index'; estado = 'READY'; consultable = $true }) }
    switch ($modo) {
        'contradictoria' { $c.indices = @($c.indices) + [ordered]@{ nombre = 'memory_autoembed_index'; estado = 'READY'; consultable = $true } }
        'otro_host' { $c.host = 'otro.fghij.mongodb.net' }
        'otra_base' { $c.base = 'wellmart' }
        'sin_ausentes' { $c.ausentes = @() }
        'antigua' { $c.momento = '2000-01-01T00:00:00.0000000Z' }
        'faltan_restantes' { $c.indices = @($c.indices[0]) }
        'no_consultable' { $c.indices[1].consultable = $false }
        'otra_fuente' { $c.fuente = 'arnes' }
        # CC07B · inventarios con identidad repetida, omitida o contradictoria y recuento aparente correcto.
        'sesion_repetida_texto' { $c.indices = @($c.indices[0], $c.indices[0]) }
        'sesion_repetida_autoembed' { $c.indices = @($c.indices[1], $c.indices[1]) }
        'sesion_ready_y_ausente_texto' { $c.ausentes = @('memory_autoembed_index', 'session_text_index') }
        'sesion_ready_y_ausente_autoembed' { $c.ausentes = @('memory_autoembed_index', 'session_autoembed_index') }
        'sesion_contradictoria' { $c.indices = @($c.indices) + [ordered]@{ nombre = 'session_text_index'; estado = 'FAILED'; consultable = $false } }
        'ausente_duplicado' { $c.ausentes = @('memory_autoembed_index', 'memory_autoembed_index') }
        'indice_ajeno' { $c.indices = @($c.indices) + [ordered]@{ nombre = 'otro_indice_ajeno'; estado = 'BUILDING'; consultable = $false } }
        'ajeno_listado_y_ausente' { $c.indices = @($c.indices) + [ordered]@{ nombre = 'otro_indice_ajeno'; estado = 'READY'; consultable = $true }; $c.ausentes = @('memory_autoembed_index', 'otro_indice_ajeno') }
        'nombre_mayusculas' { $c.indices[0].nombre = 'SESSION_TEXT_INDEX' }
    }
    if ($env:RF33_PASO12_INVERTIR -eq '1') { $i = @($c.indices); [array]::Reverse($i); $c.indices = $i; $a = @($c.ausentes); [array]::Reverse($a); $c.ausentes = $a }
    [IO.File]::WriteAllText((Join-Path $env:RF33_PRIVADA 'confirmacion-paso12.json'), ($c | ConvertTo-Json -Depth 6), $global:utf8)
}
function global:docker {
    $paso = ($args | Where-Object { "$_" -like 'RF33_LAB_PASO=*' }) -replace '^RF33_LAB_PASO=', ''
    [void]$global:dockers.Add([pscustomobject]@{ paso = $paso; args = @($args | ForEach-Object { "$_" }); fase = $env:RF33_LAB_FASE; espera = $env:RF33_LAB_ESPERA; referencia = $env:RF33_LAB_REFERENCIA; corrida = $env:RF33_LAB_CORRIDA; uri = [bool]$env:RF33_LAB_URI })
    $estado = switch ($paso) { 'conciliar' { 'limpio' } 'limpiar' { 'limpio' } 'casos' { 'completado' } default { 'ok' } }
    $o = [ordered]@{ paso = $paso; estado = $estado; momento = [DateTime]::UtcNow.ToString('o') }
    if ($paso -eq 'casos') { $o.casos = @{ altas_bloqueadas = @{ perfil_verificacion = 'atlas' }; posterior = @{ perfil_verificacion = 'atlas' } } }
    if ($paso -eq 'evidencia') {
        $bMemoria = if ($env:RF33_LAB_FASE -eq 'despues' -and $env:RF33_PASO12_REF_B0 -eq '1') { 0 } else { 2 }
        $a = if ($env:RF33_LAB_FASE -eq 'antes') { 3 } else { 0 }
        $o.referencia = [ordered]@{ v = 2; perfil = 'atlas'; base = 'wellmart_prueba'; destino = ('a' * 32); corrida = ('b' * 16); integridad = ('c' * 64); fase = $env:RF33_LAB_FASE
            grupos = [ordered]@{ b = [ordered]@{ s = [ordered]@{ n = 2; h = '843fade190b98d4e' }; e = [ordered]@{ n = 6; h = '3fb4691db8c13781' }; m = [ordered]@{ n = 2; h = '8dd7e48c5b0e5c0e' } } }
            busquedas = [ordered]@{ session_text_index = [ordered]@{ a = $a; b = 2 }; session_autoembed_index = [ordered]@{ a = $a; b = 2 }; memory_autoembed_index = [ordered]@{ a = $a; b = $bMemoria } } }
        $o.colecciones = [ordered]@{ estado = 'ok'; grupos = [ordered]@{ b = (New-GrupoBDoble) } }
    }
    if ($paso -eq 'evidencia' -and $env:RF33_LAB_ESPERA -eq '10') {
        Write-ConfirmacionDoble
        $modo = if ($env:RF33_PASO12_ARNES) { $env:RF33_PASO12_ARNES } else { 'sin_control' }
        $memoria = [ordered]@{ indice = 'memory_autoembed_index'; listado = 'sin_permiso'; a = 0; b = 0; sondeos = 6; segundos = 11.4; estado = 'sin_control' }
        $autoembed = [ordered]@{ indice = 'session_autoembed_index'; listado = 'sin_permiso'; a = 0; b = 2; sondeos = 1; segundos = 0.5; estado = 'ok' }
        $o.estado = 'pendiente'
        switch ($modo) {
            'indisponible' { $memoria.a = $null; $memoria.b = $null; $memoria.estado = 'indisponible' }
            'sin_control_listo' { $memoria.listado = 'listo' }
            'sin_control_con_a' { $memoria.a = 1 }
            'otro_indice' { $autoembed.estado = 'indisponible'; $autoembed.b = 0 }
            'b_cambiado' { $o.colecciones.grupos.b.m.h = '0000000000000000' }
            'colecciones' { $o.colecciones.estado = 'pendiente' }
            'exito' { $o.estado = 'ok'; $memoria.estado = 'ok'; $memoria.b = 2 }
        }
        $texto = [ordered]@{ indice = 'session_text_index'; listado = 'sin_permiso'; a = 0; b = 2; sondeos = 1; segundos = 0.2; estado = 'ok' }
        $filas = @($texto, $autoembed, $memoria)
        # CC07B · filas con identidad repetida, omitida o contradictoria, combinables con el modo de la memoria.
        switch ($env:RF33_PASO12_ARNES_FILAS) {
            'sesion_duplicada_texto' { $filas = @($texto, $texto, $memoria) }
            'sesion_duplicada_autoembed' { $filas = @($autoembed, $autoembed, $memoria) }
            'sesion_contradictoria' { $filas = @($texto, $autoembed, $memoria, [ordered]@{ indice = 'session_text_index'; listado = 'sin_permiso'; a = $null; b = $null; sondeos = 6; segundos = 11.2; estado = 'indisponible' }) }
            'memoria_duplicada' { $filas = @($texto, $autoembed, $memoria, $memoria) }
        }
        if ($env:RF33_PASO12_INVERTIR -eq '1') { [array]::Reverse($filas) }
        $o.busquedas = [ordered]@{ estado = $(if ($o.estado -eq 'ok') { 'ok' } else { 'pendiente' }); indices = $filas }
    }
    'LAB_RF33=' + ($o | ConvertTo-Json -Compress -Depth 8)
    $global:LASTEXITCODE = 0
}
function global:Read-Host { ConvertTo-SecureString 'mongodb+srv://usuario:clave-sintetica@cluster-ensayo.abcde.mongodb.net/' -AsPlainText -Force }
$errorRecorrido = $null
try {
    . ([scriptblock]::Create(($config[0] -replace '(?m)^\$privada = .*$', '$$privada = $$env:RF33_PRIVADA')))
    . ([scriptblock]::Create(($recorrido[0] -replace '\.\\scripts\\eliminar-datos-cliente\.ps1', 'Invoke-LanzadorDoble')))
} catch { $errorRecorrido = $_.Exception.Message }
[pscustomobject]@{
    seguridad = $seguridad; config = $config.Count; recorrido = $recorrido.Count; sintaxis = $sintaxis; error = $errorRecorrido
    host = $env:RF33_LAB_HOST; identidad = $env:RF33_LAB_IDENTIDAD; variante12 = $(if (Get-Variable -Name variante12 -ErrorAction SilentlyContinue) { $variante12 } else { $null })
    uriTrasRecorrido = [bool]$env:RF33_LAB_URI; corridaTrasRecorrido = [bool]$env:RF33_LAB_CORRIDA
    referenciaTrasRecorrido = [bool]$env:RF33_LAB_REFERENCIA
    lanzador = @($global:llamadas); arnes = @($global:dockers)
} | ConvertTo-Json -Depth 6 -Compress
`;

// Rutas de módulos con las que se lanzó el último recorrido: "heredada" o "limitada" (solo los
// módulos de Windows PowerShell, si con la heredada no se carga Microsoft.PowerShell.Security).
const MODULOS_WINDOWS = join(process.env.SystemRoot || "C:\\Windows", "System32", "WindowsPowerShell", "v1.0", "Modules");
const rutaDeModulos = { usada: null };

function recorridoGuia(extra = {}) {
  const dir = mkdtempSync(join(tmpdir(), "rf33-guia-"));
  const archivo = join(dir, "recorrido.ps1");
  writeFileSync(archivo, "\ufeff" + RECORRIDO_PS, "utf8");
  const lanzar = (env) => {
    const r = spawnSync("powershell.exe", ["-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", archivo], { encoding: "utf8", env });
    assert.equal(r.status, 0, r.stderr);
    return JSON.parse(r.stdout.trim().split(/\r?\n/).pop());
  };
  try {
    const env = { ...process.env, RF33_GUIA: RUTA_GUIA, RF33_LANZADOR: join(RAIZ, "scripts", "eliminar-datos-cliente.ps1"), RF33_PRIVADA: dir, ...extra };
    let o = lanzar(env);
    rutaDeModulos.usada = "heredada";
    if (o.seguridad === false) {
      o = lanzar({ ...env, PSModulePath: MODULOS_WINDOWS });
      rutaDeModulos.usada = "limitada";
    }
    assert.equal(o.seguridad, true, "Microsoft.PowerShell.Security disponible en el proceso de pruebas");
    return o;
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

test("M-03 · la guía da el recorrido completo con @atlas, cliente A y el comprobante original; sintaxis y continuidad con dobles", () => {
  const o = recorridoGuia();
  assert.equal(o.config, 1, "un bloque de configuración");
  assert.equal(o.recorrido, 1, "un bloque de recorrido");
  assert.equal(o.sintaxis, 0, "sin errores de sintaxis");
  assert.equal(o.error, null, "el recorrido termina sin paradas con las respuestas del M10");
  const L = o.lanzador;
  for (const p of L) {
    assert.equal(p.Perfil, "atlas");
    assert.equal(p.Base, "wellmart_prueba");
    assert.equal(p.HostAtlas, o.host, "el lanzador y el arnés usan el mismo host");
    assert.equal(p.Identidad, o.identidad, "y la misma identidad de ensayo");
  }
  const borrado = L.filter((p) => p.Confirmar);
  const solo = L.filter((p) => p.SoloVerificar);
  assert.equal(borrado.length, 2, "paso 8 y su repetición");
  assert.ok(borrado.every((p) => p.ClienteId === "910071" && p.Confirmar === "910071" && p.ConfirmarDestino === "atlas:" + o.host + "/wellmart_prueba" && p.EsperaBusqueda === 120));
  assert.notEqual(borrado[0].Comprobante, borrado[1].Comprobante, "la repetición usa otro comprobante");
  assert.equal(solo.length, 2, "solo verificación y su variante con índice ausente");
  for (const p of solo) {
    assert.equal(p.ClienteId, "910071");
    assert.equal(p.Comprobante, borrado[0].Comprobante, "solo verificar usa el comprobante original");
  }
  assert.deepEqual(solo.map((p) => p.EsperaBusqueda), [120, 10], "la espera documentada del paso 12 es 10 s");
  assert.deepEqual(L.filter((p) => !p.Confirmar && !p.SoloVerificar).map((p) => p.ClienteId), ["910071", "910072"], "conteos de A y B del paso 5");
  const A = o.arnes;
  assert.deepEqual(A.map((x) => x.paso), ["conciliar", "sembrar", "evidencia", "evidencia", "casos", "evidencia", "evidencia", "evidencia", "evidencia", "limpiar", "conciliar"]);
  for (const x of A) {
    assert.ok(x.args.includes("RF33_LAB_PERFIL=atlas") && x.args.includes("RF33_LAB_BASE=wellmart_prueba") && x.args.includes("--nodb"));
    assert.ok(x.args.includes("RF33_LAB_URI") && !x.args.some((a) => /mongodb\+srv|clave-sintetica/.test(a)), "la URI va por el entorno, nunca en los argumentos");
    assert.ok(x.uri && x.corrida === A[0].corrida, "misma corrida y URI disponible en todo el recorrido");
  }
  const ev = A.filter((x) => x.paso === "evidencia");
  assert.deepEqual(ev.map((x) => x.fase), ["antes", "sin_cambios", "despues", "sin_cambios", "sin_cambios", "sin_cambios"]);
  assert.ok(!ev[0].referencia && ev.slice(1).every((x) => x.referencia), "las fases posteriores reciben la referencia");
  assert.equal(JSON.parse(ev[1].referencia).fase, "antes");
  assert.equal(JSON.parse(ev[2].referencia).fase, "antes");
  assert.ok(ev.slice(3).every((x) => JSON.parse(x.referencia).fase === "despues"));
  assert.equal(ev[5].espera, "10");
  assert.equal(o.referenciaTrasRecorrido, false, "la referencia sale del entorno tras cada llamada");
  assert.equal(o.uriTrasRecorrido, false, "la URI se retira al terminar");
  assert.equal(o.corridaTrasRecorrido, false);
});

test("M-03 · una respuesta inesperada del lanzador detiene el recorrido en ese paso", () => {
  const o = recorridoGuia({ RF33_FALLAR_PASO8: "1" });
  assert.match(String(o.error), /Paso 8/);
  assert.equal(o.lanzador.filter((p) => p.SoloVerificar).length, 0, "no se sigue tras la parada");
  assert.equal(o.uriTrasRecorrido, true, "la parada deja la URI para conciliar; la guía indica retirarla");
});

test("M-04 · paso 12 como en el M10: listado sin_permiso y sin_control corroborado por el aprovisionador; sigue pendiente", () => {
  const o = recorridoGuia();
  assert.equal(o.error, null, o.error);
  assert.equal(o.variante12, "sin_control_corroborado");
  assert.ok(o.arnes.some((x) => x.paso === "limpiar"), "el recorrido sigue hasta la limpieza");
});

test("M-04 · paso 12 con índice indisponible en el arnés: se conserva sin exigir confirmación", () => {
  const o = recorridoGuia({ RF33_PASO12_ARNES: "indisponible", RF33_PASO12_CONFIRMACION: "ausente" });
  assert.equal(o.error, null, o.error);
  assert.equal(o.variante12, "indisponible");
});

const PASO12_NEGATIVOS = [
  ["lanzador: salida 0", { RF33_PASO12_LANZADOR: "codigo0" }, /Paso 12: el lanzador salió con 0/],
  ["lanzador: salida 3 sin verificación nueva (rechazo de identidad o respuesta inválida)", { RF33_PASO12_LANZADOR: "sin_nueva" }, /Paso 12: el comprobante no registra una verificación nueva de este intento/],
  ["lanzador: salida 3 con una verificación anterior", { RF33_PASO12_LANZADOR: "anterior" }, /Paso 12: el comprobante no registra una verificación nueva de este intento/],
  ["lanzador: dos verificaciones en el mismo intento", { RF33_PASO12_LANZADOR: "doble" }, /Paso 12: el comprobante no registra una verificación nueva de este intento/],
  ["lanzador: salida 3 sin verificacion_pendiente", { RF33_PASO12_LANZADOR: "estado" }, /Paso 12: el comprobante no quedó en verificacion_pendiente/],
  ["lanzador: salida 3 por otro índice", { RF33_PASO12_LANZADOR: "otra_causa" }, /Paso 12: la salida 3 tiene otra causa/],
  ["lanzador: salida 3 por documentos restantes", { RF33_PASO12_LANZADOR: "documentos" }, /Paso 12: la salida 3 tiene otra causa/],
  ["lanzador: cerrojo retenido", { RF33_PASO12_LANZADOR: "retenido" }, /Paso 12: el cerrojo del comprobante no está liberado/],
  ["arnés: evidencia ok", { RF33_PASO12_ARNES: "exito" }, /Paso 12: la evidencia del arnés debe quedar pendiente/],
  ["arnés: colecciones pendientes", { RF33_PASO12_ARNES: "colecciones" }, /Paso 12: las colecciones no quedaron ok/],
  ["arnés: huella de B distinta", { RF33_PASO12_ARNES: "b_cambiado" }, /Paso 12: B no conserva sus datos o huellas/],
  ["arnés: otro índice no operativo", { RF33_PASO12_ARNES: "otro_indice" }, /Paso 12: los índices de sesión no siguen operativos/],
  ["arnés: sin_control con listado legible", { RF33_PASO12_ARNES: "sin_control_listo" }, /Paso 12: sin_control solo se admite con listado sin_permiso/],
  ["arnés: sin_control con A presente", { RF33_PASO12_ARNES: "sin_control_con_a" }, /Paso 12: sin_control exige A=0 y B=0 en memoria/],
  ["referencia: B no era positivo antes", { RF33_PASO12_REF_B0: "1" }, /Paso 12: B no era positivo en memoria antes de retirar el índice/],
  ["confirmación ausente", { RF33_PASO12_CONFIRMACION: "ausente" }, /Paso 12: falta la confirmación independiente del aprovisionador/],
  ["confirmación contradictoria (índice listado)", { RF33_PASO12_CONFIRMACION: "contradictoria" }, /Paso 12: la confirmación del aprovisionador no acredita la ausencia/],
  ["confirmación sin ausencia explícita", { RF33_PASO12_CONFIRMACION: "sin_ausentes" }, /Paso 12: la confirmación del aprovisionador no acredita la ausencia/],
  ["confirmación de otro host", { RF33_PASO12_CONFIRMACION: "otro_host" }, /Paso 12: la confirmación del aprovisionador es de otro destino/],
  ["confirmación de otra base", { RF33_PASO12_CONFIRMACION: "otra_base" }, /Paso 12: la confirmación del aprovisionador es de otro destino/],
  ["confirmación de otra fuente", { RF33_PASO12_CONFIRMACION: "otra_fuente" }, /Paso 12: la confirmación no procede del aprovisionador/],
  ["confirmación anterior a la evidencia posterior", { RF33_PASO12_CONFIRMACION: "antigua" }, /Paso 12: la confirmación del aprovisionador no es de este recorrido/],
  ["confirmación sin los índices restantes", { RF33_PASO12_CONFIRMACION: "faltan_restantes" }, /Paso 12: la confirmación no muestra operativos los dos índices restantes/],
  ["confirmación con un índice restante no consultable", { RF33_PASO12_CONFIRMACION: "no_consultable" }, /Paso 12: la confirmación no muestra operativos los dos índices restantes/],
];
for (const [nombre, extra, mensaje] of PASO12_NEGATIVOS) {
  test("M-04 · paso 12 se detiene: " + nombre, () => {
    const o = recorridoGuia(extra);
    assert.match(String(o.error), mensaje);
    assert.equal(o.variante12, null, "no hay variante aceptada");
    assert.ok(!o.arnes.some((x) => x.paso === "limpiar"), "no se sigue tras la parada");
  });
}

// ----------------------------------------------------------------- CC07B · identidad, unicidad y coherencia
// Cada fuente del paso 12 debe tener exactamente un registro válido por nombre obligatorio. Un recuento
// total correcto no basta: se rechazan duplicados, omisiones y contradicciones, y el orden de las filas
// (y de las verificaciones del comprobante) no altera la decisión. RF33_PASO12_INVERTIR=1 invierte todas.
const ORDENES = [["orden original", {}], ["orden invertido", { RF33_PASO12_INVERTIR: "1" }]];

const PASO12_POSITIVOS_CC07B = [
  ["sin_control corroborado", {}, "sin_control_corroborado"],
  ["memoria indisponible sin confirmación", { RF33_PASO12_ARNES: "indisponible", RF33_PASO12_CONFIRMACION: "ausente" }, "indisponible"],
  ["confirmación con un índice ajeno adicional", { RF33_PASO12_CONFIRMACION: "indice_ajeno" }, "sin_control_corroborado"],
];
for (const [nombre, extra, variante] of PASO12_POSITIVOS_CC07B) {
  for (const [orden, invertir] of ORDENES) {
    test(`CC07B · paso 12 admite ${nombre} con ${orden}`, () => {
      const o = recorridoGuia({ ...extra, ...invertir });
      assert.equal(o.error, null, o.error);
      assert.equal(o.variante12, variante);
      assert.ok(o.arnes.some((x) => x.paso === "limpiar"), "el recorrido sigue hasta la limpieza");
    });
  }
}

const UNA_VEZ_CONF = (t, a) => new RegExp(`Paso 12: la confirmación no muestra operativos los dos índices restantes, cada uno una sola vez \\(session_text_index: ${t}, session_autoembed_index: ${a}\\)`);
const UNA_VEZ_ARNES = (t, a) => new RegExp(`Paso 12: los índices de sesión no siguen operativos, cada uno una sola vez \\(session_text_index: ${t}, session_autoembed_index: ${a}\\)`);
const UNA_VEZ_LANZ = (t, a, m) => new RegExp(`Paso 12: el comprobante no identifica cada índice una sola vez \\(session_text_index: ${t}, session_autoembed_index: ${a}, memory_autoembed_index: ${m}\\)`);
const PASO12_NEGATIVOS_CC07B = [
  // 1. Inventario del aprovisionador que repite un índice de sesión y omite el otro (y su simétrico).
  ["inventario repite session_text_index y omite session_autoembed_index", { RF33_PASO12_CONFIRMACION: "sesion_repetida_texto" }, UNA_VEZ_CONF(2, 0)],
  ["inventario repite session_autoembed_index y omite session_text_index", { RF33_PASO12_CONFIRMACION: "sesion_repetida_autoembed" }, UNA_VEZ_CONF(0, 2)],
  // 2. El mismo índice de sesión figura como READY y ausente (y su simétrico).
  ["session_text_index READY y ausente a la vez", { RF33_PASO12_CONFIRMACION: "sesion_ready_y_ausente_texto" }, /Paso 12: la confirmación del aprovisionador es contradictoria: declara ausente session_text_index/],
  ["session_autoembed_index READY y ausente a la vez", { RF33_PASO12_CONFIRMACION: "sesion_ready_y_ausente_autoembed" }, /Paso 12: la confirmación del aprovisionador es contradictoria: declara ausente session_autoembed_index/],
  ["inventario con session_text_index READY y otra copia FAILED", { RF33_PASO12_CONFIRMACION: "sesion_contradictoria" }, UNA_VEZ_CONF(2, 1)],
  ["inventario con memory_autoembed_index dos veces en ausentes", { RF33_PASO12_CONFIRMACION: "ausente_duplicado" }, /Paso 12: la confirmación del aprovisionador no acredita la ausencia de memory_autoembed_index una sola vez \(2 registros\)/],
  ["inventario con un índice ajeno listado y ausente a la vez", { RF33_PASO12_CONFIRMACION: "ajeno_listado_y_ausente" }, /Paso 12: la confirmación del aprovisionador es contradictoria: otro_indice_ajeno figura listado y ausente/],
  ["inventario con SESSION_TEXT_INDEX en lugar del nombre exacto", { RF33_PASO12_CONFIRMACION: "nombre_mayusculas" }, UNA_VEZ_CONF(0, 1)],
  // 3. Arnés con dos copias de un índice de sesión que omite el otro (y su simétrico), en las dos variantes.
  ["arnés con dos copias de session_text_index sin session_autoembed_index", { RF33_PASO12_ARNES_FILAS: "sesion_duplicada_texto" }, UNA_VEZ_ARNES(2, 0)],
  ["arnés con dos copias de session_autoembed_index sin session_text_index", { RF33_PASO12_ARNES_FILAS: "sesion_duplicada_autoembed" }, UNA_VEZ_ARNES(0, 2)],
  ["arnés indisponible con dos copias de session_text_index", { RF33_PASO12_ARNES: "indisponible", RF33_PASO12_CONFIRMACION: "ausente", RF33_PASO12_ARNES_FILAS: "sesion_duplicada_texto" }, UNA_VEZ_ARNES(2, 0)],
  ["arnés con session_text_index ok y otra copia indisponible", { RF33_PASO12_ARNES_FILAS: "sesion_contradictoria" }, UNA_VEZ_ARNES(2, 1)],
  ["arnés con dos registros de memory_autoembed_index", { RF33_PASO12_ARNES_FILAS: "memoria_duplicada" }, /Paso 12: la evidencia del arnés no tiene exactamente un registro del índice de memoria \(2\)/],
  // La misma anomalía en el comprobante del lanzador.
  ["comprobante repite session_text_index y omite session_autoembed_index", { RF33_PASO12_LANZADOR: "sesion_repetida_texto" }, UNA_VEZ_LANZ(2, 0, 1)],
  ["comprobante repite session_autoembed_index y omite session_text_index", { RF33_PASO12_LANZADOR: "sesion_repetida_autoembed" }, UNA_VEZ_LANZ(0, 2, 1)],
  ["comprobante con session_text_index ok y otra copia indisponible", { RF33_PASO12_LANZADOR: "sesion_contradictoria" }, UNA_VEZ_LANZ(2, 1, 1)],
  ["comprobante con memory_autoembed_index indisponible y otra copia ok", { RF33_PASO12_LANZADOR: "memoria_contradictoria" }, UNA_VEZ_LANZ(1, 1, 2)],
];
for (const [nombre, extra, mensaje] of PASO12_NEGATIVOS_CC07B) {
  for (const [orden, invertir] of ORDENES) {
    test(`CC07B · paso 12 se detiene (${orden}): ${nombre}`, () => {
      const o = recorridoGuia({ ...extra, ...invertir });
      assert.match(String(o.error), mensaje);
      assert.equal(o.variante12, null, "no hay variante aceptada");
      assert.ok(!o.arnes.some((x) => x.paso === "limpiar"), "no se sigue tras la parada");
    });
  }
}

test("M-04 · el proceso de pruebas de PowerShell carga Microsoft.PowerShell.Security", () => {
  recorridoGuia();
  assert.ok(["heredada", "limitada"].includes(rutaDeModulos.usada));
  console.log("PSModulePath del recorrido: " + rutaDeModulos.usada);
});
