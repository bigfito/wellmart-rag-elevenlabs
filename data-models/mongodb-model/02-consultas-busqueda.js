// Los tres tipos de búsqueda de RF-23 sobre faq y policy: texto, semántica e híbrida.
// Es una biblioteca: define funciones y no ejecuta nada.
//
//   load("02-consultas-busqueda.js")
//   const base = db.getSiblingDB("wellmart")
//   busquedaTexto(base, "faq", "plazo de devolución", { category: "returns" }, 5).toArray()
//
// La aplicación ejecuta estas mismas consultas, las tres como agregaciones propias.
// El filtro de Spring AI 2.1.0 (Filter.Expression) no sabe expresar "el campo no
// existe" ($exists), que los filtros de policy necesitan: se comprobó en el JAR.
//
// filtros (todos opcionales):
//   locale           faq y policy   "es" (por omisión) o "en"
//   category         faq y policy   categoría exacta
//   productName      faq            nombre del producto
//   productCategory  policy         categoría de producto
//   channel          policy         "online" o "store"
//   purchaseOrigin   policy         "online", "store" o "authorized_seller"

const CONFIG = {
  faq: {
    vigente: "activo",
    idCampo: "metadata.faq_id",
    vector: { indice: "faq_vector_index", ruta: "faq_embedding" },
    texto: { indice: "faq_search_index", rutas: ["content", "metadata.keywords", "metadata.conditions",
      "metadata.question", "metadata.alt_questions", "metadata.answer"] },
  },
  policy: {
    vigente: "active",
    idCampo: "metadata.policy_id",
    vector: { indice: "policy_vector_index", ruta: "policy_embedding" },
    texto: { indice: "policy_search_index", rutas: ["content", "metadata.policy_name", "metadata.section_title"] },
  },
};

// Candidatos que examina la búsqueda vectorial antes de quedarse con los mejores.
const CANDIDATOS = 200;
// Resultados que cada búsqueda aporta a la fusión de la híbrida.
const POR_BUSQUEDA = 20;

// Regla de los filtros de policy: una política que no restringe un campo vale para
// cualquier valor. "No restringe" se escribe de dos formas y las dos se aceptan:
//   canal              "all", o el campo ausente
//   origen de compra   el campo ausente
//   categoría de producto   el campo ausente

function idiomaConsulta(filtros) {
  const idioma = filtros?.locale ?? "es";
  if (!["es", "en"].includes(idioma)) throw new Error("locale debe ser es o en.");
  return idioma;
}

function filtroVectorial(coleccion, filtros) {
  const f = filtros || {};
  const y = [{ "metadata.status": CONFIG[coleccion].vigente }, { "metadata.locale": idiomaConsulta(f) }];
  if (f.category) y.push({ "metadata.category": f.category });
  if (coleccion === "faq" && f.productName) y.push({ "metadata.product_name": f.productName });
  if (coleccion === "policy") {
    if (f.productCategory) {
      y.push({ $or: [{ "metadata.product_category": f.productCategory }, { "metadata.product_category": { $exists: false } }] });
    }
    if (f.channel) {
      y.push({ $or: [{ "metadata.channel": { $in: [f.channel, "all"] } }, { "metadata.channel": { $exists: false } }] });
    }
    if (f.purchaseOrigin) {
      y.push({ $or: [{ "metadata.purchase_origin": f.purchaseOrigin }, { "metadata.purchase_origin": { $exists: false } }] });
    }
  }
  return { $and: y };
}

function valorOAusente(ruta, valor) {
  return {
    compound: {
      should: [{ equals: { path: ruta, value: valor } }, { compound: { mustNot: [{ exists: { path: ruta } }] } }],
      minimumShouldMatch: 1,
    },
  };
}

function filtroDeTexto(coleccion, filtros) {
  const f = filtros || {};
  const y = [{ equals: { path: "metadata.status", value: CONFIG[coleccion].vigente } }];
  y.push({ equals: { path: "metadata.locale", value: idiomaConsulta(f) } });
  if (f.category) y.push({ equals: { path: "metadata.category", value: f.category } });
  if (coleccion === "faq" && f.productName) y.push({ equals: { path: "metadata.product_name", value: f.productName } });
  if (coleccion === "policy") {
    if (f.productCategory) y.push(valorOAusente("metadata.product_category", f.productCategory));
    if (f.channel) {
      y.push({
        compound: {
          should: [
            { in: { path: "metadata.channel", value: [f.channel, "all"] } },
            { compound: { mustNot: [{ exists: { path: "metadata.channel" } }] } },
          ],
          minimumShouldMatch: 1,
        },
      });
    }
    if (f.purchaseOrigin) y.push(valorOAusente("metadata.purchase_origin", f.purchaseOrigin));
  }
  return y;
}

