"""Aceptación independiente y sin escrituras de dos instantáneas de RF-64, opción B."""

import logging
from datetime import datetime

from bson import BSON
from bson.errors import BSONError

from migration.integridad import validar

_LOG = logging.getLogger(__name__)
_MANUALES = {"faq": "faq_embedding", "policy": "policy_embedding"}


def _ordenar(valor: object) -> object:
    # El orden de campos puede cambiar en el traslado. El de los elementos de un array importa.
    if isinstance(valor, dict):
        return {clave: _ordenar(valor[clave]) for clave in sorted(valor)}
    if isinstance(valor, list):
        return [_ordenar(item) for item in valor]
    return valor


def _indice(documentos: list[dict], omitir: str | None = None) -> dict[bytes, bytes]:
    indice = {}
    for doc in documentos:
        if not isinstance(doc, dict) or doc.get("_id") is None:
            raise ValueError("Documento sin identidad BSON.")
        clave = BSON.encode({"_id": doc["_id"]})
        if clave in indice:
            raise ValueError("Identificador BSON duplicado.")
        # Comparar bytes evita equiparar un Long de Java con un int32, un double o un booleano.
        contenido = doc if omitir is None else {k: v for k, v in doc.items() if k != omitir}
        indice[clave] = BSON.encode(_ordenar(contenido))
    return indice


def aceptar(local: dict[str, list[dict]], atlas: dict[str, list[dict]], ahora: datetime) -> dict[str, int]:
    """Devuelve conteos conciliados o rechaza el lote sin revelar sus datos.

    Comparar lecturas estables de las seis colecciones, con fechas UTC conscientes.
    Solo se excluyen del origen los vectores raíz de FAQ y políticas. Cualquier
    vector manual en esas colecciones del destino constituye una diferencia.
    """
    try:
        totales = validar(local, ahora)
        if not isinstance(atlas, dict) or set(atlas) != set(totales):
            raise ValueError("Inventario de Atlas incompleto o inesperado.")
        if any(not totales[nombre] for nombre in _MANUALES):
            raise ValueError("Corpus local incompleto.")
        for nombre, cantidad in totales.items():
            documentos = atlas[nombre]
            if not isinstance(documentos, list) or len(documentos) != cantidad:
                raise ValueError(f"Recuento distinto en {nombre}.")
            if _indice(local[nombre], _MANUALES.get(nombre)) != _indice(documentos):
                raise ValueError(f"Diferencias de identificador, tipo o contenido en {nombre}.")
        # Reutilizar las reglas de 8F sobre los datos operativos del destino.
        # El conocimiento ya se cotejó íntegramente y solo la copia local lleva vectores.
        validar({**atlas, **{n: local[n] for n in _MANUALES}}, ahora)
    except (BSONError, KeyError, TypeError, OverflowError, RecursionError, UnicodeError):
        raise ValueError("Instantánea BSON no válida para el traslado.") from None

    _LOG.info("Traslado conciliado en seis colecciones y %d documentos.", sum(totales.values()))
    return totales
