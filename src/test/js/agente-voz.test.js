"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const evidenciaJs = new vm.Script(fs.readFileSync("src/main/resources/static/js/evidencia.js", "utf8"),
  { filename: "evidencia.js" });
const agenteJs = new vm.Script(fs.readFileSync("src/main/resources/static/js/agente-voz.js", "utf8"),
  { filename: "agente-voz.js" });

class Elemento {
  constructor(tag, clase = "", id = "") {
    this.tagName = tag.toUpperCase();
    this.id = id;
    this.className = clase;
    this.dataset = {};
    this.atributos = new Map();
    this.eventos = {};
    this.nodos = [];
    this.disabled = false;
    this.hidden = false;
    this.classList = {
      contains: nombre => this.className.split(" ").includes(nombre),
      add: nombre => { if (!this.classList.contains(nombre)) this.className += " " + nombre; },
      remove: nombre => { this.className = this.className.split(" ").filter(c => c !== nombre).join(" "); },
      toggle: (nombre, activo) => activo ? this.classList.add(nombre) : this.classList.remove(nombre)
    };
  }
  get children() { return this.nodos.filter(n => n instanceof Elemento); }
  get textContent() { return this.nodos.map(n => typeof n === "string" ? n : n.textContent).join(""); }
  set textContent(texto) { this.replaceChildren(texto); }
  get previousElementSibling() { return this.padre?.children[this.padre.children.indexOf(this) - 1]; }
  get nextElementSibling() { return this.padre?.children[this.padre.children.indexOf(this) + 1]; }
  get isConnected() { return this.tagName === "BODY" || Boolean(this.padre?.isConnected); }
  addEventListener(tipo, fn) { this.eventos[tipo] = fn; }
  click() { this.eventos.click?.({ target: this }); }
  focus() { let raiz = this; while (raiz.padre) raiz = raiz.padre; raiz.foco = this; }
  setAttribute(nombre, valor) { this.atributos.set(nombre, String(valor)); }
  getAttribute(nombre) { return this.atributos.get(nombre) ?? null; }
  removeAttribute(nombre) { this.atributos.delete(nombre); }
  append(...nodos) {
    for (const nodo of nodos) if (nodo instanceof Elemento) nodo.padre = this;
    this.nodos.push(...nodos);
  }
  after(nodo) {
    nodo.padre = this.padre;
    this.padre.nodos.splice(this.padre.nodos.indexOf(this) + 1, 0, nodo);
  }
  remove() {
    if (!this.padre) return;
    this.padre.nodos.splice(this.padre.nodos.indexOf(this), 1);
    this.padre = null;
  }
  replaceChildren(...nodos) {
    this.children.forEach(n => n.remove());
    this.nodos = [];
    this.append(...nodos);
  }
  coincide(selector) {
    if (selector.startsWith("#chat-panel ")) {
      return Boolean(this.closest("#chat-panel")) && this.coincide(selector.slice(12));
    }
    if (selector === ".cite-inline[data-cite]") return this.classList.contains("cite-inline") && "cite" in this.dataset;
    const cita = selector.match(/^\.cite-inline\[data-cite="([^"]+)"\]$/);
    if (cita) return this.classList.contains("cite-inline") && this.dataset.cite === cita[1];
    const fuente = selector.match(/^\[data-cite="([^"]+)"\]\[data-fragmento\]$/);
    if (fuente) return this.dataset.cite === fuente[1] && "fragmento" in this.dataset;
    if (selector === '[role="tab"][aria-selected="true"]') return this.getAttribute("aria-selected") === "true";
    if (selector === 'button[data-memoria-cliente="true"]') return false;
    if (selector === "[hidden]") return this.hidden;
    if (selector.startsWith(".")) return this.classList.contains(selector.slice(1));
    if (selector.startsWith("#")) return this.id === selector.slice(1);
    return this.tagName === selector.toUpperCase();
  }
  closest(selector) { return this.coincide(selector) ? this : this.padre?.closest(selector) ?? null; }
  querySelectorAll(selector) {
    const selectores = selector.split(", ");
    return this.children.flatMap(n => [
      ...(selectores.some(s => n.coincide(s)) ? [n] : []), ...n.querySelectorAll(selector)
    ]);
  }
  querySelector(selector) { return this.querySelectorAll(selector)[0] ?? null; }
}

