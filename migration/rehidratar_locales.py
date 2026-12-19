"""Reconstruye en memoria los vectores de una instantánea de Atlas para Community."""

from __future__ import annotations

import json
import logging
import math
import unicodedata
from copy import deepcopy
from http.client import HTTPConnection, HTTPException

_LOG = logging.getLogger(__name__)
_COLECCIONES = {"faq", "policy", "session", "customer_memory", "session_event", "USUARIO"}
# Contrato de preparar_documentos.embed_texts y VoyageLocalEmbeddingsService.
_PREFIJO = "Represent the document for retrieval: "
_DIMENSION = 1024
_LOTE = 16


def vector_valido(vector: object) -> bool:
    """Comprueba tipo BSON double, dimensión y norma unitaria de un vector local."""
    return (
        isinstance(vector, list)
        and len(vector) == _DIMENSION
        and all(type(x) is float and math.isfinite(x) for x in vector)
        and math.isclose(math.hypot(*vector), 1.0, rel_tol=1e-6)
    )


def _normalizar(crudo: object) -> list[float]:
    if not isinstance(crudo, list) or len(crudo) != 2048:
        raise ValueError("Se esperaban 2048 componentes del modelo local.")
    try:
        if not all(type(x) in (int, float) and math.isfinite(x) for x in crudo):
            raise ValueError("Componente inválido en la respuesta del modelo local.")
    except OverflowError:
        raise ValueError("Componente fuera del rango de un double.") from None
    recorte = [float(x) for x in crudo[:_DIMENSION]]
    norma = math.sqrt(sum(x * x for x in recorte))
    if not math.isfinite(norma) or norma == 0:
        raise ValueError("Norma nula o no finita en el vector recortado.")
    vector = [x / norma for x in recorte]
    if not vector_valido(vector):
        raise ValueError("La normalización no produjo un vector unitario.")
    return vector


def _vectorizar(textos: list[str], puerto: int) -> list[list[float]]:
    entradas = [_PREFIJO + unicodedata.normalize("NFC", t) for t in textos]
    cuerpo = json.dumps({"input": entradas}, ensure_ascii=False).encode("utf-8")
    # Conexión directa a IP fija, sin proxies, credenciales ni redirecciones.
    conexion = HTTPConnection("127.0.0.1", puerto, timeout=120)
    try:
        conexion.request("POST", "/v1/embeddings", cuerpo, {"Content-Type": "application/json"})
        respuesta = conexion.getresponse()
        if respuesta.status != 200:
            raise RuntimeError(f"El servidor local respondió con HTTP {respuesta.status}.")
        datos = json.loads(respuesta.read())
    except (OSError, HTTPException, ValueError):
        # La excepción de transporte puede contener parte del cuerpo recibido.
        raise RuntimeError("No se recibió una respuesta válida del servidor local.") from None
    finally:
        conexion.close()

    elementos = datos.get("data") if isinstance(datos, dict) else None
    if not isinstance(elementos, list) or len(elementos) != len(textos):
        raise ValueError("La cantidad de vectores no coincide con el lote.")
    vectores: dict[int, list[float]] = {}
    for elemento in elementos:
        i = elemento.get("index") if isinstance(elemento, dict) else None
        if type(i) is not int or not 0 <= i < len(textos) or i in vectores:
            raise ValueError("Índice inválido o repetido en el lote de vectores.")
        vectores[i] = _normalizar(elemento.get("embedding"))
    return [vectores[i] for i in range(len(textos))]


def _pendientes(copia: dict[str, list[dict]]) -> list[tuple[dict, str, str]]:
    pendientes = []
    for coleccion, campo in (
        ("faq", "faq_embedding"),
        ("policy", "policy_embedding"),
        ("session", "title_embedding"),
        ("customer_memory", "memory_embedding"),
    ):
        for doc in copia[coleccion]:
            if coleccion == "session":
                meta = doc.get("metadata")
                if not isinstance(meta, dict):
                    raise ValueError("Sesión sin metadatos válidos.")
                if "title" not in meta:
                    if campo in doc:
                        raise ValueError("Una sesión sin título tiene vector de título.")
                    continue
                texto = meta["title"]
            else:
                texto = doc.get("content")
            if type(texto) is not str or not texto.strip():
                raise ValueError(f"Texto inválido para reconstruir {campo}.")
            # En la opción B solo los vectores operativos proceden del modelo local.
            if coleccion in ("session", "customer_memory") and vector_valido(doc.get(campo)):
                continue
            pendientes.append((doc, campo, texto))
    return pendientes


def rehidratar(origen: dict[str, list[dict]], *, puerto: int = 8082) -> dict[str, list[dict]]:
    """Devuelve las seis colecciones listas para restaurar, sin modificar el origen.

    Regenera FAQ y políticas desde el texto vivo, incluso si traen vectores
    anteriores. Conserva títulos y memorias con vector válido de la opción B.
    Si falla un lote, no se devuelve una copia parcial.
    """
    if type(puerto) is not int or not 1 <= puerto <= 65535:
        raise ValueError("Puerto local inválido.")
    if set(origen) != _COLECCIONES or any(
        not isinstance(docs, list) or any(not isinstance(doc, dict) for doc in docs)
        for docs in origen.values()
    ):
        raise ValueError("Se requieren las seis colecciones con sus documentos BSON.")
    copia = deepcopy(origen)
    pendientes = _pendientes(copia)
    for inicio in range(0, len(pendientes), _LOTE):
        lote = pendientes[inicio : inicio + _LOTE]
        vectores = _vectorizar([texto for _, _, texto in lote], puerto)
        for (doc, campo, _), vector in zip(lote, vectores, strict=True):
            doc[campo] = vector
    _LOG.info("Vectores locales reconstruidos para la reversión: %d", len(pendientes))
    return copia
