// Script de verificación ejecutado con mongosh dentro del contenedor mongod.
// Lee el destino seleccionado y utiliza directamente 02-consultas-busqueda.js.

const fs = require("fs");

load("/tmp/wellmart_verif/02-consultas-busqueda.js");

const NOMBRE_BASE = process.env.WELLMART_DB ?? "wellmart";
const MODO_CARGA = process.env.WELLMART_VECTOR_MODE ?? "local";
if (!["wellmart", "wellmart_prueba"].includes(NOMBRE_BASE) ||
    !["local", "atlas_autoembed"].includes(MODO_CARGA)) {
  throw new Error("Base o modo vectorial no permitido.");
}
const AUTOEMBED_CARGA = MODO_CARGA === "atlas_autoembed";
const base = db.getSiblingDB(NOMBRE_BASE);

const entrada = JSON.parse(fs.readFileSync("/tmp/wellmart_verif/entrada_verificacion.json", "utf8"));

const locale = idiomaConsulta(entrada);
const filtroIdioma = { "metadata.locale": locale };

// La verificación comprueba el resultado real sin ocultar cruces con un filtro posterior.
function comprobarResultados(docs) {
  for (const d of docs) {
    if (d.metadata.locale !== locale || d._id.endsWith("@en") !== (locale === "en")) {
      throw new Error("Resultado de otro idioma en " + locale + ": " + d._id);
    }
  }
  return docs;
}

function aVectorDoble(arr) {
  return arr.map((v) => new Double(Number(v)));
}

// ------------------------------------------------------------------
// a) Conteos y estados en MongoDB
// ------------------------------------------------------------------
const totalFaq = base.faq.countDocuments(filtroIdioma);
const totalPolicy = base.policy.countDocuments(filtroIdioma);

const estadosFaq = base.faq
  .aggregate([{ $match: filtroIdioma }, { $group: { _id: "$metadata.status", count: { $sum: 1 } } }])
  .toArray();
const mapaEstadosFaq = {};
for (const r of estadosFaq) mapaEstadosFaq[r._id] = r.count;

const estadosPolicy = base.policy
  .aggregate([{ $match: filtroIdioma }, { $group: { _id: "$metadata.status", count: { $sum: 1 } } }])
  .toArray();
const mapaEstadosPolicy = {};
for (const r of estadosPolicy) mapaEstadosPolicy[r._id] = r.count;

const conteoFaqPorCategoria = {};
for (const r of base.faq
  .aggregate([{ $match: filtroIdioma }, { $group: { _id: "$metadata.category", count: { $sum: 1 } } }])
  .toArray()) {
  conteoFaqPorCategoria[r._id] = r.count;
}

const conteoSeccionesPorPolitica = {};
for (const r of base.policy
  .aggregate([{ $match: filtroIdioma }, { $group: { _id: "$metadata.policy_id", count: { $sum: 1 } } }])
  .toArray()) {
  conteoSeccionesPorPolitica[r._id] = r.count;
}

// ------------------------------------------------------------------
// b) Vectores: 1024 dimensiones, todos BSON double, norma L2 en [0.999, 1.001]
// ------------------------------------------------------------------
function auditarVectores(nombreCol, campoVec) {
  if (AUTOEMBED_CARGA) {
    const obsoletos = base.getCollection(nombreCol).countDocuments({
      ...filtroIdioma,
      $or: [{ faq_embedding: { $exists: true } }, { policy_embedding: { $exists: true } }],
    });
    return { vectores_manuales: obsoletos };
  }
  const noDouble = base
    .getCollection(nombreCol)
    .aggregate([
      { $match: filtroIdioma },
      {
        $project: {
          tam: { $cond: [{ $isArray: "$" + campoVec }, { $size: "$" + campoVec }, -1] },
          tieneNoDouble: {
            $cond: [
              { $isArray: "$" + campoVec },
              {
                $anyElementTrue: {
                  $map: {
                    input: "$" + campoVec,
                    as: "v",
                    in: { $ne: [{ $type: "$$v" }, "double"] },
                  },
                },
              },
              true,
            ],
          },
        },
      },
      {
        $match: {
          $or: [{ tam: { $ne: 1024 } }, { tieneNoDouble: true }],
        },
      },
    ])
    .toArray();

  let minNorma = Infinity;
  let maxNorma = -Infinity;
  const fueraDeNorma = [];
  const cursor = base.getCollection(nombreCol).find(filtroIdioma, { [campoVec]: 1 });
  for (const doc of cursor) {
    const vec = doc[campoVec];
    if (!Array.isArray(vec) || vec.length !== 1024) {
      fueraDeNorma.push({ _id: doc._id, motivo: "longitud != 1024" });
      continue;
    }
    let suma = 0;
    for (let i = 0; i < vec.length; i++) {
      const val = Number(vec[i]);
      suma += val * val;
    }
    const norma = Math.sqrt(suma);
    if (norma < minNorma) minNorma = norma;
    if (norma > maxNorma) maxNorma = norma;
    if (!(norma >= 0.999 && norma <= 1.001)) {
      fueraDeNorma.push({ _id: doc._id, norma: norma });
    }
  }

  return {
    errores_tipo_o_tamano: noDouble.map((d) => d._id),
    fuera_de_norma: fueraDeNorma,
    min_norma: minNorma,
    max_norma: maxNorma,
  };
}

