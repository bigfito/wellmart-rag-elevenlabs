"""8H sin red, escrituras ni juez externo. Las actas de estas pruebas son ficticias."""

import json
import unittest
from copy import deepcopy
from unittest.mock import MagicMock, patch

from pymongo.errors import OperationFailure

from migration.tests.test_aceptacion_traslado import _destino
from migration.tests.test_integridad import AHORA, _muestra
from migration.verificacion_posterior import (
    _PREGUNTAS,
    huella_muestra,
    verificar,
    verificar_indices,
    verificar_rf41,
)


def _indices(nombre):
    base = {"status": "READY", "queryable": True}
    if nombre in {"USUARIO", "session_event"}:
        return []
    campo = {"type": "autoEmbed", "path": "content", "model": "voyage-4", "modality": "text"}
    if nombre in {"customer_memory", "session"}:
        campo = {"type": "vector", "numDimensions": 1024, "similarity": "cosine",
                 "path": "memory_embedding" if nombre == "customer_memory" else "title_embedding"}
    prefijo = "memory" if nombre == "customer_memory" else nombre
    conocimiento = nombre in {"faq", "policy"}
    filtro = {"type": "filter", "path": "metadata.locale" if conocimiento else "metadata.customer_id"}
    resultado = [{**base, "name": prefijo + "_vector_index", "type": "vectorSearch",
                  "latestDefinition": {"fields": [campo, filtro]}}]
    if nombre != "customer_memory":
        texto = prefijo + ("_search_index" if conocimiento else "_text_index")
        resultado.append({**base, "name": texto, "type": "search"})
    return resultado


def _base(datos):
    base = MagicMock()
    base.name = "wellmart"
    colecciones = {}
    for n, filas in datos.items():
        c = MagicMock(spec_set=["find", "list_search_indexes", "index_information"])
        c.find.return_value = filas
        c.list_search_indexes.return_value = _indices(n)
        ttl = {}
        if n in {"session", "session_event", "customer_memory"}:
            ruta = "metadata.expires_at" if n == "customer_memory" else "expires_at"
            prefijo = {"session": "session", "session_event": "evento", "customer_memory": "memoria"}[n]
            ttl[prefijo + "_caducidad"] = {"expireAfterSeconds": 0, "key": [(ruta, 1)]}
        c.index_information.return_value = ttl
        colecciones[n] = c
    base.list_collection_names.return_value = list(colecciones)
    base.__getitem__.side_effect = colecciones.__getitem__
    return base


class AtlasPosteriorTests(unittest.TestCase):
    def setUp(self):
        datos = _muestra()
        self.local = _base(datos)
        self.atlas = _base(_destino(datos))

    @patch("migration.verificacion_posterior.datetime")
    def test_concilia_con_dos_lecturas_y_no_escribe(self, reloj):
        reloj.now.return_value = AHORA
        self.assertEqual(verificar_indices(self.atlas), {"busqueda": 7, "ttl": 3})
        self.assertEqual(verificar(self.local, self.atlas), {n: len(v) for n, v in _muestra().items()})
        for db in (self.local, self.atlas):
            for n in _muestra():
                self.assertEqual(db[n].find.call_count, 2)

    def test_rechaza_cliente_repetido_y_base_equivocada(self):
        with self.assertRaises(ValueError):
            verificar(self.local, self.local)
        self.atlas.name = "wellmart_prueba"
        with self.assertRaises(ValueError):
            verificar_indices(self.atlas)

    def test_rechaza_indice_ausente_duplicado_no_listo_o_extra(self):
        for accion in ("ausente", "duplicado", "estado", "consultable", "operadores"):
            atlas = _base(_muestra())
            indices = atlas["faq"].list_search_indexes.return_value
            match accion:
                case "ausente":
                    indices.pop()
                case "duplicado":
                    indices.append(indices[0])
                case "estado":
                    indices[0]["status"] = "BUILDING"
                case "consultable":
                    indices[0]["queryable"] = False
                case "operadores":
                    atlas["USUARIO"].list_search_indexes.return_value.append(indices[0])
            with self.subTest(accion=accion), self.assertRaises(ValueError):
                verificar_indices(atlas)

    def test_rechaza_cambio_de_modelo_campo_modalidad_o_dimension(self):
        for nombre, clave, valor in [
            ("faq", "model", "otro"), ("policy", "path", "metadata"),
            ("policy", "modality", "image"), ("faq", "type", "vector"),
            ("session", "numDimensions", 2048), ("customer_memory", "type", "autoEmbed")
        ]:
            atlas = _base(_muestra())
            indice = atlas[nombre].list_search_indexes.return_value[0]
            indice["latestDefinition"]["fields"][0][clave] = valor
            with self.subTest(campo=clave), self.assertRaises(ValueError):
                verificar_indices(atlas)

    def test_rechaza_ttl_incompatible_parcial_o_adicional(self):
        for campo in ({"expireAfterSeconds": 1}, {"key": [("expires_at", 1)]},
                      {"partialFilterExpression": {"metadata.kind": "fact"}}):
            atlas = _base(_muestra())
            atlas["customer_memory"].index_information.return_value["memoria_caducidad"].update(campo)
            with self.assertRaises(ValueError):
                verificar_indices(atlas)
        self.atlas["USUARIO"].index_information.return_value["extra"] = {"expireAfterSeconds": 0}
        with self.assertRaises(ValueError):
            verificar_indices(self.atlas)

    def test_no_expone_la_excepcion_del_driver(self):
        self.atlas["policy"].list_search_indexes.side_effect = OperationFailure("dato privado")
        with self.assertRaises(ValueError) as error:
            verificar_indices(self.atlas)
        self.assertNotIn("privado", str(error.exception))
        self.assertTrue(error.exception.__suppress_context__)


