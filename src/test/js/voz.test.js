"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const script = new vm.Script(fs.readFileSync("src/main/resources/static/js/voz.js", "utf8"), { filename: "voz.js" });

class Elemento {
  constructor(tag, id = "", clase = "") {
    this.tagName = tag.toUpperCase();
    this.id = id;
    this.className = clase;
    this.dataset = {};
    this.atributos = new Map();
    this.nodos = [];
    this.eventos = {};
    this.hidden = false;
    this.disabled = false;
    this.value = "";
    this.classList = {
      contains: nombre => this.className.split(" ").includes(nombre),
      add: nombre => { if (!this.classList.contains(nombre)) this.className += (this.className ? " " : "") + nombre; },
      remove: nombre => { this.className = this.className.split(" ").filter(n => n !== nombre).join(" "); }
    };
  }
  get children() { return this.nodos.filter(n => n instanceof Elemento); }
  get textContent() { return this.nodos.map(n => typeof n === "string" ? n : n.textContent).join(""); }
  set textContent(valor) { this.replaceChildren(String(valor)); }
  get isConnected() { return this.tagName === "BODY" || Boolean(this.padre?.isConnected); }
  get nextElementSibling() { return this.padre?.children[this.padre.children.indexOf(this) + 1] || null; }
  matches(selector) { return this.coincide(selector); }
  setAttribute(nombre, valor) { this.atributos.set(nombre, String(valor)); }
  getAttribute(nombre) { return this.atributos.get(nombre) ?? null; }
  removeAttribute(nombre) { this.atributos.delete(nombre); }
  addEventListener(tipo, fn) { (this.eventos[tipo] ||= []).push(fn); }
  append(...nodos) { nodos.forEach(n => { if (n instanceof Elemento) n.padre = this; }); this.nodos.push(...nodos); }
  replaceChildren(...nodos) { this.nodos = []; this.append(...nodos); }
  contains(nodo) { return nodo === this || this.children.some(n => n.contains(nodo)); }
  focus() { this.documento.activeElement = this; this.enfoques = (this.enfoques || 0) + 1; }
  dispatchEvent(evento) {
    evento.target ||= this;
    (this.eventos[evento.type] || []).forEach(fn => fn(evento));
    return true;
  }
  coincide(selector) {
    if (selector.startsWith("#thread-list ")) return Boolean(this.closest("#thread-list")) && this.coincide(selector.slice(13));
    if (selector.startsWith("#")) return this.id === selector.slice(1);
    if (selector === ".cite-inline[data-cite]") return this.classList.contains("cite-inline") && "cite" in this.dataset;
    if (selector.startsWith(".")) return this.classList.contains(selector.slice(1));
    if (selector === "span") return this.tagName === "SPAN";
    if (selector === "[data-turno-respuesta]") return "turnoRespuesta" in this.dataset;
    if (selector === "[data-voz-leer]") return this.atributos.has("data-voz-leer");
    if (selector === "[data-voz-inicio-ms]") return "vozInicioMs" in this.dataset;
    const turno = selector.match(/^li\[data-turno-respuesta="([^"]+)"\]$/);
    if (turno) return this.tagName === "LI" && this.dataset.turnoRespuesta === turno[1];
    return false;
  }
  closest(selector) { return this.coincide(selector) ? this : this.padre?.closest(selector) ?? null; }
  querySelectorAll(selector) {
    return this.children.flatMap(n => [...(n.coincide(selector) ? [n] : []), ...n.querySelectorAll(selector)]);
  }
  querySelector(selector) { return this.querySelectorAll(selector)[0] ?? null; }
}

class WebSocketFalso {
  constructor(url) { this.url = url; this.readyState = 0; this.enviados = []; }
  send(valor) { this.enviados.push(JSON.parse(valor)); }
  abrir() { this.readyState = 1; this.onopen?.({}); }
  mensaje(valor) { this.onmessage?.({ data: JSON.stringify(valor) }); }
  close(codigo) { this.closeCode = codigo; this.readyState = 3; this.onclose?.({ code: codigo }); }
}

class AudioFalso {
  constructor(src) { this.src = src; this.currentTime = 0; this.eventos = {}; this.reproducciones = 0; this.pausas = 0; }
  addEventListener(tipo, fn) { (this.eventos[tipo] ||= []).push(fn); }
  emit(tipo) { (this.eventos[tipo] || []).forEach(fn => fn({})); }
  play() { this.reproducciones += 1; return Promise.resolve(); }
  pause() { this.pausas += 1; }
}

