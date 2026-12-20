"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

class Elemento {
  constructor(tag, id) {
    this.tagName = tag.toUpperCase();
    this.id = id || "";
    this.children = [];
    this.parentNode = null;
    this.dataset = {};
    this.style = {};
    this.attributes = {};
    this.listeners = {};
    this.className = "";
    this.textContent = "";
    this.value = "";
    this.disabled = false;
    this.hidden = false;
    this.scrollHeight = 40;
    this.scrollTop = 0;
    this.clientHeight = 40;
    this.classList = {
      toggle: (clase, activo) => {
        const clases = new Set(this.className.split(" ").filter(Boolean));
        if (activo) clases.add(clase); else clases.delete(clase);
        this.className = [...clases].join(" ");
      }
    };
  }
  appendChild(hijo) { hijo.parentNode = this; this.children.push(hijo); return hijo; }
  append(...hijos) { hijos.forEach(h => this.appendChild(h)); }
  get nextElementSibling() {
    if (!this.parentNode) return null;
    const hermanos = this.parentNode.children;
    return hermanos[hermanos.indexOf(this) + 1] || null;
  }
  after(nuevo) {
    if (this.nextElementSibling) this.parentNode.insertBefore(nuevo, this.nextElementSibling);
    else this.parentNode.appendChild(nuevo);
  }
  remove() {
    if (!this.parentNode) return;
    const i = this.parentNode.children.indexOf(this);
    if (i >= 0) this.parentNode.children.splice(i, 1);
    this.parentNode = null;
  }
  replaceWith(nuevo) {
    const i = this.parentNode.children.indexOf(this);
    this.parentNode.children[i] = nuevo;
    nuevo.parentNode = this.parentNode;
    this.parentNode = null;
  }
  insertBefore(nuevo, referencia) {
    if (nuevo.parentNode) nuevo.remove();
    const i = this.children.indexOf(referencia);
    nuevo.parentNode = this;
    this.children.splice(i, 0, nuevo);
    return nuevo;
  }
  setAttribute(nombre, valor) { this.attributes[nombre] = String(valor); }
  getAttribute(nombre) { return this.attributes[nombre] ?? null; }
  addEventListener(tipo, manejador) { (this.listeners[tipo] ||= []).push(manejador); }
  click() {
    const evento = { target: this };
    for (let nodo = this; nodo; nodo = nodo.parentNode) {
      (nodo.listeners.click || []).forEach(manejador => manejador(evento));
    }
  }
  closest(selector) {
    for (let nodo = this; nodo; nodo = nodo.parentNode) if (coincide(nodo, selector)) return nodo;
    return null;
  }
  focus() { this.focused = true; }
  querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
  querySelectorAll(selectores) {
    const lista = [];
    const visitar = nodo => {
      nodo.children.forEach(hijo => {
        if (selectores.split(",").some(selector => coincide(hijo, selector.trim()))) lista.push(hijo);
        visitar(hijo);
      });
    };
    visitar(this);
    return lista;
  }
}

function coincide(nodo, selector) {
  if (selector === "[data-copy='respuesta']") return nodo.dataset.copy === "respuesta";
  if (selector.startsWith("#")) return nodo.id === selector.slice(1);
  if (selector.startsWith(".")) return nodo.className.split(" ").includes(selector.slice(1));
  const nombre = selector.match(/^\[name="([^"]+)"\]$/);
  if (nombre) return nodo.attributes.name === nombre[1];
  const atributo = selector.match(/^\[data-([a-z-]+)\]$/);
  if (atributo) {
    const clave = atributo[1].replace(/-([a-z])/g, (_, letra) => letra.toUpperCase());
    return Object.hasOwn(nodo.dataset, clave);
  }
  return nodo.tagName === selector.toUpperCase();
}

class Documento {
  constructor(raices) { this.raices = raices; }
  createElement(tag) { return new Elemento(tag); }
  getElementById(id) {
    let encontrado = null;
    const visitar = nodo => {
      if (encontrado) return;
      if (nodo.id === id) { encontrado = nodo; return; }
      nodo.children.forEach(visitar);
    };
    this.raices.forEach(nodo => { if (!nodo.parentNode) visitar(nodo); });
    return encontrado;
  }
  querySelectorAll(selectores) {
    return this.raices.filter(nodo => !nodo.parentNode)
      .flatMap(nodo => nodo.querySelectorAll(selectores));
  }
}

