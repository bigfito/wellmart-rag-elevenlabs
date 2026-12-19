"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const script = new vm.Script(fs.readFileSync("src/main/resources/static/js/evidencia.js", "utf8"),
  { filename: "evidencia.js" });

// DOM mínimo para ejecutar el script real sin navegador ni dependencias de terceros.
class Elemento {
  constructor(tag, clase = "", id = "") {
    this.tagName = tag.toUpperCase();
    this.id = id;
    this.className = clase;
    this.dataset = {};
    this.atributos = new Map();
    this.nodos = [];
    this.classList = {
      contains: nombre => this.className.split(" ").includes(nombre),
      add: nombre => { if (!this.classList.contains(nombre)) this.className += " " + nombre; },
      remove: nombre => { this.className = this.className.split(" ").filter(c => c !== nombre).join(" "); }
    };
  }
  get children() { return this.nodos.filter(n => n instanceof Elemento); }
  get textContent() { return this.nodos.map(n => typeof n === "string" ? n : n.textContent).join(""); }
  set textContent(texto) { this.replaceChildren(texto); }
  get previousElementSibling() { return this.padre.children[this.padre.children.indexOf(this) - 1]; }
  get nextElementSibling() { return this.padre.children[this.padre.children.indexOf(this) + 1]; }
  get isConnected() { return this.tagName === "BODY" || Boolean(this.padre?.isConnected); }
  setAttribute(nombre, valor) { this.atributos.set(nombre, valor); }
  getAttribute(nombre) { return this.atributos.get(nombre) ?? null; }
  removeAttribute(nombre) { this.atributos.delete(nombre); }
  append(...nodos) {
    for (const n of nodos) if (n instanceof Elemento) n.padre = this;
    this.nodos.push(...nodos);
  }
  after(nodo) {
    nodo.padre = this.padre;
    this.padre.nodos.splice(this.padre.nodos.indexOf(this) + 1, 0, nodo);
  }
  remove() {
    this.padre.nodos.splice(this.padre.nodos.indexOf(this), 1);
    this.padre = null;
  }
  replaceChildren(...nodos) {
    this.children.forEach(n => n.remove());
    this.nodos = [];
    this.append(...nodos);
  }
  coincide(selector) {
    if (selector === "[hidden]") return Boolean(this.hidden);
    if (selector === ".cite-inline[data-cite]") return this.classList.contains("cite-inline") && "cite" in this.dataset;
    const fuente = selector.match(/^\[data-cite="([^"]+)"\]\[data-fragmento\]$/);
    if (fuente) return this.dataset.cite === fuente[1] && "fragmento" in this.dataset;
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

function turno(clave, fragmento, textual) {
  const fila = new Elemento("li", "thread-item-copilot");
  const tarjeta = new Elemento("article", "copilot-card");
  const frase = new Elemento("span");
  frase.textContent = "Conclusión " + clave;
  const cita = new Elemento("a", "cite cite-inline");
  cita.dataset = { cite: clave, citaTextual: textual };
  const fuente = new Elemento("a", "cite");
  fuente.dataset = { cite: clave, identificador: clave, fragmento, titulo: "Política " + clave };
  tarjeta.append(frase, cita, fuente);
  fila.append(tarjeta);
  return { fila, frase, cita };
}

function entorno({ inicial, falta, escritorio = true } = {}) {
  const body = new Elemento("body");
  const chat = new Elemento("section", "", "chat-panel");
  const lateral = new Elemento("div", "lateral");
  const panel = new Elemento("div", "", "panel-evidencia");
  body.append(chat, lateral);
  lateral.append(panel);
  if (falta) body.querySelector(falta).remove();
  if (inicial) chat.append(inicial.fila);
  const observadores = new Map();
  const eventos = {};
  class MutationObserver {
    constructor(callback) { this.callback = callback; }
    observe(nodo, opciones) { observadores.set(nodo, { callback: this.callback, opciones }); }
  }
  const document = {
    body,
    getElementById: id => body.querySelector("#" + id),
    querySelector: s => body.querySelector(s),
    querySelectorAll: s => body.querySelectorAll(s),
    createElement: tag => new Elemento(tag),
    createElementNS: (_, tag) => new Elemento(tag),
    addEventListener(tipo, fn) { eventos[tipo] = fn; }
  };
  const window = {
    matchMedia: () => ({ matches: escritorio, addEventListener() {} }),
    CSS: { escape: valor => valor },
    getSelection: () => "",
    requestAnimationFrame: () => 1,
    addEventListener() {}
  };
  script.runInNewContext({ document, window, MutationObserver, ResizeObserver: class { observe() {} } });
  return { chat, panel, body, api: window.WellmartEvidencia, observadores, eventos };
}

for (const falta of ["#panel-evidencia", "#chat-panel", ".lateral"]) {
  test("sin " + falta + " sale antes de crear el hilo o registrar eventos", () => {
    const { api, body, observadores, eventos } = entorno({ falta });
    assert.equal(api, undefined);
    assert.equal(body.querySelector("svg"), null);
    assert.equal(observadores.size, 0);
    assert.deepEqual(eventos, {});
  });
}

test("en la carga inicial marca la cita en su contexto y enlaza la ficha del turno", () => {
  const fragmento = "El plazo es de 30 días desde la entrega.";
  const inicial = turno("POL-1", fragmento, "30 días");
  const { panel } = entorno({ inicial });
  assert.ok(inicial.frase.classList.contains("tiene-prueba"));
  assert.ok(inicial.frase.classList.contains("es-activa"));
  assert.equal(inicial.cita.getAttribute("aria-current"), "true");
  const cuerpo = panel.querySelector("blockquote");
  assert.equal(cuerpo.textContent, fragmento);
  assert.equal(cuerpo.querySelector("mark").textContent, "30 días");
  assert.equal(cuerpo.querySelector("br"), null);
  const ficha = panel.querySelector("a");
  assert.equal(ficha.textContent, "Ver ficha completa");
  assert.equal(ficha.href, "#fuente-POL-1");
  assert.deepEqual(ficha.dataset, { cite: "POL-1", ficha: "", citaTextual: "30 días" });
});

test("una cita ausente se muestra separada sin modificar el original ni interpretar HTML", () => {
  const inicial = turno("POL-2", "Condiciones de entrega.", "<b>Sin costo</b>");
  const { panel } = entorno({ inicial });
  const cuerpo = panel.querySelector("blockquote");
  assert.deepEqual(cuerpo.children.map(n => n.tagName), ["MARK", "BR"]);
  assert.equal(cuerpo.querySelector("mark").textContent, "<b>Sin costo</b>");
  assert.equal(cuerpo.textContent, "<b>Sin costo</b>Condiciones de entrega.");
});

test("al seleccionar otra cita se retira la anterior y se prioriza el fragmento del turno", () => {
  const inicial = turno("A", "Texto inicial", "inicial");
  const otra = turno("B", "La devolución es gratuita.", "gratuita");
  const { panel, chat, api, body } = entorno({ inicial });
  const ficha = new Elemento("article", "result-card", "fuente-B");
  ficha.dataset = { seccion: "Sección 4: Costos", fragmento: "Otro fragmento" };
  body.append(ficha);
  chat.append(otra.fila);
  api.seleccionar(otra.cita);
  assert.equal(inicial.cita.getAttribute("aria-current"), null);
  assert.equal(inicial.frase.classList.contains("es-activa"), false);
  assert.equal(otra.cita.getAttribute("aria-current"), "true");
  assert.equal(panel.querySelector("h2").textContent, "Costos");
  assert.equal(panel.querySelector("blockquote").textContent, "La devolución es gratuita.");
  assert.equal(panel.querySelector("a").href, "#fuente-B");
});

test("el observador enlaza el turno nuevo, ignora los ocultos y limpia tras cancelar", () => {
  const { panel, chat, observadores } = entorno();
  assert.match(panel.textContent, /Cuando el copiloto responda/);
  const { callback, opciones } = observadores.get(chat);
  assert.ok(opciones.childList && opciones.subtree && opciones.attributes);
  assert.ok(opciones.attributeFilter.includes("hidden"));
  const nuevo = turno("A", "El plazo comienza hoy.", "hoy");
  const oculto = turno("B", "Mañana", "Mañana");
  oculto.fila.hidden = true;
  chat.append(nuevo.fila, oculto.fila);
  callback([{ type: "childList", target: chat }]);
  assert.equal(panel.querySelector("mark").textContent, "hoy");
  assert.ok(nuevo.frase.classList.contains("tiene-prueba"));
  oculto.fila.hidden = false;
  callback([{ type: "attributes", target: oculto.fila, attributeName: "hidden" }]);
  assert.equal(panel.querySelector("mark").textContent, "Mañana");
  chat.append(new Elemento("li", "thread-item-status"));
  callback([{ type: "childList", target: chat }]);
  assert.equal(panel.querySelector("mark"), null);
  assert.equal(oculto.cita.getAttribute("aria-current"), null);
  assert.match(panel.textContent, /no citó fuentes/);
});

test("tras SSE la respuesta confirmada A conserva su evidencia aunque el HTML incluya B", () => {
  const { panel, chat, api, observadores } = entorno({ inicial: turno("X", "Anterior", "Anterior") });
  const a = turno("A", "Entrega en tienda.", "tienda");
  const b = turno("B", "Envío a domicilio.", "domicilio");
  chat.replaceChildren(a.fila, b.fila);
  api.sincronizar(a.fila);
  observadores.get(chat).callback([{ type: "childList", target: chat }]);
  assert.equal(panel.querySelector("mark").textContent, "tienda");
  assert.equal(panel.querySelector("a").href, "#fuente-A");
  assert.equal(a.cita.getAttribute("aria-current"), "true");
  assert.equal(b.cita.getAttribute("aria-current"), null);
  assert.ok(b.frase.classList.contains("tiene-prueba"));
});

test("en móvil tocar la frase abre el pasaje en línea y un segundo toque lo cierra", () => {
  const inicial = turno("C", "Desde la entrega.", "entrega");
  const { chat, eventos } = entorno({ inicial, escritorio: false });
  const tocar = () => eventos.click({ target: inicial.frase, preventDefault() {}, stopPropagation() {} });
  assert.equal(chat.querySelector(".evidencia-linea"), null);
  tocar();
  const linea = inicial.cita.nextElementSibling;
  assert.ok(linea.classList.contains("evidencia-linea"));
  assert.equal(linea.querySelector("mark").textContent, "entrega");
  assert.equal(linea.querySelector("a").href, "#fuente-C");
  tocar();
  assert.equal(chat.querySelector(".evidencia-linea"), null);
  assert.equal(inicial.cita.getAttribute("aria-current"), null);
});