class WebSocketFalso {
  constructor(url) {
    this.url = url;
    this.enviados = [];
    this.readyState = 0;
  }
  send(valor) { this.enviados.push(JSON.parse(valor)); }
  abrir() { this.readyState = 1; this.onopen?.({}); }
  mensaje(valor) { this.onmessage?.({ data: JSON.stringify(valor) }); }
  close(codigo) {
    this.closeCode = codigo;
    this.readyState = 3;
    this.onclose?.({ code: codigo });
  }
}

function respuesta(status, cuerpo) {
  return { ok: status >= 200 && status < 300, status, json: async () => cuerpo };
}

function entorno(idioma = "es", conMeta = true) {
  const body = new Elemento("body");
  const chat = new Elemento("section", "", "chat-panel");
  const lateral = new Elemento("div", "lateral");
  const panel = new Elemento("div", "", "panel-evidencia");
  const tab = new Elemento("button", "", "tab-evidencia");
  tab.setAttribute("role", "tab");
  tab.setAttribute("aria-selected", "true");
  tab.addEventListener("click", () => { tab.setAttribute("aria-selected", "true"); panel.hidden = false; });
  const abrirLateral = new Elemento("button", "", "abrir-lateral");
  const cerrarLateral = new Elemento("button", "", "cerrar-lateral");
  lateral.append(tab, panel, cerrarLateral);
  body.append(chat, lateral, abrirLateral);

  const voz = new Elemento("section", "voz-agente", "voz-agente");
  voz.dataset.sesionUrl = "/voz/agente-sesion";
  const iniciar = new Elemento("button", "", "voz-agente-iniciar");
  const detener = new Elemento("button", "", "voz-agente-detener");
  detener.hidden = true;
  detener.disabled = true;
  const estado = new Elemento("p", "", "voz-agente-estado");
  const aviso = new Elemento("p", "", "voz-agente-aviso");
  aviso.hidden = true;
  const transcripcion = new Elemento("p", "", "voz-agente-transcripcion");
  transcripcion.hidden = true;
  const alerta = new Elemento("div", "alert alert-warning voz-agente-alerta", "voz-agente-alerta");
  alerta.hidden = true;
  alerta.setAttribute("role", "alert");
  const propuesta = new Elemento("p", "", "voz-agente-propuesta");
  propuesta.hidden = true;
  voz.append(iniciar, detener, estado, aviso, transcripcion, alerta, propuesta);
  body.append(voz);

  const metas = {
    'meta[name="_csrf"]': conMeta ? { getAttribute: () => "csrf-prueba" } : null,
    'meta[name="_csrf_header"]': conMeta ? { getAttribute: () => "X-CSRF-TOKEN" } : null
  };
  const document = {
    body,
    documentElement: { lang: idioma },
    getElementById: id => body.querySelector("#" + id),
    querySelector: selector => Object.hasOwn(metas, selector) ? metas[selector] : body.querySelector(selector),
    querySelectorAll: selector => body.querySelectorAll(selector),
    createElement: tag => new Elemento(tag),
    createElementNS: (_, tag) => new Elemento(tag),
    addEventListener() {}
  };
  const registros = [];
  const consola = Object.fromEntries(["log", "warn", "error"].map(nombre => [nombre, (...args) => registros.push(args)]));
  const window = {
    WellmartI18n: require("./i18n")(idioma),
    CSS: { escape: valor => valor },
    matchMedia: () => ({ matches: true, addEventListener() {} }),
    getSelection: () => "",
    requestAnimationFrame: () => 1,
    addEventListener() {}
  };
  const contexto = { document, window, console: consola, MutationObserver: class { observe() {} }, ResizeObserver: class { observe() {} } };
  evidenciaJs.runInNewContext(contexto);
  agenteJs.runInNewContext(contexto);
  const sockets = [];
  window.WellmartAgenteVoz.configurar({ crearWebSocket: url => {
    const socket = new WebSocketFalso(url);
    sockets.push(socket);
    return socket;
  } });
  return {
    window, document, body, chat, panel, tab, lateral, iniciar, detener, estado, aviso, transcripcion,
    alerta, api: window.WellmartAgenteVoz, evidencia: window.WellmartEvidencia, sockets, registros, metas
  };
}

