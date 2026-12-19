// Operaciones de memoria de Wellmart ROC. Es una biblioteca: define funciones y no
// ejecuta nada.
//
//   load("05-consultas-memoria.js")
//   const base = db.getSiblingDB("wellmart")
//
// Corto plazo (RF-03): son las operaciones que debe ofrecer el almacén de Session
// Memory de Spring AI sobre MongoDB.
// Historial (RF-30): las conversaciones de un cliente, por página o buscadas por su
// título de tres formas: texto, semántica e híbrida, como las fuentes (RF-23).
// Largo plazo (RF-04): memorias aprobadas por un operador, recuperadas por significado.
//
// Vigencia (MDB-07): el borrado físico por TTL en MongoDB no es instantáneo (corre cada
// ~60 s). Todas las lecturas y actualizaciones filtran además expires_at > ahora para
// impedir leer o resucitar registros ya vencidos.
// Aislamiento (MDB-06): toda operación sobre datos de cliente valida que clienteId sea
// un entero positivo y restringe la consulta o escritura a ese customer_id.

// Entero de 64 bits, como el cliente_id de PostgreSQL.
function largo(n) {
  return NumberLong(String(n));
}

// Valida que clienteId sea un entero positivo escalar antes de convertirlo a Long.
function idClienteValido(clienteId) {
  if (clienteId === undefined || clienteId === null || typeof clienteId === "boolean") {
    throw new Error("Se requiere un clienteId entero positivo.");
  }
  if (typeof clienteId === "object") {
    const tipoBson = clienteId._bsontype || (clienteId.constructor && clienteId.constructor.name);
    if (tipoBson !== "Long" && tipoBson !== "Int32") {
      throw new Error("clienteId inválido: debe ser un entero positivo.");
    }
  }
  const texto = String(clienteId);
  if (texto !== texto.trim() || !/^[1-9][0-9]*$/.test(texto)) {
    throw new Error("clienteId inválido: debe ser un entero positivo sin espacios.");
  }
  if (BigInt(texto) > 9223372036854775807n) {
    throw new Error("clienteId inválido: excede el máximo de un entero de 64 bits.");
  }
  const resultado = NumberLong(texto);
  if (String(resultado) !== texto) {
    throw new Error("clienteId inválido: cambió su representación numérica.");
  }
  return resultado;
}

const DIAS_DE_SESION = 30;
const MESES_DE_MEMORIA = 12;
// Tamaños de página del historial de conversaciones de un cliente.
const TAMANOS_DE_PAGINA = [50, 75, 100];
// Resultados que devuelve una búsqueda en el historial: 50 por omisión, 100 como máximo.
const RESULTADOS_DE_HISTORIAL = 50;
const MAXIMO_DE_HISTORIAL = 100;
// Resultados que cada búsqueda aporta a la fusión de la híbrida del historial.
const POR_BUSQUEDA_DE_HISTORIAL = 100;

function caducidadDeSesion(desde) {
  return new Date(desde.getTime() + DIAS_DE_SESION * 24 * 60 * 60 * 1000);
}

function caducidadDeMemoria(desde) {
  const d = new Date(desde.getTime());
  d.setUTCMonth(d.getUTCMonth() + MESES_DE_MEMORIA);
  return d;
}

// Ejecuta "operacion" dentro de una transacción: o se escribe todo o no se escribe nada.
function enTransaccion(base, operacion) {
  const sesionDeBase = base.getMongo().startSession();
  try {
    let resultado;
    sesionDeBase.withTransaction(() => {
      resultado = operacion(sesionDeBase.getDatabase(base.getName()));
    });
    return resultado;
  } finally {
    sesionDeBase.endSession();
  }
}

function sesionVigente(base, sesionId, ahora) {
  return base.session.countDocuments({ _id: sesionId, expires_at: { $gt: ahora } }, { limit: 1 }) === 1;
}

// ---------------------------------------------------------------- corto plazo

// Crea la conversación. clienteId es opcional: una consulta general no tiene cliente.
// Con cliente, la alta pasa por la exclusión de RF-33: si el cliente se está eliminando, se rechaza.
function crearSesion(base, sesionId, operador, clienteId) {
  idDeConversacionValido(sesionId);
  const ahora = new Date();
  const metadata = { principal_name: operador };
  if (clienteId !== undefined && clienteId !== null) metadata.customer_id = idClienteValido(clienteId);
  const doc = {
    _id: sesionId,
    created_at: ahora,
    expires_at: caducidadDeSesion(ahora),
    event_version: largo(0),
    last_seq: largo(0),
    metadata: metadata,
  };
  if (metadata.customer_id === undefined) {
    base.session.insertOne(doc);
    return;
  }
  enTransaccion(base, (b) => {
    tocarExclusion(b, metadata.customer_id);
    b.session.insertOne(doc);
  });
}