function entorno(idioma) {
  const panel = new Elemento("section", "chat-panel");
  panel.dataset.conversacionId = "conv-A";
  panel.dataset.clienteId = "7";
  const cabecera = panel.appendChild(new Elemento("div", "cabecera-chat"));
  const estado = cabecera.appendChild(new Elemento("p", "thread-status"));
  estado.textContent = "Listo para consultar";
  const historial = panel.appendChild(new Elemento("div", "chat-historial"));
  historial.scrollHeight = 2000;
  historial.clientHeight = 200;
  historial.scrollTop = 1800;
  const lista = historial.appendChild(new Elemento("ol", "thread-list"));
  const vacio = historial.appendChild(new Elemento("div", "thread-empty"));
  vacio.hidden = true;

  const actividad = historial.appendChild(new Elemento("section", "actividad"));
  actividad.className = "actividad";
  actividad.hidden = true;
  const actual = actividad.appendChild(new Elemento("div"));
  actual.className = "actividad-actual";
  actual.appendChild(new Elemento("span")).className = "actividad-indicador";
  const titulo = actual.appendChild(new Elemento("strong", "actividad-titulo"));
  const nota = actividad.appendChild(new Elemento("p", "actividad-nota"));
  nota.hidden = true;
  const pasos = actividad.appendChild(new Elemento("ol", "actividad-pasos"));
  pasos.hidden = true;
  const acciones = actividad.appendChild(new Elemento("div"));
  const vista = acciones.appendChild(new Elemento("button", "actividad-vista"));
  vista.setAttribute("aria-expanded", "false");
  const vistaTexto = vista.appendChild(new Elemento("span", "actividad-vista-texto"));
  vistaTexto.textContent = "Ver actividades";
  const recuperar = acciones.appendChild(new Elemento("button", "actividad-recuperar"));
  recuperar.hidden = true;
  const cancelar = acciones.appendChild(new Elemento("button", "actividad-cancelar"));
  const anuncio = historial.appendChild(new Elemento("p", "actividad-anuncio"));

  const aviso = panel.appendChild(new Elemento("div", "chat-nuevo"));
  aviso.hidden = true;
  aviso.appendChild(new Elemento("button", "ir-respuesta"));
  const principal = new Elemento("main");
  const lateral = new Elemento("div", "panel-lateral");
  principal.append(panel, lateral);
  lateral.appendChild(new Elemento("aside", "context-panel"));
  const fuentes = lateral.appendChild(new Elemento("section", "retrieved-sources"));
  fuentes.appendChild(new Elemento("article", "fuente-antigua"));
  const formulario = new Elemento("form", "query-form");
  formulario.action = "/home";
  formulario.dataset.ejecucionesUrl = "/home/ejecuciones";
  const texto = formulario.appendChild(new Elemento("textarea", "customer-query"));
  texto.value = "consulta";
  const envio = formulario.appendChild(new Elemento("input", "envio-id"));
  envio.value = "envio-1";
  const modo = formulario.appendChild(new Elemento("input"));
  modo.setAttribute("name", "modo");
  modo.value = "hibrida";
  const boton = formulario.appendChild(new Elemento("button", "send-submit"));
  panel.appendChild(formulario);
  const document = new Documento([principal]);
  const peticiones = [];
  let uuid = 0;
  const contexto = {
    document,
    window: {
      addEventListener() {},
      // Avanzar el reintento al agotar las microtareas sin esperar al reloj del sistema.
      setTimeout(fn) { queueMicrotask(fn); },
      WellmartChatUI: { actualizar() {
        document.querySelectorAll("[data-icon]").forEach(nodo => {
          if (nodo.querySelector("svg") || !nodo.dataset.icon) return;
          const svg = new Elemento("svg");
          svg.className = "icon";
          svg.dataset.icono = nodo.dataset.icon;
          nodo.appendChild(svg);
        });
      } },
      crypto: { randomUUID() { return `uuid-${++uuid}`; } }, console
    },
    AbortController,
    TextDecoder,
    FormData: class {
      constructor() {
        this.datos = { conversacionId: "conv-A", envioId: envio.value, modo: modo.value,
          consulta: texto.value, _csrf: "token" };
      }
    },
    DOMParser: class { parseFromString() { return contexto.siguienteHtml; } },
    fetch: (url, opciones = {}) => new Promise((resolve, reject) => {
      peticiones.push({ url, opciones, resolve, reject });
    }),
    console
  };
  if (idioma) {
    document.documentElement = { lang: idioma };
    contexto.window.WellmartI18n = require("./i18n")(idioma);
  }
  vm.createContext(contexto);
  vm.runInContext(fs.readFileSync("src/main/resources/static/js/chat.js", "utf8"), contexto);
  return {
    contexto, peticiones, panel, historial, lista, texto, boton, estado, aviso, actividad, fuentes,
    titulo, nota, pasos, vista, vistaTexto, recuperar, cancelar, anuncio,
    enviar() {
      formulario.listeners.submit.forEach(manejador => manejador({ preventDefault() {}, target: formulario }));
    }
  };
}

function respuestaJson(env, indice, status, datos) {
  env.peticiones[indice].resolve({ ok: status >= 200 && status < 300, status,
    text: () => Promise.resolve(JSON.stringify(datos)) });
}

function ejecucion(estado = "RUNNING") {
  return { executionId: "exec-1", conversationId: "conv-A", envioId: "envio-1", estado, repetido: false };
}

function estadoEjecucion(estado, extra = {}) {
  if (estado === "RUNNING") return { executionId: "exec-1", estado, ...extra };
  return { executionId: "exec-1", conversationId: "conv-A", estado, ...extra };
}

const respuestaVerificada = "Tienes 30 días naturales desde la entrega.\n\nFuentes: POL-DEVO-001, sección 2";
const fecha = "2026-12-11T20:00:00Z";
const politica = {
  posicion: 1, id: "POL-DEVO-001#2", claveDom: "POL-DEVO-001-2", etiquetaCita: "POL-DEVO-001, sección 2",
  titulo: "Política POL-DEVO-001", subtituloSeccion: "Sección 2", fragmento: "Dispones de un plazo de 30 días.",
  condiciones: null, tipoLegible: "Política oficial (nivel 1)", categoria: "returns", version: "1",
  mercado: "global", idioma: "es", ultimaVerificacion: "10 dic 2026 (2026-12-10)",
  vigenciaTexto: "Vigente desde 2026-01-01", resumenPuntaje: "Puntaje combinado RRF: 0.9200",
  detalleOrigenHibrido: "Texto: posición 1 · Semántica: posición 1"
};
const faq = { ...politica, id: "FAQ-DEVO-009", claveDom: "FAQ-DEVO-009", etiquetaCita: "FAQ-DEVO-009",
  titulo: "¿Hay plazo?", subtituloSeccion: null, condiciones: "Con comprobante.", tipoLegible: "Pregunta frecuente" };

function turnoEjecutado(consulta = "consulta") {
  return { consulta, estado: "CON_FUENTES", instanteIso: "2026-12-11T20:00:00.456Z",
    modalidadEtiqueta: "Híbrida", textoParaCopiar: respuestaVerificada, mensaje: null,
    citas: [politica], fuentesConsultadas: [politica], politicasRecuperadas: [politica], faqsRecuperadas: [] };
}

function turnoFallido() {
  return { consulta: "consulta", estado: "FALLO_MODELO", instanteIso: fecha,
    avisoFalloModelo: "No pudimos generar la respuesta del copiloto en este momento.",
    textoParaCopiar: "", politicasRecuperadas: [], faqsRecuperadas: [] };
}

function canalSse() {
  const cola = [];
  let pendiente = null;
  const codificador = new TextEncoder();
  function entregar(parte) {
    if (pendiente) { pendiente.resolve(parte); pendiente = null; } else cola.push(parte);
  }
  return {
    respuesta: { ok: true, status: 200, body: { getReader() {
      return { read() {
        if (cola.length) return Promise.resolve(cola.shift());
        return new Promise((resolve, reject) => { pendiente = { resolve, reject }; });
      } };
    } } },
    emitir(texto) { entregar({ done: false, value: codificador.encode(texto) }); },
    terminar() { entregar({ done: true }); },
    fallar(error = new Error("canal")) {
      if (pendiente) { pendiente.reject(error); pendiente = null; } else entregar(Promise.reject(error));
    }
  };
}

function evento(tipo, id, extra = {}) {
  const datos = { eventId: String(id), executionId: "exec-1", conversationId: "conv-A",
    eventType: tipo, timestamp: "2026-12-13T16:42:05Z", ...extra };
  return `event: ${tipo}\nid: ${id}\ndata: ${JSON.stringify(datos)}\n\n`;
}

async function asentar() {
  await new Promise(resolve => setImmediate(resolve));
}

