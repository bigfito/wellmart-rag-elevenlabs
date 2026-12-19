// Comprueba cada familia Python y no acepta un éxito que dejó archivos fuera.
import { spawnSync, execFileSync } from "node:child_process";

export const GRUPOS = {
  corpus: "knowledge-base/carga/tests",
  migracion: "migration/tests",
};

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

export function archivosDelGrupo(seguidos, grupo) {
  const prefijo = `${GRUPOS[grupo]}/`;
  return seguidos.filter((ruta) => ruta.startsWith(prefijo) && /\/test_[^/]+\.py$/.test(ruta));
}

function mencionaExacta(salida, modulo) {
  return new RegExp(`(^|[^A-Za-z0-9_])${modulo}(?![A-Za-z0-9_])`, "m").test(salida);
}

export function revisarGrupo({ grupo, archivos, salida, codigo }) {
  const problemas = [];
  const ejecutados = salida.match(/^Ran (\d+) tests?/m);
  const ran = ejecutados ? Number(ejecutados[1]) : 0;
  const hayOmision = /skipped=/i.test(salida) || /\.\.\. skipped\b/i.test(salida);
  if (archivos.length === 0 || ran === 0) problemas.push(`${grupo}: descubrimiento vacío o suite ausente`);
  if (hayOmision) problemas.push(`${grupo}: pruebas omitidas`);
  if (codigo !== 0) problemas.push(`${grupo}: código ${codigo}`);
  for (const archivo of archivos) {
    const modulo = archivo.split("/").pop().replace(/\.py$/, "");
    if (!mencionaExacta(salida, modulo)) problemas.push(`${grupo}: omisión obligatoria ${archivo}`);
  }
  return { ok: problemas.length === 0, problemas, pruebas: hayOmision ? 0 : ran };
}

function ejecutar(raiz, grupo, python) {
  const archivos = archivosDelGrupo(listarSeguidos(raiz), grupo);
  let codigo = archivos.length === 0 ? 5 : 0;
  let pruebas = 0;
  const problemas = [];
  for (const archivo of archivos) {
    const ejecucion = spawnSync(python, ["-B", "-m", "unittest", "-v", archivo], { cwd: raiz, encoding: "utf8" });
    const parcial = `${ejecucion.stdout ?? ""}\n${ejecucion.stderr ?? ""}`;
    const pieza = revisarGrupo({ grupo, archivos: [archivo], salida: parcial, codigo: ejecucion.status ?? 1 });
    problemas.push(...pieza.problemas);
    if ((ejecucion.status ?? 1) !== 0) codigo = ejecucion.status ?? 1;
    pruebas += pieza.pruebas;
  }
  if (archivos.length === 0) problemas.push(`${grupo}: descubrimiento vacío o suite ausente`);
  return { ok: problemas.length === 0 && codigo === 0, problemas, pruebas };
}

function principal() {
  const grupo = process.argv[2];
  const python = process.argv[3] ?? "python";
  if (!GRUPOS[grupo]) {
    console.error("Uso: ejecutar-python.mjs corpus|migracion [python]");
    process.exit(2);
  }
  const resultado = ejecutar(process.cwd(), grupo, python);
  console.log(`${grupo}: pruebas=${resultado.pruebas}`);
  for (const problema of resultado.problemas) console.error(problema);
  process.exit(resultado.ok ? 0 : 1);
}

if (process.argv[1]?.endsWith("ejecutar-python.mjs")) principal();
