// Colecciones, validadores e índices de la base de conocimiento de Wellmart ROC.
// Se puede ejecutar más de una vez: no borra documentos.
//
//   mongosh "<uri>" 01-colecciones-e-indices.js
//
// La base se toma de la variable de entorno WELLMART_DB (por omisión, "wellmart").
// WELLMART_VECTOR_MODE=atlas_autoembed delega la vectorización de content a Atlas.
// Se comprueban ambas colecciones antes de crear lo que falte.

const MODO_VECTOR = process.env.WELLMART_VECTOR_MODE ?? "local";
if (!["local", "atlas_autoembed"].includes(MODO_VECTOR)) {
  throw new Error("WELLMART_VECTOR_MODE debe ser local o atlas_autoembed.");
}
const AUTO_EMBED = MODO_VECTOR === "atlas_autoembed";
const MODELO_AUTO_EMBED = process.env.WELLMART_AUTOEMBED_MODEL ?? "voyage-4";
const NOMBRE_BASE = process.env.WELLMART_DB ?? "wellmart";
if (AUTO_EMBED && !["wellmart", "wellmart_prueba"].includes(NOMBRE_BASE)) {
  throw new Error("WELLMART_DB debe ser wellmart o wellmart_prueba en Atlas.");
}
if (AUTO_EMBED && MODELO_AUTO_EMBED !== "voyage-4") {
  throw new Error("WELLMART_AUTOEMBED_MODEL solo admite voyage-4.");
}
const base = db.getSiblingDB(NOMBRE_BASE);
if (AUTO_EMBED && NOMBRE_BASE === "wellmart") {
  const usuarios = base.runCommand({ connectionStatus: 1 }).authInfo?.authenticatedUsers;
  if (!usuarios?.length || usuarios.some((u) => u.user === "wellmart_pruebas")) {
    throw new Error("Se requiere una identidad de aprovisionamiento para wellmart.");
  }
}

// voyage-4-nano, en local y en la demo, a 1024 dimensiones. Si cambia, hay que volver a calcular todos los vectores y recrear los dos
// índices vectoriales.
const DIMENSIONES = 1024;
const FECHA = "^[0-9]{4}-[0-9]{2}-[0-9]{2}$";

// Los validadores son cerrados: "additionalProperties: false" rechaza un campo que
// no esté en la lista, por ejemplo una clave de metadatos mal escrita o el campo
// "_class" que agrega MongoTemplate. Un campo opcional sin valor no se escribe:
// por eso un texto opcional no puede ir vacío ni un arreglo opcional sin elementos.
const texto = { bsonType: "string", minLength: 1 };
const listaDeTextos = { bsonType: "array", minItems: 1, items: texto };

// Las 15 categorías del catálogo de políticas (docs/reglas-politicas.md, sección 30).
const CATEGORIAS_DE_POLITICA = [
  "returns", "shipping", "orders", "payments", "gift_cards", "discounts", "loyalty",
  "product_ingredients", "product_safety", "product_availability", "customer_care",
  "privacy", "security", "terms", "accessibility",
];

const vector = {
  bsonType: "array",
  minItems: DIMENSIONES,
  maxItems: DIMENSIONES,
  items: { bsonType: "double" },
  description: "Vector de " + DIMENSIONES + " dimensiones calculado con Voyage AI",
};

// ---------------------------------------------------------------- faq

const validadorFaq = {
  $jsonSchema: {
    bsonType: "object",
    required: AUTO_EMBED ? ["_id", "content", "metadata"] : ["_id", "content", "metadata", "faq_embedding"],
    additionalProperties: false,
    properties: {
      _id: { bsonType: "string", pattern: "^FAQ-(PROD|COMP|DEVO|DESC|FIDE)-[0-9]{3}$" },
      content: { bsonType: "string", minLength: 1 },
      faq_embedding: vector,
      metadata: {
        bsonType: "object",
        required: [
          "faq_id", "category", "subcategory", "intent", "scope", "question", "answer",
          "keywords", "source", "locale", "is_time_sensitive", "last_verified", "status",
        ],
        additionalProperties: false,
        properties: {
          faq_id: { bsonType: "string", pattern: "^FAQ-(PROD|COMP|DEVO|DESC|FIDE)-[0-9]{3}$" },
          category: { enum: ["product", "purchase", "returns", "discounts", "loyalty"] },
          subcategory: texto,
          intent: { bsonType: "string", pattern: "^[a-z0-9_]+$" },
          scope: { enum: ["general", "categoría", "producto"] },
          product_name: texto,
          question: texto,
          alt_questions: listaDeTextos,
          answer: texto,
          conditions: texto,
          keywords: listaDeTextos,
          source: texto,
          source_refs: listaDeTextos,
          locale: { enum: ["es"] },
          is_time_sensitive: { bsonType: "bool" },
          last_verified: { bsonType: "string", pattern: FECHA },
          status: { enum: ["activo", "revisión", "obsoleto"] },
        },
        // El producto se indica solo cuando el ámbito es "producto", y entonces es obligatorio.
        oneOf: [
          { properties: { scope: { enum: ["producto"] } }, required: ["product_name"] },
          { properties: { scope: { enum: ["general", "categoría"] } }, not: { required: ["product_name"] } },
        ],
      },
    },
  },
};