async function iniciarRepetido(env, estado, resultado) {
  env.enviar();
  respuestaJson(env, 0, 202, { ...ejecucion(estado), repetido: true });
  await asentar();
  assert.equal(env.peticiones[1].url, "/home/ejecuciones/exec-1?conversacionId=conv-A");
  assert.equal(env.peticiones[1].opciones.method ?? "GET", "GET");
  respuestaJson(env, 1, 200, estadoEjecucion(estado, resultado));
  await asentar();
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
  assert.equal(env.peticiones.some(p => p.url.includes("/eventos")), false);
}

async function entregarHome(env, opciones) {
  const peticion = env.peticiones.at(-1);
  assert.equal(peticion.url, "/home");
  env.contexto.siguienteHtml = documentoHome("conv-A", opciones);
  peticion.resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
}

async function iniciar(env) {
  env.enviar();
  respuestaJson(env, 0, 202, ejecucion());
  await asentar();
  const canal = canalSse();
  env.peticiones[1].resolve(canal.respuesta);
  await asentar();
  return canal;
}

function campoDeCopia(tarjeta, id, valor) {
  const acciones = tarjeta.appendChild(new Elemento("div"));
  acciones.className = "copilot-actions";
  const campo = acciones.appendChild(new Elemento("textarea", id));
  campo.className = "plain-copy";
  campo.value = valor;
  const boton = acciones.appendChild(new Elemento("button"));
  boton.dataset.copy = "respuesta";
  boton.setAttribute("data-copy-target", id);
  return campo;
}

function documentoHome(conversacion = "conv-A", opciones = {}) {
  const panel = new Elemento("section", "chat-panel");
  panel.dataset.conversacionId = conversacion;
  panel.dataset.clienteId = opciones.clienteId ?? "7";
  if (opciones.aviso) panel.appendChild(new Elemento("div", "conexion-error")).textContent = opciones.aviso;
  const historial = new Elemento("div", "chat-historial");
  historial.scrollHeight = 2200;
  historial.clientHeight = 200;
  const lista = historial.appendChild(new Elemento("ol", "thread-list"));
  for (let i = 1; i <= (opciones.turnos ?? 1); i++) {
    const operador = lista.appendChild(new Elemento("li"));
    operador.className = "thread-item-operator";
    operador.dataset.turnoNumero = String(i);
    const burbuja = operador.appendChild(new Elemento("article", ""));
    burbuja.className = "chat-burbuja";
    burbuja.appendChild(new Elemento("p")).textContent = opciones.consultas?.[i - 1] ?? opciones.consulta ?? "consulta";
    const instante = burbuja.appendChild(new Elemento("time"));
    instante.setAttribute("datetime", opciones.instantes?.[i - 1] ?? opciones.instanteIso ?? fecha);
    if (i <= (opciones.respuestas ?? opciones.turnos ?? 1)) {
      const copiloto = lista.appendChild(new Elemento("li"));
      copiloto.className = "thread-item-copilot";
      copiloto.dataset.turnoRespuesta = String(i);
      const resumen = opciones.resumenes?.[i - 1];
      if (resumen) campoDeCopia(copiloto, "resumen-escalamiento-" + i, resumen);
      const id = i === 1 ? "texto-copiable-respuesta" : "texto-copiable-respuesta-" + i;
      const copia = campoDeCopia(copiloto, id, opciones.copias?.[i - 1] ?? respuestaVerificada);
      copia.dataset.copiaRespuesta = "";
      copiloto.appendChild(new Elemento("a")).dataset.cite = politica.claveDom;
    } else if (opciones.mensaje) {
      const estado = lista.appendChild(new Elemento("li"));
      estado.className = "thread-item-status";
      estado.appendChild(new Elemento("p")).textContent = opciones.mensaje;
    }
    lista.appendChild(new Elemento("li")).className = "rastro";
  }
  const actividad = historial.appendChild(new Elemento("section", "actividad"));
  actividad.className = "actividad";
  actividad.hidden = true;
  actividad.appendChild(new Elemento("strong", "actividad-titulo"));
  const nota = actividad.appendChild(new Elemento("p", "actividad-nota"));
  nota.hidden = true;
  const pasos = actividad.appendChild(new Elemento("ol", "actividad-pasos"));
  pasos.hidden = true;
  const vista = actividad.appendChild(new Elemento("button", "actividad-vista"));
  vista.setAttribute("aria-expanded", "false");
  vista.appendChild(new Elemento("span", "actividad-vista-texto"));
  const recuperar = actividad.appendChild(new Elemento("button", "actividad-recuperar"));
  recuperar.hidden = true;
  actividad.appendChild(new Elemento("button", "actividad-cancelar"));
  historial.appendChild(new Elemento("p", "actividad-anuncio"));
  const texto = new Elemento("textarea", "customer-query");
  texto.value = opciones.borrador ?? "";
  const envio = new Elemento("input", "envio-id");
  envio.value = "envio-nuevo";
  return new Documento([panel, historial, texto, envio]);
}

test("muestra actividad real, evita doble envío, deduplica y actualiza por actividad", async () => {
  const env = entorno();
  env.enviar();
  env.enviar();
  assert.equal(env.peticiones.length, 1);
  assert.equal(env.peticiones[0].url, "/home/ejecuciones");
  assert.equal(env.peticiones[0].opciones.body.datos._csrf, "token");
  assert.equal(env.actividad.hidden, false);
  assert.equal(env.titulo.textContent, "El agente está trabajando…");
  assert.equal(env.texto.disabled, true);
  assert.equal(env.lista.querySelectorAll("[data-envio-pendiente]").length, 1);

  const canal = await iniciar(env);
  canal.emitir(evento("AGENT_STARTED", 1));
  canal.emitir(evento("AGENT_ACTIVITY", 2, { activityId: "act-1", activityType: "knowledge_search",
    status: "RUNNING", message: "Consultando políticas y preguntas frecuentes" }));
  canal.emitir(evento("AGENT_ACTIVITY", 2, { activityId: "act-1", activityType: "knowledge_search",
    status: "RUNNING", message: "Consultando políticas y preguntas frecuentes" }));
  canal.emitir(evento("AGENT_ACTIVITY", 3, { activityId: "act-1", activityType: "knowledge_search",
    status: "COMPLETED", message: "Políticas y preguntas frecuentes consultadas" }));
  canal.emitir(evento("AGENT_ACTIVITY", 4, { activityId: "act-2", activityType: "response_generation",
    status: "RUNNING", message: "Redactando la respuesta" }));
  await asentar();
  assert.equal(env.pasos.children.length, 2);
  assert.equal(env.pasos.children[0].dataset.estado, "COMPLETED");
  assert.equal(env.pasos.children[1].dataset.estado, "RUNNING");
  assert.equal(env.titulo.textContent, "Redactando la respuesta");
  assert.deepEqual(env.pasos.children.map(fila => fila.children[0].querySelector("svg").dataset.icono),
    ["circle-check", "loader-2"]);
  assert.match(env.anuncio.textContent, /En curso/);

  env.vista.focus();
  env.vista.click();
  assert.equal(env.vista.getAttribute("aria-expanded"), "true");
  assert.equal(env.pasos.hidden, false);
  assert.equal(env.vista.focused, true);
  assert.equal(env.vista.tagName, "BUTTON");
  canal.emitir(evento("AGENT_ACTIVITY", 5, { activityId: "act-1", activityType: "knowledge_search",
    status: "FAILED", message: "No se pudieron consultar las políticas" }));
  await asentar();
  assert.equal(env.nota.hidden, false);
  assert.match(env.nota.textContent, /puede continuar/);
  assert.equal(env.pasos.children[0].children[0].querySelector("svg").dataset.icono, "alert-circle");
  assert.equal(env.historial.querySelectorAll("[data-turno-respuesta]").length, 0);
});

