// node --test data-models/mongodb-model/tests/rf33.test.cjs
// RF-33 con dobles: ejecuta 05-consultas-memoria.js y 10-eliminar-datos-cliente.js contra un
// MongoDB en memoria con transacciones por instantánea, claves duplicadas, conflictos de escritura,
// índices de búsqueda simulados y registro de escrituras. Sin red ni servidor.
// Las pruebas «R1 · P07-x» reproducen los hallazgos de la revisión R1 y fallan con la versión D0.
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const { readFileSync, readdirSync, statSync } = require("node:fs");
const { join } = require("node:path");
const { test } = require("node:test");
const vm = require("node:vm");

const MODELO = join(__dirname, "..");
const RAIZ = join(MODELO, "..", "..");
const BIBLIOTECA = readFileSync(join(MODELO, "05-consultas-memoria.js"), "utf8");
const EJECUTOR = readFileSync(join(MODELO, "10-eliminar-datos-cliente.js"), "utf8");
const HOST = "cluster-ensayo.abcde.mongodb.net";
const URI = `mongodb+srv://wellmart_rf33_ensayo:secreto-de-prueba@${HOST}/?retryWrites=true&w=majority`;
const DIA = 24 * 60 * 60 * 1000;
const OP = "0f1e2d3c-4b5a-4968-8778-a6b5c4d3e2f1";
const OTRA_OP = "11111111-2222-4333-8444-555555555555";
const COLECCIONES = ["session", "session_event", "customer_memory"];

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

