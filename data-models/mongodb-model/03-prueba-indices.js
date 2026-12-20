// Prueba de humo del modelo: validadores, índices y los tres tipos de búsqueda.
// Trabaja en una base desechable y la borra al terminar. No toca la base "wellmart".
// La base desechable es "wellmart_prueba"; se cambia con WELLMART_PRUEBA_DB.
//
//   mongosh "<uri>" 03-prueba-indices.js
//
// Permisos: basta un usuario con readWrite y dbAdmin sobre la base desechable
// (el rol wellmart_pruebas de 07-usuarios-y-roles.js). No pide permisos sobre el
// clúster.
//
// En local los vectores de la prueba son sintéticos: cada tema ocupa un tramo distinto de
// las 1024 dimensiones. Sirven para comprobar índices y filtros, no la calidad de
// Voyage AI.

const modoPrueba = process.env.WELLMART_VECTOR_MODE ?? "local";
const atlasPrueba = modoPrueba === "atlas_autoembed";
const BASE_DE_PRUEBA = process.env.WELLMART_PRUEBA_DB || "wellmart_prueba";
if (BASE_DE_PRUEBA === "wellmart") throw new Error("La prueba no se ejecuta sobre la base wellmart.");
if (!["local", "atlas_autoembed"].includes(modoPrueba) || (atlasPrueba && BASE_DE_PRUEBA !== "wellmart_prueba")) {
  throw new Error("Modo o base de prueba no permitidos.");
}
process.env.WELLMART_DB = BASE_DE_PRUEBA;
db.getSiblingDB(BASE_DE_PRUEBA).dropDatabase();
load(__dirname + "/01-colecciones-e-indices.js");
load(__dirname + "/02-consultas-busqueda.js");

const prueba = db.getSiblingDB(BASE_DE_PRUEBA);
const TEMAS = { devoluciones: 0, descuentos: 1, producto: 2, envios: 3, pagos: 4 };

function vectorDe(tema, variante) {
  const v = [];
  let norma = 0;
  for (let i = 0; i < 1024; i++) {
    const enTramo = Math.floor(i / 200) === TEMAS[tema];
    const x = (enTramo ? 1 : 0) + 0.05 * Math.sin((i + 1) * (variante + 1));
    v.push(x);
    norma += x * x;
  }
  norma = Math.sqrt(norma);
  return v.map((x) => x / norma);
}

function faq(id, tema, variante, categoria, estado, pregunta, respuesta, extra) {
  const m = Object.assign(
    {
      faq_id: id, category: categoria, subcategory: "prueba", intent: "prueba_" + variante,
      scope: "general", question: pregunta, answer: respuesta,
      keywords: ["prueba"], source: "POL-DEVO-002, sección 3", source_refs: ["POL-DEVO-002#3"],
      locale: "es", is_time_sensitive: false, last_verified: "2026-12-10", status: estado,
    },
    extra || {}
  );
  return {
    _id: id + (m.locale === "en" ? "@en" : ""), content: pregunta + "\n" + respuesta, metadata: m,
    ...(atlasPrueba ? {} : { faq_embedding: vectorDe(tema, variante) }),
  };
}

function seccion(politica, numero, tema, variante, categoria, estado, nombre, titulo, texto, extra) {
  const m = Object.assign(
    {
      policy_id: politica, policy_name: nombre, policy_type: "policy", category: categoria,
      subcategory: "prueba", market: "global", locale: "es", channel: "all",
      last_verified: "2026-12-10", version: NumberInt(1), source: "Dirección de prueba",
      source_type: "official_policy", authority_level: NumberInt(1), is_time_sensitive: false,
      requires_human_escalation: false, status: estado,
      section_number: NumberInt(numero), section_title: titulo,
    },
    extra || {}
  );
  return {
    _id: politica + "#" + numero + (m.locale === "en" ? "@en" : ""),
    content: nombre + "\n" + titulo + "\n" + texto,
    metadata: m,
    ...(atlasPrueba ? {} : { policy_embedding: vectorDe(tema, variante) }),
  };
}

