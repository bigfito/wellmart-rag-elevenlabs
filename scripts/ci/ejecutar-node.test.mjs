import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { mkdtempSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

import {
  ejecutarArchivo,
  inventarioCompleto,
  inventarioNode,
  listarSeguidos,
  particionar,
  requiereWindows,
  resultadoDeEventos,
  revisar,
} from "./ejecutar-node.mjs";

const script = fileURLToPath(new URL("./ejecutar-node.mjs", import.meta.url));

// Inventario temporal: `git init` y `git add` en una carpeta propia, sin commits.
function repositorio(archivos, sinSeguir = {}) {
  const raiz = mkdtempSync(path.join(tmpdir(), "p06-node-"));
  execFileSync("git", ["init", "-q"], { cwd: raiz });
  for (const [nombre, contenido] of Object.entries(archivos)) {
    const destino = path.join(raiz, nombre);
    mkdirSync(path.dirname(destino), { recursive: true });
    writeFileSync(destino, contenido);
    execFileSync("git", ["add", "--", nombre], { cwd: raiz });
  }
  for (const [nombre, contenido] of Object.entries(sinSeguir)) {
    const destino = path.join(raiz, nombre);
    mkdirSync(path.dirname(destino), { recursive: true });
    writeFileSync(destino, contenido);
  }
  return raiz;
}

// El proceso hijo no debe heredar el contexto del ejecutor de pruebas que corre este archivo.
function ejecutarScript(raiz) {
  const entorno = { ...process.env };
  delete entorno.NODE_TEST_CONTEXT;
  const resultado = spawnSync(process.execPath, [script], { cwd: raiz, encoding: "utf8", env: entorno });
  return { status: resultado.status, salida: `${resultado.stdout}\n${resultado.stderr}` };
}

const CASO = "import test from 'node:test';\ntest('ok', () => {});\n";

test("un archivo sin seguimiento no completa el inventario", () => {
  const raiz = repositorio(
    { "src/ok.test.js": CASO },
    { "src/privado.test.js": "import test from 'node:test'; test('no', () => { throw new Error('x'); });\n" },
  );
  assert.deepEqual(inventarioNode(listarSeguidos(raiz)), ["src/ok.test.js"]);
});

test("un archivo correcto no oculta otro vacío, omitido o fallido", () => {
  const inventario = ["src/ok.test.js", "src/vacio.test.js", "src/malo.test.js"];
  const resultado = revisar({
    inventario,
    resultados: [
      { archivo: "src/ok.test.js", pruebas: 2, fallos: 0, codigo: 0, vacio: false },
      { archivo: "src/vacio.test.js", pruebas: 0, fallos: 1, codigo: 1, vacio: true },
    ],
  });
  const texto = resultado.problemas.join("\n");
  assert.match(texto, /vacío/);
  assert.match(texto, /omitido: src\/malo\.test\.js/);
  assert.equal(resultado.pruebas, 2);
});

test("un caso omitido no cuenta como ejecución", () => {
  const omitido = revisar({
    inventario: ["src/ok.test.js"],
    resultados: [{ archivo: "src/ok.test.js", pruebas: 1, ejecutadas: 1, omitidas: 1, fallos: 0, codigo: 0, vacio: false }],
  });
  assert.match(omitido.problemas.join("\n"), /omitidos/);
});

test("la ausencia total de archivos falla", () => {
  const resultado = revisar({ inventario: [], resultados: [] });
  assert.equal(resultado.ok, false);
  assert.match(resultado.problemas.join("\n"), /inventario/);
});

test("las dos plataformas son disjuntas y su unión es el inventario descubierto", () => {
  const raiz = process.cwd();
  const inventario = inventarioCompleto(raiz);
  const leer = (archivo) => readFileSync(path.join(raiz, archivo), "utf8");
  const { linux, windows } = particionar(inventario, leer);
  assert.equal(linux.filter((archivo) => windows.includes(archivo)).length, 0);
  assert.deepEqual([...linux, ...windows].sort(), inventario);
  for (const archivo of windows) assert.equal(requiereWindows(leer(archivo)), true, archivo);
  for (const archivo of linux) assert.equal(requiereWindows(leer(archivo)), false, archivo);
});

// Los nombres se arman por partes para que este archivo siga en la partición de Linux.
const POWERSHELL = ["power", "shell"].join("");
const PWSH = ["pw", "sh"].join("");

test("una suite futura entra en la partición sin tocar esta prueba", () => {
  const base = {
    "src/test/js/chat.test.js": CASO,
    "scripts/ci/contratos.test.mjs": `import { spawnSync } from 'node:child_process';\nspawnSync('${POWERSHELL}');\n`,
  };
  for (const extra of [{}, { "src/test/js/nuevo.test.js": CASO }, { "otra/ventana.test.mjs": `spawnSync('${PWSH}');\n` }]) {
    const raiz = repositorio({ ...base, ...extra });
    const inventario = inventarioCompleto(raiz);
    const { linux, windows } = particionar(inventario, (archivo) => readFileSync(path.join(raiz, archivo), "utf8"));
    assert.deepEqual([...linux, ...windows].sort(), inventario);
    assert.equal(linux.length + windows.length, Object.keys({ ...base, ...extra }).length);
  }
});

test("una alta sin seguimiento en scripts/ci no entra y el proceso falla sin pruebas rastreadas", () => {
  const raiz = repositorio(
    { "src/ok.test.js": CASO },
    { "src/privado.test.js": CASO, "scripts/ci/extra.test.mjs": CASO },
  );
  assert.deepEqual(inventarioCompleto(raiz), ["src/ok.test.js"]);
  const vacio = repositorio({ "README.md": "# Base\n" }, { "scripts/ci/local.test.mjs": CASO });
  const corrida = ejecutarScript(vacio);
  assert.equal(corrida.status, 1, corrida.salida);
  assert.match(corrida.salida, /archivos=0 casos=0/);
});

test("un archivo que no registra casos falla aunque node:test lo presente como aprobado", async () => {
  const raiz = repositorio({
    "a.test.mjs": CASO,
    "b.test.mjs": "import test from 'node:test';\nif (false) test('n', () => {});\n",
  });
  const lleno = await ejecutarArchivo(raiz, "a.test.mjs");
  assert.equal(lleno.ejecutadas, 1);
  assert.equal(lleno.vacio, false);
  const vacio = await ejecutarArchivo(raiz, "b.test.mjs");
  assert.equal(vacio.vacio, true);
  assert.equal(vacio.ejecutadas, 0);
  const revision = revisar({ inventario: ["a.test.mjs", "b.test.mjs"], resultados: [lleno, vacio] });
  assert.equal(revision.ok, false);
  assert.match(revision.problemas.join("\n"), /vacío: b\.test\.mjs/);
  const corrida = ejecutarScript(raiz);
  assert.equal(corrida.status, 1, corrida.salida);
  assert.match(corrida.salida, /archivos=2 casos=1/);
});

test("skip, todo y un caso fallido se leen del resumen estructurado", async () => {
  const raiz = repositorio({
    "omite.test.mjs": "import test from 'node:test';\ntest('a', () => {});\ntest('b', { skip: true }, () => {});\n",
    "pendiente.test.mjs": "import test from 'node:test';\ntest('a', () => {});\ntest.todo('b');\n",
    "falla.test.mjs": "import test from 'node:test';\ntest('a', () => {});\ntest('b', () => { throw new Error('sintetico'); });\n",
  });
  const omite = await ejecutarArchivo(raiz, "omite.test.mjs");
  assert.deepEqual([omite.ejecutadas, omite.omitidas], [1, 1]);
  const pendiente = await ejecutarArchivo(raiz, "pendiente.test.mjs");
  assert.deepEqual([pendiente.ejecutadas, pendiente.omitidas], [1, 1]);
  const falla = await ejecutarArchivo(raiz, "falla.test.mjs");
  assert.deepEqual([falla.ejecutadas, falla.fallos, falla.codigo], [2, 1, 1]);
});

test("el evento sintético del archivo no cuenta como caso", () => {
  const sintetico = resultadoDeEventos("b.test.mjs", [
    { type: "test:pass", data: { name: "b.test.mjs", nesting: 0, details: { type: "test" } } },
    { type: "test:summary", data: { counts: { tests: 1, passed: 1, failed: 0, skipped: 0, todo: 0, cancelled: 0 }, success: true } },
  ]);
  assert.equal(sintetico.vacio, true);
  assert.equal(sintetico.ejecutadas, 0);
});

test("la partición sintética manda a Windows solo lo que invoca PowerShell", () => {
  const contenidos = { "a.test.mjs": CASO, "b.test.mjs": `spawnSync('${POWERSHELL}');\n`, "c.test.mjs": `// ${PWSH}\n${CASO}` };
  const { linux, windows } = particionar(Object.keys(contenidos), (archivo) => contenidos[archivo]);
  assert.deepEqual(linux, ["a.test.mjs", "c.test.mjs"]);
  assert.deepEqual(windows, ["b.test.mjs"]);
});

test("un alias de node:test vale por lo que registra y ejecuta, no por su nombre", () => {
  const archivos = {
    "alias.test.mjs": "import prueba from 'node:test';\nprueba('caso con alias', () => {});\n",
    "nombrado.test.mjs": "import { test as caso } from 'node:test';\ncaso('caso nombrado', () => {});\n",
    "requerido.test.cjs": "const verificar = require('node:test');\nverificar('caso requerido', () => {});\n",
  };
  const raiz = repositorio(archivos);
  for (const archivo of Object.keys(archivos)) {
    const resultado = ejecutarArchivo(raiz, archivo);
    assert.deepEqual([resultado.ejecutadas, resultado.vacio, resultado.codigo], [1, false, 0], archivo);
  }
  const corrida = ejecutarScript(raiz);
  assert.equal(corrida.status, 0, corrida.salida);
  assert.match(corrida.salida, /archivos=3 casos=3/);
});

test("vacío, comentario, código inerte, alias omitido y alias fallido siguen fallando por ejecución", () => {
  const archivos = {
    "vacio.test.mjs": "",
    "comentario.test.mjs": "// test('falso', () => {})\n",
    "inerte.test.mjs": "import prueba from 'node:test';\nconst nada = prueba.name;\n",
    "omitido.test.mjs": "import prueba from 'node:test';\nprueba('a', () => {});\nprueba('b', { skip: true }, () => {});\n",
    "fallido.test.mjs": "import prueba from 'node:test';\nprueba('a', () => { throw new Error('sintetico'); });\n",
  };
  const raiz = repositorio(archivos);
  const resultados = Object.keys(archivos).map((archivo) => ejecutarArchivo(raiz, archivo));
  const revision = revisar({ inventario: Object.keys(archivos), resultados });
  const texto = revision.problemas.join("\n");
  for (const archivo of ["vacio", "comentario", "inerte"]) assert.match(texto, new RegExp(`vacío: ${archivo}\\.test\\.mjs`));
  assert.match(texto, /omitidos: omitido\.test\.mjs/);
  assert.match(texto, /fallido: fallido\.test\.mjs/);
  assert.equal(ejecutarScript(raiz).status, 1);
});
