"""RF-64 · Subfase B. Medición de autoEmbed con dobles de pymongo, sin red ni credenciales."""

import io
import logging
import shutil
import tempfile
import unittest
from datetime import UTC, datetime
from pathlib import Path
from unittest.mock import MagicMock

from pymongo.errors import OperationFailure, ServerSelectionTimeoutError

from migration import medicion_subfase_b as med

AHORA = datetime(2026, 12, 14, 12, 0, tzinfo=UTC)
SECRETO = "clave-super-secreta-9f3"
URI = f"mongodb+srv://medidor:{SECRETO}@cluster0.abcd1.mongodb.net/?retryWrites=true"
CASOS = med.cargar_casos()


def _valor(doc, ruta):
    for parte in ruta.split("."):
        doc = (doc or {}).get(parte)
    return doc


def _pares():
    """Pregunta -> texto del documento que debe recuperar (con su puntaje alto)."""
    h, m = CASOS["historial"], CASOS["memoria"]
    pares = {p: [t] for p, t in zip(h["parafrasis"], h["titulos"])}
    for c in m["relacionadas"]:
        pares[c["pregunta"]] = [x["content"] for x in m["memorias"] if c["fragmento"] in x["content"]]
    return pares


class Reloj:
    def __init__(self):
        self.t = 0.0

    def __call__(self):
        return self.t

    def dormir(self, segundos):
        self.t += segundos


class Coleccion:
    def __init__(self, nombre, atlas):
        self.nombre = nombre
        self.atlas = atlas
        self.docs = {}
        self.insertados = {}
        self.consultas = []
        self.delete_many = MagicMock(side_effect=self._borrar)
        self.insert_many = MagicMock(side_effect=self._insertar)

    def _insertar(self, docs, ordered=True):
        if self.atlas.fallo_insercion.get(self.nombre):
            raise self.atlas.fallo_insercion[self.nombre]
        for d in docs:
            self.docs[d["_id"]] = d
            self.insertados[d["_id"]] = self.atlas.reloj()

    def _borrar(self, filtro):
        prefijo = filtro["_id"]["$regex"].lstrip("^")
        clientes = filtro["metadata.customer_id"]["$in"]
        borrar = [i for i, d in self.docs.items()
                  if i.startswith(prefijo) and d["metadata"]["customer_id"] in clientes]
        for i in borrar:
            del self.docs[i]
        return MagicMock(deleted_count=len(borrar))

    def list_search_indexes(self, nombre):
        cfg = med.COLECCIONES[self.nombre]
        return [{"name": nombre, "queryable": True, "status": "READY",
                 "latestDefinition": {"fields": [{"type": "autoEmbed", "path": cfg["ruta"], "model": "voyage-4"}]}}]

    def aggregate(self, etapas):
        vs = etapas[0]["$vectorSearch"]
        self.consultas.append(etapas)
        cfg = med.COLECCIONES[self.nombre]
        if vs.get("exact") and self.atlas.rechaza_exacta:
            raise OperationFailure("exact no admitido con autoEmbed", code=8)
        if self.atlas.fallo_consulta:
            raise self.atlas.fallo_consulta
        texto = vs["query"]["text"]
        objetivos = self.atlas.pares.get(texto, [texto])
        filas = []
        for _id, d in self.docs.items():
            if _id in self.atlas.nunca_visibles or self.atlas.reloj() - self.insertados[_id] < self.atlas.retraso:
                continue
            cliente_ok = d["metadata"]["customer_id"] == vs["filter"]["metadata.customer_id"]
            vigente = _valor(d, cfg["vence"]) > vs["filter"][cfg["vence"]]["$gt"]
            if not vigente or (not cliente_ok and not self.atlas.fuga):
                continue
            puntaje = 0.9 if _valor(d, cfg["ruta"]) in objetivos else self.atlas.puntaje_base
            filas.append({"_id": _id, "metadata": {"customer_id": d["metadata"]["customer_id"]},
                          "vence": _valor(d, cfg["vence"]), "score": puntaje})
        filas.sort(key=lambda f: (-f["score"], f["_id"]))
        filas = filas[:vs["limit"]]
        if len(etapas) > 2 and "$match" in etapas[2]:
            filas = [f for f in filas if f["metadata"]["customer_id"] == etapas[2]["$match"]["metadata.customer_id"]]
        return iter(filas)