prueba.faq.insertMany([
  faq("FAQ-DEVO-001", "devoluciones", 1, "returns", "activo", "How long do I have to return a product?", "Request a return within 30 calendar days.", { locale: "en" }),
  faq("FAQ-DEVO-001", "devoluciones", 1, "returns", "activo", "¿Cuánto tiempo tengo para devolver un producto?", "Tienes 30 días naturales desde la entrega para solicitar la devolución."),
  faq("FAQ-DEVO-009", "devoluciones", 2, "returns", "activo", "¿Me reembolsan el costo de envío original?", "En una devolución por cambio de opinión no se reembolsa el envío.", { conditions: "Aplica a pedidos con envío a domicilio." }),
  faq("FAQ-DEVO-018", "devoluciones", 3, "returns", "obsoleto", "¿Puedo devolver sin comprobante?", "Esta respuesta ya no está vigente."),
  faq("FAQ-DESC-002", "descuentos", 1, "discounts", "activo", "¿Cómo funciona el código BIENVENIDA?", "Otorga 10 % de descuento en Cuidado corporal, un solo uso por cliente."),
  faq("FAQ-PROD-003", "producto", 1, "product", "activo", "¿A qué huele la crema Luna de Azahar?", "Combina flor de azahar, jazmín y almizcle limpio.", { scope: "producto", product_name: "Luna de Azahar" }),
  faq("FAQ-COMP-006", "pagos", 1, "purchase", "activo", "¿Puedo combinar dos métodos de pago?", "Sí, una tarjeta de regalo con una tarjeta bancaria."),
]);

prueba.policy.insertMany([
  seccion("POL-DEVO-002", 3, "devoluciones", 1, "returns", "active", "Online returns", "Time limit", "Return an online purchase within 30 calendar days.", { locale: "en" }),
  seccion("POL-DEVO-002", 3, "devoluciones", 1, "returns", "active", "Devolución de compras en línea", "Plazo y solicitud", "La devolución de una compra en línea se solicita dentro de los 30 días naturales.", { channel: "online", purchase_origin: "online" }),
  seccion("POL-DEVO-002", 5, "pagos", 2, "returns", "active", "Devolución de compras en línea", "Devoluciones parciales", "En un pedido de varios artículos se pueden regresar solo algunos.", { channel: "online", purchase_origin: "online" }),
  seccion("POL-DEVO-003", 1, "devoluciones", 2, "returns", "active", "Devolución de compras en tienda", "Dónde se entrega", "La devolución de una compra en tienda se entrega en la misma sucursal.", { channel: "store", purchase_origin: "store" }),
  seccion("POL-DEVO-001", 2, "devoluciones", 3, "returns", "active", "Política general de devoluciones", "Condición del producto", "El producto debe conservar al menos el 80 % de su contenido."),
  seccion("POL-DEVO-011", 1, "devoluciones", 4, "returns", "superseded", "Política general de devoluciones (versión 2025)", "Plazo anterior", "Esta versión quedó sustituida."),
  seccion("POL-ENVI-001", 1, "envios", 1, "shipping", "active", "Opciones, destinos y costos de envío", "Tarifas", "El envío estándar tiene una tarifa por país."),
  seccion("POL-INGR-001", 1, "producto", 1, "product_ingredients", "active", "Ingredientes y formulación", "Cuidado corporal", "Las cremas usan ingredientes de grado cosmético.", { product_category: "Cuidado corporal" }),
]);
// Una política sin el campo de canal: vale para todos los canales.
const sinCanal = seccion("POL-DEVO-004", 1, "devoluciones", 5, "returns", "active", "Devolución con recibo de regalo", "Quién puede devolver", "La devolución con recibo de regalo se cambia por otro producto.");
delete sinCanal.metadata.channel;
prueba.policy.insertOne(sinCanal);

let fallos = 0;
let total = 0;
function comprobar(nombre, condicion, detalle) {
  total++;
  if (!condicion) fallos++;
  print((condicion ? "  ok     " : "  FALLA  ") + nombre + (condicion ? "" : "  ->  " + detalle));
}
function ids(cursor) {
  return cursor.toArray().map((x) => x._id);
}
function rechaza(coleccion, doc) {
  try {
    prueba.getCollection(coleccion).insertOne(doc);
    return false;
  } catch (e) {
    return e.code === 121;
  }
}