// Agrega eventos a la bitácora solo si la conversación sigue vigente y nadie escribió
// desde que se leyó la versión. Devuelve false, sin escribir nada, cuando la versión
// ya cambió o cuando la conversación ya caducó.
// Son tres pasos dentro de una transacción:
//   1. Sube la versión de la conversación vigente, reserva los números de orden y mueve su caducidad.
//   2. Inserta los eventos nuevos.
//   3. Mueve la caducidad de los eventos anteriores a la misma fecha.
// El paso 3 solo toca expires_at. El contenido de un evento ya escrito no cambia nunca.
function agregarEventos(base, sesionId, eventos, versionEsperada) {
  idDeConversacionValido(sesionId);
  eventos.forEach((e) => idDeConversacionValido(e.id));
  return enTransaccion(base, (b) => {
    const ahora = new Date();
    const caduca = caducidadDeSesion(ahora);
    const sesion = b.session.findOneAndUpdate(
      { _id: sesionId, event_version: largo(versionEsperada), expires_at: { $gt: ahora } },
      { $inc: { event_version: largo(1), last_seq: largo(eventos.length) }, $set: { expires_at: caduca } },
      { returnDocument: "after" }
    );
    if (!sesion) return false;
    // Exclusión de RF-33: una conversación de un cliente en eliminación no recibe eventos.
    if (sesion.metadata && sesion.metadata.customer_id !== undefined) tocarExclusion(b, sesion.metadata.customer_id);

    const primero = Number(sesion.last_seq) - eventos.length + 1;
    b.session_event.insertMany(
      eventos.map((e, i) => {
        const doc = {
          _id: e.id,
          session_id: sesionId,
          seq: largo(primero + i),
          timestamp: ahora,
          event_type: e.eventType || "MESSAGE",
          payload: e.payload || {},
          metadata: e.metadata || {},
          expires_at: caduca,
        };
        if (e.messageType) doc.message_type = e.messageType;
        if (e.text) doc.message_content = e.text;
        return doc;
      })
    );
    // Toda la conversación caduca junta: 30 días después del último mensaje.
    b.session_event.updateMany({ session_id: sesionId, expires_at: { $ne: caduca } }, { $set: { expires_at: caduca } });
    return true;
  });
}

// Los últimos eventos del registro completo de una conversación vigente, del más antiguo
// al más reciente. No tiene en cuenta las compactaciones: para lo que se envía al modelo,
// usar vistaActiva.
function ultimosEventos(base, sesionId, cuantos) {
  const ahora = new Date();
  if (!sesionVigente(base, sesionId, ahora)) return [];
  return base.session_event
    .find({ session_id: sesionId, expires_at: { $gt: ahora } })
    .sort({ seq: -1 })
    .limit(cuantos)
    .toArray()
    .reverse();
}

// La compactación más reciente de una conversación vigente, o null si no hay ninguna.
function ultimaCompactacion(base, sesionId, instante) {
  const ahora = instante || new Date();
  if (!sesionVigente(base, sesionId, ahora)) return null;
  return (
    base.session_event
      .find({ session_id: sesionId, event_type: "COMPACTION", expires_at: { $gt: ahora } })
      .sort({ seq: -1 })
      .limit(1)
      .toArray()[0] || null
  );
}

// La vista activa: lo que se envía al modelo. Sin compactación es el registro completo.
// Con compactación son los eventos que nombra la más reciente, en ese orden, y después
// todo lo agregado desde ella. idsNombrados son esos identificadores: Spring AI los
// guarda en el payload del evento COMPACTION y el almacén los lee con su códec.
function vistaActiva(base, sesionId, idsNombrados) {
  const ahora = new Date();
  if (!sesionVigente(base, sesionId, ahora)) return [];
  const frontera = ultimaCompactacion(base, sesionId, ahora);
  if (!frontera) {
    return base.session_event.find({ session_id: sesionId, expires_at: { $gt: ahora } }).sort({ seq: 1 }).toArray();
  }
  const ids = idsNombrados || [];
  const porId = {};
  base.session_event.find({ session_id: sesionId, _id: { $in: ids }, expires_at: { $gt: ahora } }).forEach((e) => {
    porId[e._id] = e;
  });
  const nombrados = ids.filter((id) => porId[id]).map((id) => porId[id]);
  const posteriores = base.session_event
    .find({ session_id: sesionId, seq: { $gt: frontera.seq }, _id: { $nin: ids }, expires_at: { $gt: ahora } })
    .sort({ seq: 1 })
    .toArray();
  return nombrados.concat(posteriores);
}

// Los eventos de un turno de una conversación vigente, en orden. Con ellos se arma el
// rastro de la respuesta (RF-10).
function eventosDeTurno(base, sesionId, turnoId) {
  const ahora = new Date();
  if (!sesionVigente(base, sesionId, ahora)) return [];
  return base.session_event
    .find({ session_id: sesionId, "metadata.turn_id": turnoId, expires_at: { $gt: ahora } })
    .sort({ seq: 1 })
    .toArray();
}

