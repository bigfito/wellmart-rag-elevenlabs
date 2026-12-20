import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { extraerDatos, extraerSql } from "./extraer-datos.mjs";

const d = extraerDatos();
const leer = ruta => readFileSync(new URL("../../" + ruta, import.meta.url), "utf8");

test("Las 87 FAQ conservan preguntas, todas sus alternativas y palabras clave de origen", () => {
  assert.equal(d.faqs.length, 87);
  assert.equal(new Set(d.faqs.map(f => f.categoria)).size, 5);
  for (const f of d.faqs) {
    const bloque = leer(f.archivo).split("ID: " + f.id)[1].split(/\r?\n\r?\n/)[0];
    for (const valor of [f.pregunta, f.categoria, f.respuesta, f.alternativas.join(" | "), f.palabrasClave.join(", ")]) {
      assert.ok(valor && bloque.includes(valor), f.id);
    }
  }
  assert.deepEqual(d.faqs.filter(f => !f.vigente).map(f => f.id), ["FAQ-DESC-016", "FAQ-FIDE-016"]);
});

test("Vigencia editorial y anclas corresponden a las 227 secciones reales", () => {
  assert.equal(d.politicas.filter(p => p.vigente).length, 52);
  assert.deepEqual(d.politicas.filter(p => !p.vigente).map(p => [p.id, p.estado]), [
    ["POL-DEVO-011", "superseded"], ["POL-ENVI-006", "under_review"], ["POL-PROM-006", "expired"],
  ]);
  assert.equal(d.politicas.flatMap(p => p.secciones).length, 227);
  for (const p of d.politicas) {
    const original = leer(p.archivo);
    for (const s of p.secciones) {
      assert.equal(s.ancla, "#seccion-" + s.numero);
      assert.ok(original.includes("Sección " + s.numero + ". " + s.titulo));
    }
  }
});

test("Los tres INSERT de órdenes se asocian por correo al titular único", () => {
  assert.equal(d.clientes.length, 10);
  assert.equal(d.pedidos.length, 35);
  for (const p of d.pedidos) {
    for (const c of d.clientes) {
      assert.equal(c.foliosPropios.includes(p.folio), c.numero === p.clienteId);
      assert.equal(c.foliosAjenos.includes(p.folio), c.numero !== p.clienteId);
    }
  }
  assert.ok(d.clientes[0].foliosPropios.includes("WM-0016"));
  assert.ok(d.clientes[0].foliosAjenos.includes("WM-0002"));
  assert.ok(d.clientes[2].foliosPropios.includes("WM-0002"));
  assert.ok(!d.pedidos.some(p => p.folio === "WM-9999"));
  const pedido = d.pedidos.find(p => p.folio === "WM-0016");
  assert.equal(pedido.guia, "CE-1016");
  assert.equal(pedido.total, 395.10);
  assert.equal(d.pedidos.find(p => p.folio === "WM-0010").total, 602.10);
  assert.equal(d.pedidos.find(p => p.folio === "WM-0027").lineas.length, 2);
  assert.equal(d.pedidos.find(p => p.folio === "WM-0035").total, 658);
  for (const p of d.pedidos) {
    for (const l of p.lineas) {
      assert.equal(l.precio, d.productos.find(producto => producto.sku === l.sku).precios[p.pais].precio);
    }
  }
});

test("M7-Q13 conserva las dos descripciones del SKU y la moneda de la semilla bilingüe", () => {
  const producto = d.productos.find(p => p.sku === "WM-CC-2402");
  assert.deepEqual([producto.nombre, producto.linea, producto.tamano], ["Cedro Nocturno", "Crema Corporal Seda", "226 g"]);
  assert.deepEqual([producto.nombreEn, producto.lineaEn, producto.tamanoEn], ["Night Cedar", "Silk Body Cream", "226 g"]);
  assert.deepEqual(d.paises.find(p => p.codigo === "MX"),
    { codigo: "MX", nombre: "México", nombreEn: "Mexico", moneda: "MXN" });
});