print("\nValidadores");
const mala = faq("FAQ-DEVO-099", "devoluciones", 9, "returns", "vigente", "¿Pregunta?", "Respuesta.");
comprobar("rechaza una FAQ con un estado que no existe", rechaza("faq", mala), "la aceptó");
const corta = faq("FAQ-DEVO-098", "devoluciones", 9, "returns", "activo", "¿Pregunta?", "Respuesta.");
corta.faq_embedding = [0.1, 0.2, 0.3, 0.4];
comprobar("rechaza un vector que no tiene 1024 dimensiones", rechaza("faq", corta), "lo aceptó");
const sinSeccion = seccion("POL-DEVO-005", 1, "devoluciones", 9, "returns", "active", "Nombre", "Título", "Texto");
delete sinSeccion.metadata.section_number;
comprobar("rechaza una sección de política sin número", rechaza("policy", sinSeccion), "la aceptó");
const claveMal = faq("FAQ-DEVO-097", "devoluciones", 9, "returns", "activo", "¿Pregunta?", "Respuesta.", { categoria: "returns" });
comprobar("rechaza un metadato que no está en el modelo", rechaza("faq", claveMal), "lo aceptó");
const conClase = faq("FAQ-DEVO-096", "devoluciones", 9, "returns", "activo", "¿Pregunta?", "Respuesta.");
conClase._class = "org.springframework.ai.document.Document";
comprobar("rechaza un campo extra en la raíz, como _class", rechaza("faq", conClase), "lo aceptó");
const vacio = faq("FAQ-DEVO-095", "devoluciones", 9, "returns", "activo", "¿Pregunta?", "Respuesta.", { alt_questions: [] });
comprobar("rechaza un arreglo opcional vacío", rechaza("faq", vacio), "lo aceptó");
const sinProducto = faq("FAQ-PROD-099", "producto", 9, "product", "activo", "¿Pregunta?", "Respuesta.", { scope: "producto" });
comprobar("rechaza una FAQ de ámbito producto sin producto", rechaza("faq", sinProducto), "la aceptó");
const productoDeMas = faq("FAQ-PROD-098", "producto", 9, "product", "activo", "¿Pregunta?", "Respuesta.", { product_name: "Luna de Azahar" });
comprobar("rechaza un producto en una FAQ de ámbito general", rechaza("faq", productoDeMas), "la aceptó");
const otraCategoria = seccion("POL-DEVO-006", 1, "devoluciones", 9, "devoluciones", "active", "Nombre", "Título", "Texto");
comprobar("rechaza una política con una categoría fuera del catálogo", rechaza("policy", otraCategoria), "la aceptó");
const sinSufijo = faq("FAQ-DEVO-094", "devoluciones", 7, "returns", "activo", "Return?", "Yes.", { locale: "en" });
sinSufijo._id = sinSufijo.metadata.faq_id;
comprobar("rechaza locale en sin sufijo", rechaza("faq", sinSufijo), "aceptada");
const malIdioma = seccion("POL-DEVO-099", 1, "devoluciones", 8, "returns", "active", "A", "B", "C", { locale: "fr" });
comprobar("rechaza idioma no admitido", rechaza("policy", malIdioma), "aceptada");
for (const [nombre, claves] of [
  ["faq", { "metadata.faq_id": 1, "metadata.locale": 1 }],
  ["policy", { "metadata.policy_id": 1, "metadata.section_number": 1, "metadata.locale": 1 }],
]) {
  const existe = prueba.getCollection(nombre).getIndexes().some(i =>
    i.unique && JSON.stringify(i.key) === JSON.stringify(claves));
  comprobar("unicidad por idioma en " + nombre, existe, "falta el índice compuesto");
}
let duplicada = false;
try {
  const copia = seccion("POL-ENVI-001", 1, "envios", 9, "shipping", "active", "Nombre", "Título", "Texto");
  prueba.policy.insertOne(copia);
} catch (e) {
  duplicada = e.code === 11000;
}
comprobar("rechaza dos documentos para la misma sección", duplicada, "aceptó el duplicado");

