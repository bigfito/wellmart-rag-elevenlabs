// El resumen solo cierra si cada trabajo terminó en success y cada total obligatorio es un
// entero positivo. La regla vive en el bloque `run` del job Resumen de ci.yml; este módulo la
// replica para el diagnóstico local y extrae ese bloque para que la prueba lo ejecute tal cual.
import { readFileSync } from "node:fs";

export const CLAVES = ["java", "node", "python", "documentos", "contratos"];
export const TOTALES = [
  "JAVA_CLASES",
  "JAVA_PRUEBAS",
  "NODE_LINUX_ARCHIVOS",
  "NODE_LINUX_CASOS",
  "NODE_WINDOWS_ARCHIVOS",
  "NODE_WINDOWS_CASOS",
  "PYTHON_CORPUS",
  "PYTHON_MIGRACION",
  "DOCUMENTOS",
];

export function revisarResumen(valores, totales = {}) {
  const problemas = [];
  for (const clave of CLAVES) {
    const valor = valores[clave] ?? "";
    if (valor !== "success") problemas.push(`${clave}=${valor || "(vacío)"}`);
  }
  for (const total of TOTALES) {
    const valor = totales[total] ?? "";
    if (!/^[1-9][0-9]*$/.test(valor)) problemas.push(`${total}=${valor || "(vacío)"}`);
  }
  return { ok: problemas.length === 0, problemas };
}

// Devuelve el guion del paso `run` del job Resumen, sin la sangría del YAML.
export function guionResumen(yaml) {
  const lineas = yaml.split(/\r?\n/);
  const inicio = lineas.findIndex((linea) => /^  resumen:\s*$/.test(linea));
  if (inicio < 0) throw new Error("ci.yml no tiene el job resumen");
  const run = lineas.findIndex((linea, indice) => indice > inicio && /^\s+run: \|\s*$/.test(linea));
  if (run < 0) throw new Error("el job resumen no tiene un paso run");
  const sangria = lineas[run + 1].match(/^\s*/)[0];
  const cuerpo = [];
  for (const linea of lineas.slice(run + 1)) {
    if (linea.trim() && !linea.startsWith(sangria)) break;
    cuerpo.push(linea.slice(sangria.length));
  }
  return `${cuerpo.join("\n").trimEnd()}\n`;
}

function principal() {
  const valores = Object.fromEntries(CLAVES.map((clave) => [clave, process.env[`RESULTADO_${clave.toUpperCase()}`] ?? ""]));
  const totales = Object.fromEntries(TOTALES.map((total) => [total, process.env[total] ?? ""]));
  const resultado = revisarResumen(valores, totales);
  for (const [clave, valor] of Object.entries({ ...valores, ...totales })) console.log(`${clave}=${valor || "(vacío)"}`);
  for (const problema of resultado.problemas) console.error(problema);
  process.exit(resultado.ok ? 0 : 1);
}

if (process.argv[1]?.endsWith("resumen.mjs")) {
  if (process.argv[2] === "--guion") process.stdout.write(guionResumen(readFileSync(process.argv[3] ?? ".github/workflows/ci.yml", "utf8")));
  else principal();
}