const vectoresFaq = auditarVectores("faq", "faq_embedding");
const vectoresPolicy = auditarVectores("policy", "policy_embedding");

// ------------------------------------------------------------------
// c) Tipos BSON estrictos y ausencia de opcionales vacíos / null / [] / campos extra
// ------------------------------------------------------------------
const erroresTiposFaqBson = base.faq
  .aggregate([
    { $match: filtroIdioma },
    {
      $project: {
        tsType: { $type: "$metadata.is_time_sensitive" },
      },
    },
    { $match: { tsType: { $ne: "bool" } } },
  ])
  .toArray()
  .map((d) => d._id);

const erroresTiposPolicyBson = base.policy
  .aggregate([
    { $match: filtroIdioma },
    {
      $project: {
        verType: { $type: "$metadata.version" },
        authType: { $type: "$metadata.authority_level" },
        secType: { $type: "$metadata.section_number" },
        tsType: { $type: "$metadata.is_time_sensitive" },
        escType: { $type: "$metadata.requires_human_escalation" },
      },
    },
    {
      $match: {
        $or: [
          { verType: { $ne: "int" } },
          { authType: { $ne: "int" } },
          { secType: { $ne: "int" } },
          { tsType: { $ne: "bool" } },
          { escType: { $ne: "bool" } },
        ],
      },
    },
  ])
  .toArray()
  .map((d) => d._id);

const CAMPOS_RAIZ_FAQ = new Set(["_id", "content", "metadata", "faq_embedding"]);
const CAMPOS_META_FAQ = new Set([
  "faq_id",
  "category",
  "subcategory",
  "intent",
  "scope",
  "product_name",
  "question",
  "alt_questions",
  "answer",
  "conditions",
  "keywords",
  "source",
  "source_refs",
  "locale",
  "is_time_sensitive",
  "last_verified",
  "status",
]);

const CAMPOS_RAIZ_POLICY = new Set(["_id", "content", "metadata", "policy_embedding"]);
const CAMPOS_META_POLICY = new Set([
  "policy_id",
  "policy_name",
  "policy_type",
  "category",
  "subcategory",
  "market",
  "locale",
  "channel",
  "customer_type",
  "purchase_origin",
  "product_category",
  "effective_date",
  "expiration_date",
  "last_verified",
  "version",
  "supersedes",
  "source",
  "source_type",
  "authority_level",
  "is_time_sensitive",
  "requires_human_escalation",
  "related_policy_ids",
  "related_faq_ids",
  "status",
  "section_number",
  "section_title",
]);

function auditarCamposVaciosOExtra(nombreCol, campoVecPropio, camposRaiz, camposMeta) {
  const problemas = [];
  const proyeccion = {};
  proyeccion[campoVecPropio] = 0;
  const docs = base.getCollection(nombreCol).find(filtroIdioma, proyeccion).toArray();
  for (const doc of docs) {
    // Verificar también claves raíz con proyección completa sobre una consulta ligera de claves
    for (const k of Object.keys(doc)) {
      if (!camposRaiz.has(k)) {
        problemas.push({ _id: doc._id, campo: k, motivo: "campo raíz no permitido" });
      }
    }
    const meta = doc.metadata || {};
    for (const [k, v] of Object.entries(meta)) {
      if (!camposMeta.has(k)) {
        problemas.push({ _id: doc._id, campo: "metadata." + k, motivo: "campo metadata no permitido" });
      }
      if (v === null || v === undefined) {
        problemas.push({ _id: doc._id, campo: "metadata." + k, motivo: "valor null/undefined" });
      } else if (typeof v === "string" && v.trim() === "") {
        problemas.push({ _id: doc._id, campo: "metadata." + k, motivo: "cadena vacía" });
      } else if (Array.isArray(v)) {
        if (v.length === 0) {
          problemas.push({ _id: doc._id, campo: "metadata." + k, motivo: "arreglo vacío" });
        }
        for (const elem of v) {
          if (typeof elem !== "string" || elem.trim() === "") {
            problemas.push({
              _id: doc._id,
              campo: "metadata." + k,
              motivo: "elemento vacío o no texto en arreglo",
            });
          }
        }
      }
    }
  }
  return problemas;
}

