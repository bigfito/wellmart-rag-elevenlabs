"""Pruebas aisladas de integridad en el punto de retorno de RF-64."""

import unittest
from copy import deepcopy
from datetime import UTC, datetime, timedelta

from bson import BSON, Int64, ObjectId
from bson.codec_options import CodecOptions

from migration.integridad import validar

AHORA = datetime(2026, 12, 14, tzinfo=UTC)
AYER = AHORA - timedelta(days=1)
VENCE = AYER + timedelta(days=30)


def _vector():
    return [1.0] + [0.0] * 1023


def _evento(seq):
    return {
        "_id": f"privado-evento-{seq}",
        "session_id": "privado-sesion",
        "seq": Int64(seq),
        "timestamp": AYER,
        "event_type": "MESSAGE",
        "payload": {},
        "metadata": {},
        "expires_at": VENCE,
    }


def _muestra():
    """Solo campos pertinentes a la validación transversal, con tipos BSON reales."""
    return {
        "faq": [{
            "_id": "FAQ-DEVO-001",
            "metadata": {"faq_id": "FAQ-DEVO-001", "locale": "es"},
            "content": "Texto editado",
            "faq_embedding": _vector(),
        }],
        "policy": [{
            "_id": "POL-DEVO-001#1",
            "metadata": {"policy_id": "POL-DEVO-001", "locale": "es", "section_number": 1, "version": 2, "status": "expired"},
            "content": "Texto de archivo",
            "policy_embedding": _vector(),
        }],
        "usuario": [{"_id": ObjectId(), "username": "privado.operador"}],
        "session": [{
            "_id": "privado-sesion",
            "created_at": AYER,
            "expires_at": VENCE,
            "event_version": Int64(1),
            "last_seq": Int64(2),
            "metadata": {"principal_name": "privado.operador", "customer_id": Int64(1), "title": "Pedido"},
            "title_embedding": _vector(),
        }],
        "session_event": [_evento(2), _evento(1)],
        "customer_memory": [{
            "_id": "privado-memoria",
            "content": "Dato de prueba",
            "metadata": {
                "customer_id": Int64(1),
                "kind": "fact",
                "key": "preferencia",
                "session_id": "privado-sesion",
                "approved_by": "privado.operador",
                "approved_at": AYER,
                "last_used_at": AYER,
                "expires_at": AYER + timedelta(days=365),
            },
            "memory_embedding": _vector(),
        }],
    }