test("reconecta con Last-Event-ID, conserva el último estado y no repite POST", async () => {
  const env = entorno();
  const canal = await iniciar(env);
  canal.emitir(evento("AGENT_ACTIVITY", 7, { activityId: "act-1", activityType: "short_term_memory",
    status: "RUNNING", message: "Leyendo la conversación" }));
  await asentar();
  canal.fallar();
  await asentar();
  assert.equal(env.titulo.textContent, "Reconectando…");
  assert.equal(env.nota.hidden, false);
  assert.equal(env.cancelar.disabled, true);
  assert.match(env.peticiones[2].url, /^\/home\/ejecuciones\/exec-1\?conversacionId=conv-A$/);
  respuestaJson(env, 2, 202, estadoEjecucion("RUNNING"));
  await asentar();
  const segundo = canalSse();
  assert.equal(env.peticiones[3].opciones.headers["Last-Event-ID"], "7");
  env.peticiones[3].resolve(segundo.respuesta);
  segundo.emitir(evento("AGENT_ACTIVITY", 8, { activityId: "act-1", activityType: "short_term_memory",
    status: "COMPLETED", message: "Conversación leída" }));
  await asentar();
  assert.equal(env.titulo.textContent, "Conversación leída");
  assert.equal(env.cancelar.disabled, false);
  assert.equal(env.pasos.children.length, 1);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});

test("un 410 consulta la ejecución y recupera solo el resultado completo", async () => {
  const env = entorno();
  env.enviar();
  respuestaJson(env, 0, 202, ejecucion());
  await asentar();
  env.peticiones[1].resolve({ ok: false, status: 410 });
  await asentar();
  respuestaJson(env, 2, 200, estadoEjecucion("COMPLETADA", { turno: turnoEjecutado() }));
  await asentar();
  env.contexto.siguienteHtml = documentoHome();
  env.peticiones[3].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.notEqual(env.contexto.document.getElementById("chat-historial"), env.historial);
  assert.equal(env.contexto.document.getElementById("thread-list")
    .querySelectorAll("[data-turno-respuesta]").length, 1);
  assert.equal(env.texto.disabled, false);
  assert.ok(env.contexto.document.getElementById("fuente-" + politica.claveDom));
  assert.equal(env.contexto.document.getElementById("fuente-antigua"), null);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});

test("cancelación confirmada marca la pregunta y permite escribir de nuevo", async () => {
  const env = entorno();
  await iniciar(env);
  env.cancelar.click();
  assert.match(env.peticiones[2].url, /\/cancelacion\?conversacionId=conv-A$/);
  assert.equal(env.peticiones[2].opciones.credentials, "same-origin");
  assert.equal(env.peticiones[2].opciones.body.datos._csrf, "token");
  respuestaJson(env, 2, 202, { executionId: "exec-1", estado: "CANCELADA", marca: "pregunta_cancelada" });
  await asentar();
  const pregunta = env.lista.querySelector("[data-envio-pendiente]");
  assert.equal(pregunta, null);
  const estado = env.lista.querySelector(".thread-item-operator").nextElementSibling;
  assert.equal(estado.className, "thread-item thread-item-status");
  assert.equal(estado.querySelector(".alert-warning").getAttribute("role"), "status");
  assert.equal(estado.querySelector(".actividad-cancelada").textContent, "Pregunta cancelada");
  assert.equal(estado.querySelector("p").textContent, "Tu pregunta se conservó. Puedes escribir una nueva.");
  assert.equal(env.actividad.hidden, true);
  assert.equal(env.texto.disabled, false);
  assert.equal(env.texto.value, "");
  assert.equal(env.contexto.document.getElementById("envio-id").value, "uuid-1");
});

test("cancelación rechazada consulta el estado y no finge la cancelación", async () => {
  const env = entorno();
  await iniciar(env);
  env.cancelar.click();
  respuestaJson(env, 2, 409, { error: "cancelacion_no_confirmada", executionId: "exec-1", estado: "RUNNING" });
  await asentar();
  respuestaJson(env, 3, 202, estadoEjecucion("RUNNING"));
  await asentar();
  assert.equal(env.actividad.hidden, false);
  assert.equal(env.lista.querySelector(".actividad-cancelada"), null);
  assert.notEqual(env.lista.querySelector("[data-envio-pendiente]"), null);
  assert.equal(env.texto.disabled, true);
  assert.equal(env.cancelar.disabled, false);
  assert.match(env.nota.textContent, /no se confirmó/);
  assert.equal(env.peticiones.length, 4);
  assert.equal(env.peticiones[1].opciones.signal.aborted, false);
});

test("un conflicto de otra pestaña conserva el borrador y no abre otro canal", async () => {
  const env = entorno();
  const original = env.historial;
  env.enviar();
  respuestaJson(env, 0, 409, { error: "turno_en_curso", mensaje: "Turno iniciado en otra pestaña" });
  await asentar();
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.texto.value, "consulta");
  assert.equal(env.texto.disabled, false);
  assert.equal(env.contexto.document.getElementById("conexion-error")
    .querySelector("p").textContent, "Turno iniciado en otra pestaña");
  assert.equal(env.peticiones.length, 1);
});