function error(codeName, code, etiquetas) {
  const e = new Error(codeName + " con datos de prueba: 7 Devolución");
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

function servidor(opciones = {}) {
  const o = { perfil: "local", ...opciones };
  const datos = { session: new Map(), session_event: new Map(), customer_memory: new Map() };
  const versiones = new Map();
  const escrituras = [];
  const eventos = { transacciones: 0, abortadas: 0, confirmadas: 0 };
  const fallos = { commit: [], borrado: [] };
  const ganchos = { alCapturar: null, alBorrar: null, antesDeConfirmar: null };
  const estado = { usuario: null };
  const indices = {};
  const nombresIndices =
    o.perfil === "atlas"
      ? { session: ["session_text_index", "session_autoembed_index"], customer_memory: ["memory_autoembed_index"] }
      : { session: ["session_text_index", "session_vector_index"], customer_memory: ["memory_vector_index"] };
  for (const [col, nombres] of Object.entries(nombresIndices)) {
    for (const nombre of nombres) indices[nombre] = { coleccion: col, existe: true, consultable: true, status: "READY", retraso: 0, roto: false, sinPermiso: false, ...(o.indices || {})[nombre] };
  }
  const vk = (col, id) => col + "/" + String(id);
  const version = (col, id) => versiones.get(vk(col, id)) || 0;
  const tocar = (col, id) => versiones.set(vk(col, id), version(col, id) + 1);

  function buscarIndice(col, etapa) {
    const def = etapa.$search || etapa.$vectorSearch;
    const indice = indices[def.index];
    if (!indice || !indice.existe || indice.coleccion !== col) return [];
    if (indice.error) throw error(indice.error, 1);
    if (indice.retraso > 0) {
      indice.retraso--;
      return [];
    }
    if (indice.roto) return [];
    if (etapa.$search) {
      const f = def.compound.filter;
      const m = def.compound.must[0];
      const ruta = m.text ? m.text.path : m.exists.path;
      const texto = m.text ? m.text.query : null;
      return [...datos[col].values()].filter(
        (d) => igual(valor(d, "metadata.customer_id"), f[0].equals.value) && comparable(valor(d, f[1].range.path)) > comparable(f[1].range.gt) && valor(d, ruta) !== undefined && (texto === null || valor(d, ruta) === texto)
      );
    }
    return [...datos[col].values()].filter((d) => cumple(d, def.filter) && valor(d, def.path) !== undefined);
  }

  function coleccion(col, vista) {
    const fuente = () => (vista ? vista.datos[col] : datos[col]);
    const comprobar = (id) => {
      if (vista && version(col, id) !== (vista.versiones.get(vk(col, id)) || 0)) throw conflicto();
    };
    const registrar = (id, op) => {
      if (vista) vista.tocados.add(col + "\u0000" + String(id));
      else {
        escrituras.push(op + ":" + col);
        tocar(col, id);
      }
    };
    const insertOne = (doc) => {
      if (fuente().has(String(doc._id))) throw duplicada();
      comprobar(doc._id);
      fuente().set(String(doc._id), structuredClone(doc));
      registrar(doc._id, "insertOne");
      return { insertedId: doc._id };
    };
    const actualizar = (filtro, cambio, varios) => {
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
      find: (filtro) => cursor([...fuente().values()].filter((d) => cumple(d, filtro))),
      findOne: (filtro) => {
        const d = [...fuente().values()].find((x) => cumple(x, filtro));
        return d ? structuredClone(d) : null;
      },
      countDocuments: (filtro) => [...fuente().values()].filter((d) => cumple(d, filtro)).length,
      insertOne,
      insertMany: (docs) => docs.forEach(insertOne),
      updateOne: (filtro, cambio) => actualizar(filtro, cambio, false),
      updateMany: (filtro, cambio) => actualizar(filtro, cambio, true),
      findOneAndUpdate(filtro, cambio, opts) {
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
        const d = [...fuente().values()].find((x) => cumple(x, filtro));
        if (!d) return { deletedCount: 0 };
        comprobar(d._id);
        fuente().delete(String(d._id));
        registrar(d._id, "deleteOne");
        return { deletedCount: 1 };
      },
      deleteMany(filtro) {
        const fallo = fallos.borrado.find((f) => f.coleccion === col);
        if (vista && fallo) {
          fallos.borrado.splice(fallos.borrado.indexOf(fallo), 1);
          throw fallo.error;
        }
        if (vista && ganchos.alBorrar) ganchos.alBorrar(col);
        const ids = [...fuente().values()].filter((d) => cumple(d, filtro)).map((d) => d._id);
        ids.forEach(comprobar);
        ids.forEach((id) => {
          fuente().delete(String(id));
          registrar(id, "deleteMany");
        });
        return { deletedCount: ids.length };
      },
      aggregate(pipeline) {
        const primera = pipeline[0];
        if (primera.$search || primera.$vectorSearch) {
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
        const i = indices[nombre];
        if (i && i.sinPermiso) throw error("Unauthorized", 13);
        if (!i || !i.existe || i.coleccion !== col) return [];
        return [{ name: nombre, queryable: i.consultable, status: i.status }];
      },
    };
  }

  function baseDe(nombre, vista) {
    const b = {
      getName: () => nombre,
      getCollection: (col) => coleccion(col, vista),
      getMongo: () => mongo,
      getSiblingDB: (n) => baseDe(n, vista),
      hello: () => (o.hello ? o.hello : { setName: o.perfil === "atlas" ? "atlas-shard-0" : "rs0", hosts: o.perfil === "atlas" ? ["ac-1.abcde.mongodb.net:27017", "ac-2.abcde.mongodb.net:27017"] : ["mongod:27017"] }),
      runCommand(comando) {
        if (comando.connectionStatus) {
          const usuario = estado.usuario || (o.usuario === null ? null : o.usuario || "root");
          const info = { authenticatedUsers: usuario ? [{ user: usuario, db: "admin" }] : [] };
          if (!o.sinPrivilegios) info.authenticatedUserPrivileges = o.privilegios || privilegiosJustos(nombre);
          return { authInfo: info };
        }
        if (comando.listCollections) return { cursor: { firstBatch: (o.colecciones || COLECCIONES).map((n) => ({ name: n })) } };
        escrituras.push("runCommand:" + Object.keys(comando)[0]);
        return { ok: 1 };
      },
    };
    for (const col of COLECCIONES) Object.defineProperty(b, col, { get: () => coleccion(col, vista) });
    return b;
  }

  const mongo = {
    startSession() {
      let vista = null;
      const sesion = {
        startTransaction(opts) {
          if (opts) assert.equal(JSON.stringify(opts), JSON.stringify({ readConcern: { level: "snapshot" }, writeConcern: { w: "majority" } }));
          eventos.transacciones++;
          vista = { datos: {}, versiones: new Map(versiones), tocados: new Set() };
          for (const col of COLECCIONES) vista.datos[col] = new Map([...datos[col]].map(([k, v]) => [k, structuredClone(v)]));
          if (ganchos.alCapturar) ganchos.alCapturar(eventos.transacciones);
        },
        getDatabase: (nombre) => baseDe(nombre, vista),
        commitTransaction() {
          const fallo = fallos.commit.shift();
          if (fallo) {
            if (fallo.aplicarAntes) aplicarVista();
            throw Object.assign(new Error("fallo de confirmación de prueba"), { errorLabels: fallo.etiquetas });
          }
          aplicarVista();
        },
        abortTransaction() {
          eventos.abortadas++;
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
          escrituras.push("commit:" + col);
          tocar(col, id);
        }
        eventos.confirmadas++;
        vista = null;
      }
      return sesion;
    },
  };

  function privilegiosJustos(base) {
    return COLECCIONES.map((c) => ({ resource: { db: base, collection: c }, actions: ["find", "insert", "update", "remove", "listSearchIndexes"] }));
  }

  return {
    datos, escrituras, eventos, fallos, ganchos, indices, mongo, estado,
    db: baseDe("test", null),
    insertar(col, doc) {
      datos[col].set(String(doc._id), structuredClone(doc));
      tocar(col, doc._id);
    },
    modificar(col, id, cambio) {
      if (cambio) aplicar(datos[col].get(String(id)), cambio);
      tocar(col, id);
    },
    huella() {
      return JSON.stringify(COLECCIONES.map((c) => [...datos[c].entries()].sort().map(([k, v]) => k + JSON.stringify(v, (_, x) => (typeof x === "bigint" ? "L" + x : x)))));
    },
    cerrojo: (cliente) => datos.session_event.get("rf33-cerrojo-" + cliente) || null,
  };
}

// Dos clientes sintéticos: A (7) y B (8), más una conversación anónima y un evento huérfano.
function sembrar(s, ahora = new Date()) {
  const futuro = new Date(ahora.getTime() + 30 * DIA);
  const pasado = new Date(ahora.getTime() - DIA);
  const vector = (x) => Array.from({ length: 4 }, (_, i) => (i === x ? 1 : 0));
  // Historial coherente con la aplicación: cada evento tiene su seq correlativo y last_seq cuenta
  // los reservados por la conversación (R2, P07-A usa esa evidencia de pertenencia).
  const eventosPorSesion = { sa1: 2, sa2: 1, "sa-caducada": 1, sb1: 1, sb2: 1, "s-anonima": 1 };
  const sesion = (id, cliente, titulo, vence, conVector) => {
    const n = BigInt(eventosPorSesion[id] || 0);
    const d = { _id: id, created_at: ahora, expires_at: vence, event_version: n, last_seq: n, metadata: { principal_name: "op" } };
    if (cliente !== null) d.metadata.customer_id = BigInt(cliente);
    if (titulo) d.metadata.title = titulo;
    if (conVector) d.title_embedding = vector(cliente % 4);
    return d;
  };
  const memoria = (id, cliente, contenido, vence) => ({
    _id: id, content: contenido, memory_embedding: vector(cliente % 4),
    metadata: { customer_id: BigInt(cliente), kind: "summary", session_id: "x", approved_by: "op", approved_at: ahora, last_used_at: ahora, expires_at: vence },
  });
  const ordenes = {};
  const evento = (id, sesionId, vence) => {
    ordenes[sesionId] = (ordenes[sesionId] || 0n) + 1n;
    return { _id: id, session_id: sesionId, seq: ordenes[sesionId], timestamp: ahora, event_type: "MESSAGE", payload: {}, metadata: {}, expires_at: vence };
  };
  for (const [id, cliente, titulo, vence] of [
    ["sa1", 7, "Devolución de un pedido", futuro],
    ["sa2", 7, "Cambio de domicilio", futuro],
    ["sa-caducada", 7, "Factura vieja", pasado],
    ["sb1", 8, "Garantía de una licuadora", futuro],
    ["sb2", 8, "Seguimiento de envío", futuro],
  ]) s.insertar("session", sesion(id, cliente, titulo, vence, true));
  s.insertar("session", sesion("s-anonima", null, "Consulta general", futuro, false));
  for (const [id, sid, vence] of [["ea1", "sa1", futuro], ["ea2", "sa1", futuro], ["ea3", "sa2", futuro], ["ea4", "sa-caducada", pasado], ["eb1", "sb1", futuro], ["eb2", "sb2", futuro], ["en1", "s-anonima", futuro], ["e-huerfano", "s-borrada", futuro]]) {
    s.insertar("session_event", evento(id, sid, vence));
  }
  for (const [id, cliente, contenido, vence] of [["ma1", 7, "Prefiere envíos a domicilio", futuro], ["ma-caducada", 7, "Dato vencido", pasado], ["mb1", 8, "Cliente frecuente", futuro]]) {
    s.insertar("customer_memory", memoria(id, cliente, contenido, vence));
  }
  return s;
}

// Contexto de mongosh para vm. El reloj avanza con cada espera.
function contexto(s, env, extra = {}) {
  let ahoraMs = 0;
  const impresos = [];
  const archivos = { "/rf33/referencias.json": JSON.stringify(extra.referencias || { sesiones: [], memorias: [] }) };
  const c = {
    process: { env: { ...env } },
    db: s.db,
    Mongo: function (uri) {
      c.uriRecibida = uri;
      if (extra.fallaConexion) throw Object.assign(new Error("conexión rechazada con " + uri), { codeName: "HostUnreachable" });
      const m = /^mongodb(?:\+srv)?:\/\/([^:@/]+):([^@/]+)@/.exec(uri);
      s.estado.usuario = m ? decodeURIComponent(m[1]) : null;
      return { getDB: (n) => s.db.getSiblingDB(n) };
    },
    NumberLong: (t) => BigInt(String(t)),
    print: (x) => impresos.push(String(x)),
    sleep: (ms) => {
      ahoraMs += ms;
    },
    Date: class extends Date {},
    require: (m) => {
      if (m === "crypto") return crypto;
      assert.equal(m, "fs");
      return { readFileSync: (ruta) => archivos[ruta] };
    },
    load: (ruta) => {
      assert.match(ruta, /05-consultas-memoria\.js$/);
      vm.runInContext(BIBLIOTECA, c, { filename: ruta });
    },
    __dirname: "/rf33",
  };
  c.Date.now = () => Date.now() + ahoraMs;
  vm.createContext(c);
  return { c, impresos };
}

function ejecutar(s, env, extra) {
  const { c, impresos } = contexto(s, env, extra);
  s.estado.usuario = null;
  vm.runInContext(EJECUTOR, c, { filename: "10-eliminar-datos-cliente.js" });
  assert.equal(impresos.length, 1, "una sola línea de resultado");
  assert.match(impresos[0], /^RESULTADO_RF33=\{/);
  return { resultado: JSON.parse(impresos[0].slice("RESULTADO_RF33=".length)), linea: impresos[0], c };
}

function biblioteca(s) {
  const { c } = contexto(s, {});
  vm.runInContext(BIBLIOTECA, c, { filename: "05-consultas-memoria.js" });
  return c;
}

const LOCAL = (extra = {}) => ({ WELLMART_CLIENTE_ID: "7", WELLMART_RF33_ESPERA: "10", ...extra });
const IDENT = (extra = {}) => LOCAL({ WELLMART_RF33_IDENTIDAD: "rf33_justo", WELLMART_RF33_CLAVE: "clave-de-prueba", WELLMART_RF33_OPERACION: OP, ...extra });
const ATLAS = (extra = {}) =>
  LOCAL({
    WELLMART_RF33_PERFIL: "atlas", WELLMART_RF33_HOST: HOST, WELLMART_RF33_URI: URI, WELLMART_RF33_IDENTIDAD: "wellmart_rf33_ensayo",
    WELLMART_RF33_BASE: "wellmart_prueba", WELLMART_RF33_OPERACION: OP, ...extra,
  });
const REFS = { WELLMART_RF33_REFERENCIAS: "/rf33/referencias.json" };
const ELIMINAR = { WELLMART_RF33_MODO: "eliminacion", WELLMART_CONFIRMAR: "1", ...REFS };
const DE_A = { sesiones: ["sa-caducada", "sa1", "sa2"], memorias: ["ma-caducada", "ma1"] };

// Flujo del operador: bloqueo, captura, eliminación y liberación.
function flujo(s, base = IDENT, opciones = {}) {
  const r = {};
  r.bloqueo = ejecutar(s, base({ WELLMART_RF33_MODO: "bloqueo" })).resultado;
  r.captura = ejecutar(s, base({ WELLMART_RF33_MODO: "captura" })).resultado;
  r.refs = { sesiones: r.captura.sesiones || [], memorias: r.captura.memorias_ids || [] };
  if (opciones.antesDeEliminar) opciones.antesDeEliminar(r.refs);
  r.eliminacion = ejecutar(s, base(ELIMINAR), { referencias: opciones.refs || r.refs }).resultado;
  if (opciones.liberar !== false) r.liberacion = ejecutar(s, base({ WELLMART_RF33_MODO: "liberacion" })).resultado;
  return r;
}

function sinFiltraciones(linea) {
  for (const prohibido of ["secreto-de-prueba", "clave-de-prueba", "Devolución", "Garantía", "Prefiere", "Cliente frecuente", "\"sa1\"", "\"sb1\"", "\"ma1\"", "\"mb1\"", "wellmart_rf33_ensayo:"]) {
    assert.ok(!linea.includes(prohibido), "la salida contiene " + prohibido);
  }
}

const huellaDe = (s, ids) => JSON.stringify(COLECCIONES.map((c) => [...s.datos[c].entries()].filter(([k, v]) => ids(c, k, v)).sort()), (_, x) => (typeof x === "bigint" ? "L" + x : x));
const deB = (c, k, v) => (c === "session_event" ? ["sb1", "sb2"].includes(v.session_id) : String(v.metadata && v.metadata.customer_id) === "8");

// ---------------------------------------------------------------- P07.1 selección y barreras

test("P07.1 · por omisión cuenta en local, incluye caducados, informa el cerrojo y no escribe", () => {
  const s = sembrar(servidor());
  const antes = s.huella();
  const { resultado, linea } = ejecutar(s, { WELLMART_CLIENTE_ID: "7" });
  assert.equal(resultado.estado, "conteo");
  assert.equal(resultado.destino, "local/wellmart");
  assert.match(resultado.huella_destino, /^[0-9a-f]{32}$/);
  assert.deepEqual([resultado.memorias, resultado.conversaciones, resultado.eventos], [2, 3, 4]);
  assert.deepEqual(resultado.caducados, { memorias: 1, conversaciones: 1, eventos: 1 });
  assert.equal(resultado.bloqueo, null);
  assert.deepEqual(s.escrituras, []);
  assert.equal(s.huella(), antes);
  sinFiltraciones(linea);
});

test("P07.1 · valores inválidos se rechazan antes de conectar y sin escrituras", () => {
  const casos = [
    [{ WELLMART_CLIENTE_ID: "0" }, /Cliente inválido/],
    [{ WELLMART_CLIENTE_ID: "7 " }, /Cliente inválido/],
    [{ WELLMART_CLIENTE_ID: "9223372036854775808" }, /Cliente inválido/],
    [LOCAL({ WELLMART_RF33_MODO: "borrar" }), /Modo desconocido/],
    [LOCAL({ WELLMART_CONFIRMAR: "si" }), /solo admite 0 o 1/],
    [LOCAL({ WELLMART_RF33_MODO: "conteo", WELLMART_CONFIRMAR: "1" }), /Confirmación incoherente/],
    [IDENT({ WELLMART_RF33_MODO: "eliminacion", ...REFS }), /Confirmación incompleta/],
    [IDENT({ WELLMART_RF33_MODO: "eliminacion", WELLMART_CONFIRMAR: "1" }), /Faltan las referencias/],
    [LOCAL({ WELLMART_RF33_MODO: "verificacion" }), /Faltan las referencias/],
    [IDENT({ WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_OPERACION: "" }), /exige la operación/],
    [IDENT({ WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_OPERACION: "ABC" }), /UUID/],
    [LOCAL({ WELLMART_RF33_PERFIL: "produccion" }), /Perfil desconocido/],
    [LOCAL({ WELLMART_RF33_BASE: "admin" }), /Base no admitida/],
    [LOCAL({ WELLMART_RF33_ESPERA: "601" }), /espera/],
    [LOCAL({ WELLMART_RF33_HOST: HOST }), /perfil local no admite un host/],
    [LOCAL({ WELLMART_RF33_URI: URI }), /perfil local no admite una URI/],
    [ATLAS({ WELLMART_RF33_HOST: "cluster.example.com" }), /DNS SRV/],
  ];
  for (const [env, motivo] of casos) {
    const s = sembrar(servidor());
    const antes = s.huella();
    const { resultado, linea, c } = ejecutar(s, env);
    assert.equal(resultado.estado, "rechazado", JSON.stringify(env));
    assert.match(resultado.motivo, motivo);
    assert.deepEqual(s.escrituras, []);
    assert.equal(s.huella(), antes);
    assert.equal(c.uriRecibida, undefined, "no debe conectar");
    sinFiltraciones(linea);
  }
});

test("P07.1 · destinos ambiguos de Atlas se rechazan sin conectar", () => {
  const otras = [
    `mongodb+srv://u:secreto-de-prueba@otro.abcde.mongodb.net/`,
    `mongodb+srv://u:secreto-de-prueba@${HOST}/wellmart`,
    `mongodb://u:secreto-de-prueba@${HOST}:27017/`,
    `mongodb+srv://u:secreto-de-prueba@${HOST}/?directConnection=true`,
    `mongodb+srv://u:secreto-de-prueba@${HOST}/?tlsAllowInvalidCertificates=true`,
    `mongodb+srv://u:secreto-de-prueba@${HOST}/?tls=false`,
    ` mongodb+srv://u:secreto-de-prueba@${HOST}/`,
    `mongodb+srv://u:secreto-de-prueba@${HOST}.evil.com/`,
  ];
  for (const uri of otras) {
    const s = sembrar(servidor({ perfil: "atlas" }));
    const { resultado, linea, c } = ejecutar(s, ATLAS({ WELLMART_RF33_URI: uri }));
    assert.equal(resultado.estado, "rechazado", uri);
    assert.equal(c.uriRecibida, undefined, "no debe conectar con " + uri);
    assert.equal(c.process.env.WELLMART_RF33_URI, undefined, "la URI sale del entorno");
    sinFiltraciones(linea);
  }
});

test("P07.1 · Atlas exige nodos de Atlas, identidad exacta y el cerrojo propio", () => {
  const casos = [
    [{ hello: { setName: "rs0", hosts: ["mongod:27017"] } }, /nodos no son de Atlas/, "rechazado"],
    [{ hello: { hosts: ["ac-1.abcde.mongodb.net:27017"] } }, /replica set/, "rechazado"],
    [{ colecciones: ["session", "customer_memory"] }, /falta session_event/, "rechazado"],
  ];
  for (const [opciones, motivo, estado] of casos) {
    const s = sembrar(servidor({ perfil: "atlas", ...opciones }));
    const antes = s.huella();
    const { resultado, linea } = ejecutar(s, ATLAS({ WELLMART_RF33_MODO: "bloqueo" }));
    assert.equal(resultado.estado, estado, JSON.stringify(opciones));
    assert.match(resultado.motivo, motivo);
    assert.equal(s.huella(), antes);
    sinFiltraciones(linea);
  }
  const s = sembrar(servidor({ perfil: "atlas" }));
  const { resultado } = ejecutar(s, ATLAS(ELIMINAR), { referencias: DE_A });
  assert.equal(resultado.estado, "sin_bloqueo", "sin cerrojo propio no se borra");
  assert.deepEqual(s.escrituras, []);
});

test("R1 · P07-C · el alcance efectivo completo se comprueba en ambos perfiles", () => {
  const base = "wellmart_prueba";
  const justos = COLECCIONES.map((c) => ({ resource: { db: base, collection: c }, actions: ["find", "insert", "update", "remove", "listSearchIndexes"] }));
  const lectura = [{ resource: { db: base, collection: "faq" }, actions: ["find"] }, { resource: { db: base, collection: "" }, actions: ["find", "listCollections"] }];
  const casos = [
    [[...justos, { resource: { cluster: true }, actions: ["listDatabases"] }], /cluster/],
    [[...justos, { resource: { anyResource: true }, actions: ["anyAction"] }], /cluster/],
    [[...justos, { resource: { db: "", collection: "" }, actions: ["find"] }], /cualquier base/],
    [[...justos, { resource: { db: "", collection: "session" }, actions: ["remove"] }], /cualquier base/],
    [[...justos, { resource: { db: base, collection: "" }, actions: ["dropDatabase"] }], /toda la base/],
    [[...justos, { resource: { db: base, collection: "faq" }, actions: ["remove"] }], /otra colección/],
    [[...justos, { resource: { db: base, collection: "usuario" }, actions: ["insert"] }], /otra colección/],
    [[...justos, { resource: { db: "wellmart", collection: "session" }, actions: ["remove"] }], /otra base/],
    [[...justos, { resource: { db: "wellmart", collection: "" }, actions: ["insert"] }], /otra base/],
    [[...justos, { resource: { db: base, collection: "session" }, actions: ["dropCollection"] }], /administración de colecciones/],
    [justos.map((p) => ({ ...p, actions: ["find"] })), /Permisos insuficientes/],
    [justos.filter((p) => p.resource.collection !== "session_event"), /Permisos insuficientes/],
  ];
  for (const perfil of ["atlas", "local"]) {
    for (const [privilegios, motivo] of casos) {
      const nombreBase = perfil === "atlas" ? base : "wellmart_prueba";
      const s = sembrar(servidor({ perfil, privilegios: privilegios.map((p) => ({ ...p, resource: { ...p.resource, db: p.resource.db === base ? nombreBase : p.resource.db } })) }));
      const env = perfil === "atlas" ? ATLAS({ WELLMART_RF33_MODO: "bloqueo" }) : IDENT({ WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_BASE: nombreBase });
      const { resultado } = ejecutar(s, env);
      assert.equal(resultado.estado, "rechazado", perfil + " " + JSON.stringify(privilegios.slice(-1)));
      assert.match(resultado.motivo, motivo);
      assert.deepEqual(s.escrituras, []);
      assert.equal(s.cerrojo(7), null);
    }
    // Lecturas adicionales están permitidas.
    const s = sembrar(servidor({ perfil, privilegios: [...justos, ...lectura] }));
    const env = perfil === "atlas" ? ATLAS({ WELLMART_RF33_MODO: "bloqueo" }) : IDENT({ WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_BASE: base });
    assert.equal(ejecutar(s, env).resultado.estado, "bloqueado", perfil);
  }
  const sinDato = sembrar(servidor({ sinPrivilegios: true }));
  const r = ejecutar(sinDato, IDENT({ WELLMART_RF33_MODO: "bloqueo" })).resultado;
  assert.equal(r.estado, "rechazado");
  assert.match(r.motivo, /No se pudo comprobar el alcance/);
});

test("R1 · P07-C · borrar en local exige identidad restringida, nunca la cuenta administradora", () => {
  for (const modo of ["bloqueo", "captura", "liberacion", "eliminacion"]) {
    const s = sembrar(servidor());
    const env = LOCAL({ WELLMART_RF33_MODO: modo, WELLMART_RF33_OPERACION: OP, ...(modo === "eliminacion" ? ELIMINAR : {}) });
    const { resultado } = ejecutar(s, env, { referencias: DE_A });
    assert.equal(resultado.estado, "rechazado", modo);
    assert.match(resultado.motivo, /identidad restringida/);
    assert.deepEqual(s.escrituras, []);
  }
  // Compatibilidad anterior (WELLMART_CONFIRMAR=1 sin modo ni identidad): ya no borra.
  const s = sembrar(servidor());
  const antes = s.huella();
  const r = ejecutar(s, { WELLMART_CLIENTE_ID: "7", WELLMART_CONFIRMAR: "1" }).resultado;
  assert.equal(r.estado, "rechazado");
  assert.equal(s.huella(), antes);
  // La identidad del administrador se detecta por sus privilegios aunque se declare como restringida.
  const raiz = sembrar(servidor({ privilegios: [{ resource: { anyResource: true }, actions: ["anyAction"] }] }));
  const r2 = ejecutar(raiz, IDENT({ WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_IDENTIDAD: "rf33root" })).resultado;
  assert.equal(r2.estado, "rechazado");
  assert.match(r2.motivo, /indebidos/);
  // Sin contraseña no se conecta.
  const sin = sembrar(servidor());
  const r3 = ejecutar(sin, IDENT({ WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_CLAVE: "" }));
  assert.equal(r3.resultado.estado, "rechazado");
  assert.equal(r3.c.uriRecibida, undefined);
});

test("P07.1 · la identidad local se conecta con su clave solo desde el entorno", () => {
  const s = sembrar(servidor());
  const { resultado, linea, c } = ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  assert.equal(resultado.estado, "bloqueado");
  assert.equal(resultado.identidad, "restringida");
  assert.equal(c.uriRecibida, "mongodb://rf33_justo:clave-de-prueba@127.0.0.1:27017/?directConnection=true&authSource=admin");
  assert.equal(c.process.env.WELLMART_RF33_CLAVE, undefined, "la clave sale del entorno");
  sinFiltraciones(linea);
});

test("R1 · con mongosh --nodb leer db lanza: la identidad local y Atlas siguen funcionando", () => {
  for (const env of [IDENT({ WELLMART_RF33_MODO: "bloqueo" }), ATLAS({ WELLMART_RF33_MODO: "bloqueo" })]) {
    const s = sembrar(servidor(env.WELLMART_RF33_PERFIL === "atlas" ? { perfil: "atlas" } : {}));
    const { c, impresos } = contexto(s, env);
    Object.defineProperty(c, "db", { get() { throw new Error("[SHAPI-10004] No connected database"); } });
    s.estado.usuario = null;
    vm.runInContext(EJECUTOR, c, { filename: "10-eliminar-datos-cliente.js" });
    assert.equal(impresos.length, 1, "imprime el resultado");
    assert.equal(JSON.parse(impresos[0].slice("RESULTADO_RF33=".length)).estado, "bloqueado");
  }
});

test("P07.1 · el perfil local rechaza un destino de Atlas o sin replica set", () => {
  for (const hello of [{ setName: "x", hosts: ["ac-1.abcde.mongodb.net:27017"] }, { hosts: ["mongod:27017"] }]) {
    const s = sembrar(servidor({ hello }));
    assert.equal(ejecutar(s, LOCAL()).resultado.estado, "rechazado");
    assert.deepEqual(s.escrituras, []);
  }
});

test("P07.1 · un fallo de conexión no filtra la URI", () => {
  const s = sembrar(servidor({ perfil: "atlas" }));
  const { resultado, linea } = ejecutar(s, ATLAS(), { fallaConexion: true });
  assert.equal(resultado.estado, "rechazado");
  assert.match(resultado.motivo, /HostUnreachable/);
  sinFiltraciones(linea);
});

test("P07.1 · la operación queda fuera del LLM: ninguna herramienta ni código del servidor la invoca", () => {
  const archivos = [];
  const recorrer = (dir) => {
    for (const n of readdirSync(dir)) {
      const p = join(dir, n);
      if (statSync(p).isDirectory()) recorrer(p);
      else if (/\.(java|ya?ml|properties|js|json)$/.test(n)) archivos.push(p);
    }
  };
  recorrer(join(RAIZ, "src", "main"));
  assert.ok(archivos.length > 50, "se inspecciona el código del servidor");
  for (const p of archivos) {
    const texto = readFileSync(p, "utf8");
    assert.ok(!/eliminarDatosDeCliente|eliminar-datos-cliente|10-eliminar-datos-cliente|RESULTADO_RF33|bloquearCliente|liberarCliente/.test(texto), p);
    if (/@Tool\b/.test(texto)) assert.ok(!/customer_memory|deleteMany|COLECCION_MEMORIA|MemoriaCliente|ExclusionBorrado/.test(texto), "una herramienta del copiloto toca la memoria: " + p);
  }
});

// ---------------------------------------------------------------- P07.2 atomicidad, titularidad y exclusión

test("P07.2 · el flujo bloquea, captura, elimina a A en una transacción, verifica y libera sin tocar a B ni anónimos", () => {
  const s = sembrar(servidor());
  const antesB = huellaDe(s, deB);
  const r = flujo(s);
  assert.equal(r.bloqueo.estado, "bloqueado");
  assert.deepEqual({ sesiones: [...r.refs.sesiones].sort(), memorias: [...r.refs.memorias].sort() }, { sesiones: ["sa-caducada", "sa1", "sa2"], memorias: ["ma-caducada", "ma1"] });
  assert.equal(r.eliminacion.estado, "verificado", JSON.stringify(r.eliminacion));
  assert.deepEqual(r.eliminacion.confirmado, { memorias: 2, conversaciones: 3, eventos: 4, intentos: 1 });
  assert.equal(r.eliminacion.verificacion.exclusion_activa, true);
  assert.equal(r.liberacion.estado, "liberado");
  assert.equal(s.cerrojo(7), null, "no queda cerrojo");
  assert.deepEqual([...s.datos.session.keys()].sort(), ["s-anonima", "sb1", "sb2"]);
  assert.deepEqual([...s.datos.session_event.keys()].sort(), ["e-huerfano", "eb1", "eb2", "en1"]);
  assert.deepEqual([...s.datos.customer_memory.keys()], ["mb1"]);
  assert.equal(huellaDe(s, deB), antesB);
  for (const [fase, x] of Object.entries(r)) if (x && x.estado && fase !== "captura") sinFiltraciones(JSON.stringify(x));
  // La captura devuelve identificadores solo al lanzador, pero nunca títulos, contenidos ni credenciales.
  for (const prohibido of ["Devolución", "Prefiere", "clave-de-prueba", "Cliente frecuente"]) assert.ok(!JSON.stringify(r.captura).includes(prohibido));
});

test("R1 · P07-A · una conversación capturada que pasó a B aborta sin borrar eventos de B ni datos de A", () => {
  const s = sembrar(servidor());
  const r = flujo(s, IDENT, {
    liberar: false,
    antesDeEliminar: () => {
      // Reasignación a B y evento nuevo de B en esa conversación, después de capturar.
      s.modificar("session", "sa1", { $set: { "metadata.customer_id": 8n } });
      s.insertar("session_event", { _id: "eb-nuevo", session_id: "sa1", seq: 9n, timestamp: new Date(), event_type: "MESSAGE", payload: {}, metadata: {}, expires_at: new Date(Date.now() + DIA) });
    },
  });
  const antes = s.huella();
  assert.equal(r.eliminacion.estado, "propiedad_ajena", JSON.stringify(r.eliminacion));
  assert.equal(r.eliminacion.reversion_integra, true);
  assert.equal(s.eventos.confirmadas, 0, "nada confirmado");
  for (const e of ["ea1", "ea2", "eb-nuevo", "eb1", "eb2"]) assert.ok(s.datos.session_event.has(e), "conserva " + e);
  assert.ok(s.datos.customer_memory.has("ma1") && s.datos.session.has("sa2"), "A intacto");
  assert.equal(s.huella(), antes);
  assert.ok(s.cerrojo(7), "el cerrojo sigue puesto hasta resolver");
});

test("R1 · P07-A · una reasignación en carrera choca, se repite y aborta por propiedad ajena", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  s.ganchos.alCapturar = (n) => {
    if (n === 1) s.modificar("session", "sa2", { $set: { "metadata.customer_id": 8n } });
  };
  const r = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r.estado, "propiedad_ajena", JSON.stringify(r));
  assert.equal(s.eventos.confirmadas, 0);
  assert.ok(s.datos.session_event.has("ea3") && s.datos.session.has("sa1"));
});

test("R1 · P07-A · una referencia huérfana con eventos no se infiere; sin eventos no bloquea", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  s.datos.session.delete("sa2"); // ya no existe, pero ea3 sigue
  const antes = s.huella();
  const r = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r.estado, "propiedad_incierta");
  assert.equal(s.huella(), antes);

  const t = sembrar(servidor());
  ejecutar(t, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  t.datos.session.delete("sa2");
  t.datos.session_event.delete("ea3");
  const r2 = ejecutar(t, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r2.estado, "verificado", JSON.stringify(r2));
  assert.ok(t.datos.session_event.has("e-huerfano"), "un huérfano no capturado no se toca");
  assert.equal(r2.verificacion.sesiones_huerfanas_en_eventos, 1);
});

