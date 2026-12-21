import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";

export const salida = fileURLToPath(new URL("../../target/e2e-agent/", import.meta.url));
const modulos = ["M1", "M2", "M3", "M4", "M5", "M6", "M7", "M8", "M9"];
const tipos = ["texto", "semantica", "hibrida"];
const ordenes = {
  M4: ["id", "titulo", "categoria", "verificacion", "tamano", "estado", "relevancia"],
  M5: ["id", "titulo", "categoria", "tipo", "version", "desde", "hasta", "verificacion",
    "secciones", "tamano", "estado", "relevancia"],
};

export function carpeta(corrida, base = salida) {
  if (typeof corrida !== "string" || !/^[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}$/.test(corrida)
      || /^(?:con|prn|aux|nul|com\d|lpt\d)$/i.test(corrida)) {
    throw new Error("Indica una corrida alfanumérica, admite guion y guion bajo");
  }
  return join(base, corrida);
}

function casosM8(modo) {
  const casos = [];
  function incluir(paso, viewport = "1440x900") {
    casos.push({ id: "M8-" + paso, viewport });
  }
  for (const idioma of ["en-US", "sinCabecera", "fr-FR"]) incluir("deteccion-" + idioma);
  for (const vista of ["login", "escritorio", "movil"]) {
    for (const medio of ["raton", "teclado"]) {
      incluir("selector-" + vista + "-" + medio, vista === "movil" ? "390x844" : "1440x900");
    }
  }
  incluir("persistencia");
  for (const modulo of ["faqs", "politicas"]) {
    for (const tipo of ["catalogo", ...tipos]) incluir(modulo + "-" + tipo);
  }
  incluir("pedidos");
  incluir("conversacion-es-en");
  incluir("conversacion-en-es");
  if (modo === "--completo") {
    for (const paso of ["sinCliente", "Q13", "turnos", "aprobar", "recuerdo"]) incluir(paso);
  }
  return casos;
}

export function validarM8({ id, viewport }, modo) {
  if (id.startsWith("M8-") && !casosM8(modo).some(c => c.id === id && c.viewport === viewport)) {
    throw new Error("Caso M8 incompatible con el modo o viewport " + id);
  }
}

function casosM9(modo) {
  const pasos = ["agente-es", "agente-en", "agente-error", "escuchar-revisar-es",
    "escuchar-revisar-en", "leer-sync-escritorio", "leer-sync-movil", "seguridad-api"];
  if (modo === "--completo") pasos.push("humo-vivo");
  return pasos.map(paso => ({
    id: "M9-" + paso, viewport: paso === "leer-sync-movil" ? "390x844" : "1440x900",
  }));
}

export function validarM9({ id, viewport }, modo) {
  if (id.startsWith("M9-") && (!["--sin-llm", "--completo"].includes(modo)
      || !casosM9(modo).some(c => c.id === id && c.viewport === viewport))) {
    throw new Error("Caso M9 incompatible con el modo o viewport " + id);
  }
}

export function crearPlan(modo, seleccion = []) {
  if (!["--sin-llm", "--completo"].includes(modo)) throw new Error("Indica --sin-llm o --completo");
  if (seleccion.some(m => !modulos.includes(m))) throw new Error("Módulo desconocido");
  const casos = [];
  function agregar(id, viewport = "1440x900") {
    if (!seleccion.length || seleccion.includes(id.slice(0, 2))) casos.push({ id, viewport });
  }
  for (const [modulo, cantidad] of [["M1", 7], ["M2", 10], ["M3", 5]]) {
    for (let i = 1; i <= cantidad; i++) agregar(modulo + "-" + String(i).padStart(2, "0"));
  }
  for (const [modulo, criterios] of Object.entries(ordenes)) {
    for (const tipo of tipos) {
      const prefijo = modulo + "-" + tipo + "-";
      agregar(prefijo + "buscar");
      for (const tamano of [25, 50, 100]) agregar(prefijo + "pagina-" + tamano);
      for (const orden of criterios) {
        for (const direccion of ["asc", "desc"]) agregar(prefijo + orden + "-" + direccion);
      }
      for (const direccion of ["asc", "desc"]) agregar(prefijo + "sinConsulta-" + direccion);
      agregar(prefijo + "vigencia");
      if (modulo === "M5") agregar(prefijo + "ancla");
    }
  }
  agregar("M6-fuentes");
  agregar("M6-sinCliente");
  for (const vista of ["pagina", "panel"]) {
    for (const tipo of tipos) {
      for (const tamano of [50, 75, 100]) {
        for (const orden of ["fecha-desc", "fecha-asc"]) {
          agregar(["M6", vista, tipo, tamano, orden].join("-"));
        }
      }
    }
  }
  agregar("M6-lectura");
  for (const vista of ["1440x900", "390x844"]) {
    for (const paso of ["interfaz", "conectar", "vacia", "desconectar"]) agregar("M7-" + vista + "-" + paso, vista);
  }
  if (modo === "--completo") {
    for (const paso of ["Q01", "Q13", "Q25", "sinCliente", "Q28", "Q24", "Q14", "Q19",
      "ajeno", "Q30", "Q22", "descartar", "aprobar", "cierre", "recuerdo"]) agregar("M7-" + paso);
  }
  for (const { id, viewport } of casosM8(modo)) agregar(id, viewport);
  for (const { id, viewport } of casosM9(modo)) agregar(id, viewport);
  return { modo, casos };
}

export function preparar(corrida, modo, seleccion, base = salida) {
  const ruta = carpeta(corrida, base);
  const plan = crearPlan(modo, seleccion);
  mkdirSync(base, { recursive: true });
  mkdirSync(ruta);
  for (const sub of ["casos", "capturas"]) mkdirSync(join(ruta, sub));
  writeFileSync(join(ruta, "plan.json"), JSON.stringify(plan, null, 2) + "\n");
  return plan;
}

export function bloquearSinNavegador(corrida, agente, base = salida) {
  if (!agente?.trim()) throw new Error("Indica el agente que comprobó la ausencia de navegador");
  const ruta = carpeta(corrida, base);
  const { modo, casos } = JSON.parse(readFileSync(join(ruta, "plan.json"), "utf8"));
  let bloqueados = 0;
  for (const { id, viewport } of casos) {
    if (!/^M[1-9]-[a-zA-Z0-9-]+$/.test(id)) throw new Error("ID inválido en plan");
    validarM8({ id, viewport }, modo);
    validarM9({ id, viewport }, modo);
    const archivo = join(ruta, "casos", id + ".json");
    if (existsSync(archivo)) continue;
    const caso = {
      id, modulo: id.slice(0, 2), agente, herramientaNavegador: "ninguna", modo, viewport,
      estado: "BLOQUEADA", datosUsados: [], esperado: "Ejecutar " + id + " en navegador real",
      observado: "Sin control de navegador. Viewport previsto, consola y red sin observar.",
      erroresConsola: [], erroresRed: [], captura: null,
    };
    writeFileSync(archivo, JSON.stringify(caso, null, 2) + "\n", { flag: "wx" });
    bloqueados++;
  }
  return bloqueados;
}

if (import.meta.main) {
  const [corrida, modo, ...seleccion] = process.argv.slice(2);
  if (modo === "--sin-navegador") {
    console.log(bloquearSinNavegador(corrida, seleccion[0]), "casos bloqueados");
  } else {
    const plan = preparar(corrida, modo, seleccion);
    console.log(corrida, plan.modo, plan.casos.length, "casos pendientes");
  }
}