class EventoFalso {
  constructor(type, opciones = {}) { this.type = type; this.bubbles = Boolean(opciones.bubbles); }
}

function respuesta(status, cuerpo) {
  return { ok: status >= 200 && status < 300, status, json: async () => cuerpo };
}

function datosScribe(idioma) {
  return { token: "token-" + idioma, languageCode: idioma, modelId: "scribe_v3_live", commitStrategy: "manual",
    keyterms: ["Wellmart", "WM-CC-2401"] };
}

function datosAudio(idioma = "es") {
  return { audioBase64: "QUJD", mimeType: "audio/mpeg", locale: idioma, modelo: "eleven_flash_v2_5", duracionTotalMs: 1400,
    frases: [
      { indice: 0, texto: "Uno.", claveCita: "POL-DEVO-001-2", esProducto: false, inicioMs: 0, finMs: 400 },
      { indice: 1, texto: "Dos.", claveCita: "producto:WM-CC-2401", esProducto: true, inicioMs: 500, finMs: 900 },
      { indice: 2, texto: "Fin.", claveCita: null, esProducto: false, inicioMs: 1000, finMs: 1400 }
    ] };
}

function crearTurno(indice) {
  const li = new Elemento("li");
  li.dataset.turnoRespuesta = String(indice);
  const contenido = new Elemento("article", "", "copilot-card");
  li.append(contenido);
  const frases = ["Uno.", "Dos.", "Fin."].map(texto => {
    const span = new Elemento("span");
    span.textContent = texto;
    contenido.append(span);
    return span;
  });
  const documental = new Elemento("a", "", "cite cite-inline");
  documental.dataset.cite = "POL-DEVO-001-2";
  const producto = new Elemento("button", "", "cite cite-inline");
  producto.dataset.cite = "producto:WM-CC-2401";
  contenido.append(documental, producto);
  const acciones = new Elemento("div", "", "copilot-actions");
  const leer = new Elemento("button");
  leer.setAttribute("data-voz-leer", "");
  leer.dataset.turnoIndice = String(indice);
  acciones.append(leer);
  li.append(acciones);
  return { li, frases, documental, producto, acciones, leer };
}

