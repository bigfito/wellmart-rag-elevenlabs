"""Interfaz de 8G. Todas las conexiones son dobles sin red."""

import io
import os
import secrets
import unittest
from contextlib import ExitStack, redirect_stderr, redirect_stdout
from unittest.mock import MagicMock, patch

from pymongo.errors import OperationFailure

from migration import traslado

_HOST = "piloto.ejemplo.mongodb.net"


def _permisos():
    return [
        {
            "resource": {"db": "wellmart", "collection": n},
            "actions": ["find", "listIndexes", "listSearchIndexes"]
            + ([] if n in ("faq", "policy") else ["insert"]),
        }
        for n in ("USUARIO", "session", "customer_memory", "session_event", "faq", "policy")
    ]


class InterfazTests(unittest.TestCase):
    def setUp(self):
        entorno = {
            "WELLMART_ATLAS_HOST": _HOST,
            "MONGO_PORT": "27187",
            "WELLMART_LOCAL_PASSWORD": secrets.token_hex(),
            "WELLMART_MIGRACION_PASSWORD": secrets.token_hex(),
        }
        self.enterContext(patch.dict(os.environ, entorno))
        self.crear = self.enterContext(patch.object(traslado, "MongoClient"))

    def test_omision_es_solo_plan_sin_archivos(self):
        with patch.object(traslado, "ejecutar", return_value={"session": 0}) as llamada:
            with redirect_stdout(io.StringIO()):
                self.assertEqual(traslado.main([]), 0)
            llamada.assert_called_once_with("plan", confirmar=False)

    def test_aplicar_requiere_confirmacion_completa(self):
        for args in (["aplicar"], ["plan", "--confirmar-corte"], ["aplicar", "--confirmar"]):
            with redirect_stderr(io.StringIO()), self.assertRaises(SystemExit):
                traslado.main(args)
        with self.assertRaises(ValueError):
            traslado.ejecutar("aplicar")
        with self.assertRaises(ValueError):
            traslado.ejecutar("aplicar", confirmar=1)
        self.crear.assert_not_called()

    def test_rechaza_opciones_retiradas_antes_de_conectar(self):
        for args in (["respaldar"], ["aplicar", "--confirmar-corte", "--carpeta", "datos"]):
            with self.subTest(args=args), redirect_stderr(io.StringIO()), self.assertRaises(SystemExit) as error:
                traslado.main(args)
            self.assertEqual(error.exception.code, 2)
        self.crear.assert_not_called()

    def test_no_admite_uri_ni_otro_dominio_como_host(self):
        for host in ("", "localhost", "db.mongodb.net.ejemplo", "foo@db.mongodb.net",
                     "db.mongodb.net:27017", "db.mongodb.net/?tls=false", "mongodb+srv://db.mongodb.net",
                     "db..mongodb.net", "db.mongodb.net.", "-db.mongodb.net"):
            with self.subTest(host=host), patch.dict(os.environ, WELLMART_ATLAS_HOST=host):
                with self.assertRaises(ValueError):
                    traslado.ejecutar("plan")
        self.crear.assert_not_called()

    def test_conecta_con_cuentas_independientes_y_tls(self):
        with ExitStack() as pila:
            traslado._conectar(pila, *traslado._destinos())
        origen, destino = self.crear.call_args_list
        self.assertEqual(origen.args, ("127.0.0.1", 27187))
        self.assertTrue(origen.kwargs["directConnection"])
        self.assertEqual(origen.kwargs["username"], "wellmart_app")
        self.assertEqual(destino.args, (f"mongodb+srv://{_HOST}/wellmart",))
        self.assertTrue(destino.kwargs["tls"])
        self.assertFalse(destino.kwargs["retryWrites"])
        self.assertEqual(destino.kwargs["username"], "wellmart_migracion")

    def test_permisos_incompletos_o_excesivos(self):
        reglas = _permisos()
        traslado._permisos({"authenticatedUserPrivileges": reglas})
        for extra in ({"resource": {"cluster": True}, "actions": ["serverStatus"]},
                      {"resource": {"db": "wellmart", "collection": "faq"}, "actions": ["insert"]},
                      {"resource": {"db": "wellmart", "collection": ""}, "actions": ["find"]}):
            with self.assertRaises(ValueError):
                traslado._permisos({"authenticatedUserPrivileges": reglas + [extra]})
        with self.assertRaises(ValueError):
            traslado._permisos({"authenticatedUserPrivileges": reglas[1:]})

    def test_rechaza_cuenta_distinta_antes_de_leer(self):
        base = MagicMock()
        base.command.return_value = {"authInfo": {"authenticatedUsers": [{"db": "admin", "user": "otra"}]}}
        with patch.object(traslado, "_conectar", return_value=(base, MagicMock())), \
             patch.object(traslado, "sincronizar") as leer, self.assertRaises(ValueError):
            traslado.ejecutar("plan")
        leer.assert_not_called()

    def test_aplicacion_confirmada_usa_solo_las_conexiones(self):
        origen, atlas = MagicMock(), MagicMock()
        with patch.object(traslado, "_conectar", return_value=(origen, atlas)), \
             patch.object(traslado, "_identidades") as identidades, \
             patch.object(traslado, "verificar_indices") as indices, \
             patch.object(traslado, "sincronizar", return_value={"session": 2}) as sincronizar, \
             redirect_stdout(io.StringIO()):
            self.assertEqual(traslado.main(["aplicar", "--confirmar-corte"]), 0)
            identidades.assert_called_once_with(origen, atlas)
            indices.assert_called_once_with(atlas)
            sincronizar.assert_called_once_with(origen, atlas, aplicar=True)

    def test_plan_no_habilita_escrituras(self):
        origen, atlas = MagicMock(), MagicMock()
        with patch.object(traslado, "_conectar", return_value=(origen, atlas)), \
             patch.object(traslado, "_identidades"), patch.object(traslado, "verificar_indices"), \
             patch.object(traslado, "sincronizar") as sincronizar:
            traslado.ejecutar("plan")
            sincronizar.assert_called_once_with(origen, atlas, aplicar=False)

    def test_verificacion_no_invoca_sincronizacion(self):
        with patch.object(traslado, "_conectar", return_value=(MagicMock(), MagicMock())), \
             patch.object(traslado, "_identidades"), patch.object(traslado, "verificar", return_value={}), \
             patch.object(traslado, "sincronizar") as escribir:
            self.assertEqual(traslado.ejecutar("verificar"), {})
            escribir.assert_not_called()

    def test_fallo_de_driver_no_expone_mensajes(self):
        salida = io.StringIO()
        self.crear.side_effect = OperationFailure("contenido privado")
        with redirect_stderr(salida):
            self.assertEqual(traslado.main(["aplicar", "--confirmar-corte"]), 1)
        self.assertNotIn("privado", salida.getvalue())
        self.assertIn("detenidas", salida.getvalue())