class IntegridadTests(unittest.TestCase):
    def rechaza(self, datos):
        with self.assertRaises(ValueError) as error:
            validar(datos, AHORA)
        self.assertNotIn("privado", str(error.exception))

    def test_seis_colecciones_vacias_son_distintas_de_una_ausente(self):
        datos = {nombre: [] for nombre in _muestra()}
        self.assertEqual(validar(datos, AHORA), dict.fromkeys(datos, 0))
        del datos["usuario"]
        self.rechaza(datos)

    def test_la_reversion_conserva_identidad_e_idioma_de_ambos_corpus(self):
        datos = _muestra()
        for nombre in ("faq", "policy"):
            copia = deepcopy(datos[nombre][0])
            copia["metadata"]["locale"] = "en"
            copia["_id"] += "@en"
            datos[nombre].append(copia)
            self.assertEqual(validar(datos, AHORA)[nombre], 2)
            for idioma in ("fr", "es", None):
                copia["metadata"]["locale"] = idioma
                self.rechaza(datos)
            copia["metadata"]["locale"] = "en"

    def test_orden_logico_y_lotes_antes_y_despues_de_la_copia(self):
        datos = BSON.encode(_muestra()).decode(codec_options=CodecOptions(tz_aware=True))
        antes = deepcopy(datos)
        self.assertEqual(validar(datos, AHORA)["session_event"], 2)
        self.assertEqual(datos, antes)
        datos["session_event"].extend([_evento(3), _evento(4)])
        datos["session"][0].update(last_seq=Int64(4), event_version=Int64(2))
        datos["faq"].clear()
        conteos = validar(datos, AHORA)
        self.assertEqual((conteos["faq"], conteos["session_event"], conteos["policy"]), (0, 4, 1))
        self.assertEqual(validar(antes, AHORA)["faq"], 1)

    def test_admite_conversacion_general_recien_creada(self):
        datos = _muestra()
        datos["session_event"].clear()
        datos["customer_memory"].clear()
        sesion = datos["session"][0]
        sesion.update(metadata={"principal_name": "privado.operador"}, last_seq=Int64(0), event_version=Int64(0))
        del sesion["title_embedding"]
        self.assertEqual(validar(datos, AHORA)["session"], 1)

    def test_memoria_puede_sobrevivir_a_su_sesion(self):
        datos = _muestra()
        datos["session"].clear()
        datos["session_event"].clear()
        self.assertEqual(validar(datos, VENCE)["customer_memory"], 1)

    def test_referencia_historica_no_permite_leer_memorias_ajenas(self):
        datos = _muestra()
        datos["session_event"][0]["metadata"]["memory_ids"] = ["privado-memoria", "ya-eliminada"]
        self.assertEqual(validar(datos, AHORA)["session_event"], 2)
        datos["customer_memory"][0]["metadata"].update(customer_id=Int64(2), session_id="sesion-anterior")
        self.rechaza(datos)

    def test_no_admite_aprobacion_de_otro_operador_aunque_exista(self):
        datos = _muestra()
        datos["usuario"].append({"_id": ObjectId(), "username": "privado.ajeno"})
        datos["customer_memory"][0]["metadata"]["approved_by"] = "privado.ajeno"
        self.rechaza(datos)

    def test_rechaza_ausencias_duplicados_y_conflictos(self):
        for nombre in _muestra():
            with self.subTest(nombre=nombre):
                datos = _muestra()
                datos[nombre].append(deepcopy(datos[nombre][0]))
                self.rechaza(datos)
        for nombre in ("usuario", "session", "session_event"):
            datos = _muestra()
            datos[nombre].pop()
            self.rechaza(datos)
        datos = _muestra()
        segunda = deepcopy(datos["customer_memory"][0])
        segunda["_id"] = "privado-otra"
        datos["customer_memory"].append(segunda)
        self.rechaza(datos)

    def test_rechaza_cambios_de_tipo_version_orden_y_propietario(self):
        for nombre, ruta, valor in (
            ("session", "metadata.customer_id", 1),
            ("session", "metadata.principal_name", "privado.ajeno"),
            ("session", "last_seq", 2),
            ("session", "event_version", Int64(3)),
            ("session", "event_version", Int64(0)),
            ("session_event", "session_id", "privado-huerfano"),
            ("session_event", "seq", Int64(1)),
            ("session_event", "seq", Int64(3)),
            ("session_event", "seq", 2),
            ("session_event", "expires_at", VENCE + timedelta(milliseconds=1)),
            ("session_event", "timestamp", AYER.replace(tzinfo=None)),
            ("customer_memory", "metadata.customer_id", Int64(2)),
            ("customer_memory", "metadata.approved_by", "privado.ajeno"),
            ("customer_memory", "metadata.expires_at", AHORA),
            ("customer_memory", "metadata.last_used_at", AYER - timedelta(days=1)),
            ("customer_memory", "metadata.kind", "summary"),
            ("policy", "metadata.section_number", 2),
            ("policy", "metadata.version", Int64(2)),
            ("faq", "metadata.faq_id", "FAQ-DEVO-002"),
        ):
            with self.subTest(nombre=nombre, ruta=ruta):
                datos = _muestra()
                documento = datos[nombre][0]
                *partes, campo = ruta.split(".")
                for parte in partes:
                    documento = documento[parte]
                documento[campo] = valor
                self.rechaza(datos)

    def test_no_reintroduce_sesion_caducada_aun_pendiente_de_ttl(self):
        with self.assertRaises(ValueError):
            validar(_muestra(), VENCE)

    def test_vectores_ausentes_corruptos_o_sin_titulo(self):
        for nombre, campo in (
            ("session", "title_embedding"),
            ("customer_memory", "memory_embedding"),
            ("faq", "faq_embedding"),
            ("policy", "policy_embedding"),
        ):
            datos = _muestra()
            del datos[nombre][0][campo]
            self.rechaza(datos)
            for componente in (1, float("inf"), float("nan"), 0.0, 2.0):
                datos[nombre][0][campo] = [componente] + [0.0] * 1023
                self.rechaza(datos)
        datos = _muestra()
        del datos["session"][0]["metadata"]["title"]
        self.rechaza(datos)
