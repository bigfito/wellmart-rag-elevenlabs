"""Límites del ensayo 8F. Ningún control abre conexiones reales."""

import unittest
from datetime import UTC, datetime
from unittest.mock import MagicMock, patch

from pymongo.errors import BulkWriteError

from migration.ensayo_reversion import RechazoDeEsquema, comprobar_indices, ensayar
from migration.tests.test_integridad import _muestra


def _destino():
    db = MagicMock()
    db.name = "wellmart"
    db.client.options.direct_connection = True
    db.client.address = ("127.0.0.1", 27187)
    db.command.return_value = {"setName": "rs0"}
    db.__getitem__.return_value.find_one.return_value = None
    return db


class RetornoTests(unittest.TestCase):
    def test_rechaza_remoto_puerto_habitual_y_replica_incorrecta(self):
        for cambio in ("nombre", "directa", "remota", "puerto", "replica"):
            with self.subTest(cambio=cambio):
                base = _destino()
                match cambio:
                    case "nombre":
                        base.name = "otra"
                    case "directa":
                        base.client.options.direct_connection = False
                    case "remota":
                        base.client.address = ("remoto.invalid", 27187)
                    case "puerto":
                        base.client.address = ("127.0.0.1", 27017)
                    case "replica":
                        base.command.return_value = {"setName": "otra"}
                with self.assertRaises(ValueError):
                    ensayar(MagicMock(), base)
                base.client.start_session.assert_not_called()

    def test_indices_listos_pero_no_consultables(self):
        base = _destino()
        base["faq"].list_search_indexes.return_value = [
            {"name": nombre, "status": "READY", "queryable": False}
            for nombre in ("faq_search_index", "faq_vector_index")
        ]
        with self.assertRaises(ValueError):
            comprobar_indices(base)

    @patch("migration.ensayo_reversion.capturar", return_value=_muestra())
    def test_no_sobrescribe_una_restauracion_anterior(self, captura):
        base = _destino()
        with self.assertRaisesRegex(ValueError, "vacío"):
            ensayar(MagicMock(), base)
        captura.assert_called_once_with(base)
        base.client.start_session.assert_not_called()

    @patch("migration.ensayo_reversion.comprobar_indices", return_value=7)
    @patch("migration.ensayo_reversion.rehidratar", side_effect=lambda datos, **kw: datos)
    @patch("migration.ensayo_reversion.capturar")
    @patch("migration.ensayo_reversion.datetime")
    def test_detecta_cambios_antes_de_escribir(self, reloj, captura, rehidrata, indices):
        reloj.now.return_value = datetime(2026, 12, 14, tzinfo=UTC)
        base = _destino()
        anterior = _muestra()
        actual = _muestra()
        actual["USUARIO"] = anterior["USUARIO"]
        actual["faq"][0]["content"] = "Edición posterior"
        captura.side_effect = [{}, anterior, actual]
        with self.assertRaisesRegex(ValueError, "difieren"):
            ensayar(MagicMock(), base)
        base.client.start_session.assert_not_called()

    @patch("migration.ensayo_reversion.comprobar_indices", return_value=7)
    @patch("migration.ensayo_reversion.rehidratar", side_effect=lambda datos, **kw: datos)
    @patch("migration.ensayo_reversion.capturar")
    @patch("migration.ensayo_reversion.datetime")
    def test_transaccion_rechazada_no_revela_el_documento(self, reloj, captura, rehidrata, indices):
        reloj.now.return_value = datetime(2026, 12, 14, tzinfo=UTC)
        base = _destino()
        datos = _muestra()
        captura.side_effect = [{}, datos, datos]
        base["faq"].insert_many.side_effect = BulkWriteError({
            "writeErrors": [{"code": 121, "errmsg": "contenido-sensible"}]
        })
        with self.assertRaises(RechazoDeEsquema) as fallo:
            ensayar(MagicMock(), base)
        self.assertNotIn("contenido-sensible", str(fallo.exception))
        self.assertTrue(fallo.exception.__suppress_context__)