test("P07.2 · un fallo intermedio revierte todo y se distingue de la verificación", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  const antes = s.huella();
  s.fallos.borrado.push({ coleccion: "session_event", error: error("OutOfDiskSpace", 14031) });
  const { resultado, linea } = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A });
  assert.equal(resultado.estado, "no_confirmado");
  assert.equal(resultado.causa, "OutOfDiskSpace");
  assert.equal(resultado.reversion_integra, true);
  assert.equal(resultado.verificacion, undefined);
  assert.equal(s.huella(), antes);
  sinFiltraciones(linea);
});

test("R1 · P07-D · con el cerrojo puesto los escritores del cliente se rechazan y B sigue operando", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  const c = biblioteca(s);
  const b = "db.getSiblingDB('wellmart')";
  const rechazado = (codigo) => {
    try {
      vm.runInContext(codigo, c);
      return "escrito";
    } catch (e) {
      return e.rf33 ? e.rf33.estado : "error:" + e.message;
    }
  };
  assert.equal(rechazado(`crearSesion(${b}, "sa-nueva", "op", 7)`), "cliente_en_eliminacion", "sesión sin título");
  assert.equal(rechazado(`guardarMemoria(${b}, { id: "ma-sin-vector", clienteId: 7, kind: "summary", content: "x", sesionId: "sa1", aprobadaPor: "op" })`), "cliente_en_eliminacion", "memoria sin vector");
  assert.equal(rechazado(`guardarMemoria(${b}, { id: "ma-dato", clienteId: 7, kind: "fact", key: "k", content: "x", vector: [1,0,0,0], sesionId: "sa1", aprobadaPor: "op" })`), "cliente_en_eliminacion", "dato");
  assert.equal(rechazado(`agregarEventos(${b}, "sa1", [{ id: "ea-nuevo", text: "hola" }], 2)`), "cliente_en_eliminacion", "evento");
  assert.ok(!s.datos.session.has("sa-nueva") && !s.datos.customer_memory.has("ma-sin-vector") && !s.datos.session_event.has("ea-nuevo"));
  // B opera con normalidad y no deja vallas.
  assert.equal(rechazado(`crearSesion(${b}, "sb-nueva", "op", 8)`), "escrito");
  assert.equal(rechazado(`guardarMemoria(${b}, { id: "mb-nueva", clienteId: 8, kind: "summary", content: "x", sesionId: "sb1", aprobadaPor: "op" })`), "escrito");
  assert.equal(rechazado(`agregarEventos(${b}, "sb1", [{ id: "eb-nuevo", text: "hola" }], 1)`), "escrito");
  assert.ok(s.datos.session_event.has("eb-nuevo"), "B escribió de verdad su evento");
  assert.equal(s.cerrojo(8), null, "la valla transitoria de B no persiste");
  // Una consulta general sin cliente tampoco pasa por la valla.
  assert.equal(rechazado(`crearSesion(${b}, "s-general", "op")`), "escrito");
  const r = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r.estado, "verificado", JSON.stringify(r));
  assert.ok(s.datos.session.has("sb-nueva") && s.datos.customer_memory.has("mb-nueva"));
});

