import { mkdirSync, readFileSync, readdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";

const raiz = fileURLToPath(new URL("../../", import.meta.url));
const leer = ruta => readFileSync(join(raiz, ruta), "utf8").replaceAll("\r\n", "\n");

function comprobar(condicion, mensaje) {
  if (!condicion) throw new Error(mensaje);
}

function unicos(filas, campo, total) {
  const claves = new Set(filas.map(f => f[campo]));
  comprobar(filas.length === total && claves.size === total && !claves.has(undefined),
    "Se esperaban " + total + " valores únicos de " + campo + ", revisar fuentes");
}

function documentos(carpeta, idioma) {
  const ruta = (idioma === "en" ? "knowledge-base/fuentes-en/" : "knowledge-base/fuentes/") + carpeta;
  return readdirSync(join(raiz, ruta)).filter(n => n.endsWith(".txt")).sort()
    .map(n => {
      const archivo = ruta + "/" + n;
      const texto = leer(archivo);
      comprobar(campos(texto.split("\n\n")[0], archivo)("Idioma") === idioma, "Idioma incorrecto en " + archivo);
      return { archivo, texto };
    });
}

function campos(texto, archivo) {
  const valores = new Map([...texto.matchAll(/^([^:\n]+):[ \t]*(.*)$/gm)].map(m => [m[1], m[2].trim()]));
  return clave => {
    comprobar(valores.get(clave), "Falta " + clave + " en " + archivo);
    return valores.get(clave);
  };
}

function faqs(idioma) {
  return documentos("faqs", idioma).flatMap(({ archivo, texto }) =>
    texto.split(/(?=^ID: )/m).slice(1).map(bloque => {
      const campo = campos(bloque, archivo);
      return {
        archivo, id: campo("ID"), categoria: campo("Categoría"), subcategoria: campo("Subcategoría"),
        pregunta: campo("Pregunta"), alternativas: campo("Preguntas alternativas").split(/\s*\|\s*/),
        palabrasClave: campo("Palabras clave").split(/,\s*/), respuesta: campo("Respuesta"),
        estado: campo("Estado"), vigente: campo("Estado") === "activo",
        verificacion: campo("Última verificación"),
      };
    }));
}

function politicas(idioma) {
  return documentos("policies", idioma).map(({ archivo, texto }) => {
    const campo = campos(texto.split("\n\n")[0], archivo);
    const secciones = [...texto.matchAll(/^Sección (\d+)\. (.+)$/gm)]
      .map(([, numero, titulo]) => ({ numero: Number(numero), titulo, ancla: "#seccion-" + numero }));
    comprobar(secciones.length && secciones.every((s, i) => s.numero === i + 1), "Secciones inválidas en " + archivo);
    return {
      archivo, id: campo("ID de política"), nombre: campo("Nombre"), categoria: campo("Categoría"),
      subcategoria: campo("Subcategoría"), tipo: campo("Tipo"), version: campo("Versión"),
      estado: campo("Estado"), vigente: campo("Estado") === "active",
      desde: campo("Vigente desde"), hasta: texto.match(/^Vigente hasta: *(.*)$/m)[1] || null,
      verificacion: campo("Última verificación"), secciones,
    };
  });
}

// Lector del formato VALUES de la semilla. Nunca ejecuta SQL. Cada bloque de órdenes
// tiene columnas distintas, declaradas en el alias AS v que sigue a las tuplas.
export function extraerSql(contenido) {
  const sql = contenido.replace(/--.*$/gm, "");
  comprobar(/RESTART IDENTITY/.test(sql), "No se puede deducir el número de cliente");
  const bloques = tabla => [...sql.matchAll(new RegExp("INSERT INTO retail\\." + tabla + "\\s+([^;]+);", "g"))]
    .map(m => m[1]);
  const tuplas = bloque => [...bloque.split(/\bVALUES\b/)[1].split(/\)\s+AS v\s*\(/)[0]
    .matchAll(/\(\s*'([^']+)'([^()]*)\)/g)].map(m =>
      [m[1], ...m[2].split(",").slice(1).map(valor =>
        valor.trim().replace(/::\w+$/, "").replace(/^'(.*)'$/, "$1").replace(/^NULL$/, ""))]);
  // E6 intercaló las columnas traducidas. La moneda y los atributos del SKU se leen por nombre.
  function catalogo(tabla) {
    const bloque = bloques(tabla)[0];
    const columnas = bloque.match(/^\s*\(([^)]+)\)/)[1].split(/,\s*/);
    const valores = bloque.replace(/\(SELECT categoria_id FROM retail\.categoria WHERE nombre = '[^']+'\)/g, "'categoria'");
    return tuplas(valores).map(fila => {
      comprobar(fila.length === columnas.length, "Fila incompleta en " + tabla);
      return Object.fromEntries(columnas.map((campo, i) => [campo.trim(), fila[i]]));
    });
  }
  const paises = catalogo("pais").map(({ codigo, nombre, nombre_en, moneda }) =>
    ({ codigo, nombre, nombreEn: nombre_en, moneda }));
  const productos = catalogo("producto").map(({ sku, nombre, nombre_en, linea, linea_en, tamano, tamano_en }) =>
    ({ sku, nombre, nombreEn: nombre_en, linea, lineaEn: linea_en, tamano, tamanoEn: tamano_en, precios: {} }));
  for (const [sku, pais, precio] of tuplas(bloques("precio_producto")[0])) {
    const producto = productos.find(p => p.sku === sku);
    const moneda = paises.find(p => p.codigo === pais)?.moneda;
    comprobar(producto && moneda && !producto.precios[pais] && Number(precio) > 0, "Precio inválido " + sku + " " + pais);
    producto.precios[pais] = { precio: Number(precio), moneda };
  }
  unicos(paises, "codigo", 7);
  unicos(productos, "sku", 15);
  comprobar(productos.every(p => Object.keys(p.precios).length === paises.length), "Precios incompletos");

  const clientes = tuplas(bloques("cliente")[0]).map(([nombre, apellido, correo, telefono], i) =>
    ({ numero: i + 1, nombre, apellido, correo, telefono, foliosPropios: [] }));
  unicos(clientes, "correo", 10);
  const pedidos = bloques("orden").flatMap(bloque => {
    const columnas = bloque.match(/AS v\s*\(([^)]+)\)/)[1].trim().split(/,\s*/);
    return tuplas(bloque).map(valores => {
      comprobar(columnas.length === valores.length, "Orden incompleta " + valores[0]);
      const fila = Object.fromEntries(columnas.map((c, i) => [c, valores[i]]));
      const cliente = clientes.find(c => c.correo === fila.correo);
      comprobar(cliente, "Pedido sin cliente " + fila.numero_orden);
      cliente.foliosPropios.push(fila.numero_orden);
      return {
        folio: fila.numero_orden, clienteId: cliente.numero, estado: fila.estado, pais: fila.pais,
        moneda: fila.moneda, guia: fila.numero_guia || null, paqueteria: fila.paqueteria || null,
        envio: Number(fila.costo_envio ?? 0), lineas: [],
      };
    });
  }).sort((a, b) => a.folio.localeCompare(b.folio));
  unicos(pedidos, "folio", 35);
  for (const cliente of clientes) {
    cliente.foliosPropios.sort();
    cliente.foliosAjenos = pedidos.filter(p => p.clienteId !== cliente.numero).map(p => p.folio);
  }
  // El segundo INSERT consulta la lista del país y un UPDATE bonifica una unidad.
  const bonificaciones = new Set([...sql.matchAll(
    /UPDATE retail\.detalle_orden d\s+SET descuento = d\.precio_unitario[^;]+o\.numero_orden = '([^']+)'/g,
  )].map(m => m[1]));
  for (const [folio, sku, cantidad, unitario, rebaja] of bloques("detalle_orden").flatMap(tuplas)) {
    const pedido = pedidos.find(p => p.folio === folio);
    const lista = productos.find(p => p.sku === sku)?.precios[pedido?.pais];
    comprobar(lista && lista.moneda === pedido.moneda, "Detalle sin precio de lista " + folio);
    const precio = Number(unitario ?? lista.precio);
    const descuento = bonificaciones.has(folio) ? precio : Number(rebaja ?? 0);
    comprobar(precio > 0 && Number(cantidad) > 0 && descuento >= 0, "Detalle inválido " + folio);
    pedido.lineas.push({ sku, cantidad: Number(cantidad), precio, descuento });
  }
  for (const pedido of pedidos) {
    comprobar(pedido.lineas.length, "Pedido sin detalle " + pedido.folio);
    const centavos = pedido.lineas.reduce((suma, l) =>
      suma + l.cantidad * Math.round(l.precio * 100) - Math.round(l.descuento * 100), 0);
    pedido.total = (centavos + Math.round(pedido.envio * 100)) / 100;
  }
  return { paises, productos, clientes, pedidos };
}