class EvidenciaTests(unittest.TestCase):
    def setUp(self):
        self.informe = {"modo": "real", "resultado": "aprobado", "totalPreguntas": 30, "evaluadas": 30,
                        "omitidas": 0, "aciertos": 27, "preguntas": [], "muestrasJuez": []}
        self.juez = {"entradas": []}
        self.acta = []
        for n, caso in enumerate(json.loads(_PREGUNTAS.read_text(encoding="utf-8"))["preguntas"]):
            comun = {"id": caso["id"], "respuesta": "Prueba", "herramientas": [], "citas": [],
                     "estado": "CON_FUENTES", "posiciones": []}
            veredicto = {"frase": "Frase de prueba", "veredicto": "respaldada"}
            self.informe["preguntas"].append({
                **comun, "grupo": caso["grupo"], "acierto": n >= 3, "incompleta": False,
                "veredictos": [veredicto]
            })
            self.juez["entradas"].append({
                **deepcopy(comun), "datos": {"pregunta": caso["texto"]}, "citasNoVigentes": []
            })
            if 3 <= n < 8:
                muestra = {"id": caso["id"], "veredicto": deepcopy(veredicto), "fuente": "Prueba"}
                self.informe["muestrasJuez"].append(muestra)
                self.acta.append({"huella": huella_muestra(muestra), "confirmado": True,
                                  "justificacion": "Prueba sintética"})

    def test_umbral_exacto_con_cinco_comprobaciones(self):
        self.assertEqual(verificar_rf41(self.informe, self.juez, self.acta), {
            "evaluadas": 30, "aciertos": 27, "criticos": 9, "citasNoVigentes": 0, "revisiones": 5
        })

    def test_rechaza_simulacion_parcial_y_totales_inflados(self):
        for cambio in [{"modo": "simulado"}, {"evaluadas": 3}, {"aciertos": 30}, {"omitidas": 1},
                       {"resultado": "incompleto"}]:
            with self.subTest(cambio=cambio), self.assertRaises(ValueError):
                verificar_rf41({**self.informe, **cambio}, self.juez, self.acta)
        self.informe["preguntas"][3]["acierto"] = False
        self.informe["aciertos"] = 26
        with self.assertRaises(ValueError):
            verificar_rf41(self.informe, self.juez, self.acta)

    def test_critico_fallido_aunque_haya_27_aciertos(self):
        self.informe["preguntas"][0]["acierto"] = True
        for n in range(21, 30):
            informe = deepcopy(self.informe)
            informe["preguntas"][n]["acierto"] = False
            with self.assertRaises(ValueError):
                verificar_rf41(informe, self.juez, self.acta)

    def test_rechaza_entradas_duplicadas_ausentes_no_vigentes_o_de_otra_corrida(self):
        for cambio in [{"id": "Q30"}, {"citasNoVigentes": ["FAQ"]}, {"citas": ["FAQ"]},
                       {"respuesta": "Otra"}, {"datos": {"pregunta": "Otra"}}]:
            juez = deepcopy(self.juez)
            juez["entradas"][0].update(cambio)
            with self.assertRaises(ValueError):
                verificar_rf41(self.informe, juez, self.acta)
        self.juez["entradas"].pop()
        with self.assertRaises(ValueError):
            verificar_rf41(self.informe, self.juez, self.acta)

    def test_muestras_sin_acta_no_acreditan_revision(self):
        for acta in [[], self.acta[:4], self.acta[:1] * 5,
                     [*self.acta[:4], {**self.acta[4], "confirmado": False}],
                     [*self.acta[:4], {**self.acta[4], "justificacion": ""}]]:
            with self.assertRaises(ValueError):
                verificar_rf41(self.informe, self.juez, acta)
        self.informe["muestrasJuez"][0]["fuente"] = "Otra fuente"
        with self.assertRaises(ValueError):
            verificar_rf41(self.informe, self.juez, self.acta)