const problemasCamposFaq = auditarCamposVaciosOExtra("faq", "faq_embedding", CAMPOS_RAIZ_FAQ, CAMPOS_META_FAQ);
const problemasCamposPolicy = auditarCamposVaciosOExtra("policy", "policy_embedding", CAMPOS_RAIZ_POLICY, CAMPOS_META_POLICY);

// ------------------------------------------------------------------
// d) y e) y j) Exportar todos los documentos sin el vector (content + metadata)
//    para que el verificador compruebe relaciones bidireccionales, fidelidad y repetibilidad
// ------------------------------------------------------------------
const todosFaqsSinVector = base.faq
  .find(filtroIdioma, { faq_embedding: 0 })
  .sort({ _id: 1 })
  .toArray();
const todosPoliciesSinVector = base.policy
  .find(filtroIdioma, { policy_embedding: 0 })
  .sort({ _id: 1 })
  .toArray();

// ------------------------------------------------------------------
// f) Índices de búsqueda: esperar a que los cuatro estén en READY y consultables
// ------------------------------------------------------------------
const INDICES_ESPERADOS = [
  { collection: "faq", name: "faq_vector_index", type: "vectorSearch" },
  { collection: "faq", name: "faq_search_index", type: "search" },
  { collection: "policy", name: "policy_vector_index", type: "vectorSearch" },
  { collection: "policy", name: "policy_search_index", type: "search" },
];
const TIEMPO_MAX_INDICES_MS = 120 * 1000;
const INTERVALO_INDICES_MS = 1000;

function leerEstadoIndices() {
  return ["faq", "policy"].flatMap((collection) =>
    base.getCollection(collection).getSearchIndexes().map((i) => ({
      collection,
      name: i.name,
      type: i.type,
      status: i.status,
      queryable: i.queryable === true,
      ...(i.type === "vectorSearch"
        ? { fields: i.latestDefinition?.fields ?? [] }
        : { mappings: i.latestDefinition?.mappings }),
    }))
  );
}

function cuatroIndicesListos(lista) {
  return INDICES_ESPERADOS.every((esp) =>
    lista.some(
      (i) =>
        i.collection === esp.collection &&
        i.name === esp.name &&
        i.type === esp.type &&
        i.status === "READY" &&
        i.queryable === true
    )
  );
}

const inicioEsperaIndices = Date.now();
let todosLosIndices = [];
let ultimoErrorIndices = null;
let indicesListos = false;

while (true) {
  try {
    todosLosIndices = leerEstadoIndices();
    ultimoErrorIndices = null;
    if (cuatroIndicesListos(todosLosIndices)) {
      indicesListos = true;
      break;
    }
  } catch (err) {
    ultimoErrorIndices = err && err.message ? err.message : String(err);
  }
  if (Date.now() - inicioEsperaIndices >= TIEMPO_MAX_INDICES_MS) {
    break;
  }
  sleep(INTERVALO_INDICES_MS);
}

if (!indicesListos) {
  const segEspera = ((Date.now() - inicioEsperaIndices) / 1000).toFixed(1);
  print(
    "ERROR [f]: Tiempo de espera agotado (" +
      segEspera +
      " s / límite " +
      TIEMPO_MAX_INDICES_MS / 1000 +
      " s) esperando a que los cuatro índices de búsqueda estén en READY y consultables."
  );
  if (ultimoErrorIndices && !AUTOEMBED_CARGA) {
    print("  Último error al consultar getSearchIndexes(): " + ultimoErrorIndices);
  }
  print("  Estado de cada índice al agotarse el tiempo:");
  for (const esp of INDICES_ESPERADOS) {
    const encontrado = todosLosIndices.find(
      (i) => i.collection === esp.collection && i.name === esp.name
    );
    if (!encontrado) {
      print("    - " + esp.collection + "." + esp.name + " (" + esp.type + "): NO ENCONTRADO");
    } else {
      print(
        "    - " +
          encontrado.collection +
          "." +
          encontrado.name +
          " (" +
          encontrado.type +
          "): status=" +
          encontrado.status +
          ", queryable=" +
          encontrado.queryable
      );
    }
  }
  const adicionales = todosLosIndices.filter(
    (i) => !INDICES_ESPERADOS.some((e) => e.collection === i.collection && e.name === i.name)
  );
  for (const ext of adicionales) {
    print(
      "    - [adicional] " +
        ext.collection +
        "." +
        ext.name +
        " (" +
        ext.type +
        "): status=" +
        ext.status +
        ", queryable=" +
        ext.queryable
    );
  }
  quit(1);
}

