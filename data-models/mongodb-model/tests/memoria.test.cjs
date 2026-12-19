// node --test data-models/mongodb-model/tests/memoria.test.cjs
// Ejecuta 04-memoria-colecciones-e-indices.js contra un catálogo en memoria, sin red.
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { test } = require("node:test");
const vm = require("node:vm");

const SCRIPT = join(__dirname, "..", "04-memoria-colecciones-e-indices.js");
const ATLAS = { WELLMART_VECTOR_MODE: "atlas_autoembed", WELLMART_DB: "wellmart_prueba" };
const COLECCIONES = ["session", "session_event", "customer_memory"];

function catalogo(usuario = "wellmart_pruebas", archivo = SCRIPT) {
  const datos = {};
  const destinos = [];
  const escrituras = [];
  function coleccion(nombre) {
    const c = datos[nombre];
    return {
      createIndex(key, opciones) {
        const actual = c.normales.find((i) => i.name === opciones.name);
        const nuevo = structuredClone({ key, ...opciones });
        if (actual) return assert.deepEqual(actual, nuevo);
        escrituras.push(opciones.name);
        c.normales.push(nuevo);
      },
      getSearchIndexes: () => c.busqueda,
      createSearchIndex(name, type, definition) {
        assert.ok(!c.busqueda.some((i) => i.name === name));
        escrituras.push(name);
        c.busqueda.push({ name, type, latestDefinition: structuredClone(definition), queryable: true, status: "READY" });
      },
      updateSearchIndex(name, definition) {
        escrituras.push("update:" + name);
        c.busqueda.find((i) => i.name === name).latestDefinition = structuredClone(definition);
      },
      dropSearchIndex: (name) => assert.fail("Borrado inesperado de " + name),
    };
  }
  const base = {
    runCommand(comando) {
      if (comando.connectionStatus) {
        return { authInfo: { authenticatedUsers: usuario ? [{ user: usuario }] : [] } };
      }
      const { collMod, validator, validationLevel, validationAction } = comando;
      const nuevas = structuredClone({ validator, validationLevel, validationAction });
      assert.ok(datos[collMod]);
      try {
        assert.deepEqual(datos[collMod].options, nuevas);
      } catch {
        escrituras.push("collMod:" + collMod);
        datos[collMod].options = nuevas;
      }
      return { ok: 1 };
    },
    getCollectionNames: () => Object.keys(datos),
    createCollection(nombre, opciones) {
      assert.equal(datos[nombre], undefined);
      escrituras.push(nombre);
      datos[nombre] = { options: structuredClone(opciones), normales: [], busqueda: [] };
    },
    getCollection: coleccion,
  };
  for (const nombre of COLECCIONES) Object.defineProperty(base, nombre, { get: () => coleccion(nombre) });
  function ejecutar(env) {
    const db = { getSiblingDB(nombre) { destinos.push(nombre); return base; } };
    const contexto = { process: { env }, db, print() {}, sleep() { assert.fail("Espera inesperada"); } };
    vm.runInNewContext(readFileSync(archivo, "utf8"), contexto, { filename: archivo });
  }
  return { datos, destinos, escrituras, ejecutar };
}