test("rechaza un resultado reciente que no pertenece al turno y eventos de otro contexto", async () => {
  const env = entorno();
  const original = env.historial;
  const canal = await iniciar(env);
  canal.emitir(evento("AGENT_ACTIVITY", 1, { executionId: "exec-otro", activityId: "act-x",
    activityType: "knowledge_search", status: "RUNNING", message: "Actividad ajena" }));
  await asentar();
  assert.equal(env.pasos.children.length, 0);
  canal.emitir(evento("AGENT_COMPLETED", 2));
  await asentar();
  respuestaJson(env, 2, 200, estadoEjecucion("COMPLETADA", { turno: turnoEjecutado() }));
  await asentar();
  env.contexto.siguienteHtml = documentoHome("conv-A", { consulta: "Pregunta B" });
  env.peticiones[3].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(env.peticiones[3].url, "/home");
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.historial.querySelectorAll("[data-turno-respuesta]").length, 0);
  assert.equal(env.recuperar.hidden, false);
  assert.equal(env.texto.value, "consulta");
  assert.equal(env.texto.disabled, false);
  assert.equal(env.boton.disabled, true);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});


test("un cambio de cliente descarta el canal obsoleto sin sustituir el chat actual", async () => {
  const env = entorno();
  const original = env.historial;
  const canal = await iniciar(env);
  env.panel.dataset.clienteId = "8";
  canal.emitir(evento("AGENT_ACTIVITY", 9, { activityId: "act-1", activityType: "long_term_memory",
    status: "RUNNING", message: "Buscando memorias del cliente" }));
  await asentar();
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.panel.dataset.clienteId, "8");
  assert.equal(env.pasos.children.length, 0);
  assert.equal(env.actividad.hidden, true);
  assert.equal(env.texto.disabled, false);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
  assert.equal(env.peticiones.length, 2);
});


test("los controles delegados funcionan en el DOM reemplazado durante un segundo turno", async () => {
  const env = entorno();
  await iniciarRepetido(env, "COMPLETADA", { turno: turnoEjecutado() });
  await entregarHome(env);
  assert.notEqual(env.contexto.document.getElementById("chat-historial"), env.historial);

  env.texto.value = "segunda consulta";
  env.enviar();
  respuestaJson(env, 3, 202, { executionId: "exec-2", conversationId: "conv-A",
    envioId: "envio-nuevo", estado: "RUNNING", repetido: false });
  await asentar();
  const canal = canalSse();
  env.peticiones[4].resolve(canal.respuesta);
  await asentar();
  const nuevaVista = env.contexto.document.getElementById("actividad-vista");
  nuevaVista.focus();
  nuevaVista.click();
  assert.equal(nuevaVista.getAttribute("aria-expanded"), "true");
  assert.equal(nuevaVista.focused, true);
  const nuevoCancelar = env.contexto.document.getElementById("actividad-cancelar");
  nuevoCancelar.click();
  assert.equal(env.peticiones.length, 6);
  assert.match(env.peticiones[5].url, /exec-2\/cancelacion/);
  respuestaJson(env, 5, 202, { executionId: "exec-2",
    estado: "CANCELADA", marca: "pregunta_cancelada" });
  await asentar();
  assert.equal(env.contexto.document.getElementById("thread-list")
    .querySelector(".actividad-cancelada").textContent, "Pregunta cancelada");
  assert.equal(env.peticiones.filter(p => /\/cancelacion/.test(p.url)).length, 1);
});

test("un fallo de estado tras el terminal permite recuperar la misma ejecución", async () => {
  const env = entorno();
  const canal = await iniciar(env);
  canal.emitir(evento("AGENT_COMPLETED", 1));
  await asentar();
  for (let i = 2; i <= 5; i++) {
    env.peticiones[i].reject(new Error("sin conexión"));
    await asentar();
  }
  assert.equal(env.recuperar.hidden, false);
  assert.equal(env.texto.disabled, false);
  assert.equal(env.boton.disabled, true);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
  env.recuperar.click();
  await asentar();
  assert.equal(env.peticiones[6].url, "/home/ejecuciones/exec-1?conversacionId=conv-A");
  respuestaJson(env, 6, 200, estadoEjecucion("COMPLETADA", { turno: turnoEjecutado() }));
  await asentar();
  env.contexto.siguienteHtml = documentoHome();
  env.peticiones[7].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.notEqual(env.contexto.document.getElementById("chat-historial"), env.historial);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});

test("un RUNNING antiguo no oculta el terminal recibido durante una cancelación", async () => {
  const env = entorno();
  const canal = await iniciar(env);
  env.cancelar.click();
  respuestaJson(env, 2, 409, { error: "pendiente", executionId: "exec-1", estado: "RUNNING" });
  await asentar();
  canal.emitir(evento("AGENT_COMPLETED", 1));
  await asentar();
  respuestaJson(env, 3, 202, estadoEjecucion("RUNNING"));
  await asentar();
  assert.equal(env.peticiones[4].url, "/home/ejecuciones/exec-1?conversacionId=conv-A");
  respuestaJson(env, 4, 200, estadoEjecucion("COMPLETADA", { turno: turnoEjecutado() }));
  await asentar();
  env.contexto.siguienteHtml = documentoHome();
  env.peticiones[5].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.notEqual(env.contexto.document.getElementById("chat-historial"), env.historial);
  assert.equal(env.peticiones.filter(p => p.url === "/home/ejecuciones").length, 1);
});

test("contexto_desactualizado en el canal no entra en ciclo de reconexión", async () => {
  const env = entorno();
  const original = env.historial;
  env.enviar();
  respuestaJson(env, 0, 202, ejecucion());
  await asentar();
  env.peticiones[1].resolve({ ok: false, status: 409,
    text: () => Promise.resolve(JSON.stringify({ error: "contexto_desactualizado" })) });
  await asentar();
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.actividad.hidden, true);
  assert.equal(env.texto.disabled, false);
  assert.equal(env.peticiones.length, 2);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});


test("tras SSE se sincronizan los botones del turno y la memoria autorizada sin cambiar la pestaña", async () => {
  const env = entorno();
  const doc = env.contexto.document;
  const anterior = doc.getElementById("context-panel").appendChild(new Elemento("div", "panel-memoria"));
  anterior.hidden = false;
  let confirmada;
  env.contexto.window.WellmartEvidencia = { sincronizar(respuesta) { confirmada = respuesta; } };
  const canal = await iniciar(env);
  canal.emitir(evento("RESPONSE_COMPLETED", 1));
  canal.emitir(evento("AGENT_COMPLETED", 2));
  await asentar();
  respuestaJson(env, 2, 200, estadoEjecucion("COMPLETADA", { turno: turnoEjecutado() }));
  await asentar();
  const html = documentoHome();
  const turno = html.getElementById("thread-list").querySelector(".thread-item-copilot");
  const producto = turno.appendChild(new Elemento("button"));
  producto.dataset = { producto: "true", cite: "producto:WM-CC-2402", citaTextual: "349.00 MXN" };
  const memoria = turno.appendChild(new Elemento("button"));
  memoria.dataset.memoriaCliente = "true";
  const panel = new Elemento("div", "panel-memoria");
  panel.hidden = true;
  panel.textContent = "Prefiere devolver en tienda.";
  html.raices.push(panel);
  env.contexto.siguienteHtml = html;
  env.peticiones[3].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(confirmada.querySelector("[data-producto]"), producto);
  assert.equal(confirmada.querySelector("[data-memoria-cliente]"), memoria);
  assert.equal(doc.getElementById("panel-memoria"), panel);
  assert.equal(panel.hidden, false);
});

