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
  }
  appendChild(hijo) { hijo.parentNode = this; this.children.push(hijo); return hijo; }
  append(...hijos) { hijos.forEach(h => this.appendChild(h)); }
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
  getAttribute(nombre) { return this.attributes[nombre] || null; }
  addEventListener(tipo, manejador) { (this.listeners[tipo] ||= []).push(manejador); }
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
}

function entorno() {
  const panel = new Elemento("section", "chat-panel");
  panel.dataset.conversacionId = "conv-A";
  panel.dataset.clienteId = "7";
  const cabecera = panel.appendChild(new Elemento("div", "cabecera-chat"));
  const estado = cabecera.appendChild(new Elemento("p", "thread-status"));
  estado.textContent = "Listo para consultar";
  const historial = panel.appendChild(new Elemento("div", "chat-historial"));
  historial.scrollHeight = 2000;
  historial.clientHeight = 200;
  historial.scrollTop = 300;
  const lista = historial.appendChild(new Elemento("ol", "thread-list"));
  const vacio = historial.appendChild(new Elemento("div", "thread-empty"));
  vacio.hidden = true;
  const aviso = panel.appendChild(new Elemento("div", "chat-nuevo"));
  aviso.hidden = true;
  aviso.appendChild(new Elemento("button", "ir-respuesta"));
  const formulario = new Elemento("form", "query-form");
  formulario.action = "/home";
  const texto = formulario.appendChild(new Elemento("textarea", "customer-query"));
  texto.value = "borrador";
  const envio = formulario.appendChild(new Elemento("input", "envio-id"));
  envio.value = "envio-1";
  const modo = formulario.appendChild(new Elemento("input"));
  modo.setAttribute("name", "modo");
  modo.value = "hibrida";
  const boton = formulario.appendChild(new Elemento("button", "send-submit"));
  panel.appendChild(formulario);
  const document = new Documento([panel]);
  const pendientes = [];
  let uuid = 0;
  const contexto = {
    document,
    window: { addEventListener() {}, WellmartChatUI: { actualizar() {} },
      crypto: { randomUUID() { return `uuid-${++uuid}`; } } },
    AbortController,
    FormData: class {
      constructor() {
        this.datos = { conversacionId: "conv-A", envioId: envio.value, modo: modo.value, consulta: texto.value, _csrf: "token" };
      }
    },
    DOMParser: class { parseFromString() { return contexto.respuesta; } },
    fetch: (url, opciones) => new Promise((resolve, reject) => pendientes.push({ resolve, reject, opciones })),
    console
  };
  vm.createContext(contexto);
  vm.runInContext(fs.readFileSync("src/main/resources/static/js/chat.js", "utf8"), contexto);
  return {
    contexto, pendientes, panel, historial, lista, texto, modo, boton, estado, aviso,
    enviar() {
      formulario.listeners.submit.forEach(manejador => manejador({ preventDefault() {}, target: formulario }));
    }
  };
}

function agregarTurno(lista, numero, conRespuesta = true) {
  const operador = lista.appendChild(new Elemento("li"));
  operador.className = "thread-item-operator";
  operador.dataset.turnoNumero = String(numero);
  if (conRespuesta) {
    const copiloto = lista.appendChild(new Elemento("li"));
    copiloto.className = "thread-item-copilot";
    copiloto.dataset.turnoRespuesta = String(numero);
  }
}