// Los documentos recién insertados tardan un momento en llegar a los índices. En
// lugar de una pausa fija, se espera a que los cuatro índices devuelvan todos los
// documentos vigentes.
function esperar(condicion, segundos) {
  for (let i = 0; i < segundos * 2; i++) {
    try {
      if (condicion()) return true;
    } catch (e) {
      // El índice todavía no responde.
    }
    sleep(500);
  }
  return false;
}
const q = atlasPrueba ? "devolución de compras en línea" : vectorDe("devoluciones", 7);
const indicesAlDia = esperar(() => {
  for (const locale of ["es", "en"]) {
    for (const [coleccion, status] of [["faq", "activo"], ["policy", "active"]]) {
      const esperados = prueba.getCollection(coleccion).countDocuments({ "metadata.status": status, "metadata.locale": locale });
      const texto = prueba.getCollection(coleccion).aggregate([
        { $search: { index: coleccion + "_search_index", compound: { filter: filtroDeTexto(coleccion, { locale }) } } },
        { $count: "n" },
      ]).toArray();
      const vector = busquedaSemantica(prueba, coleccion, q, { locale }, 50).toArray();
      if (texto[0]?.n !== esperados || vector.length !== esperados || vector.some(d => d.metadata.locale !== locale)) return false;
    }
  }
  return true;
}, 120);
print("\nÍndices");
comprobar("los cuatro índices de búsqueda tienen todos los documentos vigentes", indicesAlDia, "no se pusieron al día en 120 s");

for (const [col, id] of [["faq", "FAQ-DEVO-001"], ["policy", "POL-DEVO-002#3"]]) {
  for (const locale of ["es", "en"]) {
    const vector = atlasPrueba && locale === "en" ? "return an online purchase" : q;
    for (const [modo, cursor] of [
      ["texto", busquedaTexto(prueba, col, id, { locale }, 10)],
      ["semántica", busquedaSemantica(prueba, col, vector, { locale }, 10)],
      ["híbrida", busquedaHibrida(prueba, col, id, vector, { locale }, 10)],
    ]) {
      const docs = cursor.toArray();
      comprobar([col, locale, modo].join(" "), docs.length > 0 &&
        docs.every(d => d.metadata.locale === locale && d._id.endsWith("@en") === (locale === "en")) &&
        docs.some(d => d._id === id + (locale === "en" ? "@en" : "")), JSON.stringify(docs.map(d => d._id)));
    }
  }
}

print("\nBúsqueda de texto");
let r = ids(busquedaTexto(prueba, "faq", "devoluciones", {}, 5));
comprobar("\"devoluciones\" encuentra \"devolución\"", r.includes("FAQ-DEVO-001") && r.includes("FAQ-DEVO-009"), JSON.stringify(r));
comprobar("no devuelve la FAQ obsoleta", !r.includes("FAQ-DEVO-018"), JSON.stringify(r));
r = ids(busquedaTexto(prueba, "faq", "bienvenida", {}, 5));
comprobar("encuentra un código exacto (BIENVENIDA)", r[0] === "FAQ-DESC-002", JSON.stringify(r));
r = ids(busquedaTexto(prueba, "faq", "faq-comp-006", {}, 5));
comprobar("encuentra una FAQ por su identificador", r[0] === "FAQ-COMP-006", JSON.stringify(r));
r = ids(busquedaTexto(prueba, "faq", "domicilio", {}, 5));
comprobar("busca también en las condiciones", r.includes("FAQ-DEVO-009"), JSON.stringify(r));
r = ids(busquedaTexto(prueba, "policy", "POL-DEVO-002", {}, 5));
comprobar("encuentra una política por su identificador", r.length === 2 && r.every((x) => x.startsWith("POL-DEVO-002#")), JSON.stringify(r));
r = ids(busquedaTexto(prueba, "policy", "pol-devo-002#5", {}, 5));
comprobar("encuentra primero la sección exacta (POL-DEVO-002#5)", r[0] === "POL-DEVO-002#5" && r[1] === "POL-DEVO-002#3", JSON.stringify(r));
r = ids(busquedaTexto(prueba, "policy", "devolución", { channel: "online" }, 10));
comprobar("canal en línea: incluye las de todos los canales y excluye tienda", r.includes("POL-DEVO-002#3") && r.includes("POL-DEVO-001#2") && !r.includes("POL-DEVO-003#1"), JSON.stringify(r));
comprobar("canal en línea: incluye la política sin campo de canal", r.includes("POL-DEVO-004#1"), JSON.stringify(r));
comprobar("no devuelve la política sustituida", !r.includes("POL-DEVO-011#1"), JSON.stringify(r));