test("R1 · P07-D · una escritura directa sin valla tras la comparación previa o tras el recuento no da éxito", () => {
  // Tras la comparación previa al commit: aparece y no se confirma nada.
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  s.ganchos.alBorrar = (col) => {
    if (col === "customer_memory" && !s.datos.customer_memory.has("ma-directa")) {
      s.insertar("customer_memory", { _id: "ma-directa", content: "x", metadata: { customer_id: 7n, expires_at: new Date(Date.now() + DIA) } });
    }
  };
  const r = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r.estado, "concurrencia");
  assert.equal(s.eventos.confirmadas, 0);

  // Tras el commit (antes del recuento posterior): la verificación lo ve como residuo.
  const t = sembrar(servidor());
  ejecutar(t, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  const commitOriginal = t.mongo.startSession;
  t.mongo.startSession = function () {
    const sesion = commitOriginal.call(this);
    const confirmar = sesion.commitTransaction;
    sesion.commitTransaction = function () {
      confirmar.call(this);
      t.insertar("session", { _id: "sa-tardia", expires_at: new Date(Date.now() + DIA), metadata: { customer_id: 7n } });
    };
    return sesion;
  };
  const r2 = ejecutar(t, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r2.estado, "verificacion_pendiente", JSON.stringify(r2));
  assert.equal(r2.verificacion.no_capturados.conversaciones, 1);
  assert.match(r2.verificacion.motivos.join(" "), /no capturados durante la exclusión/);
});