// Evaluador mínimo del subconjunto de $jsonSchema que usan los validadores de memoria.
const TIPOS = {
  object: (v) => v !== null && typeof v === "object" && !Array.isArray(v) && !(v instanceof Date),
  array: Array.isArray,
  string: (v) => typeof v === "string",
  double: (v) => typeof v === "number",
  int: (v) => Number.isInteger(v),
  long: (v) => typeof v === "bigint",
  date: (v) => v instanceof Date,
  bool: (v) => typeof v === "boolean",
};
function cumple(esquema, v) {
  if (esquema.bsonType && !TIPOS[esquema.bsonType](v)) return false;
  if (esquema.enum && !esquema.enum.includes(v)) return false;
  if (esquema.minLength !== undefined && v.length < esquema.minLength) return false;
  if (esquema.pattern && !new RegExp(esquema.pattern).test(v)) return false;
  if (esquema.minimum !== undefined && v < esquema.minimum) return false;
  if (esquema.minItems !== undefined && v.length < esquema.minItems) return false;
  if (esquema.maxItems !== undefined && v.length > esquema.maxItems) return false;
  if (esquema.items && !v.every((x) => cumple(esquema.items, x))) return false;
  if (esquema.required && !esquema.required.every((k) => k in v)) return false;
  const props = esquema.properties ?? {};
  if (esquema.additionalProperties === false && Object.keys(v).some((k) => !(k in props))) return false;
  if (TIPOS.object(v) && !Object.keys(props).every((k) => !(k in v) || cumple(props[k], v[k]))) return false;
  if (esquema.oneOf && esquema.oneOf.filter((s) => cumple(s, v)).length !== 1) return false;
  if (esquema.not && cumple(esquema.not, v)) return false;
  return true;
}
const ahora = new Date("2026-12-14T00:00:00Z");
function memoria(vector) {
  const doc = {
    _id: "m1", content: "Prefiere envíos a domicilio",
    metadata: {
      customer_id: 7n, kind: "fact", key: "envio", session_id: "s1", approved_by: "op",
      approved_at: ahora, last_used_at: ahora, expires_at: ahora,
    },
  };
  return vector ? { ...doc, memory_embedding: vector } : doc;
}
function sesion(vector) {
  const doc = {
    _id: "s1", created_at: ahora, expires_at: ahora, event_version: 1n, last_seq: 1n,
    metadata: { principal_name: "op", title: "Devolución de un pedido" },
  };
  return vector ? { ...doc, title_embedding: vector } : doc;
}
const esquemaDe = (c, nombre) => c.datos[nombre].options.validator.$jsonSchema;
const indice = (c, coleccion, nombre) => c.datos[coleccion].busqueda.find((i) => i.name === nombre);
const nombres = (c, coleccion) => c.datos[coleccion].busqueda.map((i) => i.name);

const VECTOR_SESION_LOCAL = {
  fields: [
    { type: "vector", path: "title_embedding", numDimensions: 1024, similarity: "cosine" },
    { type: "filter", path: "metadata.customer_id" },
    { type: "filter", path: "expires_at" },
  ],
};
const VECTOR_MEMORIA_LOCAL = {
  fields: [
    { type: "vector", path: "memory_embedding", numDimensions: 1024, similarity: "cosine" },
    { type: "filter", path: "metadata.customer_id" },
    { type: "filter", path: "metadata.kind" },
    { type: "filter", path: "metadata.expires_at" },
  ],
};

test("El modo local conserva validadores e índices de memoria", () => {
  for (const env of [{}, { WELLMART_VECTOR_MODE: "local" }]) {
    const c = catalogo();
    c.ejecutar(env);
    assert.deepEqual(c.destinos, ["wellmart"]);
    assert.deepEqual(esquemaDe(c, "customer_memory").required, ["_id", "content", "metadata", "memory_embedding"]);
    assert.deepEqual(esquemaDe(c, "session").required, ["_id", "created_at", "expires_at", "event_version", "last_seq", "metadata"]);
    assert.deepEqual(nombres(c, "session"), ["session_text_index", "session_vector_index"]);
    assert.deepEqual(nombres(c, "customer_memory"), ["memory_vector_index"]);
    assert.deepEqual(indice(c, "session", "session_vector_index").latestDefinition, VECTOR_SESION_LOCAL);
    assert.deepEqual(indice(c, "customer_memory", "memory_vector_index").latestDefinition, VECTOR_MEMORIA_LOCAL);
  }
  // WELLMART_DB vacía sigue usando wellmart en local, como antes.
  const c = catalogo();
  c.ejecutar({ WELLMART_DB: "" });
  assert.deepEqual(c.destinos, ["wellmart"]);
});

