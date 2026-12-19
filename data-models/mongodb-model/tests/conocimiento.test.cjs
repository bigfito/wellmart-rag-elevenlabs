// node --test data-models/mongodb-model/tests/conocimiento.test.cjs
// Ejecuta los dos scripts de mongosh contra un catálogo en memoria, sin red.
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");
const { test } = require("node:test");
const vm = require("node:vm");

const ATLAS = { WELLMART_VECTOR_MODE: "atlas_autoembed", WELLMART_DB: "wellmart_prueba" };

function cargar(archivo, env, objetos = {}) {
  const contexto = { process: { env }, ...objetos };
  vm.runInNewContext(readFileSync(join(__dirname, "..", archivo), "utf8"), contexto, { filename: archivo });
  return contexto;
}

function catalogo(usuario = "wellmart_pruebas") {
  const datos = {};
  const destinos = [];
  const escrituras = [];
  const base = {
    runCommand(comando) {
      assert.deepEqual(structuredClone(comando), { connectionStatus: 1 });
      return { authInfo: { authenticatedUsers: usuario ? [{ user: usuario }] : [] } };
    },
    getCollectionInfos({ name }) {
      return datos[name] ? [{ name, type: "collection", options: datos[name].options }] : [];
    },
    getCollectionNames: () => Object.keys(datos),
    createCollection(nombre, opciones) {
      assert.equal(datos[nombre], undefined);
      escrituras.push(nombre);
      datos[nombre] = { options: structuredClone(opciones), normales: [], busqueda: [] };
    },
    getCollection(nombre) {
      const coleccion = datos[nombre];
      return {
        getIndexes: () => coleccion.normales,
        getSearchIndexes: () => coleccion.busqueda,
        createIndex(key, opciones) {
          escrituras.push(opciones.name);
          coleccion.normales.push(structuredClone({ key, ...opciones }));
        },
        createSearchIndex(name, type, definition) {
          escrituras.push(name);
          coleccion.busqueda.push({ name, type, latestDefinition: structuredClone(definition), queryable: true, status: "READY" });
        },
      };
    },
  };
  function ejecutar(env) {
    const db = { getSiblingDB(nombre) { destinos.push(nombre); return base; } };
    cargar("01-colecciones-e-indices.js", env, { db, print() {}, sleep() { assert.fail("Espera inesperada"); } });
  }
  return { datos, destinos, escrituras, ejecutar };
}

test("Atlas quita únicamente la obligatoriedad de los vectores y conserva filtros e índices", () => {
  const local = catalogo();
  const atlas = catalogo();
  local.ejecutar({});
  atlas.ejecutar(ATLAS);
  assert.deepEqual(local.destinos, ["wellmart"]);
  assert.deepEqual(atlas.destinos, ["wellmart_prueba"]);
  for (const nombre of ["faq", "policy"]) {
    const antes = local.datos[nombre];
    const despues = atlas.datos[nombre];
    const esquema = antes.options.validator.$jsonSchema;
    assert.equal(esquema.required.pop(), nombre + "_embedding");
    assert.deepEqual(esquema.required, ["_id", "content", "metadata"]);
    assert.equal(esquema.additionalProperties, false);
    assert.deepEqual(despues.options, antes.options);
    assert.deepEqual(despues.normales, antes.normales);
    const [vector, texto] = despues.busqueda;
    assert.deepEqual(texto, antes.busqueda[1]);
    assert.equal(texto.latestDefinition.analyzer, "lucene.spanish");
    assert.equal(vector.name, nombre + "_vector_index");
    assert.equal(vector.type, "vectorSearch");
    const [campo, ...filtros] = vector.latestDefinition.fields;
    assert.deepEqual(campo, { type: "autoEmbed", modality: "text", model: "voyage-4", path: "content" });
    const [manual, ...originales] = antes.busqueda[0].latestDefinition.fields;
    assert.deepEqual(manual, { type: "vector", path: nombre + "_embedding", numDimensions: 1024, similarity: "cosine" });
    assert.deepEqual(filtros, originales);
    assert.equal(filtros.length, nombre === "faq" ? 3 : 5);
  }
  assert.equal(atlas.datos.policy.normales[0].unique, true);
});

test("Se pueden repetir ambos modos y completar solo índices ausentes", () => {
  for (const env of [ATLAS, { WELLMART_VECTOR_MODE: "local", WELLMART_DB: "otra_prueba" }]) {
    const c = catalogo();
    c.ejecutar(env);
    c.escrituras.length = 0;
    c.ejecutar(env);
    assert.deepEqual(c.escrituras, []);
    c.datos.faq.busqueda.shift();
    c.datos.policy.normales.shift();
    c.ejecutar(env);
    assert.deepEqual(c.escrituras, ["faq_vector_index", "policy_seccion_unica"]);
  }
});

