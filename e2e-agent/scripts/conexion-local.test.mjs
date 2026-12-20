import test from "node:test";
import assert from "node:assert/strict";
import { once } from "node:events";
import { readFileSync } from "node:fs";
import { servicioLocal } from "./conexion-local.mjs";

const leer = ruta => readFileSync(new URL("../../src/main/" + ruta, import.meta.url), "utf8");
const paquete = "java/cloud/bigfito/rag/service/copiloto/";
const java = leer(paquete + "CopilotoService.java");
const respuestas = leer(paquete + "MensajeConexion.java");
const identidad = leer("resources/prompts/identidad-agente.md");
const reglas = leer("resources/prompts/instrucciones-sistema.txt").split("=== REGLAS PARA CONSULTAS ===")[0];
const contexto = identidad + "\n\n" + reglas.trimEnd();

// Reconstruye las concatenaciones de literales de sistemaConexion y de sus dos llamadas.
const literales = codigo => [...codigo.matchAll(/"[^"]*"/g)].map(m => JSON.parse(m[0])).join("");
const [marca, cierre] = java.match(/return espanol\.conexion\(\) \+ ([^;]+);/)[1].split("+ tarea").map(literales);
const [saludo, despedida] = [...java.matchAll(/: sistemaConexion\(([^;]+)\);/g)]
  .map(m => marca + literales(m[1]) + cierre);
const conCliente = "Hay un cliente identificado en la sesión.";
const sinCliente = "No hay cliente identificado: aclara que hace falta identificarlo para consultar sus pedidos.";
const fin = "La conversación termina ahora.";
const bloque = text => ({ type: "text", text });
const usuario = content => ({ role: "user", content });

async function iniciar(t) {
  const servidor = servicioLocal().listen(0, "127.0.0.1");
  t.after(() => servidor.close());
  await once(servidor, "listening");
  const url = "http://127.0.0.1:" + servidor.address().port + "/v1/messages";
  const enviar = (solicitud, destino = url) => fetch(destino, {
    method: "POST", body: JSON.stringify({ model: "local", ...solicitud }),
  });
  return { url, enviar };
}

test("Los tres mensajes de CopilotoService reciben el respaldo exacto de MensajeConexion", async t => {
  const { enviar } = await iniciar(t);
  for (const [tarea, mensaje, tipo] of [
    [saludo, conCliente, "SALUDO"], [saludo, sinCliente, "SALUDO"], [despedida, fin, "DESPEDIDA"],
  ]) {
    assert.ok(java.includes(JSON.stringify(mensaje)));
    const respaldo = respuestas.match(new RegExp(tipo + '\\(\\d+, "([^"]+)"\\)'))[1];
    for (const solicitud of [
      { system: contexto + tarea, messages: [usuario(mensaje)] },
      { system: contexto + tarea, messages: [usuario([bloque(mensaje)])] },
      { system: [bloque(contexto + tarea)], messages: [usuario([bloque(mensaje)])], stream: false },
      { system: [bloque(contexto), bloque(tarea.trimStart())], messages: [usuario(mensaje)] },
    ]) {
      const respuesta = await enviar(solicitud);
      assert.equal(respuesta.status, 200);
      const cuerpo = await respuesta.json();
      assert.equal(cuerpo.role, "assistant");
      assert.equal(cuerpo.stop_reason, "end_turn");
      assert.deepEqual(cuerpo.content, [bloque(respaldo)]);
    }
  }
});

test("Rechaza con 422 consultas, tareas cruzadas, streaming y estructuras ajenas a la conexión", async t => {
  const { enviar } = await iniciar(t);
  const system = contexto + saludo;
  const messages = [usuario(conCliente)];
  for (const cambio of [
    { system: undefined }, { system: contexto }, { system: saludo }, { system: system + despedida },
    { system: [bloque(system), bloque("¿Qué pedidos hay?")] },
    { system: [{ type: "image", text: system }] }, { system: [null, bloque(system)] },
    { system: undefined, messages: [usuario("Saluda al operador siguiendo la sección «Al conectarte»")] },
    { system: contexto + despedida }, { messages: [usuario(fin)] },
    { messages: [usuario("¿Qué pedidos hay?")] }, { messages: [usuario(conCliente + " ¿Qué pedidos hay?")] },
    { messages: undefined }, { messages: [] }, { messages: [null] }, { messages: [...messages, usuario(fin)] },
    { messages: [{ role: "assistant", content: conCliente }] },
    { messages: [usuario([{ type: "tool_result", text: conCliente }])] },
    { messages: [usuario([bloque(conCliente), bloque(fin)])] },
    { stream: true }, { stream: "false" },
  ]) {
    const respuesta = await enviar({ system, messages, ...cambio });
    assert.equal(respuesta.status, 422);
    assert.equal(await respuesta.text(), "");
  }
});

test("Solo POST /v1/messages está disponible", async t => {
  const { enviar, url } = await iniciar(t);
  assert.equal((await fetch(url)).status, 404);
  assert.equal((await enviar({}, url + "/otra")).status, 404);
});

test("EN acepta solo las tareas y estados de conexión exactos de Java", async t => {
  const { enviar } = await iniciar(t);
  const base = leer("resources/prompts/identidad-agente_en.md") + "\n\n"
    + leer("resources/prompts/instrucciones-sistema_en.txt").split("=== RULES FOR INQUIRIES ===")[0].trimEnd();
  const [prefijo, final] = java.match(/return ingles\.conexion\(\) \+ ([^;]+);/)[1].split("+ tarea").map(literales);
  const [inicio, salida] = [...java.matchAll(/\? conexionIngles\(([^;]+?)\)\s*: sistemaConexion/g)]
    .map(m => prefijo + literales(m[1]) + final);
  for (const [tarea, mensaje, esperado] of [
    [inicio, "A customer has been identified in this session.", "Hello, I’m Copiloto ROC, Wellmart’s AI agent. How can I help you?"],
    [inicio, "No customer has been identified. Explain that identification is required to look up orders.",
      "Hello, I’m Copiloto ROC, Wellmart’s AI agent. How can I help you?"],
    [salida, "The conversation is ending now.", "Thank you for the conversation. This session is now ending."],
  ]) {
    assert.ok(java.includes(JSON.stringify(mensaje)));
    assert.ok(respuestas.includes(JSON.stringify(esperado)));
    const solicitud = { system: base + tarea, messages: [usuario([bloque(mensaje)])] };
    const respuesta = await enviar(solicitud);
    assert.equal(respuesta.status, 200);
    assert.deepEqual((await respuesta.json()).content, [bloque(esperado)]);
    for (const cambio of [{ stream: true }, { system: base + tarea + saludo }, { system: base + saludo },
      { messages: [usuario(conCliente)] }, { messages: [usuario(mensaje + " Where is my order?")] },
      { messages: [usuario("What is the status of order WM-0016?")] }]) {
      assert.equal((await enviar({ ...solicitud, ...cambio })).status, 422);
    }
  }
});