test("R1 · P07-D · sin cerrojo propio no se captura ni se borra; otra operación no puede liberarlo", () => {
  const s = sembrar(servidor());
  const antes = s.huella();
  assert.equal(ejecutar(s, IDENT({ WELLMART_RF33_MODO: "captura" })).resultado.estado, "sin_bloqueo");
  assert.equal(ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado.estado, "sin_bloqueo");
  assert.equal(s.huella(), antes);
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  assert.equal(ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_OPERACION: OTRA_OP })).resultado.estado, "bloqueado_por_otra");
  assert.equal(ejecutar(s, IDENT({ WELLMART_RF33_MODO: "liberacion", WELLMART_RF33_OPERACION: OTRA_OP })).resultado.estado, "bloqueado_por_otra");
  assert.equal(ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" })).resultado.reanudado, true, "la misma operación reanuda");
  const otra = ejecutar(s, { ...IDENT(ELIMINAR), WELLMART_RF33_OPERACION: OTRA_OP }, { referencias: DE_A }).resultado;
  assert.equal(otra.estado, "sin_bloqueo");
  assert.ok(s.datos.session.has("sa1"));
  assert.equal(ejecutar(s, IDENT({ WELLMART_RF33_MODO: "liberacion" })).resultado.estado, "liberado");
  assert.equal(ejecutar(s, IDENT({ WELLMART_RF33_MODO: "liberacion" })).resultado.estado, "sin_bloqueo");
});

