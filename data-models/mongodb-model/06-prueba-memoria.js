// Prueba de humo de la memoria: validadores, bitácora, caducidad y memoria de cliente.
// Trabaja en una base desechable y la borra al terminar. No toca la base "wellmart".
// La base desechable es "wellmart_prueba"; se cambia con WELLMART_PRUEBA_DB.
//
//   mongosh "<uri>" 06-prueba-memoria.js
//
// Permisos: basta un usuario con readWrite y dbAdmin sobre la base desechable
// (el rol wellmart_pruebas de 07-usuarios-y-roles.js).
//
// Tarda cerca de un minuto: espera a que MongoDB borre por sí solo un documento caducado.
// Los vectores son sintéticos; comprueban el índice y el filtro, no a Voyage AI.

const BASE_DE_PRUEBA_M = process.env.WELLMART_PRUEBA_DB || "wellmart_prueba";
if (BASE_DE_PRUEBA_M === "wellmart") throw new Error("La prueba no se ejecuta sobre la base wellmart.");
process.env.WELLMART_DB = BASE_DE_PRUEBA_M;
db.getSiblingDB(BASE_DE_PRUEBA_M).dropDatabase();
load(__dirname + "/04-memoria-colecciones-e-indices.js");
load(__dirname + "/05-consultas-memoria.js");

const pm = db.getSiblingDB(BASE_DE_PRUEBA_M);
const TEMAS_M = { devolucion: 0, envio: 1, producto: 2 };

function vectorTema(tema, variante) {
  const v = [];
  let norma = 0;
  for (let i = 0; i < 1024; i++) {
    const x = (Math.floor(i / 300) === TEMAS_M[tema] ? 1 : 0) + 0.05 * Math.sin((i + 1) * (variante + 1));
    v.push(x);
    norma += x * x;
  }
  norma = Math.sqrt(norma);
  return v.map((x) => x / norma);
}

