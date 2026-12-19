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
      const res = baseSesion.faq.replaceOne({ _id: doc._id }, doc, { upsert: true });
      if (res.upsertedCount > 0) {
        faqInsertados += 1;
      } else {
        faqReemplazados += 1;
      }
    }
    documentoActual = "<depuración de FAQs obsoletas fuera de PDF>";
    const delFaq = baseSesion.faq.deleteMany({ _id: { $nin: faqIds } });
    faqEliminados = delFaq.deletedCount;

    coleccionActual = "policy";
    for (const doc of policies) {
      documentoActual = doc._id;
      const res = baseSesion.policy.replaceOne({ _id: doc._id }, doc, { upsert: true });
      if (res.upsertedCount > 0) {
        policyInsertados += 1;
      } else {
        policyReemplazados += 1;
      }
    }
    documentoActual = "<depuración de secciones de política fuera de PDF>";
    const delPolicy = baseSesion.policy.deleteMany({ _id: { $nin: policyIds } });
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

function sondaVectorial(campo, muestra) {
  return AUTOEMBED_CARGA
    ? { path: "content", query: { text: "devolución de compras en línea" } }
    : { path: campo, queryVector: muestra };
}

function esperarIndicesSincronizados(segundosMax) {
  const esperadosFaqActivos = base.faq.countDocuments({ "metadata.status": "activo" });
  const esperadosPolicyActivos = base.policy.countDocuments({ "metadata.status": "active" });
  const vectorMuestraFaq = faqs[0].faq_embedding;
  const vectorMuestraPolicy = policies[0].policy_embedding;

  // Breve pausa inicial para que mongot consuma el oplog de la transacción recién confirmada.
  sleep(2000);

  for (let intento = 0; intento < segundosMax / 2; intento++) {
    const idxFaq = base.faq.getSearchIndexes();
    const idxPol = base.policy.getSearchIndexes();
    const todos = [...idxFaq, ...idxPol];
    const indicesListos =
      todos.length === 4 && todos.every((x) => x.queryable === true && x.status === "READY");

    if (indicesListos) {
      try {
        const txtFaq = base.faq
          .aggregate([
            {
              $search: {
                index: "faq_text_index",
                equals: { path: "metadata.status", value: "activo" },
              },
            },
            { $count: "n" },
          ])
          .toArray();
        const txtPol = base.policy
          .aggregate([
            {
              $search: {
                index: "policy_text_index",
                equals: { path: "metadata.status", value: "active" },
              },
            },
            { $count: "n" },
          ])
          .toArray();
        const vecFaq = base.faq
          .aggregate([
            {
              $vectorSearch: {
                index: "faq_vector_index",
                ...sondaVectorial("faq_embedding", vectorMuestraFaq),
                numCandidates: 20,
                limit: 1,
                filter: { "metadata.status": "activo" },
              },
            },
          ])
          .toArray();
        const vecPol = base.policy
          .aggregate([
            {
              $vectorSearch: {
                index: "policy_vector_index",
                ...sondaVectorial("policy_embedding", vectorMuestraPolicy),
                numCandidates: 20,
                limit: 1,
                filter: { "metadata.status": "active" },
              },
            },
          ])
          .toArray();

        const nFaq = txtFaq.length > 0 ? txtFaq[0].n : 0;
        const nPol = txtPol.length > 0 ? txtPol[0].n : 0;

        if (
          nFaq === esperadosFaqActivos &&
          nPol === esperadosPolicyActivos &&
          vecFaq.length >= 1 &&
          vecPol.length >= 1
        ) {
          return true;
        }
      } catch (_) {
        // Si el índice aún se está inicializando en mongot, reintentar.
      }
    }
    sleep(2000);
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