test("R1 · P07-D · la transacción exige el cerrojo: una liberación en carrera o su ausencia no borran", () => {
  // Liberación entre la comprobación previa de 10 y la transacción.
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  const antesB = huellaDe(s, deB);
  // La liberación concurrente cambia el documento después de la instantánea: choca y la repetición ya no lo ve.
  s.ganchos.alCapturar = (n) => {
    if (n === 1) {
      s.datos.session_event.delete("rf33-cerrojo-7");
      s.modificar("session_event", "rf33-cerrojo-7");
    }
  };
  const r = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r.estado, "sin_bloqueo", JSON.stringify(r));
  assert.equal(s.eventos.confirmadas, 0);
  for (const [col, id] of [["session", "sa1"], ["session", "sa2"], ["session", "sa-caducada"], ["customer_memory", "ma1"], ["customer_memory", "ma-caducada"], ["session_event", "ea1"], ["session_event", "ea3"], ["session_event", "ea4"]]) {
    assert.ok(s.datos[col].has(id), "conserva " + id);
  }
  assert.equal(huellaDe(s, deB), antesB);
  // Uso directo de la biblioteca con una operación sin cerrojo.
  const t2 = sembrar(servidor());
  const c = biblioteca(t2);
  assert.throws(() => vm.runInContext(`eliminarDatosDeCliente(db.getSiblingDB('wellmart'), 7, { operacion: "${OP}" })`, c), (e) => e.rf33 && e.rf33.estado === "sin_bloqueo");
  assert.ok(t2.datos.session.has("sa1") && t2.datos.customer_memory.has("ma1"));
});

test("R1 · P07-D · tras liberar, una alta legítima es posterior y no residuo; durante la exclusión sí lo sería", () => {
  const s = sembrar(servidor());
  const r = flujo(s);
  assert.equal(r.liberacion.estado, "liberado");
  const c = biblioteca(s);
  vm.runInContext(`crearSesion(db.getSiblingDB('wellmart'), "sa-posterior", "op", 7)`, c);
  const v = ejecutar(s, LOCAL({ WELLMART_RF33_MODO: "verificacion", ...REFS }), { referencias: r.refs }).resultado;
  assert.equal(v.estado, "verificado", JSON.stringify(v));
  assert.equal(v.verificacion.exclusion_activa, false);
  assert.equal(v.verificacion.altas_posteriores, 1);
  // Un evento con un session_id capturado sí es residuo aunque la exclusión ya terminó.
  s.insertar("session_event", { _id: "ea-tardio", session_id: "sa1", expires_at: new Date(Date.now() + DIA) });
  const v2 = ejecutar(s, LOCAL({ WELLMART_RF33_MODO: "verificacion", ...REFS }), { referencias: r.refs }).resultado;
  assert.equal(v2.estado, "verificacion_pendiente");
  assert.equal(v2.verificacion.restantes.eventos, 1);
});

test("P07.2 · conflictos persistentes terminan en rechazo seguro sin borrar", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  const antes = s.huella();
  s.ganchos.alCapturar = () => s.modificar("session", "sa1");
  const { resultado } = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A });
  assert.equal(resultado.estado, "concurrencia");
  assert.equal(resultado.causa, "WriteConflict");
  assert.equal(s.eventos.confirmadas, 0);
  assert.equal(s.huella(), antes);
});

test("P07.2 · una conversación del cliente no capturada no se borra a ciegas", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  const r = ejecutar(s, IDENT(ELIMINAR), { referencias: { sesiones: ["sa1", "sa-caducada"], memorias: DE_A.memorias } }).resultado;
  assert.equal(r.estado, "concurrencia");
  assert.ok(s.datos.session.has("sa2"));
});