// Historial de conversaciones vigentes de un cliente, una página.
//   opciones = { orden: "desc" | "asc", pagina: 1, 2, 3..., tamano: 50 | 75 | 100 }
// Por omisión: de la más reciente a la más antigua, primera página, 50 por página.
function sesionesDeCliente(base, clienteId, opciones) {
  const idCliente = idClienteValido(clienteId);
  const o = opciones || {};
  const tamano = o.tamano || TAMANOS_DE_PAGINA[0];
  if (!TAMANOS_DE_PAGINA.includes(tamano)) throw new Error("El tamaño de página debe ser 50, 75 o 100.");
  const pagina = Math.max(1, o.pagina || 1);
  const ahora = new Date();
  const filtro = { "metadata.customer_id": idCliente, expires_at: { $gt: ahora } };
  return {
    total: base.session.countDocuments(filtro),
    pagina: pagina,
    tamano: tamano,
    sesiones: base.session
      .find(filtro, { title_embedding: 0 })
      .sort({ created_at: o.orden === "asc" ? 1 : -1, _id: 1 })
      .skip((pagina - 1) * tamano)
      .limit(tamano)
      .toArray(),
  };
}

// Pone el título a una conversación vigente, junto con su vector. El título es el inicio
// de la primera pregunta; el vector se calcula con él como documento, igual que los de
// faq y policy (RF-34). Solo se pone una vez: devuelve false si la conversación ya
// tenía título o ya caducó.
function ponerTitulo(base, sesionId, titulo, vector) {
  if (typeof titulo !== "string" || titulo.trim() === "") throw new Error("Se requiere un título.");
  const ahora = new Date();
  return (
    base.session.updateOne(
      { _id: sesionId, expires_at: { $gt: ahora }, "metadata.title": { $exists: false } },
      { $set: { "metadata.title": titulo.trim(), title_embedding: vector } }
    ).modifiedCount === 1
  );
}

function limiteDeHistorial(limite) {
  const n = limite === undefined || limite === null ? RESULTADOS_DE_HISTORIAL : limite;
  if (!Number.isInteger(n) || n < 1 || n > MAXIMO_DE_HISTORIAL) throw new Error("El límite debe ser un entero de 1 a 100.");
  return n;
}

function consultaDeHistorial(consulta) {
  if (typeof consulta !== "string" || consulta.trim() === "") throw new Error("Se requiere el texto a buscar.");
  return consulta.trim();
}

// El puntaje mínimo es opcional. Si se indica, debe ser un número entre 0 y 1.
function puntajeMinimoDeHistorial(puntajeMinimo) {
  if (puntajeMinimo === undefined || puntajeMinimo === null) return null;
  if (typeof puntajeMinimo !== "number" || !Number.isFinite(puntajeMinimo) || puntajeMinimo < 0 || puntajeMinimo > 1) {
    throw new Error("El puntaje mínimo debe ser un número entre 0 y 1.");
  }
  return puntajeMinimo;
}

// Etapa $search sobre el título, solo de ese cliente y de conversaciones vigentes.
function etapaTextoDeHistorial(idCliente, consulta, ahora) {
  return {
    $search: {
      index: "session_text_index",
      compound: {
        must: [{ text: { query: consulta, path: "metadata.title" } }],
        filter: [{ equals: { path: "metadata.customer_id", value: idCliente } }, { range: { path: "expires_at", gt: ahora } }],
      },
    },
  };
}

// Etapa $vectorSearch sobre el vector del título. Búsqueda exacta: el filtro deja solo
// las conversaciones de un cliente, que son pocas.
function etapaVectorialDeHistorial(idCliente, vectorConsulta, ahora, limite) {
  return {
    $vectorSearch: {
      index: "session_vector_index",
      path: "title_embedding",
      queryVector: vectorConsulta,
      exact: true,
      limit: limite,
      filter: { $and: [{ "metadata.customer_id": idCliente }, { expires_at: { $gt: ahora } }] },
    },
  };
}

// Después de buscar se vuelve a filtrar por cliente y vigencia (MDB-06, MDB-07), y no
// se devuelve el vector.
function cierreDeHistorial(idCliente, ahora, puntaje, puntajeMinimo) {
  const minimo = puntajeMinimoDeHistorial(puntajeMinimo);
  const cierre = [
    { $match: { "metadata.customer_id": idCliente, expires_at: { $gt: ahora } } },
    { $set: { score: { $meta: puntaje } } },
  ];
  if (minimo !== null) cierre.push({ $match: { score: { $gte: minimo } } });
  cierre.push({ $project: { title_embedding: 0, detallesFusion: 0 } });
  return cierre;
}

// 1. Texto: palabras del título. No necesita vector.
function busquedaTextoDeHistorial(base, clienteId, consulta, limite) {
  const idCliente = idClienteValido(clienteId);
  const ahora = new Date();
  return base.session.aggregate(
    [etapaTextoDeHistorial(idCliente, consultaDeHistorial(consulta), ahora), { $limit: limiteDeHistorial(limite) }].concat(
      cierreDeHistorial(idCliente, ahora, "searchScore")
    )
  );
}

