// node --test knowledge-base/carga/tests/carga.test.js
const { test } = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const path = require("node:path");

const atlas = "atlas_autoembed";
const consulta = "devolución de compras en línea";
const cargar = fs.readFileSync(path.join(__dirname, "../cargar_mongodb.js"), "utf8");
const verificar = fs.readFileSync(path.join(__dirname, "../verificar_mongodb.js"), "utf8");
const consultas = fs.readFileSync(path.join(__dirname, "../../../data-models/mongodb-model/02-consultas-busqueda.js"), "utf8");

function simular(modo, nombre, existente, vacio = false) {
  const datos = { cambios: [], etapas: [], escrituras: [], bases: [], pausas: 0 };
  const vector = modo === atlas ? {} : { vector: Array(1024).fill(1) };
  const entrada = {
    preguntas: Array.from({ length: 10 }, (_, numero) => ({ numero, pregunta: "pregunta " + numero, ...vector })),
    sondas_no_vigentes: [{ coleccion: "policy", consulta: "contenido anterior", ...vector }],
  };
  function coleccion(col) {
    return {
      findOne: () => existente === col ? { _id: "anterior" } : null,
      insertMany: docs => { datos.cambios.push("insertar"); datos.escrituras.push(...docs); },
      replaceOne: (_, doc) => {
        datos.cambios.push("reemplazar");
        datos.escrituras.push(doc);
        return { upsertedCount: 0 };
      },
      deleteMany: () => { datos.cambios.push("borrar"); return { deletedCount: 0 }; },
      countDocuments: filtro => filtro.$or ? 0 : 1,
      getSearchIndexes: () => [
        { name: col + "_text_index", type: "search", status: "READY", queryable: true },
        { name: col + "_vector_index", type: "vectorSearch", status: "READY", queryable: true,
          latestDefinition: { fields: [{ type: "autoEmbed", path: "content", modality: "text", model: "voyage-4" }] } },
      ],
      find: () => Object.assign([], { sort() { return this; }, toArray: () => [] }),
      aggregate: etapas => {
        datos.etapas.push(etapas[0]);
        return { toArray: () => {
          if (etapas[1]?.$count) return [{ n: 1 }];
          if (etapas[0].$vectorSearch && !vacio) return [{ _id: "x", metadata: {} }];
          return [];
        } };
      },
    };
  }
  const base = { faq: coleccion("faq"), policy: coleccion("policy"), getCollection: col => base[col] };
  function destino(n) { datos.bases.push(n); return base; }
  const sesion = {
    getDatabase: destino,
    startTransaction() {}, endSession() {},
    commitTransaction: () => datos.cambios.push("confirmar"),
    abortTransaction: () => datos.cambios.push("abortar"),
  };
  const archivos = {
    readFileSync(ruta) {
      if (ruta === "/tmp/wellmart_verif/entrada_verificacion.json") return JSON.stringify(entrada);
      const col = ruta === "/tmp/wellmart_carga/faqs.json" ? "faq" : "policy";
      return JSON.stringify([{ _id: col, content: "texto", metadata: {}, [col + "_embedding"]: vector.vector }]);
    },
    writeFileSync(ruta, contenido) {
      assert.equal(ruta, "/tmp/wellmart_verif/salida_verificacion.json");
      datos.salida = JSON.parse(contenido);
    },
  };
  const contexto = vm.createContext({
    process: { env: { WELLMART_VECTOR_MODE: modo, WELLMART_DB: nombre } },
    require: () => archivos, print() {}, quit: codigo => { throw Error("salir " + codigo); },
    db: { getMongo: () => ({ startSession: () => sesion }), getSiblingDB: destino },
    load: ruta => {
      assert.equal(ruta, "/tmp/wellmart_verif/02-consultas-busqueda.js");
      vm.runInContext(consultas, contexto);
    },
    sleep: () => datos.pausas++, NumberInt: Number, Double: modo === atlas ? undefined : Number,
  });
  datos.ejecutar = script => vm.runInContext(script, contexto);
  return datos;
}

for (const [modo, nombre] of [[atlas, "wellmart"], [atlas, "wellmart_prueba"], ["local", "wellmart"]]) {
  test("carga " + modo + " en " + nombre, () => {
    const datos = simular(modo, nombre);
    datos.ejecutar(cargar);
    assert.deepEqual(datos.bases, [nombre, nombre]);
    assert.deepEqual(datos.cambios, modo === atlas && nombre === "wellmart"
      ? ["insertar", "insertar", "confirmar"]
      : ["reemplazar", "borrar", "reemplazar", "borrar", "confirmar"]);
    for (const doc of datos.escrituras) {
      assert.equal(Object.hasOwn(doc, doc._id + "_embedding"), modo === "local");
    }
    const sondas = datos.etapas.filter(e => e.$vectorSearch).map(e => e.$vectorSearch);
    assert.equal(sondas.length, 2);
    for (const s of sondas) {
      assert.equal(s.query?.text, modo === atlas ? consulta : undefined);
      assert.equal(s.queryVector?.length, modo === atlas ? undefined : 1024);
      assert.equal(s.path, modo === atlas ? "content" : s.index.split("_")[0] + "_embedding");
    }
  });

  test("02 real con preguntas, vigencia, códigos y filtros " + modo + " en " + nombre, () => {
    const datos = simular(modo, nombre);
    datos.ejecutar(verificar);
    assert.deepEqual(datos.bases, [nombre]);
    assert.equal(datos.salida.database, nombre);
    assert.equal(datos.salida.busquedas_10.length, 10);
    assert.equal(datos.salida.pruebas_filtros_reales.length, 6);
    if (modo === atlas) {
      assert.equal(datos.salida.vectores.faq.vectores_manuales, 0);
      assert.equal(datos.salida.indices[1].fields[0].model, "voyage-4");
    }
    for (const codigo of ["BIENVENIDA", "POL-DEVO-002"]) {
      assert.ok(datos.etapas.some(e => e.$search && JSON.stringify(e).includes(codigo)));
    }
    const directas = datos.etapas.filter(e => e.$vectorSearch).map(e => e.$vectorSearch);
    const hibridas = datos.etapas.filter(e => e.$rankFusion)
      .map(e => e.$rankFusion.input.pipelines.semantica[0].$vectorSearch);
    for (const lista of [directas, hibridas]) {
      assert.equal(lista.length, 27);
      for (const v of lista) {
        if (modo === atlas) {
          assert.equal(v.path, "content");
          assert.match(v.query.text, /^(pregunta [0-9]|contenido anterior)$/);
          assert.ok(!("queryVector" in v));
        } else {
          assert.equal(v.queryVector.length, 1024);
          assert.ok(!("query" in v));
        }
      }
    }
  });
}

test("Atlas protege ambas colecciones y rechaza otros destinos", () => {
  for (const col of ["faq", "policy"]) {
    const datos = simular(atlas, "wellmart", col);
    assert.throws(() => datos.ejecutar(cargar), /salir 1/);
    assert.deepEqual(datos.cambios, ["abortar"]);
  }
  for (const script of [cargar, verificar]) {
    const datos = simular(atlas, "otra");
    assert.throws(() => datos.ejecutar(script), /no permitido/);
    assert.deepEqual(datos.bases, []);
  }
});

test("READY con sonda vacía no confirma la sincronización", () => {
  const datos = simular(atlas, "wellmart", null, true);
  assert.throws(() => datos.ejecutar(cargar), /salir 2/);
  assert.ok(datos.pausas > 2);
});