// ------------------------------------------------------------------
// g) Las 10 preguntas con las 3 funciones de 02-consultas-busqueda.js
//    (incluye medición de latencias por modo para MDB-04)
// ------------------------------------------------------------------
const resultadosPreguntas = [];
const tiemposTextoMs = [];
const tiemposSemanticaMs = [];
const tiemposHibridaMs = [];

function medirMs(fn) {
  const t0 = Date.now();
  const res = fn();
  return { res: res, ms: Date.now() - t0 };
}

for (const item of entrada.preguntas) {
  const q = item.pregunta;
  const vec = AUTOEMBED_CARGA ? q : aVectorDoble(item.vector);

  const mTxt = medirMs(() => ({
    faq: busquedaTexto(base, "faq", q, { locale }, 3).toArray(),
    policy: busquedaTexto(base, "policy", q, { locale }, 3).toArray(),
  }));
  tiemposTextoMs.push(mTxt.ms);

  const mSem = medirMs(() => ({
    faq: busquedaSemantica(base, "faq", vec, { locale }, 3).toArray(),
    policy: busquedaSemantica(base, "policy", vec, { locale }, 3).toArray(),
  }));
  tiemposSemanticaMs.push(mSem.ms);

  const mHib = medirMs(() => ({
    faq: busquedaHibrida(base, "faq", q, vec, { locale }, 3).toArray(),
    policy: busquedaHibrida(base, "policy", q, vec, { locale }, 3).toArray(),
  }));
  tiemposHibridaMs.push(mHib.ms);

  const mapRes = (arr) =>
    comprobarResultados(arr).map((d) => ({
      _id: d._id,
      status: d.metadata ? d.metadata.status : null,
      score: d.score,
    }));

  resultadosPreguntas.push({
    numero: item.numero,
    pregunta: q,
    esperados: item.esperados,
    latencia_ms: { texto: mTxt.ms, semantica: mSem.ms, hibrida: mHib.ms },
    texto: { faq: mapRes(mTxt.res.faq), policy: mapRes(mTxt.res.policy) },
    semantica: { faq: mapRes(mSem.res.faq), policy: mapRes(mSem.res.policy) },
    hibrida: { faq: mapRes(mHib.res.faq), policy: mapRes(mHib.res.policy) },
  });
}

function resumenTiempos(arr) {
  if (!arr.length) return { promedio_ms: 0, max_ms: 0 };
  const suma = arr.reduce((a, b) => a + b, 0);
  return {
    promedio_ms: Number((suma / arr.length).toFixed(2)),
    max_ms: Math.max(...arr),
  };
}

// ------------------------------------------------------------------
// h) Búsqueda exacta
// ------------------------------------------------------------------
const exactaBienvenida = comprobarResultados(busquedaTexto(base, "faq", "BIENVENIDA", { locale }, 3)
  .toArray())
  .map((d) => ({ _id: d._id, status: d.metadata.status, score: d.score }));

const exactaPolDevo002 = comprobarResultados(busquedaTexto(base, "policy", "POL-DEVO-002", { locale }, 3)
  .toArray())
  .map((d) => ({
    _id: d._id,
    policy_id: d.metadata.policy_id,
    status: d.metadata.status,
    score: d.score,
  }));

// ------------------------------------------------------------------
// i) Vigencia: comprobar documentos no vigentes cargados y que no aparecen al buscarlos
// ------------------------------------------------------------------
const sondasNoVigentes = [];
for (const sonda of entrada.sondas_no_vigentes) {
  const col = sonda.coleccion;
  const q = sonda.consulta;
  const vec = AUTOEMBED_CARGA ? q : aVectorDoble(sonda.vector);

  const rTxt = busquedaTexto(base, col, q, { locale }, 10).toArray();
  const rSem = busquedaSemantica(base, col, vec, { locale }, 10).toArray();
  const rHib = busquedaHibrida(base, col, q, vec, { locale }, 10).toArray();

  const mapIds = (arr) => comprobarResultados(arr).map((d) => ({ _id: d._id, status: d.metadata.status }));
  sondasNoVigentes.push({
    objetivo: sonda.objetivo,
    coleccion: col,
    consulta: q,
    texto: mapIds(rTxt),
    semantica: mapIds(rSem),
    hibrida: mapIds(rHib),
  });
}