// 2. Semántica: el sentido del título. vectorConsulta se calcula como consulta, no como
// documento. Devuelve las más cercanas aunque ninguna se parezca mucho. El parámetro
// opcional puntajeMinimo filtra por vectorSearchScore; sin él conserva ese comportamiento.
function busquedaSemanticaDeHistorial(base, clienteId, vectorConsulta, limite, puntajeMinimo) {
  const idCliente = idClienteValido(clienteId);
  const ahora = new Date();
  return base.session.aggregate(
    [etapaVectorialDeHistorial(idCliente, vectorConsulta, ahora, limiteDeHistorial(limite))].concat(
      cierreDeHistorial(idCliente, ahora, "vectorSearchScore", puntajeMinimo)
    )
  );
}

// 3. Híbrida: fusiona las dos anteriores por posición (reciprocal rank fusion), como
// busquedaHibrida de 02-consultas-busqueda.js. Con puntajeMinimo, un resultado entra
// si coincide por texto o si su parte semántica alcanza el mínimo; sin él no cambia.
function busquedaHibridaDeHistorial(base, clienteId, consulta, vectorConsulta, limite, puntajeMinimo) {
  const idCliente = idClienteValido(clienteId);
  const minimo = puntajeMinimoDeHistorial(puntajeMinimo);
  const ahora = new Date();
  const fusion = {
    input: {
      pipelines: {
        semantica: [etapaVectorialDeHistorial(idCliente, vectorConsulta, ahora, POR_BUSQUEDA_DE_HISTORIAL)],
        texto: [etapaTextoDeHistorial(idCliente, consultaDeHistorial(consulta), ahora), { $limit: POR_BUSQUEDA_DE_HISTORIAL }],
      },
    },
    combination: { weights: { semantica: 1, texto: 1 } },
  };
  if (minimo !== null) fusion.scoreDetails = true;
  const pipeline = [{ $rankFusion: fusion }];
  if (minimo !== null) {
    pipeline.push(
      { $set: { detallesFusion: { $meta: "scoreDetails" } } },
      {
        $match: {
          $or: [
            { "detallesFusion.details": { $elemMatch: { inputPipelineName: "texto", value: { $exists: true } } } },
            { "detallesFusion.details": { $elemMatch: { inputPipelineName: "semantica", value: { $gte: minimo } } } },
          ],
        },
      }
    );
  }
  pipeline.push({ $limit: limiteDeHistorial(limite) });
  return base.session.aggregate(pipeline.concat(cierreDeHistorial(idCliente, ahora, "score")));
}

// ---------------------------------------------------------------- largo plazo

// Guarda una memoria que un operador ya aprobó.
//   memoria = { id, clienteId, kind: "fact" | "summary", key, content, vector, sesionId, aprobadaPor }
// Un dato (fact) con la misma clave reemplaza al anterior del mismo cliente, en una
// sola operación. Si dos operadores guardan la misma clave a la vez, el índice único
// rechaza a uno y este reintenta: entonces reemplaza al otro.
function guardarMemoria(base, memoria) {
  const idCliente = idClienteValido(memoria.clienteId);
  const ahora = new Date();
  const metadata = {
    customer_id: idCliente,
    kind: memoria.kind,
    session_id: memoria.sesionId,
    approved_by: memoria.aprobadaPor,
    approved_at: ahora,
    last_used_at: ahora,
    expires_at: caducidadDeMemoria(ahora),
  };
  const documento = { _id: memoria.id, content: memoria.content, metadata: metadata };
  if (memoria.vector !== undefined && memoria.vector !== null) documento.memory_embedding = memoria.vector;
  if (memoria.kind !== "fact") {
    enTransaccion(base, (b) => {
      tocarExclusion(b, idCliente);
      b.customer_memory.insertOne(documento);
    });
    return memoria.id;
  }
  metadata.key = memoria.key;
  const filtro = { "metadata.customer_id": metadata.customer_id, "metadata.kind": "fact", "metadata.key": memoria.key };
  const cambio = { $set: { content: memoria.content, metadata: metadata }, $setOnInsert: { _id: memoria.id } };
  if (documento.memory_embedding !== undefined) cambio.$set.memory_embedding = documento.memory_embedding;
  else cambio.$unset = { memory_embedding: "" };
  for (let intento = 0; ; intento++) {
    try {
      return enTransaccion(base, (b) => {
        tocarExclusion(b, idCliente);
        return b.customer_memory.findOneAndUpdate(filtro, cambio, { upsert: true, returnDocument: "after", projection: { _id: 1 } })._id;
      });
    } catch (e) {
      if (e.rf33 || e.code !== 11000 || intento > 0) throw e;
    }
  }
}

// Lista las memorias vigentes del cliente, de la más reciente a la más antigua.
// Cada consulta por tipo aprovecha memoria_cliente: customer_id + kind + approved_at.
function memoriasDeCliente(base, clienteId) {
  const idCliente = idClienteValido(clienteId);
  const ahora = new Date();
  const memorias = [];
  for (const tipo of ["fact", "summary"]) {
    base.customer_memory
      .find(
        { "metadata.customer_id": idCliente, "metadata.kind": tipo, "metadata.expires_at": { $gt: ahora } },
        { memory_embedding: 0 }
      )
      .sort({ "metadata.approved_at": -1 })
      .forEach((memoria) => memorias.push(memoria));
  }
  return memorias.sort((a, b) => {
    const porFecha = b.metadata.approved_at.getTime() - a.metadata.approved_at.getTime();
    return porFecha !== 0 ? porFecha : a._id.localeCompare(b._id);
  });
}

