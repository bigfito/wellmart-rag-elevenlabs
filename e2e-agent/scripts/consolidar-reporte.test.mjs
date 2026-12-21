import test from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { existsSync, mkdtempSync, readFileSync, rmSync, unlinkSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { tmpdir } from "node:os";
import { consolidar, validarCaso } from "./consolidar-reporte.mjs";
import { bloquearSinNavegador, carpeta, crearPlan, preparar, validarM9 } from "./preparar-corrida.mjs";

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
  assert.equal(local.length, 257);
  assert.equal(completo.length, 278);
  for (const casos of [local, completo]) assert.equal(new Set(casos.map(c => c.id)).size, casos.length);
  assert.ok(!local.some(c => c.id === "M7-Q01"));
  assert.equal(local.filter(c => c.viewport === "390x844").length, 7);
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
  assert.throws(() => crearPlan("--completo", ["M10"]), /Módulo desconocido/);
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

test("M8 coincide con la suite y conserva la matriz M1–M7 en ambos modos", () => {
  const suite = readFileSync(new URL("../suites/M8-internacionalizacion.md", import.meta.url), "utf8");
  const ids = [...suite.matchAll(/^\| (M8-[a-zA-Z0-9-]+) \|/gm)].map(m => m[1]);
  assert.equal(ids.length, 26);
  for (const [modo, anteriores, cantidad] of [["--sin-llm", 228, 21], ["--completo", 243, 26]]) {
    const base = crearPlan(modo, ["M1", "M2", "M3", "M4", "M5", "M6", "M7"]).casos;
    assert.equal(base.length, anteriores);
    const m8 = crearPlan(modo, ["M8"]).casos;
    assert.deepEqual(m8.map(c => c.id), ids.slice(0, cantidad));
    assert.deepEqual(crearPlan(modo).casos.slice(0, anteriores + cantidad), [...base, ...m8]);
    for (const c of m8) assert.equal(c.viewport, c.id.includes("-movil-") ? "390x844" : "1440x900");
  }
});

test("M8 restringe modo, nombres y viewport incluso en resultados sin plan", () => {
  const caso = { ...bloqueo, modulo: "M8", id: "M8-Q13" };
  validarCaso({ ...caso, modo: "--completo" });
  for (const id of ["M8-sinCliente", "M8-Q13", "M8-turnos", "M8-aprobar", "M8-recuerdo",
    "M8-inventado", "M8-selector-movil-raton"]) {
    assert.throws(() => validarCaso({ ...caso, id }), /M8/);
  }
});

test("M8 consolida bloqueos sin simular evidencia ni usar el proveedor", () => {
  const base = mkdtempSync(join(tmpdir(), "wellmart-m8-"));
  try {
    for (const modo of ["--sin-llm", "--completo"]) {
      const corrida = "m8" + modo;
      const plan = preparar(corrida, modo, ["M8"], base);
      assert.equal(bloquearSinNavegador(corrida, "Unidad", base), plan.casos.length);
      const resultado = consolidar(corrida, base);
      assert.equal(resultado.totales.BLOQUEADA, plan.casos.length);
      assert.ok(resultado.casos.every(c => c.modulo === "M8" && c.captura === null));
    }
  } finally {
    rmSync(base, { recursive: true, force: true });
  }
});

test("M9 coincide con la suite y conserva exactamente M1–M8 en ambos modos", () => {
  const suite = readFileSync(new URL("../suites/M9-voz-elevenlabs.md", import.meta.url), "utf8");
  const documentados = [...suite.matchAll(/^\| (M9-[a-zA-Z0-9-]+) \| (\d+x\d+) \|/gm)]
    .map(([, id, viewport]) => ({ id, viewport }));
  assert.equal(documentados.length, 9);
  assert.equal(documentados.at(-1).id, "M9-humo-vivo");
  // SHA-256 de JSON.stringify(crearPlan(modo).casos) en 128560f, incluidos orden y viewports.
  for (const [modo, anteriores, cantidad, huella] of [
    ["--sin-llm", 249, 8, "de3894cbf41718d1ff384b6308554c90ff6416bb7ee52a9e50e61c16300adb7a"],
    ["--completo", 269, 9, "d491eaf78abe9447c4d6d4bedd708ee1f5f15101a23431b2e8ff52fc71ef3756"],
  ]) {
    const base = crearPlan(modo, ["M1", "M2", "M3", "M4", "M5", "M6", "M7", "M8"]).casos;
    assert.equal(base.length, anteriores);
    assert.equal(createHash("sha256").update(JSON.stringify(base)).digest("hex"), huella);
    const m9 = crearPlan(modo, ["M9"]).casos;
    assert.deepEqual(m9, documentados.slice(0, cantidad));
    assert.deepEqual(crearPlan(modo).casos, [...base, ...m9]);
    for (const c of m9) assert.equal(c.viewport, c.id === "M9-leer-sync-movil" ? "390x844" : "1440x900");
  }
});

test("M9 restringe nombres, modo y viewport incluso en resultados sin plan", () => {
  const caso = { ...bloqueo, modulo: "M9", id: "M9-humo-vivo" };
  validarCaso({ ...caso, modo: "--completo" });
  for (const cambio of [{}, { id: "M9-inventado" }, { id: "M9-leer-sync-movil" },
    { id: "M9-agente-en", viewport: "390x844" }, { modo: "--completo", viewport: "390x844" }]) {
    const invalido = { ...caso, ...cambio };
    assert.throws(() => validarM9(invalido, invalido.modo), /Caso M9/);
    assert.throws(() => validarCaso(invalido), /Caso M9/);
  }
  assert.throws(() => validarM9({ ...caso, id: "M9-agente-es" }, "--otro"), /Caso M9/);
});

test("M9 consolida bloqueos sin navegador y rechaza planes con humo en modo local", t => {
  const base = mkdtempSync(join(tmpdir(), "wellmart-m9-"));
  t.after(() => rmSync(base, { recursive: true, force: true }));
  for (const [modo, total] of [["--sin-llm", 8], ["--completo", 9]]) {
    const corrida = "m9" + modo;
    preparar(corrida, modo, ["M9"], base);
    assert.equal(bloquearSinNavegador(corrida, "Unidad", base), total);
    const resultado = consolidar(corrida, base);
    assert.deepEqual(resultado.modulos.M9, { total, PASA: 0, FALLA: 0, BLOQUEADA: total });
    assert.ok(resultado.casos.every(c => c.captura === null && c.herramientaNavegador === "ninguna"));
  }
  const plan = preparar("alterado", "--sin-llm", ["M9"], base);
  plan.casos[0].id = "M9-humo-vivo";
  writeFileSync(join(base, "alterado", "plan.json"), JSON.stringify(plan));
  assert.throws(() => bloquearSinNavegador("alterado", "Unidad", base), /Caso M9/);
});
