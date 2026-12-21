import test from "node:test";
import assert from "node:assert/strict";
import { on, once } from "node:events";
import { iniciarElevenLabs } from "./elevenlabs-local.mjs";

const firmar = "/v1/convai/conversation/get-signed-url";
const token = "/v1/single-use-token/realtime_scribe";
const sintetizar = "/v1/text-to-speech/voz-local/stream/with-timestamps";
const formato = "?output_format=mp3_44100_128";
const headers = { "xi-api-key": "local", "Content-Type": "application/json" };

async function iniciar(t) {
  const servidor = iniciarElevenLabs(0);
  t.after(() => servidor.close());
  await once(servidor, "listening");
  const { address, port } = servidor.address();
  assert.equal(address, "127.0.0.1");
  const base = address + ":" + port;
  const solicitar = (ruta, method = "GET", body) => fetch("http://" + base + ruta, { method, headers, body });
  return { solicitar, http: "http://" + base, ws: "ws://" + base };
}

test("HTTP exige xi-api-key no vacía en los tres contratos", async t => {
  const { http } = await iniciar(t);
  for (const [ruta, method] of [[firmar, "GET"], [token, "POST"], [sintetizar, "POST"]]) {
    for (const headers of [{}, { "xi-api-key": "  " }]) {
      const respuesta = await fetch(http + ruta, { method, headers });
      assert.equal(respuesta.status, 401);
      assert.deepEqual(await respuesta.json(), { detail: "missing_api_key" });
    }
  }
});

test("La URL firmada apunta al puerto local y el token Scribe es fijo", async t => {
  const { solicitar, ws } = await iniciar(t);
  for (const sufijo of ["", "?agent_id=%20"]) {
    assert.equal((await solicitar(firmar + sufijo)).status, 400);
  }
  const url = await solicitar(firmar + "?agent_id=agente%26local");
  assert.equal(url.status, 200);
  assert.deepEqual(await url.json(), { signed_url: ws + "/ws/convai?agent_id=agente%26local" });
  const acceso = await solicitar(token, "POST");
  assert.equal(acceso.status, 200);
  assert.deepEqual(await acceso.json(), { token: "scribe-local-token" });
  assert.equal((await solicitar(token)).status, 404);
});

test("M-01 exige output_format en la URL, text y model_id no vacíos en JSON", async t => {
  const { solicitar } = await iniciar(t);
  const cuerpo = JSON.stringify({ text: "Hola", model_id: "local", output_format: "mp3_44100_128" });
  for (const consulta of ["", "?output_format="]) {
    assert.equal((await solicitar(sintetizar + consulta, "POST", cuerpo)).status, 400);
  }
  for (const body of ["{", "null", '{"text":"Hola"}', '{"model_id":"local"}', '{"model_id":"local","text":" "}']) {
    assert.equal((await solicitar(sintetizar + formato, "POST", body)).status, 400);
  }
});

test("TTS entrega dos fragmentos MP3 con marcas absolutas Unicode y cierre nulo", async t => {
  const { solicitar } = await iniciar(t);
  const text = "¿Qué precio tiene? 🛒\nPrecio de lista.";
  const respuesta = await solicitar(sintetizar + formato, "POST", JSON.stringify({ text, model_id: "local" }));
  assert.equal(respuesta.status, 200);
  assert.match(respuesta.headers.get("content-type"), /application\/x-ndjson/);
  const partes = (await respuesta.text()).trimEnd().split("\n").map(linea => JSON.parse(linea));
  assert.equal(partes.length, 3);
  assert.deepEqual(partes.pop(), { audio_base64: "", alignment: null });
  const letras = Array.from(text);
  let indice = 0;
  let duracion = 0;
  for (const { audio_base64, alignment } of partes) {
    const audio = Buffer.from(audio_base64, "base64");
    assert.equal(audio.toString("base64"), audio_base64);
    assert.ok(audio.length > 0 && audio.length % 96 === 0);
    for (let i = 0; i < audio.length; i += 96) {
      assert.equal(audio.readUInt32BE(i), 0xfffb14c0);
      assert.ok(audio.subarray(i + 4, i + 96).every(byte => byte === 0));
      duracion += 24;
    }
    const n = alignment.characters.length;
    assert.ok(n > 0);
    assert.deepEqual(alignment, {
      characters: letras.slice(indice, indice + n),
      character_start_times_seconds: Array.from({ length: n }, (_, i) => (indice + i) / 40),
      character_end_times_seconds: Array.from({ length: n }, (_, i) => (indice + i + 1) / 40),
    });
    indice += n;
  }
  assert.equal(indice, letras.length);
  assert.ok(duracion >= indice * 25 && duracion < indice * 25 + 24);
});

