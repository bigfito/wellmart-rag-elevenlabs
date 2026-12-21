import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdtempSync, mkdirSync, unlinkSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import test from "node:test";

import { anclaDe, verificar } from "./verificar-enlaces.mjs";

// Historia pública local: el commit que ya tiene el checkout que corre estas pruebas.
function historiaPublica() {
  const leer = (argumentos) => execFileSync("git", argumentos, { cwd: process.cwd(), encoding: "utf8" }).trim();
  return { objetos: leer(["rev-parse", "--path-format=absolute", "--git-path", "objects"]), sha: leer(["rev-parse", "HEAD"]) };
}

// Inventario temporal: `git init` y `git add`, sin commits. Con `historia`, la copia lee los
// objetos del checkout por `alternates` y `main` apunta a su commit; no se crea ningún commit.
function repositorio(archivos, sinSeguir = {}, historia = null) {
  const raiz = mkdtempSync(path.join(tmpdir(), "p06-enlaces-"));
  execFileSync("git", ["init", "-q", "-b", "main"], { cwd: raiz });
  if (historia) {
    writeFileSync(path.join(raiz, ".git", "objects", "info", "alternates"), `${historia.objetos}\n`);
    execFileSync("git", ["update-ref", "refs/heads/main", historia.sha], { cwd: raiz });
  }
  for (const [nombre, contenido] of Object.entries(archivos)) {
    const destino = path.join(raiz, nombre);
    mkdirSync(path.dirname(destino), { recursive: true });
    writeFileSync(destino, contenido);
  }
  if (Object.keys(archivos).length) execFileSync("git", ["add", "--", ...Object.keys(archivos)], { cwd: raiz });
  for (const [nombre, contenido] of Object.entries(sinSeguir)) {
    const destino = path.join(raiz, nombre);
    mkdirSync(path.dirname(destino), { recursive: true });
    writeFileSync(destino, contenido);
  }
  return raiz;
}

test("la ancla conserva la eñe, las tildes y el emoji de los títulos", () => {
  assert.equal(anclaDe("Operación y diseño"), "operación-y-diseño");
  assert.equal(anclaDe("🏗️ Arquitectura"), "️-arquitectura");
  assert.equal(anclaDe("🧠 Memoria"), "-memoria");
});

test("dos y tres encabezados iguales apuntan a los destinos numerados", () => {
  const raiz = repositorio({
    "README.md": [
      "### 🧠 Memoria",
      "### 🧠 Memoria",
      "### 🧠 Memoria",
      "",
      "[primera](#-memoria)",
      "[segunda](#-memoria-1)",
      "[tercera](#-memoria-2)",
    ].join("\n"),
  });
  const resultado = verificar(raiz);
  assert.equal(resultado.ok, true, resultado.problemas.join("\n"));
});

test("un nombre HTML válido pasa y dos iguales fallan", () => {
  const valida = repositorio({
    "docs/Nota.md": "<a name=\"indice\"></a>\n\n[ir](#indice)\n",
  });
  assert.equal(verificar(valida).ok, true, verificar(valida).problemas.join("\n"));
  const duplicada = repositorio({
    "docs/Nota.md": "<a name=\"indice\"></a>\n<a name=\"indice\"></a>\n",
  });
  assert.match(verificar(duplicada).problemas.join("\n"), /explícita repetida/);
});

test("un título que empieza por ele no se trata como rango de líneas", () => {
  const raiz = repositorio({ "docs/Nota.md": "# Lista\n\n[ir](#lista)\n" });
  const resultado = verificar(raiz);
  assert.equal(resultado.ok, true, resultado.problemas.join("\n"));
});

test("la secuencia X, X-1, X conserva el destino x-2", () => {
  const raiz = repositorio({
    "docs/Nota.md": "# X\n# X-1\n# X\n\n[tercera](#x-2)\n",
  });
  assert.equal(verificar(raiz).ok, true, verificar(raiz).problemas.join("\n"));
});

