"""Ensayos sintéticos sin red, credenciales ni archivos de datos."""

import unittest
from copy import deepcopy
from datetime import UTC, datetime, timedelta
from unittest.mock import MagicMock

from bson import Int64, ObjectId
from pymongo.errors import OperationFailure

from migration.inventario import capturar, conciliar


def _muestra():
    return {
        "faq": [{"_id": "f", "content": "edición posterior"}],
        "policy": [{"_id": "p", "metadata": {"section_number": 1}}],
        "USUARIO": [{"_id": ObjectId(), "username": "demo"}],
        "session": [
            {"_id": "s1", "metadata": {"title": "título"}, "title_embedding": [1.0] + [0.0] * 1023},
            {"_id": "s2", "metadata": {}},
        ],
        "session_event": [
            {"_id": "e", "seq": Int64(1), "expires_at": datetime(2030, 1, 1, tzinfo=UTC)}
        ],
        "customer_memory": [
            {"_id": "m", "content": "dato", "metadata": {"customer_id": Int64(1)}}
        ],
    }


def _base(primera, segunda):
    db = MagicMock()
    db.list_collection_names.return_value = [*primera, "system.views"]
    colecciones = {nombre: MagicMock() for nombre in primera}
    for nombre, coleccion in colecciones.items():
        coleccion.find.side_effect = [primera[nombre], segunda[nombre]]
    db.__getitem__.side_effect = colecciones.__getitem__
    return db


class CapturaTests(unittest.TestCase):
    def test_conserva_colecciones_vacias_e_ignora_orden_de_documentos(self):
        a = _muestra()
        a["USUARIO"] = []
        b = deepcopy(a)
        b["session"].reverse()
        db = _base(a, b)
        copia = capturar(db)
        self.assertEqual(copia, b)
        self.assertIsInstance(copia["session_event"][0]["seq"], Int64)
        self.assertEqual(db.__getitem__.call_count, 12)

    def test_rechaza_cambios_entre_pasadas_incluso_en_vectores(self):
        a = _muestra()
        for mutar in (
            lambda b: b["USUARIO"].clear(),
            lambda b: b["session_event"][0].update(seq=1),
            lambda b: b["session"][0]["title_embedding"].reverse(),
            lambda b: b["faq"][0].update(content="modificado"),
        ):
            b = deepcopy(a)
            mutar(b)
            with self.assertRaises(ValueError):
                capturar(_base(a, b))

    def test_no_confunde_coleccion_inaccesible_con_vacia(self):
        a = _muestra()
        del a["USUARIO"]
        with self.assertRaises(ValueError):
            capturar(_base(a, a))

    def test_error_de_lectura_sin_datos_del_controlador(self):
        a = _muestra()
        db = _base(a, a)
        db["policy"].find.side_effect = OperationFailure("dato-privado")
        with self.assertRaises(ValueError) as fallo:
            capturar(db)
        self.assertNotIn("dato-privado", str(fallo.exception))


class ConciliacionTests(unittest.TestCase):
    def setUp(self):
        self.a = _muestra()
        self.b = deepcopy(self.a)
        for nombre, campo in (
            ("faq", "faq_embedding"),
            ("policy", "policy_embedding"),
            ("customer_memory", "memory_embedding"),
        ):
            self.b[nombre][0][campo] = [0.0] * 1023 + [1.0]

    def test_repara_vectores_sin_modificar_las_copias(self):
        self.a["customer_memory"][0]["memory_embedding"] = [1.0]
        self.a["faq"][0]["faq_embedding"] = [1.0] + [0.0] * 1023
        self.b["session"].reverse()
        anteriores = deepcopy((self.a, self.b))
        self.assertEqual(conciliar(self.a, self.b), {k: len(v) for k, v in self.a.items()})
        self.assertEqual((self.a, self.b), anteriores)

    def test_rechaza_faltantes_sobrantes_y_duplicados(self):
        for mutar in (
            lambda b: b.pop("USUARIO"),
            lambda b: b.update(USUARIO=None),
            lambda b: b["session"].pop(),
            lambda b: b["USUARIO"].append({"_id": ObjectId()}),
            lambda b: b["session"].append(b["session"][0]),
            lambda b: b["USUARIO"][0].update(_id=str(b["USUARIO"][0]["_id"])),
        ):
            b = deepcopy(self.b)
            mutar(b)
            with self.assertRaises(ValueError):
                conciliar(self.a, b)

    def test_detecta_cambios_de_tipo_de_vigencia_y_de_contenido(self):
        for mutar in (
            lambda b: b["customer_memory"][0]["metadata"].update(customer_id=1),
            lambda b: b["policy"][0]["metadata"].update(section_number=1.0),
            lambda b: b["session_event"][0].update(seq=True),
            lambda b: b["session_event"][0].update(
                expires_at=b["session_event"][0]["expires_at"] + timedelta(milliseconds=1)
            ),
            lambda b: b["faq"][0].update(content="texto previo"),
            lambda b: b["USUARIO"][0].update(username="dato-privado"),
        ):
            b = deepcopy(self.b)
            mutar(b)
            with self.assertRaises(ValueError) as fallo:
                conciliar(self.a, b)
            self.assertNotIn("dato-privado", str(fallo.exception))

    def test_solo_excluye_vectores_regenerados_en_su_campo(self):
        for mutar in (
            lambda b: b["policy"][0]["metadata"].update(policy_embedding=[]),
            lambda b: b["session_event"][0].update(faq_embedding=[]),
            lambda b: b["session"][0]["title_embedding"].reverse(),
            lambda b: b["session"][1].update(title_embedding=[1.0] + [0.0] * 1023),
            lambda b: b["customer_memory"][0].pop("memory_embedding"),
            lambda b: b["faq"][0].update(faq_embedding=[0.0] * 1024),
        ):
            b = deepcopy(self.b)
            mutar(b)
            with self.assertRaises(ValueError):
                conciliar(self.a, b)