test("A y B juntas conservan turnos separados y muestran solo las fuentes de A", async () => {
  const env = entorno();
  let evidencia;
  env.contexto.window.WellmartEvidencia = {
    sincronizar(respuesta) {
      evidencia = { respuesta, ficha: env.contexto.document.getElementById("fuente-" + politica.claveDom) };
    }
  };
  await iniciarRepetido(env, "COMPLETADA", { turno: turnoEjecutado() });
  await entregarHome(env, { turnos: 2, respuestas: 2,
    consultas: ["consulta", "Pregunta B"] });
  const operadores = env.contexto.document.getElementById("thread-list")
    .querySelectorAll(".thread-item-operator");
  assert.equal(operadores.length, 2);
  assert.equal(operadores[0].querySelector("p").textContent, "consulta");
  assert.equal(operadores[1].querySelector("p").textContent, "Pregunta B");
  assert.equal(evidencia.respuesta, operadores[0].nextElementSibling);
  assert.equal(evidencia.ficha.closest("#panel-lateral").id, "panel-lateral");
  assert.ok(env.contexto.document.getElementById("fuente-" + politica.claveDom));
  assert.equal(env.contexto.document.getElementById("fuente-antigua"), null);
  assert.equal(env.contexto.document.getElementById("thread-list").querySelectorAll(".rastro").length, 2);
});

test("un turno fallido con home vacío conserva la pregunta editable y las fuentes", async () => {
  const env = entorno();
  const original = env.historial;
  await iniciarRepetido(env, "FALLIDA", { turno: turnoFallido() });
  await entregarHome(env, { turnos: 0, respuestas: 0 });
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.texto.value, "consulta");
  assert.equal(env.texto.disabled, false);
  assert.equal(env.contexto.document.getElementById("retrieved-sources"), env.fuentes);
  assert.ok(env.contexto.document.getElementById("chat-error-red"));
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});

test("un duplicado EN_CURSO sigue el mismo canal y conserva un solo envío", async () => {
  const env = entorno();
  env.enviar();
  respuestaJson(env, 0, 202, { ...ejecucion("EN_CURSO"), repetido: true });
  await asentar();
  assert.equal(env.peticiones[1].url, "/home/ejecuciones/exec-1/eventos?conversacionId=conv-A");
  const canal = canalSse();
  env.peticiones[1].resolve(canal.respuesta);
  canal.emitir(evento("AGENT_COMPLETED", 13));
  await asentar();
  respuestaJson(env, 2, 200, estadoEjecucion("COMPLETADA", { turno: turnoEjecutado() }));
  await asentar();
  await entregarHome(env);
  assert.equal(env.contexto.document.querySelectorAll("[data-turno-respuesta]").length, 1);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});

test("el 409 vacío de SSE descarta el canal sin reintentar ni reemplazar el historial", async () => {
  const env = entorno();
  env.enviar();
  respuestaJson(env, 0, 202, ejecucion());
  await asentar();
  env.peticiones[1].resolve({ ok: false, status: 409, text: async () => "" });
  await asentar();
  assert.equal(env.peticiones.length, 2);
  assert.equal(env.actividad.hidden, true);
  assert.equal(env.texto.disabled, false);
  assert.equal(env.texto.value, "consulta");
  assert.equal(env.contexto.document.getElementById("chat-historial"), env.historial);
});

test("RUNNING rechaza identificadores ajenos y el estado terminal exige conversación", async () => {
  for (const datos of [
    estadoEjecucion("RUNNING", { executionId: "otra" }),
    estadoEjecucion("RUNNING", { conversationId: "conv-B" }),
    estadoEjecucion("RUNNING", { envioId: "otro" }),
    estadoEjecucion("COMPLETADA", { conversationId: undefined, turno: turnoEjecutado() }),
    estadoEjecucion("COMPLETADA", { conversationId: "conv-B", turno: turnoEjecutado() }),
    estadoEjecucion("CANCELADA", { conversationId: undefined, marca: "pregunta_cancelada" })
  ]) {
    const env = entorno();
    const canal = await iniciar(env);
    canal.terminar();
    await asentar();
    respuestaJson(env, 2, datos.estado === "RUNNING" ? 202 : 200, datos);
    await asentar();
    assert.equal(env.peticiones.length, 3);
    assert.equal(env.actividad.hidden, true);
    assert.equal(env.texto.disabled, false);
    assert.equal(env.texto.value, "consulta");
    assert.equal(env.lista.querySelector(".actividad-cancelada"), null);
  }
});

test("el resultado de A recrea las dos listas, citas y rastro aunque GET /home omita las fuentes", async () => {
  const env = entorno();
  env.fuentes.remove();
  env.texto.value = "Pregunta A";
  env.historial.scrollTop = 321;
  const turno = { ...turnoEjecutado("Pregunta A"), faqsRecuperadas: [faq] };
  await iniciarRepetido(env, "COMPLETADA", { turno });
  await entregarHome(env, { consulta: "Pregunta A" });
  const doc = env.contexto.document;
  const fuentes = doc.getElementById("retrieved-sources");
  assert.equal(fuentes.querySelectorAll(".result-card").length, 2);
  assert.equal(fuentes.querySelectorAll(".fuentes-citada").length, 1);
  assert.equal(fuentes.querySelectorAll(".fuentes-lista").length, 2);
  for (const fuente of [politica, faq]) {
    const tarjeta = doc.getElementById("fuente-" + fuente.claveDom);
    assert.equal(tarjeta.parentNode.dataset.citada, String(fuente.id === politica.id));
    assert.equal(tarjeta.dataset.puntaje, fuente.resumenPuntaje);
    assert.equal(tarjeta.dataset.origen, fuente.detalleOrigenHibrido);
    assert.equal(tarjeta.dataset.fragmento, fuente.fragmento);
    assert.equal(tarjeta.dataset.vigencia, fuente.vigenciaTexto);
    assert.equal(tarjeta.querySelector("a").dataset.cite, fuente.claveDom);
    assert.equal(tarjeta.querySelector("a").getAttribute("href"), "#" + tarjeta.id);
    assert.equal(tarjeta.querySelector("strong").textContent, fuente.resumenPuntaje);
  }
  assert.equal(doc.getElementById("fuente-" + faq.claveDom).dataset.condiciones, faq.condiciones);
  assert.equal(doc.getElementById("thread-list").querySelector("[data-cite]").dataset.cite, politica.claveDom);
  assert.ok(doc.getElementById("thread-list").querySelector(".rastro"));
  assert.equal(doc.getElementById("chat-historial").scrollTop, 321);
  assert.equal(env.aviso.hidden, false);
  assert.equal(env.texto.value, "");
});

