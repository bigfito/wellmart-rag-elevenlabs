import { isUtf8 } from "node:buffer";
import { createHash } from "node:crypto";
import { createServer } from "node:http";

const host = "127.0.0.1";
const limite = 128 * 1024;
const convai = "/ws/convai";
const scribe = "/v1/speech-to-text/realtime";

function json(res, estado, datos) {
  res.writeHead(estado, { "Content-Type": "application/json" }).end(JSON.stringify(datos));
}

// Trama MP3 MPEG-1 Layer III mono, 32 kb/s a 48 kHz. Con información lateral
// y coeficientes en cero, cada trama de 96 bytes reproduce 1152 muestras de silencio.
const trama = Buffer.alloc(96);
trama.set([0xff, 0xfb, 0x14, 0xc0]);

function sintetizar(res, texto) {
  const caracteres = Array.from(texto);
  const mitad = Math.ceil(caracteres.length / 2);
  const segundos = indice => indice * 25 / 1000;
  const tramas = indice => Math.ceil(indice * 25 / 24);
  res.writeHead(200, { "Content-Type": "application/x-ndjson" });
  for (const [inicio, fin] of [[0, mitad], [mitad, caracteres.length]]) {
    const characters = caracteres.slice(inicio, fin);
    const audio = Buffer.alloc(Math.max(1, tramas(fin) - tramas(inicio)) * trama.length, trama);
    res.write(JSON.stringify({
      audio_base64: audio.toString("base64"),
      alignment: {
        characters,
        character_start_times_seconds: characters.map((_, i) => segundos(inicio + i)),
        character_end_times_seconds: characters.map((_, i) => segundos(inicio + i + 1)),
      },
    }) + "\n");
  }
  res.end('{"audio_base64":"","alignment":null}\n');
}

async function atenderHttp(req, res) {
  if (!req.headers["xi-api-key"]?.trim()) return json(res, 401, { detail: "missing_api_key" });
  try {
    const { pathname, searchParams } = new URL(req.url, "http://" + host);
    if (req.method === "GET" && pathname === "/v1/convai/conversation/get-signed-url") {
      const id = searchParams.get("agent_id");
      if (!id?.trim()) return json(res, 400, { detail: "missing_agent_id" });
      const destino = "ws://" + host + ":" + req.socket.localPort + convai;
      return json(res, 200, { signed_url: destino + "?agent_id=" + encodeURIComponent(id) });
    }
    if (req.method === "POST" && pathname === "/v1/single-use-token/realtime_scribe") {
      return json(res, 200, { token: "scribe-local-token" });
    }
    if (req.method === "POST" && /^\/v1\/text-to-speech\/[^/]+\/stream\/with-timestamps$/.test(pathname)) {
      if (!searchParams.get("output_format")?.trim()) return json(res, 400, { detail: "missing_output_format" });
      let cuerpo = "";
      req.setEncoding("utf8");
      for await (const parte of req) {
        cuerpo += parte;
        if (cuerpo.length > limite) return res.writeHead(413).end();
      }
      const { text, model_id } = JSON.parse(cuerpo);
      if (![text, model_id].every(campo => typeof campo === "string" && campo.trim())) {
        return json(res, 400, { detail: "invalid_tts_request" });
      }
      return sintetizar(res, text);
    }
    res.writeHead(404).end();
  } catch {
    json(res, 400, { detail: "invalid_request" });
  }
}

function transcribir(enviar, idioma) {
  const ingles = idioma === "en";
  return mensaje => {
    if (mensaje.message_type === "update_keyterms") {
      enviar({ message_type: "partial_transcript", text: ingles ? "Can I return" : "¿Puedo devolver" });
    } else if (mensaje.message_type === "input_audio_chunk" && mensaje.commit === true) {
      enviar({ message_type: "committed_transcript", text: ingles ? "Can I return this product?" : "¿Puedo devolver este producto?" });
    }
  };
}

function conversar(enviar) {
  let estado = "inicio";
  let ingles;
  const pendientes = new Set();
  function llamar(tool_name, parameters) {
    const tool_call_id = "local-" + tool_name;
    pendientes.add(tool_call_id);
    enviar({ type: "client_tool_call", client_tool_call: { tool_name, tool_call_id, parameters } });
  }
  return mensaje => {
    if (estado === "inicio" && mensaje.type === "conversation_initiation_client_data") {
      ingles = (mensaje.dynamic_variables?.locale ?? mensaje.conversation_config_override?.agent?.language) === "en";
      estado = "ping";
      enviar({ type: "conversation_initiation_metadata", conversation_initiation_metadata_event: { conversation_id: "local" } });
      enviar({ type: "ping", ping_event: { event_id: 1 } });
    } else if (estado === "ping" && mensaje.type === "pong" && mensaje.event_id === 1) {
      estado = "herramientas";
      enviar({ type: "user_transcript", user_transcription_event: {
        user_transcript: ingles ? "Can I return this product?" : "¿Puedo devolver este producto?",
      } });
      llamar("resaltar_fuente", {
        id: "POL-DEVO-001#2", titulo: ingles ? "Return policy" : "Política de devoluciones",
        extracto: ingles ? "Check the return conditions." : "Revise las condiciones de devolución.",
      });
      llamar("mostrar_producto", { sku: "WM-CC-2401", precioLista: 349.00, moneda: "MXN", pais: "MX" });
      llamar("mostrar_alerta_escalamiento", { motivo: ingles ? "Return review" : "Revisión de devolución" });
    } else if (estado === "herramientas" && mensaje.type === "client_tool_result" &&
        mensaje.is_error === false && pendientes.delete(mensaje.tool_call_id) && !pendientes.size) {
      estado = "respuesta";
      enviar({ type: "agent_response", agent_response_event: {
        agent_response: ingles ? "Please review the return policy and product details."
          : "Revise la política de devoluciones y la ficha del producto.",
      } });
      // El operador termina la sesión con el botón de desconexión.
    }
  };
}