function respuesta(conversacion, borrador, aviso, opciones = {}) {
  const panel = new Elemento("section", "chat-panel");
  panel.dataset.conversacionId = conversacion;
  panel.dataset.clienteId = opciones.clienteId ?? "7";
  if (aviso) {
    const alerta = panel.appendChild(new Elemento("div", "conexion-error"));
    alerta.textContent = aviso;
  }
  const historial = new Elemento("div", "chat-historial");
  if (opciones.errorServicio) { historial.appendChild(new Elemento("div", "thread-system-error")); }
  if (opciones.errorVectores) {
    const alerta = historial.appendChild(new Elemento("div", "thread-vector-alert"));
    const consulta = alerta.appendChild(new Elemento("input"));
    consulta.setAttribute("name", "consulta");
    consulta.value = borrador;
    alerta.appendChild(new Elemento("button")).textContent = "Buscar en texto";
  }
  if (opciones.errorConcurrencia) { historial.appendChild(new Elemento("div", "thread-concurrency-alert")); }
  historial.scrollHeight = 2200;
  historial.clientHeight = 200;
  const lista = historial.appendChild(new Elemento("ol", "thread-list"));
  const turnos = opciones.sinTurnos ? 0 : (opciones.turnos ?? 1);
  const sinRespuesta = opciones.errorServicio || opciones.errorVectores
    || opciones.errorConcurrencia || opciones.falloModelo;
  const respuestas = opciones.sinTurnos ? 0 : (opciones.respuestas ?? (sinRespuesta ? 0 : 1));
  for (let i = 1; i <= turnos; i++) { agregarTurno(lista, i, i <= respuestas); }
  if (opciones.falloModelo) {
    const fallo = lista.appendChild(new Elemento("li"));
    fallo.appendChild(new Elemento("div")).className = "alert-error";
  }
  const texto = new Elemento("textarea", "customer-query");
  texto.value = borrador;
  const envio = new Elemento("input", "envio-id");
  envio.value = "envio-nuevo";
  return new Documento([panel, historial, texto, envio]);
}

async function asentar() {
  await new Promise(resolve => setImmediate(resolve));
  await new Promise(resolve => setImmediate(resolve));
}

function pendientesVisibles(env) {
  return env.contexto.document.getElementById("thread-list")
    .querySelectorAll("[data-envio-pendiente], [data-espera-turno]").length;
}

test("red, doble envío y reintento limpian estados sin duplicar y conservan el scroll", async () => {
  const env = entorno();
  env.enviar();
  env.enviar();
  assert.equal(env.pendientes.length, 1);
  assert.equal(env.pendientes[0].opciones.body.datos.conversacionId, "conv-A");
  assert.equal(pendientesVisibles(env), 2);
  assert.equal(env.historial.scrollTop, 300);
  assert.equal(env.aviso.hidden, true);
  assert.equal(env.estado.textContent, "El agente está respondiendo…");

  env.pendientes[0].reject(new Error("red"));
  await asentar();
  assert.equal(pendientesVisibles(env), 0);
  assert.equal(env.texto.value, "borrador");
  assert.equal(env.texto.disabled, false);
  assert.equal(env.boton.disabled, false);
  assert.notEqual(env.estado.textContent, "El agente está respondiendo…");
  assert.equal(env.aviso.hidden, true);
  assert.ok(env.contexto.document.getElementById("chat-error-red"));

  env.enviar();
  assert.equal(env.pendientes.length, 2);
  assert.equal(env.pendientes[0].opciones.body.datos.envioId, "envio-1");
  assert.equal(env.pendientes[1].opciones.body.datos.envioId, "envio-1");
  assert.equal(pendientesVisibles(env), 2);
  env.contexto.respuesta = respuesta("conv-A", "");
  env.pendientes[1].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(pendientesVisibles(env), 0);
  assert.equal(env.texto.value, "");
  assert.equal(env.aviso.hidden, false);
  assert.equal(env.contexto.respuesta.getElementById("chat-historial"), null);
  assert.equal(env.contexto.document.getElementById("envio-id").value, "envio-nuevo");
  assert.equal(env.contexto.document.getElementById("chat-error-red"), null);
});

