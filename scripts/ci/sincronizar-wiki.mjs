// Sincroniza el directorio wiki/ del repositorio hacia un checkout de <repo>.wiki.git.
// Reescribe los enlaces internos [texto](Pagina.md#ancla) a [texto](Pagina#ancla) para GitHub Wiki,
// sin tocar bloques de código ni URLs externas.
import { mkdirSync, readdirSync, readFileSync, unlinkSync, writeFileSync } from "node:fs";
import path from "node:path";

const [, , origenArg = "wiki", destinoArg] = process.argv;
if (!destinoArg) {
  console.error("Uso: node scripts/ci/sincronizar-wiki.mjs <origen> <destino>");
  process.exit(1);
}

const origen = path.resolve(origenArg);
const destino = path.resolve(destinoArg);
mkdirSync(destino, { recursive: true });

const archivosOrigen = readdirSync(origen, { withFileTypes: true })
  .filter((e) => e.isFile() && e.name.endsWith(".md"))
  .map((e) => e.name)
  .sort();

const paginas = new Set(archivosOrigen);
let enlacesReescritos = 0;

function transformarLinea(linea) {
  return linea.replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, (completo, texto, destinoUrl) => {
    if (/^[a-z][a-z0-9+.-]*:/i.test(destinoUrl) || destinoUrl.startsWith("#")) {
      return completo;
    }
    const [archivo, ...resto] = destinoUrl.split("#");
    const limpio = archivo.replace(/^\.\//, "");
    if (!paginas.has(limpio)) return completo;
    enlacesReescritos += 1;
    const slug = limpio.slice(0, -3);
    const ancla = resto.length ? `#${resto.join("#")}` : "";
    return `[${texto}](${slug}${ancla})`;
  });
}

function transformarMarkdown(contenido) {
  const lineas = contenido.replace(/\r\n/g, "\n").split("\n");
  let enBloqueCodigo = false;
  const salida = lineas.map((linea) => {
    if (/^\s*(```|~~~)/.test(linea)) {
      enBloqueCodigo = !enBloqueCodigo;
      return linea;
    }
    return enBloqueCodigo ? linea : transformarLinea(linea);
  });
  return salida.join("\n").replace(/\n*$/, "\n");
}

for (const archivo of archivosOrigen) {
  const original = readFileSync(path.join(origen, archivo), "utf8");
  writeFileSync(path.join(destino, archivo), transformarMarkdown(original), "utf8");
}

// Elimina páginas .md obsoletas en el destino sin tocar .git/ ni otros archivos.
let eliminadas = 0;
for (const entrada of readdirSync(destino, { withFileTypes: true })) {
  if (entrada.isFile() && entrada.name.endsWith(".md") && !paginas.has(entrada.name)) {
    unlinkSync(path.join(destino, entrada.name));
    eliminadas += 1;
  }
}

console.log(JSON.stringify({ paginas: archivosOrigen.length, enlacesReescritos, eliminadas }));