// Las respuestas de este guion caben en tramas sin máscara con longitud de 7 o 16 bits.
function tramaWs(opcode, datos) {
  const cabecera = Buffer.alloc(datos.length < 126 ? 2 : 4);
  cabecera[0] = 0x80 | opcode;
  cabecera[1] = datos.length < 126 ? datos.length : 126;
  if (cabecera.length === 4) cabecera.writeUInt16BE(datos.length, 2);
  return Buffer.concat([cabecera, datos]);
}

function recibirWs(socket, procesar) {
  let cola = Buffer.alloc(0);
  let texto = null;
  function cerrar(codigo) {
    const datos = Buffer.alloc(2);
    datos.writeUInt16BE(codigo);
    socket.end(tramaWs(8, datos));
  }
  return parte => {
    cola = Buffer.concat([cola, parte]);
    while (cola.length >= 2 && socket.writable) {
      const fin = cola[0] & 0x80;
      const op = cola[0] & 15;
      let longitud = cola[1] & 127;
      if ((cola[0] & 0x70) || !(cola[1] & 0x80) || (op >= 8 && (!fin || longitud > 125))) return cerrar(1002);
      const inicio = longitud < 126 ? 2 : longitud === 126 ? 4 : 10;
      if (cola.length < inicio + 4) return;
      if (inicio === 4) longitud = cola.readUInt16BE(2);
      if (inicio === 10) longitud = Number(cola.readBigUInt64BE(2));
      if (longitud > limite) return cerrar(1009);
      if (cola.length < inicio + 4 + longitud) return;
      const datos = cola.subarray(inicio + 4, inicio + 4 + longitud);
      for (let i = 0; i < datos.length; i++) datos[i] ^= cola[inicio + i % 4];
      cola = cola.subarray(inicio + 4 + longitud);
      if (op === 8) {
        if (longitud === 1) return cerrar(1002);
        return socket.end(tramaWs(8, datos));
      }
      if (op === 9) { socket.write(tramaWs(10, datos)); continue; }
      if (op === 10) continue;
      if (op === 2) return cerrar(1003);
      if (op !== (texto === null ? 1 : 0)) return cerrar(1002);
      texto = texto === null ? datos : Buffer.concat([texto, datos]);
      if (texto.length > limite) return cerrar(1009);
      if (!fin) continue;
      if (!isUtf8(texto)) return cerrar(1007);
      try { procesar(JSON.parse(texto.toString())); } catch { return cerrar(1007); }
      texto = null;
    }
  };
}

function conectar(req, socket, resto) {
  socket.on("error", () => socket.destroy());
  const clave = req.headers["sec-websocket-key"];
  if (req.method !== "GET" || req.headers.upgrade?.toLowerCase() !== "websocket" ||
      req.headers["sec-websocket-version"] !== "13" || !/^[\w+/]{22}==$/.test(clave)) {
    return socket.end("HTTP/1.1 400 Bad Request\r\n\r\n");
  }
  const [ruta, consulta] = req.url.split("?");
  if (ruta !== convai && ruta !== scribe) return socket.end("HTTP/1.1 404 Not Found\r\n\r\n");
  const aceptar = createHash("sha1").update(clave + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").digest("base64");
  socket.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
    + "Sec-WebSocket-Accept: " + aceptar + "\r\n\r\n");
  const enviar = mensaje => socket.write(tramaWs(1, Buffer.from(JSON.stringify(mensaje))));
  const procesar = ruta === convai ? conversar(enviar) : transcribir(enviar, new URLSearchParams(consulta).get("language_code"));
  const recibir = recibirWs(socket, procesar);
  socket.on("data", recibir);
  socket.on("end", () => socket.end());
  recibir(resto);
}

export function iniciarElevenLabs(puerto = 18082) {
  return createServer(atenderHttp).on("upgrade", conectar).listen(puerto, host);
}

if (import.meta.main) {
  iniciarElevenLabs().on("listening", () => console.log("ElevenLabs local en el puerto 18082"));
}
