// RF-33: cuenta, bloquea, captura, elimina, verifica o libera lo que MongoDB guarda de un cliente.
// Lo ejecuta un operador con scripts/eliminar-datos-cliente.ps1. El copiloto no lo invoca.
// Los parámetros llegan como datos en variables de entorno. La salida es una sola línea
// RESULTADO_RF33=<json> sin contenidos, títulos, URI ni credenciales. Solo el modo captura
// devuelve identificadores (session_id y _id de memorias), y solo al lanzador, que los guarda en
// el comprobante privado.
//
//   WELLMART_CLIENTE_ID       entero positivo de 64 bits (obligatorio)
//   WELLMART_RF33_MODO        conteo (por omisión) | bloqueo | captura | eliminacion | verificacion | liberacion
//   WELLMART_CONFIRMAR=1      obligatorio en eliminacion. Sin modo, equivale a eliminacion (compatibilidad
//                             de la biblioteca; exige igualmente identidad, operación y referencias)
//   WELLMART_RF33_PERFIL      local (por omisión) | atlas
//   WELLMART_RF33_BASE        base de destino, por omisión wellmart
//   WELLMART_RF33_HOST        atlas: DNS SRV del cluster; debe coincidir con la URI
//   WELLMART_RF33_URI         atlas: URI mongodb+srv; se lee y se retira del entorno
//   WELLMART_RF33_IDENTIDAD   usuario esperado. Obligatorio en bloqueo, captura, eliminacion y
//                             liberacion (en ambos perfiles) y siempre en atlas
//   WELLMART_RF33_CLAVE       local con identidad: su contraseña; se lee y se retira del entorno
//   WELLMART_RF33_OPERACION   UUID de la operación dueña del cerrojo (bloqueo, captura, eliminacion,
//                             liberacion; opcional en verificacion)
//   WELLMART_RF33_REFERENCIAS ruta de un JSON {"sesiones": [...], "memorias": [...]} capturado
//                             (eliminacion y verificacion)
//   WELLMART_RF33_ESPERA      segundos de espera acotada de la verificación de búsqueda (0 a 600, 60)
//
// Estados: conteo, bloqueado, captura, verificado, verificacion_pendiente, liberado, sin_bloqueo,
// rechazado, bloqueado_por_otra, propiedad_ajena, propiedad_incierta, concurrencia, no_confirmado,
// desconocido y error.