// Las memorias vigentes de un cliente más cercanas a la pregunta. Búsqueda exacta: un
// cliente tiene pocas memorias y el filtro deja muy pocos candidatos.
// Recuperar una memoria no renueva su caducidad. Solo se renuevan, con renovarUso, las
// que la respuesta usó: las que quedan en metadata.memory_ids del evento de la respuesta.
function memoriasRelevantes(base, clienteId, vectorConsulta, limite) {
  const idCliente = idClienteValido(clienteId);
  const ahora = new Date();
  return base.customer_memory.aggregate([
    {
      $vectorSearch: {
        index: "memory_vector_index",
        path: "memory_embedding",
        queryVector: vectorConsulta,
        exact: true,
        limit: limite || 5,
        filter: {
          $and: [
            { "metadata.customer_id": idCliente },
            { "metadata.expires_at": { $gt: ahora } },
          ],
        },
      },
    },
    { $match: { "metadata.customer_id": idCliente, "metadata.expires_at": { $gt: ahora } } },
    { $set: { score: { $meta: "vectorSearchScore" } } },
    { $project: { memory_embedding: 0 } },
  ]);
}

// Una memoria vigente del cliente que se usó en una respuesta vive 12 meses más.
// Restringe la escritura al customer_id indicado (MDB-06) y a memorias no vencidas (MDB-07).
function renovarUso(base, clienteId, ids) {
  const idCliente = idClienteValido(clienteId);
  if (!Array.isArray(ids) || ids.length === 0) return 0;
  const ahora = new Date();
  return base.customer_memory.updateMany(
    {
      _id: { $in: ids },
      "metadata.customer_id": idCliente,
      "metadata.expires_at": { $gt: ahora },
    },
    { $set: { "metadata.last_used_at": ahora, "metadata.expires_at": caducidadDeMemoria(ahora) } }
  ).modifiedCount;
}

// ---------------------------------------------------------------- RF-33

// Derecho de eliminación (RF-33, POL-PRIV-003).
//
// Exclusión por cliente. El cerrojo es un documento de session_event con _id y session_id
// "rf33-cerrojo-<cliente>" (cumple el validador; ninguna lectura de la aplicación lo ve, porque
// todas filtran por un session_id real o por MESSAGE con texto). Todo escritor que crea datos de
// un cliente (alta de conversación, eventos, memoria) inserta y retira esa misma clave dentro de
// su transacción (tocarExclusion):
//   - si hay un cerrojo confirmado, la inserción falla por clave duplicada y la escritura se
//     rechaza con el estado "cliente_en_eliminacion";
//   - si coincide con la toma del cerrojo, MongoDB detecta el conflicto de escritura y los ordena.
// Así cada escritura queda confirmada antes del cerrojo o rechazada. No deja documentos: el
// escritor retira la clave en la misma transacción.
//
// El operador toma el cerrojo (bloquearCliente) ANTES de capturar, borra y verifica con él puesto,
// y lo libera al final. Si el proceso se interrumpe, el cerrojo queda: el cliente sigue sin admitir
// escrituras hasta que se verifique y se libere con la misma operación (falla cerrado).
const PREFIJO_CERROJO = "rf33-cerrojo-";
const TIPO_CERROJO = "RF33_CERROJO";
const FIN_DEL_CERROJO = new Date("9999-12-31T23:59:59Z");
// Separación entre coordinación y datos (R2, P07-D): toda operación sobre datos de conversación
// excluye el tipo RF33_CERROJO y toda operación de coordinación lo exige. Además, el prefijo
// rf33-cerrojo- queda reservado: no se admite como identificador de conversación ni de evento nuevo.
const SIN_CERROJOS = { $ne: TIPO_CERROJO };

function idDeConversacionValido(id) {
  if (typeof id !== "string" || id.length === 0) throw new Error("Se requiere un identificador de texto.");
  if (id.startsWith(PREFIJO_CERROJO)) throw new Error("Identificador reservado para la coordinación de RF-33.");
  return id;
}

function esDocumentoDeCerrojo(doc) {
  return Boolean(doc && doc.event_type === TIPO_CERROJO && doc.session_id === doc._id && doc.metadata && doc.metadata.rf33);
}
const OPERACION_VALIDA = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const INTENTOS_DE_ELIMINACION = 3;

function idCerrojo(clienteId) {
  return PREFIJO_CERROJO + String(idClienteValido(clienteId));
}

function documentoCerrojo(clienteId, estado, operacion) {
  const ahora = new Date();
  const id = idCerrojo(clienteId);
  const rf33 = { estado: estado, desde: ahora };
  if (operacion) rf33.operacion = operacion;
  return { _id: id, session_id: id, seq: largo(1), timestamp: ahora, event_type: TIPO_CERROJO, payload: {}, metadata: { rf33: rf33 }, expires_at: FIN_DEL_CERROJO };
}