function entorno(idioma = "es", conTurno = false, opciones = {}) {
  const body = new Elemento("body");
  const panelChat = new Elemento("section", "chat-panel");
  panelChat.dataset.conversacionId = "conv-local";
  const historial = new Elemento("ol", "thread-list");
  panelChat.append(historial);
  const turno = conTurno ? crearTurno(1) : null;
  if (turno) historial.append(turno.li);
  const formulario = new Elemento("form", "query-form");
  formulario.dataset.scribeTokenUrl = "/voz/scribe-token";
  formulario.dataset.sintetizarUrl = "/voz/sintetizar";
  const campo = new Elemento("textarea", "customer-query");
  const escuchar = new Elemento("button", "voz-escuchar");
  const panelEscucha = new Elemento("section", "voz-escucha-panel");
  panelEscucha.hidden = true;
  const parcial = new Elemento("p", "voz-escucha-parcial");
  const estadoEscucha = new Elemento("p", "voz-escucha-estado");
  const revision = new Elemento("div", "voz-revisar-panel");
  revision.hidden = true;
  const terminar = new Elemento("button", "voz-terminar-revisar");
  const escribir = new Elemento("button", "voz-escribir-lugar");
  formulario.append(campo, escuchar, panelEscucha, parcial, estadoEscucha, revision, terminar, escribir);
  const barra = new Elemento("section", "voz-lectura-barra");
  barra.hidden = true;
  const pausar = new Elemento("button", "voz-leer-pausar");
  pausar.append(new Elemento("span"));
  const detener = new Elemento("button", "voz-leer-detener");
  const estadoLectura = new Elemento("p", "voz-lectura-estado");
  barra.append(pausar, detener, estadoLectura);
  const tabEvidencia = new Elemento("button", "tab-evidencia");
  tabEvidencia.setAttribute("aria-selected", "true");
  body.append(panelChat, formulario, barra, tabEvidencia);

  const document = {
    body,
    activeElement: body,
    getElementById: id => body.querySelector("#" + id),
    querySelector: selector => {
      if (selector === 'meta[name="_csrf"]') return { getAttribute: () => "csrf-local" };
      if (selector === 'meta[name="_csrf_header"]') return { getAttribute: () => "X-CSRF-TOKEN" };
      return selector.startsWith("input[") ? null : body.querySelector(selector);
    },
    createElement: tag => new Elemento(tag),
    eventos: {},
    addEventListener(tipo, fn) { (this.eventos[tipo] ||= []).push(fn); }
  };
  body.documento = document;
  body.querySelectorAll("*");
  const asignarDocumento = nodo => { nodo.documento = document; nodo.children.forEach(asignarDocumento); };
  asignarDocumento(body);
  const registros = [];
  const sockets = [];
  const audios = [];
  const marcos = new Map();
  const temporizadores = new Map();
  let secuencia = 0;
  const selecciones = [];
  const productos = [];
  const fuentes = [];
  const window = {
    WellmartI18n: require("./i18n")(idioma),
    WellmartEvidencia: {
      seleccionar: cita => selecciones.push(cita.dataset.cite),
      mostrarProducto: datos => productos.push(datos),
      resaltarFuente: datos => fuentes.push(datos)
    },
    btoa,
    Event: EventoFalso,
    requestAnimationFrame: callback => { marcos.set(++secuencia, callback); return secuencia; },
    cancelAnimationFrame: id => marcos.delete(id),
    setTimeout: (callback, ms) => { temporizadores.set(++secuencia, { callback, ms }); return secuencia; },
    clearTimeout: id => temporizadores.delete(id)
  };
  const observadores = [];
  class MutationObserver {
    constructor(callback) { this.callback = callback; }
    observe(nodo) { observadores.push({ nodo, callback: this.callback }); }
  }
  const consola = Object.fromEntries(["log", "warn", "error"].map(n => [n, (...args) => registros.push(args)]));
  if (opciones.antesDeVoz) { opciones.antesDeVoz({ window, document }); }
  script.runInNewContext({ window, document, MutationObserver, console: consola });
  const api = window.WellmartVoz;
  let capturasDetenidas = 0;
  api.configurar({
    crearWebSocket: url => { const ws = new WebSocketFalso(url); sockets.push(ws); return ws; },
    capturarMicrofono: () => ({ stop: () => { capturasDetenidas += 1; } }),
    crearAudio: src => { const reproductor = new AudioFalso(src); audios.push(reproductor); return reproductor; },
    timeoutCommitMs: 20
  });
  function click(nodo) {
    const evento = { type: "click", target: nodo, preventDefault() { this.defaultPrevented = true; } };
    (document.eventos.click || []).forEach(fn => fn(evento));
    nodo.dispatchEvent(evento);
  }
  return { window, document, body, panelChat, tabEvidencia, formulario, campo, escuchar, panelEscucha, parcial, estadoEscucha, revision,
    barra, pausar, detener, estadoLectura, historial, turno, api, sockets, audios, registros, selecciones,
    productos, fuentes, observadores, click, temporizadores, marcos,
    capturasDetenidas: () => capturasDetenidas };
}

function configurarFetch(env, resultado) {
  const llamadas = [];
  env.window.fetch = (...args) => {
    llamadas.push(args);
    return typeof resultado === "function" ? resultado(...args) : Promise.resolve(resultado);
  };
  return llamadas;
}

async function drenar() {
  await Promise.resolve();
  await Promise.resolve();
  await Promise.resolve();
}

async function abrirEscucha(env, idioma = "es") {
  const llamadas = configurarFetch(env, respuesta(200, datosScribe(idioma)));
  const inicio = env.api.iniciarEscucha();
  assert.equal(await inicio, true);
  env.sockets[0].abrir();
  await drenar();
  return llamadas;
}

for (const idioma of ["es", "en"]) {
  test("Scribe ES/EN usa CSRF, parámetros congelados, keyterms y texto sin XSS en " + idioma, async () => {
    const env = entorno(idioma);
    const llamadas = await abrirEscucha(env, idioma);
    const [url, init] = llamadas[0];
    assert.equal(url, "/voz/scribe-token");
    assert.equal(init.method, "POST");
    assert.equal(init.credentials, "same-origin");
    assert.equal(init.headers["X-CSRF-TOKEN"], "csrf-local");
    const ws = env.sockets[0];
    assert.match(ws.url, /model_id=scribe_v3_live/);
    assert.match(ws.url, new RegExp("language_code=" + idioma));
    assert.match(ws.url, /commit_strategy=manual&audio_format=pcm_16000&token=/);
    assert.match(ws.url, new RegExp("token=token-" + idioma));
    assert.deepEqual(ws.enviados[0], { message_type: "update_keyterms", keyterms: ["Wellmart", "WM-CC-2401"] });
    ws.mensaje({ message_type: "partial_transcript", text: "<script>alert(1)</script>" });
    assert.equal(env.parcial.textContent, "<script>alert(1)</script>");
    assert.equal(env.parcial.querySelector("script"), null);
    assert.equal(env.api.actualizarKeyterms(["Nuevo"]), true);
    assert.deepEqual(ws.enviados.at(-1), { message_type: "update_keyterms", keyterms: ["Nuevo"] });
    ws.mensaje({ message_type: "keyterms_update_rejected" });
    assert.equal(env.api.estado().escucha, "escuchando");
    assert.equal(env.registros.flat().some(v => String(v).includes("token-") || String(v).includes("wss://")), false);
  });
}

