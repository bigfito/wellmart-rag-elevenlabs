import { existsSync, lstatSync, readFileSync, readdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { carpeta, validarM8, validarM9 } from "./preparar-corrida.mjs";

const json = ruta => JSON.parse(readFileSync(ruta, "utf8"));
const esquema = json(new URL("../plantillas/caso-resultado.schema.json", import.meta.url));

// Subconjunto de JSON Schema usado por el contrato local. Las reglas se leen del archivo.
function validarCampo(valor, regla, campo) {
  if (regla.$ref) return validarCampo(valor, esquema.$defs[regla.$ref.split("/").at(-1)], campo);
  const tipo = valor === null ? "null" : Array.isArray(valor) ? "array" : typeof valor;
  if ((regla.type && ![regla.type].flat().includes(tipo))
      || (regla.enum && !regla.enum.includes(valor)) || (regla.not && valor === regla.not.const)
      || (tipo === "string" && ((regla.pattern && !new RegExp(regla.pattern).test(valor))
        || valor.length > regla.maxLength))) {
    throw new Error("Valor inválido en " + campo);
  }
  if (regla.items) valor.forEach(item => validarCampo(item, regla.items, campo));
  const rutaLocal = /\b[a-z]:[\\/]|\\\\|\/(?:Users|home)\/(?!(?:ejecuciones|desconectar|terminar)\/)[^/\s]+\//i;
  const privado = /bearer\s+|(?:password|contraseña|token|api[_-]?key|cookie|authorization)\s*[:=]/i;
  if (tipo === "string" && (rutaLocal.test(valor) || privado.test(valor))) {
    throw new Error("Posible secreto o ruta local en " + campo);
  }
}

export function validarCaso(caso) {
  validarCampo(caso, esquema, "caso");
  for (const [clave, valor] of Object.entries(caso)) {
    if (!Object.hasOwn(esquema.properties, clave)) throw new Error("Campo desconocido " + clave);
    validarCampo(valor, esquema.properties[clave], clave);
  }
  const requeridos = [...esquema.required];
  for (const condicion of esquema.allOf) {
    const estado = condicion.if.properties.estado;
    if (estado.const !== caso.estado && !estado.enum?.includes(caso.estado)) continue;
    requeridos.push(...(condicion.then.required ?? []));
    for (const [clave, regla] of Object.entries(condicion.then.properties ?? {})) {
      validarCampo(caso[clave], regla, clave);
    }
  }
  for (const clave of requeridos) {
    if (!Object.hasOwn(caso, clave)) throw new Error("Falta " + clave);
  }
  if (!caso.id.startsWith(caso.modulo + "-")) throw new Error("El módulo difiere del ID");
  validarM8(caso, caso.modo);
  validarM9(caso, caso.modo);
  if (caso.archivoSospechoso?.split("/").some(parte => /^\.+$/.test(parte))) {
    throw new Error("archivoSospechoso fuera del repositorio");
  }
  if (caso.estado !== "BLOQUEADA" && /^(ninguna|curl|sin navegador)\b/i.test(caso.herramientaNavegador.trim())) {
    throw new Error("Se requiere navegador real");
  }
}

function contar(casos) {
  const conteo = { total: casos.length };
  for (const estado of esquema.properties.estado.enum) conteo[estado] = casos.filter(c => c.estado === estado).length;
  return conteo;
}

const celda = valor => String(valor).replace(/[\r\n]+/g, " ").replaceAll("&", "&amp;")
  .replaceAll("<", "&lt;").replaceAll(">", "&gt;").replace(/[\\|*_[\]`]/g, "\\$&");

function informe({ corrida, modo, totales, modulos, casos, conPlan }) {
  const lineas = ["# Wellmart ROC · " + celda(corrida), "",
    "Modo `" + modo + "` · " + (conPlan ? "Plan completo" : "Solo archivos recibidos, sin plan de cobertura"), "",
    "## Resultados por módulo", "", "| Módulo | Total | PASA | FALLA | BLOQUEADA |", "|---|---:|---:|---:|---:|"];
  for (const [m, t] of Object.entries({ ...modulos, Total: totales })) {
    lineas.push("| " + [m, t.total, t.PASA, t.FALLA, t.BLOQUEADA].join(" | ") + " |");
  }
  lineas.push("", "## Resultados por prueba", "",
    "| ID | Estado | Agente | Navegador y herramienta | Viewport | Datos | Esperado | Observado | Consola | Red | Captura |",
    "|---|---|---|---|---|---|---|---|---|---|---|");
  for (const c of casos) {
    const columnas = [c.id, c.estado, c.agente, c.herramientaNavegador, c.viewport,
      c.datosUsados.join(", "), c.esperado, c.observado, c.erroresConsola.join(", "), c.erroresRed.join(", ")];
    lineas.push("| " + columnas.map(celda).join(" | ") + " | " + (c.captura ? "[Ver](" + c.captura + ")" : "—") + " |");
  }
  lineas.push("", "## Oportunidades de mejora");
  for (const [capa, titulo] of [["frontend", "Frontend"], ["backend", "Backend"], ["datos_entorno", "Datos y entorno"]]) {
    lineas.push("", "### " + titulo, "");
    const fallos = casos.filter(c => c.estado === "FALLA" &&
      (c.capaDefecto === capa || (c.capaDefecto === "mixto" && capa !== "datos_entorno")));
    if (!fallos.length) lineas.push("Sin fallas registradas.");
    for (const c of fallos) {
      lineas.push("- **" + c.id + "** (" + c.severidad + ", " + c.capaDefecto + ") · " +
        celda(c.causaRaiz) + " → " + celda(c.mejoraPropuesta) + " · `" + c.archivoSospechoso + "`");
    }
  }
  return lineas.join("\n") + "\n";
}

function verificarRuta(ruta, directorio = false) {
  const info = lstatSync(ruta);
  if (directorio ? !info.isDirectory() : !info.isFile() || !info.size) throw new Error("Ruta inválida o vacía");
}

export function consolidar(corrida, base) {
  const ruta = carpeta(corrida, base);
  const directorio = join(ruta, "casos");
  verificarRuta(ruta, true);
  verificarRuta(directorio, true);
  const archivos = readdirSync(directorio).sort();
  if (!archivos.length) throw new Error("Corrida sin casos");
  const casos = [];
  const errores = [];
  for (const nombre of archivos) {
    try {
      const archivo = join(directorio, nombre);
      verificarRuta(archivo);
      const c = json(archivo);
      validarCaso(c);
      if (nombre !== c.id + ".json") throw new Error("El nombre difiere del ID");
      if (c.captura) {
        verificarRuta(join(ruta, "capturas"), true);
        verificarRuta(join(ruta, c.captura));
      }
      casos.push(c);
    } catch (error) {
      errores.push(nombre + " · " + (error.code ?? (error instanceof SyntaxError ? "JSON inválido" : error.message)));
    }
  }
  if (errores.length) throw new Error(errores.join("\n"));
  const planRuta = join(ruta, "plan.json");
  const conPlan = existsSync(planRuta);
  const plan = conPlan ? json(planRuta) : null;
  const modo = conPlan ? plan.modo : casos[0].modo;
  if (casos.some(c => c.modo !== modo)) throw new Error("Modos incompatibles");
  if (conPlan) {
    const pendientes = new Map(plan.casos.map(c => [c.id, c.viewport]));
    if (pendientes.size !== plan.casos.length) throw new Error("ID repetido en el plan");
    for (const caso of casos) {
      if (pendientes.get(caso.id) !== caso.viewport) throw new Error("Fuera de plan o viewport incorrecto " + caso.id);
      pendientes.delete(caso.id);
    }
    if (pendientes.size) throw new Error("Faltan casos " + [...pendientes.keys()].join(", "));
  }
  const modulos = Object.fromEntries(Object.entries(Object.groupBy(casos, c => c.modulo))
    .map(([m, grupo]) => [m, contar(grupo)]));
  const resultados = { corrida, modo, conPlan, totales: contar(casos), modulos, casos };
  const markdown = informe(resultados);
  writeFileSync(join(ruta, "resultados.json"), JSON.stringify(resultados, null, 2) + "\n");
  writeFileSync(join(ruta, "INFORME.md"), markdown);
  return resultados;
}

if (import.meta.main) {
  try {
    const { totales } = consolidar(process.argv[2]);
    console.log(totales);
    if (totales.FALLA || totales.BLOQUEADA) process.exitCode = 1;
  } catch (error) {
    console.error(error.code ?? error.message);
    process.exitCode = 2;
  }
}