export function extraerDatos() {
  const sql = "data-models/postgresql-model/02-datos-sinteticos.sql";
  const evaluacion = "src/test/resources/evaluacion/preguntas.json";
  const { preguntas } = JSON.parse(leer(evaluacion));
  const datos = { fuentes: { sql, evaluacion }, faqs: faqs("es"), politicas: politicas("es"),
    faqsEn: faqs("en"), politicasEn: politicas("en"), ...extraerSql(leer(sql)), preguntas };
  datos.paisesEn = datos.paises.map(({ codigo, nombreEn, moneda }) => ({ codigo, nombre: nombreEn, moneda }));
  datos.productosEn = datos.productos.map(({ sku, nombreEn, lineaEn, tamanoEn, precios }) =>
    ({ sku, nombre: nombreEn, linea: lineaEn, tamano: tamanoEn, precios }));
  comprobar(datos.paisesEn.every(p => p.nombre) && datos.productosEn.every(p => p.nombre && p.linea && p.tamano),
    "Faltan traducciones en la semilla SQL");
  unicos(preguntas, "id", 30);
  for (const [es, en, total, vigentes] of [[datos.faqs, datos.faqsEn, 87, 85],
    [datos.politicas, datos.politicasEn, 55, 52]]) {
    unicos(es, "id", total);
    unicos(en, "id", total);
    comprobar(es.filter(p => p.vigente).length === vigentes, "Revisar vigencia del catálogo");
    const pares = new Map(en.map(p => [p.id, p]));
    for (const p of es) {
      const par = pares.get(p.id);
      comprobar(par?.estado === p.estado && par.secciones?.length === p.secciones?.length,
        "Falta equivalencia bilingüe para " + p.id);
    }
  }
  comprobar(datos.politicas.flatMap(p => p.secciones).length === 227, "Revisar total de secciones");
  return datos;
}

if (import.meta.main) {
  const datos = extraerDatos();
  const destino = join(raiz, "target/e2e-agent");
  mkdirSync(destino, { recursive: true });
  writeFileSync(join(destino, "dataset.json"), JSON.stringify(datos, null, 2) + "\n");
  console.log("target/e2e-agent/dataset.json", Object.fromEntries(Object.entries(datos)
    .filter(([, v]) => Array.isArray(v)).map(([k, v]) => [k, v.length])));
}