function errorDeEliminacion(estado, motivo, extra) {
  const error = new Error(motivo);
  error.rf33 = Object.assign({ estado: estado, motivo: motivo }, extra || {});
  return error;
}

function esClaveDuplicada(e) {
  return Boolean(e && (e.code === 11000 || e.codeName === "DuplicateKey"));
}

// Para escritores, dentro de su transacción. b es la base de la sesión transaccional.
// Antes de insertar se mira la clave: un cerrojo confirmado rechaza la escritura; cualquier otro
// documento con esa clave es una colisión de identificadores y tampoco se toca ni se interpreta.
// Solo se retira la valla que esta misma transacción insertó (tipo y estado "escritura").
function tocarExclusion(b, clienteId) {
  if (clienteId === undefined || clienteId === null) return;
  const id = idCerrojo(clienteId);
  const existente = b.session_event.findOne({ _id: id });
  if (existente) {
    if (esDocumentoDeCerrojo(existente)) throw errorDeEliminacion("cliente_en_eliminacion", "El cliente tiene una eliminación en curso: la escritura se rechazó.");
    throw errorDeEliminacion("colision_coordinacion", "Un documento ajeno ocupa la clave de coordinación del cliente: no se escribe ni se toca.");
  }
  try {
    b.session_event.insertOne(documentoCerrojo(clienteId, "escritura"));
  } catch (e) {
    if (esClaveDuplicada(e)) throw errorDeEliminacion("cliente_en_eliminacion", "El cliente tiene una eliminación en curso: la escritura se rechazó.");
    throw e;
  }
  b.session_event.deleteOne({ _id: id, event_type: TIPO_CERROJO, "metadata.rf33.estado": "escritura" });
}

function validarOperacion(operacion) {
  if (typeof operacion !== "string" || !OPERACION_VALIDA.test(operacion)) throw new Error("La operación debe ser un UUID en minúsculas.");
  return operacion;
}

// null si no hay cerrojo; si lo hay, su operación y desde cuándo.
function estadoBloqueo(base, clienteId) {
  const doc = base.session_event.findOne({ _id: idCerrojo(clienteId), event_type: TIPO_CERROJO });
  if (!esDocumentoDeCerrojo(doc)) return null;
  const r = (doc.metadata && doc.metadata.rf33) || {};
  return { estado: r.estado || "desconocido", operacion: r.operacion || null, desde: r.desde || null };
}

// Toma el cerrojo. Repetirlo con la misma operación es inocuo (reanudación).
function bloquearCliente(base, clienteId, operacion) {
  validarOperacion(operacion);
  try {
    base.session_event.insertOne(documentoCerrojo(clienteId, "bloqueado", operacion), { writeConcern: { w: "majority" } });
    return { estado: "bloqueado", reanudado: false };
  } catch (e) {
    if (!esClaveDuplicada(e)) throw errorDeEliminacion("error", "No se pudo tomar el cerrojo (" + causaSegura(e) + ").");
  }
  const actual = estadoBloqueo(base, clienteId);
  if (actual && actual.operacion === operacion) return { estado: "bloqueado", reanudado: true };
  if (!actual) throw errorDeEliminacion("colision_coordinacion", "Un documento ajeno ocupa la clave de coordinación del cliente: no se toma el cerrojo ni se toca.");
  throw errorDeEliminacion("bloqueado_por_otra", "Otra operación de eliminación tiene el cerrojo de este cliente.", { desde: actual.desde });
}

// Libera solo el cerrojo de esta operación.
function liberarCliente(base, clienteId, operacion) {
  validarOperacion(operacion);
  const r = base.session_event.deleteOne({ _id: idCerrojo(clienteId), event_type: TIPO_CERROJO, "metadata.rf33.operacion": operacion }, { writeConcern: { w: "majority" } });
  if (r.deletedCount === 1) return { estado: "liberado" };
  const actual = estadoBloqueo(base, clienteId);
  if (!actual) return { estado: "sin_bloqueo" };
  throw errorDeEliminacion("bloqueado_por_otra", "El cerrojo pertenece a otra operación: no se libera.");
}

function tieneEtiquetaDeError(error, etiqueta) {
  if (!error) return false;
  if (Array.isArray(error.errorLabels) && error.errorLabels.includes(etiqueta)) return true;
  if (typeof error.hasErrorLabel === "function") {
    try {
      return error.hasErrorLabel(etiqueta) === true;
    } catch (e) {
      return false;
    }
  }
  return false;
}

// Nombre del error sin su mensaje: el mensaje del servidor puede incluir valores.
function causaSegura(error) {
  if (!error) return "desconocida";
  const nombre = error.codeName || (error.code !== undefined ? "codigo-" + error.code : error.name || "Error");
  return String(nombre).replace(/[^A-Za-z0-9_.-]/g, "").slice(0, 60) || "Error";
}

function idsDe(cursor) {
  return cursor.toArray().map((d) => d._id);
}