class Atlas:
    """Cliente falso de pymongo con nodos de Atlas."""

    def __init__(self, reloj, nodos=None, directa=False, base_uri=None):
        self.reloj = reloj
        self.options = MagicMock()
        self.options.direct_connection = directa
        self.options.pool_options.tls_allow_invalid_hostnames = False
        self.nodes = nodos if nodos is not None else {("ac-x-shard-00-00.abcd1.mongodb.net", 27017)}
        self.base_uri = base_uri
        self.cerrado = False
        self.pares = _pares()
        self.nunca_visibles = set()
        self.retraso = 0.0
        self.puntaje_base = 0.3
        self.rechaza_exacta = False
        self.fuga = False
        self.fallo_consulta = None
        self.fallo_insercion = {}
        self.colecciones = {n: Coleccion(n, self) for n in med.COLECCIONES}
        self.argumentos = None

    def __call__(self, uri, **opciones):
        self.argumentos = (uri, opciones)
        return self

    def get_default_database(self, default=None):
        return _Nombre(self.base_uri or default)

    def __getitem__(self, nombre):
        db = MagicMock()
        db.name = nombre
        db.client = self
        db.command.return_value = {"ok": 1}
        db.__getitem__.side_effect = self.colecciones.__getitem__
        return db

    def close(self):
        self.cerrado = True


class _Nombre:
    def __init__(self, nombre):
        self.name = nombre


