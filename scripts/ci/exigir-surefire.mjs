// Contrasta el inventario de clases de prueba con los informes Surefire de esta corrida.
// Con `-- <orden Maven>` borra target/surefire-reports, lanza Maven con un identificador único
// (-Dci.invocacion=<uuid>) y solo acepta informes cuyo XML lleve ese identificador.
import { randomUUID } from "node:crypto";
import { existsSync, readdirSync, readFileSync, rmSync, statSync } from "node:fs";
import path from "node:path";
import { execFileSync, spawnSync } from "node:child_process";

export const PROPIEDAD = "ci.invocacion";

const ANOTACION = /@(?:Test|ParameterizedTest|TestFactory|RepeatedTest)\b/;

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

export function inventarioJava(raiz, seguidos = listarSeguidos(raiz)) {
  const clases = new Set();
  for (const ruta of seguidos) {
    if (!ruta.startsWith("src/test/java/") || !ruta.endsWith(".java")) continue;
    const nombre = path.posix.basename(ruta);
    if (/(?:IT|ITCase)\.java$/.test(nombre)) continue;
    const convencion = /^Test.+\.java$/.test(nombre) || /(?:Test|Tests|TestCase)\.java$/.test(nombre);
    if (!convencion) continue;
    const texto = readFileSync(path.join(raiz, ruta), "utf8");
    if (!ANOTACION.test(texto)) continue;
    const paquete = texto.match(/^package\s+([\w.]+)\s*;/m)?.[1];
    if (!paquete) continue;
    clases.add(`${paquete}.${nombre.replace(/\.java$/, "")}`);
  }
  return clases;
}

export function leerInformes(carpeta) {
  let nombres = [];
  try {
    nombres = readdirSync(carpeta).filter((nombre) => nombre.endsWith(".txt"));
  } catch {
    return null;
  }
  const informes = new Map();
  for (const nombre of nombres) {
    const texto = readFileSync(path.join(carpeta, nombre), "utf8");
    const resumen = texto.match(/Tests run:\s*(\d+),\s*Failures:\s*(\d+),\s*Errors:\s*(\d+)(?:,\s*Skipped:\s*(\d+))?/);
    if (!resumen) continue;
    const clase = nombre.slice(0, -4);
    informes.set(clase, {
      pruebas: Number(resumen[1]),
      fallos: Number(resumen[2]),
      errores: Number(resumen[3]),
      omitidas: Number(resumen[4] ?? 0),
    });
  }
  return informes;
}

export function contrastar(esperado, informes, vigencias = new Map()) {
  const problemas = [];
  if (!informes) {
    problemas.push("No existe el directorio de informes Surefire.");
    return { ok: false, problemas, pruebas: 0 };
  }
  let pruebas = 0;
  for (const clase of esperado) {
    const informe = informes.get(clase);
    if (!informe) {
      problemas.push(`Clase ausente en la corrida vigente: ${clase}`);
      continue;
    }
    if (vigencias.get(clase) === false) {
      problemas.push(`Informe ajeno a la invocación vigente: ${clase}`);
      continue;
    }
    const omitidas = informe.omitidas ?? 0;
    const ejecutadas = informe.pruebas - omitidas;
    pruebas += ejecutadas;
    if (informe.pruebas === 0 || ejecutadas <= 0) problemas.push(`Informe sin ejecutar: ${clase}`);
    if (omitidas > 0) problemas.push(`Informe con pruebas omitidas: ${clase}`);
    if (informe.fallos > 0) problemas.push(`Fallos en ${clase}: ${informe.fallos}`);
    if (informe.errores > 0) problemas.push(`Errores en ${clase}: ${informe.errores}`);
  }
  for (const [clase, informe] of informes) {
    if (clase.includes("$")) continue;
    if (!esperado.has(clase) && informe.pruebas > 0) {
      problemas.push(`Informe antiguo o ajeno: ${clase}`);
    }
  }
  if (esperado.size === 0 || pruebas === 0) problemas.push("La corrida no ejecutó pruebas obligatorias.");
  return { ok: problemas.length === 0, problemas, pruebas, clases: esperado.size };
}

// Valor de ci.invocacion en el XML de la clase, o null si falta el XML o la propiedad.
export function invocacionDe(carpeta, clase) {
  try {
    const xml = readFileSync(path.join(carpeta, `TEST-${clase}.xml`), "utf8");
    return xml.match(/<property\s+name="ci\.invocacion"\s+value="([^"]*)"/)?.[1] ?? null;
  } catch {
    return null;
  }
}

