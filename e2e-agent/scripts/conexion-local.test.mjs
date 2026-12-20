import test from "node:test";
import assert from "node:assert/strict";
import { once } from "node:events";
import { readFileSync } from "node:fs";
import { servicioLocal } from "./conexion-local.mjs";

test("El servicio local solo acepta el saludo y la despedida de CopilotoService", async t => {
  const servidor = servicioLocal().listen(0, "127.0.0.1");
  t.after(() => servidor.close());
  await once(servidor, "listening");
  const url = "http://127.0.0.1:" + servidor.address().port + "/v1/messages";
  const enviar = content => fetch(url, {
    method: "POST", body: JSON.stringify({ model: "local", messages: [{ role: "user", content }] }),
  });
  const java = readFileSync(new URL("../../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java",
    import.meta.url), "utf8");
  const mensajes = [...java.matchAll(/"(Saluda al operador|Despídete del operador)([^"]+)"/g)];
  assert.equal(mensajes.length, 2);
  for (const [, inicio, resto] of mensajes) {
    const respuesta = await enviar([{ type: "text", text: inicio + resto }]);
    assert.equal(respuesta.status, 200);
    assert.match((await respuesta.json()).content[0].text, inicio.startsWith("Saluda") ? /Hola/ : /Gracias/);
  }
  assert.equal((await enviar("")).status, 422);
  assert.equal((await fetch(url)).status, 404);
});
