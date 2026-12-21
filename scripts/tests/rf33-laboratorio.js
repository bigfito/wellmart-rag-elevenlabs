// Arnés del laboratorio RF-33 (P07.4). Lo ejecuta scripts/tests/rf33-laboratorio.ps1
// dentro de un mongod Community desechable y exclusivo, o el director en el ensayo de
// Atlas desechable (docs/rf-33-borrado.md). Nunca se ejecuta sobre "wellmart".
// Imprime una línea LAB_RF33=<json> con agregados: recuentos, huellas truncadas,
// estados y tiempos. Sin títulos, contenidos ni identificadores.
// Pruebas con dobles, sin servidor: node --test scripts/tests/rf33-laboratorio.test.cjs
//
//   RF33_LAB_PASO        local: sembrar | huella | buscar | casos | usuarios | soltar_indice | retraso
//                               | evidencia | conciliar | limpiar
//                        atlas: sembrar | huella | casos | evidencia | conciliar | limpiar
//   RF33_LAB_PERFIL      local (por omisión) | atlas
//   RF33_LAB_BASE        local: wellmart_rf33[sufijo]; atlas: solo wellmart_prueba
//   RF33_LAB_URI         atlas, obligatoria: URI mongodb+srv de la identidad de ensayo. Se lee y se
//                        retira del entorno antes de cualquier comprobación. Se ejecuta con
//                        mongosh --nodb: el perfil atlas nunca lee db ni usa otra conexión
//   RF33_LAB_HOST        atlas, obligatorio: DNS SRV del cluster; la URI debe apuntar a él
//   RF33_LAB_IDENTIDAD   atlas, obligatoria: usuario de ensayo que debe estar autenticado
//   RF33_LAB_CORRIDA     UUID en minúsculas. De él salen la marca de procedencia de cada documento
//                        sembrado, las operaciones de los cerrojos de casos y la vinculación de las
//                        referencias de evidencia. En atlas es obligatorio en todos los pasos salvo
//                        huella; en local, sin él se usa una corrida fija (base nueva, un escritor)
//   RF33_LAB_FASE        evidencia: antes | despues | sin_cambios
//   RF33_LAB_REFERENCIA  evidencia despues y sin_cambios: el objeto "referencia" de una evidencia
//                        anterior de la misma corrida y el mismo destino efectivo (recuentos, huellas
//                        truncadas, huellas opacas de destino y corrida e integridad)
//   RF33_LAB_ESPERA      buscar y evidencia: segundos de espera acotada (evidencia: 0 a 600, 120)
//
// El perfil local rechaza una URI, un host o una identidad de Atlas, y un destino con nodos de
// Atlas. El perfil atlas comprueba la URI con 10, el replica set, los nodos *.mongodb.net, la base
// efectiva, la identidad autenticada y su alcance (solo las tres colecciones de wellmart_prueba)
// antes de cualquier paso. Un rechazo no escribe nada ni muestra la URI ni la contraseña.

