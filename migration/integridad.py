"""Controles de 8F sobre la copia local rehidratada, antes de reanudar escrituras.

Los validadores de MongoDB cubren el esquema. Aquí se comprueban relaciones
entre documentos, estado de la bitácora y compatibilidad de búsqueda local.
"""

import logging
import re
from datetime import datetime, timedelta

from bson import Int64, ObjectId

from migration.rehidratar_locales import vector_valido

_LOG = logging.getLogger(__name__)
_COLECCIONES = ("faq", "policy", "usuario", "session", "session_event", "customer_memory")


def _exigir(condicion: bool, motivo: str) -> None:
    if not condicion:
        raise ValueError(motivo)


def _utc(fecha: datetime) -> datetime:
    _exigir(isinstance(fecha, datetime) and fecha.utcoffset() == timedelta(0), "Se requiere fecha UTC.")
    return fecha


def _largo(valor: Int64, minimo: int = 1) -> Int64:
    _exigir(isinstance(valor, Int64) and minimo <= valor < 2**63, "Entero BSON largo inválido.")
    return valor


def _texto(valor: str) -> str:
    _exigir(isinstance(valor, str) and bool(valor.strip()), "Texto requerido ausente o inválido.")
    return valor


def _identidades(datos: dict[str, list[dict]]) -> set[str]:
    _exigir(isinstance(datos, dict) and set(datos) == set(_COLECCIONES), "Inventario de colecciones incorrecto.")
    for nombre, documentos in datos.items():
        _exigir(isinstance(documentos, list), "Se requiere una lista de documentos.")
        vistos = set()
        for doc in documentos:
            _exigir(isinstance(doc, dict), "Documento inválido.")
            clave = doc["_id"]
            if nombre == "usuario":
                _exigir(isinstance(clave, ObjectId), "Operador sin ObjectId.")
            else:
                _texto(clave)
            _exigir(clave not in vistos, "Identificador duplicado.")
            vistos.add(clave)
            if nombre != "usuario":
                _exigir(isinstance(doc["metadata"], dict), "Metadatos inválidos.")

    operadores = {_texto(doc["username"]) for doc in datos["usuario"]}
    _exigir(len(operadores) == len(datos["usuario"]), "Operador duplicado.")
    return operadores


def _conocimiento(datos: dict[str, list[dict]]) -> None:
    for nombre in ("faq", "policy"):
        for doc in datos[nombre]:
            meta = doc["metadata"]
            _texto(doc["content"])
            idioma = meta.get("locale")
            _exigir(idioma in ("es", "en"), "Idioma de conocimiento inválido.")
            sufijo = "@en" if idioma == "en" else ""
            if nombre == "faq":
                _exigir("@" not in meta["faq_id"] and doc["_id"] == meta["faq_id"] + sufijo, "Identidad de FAQ inconsistente.")
            else:
                numero = meta["section_number"]
                version = meta["version"]
                _exigir(type(numero) is int and numero >= 1, "Sección inválida.")
                _exigir(type(version) is int and version >= 1, "Versión de política inválida.")
                _exigir("@" not in meta["policy_id"] and doc["_id"] == f"{meta['policy_id']}#{numero}{sufijo}",
                        "Identidad de sección inconsistente.")
            _exigir(vector_valido(doc[f"{nombre}_embedding"]), "Vector de conocimiento inválido.")