function configurarFetch(env, resultado) {
  const llamadas = [];
  env.window.fetch = (...args) => {
    llamadas.push(args);
    return typeof resultado === "function" ? resultado(...args) : Promise.resolve(resultado);
  };
  return llamadas;
}

function datosSesion(idioma = "es") {
  return {
    signedUrl: "wss://prueba.invalid/conversation",
    locale: idioma,
    dynamicVariables: { session_token: "token-opaco-" + idioma, locale: idioma, has_customer: "true" }
  };
}

async function conectar(env, idioma = "es") {
  const llamadas = configurarFetch(env, respuesta(200, datosSesion(idioma)));
  const inicio = env.api.iniciar();
  assert.equal(env.api.estado(), "conectando");
  assert.equal(env.iniciar.disabled, true);
  assert.equal(env.api.iniciar(), inicio, "un doble clic reutiliza el inicio en curso");
  assert.equal(await inicio, true);
  assert.equal(env.sockets.length, 1);
  env.sockets[0].abrir();
  return llamadas;
}

async function drenar() {
  await Promise.resolve();
  await Promise.resolve();
  await Promise.resolve();
}

for (const idioma of ["es", "en"]) {
  test("inicio con CSRF e inicialización ElevenAgents en " + idioma, async () => {
    const env = entorno(idioma);
    const llamadas = await conectar(env, idioma);
    assert.equal(llamadas.length, 1);
    const [url, init] = llamadas[0];
    assert.equal(url, "/voz/agente-sesion");
    assert.equal(init.method, "POST");
    assert.equal(init.credentials, "same-origin");
    assert.equal(init.headers.Accept, "application/json");
    assert.equal(init.headers["X-Requested-With"], "XMLHttpRequest");
    assert.equal(init.headers["X-CSRF-TOKEN"], "csrf-prueba");
    assert.equal(env.api.estado(), "conectado");
    assert.equal(env.detener.hidden, false);
    assert.equal(env.detener.disabled, false);
    assert.equal(env.aviso.hidden, false);
    assert.deepEqual(env.sockets[0].enviados[0], {
      type: "conversation_initiation_client_data",
      dynamic_variables: { session_token: "token-opaco-" + idioma, locale: idioma, has_customer: "true" },
      conversation_config_override: { agent: { language: idioma } }
    });
    await env.api.iniciar();
    assert.equal(llamadas.length, 1, "una sesión conectada no repite POST");
  });
}