test("Los 15 SKU tienen siete precios explícitos con su moneda", () => {
  const sql = leer(d.fuentes.sql);
  for (const p of d.productos) {
    for (const pais of d.paises) {
      const { precio, moneda } = p.precios[pais.codigo];
      assert.equal(moneda, pais.moneda);
      assert.ok(sql.includes("('" + p.sku + "', '" + pais.codigo + "', " + precio.toFixed(2) + ")"));
    }
  }
  assert.deepEqual(d.productos.find(p => p.sku === "WM-CC-2402").precios.MX, { precio: 349, moneda: "MXN" });
  assert.throws(() => extraerSql(sql.replace("349.00", "-1")), /Precio inválido/);
  assert.throws(() => extraerSql(sql.replace("RESTART IDENTITY", "")), /número de cliente/);
});

test("Conversación conserva el oráculo, contexto y casos adversos originales", () => {
  assert.deepEqual(d.preguntas, JSON.parse(leer(d.fuentes.evaluacion)).preguntas);
  const q = id => d.preguntas.find(p => p.id === id);
  assert.ok(q("Q19").turnosPrevios[0].texto.includes("WM-0016"));
  assert.ok(q("Q01").fuentesNoPermitidas.includes("POL-DEVO-011#2"));
  assert.ok(q("Q30").debeAbstenerse);
  assert.ok(q("Q30").texto.includes("WM-0002"));
});

test("M8 extrae el contenido inglés y conserva los identificadores de las dos fuentes", () => {
  for (const [es, en] of [[d.faqs, d.faqsEn], [d.politicas, d.politicasEn]]) {
    assert.deepEqual(en.map(p => p.id).sort(), es.map(p => p.id).sort());
    for (const p of en) {
      assert.match(p.archivo, /^knowledge-base\/fuentes-en\//);
      const original = leer(p.archivo);
      assert.match(original, /^Idioma: en\r?$/m);
      const par = es.find(f => f.id === p.id);
      assert.equal(p.estado, par.estado);
      if (p.secciones) {
        assert.ok(original.includes("Nombre: " + p.nombre));
        assert.deepEqual(p.secciones.map(s => s.ancla), par.secciones.map(s => s.ancla));
        for (const s of p.secciones) assert.ok(original.includes("Sección " + s.numero + ". " + s.titulo));
      } else {
        const bloque = original.split("ID: " + p.id)[1].split(/\r?\n\r?\n/)[0];
        for (const valor of [p.pregunta, p.respuesta, ...p.alternativas, ...p.palabrasClave]) {
          assert.ok(bloque.includes(valor), p.id);
        }
      }
    }
  }
  assert.equal(d.faqsEn.find(f => f.id === "FAQ-DEVO-001").pregunta,
    "How long do I have to return a product purchased at Wellmart?");
  assert.equal(d.politicasEn.find(p => p.id === "POL-DEVO-001").nombre, "General Returns Policy");
  assert.equal(d.politicasEn.flatMap(p => p.secciones).length, 227);
});

test("M8 usa las traducciones SQL con las mismas claves, monedas y precios", () => {
  assert.equal(d.paisesEn.length, 7);
  assert.equal(d.productosEn.length, 15);
  for (const { codigo, nombreEn, moneda } of d.paises) {
    assert.deepEqual(d.paisesEn.find(p => p.codigo === codigo), { codigo, nombre: nombreEn, moneda });
  }
  for (const { sku, nombreEn, lineaEn, tamanoEn, precios } of d.productos) {
    assert.deepEqual(d.productosEn.find(p => p.sku === sku),
      { sku, nombre: nombreEn, linea: lineaEn, tamano: tamanoEn, precios });
  }
  assert.equal(d.paisesEn.find(p => p.codigo === "ES").nombre, "Spain");
  const crema = d.productosEn.find(p => p.sku === "WM-CC-2402");
  assert.deepEqual([crema.nombre, crema.linea, crema.tamano, crema.precios.MX],
    ["Night Cedar", "Silk Body Cream", "226 g", { precio: 349, moneda: "MXN" }]);
});
