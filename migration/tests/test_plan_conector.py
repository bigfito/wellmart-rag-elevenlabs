"""8G y 8H. Dos fuentes de lectura y una sola ruta autorizada para insertar."""

import io
import json
import os
import unittest
from contextlib import redirect_stderr, redirect_stdout
from copy import deepcopy
from datetime import datetime, timedelta
from unittest.mock import patch

from pymongo.errors import OperationFailure

from migration import traslado
from migration.tests.test_aceptacion_traslado import _destino
from migration.tests.test_integridad import AHORA, _muestra
from migration.tests.test_traslado import _HOST, _permisos
from migration.tests.test_verificacion_posterior import _base, _indices
from migration.verificacion_posterior import verificar_indices_conector

_OPCION = "--indices-atlas-stdin"


class TrasladoConectorTests(unittest.TestCase):
    def setUp(self):
        datos = _muestra()
        self.local = _base(datos)
        self.final = _destino(datos)
        destino = deepcopy(self.final)
        for nombre in ("USUARIO", "session", "session_event", "customer_memory"):
            destino[nombre] = []
        self.atlas = _base(destino)
        self.local.command.side_effect = lambda cmd, **kwargs: (
            {"setName": "rs0"} if cmd == "hello" else
            {"authInfo": {"authenticatedUsers": [{"user": "wellmart_app", "db": "admin"}]}}
        )
        self.info = {"authenticatedUsers": [{"user": "wellmart_migracion", "db": "admin"}],
                     "authenticatedUserPrivileges": _permisos()}
        self.atlas.command.return_value = {"authInfo": self.info}
        self.lectura = {"host": _HOST, "database": "wellmart",
                        "inicioUtc": AHORA.isoformat(), "colecciones": {}}
        for nombre in datos:
            indices = _indices(nombre)
            self.lectura["colecciones"][nombre] = {"searchIndexes": indices, "searchIndexesCount": len(indices)}
            self.atlas[nombre].list_search_indexes.side_effect = OperationFailure("dato privado", 13)
        self.enterContext(patch.dict(os.environ, {"WELLMART_ATLAS_HOST": _HOST}))
        self.conectar = self.enterContext(patch.object(
            traslado, "_conectar", return_value=(self.local, self.atlas)))
        self.enterContext(patch("migration.sincronizacion_atlas.datetime")).now.return_value = AHORA
        self.reloj = self.enterContext(patch("migration.verificacion_posterior.datetime", wraps=datetime))
        self.reloj.now.return_value = AHORA

    def test_plan_real_con_dobles_sin_escrituras(self):
        salida = io.StringIO()
        with patch("sys.stdin", io.StringIO(json.dumps(self.lectura))), redirect_stdout(salida):
            self.assertEqual(traslado.main(["plan", _OPCION]), 0)
        self.assertEqual(json.loads(salida.getvalue()), {
            "modo": "plan", "indicesBusqueda": "conector-atlas",
            "conteos": {"USUARIO": 1, "session": 1, "session_event": 2, "customer_memory": 1}})
        for nombre in self.lectura["colecciones"]:
            self.atlas[nombre].index_information.assert_called_once()
            self.atlas[nombre].list_search_indexes.assert_not_called()
            for base in (self.atlas, self.local):
                self.assertEqual(base[nombre].find.call_count, 2)
                base.client.start_session.assert_not_called()

    def test_la_lectura_no_sustituye_la_confirmacion_ni_la_admite_en_otros_modos(self):
        for modo, opciones in (("aplicar", []), ("verificar", ["--confirmar-corte"]), ("plan", ["--confirmar-corte"])):
            with patch("sys.stdin", io.StringIO(json.dumps(self.lectura))), redirect_stderr(io.StringIO()):
                with self.assertRaises(SystemExit):
                    traslado.main([modo, *opciones, _OPCION])
            with self.assertRaises(ValueError):
                traslado.ejecutar(modo, confirmar=bool(opciones), indices_atlas=self.lectura)
        self.conectar.assert_not_called()

    def _habilitar_lote_simulado(self):
        cliente = self.atlas.client
        cliente.options.direct_connection = False
        cliente.options.pool_options.tls_allow_invalid_hostnames = False
        cliente.nodes = {(_HOST, 27017)}
        for nombre, filas in self.final.items():
            if nombre in ("faq", "policy"):
                continue
            coleccion = self.atlas[nombre]
            # Dos lecturas iniciales, dos en la transacción y dos de comprobación.
            coleccion.find.side_effect = [[], [], [], filas, filas, filas]
            coleccion.mock_add_spec(["find", "index_information", "list_search_indexes", "insert_many"],
                                     spec_set=True)
        return cliente.start_session.return_value.__enter__.return_value

    def test_aplicar_confirmado_inserta_solo_altas_en_una_transaccion(self):
        sesion = self._habilitar_lote_simulado()
        salida = io.StringIO()
        with patch("sys.stdin", io.StringIO(json.dumps(self.lectura))), redirect_stdout(salida):
            self.assertEqual(traslado.main(["aplicar", "--confirmar-corte", _OPCION]), 0)
        self.assertEqual(json.loads(salida.getvalue()), {
            "modo": "aplicar", "indicesBusqueda": "conector-atlas",
            "conteos": {"USUARIO": 1, "session": 1, "session_event": 2, "customer_memory": 1}})
        sesion.start_transaction.assert_called_once()
        self.assertIsNone(sesion.start_transaction.return_value.__exit__.call_args.args[0])
        for nombre, filas in self.final.items():
            coleccion = self.atlas[nombre]
            coleccion.list_search_indexes.assert_not_called()
            coleccion.index_information.assert_called_once()
            if nombre not in ("faq", "policy"):
                coleccion.insert_many.assert_called_once_with(filas, ordered=True, session=sesion)

    def test_vencimiento_durante_la_transaccion_impide_confirmar(self):
        sesion = self._habilitar_lote_simulado()

        def retrasar(*args, **kwargs):
            self.reloj.now.return_value = AHORA + timedelta(minutes=6)

        self.atlas["customer_memory"].insert_many.side_effect = retrasar
        with self.assertRaises(ValueError):
            traslado.ejecutar("aplicar", confirmar=True, indices_atlas=self.lectura)
        self.atlas["customer_memory"].insert_many.assert_called_once()
        self.assertIs(sesion.start_transaction.return_value.__exit__.call_args.args[0], ValueError)

    def test_vencimiento_tras_el_inventario_impide_la_primera_insercion(self):
        self._habilitar_lote_simulado()

        def vencer_lectura(*args, **kwargs):
            self.reloj.now.return_value = AHORA + timedelta(minutes=6)
            return self.final["faq"]

        self.atlas["faq"].find.side_effect = vencer_lectura
        with self.assertRaises(ValueError):
            traslado.ejecutar("aplicar", confirmar=True, indices_atlas=self.lectura)
        self.atlas.client.start_session.assert_not_called()
        self.atlas["USUARIO"].insert_many.assert_not_called()

    def test_verificar_concilia_dos_lecturas_y_no_escribe(self):
        for nombre, filas in self.final.items():
            self.atlas[nombre].find.return_value = filas
        salida = io.StringIO()
        with patch("sys.stdin", io.StringIO(json.dumps(self.lectura))), redirect_stdout(salida):
            self.assertEqual(traslado.main(["verificar", _OPCION]), 0)
        self.assertEqual(json.loads(salida.getvalue()), {
            "modo": "verificar", "indicesBusqueda": "conector-atlas",
            "conteos": {n: len(filas) for n, filas in self.final.items()}})
        for nombre in self.final:
            self.atlas[nombre].list_search_indexes.assert_not_called()
            self.atlas[nombre].index_information.assert_called_once()
            for base in (self.local, self.atlas):
                self.assertEqual(base[nombre].find.call_count, 2)
                base.client.start_session.assert_not_called()

    def test_verificar_rechaza_destino_incompleto_aunque_los_indices_sean_correctos(self):
        with self.assertRaisesRegex(ValueError, "Recuento distinto"):
            traslado.ejecutar("verificar", indices_atlas=self.lectura)
        self.atlas.client.start_session.assert_not_called()

    def test_verificar_no_acepta_lectura_caducada_durante_el_cotejo(self):
        for nombre, filas in self.final.items():
            self.atlas[nombre].find.return_value = filas

        def demorar(*args, **kwargs):
            self.reloj.now.return_value = AHORA + timedelta(minutes=6)
            return self.final["faq"]

        self.atlas["faq"].find.side_effect = demorar
        with self.assertRaisesRegex(ValueError, "lectura actual"):
            traslado.ejecutar("verificar", indices_atlas=self.lectura)
        self.atlas.client.start_session.assert_not_called()

    def test_ambos_modos_rechazan_lecturas_incorrectas_sin_abrir_transaccion(self):
        self._habilitar_lote_simulado()
        for nombre in self.final:
            self.atlas[nombre].find.side_effect = None
            self.atlas[nombre].find.return_value = self.final[nombre]
        for modo in ("aplicar", "verificar"):
            for caso in ("host", "vencida", "modelo", "faltante", "ttl", "permisos"):
                lectura = deepcopy(self.lectura)
                ttl = self.atlas["session"].index_information.return_value["session_caducidad"]
                ttl["expireAfterSeconds"] = 0
                self.info["authenticatedUserPrivileges"] = _permisos()
                match caso:
                    case "host":
                        lectura["host"] = "otro.mongodb.net"
                    case "vencida":
                        lectura["inicioUtc"] = (AHORA - timedelta(minutes=6)).isoformat()
                    case "modelo":
                        vector = lectura["colecciones"]["faq"]["searchIndexes"][0]
                        vector["latestDefinition"]["fields"][0]["model"] = "otro"
                    case "faltante":
                        del lectura["colecciones"]["session_event"]
                    case "ttl":
                        ttl["expireAfterSeconds"] = 1
                    case "permisos":
                        self.info["authenticatedUserPrivileges"][0]["actions"].append("remove")
                with self.subTest(modo=modo, caso=caso), self.assertRaises(ValueError):
                    traslado.ejecutar(modo, confirmar=modo == "aplicar", indices_atlas=lectura)
                self.atlas.client.start_session.assert_not_called()

    def test_denegacion_directa_detiene_todos_los_modos_sin_fallback(self):
        for args in (["plan"], ["aplicar", "--confirmar-corte"], ["verificar"]):
            salida = io.StringIO()
            with redirect_stderr(salida), patch.object(traslado, "sincronizar") as sincronizar:
                self.assertEqual(traslado.main(args), 1)
                sincronizar.assert_not_called()
            self.assertIn("$listSearchIndexes (13)", salida.getvalue())
            self.assertNotIn("dato privado", salida.getvalue())
            self.assertIn(_OPCION, salida.getvalue())

    def test_rechaza_destino_erroneo_lectura_vencida_futura_o_sin_zona(self):
        ahora = AHORA
        for cambio in ({"host": "otro.mongodb.net"}, {"database": "otra"},
                       {"inicioUtc": (ahora - timedelta(minutes=6)).isoformat()},
                       {"inicioUtc": (ahora + timedelta(minutes=1)).isoformat()},
                       {"inicioUtc": "2026-12-14T12:00:00"}):
            with self.subTest(cambio=cambio), self.assertRaises(ValueError):
                verificar_indices_conector(self.atlas, _HOST, self.lectura | cambio)

    def test_exige_seis_colecciones_y_recuentos_exactos(self):
        for caso in ("falta", "extra", "recuento", "nulo"):
            lectura = deepcopy(self.lectura)
            colecciones = lectura["colecciones"]
            match caso:
                case "falta":
                    del colecciones["USUARIO"]
                case "extra":
                    colecciones["otra"] = colecciones["USUARIO"]
                case "recuento":
                    colecciones["faq"]["searchIndexesCount"] = 1
                case "nulo":
                    colecciones["session_event"]["searchIndexes"] = None
            with self.subTest(caso=caso), self.assertRaises(ValueError):
                verificar_indices_conector(self.atlas, _HOST, lectura)

    def test_no_admite_indices_degradados_ni_modelo_distinto(self):
        for campo in ("status", "queryable", "model", "duplicado"):
            lectura = deepcopy(self.lectura)
            indices = lectura["colecciones"]["faq"]["searchIndexes"]
            if campo == "model":
                indices[0]["latestDefinition"]["fields"][0]["model"] = "otro"
            elif campo == "duplicado":
                indices[1] = indices[0]
            else:
                indices[0][campo] = False
            with self.subTest(campo=campo), self.assertRaises(ValueError):
                verificar_indices_conector(self.atlas, _HOST, lectura)

    def test_no_reemplaza_ttl_ni_privilegios(self):
        with patch.object(traslado, "sincronizar") as sincronizar:
            self.atlas["session"].index_information.return_value["session_caducidad"]["expireAfterSeconds"] = 1
            with self.assertRaises(ValueError):
                traslado.ejecutar("plan", indices_atlas=self.lectura)
            self.atlas["session"].index_information.return_value["session_caducidad"]["expireAfterSeconds"] = 0
            self.info["authenticatedUserPrivileges"][0]["actions"].append("remove")
            with self.assertRaises(ValueError):
                traslado.ejecutar("plan", indices_atlas=self.lectura)
            sincronizar.assert_not_called()

    def test_json_invalido_o_ambiguo_no_conecta_ni_expone_valores(self):
        for args in (["plan"], ["aplicar", "--confirmar-corte"], ["verificar"]):
            for texto in ("", "null", "[]", '{"host":"privado","host":"otro"}', '{"a":"privado"'):
                salida = io.StringIO()
                with patch("sys.stdin", io.StringIO(texto)), redirect_stderr(salida):
                    self.assertEqual(traslado.main([*args, _OPCION]), 1)
                self.assertNotIn("privado", salida.getvalue())
        self.conectar.assert_not_called()