function microfono(env, sampleRate = 48000) {
  const cierres = [];
  const pista = { kind: "audio", readyState: "live", stop: () => cierres.push("pista") };
  const recurso = { getTracks: () => [pista, { stop: () => cierres.push("otra") }] };
  const nodo = nombre => ({
    connect(destino) { this.destino = destino; },
    disconnect() { cierres.push(nombre); }
  });
  const fuente = nodo("fuente");
  const procesador = nodo("procesador");
  const contexto = {
    sampleRate, destination: {},
    createMediaStreamSource(stream) { assert.equal(stream, recurso); return fuente; },
    createScriptProcessor(tamano, canales) { assert.equal(canales, 1); return procesador; },
    close() { cierres.push("contexto"); return Promise.reject(new Error("ya cerrado")); }
  };
  env.window.navigator = { mediaDevices: { getUserMedia(config) {
    assert.deepEqual({ ...config.audio }, {
      channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true
    });
    return Promise.resolve(recurso);
  } } };
  env.api.configurar({
    capturarMicrofono: null,
    crearAudioContext(config) {
      if (config && sampleRate === 44100) throw new Error("frecuencia impuesta");
      if (sampleRate !== 44100) assert.equal(config.sampleRate, 16000);
      return contexto;
    }
  });
  function verificarCierre() {
    assert.equal(procesador.onaudioprocess, null);
    assert.deepEqual(cierres, ["fuente", "procesador", "contexto", "pista", "otra"]);
  }
  return { fuente, procesador, contexto, verificarCierre };
}

function bloque(muestras) {
  return { inputBuffer: { getChannelData(canal) { assert.equal(canal, 0); return muestras; } } };
}

for (const frecuencia of [16000, 44100, 48000]) {
  test("PCM16 mono LE a 16 kHz desde " + frecuencia + " conserva fase y se detiene antes del commit", async () => {
    const env = entorno();
    const { fuente, procesador, contexto, verificarCierre } = microfono(env, frecuencia);
    await abrirEscucha(env);
    assert.equal(fuente.destino, procesador);
    assert.equal(procesador.destino, contexto.destination);
    const ws = env.sockets[0];
    const procesar = procesador.onaudioprocess;
    const entrada = Float32Array.from({ length: Math.ceil(4096 * frecuencia / 16000) }, (_, i) => (i % 9 - 4) / 3);
    for (let i = 0; i < entrada.length; i += 1024) procesar(bloque(entrada.subarray(i, i + 1024)));
    const audio = ws.enviados.slice(1);
    assert.equal(audio.length, 2);
    for (const mensaje of audio) {
      assert.equal(mensaje.message_type, "input_audio_chunk");
      assert.equal(mensaje.sample_rate, 16000);
      assert.equal(mensaje.commit, false);
      assert.equal(Buffer.from(mensaje.audio_base_64, "base64").length, 4096);
    }
    const pcm = Buffer.concat(audio.map(m => Buffer.from(m.audio_base_64, "base64")));
    for (let i = 0; i < 4096; i++) {
      const x = i * frecuencia / 16000;
      const j = Math.floor(x);
      const muestra = entrada[j] * (1 - (x - j)) + (entrada[j + 1] ?? entrada[j]) * (x - j);
      const esperado = Math.max(-32768, Math.min(32767, Math.round(muestra * (muestra < 0 ? 32768 : 32767))));
      assert.ok(Math.abs(pcm.readInt16LE(2 * i) - esperado) <= 1, "muestra " + i);
    }
    const enviar = ws.send.bind(ws);
    ws.send = valor => { verificarCierre(); enviar(valor); };
    const pendiente = env.api.terminarYRevisar();
    procesar(bloque(entrada));
    assert.equal(ws.enviados.length, 4);
    assert.equal(ws.enviados.at(-1).commit, true);
    ws.mensaje({ message_type: "committed_transcript", text: "Listo" });
    assert.equal(await pendiente, true);
    verificarCierre();
  });
}