test("protocolo ping, transcripciones, audio, interrupción y cierre limpio sin filtrar secretos", async () => {
  const env = entorno();
  let detenidos = 0;
  const audios = [];
  env.api.configurar({ reproducirAudio: base64 => {
    audios.push(base64);
    return { stop: () => { detenidos += 1; } };
  } });
  await conectar(env);
  const ws = env.sockets[0];
  ws.mensaje({ type: "ping", ping_event: { event_id: 17 } });
  assert.deepEqual(ws.enviados.at(-1), { type: "pong", event_id: 17 });
  ws.mensaje({ type: "conversation_initiation_metadata" });
  assert.equal(env.api.estado(), "escuchando");
  assert.equal(env.estado.textContent, "Escuchando…");
  ws.mensaje({ type: "user_transcript", user_transcription_event: { user_transcript: "<b>Consulta</b>" } });
  assert.equal(env.transcripcion.textContent, "<b>Consulta</b>");
  assert.equal(env.transcripcion.querySelector("b"), null);
  ws.mensaje({ type: "agent_response", agent_response_event: { agent_response: "Respuesta de prueba" } });
  assert.equal(env.api.estado(), "hablando");
  assert.equal(env.transcripcion.textContent, "Respuesta de prueba");
  ws.mensaje({ type: "audio", audio_event: { audio_base_64: "QUJD" } });
  await drenar();
  assert.deepEqual(audios, ["QUJD"]);
  ws.mensaje({ type: "interruption" });
  assert.equal(detenidos, 1);
  assert.equal(env.api.estado(), "escuchando");
  env.api.detener();
  assert.equal(ws.closeCode, 1000);
  assert.equal(env.api.estado(), "desconectado");
  assert.equal(env.iniciar.disabled, false);
  assert.equal(env.detener.hidden, true);
  assert.equal(env.detener.disabled, true);
  assert.equal(env.aviso.hidden, true);
  ws.mensaje({ type: "agent_response", agent_response: "No debe procesarse" });
  assert.equal(env.transcripcion.textContent, "Respuesta de prueba");
  assert.equal(env.registros.flat().some(valor => String(valor).includes("wss://") || String(valor).includes("token-opaco")), false);
});

async function llamarHerramienta(env, nombre, parametros, id = "call-1") {
  const ws = env.sockets[0];
  const antes = ws.enviados.length;
  ws.mensaje({ type: "client_tool_call", client_tool_call: { tool_name: nombre, tool_call_id: id, parameters: parametros } });
  await drenar();
  assert.ok(ws.enviados.length > antes, "la herramienta responde sin cerrar ni bloquear la sesión");
  return ws.enviados.at(-1);
}

test("client_tool_call resaltar_fuente selecciona una cita DOM existente y devuelve resultado", async () => {
  const env = entorno();
  const cita = new Elemento("a", "cite cite-inline");
  cita.dataset = {
    cite: "POL-DEVO-002-5", identificador: "POL-DEVO-002, sección 5", titulo: "Devoluciones",
    fragmento: "El plazo es treinta días.", citaTextual: "treinta días", vigencia: "Vigente"
  };
  env.chat.append(cita);
  await conectar(env);
  const resultado = await llamarHerramienta(env, "resaltar_fuente", { id: "POL-DEVO-002#5" });
  assert.equal(resultado.type, "client_tool_result");
  assert.equal(resultado.tool_call_id, "call-1");
  assert.equal(resultado.is_error, false);
  assert.deepEqual(JSON.parse(resultado.result), { ok: true, id: "POL-DEVO-002#5" });
  assert.equal(cita.getAttribute("aria-current"), "true");
  assert.equal(env.panel.querySelector("mark").textContent, "treinta días");
});

test("client_tool_call resaltar_fuente pinta una fuente que aún no existe en el historial", async () => {
  const env = entorno("en");
  await conectar(env, "en");
  const resultado = await llamarHerramienta(env, "resaltar_fuente", {
    id: "POL-DEVO-002#5", cita: "POL-DEVO-002, section 5", titulo: "Returns",
    extracto: "Thirty days. <img>", citaTextual: "Thirty days.", vigencia: "Active"
  });
  assert.equal(resultado.is_error, false);
  assert.match(env.panel.textContent, /POL-DEVO-002, section 5/);
  assert.match(env.panel.textContent, /Thirty days\. <img>/);
  assert.equal(env.panel.querySelector("img"), null);
});

