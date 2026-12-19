import assert from "node:assert/strict";
import { mkdirSync, mkdtempSync, utimesSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import test from "node:test";
import { execFileSync } from "node:child_process";

import { contrastar, inventarioJava, leerInformes, principal, vigenciasDe } from "./exigir-surefire.mjs";

function repositorio(archivos) {
  const raiz = mkdtempSync(path.join(tmpdir(), "p06-surefire-"));
  execFileSync("git", ["init", "-q"], { cwd: raiz });
  for (const [nombre, contenido] of Object.entries(archivos)) {
    const destino = path.join(raiz, nombre);
    mkdirSync(path.dirname(destino), { recursive: true });
    writeFileSync(destino, contenido);
    execFileSync("git", ["add", "--", nombre], { cwd: raiz });
  }
  return raiz;
}

const CLASE = `package demo;\nimport org.junit.jupiter.api.Test;\nclass DemoTests { @Test void caso() {} }\n`;

test("el inventario ignora IT, auxiliares sin casos y archivos sin seguimiento", () => {
  const raiz = repositorio({
    "src/test/java/demo/DemoTests.java": CLASE,
    "src/test/java/demo/DemoIT.java": CLASE.replace("DemoTests", "DemoIT"),
    "src/test/java/demo/AyudaTests.java": "package demo;\nclass AyudaTests { void noEsPrueba() {} }\n",
  });
  writeFileSync(path.join(raiz, "src/test/java/demo/PrivadaTests.java"), CLASE.replace("DemoTests", "PrivadaTests"));
  const clases = inventarioJava(raiz);
  assert.deepEqual([...clases], ["demo.DemoTests"]);
});

test("una clase ausente falla aunque el total de pruebas parezca suficiente", () => {
  const esperado = new Set(["demo.UnoTests", "demo.DosTests"]);
  const informes = new Map([
    ["demo.UnoTests", { pruebas: 40, fallos: 0, errores: 0 }],
  ]);
  const resultado = contrastar(esperado, informes);
  assert.equal(resultado.ok, false);
  assert.match(resultado.problemas.join("\n"), /DosTests/);
  assert.equal(resultado.pruebas, 40);
});

test("TestDos.java entra en el inventario de Surefire", () => {
  const raiz = repositorio({
    "src/test/java/demo/TestDos.java": CLASE.replace("DemoTests", "TestDos"),
  });
  assert.deepEqual([...inventarioJava(raiz)], ["demo.TestDos"]);
});

test("un informe con fecha de 2000 queda fuera aunque el texto sea correcto", () => {
  const raiz = repositorio({ "src/test/java/demo/DemoTests.java": CLASE });
  const carpeta = path.join(raiz, "target", "surefire-reports");
  mkdirSync(carpeta, { recursive: true });
  const informe = path.join(carpeta, "demo.DemoTests.txt");
  writeFileSync(informe, "Tests run: 1, Failures: 0, Errors: 0, Skipped: 0\n");
  const antiguo = new Date("2000-01-01T00:00:00Z");
  utimesSync(informe, antiguo, antiguo);
  const esperado = inventarioJava(raiz);
  const vigencias = vigenciasDe(raiz, esperado, carpeta);
  assert.equal(vigencias.get("demo.DemoTests"), false);
  assert.match(contrastar(esperado, leerInformes(carpeta), vigencias).problemas.join("\n"), /vigente/);
});

test("una prueba omitida y un informe de 2000 no pertenecen a la corrida", () => {
  const esperado = new Set(["demo.UnoTests"]);
  const omitida = contrastar(esperado, new Map([
    ["demo.UnoTests", { pruebas: 2, fallos: 0, errores: 0, omitidas: 1 }],
  ]));
  assert.match(omitida.problemas.join("\n"), /omitidas/);
  const antiguo = contrastar(esperado, new Map([
    ["demo.UnoTests", { pruebas: 2, fallos: 0, errores: 0, omitidas: 0 }],
  ]), new Map([["demo.UnoTests", false]]));
  assert.match(antiguo.problemas.join("\n"), /vigente/);
});

test("fallos, errores, informe vacío y informe antiguo fallan", () => {
  const esperado = new Set(["demo.UnoTests"]);
  const informes = new Map([
    ["demo.UnoTests", { pruebas: 0, fallos: 1, errores: 2 }],
    ["demo.ViejaTests", { pruebas: 3, fallos: 0, errores: 0 }],
  ]);
  const texto = contrastar(esperado, informes).problemas.join("\n");
  assert.match(texto, /sin ejecutar/);
  assert.match(texto, /Fallos/);
  assert.match(texto, /Errores/);
  assert.match(texto, /antiguo/);
});

// Informe sintético de una clase: el .txt con los totales y el XML con el identificador.
function informe(carpeta, clase, invocacion, texto = "Tests run: 1, Failures: 0, Errors: 0, Skipped: 0\n") {
  mkdirSync(carpeta, { recursive: true });
  writeFileSync(path.join(carpeta, `${clase}.txt`), texto);
  const propiedad = invocacion === null ? "" : `<property name="ci.invocacion" value="${invocacion}"/>`;
  writeFileSync(path.join(carpeta, `TEST-${clase}.xml`), `<testsuite name="${clase}"><properties>${propiedad}</properties></testsuite>\n`);
}

// Doble de Maven sin capacidad operativa: escribe informes en target/surefire-reports y nada más.
function doble(raiz, cuerpo) {
  const ruta = path.join(raiz, "doble-maven.mjs");
  writeFileSync(ruta, [
    "import { mkdirSync, writeFileSync } from 'node:fs';",
    "const id = (process.argv.find((a) => a.startsWith('-Dci.invocacion=')) ?? '').split('=')[1];",
    "const carpeta = 'target/surefire-reports';",
    cuerpo,
  ].join("\n"));
  return ruta;
}

const ESCRIBE = [
  "mkdirSync(carpeta, { recursive: true });",
  "writeFileSync(`${carpeta}/demo.DemoTests.txt`, 'Tests run: 1, Failures: 0, Errors: 0, Skipped: 0\\n');",
  "writeFileSync(`${carpeta}/TEST-demo.DemoTests.xml`, `<testsuite><properties><property name=\"ci.invocacion\" value=\"${id}\"/></properties></testsuite>`);",
].join("\n");

function enRaiz(raiz, argv) {
  const anterior = process.cwd();
  process.chdir(raiz);
  try {
    return principal(argv, raiz);
  } finally {
    process.chdir(anterior);
  }
}

test("fuente de 2000 e informe correcto de 2001 sin la invocación vigente fallan", () => {
  const raiz = repositorio({ "src/test/java/demo/DemoTests.java": CLASE });
  const carpeta = path.join(raiz, "target", "surefire-reports");
  informe(carpeta, "demo.DemoTests", "corrida-anterior");
  utimesSync(path.join(raiz, "src/test/java/demo/DemoTests.java"), new Date("2000-01-01T00:00:00Z"), new Date("2000-01-01T00:00:00Z"));
  for (const nombre of ["demo.DemoTests.txt", "TEST-demo.DemoTests.xml"]) {
    utimesSync(path.join(carpeta, nombre), new Date("2001-01-01T00:00:00Z"), new Date("2001-01-01T00:00:00Z"));
  }
  assert.equal(enRaiz(raiz, []), 1);
  assert.equal(enRaiz(raiz, ["--invocacion", "corrida-vigente"]), 1);
  assert.equal(vigenciasDe(raiz, inventarioJava(raiz), carpeta, undefined, "corrida-vigente").get("demo.DemoTests"), false);
  assert.equal(enRaiz(raiz, ["--invocacion", "corrida-anterior"]), 0);
});

test("la invocación orquestada borra informes previos y exige los que genera", () => {
  const raiz = repositorio({ "src/test/java/demo/DemoTests.java": CLASE });
  const carpeta = path.join(raiz, "target", "surefire-reports");
  assert.equal(enRaiz(raiz, ["--", process.execPath, doble(raiz, ESCRIBE)]), 0);
  informe(carpeta, "demo.DemoTests", "corrida-anterior");
  assert.equal(enRaiz(raiz, ["--", process.execPath, doble(raiz, "")]), 1);
  informe(carpeta, "demo.DemoTests", "corrida-anterior");
  const otraInvocacion = ESCRIBE.replace('value="${id}"', 'value="otra"');
  assert.notEqual(otraInvocacion, ESCRIBE);
  assert.equal(enRaiz(raiz, ["--", process.execPath, doble(raiz, otraInvocacion)]), 1);
  assert.equal(enRaiz(raiz, ["--", process.execPath, doble(raiz, `${ESCRIBE}\nprocess.exit(3);`)]), 1);
});

test("un informe ajeno de otra invocación junto a uno vigente falla", () => {
  const raiz = repositorio({ "src/test/java/demo/DemoTests.java": CLASE });
  const otro = `${ESCRIBE}\nwriteFileSync(\`\${carpeta}/TEST-demo.ViejaTests.xml\`, '<testsuite><properties></properties></testsuite>');`;
  assert.equal(enRaiz(raiz, ["--", process.execPath, doble(raiz, otro)]), 1);
});
