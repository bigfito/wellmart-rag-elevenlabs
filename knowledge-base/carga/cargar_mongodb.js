// Carga inicial en Atlas wellmart. Repetible en wellmart_prueba y en modo local.
// Se ejecuta con mongosh dentro del contenedor mongod sin bypassDocumentValidation.

const fs = require("fs");

const NOMBRE_BASE = process.env.WELLMART_DB ?? "wellmart";
const MODO_CARGA = process.env.WELLMART_VECTOR_MODE ?? "local";
if (!["wellmart", "wellmart_prueba"].includes(NOMBRE_BASE) ||
    !["local", "atlas_autoembed"].includes(MODO_CARGA)) {
  throw new Error("Base o modo vectorial no permitido.");
}
const AUTOEMBED_CARGA = MODO_CARGA === "atlas_autoembed";
const RUTA_FAQS = "/tmp/wellmart_carga/faqs.json";
const RUTA_POLICIES = "/tmp/wellmart_carga/policies.json";

const rawFaqs = JSON.parse(fs.readFileSync(RUTA_FAQS, "utf8"));
const rawPolicies = JSON.parse(fs.readFileSync(RUTA_POLICIES, "utf8"));

function aVectorDoble(arr, idDoc) {
  if (!Array.isArray(arr) || arr.length !== 1024) {
    throw new Error("Vector inválido en " + idDoc + ": longitud " + (arr ? arr.length : "null"));
  }
  return arr.map((v) => new Double(Number(v)));
}

function prepararFaqBson(raw) {
  const meta = Object.assign({}, raw.metadata);
  meta.is_time_sensitive = Boolean(meta.is_time_sensitive);
  return {
    _id: String(raw._id),
    content: String(raw.content),
    metadata: meta,
    ...(AUTOEMBED_CARGA ? {} : { faq_embedding: aVectorDoble(raw.faq_embedding, raw._id) }),
  };
}

function prepararPolicyBson(raw) {
  const meta = Object.assign({}, raw.metadata);
  meta.version = NumberInt(meta.version);
  meta.authority_level = NumberInt(meta.authority_level);
  meta.section_number = NumberInt(meta.section_number);
  meta.is_time_sensitive = Boolean(meta.is_time_sensitive);
  meta.requires_human_escalation = Boolean(meta.requires_human_escalation);
  return {
    _id: String(raw._id),
    content: String(raw.content),
    metadata: meta,
    ...(AUTOEMBED_CARGA ? {} : { policy_embedding: aVectorDoble(raw.policy_embedding, raw._id) }),
  };
}

// Validar el lote completo antes de abrir la transacción o depurar documentos.
function comprobarCorpus(documentos, coleccion, cantidad) {
  const ids = new Set();
  const politicas = new Set();
  for (const doc of documentos) {
    const m = doc.metadata;
    if (!["es", "en"].includes(m.locale)) throw new Error("Idioma inválido en " + doc._id);
    const id = coleccion === "faq" ? m.faq_id : m.policy_id + "#" + m.section_number;
    if (doc._id !== id + (m.locale === "en" ? "@en" : "") || ids.has(doc._id)) {
      throw new Error("ID incompatible o duplicado en " + coleccion + ": " + doc._id);
    }
    ids.add(doc._id);
    if (coleccion === "policy") politicas.add(m.policy_id);
  }
  if (ids.size !== cantidad * 2 || (coleccion === "policy" && politicas.size !== 55) ||
      documentos.some(d => !ids.has(d._id.split("@")[0]) || !ids.has(d._id.split("@")[0] + "@en"))) {
    throw new Error("Corpus bilingüe incompleto en " + coleccion);
  }
}

comprobarCorpus(rawFaqs, "faq", 87);
comprobarCorpus(rawPolicies, "policy", 227);
const faqs = rawFaqs.map(prepararFaqBson);
const policies = rawPolicies.map(prepararPolicyBson);

const faqIds = faqs.map((d) => d._id);
const policyIds = policies.map((d) => d._id);

const sesion = db.getMongo().startSession();
const baseSesion = sesion.getDatabase(NOMBRE_BASE);

let coleccionActual = "";
let documentoActual = "";
let faqReemplazados = 0;
let faqInsertados = 0;
let faqEliminados = 0;
let policyReemplazados = 0;
let policyInsertados = 0;
let policyEliminados = 0;