test("una ancla inexistente y un enlace roto fallan por separado", () => {
  const ancla = verificar(repositorio({ "docs/Nota.md": "# Título\n\n[no](#ausente)\n" }));
  assert.match(ancla.problemas.join("\n"), /ancla ausente #ausente/);
  const roto = verificar(repositorio({ "docs/Nota.md": "[no](no-existe.md)\n" }));
  assert.match(roto.problemas.join("\n"), /no-existe\.md/);
});

test("la mayúscula, el archivo ausente y un privado en scripts/ci no tapan el enlace", () => {
  const raiz = repositorio(
    { "docs/Indice.md": "[mal](guia.md)\n[ajeno](../scripts/ci/nota.md)\n", "docs/Guia.md": "# Guía\n" },
    { "scripts/ci/nota.md": "# Ajeno\n", ".env": "NO=1" },
  );
  const texto = verificar(raiz).problemas.join("\n");
  assert.match(texto, /guia\.md/);
  assert.match(texto, /scripts\/ci\/nota\.md/);
});

test("una imagen con espacios se acepta y un directorio no", () => {
  const espacios = repositorio({
    "docs/Nota.md": "![Marca](mi%20marca.png)\n",
    "docs/mi marca.png": "png",
  });
  assert.equal(verificar(espacios).ok, true, verificar(espacios).problemas.join("\n"));
  const directorio = repositorio({
    "docs/Nota.md": "![Carpeta](img)\n",
    "docs/img/real.png": "png",
  });
  assert.match(verificar(directorio).problemas.join("\n"), /imagen/);
});

test("un enlace relativo no salta a la raíz y uno absoluto sí", () => {
  const relativo = verificar(repositorio({
    "docs/x.md": "[x](README.md)\n",
    "README.md": "# Inicio\n",
  }));
  assert.equal(relativo.ok, false);
  const absoluto = verificar(repositorio({
    "docs/x.md": "[x](/README.md#título)\n",
    "docs/README.md": "# Otra\n",
    "README.md": "# Título\n",
  }));
  assert.equal(absoluto.ok, true, absoluto.problemas.join("\n"));
});

test("el espacio entre ángulos, el LF final y el archivo borrado se distinguen", () => {
  const espacios = verificar(repositorio({
    "docs/Nota.md": "[x](<con espacio.md>)\n",
    "docs/con espacio.md": "# Título\n",
  }));
  assert.equal(espacios.ok, true, espacios.problemas.join("\n"));
  const rango = verificar(repositorio({ "README.md": "[x](README.md#L1-L)\n# Título\n" }));
  assert.equal(rango.ok, false);
  const raiz = repositorio({ "README.md": "# Título\n" });
  unlinkSync(path.join(raiz, "README.md"));
  assert.equal(verificar(raiz).ok, false);
});

test("blob/main comprueba el checkout rastreado y un commit fijo conserva su revisión", () => {
  const historia = historiaPublica();
  const pom = execFileSync("git", ["show", `${historia.sha}:pom.xml`], { cwd: process.cwd(), encoding: "utf8" });
  const fuera = pom.replace(/\n$/, "").split("\n").length + 5;
  const raiz = repositorio({
    "docs/Nota.md": [
      "[nueva](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/Nueva.en.md#overview)",
      "[ancla](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/Nueva.en.md#missing)",
      "[falta](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/No.md)",
      `[linea](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/${historia.sha}/pom.xml#L1)`,
      `[fuera](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/${historia.sha}/pom.xml#L${fuera})`,
      `[ancla](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/${historia.sha}/pom.xml#no-existe-esta-ancla)`,
      `[dir](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/${historia.sha}/src)`,
    ].join("\n"),
    "docs/Nueva.en.md": "# Overview\n",
  }, { "docs/No.md": "# Sin seguimiento\n" }, historia);
  const texto = verificar(raiz).problemas.join("\n");
  assert.doesNotMatch(texto, /#overview/);
  assert.match(texto, /ancla ausente main:docs\/Nueva\.en\.md#missing/);
  assert.match(texto, /no está en main docs\/No\.md/);
  assert.match(texto, new RegExp(`líneas ${fuera}-${fuera}`));
  assert.match(texto, /no-existe-esta-ancla/);
  assert.match(texto, /no es un archivo/);
  assert.doesNotMatch(texto, /líneas 1-1/);
});

test("sin la historia local, un commit fijo es falta de evidencia y no un aprobado", () => {
  const { sha } = historiaPublica();
  const raiz = repositorio({ "docs/Nota.md": `[x](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/${sha}/pom.xml#L1)\n` });
  assert.match(verificar(raiz).problemas.join("\n"), /sin evidencia local/);
});

test("un archivo mayor a 1 MB en blob/main se valida sin desbordar maxBuffer", () => {
  const raiz = repositorio({
    "docs/grande.html": `${"a".repeat(1200 * 1024)}\n`,
    "wiki/Demo.md": "[diagrama](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/grande.html)\n",
  });
  execFileSync("git", ["-c", "user.name=CI", "-c", "user.email=ci@example.com", "commit", "-q", "-m", "grande"], { cwd: raiz });
  const resultado = verificar(raiz);
  assert.equal(resultado.ok, true, resultado.problemas.join("\n"));
});