// Sin `invocacion` conserva la regla de R2 (informe no anterior a su fuente). Con ella, además,
// el XML de la clase tiene que llevar el identificador de la invocación vigente.
export function vigenciasDe(raiz, esperado, carpeta, seguidos = listarSeguidos(raiz), invocacion = null) {
  const vigencias = new Map();
  for (const clase of esperado) {
    const informe = path.join(carpeta, `${clase}.txt`);
    const partes = clase.split(".");
    const fuente = seguidos.find((ruta) => ruta.endsWith(`/${partes.at(-1)}.java`) && ruta.includes(partes.slice(0, -1).join("/")));
    if (!fuente) {
      vigencias.set(clase, false);
      continue;
    }
    try {
      const fechada = statSync(informe).mtimeMs >= statSync(path.join(raiz, fuente)).mtimeMs;
      vigencias.set(clase, fechada && (invocacion === null || invocacionDe(carpeta, clase) === invocacion));
    } catch {
      vigencias.set(clase, false);
    }
  }
  return vigencias;
}

// Los informes de otra invocación que no corresponden a una clase esperada también se rechazan.
export function ajenosDe(carpeta, esperado, invocacion) {
  let nombres = [];
  try {
    nombres = readdirSync(carpeta).filter((nombre) => /^TEST-.+\.xml$/.test(nombre));
  } catch {
    return [];
  }
  return nombres
    .map((nombre) => nombre.slice(5, -4))
    .filter((clase) => !esperado.has(clase) && !clase.includes("$") && invocacionDe(carpeta, clase) !== invocacion);
}

function lanzar(orden, argumentos) {
  const windows = process.platform === "win32" && /\.(?:cmd|bat)$/i.test(orden);
  const citar = (valor) => (/[\s"]/.test(valor) ? `"${valor.replaceAll('"', '\\"')}"` : valor);
  // La salida de Maven va a stderr: stdout queda para la línea de totales que lee el workflow.
  const ejecucion = windows
    ? spawnSync([orden, ...argumentos].map(citar).join(" "), { shell: true, stdio: ["inherit", 2, 2] })
    : spawnSync(orden, argumentos, { stdio: ["inherit", 2, 2] });
  if (ejecucion.error) console.error(`No se pudo lanzar ${orden}: ${ejecucion.error.message}`);
  return ejecucion.status ?? 1;
}

export function principal(argv = process.argv.slice(2), raiz = process.cwd()) {
  const carpeta = path.join(raiz, "target", "surefire-reports");
  const separador = argv.indexOf("--");
  let invocacion = argv.includes("--invocacion") ? argv[argv.indexOf("--invocacion") + 1] : null;
  const problemasPrevios = [];
  if (separador >= 0) {
    const [orden, ...argumentos] = argv.slice(separador + 1);
    invocacion = randomUUID();
    rmSync(carpeta, { recursive: true, force: true });
    const codigo = orden ? lanzar(orden, [...argumentos, `-D${PROPIEDAD}=${invocacion}`]) : 1;
    if (codigo !== 0) problemasPrevios.push(`La orden Maven terminó con código ${codigo}.`);
    if (!existsSync(carpeta)) problemasPrevios.push("La invocación no generó target/surefire-reports.");
  }
  if (!invocacion) {
    console.log("Surefire: clases=0 pruebas=0");
    console.error("Falta la invocación vigente: usa `-- <orden Maven>` o `--invocacion <id>`.");
    return 1;
  }
  const esperado = inventarioJava(raiz);
  const informes = leerInformes(carpeta);
  const resultado = contrastar(esperado, informes, vigenciasDe(raiz, esperado, carpeta, listarSeguidos(raiz), invocacion));
  const problemas = [...problemasPrevios, ...resultado.problemas];
  for (const clase of ajenosDe(carpeta, esperado, invocacion)) problemas.push(`Informe ajeno a la invocación vigente: ${clase}`);
  console.log(`Surefire: clases=${resultado.clases ?? 0} pruebas=${resultado.pruebas}`);
  for (const problema of problemas) console.error(problema);
  return problemas.length === 0 ? 0 : 1;
}

if (process.argv[1]?.endsWith("exigir-surefire.mjs")) process.exitCode = principal();