test("P07.2 · confirmación desconocida: reintenta y, si sigue sin saberse, no certifica", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  s.fallos.commit.push({ etiquetas: ["UnknownTransactionCommitResult"] });
  assert.equal(ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado.estado, "verificado");

  const t = sembrar(servidor());
  ejecutar(t, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
  for (let i = 0; i < 3; i++) t.fallos.commit.push({ etiquetas: ["UnknownTransactionCommitResult"], aplicarAntes: i === 2 });
  const r2 = ejecutar(t, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.equal(r2.estado, "desconocido");
  assert.equal(r2.verificacion, undefined);
  assert.equal(r2.tras_reversion, undefined, "no afirma reversión cuando no se sabe");
});

test("P07.2 · la biblioteca sin operación usa la valla transitoria y respeta un cerrojo ajeno", () => {
  const s = sembrar(servidor());
  const c = biblioteca(s);
  const r = vm.runInContext("eliminarDatosDeCliente(db.getSiblingDB('wellmart'), 7)", c);
  assert.deepEqual([r.memorias, r.sesiones, r.eventos], [2, 3, 4]);
  assert.equal(s.cerrojo(7), null, "la valla no persiste");
  const otra = vm.runInContext("eliminarDatosDeCliente(db.getSiblingDB('wellmart'), 7)", c);
  assert.deepEqual([otra.memorias, otra.sesiones, otra.eventos], [0, 0, 0]);
  assert.throws(() => vm.runInContext("eliminarDatosDeCliente(db.getSiblingDB('wellmart'), '18446744073710481667')", c), /clienteId inválido/);
  const t = sembrar(servidor());
  ejecutar(t, IDENT({ WELLMART_CLIENTE_ID: "8", WELLMART_RF33_MODO: "bloqueo" }));
  const ct = biblioteca(t);
  assert.throws(() => vm.runInContext("eliminarDatosDeCliente(db.getSiblingDB('wellmart'), 8)", ct), (e) => e.rf33 && e.rf33.estado === "bloqueado_por_otra");
  assert.ok(t.datos.session.has("sb1"));
  ct.gancho = { antesDeConfirmar: () => { throw new Error("fallo inyectado"); } };
  assert.throws(() => vm.runInContext("eliminarDatosDeCliente(db.getSiblingDB('wellmart'), 7, { ganchos: gancho })", ct), (e) => e.rf33 && e.rf33.estado === "no_confirmado");
  assert.ok(t.datos.session.has("sa1"));
});

// ---------------------------------------------------------------- R2 · P07-A pertenencia y P07-D separación

const todosLosEventos = (s) => JSON.stringify([...s.datos.session_event.entries()].sort(), (_, x) => (typeof x === "bigint" ? "L" + x : x));
const eventoDe = (id, sesionId, seq, timestamp) => ({ _id: id, session_id: sesionId, seq: BigInt(seq), timestamp, event_type: "MESSAGE", payload: {}, metadata: {}, expires_at: new Date(Date.now() + DIA) });

test("R2 · P07-A · un identificador reutilizado de una conversación caducada no hace propio su evento anterior", () => {
  for (const dueño of ["A anterior", "otro cliente"]) {
    const s = sembrar(servidor());
    // Evento de una encarnación anterior de "sa1", de antes de su created_at actual (seq 1, ya ocupado por ea1).
    s.insertar("session_event", eventoDe("e-encarnacion-anterior", "sa1", 1, new Date(Date.now() - 40 * DIA)));
    ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
    const antes = todosLosEventos(s);
    const antesB = huellaDe(s, deB);
    const r = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
    assert.equal(r.estado, "propiedad_incierta", dueño + ": " + JSON.stringify(r));
    assert.equal(r.verificacion, undefined, "no certifica nada");
    assert.equal(r.reversion_integra, true);
    assert.equal(todosLosEventos(s), antes, "todos los eventos intactos, también el anterior");
    assert.equal(huellaDe(s, deB), antesB);
    assert.ok(s.datos.session.has("sa1") && s.datos.customer_memory.has("ma1"), "A tampoco se borra a medias");
  }
});

test("R2 · P07-A · un orden fuera de rango o repetido también deja la pertenencia sin demostrar", () => {
  // Cada intruso se crea después de sembrar, con una fecha posterior a la conversación, para que solo
  // falle la condición que se prueba.
  for (const [nombre, intruso] of [
    ["seq mayor que last_seq", (d) => eventoDe("e-fuera", "sa1", 7, d)],
    ["seq repetido", (d) => eventoDe("e-repetido", "sa2", 1, d)],
    ["seq no entero", (d) => Object.assign(eventoDe("e-raro", "sa2", 1, d), { seq: "uno" })],
    ["sin timestamp", (d) => Object.assign(eventoDe("e-sin-fecha", "sa1", 2, d), { timestamp: null })],
  ]) {
    const s = sembrar(servidor());
    if (nombre === "sin timestamp") s.datos.session_event.delete("ea2");
    s.insertar("session_event", intruso(new Date(Date.now() + 1000)));
    ejecutar(s, IDENT({ WELLMART_RF33_MODO: "bloqueo" }));
    const antes = todosLosEventos(s);
    const r = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
    assert.equal(r.estado, "propiedad_incierta", nombre);
    assert.equal(todosLosEventos(s), antes, nombre + ": nada borrado");
  }
});

test("R2 · P07-A · con pertenencia demostrada el borrado es el ordinario y repetirlo es seguro", () => {
  const s = sembrar(servidor());
  const c = biblioteca(s);
  // Historial vivo: la conversación recibe eventos por la vía normal y se borra completa.
  vm.runInContext("agregarEventos(db.getSiblingDB('wellmart'), 'sa1', [{ id: 'ea-vivo', text: 'hola' }], 2)", c);
  const r = flujo(s);
  assert.equal(r.eliminacion.estado, "verificado", JSON.stringify(r.eliminacion));
  assert.deepEqual(r.eliminacion.confirmado, { memorias: 2, conversaciones: 3, eventos: 5, intentos: 1 });
  const otra = flujo(s);
  assert.equal(otra.eliminacion.estado, "verificado");
  assert.deepEqual(otra.eliminacion.confirmado, { memorias: 0, conversaciones: 0, eventos: 0, intentos: 1 });
});

test("R2 · P07-D · borrar una conversación de A con identificador igual al cerrojo de B conserva íntegro el cerrojo de B", () => {
  const s = sembrar(servidor());
  // Conversación heredada de A cuyo identificador coincide con la clave de coordinación de B.
  s.insertar("session", { _id: "rf33-cerrojo-8", created_at: new Date(Date.now() - DIA), expires_at: new Date(Date.now() + DIA), event_version: 1n, last_seq: 1n, metadata: { principal_name: "op", customer_id: 7n } });
  s.insertar("session_event", eventoDe("ea-legado", "rf33-cerrojo-8", 1, new Date()));
  assert.equal(ejecutar(s, IDENT({ WELLMART_CLIENTE_ID: "8", WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_OPERACION: OTRA_OP })).resultado.estado, "bloqueado");
  const cerrojoB = JSON.stringify(s.cerrojo(8), (_, x) => (typeof x === "bigint" ? "L" + x : x));
  const antesB = huellaDe(s, deB);
  const r = flujo(s);
  assert.equal(r.eliminacion.estado, "verificado", JSON.stringify(r.eliminacion));
  assert.equal(r.eliminacion.confirmado.conversaciones, 4);
  assert.equal(r.liberacion.estado, "liberado");
  assert.ok(!s.datos.session_event.has("ea-legado") && !s.datos.session.has("rf33-cerrojo-8"), "la conversación de A sí se borró");
  assert.equal(JSON.stringify(s.cerrojo(8), (_, x) => (typeof x === "bigint" ? "L" + x : x)), cerrojoB, "el cerrojo de B queda idéntico");
  assert.equal(huellaDe(s, deB), antesB);
  assert.equal(ejecutar(s, IDENT({ WELLMART_CLIENTE_ID: "8", WELLMART_RF33_MODO: "liberacion", WELLMART_RF33_OPERACION: OTRA_OP })).resultado.estado, "liberado", "B libera su propio cerrojo");
});

test("R2 · P07-D · un documento ajeno en la clave de coordinación no se interpreta ni se toca", () => {
  const s = sembrar(servidor());
  // Evento heredado de una conversación de B cuyo _id coincide con la clave de coordinación de B.
  s.insertar("session_event", eventoDe("rf33-cerrojo-8", "sb2", 2, new Date()));
  const antes = todosLosEventos(s);
  const c = biblioteca(s);
  const estadoDe = (codigo) => {
    try {
      vm.runInContext(codigo, c);
      return "escrito";
    } catch (e) {
      return e.rf33 ? e.rf33.estado : "error";
    }
  };
  assert.equal(estadoDe("crearSesion(db.getSiblingDB('wellmart'), 'sb-nueva', 'op', 8)"), "colision_coordinacion");
  assert.equal(ejecutar(s, IDENT({ WELLMART_CLIENTE_ID: "8", WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_OPERACION: OTRA_OP })).resultado.estado, "colision_coordinacion");
  assert.equal(ejecutar(s, IDENT({ WELLMART_CLIENTE_ID: "8", WELLMART_RF33_MODO: "liberacion", WELLMART_RF33_OPERACION: OTRA_OP })).resultado.estado, "sin_bloqueo");
  assert.equal(ejecutar(s, { WELLMART_CLIENTE_ID: "8" }).resultado.bloqueo, null, "no figura como cerrojo");
  assert.equal(todosLosEventos(s), antes, "el documento ajeno y los demás eventos siguen intactos");
  assert.ok(!s.datos.session.has("sb-nueva"));
  // A no se ve afectado por la colisión de B.
  assert.equal(flujo(s).eliminacion.estado, "verificado");
  assert.ok(s.datos.session_event.has("rf33-cerrojo-8"));
});

test("R2 · P07-D · el prefijo de coordinación queda reservado para conversaciones y eventos nuevos", () => {
  const s = sembrar(servidor());
  const antes = s.huella();
  const c = biblioteca(s);
  assert.throws(() => vm.runInContext("crearSesion(db.getSiblingDB('wellmart'), 'rf33-cerrojo-9', 'op', 9)", c), /reservado/);
  assert.throws(() => vm.runInContext("agregarEventos(db.getSiblingDB('wellmart'), 'sb1', [{ id: 'rf33-cerrojo-9', text: 'x' }], 1)", c), /reservado/);
  assert.throws(() => vm.runInContext("agregarEventos(db.getSiblingDB('wellmart'), 'rf33-cerrojo-9', [{ id: 'e', text: 'x' }], 0)", c), /reservado/);
  assert.equal(s.huella(), antes);
});

test("R2 · P07-D · la biblioteca sin operación y la valla de A no tocan el cerrojo de B", () => {
  const s = sembrar(servidor());
  ejecutar(s, IDENT({ WELLMART_CLIENTE_ID: "8", WELLMART_RF33_MODO: "bloqueo", WELLMART_RF33_OPERACION: OTRA_OP }));
  const cerrojoB = JSON.stringify(s.cerrojo(8), (_, x) => (typeof x === "bigint" ? "L" + x : x));
  const c = biblioteca(s);
  vm.runInContext("crearSesion(db.getSiblingDB('wellmart'), 'sa-nueva', 'op', 7)", c);
  const r = vm.runInContext("eliminarDatosDeCliente(db.getSiblingDB('wellmart'), 7)", c);
  assert.equal(r.sesiones, 4);
  assert.equal(JSON.stringify(s.cerrojo(8), (_, x) => (typeof x === "bigint" ? "L" + x : x)), cerrojoB);
  assert.equal(s.cerrojo(7), null);
});

// ---------------------------------------------------------------- P07.3 verificación posterior

test("P07.3 · verificación separada con control positivo en los tres índices de cada perfil", () => {
  for (const perfil of ["local", "atlas"]) {
    const s = sembrar(servidor({ perfil }));
    const r = flujo(s, perfil === "atlas" ? ATLAS : IDENT);
    const v = r.eliminacion.verificacion;
    assert.equal(r.eliminacion.estado, "verificado", perfil);
    assert.deepEqual(v.restantes, { conversaciones: 0, eventos: 0, memorias: 0 });
    assert.deepEqual(v.indices.map((i) => i.indice), perfil === "atlas" ? ["session_text_index", "session_autoembed_index", "memory_autoembed_index"] : ["session_text_index", "session_vector_index", "memory_vector_index"]);
    for (const i of v.indices) assert.deepEqual([i.estado, i.control, i.objetivo, i.otros], ["ok", "encontrado", 0, 0], JSON.stringify(i));
  }
});

test("P07.3 · índice ausente, roto o con error: borrado confirmado y verificación pendiente", () => {
  for (const indices of [{ session_vector_index: { existe: false } }, { memory_vector_index: { roto: true } }, { session_text_index: { error: "SearchNotEnabled" } }]) {
    const s = sembrar(servidor({ indices }));
    const r = flujo(s, IDENT, { liberar: false }).eliminacion;
    assert.equal(r.estado, "verificacion_pendiente", JSON.stringify(indices));
    assert.equal(r.confirmado.memorias, 2, "el borrado sí se confirmó");
    const nombre = Object.keys(indices)[0];
    assert.equal(r.verificacion.indices.find((x) => x.indice === nombre).estado, "indisponible");
    assert.ok(s.cerrojo(7), "con la verificación pendiente el cerrojo se mantiene hasta que el lanzador decida");
  }
});

test("P07.3 · retraso del índice: espera acotada que termina bien o queda pendiente", () => {
  const s = sembrar(servidor({ indices: { session_text_index: { retraso: 3 } } }));
  const r = flujo(s, (e) => IDENT({ WELLMART_RF33_ESPERA: "60", ...e })).eliminacion;
  assert.equal(r.estado, "verificado");
  assert.ok(r.verificacion.indices[0].sondeos >= 2);
  const t = sembrar(servidor({ indices: { session_text_index: { retraso: 1000 } } }));
  const r2 = flujo(t, (e) => IDENT({ WELLMART_RF33_ESPERA: "6", ...e })).eliminacion;
  assert.equal(r2.estado, "verificacion_pendiente");
  const j = r2.verificacion.indices[0];
  assert.equal(j.control, "no_encontrado");
  assert.ok(j.segundos >= 6 && j.segundos <= 8, "espera acotada: " + j.segundos);
});

test("P07.3 · sin permiso para listar índices se decide por el control positivo", () => {
  const sin = { sinPermiso: true };
  const s = sembrar(servidor({ perfil: "atlas", indices: { session_autoembed_index: sin, memory_autoembed_index: sin, session_text_index: sin } }));
  const r = flujo(s, ATLAS).eliminacion;
  assert.equal(r.estado, "verificado");
  assert.ok(r.verificacion.indices.every((i) => i.listado === "sin_permiso" && i.estado === "ok"));
});

test("P07.3 · solo verificar no escribe y detecta eventos restantes de referencias capturadas", () => {
  const s = sembrar(servidor());
  const r = flujo(s);
  s.escrituras.length = 0;
  assert.equal(ejecutar(s, LOCAL({ WELLMART_RF33_MODO: "verificacion", ...REFS }), { referencias: r.refs }).resultado.estado, "verificado");
  assert.deepEqual(s.escrituras, []);
});

test("P07.3 · antes de borrar, la verificación muestra a A recuperable (otros) y el control encontrado", () => {
  for (const perfil of ["local", "atlas"]) {
    const s = sembrar(servidor({ perfil }));
    const env = perfil === "atlas" ? ATLAS({ WELLMART_RF33_MODO: "verificacion", ...REFS }) : LOCAL({ WELLMART_RF33_MODO: "verificacion", ...REFS });
    const v = ejecutar(s, env, { referencias: { sesiones: [], memorias: [] } }).resultado.verificacion;
    for (const i of v.indices) {
      assert.equal(i.control, "encontrado", JSON.stringify(i));
      assert.ok(i.otros > 0);
      assert.equal(i.sondeos, 1, "resultado definitivo sin agotar la espera");
    }
    assert.deepEqual(s.escrituras, []);
  }
});

test("R1 · P07-G · sin control positivo la búsqueda queda pendiente y no se certifica", () => {
  const s = sembrar(servidor());
  for (const id of ["sb1", "sb2"]) s.datos.session.delete(id);
  s.datos.customer_memory.delete("mb1");
  const r = flujo(s, IDENT, { liberar: false }).eliminacion;
  assert.equal(r.estado, "verificacion_pendiente", "D0 lo daba por verificado");
  assert.deepEqual(r.verificacion.restantes, { conversaciones: 0, eventos: 0, memorias: 0 }, "los documentos sí se eliminaron");
  assert.ok(r.verificacion.indices.every((i) => i.estado === "sin_control" && i.control === "sin_candidato"));
  assert.ok(r.verificacion.motivos.every((m) => /sin control positivo/.test(m)));
  // Repetir conserva la idempotencia: elimina cero y sigue pendiente por la misma causa.
  const r2 = ejecutar(s, IDENT(ELIMINAR), { referencias: DE_A }).resultado;
  assert.deepEqual(r2.confirmado, { memorias: 0, conversaciones: 0, eventos: 0, intentos: 1 });
  assert.equal(r2.estado, "verificacion_pendiente");
  // Un control que existe pero no aparece también deja pendiente.
  const t = sembrar(servidor({ indices: { memory_vector_index: { roto: true } } }));
  assert.equal(flujo(t, (e) => IDENT({ WELLMART_RF33_ESPERA: "2", ...e })).eliminacion.estado, "verificacion_pendiente");
});

// ---------------------------------------------------------------- P07.4 dos clientes e idempotencia (dobles)

test("P07.4 · con dobles: A queda en cero, B conserva todo y repetir sobre A elimina cero", () => {
  const s = sembrar(servidor());
  const antesB = huellaDe(s, deB);
  assert.equal(flujo(s).eliminacion.estado, "verificado");
  assert.equal(huellaDe(s, deB), antesB);
  const repetido = flujo(s);
  assert.equal(repetido.eliminacion.estado, "verificado");
  assert.deepEqual(repetido.eliminacion.confirmado, { memorias: 0, conversaciones: 0, eventos: 0, intentos: 1 });
  assert.equal(huellaDe(s, deB), antesB);
  const conteoB = ejecutar(s, { WELLMART_CLIENTE_ID: "8" }).resultado;
  assert.deepEqual([conteoB.memorias, conteoB.conversaciones, conteoB.eventos], [1, 2, 2]);
});
