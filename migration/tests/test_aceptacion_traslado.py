"""Aceptación del traslado de 8G sobre instantáneas sintéticas sin red."""

import unittest
from copy import deepcopy
from datetime import timedelta

from bson import BSON, Int64

from migration.aceptacion_traslado import aceptar
from migration.tests.test_integridad import AHORA, VENCE, _muestra


def _destino(local):
    atlas = deepcopy(local)
    for nombre in ("faq", "policy"):
        for doc in atlas[nombre]:
            del doc[f"{nombre}_embedding"]
    return atlas


class AceptacionTrasladoTests(unittest.TestCase):
    def setUp(self):
        self.local = _muestra()
        self.atlas = _destino(self.local)

    def rechazar(self, atlas, ahora=AHORA):
        with self.assertRaises(ValueError) as fallo:
            aceptar(self.local, atlas, ahora)
        self.assertNotIn("privado", str(fallo.exception))
        self.assertNotIn("privado", str(fallo.exception.__cause__))

    def test_concilia_sin_alterar_orden_de_lectura_ni_exigir_orden_de_campos(self):
        self.atlas["session_event"].reverse()
        fila = self.atlas["session"][0]
        fila["metadata"] = dict(reversed(fila["metadata"].items()))
        self.atlas["session"][0] = dict(reversed(fila.items()))
        antes = BSON.encode({"local": self.local, "atlas": self.atlas})
        esperado = {"faq": 1, "policy": 1, "session": 1, "session_event": 2, "customer_memory": 1, "usuario": 1}
        self.assertEqual(aceptar(self.local, self.atlas, AHORA), esperado)
        self.assertEqual(BSON.encode({"local": self.local, "atlas": self.atlas}), antes)

    def test_permite_colecciones_operativas_vacias_pero_exige_inventario_completo(self):
        for nombre in ("session", "session_event", "customer_memory", "usuario"):
            self.local[nombre].clear()
        atlas = _destino(self.local)
        self.assertEqual(sum(aceptar(self.local, atlas, AHORA).values()), 2)
        self.rechazar({**atlas, "privado": []})
        self.rechazar({k: v for k, v in atlas.items() if k != "usuario"})
        self.local["faq"].clear()
        self.rechazar(_destino(self.local))

    def test_altas_bajas_sustituciones_y_duplicados_con_igual_recuento(self):
        for documentos in ([], [{"_id": "privado"}] * 3, [{"_id": "privado"}] * 2):
            self.rechazar({**self.atlas, "session_event": documentos})
        self.atlas["session_event"][0]["_id"] = "privado"
        self.rechazar(self.atlas)
        self.local["session_event"][0]["_id"] = self.local["session_event"][1]["_id"]
        self.rechazar(_destino(self.local))

    def test_no_excluye_otro_campo_ni_acepta_vectores_manuales_en_atlas(self):
        for nombre in ("faq", "policy"):
            campo = f"{nombre}_embedding"
            for valor in (None, self.local[nombre][0][campo]):
                copia = deepcopy(self.atlas)
                copia[nombre][0][campo] = valor
                self.rechazar(copia)
            copia = deepcopy(self.atlas)
            copia[nombre][0]["metadata"][campo] = []
            self.rechazar(copia)

    def test_preserva_vec_operativo_incluso_si_el_sustituto_es_unitario(self):
        for nombre, campo in (("session", "title_embedding"), ("customer_memory", "memory_embedding")):
            copia = deepcopy(self.atlas)
            copia[nombre][0][campo].reverse()
            self.rechazar(copia)
            del copia[nombre][0][campo]
            self.rechazar(copia)
            local = deepcopy(self.local)
            local[nombre][0][campo][0] = 0.0
            with self.assertRaises(ValueError):
                aceptar(local, _destino(local), AHORA)

    def test_distingue_tipos_bson_igualados_por_python_y_orden_de_listas(self):
        self.local["session_event"][0]["payload"] = {"datos": [{"codigo": Int64(1)}, "otro"]}
        for valor in (True, 1, 1.0):
            copia = _destino(self.local)
            copia["session_event"][0]["payload"]["datos"][0]["codigo"] = valor
            self.rechazar(copia)
        copia = _destino(self.local)
        copia["session_event"][0]["payload"]["datos"].reverse()
        self.rechazar(copia)

    def test_control_temporal_rechaza_caducidad_y_cambios_de_ttl(self):
        self.rechazar(self.atlas, VENCE)
        self.rechazar(self.atlas, AHORA.replace(tzinfo=None))
        copia = deepcopy(self.atlas)
        copia["session"][0]["expires_at"] = VENCE.replace(tzinfo=None)
        self.rechazar(copia)
        self.atlas["customer_memory"][0]["metadata"]["expires_at"] += timedelta(milliseconds=1)
        self.rechazar(self.atlas)

    def test_detecta_modificacion_del_origen_posterior_a_la_copia(self):
        self.local["policy"][0]["content"] = "Edición privada posterior"
        self.rechazar(self.atlas)
        self.assertEqual(aceptar(self.local, _destino(self.local), AHORA)["policy"], 1)

    def test_bson_malformado_no_filtra_datos(self):
        self.atlas["session_event"][0]["payload"] = {"privado": 2**80}
        self.rechazar(self.atlas)
        self.atlas["session_event"][0]["payload"] = {"privado": object()}
        self.rechazar(self.atlas)
