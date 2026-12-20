"use strict";

const fs = require("node:fs");
const vm = require("node:vm");

// Ejecuta el formateador real con los mensajes públicos del idioma bajo prueba.
module.exports = function traductor(idioma) {
  const ruta = "src/main/resources/messages_" + idioma + ".properties";
  const mensajes = Object.fromEntries(fs.readFileSync(ruta, "utf8").split("\n")
    .filter(linea => linea && !linea.startsWith("#"))
    .map(linea => [linea.slice(0, linea.indexOf("=")), linea.slice(linea.indexOf("=") + 1)]));
  const window = { WellmartMensajes: Object.freeze(mensajes) };
  const document = {
    addEventListener() {}
  };
  vm.runInNewContext(fs.readFileSync("src/main/resources/static/js/acceso.js", "utf8"), { window, document });
  return window.WellmartI18n;
};