class MedicionTests(unittest.TestCase):
    def setUp(self):
        self.reloj = Reloj()
        self.atlas = Atlas(self.reloj)
        self.dir = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.dir, True)
        self.csv = self.dir / "medicion.csv"

    def ejecutar(self, **opciones):
        valores = dict(ruta_csv=self.csv, fabrica=self.atlas, reloj=self.reloj, dormir=self.reloj.dormir,
                       ahora=lambda: AHORA, tiempo_maximo=60, intervalo=2)
        valores.update(opciones)
        return med.ejecutar(URI, **valores)

    def sin_escrituras(self):
        for c in self.atlas.colecciones.values():
            c.insert_many.assert_not_called()
            c.delete_many.assert_not_called()

    def assertSinSubb(self):
        for c in self.atlas.colecciones.values():
            self.assertEqual([i for i in c.docs if i.startswith("subb-")], [])

    def test_base_no_permitida(self):
        for base in ("wellmart", "admin", "wellmart_prueba2"):
            with self.subTest(base=base), self.assertRaises(med.ErrorMedicion):
                self.ejecutar(base=base)
        self.assertIsNone(self.atlas.argumentos)
        self.atlas.base_uri = "wellmart"
        with self.assertRaises(med.ErrorMedicion):
            self.ejecutar()
        self.assertTrue(self.atlas.cerrado)
        self.sin_escrituras()
        salida, error = io.StringIO(), io.StringIO()
        codigo = self._main(["--base", "wellmart"], salida, error)
        self.assertEqual(codigo, 1)

    def test_host_no_permitido_o_conexion_directa(self):
        casos = [
            ("directa", dict(directa=True)),
            ("host ajeno", dict(nodos={("db.ejemplo.com", 27017)})),
            ("nodos mezclados", dict(nodos={("a.abcd1.mongodb.net", 27017), ("b.mongodb.net.ejemplo.com", 27017)})),
            ("sin nodos", dict(nodos=set())),
        ]
        for nombre, opciones in casos:
            with self.subTest(nombre):
                self.atlas = Atlas(self.reloj, **opciones)
                with self.assertRaises(med.ErrorMedicion):
                    self.ejecutar()
                self.assertTrue(self.atlas.cerrado)
                self.sin_escrituras()

    def test_medicion_completa_borra_y_escribe_csv(self):
        self.atlas.retraso = 5
        resumen = self.ejecutar()
        self.assertSinSubb()
        self.assertTrue(self.atlas.cerrado)
        self.assertEqual(resumen["aislamiento"], [])
        self.assertEqual(resumen["retraso"]["session"]["agotados"], 0)
        self.assertEqual(resumen["retraso"]["session"]["documentos"], 30)
        self.assertEqual(resumen["retraso"]["customer_memory"]["documentos"], 8)
        self.assertGreaterEqual(resumen["retraso"]["total"]["p50"], 5)
        self.assertAlmostEqual(resumen["umbral"]["session"]["umbral"], 0.6)
        self.assertEqual(resumen["umbral"]["session"]["cercanas_que_pasan"], 0)
        self.assertAlmostEqual(resumen["umbral"]["customer_memory"]["umbral"], 0.6)
        self.assertTrue(resumen["exacta"]["session"]["aceptada"])
        sesion = self.atlas.colecciones["session"]
        for etapas in sesion.consultas:
            vs = etapas[0]["$vectorSearch"]
            self.assertEqual(vs["path"], "metadata.title")
            self.assertIn("metadata.customer_id", vs["filter"])
            self.assertIn("$gt", vs["filter"]["expires_at"])
            if not vs.get("exact"):
                self.assertEqual(vs["numCandidates"], 100)
        texto = self.csv.read_text(encoding="utf-8")
        self.assertTrue(texto.startswith("coleccion,grupo,caso,puntaje,posicion,segundos"))
        self.assertIn("parafrasis", texto)
        # Documentos válidos según el validador: tipos long y sin vectores locales.
        docs = sesion.insert_many.call_args.args[0]
        self.assertTrue(all(type(d["last_seq"]).__name__ == "Int64" for d in docs))
        memorias = self.atlas.colecciones["customer_memory"].insert_many.call_args.args[0]
        self.assertFalse(any("memory_embedding" in d or "title_embedding" in d for d in docs + memorias))
        self.assertTrue(all(d["_id"].startswith("subb-") for d in docs + memorias))
        hechos = [d for d in memorias if d["metadata"]["kind"] == "fact"]
        self.assertTrue(hechos and all("key" in d["metadata"] for d in hechos))
        self.assertFalse(any("key" in d["metadata"] for d in memorias if d["metadata"]["kind"] == "summary"))

    def test_uri_ausente_de_csv_salida_y_registros(self):
        salida, error = io.StringIO(), io.StringIO()
        with self.assertLogs(level=logging.DEBUG) as registros:
            logging.getLogger(med.__name__).info("inicio")
            codigo = self._main([], salida, error)
        self.assertEqual(codigo, 0)
        self.assertEqual(self.atlas.argumentos[0], URI)
        textos = [salida.getvalue(), error.getvalue(), self.csv.read_text(encoding="utf-8"), "\n".join(registros.output)]
        for texto in textos:
            self.assertNotIn(SECRETO, texto)
            self.assertNotIn("cluster0.abcd1", texto)
        # También cuando el error nativo trae la URI completa.
        self.atlas.fallo_consulta = ServerSelectionTimeoutError(f"no se pudo conectar a {URI}")
        salida, error = io.StringIO(), io.StringIO()
        self.assertEqual(self._main([], salida, error), 1)
        self.assertNotIn(SECRETO, salida.getvalue() + error.getvalue())
        self.assertNotIn("cluster0.abcd1", salida.getvalue() + error.getvalue())

    def _main(self, argv, salida, error):
        from contextlib import redirect_stderr
        with redirect_stderr(error):
            return med.main(argv + ["--csv", str(self.csv), "--tiempo-maximo", "30"],
                            entrada=io.StringIO(URI + "\n"), salida=salida, fabrica=self.atlas,
                            reloj=self.reloj, dormir=self.reloj.dormir)

    def test_borrado_aunque_la_medicion_falle(self):
        self.atlas.fallo_consulta = OperationFailure("fallo con detalles privados", code=2)
        with self.assertRaises(OperationFailure):
            self.ejecutar()
        self.assertSinSubb()
        for c in self.atlas.colecciones.values():
            self.assertEqual(c.delete_many.call_count, 2)
        # Fallo al insertar la segunda colección: la primera ya tenía documentos.
        self.atlas = Atlas(self.reloj)
        self.atlas.fallo_insercion["customer_memory"] = OperationFailure("Document failed validation", code=121)
        with self.assertRaises(OperationFailure):
            self.ejecutar()
        self.assertTrue(self.atlas.colecciones["session"].insert_many.called)
        self.assertSinSubb()
        self.assertTrue(self.atlas.cerrado)

    def test_documento_que_nunca_aparece_agota_el_tiempo(self):
        self.atlas.nunca_visibles = {"subb-s-a-03", "subb-m-b-1"}
        resumen = self.ejecutar(tiempo_maximo=20, intervalo=2)
        self.assertLessEqual(self.reloj.t, 40)
        self.assertEqual(resumen["retraso"]["session"]["agotados"], 1)
        self.assertEqual(resumen["retraso"]["customer_memory"]["agotados"], 1)
        self.assertEqual(resumen["retraso"]["total"]["agotados"], 2)
        self.assertIn("subb-s-a-03,,,agotado", self.csv.read_text(encoding="utf-8"))
        salida = io.StringIO()
        med.imprimir(resumen, self.csv, salida)
        self.assertIn("1 agotaron el tiempo", salida.getvalue())
        self.assertSinSubb()

    def test_exact_rechazado_sin_abortar(self):
        self.atlas.rechaza_exacta = True
        resumen = self.ejecutar()
        for n in med.COLECCIONES:
            self.assertEqual(resumen["exacta"][n], {"aceptada": False, "codigo": 8})
        salida = io.StringIO()
        med.imprimir(resumen, self.csv, salida)
        self.assertIn("rechazada (código 8)", salida.getvalue())
        self.assertSinSubb()

    def test_umbral_sugerido_con_grupos_solapados(self):
        validos = [0.9] * 16 + [0.8, 0.75, 0.5, None]
        # Dos paráfrasis por debajo de la ajena más alta: el criterio de 18 de 20 aún se cumple.
        umbral = med.umbral_sugerido(validos, [0.6, 0.4, None], 18)
        self.assertEqual(umbral["ajeno_max"], 0.6)
        self.assertEqual(umbral["valido_limite"], 0.75)
        self.assertAlmostEqual(umbral["umbral"], 0.675)
        self.assertIsNone(med.umbral_sugerido(validos, [0.76], 18))
        self.assertIsNone(med.umbral_sugerido([0.7] * 10, [0.7], 10))
        self.assertIsNone(med.umbral_sugerido([0.9] * 9 + [None], [0.1], 10))
        self.atlas.puntaje_base = 0.95
        resumen = self.ejecutar()
        self.assertIsNone(resumen["umbral"]["session"])
        salida = io.StringIO()
        med.imprimir(resumen, self.csv, salida)
        self.assertIn("no existe un umbral", salida.getvalue())

    def test_resultado_de_otro_cliente_es_fallo_de_aislamiento(self):
        self.atlas.fuga = True
        resumen = self.ejecutar()
        motivos = {(f["coleccion"], f["motivo"]) for f in resumen["aislamiento"]}
        self.assertIn(("session", "otro cliente"), motivos)
        self.assertIn(("customer_memory", "otro cliente"), motivos)
        self.assertSinSubb()
        salida, error = io.StringIO(), io.StringIO()
        self.atlas = Atlas(self.reloj)
        self.atlas.fuga = True
        self.assertEqual(self._main([], salida, error), 3)
        self.assertIn("resultados indebidos", salida.getvalue())

    def test_percentil_con_agotados(self):
        self.assertEqual(med.percentil([1, 2, 3, 4], 50), 2)
        self.assertEqual(med.percentil(list(range(1, 21)), 95), 19)
        self.assertEqual(med.percentil([1.0, float("inf")], 95), float("inf"))
        self.assertIsNone(med.percentil([], 50))


if __name__ == "__main__":
    unittest.main()
