import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { existsSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

import { guionResumen, revisarResumen, TOTALES } from "./resumen.mjs";

const bien = {
  java: "success",
  node: "success",
  python: "success",
  documentos: "success",
  contratos: "success",
};
const totales = Object.fromEntries(TOTALES.map((total, indice) => [total, String(indice + 1)]));

const flujo = fileURLToPath(new URL("../../.github/workflows/ci.yml", import.meta.url));

// Bash de GitHub Actions: en Linux el del sistema; en Windows el que trae Git for Windows.
function bash() {
  if (process.platform !== "win32") return "bash";
  const nucleo = execFileSync("git", ["--exec-path"], { encoding: "utf8" }).trim();
  const candidato = path.resolve(nucleo, "..", "..", "..", "bin", "bash.exe");
  assert.ok(existsSync(candidato), `falta ${candidato}`);
  return candidato;
}

// Ejecuta el bloque real del job Resumen con las mismas opciones que usa Actions.
function correrGuion(valores, numeros) {
  const archivo = path.join(mkdtempSync(path.join(tmpdir(), "p06-resumen-")), "resumen.sh");
  writeFileSync(archivo, guionResumen(readFileSync(flujo, "utf8")));
  const entorno = { ...process.env, SHA: "0".repeat(40), URL: "https://example.invalid/run" };
  for (const clave of Object.keys(bien)) entorno[`RESULTADO_${clave.toUpperCase()}`] = valores[clave] ?? "";
  for (const total of TOTALES) entorno[total] = numeros[total] ?? "";
  const resultado = spawnSync(bash(), ["--noprofile", "--norc", "-eo", "pipefail", archivo], { env: entorno, encoding: "utf8" });
  return { status: resultado.status, salida: `${resultado.stdout}\n${resultado.stderr}` };
}

test("el resumen acepta solo el éxito de todas las dependencias", () => {
  assert.equal(revisarResumen(bien, totales).ok, true);
});

test("omisión, fallo, cancelación y resultado vacío impiden cerrar", () => {
  for (const valor of ["skipped", "failure", "cancelled", ""]) {
    const resultado = revisarResumen({ ...bien, python: valor }, totales);
    assert.equal(resultado.ok, false, valor);
  }
});

test("un total obligatorio vacío, cero o no numérico impide cerrar aunque todo sea success", () => {
  for (const total of TOTALES) {
    for (const valor of ["", "0", "x", "-1", "03"]) {
      assert.equal(revisarResumen(bien, { ...totales, [total]: valor }).ok, false, `${total}=${valor}`);
    }
  }
});

test("el bloque real de ci.yml decide igual que la regla local", () => {
  const escenarios = [
    [bien, totales],
    [{ ...bien, java: "failure" }, totales],
    [{ ...bien, contratos: "skipped" }, totales],
    [{ ...bien, node: "" }, totales],
    [bien, { ...totales, JAVA_PRUEBAS: "" }],
    [bien, { ...totales, JAVA_PRUEBAS: "0" }],
    [bien, { ...totales, NODE_WINDOWS_CASOS: "0" }],
    [bien, { ...totales, DOCUMENTOS: "abc" }],
    [bien, { ...totales, PYTHON_MIGRACION: "007" }],
  ];
  for (const [valores, numeros] of escenarios) {
    const esperado = revisarResumen(valores, numeros).ok ? 0 : 1;
    const corrida = correrGuion(valores, numeros);
    assert.equal(corrida.status, esperado, `${JSON.stringify({ valores, numeros })}\n${corrida.salida}`);
  }
  const conTotales = correrGuion(bien, totales);
  assert.match(conTotales.salida, /url=https:\/\/example\.invalid\/run/);
  assert.match(conTotales.salida, /java_clases=1 java_pruebas=2/);
});