// Borra en una sola transacción las memorias del cliente, sus conversaciones y los eventos de
// esas conversaciones. Si algo falla antes de confirmar, no se borra nada.
//
//   opciones.operacion          UUID del cerrojo tomado con bloquearCliente. Si se indica, la
//                               transacción exige y marca ese cerrojo ("sin_bloqueo" si falta). Sin
//                               él (uso como biblioteca), la transacción toca la valla transitoria.
//   opciones.sesionesEsperadas  session_id capturados antes. Cada referencia se comprueba dentro de
//                               la transacción: debe seguir siendo del cliente ("propiedad_ajena" si
//                               es de otro o no tiene cliente); si ya no existe pero quedan eventos
//                               con ese session_id, la propiedad es incierta ("propiedad_incierta")
//                               y no se infiere. Una conversación del cliente que no estaba
//                               capturada da "concurrencia".
//   opciones.intentos           1 a 10 (3 por omisión) ante TransientTransactionError.
//
// Solo se borran eventos de conversaciones que en esta instantánea son del cliente. Antes de
// confirmar se compara lo confirmado por otros (escrituras directas sin exclusión) y, si apareció
// algo del cliente, se aborta con "concurrencia". Estados de error en e.rf33.estado:
// rechazado, sin_bloqueo, propiedad_ajena, propiedad_incierta, concurrencia, no_confirmado,
// bloqueado_por_otra y desconocido (no se sabe si se confirmó).
//
// opciones.ganchos.trasCaptura y antesDeConfirmar existen solo para inyectar fallos y escritores en
// pruebas. 10-eliminar-datos-cliente.js no los usa.
function eliminarDatosDeCliente(base, clienteId, opciones) {
  const id = idClienteValido(clienteId);
  const o = opciones || {};
  const ganchos = o.ganchos || {};
  const intentos = o.intentos === undefined ? INTENTOS_DE_ELIMINACION : o.intentos;
  if (!Number.isInteger(intentos) || intentos < 1 || intentos > 10) throw new Error("intentos debe ser un entero de 1 a 10.");
  const operacion = o.operacion === undefined || o.operacion === null ? null : validarOperacion(o.operacion);
  const esperadas = Array.isArray(o.sesionesEsperadas) ? o.sesionesEsperadas.map(String) : null;
  const filtroCliente = { "metadata.customer_id": id };
  let ultimaCausa = null;

  for (let intento = 1; intento <= intentos; intento++) {
    const sesionDeBase = base.getMongo().startSession();
    let enCurso = false;
    let confirmando = false;
    try {
      sesionDeBase.startTransaction({ readConcern: { level: "snapshot" }, writeConcern: { w: "majority" } });
      enCurso = true;
      const b = sesionDeBase.getDatabase(base.getName());

      // Exclusión: el cerrojo propio (marcado para que choque con una liberación concurrente)
      // o, sin operación, la valla transitoria.
      if (operacion) {
        const marcado = b.session_event.updateOne(
          { _id: idCerrojo(id), event_type: TIPO_CERROJO, "metadata.rf33.operacion": operacion, "metadata.rf33.estado": "bloqueado" },
          { $set: { "metadata.rf33.borrando": new Date() } }
        );
        if (marcado.matchedCount !== 1) throw errorDeEliminacion("sin_bloqueo", "La operación no tiene el cerrojo del cliente: no se borra nada.");
      } else {
        tocarExclusion(b, id);
      }

      const sesiones = idsDe(b.session.find(filtroCliente, { _id: 1 })).map(String);
      if (esperadas) {
        const nuevas = sesiones.filter((s) => !esperadas.includes(s)).length;
        if (nuevas > 0) throw errorDeEliminacion("concurrencia", "Apareció una conversación del cliente después de la captura.", { nuevas: nuevas });
        let ajenas = 0;
        let inciertas = 0;
        for (const r of esperadas) {
          if (sesiones.includes(r)) continue;
          const doc = b.session.findOne({ _id: r }, { metadata: 1 });
          if (doc) ajenas++;
          else if (b.session_event.countDocuments({ session_id: r, event_type: SIN_CERROJOS }, { limit: 1 }) > 0) inciertas++;
        }
        if (ajenas > 0) throw errorDeEliminacion("propiedad_ajena", "Una conversación capturada ya no es del cliente: no se borra nada.", { referencias: ajenas });
        if (inciertas > 0) throw errorDeEliminacion("propiedad_incierta", "Hay eventos de una conversación capturada que ya no existe: su propiedad no se infiere y no se borra nada.", { referencias: inciertas });
      }
      const sinPertenencia = eventosSinPertenencia(b, sesiones);
      if (sinPertenencia > 0) {
        throw errorDeEliminacion("propiedad_incierta", "Hay eventos cuya pertenencia a la conversación actual no se puede demostrar (identificador reutilizado, orden fuera de rango o repetido, o anteriores a la conversación): no se borra nada.", { eventos: sinPertenencia });
      }
      const memorias = idsDe(b.customer_memory.find(filtroCliente, { _id: 1 })).map(String);
      if (ganchos.trasCaptura) ganchos.trasCaptura({ intento: intento, sesiones: sesiones.length });

      const resultado = {
        memorias: b.customer_memory.deleteMany(filtroCliente).deletedCount,
        eventos: b.session_event.deleteMany({ session_id: { $in: sesiones }, event_type: SIN_CERROJOS }).deletedCount,
        sesiones: b.session.deleteMany({ _id: { $in: sesiones }, "metadata.customer_id": id }).deletedCount,
      };

      // Lo confirmado por otros fuera de esta transacción: escrituras directas sin exclusión.
      const sesionesAhora = idsDe(base.session.find(filtroCliente, { _id: 1 })).map(String);
      const memoriasAhora = idsDe(base.customer_memory.find(filtroCliente, { _id: 1 })).map(String);
      const eventosAhora = base.session_event.countDocuments({ session_id: { $in: sesiones }, event_type: SIN_CERROJOS });
      const intrusos =
        sesionesAhora.filter((s) => !sesiones.includes(s)).length +
        memoriasAhora.filter((m) => !memorias.includes(m)).length +
        Math.max(0, eventosAhora - resultado.eventos);
      if (intrusos > 0) throw errorDeEliminacion("concurrencia", "Otro proceso escribió datos del cliente sin pasar por la exclusión.", { nuevas: intrusos });
      if (ganchos.antesDeConfirmar) ganchos.antesDeConfirmar({ intento: intento });

      confirmando = true;
      confirmarTransaccion(sesionDeBase);
      enCurso = false;
      return Object.assign(resultado, { intentos: intento, referencias: sesiones.length, memorias_capturadas: memorias });
    } catch (e) {
      if (enCurso && !confirmando) {
        try {
          sesionDeBase.abortTransaction();
        } catch (ignorado) {
          // La transacción ya no existe en el servidor: no hay cambios que revertir.
        }
      }
      if (e.rf33) {
        if (e.rf33.estado === "cliente_en_eliminacion") throw errorDeEliminacion("bloqueado_por_otra", "Otra operación tiene el cerrojo de este cliente.");
        throw e;
      }
      ultimaCausa = causaSegura(e);
      if (tieneEtiquetaDeError(e, "TransientTransactionError")) {
        if (intento < intentos) continue;
        throw errorDeEliminacion("concurrencia", "La transacción chocó con otras escrituras en todos los intentos.", { causa: ultimaCausa });
      }
      throw errorDeEliminacion("no_confirmado", "La transacción no se confirmó; no se borró nada.", { causa: ultimaCausa });
    } finally {
      sesionDeBase.endSession();
    }
  }
  throw errorDeEliminacion("no_confirmado", "No quedan intentos.", { causa: ultimaCausa });
}