let fallosM = 0;
let totalM = 0;
function comprobarM(nombre, condicion, detalle) {
  totalM++;
  if (!condicion) fallosM++;
  print((condicion ? "  ok     " : "  FALLA  ") + nombre + (condicion ? "" : "  ->  " + detalle));
}
function codigoDe(operacion) {
  try {
    operacion();
    return 0;
  } catch (e) {
    return e.code || (e.writeErrors && e.writeErrors[0] && e.writeErrors[0].code) || -1;
  }
}
// Espera a que se cumpla una condición, en lugar de una pausa fija.
function esperarM(condicion, segundos) {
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
function evento(id, tipo, texto, extra) {
  return Object.assign({ id: id, messageType: tipo, text: texto, payload: { parts: [{ type: "text", text: texto }] } }, extra || {});
}

// Un documento ya caducado, para comprobar al final que MongoDB lo borra solo.
const ayer = new Date(Date.now() - 24 * 60 * 60 * 1000);
pm.session.insertOne({ _id: "s-caducada", created_at: ayer, expires_at: ayer, event_version: largo(1), last_seq: largo(1), metadata: { principal_name: "ana.operadora" } });
pm.session_event.insertOne({ _id: "e-caducado", session_id: "s-caducada", seq: largo(1), timestamp: ayer, event_type: "MESSAGE", message_type: "USER", message_content: "mensaje viejo", payload: {}, metadata: {}, expires_at: ayer });
const inicioTtl = Date.now();

print("\nValidadores");
comprobarM("rechaza una conversación sin operador", codigoDe(() => pm.session.insertOne({ _id: "s-mala", created_at: new Date(), expires_at: new Date(), event_version: largo(0), last_seq: largo(0), metadata: {} })) === 121, "la aceptó");
comprobarM("rechaza un evento con un tipo de mensaje que no existe", codigoDe(() => pm.session_event.insertOne({ _id: "e-malo", session_id: "s1", seq: largo(99), timestamp: new Date(), event_type: "MESSAGE", message_type: "ROBOT", payload: {}, metadata: {}, expires_at: new Date() })) === 121, "lo aceptó");
const base1 = { customer_id: largo(7), session_id: "s1", approved_by: "ana.operadora", approved_at: new Date(), last_used_at: new Date(), expires_at: new Date(Date.now() + 1e9) };
comprobarM("rechaza un dato de cliente sin clave", codigoDe(() => pm.customer_memory.insertOne({ _id: "m-malo-1", content: "x", metadata: Object.assign({ kind: "fact" }, base1), memory_embedding: vectorTema("envio", 1) })) === 121, "lo aceptó");
comprobarM("rechaza un resumen con clave", codigoDe(() => pm.customer_memory.insertOne({ _id: "m-malo-2", content: "x", metadata: Object.assign({ kind: "summary", key: "algo" }, base1), memory_embedding: vectorTema("envio", 1) })) === 121, "lo aceptó");
comprobarM("rechaza una memoria sin operador que la apruebe", codigoDe(() => { const m = Object.assign({ kind: "summary" }, base1); delete m.approved_by; pm.customer_memory.insertOne({ _id: "m-malo-3", content: "x", metadata: m, memory_embedding: vectorTema("envio", 1) }); }) === 121, "la aceptó");
comprobarM("rechaza un vector que no tiene 1024 dimensiones", codigoDe(() => pm.customer_memory.insertOne({ _id: "m-malo-4", content: "x", metadata: Object.assign({ kind: "summary" }, base1), memory_embedding: [0.1, 0.2] })) === 121, "lo aceptó");
comprobarM("rechaza una memoria con un dato de contacto u otro campo fuera del modelo", codigoDe(() => pm.customer_memory.insertOne({ _id: "m-malo-5", content: "x", metadata: Object.assign({ kind: "summary", email: "ana@correo.demo" }, base1), memory_embedding: vectorTema("envio", 1) })) === 121, "la aceptó");
comprobarM("rechaza un número de cliente que no es positivo", codigoDe(() => pm.customer_memory.insertOne({ _id: "m-malo-6", content: "x", metadata: Object.assign({ kind: "summary" }, base1, { customer_id: largo(0) }), memory_embedding: vectorTema("envio", 1) })) === 121, "lo aceptó");
comprobarM("rechaza un número de cliente que no es entero de 64 bits", codigoDe(() => pm.session.insertOne({ _id: "s-mala-2", created_at: new Date(), expires_at: new Date(), event_version: largo(0), last_seq: largo(0), metadata: { principal_name: "ana.operadora", customer_id: NumberInt(7) } })) === 121, "lo aceptó");
comprobarM("rechaza un paso del rastro con un estado que no existe", codigoDe(() => pm.session_event.insertOne({ _id: "e-malo-2", session_id: "s1", seq: largo(98), timestamp: new Date(), event_type: "MESSAGE", message_type: "ASSISTANT", payload: {}, metadata: { steps: [{ step: "order_tool", at: new Date(), status: "quizá" }] }, expires_at: new Date() })) === 121, "lo aceptó");
comprobarM("acepta en un evento las marcas que agrega Spring AI", codigoDe(() => pm.session_event.insertOne({ _id: "e-marca", session_id: "s-otra", seq: largo(1), timestamp: new Date(), event_type: "MESSAGE", message_type: "USER", payload: {}, metadata: { marca_de_spring_ai: true }, expires_at: new Date(Date.now() + 1e9) })) === 0, "lo rechazó");

print("\nConversación actual (corto plazo)");
crearSesion(pm, "s1", "ana.operadora", 7);
crearSesion(pm, "s2", "ana.operadora", 8);
crearSesion(pm, "s3", "luis.operador");
comprobarM("una consulta general no lleva cliente", !("customer_id" in pm.session.findOne({ _id: "s3" }).metadata), "tiene cliente");
const rastro = {
  turn_id: "t1",
  search_type: "hybrid",
  sources: ["POL-ENVI-004#1"],
  retrieved: [
    { id: "POL-ENVI-004#1", collection: "policy", rank_text: NumberInt(1), rank_semantic: NumberInt(2), status: "active", last_verified: "2026-12-10" },
    { id: "FAQ-COMP-011", collection: "faq", rank_text: NumberInt(0), rank_semantic: NumberInt(1), status: "activo", last_verified: "2026-12-10" },
  ],
  steps: [
    { step: "short_term_memory", at: new Date(), status: "empty", count: NumberInt(0) },
    { step: "order_tool", at: new Date(), status: "ok", count: NumberInt(1), detail: "Pedido WM-••16: 1 pedido encontrado" },
    { step: "knowledge_search", at: new Date(), status: "ok", count: NumberInt(2) },
    { step: "validity_check", at: new Date(), status: "ok", detail: "Fuentes vigentes, verificadas el 2026-12-10" },
  ],
  escalation: { required: false },
};
let ok = agregarEventos(pm, "s1", [evento("e1", "USER", "¿Dónde está el pedido WM-0016?", { metadata: { turn_id: "t1" } }), evento("e2", "ASSISTANT", "Va retrasado; la entrega estimada ya venció.", { metadata: rastro })], 0);
const e1Antes = pm.session_event.findOne({ _id: "e1" });
comprobarM("agrega un turno y sube la versión", ok && Number(pm.session.findOne({ _id: "s1" }).event_version) === 1, "no escribió");
ok = agregarEventos(pm, "s1", [evento("e3", "USER", "escritura con versión vieja")], 0);
comprobarM("rechaza una escritura con versión vieja y no escribe nada", ok === false && pm.session_event.countDocuments({ session_id: "s1" }) === 2, "escribió");
ok = agregarEventos(pm, "s1", [evento("e3", "USER", "¿Y puedo pedir el reembolso?"), evento("e4", "ASSISTANT", "Sí, si la paquetería confirma el extravío.")], 1);
const orden = pm.session_event.find({ session_id: "s1" }).sort({ seq: 1 }).toArray().map((e) => Number(e.seq));
comprobarM("los eventos quedan numerados en orden", ok && JSON.stringify(orden) === "[1,2,3,4]", JSON.stringify(orden));
comprobarM("no admite dos eventos con el mismo orden", codigoDe(() => pm.session_event.insertOne({ _id: "e-dup", session_id: "s1", seq: largo(2), timestamp: new Date(), event_type: "MESSAGE", payload: {}, metadata: {}, expires_at: new Date(Date.now() + 1e9) })) === 11000, "lo aceptó");
const vista = ultimosEventos(pm, "s1", 3).map((e) => e._id);
comprobarM("devuelve los últimos eventos, del más antiguo al más reciente", JSON.stringify(vista) === '["e2","e3","e4"]', JSON.stringify(vista));
const s1 = pm.session.findOne({ _id: "s1" });
const dias = (s1.expires_at - new Date()) / 86400000;
comprobarM("la conversación caduca 30 días después del último mensaje", dias > 29.9 && dias <= 30, dias.toFixed(2) + " días");
comprobarM("todos sus eventos caducan el mismo día", pm.session_event.countDocuments({ session_id: "s1", expires_at: s1.expires_at }) === 4 && pm.session_event.countDocuments({ session_id: "s1" }) === 4, "fechas distintas");
const e1Despues = pm.session_event.findOne({ _id: "e1" });
const soloCaducidad = e1Despues.expires_at > e1Antes.expires_at;
delete e1Antes.expires_at;
delete e1Despues.expires_at;
comprobarM("un turno posterior no cambia un evento ya escrito: solo mueve su caducidad", soloCaducidad && JSON.stringify(e1Antes) === JSON.stringify(e1Despues), JSON.stringify(e1Despues));
comprobarM("guarda el tipo de búsqueda y las fuentes del turno", pm.session_event.findOne({ _id: "e2" }).metadata.sources[0] === "POL-ENVI-004#1", "sin fuentes");
const turno = eventosDeTurno(pm, "s1", "t1");
const pasos = turno[1].metadata.steps.map((p) => p.step + ":" + p.status).join();
comprobarM("reúne los eventos de un turno y su rastro: pasos, fuentes consultadas y escalamiento", turno.map((e) => e._id).join() === "e1,e2" && pasos === "short_term_memory:empty,order_tool:ok,knowledge_search:ok,validity_check:ok" && turno[1].metadata.retrieved.length === 2 && turno[1].metadata.escalation.required === false, pasos);
agregarEventos(pm, "s1", [{ id: "c1", eventType: "COMPACTION", payload: { nota: "frontera de prueba" } }, evento("e5", "ASSISTANT", "Resumen: pedido WM-0016 retrasado; el cliente preguntó por el reembolso.")], 2);
agregarEventos(pm, "s1", [evento("e6", "USER", "¿Cuánto tarda el reembolso?")], 3);
const vistaM = vistaActiva(pm, "s1", ["e5", "e4"]).map((e) => e._id);
comprobarM("la vista activa son los eventos que nombra la compactación y los posteriores", JSON.stringify(vistaM) === '["e5","e4","e6"]' && ultimosEventos(pm, "s1", 100).length === 7, JSON.stringify(vistaM));
for (let i = 0; i < 60; i++) crearSesion(pm, "h" + String(i).padStart(2, "0"), "ana.operadora", 9);
const hist = sesionesDeCliente(pm, 9, { orden: "asc", pagina: 2, tamano: 50 });
comprobarM("lista las conversaciones de un cliente, por página y en el orden pedido", sesionesDeCliente(pm, 7).sesiones.map((s) => s._id).join() === "s1" && hist.total === 60 && hist.sesiones.length === 10 && sesionesDeCliente(pm, 9, { orden: "desc" }).sesiones.length === 50 && sesionesDeCliente(pm, 9, { orden: "asc" }).sesiones[0].created_at <= hist.sesiones[0].created_at, JSON.stringify([hist.total, hist.sesiones.length]));
comprobarM("solo admite páginas de 50, 75 o 100", codigoDe(() => sesionesDeCliente(pm, 9, { tamano: 10 })) !== 0, "aceptó 10");

// MDB-07 en corto plazo: aunque el hilo TTL todavía no haya borrado el documento físico,
// la aplicación no puede leer ni resucitar una conversación cuyo expires_at ya venció.
const haceUnSegundo = new Date(Date.now() - 1000);
pm.session.insertOne({ _id: "s-vencida-viva", created_at: haceUnSegundo, expires_at: haceUnSegundo, event_version: largo(1), last_seq: largo(1), metadata: { principal_name: "ana.operadora", customer_id: largo(77) } });
pm.session_event.insertOne({ _id: "e-vencido-vivo", session_id: "s-vencida-viva", seq: largo(1), timestamp: haceUnSegundo, event_type: "MESSAGE", message_type: "USER", message_content: "ya caducó", payload: {}, metadata: { turn_id: "t-vencido" }, expires_at: haceUnSegundo });
comprobarM(
  "impide leer una conversación caducada aunque siga físicamente antes del TTL",
  pm.session.countDocuments({ _id: "s-vencida-viva" }) === 1 &&
    vistaActiva(pm, "s-vencida-viva").length === 0 &&
    ultimosEventos(pm, "s-vencida-viva", 10).length === 0 &&
    eventosDeTurno(pm, "s-vencida-viva", "t-vencido").length === 0 &&
    sesionesDeCliente(pm, 77).total === 0,
  "devolvió datos caducados"
);
comprobarM(
  "impide agregar eventos o resucitar una conversación caducada",
  agregarEventos(pm, "s-vencida-viva", [evento("e-resucita", "USER", "nuevo turno")], 1) === false &&
    pm.session.findOne({ _id: "s-vencida-viva" }).expires_at.getTime() === haceUnSegundo.getTime() &&
    pm.session_event.countDocuments({ session_id: "s-vencida-viva" }) === 1,
  "resucitó la conversación"
);

print("\nHistorial: búsqueda por título (RF-30)");
crearSesion(pm, "t-dev", "ana.operadora", 10);
crearSesion(pm, "t-env", "ana.operadora", 10);
crearSesion(pm, "t-pro", "luis.operador", 10);
crearSesion(pm, "t-sin-titulo", "ana.operadora", 10);
crearSesion(pm, "t-otro", "ana.operadora", 11);
const puso = ponerTitulo(pm, "t-dev", "Devolución de unos tenis", vectorTema("devolucion", 1));
ponerTitulo(pm, "t-env", "¿Cuándo llega mi pedido?", vectorTema("envio", 1));
ponerTitulo(pm, "t-pro", "¿La crema sirve para piel seca?", vectorTema("producto", 1));
ponerTitulo(pm, "t-otro", "Devolución de una chamarra", vectorTema("devolucion", 2));
const tDev = pm.session.findOne({ _id: "t-dev" });
comprobarM("pone el título y su vector a una conversación", puso && tDev.metadata.title === "Devolución de unos tenis" && tDev.title_embedding.length === 1024, JSON.stringify(tDev.metadata));
comprobarM("el título se pone una sola vez", ponerTitulo(pm, "t-dev", "Otro título", vectorTema("envio", 3)) === false && pm.session.findOne({ _id: "t-dev" }).metadata.title === "Devolución de unos tenis", "lo cambió");
comprobarM("rechaza un título vacío", codigoDe(() => ponerTitulo(pm, "t-sin-titulo", "  ", vectorTema("envio", 1))) !== 0, "lo aceptó");
comprobarM("rechaza un vector de título que no tiene 1024 dimensiones", codigoDe(() => ponerTitulo(pm, "t-sin-titulo", "Título", [0.1, 0.2])) === 121, "lo aceptó");
comprobarM("el historial por página no devuelve el vector del título", sesionesDeCliente(pm, 10).sesiones.every((x) => !("title_embedding" in x)) && sesionesDeCliente(pm, 10).total === 4, "trae el vector");
// Una conversación del cliente 10 ya caducada, pero todavía en disco antes del barrido TTL.
const tVencida = new Date(Date.now() - 1000);
pm.session.insertOne({ _id: "t-vencida", created_at: tVencida, expires_at: tVencida, event_version: largo(0), last_seq: largo(0), title_embedding: vectorTema("devolucion", 3), metadata: { principal_name: "ana.operadora", customer_id: largo(10), title: "Devolución vencida" } });

const idsH = (cursor) => cursor.toArray().map((x) => x._id);
comprobarM(
  "los índices del historial tienen las conversaciones con título",
  esperarM(() => idsH(busquedaSemanticaDeHistorial(pm, 10, vectorTema("envio", 9), 10)).length === 3 && idsH(busquedaTextoDeHistorial(pm, 11, "chamarra")).length === 1, 120),
  "no se pusieron al día en 120 s"
);
let h = idsH(busquedaTextoDeHistorial(pm, 10, "devoluciones"));
comprobarM("texto: encuentra el título por sus palabras, en español", JSON.stringify(h) === '["t-dev"]', JSON.stringify(h));
h = idsH(busquedaTextoDeHistorial(pm, 10, "garantía"));
comprobarM("texto: sin coincidencias no devuelve nada", h.length === 0, JSON.stringify(h));
h = idsH(busquedaSemanticaDeHistorial(pm, 10, vectorTema("devolucion", 9), 1));
comprobarM("semántica: encuentra el título con el mismo sentido", JSON.stringify(h) === '["t-dev"]', JSON.stringify(h));
h = idsH(busquedaSemanticaDeHistorial(pm, 10, vectorTema("devolucion", 9), 10));
comprobarM("semántica: solo conversaciones vigentes del cliente y con título", JSON.stringify(h.slice().sort()) === '["t-dev","t-env","t-pro"]', JSON.stringify(h));
h = idsH(busquedaHibridaDeHistorial(pm, 10, "devoluciones", vectorTema("envio", 9), 10));
comprobarM("híbrida: combina las dos y pone primero la que sale en ambas", h.length === 3 && h[0] === "t-dev" && h.includes("t-env") && !h.includes("t-otro") && !h.includes("t-vencida"), JSON.stringify(h));
h = idsH(busquedaSemanticaDeHistorial(pm, 10, vectorTema("devolucion", 9), 10, 0.9));
comprobarM("semántica: aplica el puntaje mínimo opcional", JSON.stringify(h) === '["t-dev"]', JSON.stringify(h));
h = idsH(busquedaHibridaDeHistorial(pm, 10, "devoluciones", vectorTema("envio", 9), 10, 0.9));
comprobarM("híbrida: admite coincidencias de texto o resultados semánticos sobre el mínimo", JSON.stringify(h.slice().sort()) === '["t-dev","t-env"]', JSON.stringify(h));
comprobarM(
  "sin puntaje mínimo las búsquedas conservan su comportamiento",
  idsH(busquedaSemanticaDeHistorial(pm, 10, vectorTema("devolucion", 9), 10)).length === 3 &&
    idsH(busquedaHibridaDeHistorial(pm, 10, "devoluciones", vectorTema("envio", 9), 10)).length === 3 &&
    codigoDe(() => busquedaSemanticaDeHistorial(pm, 10, vectorTema("devolucion", 9), 10, 1.1)) !== 0 &&
    codigoDe(() => busquedaHibridaDeHistorial(pm, 10, "devoluciones", vectorTema("envio", 9), 10, -0.1)) !== 0,
  "cambió el resultado o aceptó un mínimo inválido"
);
comprobarM(
  "ninguna de las tres devuelve conversaciones de otro cliente, caducadas ni el vector",
  [busquedaTextoDeHistorial(pm, 10, "devolución"), busquedaSemanticaDeHistorial(pm, 10, vectorTema("devolucion", 2), 10), busquedaHibridaDeHistorial(pm, 10, "devolución chamarra", vectorTema("devolucion", 2), 10)].every((c) =>
    c.toArray().every((x) => Number(x.metadata.customer_id) === 10 && x._id !== "t-vencida" && !("title_embedding" in x) && typeof x.score === "number")
  ),
  "devolvió datos de más"
);
comprobarM(
  "rechaza una búsqueda sin cliente válido, sin texto o con más de 100 resultados",
  codigoDe(() => busquedaTextoDeHistorial(pm, 0, "devolución")) !== 0 &&
    codigoDe(() => busquedaSemanticaDeHistorial(pm, { $ne: 1 }, vectorTema("envio", 1))) !== 0 &&
    codigoDe(() => busquedaTextoDeHistorial(pm, 10, "  ")) !== 0 &&
    codigoDe(() => busquedaHibridaDeHistorial(pm, 10, "devolución", vectorTema("envio", 1), 101)) !== 0,
  "la aceptó"
);

print("\nMemoria del cliente (largo plazo)");
const m1 = guardarMemoria(pm, { id: "m1", clienteId: 7, kind: "fact", key: "return_preference", content: "Prefiere devolver por paquetería.", vector: vectorTema("devolucion", 1), sesionId: "s1", aprobadaPor: "ana.operadora" });
guardarMemoria(pm, { id: "m2", clienteId: 7, kind: "fact", key: "delivery_preference", content: "Pide que los envíos lleguen a la recepción de su edificio.", vector: vectorTema("envio", 1), sesionId: "s1", aprobadaPor: "ana.operadora" });
guardarMemoria(pm, { id: "m3", clienteId: 7, kind: "summary", content: "Reportó el retraso del pedido WM-0016; se abrió seguimiento con la paquetería.", vector: vectorTema("envio", 2), sesionId: "s1", aprobadaPor: "ana.operadora" });
guardarMemoria(pm, { id: "m4", clienteId: 8, kind: "fact", key: "return_preference", content: "Prefiere devolver en la tienda.", vector: vectorTema("devolucion", 2), sesionId: "s2", aprobadaPor: "ana.operadora" });
const m1b = guardarMemoria(pm, { id: "m5", clienteId: 7, kind: "fact", key: "return_preference", content: "Prefiere devolver en la tienda.", vector: vectorTema("devolucion", 3), sesionId: "s1", aprobadaPor: "luis.operador" });
const pref = pm.customer_memory.find({ "metadata.customer_id": largo(7), "metadata.key": "return_preference" }).toArray();
comprobarM("un dato con la misma clave reemplaza al anterior", m1 === "m1" && m1b === "m1" && pref.length === 1 && pref[0].content.includes("en la tienda") && pref[0].metadata.approved_by === "luis.operador", JSON.stringify(pref.map((p) => p.content)));
comprobarM("no admite dos datos con la misma clave para un cliente", codigoDe(() => pm.customer_memory.insertOne({ _id: "m-dup", content: "x", metadata: Object.assign({ kind: "fact", key: "return_preference" }, base1), memory_embedding: vectorTema("envio", 1) })) === 11000, "lo aceptó");
comprobarM("un cliente puede tener varios resúmenes", codigoDe(() => guardarMemoria(pm, { id: "m6", clienteId: 7, kind: "summary", content: "Preguntó por la crema Luna de Azahar.", vector: vectorTema("producto", 1), sesionId: "s1", aprobadaPor: "ana.operadora" })) === 0, "lo rechazó");
const aprobacionBase = Date.now();
pm.customer_memory.updateOne({ _id: "m1" }, { $set: { "metadata.approved_at": new Date(aprobacionBase - 3000) } });
pm.customer_memory.updateOne({ _id: "m2" }, { $set: { "metadata.approved_at": new Date(aprobacionBase - 1000) } });
pm.customer_memory.updateOne({ _id: "m3" }, { $set: { "metadata.approved_at": new Date(aprobacionBase - 2000) } });
pm.customer_memory.updateOne({ _id: "m6" }, { $set: { "metadata.approved_at": new Date(aprobacionBase - 4000) } });
const listaMemorias7 = memoriasDeCliente(pm, 7);
comprobarM(
  "lista memorias vigentes del cliente por fecha, sin vectores ni memorias ajenas",
  JSON.stringify(listaMemorias7.map((m) => m._id)) === '["m2","m3","m1","m6"]' && listaMemorias7.every((m) => !("memory_embedding" in m)),
  JSON.stringify(listaMemorias7.map((m) => m._id))
);
const planMemoriaCliente = pm.customer_memory.find({
  "metadata.customer_id": largo(7),
  "metadata.kind": "fact",
  "metadata.expires_at": { $gt: new Date() },
}).sort({ "metadata.approved_at": -1 }).explain("executionStats");
comprobarM("la lista por tipo usa el índice memoria_cliente", JSON.stringify(planMemoriaCliente).includes("memoria_cliente"), "índice no utilizado");
const meses = (pm.customer_memory.findOne({ _id: "m2" }).metadata.expires_at - new Date()) / 86400000;
comprobarM("una memoria caduca 12 meses después de su último uso", meses > 364 && meses < 367, meses.toFixed(1) + " días");

// Los documentos nuevos tardan un momento en llegar al índice vectorial.
const memoriasDel7 = pm.customer_memory.countDocuments({ "metadata.customer_id": largo(7) });
comprobarM("el índice vectorial tiene todas las memorias del cliente", esperarM(() => memoriasRelevantes(pm, 7, vectorTema("envio", 9), 50).toArray().length === memoriasDel7, 120), "no se puso al día en 120 s");
let r = memoriasRelevantes(pm, 7, vectorTema("envio", 9), 2).toArray().map((x) => x._id);
comprobarM("recupera por significado las memorias más cercanas a la pregunta", JSON.stringify(r.slice().sort()) === '["m2","m3"]', JSON.stringify(r));
r = memoriasRelevantes(pm, 7, vectorTema("devolucion", 9), 10).toArray().map((x) => x._id);
comprobarM("nunca devuelve memorias de otro cliente", r.length === 4 && !r.includes("m4") && r[0] === "m1", JSON.stringify(r));
comprobarM("no devuelve el vector en los resultados", memoriasRelevantes(pm, 7, vectorTema("envio", 9), 1).toArray().every((x) => !("memory_embedding" in x)), "trae el vector");
const antes = pm.customer_memory.findOne({ _id: "m3" }).metadata.expires_at;
const antesM4 = pm.customer_memory.findOne({ _id: "m4" }).metadata.expires_at;
sleep(1100);
comprobarM("usar una memoria renueva su caducidad", renovarUso(pm, 7, ["m3"]) === 1 && pm.customer_memory.findOne({ _id: "m3" }).metadata.expires_at > antes, "no cambió");
comprobarM(
  "no permite renovar la caducidad de una memoria de otro cliente",
  renovarUso(pm, 7, ["m4"]) === 0 && pm.customer_memory.findOne({ _id: "m4" }).metadata.expires_at.getTime() === antesM4.getTime(),
  "renovó memoria ajena"
);
comprobarM(
  "rechaza consultas de cliente sin clienteId positivo válido",
  codigoDe(() => memoriasRelevantes(pm, null, vectorTema("envio", 1), 5)) !== 0 &&
    codigoDe(() => memoriasRelevantes(pm, 0, vectorTema("envio", 1), 5)) !== 0 &&
    codigoDe(() => memoriasRelevantes(pm, { $ne: 1 }, vectorTema("envio", 1), 5)) !== 0 &&
    codigoDe(() => sesionesDeCliente(pm, -7)) !== 0 &&
    codigoDe(() => renovarUso(pm, 0, ["m3"])) !== 0,
  "aceptó clienteId inválido"
);

crearSesion(pm, "eval-overflow-930051", "eval.admin", 930051);
guardarMemoria(pm, {
  id: "eval-overflow-memoria", clienteId: 930051, kind: "summary", content: "Dato que no debe borrarse por desbordamiento.",
  vector: vectorTema("envio", 1), sesionId: "eval-overflow-930051", aprobadaPor: "eval.admin",
});
comprobarM(
  "rechaza desbordamientos y saltos de línea sin tocar al cliente real",
  codigoDe(() => eliminarDatosDeCliente(pm, "18446744073710481667")) !== 0 &&
    codigoDe(() => idClienteValido("930051\n")) !== 0 &&
    String(idClienteValido("9223372036854775807")) === "9223372036854775807" &&
    pm.session.countDocuments({ _id: "eval-overflow-930051" }) === 1 &&
    pm.customer_memory.countDocuments({ _id: "eval-overflow-memoria" }) === 1,
  "aceptó un ID inválido o borró datos del cliente 930051"
);

// MDB-07 en largo plazo: una memoria cuyo expires_at ya venció (pero sigue en disco antes
// del barrido TTL) no puede recuperarse ni renovarse. Se usa el cliente 88 con una memoria
// vigente testigo para confirmar que el índice vectorial ya sincronizó el lote.
const memVencidaFecha = new Date(Date.now() - 1000);
guardarMemoria(pm, {
  id: "m-vigente-88",
  clienteId: 88,
  kind: "summary",
  content: "Memoria vigente testigo del cliente 88.",
  vector: vectorTema("devolucion", 1),
  sesionId: "s2",
  aprobadaPor: "ana.operadora",
});
pm.customer_memory.insertOne({
  _id: "m-vencida-viva",
  content: "Memoria vencida pendiente de barrido TTL.",
  metadata: {
    customer_id: largo(88),
    kind: "summary",
    session_id: "s2",
    approved_by: "ana.operadora",
    approved_at: memVencidaFecha,
    last_used_at: memVencidaFecha,
    expires_at: memVencidaFecha,
  },
  memory_embedding: vectorTema("devolucion", 2),
});
const testigo88Listo = esperarM(
  () => memoriasRelevantes(pm, 88, vectorTema("devolucion", 2), 10).toArray().some((x) => x._id === "m-vigente-88"),
  120
);
const ids88 = memoriasRelevantes(pm, 88, vectorTema("devolucion", 2), 10).toArray().map((x) => x._id);
comprobarM("la lista de memorias también excluye las caducadas", JSON.stringify(memoriasDeCliente(pm, 88).map((m) => m._id)) === '["m-vigente-88"]', "devolvió una memoria caducada");
comprobarM(
  "excluye memorias caducadas aunque sigan físicamente antes del TTL y no permite renovarlas",
  testigo88Listo &&
    pm.customer_memory.countDocuments({ _id: "m-vencida-viva" }) === 1 &&
    ids88.length === 1 &&
    ids88[0] === "m-vigente-88" &&
    renovarUso(pm, 88, ["m-vencida-viva"]) === 0,
  "devolvió o renovó memoria caducada: " + JSON.stringify(ids88)
);

print("\nDerecho de eliminación");
const antesDelFallo = {
  memorias: pm.customer_memory.countDocuments({ "metadata.customer_id": largo(7) }),
  conversaciones: pm.session.countDocuments({ "metadata.customer_id": largo(7) }),
  eventos: pm.session_event.countDocuments({ session_id: "s1" }),
};
const mongoDePrueba = pm.getMongo();
const startSessionOriginal = mongoDePrueba.startSession;
let codigoFalloBorrado;
try {
  mongoDePrueba.startSession = function () {
    const sesion = startSessionOriginal.call(this);
    const getDatabaseOriginal = sesion.getDatabase;
    sesion.getDatabase = function (nombre) {
      const baseSesion = getDatabaseOriginal.call(this, nombre);
      baseSesion.session_event.deleteMany = function () {
        throw new Error("Fallo provocado a mitad del borrado.");
      };
      return baseSesion;
    };
    return sesion;
  };
  codigoFalloBorrado = codigoDe(() => eliminarDatosDeCliente(pm, 7));
} finally {
  mongoDePrueba.startSession = startSessionOriginal;
}
comprobarM(
  "un error a mitad del borrado no elimina nada",
  codigoFalloBorrado !== 0 &&
    pm.customer_memory.countDocuments({ "metadata.customer_id": largo(7) }) === antesDelFallo.memorias &&
    pm.session.countDocuments({ "metadata.customer_id": largo(7) }) === antesDelFallo.conversaciones &&
    pm.session_event.countDocuments({ session_id: "s1" }) === antesDelFallo.eventos,
  "la transacción dejó cambios parciales"
);
const borrado = eliminarDatosDeCliente(pm, 7);
comprobarM("borra memorias, conversaciones y eventos del cliente", borrado.memorias === 4 && borrado.sesiones === 1 && borrado.eventos === 7, JSON.stringify(borrado));
comprobarM("no toca los datos de otros clientes", pm.customer_memory.countDocuments({ "metadata.customer_id": largo(8) }) === 1 && pm.session.countDocuments({ _id: { $in: ["s2", "s3"] } }) === 2, "borró de más");
comprobarM("el cliente eliminado ya no aparece en la búsqueda", esperarM(() => memoriasRelevantes(pm, 7, vectorTema("envio", 9), 5).toArray().length === 0, 120), "sigue apareciendo");
const borradoRepetido = eliminarDatosDeCliente(pm, 7);
comprobarM(
  "repetir el borrado no falla ni toca a otro cliente",
  borradoRepetido.memorias === 0 && borradoRepetido.sesiones === 0 && borradoRepetido.eventos === 0 && pm.customer_memory.countDocuments({ "metadata.customer_id": largo(8) }) === 1,
  JSON.stringify(borradoRepetido)
);

print("\nCaducidad automática");
let borradoSolo = false;
while (!borradoSolo && Date.now() - inicioTtl < 150000) {
  borradoSolo = pm.session.countDocuments({ _id: "s-caducada" }) === 0 && pm.session_event.countDocuments({ _id: "e-caducado" }) === 0;
  if (!borradoSolo) sleep(3000);
}
comprobarM("MongoDB borra sola una conversación caducada y sus eventos", borradoSolo, "siguen después de " + Math.round((Date.now() - inicioTtl) / 1000) + " s");

pm.dropDatabase();
comprobarM("borra la base de prueba al terminar", pm.getCollectionNames().length === 0, "quedaron colecciones");
print("\n" + (fallosM === 0 ? "Todas las comprobaciones pasaron (" + totalM + ")." : fallosM + " de " + totalM + " comprobaciones fallaron."));
if (fallosM > 0) quit(1);