// Etapa $search. Busca las palabras en el texto y, además, da prioridad al documento
// cuyo identificador es exactamente lo que se escribió: "FAQ-DEVO-001", "POL-DEVO-002"
// (todas sus secciones) o "POL-DEVO-002#5" (esa sección, primero).
function etapaTexto(coleccion, consulta, filtros) {
  const c = CONFIG[coleccion];
  const rutas = idiomaConsulta(filtros) === "en"
    ? c.texto.rutas.map((value) => ({ value, multi: "en" })) : c.texto.rutas;
  const escrito = consulta.trim().toUpperCase();
  const seccion = coleccion === "policy" ? /^(POL-[A-Z]{3,4}-[0-9]{3})#([0-9]+)$/.exec(escrito) : null;
  const porIdentificador = [
    { equals: { path: c.idCampo, value: seccion ? seccion[1] : escrito, score: { boost: { value: 10 } } } },
  ];
  if (seccion) {
    porIdentificador.push({
      compound: {
        must: [
          { equals: { path: "metadata.policy_id", value: seccion[1] } },
          { equals: { path: "metadata.section_number", value: Number(seccion[2]) } },
        ],
        score: { boost: { value: 20 } },
      },
    });
  }
  return {
    $search: {
      index: c.texto.indice,
      compound: {
        should: [{ text: { query: consulta, path: rutas } }].concat(porIdentificador),
        minimumShouldMatch: 1,
        filter: filtroDeTexto(coleccion, filtros),
      },
    },
  };
}

// Las firmas son las mismas en ambos modos. En atlas_autoembed, vectorConsulta
// es la pregunta en texto plano, sin prefijos. En local es el vector de 1024
// dimensiones calculado como consulta (MODELO-DATOS-MONGODB.md).
const MODO_VECTOR_CONSULTA = process.env.WELLMART_VECTOR_MODE ?? "local";
if (!["local", "atlas_autoembed"].includes(MODO_VECTOR_CONSULTA)) {
  throw new Error("WELLMART_VECTOR_MODE debe ser local o atlas_autoembed.");
}

function etapaVectorial(coleccion, vectorConsulta, filtros, limite) {
  const c = CONFIG[coleccion];
  const etapa = {
    index: c.vector.indice,
    numCandidates: Math.max(CANDIDATOS, limite),
    limit: limite,
    filter: filtroVectorial(coleccion, filtros),
  };
  if (MODO_VECTOR_CONSULTA === "atlas_autoembed") {
    if (typeof vectorConsulta !== "string" || !vectorConsulta.trim()) {
      throw new Error("En atlas_autoembed, vectorConsulta debe ser texto no vacío.");
    }
    etapa.path = "content";
    etapa.query = { text: vectorConsulta.normalize("NFC") };
  } else {
    if (!Array.isArray(vectorConsulta) || vectorConsulta.length !== 1024) {
      throw new Error("En local, vectorConsulta debe ser un vector de 1024 dimensiones.");
    }
    etapa.path = c.vector.ruta;
    etapa.queryVector = vectorConsulta;
  }
  return { $vectorSearch: etapa };
}

function sinVector(coleccion) {
  const p = {};
  p[CONFIG[coleccion].vector.ruta] = 0;
  return p;
}

// 1. Texto: por palabras. No llama a Voyage AI.
function busquedaTexto(base, coleccion, consulta, filtros, limite) {
  return base.getCollection(coleccion).aggregate([
    etapaTexto(coleccion, consulta, filtros),
    { $limit: limite || 5 },
    { $set: { score: { $meta: "searchScore" } } },
    { $project: sinVector(coleccion) },
  ]);
}

// 2. Semántica: por significado.
function busquedaSemantica(base, coleccion, vectorConsulta, filtros, limite) {
  return base.getCollection(coleccion).aggregate([
    etapaVectorial(coleccion, vectorConsulta, filtros, limite || 5),
    { $set: { score: { $meta: "vectorSearchScore" } } },
    { $project: sinVector(coleccion) },
  ]);
}

// 3. Híbrida: fusiona las dos anteriores por posición (reciprocal rank fusion).
// "origen" dice en qué posición quedó el documento en cada búsqueda; 0 significa
// que esa búsqueda no lo devolvió.
function busquedaHibrida(base, coleccion, consulta, vectorConsulta, filtros, limite) {
  // El umbral de RF-08 usa el puntaje semántico, no la posición en la fusión.
  const detalleSemantico = {
    $first: {
      $filter: { input: "$detalle.details", as: "d", cond: { $eq: ["$$d.inputPipelineName", "semantica"] } },
    },
  };
  return base.getCollection(coleccion).aggregate([
    {
      $rankFusion: {
        input: {
          pipelines: {
            semantica: [etapaVectorial(coleccion, vectorConsulta, filtros, POR_BUSQUEDA)],
            texto: [etapaTexto(coleccion, consulta, filtros), { $limit: POR_BUSQUEDA }],
          },
        },
        combination: { weights: { semantica: 1, texto: 1 } },
        scoreDetails: true,
      },
    },
    { $limit: limite || 5 },
    { $set: { score: { $meta: "score" }, detalle: { $meta: "scoreDetails" } } },
    {
      $set: {
        puntajeSemantico: { $let: { vars: { s: detalleSemantico }, in: { $ifNull: ["$$s.value", 0] } } },
        origen: {
          $arrayToObject: {
            $map: { input: "$detalle.details", as: "d", in: { k: "$$d.inputPipelineName", v: { $cond: [{ $isNumber: "$$d.rank" }, "$$d.rank", 0] } } },
          },
        },
      },
    },
    { $project: Object.assign({ detalle: 0 }, sinVector(coleccion)) },
  ]);
}