print("\nBúsqueda semántica");

r = ids(busquedaSemantica(prueba, "faq", q, {}, 3));
if (!atlasPrueba) comprobar("los más cercanos son del tema consultado", r[0].startsWith("FAQ-DEVO") && r[1].startsWith("FAQ-DEVO"), JSON.stringify(r));
r = ids(busquedaSemantica(prueba, "faq", q, {}, 10));
comprobar("no devuelve la FAQ obsoleta", !r.includes("FAQ-DEVO-018") && r.length === 5, JSON.stringify(r));
r = ids(busquedaSemantica(prueba, "faq", q, { category: "discounts" }, 10));
comprobar("filtra por categoría", r.length === 1 && r[0] === "FAQ-DESC-002", JSON.stringify(r));
r = ids(busquedaSemantica(prueba, "faq", q, { productName: "Luna de Azahar" }, 10));
comprobar("filtra por producto", r.length === 1 && r[0] === "FAQ-PROD-003", JSON.stringify(r));
r = ids(busquedaSemantica(prueba, "policy", q, { channel: "store" }, 10));
comprobar("canal tienda: incluye las de todos los canales y excluye en línea", r.includes("POL-DEVO-003#1") && r.includes("POL-DEVO-001#2") && !r.includes("POL-DEVO-002#3"), JSON.stringify(r));
comprobar("canal tienda: incluye la política sin campo de canal", r.includes("POL-DEVO-004#1"), JSON.stringify(r));
r = ids(busquedaSemantica(prueba, "policy", q, { purchaseOrigin: "online" }, 10));
comprobar("origen en línea: incluye las que no restringen origen", r.includes("POL-DEVO-002#3") && r.includes("POL-DEVO-001#2") && !r.includes("POL-DEVO-003#1"), JSON.stringify(r));
r = ids(busquedaSemantica(prueba, "policy", q, { productCategory: "Hogar" }, 10));
comprobar("categoría de producto: excluye las de otra categoría", !r.includes("POL-INGR-001#1") && r.includes("POL-ENVI-001#1"), JSON.stringify(r));
comprobar("no devuelve la política sustituida", !r.includes("POL-DEVO-011#1"), JSON.stringify(r));

print("\nBúsqueda híbrida");
let h = busquedaHibrida(prueba, "faq", "reembolsan el envío", q, {}, 5).toArray();
if (!atlasPrueba) comprobar("el primero es el que aparece en las dos búsquedas", h[0]._id === "FAQ-DEVO-009" && h[0].origen.texto > 0 && h[0].origen.semantica > 0, JSON.stringify(h.map((x) => [x._id, x.origen])));
comprobar("indica de qué búsqueda viene cada resultado", h.every((x) => x.origen && "texto" in x.origen && "semantica" in x.origen), JSON.stringify(h.map((x) => x.origen)));
comprobar("no devuelve la FAQ obsoleta", !h.map((x) => x._id).includes("FAQ-DEVO-018"), JSON.stringify(h.map((x) => x._id)));
comprobar("no devuelve el vector en los resultados", h.every((x) => !("faq_embedding" in x)), "trae el vector");
h = busquedaHibrida(prueba, "policy", "sucursal", q, { channel: "store" }, 5).toArray();
comprobar("respeta los filtros en las dos búsquedas", h.some(d => d._id === "POL-DEVO-003#1") && !h.map((x) => x._id).includes("POL-DEVO-002#3"), JSON.stringify(h.map((x) => x._id)));

prueba.dropDatabase();
comprobar("borra la base de prueba al terminar", prueba.getCollectionNames().length === 0, "quedaron colecciones");
print("\n" + (fallos === 0 ? "Todas las comprobaciones pasaron (" + total + ")." : fallos + " de " + total + " comprobaciones fallaron."));
if (fallos > 0) quit(1);
