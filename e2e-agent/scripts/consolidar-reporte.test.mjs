import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, mkdtempSync, readFileSync, rmSync, unlinkSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { consolidar, validarCaso } from "./consolidar-reporte.mjs";
import { bloquearSinNavegador, carpeta, crearPlan, preparar } from "./preparar-corrida.mjs";

const pasa = {
  id: "M1-01", modulo: "M1", estado: "PASA", modo: "--sin-llm", viewport: "1440x900",
  agente: "Prueba unitaria", herramientaNavegador: "Fixture", datosUsados: [],
  esperado: "Validación visible", observado: "Alerta | foco\nsegundo renglón <dato>",
  erroresConsola: [], erroresRed: [], captura: "capturas/M1-01.png",
};
const defecto = {
  capaDefecto: "frontend", severidad: "alta", causaRaiz: "Diagnóstico de prueba",
  mejoraPropuesta: "Corregir el foco", archivoSospechoso: "src/main/resources/static/js/acceso.js",
};
const falla = { ...pasa, ...defecto, estado: "FALLA" };
const bloqueo = { ...pasa, herramientaNavegador: "ninguna", estado: "BLOQUEADA", captura: null,
  observado: "Sin control real del navegador" };

function temporal(t) {
  const base = mkdtempSync(join(tmpdir(), "wellmart-"));
  t.after(() => rmSync(base, { recursive: true, force: true }));
  const plan = preparar("unidad", "--sin-llm", ["M1"], base);
  const ruta = carpeta("unidad", base);
  function guardar(c) {
    writeFileSync(join(ruta, "casos", c.id + ".json"), JSON.stringify(c));
    if (c.captura) writeFileSync(join(ruta, c.captura), "fixture");
  }
  return { base, plan, ruta, guardar };
}

test("FALLA requiere clasificación completa y valores explícitos", () => {
  validarCaso(falla);
  for (const campo of Object.keys(defecto)) {
    const incompleto = { ...falla };
    delete incompleto[campo];
    assert.throws(() => validarCaso(incompleto), new RegExp(campo));
    assert.throws(() => validarCaso({ ...falla, [campo]: "  " }), new RegExp(campo));
  }
  assert.throws(() => validarCaso({ ...falla, capaDefecto: "otra" }), /capaDefecto/);
});

test("Rechaza datos inválidos, capturas inseguras y ausencia de navegador en PASA", () => {
  validarCaso(bloqueo);
  for (const cambio of [
    { modulo: "M3" }, { id: "M1-../" }, { estado: "OK" }, { viewport: "móvil" },
    { datosUsados: [" "] }, { erroresConsola: {} }, { erroresRed: [1] },
    { captura: null }, { captura: "../imagen.png" }, { captura: "capturas/a.png?x" },
    { herramientaNavegador: "ninguna" }, { herramientaNavegador: "curl" }, { otro: true },
    { archivoSospechoso: "../archivo" }, { observado: "Authorization:" },
  ]) assert.throws(() => validarCaso({ ...pasa, ...cambio }));
  for (const ruta of ["..", "../otra", "a/b", "NUL", ""]) assert.throws(() => carpeta(ruta));
});

test("Matrices sin duplicados, criterios del código y aislamiento entre modos", () => {
  const local = crearPlan("--sin-llm").casos;
  const completo = crearPlan("--completo").casos;
  assert.equal(local.length, 228);
  assert.equal(new Set(completo.map(c => c.id)).size, 243);
  assert.ok(!local.some(c => c.id === "M7-Q01"));
  assert.equal(local.filter(c => c.viewport === "390x844").length, 4);
  assert.equal(local.filter(c => /^M6-(pagina|panel)-/.test(c.id)).length, 36);
  const ids = new Set(local.map(c => c.id));
  for (const [modulo, clase, total] of [["M4", "OrdenCatalogo", 7], ["M5", "OrdenPolitica", 12]]) {
    const codigo = readFileSync(new URL("../../src/main/java/cloud/bigfito/rag/model/catalogo/" + clase +
      ".java", import.meta.url), "utf8");
    const criterios = [...codigo.matchAll(/[A-Z]+\("([a-z]+)"\)/g)].map(m => m[1]);
    assert.equal(criterios.length, total);
    for (const tipo of ["texto", "semantica", "hibrida"]) {
      for (const criterio of [...criterios, "sinConsulta"]) {
        for (const dir of ["asc", "desc"]) assert.ok(ids.has([modulo, tipo, criterio, dir].join("-")));
      }
    }
  }
  assert.throws(() => crearPlan("--otro"));
  assert.throws(() => crearPlan("--completo", ["M8"]));
});

test("La consolidación detecta vacíos, faltantes, evidencias ausentes y nombres incorrectos", t => {
  const { base, ruta, guardar } = temporal(t);
  const ejecutar = () => consolidar("unidad", base);
  assert.throws(ejecutar, /sin casos/);
  assert.throws(() => preparar("unidad", "--completo", [], base), /EEXIST/);
  guardar(pasa);
  assert.throws(ejecutar, /Faltan casos/);
  unlinkSync(join(ruta, pasa.captura));
  assert.throws(ejecutar, /ENOENT/);
  writeFileSync(join(ruta, "casos", "otro.json"), JSON.stringify(bloqueo));
  assert.throws(ejecutar, /M1-01.json.*\notro.json.*ID/);
  assert.ok(!existsSync(join(ruta, "INFORME.md")));
});

test("Sin navegador bloquea los pendientes sin sobrescribir lo observado", t => {
  const { base, guardar } = temporal(t);
  guardar(pasa);
  assert.equal(bloquearSinNavegador("unidad", "Prueba unitaria", base), 6);
  assert.equal(bloquearSinNavegador("unidad", "Prueba unitaria", base), 0);
  const resultado = consolidar("unidad", base);
  assert.equal(resultado.totales.BLOQUEADA, 6);
  assert.deepEqual(resultado.casos[0], pasa);
});

test("Informe reproducible con todos los estados y mejoras separadas por capa", t => {
  const { base, plan, ruta, guardar } = temporal(t);
  const capas = ["frontend", "backend", "datos_entorno", "mixto"];
  for (const [i, caso] of plan.casos.entries()) {
    const resultado = i < 4 ? { ...falla, capaDefecto: capas[i], captura: "capturas/" + caso.id + ".png" }
      : i === 4 ? { ...pasa, captura: "capturas/" + caso.id + ".png" } : bloqueo;
    guardar({ ...resultado, ...caso });
  }
  const resultado = consolidar("unidad", base);
  assert.deepEqual(resultado.totales, { total: 7, PASA: 1, FALLA: 4, BLOQUEADA: 2 });
  assert.deepEqual(resultado.modulos.M1, resultado.totales);
  assert.deepEqual(JSON.parse(readFileSync(join(ruta, "resultados.json"), "utf8")), resultado);
  const md = readFileSync(join(ruta, "INFORME.md"), "utf8");
  const [, front, back, datos] = md.split("### ");
  assert.match(front, /Frontend[\s\S]*M1-01[\s\S]*M1-04/);
  assert.match(back, /Backend[\s\S]*M1-02[\s\S]*M1-04/);
  assert.match(datos, /Datos y entorno[\s\S]*M1-03/);
  assert.ok(md.includes("Alerta \\| foco segundo renglón &lt;dato&gt;"));
  assert.ok(md.includes("Sin control real del navegador"));
  assert.deepEqual(consolidar("unidad", base), resultado);
});