// ------------------------------------------------------------------
// k) Efectividad de filtros sobre el corpus real (MDB-04)
// ------------------------------------------------------------------
const qDevo = entrada.preguntas[0];
const vDevo = AUTOEMBED_CARGA ? qDevo.pregunta : aVectorDoble(qDevo.vector);
const qProd = entrada.preguntas[5];
const vProd = AUTOEMBED_CARGA ? qProd.pregunta : aVectorDoble(qProd.vector);

function resumirDocsFiltro(arr) {
  return comprobarResultados(arr).map((d) => ({
    _id: d._id,
    status: d.metadata.status,
    category: d.metadata.category || null,
    product_name: d.metadata.product_name || null,
    channel: d.metadata.channel || null,
    purchase_origin: d.metadata.purchase_origin || null,
    product_category: d.metadata.product_category || null,
  }));
}

function probarFiltroEnTresModos(nombre, coleccion, consultaTexto, vector, filtros, limite) {
  return {
    nombre: nombre,
    coleccion: coleccion,
    filtros: filtros,
    texto: resumirDocsFiltro(busquedaTexto(base, coleccion, consultaTexto, { ...filtros, locale }, limite).toArray()),
    semantica: resumirDocsFiltro(busquedaSemantica(base, coleccion, vector, { ...filtros, locale }, limite).toArray()),
    hibrida: resumirDocsFiltro(busquedaHibrida(base, coleccion, consultaTexto, vector, { ...filtros, locale }, limite).toArray()),
  };
}

const pruebasFiltrosReales = [
  probarFiltroEnTresModos("faq_category_returns", "faq", locale === "en" ? "return window" : "devolución plazo", vDevo, { category: "returns" }, 10),
  probarFiltroEnTresModos("faq_product_luna_azahar", "faq", locale === "en" ? "cream orange blossom scent" : "crema aroma azahar", vProd, { productName: "Luna de Azahar" }, 10),
  probarFiltroEnTresModos("policy_channel_online", "policy", locale === "en" ? "order return" : "devolución pedido", vDevo, { channel: "online" }, 15),
  probarFiltroEnTresModos("policy_channel_store", "policy", locale === "en" ? "in-store return" : "devolución tienda", vDevo, { channel: "store" }, 15),
  probarFiltroEnTresModos("policy_origin_online", "policy", locale === "en" ? "purchase return" : "devolución compra", vDevo, { purchaseOrigin: "online" }, 15),
  probarFiltroEnTresModos("policy_product_category_cuidado", "policy", locale === "en" ? "body care cream ingredients" : "ingredientes crema cuidado", vProd, { productCategory: "Cuidado corporal" }, 15),
];

const salida = {
  database: NOMBRE_BASE,
  locale,
  totales: { faq: base.faq.countDocuments({}), policy: base.policy.countDocuments({}) },
  vector_mode: MODO_CARGA,
  conteos: {
    total_faq: totalFaq,
    total_policy: totalPolicy,
    estados_faq: mapaEstadosFaq,
    estados_policy: mapaEstadosPolicy,
    faq_por_categoria: conteoFaqPorCategoria,
    secciones_por_politica: conteoSeccionesPorPolitica,
  },
  vectores: {
    faq: vectoresFaq,
    policy: vectoresPolicy,
  },
  tipos_y_campos: {
    errores_bson_faq: erroresTiposFaqBson,
    errores_bson_policy: erroresTiposPolicyBson,
    problemas_campos_faq: problemasCamposFaq,
    problemas_campos_policy: problemasCamposPolicy,
  },
  indices: todosLosIndices,
  busquedas_10: resultadosPreguntas,
  rendimiento_busqueda: {
    num_candidates_vector: CANDIDATOS,
    por_busqueda_hibrida: POR_BUSQUEDA,
    latencia_par_faq_policy_ms: {
      texto: resumenTiempos(tiemposTextoMs),
      semantica: resumenTiempos(tiemposSemanticaMs),
      hibrida: resumenTiempos(tiemposHibridaMs),
    },
  },
  pruebas_filtros_reales: pruebasFiltrosReales,
  busqueda_exacta: {
    bienvenida_faq: exactaBienvenida,
    pol_devo_002_policy: exactaPolDevo002,
  },
  sondas_no_vigentes: sondasNoVigentes,
  documentos: {
    faq: todosFaqsSinVector,
    policy: todosPoliciesSinVector,
  },
};

fs.writeFileSync("/tmp/wellmart_verif/salida_verificacion.json", JSON.stringify(salida), "utf8");
print("OK_VERIFICACION_MONGOSH");