for (const motivo of ["error", "escribir", "cierre", "fallo de envío"]) {
  test("libera contexto, nodos y pistas por " + motivo, async () => {
    const env = entorno();
    const { procesador, verificarCierre } = microfono(env);
    await abrirEscucha(env);
    const ws = env.sockets[0];
    if (motivo === "error") ws.onerror();
    if (motivo === "escribir") env.api.escribirEnSuLugar();
    if (motivo === "cierre") ws.close(1000);
    if (motivo === "fallo de envío") {
      ws.send = () => { throw new Error("fallo"); };
      procesador.onaudioprocess(bloque(new Float32Array(6144)));
      assert.equal(env.api.estado().escucha, "error");
    }
    verificarCierre();
  });
}

test("si falla la conexión a 16 kHz cierra ese contexto y reintenta a frecuencia nativa", async () => {
  const env = entorno();
  const { contexto, verificarCierre } = microfono(env);
  let descartados = 0;
  env.api.configurar({
    crearAudioContext: config => config ? {
      createMediaStreamSource() { throw new Error("frecuencia incompatible"); },
      close() { descartados++; }
    } : contexto
  });
  await abrirEscucha(env);
  assert.equal(descartados, 1);
  assert.equal(env.api.estado().escucha, "escuchando");
  env.api.escribirEnSuLugar();
  verificarCierre();
});

test("si el procesador no arranca libera el contexto, la fuente y las pistas y muestra error de transcripción", async () => {
  const env = entorno();
  const { contexto, verificarCierre } = microfono(env);
  contexto.state = "suspended";
  contexto.resume = () => Promise.reject(new Error("audio bloqueado"));
  await abrirEscucha(env);
  await drenar();
  assert.equal(env.api.estado().escucha, "error");
  assert.equal(env.estadoEscucha.textContent, "No se pudo transcribir el audio; intente de nuevo o escriba la consulta.");
  assert.equal(env.sockets[0].closeCode, 1000);
  verificarCierre();
});

test("terminarYRevisar vacía el fragmento PCM pendiente menor a 128 ms junto al commit", async () => {
  const env = entorno();
  const { procesador, verificarCierre } = microfono(env, 16000);
  await abrirEscucha(env);
  const ws = env.sockets[0];
  const entrada = new Float32Array(500).fill(0.5);
  procesador.onaudioprocess(bloque(entrada));
  assert.equal(ws.enviados.length, 1, "menos de 2048 muestras quedan en búfer");
  const pendiente = env.api.terminarYRevisar();
  verificarCierre();
  assert.equal(ws.enviados.length, 2);
  const cierre = ws.enviados[1];
  assert.equal(cierre.message_type, "input_audio_chunk");
  assert.equal(cierre.sample_rate, 16000);
  assert.equal(cierre.commit, true);
  const pcm = Buffer.from(cierre.audio_base_64, "base64");
  assert.equal(pcm.length, 500 * 2);
  assert.equal(pcm.readInt16LE(0), Math.round(0.5 * 32767));
  ws.mensaje({ message_type: "committed_transcript", text: "Folio final" });
  assert.equal(await pendiente, true);
});

test("sin contexto ni pistas activas mantiene la revisión y libera el recurso", async () => {
  for (const estado of ["live", "ended", "vacío"]) {
    const env = entorno();
    let paradas = 0;
    const pista = { readyState: estado, stop: () => { paradas++; } };
    env.api.configurar({
      capturarMicrofono: () => ({ getTracks: () => estado === "vacío" ? [] : [pista] }),
      crearAudioContext: estado === "live" ? null : () => assert.fail("sin pista activa")
    });
    await abrirEscucha(env);
    assert.equal(env.api.estado().escucha, "escuchando");
    env.api.escribirEnSuLugar();
    assert.equal(paradas, estado === "vacío" ? 0 : 1);
  }
});

test("permiso tardío durante commit libera la pista y el timeout deja el parcial para revisión", async () => {
  const env = entorno();
  let permitir;
  let paradas = 0;
  let submits = 0;
  env.formulario.addEventListener("submit", () => { submits++; });
  env.api.configurar({ capturarMicrofono: () => new Promise(resolve => { permitir = resolve; }) });
  await abrirEscucha(env);
  env.sockets[0].mensaje({ message_type: "partial_transcript", text: "Parcial" });
  const pendiente = env.api.terminarYRevisar();
  permitir({ getTracks: () => [{ stop: () => { paradas++; } }] });
  await drenar();
  assert.equal(paradas, 1);
  const [temporizador] = env.temporizadores.values();
  assert.equal(temporizador.ms, 20);
  temporizador.callback();
  assert.equal(await pendiente, true);
  assert.equal(env.campo.value, "Parcial");
  assert.equal(env.revision.hidden, false);
  assert.equal(submits, 0);
});

