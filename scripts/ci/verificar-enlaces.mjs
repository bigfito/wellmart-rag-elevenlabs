// Enlaces, anclas e imágenes de la documentación pública.
// El inventario es el checkout de Git. Un archivo suelto no convierte un enlace en válido.
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, statSync } from "node:fs";
import path from "node:path";

const REPOSITORIO = /^https:\/\/github\.com\/bigfito\/wellmart-rag-elevenlabs\/blob\/([^/]+)\/([^#\s]+)(?:#(\S+))?$/;

function normalizar(ruta) {
  return ruta.replaceAll("\\", "/");
}

export function listarSeguidos(raiz) {
  return new Set(execFileSync("git", ["-c", "core.quotepath=false", "ls-files", "-z"], {
    cwd: raiz,
    encoding: "buffer",
    maxBuffer: 32 * 1024 * 1024,
  }).toString("utf8").split("\0").filter(Boolean).map(normalizar));
}

export function anclaDe(titulo) {
  const visible = titulo
    .replace(/\s\{#[^}]+\}\s*$/, "")
    .replace(/`([^`]*)`/g, "$1")
    .replace(/!\[[^\]]*]\([^)]*\)/g, "")
    .replace(/\[([^\]]+)]\([^)]*\)/g, "$1")
    .replace(/<[^>]+>/g, "")
    .normalize("NFC")
    .toLowerCase()
    .replace(/\p{Extended_Pictographic}/gu, "");
  return visible.replace(/[^\p{L}\p{M}\p{N}\s_-]/gu, "").replace(/\s/g, "-");
}

function fueraDeCerca(texto) {
  return texto.replace(/```[\s\S]*?```/g, "").replace(/~~~[\s\S]*?~~~/g, "");
}

function destinos(texto) {
  const limpio = fueraDeCerca(texto);
  const hallados = [];
  const marcar = (destino, tipo) => hallados.push({ destino: destino.trim(), tipo });
  for (const coincidencia of limpio.matchAll(/!\[[^\]]*]\(([^)]*)\)/g)) marcar(coincidencia[1], "imagen");
  for (const coincidencia of limpio.matchAll(/(?<!!)\[(?:[^\]]|\\])*]\(([^)]*)\)/g)) marcar(coincidencia[1], "enlace");
  for (const coincidencia of limpio.matchAll(/^\s{0,3}\[[^\]]+]:\s+(\S+)/gm)) marcar(coincidencia[1], "enlace");
  for (const coincidencia of limpio.matchAll(/<img\b[^>]*\bsrc=["']([^"']+)["']/gi)) marcar(coincidencia[1], "imagen");
  for (const coincidencia of limpio.matchAll(/<a\b[^>]*\bhref=["']([^"']+)["']/gi)) marcar(coincidencia[1], "enlace");
  return hallados;
}

function sinTitulo(destino) {
  const recortado = destino.trim();
  if (recortado.startsWith("<")) {
    const cierre = recortado.indexOf(">");
    return cierre === -1 ? recortado : recortado.slice(1, cierre);
  }
  const espacio = recortado.search(/\s+/);
  return espacio === -1 ? recortado : recortado.slice(0, espacio);
}

function reservar(base, usados) {
  let indice = 0;
  let candidato = base;
  while (usados.has(candidato)) {
    indice += 1;
    candidato = `${base}-${indice}`;
  }
  usados.add(candidato);
  return candidato;
}

export function identificadores(texto) {
  const usados = new Set();
  const explicitos = new Map();
  const ids = new Set();
  const problemas = [];
  const visible = fueraDeCerca(texto);
  const agregarExplicita = (id) => {
    const normal = decodeURIComponent(id).toLowerCase();
    const veces = (explicitos.get(normal) ?? 0) + 1;
    explicitos.set(normal, veces);
    if (veces === 2) problemas.push(`ancla explícita repetida #${normal}`);
    ids.add(normal);
    usados.add(normal);
  };
  for (const marca of visible.matchAll(/<a\b([^>]*)>/gi)) {
    const nombre = marca[1].match(/\b(?:name|id)=["']([^"']+)["']/i);
    if (nombre) agregarExplicita(nombre[1]);
  }
  for (const linea of visible.split(/\r?\n/)) {
    const titulo = linea.match(/^\s{0,3}#{1,6}\s+(.+?)\s*#*\s*$/);
    if (!titulo) continue;
    const personalizada = titulo[1].match(/\{#([^}]+)\}\s*$/);
    if (personalizada) {
      agregarExplicita(personalizada[1]);
      continue;
    }
    const base = anclaDe(titulo[1]);
    if (base) ids.add(reservar(base, usados));
  }
  return { ids, problemas };
}

function lineasEfectivas(texto) {
  if (texto.length === 0) return 0;
  const partes = texto.split(/\r?\n/);
  if (partes.at(-1) === "") partes.pop();
  return partes.length;
}

function destinoLimpio(bruto) {
  const recortado = bruto.trim();
  if (recortado.startsWith("<")) {
    const fin = recortado.lastIndexOf(">");
    if (fin > 0) return recortado.slice(1, fin);
  }
  const espacio = recortado.search(/\s+/);
  return espacio === -1 ? recortado : recortado.slice(0, espacio);
}

function resolverUno(desde, destino) {
  const [ruta, ancla = ""] = destino.split("#");
  const absoluta = ruta.startsWith("/");
  const decodificada = decodeURIComponent(ruta).replace(/[?#].*$/, "").replace(/\/+$/, "");
  if (!decodificada) return { ruta: desde, ancla };
  const limpia = path.posix.normalize(decodificada.replace(/^\.\//, "")).replace(/^\//, "");
  if (absoluta) return { ruta: limpia, ancla };
  return {
    ruta: path.posix.normalize(path.posix.join(path.posix.dirname(desde), limpia)).replace(/^\//, ""),
    ancla,
  };
}

function contenidoEnRevision(raiz, ref, ruta, seguidos) {
  // Los enlaces a main se publican junto con los documentos de este checkout.
  // Solo las referencias fijas requieren leer otra revisión de Git.
  if (ref === "main") {
    const fisico = path.join(raiz, ruta);
    if (!seguidos.has(ruta) || !existsSync(fisico) || !statSync(fisico).isFile()) {
      return { evidencia: true, ausente: true };
    }
    return { evidencia: true, texto: readFileSync(fisico, "utf8") };
  }
  try {
    execFileSync("git", ["rev-parse", "--verify", "--quiet", `${ref}^{commit}`], { cwd: raiz, stdio: "ignore" });
  } catch {
    return { evidencia: false };
  }
  try {
    const tipo = execFileSync("git", ["cat-file", "-t", `${ref}:${ruta}`], {
      cwd: raiz,
      encoding: "utf8",
      stdio: ["ignore", "pipe", "ignore"],
    }).trim();
    if (tipo !== "blob") return { evidencia: true, noEsArchivo: true };
    const bytes = execFileSync("git", ["show", `${ref}:${ruta}`], {
      cwd: raiz,
      encoding: "buffer",
      maxBuffer: 32 * 1024 * 1024,
      stdio: ["ignore", "pipe", "ignore"],
    });
    return { evidencia: true, texto: bytes.toString("utf8") };
  } catch {
    return { evidencia: true, ausente: true };
  }
}

function problemaDeLineas(texto, ancla, donde) {
  if (!/^L\d/i.test(ancla)) return "";
  const linea = /^L(\d+)(?:-L(\d+))?$/i.exec(ancla);
  if (!linea) return `${donde} tiene un rango de líneas inválido`;
  const total = lineasEfectivas(texto);
  const inicio = Number(linea[1]);
  const fin = Number(linea[2] ?? linea[1]);
  if (inicio < 1 || fin < inicio || fin > total) return `${donde} no cubre las líneas ${inicio}-${fin}`;
  return "";
}

export function verificar(raiz) {
  const seguidos = listarSeguidos(raiz);
  const problemas = [];
  let enlaces = 0;
  let imagenes = 0;
  let anclas = 0;
  const documentos = [...seguidos].filter((ruta) => /\.(?:md|markdown)$/i.test(ruta) && !ruta.startsWith("closing-plan/"));
  for (const documento of documentos) {
    const fisicoDocumento = path.join(raiz, documento);
    if (!existsSync(fisicoDocumento)) {
      problemas.push(`${documento}: falta en el disco ${documento}`);
      continue;
    }
    const texto = readFileSync(fisicoDocumento, "utf8");
    const propios = identificadores(texto);
    for (const problema of propios.problemas) problemas.push(`${documento}: ${problema}`);
    for (const hallado of destinos(texto)) {
      const destino = destinoLimpio(hallado.destino);
      if (!destino) continue;
      const github = destino.match(REPOSITORIO);
      if (github) {
        enlaces += 1;
        const ref = decodeURIComponent(github[1]);
        const ruta = decodeURIComponent(github[2]);
        const ancla = github[3] ?? "";
        const revision = contenidoEnRevision(raiz, ref, ruta, seguidos);
        if (!revision.evidencia) {
          problemas.push(`${documento}: sin evidencia local de ${ref}:${ruta}`);
          continue;
        }
        if (revision.ausente) {
          problemas.push(`${documento}: no está en ${ref} ${ruta}`);
          continue;
        }
        if (revision.noEsArchivo) {
          problemas.push(`${documento}: ${ref}:${ruta} no es un archivo`);
          continue;
        }
        const rango = problemaDeLineas(revision.texto, ancla, `${ref}:${ruta}`);
        if (rango) {
          problemas.push(`${documento}: ${rango}`);
          continue;
        }
        if (ancla && !/^L\d/i.test(ancla) && !identificadores(revision.texto).ids.has(decodeURIComponent(ancla).toLowerCase())) {
          problemas.push(`${documento}: ancla ausente ${ref}:${ruta}#${ancla}`);
        }
        continue;
      }
      if (/^[a-z][a-z0-9+.-]*:/i.test(destino) || destino.startsWith("//")) continue;
      if (destino.startsWith("#")) {
        anclas += 1;
        const ancla = decodeURIComponent(destino.slice(1)).toLowerCase();
        if (!propios.ids.has(ancla)) problemas.push(`${documento}: ancla ausente ${destino}`);
        continue;
      }
      if (hallado.tipo === "imagen") imagenes += 1;
      else enlaces += 1;
      const elegido = resolverUno(documento, destino);
      const esDirectorio = [...seguidos].some((archivo) => archivo.startsWith(`${elegido.ruta}/`));
      if (!elegido || elegido.ruta.startsWith("..") || elegido.ruta.startsWith("closing-plan/")
        || (!seguidos.has(elegido.ruta) && !esDirectorio)) {
        problemas.push(`${documento}: no está en Git ${elegido?.ruta ?? destino}`);
        continue;
      }
      const fisico = path.join(raiz, elegido.ruta);
      if (!esDirectorio && !existsSync(fisico)) {
        problemas.push(`${documento}: falta en el disco ${elegido.ruta}`);
        continue;
      }
      if (hallado.tipo === "imagen") {
        if (esDirectorio || !existsSync(fisico) || !statSync(fisico).isFile()) {
          problemas.push(`${documento}: la imagen no es un archivo rastreado ${elegido.ruta}`);
          continue;
        }
      }
      if (!elegido.ancla || esDirectorio) continue;
      anclas += 1;
      if (!seguidos.has(elegido.ruta)) {
        problemas.push(`${documento}: no está en Git ${elegido.ruta}`);
        continue;
      }
      const ajeno = readFileSync(fisico, "utf8");
      const rango = problemaDeLineas(ajeno, elegido.ancla, elegido.ruta);
      if (rango) {
        problemas.push(`${documento}: ${rango}`);
        continue;
      }
      if (/^L\d/i.test(elegido.ancla)) continue;
      const ajenos = identificadores(ajeno);
      if (!ajenos.ids.has(decodeURIComponent(elegido.ancla).toLowerCase())) {
        problemas.push(`${documento}: ancla ausente ${elegido.ruta}#${elegido.ancla}`);
      }
    }
  }
  return {
    ok: problemas.length === 0,
    problemas,
    totales: { documentos: documentos.length, enlaces, imagenes, anclas },
  };
}

if (process.argv[1]?.endsWith("verificar-enlaces.mjs")) {
  const resultado = verificar(process.argv[2] ?? process.cwd());
  console.log(JSON.stringify(resultado.totales));
  for (const problema of resultado.problemas) console.error(problema);
  process.exit(resultado.ok ? 0 : 1);
}