test("INC-005 recupera el turno escalado y copia por separado el resumen y la respuesta", async () => {
  const env = entorno();
  const resumen = "Escalar a Seguridad por cargo desconocido.";
  const respuesta = "No puedo anular el cargo. Avisa a tu banco.";
  const turno = { ...turnoEjecutado(), textoParaCopiar: respuesta };
  const doc = env.contexto.document;
  const copias = [];
  const eventos = {};
  doc.addEventListener = (tipo, fn) => { (eventos[tipo] ||= []).push(fn); };
  env.contexto.navigator = { clipboard: { async writeText(texto) { copias.push(texto); } } };
  vm.runInContext(fs.readFileSync("src/main/resources/static/js/interfaz.js", "utf8"), env.contexto);
  eventos.DOMContentLoaded.forEach(fn => fn());

  const canal = await iniciar(env);
  canal.emitir(evento("AGENT_COMPLETED", 1));
  await asentar();
  respuestaJson(env, 2, 200, estadoEjecucion("COMPLETADA", { turno }));
  await asentar();
  await entregarHome(env, { turnos: 2, consultas: ["Anterior", turno.consulta],
    resumenes: [null, resumen], copias: ["Respuesta previa", respuesta] });

  assert.equal(env.recuperar.hidden, true);
  const tarjetas = doc.querySelectorAll("[data-turno-respuesta]");
  assert.equal(tarjetas.length, 2);
  for (const boton of tarjetas[1].querySelectorAll("[data-copy]")) {
    eventos.click.forEach(fn => fn({ target: boton }));
  }
  assert.deepEqual(copias, [resumen, respuesta]);
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});

test("INC-005 rechaza una respuesta distinta aunque coincida el resumen y permite recuperar sin reenviar", async () => {
  const env = entorno();
  const turno = turnoEjecutado();
  await iniciarRepetido(env, "COMPLETADA", { turno });
  await entregarHome(env, { resumenes: [turno.textoParaCopiar], copias: ["Respuesta incorrecta"] });
  assert.equal(env.recuperar.hidden, false);
  assert.equal(env.contexto.document.getElementById("chat-historial"), env.historial);
  assert.equal(env.texto.value, turno.consulta);
  env.recuperar.click();
  await asentar();
  assert.equal(env.peticiones[3].url, "/home/ejecuciones/exec-1?conversacionId=conv-A");
  respuestaJson(env, 3, 200, estadoEjecucion("COMPLETADA", { turno }));
  await asentar();
  await entregarHome(env, { resumenes: ["Resumen del caso"] });
  assert.equal(env.contexto.document.querySelectorAll("[data-turno-respuesta]").length, 1);
  assert.equal(env.texto.value, "");
  assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
});

test("INC-005 rechaza una tarjeta sin marca de respuesta o con dos marcas", async () => {
  for (const duplicada of [false, true]) {
    const env = entorno();
    await iniciarRepetido(env, "COMPLETADA", { turno: turnoEjecutado() });
    const html = documentoHome("conv-A", { resumenes: [respuestaVerificada] });
    const [resumen, respuesta] = html.querySelectorAll(".plain-copy");
    if (duplicada) resumen.dataset.copiaRespuesta = "";
    else delete respuesta.dataset.copiaRespuesta;
    env.contexto.siguienteHtml = html;
    env.peticiones.at(-1).resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
    await asentar();
    assert.equal(env.recuperar.hidden, false);
    assert.equal(env.contexto.document.getElementById("chat-historial"), env.historial);
  }
});

test("preguntas repetidas solo se recuperan con una respuesta o instante inequívocos", async () => {
  for (const [opciones, aceptado] of [
    [{ turnos: 2, copias: ["Otra respuesta", respuestaVerificada] }, true],
    [{ turnos: 2, instantes: ["2026-12-11T20:00:00.457Z", "2026-12-11T20:00:00.456Z"] }, true],
    [{ turnos: 2 }, false],
    [{ copias: ["Respuesta ajena"] }, false],
    [{ instanteIso: "2026-12-11T20:00:00.457Z" }, false],
    [{ instanteIso: "2026-12-11T20:00:01Z" }, false],
    [{ respuestas: 0 }, false]
  ]) {
    const env = entorno();
    await iniciarRepetido(env, "COMPLETADA", { turno: turnoEjecutado() });
    await entregarHome(env, opciones);
    assert.equal(env.contexto.document.getElementById("chat-historial") !== env.historial, aceptado);
    assert.equal(env.recuperar.hidden, aceptado);
    assert.equal(env.texto.value, aceptado ? "" : "consulta");
  }
});

test("un fallo persistido mantiene la consulta editable y quita fuentes antiguas", async () => {
  const env = entorno();
  const turno = turnoFallido();
  await iniciarRepetido(env, "FALLIDA", { turno });
  await entregarHome(env, { respuestas: 0, mensaje: turno.avisoFalloModelo });
  assert.notEqual(env.contexto.document.getElementById("chat-historial"), env.historial);
  assert.equal(env.texto.value, "consulta");
  assert.equal(env.texto.disabled, false);
  assert.equal(env.boton.disabled, false);
  assert.equal(env.contexto.document.getElementById("envio-id").value, "envio-nuevo");
  assert.equal(env.contexto.document.getElementById("retrieved-sources"), null);
});

const cancelacion = { marca: "pregunta_cancelada", consulta: "consulta", mensaje: "Pregunta cancelada" };
test("un duplicado cancelado pide la marca real antes de cerrar el turno", async () => {
  const env = entorno();
  await iniciarRepetido(env, "CANCELADA", cancelacion);
  assert.equal(env.peticiones.length, 2);
  assert.equal(env.lista.querySelector(".actividad-cancelada").textContent, "Pregunta cancelada");
  assert.equal(env.contexto.document.getElementById("retrieved-sources"), null);
  assert.equal(env.texto.value, "");
  assert.equal(env.texto.disabled, false);
});