test("client_tool_call mostrar_producto usa la ficha real y devuelve producto:WM-CC-2401", async () => {
  const env = entorno();
  await conectar(env);
  const resultado = await llamarHerramienta(env, "mostrar_producto", {
    sku: "wm-cc-2401", nombre: "Crema Cedar", pais: "México", moneda: "MXN", precioLista: "349.00", tamano: "240 ml"
  });
  assert.equal(resultado.is_error, false);
  assert.deepEqual(JSON.parse(resultado.result), { ok: true, referencia: "producto:WM-CC-2401" });
  assert.match(env.panel.textContent, /producto:WM-CC-2401/);
  assert.match(env.panel.textContent, /349\.00 MXN/);
});

test("client_tool_call mostrar_alerta_escalamiento escapa <script> y no bloquea la sesión", async () => {
  const env = entorno("en");
  await conectar(env, "en");
  const resultado = await llamarHerramienta(env, "mostrar_alerta_escalamiento", {
    motivo: "<script>alert(1)</script>", equipo: "Support", detalle: "Review"
  });
  assert.equal(resultado.is_error, false);
  assert.equal(env.alerta.hidden, false);
  assert.match(env.alerta.textContent, /<script>alert\(1\)<\/script>/);
  assert.equal(env.alerta.querySelector("script"), null);
  assert.equal(env.api.estado(), "conectado");
  assert.equal(env.sockets[0].readyState, 1);
});

test("herramienta desconocida devuelve unknown_tool con is_error sin cerrar la llamada", async () => {
  const env = entorno();
  await conectar(env);
  const resultado = await llamarHerramienta(env, "herramienta_inexistente", {});
  assert.equal(resultado.result, "unknown_tool");
  assert.equal(resultado.is_error, true);
  assert.equal(env.api.estado(), "conectado");
  assert.equal(env.sockets[0].readyState, 1);
  assert.equal(env.sockets[0].closeCode, undefined);
});

test("503 y voz_no_configurada muestran el aviso específico y permiten reintentar", async () => {
  const env = entorno("en");
  const llamadas = configurarFetch(env, respuesta(503, { error: "voz_no_configurada" }));
  assert.equal(await env.api.iniciar(), false);
  assert.equal(env.estado.textContent, "The voice agent is not configured for this environment.");
  assert.equal(env.api.estado(), "desconectado");
  assert.equal(env.iniciar.disabled, false);
  assert.equal(env.sockets.length, 0);
  env.window.fetch = () => Promise.resolve(respuesta(200, datosSesion("en")));
  assert.equal(await env.api.iniciar(), true);
  assert.equal(env.sockets.length, 1);
  assert.equal(llamadas.length, 1);
});

for (const caso of ["502", "red"]) {
  test("fallo " + caso + " muestra error recuperable y rehabilita Iniciar", async () => {
    const env = entorno();
    configurarFetch(env, caso === "red" ? () => Promise.reject(new Error("offline")) : respuesta(502, { error: "voz_no_disponible" }));
    assert.equal(await env.api.iniciar(), false);
    assert.equal(env.estado.textContent, "El agente de voz no está disponible en este momento.");
    assert.equal(env.api.estado(), "desconectado");
    assert.equal(env.iniciar.disabled, false);
    assert.equal(env.iniciar.getAttribute("aria-busy"), null);
    assert.equal(env.detener.hidden, true);
    assert.equal(env.sockets.length, 0);
  });
}

test("fallback CSRF de formulario y respuesta 200 voz_no_configurada", async () => {
  const env = entorno("es", false);
  const campo = new Elemento("input");
  campo.value = "csrf-formulario";
  env.body.append(campo);
  env.metas['input[name="_csrf"]'] = campo;
  const llamadas = configurarFetch(env, respuesta(200, { error: "voz_no_configurada" }));
  await env.api.iniciar();
  assert.equal(llamadas[0][1].headers["X-CSRF-TOKEN"], "csrf-formulario");
  assert.equal(env.estado.textContent, "El agente de voz no está configurado para este entorno.");
  assert.equal(env.iniciar.disabled, false);
});