// ---------------------------------------------------------------- policy

const validadorPolicy = {
  $jsonSchema: {
    bsonType: "object",
    required: AUTO_EMBED ? ["_id", "content", "metadata"] : ["_id", "content", "metadata", "policy_embedding"],
    additionalProperties: false,
    properties: {
      _id: { bsonType: "string", pattern: "^POL-[A-Z]{3,4}-[0-9]{3}#[0-9]+$" },
      content: { bsonType: "string", minLength: 1 },
      policy_embedding: vector,
      metadata: {
        bsonType: "object",
        required: [
          "policy_id", "policy_name", "policy_type", "category", "market", "locale",
          "last_verified", "version", "source", "source_type", "authority_level",
          "is_time_sensitive", "requires_human_escalation", "status",
          "section_number", "section_title",
        ],
        additionalProperties: false,
        properties: {
          policy_id: { bsonType: "string", pattern: "^POL-[A-Z]{3,4}-[0-9]{3}$" },
          policy_name: texto,
          policy_type: { enum: ["policy", "terms", "promotion", "operational"] },
          category: { enum: CATEGORIAS_DE_POLITICA },
          subcategory: texto,
          market: { enum: ["global"] },
          locale: { enum: ["es"] },
          channel: { enum: ["online", "store", "all"] },
          customer_type: texto,
          purchase_origin: { enum: ["online", "store", "authorized_seller"] },
          product_category: texto,
          effective_date: { bsonType: "string", pattern: FECHA },
          expiration_date: { bsonType: "string", pattern: FECHA },
          last_verified: { bsonType: "string", pattern: FECHA },
          version: { bsonType: "int", minimum: 1 },
          supersedes: { bsonType: "string", pattern: "^POL-[A-Z]{3,4}-[0-9]{3}$" },
          source: texto,
          source_type: { enum: ["official_policy"] },
          authority_level: { bsonType: "int", minimum: 1, maximum: 4 },
          is_time_sensitive: { bsonType: "bool" },
          requires_human_escalation: { bsonType: "bool" },
          related_policy_ids: listaDeTextos,
          related_faq_ids: listaDeTextos,
          status: { enum: ["active", "under_review", "expired", "superseded", "archived"] },
          section_number: { bsonType: "int", minimum: 1 },
          section_title: texto,
        },
      },
    },
  },
};

function campoVectorial(ruta) {
  return AUTO_EMBED
    ? { type: "autoEmbed", modality: "text", path: "content", model: MODELO_AUTO_EMBED }
    : { type: "vector", path: ruta, numDimensions: DIMENSIONES, similarity: "cosine" };
}

// Un campo de filtro del índice vectorial solo sirve para filtrar antes de comparar
// vectores. Las rutas llevan el prefijo "metadata." porque así guarda Spring AI
// los metadatos.
const vectorFaq = {
  fields: [
    campoVectorial("faq_embedding"),
    { type: "filter", path: "metadata.status" },
    { type: "filter", path: "metadata.category" },
    { type: "filter", path: "metadata.product_name" },
  ],
};

const vectorPolicy = {
  fields: [
    campoVectorial("policy_embedding"),
    { type: "filter", path: "metadata.status" },
    { type: "filter", path: "metadata.category" },
    { type: "filter", path: "metadata.product_category" },
    { type: "filter", path: "metadata.channel" },
    { type: "filter", path: "metadata.purchase_origin" },
  ],
};

// Texto en español: "devoluciones" encuentra "devolución". Los campos "token"
// son valores exactos, para filtrar y para buscar un identificador completo.
// En policy, section_number permite encontrar una sección exacta: "POL-DEVO-002#5".
const textoFaq = {
  analyzer: "lucene.spanish",
  searchAnalyzer: "lucene.spanish",
  mappings: {
    dynamic: false,
    fields: {
      content: { type: "string" },
      metadata: {
        type: "document",
        fields: {
          conditions: { type: "string" },
          keywords: { type: "string" },
          faq_id: { type: "token" },
          status: { type: "token" },
          category: { type: "token" },
          product_name: { type: "token" },
        },
      },
    },
  },
};

const textoPolicy = {
  analyzer: "lucene.spanish",
  searchAnalyzer: "lucene.spanish",
  mappings: {
    dynamic: false,
    fields: {
      content: { type: "string" },
      metadata: {
        type: "document",
        fields: {
          policy_id: { type: "token" },
          section_number: { type: "number" },
          status: { type: "token" },
          category: { type: "token" },
          product_category: { type: "token" },
          channel: { type: "token" },
          purchase_origin: { type: "token" },
        },
      },
    },
  },
};