test("Una incompatibilidad en policy detiene el proceso antes de crear faq", () => {
  for (const alterar of [
    (p) => p.options.validator.$jsonSchema.required.push("policy_embedding"),
    (p) => { p.options.validationAction = "warn"; },
    (p) => { p.normales[0].unique = false; },
    (p) => { p.busqueda[0].latestDefinition.fields[0].path = "policy_embedding"; },
    (p) => { p.busqueda[1].latestDefinition.analyzer = "lucene.english"; },
  ]) {
    const c = catalogo();
    c.ejecutar(ATLAS);
    c.escrituras.length = 0;
    delete c.datos.faq;
    alterar(c.datos.policy);
    assert.throws(() => c.ejecutar(ATLAS), /incompatible/);
    assert.deepEqual(c.escrituras, []);
  }
});

test("Modo, modelo o base no permitidos fallan antes de seleccionar el destino", () => {
  const c = catalogo();
  assert.throws(() => c.ejecutar({ WELLMART_VECTOR_MODE: "atlas" }), /WELLMART_VECTOR_MODE/);
  assert.throws(() => c.ejecutar({ ...ATLAS, WELLMART_DB: "admin" }), /WELLMART_DB/);
  assert.throws(() => c.ejecutar({ ...ATLAS, WELLMART_DB: "" }), /WELLMART_DB/);
  assert.throws(() => c.ejecutar({ ...ATLAS, WELLMART_AUTOEMBED_MODEL: "otro" }), /voyage-4/);
  assert.deepEqual(c.destinos, []);
});

test("En Atlas el usuario de pruebas y las sesiones sin identidad no aprovisionan wellmart", () => {
  const env = { WELLMART_VECTOR_MODE: "atlas_autoembed" };
  for (const usuario of ["wellmart_pruebas", null]) {
    const c = catalogo(usuario);
    assert.throws(() => c.ejecutar(env), /aprovisionamiento/);
    assert.deepEqual(c.escrituras, []);
  }
  const c = catalogo("aprovisionamiento");
  c.ejecutar(env);
  assert.deepEqual(c.destinos, ["wellmart"]);
});

const base = { getCollection: () => ({ aggregate: (pipeline) => structuredClone(pipeline) }) };
const consultas = (env) => cargar("02-consultas-busqueda.js", env);
const pregunta = "devolucio\u0301n";
const vector = Array(1024).fill(0.25);

for (const nombre of ["faq", "policy"]) {
  test(nombre + " conserva filtros, ramas, pesos, proyección y puntajes en ambos modos", () => {
    const local = consultas({});
    const atlas = consultas(ATLAS);
    const filtros = { category: "returns", productName: "A", channel: "online", purchaseOrigin: "online", productCategory: "B" };
    const texto = (modo) => modo.busquedaTexto(base, nombre, pregunta, filtros, 3);
    assert.deepEqual(texto(atlas), texto(local));
    const [primera] = local.busquedaSemantica(base, nombre, vector, filtros, 3);
    const manual = primera.$vectorSearch;
    assert.deepEqual(manual.queryVector, vector);
    assert.equal(manual.path, nombre + "_embedding");
    assert.ok(!("query" in manual));
    const [etapa] = atlas.busquedaSemantica(base, nombre, pregunta, filtros, 225);
    const automatica = etapa.$vectorSearch;
    assert.equal(automatica.index, nombre + "_vector_index");
    assert.equal(automatica.path, "content");
    assert.equal(automatica.numCandidates, 225);
    assert.deepEqual(automatica.query, { text: "devolución" });
    assert.ok(!("queryVector" in automatica));
    assert.deepEqual(automatica.filter, manual.filter);
    assert.equal(manual.filter.$and.length, nombre === "faq" ? 3 : 5);

    const hibrida = atlas.busquedaHibrida(base, nombre, "palabras", pregunta, filtros, 3);
    const fusion = hibrida[0].$rankFusion;
    const ramas = fusion.input.pipelines;
    assert.deepEqual(ramas.semantica, [{ $vectorSearch: { ...automatica, limit: 20, numCandidates: 200 } }]);
    assert.equal(ramas.texto[0].$search.compound.should[0].text.query, "palabras");
    assert.deepEqual(fusion.combination.weights, { semantica: 1, texto: 1 });
    assert.equal(fusion.scoreDetails, true);
    assert.deepEqual(hibrida[3].$set.puntajeSemantico.$let.in, { $ifNull: ["$$s.value", 0] });
    assert.deepEqual(hibrida.at(-1).$project, { detalle: 0, [nombre + "_embedding"]: 0 });
    const original = local.busquedaHibrida(base, nombre, "palabras", vector, filtros, 3);
    assert.deepEqual(original[0].$rankFusion.input.pipelines.semantica[0].$vectorSearch.queryVector, vector);
    assert.deepEqual(hibrida.slice(1), original.slice(1));
  });
}

test("No se mezclan texto y vectores ni se aceptan consultas automáticas vacías", () => {
  assert.throws(() => consultas({ WELLMART_VECTOR_MODE: "otro" }), /WELLMART_VECTOR_MODE/);
  for (const invalida of [vector, "", "   ", null, { text: "otro" }]) {
    assert.throws(() => consultas(ATLAS).busquedaHibrida(base, "faq", pregunta, invalida), /texto no vacío/);
  }
  assert.throws(() => consultas({}).busquedaSemantica(base, "faq", pregunta), /1024/);
});
