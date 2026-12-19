// Ejecuta cada prueba Node seguida por Git y no deja que un archivo tape a otro.
// El inventario sale solo de `git ls-files`: un archivo sin seguimiento nunca entra.
// Los casos se acreditan con el resumen estructurado que node:test emite por archivo.
import { execFileSync, spawnSync } from "node:child_process";
import { readFileSync } from "node:fs";
import path from "node:path";
import { run } from "node:test";
import { fileURLToPath } from "node:url";

function normalizar(ruta) {
  return ruta.replaceAll("\\", "/");
}

export function listarSeguidos(raiz) {
  return execFileSync("git", ["-c", "core.quotepath=false", "ls-files", "-z"], {
    cwd: raiz,
    encoding: "buffer",
    maxBuffer: 32 * 1024 * 1024,
  }).toString("utf8").split("\0").filter(Boolean).map(normalizar);
}

const PATRON_NODE = /(?:^|\/)[^/]+\.(?:test\.(?:js|cjs|mjs)|spec\.js)$/;

export function inventarioNode(seguidos) {
  return seguidos.filter((ruta) => PATRON_NODE.test(ruta));
}

// Conserva el nombre de R2, pero ya no mira el disco: es el inventario de Git, ordenado.
export function inventarioCompleto(raiz, seguidos = listarSeguidos(raiz)) {
  return [...new Set(inventarioNode(seguidos))].sort();
}

export function sinComentarios(texto) {
  return texto.replace(/\/\*[\s\S]*?\*\//g, "").replace(/(^|[^:"'])\/\/.*$/gm, "$1");
}

export function requiereWindows(texto) {
  return /\b(?:powershell|pwsh)(?:\.exe)?\b/.test(sinComentarios(texto));
}

// Parte el inventario en dos listas disjuntas cuya unión es el inventario completo.
export function particionar(inventario, leer) {
  const linux = [];
  const windows = [];
  for (const archivo of inventario) (requiereWindows(leer(archivo)) ? windows : linux).push(archivo);
  return { linux, windows };
}

// Traduce los eventos de node:test de un archivo. Con aislamiento por proceso, el hijo emite un
// test:summary con `file`. Un archivo que no registra ningún caso no lo emite, y node:test lo
// presenta como una sola prueba aprobada con el nombre del archivo: esa prueba no es un caso.
export function resultadoDeEventos(archivo, eventos) {
  const resumenes = eventos.filter((evento) => evento.type === "test:summary");
  const propio = resumenes.find((evento) => evento.data?.file);
  const total = resumenes.find((evento) => !evento.data?.file) ?? propio;
  const cuentas = propio?.data?.counts;
  const registradas = cuentas?.tests ?? 0;
  const ejecutadas = cuentas ? cuentas.passed + cuentas.failed : 0;
  const omitidas = cuentas ? cuentas.skipped + cuentas.todo : 0;
  const canceladas = cuentas?.cancelled ?? 0;
  const fallos = (cuentas?.failed ?? total?.data?.counts?.failed ?? 0) + canceladas;
  const exito = total?.data?.success === true && (!propio || propio.data.success === true);
  return {
    archivo,
    registradas,
    pruebas: ejecutadas,
    ejecutadas,
    omitidas,
    fallos,
    codigo: exito ? 0 : 1,
    vacio: !propio || registradas === 0,
  };
}

export function revisar({ inventario, resultados }) {
  const problemas = [];
  const vistos = new Set();
  let pruebas = 0;
  if (inventario.length === 0) problemas.push("No hay pruebas Node en el inventario de Git.");
  for (const resultado of resultados) {
    vistos.add(resultado.archivo);
    const ejecutadas = resultado.ejecutadas ?? resultado.pruebas;
    pruebas += ejecutadas;
    if (resultado.vacio || ejecutadas === 0) problemas.push(`Archivo vacío: ${resultado.archivo}`);
    if ((resultado.omitidas ?? 0) > 0) problemas.push(`Archivo con casos omitidos: ${resultado.archivo}`);
    if (resultado.fallos > 0 || resultado.codigo !== 0) problemas.push(`Archivo fallido: ${resultado.archivo}`);
  }
  for (const archivo of inventario) {
    if (!vistos.has(archivo)) problemas.push(`Archivo omitido: ${archivo}`);
  }
  return { ok: problemas.length === 0, problemas, pruebas };
}

// Corre un archivo con run() de node:test y devuelve sus eventos traducidos.
async function eventosDeArchivo(raiz, archivo) {
  const eventos = [];
  const flujo = run({ files: [path.join(raiz, archivo)], cwd: raiz, concurrency: false, isolation: "process" });
  for await (const evento of flujo) {
    eventos.push(evento);
    if (evento.type === "test:fail" && evento.data?.details?.type !== "suite") {
      const error = evento.data.details?.error;
      console.error(`  fallo en ${archivo}: ${evento.data.name}: ${error?.cause?.message ?? error?.message ?? ""}`);
    }
  }
  return resultadoDeEventos(archivo, eventos);
}

const MARCA = "RESULTADO-NODE ";

// Cada archivo corre en un proceso limpio, sin el contexto de un ejecutor de pruebas que lo
// contenga: dentro de una prueba, run() no lanza los hijos y el resumen por archivo no llega.
// No hay filtro textual previo: un archivo vale por los casos que registra y ejecuta, con
// cualquier nombre local para la función de node:test. Vacío, comentario o código inerte no
// registran casos y fallan por el resumen.
export function ejecutarArchivo(raiz, archivo) {
  const entorno = { ...process.env };
  delete entorno.NODE_TEST_CONTEXT;
  const hijo = spawnSync(process.execPath, [fileURLToPath(import.meta.url), "--un-archivo", archivo], {
    cwd: raiz,
    env: entorno,
    encoding: "utf8",
    maxBuffer: 64 * 1024 * 1024,
  });
  if (hijo.stderr) process.stderr.write(hijo.stderr);
  const linea = (hijo.stdout ?? "").split(/\r?\n/).find((texto) => texto.startsWith(MARCA));
  if (!linea) {
    return { archivo, registradas: 0, pruebas: 0, ejecutadas: 0, omitidas: 0, fallos: 1, codigo: hijo.status || 1, vacio: true };
  }
  return JSON.parse(linea.slice(MARCA.length));
}

async function principal() {
  if (process.argv.includes("--un-archivo")) {
    const archivo = process.argv[process.argv.indexOf("--un-archivo") + 1];
    console.log(MARCA + JSON.stringify(await eventosDeArchivo(process.cwd(), archivo)));
    return;
  }
  const raiz = process.cwd();
  const plataforma = process.argv.includes("--plataforma")
    ? process.argv[process.argv.indexOf("--plataforma") + 1]
    : process.platform === "win32" ? "todas" : "linux";
  const completo = inventarioCompleto(raiz);
  const { linux, windows } = particionar(completo, (archivo) => readFileSync(path.join(raiz, archivo), "utf8"));
  const inventario = plataforma === "windows" ? windows : plataforma === "linux" ? linux : completo;
  const resultados = [];
  for (const archivo of inventario) resultados.push(ejecutarArchivo(raiz, archivo));
  const revision = revisar({ inventario, resultados });
  console.log(`Pruebas Node: archivos=${inventario.length} casos=${revision.pruebas}`);
  for (const problema of revision.problemas) console.error(problema);
  process.exitCode = revision.ok ? 0 : 1;
}

if (process.argv[1]?.endsWith("ejecutar-node.mjs")) await principal();
