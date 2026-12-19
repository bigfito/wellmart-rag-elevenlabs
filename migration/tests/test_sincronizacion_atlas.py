"""RF-64. Simulación sin red de la preparación, el lote y la aceptación."""

import unittest
from copy import deepcopy
from unittest.mock import MagicMock, patch

from bson import BSON
from pymongo.errors import OperationFailure

from migration.sincronizacion_atlas import sincronizar
from migration.tests.test_aceptacion_traslado import _destino
from migration.tests.test_integridad import AHORA, _muestra


def _base():
    db = MagicMock()
    db.name = "wellmart"
    db.client.nodes = {("nodo.ejemplo.mongodb.net", 27017)}
    db.client.options.direct_connection = False
    db.client.options.pool_options.tls_allow_invalid_hostnames = False
    db.command.return_value = {
        "authInfo": {"authenticatedUsers": [{"user": "wellmart_migracion", "db": "admin"}]}
    }
    db.__getitem__.side_effect = {n: MagicMock() for n in _muestra()}.__getitem__
    return db


class SincronizacionAtlasTests(unittest.TestCase):
    def setUp(self):
        reloj = self.enterContext(patch("migration.sincronizacion_atlas.datetime"))
        reloj.now.return_value = AHORA
        self.captura = self.enterContext(patch("migration.sincronizacion_atlas.capturar"))
        self.origen = _base()
        self.destino = _base()
        self.local = _muestra()
        self.final = _destino(self.local)
        self.atlas = {n: filas if n in ("faq", "policy") else [] for n, filas in self.final.items()}
        self.altas = {"USUARIO": 1, "session": 1, "session_event": 2, "customer_memory": 1}
        self.captura.side_effect = [self.local, self.atlas, self.local, self.local, self.final]
        self.sesion = self.destino.client.start_session.return_value.__enter__.return_value
        self.transaccion = self.sesion.start_transaction.return_value
        for n in self.atlas:
            self.destino[n].find.side_effect = [self.atlas[n], self.final[n]]

    def ejecutar(self, **opciones):
        return sincronizar(self.origen, self.destino, **opciones)

    def sin_escrituras(self):
        for db in (self.origen, self.destino):
            for n in self.local:
                db[n].insert_many.assert_not_called()

    def test_por_omision_solo_informa_conteos(self):
        self.assertEqual(self.ejecutar(), self.altas)
        self.destino.client.start_session.assert_not_called()
        self.sin_escrituras()

    def test_rechaza_activacion_ambigua_misma_conexion_y_otra_base(self):
        for valor in (1, "false", "true", None):
            with self.assertRaises(ValueError):
                self.ejecutar(aplicar=valor)
        for db in (self.origen, self.destino):
            db.name = "otra"
            with self.assertRaises(ValueError):
                self.ejecutar(aplicar=True)
            db.name = "wellmart"
        self.destino.client = self.origen.client
        with self.assertRaises(ValueError):
            self.ejecutar(aplicar=True)
        self.captura.assert_not_called()
        self.sin_escrituras()

    def test_deniega_credenciales_ajenas_multiples_o_ausentes(self):
        correcto = {"user": "wellmart_migracion", "db": "admin"}
        for cuentas in ([], [correcto, correcto], [dict(correcto, user="wellmart_app")],
                        [dict(correcto, user="wellmart_alta")], [dict(correcto, db="wellmart")]):
            self.destino.command.return_value = {"authInfo": {"authenticatedUsers": cuentas}}
            with self.assertRaises(ValueError):
                self.ejecutar(aplicar=True)
        self.captura.assert_not_called()
        self.sin_escrituras()

    def test_deniega_destino_local_inseguro_sin_nodos_o_con_nodos_mezclados(self):
        cliente = self.destino.client
        validos = cliente.nodes
        for nodos in (set(), {("127.0.0.1", 27017)}, validos | {("ejemplo.mongodb.net.invalid", 27017)}):
            cliente.nodes = nodos
            with self.assertRaises(ValueError):
                self.ejecutar(aplicar=True)
        cliente.nodes = validos
        cliente.options.direct_connection = True
        with self.assertRaises(ValueError):
            self.ejecutar(aplicar=True)
        cliente.options.direct_connection = False
        cliente.options.pool_options.tls_allow_invalid_hostnames = True
        with self.assertRaises(ValueError):
            self.ejecutar(aplicar=True)
        self.captura.assert_not_called()
        self.sin_escrituras()

    def test_diferencia_de_conocimiento_impide_iniciar_la_transaccion(self):
        for extremo in (0, 1):
            actuales = [deepcopy(self.local), deepcopy(self.atlas)]
            actuales[extremo]["faq"][0]["content"] = "edición posterior"
            self.captura.side_effect = actuales
            with self.assertRaises(ValueError):
                self.ejecutar(aplicar=True)
        self.destino.client.start_session.assert_not_called()
        self.sin_escrituras()

    def test_inserta_unicamente_altas_con_la_misma_sesion_y_concilia_despues(self):
        antes = BSON.encode({"origen": self.local, "destino": self.atlas})
        self.assertEqual(self.ejecutar(aplicar=True), self.altas)
        self.assertEqual(antes, BSON.encode({"origen": self.local, "destino": self.atlas}))
        opciones = self.sesion.start_transaction.call_args.kwargs
        self.assertEqual(opciones["read_concern"].level, "snapshot")
        self.assertEqual(opciones["write_concern"].document, {"w": "majority"})
        for n in self.local:
            self.origen[n].insert_many.assert_not_called()
            if n in self.altas:
                self.destino[n].insert_many.assert_called_once_with(
                    self.local[n], ordered=True, session=self.sesion
                )
            else:
                self.destino[n].insert_many.assert_not_called()
        self.assertIsNone(self.transaccion.__exit__.call_args.args[0])
        self.assertEqual(self.captura.call_count, 5)

    def test_cambio_de_destino_al_iniciar_lote_impide_altas(self):
        self.destino["USUARIO"].find.side_effect = [self.final["USUARIO"]]
        with self.assertRaises(ValueError):
            self.ejecutar(aplicar=True)
        self.sin_escrituras()
        self.assertIs(self.transaccion.__exit__.call_args.args[0], ValueError)

    def test_cambio_de_origen_durante_lote_aborta_antes_de_confirmar(self):
        actual = deepcopy(self.local)
        actual["customer_memory"].clear()
        self.captura.side_effect = [self.local, self.atlas, actual]
        with self.assertRaises(ValueError):
            self.ejecutar(aplicar=True)
        self.assertIs(self.transaccion.__exit__.call_args.args[0], ValueError)

    def test_inventario_transaccional_incompleto_aborta(self):
        self.destino["session_event"].find.side_effect = [[], []]
        with self.assertRaises(ValueError):
            self.ejecutar(aplicar=True)
        self.assertIs(self.transaccion.__exit__.call_args.args[0], ValueError)

    def _fallo_sin_reintento(self):
        with self.assertRaises(RuntimeError) as error:
            self.ejecutar(aplicar=True)
        self.assertNotIn("dato sensible", str(error.exception))
        self.assertTrue(error.exception.__suppress_context__)
        self.destino["USUARIO"].insert_many.assert_called_once()
        self.destino.client.start_session.assert_called_once()

    def test_fallo_de_escritura_no_expone_datos_ni_repite(self):
        self.destino["session"].insert_many.side_effect = OperationFailure("dato sensible")
        self._fallo_sin_reintento()
        self.destino["session_event"].insert_many.assert_not_called()
        self.assertIs(self.transaccion.__exit__.call_args.args[0], OperationFailure)

    def test_fallo_de_confirmacion_no_expone_datos_ni_repite(self):
        self.transaccion.__exit__.side_effect = OperationFailure("dato sensible")
        self._fallo_sin_reintento()
        self.assertIsNone(self.transaccion.__exit__.call_args.args[0])

    def test_diferencia_despues_de_confirmar_exige_revision(self):
        self.captura.side_effect = [self.local, self.atlas, self.local, self.local, self.atlas]
        with self.assertRaisesRegex(ValueError, "aceptación posterior"):
            self.ejecutar(aplicar=True)
        self.assertIsNone(self.transaccion.__exit__.call_args.args[0])
        self.destino.client.start_session.assert_called_once()

    def test_reenvio_con_captura_nueva_no_inserta_duplicados(self):
        self.captura.side_effect = [self.local, self.final]
        self.atlas = self.final
        self.assertEqual(self.ejecutar(aplicar=True), dict.fromkeys(self.altas, 0))
        self.destino.client.start_session.assert_not_called()
        self.sin_escrituras()