test("409 retira lo provisional y conserva el borrador editable", async () => {
  const env = entorno();
  env.enviar();
  env.contexto.respuesta = respuesta("conv-A", "borrador", "La conversación cambió en otra pestaña");
  env.pendientes[0].resolve({ ok: false, status: 409, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(pendientesVisibles(env), 0);
  assert.equal(env.texto.value, "borrador");
  assert.equal(env.texto.disabled, false);
  assert.equal(env.boton.disabled, false);
  assert.equal(env.aviso.hidden, true);
  assert.equal(env.contexto.document.getElementById("envio-id").value, "envio-1");
  assert.equal(env.contexto.document.getElementById("conexion-error").textContent,
    "La conversación cambió en otra pestaña");
  assert.equal(env.contexto.document.getElementById("chat-error-red"), null);
});

test("una respuesta de otra conversación no sustituye el historial ni el contexto", async () => {
  const env = entorno();
  const original = env.historial;
  env.enviar();
  env.contexto.respuesta = respuesta("conv-B", "");
  env.pendientes[0].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.panel.dataset.conversacionId, "conv-A");
  assert.equal(env.texto.value, "borrador");
  assert.equal(pendientesVisibles(env), 0);
  assert.ok(env.contexto.document.getElementById("chat-error-red"));
});

test("editar texto o modalidad tras perder la respuesta renueva el envío", async () => {
  const env = entorno();
  env.enviar();
  env.pendientes[0].reject(new Error("respuesta perdida"));
  await asentar();

  env.texto.value = "gracias de nuevo";
  env.enviar();
  assert.equal(env.pendientes[1].opciones.body.datos.envioId, "uuid-1");
  assert.equal(env.pendientes[1].opciones.body.datos.consulta, "gracias de nuevo");
  env.pendientes[1].reject(new Error("respuesta perdida"));
  await asentar();

  env.modo.value = "texto";
  env.enviar();
  assert.equal(env.pendientes[2].opciones.body.datos.envioId, "uuid-2");
  assert.equal(env.pendientes[2].opciones.body.datos.modo, "texto");
});

test("errores de servicio y vectores con HTTP 200 no anuncian una nueva respuesta", async () => {
  for (const fallo of [{ errorServicio: true }, { errorVectores: true }]) {
    const env = entorno();
    env.enviar();
    env.contexto.respuesta = respuesta("conv-A", "borrador", null, fallo);
    env.pendientes[0].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
    await asentar();
    assert.equal(env.aviso.hidden, true);
    assert.equal(env.texto.value, "borrador");
  }
});

test("409 con identidad distinta o vacía conserva historial y borrador", async () => {
  for (const identidad of [{ conversacion: "conv-B", clienteId: "8" }, { conversacion: "", clienteId: "" }]) {
    const env = entorno();
    const original = env.historial;
    env.enviar();
    env.contexto.respuesta = respuesta(identidad.conversacion, "borrador", "Contexto desactualizado", identidad);
    env.pendientes[0].resolve({ ok: false, status: 409, text: () => Promise.resolve("html") });
    await asentar();
    assert.equal(env.contexto.document.getElementById("chat-historial"), original);
    assert.equal(pendientesVisibles(env), 0);
    assert.equal(env.historial.scrollTop, 300);
    assert.equal(env.panel.dataset.conversacionId, "conv-A");
    assert.equal(env.panel.dataset.clienteId, "7");
    assert.equal(env.texto.value, "borrador");
    assert.equal(env.contexto.document.getElementById("conexion-error").textContent, "Contexto desactualizado");
    assert.equal(env.contexto.document.getElementById("chat-error-red"), null);
  }
});

test("un 409 de otro cliente retira la red obsoleta y un nuevo corte no la duplica", async () => {
  const env = entorno();
  const original = env.historial;
  env.enviar();
  env.pendientes[0].reject(new Error("red"));
  await asentar();
  assert.ok(env.contexto.document.getElementById("chat-error-red"));

  env.enviar();
  env.contexto.respuesta = respuesta("conv-B", "borrador", "Contexto desactualizado", { clienteId: "8" });
  env.pendientes[1].resolve({ ok: false, status: 409, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(env.contexto.document.getElementById("chat-error-red"), null);
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.contexto.document.getElementById("conexion-error").textContent, "Contexto desactualizado");
  assert.equal(env.texto.value, "borrador");
  assert.equal(env.historial.scrollTop, 300);
  assert.equal(pendientesVisibles(env), 0);

  env.enviar();
  env.pendientes[2].reject(new Error("red"));
  await asentar();
  assert.equal(env.historial.querySelectorAll("#chat-error-red").length, 1);
});

test("Nueva respuesta exige un conteo mayor aunque no haya alertas", async () => {
  const env = entorno();
  agregarTurno(env.lista, 1);
  env.enviar();
  env.contexto.respuesta = respuesta("conv-A", "");
  env.pendientes[0].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(env.aviso.hidden, true);
});

test("Nueva respuesta exige ausencia de vector aunque otra pestaña añada una respuesta", async () => {
  const env = entorno();
  agregarTurno(env.lista, 1);
  env.enviar();
  env.contexto.respuesta = respuesta("conv-A", "borrador", null,
    { errorVectores: true, turnos: 2, respuestas: 2 });
  env.pendientes[0].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(env.aviso.hidden, true);
  assert.equal(env.texto.value, "borrador");
});

test("un fallo del modelo sin respuesta nueva no muestra Nueva respuesta", async () => {
  const env = entorno();
  env.enviar();
  env.contexto.respuesta = respuesta("conv-A", "borrador", null, { falloModelo: true });
  env.pendientes[0].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.equal(env.aviso.hidden, true);
  assert.equal(env.texto.value, "borrador");
});

test("un error general sin turnos conserva el historial y el siguiente éxito lo reemplaza", async () => {
  const env = entorno();
  for (let i = 1; i <= 13; i++) { agregarTurno(env.lista, i); }
  const original = env.historial;
  env.enviar();
  env.contexto.respuesta = respuesta("conv-A", "borrador", null,
    { errorServicio: true, sinTurnos: true });
  env.pendientes[0].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();

  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.historial.querySelectorAll("[data-turno-numero]").length, 13);
  const error = env.contexto.document.getElementById("thread-system-error");
  assert.equal(error.parentNode, env.panel);
  assert.equal(env.historial.querySelector("#thread-system-error"), null);
  assert.equal(env.texto.value, "borrador");
  assert.equal(env.texto.focused, true);
  assert.equal(env.historial.scrollTop, 300);
  assert.equal(pendientesVisibles(env), 0);
  assert.equal(env.aviso.hidden, true);

  env.enviar();
  env.contexto.respuesta = respuesta("conv-A", "", null, { turnos: 14, respuestas: 14 });
  env.pendientes[1].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  assert.notEqual(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(env.contexto.document.getElementById("thread-list")
    .querySelectorAll("[data-turno-numero]").length, 14);
  assert.equal(env.contexto.document.getElementById("thread-system-error"), null);
  assert.equal(pendientesVisibles(env), 0);
  assert.equal(env.texto.value, "");
});

test("fallos consecutivos retiran acciones de vectores y concurrencia obsoletas", async () => {
  for (const previo of [{ opciones: { errorVectores: true }, status: 200, id: "thread-vector-alert" },
    { opciones: { errorConcurrencia: true }, status: 409, id: "thread-concurrency-alert" }]) {
    const env = entorno();
    env.texto.value = "consulta A";
    env.enviar();
    env.contexto.respuesta = respuesta("conv-A", "consulta A", null, previo.opciones);
    env.pendientes[0].resolve({ ok: previo.status === 200, status: previo.status, text: () => Promise.resolve("html") });
    await asentar();
    const alertaPrevia = env.contexto.document.getElementById(previo.id);
    assert.ok(alertaPrevia);
    if (previo.id === "thread-vector-alert") {
      assert.equal(alertaPrevia.querySelector("[name=\"consulta\"]").value, "consulta A");
      assert.equal(alertaPrevia.querySelector("button").textContent, "Buscar en texto");
    }

    env.texto.value = "consulta B";
    env.enviar();
    env.contexto.respuesta = respuesta("conv-A", "consulta B", null,
      { errorServicio: true, sinTurnos: true });
    env.pendientes[1].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
    await asentar();
    assert.equal(env.contexto.document.getElementById("thread-vector-alert"), null);
    assert.equal(env.contexto.document.getElementById("thread-concurrency-alert"), null);
    assert.ok(env.contexto.document.getElementById("thread-system-error"));
    assert.equal(env.contexto.document.getElementById("chat-error-red"), null);
    assert.equal(env.texto.value, "consulta B");
  }
});

test("el error general queda fuera del historial y conserva foco y lectura al final", async () => {
  const env = entorno();
  for (let i = 1; i <= 13; i++) { agregarTurno(env.lista, i); }
  env.historial.scrollTop = env.historial.scrollHeight;
  const original = env.historial;
  env.enviar();
  env.contexto.respuesta = respuesta("conv-A", "borrador", null,
    { errorServicio: true, sinTurnos: true });
  env.pendientes[0].resolve({ ok: true, status: 200, text: () => Promise.resolve("html") });
  await asentar();
  const error = env.contexto.document.getElementById("thread-system-error");
  assert.equal(env.contexto.document.getElementById("chat-historial"), original);
  assert.equal(error.parentNode, env.panel);
  assert.equal(env.historial.querySelector("#thread-system-error"), null);
  assert.equal(env.panel.querySelectorAll("#thread-system-error").length, 1);
  assert.equal(env.historial.scrollTop, 2000);
  assert.equal(env.historial.querySelectorAll("[data-turno-numero]").length, 13);
  assert.equal(env.texto.value, "borrador");
  assert.equal(env.texto.focused, true);
  assert.equal(env.aviso.hidden, true);
});