def _bitacora(datos: dict[str, list[dict]], ahora: datetime, operadores: set[str]) -> dict[str, dict]:
    sesiones = {s["_id"]: s for s in datos["session"]}
    secuencias = {clave: set() for clave in sesiones}
    for sesion in sesiones.values():
        meta = sesion["metadata"]
        _exigir(_texto(meta["principal_name"]) in operadores, "Conversación sin operador.")
        if "customer_id" in meta:
            _largo(meta["customer_id"])
        vence = _utc(sesion["expires_at"])
        _exigir(vence > ahora and vence > _utc(sesion["created_at"]), "Caducidad de sesión inválida.")
        if "title" in meta:
            _texto(meta["title"])
            _exigir(vector_valido(sesion["title_embedding"]), "Vector de título inválido.")
        else:
            _exigir("title_embedding" not in sesion, "Vector sin título.")

    clientes = {m["_id"]: _largo(m["metadata"]["customer_id"]) for m in datos["customer_memory"]}
    for evento in datos["session_event"]:
        clave = _texto(evento["session_id"])
        _exigir(clave in sesiones, "Evento sin conversación.")
        sesion = sesiones[clave]
        _exigir(_utc(evento["expires_at"]) == sesion["expires_at"], "Caducidad de evento desincronizada.")
        _utc(evento["timestamp"])
        if "memory_ids" in evento["metadata"]:
            cliente = sesion["metadata"].get("customer_id")
            referencias = evento["metadata"]["memory_ids"]
            _exigir(cliente is not None, "Conversación general con memorias de cliente.")
            _exigir(isinstance(referencias, list) and bool(referencias), "Referencias de memoria inválidas.")
            for referencia in referencias:
                # El rastro es histórico. Una memoria borrada puede haber dejado de existir.
                titular = clientes.get(_texto(referencia))
                _exigir(titular is None or titular == cliente, "Evento con memoria de otro cliente.")
        seq = _largo(evento["seq"])
        _exigir(seq not in secuencias[clave], "Orden de evento duplicado.")
        secuencias[clave].add(seq)

    for clave, sesion in sesiones.items():
        ultimo = _largo(sesion["last_seq"], 0)
        version = _largo(sesion["event_version"], 0)
        # appendEvents asigna una versión al lote y una secuencia a cada evento.
        _exigir((version == ultimo == 0) or 1 <= version <= ultimo, "Versión de sesión incoherente.")
        orden = secuencias[clave]
        # Los seq son positivos y únicos. El orden físico de find() no importa.
        _exigir(len(orden) == ultimo == max(orden, default=0), "Bitácora incompleta o fuera de rango.")
    return sesiones


def _memorias(memorias: list[dict], ahora: datetime, sesiones: dict[str, dict], operadores: set[str]) -> None:
    claves = set()
    for memoria in memorias:
        meta = memoria["metadata"]
        cliente = _largo(meta["customer_id"])
        aprobador = _texto(meta["approved_by"])
        _exigir(aprobador in operadores, "Memoria sin operador de aprobación.")
        # Una memoria puede durar doce meses y su conversación solo treinta días.
        sesion = sesiones.get(_texto(meta["session_id"]))
        if sesion is not None:
            _exigir(sesion["metadata"].get("customer_id") == cliente, "Memoria de otro cliente.")
            _exigir(sesion["metadata"]["principal_name"] == aprobador, "Aprobación de otro operador.")
        vence = _utc(meta["expires_at"])
        _exigir(vence > ahora, "Memoria caducada.")
        _exigir(_utc(meta["approved_at"]) <= _utc(meta["last_used_at"]) < vence, "Fechas de memoria inválidas.")
        if meta["kind"] == "fact":
            clave = _texto(meta["key"])
            _exigir(re.fullmatch("[a-z0-9_]+", clave) is not None, "Clave de dato inválida.")
            _exigir((cliente, clave) not in claves, "Dato duplicado para un cliente.")
            claves.add((cliente, clave))
        else:
            _exigir(meta["kind"] == "summary" and "key" not in meta, "Tipo de memoria inválido.")
        _texto(memoria["content"])
        _exigir(vector_valido(memoria["memory_embedding"]), "Vector de memoria inválido.")


def validar(datos: dict[str, list[dict]], ahora: datetime) -> dict[str, int]:
    """Valida la copia con fechas UTC conscientes y devuelve conteos por colección.

    Se incluyen los documentos de conocimiento no vigentes para conservar el
    catálogo. Las sesiones y memorias caducadas deben conciliarse antes del retorno.
    Los errores no exponen textos, identificadores ni datos de autenticación.
    """
    _utc(ahora)
    try:
        operadores = _identidades(datos)
        _conocimiento(datos)
        sesiones = _bitacora(datos, ahora, operadores)
        _memorias(datos["customer_memory"], ahora, sesiones, operadores)
    except (KeyError, TypeError):
        raise ValueError("Documento incompleto o de tipo incompatible.") from None

    conteos = {nombre: len(datos[nombre]) for nombre in _COLECCIONES}
    _LOG.info("Integridad local verificada en %d documentos.", sum(conteos.values()))
    return conteos
