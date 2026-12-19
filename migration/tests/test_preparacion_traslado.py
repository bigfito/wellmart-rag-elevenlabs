"""Reglas de sincronización de 8G. Pruebas sin acceso a MongoDB ni a credenciales."""

import unittest
from copy import deepcopy
from datetime import timedelta
from unittest.mock import MagicMock, patch

from bson import BSON
from pymongo.errors import OperationFailure

from migration.preparacion_traslado import ensayar_altas, planificar
from migration.tests.test_aceptacion_traslado import _destino
from migration.tests.test_integridad import AHORA, _muestra


def _laboratorio():
    db = MagicMock()
    db.name = "wellmart_prueba"
    db.client.options.direct_connection = True
    db.client.address = ("127.0.0.1", 27187)
    db.command.return_value = {"setName": "rs0"}
    db.__getitem__.side_effect = {n: MagicMock() for n in _muestra()}.__getitem__
    return db


class PreparacionTests(unittest.TestCase):
    def setUp(self):
        self.local = _muestra()
        self.final = _destino(self.local)
        self.atlas = {k: (v if k in ("faq", "policy") else []) for k, v in self.final.items()}

    def test_altas_sin_cambiar_capturas_ni_transferir_vectores_de_conocimiento(self):
        antes = BSON.encode({"local": self.local, "atlas": self.atlas})
        altas = planificar(self.local, self.atlas, AHORA)
        self.assertEqual({k: len(v) for k, v in altas.items()}, {
            "USUARIO": 1, "session": 1, "session_event": 2, "customer_memory": 1
        })
        self.assertEqual(BSON.encode({"local": self.local, "atlas": self.atlas}), antes)
        self.assertFalse(any(planificar(self.local, self.final, AHORA).values()))

    def test_solo_propone_faltantes_si_el_restante_coincide(self):
        self.atlas["USUARIO"] = deepcopy(self.final["USUARIO"])
        altas = planificar(self.local, self.atlas, AHORA)
        self.assertEqual(altas["USUARIO"], [])
        self.assertEqual(len(altas["session_event"]), 2)

    def test_no_sobrescribe_discrepancias_de_usuario_o_conocimiento(self):
        for nombre, campo in [("USUARIO", "username"), ("faq", "content"), ("policy", "content")]:
            with self.subTest(nombre=nombre):
                atlas = deepcopy(self.final)
                atlas[nombre][0][campo] = "valor divergente"
                with self.assertRaises(ValueError):
                    planificar(self.local, atlas, AHORA)

    def test_baja_o_caducidad_posterior_bloquean_el_plan(self):
        previo = deepcopy(self.final)
        previo["customer_memory"].append({**previo["customer_memory"][0], "_id": "otra"})
        with self.assertRaises(ValueError):
            planificar(self.local, previo, AHORA)
        with self.assertRaises(ValueError):
            planificar(self.local, self.atlas, AHORA + timedelta(days=31))

    def test_rechaza_id_duplicado_o_cambio_de_tipo(self):
        self.atlas["session"] = self.final["session"] * 2
        with self.assertRaises(ValueError):
            planificar(self.local, self.atlas, AHORA)
        self.atlas["session"] = deepcopy(self.final["session"])
        self.atlas["session"][0]["last_seq"] = 2
        with self.assertRaises(ValueError):
            planificar(self.local, self.atlas, AHORA)

    def test_rechaza_destino_real_antes_de_escribir(self):
        for nombre, directa, host, puerto, replica in [
            ("wellmart", True, "127.0.0.1", 27187, "rs0"),
            ("wellmart_prueba", True, "ejemplo.invalid", 27187, "rs0"),
            ("wellmart_prueba", False, "127.0.0.1", 27187, "rs0"),
            ("wellmart_prueba", True, "127.0.0.1", 27017, "rs0"),
            ("wellmart_prueba", True, "127.0.0.1", 27187, "otra"),
        ]:
            db = _laboratorio()
            db.name = nombre
            db.client.options.direct_connection = directa
            db.client.address = (host, puerto)
            db.command.return_value = {"setName": replica}
            with self.assertRaises(ValueError):
                ensayar_altas(db, local=self.local, atlas=self.atlas)
            db.client.start_session.assert_not_called()

    @patch("migration.preparacion_traslado.datetime")
    def test_si_el_laboratorio_cambio_no_hay_escrituras(self, reloj):
        reloj.now.return_value = AHORA
        db = _laboratorio()
        for n, filas in self.final.items():
            db[n].find.return_value = filas
        with self.assertRaisesRegex(ValueError, "difiere"):
            ensayar_altas(db, local=self.local, atlas=self.atlas)
        for n in self.final:
            db[n].insert_many.assert_not_called()

    @patch("migration.preparacion_traslado.datetime")
    def test_error_de_escritura_interrumpe_el_lote_y_oculta_detalles(self, reloj):
        reloj.now.return_value = AHORA
        db = _laboratorio()
        for n, filas in self.atlas.items():
            db[n].find.return_value = filas
        db["session"].insert_many.side_effect = OperationFailure("texto privado")
        with self.assertRaises(RuntimeError) as fallo:
            ensayar_altas(db, local=self.local, atlas=self.atlas)
        self.assertNotIn("privado", str(fallo.exception))
        sesion = db.client.start_session.return_value.__enter__.return_value
        db["USUARIO"].insert_many.assert_called_once_with(self.local["USUARIO"], ordered=True, session=sesion)
        db["session_event"].insert_many.assert_not_called()
        self.assertEqual(sesion.start_transaction.return_value.__exit__.call_args.args[0], OperationFailure)