test("Revisar envía commit, deposita texto, emite input, enfoca y nunca envía el formulario", async () => {
  const env = entorno();
  let submits = 0;
  let inputs = 0;
  env.formulario.addEventListener("submit", () => { submits += 1; });
  env.campo.addEventListener("input", () => { inputs += 1; });
  await abrirEscucha(env);
  const ws = env.sockets[0];
  ws.mensaje({ message_type: "partial_transcript", text: "Parcial" });
  const pendiente = env.api.terminarYRevisar();
  assert.equal(env.capturasDetenidas(), 1);
  assert.deepEqual(ws.enviados.at(-1), {
    message_type: "input_audio_chunk", audio_base_64: "", sample_rate: 16000, commit: true
  });
  ws.mensaje({ message_type: "committed_transcript", text: "Texto confirmado" });
  assert.equal(await pendiente, true);
  assert.equal(env.campo.value, "Texto confirmado");
  assert.equal(inputs, 1);
  assert.equal(env.document.activeElement, env.campo);
  assert.equal(env.panelEscucha.hidden, true);
  assert.equal(env.revision.hidden, false);
  assert.equal(submits, 0);
  assert.equal(ws.closeCode, 1000);
});

test("Escribir en su lugar detiene micrófono, cierra WS y conserva control humano", async () => {
  const env = entorno();
  await abrirEscucha(env);
  env.api.escribirEnSuLugar();
  assert.equal(env.capturasDetenidas(), 1);
  assert.equal(env.sockets[0].closeCode, 1000);
  assert.equal(env.panelEscucha.hidden, true);
  assert.equal(env.escuchar.disabled, false);
  assert.equal(env.document.activeElement, env.campo);
});

test("cancelación durante POST Scribe no abre sockets huérfanos", async () => {
  const env = entorno();
  let resolver;
  env.window.fetch = () => new Promise(resolve => { resolver = resolve; });
  const pendiente = env.api.iniciarEscucha();
  await Promise.resolve();
  env.api.escribirEnSuLugar();
  resolver(respuesta(200, datosScribe("es")));
  assert.equal(await pendiente, false);
  assert.equal(env.sockets.length, 0);
  assert.equal(env.escuchar.disabled, false);
});

for (const caso of ["503", "502", "401", "403", "red"]) {
  test("Scribe " + caso + " informa error recuperable y habilita reintento", async () => {
    const env = entorno("en");
    configurarFetch(env, caso === "red" ? () => Promise.reject(new Error("offline")) : respuesta(Number(caso), {}));
    assert.equal(await env.api.iniciarEscucha(), false);
    assert.equal(env.estadoEscucha.textContent, "The audio could not be transcribed; try again or type the question.");
    assert.equal(env.escuchar.disabled, false);
    assert.equal(env.sockets.length, 0);
  });
}

test("ausencia o rechazo de micrófono cierra WS y ofrece escribir", async () => {
  const env = entorno();
  env.api.configurar({ capturarMicrofono: () => Promise.reject(new Error("denied")) });
  await abrirEscucha(env);
  await drenar();
  assert.equal(env.estadoEscucha.textContent, "No se detectó un micrófono; conecte uno o escriba la consulta.");
  assert.equal(env.sockets[0].closeCode, 1000);
  assert.equal(env.escuchar.disabled, false);
});

test("TTS sincroniza 0.15/0.65/1.20 s, evidencia documental/producto y click-to-seek", async () => {
  const env = entorno("es", true);
  const llamadas = configurarFetch(env, respuesta(200, datosAudio()));
  assert.equal(await env.api.leerTurno(1), true);
  const [url, init] = llamadas[0];
  assert.equal(url, "/voz/sintetizar");
  assert.equal(init.headers["X-CSRF-TOKEN"], "csrf-local");
  assert.equal(init.headers["Content-Type"], "application/json");
  assert.deepEqual(JSON.parse(init.body), { conversacionId: "conv-local", turnoIndice: 1 });
  const audio = env.audios[0];
  assert.equal(audio.src, "data:audio/mpeg;base64,QUJD");
  audio.currentTime = 0.15;
  audio.emit("timeupdate");
  assert.equal(env.turno.frases[0].classList.contains("voz-frase-activa"), true);
  assert.deepEqual(env.selecciones, ["POL-DEVO-001-2"]);
  audio.currentTime = 0.65;
  audio.emit("timeupdate");
  assert.equal(env.turno.frases[1].classList.contains("voz-frase-activa"), true);
  assert.deepEqual(env.selecciones, ["POL-DEVO-001-2", "producto:WM-CC-2401"]);
  audio.currentTime = 1.20;
  audio.emit("timeupdate");
  assert.equal(env.turno.frases[2].classList.contains("voz-frase-activa"), true);
  assert.equal(env.turno.li.querySelectorAll(".voz-frase-activa").length, 1);
  assert.equal(env.api.irAFrase(1), true);
  assert.equal(audio.currentTime, 0.5);
  assert.equal(env.selecciones.at(-1), "producto:WM-CC-2401");
  env.click(env.turno.frases[0]);
  assert.equal(audio.currentTime, 0);
  assert.equal(env.selecciones.at(-1), "POL-DEVO-001-2");
});

