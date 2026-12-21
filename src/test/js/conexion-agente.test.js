"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const script = new vm.Script(fs.readFileSync("src/main/resources/static/js/conexion-agente.js", "utf8"));

function configurar(clienteIdentificado, conexion, idioma = "es") {
  const elementos = {
    "conexion-agente": { dataset: { clienteIdentificado, conexion }, querySelectorAll: () => [] },
    conectar: {}, "customer-query": {}, "send-submit": {}
  };
  script.runInNewContext({
    window: { WellmartI18n: require("./i18n")(idioma) },
    document: {
      getElementById: id => elementos[id],
      addEventListener: (evento, ejecutar) => { if (evento === "DOMContentLoaded") ejecutar(); }
    }
  });
  return elementos;
}

test("sin cliente, ni siquiera una conexión residual habilita los controles", () => {
  for (const conexion of ["desconectado", "conectado"]) {
    const ui = configurar("false", conexion);
    assert.equal(ui.conectar.disabled, true);
    assert.equal(ui["customer-query"].disabled, true);
    assert.equal(ui["send-submit"].disabled, true);
    assert.equal(ui["customer-query"].placeholder, "Identifica a un cliente para conectar al agente");
  }
  assert.equal(configurar("false", "desconectado", "en")["customer-query"].placeholder,
    "Identify a customer to connect the agent");
});

test("identificar solo habilita la conexión manual, conectar habilita la escritura", () => {
  const antes = configurar("true", "desconectado");
  assert.equal(antes.conectar.disabled, false);
  assert.equal(antes["customer-query"].disabled, true);
  const despues = configurar("true", "conectado");
  assert.equal(despues.conectar.disabled, true);
  assert.equal(despues["customer-query"].disabled, false);
});