const RF33 = (function () {
  const MODOS = ["conteo", "bloqueo", "captura", "eliminacion", "verificacion", "liberacion"];
  const MODOS_CON_IDENTIDAD = ["bloqueo", "captura", "eliminacion", "liberacion"];
  const MODOS_CON_OPERACION = ["bloqueo", "captura", "eliminacion", "liberacion"];
  const PERFILES = ["local", "atlas"];
  const COLECCIONES = ["session", "session_event", "customer_memory"];
  const BASE_VALIDA = /^wellmart(_[a-z0-9]{1,30})?$/;
  const HOST_ATLAS = /^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+mongodb\.net$/;
  const IDENTIDAD_VALIDA = /^[A-Za-z0-9_.-]{1,64}$/;
  const OPERACION = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
  const ESPERA_POR_OMISION = 60;
  const INTERVALO_DE_SONDEO = 2;
  const LIMITE_DE_SONDEO = 100;

  // Índices de búsqueda que se verifican en cada perfil. "vence" es su campo de caducidad y
  // "referencias" la lista capturada que corresponde a sus documentos.
  const INDICES = {
    local: [
      { coleccion: "session", nombre: "session_text_index", tipo: "texto", ruta: "metadata.title", vence: "expires_at", referencias: "sesiones" },
      { coleccion: "session", nombre: "session_vector_index", tipo: "vector", ruta: "title_embedding", vence: "expires_at", referencias: "sesiones" },
      { coleccion: "customer_memory", nombre: "memory_vector_index", tipo: "vector", ruta: "memory_embedding", vence: "metadata.expires_at", referencias: "memorias" },
    ],
    atlas: [
      { coleccion: "session", nombre: "session_text_index", tipo: "texto", ruta: "metadata.title", vence: "expires_at", referencias: "sesiones" },
      { coleccion: "session", nombre: "session_autoembed_index", tipo: "autoEmbed", ruta: "metadata.title", vence: "expires_at", referencias: "sesiones" },
      { coleccion: "customer_memory", nombre: "memory_autoembed_index", tipo: "autoEmbed", ruta: "content", vence: "metadata.expires_at", referencias: "memorias" },
    ],
  };

  // Alcance permitido: lectura en cualquier colección concreta; escritura solo en las tres
  // colecciones de memoria de la base de destino. Todo lo demás son privilegios de más.
  const ACCIONES_DE_LECTURA = ["find", "listCollections", "listIndexes", "listSearchIndexes", "collStats", "dbStats"];
  const ACCIONES_DE_ESCRITURA = ["insert", "update", "remove"];
  const NECESARIAS = {
    conteo: { session: ["find"], session_event: ["find"], customer_memory: ["find"] },
    captura: { session: ["find"], session_event: ["find"], customer_memory: ["find"] },
    verificacion: { session: ["find"], session_event: ["find"], customer_memory: ["find"] },
    bloqueo: { session: ["find"], session_event: ["find", "insert", "remove"], customer_memory: ["find"] },
    liberacion: { session: ["find"], session_event: ["find", "remove"], customer_memory: ["find"] },
    eliminacion: { session: ["find", "remove"], session_event: ["find", "insert", "update", "remove"], customer_memory: ["find", "remove"] },
  };

  function rechazo(motivo, estado) {
    const e = new Error(motivo);
    e.rf33 = { estado: estado || "rechazado", motivo: motivo };
    return e;
  }

  // ------------------------------------------------------------ entrada

  function leerEntrada(env) {
    let cliente;
    try {
      cliente = idClienteValido(env.WELLMART_CLIENTE_ID);
    } catch (e) {
      throw rechazo("Cliente inválido: se requiere un entero positivo de 64 bits.");
    }
    let modo = env.WELLMART_RF33_MODO;
    const confirmar = env.WELLMART_CONFIRMAR;
    const compatibilidad = modo === undefined || modo === "";
    if (confirmar !== undefined && confirmar !== "" && confirmar !== "0" && confirmar !== "1") throw rechazo("WELLMART_CONFIRMAR solo admite 0 o 1.");
    if (compatibilidad) modo = confirmar === "1" ? "eliminacion" : "conteo";
    else if (confirmar === "1" && modo !== "eliminacion") throw rechazo("Confirmación incoherente: WELLMART_CONFIRMAR contradice el modo.");
    if (!MODOS.includes(modo)) throw rechazo("Modo desconocido.");
    if (modo === "eliminacion" && confirmar !== "1") throw rechazo("Confirmación incompleta: la eliminación exige WELLMART_CONFIRMAR=1.");
    const perfil = env.WELLMART_RF33_PERFIL || "local";
    if (!PERFILES.includes(perfil)) throw rechazo("Perfil desconocido: se admite local o atlas.");
    const base = env.WELLMART_RF33_BASE || "wellmart";
    if (!BASE_VALIDA.test(base)) throw rechazo("Base no admitida: se espera wellmart o wellmart_<sufijo>.");
    const identidad = env.WELLMART_RF33_IDENTIDAD || null;
    if (identidad !== null && !IDENTIDAD_VALIDA.test(identidad)) throw rechazo("Identidad no admitida.");
    if (!identidad && (perfil === "atlas" || MODOS_CON_IDENTIDAD.includes(modo))) {
      throw rechazo("Este modo exige una identidad restringida (WELLMART_RF33_IDENTIDAD); no se admite la cuenta administradora.");
    }
    const operacion = env.WELLMART_RF33_OPERACION || null;
    if (operacion !== null && !OPERACION.test(operacion)) throw rechazo("La operación debe ser un UUID en minúsculas.");
    if (!operacion && MODOS_CON_OPERACION.includes(modo)) throw rechazo("Este modo exige la operación dueña del cerrojo (WELLMART_RF33_OPERACION).");
    let espera = ESPERA_POR_OMISION;
    if (env.WELLMART_RF33_ESPERA !== undefined && env.WELLMART_RF33_ESPERA !== "") {
      if (!/^[0-9]{1,3}$/.test(env.WELLMART_RF33_ESPERA) || Number(env.WELLMART_RF33_ESPERA) > 600) throw rechazo("La espera debe ser un entero de 0 a 600 segundos.");
      espera = Number(env.WELLMART_RF33_ESPERA);
    }
    const host = env.WELLMART_RF33_HOST || null;
    if (perfil === "atlas") {
      if (!host || host.length > 253 || !HOST_ATLAS.test(host)) throw rechazo("Atlas requiere el DNS SRV del cluster (*.mongodb.net).");
    } else if (host) {
      throw rechazo("Destino ambiguo: el perfil local no admite un host de Atlas.");
    }
    if ((modo === "eliminacion" || modo === "verificacion") && !env.WELLMART_RF33_REFERENCIAS) throw rechazo("Faltan las referencias capturadas.");
    return {
      cliente: cliente, modo: modo, perfil: perfil, base: base, host: host, identidad: identidad, operacion: operacion,
      espera: espera, rutaReferencias: env.WELLMART_RF33_REFERENCIAS || null,
    };
  }

  function listaDeIds(valor) {
    return Array.isArray(valor) && valor.every((s) => typeof s === "string" && s.length > 0 && s.length <= 200) && new Set(valor).size === valor.length;
  }

  function leerReferencias(ruta, leerArchivo) {
    let datos;
    try {
      datos = JSON.parse(leerArchivo(ruta));
    } catch (e) {
      throw rechazo("No se pudieron leer las referencias capturadas.");
    }
    if (!datos || !listaDeIds(datos.sesiones) || !listaDeIds(datos.memorias)) throw rechazo("Las referencias capturadas no tienen el formato esperado.");
    return { sesiones: datos.sesiones.slice(), memorias: datos.memorias.slice() };
  }

  // ------------------------------------------------------------ destino

  function comprobarUri(uri, host, base) {
    if (typeof uri !== "string" || uri.trim() !== uri || !uri.startsWith("mongodb+srv://")) throw rechazo("Atlas requiere una URI mongodb+srv.");
    const resto = uri.slice("mongodb+srv://".length);
    const finAutoridad = resto.search(/[/?]/) === -1 ? resto.length : resto.search(/[/?]/);
    const autoridad = resto.slice(0, finAutoridad);
    const hostUri = autoridad.slice(autoridad.lastIndexOf("@") + 1).toLowerCase();
    if (hostUri !== host) throw rechazo("Destino ambiguo: la URI no apunta al host indicado.");
    const despues = resto.slice(finAutoridad);
    const ruta = despues.startsWith("/") ? despues.slice(1).split("?")[0] : "";
    if (ruta !== "" && ruta !== base) throw rechazo("Destino ambiguo: la URI nombra otra base.");
    const consulta = despues.includes("?") ? despues.slice(despues.indexOf("?") + 1).toLowerCase() : "";
    if (/(^|&)(directconnection=|tlsinsecure=|tlsallowinvalidcertificates=|tlsallowinvalidhostnames=|ssl=false|tls=false)/.test(consulta)) {
      throw rechazo("La URI fuerza una conexión directa o desactiva comprobaciones de TLS.");
    }
  }

  function conectar(entrada, contexto) {
    const env = contexto.env;
    if (entrada.perfil === "atlas") {
      const uri = env.WELLMART_RF33_URI;
      delete env.WELLMART_RF33_URI;
      comprobarUri(uri, entrada.host, entrada.base);
      let conexion;
      try {
        conexion = new contexto.Mongo(uri);
      } catch (e) {
        throw rechazo("No se pudo conectar con Atlas (" + causaSegura(e) + ").");
      }
      return conexion.getDB(entrada.base);
    }
    if (env.WELLMART_RF33_URI) throw rechazo("Destino ambiguo: el perfil local no admite una URI.");
    if (entrada.identidad) {
      // Local con identidad restringida: conexión propia al mongod del contenedor, con la clave
      // solo en el entorno de este proceso.
      const clave = env.WELLMART_RF33_CLAVE;
      delete env.WELLMART_RF33_CLAVE;
      if (typeof clave !== "string" || clave === "") throw rechazo("Falta la contraseña de la identidad restringida.");
      let conexion;
      try {
        conexion = new contexto.Mongo("mongodb://" + encodeURIComponent(entrada.identidad) + ":" + encodeURIComponent(clave) + "@127.0.0.1:27017/?directConnection=true&authSource=admin");
      } catch (e) {
        throw rechazo("No se pudo autenticar la identidad restringida (" + causaSegura(e) + ").");
      }
      return conexion.getDB(entrada.base);
    }
    if (!contexto.db) throw rechazo("No hay conexión local.");
    return contexto.db.getSiblingDB(entrada.base);
  }

  function privilegiosIndebidos(privilegios, base) {
    const indebidos = [];
    for (const p of privilegios) {
      const r = (p && p.resource) || {};
      const acciones = (p && p.actions) || [];
      const soloLectura = acciones.every((a) => ACCIONES_DE_LECTURA.includes(a));
      if (r.cluster || r.anyResource) indebidos.push("privilegios de cluster");
      else if (r.db === "" || r.db === undefined || r.collection === undefined) indebidos.push("privilegios sobre cualquier base o colección");
      else if (r.collection === "") {
        if (!soloLectura) indebidos.push(r.db === base ? "escritura o administración de toda la base" : "escritura o administración de otra base");
      } else if (!soloLectura) {
        const propia = r.db === base && COLECCIONES.includes(r.collection);
        if (!propia) indebidos.push(r.db === base ? "escritura en otra colección" : "escritura en otra base");
        else if (acciones.some((a) => !ACCIONES_DE_LECTURA.includes(a) && !ACCIONES_DE_ESCRITURA.includes(a))) indebidos.push("administración de colecciones");
      }
    }
    return Array.from(new Set(indebidos));
  }

  function tieneAcciones(privilegios, base, coleccion, acciones) {
    return acciones.every((accion) => privilegios.some((p) => p && p.resource && p.resource.db === base && p.resource.collection === coleccion && (p.actions || []).includes(accion)));
  }

  function huellaDestino(perfil, hola, base) {
    const nodos = (hola.hosts || []).map((h) => String(h).toLowerCase()).sort();
    return require("crypto").createHash("sha256").update(JSON.stringify([perfil, String(hola.setName || ""), nodos, base])).digest("hex").slice(0, 32);
  }

  function comprobarDestino(base, entrada) {
    let hola;
    try {
      hola = base.hello();
    } catch (e) {
      throw rechazo("No se pudo identificar el destino (" + causaSegura(e) + ").");
    }
    const nodos = (hola.hosts || []).map((h) => String(h).toLowerCase().replace(/:\d+$/, ""));
    if (!hola.setName) throw rechazo("El destino no es un replica set: no admite transacciones.");
    if (entrada.perfil === "atlas" && !(nodos.length > 0 && nodos.every((h) => h.endsWith(".mongodb.net")))) throw rechazo("Destino ambiguo: los nodos no son de Atlas.");
    if (entrada.perfil === "local" && nodos.some((h) => h.endsWith(".mongodb.net"))) throw rechazo("Destino ambiguo: el perfil local apunta a Atlas.");
    if (base.getName() !== entrada.base) throw rechazo("La base efectiva no coincide con la solicitada.");

    let estado;
    try {
      estado = base.runCommand({ connectionStatus: 1, showPrivileges: true });
    } catch (e) {
      throw rechazo("No se pudo leer la identidad (" + causaSegura(e) + ").");
    }
    const info = (estado && estado.authInfo) || {};
    const usuarios = info.authenticatedUsers || [];
    let identidad = "administrador del laboratorio";
    if (entrada.identidad) {
      if (usuarios.length !== 1 || usuarios[0].user !== entrada.identidad) throw rechazo("La identidad autenticada no es la esperada.");
      const privilegios = info.authenticatedUserPrivileges;
      if (!Array.isArray(privilegios)) throw rechazo("No se pudo comprobar el alcance de la identidad: se rechaza.");
      const indebidos = privilegiosIndebidos(privilegios, entrada.base);
      if (indebidos.length > 0) throw rechazo("Permisos indebidos para RF-33: " + indebidos.join(", ") + ".");
      for (const [coleccion, acciones] of Object.entries(NECESARIAS[entrada.modo])) {
        if (!tieneAcciones(privilegios, entrada.base, coleccion, acciones)) throw rechazo("Permisos insuficientes: falta " + acciones.join(", ") + " sobre " + coleccion + ".");
      }
      identidad = "restringida";
    } else if (usuarios.length === 0) {
      throw rechazo("La conexión no está autenticada.");
    }

    let nombres;
    try {
      const r = base.runCommand({ listCollections: 1, nameOnly: true, authorizedCollections: true });
      nombres = ((r && r.cursor && r.cursor.firstBatch) || []).map((c) => c.name);
    } catch (e) {
      throw rechazo("No se pudieron enumerar las colecciones (" + causaSegura(e) + ").");
    }
    const faltan = COLECCIONES.filter((c) => !nombres.includes(c));
    if (faltan.length > 0) throw rechazo("La base no contiene el modelo de memoria: falta " + faltan.join(", ") + ".");
    return {
      destino: entrada.perfil === "atlas" ? "atlas:" + entrada.host + "/" + entrada.base : "local/" + entrada.base,
      huella_destino: huellaDestino(entrada.perfil, hola, entrada.base),
      identidad: identidad,
    };
  }

  // ------------------------------------------------------------ conteo

  function sesionesDe(base, cliente) {
    return base.session.find({ "metadata.customer_id": cliente }, { _id: 1 }).toArray().map((s) => String(s._id));
  }

  function memoriasDe(base, cliente) {
    return base.customer_memory.find({ "metadata.customer_id": cliente }, { _id: 1 }).toArray().map((m) => String(m._id));
  }

  // Cuenta todo lo físico, también lo caducado que el TTL aún no borró.
  function contar(base, cliente) {
    const ahora = new Date();
    const sesiones = sesionesDe(base, cliente);
    return {
      memorias: base.customer_memory.countDocuments({ "metadata.customer_id": cliente }),
      conversaciones: sesiones.length,
      eventos: base.session_event.countDocuments({ session_id: { $in: sesiones }, event_type: { $ne: "RF33_CERROJO" } }),
      caducados: {
        memorias: base.customer_memory.countDocuments({ "metadata.customer_id": cliente, "metadata.expires_at": { $lte: ahora } }),
        conversaciones: base.session.countDocuments({ "metadata.customer_id": cliente, expires_at: { $lte: ahora } }),
        eventos: base.session_event.countDocuments({ session_id: { $in: sesiones }, event_type: { $ne: "RF33_CERROJO" }, expires_at: { $lte: ahora } }),
      },
    };
  }

  // Conversaciones citadas por eventos cuyo padre ya no existe (sin contar los cerrojos). Solo
  // informa: un evento huérfano no capturado no se puede atribuir a nadie.
  function sesionesHuerfanas(base) {
    try {
      const r = base.session_event
        .aggregate([
          { $match: { event_type: { $ne: "RF33_CERROJO" } } },
          { $group: { _id: "$session_id" } },
          { $lookup: { from: "session", localField: "_id", foreignField: "_id", as: "padre" } },
          { $match: { padre: { $size: 0 } } },
          { $count: "total" },
        ])
        .toArray();
      return r.length ? r[0].total : 0;
    } catch (e) {
      return "sin_dato:" + causaSegura(e);
    }
  }

  // ------------------------------------------------------------ verificación de búsqueda

  function leerRuta(doc, ruta) {
    return ruta.split(".").reduce((v, k) => (v === null || v === undefined ? undefined : v[k]), doc);
  }

  function estadoDelIndice(coleccion, nombre) {
    let lista;
    try {
      lista = coleccion.getSearchIndexes(nombre);
    } catch (e) {
      return e && (e.code === 13 || e.codeName === "Unauthorized") ? "sin_permiso" : "error:" + causaSegura(e);
    }
    const indice = (lista || []).find((i) => i.name === nombre);
    if (!indice) return "ausente";
    if (indice.queryable !== true) return "no_consultable";
    if (indice.status && indice.status !== "READY") return "estado_" + String(indice.status).toLowerCase();
    return "listo";
  }

  // Sin consulta, el índice de texto busca cualquier título del cliente (exists): un cero no
  // depende de las palabras. Las vectoriales con filtro por cliente devuelven sus documentos con
  // cualquier consulta.
  function etapa(def, cliente, ahora, consulta) {
    const vence = {};
    vence[def.vence] = { $gt: ahora };
    if (def.tipo === "texto") {
      return {
        $search: {
          index: def.nombre,
          compound: {
            must: [consulta && consulta.texto ? { text: { query: consulta.texto, path: def.ruta } } : { exists: { path: def.ruta } }],
            filter: [{ equals: { path: "metadata.customer_id", value: cliente } }, { range: { path: def.vence, gt: ahora } }],
          },
        },
      };
    }
    const filtro = { $and: [{ "metadata.customer_id": cliente }, vence] };
    if (def.tipo === "vector") return { $vectorSearch: { index: def.nombre, path: def.ruta, queryVector: consulta.vector, exact: true, limit: LIMITE_DE_SONDEO, filter: filtro } };
    return { $vectorSearch: { index: def.nombre, path: def.ruta, query: { text: consulta.texto }, numCandidates: LIMITE_DE_SONDEO, limit: LIMITE_DE_SONDEO, filter: filtro } };
  }

  function buscar(coleccion, def, cliente, ahora, consulta) {
    return coleccion.aggregate([etapa(def, cliente, ahora, consulta), { $limit: LIMITE_DE_SONDEO }, { $project: { _id: 1 } }]).toArray().map((d) => String(d._id));
  }

  // Un documento vigente de otro cliente que el índice debe encontrar: el control positivo.
  function candidatoDeControl(coleccion, def, cliente, ahora) {
    const filtro = { "metadata.customer_id": { $exists: true, $ne: cliente } };
    filtro[def.vence] = { $gt: ahora };
    filtro[def.ruta] = { $exists: true };
    const doc = coleccion.find(filtro).sort({ _id: 1 }).limit(1).toArray()[0];
    if (!doc) return null;
    const valor = leerRuta(doc, def.ruta);
    if (def.tipo === "vector" && !Array.isArray(valor)) return null;
    if (def.tipo !== "vector" && (typeof valor !== "string" || valor.trim() === "")) return null;
    return { id: String(doc._id), cliente: leerRuta(doc, "metadata.customer_id"), texto: def.tipo === "vector" ? null : valor, vector: def.tipo === "vector" ? valor : null };
  }

  // objetivo: resultados del cliente que estaban capturados (residuos). otros: resultados del
  // cliente no capturados (con la exclusión activa también son residuos; sin ella, altas
  // posteriores legítimas).
  function comprobarIndice(base, def, cliente, capturados, exclusion, espera, reloj, dormir) {
    const coleccion = base.getCollection(def.coleccion);
    const inicio = reloj();
    let listado = estadoDelIndice(coleccion, def.nombre);
    let candidato = null;
    let control = null;
    let objetivo = null;
    let otros = null;
    let error = null;
    let sondeos = 0;
    while (listado !== "ausente") {
      sondeos++;
      const ahora = new Date();
      try {
        candidato = candidato || candidatoDeControl(coleccion, def, cliente, ahora);
        control = candidato ? (buscar(coleccion, def, candidato.cliente, ahora, candidato).includes(candidato.id) ? "encontrado" : "no_encontrado") : "sin_candidato";
        if (def.tipo === "vector" && !candidato) {
          objetivo = null;
          otros = null;
        } else {
          const vistos = buscar(coleccion, def, cliente, ahora, def.tipo === "texto" ? null : candidato || { texto: "verificación de borrado" });
          objetivo = vistos.filter((x) => capturados.includes(x)).length;
          otros = vistos.length - objetivo;
        }
        error = null;
      } catch (e) {
        error = causaSegura(e);
        control = "error";
        objetivo = null;
        otros = null;
      }
      // Con el índice funcionando (control encontrado) el resultado es definitivo: la búsqueda solo
      // devuelve documentos que existen. Sin candidato no hay nada que esperar.
      if (control === "encontrado" && objetivo !== null) break;
      if (control === "sin_candidato") break;
      if ((reloj() - inicio) / 1000 >= espera) break;
      dormir(INTERVALO_DE_SONDEO * 1000);
      if (listado !== "listo" && listado !== "sin_permiso") listado = estadoDelIndice(coleccion, def.nombre);
    }
    let estado;
    if (listado === "ausente") estado = "indisponible";
    else if (control === "sin_candidato") estado = "sin_control";
    else if (control !== "encontrado") estado = "indisponible";
    else if (objetivo > 0 || (exclusion && otros > 0)) estado = "con_resultados";
    else estado = "ok";
    const r = { indice: def.nombre, listado: listado, control: control, objetivo: objetivo, otros: otros, sondeos: sondeos, segundos: Math.round((reloj() - inicio) / 100) / 10, estado: estado };
    if (error) r.error = error;
    return r;
  }

  function verificar(base, entrada, referencias, contexto) {
    const cliente = entrada.cliente;
    const bloqueo = estadoBloqueo(base, cliente);
    const exclusion = Boolean(entrada.operacion && bloqueo && bloqueo.operacion === entrada.operacion);
    const sesionesAhora = sesionesDe(base, cliente);
    const memoriasAhora = memoriasDe(base, cliente);
    const nuevasSesiones = sesionesAhora.filter((s) => !referencias.sesiones.includes(s));
    const restantes = {
      conversaciones: referencias.sesiones.length ? base.session.countDocuments({ _id: { $in: referencias.sesiones } }) : 0,
      eventos: referencias.sesiones.length ? base.session_event.countDocuments({ session_id: { $in: referencias.sesiones }, event_type: { $ne: "RF33_CERROJO" } }) : 0,
      memorias: referencias.memorias.length ? base.customer_memory.countDocuments({ _id: { $in: referencias.memorias } }) : 0,
    };
    const noCapturados = {
      conversaciones: nuevasSesiones.length,
      eventos: nuevasSesiones.length ? base.session_event.countDocuments({ session_id: { $in: nuevasSesiones }, event_type: { $ne: "RF33_CERROJO" } }) : 0,
      memorias: memoriasAhora.filter((m) => !referencias.memorias.includes(m)).length,
    };
    const indices = INDICES[entrada.perfil].map((def) =>
      comprobarIndice(base, def, cliente, referencias[def.referencias], exclusion, entrada.espera, contexto.reloj, contexto.dormir)
    );
    const motivos = [];
    if (restantes.conversaciones + restantes.eventos + restantes.memorias > 0) motivos.push("quedan documentos capturados del cliente");
    const totalNoCapturados = noCapturados.conversaciones + noCapturados.eventos + noCapturados.memorias;
    if (exclusion && totalNoCapturados > 0) motivos.push("hay datos del cliente no capturados durante la exclusión");
    for (const i of indices) {
      if (i.estado === "sin_control") motivos.push(i.indice + ": sin control positivo, búsqueda sin verificar");
      else if (i.estado !== "ok") motivos.push(i.indice + ": " + i.estado);
    }
    return {
      verificado: motivos.length === 0,
      exclusion_activa: exclusion,
      restantes: restantes,
      no_capturados: noCapturados,
      altas_posteriores: exclusion ? 0 : totalNoCapturados,
      indices: indices,
      sesiones_huerfanas_en_eventos: sesionesHuerfanas(base),
      motivos: motivos,
    };
  }

  // ------------------------------------------------------------ ejecución

  function exigirBloqueo(base, entrada) {
    const b = estadoBloqueo(base, entrada.cliente);
    if (!b || b.operacion !== entrada.operacion) throw rechazo("La operación no tiene el cerrojo del cliente.", "sin_bloqueo");
  }

  function eliminar(base, entrada, referencias, contexto, salida) {
    exigirBloqueo(base, entrada);
    const previo = contar(base, entrada.cliente);
    salida.previo = previo;
    let borrado;
    try {
      borrado = eliminarDatosDeCliente(base, entrada.cliente, { operacion: entrada.operacion, sesionesEsperadas: referencias.sesiones });
    } catch (e) {
      if (!e.rf33) throw e;
      salida.estado = e.rf33.estado;
      salida.motivo = e.rf33.motivo;
      if (e.rf33.causa) salida.causa = e.rf33.causa;
      if (e.rf33.estado !== "desconocido") {
        // Fallo antes de confirmar: ninguna cifra previa puede haber bajado.
        const despues = contar(base, entrada.cliente);
        salida.tras_reversion = despues;
        salida.reversion_integra = despues.memorias >= previo.memorias && despues.conversaciones >= previo.conversaciones && despues.eventos >= previo.eventos;
      }
      return;
    }
    salida.confirmado = { memorias: borrado.memorias, conversaciones: borrado.sesiones, eventos: borrado.eventos, intentos: borrado.intentos };
    Object.assign(salida, { memorias: borrado.memorias, conversaciones: borrado.sesiones, eventos: borrado.eventos });
    // Comprobación posterior separada, con la exclusión todavía activa. Si falla, el borrado sigue
    // confirmado y la verificación queda pendiente.
    try {
      const v = verificar(base, entrada, referencias, contexto);
      Object.assign(salida, { estado: v.verificado ? "verificado" : "verificacion_pendiente", verificacion: v });
    } catch (e) {
      Object.assign(salida, { estado: "verificacion_pendiente", verificacion: { verificado: false, motivos: ["error: " + causaSegura(e)] } });
    }
  }

  function ejecutar(contexto) {
    const inicio = contexto.reloj();
    const salida = { requisito: "RF-33" };
    let entrada;
    try {
      entrada = leerEntrada(contexto.env);
      Object.assign(salida, { cliente: String(entrada.cliente), modo: entrada.modo, perfil: entrada.perfil, base: entrada.base });
      const referencias = entrada.rutaReferencias ? leerReferencias(entrada.rutaReferencias, contexto.leerArchivo) : null;
      const base = conectar(entrada, contexto);
      Object.assign(salida, comprobarDestino(base, entrada));

      if (entrada.modo === "conteo") {
        Object.assign(salida, { estado: "conteo" }, contar(base, entrada.cliente), { bloqueo: estadoBloqueo(base, entrada.cliente) });
      } else if (entrada.modo === "bloqueo") {
        const r = bloquearCliente(base, entrada.cliente, entrada.operacion);
        Object.assign(salida, { estado: "bloqueado", reanudado: r.reanudado });
      } else if (entrada.modo === "captura") {
        exigirBloqueo(base, entrada);
        Object.assign(salida, { estado: "captura" }, contar(base, entrada.cliente), { sesiones: sesionesDe(base, entrada.cliente), memorias_ids: memoriasDe(base, entrada.cliente) });
      } else if (entrada.modo === "verificacion") {
        const v = verificar(base, entrada, referencias, contexto);
        Object.assign(salida, { estado: v.verificado ? "verificado" : "verificacion_pendiente", verificacion: v });
      } else if (entrada.modo === "liberacion") {
        Object.assign(salida, liberarCliente(base, entrada.cliente, entrada.operacion));
      } else {
        eliminar(base, entrada, referencias, contexto, salida);
      }
    } catch (e) {
      if (e.rf33) {
        salida.estado = e.rf33.estado;
        salida.motivo = e.rf33.motivo;
      } else {
        // Un fallo inesperado después de empezar a borrar deja el resultado sin conocer.
        salida.estado = entrada && entrada.modo === "eliminacion" && salida.previo ? "desconocido" : "error";
        salida.motivo = "Fallo inesperado (" + causaSegura(e) + ").";
      }
    }
    salida.duracion_ms = contexto.reloj() - inicio;
    return salida;
  }

  return { ejecutar: ejecutar, leerEntrada: leerEntrada, comprobarUri: comprobarUri, privilegiosIndebidos: privilegiosIndebidos, INDICES: INDICES };
})();

if (typeof RF33_SIN_EJECUTAR === "undefined") {
  if (typeof eliminarDatosDeCliente !== "function") load(__dirname + "/05-consultas-memoria.js");
  print(
    "RESULTADO_RF33=" +
      JSON.stringify(
        RF33.ejecutar({
          env: process.env,
          // Con mongosh --nodb (Atlas o identidad local) leer db lanza "No connected database".
          db: (function () {
            try {
              return typeof db === "undefined" ? null : db;
            } catch (e) {
              return null;
            }
          })(),
          Mongo: typeof Mongo === "undefined" ? null : Mongo,
          leerArchivo: (ruta) => require("fs").readFileSync(ruta, "utf8"),
          reloj: () => Date.now(),
          dormir: (ms) => sleep(ms),
        })
      )
  );
}