try {
  sesion.startTransaction();

  if (AUTOEMBED_CARGA && NOMBRE_BASE === "wellmart") {
    // Solo altas. Una colisión concurrente de _id debe abortar toda la transacción.
    if (baseSesion.faq.findOne({}, { _id: 1 }) || baseSesion.policy.findOne({}, { _id: 1 })) {
      throw new Error("La carga inicial de Atlas requiere faq y policy vacías.");
    }
    coleccionActual = "faq";
    baseSesion.faq.insertMany(faqs);
    faqInsertados = faqs.length;
    coleccionActual = "policy";
    baseSesion.policy.insertMany(policies);
    policyInsertados = policies.length;
  } else {
    coleccionActual = "faq";
    for (const doc of faqs) {
      documentoActual = doc._id;
      const res = baseSesion.faq.replaceOne({ _id: doc._id, "metadata.locale": doc.metadata.locale }, doc, { upsert: true });
      if (res.upsertedCount > 0) {
        faqInsertados += 1;
      } else {
        faqReemplazados += 1;
      }
    }
    documentoActual = "<depuración de FAQs obsoletas fuera del corpus>";
    const delFaq = baseSesion.faq.deleteMany({ "metadata.locale": { $in: ["es", "en"] }, _id: { $nin: faqIds } });
    faqEliminados = delFaq.deletedCount;

    coleccionActual = "policy";
    for (const doc of policies) {
      documentoActual = doc._id;
      const res = baseSesion.policy.replaceOne({ _id: doc._id, "metadata.locale": doc.metadata.locale }, doc, { upsert: true });
      if (res.upsertedCount > 0) {
        policyInsertados += 1;
      } else {
        policyReemplazados += 1;
      }
    }
    documentoActual = "<depuración de secciones de política fuera del corpus>";
    const delPolicy = baseSesion.policy.deleteMany({ "metadata.locale": { $in: ["es", "en"] }, _id: { $nin: policyIds } });
    policyEliminados = delPolicy.deletedCount;
  }
  sesion.commitTransaction();
} catch (err) {
  try {
    sesion.abortTransaction();
  } catch (_) {
    // ignorar si ya se abortó
  }
  sesion.endSession();
  print("ERROR DE CARGA / VALIDACIÓN (transacción revertida, sin carga a medias):");
  print("  Colección: " + coleccionActual);
  print("  Documento: " + documentoActual);
  if (!AUTOEMBED_CARGA) print("  Motivo: " + err.message);
  if (!AUTOEMBED_CARGA && err.errInfo) {
    print("  Detalle del validador: " + JSON.stringify(err.errInfo, null, 2));
  }
  quit(1);
}

sesion.endSession();

const base = db.getSiblingDB(NOMBRE_BASE);

function sincronizada(nombre, documentos, status, locale) {
  const col = base.getCollection(nombre);
  const activos = documentos.filter(d => d.metadata.locale === locale && d.metadata.status === status);
  const filtro = { "metadata.locale": locale, "metadata.status": status };
  const texto = col.aggregate([
    { $search: { index: nombre + "_search_index", compound: { filter: [
      { equals: { path: "metadata.status", value: status } },
      { equals: { path: "metadata.locale", value: locale } },
    ] } } },
    { $count: "n" },
  ]).toArray();
  if (!activos.length || texto[0]?.n !== activos.length || col.countDocuments(filtro) !== activos.length) return false;
  const campo = nombre + "_embedding";
  const muestra = AUTOEMBED_CARGA
    ? { path: "content", query: { text: locale === "en" ? "returning an online purchase" : "devolución de compras en línea" } }
    : { path: campo, queryVector: activos[0][campo] };
  const resultados = col.aggregate([
    { $vectorSearch: { index: nombre + "_vector_index", ...muestra, numCandidates: 20, limit: 1, filter: filtro } },
    { $project: { "metadata.locale": 1 } },
  ]).toArray();
  return resultados.length === 1 && resultados[0].metadata.locale === locale;
}

function esperarIndicesSincronizados(segundosMax) {
  for (let intento = 0; intento < segundosMax / 2; intento++) {
    sleep(2000);
    const listos = ["faq", "policy"].every(nombre => {
      const indices = base.getCollection(nombre).getSearchIndexes();
      return ["search", "vector"].every(tipo =>
        indices.some(i => i.name === nombre + "_" + tipo + "_index" && i.queryable && i.status === "READY"));
    });
    if (!listos) continue;
    try {
      if (["es", "en"].every(locale => sincronizada("faq", faqs, "activo", locale) &&
          sincronizada("policy", policies, "active", locale))) return true;
    } catch (_) {
      // mongot puede estar procesando la transacción recién confirmada.
    }
  }
  return false;
}

const sincronizados = esperarIndicesSincronizados(180);
if (!sincronizados) {
  print("ERROR: Los cuatro índices de búsqueda no quedaron consultables y sincronizados a tiempo.");
  quit(2);
}

print(
  JSON.stringify(
    {
      database: NOMBRE_BASE,
      faq: {
        total_en_coleccion: base.faq.countDocuments({}),
        insertados: faqInsertados,
        reemplazados: faqReemplazados,
        eliminados: faqEliminados,
      },
      policy: {
        total_en_coleccion: base.policy.countDocuments({}),
        insertados: policyInsertados,
        reemplazados: policyReemplazados,
        eliminados: policyEliminados,
      },
      indices_sincronizados: sincronizados,
    },
    null,
    2
  )
);