test("Atlas quita solo la obligatoriedad de los dos vectores y conserva lo demás", () => {
  const local = catalogo();
  const atlas = catalogo();
  local.ejecutar({ WELLMART_DB: "wellmart_prueba" });
  atlas.ejecutar(ATLAS);
  assert.deepEqual(atlas.destinos, ["wellmart_prueba"]);
  const esperado = structuredClone(local.datos.customer_memory.options);
  assert.equal(esperado.validator.$jsonSchema.required.pop(), "memory_embedding");
  assert.deepEqual(atlas.datos.customer_memory.options, esperado);
  for (const nombre of ["session", "session_event"]) {
    assert.deepEqual(atlas.datos[nombre].options, local.datos[nombre].options);
  }
  for (const nombre of COLECCIONES) {
    assert.deepEqual(atlas.datos[nombre].normales, local.datos[nombre].normales);
    assert.ok(!esquemaDe(atlas, nombre).required.some((k) => k.endsWith("_embedding")));
    assert.equal(esquemaDe(atlas, nombre).additionalProperties, false);
  }
  assert.deepEqual(esquemaDe(atlas, "session").properties.title_embedding, esquemaDe(local, "session").properties.title_embedding);
  assert.deepEqual(esquemaDe(atlas, "customer_memory").properties.memory_embedding, esquemaDe(local, "customer_memory").properties.memory_embedding);
  assert.deepEqual(indice(atlas, "session", "session_text_index"), indice(local, "session", "session_text_index"));
  assert.deepEqual(nombres(atlas, "session"), ["session_text_index", "session_autoembed_index"]);
  assert.deepEqual(nombres(atlas, "customer_memory"), ["memory_autoembed_index"]);
});

test("Los índices autoEmbed nuevos conservan los filtros de los índices vectoriales", () => {
  const c = catalogo();
  c.ejecutar(ATLAS);
  const casos = [
    ["session", "session_autoembed_index", "metadata.title", VECTOR_SESION_LOCAL],
    ["customer_memory", "memory_autoembed_index", "content", VECTOR_MEMORIA_LOCAL],
  ];
  for (const [coleccion, nombre, ruta, local] of casos) {
    const ix = indice(c, coleccion, nombre);
    assert.equal(ix.type, "vectorSearch");
    const [campo, ...filtros] = ix.latestDefinition.fields;
    assert.deepEqual(campo, { type: "autoEmbed", modality: "text", path: ruta, model: "voyage-4" });
    assert.deepEqual(filtros, local.fields.slice(1));
  }
  const rutas = indice(c, "customer_memory", "memory_autoembed_index").latestDefinition.fields.map((f) => f.path);
  assert.deepEqual(rutas.slice(1), ["metadata.customer_id", "metadata.kind", "metadata.expires_at"]);
});

test("Una segunda ejecución no escribe nada en ninguno de los dos modos", () => {
  for (const env of [{}, ATLAS]) {
    const c = catalogo();
    c.ejecutar(env);
    const antes = structuredClone(c.datos);
    c.escrituras.length = 0;
    c.ejecutar(env);
    assert.deepEqual(c.escrituras, []);
    assert.deepEqual(c.datos, antes);
  }
});

test("Modo, modelo o base no permitidos fallan antes de tocar una colección", () => {
  const c = catalogo();
  assert.throws(() => c.ejecutar({ WELLMART_VECTOR_MODE: "atlas" }), /WELLMART_VECTOR_MODE/);
  assert.throws(() => c.ejecutar({ WELLMART_VECTOR_MODE: "" }), /WELLMART_VECTOR_MODE/);
  assert.throws(() => c.ejecutar({ ...ATLAS, WELLMART_DB: "admin" }), /WELLMART_DB/);
  assert.throws(() => c.ejecutar({ ...ATLAS, WELLMART_DB: "wellmart_pruebas" }), /WELLMART_DB/);
  assert.throws(() => c.ejecutar({ ...ATLAS, WELLMART_DB: "" }), /WELLMART_DB/);
  assert.throws(() => c.ejecutar({ ...ATLAS, WELLMART_AUTOEMBED_MODEL: "voyage-4-nano" }), /voyage-4/);
  assert.deepEqual(c.destinos, []);
  assert.deepEqual(c.escrituras, []);
});