async function conectar(t, url) {
  const socket = new WebSocket(url);
  t.after(() => socket.close());
  const mensajes = on(socket, "message", { signal: t.signal });
  await once(socket, "open", { signal: t.signal });
  return {
    socket,
    enviar: datos => socket.send(JSON.stringify(datos)),
    recibir: async () => JSON.parse((await mensajes.next()).value[0].data),
    async cerrar() {
      assert.equal(socket.readyState, WebSocket.OPEN);
      const cierre = once(socket, "close", { signal: t.signal });
      socket.close(1000);
      const [evento] = await cierre;
      assert.equal(evento.code, 1000);
      assert.ok(evento.wasClean);
    },
  };
}

test("Una herramienta fallida, un id ajeno y un duplicado no completan la conversación", { timeout: 5000 }, async t => {
  const { ws } = await iniciar(t);
  const { socket, enviar, recibir, cerrar } = await conectar(t, ws + "/ws/convai?agent_id=agente");
  const recibidos = [];
  socket.addEventListener("message", evento => recibidos.push(JSON.parse(evento.data).type));
  enviar({ type: "conversation_initiation_client_data", dynamic_variables: { locale: "en" } });
  assert.equal((await recibir()).type, "conversation_initiation_metadata");
  const ping = await recibir();
  enviar({ type: "pong", event_id: ping.ping_event.event_id });
  assert.equal((await recibir()).type, "user_transcript");
  const ids = [];
  for (let i = 0; i < 3; i++) ids.push((await recibir()).client_tool_call.tool_call_id);
  for (const tool_call_id of [ids[0], ids[1], ids[1], "ajeno"]) {
    enviar({ type: "client_tool_result", tool_call_id, is_error: false });
  }
  enviar({ type: "client_tool_result", tool_call_id: ids[2], is_error: true });
  await cerrar();
  assert.ok(!recibidos.includes("agent_response"));
});

for (const idioma of ["es", "en"]) {
  const ingles = idioma === "en";
  test("ElevenAgents " + idioma + " espera pong, tres herramientas exitosas y cierre del cliente", { timeout: 5000 }, async t => {
    const { solicitar } = await iniciar(t);
    const { signed_url } = await (await solicitar(firmar + "?agent_id=agente")).json();
    const { enviar, recibir, cerrar } = await conectar(t, signed_url);
    enviar({
      type: "conversation_initiation_client_data",
      ...(ingles ? { conversation_config_override: { agent: { language: idioma } } }
        : { dynamic_variables: { locale: idioma } }),
    });
    assert.equal((await recibir()).type, "conversation_initiation_metadata");
    const ping = await recibir();
    assert.equal(ping.type, "ping");
    enviar({ type: "pong", event_id: ping.ping_event.event_id });
    const usuario = await recibir();
    assert.equal(usuario.type, "user_transcript");
    assert.match(usuario.user_transcription_event.user_transcript, ingles ? /return/ : /devolver/);
    const ids = new Set();
    for (const nombre of ["resaltar_fuente", "mostrar_producto", "mostrar_alerta_escalamiento"]) {
      const mensaje = await recibir();
      assert.equal(mensaje.type, "client_tool_call");
      const { tool_name, parameters, tool_call_id } = mensaje.client_tool_call;
      assert.equal(tool_name, nombre);
      assert.ok(tool_call_id && !ids.has(tool_call_id));
      ids.add(tool_call_id);
      if (nombre === "resaltar_fuente") {
        assert.equal(parameters.id, "POL-DEVO-001#2");
        assert.match(parameters.extracto, ingles ? /return/ : /devolución/);
      } else if (nombre === "mostrar_producto") {
        assert.deepEqual(parameters, { sku: "WM-CC-2401", precioLista: 349, moneda: "MXN", pais: "MX" });
      } else {
        assert.match(parameters.motivo, ingles ? /Return/ : /devolución/);
      }
      enviar({ type: "client_tool_result", tool_call_id, result: '{"ok":true}', is_error: false });
    }
    const respuesta = await recibir();
    assert.equal(respuesta.type, "agent_response");
    assert.match(respuesta.agent_response_event.agent_response, ingles ? /return policy/ : /política de devoluciones/);
    await cerrar();
  });

  test("Scribe " + idioma + " envía parcial tras keyterms y texto definitivo al commit", { timeout: 5000 }, async t => {
    const { ws } = await iniciar(t);
    const url = ws + "/v1/speech-to-text/realtime?commit_strategy=manual&audio_format=pcm_16000&language_code=" + idioma;
    const { enviar, recibir, cerrar } = await conectar(t, url);
    enviar({ message_type: "input_audio_chunk", audio_base_64: "AAA=", sample_rate: 16000, commit: false });
    enviar({ message_type: "update_keyterms", keyterms: Array(40).fill("Wellmart") });
    assert.deepEqual(await recibir(), { message_type: "partial_transcript", text: ingles ? "Can I return" : "¿Puedo devolver" });
    enviar({ message_type: "input_audio_chunk", audio_base_64: "", sample_rate: 16000, commit: true });
    assert.deepEqual(await recibir(), {
      message_type: "committed_transcript", text: ingles ? "Can I return this product?" : "¿Puedo devolver este producto?",
    });
    await cerrar();
  });
}
