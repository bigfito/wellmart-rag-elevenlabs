"""Pruebas de reversión sin red, archivos de datos, Atlas ni Docker."""

import json
import unittest
from copy import deepcopy
from datetime import datetime, timezone
from unittest.mock import patch

from bson import BSON, Int64

from migration import rehidratar_locales as local


def instantanea():
    return {c: [] for c in ("faq", "policy", "session", "customer_memory", "session_event", "USUARIO")}


def crudo():
    return [3.0, 4.0] + [0.0] * 1022 + [5.0] * 1024


def unitario():
    return [1.0] + [0.0] * 1023


class PruebasRehidratacion(unittest.TestCase):
    def setUp(self):
        self.http = self.enterContext(patch.object(local, "HTTPConnection"))
        self.conexion = self.http.return_value
        self.respuesta = self.conexion.getresponse.return_value
        self.respuesta.status = 200
        self.respuesta.read.return_value = json.dumps({"data": [{"index": 0, "embedding": crudo()}]})

    def test_texto_vivo_prefijo_nfc_orden_recorte_y_tipos_bson(self):
        origen = instantanea()
        origen["faq"] = [{"_id": "A", "content": "Edicio\u0301n", "faq_embedding": unitario()}]
        origen["policy"] = [{"_id": "B", "content": "Texto posterior"}]
        origen["session"] = [{"metadata": {"customer_id": Int64(8)}, "event_version": Int64(5)}]
        origen["session_event"] = [{"seq": Int64(5), "payload": "Mensaje privado"}]
        origen["USUARIO"] = [{"username": "operador.privado"}]
        inicial = BSON.encode(origen)
        self.respuesta.read.return_value = json.dumps({"data": [
            {"index": 1, "embedding": [-1.0] * 2048},
            {"index": 0, "embedding": crudo()},
        ]})
        resultado = local.rehidratar(origen, puerto=18082)
        self.http.assert_called_once_with("127.0.0.1", 18082, timeout=120)
        metodo, ruta, cuerpo, _ = self.conexion.request.call_args.args
        self.assertEqual((metodo, ruta), ("POST", "/v1/embeddings"))
        self.assertEqual(json.loads(cuerpo), {"input": [
            "Represent the document for retrieval: Edición",
            "Represent the document for retrieval: Texto posterior",
        ]})
        self.assertEqual(resultado["faq"][0].pop("faq_embedding"), [0.6, 0.8] + [0.0] * 1022)
        self.assertEqual(resultado["policy"][0].pop("policy_embedding"), [-0.03125] * 1024)
        self.assertEqual(BSON.encode(origen), inicial)
        origen["faq"][0].pop("faq_embedding")
        self.assertEqual(BSON.encode(resultado), BSON.encode(origen))

    def test_dos_ejecuciones_preservan_cambios_y_no_reviven_borrados(self):
        origen = instantanea()
        origen["faq"] = [{"_id": "A", "content": "Última edición"}]
        origen["session"] = [{"metadata": {"title": "Título"}, "title_embedding": unitario()}]
        origen["customer_memory"] = [{
            "content": "Preferencia actualizada",
            "metadata": {"expires_at": datetime(2027, 1, 1, tzinfo=timezone.utc), "customer_id": Int64(7)},
            "memory_embedding": unitario(),
        }]
        primero = local.rehidratar(origen)
        segundo = local.rehidratar(primero)
        self.assertEqual(BSON.encode(primero), BSON.encode(segundo))
        for nombre in ("session", "customer_memory"):
            self.assertEqual(BSON.encode(primero[nombre][0]), BSON.encode(origen[nombre][0]))
        segundo["faq"].clear()
        self.assertEqual(local.rehidratar(segundo)["faq"], [])
        self.assertEqual(len(primero["faq"]), 1)
        self.assertEqual(self.http.call_count, 2)

    def test_repara_solo_operativos_ausentes_o_invalidos(self):
        for vector in (None, [1.0], [0.0] * 1024, [1] + [0.0] * 1023,
                       [float("nan")] * 1024, [float("inf")] * 1024, [1.0] * 1024):
            with self.subTest(tipo=type(vector).__name__):
                origen = instantanea()
                origen["session"] = [{"metadata": {"title": "Título"}}]
                origen["customer_memory"] = [{"content": "Memoria", "memory_embedding": vector}]
                self.respuesta.read.return_value = json.dumps({"data": [
                    {"index": 0, "embedding": crudo()}, {"index": 1, "embedding": crudo()},
                ]})
                copia = local.rehidratar(origen)
                self.assertTrue(local.vector_valido(copia["session"][0]["title_embedding"]))
                self.assertTrue(local.vector_valido(copia["customer_memory"][0]["memory_embedding"]))
                self.assertEqual(json.loads(self.conexion.request.call_args.args[2])["input"], [
                    "Represent the document for retrieval: Título",
                    "Represent the document for retrieval: Memoria",
                ])
                self.http.reset_mock()
                local.rehidratar(copia)
                self.http.assert_not_called()

    def test_rechaza_malformados_antes_de_enviar(self):
        for puerto in (0, -1, True, 65536, "8082@ejemplo.test"):
            with self.assertRaises(ValueError):
                local.rehidratar(instantanea(), puerto=puerto)
        with self.assertRaises(ValueError):
            local.rehidratar({"faq": []})
        for sesion in ({"metadata": {}, "title_embedding": unitario()}, {"metadata": {"title": " "}}):
            origen = instantanea()
            origen["faq"] = [{"content": "Correcto"}]
            origen["session"] = [sesion]
            with self.assertRaises(ValueError):
                local.rehidratar(origen)
        self.http.assert_not_called()

    def test_rechaza_redireccion_y_cierra_conexion(self):
        origen = instantanea()
        origen["policy"] = [{"content": "Sección nueva"}]
        self.respuesta.status = 307
        with self.assertRaisesRegex(RuntimeError, "307"):
            local.rehidratar(origen)
        self.http.assert_called_once()
        self.respuesta.read.assert_not_called()
        self.conexion.close.assert_called_once()

    def test_rechaza_indices_invalidos_o_vectores_corruptos(self):
        origen = instantanea()
        origen["faq"] = [{"content": "Pregunta"}]
        for i, vector in ((-1, crudo()), (True, crudo()), (1, crudo()), (0, [0.0] * 2048),
                          (0, [False] * 2048), (0, unitario()), (0, crudo()[:-1] + [float("nan")]),
                          (0, crudo()[:-1] + [10**400])):
            self.respuesta.read.return_value = json.dumps({"data": [{"index": i, "embedding": vector}]})
            with self.assertRaises(ValueError):
                local.rehidratar(origen)
        origen["policy"] = [{"content": "Otra pregunta"}]
        self.respuesta.read.return_value = json.dumps({"data": [{"index": 0, "embedding": crudo()}] * 2})
        with self.assertRaises(ValueError):
            local.rehidratar(origen)

    def test_fallo_del_segundo_lote_no_cambia_el_origen(self):
        origen = instantanea()
        origen["faq"] = [{"content": f"Edición {i}"} for i in range(17)]
        inicial = deepcopy(origen)
        self.respuesta.read.side_effect = [
            json.dumps({"data": [{"index": i, "embedding": crudo()} for i in range(16)]}),
            json.dumps({"data": []}),
        ]
        with self.assertRaises(ValueError):
            local.rehidratar(origen)
        self.assertEqual(self.http.call_count, 2)
        self.assertEqual(origen, inicial)