test("una respuesta sin URL válida no abre WebSocket ni registra valores sensibles", async () => {
  const env = entorno();
  configurarFetch(env, respuesta(200, { signedUrl: "https://inseguro.invalid", locale: "es", dynamicVariables: {} }));
  assert.equal(await env.api.iniciar(), false);
  assert.equal(env.sockets.length, 0);
  assert.equal(env.api.estado(), "desconectado");
  assert.equal(env.registros.length, 0);
  const fuente = fs.readFileSync("src/main/resources/static/js/agente-voz.js", "utf8");
  assert.doesNotMatch(fuente, /console\.(?:log|warn|error)\s*\(/);
  assert.doesNotMatch(fuente, /innerHTML\s*=/);
});

test("M-06 detener durante el POST descarta la respuesta sin WebSocket ni credenciales huérfanas", async () => {
  const env = entorno();
  let resolver;
  let llamadas = 0;
  env.window.fetch = () => {
    llamadas += 1;
    return new Promise(resolve => { resolver = resolve; });
  };
  const pendiente = env.api.iniciar();
  await Promise.resolve();
  assert.equal(llamadas, 1);
  assert.equal(env.api.estado(), "conectando");
  env.api.detener();
  resolver(respuesta(200, datosSesion("es")));
  assert.equal(await pendiente, false);
  await drenar();
  assert.equal(env.sockets.length, 0);
  assert.equal(env.api.estado(), "desconectado");
  assert.equal(env.iniciar.disabled, false);
  assert.equal(env.estado.textContent, "Agente desconectado");
  assert.equal(env.registros.length, 0);
});

test("M-08 no envía client_tool_result al socket cerrado o sustituido", async () => {
  const env = entorno();
  await conectar(env);
  const ws = env.sockets[0];
  const antes = ws.enviados.length;
  ws.mensaje({
    type: "client_tool_call",
    client_tool_call: { tool_name: "mostrar_producto", tool_call_id: " tardía", parameters: { sku: "WM-CC-2401" } }
  });
  env.api.detener();
  await drenar();
  assert.equal(ws.enviados.length, antes);
  assert.equal(ws.readyState, 3);
  assert.equal(env.api.estado(), "desconectado");
});

for (const status of [401, 403]) {
  test("M-08 HTTP " + status + " muestra error recuperable sin abrir WebSocket", async () => {
    const env = entorno();
    configurarFetch(env, respuesta(status, { error: status === 401 ? "unauthorized" : "forbidden" }));
    assert.equal(await env.api.iniciar(), false);
    assert.equal(env.estado.textContent, "El agente de voz no está disponible en este momento.");
    assert.equal(env.api.estado(), "desconectado");
    assert.equal(env.iniciar.disabled, false);
    assert.equal(env.sockets.length, 0);
  });
}

test("el inicio deshabilitado pide identificar al cliente sin solicitar sesión", async () => {
  const env = entorno();
  env.iniciar.disabled = true;
  const llamadas = configurarFetch(env);
  assert.equal(await env.api.iniciar(), false);
  assert.equal(env.estado.textContent, "Identifica primero al cliente antes de iniciar el agente de voz.");
  assert.equal(env.api.estado(), "desconectado");
  assert.equal(llamadas.length, 0);
  assert.equal(env.sockets.length, 0);
});

test("409 cliente_requerido bloquea nuevos intentos y no abre WebSocket", async () => {
  const env = entorno("en");
  const llamadas = configurarFetch(env, respuesta(409, { error: "cliente_requerido" }));
  assert.equal(await env.api.iniciar(), false);
  assert.equal(env.estado.textContent, "Identify the customer first before starting the voice agent.");
  assert.equal(env.api.estado(), "desconectado");
  env.api.detener();
  assert.equal(env.iniciar.disabled, true);
  assert.equal(await env.api.iniciar(), false);
  assert.equal(llamadas.length, 1);
  assert.equal(env.sockets.length, 0);
});