const colecciones = [
  {
    nombre: "faq", validador: validadorFaq,
    indices: [
      { key: { "metadata.status": 1, "metadata.category": 1 }, name: "faq_estado_categoria" },
      { key: { "metadata.source_refs": 1 }, name: "faq_fuentes" },
    ],
    busqueda: [
      { name: "faq_vector_index", type: "vectorSearch", definition: vectorFaq },
      { name: "faq_text_index", type: "search", definition: textoFaq },
    ],
  },
  {
    nombre: "policy", validador: validadorPolicy,
    indices: [
      { key: { "metadata.policy_id": 1, "metadata.section_number": 1 }, name: "policy_seccion_unica", unique: true },
      { key: { "metadata.status": 1, "metadata.category": 1 }, name: "policy_estado_categoria" },
    ],
    busqueda: [
      { name: "policy_vector_index", type: "vectorSearch", definition: vectorPolicy },
      { name: "policy_text_index", type: "search", definition: textoPolicy },
    ],
  },
];

// El orden de las propiedades de un esquema no importa. El de las claves de
// un índice compuesto sí, por eso esas claves se comparan por separado.
function mismaDefinicion(actual, esperada) {
  if (actual === esperada) return true;
  if (!actual || !esperada || typeof actual !== "object" || typeof esperada !== "object") return false;
  const claves = Object.keys(esperada);
  return Array.isArray(actual) === Array.isArray(esperada) && Object.keys(actual).length === claves.length
    && claves.every((k) => mismaDefinicion(actual[k], esperada[k]));
}

function indicesPendientes(nombre, indices, existentes) {
  return indices.filter((indice) => {
    const clave = JSON.stringify(indice.key);
    const actual = existentes.find((i) => i.name === indice.name || JSON.stringify(i.key) === clave);
    if (!actual) return true;
    if (actual.name !== indice.name || JSON.stringify(actual.key) !== clave
        || Boolean(actual.unique) !== Boolean(indice.unique) || actual.sparse || actual.partialFilterExpression
        || actual.collation || actual.hidden || actual.expireAfterSeconds !== undefined) {
      throw new Error("Índice incompatible en " + nombre + ": " + indice.name);
    }
    return false;
  });
}

function indicesBusquedaPendientes(nombre, busqueda, existentes) {
  return busqueda.filter((indice) => {
    const actual = existentes.find((i) => i.name === indice.name);
    if (!actual) return true;
    if (actual.status === "FAILED" || actual.status === "DELETING" || (actual.type && actual.type !== indice.type)
        || !mismaDefinicion(actual.latestDefinition, indice.definition)) {
      throw new Error("Índice de búsqueda incompatible en " + nombre + ": " + indice.name);
    }
    return false;
  });
}

function cambiosPendientes(modelo) {
  const { nombre, validador, indices, busqueda } = modelo;
  const info = base.getCollectionInfos({ name: nombre })[0];
  if (!info) return { ...modelo, crear: true };
  const opciones = info.options;
  if (info.type !== "collection" || opciones.capped || opciones.collation || !mismaDefinicion(opciones.validator, validador)
      || (opciones.validationLevel ?? "strict") !== "strict" || (opciones.validationAction ?? "error") !== "error") {
    throw new Error("Colección incompatible en " + NOMBRE_BASE + "." + nombre + ". Revisa el validador y el modo vectorial.");
  }
  const coleccion = base.getCollection(nombre);
  return {
    nombre,
    indices: indicesPendientes(nombre, indices, coleccion.getIndexes()),
    busqueda: indicesBusquedaPendientes(nombre, busqueda, coleccion.getSearchIndexes()),
  };
}

function asegurarColeccion({ nombre, crear, validador, indices, busqueda }) {
  if (crear) {
    base.createCollection(nombre, { validator: validador, validationLevel: "strict", validationAction: "error" });
  }
  const coleccion = base.getCollection(nombre);
  for (const { key, ...opciones } of indices) {
    coleccion.createIndex(key, opciones);
  }
  for (const indice of busqueda) {
    coleccion.createSearchIndex(indice.name, indice.type, indice.definition);
  }
}

// Validar las dos colecciones antes de la primera escritura, incluso si falta faq.
const pendientes = [];
for (const modelo of colecciones) pendientes.push(cambiosPendientes(modelo));
for (const cambio of pendientes) asegurarColeccion(cambio);

// Los índices se construyen en segundo plano. Otros índices no cuentan para la espera.
function esperarIndices(segundos) {
  for (let i = 0; i < segundos / 2; i++) {
    let listos = true;
    for (const { nombre, busqueda } of colecciones) {
      const indices = base.getCollection(nombre).getSearchIndexes();
      for (const { name } of busqueda) {
        const actual = indices.find((x) => x.name === name);
        if (actual?.status === "FAILED") throw new Error("Falló la creación del índice " + name);
        if (!actual?.queryable || actual.status !== "READY") listos = false;
      }
    }
    if (listos) return true;
    sleep(2000);
  }
  return false;
}

const listos = esperarIndices(180);
print("Base: " + NOMBRE_BASE);
print("Colecciones: " + base.getCollectionNames().filter((n) => ["faq", "policy"].includes(n)).sort().join(", "));
print("Índices de búsqueda consultables: " + (listos ? "sí" : "todavía no; vuelve a revisar con getSearchIndexes()"));