test("la recuperación manual respeta el borrador editado al completar, fallar o cancelar", async () => {
  for (const estado of ["COMPLETADA", "FALLIDA", "CANCELADA"]) {
    const env = entorno();
    const canal = await iniciar(env);
    canal.terminar();
    await asentar();
    env.peticiones[2].resolve({ ok: false, status: 410 });
    await asentar();
    assert.equal(env.recuperar.hidden, false);
    assert.equal(env.texto.disabled, false);
    env.texto.value = "borrador nuevo";
    env.recuperar.click();
    const turno = estado === "FALLIDA" ? turnoFallido() : turnoEjecutado();
    respuestaJson(env, 3, 200, estadoEjecucion(estado, estado === "CANCELADA" ? cancelacion : { turno }));
    await asentar();
    if (estado === "COMPLETADA") await entregarHome(env);
    if (estado === "FALLIDA") await entregarHome(env, { respuestas: 0, mensaje: turno.avisoFalloModelo });
    assert.equal(env.texto.value, "borrador nuevo");
    assert.equal(env.texto.disabled, false);
    assert.equal(env.boton.disabled, false);
    assert.equal(env.peticiones.filter(p => p.opciones.method === "POST").length, 1);
  }
});

test("SIN_INFORMACION genuina conserva el aviso del servidor sin marcar una cancelación", async () => {
  const env = entorno();
  const turno = { ...turnoEjecutado(), estado: "SIN_INFORMACION", textoParaCopiar: "",
    mensaje: "No tengo información suficiente para confirmar esta condición." };
  await iniciarRepetido(env, "COMPLETADA", { turno });
  await entregarHome(env, { respuestas: 0, mensaje: turno.mensaje });
  const lista = env.contexto.document.getElementById("thread-list");
  assert.equal(lista.querySelector(".thread-item-status").querySelector("p").textContent, turno.mensaje);
  assert.equal(lista.querySelector(".actividad-cancelada"), null);
  assert.equal(env.texto.disabled, false);
  assert.equal(env.boton.disabled, false);
});

test("INC-006 ofrece texto tras AGENT_FAILED y reenvía una sola vez la consulta original", async () => {
  for (const editado of [false, true]) {
    const env = entorno();
    env.contexto.FormData.prototype.set = function (nombre, valor) { this.datos[nombre] = valor; };
    const doc = env.contexto.document;
    const canal = await iniciar(env);
    canal.emitir(evento("AGENT_FAILED", 1));
    await asentar();
    respuestaJson(env, 2, 200, estadoEjecucion("FALLIDA", {
      motivo: "VECTORES_NO_DISPONIBLES", mensaje: "No pude usar la búsqueda de vectores."
    }));
    await asentar();
    assert.equal(env.peticiones.length, 3);
    assert.equal(doc.getElementById("chat-error-red"), null);
    const alerta = doc.getElementById("thread-vector-alert");
    assert.equal(alerta.getAttribute("role"), "status");
    assert.equal(env.texto.value, "consulta");
    assert.equal(env.texto.disabled, false);
    assert.equal(env.boton.disabled, false);
    assert.equal(env.actividad.hidden, true);
    assert.ok(doc.getElementById("fuente-antigua"));
    if (editado) env.texto.value = "borrador nuevo";
    const buscar = alerta.querySelector("button");
    assert.equal(buscar.textContent, "Buscar en texto");
    buscar.click();
    buscar.click();
    assert.equal(env.peticiones.length, 4);
    assert.equal(doc.getElementById("thread-vector-alert"), null);
    const datos = env.peticiones[3].opciones.body.datos;
    assert.notEqual(datos.envioId, "envio-1");
    assert.equal(datos.consulta, "consulta");
    assert.equal(datos.modo, "texto");
    assert.equal(datos.conversacionId, "conv-A");
    assert.equal(env.panel.dataset.clienteId, "7");
    assert.equal(env.panel.querySelector('[name="modo"]').value, "hibrida");
    respuestaJson(env, 3, 202, { ...ejecucion("COMPLETADA"), envioId: datos.envioId, executionId: "exec-2" });
    await asentar();
    const turno = { ...turnoEjecutado(), modalidadEtiqueta: "Texto completo" };
    respuestaJson(env, 4, 200, estadoEjecucion("COMPLETADA", { turno, executionId: "exec-2" }));
    await asentar();
    await entregarHome(env);
    assert.equal(doc.querySelectorAll("[data-turno-respuesta]").length, 1);
    assert.equal(env.texto.value, editado ? "borrador nuevo" : "");
    assert.equal(env.texto.disabled, false);
    assert.equal(env.boton.disabled, false);
  }
});

test("INC-006 descarta una opción anterior al cambiar de contexto o reintentar en híbrida", async () => {
  for (const campo of ["clienteId", "conversacionId", null]) {
    const env = entorno();
    await iniciarRepetido(env, "FALLIDA", { motivo: "VECTORES_NO_DISPONIBLES" });
    const buscar = env.contexto.document.getElementById("thread-vector-alert").querySelector("button");
    if (campo) env.panel.dataset[campo] = "otro";
    else {
      env.enviar();
      const datos = env.peticiones[2].opciones.body.datos;
      assert.equal(datos.modo, "hibrida");
      assert.notEqual(datos.envioId, "envio-1");
    }
    buscar.click();
    assert.equal(env.peticiones.length, campo ? 2 : 3);
  }
});

test("INC-006 la red, una ejecución fallida genérica y el fallo de modelo no ofrecen texto", async () => {
  for (const tipo of ["red", "generico", "modelo"]) {
    const env = entorno();
    if (tipo === "red") {
      env.enviar();
      env.peticiones[0].reject(new Error("red"));
      await asentar();
    } else if (tipo === "modelo") {
      const turno = turnoFallido();
      await iniciarRepetido(env, "FALLIDA", { turno });
      await entregarHome(env, { respuestas: 0, mensaje: turno.avisoFalloModelo });
    } else {
      await iniciarRepetido(env, "FALLIDA", {});
    }
    assert.equal(env.contexto.document.getElementById("thread-vector-alert"), null);
    assert.equal(env.texto.value, "consulta");
    assert.equal(env.boton.disabled, false);
  }
});

for (const idioma of ["es", "en"]) {
  test("actividad y anuncio accesible en " + idioma, async () => {
    const env = entorno(idioma);
    const canal = await iniciar(env);
    canal.emitir(evento("AGENT_ACTIVITY", 1, { activityId: "paso", activityType: "knowledge_search",
      status: "RUNNING", message: "Consultando políticas y preguntas frecuentes" }));
    await asentar();
    const paso = idioma === "en" ? "Searching policies and FAQs" : "Consultando políticas y preguntas frecuentes";
    assert.equal(env.titulo.textContent, paso);
    assert.equal(env.anuncio.textContent, paso + (idioma === "en" ? ". In progress." : ". En curso."));
  });
}