test("Pausar, reanudar, detener y ended restauran controles y foco", async () => {
  const env = entorno("es", true);
  configurarFetch(env, respuesta(200, datosAudio()));
  env.turno.leer.documento = env.document;
  env.turno.leer.focus();
  await env.api.leerTurno(1);
  const audio = env.audios[0];
  env.api.pausarLectura();
  assert.equal(audio.pausas, 1);
  assert.equal(env.pausar.textContent, "Reanudar");
  await env.api.reanudarLectura();
  assert.equal(audio.reproducciones, 2);
  assert.equal(env.pausar.textContent, "Pausar");
  env.api.irAFrase(1);
  env.api.detenerLectura();
  assert.equal(audio.currentTime, 0);
  assert.equal(env.barra.hidden, true);
  assert.equal(env.turno.li.querySelectorAll(".voz-frase-activa").length, 0);
  assert.equal(env.document.activeElement, env.turno.leer);

  await env.api.leerTurno(1);
  env.audios[1].emit("ended");
  assert.equal(env.estadoLectura.textContent, "Lectura completada");
  assert.equal(env.pausar.disabled, true);
  assert.equal(env.turno.li.querySelectorAll(".voz-frase-activa").length, 0);
});

test("cancelación durante síntesis descarta audio y mantiene la UI limpia", async () => {
  const env = entorno("es", true);
  let resolver;
  env.window.fetch = () => new Promise(resolve => { resolver = resolve; });
  const pendiente = env.api.leerTurno(1);
  await Promise.resolve();
  env.api.detenerLectura();
  resolver(respuesta(200, datosAudio()));
  assert.equal(await pendiente, false);
  assert.equal(env.audios.length, 0);
  assert.equal(env.barra.hidden, true);
});

for (const caso of ["503", "502", "404", "red"]) {
  test("TTS " + caso + " muestra error sin bloquear la interfaz", async () => {
    const env = entorno("en", true);
    configurarFetch(env, caso === "red" ? () => Promise.reject(new Error("offline")) : respuesta(Number(caso), {}));
    assert.equal(await env.api.leerTurno(1), false);
    assert.equal(env.estadoLectura.textContent, "The answer could not be read aloud; try again.");
    assert.equal(env.pausar.disabled, true);
    assert.equal(env.detener.disabled, false);
  });
}

test("lectura EN usa textos Reading/Resume y mantiene sincronización", async () => {
  const env = entorno("en", true);
  configurarFetch(env, respuesta(200, datosAudio("en")));
  await env.api.leerTurno(1);
  assert.equal(env.estadoLectura.textContent, "Reading…");
  env.api.pausarLectura();
  assert.equal(env.pausar.textContent, "Resume");
  assert.equal(env.turno.frases[0].getAttribute("aria-label"), "Go to sentence");
});

test("MutationObserver añade lectura a un turno SSE sin modificar chat.js", () => {
  const env = entorno();
  const nuevo = crearTurno(2);
  nuevo.acciones.replaceChildren();
  env.historial.append(nuevo.li);
  env.observadores[0].callback([]);
  const boton = nuevo.acciones.querySelector("[data-voz-leer]");
  assert.ok(boton);
  assert.equal(boton.dataset.turnoIndice, "2");
  assert.equal(boton.textContent, "Leer la respuesta");
  assert.equal(boton.getAttribute("data-icon"), "volume-2");
});