test("En Atlas el validador sigue rechazando vectores de otra dimensión", () => {
  const local = catalogo();
  const atlas = catalogo();
  local.ejecutar({});
  atlas.ejecutar(ATLAS);
  const corto = [0.1, 0.2, 0.3];
  const completo = Array(1024).fill(0.25);
  for (const [nombre, doc] of [["customer_memory", memoria], ["session", sesion]]) {
    assert.equal(cumple(esquemaDe(atlas, nombre), doc(corto)), false);
    assert.equal(cumple(esquemaDe(atlas, nombre), doc(completo)), true);
    assert.equal(cumple(esquemaDe(atlas, nombre), doc()), true);
    assert.equal(cumple(esquemaDe(atlas, nombre), { ...doc(), extra: 1 }), false);
    assert.equal(cumple(esquemaDe(local, nombre), doc(corto)), false);
  }
  assert.equal(cumple(esquemaDe(local, "customer_memory"), memoria()), false);
  assert.equal(cumple(esquemaDe(local, "customer_memory"), memoria(completo)), true);
});

test("En Atlas session_vector_index y memory_vector_index quedan intactos", () => {
  const c = catalogo();
  c.ejecutar({ WELLMART_DB: "wellmart_prueba" });
  const antes = {
    session: structuredClone(indice(c, "session", "session_vector_index")),
    customer_memory: structuredClone(indice(c, "customer_memory", "memory_vector_index")),
  };
  c.escrituras.length = 0;
  c.ejecutar(ATLAS);
  assert.deepEqual(c.escrituras, ["collMod:customer_memory", "session_autoembed_index", "memory_autoembed_index"]);
  assert.deepEqual(indice(c, "session", "session_vector_index"), antes.session);
  assert.deepEqual(indice(c, "customer_memory", "memory_vector_index"), antes.customer_memory);
  assert.deepEqual(nombres(c, "session"), ["session_text_index", "session_vector_index", "session_autoembed_index"]);
  assert.deepEqual(nombres(c, "customer_memory"), ["memory_vector_index", "memory_autoembed_index"]);
  // Si alguien cambió un índice viejo, Atlas tampoco lo corrige ni lo reemplaza.
  indice(c, "session", "session_vector_index").latestDefinition.fields.pop();
  c.escrituras.length = 0;
  c.ejecutar(ATLAS);
  assert.deepEqual(c.escrituras, []);
});

test("Un valor por omisión que Atlas agrega a la definición no reenvía el índice", () => {
  const c = catalogo();
  c.ejecutar(ATLAS);
  indice(c, "session", "session_text_index").latestDefinition.numPartitions = 1;
  c.escrituras.length = 0;
  c.ejecutar(ATLAS);
  assert.deepEqual(c.escrituras, []);
  // Un cambio dentro de lo que el script define sí se corrige.
  delete indice(c, "session", "session_text_index").latestDefinition.mappings.fields.expires_at;
  c.ejecutar(ATLAS);
  assert.deepEqual(c.escrituras, ["update:session_text_index"]);
});

test("En Atlas el usuario de pruebas y las sesiones sin identidad no aprovisionan wellmart", () => {
  const env = { WELLMART_VECTOR_MODE: "atlas_autoembed" };
  for (const usuario of ["wellmart_pruebas", null]) {
    const c = catalogo(usuario);
    assert.throws(() => c.ejecutar(env), /aprovisionamiento/);
    assert.deepEqual(c.escrituras, []);
    assert.deepEqual(c.datos, {});
  }
  const c = catalogo("aprovisionamiento");
  c.ejecutar(env);
  assert.deepEqual(c.destinos, ["wellmart"]);
  assert.ok(indice(c, "customer_memory", "memory_autoembed_index"));
  // En wellmart_prueba la identidad de pruebas sí puede crear la estructura.
  catalogo("wellmart_pruebas").ejecutar(ATLAS);
});