// Pertenencia (R2, P07-A). Un evento solo es de la conversación actual si:
//   1. su seq es un entero de 1 a last_seq de la conversación (los números los reserva la propia
//      conversación al agregar eventos),
//   2. ese seq no se repite entre sus eventos, y
//   3. su timestamp no es anterior a created_at de la conversación.
// Un evento que no cumple las tres es de otra encarnación con el mismo identificador (por ejemplo,
// una conversación caducada cuyo identificador se reutilizó) o de origen desconocido. No se
// infiere su dueño: la eliminación completa se detiene. Los cerrojos no son eventos y no cuentan.
function esFecha(v) {
  return Object.prototype.toString.call(v) === "[object Date]" && !Number.isNaN(v.getTime());
}

function eventosSinPertenencia(b, sesiones) {
  let sinPertenencia = 0;
  for (const sid of sesiones) {
    const sesion = b.session.findOne({ _id: sid }, { created_at: 1, last_seq: 1 });
    const limite = sesion ? Number(sesion.last_seq) : 0;
    const desde = sesion && esFecha(sesion.created_at) ? sesion.created_at.getTime() : null;
    const vistos = new Set();
    b.session_event.find({ session_id: sid, event_type: SIN_CERROJOS }, { seq: 1, timestamp: 1 }).forEach((e) => {
      const seq = Number(e.seq);
      const instante = esFecha(e.timestamp) ? e.timestamp.getTime() : NaN;
      const valido = Number.isInteger(seq) && seq >= 1 && seq <= limite && !vistos.has(seq) && desde !== null && instante >= desde;
      if (Number.isInteger(seq)) vistos.add(seq);
      if (!valido) sinPertenencia++;
    });
  }
  return sinPertenencia;
}

// Repite la confirmación mientras el resultado sea desconocido. Si nunca se conoce, el estado es
// "desconocido": hay que verificar antes de volver a borrar.
function confirmarTransaccion(sesionDeBase) {
  for (let intento = 1; ; intento++) {
    try {
      sesionDeBase.commitTransaction();
      return;
    } catch (e) {
      if (!tieneEtiquetaDeError(e, "UnknownTransactionCommitResult")) throw e;
      if (intento >= INTENTOS_DE_ELIMINACION) {
        throw errorDeEliminacion("desconocido", "No se sabe si la transacción se confirmó.", { causa: causaSegura(e) });
      }
    }
  }
}