(function () {
  const crypto = require("crypto");
  const entorno = process.env;

  // La URI sale del entorno lo primero, también si después se rechaza la petición.
  const URI_LAB = entorno.RF33_LAB_URI;
  delete entorno.RF33_LAB_URI;

  const PASO = entorno.RF33_LAB_PASO;
  const BASE_LAB = entorno.RF33_LAB_BASE || "";
  const PERFIL_LAB = entorno.RF33_LAB_PERFIL || "local";
  const HOST_LAB = entorno.RF33_LAB_HOST || "";
  const IDENTIDAD_LAB = entorno.RF33_LAB_IDENTIDAD || "";
  const ATLAS = PERFIL_LAB === "atlas";
  const SIN_VECTORES = ATLAS;

  const PASOS_LOCAL = ["sembrar", "huella", "buscar", "casos", "usuarios", "soltar_indice", "retraso", "evidencia", "conciliar", "limpiar"];
  const PASOS_ATLAS = ["sembrar", "huella", "casos", "evidencia", "conciliar", "limpiar"];
  const PASOS_DE_ESCRITURA = ["sembrar", "casos", "usuarios", "soltar_indice", "retraso", "limpiar"];
  const HOST_ATLAS = /^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+mongodb\.net$/;
  const IDENTIDAD_VALIDA = /^[A-Za-z0-9_.-]{1,64}$/;
  const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
  const COLECCIONES = ["session", "session_event", "customer_memory"];

  // Errores propios con mensajes fijos, sin valores de la petición.
  function falla(mensaje) {
    const e = new Error(mensaje);
    e.rf33Lab = true;
    return e;
  }

  // ---------------------------------------------------------------- petición

  if (PERFIL_LAB !== "local" && PERFIL_LAB !== "atlas") throw falla("Perfil de laboratorio no admitido.");
  if (ATLAS) {
    if (BASE_LAB !== "wellmart_prueba") throw falla("En Atlas el arnés solo admite wellmart_prueba.");
    if (!PASOS_ATLAS.includes(PASO)) throw falla(PASOS_LOCAL.includes(PASO) ? "Paso no admitido en Atlas." : "Paso desconocido.");
    if (!HOST_LAB || HOST_LAB.length > 253 || !HOST_ATLAS.test(HOST_LAB)) throw falla("Atlas requiere RF33_LAB_HOST con el DNS SRV del cluster (*.mongodb.net).");
    if (!IDENTIDAD_VALIDA.test(IDENTIDAD_LAB)) throw falla("Atlas requiere RF33_LAB_IDENTIDAD con la identidad de ensayo.");
    if (!URI_LAB) throw falla("Atlas requiere RF33_LAB_URI: no hay conexión de respaldo.");
  } else {
    if (!/^wellmart_rf33[a-z0-9]{0,10}$/.test(BASE_LAB)) throw falla("Base de laboratorio no admitida.");
    if (URI_LAB !== undefined || HOST_LAB || IDENTIDAD_LAB) throw falla("Destino ambiguo: el perfil local no admite URI, host ni identidad de Atlas.");
    if (!PASOS_LOCAL.includes(PASO)) throw falla("Paso desconocido.");
  }
  const CORRIDA_ENV = entorno.RF33_LAB_CORRIDA || "";
  if (CORRIDA_ENV && !UUID.test(CORRIDA_ENV)) throw falla("RF33_LAB_CORRIDA debe ser un UUID en minúsculas.");
  if (ATLAS && PASO !== "huella" && !CORRIDA_ENV) throw falla("En Atlas, todos los pasos salvo huella exigen RF33_LAB_CORRIDA.");
  // Local sin corrida (laboratorio Community): una corrida fija. La procedencia allí descansa en una
  // base nueva y exclusiva con un único escritor.
  const CORRIDA = CORRIDA_ENV || (ATLAS ? null : "00000000-0000-4000-8000-000000000000");
  // Marca de procedencia en campos del esquema actual: principal_name (session), approved_by
  // (customer_memory) y payload.rf33_lab (session_event). Es una huella de la corrida, no la corrida.
  const MARCA = CORRIDA ? "rf33lab-" + crypto.createHash("sha256").update("rf33-lab-procedencia|" + CORRIDA).digest("hex").slice(0, 16) : null;
  const OPERADOR = MARCA ? "laboratorio.rf33:" + MARCA : null;
  const PAYLOAD = { rf33_lab: MARCA };

  load(__dirname + "/05-consultas-memoria.js");
  globalThis.RF33_SIN_EJECUTAR = true;
  if (typeof RF33 === "undefined") load(__dirname + "/10-eliminar-datos-cliente.js");

  // ---------------------------------------------------------------- destino

  function comprobarDestino(base) {
    let hola;
    try {
      hola = base.hello();
    } catch (e) {
      throw falla("No se pudo identificar el destino (" + causaSegura(e) + ").");
    }
    const nodos = ((hola && hola.hosts) || []).map((h) => String(h).toLowerCase().replace(/:\d+$/, ""));
    if (ATLAS) {
      if (!hola || !hola.setName) throw falla("El destino no es un replica set: no admite transacciones.");
      if (!(nodos.length > 0 && nodos.every((h) => h.endsWith(".mongodb.net")))) throw falla("Destino ambiguo: los nodos no son de Atlas.");
    } else if (nodos.some((h) => h.endsWith(".mongodb.net"))) {
      throw falla("Destino ambiguo: el perfil local apunta a Atlas.");
    }
    if (base.getName() !== BASE_LAB) throw falla("La base efectiva no coincide con la solicitada.");
    // Huella opaca del destino efectivo: perfil, replica set, nodos y base, sin datos de conexión.
    const huellaDestino = crypto.createHash("sha256").update(JSON.stringify(["rf33-lab-destino", PERFIL_LAB, String((hola && hola.setName) || ""), nodos.slice().sort(), BASE_LAB])).digest("hex").slice(0, 32);
    if (!ATLAS) return huellaDestino;

    let estado;
    try {
      estado = base.runCommand({ connectionStatus: 1, showPrivileges: true });
    } catch (e) {
      throw falla("No se pudo leer la identidad (" + causaSegura(e) + ").");
    }
    const info = (estado && estado.authInfo) || {};
    const usuarios = info.authenticatedUsers || [];
    if (usuarios.length !== 1 || usuarios[0].user !== IDENTIDAD_LAB) throw falla("La identidad autenticada no es la esperada.");
    const privilegios = info.authenticatedUserPrivileges;
    if (!Array.isArray(privilegios)) throw falla("No se pudo comprobar el alcance de la identidad: se rechaza.");
    const indebidos = RF33.privilegiosIndebidos(privilegios, BASE_LAB);
    if (indebidos.length > 0) throw falla("Permisos indebidos para el arnés: " + indebidos.join(", ") + ".");
    const necesarias = PASOS_DE_ESCRITURA.includes(PASO) ? ["find", "insert", "update", "remove"] : PASO === "evidencia" ? ["find", "listSearchIndexes"] : ["find"];
    for (const c of COLECCIONES) {
      const tiene = necesarias.every((a) => privilegios.some((p) => p && p.resource && p.resource.db === BASE_LAB && p.resource.collection === c && (p.actions || []).includes(a)));
      if (!tiene) throw falla("Permisos insuficientes para el paso: falta " + necesarias.join(", ") + " sobre " + c + ".");
    }
    return huellaDestino;
  }

  // Atlas: solo la URI, comprobada con 10 antes de conectar. Nunca db.
  function conectarAtlas() {
    try {
      RF33.comprobarUri(URI_LAB, HOST_LAB, BASE_LAB);
    } catch (e) {
      throw falla(e && e.rf33 ? e.rf33.motivo : "La URI no es admisible.");
    }
    let conexion;
    try {
      conexion = new Mongo(URI_LAB);
    } catch (e) {
      throw falla("No se pudo conectar con Atlas (" + causaSegura(e) + ").");
    }
    const base = conexion.getDB(BASE_LAB);
    const huella = comprobarDestino(base);
    return { conexion: conexion, base: base, uri: URI_LAB, huella: huella };
  }

  // Local: la conexión de mongosh. Con --nodb leer db lanza; se rechaza sin otra conexión.
  function conectarLocal() {
    let conexion;
    try {
      conexion = db.getMongo();
    } catch (e) {
      throw falla("El perfil local requiere la conexión de mongosh (" + causaSegura(e) + ").");
    }
    const base = conexion.getDB(BASE_LAB);
    const huella = comprobarDestino(base);
    return { conexion: conexion, base: base, uri: null, huella: huella };
  }

  const destino = ATLAS ? conectarAtlas() : conectarLocal();
  const lab = destino.base;

  // Clientes sintéticos: A se elimina con el lanzador; B es el control que debe quedar
  // intacto; C, D y E sirven para fallos y concurrencia.
  // F y G sirven para la exclusión, las carreras directas y las altas posteriores.
  const CLIENTES = { a: 910071, b: 910072, c: 910073, d: 910074, e: 910075, f: 910076, g: 910077 };
  const TEMAS = { a: 0, b: 1, c: 2, d: 3, e: 0, f: 1, g: 2 };
  const TITULOS = {
    a: ["Devolución de una licuadora dañada", "Cambio de domicilio de entrega", "Factura de una compra anterior"],
    b: ["Garantía de un horno de microondas", "Seguimiento de un envío retrasado"],
    c: ["Cancelación de un pedido duplicado"],
    d: ["Pregunta sobre puntos de lealtad"],
    e: ["Reembolso de un cargo repetido"],
    f: ["Consulta sobre una factura electrónica"],
    g: ["Cambio de talla de una prenda"],
  };
  const LOTE_RETRASO = 1500;

  function vector(tema, variante) {
    const v = [];
    let norma = 0;
    for (let i = 0; i < 1024; i++) {
      const x = (Math.floor(i / 256) === tema ? 1 : 0) + 0.05 * Math.sin((i + 1) * (variante + 1));
      v.push(x);
      norma += x * x;
    }
    norma = Math.sqrt(norma);
    return v.map((x) => x / norma);
  }

  function salida(objeto) {
    print("LAB_RF33=" + JSON.stringify(objeto));
  }

  function sid(letra, n) {
    return "lab-" + letra + "-s" + n;
  }

  function cerrojoDe(letra) {
    return "rf33-cerrojo-" + CLIENTES[letra];
  }

  // Quita de un texto cualquier URI y la URI de la corrida. Los motivos de 10 ya son seguros.
  function seguro(texto) {
    let t = String(texto === undefined || texto === null ? "" : texto);
    if (destino.uri) t = t.split(destino.uri).join("[uri]");
    return t.replace(/mongodb(\+srv)?:\/\/[^\s"']*/gi, "[uri]").slice(0, 300);
  }

  // Operación de los cerrojos de casos: derivada de la corrida y del cliente. Solo quien conoce
  // la corrida puede liberar esos cerrojos; los de otra operación nunca se tocan.
  function operacionDe(letra) {
    const h = crypto.createHash("sha256").update("rf33-lab|" + CORRIDA + "|" + letra).digest("hex");
    return h.slice(0, 8) + "-" + h.slice(8, 12) + "-4" + h.slice(13, 16) + "-" + "89ab"[parseInt(h[16], 16) & 3] + h.slice(17, 20) + "-" + h.slice(20, 32);
  }

  // Filtro de procedencia de la corrida por colección. Un _id del inventario sin esta marca no se
  // atribuye a la corrida: puede ser de otra corrida o de otro escritor.
  function marcaDe(coleccion) {
    if (coleccion === "session") return { "metadata.principal_name": OPERADOR };
    if (coleccion === "customer_memory") return { "metadata.approved_by": OPERADOR };
    return { "payload.rf33_lab": MARCA };
  }

  function esPropio(coleccion, doc) {
    if (coleccion === "session") return Boolean(doc.metadata && doc.metadata.principal_name === OPERADOR);
    if (coleccion === "customer_memory") return Boolean(doc.metadata && doc.metadata.approved_by === OPERADOR);
    return Boolean(doc.payload && doc.payload.rf33_lab === MARCA);
  }

  // Todos los _id que el arnés puede crear: la limpieza solo retira estos, uno a uno, y solo con la
  // marca de la corrida.
  function inventario() {
    const s = [];
    const e = [];
    const m = [];
    for (const letra of Object.keys(CLIENTES)) {
      TITULOS[letra].forEach((_, n) => {
        s.push(sid(letra, n));
        for (let k = 0; k < 3; k++) e.push(sid(letra, n) + "-e" + k);
      });
      m.push("lab-" + letra + "-m0", "lab-" + letra + "-m1");
    }
    s.push("lab-a-vencida", "lab-anonima", "lab-e-nueva", "lab-f-nueva", "lab-g-directa", "lab-g-posterior");
    e.push("lab-a-vencida-e0", "lab-anonima-e0", "lab-huerfano-e0", "lab-c-s0-de-e", sid("d", 0) + "-concurrente");
    m.push("lab-a-m-vencida", "lab-e-m-nueva");
    for (let i = 0; i < LOTE_RETRASO; i++) {
      const n = String(i).padStart(4, "0");
      s.push("lab-b-x" + n);
      m.push("lab-b-y" + n);
    }
    return { session: s, session_event: e, customer_memory: m };
  }

  // ------------------------------------------------------------ sembrar

  // En Atlas los títulos y memorias no llevan vector local: Atlas los vectoriza (autoEmbed).
  function titular(id, titulo, tema, n) {
    if (!SIN_VECTORES) return ponerTitulo(lab, id, titulo, vector(tema, n));
    return lab.session.updateOne({ _id: id, "metadata.title": { $exists: false } }, { $set: { "metadata.title": titulo } }).modifiedCount === 1;
  }

  function memorizar(m) {
    if (!SIN_VECTORES) return guardarMemoria(lab, m);
    const ahora = new Date();
    const metadata = {
      customer_id: idClienteValido(m.clienteId), kind: m.kind, session_id: m.sesionId, approved_by: m.aprobadaPor,
      approved_at: ahora, last_used_at: ahora, expires_at: caducidadDeMemoria(ahora),
    };
    if (m.kind === "fact") metadata.key = m.key;
    lab.customer_memory.insertOne({ _id: m.id, content: m.content, metadata: metadata });
    return m.id;
  }

  function sembrar() {
    // Parada ante residuos: con cualquier documento del arnés, ajeno o cerrojo, no se escribe.
    const previa = conciliacion();
    if (previa.estado !== "limpio") {
      salida({ paso: "sembrar", estado: "detenido", conciliacion: previa });
      throw falla("La base de ensayo no está limpia: no se siembra.");
    }
    const resumen = {};
    for (const [letra, cliente] of Object.entries(CLIENTES)) {
      TITULOS[letra].forEach((titulo, n) => {
        const id = sid(letra, n);
        crearSesion(lab, id, OPERADOR, cliente);
        const eventos = [0, 1, 2].map((k) => ({ id: id + "-e" + k, messageType: k % 2 ? "ASSISTANT" : "USER", text: "Mensaje sintético " + k, payload: PAYLOAD }));
        if (!agregarEventos(lab, id, eventos, 0)) throw falla("No se agregaron eventos.");
        if (!titular(id, titulo, TEMAS[letra], n)) throw falla("No se puso el título.");
      });
      memorizar({
        id: "lab-" + letra + "-m0", clienteId: cliente, kind: "summary", content: "Resumen sintético del cliente " + letra.toUpperCase(),
        vector: vector(TEMAS[letra], 7), sesionId: sid(letra, 0), aprobadaPor: OPERADOR,
      });
      memorizar({
        id: "lab-" + letra + "-m1", clienteId: cliente, kind: "fact", key: "preferencia", content: "Prefiere contacto por correo",
        vector: vector(TEMAS[letra], 8), sesionId: sid(letra, 0), aprobadaPor: OPERADOR,
      });
      resumen[letra] = TITULOS[letra].length;
    }
    // A: una conversación, su evento y una memoria vencidos. El monitor TTL puede
    // retirarlos en cualquier momento (corre cada ~60 s): el recuento previo de A varía.
    const pasado = new Date(Date.now() - 60 * 1000);
    crearSesion(lab, "lab-a-vencida", OPERADOR, CLIENTES.a);
    agregarEventos(lab, "lab-a-vencida", [{ id: "lab-a-vencida-e0", messageType: "USER", text: "Mensaje vencido", payload: PAYLOAD }], 0);
    memorizar({
      id: "lab-a-m-vencida", clienteId: CLIENTES.a, kind: "summary", content: "Memoria sintética vencida",
      vector: vector(0, 9), sesionId: "lab-a-vencida", aprobadaPor: OPERADOR,
    });
    lab.session.updateOne({ _id: "lab-a-vencida" }, { $set: { expires_at: pasado } });
    lab.session_event.updateMany({ session_id: "lab-a-vencida" }, { $set: { expires_at: pasado } });
    lab.customer_memory.updateOne({ _id: "lab-a-m-vencida" }, { $set: { "metadata.expires_at": pasado } });
    // Conversación anónima (sin cliente) y evento huérfano: no se pueden atribuir y deben quedar.
    crearSesion(lab, "lab-anonima", OPERADOR);
    agregarEventos(lab, "lab-anonima", [{ id: "lab-anonima-e0", messageType: "USER", text: "Consulta general", payload: PAYLOAD }], 0);
    lab.session_event.insertOne({
      _id: "lab-huerfano-e0", session_id: "lab-borrada", seq: NumberLong(1), timestamp: new Date(), event_type: "MESSAGE",
      payload: PAYLOAD, metadata: {}, expires_at: caducidadDeSesion(new Date()),
    });
    salida({ paso: "sembrar", conversaciones: resumen, total: totales() });
  }

  function totales() {
    return { session: lab.session.countDocuments({}), session_event: lab.session_event.countDocuments({}), customer_memory: lab.customer_memory.countDocuments({}) };
  }

  // ------------------------------------------------------------ huella

  function grupoDe(coleccion, doc) {
    if (coleccion === "session_event") {
      if (doc.event_type === "RF33_CERROJO") return "cerrojos";
      const m = /^lab-([a-g])-/.exec(String(doc.session_id));
      return m ? m[1] : "otros";
    }
    const cliente = doc.metadata && doc.metadata.customer_id;
    const letra = Object.keys(CLIENTES).find((k) => cliente !== undefined && String(cliente) === String(CLIENTES[k]));
    return letra || "otros";
  }

  function venceDe(coleccion, doc) {
    const v = coleccion === "customer_memory" ? doc.metadata && doc.metadata.expires_at : doc.expires_at;
    return v instanceof Date ? v.getTime() : v ? new Date(v).getTime() : Infinity;
  }

  // Huella por grupo. Con soloVigentes, los documentos caducados (que el TTL puede retirar en
  // cualquier momento) no entran en la huella: así su retirada no parece un cambio.
  function huellaDe(soloVigentes) {
    const ahora = Date.now();
    const r = {};
    for (const coleccion of COLECCIONES) {
      const grupos = {};
      lab.getCollection(coleccion).find({}).sort({ _id: 1 }).forEach((doc) => {
        if (soloVigentes && venceDe(coleccion, doc) <= ahora) return;
        const g = grupoDe(coleccion, doc);
        grupos[g] = grupos[g] || { n: 0, h: crypto.createHash("sha256") };
        grupos[g].n++;
        grupos[g].h.update(EJSON.stringify(doc, { relaxed: false }));
      });
      r[coleccion] = {};
      for (const [g, v] of Object.entries(grupos)) r[coleccion][g] = { n: v.n, h: v.h.digest("hex").slice(0, 16) };
    }
    return r;
  }

  function huella() {
    return huellaDe(false);
  }

  // ------------------------------------------------------------ búsquedas (local)

  function buscar() {
    const r = {};
    for (const [letra, cliente] of Object.entries(CLIENTES)) {
      r[letra] = {
        texto: busquedaTextoDeHistorial(lab, cliente, TITULOS[letra][0].split(" ")[0], 100).toArray().length,
        semantica: busquedaSemanticaDeHistorial(lab, cliente, vector(TEMAS[letra], 0), 100).toArray().length,
        memorias: memoriasRelevantes(lab, cliente, vector(TEMAS[letra], 7), 100).toArray().length,
      };
    }
    return r;
  }

  function indicesListos() {
    const esperados = { session: ["session_text_index", "session_vector_index"], customer_memory: ["memory_vector_index"] };
    for (const [c, nombres] of Object.entries(esperados)) {
      const lista = lab.getCollection(c).getSearchIndexes();
      for (const n of nombres) {
        const i = lista.find((x) => x.name === n);
        if (!i || i.queryable !== true || (i.status && i.status !== "READY")) return false;
      }
    }
    return true;
  }

  // ------------------------------------------------------------ verificación con 10

  const RUTA_REFERENCIAS = "rf33-lab:referencias";

  // Contexto de 10 con el destino real del arnés: en Atlas, perfil, host, identidad y la misma
  // conexión autenticada (sin db ni una segunda conexión); en local, la conexión de mongosh.
  function contexto10(letra, refs, espera, operacion) {
    const env = {
      WELLMART_CLIENTE_ID: String(CLIENTES[letra]), WELLMART_RF33_MODO: "verificacion", WELLMART_RF33_BASE: BASE_LAB,
      WELLMART_RF33_REFERENCIAS: RUTA_REFERENCIAS, WELLMART_RF33_ESPERA: String(espera),
    };
    if (operacion) env.WELLMART_RF33_OPERACION = operacion;
    const contexto = {
      env: env,
      leerArchivo: (ruta) => {
        if (ruta !== RUTA_REFERENCIAS) throw falla("Ruta de referencias no prevista.");
        return JSON.stringify(refs);
      },
      reloj: () => Date.now(),
      dormir: (ms) => sleep(ms),
    };
    if (ATLAS) {
      Object.assign(env, { WELLMART_RF33_PERFIL: "atlas", WELLMART_RF33_HOST: HOST_LAB, WELLMART_RF33_IDENTIDAD: IDENTIDAD_LAB, WELLMART_RF33_URI: destino.uri });
      contexto.db = null;
      contexto.Mongo = function (uri) {
        if (uri !== destino.uri) throw falla("Conexión no prevista.");
        return destino.conexion;
      };
    } else {
      contexto.db = destino.conexion.getDB(BASE_LAB);
      contexto.Mongo = function () {
        throw falla("El perfil local no abre otra conexión.");
      };
    }
    return contexto;
  }

  // Verificación con 10 durante los casos. Un rechazo (autorización, identidad, alcance) o un
  // error de conexión detiene los casos; nunca se suaviza el control de privilegios de 10.
  function verificarCon10(letra, refs, operacion) {
    const v = RF33.ejecutar(contexto10(letra, refs, 60, operacion));
    if (v.estado === "rechazado" || v.estado === "error") throw falla("La verificación con 10 se detuvo: " + seguro(v.motivo));
    const esperado = ATLAS ? "atlas:" + HOST_LAB + "/" + BASE_LAB : "local/" + BASE_LAB;
    if (v.perfil !== PERFIL_LAB || v.base !== BASE_LAB || v.destino !== esperado || (ATLAS && v.identidad !== "restringida")) {
      throw falla("La verificación con 10 no usó el destino del arnés.");
    }
    return v;
  }

  // ------------------------------------------------------------ fallos y concurrencia

  function contarCliente(letra) {
    const cliente = idClienteValido(CLIENTES[letra]);
    const sesiones = lab.session.find({ "metadata.customer_id": cliente }, { _id: 1 }).toArray().map((s) => s._id);
    return {
      memorias: lab.customer_memory.countDocuments({ "metadata.customer_id": cliente }),
      conversaciones: sesiones.length,
      eventos: lab.session_event.countDocuments({ session_id: { $regex: "^lab-" + letra + "-" } }),
    };
  }

  function estadoDe(f) {
    try {
      const r = f();
      return { estado: "confirmado", intentos: r.intentos, memorias: r.memorias, conversaciones: r.sesiones, eventos: r.eventos };
    } catch (e) {
      return { estado: e.rf33 ? e.rf33.estado : "error", causa: e.rf33 ? e.rf33.causa || null : causaSegura(e) };
    }
  }

  function operacionNueva() {
    return crypto.randomUUID();
  }

  function rechazoDe(f) {
    try {
      f();
      return "escrito";
    } catch (e) {
      return e.rf33 ? (e.rf33.estado === "cliente_en_eliminacion" ? "rechazado" : e.rf33.estado) : "error:" + causaSegura(e);
    }
  }

  // Los casos parten de la siembra intacta de C a G, sin cerrojos ni altas de una corrida anterior.
  function precondicionDeCasos() {
    const problemas = [];
    for (const letra of ["c", "d", "e", "f", "g"]) {
      const cliente = idClienteValido(CLIENTES[letra]);
      const sesiones = TITULOS[letra].map((_, n) => sid(letra, n));
      if (lab.session.countDocuments({ "metadata.customer_id": cliente }) !== sesiones.length) problemas.push(letra + ": conversaciones");
      if (lab.session.countDocuments(Object.assign({ _id: { $in: sesiones }, "metadata.customer_id": cliente }, marcaDe("session"))) !== sesiones.length) problemas.push(letra + ": siembra de esta corrida");
      if (lab.session_event.countDocuments({ session_id: { $in: sesiones } }) !== sesiones.length * 3) problemas.push(letra + ": eventos");
      if (lab.session_event.countDocuments(Object.assign({ session_id: { $in: sesiones } }, marcaDe("session_event"))) !== sesiones.length * 3) problemas.push(letra + ": eventos de esta corrida");
      if (lab.customer_memory.countDocuments({ "metadata.customer_id": cliente }) !== 2) problemas.push(letra + ": memorias");
      if (lab.customer_memory.countDocuments(Object.assign({ "metadata.customer_id": cliente }, marcaDe("customer_memory"))) !== 2) problemas.push(letra + ": memorias de esta corrida");
      if (lab.session_event.countDocuments({ _id: cerrojoDe(letra) }) !== 0) problemas.push(letra + ": cerrojo");
    }
    const altas = { session: ["lab-e-nueva", "lab-f-nueva", "lab-g-directa", "lab-g-posterior"], session_event: ["lab-c-s0-de-e", sid("d", 0) + "-concurrente"], customer_memory: ["lab-e-m-nueva"] };
    for (const [c, ids] of Object.entries(altas)) if (lab.getCollection(c).countDocuments({ _id: { $in: ids } }) > 0) problemas.push("altas de casos anteriores en " + c);
    return problemas;
  }

  function casos() {
    const problemas = precondicionDeCasos();
    if (problemas.length > 0) {
      salida({ paso: "casos", estado: "detenido", fase: "precondicion", motivos: problemas });
      throw falla("La precondición de los casos no se cumple: no se escribe.");
    }
    const r = {};
    const tomados = new Map();
    const tomar = (letra) => {
      const op = operacionDe(letra);
      bloquearCliente(lab, CLIENTES[letra], op);
      tomados.set(letra, op);
      return op;
    };
    const soltar = (letra) => {
      liberarCliente(lab, CLIENTES[letra], tomados.get(letra));
      tomados.delete(letra);
    };
    const capturar = (letra) => lab.session.find({ "metadata.customer_id": idClienteValido(CLIENTES[letra]) }, { _id: 1 }).toArray().map((s) => String(s._id));
    const memoriasDe = (letra) => lab.customer_memory.find({ "metadata.customer_id": idClienteValido(CLIENTES[letra]) }, { _id: 1 }).toArray().map((m) => String(m._id));
    const iguales = (a, b) => JSON.stringify(a) === JSON.stringify(b);
    // Las comparaciones de los casos ignoran lo caducado, que el TTL puede retirar entre dos lecturas.
    const vigente = () => huellaDe(true);
    let fase = "inicio";

    try {
      // C: fallos inyectados con el cerrojo puesto. Deben revertir todo.
      fase = "fallos";
      const opC = tomar("c");
      let antes = vigente();
      r.fallo_antes_de_confirmar = estadoDe(() =>
        eliminarDatosDeCliente(lab, CLIENTES.c, { operacion: opC, sesionesEsperadas: capturar("c"), ganchos: { antesDeConfirmar: () => { throw new Error("fallo inyectado"); } } })
      );
      r.fallo_antes_de_confirmar.huella_identica = iguales(vigente(), antes);
      antes = vigente();
      const mongo = lab.getMongo();
      const original = mongo.startSession;
      try {
        mongo.startSession = function () {
          const s = original.apply(this, arguments);
          const getDatabase = s.getDatabase;
          s.getDatabase = function (nombre) {
            const b = getDatabase.call(this, nombre);
            b.session_event.deleteMany = function () {
              throw new Error("fallo provocado a mitad del borrado");
            };
            return b;
          };
          return s;
        };
        r.fallo_intermedio = estadoDe(() => eliminarDatosDeCliente(lab, CLIENTES.c, { operacion: opC, sesionesEsperadas: capturar("c") }));
      } finally {
        mongo.startSession = original;
      }
      r.fallo_intermedio.huella_identica = iguales(vigente(), antes);

      // C (P07-A): una conversación capturada pasa a E y recibe un evento de E: propiedad ajena, sin borrar.
      fase = "titularidad";
      const refsC = capturar("c");
      lab.session.updateOne({ _id: sid("c", 0) }, { $set: { "metadata.customer_id": idClienteValido(CLIENTES.e) } });
      lab.session_event.insertOne({ _id: "lab-c-s0-de-e", session_id: sid("c", 0), seq: NumberLong(99), timestamp: new Date(), event_type: "MESSAGE", payload: PAYLOAD, metadata: {}, expires_at: caducidadDeSesion(new Date()) });
      antes = vigente();
      r.reasignada = estadoDe(() => eliminarDatosDeCliente(lab, CLIENTES.c, { operacion: opC, sesionesEsperadas: refsC }));
      r.reasignada.huella_identica = iguales(vigente(), antes);
      r.reasignada.eventos_de_la_reasignada = lab.session_event.countDocuments({ session_id: sid("c", 0) });
      lab.session.updateOne({ _id: sid("c", 0) }, { $set: { "metadata.customer_id": idClienteValido(CLIENTES.c) } });
      lab.session_event.deleteOne({ _id: "lab-c-s0-de-e" });

      // C (P07-A): la conversación capturada ya no existe pero quedan sus eventos: no se infiere.
      const sesionC = lab.session.findOne({ _id: sid("c", 0) });
      lab.session.deleteOne({ _id: sid("c", 0) });
      antes = vigente();
      r.huerfana = estadoDe(() => eliminarDatosDeCliente(lab, CLIENTES.c, { operacion: opC, sesionesEsperadas: refsC }));
      r.huerfana.huella_identica = iguales(vigente(), antes);
      lab.session.insertOne(sesionC);
      soltar("c");

      // D (P07-D): con el cerrojo, el escritor de la aplicación (05) se rechaza y el borrado confirma en un intento.
      fase = "escritor";
      const opD = tomar("d");
      const s0 = lab.session.findOne({ _id: sid("d", 0) });
      const escritor = rechazoDe(() => agregarEventos(lab, sid("d", 0), [{ id: sid("d", 0) + "-concurrente", messageType: "USER", text: "Mensaje concurrente", payload: PAYLOAD }], Number(s0.event_version)));
      r.escritor_bloqueado = estadoDe(() => eliminarDatosDeCliente(lab, CLIENTES.d, { operacion: opD, sesionesEsperadas: capturar("d") }));
      r.escritor_bloqueado.escritor = escritor;
      r.escritor_bloqueado.restantes = contarCliente("d");
      soltar("d");

      // E (P07-D): altas de sesión sin título y de memoria sin vector rechazadas durante el cerrojo; F opera.
      fase = "altas";
      const opE = tomar("e");
      const refsE = { sesiones: capturar("e"), memorias: memoriasDe("e") };
      r.altas_bloqueadas = {
        sesion: rechazoDe(() => crearSesion(lab, "lab-e-nueva", OPERADOR, CLIENTES.e)),
        memoria: rechazoDe(() => guardarMemoria(lab, { id: "lab-e-m-nueva", clienteId: CLIENTES.e, kind: "summary", content: "Memoria sin vector", sesionId: sid("e", 0), aprobadaPor: OPERADOR })),
        otro_cliente: rechazoDe(() => crearSesion(lab, "lab-f-nueva", OPERADOR, CLIENTES.f)),
      };
      r.altas_bloqueadas.otro_cliente_opera = r.altas_bloqueadas.otro_cliente === "escrito" && lab.session_event.countDocuments({ _id: cerrojoDe("f") }) === 0;
      const borradoE = estadoDe(() => eliminarDatosDeCliente(lab, CLIENTES.e, { operacion: opE, sesionesEsperadas: refsE.sesiones }));
      fase = "verificacion_e";
      const vE = verificarCon10("e", refsE, opE);
      r.altas_bloqueadas.borrado = borradoE.estado;
      r.altas_bloqueadas.verificado = vE.estado === "verificado" && vE.verificacion.exclusion_activa === true;
      r.altas_bloqueadas.perfil_verificacion = vE.perfil;
      soltar("e");

      // G (P07-D): una escritura directa sin valla durante el borrado se rechaza sin borrar nada.
      fase = "carrera";
      const opG = tomar("g");
      const previosG = { memorias: memoriasDe("g"), sesiones: capturar("g") };
      r.carrera_directa = estadoDe(() =>
        eliminarDatosDeCliente(lab, CLIENTES.g, {
          operacion: opG,
          sesionesEsperadas: previosG.sesiones,
          ganchos: { trasCaptura: () => { if (!lab.session.findOne({ _id: "lab-g-directa" })) lab.session.insertOne({ _id: "lab-g-directa", created_at: new Date(), expires_at: caducidadDeSesion(new Date()), event_version: NumberLong(0), last_seq: NumberLong(0), metadata: { principal_name: OPERADOR, customer_id: idClienteValido(CLIENTES.g) } }); } },
        })
      );
      r.carrera_directa.previos_intactos = iguales(memoriasDe("g"), previosG.memorias) && previosG.sesiones.every((s) => lab.session.findOne({ _id: s }) !== null);
      lab.session.deleteOne({ _id: "lab-g-directa" });

      // Sin cerrojo propio no se borra.
      antes = vigente();
      r.sin_cerrojo = estadoDe(() => eliminarDatosDeCliente(lab, CLIENTES.g, { operacion: operacionNueva(), sesionesEsperadas: capturar("g") }));
      r.sin_cerrojo.huella_identica = iguales(vigente(), antes);

      // G: borrado con cerrojo, verificación con exclusión, liberación y alta posterior legítima.
      fase = "posterior";
      const refsG = { sesiones: capturar("g"), memorias: memoriasDe("g") };
      const borradoG = estadoDe(() => eliminarDatosDeCliente(lab, CLIENTES.g, { operacion: opG, sesionesEsperadas: refsG.sesiones }));
      soltar("g");
      crearSesion(lab, "lab-g-posterior", OPERADOR, CLIENTES.g);
      fase = "verificacion_g";
      const vG = verificarCon10("g", refsG, null);
      r.posterior = { borrado: borradoG.estado, estado_verificacion: vG.estado, altas_posteriores: vG.verificacion ? vG.verificacion.altas_posteriores : null, perfil_verificacion: vG.perfil };
      r.cerrojos_restantes = lab.session_event.countDocuments({ event_type: "RF33_CERROJO" });
    } catch (e) {
      // Ningún cerrojo propio queda sin decidir: se liberan los de esta corrida, nunca otros.
      const cerrojos = { liberados: 0, retenidos: [] };
      for (const [letra, op] of tomados) {
        try {
          liberarCliente(lab, CLIENTES[letra], op);
          cerrojos.liberados++;
        } catch (x) {
          cerrojos.retenidos.push(letra);
        }
      }
      salida({ paso: "casos", estado: "detenido", fase: fase, causa: e && e.rf33Lab ? seguro(e.message) : causaSegura(e), cerrojos: cerrojos, casos: r });
      throw falla("Los casos se detuvieron en la fase " + fase + (cerrojos.retenidos.length ? "; quedan cerrojos propios retenidos." : "; sin cerrojos propios retenidos."));
    }
    return r;
  }

  // ------------------------------------------------------------ usuarios para barreras reales

  function usuarios() {
    const admin = destino.conexion.getDB("admin");
    const roles = {
      rf33_justo: COLECCIONES.map((c) => ({ resource: { db: BASE_LAB, collection: c }, actions: ["find", "insert", "update", "remove", "listSearchIndexes"] })),
      rf33_lector: COLECCIONES.map((c) => ({ resource: { db: BASE_LAB, collection: c }, actions: ["find"] })),
      rf33_otra: COLECCIONES
        .map((c) => ({ resource: { db: BASE_LAB, collection: c }, actions: ["find", "insert", "update", "remove", "listSearchIndexes"] }))
        .concat([{ resource: { db: BASE_LAB, collection: "usuario" }, actions: ["remove"] }]),
      rf33_excesivo: COLECCIONES
        .map((c) => ({ resource: { db: BASE_LAB, collection: c }, actions: ["find", "insert", "update", "remove"] }))
        .concat([{ resource: { db: BASE_LAB, collection: "" }, actions: ["dropDatabase"] }]),
    };
    for (const [nombre, privilegios] of Object.entries(roles)) {
      if (admin.getRole(nombre)) admin.dropRole(nombre);
      admin.createRole({ role: nombre, privileges: privilegios, roles: [] });
      if (admin.getUser(nombre)) admin.dropUser(nombre);
      admin.createUser({ user: nombre, pwd: entorno.RF33_LAB_CLAVE, roles: [{ role: nombre, db: "admin" }] });
    }
    salida({ paso: "usuarios", creados: Object.keys(roles).length });
  }

  // ------------------------------------------------------------ retraso real del índice

  // Base nueva con índices ya creados y sin datos. Se escriben 1500 conversaciones y 1500
  // memorias de B y después su documento de control, con el _id menor: es el candidato del
  // control positivo y mongot lo indexa después del lote. La verificación de A (sin datos)
  // empieza en el mismo proceso, sin esperar.
  function retraso() {
    const ahora = new Date();
    const cliente = idClienteValido(CLIENTES.b);
    const sesiones = [];
    const memorias = [];
    for (let i = 0; i < LOTE_RETRASO; i++) {
      const n = String(i).padStart(4, "0");
      sesiones.push({
        _id: "lab-b-x" + n, created_at: ahora, expires_at: caducidadDeSesion(ahora), event_version: largo(0), last_seq: largo(0),
        metadata: { principal_name: OPERADOR, customer_id: cliente, title: "Consulta de lote " + n }, title_embedding: vector(1, i),
      });
      memorias.push({
        _id: "lab-b-y" + n, content: "Memoria de lote " + n, memory_embedding: vector(1, i),
        metadata: { customer_id: cliente, kind: "summary", session_id: "lab-b-x" + n, approved_by: OPERADOR, approved_at: ahora, last_used_at: ahora, expires_at: caducidadDeMemoria(ahora) },
      });
    }
    lab.session.insertMany(sesiones, { ordered: false });
    lab.customer_memory.insertMany(memorias, { ordered: false });
    crearSesion(lab, sid("b", 0), OPERADOR, CLIENTES.b);
    ponerTitulo(lab, sid("b", 0), TITULOS.b[0], vector(1, 0));
    const escrito = Date.now();
    guardarMemoria(lab, { id: "lab-b-m0", clienteId: CLIENTES.b, kind: "summary", content: "Resumen sintético del cliente B", vector: vector(1, 7), sesionId: sid("b", 0), aprobadaPor: OPERADOR });
    const desdeEscritura = Date.now() - escrito;
    const r = RF33.ejecutar(contexto10("a", { sesiones: [], memorias: [] }, 120, null));
    salida({ paso: "retraso", lote: LOTE_RETRASO, ms_entre_escritura_y_verificacion: desdeEscritura, estado: r.estado, motivo: r.motivo || null, indices: r.verificacion ? r.verificacion.indices : [] });
  }

  // ------------------------------------------------------------ evidencia antes y después

  const INTERVALO_EVIDENCIA = 2;
  const LIMITE_EVIDENCIA = 100;
  const CONSULTA_AUTOEMBED = { session: "consulta de verificación del historial", customer_memory: "memoria de verificación del cliente" };

  function esperaDeEvidencia() {
    const texto = entorno.RF33_LAB_ESPERA;
    if (texto === undefined || texto === "") return 120;
    if (!/^[0-9]{1,3}$/.test(texto) || Number(texto) > 600) throw falla("RF33_LAB_ESPERA debe ser un entero de 0 a 600 segundos.");
    return Number(texto);
  }

  // Recuentos por grupo. Solo lo vigente entra en la huella; lo caducado se cuenta aparte.
  function recuentoDeGrupos() {
    const ahora = Date.now();
    const clave = { session: "s", session_event: "e", customer_memory: "m" };
    const acumulado = {};
    for (const coleccion of COLECCIONES) {
      lab.getCollection(coleccion).find({}).sort({ _id: 1 }).forEach((doc) => {
        const g = grupoDe(coleccion, doc);
        acumulado[g] = acumulado[g] || {};
        const a = (acumulado[g][clave[coleccion]] = acumulado[g][clave[coleccion]] || { n: 0, c: 0, x: 0, h: crypto.createHash("sha256") });
        if (g !== "cerrojos" && !esPropio(coleccion, doc)) a.x++;
        if (venceDe(coleccion, doc) <= ahora) a.c++;
        else {
          a.n++;
          a.h.update(EJSON.stringify(doc, { relaxed: false }));
        }
      });
    }
    const grupos = {};
    for (const [g, cols] of Object.entries(acumulado)) {
      grupos[g] = {};
      for (const [k, v] of Object.entries(cols)) grupos[g][k] = { n: v.n, c: v.c, x: v.x, h: v.n > 0 ? v.h.digest("hex").slice(0, 16) : null };
    }
    return grupos;
  }

  function estadoDelIndice(def) {
    let lista;
    try {
      lista = lab.getCollection(def.coleccion).getSearchIndexes(def.nombre);
    } catch (e) {
      return e && (e.code === 13 || e.codeName === "Unauthorized") ? "sin_permiso" : "error:" + causaSegura(e);
    }
    const indice = (lista || []).find((i) => i.name === def.nombre);
    if (!indice) return "ausente";
    if (indice.queryable !== true) return "no_consultable";
    if (indice.status && indice.status !== "READY") return "estado_" + String(indice.status).toLowerCase();
    return "listo";
  }

  // Búsqueda del cliente con su filtro y la vigencia: devuelve cuántos documentos encuentra.
  function contarBusqueda(def, letra) {
    const ahora = new Date();
    const cliente = idClienteValido(CLIENTES[letra]);
    const vence = {};
    vence[def.vence] = { $gt: ahora };
    const filtro = { $and: [{ "metadata.customer_id": cliente }, vence] };
    let etapa;
    if (def.tipo === "texto") {
      etapa = {
        $search: {
          index: def.nombre,
          compound: {
            must: [{ exists: { path: def.ruta } }],
            filter: [{ equals: { path: "metadata.customer_id", value: cliente } }, { range: { path: def.vence, gt: ahora } }],
          },
        },
      };
    } else if (def.tipo === "vector") {
      etapa = { $vectorSearch: { index: def.nombre, path: def.ruta, queryVector: vector(TEMAS[letra], def.coleccion === "session" ? 0 : 7), exact: true, limit: LIMITE_EVIDENCIA, filter: filtro } };
    } else {
      etapa = { $vectorSearch: { index: def.nombre, path: def.ruta, query: { text: CONSULTA_AUTOEMBED[def.coleccion] }, numCandidates: LIMITE_EVIDENCIA, limit: LIMITE_EVIDENCIA, filter: filtro } };
    }
    return lab.getCollection(def.coleccion).aggregate([etapa, { $limit: LIMITE_EVIDENCIA }, { $project: { _id: 1 } }]).toArray().length;
  }

  // Qué exige cada fase a un índice. B es siempre el control positivo: sin B no hay prueba.
  function cumpleFase(fase, a, b, ref) {
    if (!(b > 0)) return false;
    if (fase === "antes") return a > 0;
    if (fase === "despues") return a === 0 && b === ref.b;
    return a === ref.a && b === ref.b;
  }

  function busquedasDeEvidencia(fase, referencia, espera) {
    const inicio = Date.now();
    const resultados = RF33.INDICES[PERFIL_LAB].map((def) => ({ def: def, indice: def.nombre, listado: null, a: null, b: null, sondeos: 0, segundos: null, estado: null }));
    for (;;) {
      for (const r of resultados.filter((x) => x.estado === null)) {
        r.sondeos++;
        r.listado = estadoDelIndice(r.def);
        if (r.listado === "ausente") {
          r.estado = "indisponible";
          continue;
        }
        try {
          r.a = contarBusqueda(r.def, "a");
          r.b = contarBusqueda(r.def, "b");
          delete r.error;
        } catch (e) {
          r.a = null;
          r.b = null;
          r.error = causaSegura(e);
          continue;
        }
        const ref = referencia ? referencia.busquedas[r.indice] : null;
        if ((r.listado === "listo" || r.listado === "sin_permiso") && cumpleFase(fase, r.a, r.b, ref)) {
          r.estado = "ok";
          r.segundos = Math.round((Date.now() - inicio) / 100) / 10;
        }
      }
      if (resultados.every((x) => x.estado !== null) || (Date.now() - inicio) / 1000 >= espera) break;
      sleep(INTERVALO_EVIDENCIA * 1000);
    }
    for (const r of resultados.filter((x) => x.estado === null)) {
      r.segundos = Math.round((Date.now() - inicio) / 100) / 10;
      const ref = referencia ? referencia.busquedas[r.indice] : null;
      if (r.error || (r.listado !== "listo" && r.listado !== "sin_permiso")) r.estado = "indisponible";
      else if (!(r.b > 0)) r.estado = "sin_control";
      else if (fase === "antes") r.estado = "sin_resultados";
      else if (fase === "despues" && r.a > 0) r.estado = "con_resultados";
      else r.estado = r.b !== ref.b ? "control_cambiado" : "cambio";
    }
    return resultados.map((r) => {
      const o = { indice: r.indice, listado: r.listado, a: r.a, b: r.b, sondeos: r.sondeos, segundos: r.segundos, estado: r.estado };
      if (r.error) o.error = r.error;
      return o;
    });
  }

  function vigentesDe(grupo) {
    const r = {};
    for (const k of ["s", "e", "m"]) r[k] = grupo && grupo[k] ? { n: grupo[k].n, h: grupo[k].h } : { n: 0, h: null };
    return r;
  }

  function comprobarColecciones(fase, grupos, referencia) {
    const motivos = [];
    const iguales = (g) => JSON.stringify(vigentesDe(grupos[g])) === JSON.stringify(vigentesDe(referencia.grupos[g]));
    if (grupos.cerrojos) motivos.push("hay cerrojos en la base de ensayo");
    // x: documentos del grupo sin la marca de la corrida (de otra corrida o de otro escritor).
    for (const letra of Object.keys(CLIENTES)) {
      if (grupos[letra] && ["s", "e", "m"].some((k) => grupos[letra][k] && grupos[letra][k].x > 0)) motivos.push("el grupo " + letra + " tiene documentos de otra procedencia");
    }
    if (fase === "antes") {
      for (const letra of ["a", "b"]) {
        const g = vigentesDe(grupos[letra]);
        if (!(g.s.n > 0 && g.e.n > 0 && g.m.n > 0)) motivos.push(letra.toUpperCase() + " no tiene datos vigentes en las tres colecciones");
      }
    } else if (fase === "despues") {
      const a = grupos.a || {};
      if (["s", "e", "m"].some((k) => a[k] && a[k].n + a[k].c > 0)) motivos.push("quedan documentos de A, vigentes o caducados");
      if (!iguales("b")) motivos.push("B cambió en recuento o huella");
      if (!iguales("otros")) motivos.push("los datos no vinculados cambiaron");
    } else {
      const nombres = new Set(Object.keys(grupos).concat(Object.keys(referencia.grupos)));
      for (const g of nombres) if (g !== "cerrojos" && !iguales(g)) motivos.push("el grupo " + g + " cambió");
    }
    return motivos;
  }

  // Serialización con claves ordenadas: la integridad no depende del orden (PowerShell lo cambia).
  function canonico(x) {
    if (Array.isArray(x)) return "[" + x.map(canonico).join(",") + "]";
    if (x && typeof x === "object") return "{" + Object.keys(x).sort().map((k) => JSON.stringify(k) + ":" + canonico(x[k])).join(",") + "}";
    return JSON.stringify(x);
  }

  // Huella opaca de la corrida e integridad de la referencia con la corrida como clave: sin conocer
  // la corrida no se puede fabricar ni retocar una referencia que el arnés acepte.
  function huellaCorrida() {
    return crypto.createHash("sha256").update("rf33-lab-corrida|" + CORRIDA).digest("hex").slice(0, 16);
  }

  function integridadDe(ref) {
    const sin = Object.assign({}, ref);
    delete sin.integridad;
    return crypto.createHmac("sha256", "rf33-lab-referencia|" + CORRIDA).update(canonico(sin)).digest("hex");
  }

  function leerReferencia() {
    let r;
    try {
      r = JSON.parse(entorno.RF33_LAB_REFERENCIA || "");
    } catch (e) {
      throw falla("RF33_LAB_REFERENCIA no es una referencia válida.");
    }
    const huella = (x) => x === null || (typeof x === "string" && /^[0-9a-f]{16}$/.test(x));
    const entero = (x) => Number.isInteger(x) && x >= 0;
    const hex = (x, n) => typeof x === "string" && new RegExp("^[0-9a-f]{" + n + "}$").test(x);
    const completa =
      r && typeof r === "object" && r.v === 2 && hex(r.destino, 32) && hex(r.corrida, 16) && hex(r.integridad, 64) &&
      r.grupos && typeof r.grupos === "object" && r.grupos.b && r.busquedas && typeof r.busquedas === "object" &&
      Object.entries(r.grupos).every(([g, cols]) => /^([a-g]|otros|cerrojos)$/.test(g) && cols && ["s", "e", "m"].every((k) => cols[k] && entero(cols[k].n) && huella(cols[k].h)) && Object.keys(cols).length === 3) &&
      RF33.INDICES[PERFIL_LAB].every((d) => r.busquedas[d.nombre] && entero(r.busquedas[d.nombre].a) && entero(r.busquedas[d.nombre].b));
    if (!completa) throw falla("RF33_LAB_REFERENCIA no es una referencia válida: ausente, incompleta o de otra versión.");
    if (r.perfil !== PERFIL_LAB || r.base !== BASE_LAB || r.destino !== destino.huella) throw falla("RF33_LAB_REFERENCIA pertenece a otro destino.");
    if (r.corrida !== huellaCorrida()) throw falla("RF33_LAB_REFERENCIA pertenece a otra corrida.");
    if (r.integridad !== integridadDe(r)) throw falla("RF33_LAB_REFERENCIA está manipulada: su integridad no coincide.");
    return r;
  }

  function evidencia() {
    const fase = entorno.RF33_LAB_FASE;
    if (!["antes", "despues", "sin_cambios"].includes(fase)) throw falla("RF33_LAB_FASE admite antes, despues o sin_cambios.");
    const espera = esperaDeEvidencia();
    const referencia = fase === "antes" ? null : leerReferencia();
    const inicio = Date.now();
    const indices = busquedasDeEvidencia(fase, referencia, espera);
    // Las colecciones se leen después de la espera: reflejan el estado de la última búsqueda.
    const grupos = recuentoDeGrupos();
    const motivosColecciones = comprobarColecciones(fase, grupos, referencia);
    const motivosBusquedas = indices.filter((i) => i.estado !== "ok").map((i) => i.indice + ": " + i.estado);
    const nueva = { v: 2, perfil: PERFIL_LAB, base: BASE_LAB, destino: destino.huella, corrida: huellaCorrida(), grupos: {}, busquedas: {} };
    for (const [g, cols] of Object.entries(grupos)) nueva.grupos[g] = vigentesDe(cols);
    for (const i of indices) nueva.busquedas[i.indice] = { a: i.a === null ? 0 : i.a, b: i.b === null ? 0 : i.b };
    nueva.integridad = integridadDe(nueva);
    const completa = indices.every((i) => i.a !== null && i.b !== null);
    salida({
      paso: "evidencia", fase: fase,
      estado: motivosColecciones.length === 0 && motivosBusquedas.length === 0 ? "ok" : "pendiente",
      motivos: motivosColecciones.concat(motivosBusquedas),
      colecciones: { estado: motivosColecciones.length === 0 ? "ok" : "pendiente", grupos: grupos },
      busquedas: { estado: motivosBusquedas.length === 0 ? "ok" : "pendiente", espera: espera, indices: indices },
      referencia: completa ? nueva : null,
      segundos: Math.round((Date.now() - inicio) / 100) / 10,
      momento: new Date().toISOString(),
    });
  }

  // ------------------------------------------------------------ conciliación y limpieza

  // Documentos del arnés (por _id exacto), restos desconocidos y cerrojos con su propiedad.
  // Un cerrojo de un cliente sintético es propio solo si su operación es la derivada de la corrida.
  function conciliacion() {
    const inv = inventario();
    const sinteticos = Object.values(CLIENTES).map((c) => idClienteValido(c));
    const conocidos = {};
    const otraCorrida = {};
    const desconocidos = {};
    for (const c of COLECCIONES) {
      const delInventario = lab.getCollection(c).countDocuments({ _id: { $in: inv[c] } });
      conocidos[c] = lab.getCollection(c).countDocuments(Object.assign({ _id: { $in: inv[c] } }, marcaDe(c)));
      otraCorrida[c] = delInventario - conocidos[c];
      const sospechosos =
        c === "session_event"
          ? { $or: [{ _id: { $regex: "^lab-" } }, { session_id: { $regex: "^lab-" } }, marcaDe(c)], _id: { $nin: inv[c] } }
          : { $or: [{ _id: { $regex: "^lab-" } }, { "metadata.customer_id": { $in: sinteticos } }, marcaDe(c)], _id: { $nin: inv[c] } };
      desconocidos[c] = lab.getCollection(c).countDocuments(sospechosos);
    }
    const cerrojos = { propios: 0, inciertos: 0, ajenos: 0 };
    for (const letra of Object.keys(CLIENTES)) {
      const doc = lab.session_event.findOne({ _id: cerrojoDe(letra) });
      if (!doc) continue;
      const b = estadoBloqueo(lab, CLIENTES[letra]);
      if (b && CORRIDA && b.operacion === operacionDe(letra)) cerrojos.propios++;
      else cerrojos.inciertos++;
    }
    cerrojos.ajenos = lab.session_event.countDocuments({ event_type: "RF33_CERROJO", _id: { $nin: Object.keys(CLIENTES).map(cerrojoDe) } });
    const totalConocidos = COLECCIONES.reduce((s, c) => s + conocidos[c], 0);
    const totalDesconocidos = COLECCIONES.reduce((s, c) => s + desconocidos[c] + otraCorrida[c], 0);
    let estado = "limpio";
    if (totalDesconocidos > 0 || cerrojos.inciertos > 0) estado = "propiedad_incierta";
    else if (cerrojos.ajenos > 0) estado = "cerrojos_ajenos";
    else if (totalConocidos > 0 || cerrojos.propios > 0) estado = "residuos";
    return { estado: estado, conocidos: conocidos, otra_corrida: otraCorrida, desconocidos: desconocidos, cerrojos: cerrojos };
  }

  // Retira solo lo que la corrida creó, por _id exacto y con su marca, y libera solo sus cerrojos.
  // Con propiedad incierta o cerrojos ajenos se detiene antes de liberar, actualizar o borrar nada.
  function limpiar() {
    const previa = conciliacion();
    if (previa.estado === "propiedad_incierta" || previa.estado === "cerrojos_ajenos") {
      salida({ paso: "limpiar", estado: "detenido", conciliacion: previa, retirados: null });
      throw falla(previa.estado === "cerrojos_ajenos" ? "Hay cerrojos ajenos: la limpieza se detiene sin tocar nada." : "Hay restos de propiedad incierta: la limpieza se detiene sin tocar nada.");
    }
    let liberados = 0;
    for (const letra of Object.keys(CLIENTES)) {
      const b = estadoBloqueo(lab, CLIENTES[letra]);
      if (b && CORRIDA && b.operacion === operacionDe(letra)) {
        liberarCliente(lab, CLIENTES[letra], operacionDe(letra));
        liberados++;
      }
    }
    const inv = inventario();
    const retirados = {};
    for (const c of ["session_event", "customer_memory", "session"]) retirados[c] = lab.getCollection(c).deleteMany(Object.assign({ _id: { $in: inv[c] } }, marcaDe(c))).deletedCount;
    const final = conciliacion();
    salida({ paso: "limpiar", estado: final.estado, cerrojos_liberados: liberados, retirados: retirados, conciliacion: final, total: totales() });
    if (final.estado !== "limpio") throw falla("La limpieza no dejó la base limpia: revisar la conciliación.");
  }

  // ------------------------------------------------------------ pasos

  try {
    if (PASO === "sembrar") sembrar();
    else if (PASO === "huella") salida({ paso: "huella", huella: huella(), total: totales() });
    else if (PASO === "buscar") {
      const espera = Number(entorno.RF33_LAB_ESPERA || "0");
      const inicio = Date.now();
      while (!indicesListos() && Date.now() - inicio < espera * 1000) sleep(1000);
      let b = buscar();
      // Espera a que el último documento sembrado sea visible en las tres búsquedas.
      while (espera > 0 && Date.now() - inicio < espera * 1000 && !Object.values(b).every((x) => x.texto > 0 && x.semantica > 0 && x.memorias > 0)) {
        sleep(1000);
        b = buscar();
      }
      salida({ paso: "buscar", listos: indicesListos(), segundos: Math.round((Date.now() - inicio) / 100) / 10, busquedas: b });
    } else if (PASO === "casos") salida({ paso: "casos", estado: "completado", casos: casos() });
    else if (PASO === "usuarios") usuarios();
    else if (PASO === "retraso") retraso();
    else if (PASO === "evidencia") evidencia();
    else if (PASO === "conciliar") {
      const c = conciliacion();
      salida(Object.assign({ paso: "conciliar" }, c));
    } else if (PASO === "limpiar") limpiar();
    else if (PASO === "soltar_indice") {
      lab.customer_memory.dropSearchIndex("memory_vector_index");
      salida({ paso: "soltar_indice", hecho: true });
    }
  } catch (e) {
    // Un error inesperado puede llevar valores en su mensaje: solo sale su nombre.
    if (e && e.rf33Lab) throw e;
    throw falla("Fallo del arnés RF-33 en el paso " + PASO + " (" + causaSegura(e) + ").");
  } finally {
    destino.uri = null;
  }
})();