test("voz.js no interpreta HTML ni registra tokens, audio o PII", () => {
  const fuente = fs.readFileSync("src/main/resources/static/js/voz.js", "utf8");
  assert.doesNotMatch(fuente, /(?:innerHTML|outerHTML|insertAdjacentHTML)\s*=/);
  assert.doesNotMatch(fuente, /console\.(?:log|warn|error)\s*\(/);
});

test("B-01 click-to-seek móvil no alterna dos veces y respeta pestaña inactiva", async () => {
  let llamadas = 0;
  const env = entorno("es", true, { antesDeVoz: ({ window, document }) => {
    window.WellmartEvidencia.seleccionar = cita => {
      llamadas += 1;
      if (cita.getAttribute("aria-current") === "true") { cita.removeAttribute("aria-current"); }
      else { cita.setAttribute("aria-current", "true"); }
    };
    document.addEventListener("click", evento => {
      const cita = evento.target.closest(".cite-inline[data-cite]");
      if (cita) { window.WellmartEvidencia.seleccionar(cita); }
    }, true);
  } });
  configurarFetch(env, respuesta(200, datosAudio()));
  await env.api.leerTurno(1);
  const audio = env.audios[0];
  llamadas = 0;
  env.click(env.turno.producto);
  assert.equal(audio.currentTime, 0.5);
  assert.equal(env.turno.frases[1].classList.contains("voz-frase-activa"), true);
  assert.equal(env.turno.producto.getAttribute("aria-current"), "true");
  assert.equal(llamadas, 1, "solo el listener previo de evidencia selecciona");

  const otro = entorno("es", true);
  configurarFetch(otro, respuesta(200, datosAudio()));
  await otro.api.leerTurno(1);
  otro.tabEvidencia.setAttribute("aria-selected", "false");
  otro.turno.producto.setAttribute("aria-current", "true");
  const previas = otro.selecciones.length;
  otro.api.irAFrase(1);
  assert.equal(otro.selecciones.length, previas + 1, "pestaña inactiva sí fuerza selección");
  assert.equal(otro.selecciones.at(-1), "producto:WM-CC-2401");
});

test("M-01 el observador sobrevive al reemplazo completo de thread-list", () => {
  const env = entorno();
  const reemplazo = new Elemento("ol", "thread-list");
  const nuevo = crearTurno(2);
  nuevo.acciones.replaceChildren();
  reemplazo.append(nuevo.li);
  env.panelChat.replaceChildren(reemplazo);
  assert.equal(env.observadores[0].nodo, env.panelChat);
  env.observadores[0].callback([]);
  const boton = nuevo.acciones.querySelector("[data-voz-leer]");
  assert.ok(boton);
  assert.equal(boton.dataset.turnoIndice, "2");
});

test("M-02 submit y escribir en su lugar ocultan Revisar", () => {
  const env = entorno();
  env.revision.hidden = false;
  env.formulario.dispatchEvent(new EventoFalso("submit"));
  assert.equal(env.revision.hidden, true);
  env.revision.hidden = false;
  env.api.escribirEnSuLugar();
  assert.equal(env.revision.hidden, true);
});

test("M-03 error con chat desconectado mantiene Escuchar deshabilitado", async () => {
  const env = entorno();
  env.campo.disabled = true;
  env.panelChat.dataset.conversacionId = "";
  configurarFetch(env, respuesta(503, {}));
  assert.equal(await env.api.iniciarEscucha(), false);
  assert.equal(env.escuchar.disabled, true);
  env.campo.disabled = false;
  env.panelChat.dataset.conversacionId = "conv-local";
  configurarFetch(env, respuesta(502, {}));
  await env.api.iniciarEscucha();
  assert.equal(env.escuchar.disabled, false);
});

test("M-04 dos frases con la misma fuente conservan insignias y tiempos independientes", async () => {
  const env = entorno("es", true);
  const segunda = new Elemento("a", "", "cite cite-inline");
  segunda.dataset.cite = "POL-DEVO-001-2";
  const contenido = env.turno.li.querySelector(".copilot-card");
  contenido.replaceChildren(env.turno.frases[0], env.turno.documental,
    env.turno.frases[1], segunda, env.turno.frases[2], env.turno.producto);
  const datos = datosAudio();
  datos.frases[1].claveCita = "POL-DEVO-001-2";
  datos.frases[1].esProducto = false;
  configurarFetch(env, respuesta(200, datos));
  await env.api.leerTurno(1);
  assert.equal(env.turno.documental.dataset.vozFraseIndice, "0");
  assert.equal(env.turno.documental.dataset.vozInicioMs, "0");
  assert.equal(segunda.dataset.vozFraseIndice, "1");
  assert.equal(segunda.dataset.vozInicioMs, "500");
  env.api.irAFrase(1);
  assert.equal(env.audios[0].currentTime, 0.5);
  assert.equal(env.selecciones.at(-1), "POL-DEVO-001-2");
});
