"""RF-64. Captura de solo lectura para el ensayo de retorno con PyMongo 4.

El origen debe estar sin escrituras. Dos lecturas detectan diferencias observables,
pero no evitan cambios posteriores o transitorios.
El llamador conserva las copias en memoria y suministra la base ya autenticada.
"""

import logging

from bson import BSON
from bson.errors import BSONError
from pymongo.database import Database
from pymongo.errors import PyMongoError

from migration.rehidratar_locales import vector_valido

_LOG = logging.getLogger(__name__)
_COLECCIONES = ("faq", "policy", "usuario", "session", "session_event", "customer_memory")
_VECTORES = {
    "faq": "faq_embedding",
    "policy": "policy_embedding",
    "session": "title_embedding",
    "customer_memory": "memory_embedding",
}


def _leer(db: Database) -> dict[str, list[dict]]:
    try:
        # find() también devuelve una lista vacía cuando la colección no existe.
        visibles = db.list_collection_names(authorizedCollections=True)
        if not set(_COLECCIONES).issubset(visibles):
            raise ValueError("Faltan colecciones de Wellmart o permisos de lectura.")
        return {nombre: list(db[nombre].find({})) for nombre in _COLECCIONES}
    except PyMongoError:
        # El texto del controlador puede incluir direcciones y valores de la consulta.
        raise ValueError("La lectura de Wellmart falló. Revisa la conexión y los permisos.") from None


def _bson(documento: dict) -> bytes:
    try:
        return BSON.encode(documento)
    except (BSONError, OverflowError, TypeError, ValueError):
        raise ValueError("La captura contiene un documento BSON inválido.") from None


def _indexar(documentos: list[dict]) -> dict[bytes, dict]:
    if not isinstance(documentos, list):
        raise ValueError("Cada colección debe contener una lista de documentos.")
    indice = {}
    for documento in documentos:
        if not isinstance(documento, dict) or documento.get("_id") is None:
            raise ValueError("Documento sin identificador de Wellmart.")
        # Con la igualdad de Python, Int64(1), 1, 1.0 y True serían la misma clave.
        clave = _bson({"_id": documento["_id"]})
        if clave in indice:
            raise ValueError("Identificador duplicado en la captura.")
        indice[clave] = documento
    return indice


def _contenido(copia: dict[str, list[dict]]) -> dict[str, dict[bytes, bytes]]:
    return {
        nombre: {clave: _bson(doc) for clave, doc in _indexar(documentos).items()}
        for nombre, documentos in copia.items()
    }


def capturar(db: Database) -> dict[str, list[dict]]:
    """Devuelve las seis colecciones completas, incluidas las vacías.

    Conserva los tipos BSON de PyMongo. Falla con ValueError si falta una colección,
    hay duplicados o difieren los documentos de las dos pasadas, incluidos vectores.
    El orden de lectura de los documentos puede variar.
    """
    primera = _contenido(_leer(db))
    segunda = _leer(db)
    if primera != _contenido(segunda):
        raise ValueError("Las lecturas difieren. Congela las escrituras y revisa las caducidades.")
    _LOG.info("Captura estable de seis colecciones de Wellmart.")
    return segunda


def _equivalentes(nombre: str, antes: dict, despues: dict) -> bool:
    campo = _VECTORES.get(nombre)
    if not campo:
        return _bson(antes) == _bson(despues)
    if nombre == "session":
        metadata = antes.get("metadata")
        if not isinstance(metadata, dict):
            return False
        if "title" not in metadata:
            return campo not in antes and _bson(antes) == _bson(despues)
    if not vector_valido(despues.get(campo)):
        return False
    # La opción B conserva los vectores operativos válidos del origen.
    if nombre in ("session", "customer_memory") and vector_valido(antes.get(campo)):
        return _bson(antes) == _bson(despues)
    origen = {k: v for k, v in antes.items() if k != campo}
    destino = {k: v for k, v in despues.items() if k != campo}
    return _bson(origen) == _bson(destino)


def conciliar(origen: dict[str, list[dict]], destino: dict[str, list[dict]]) -> dict[str, int]:
    """Compara la captura de Atlas y su restauración local sin modificar ninguna.

    Devuelve el número de documentos conciliados por colección. Ante una diferencia
    de identificadores, campos, valores o tipos BSON lanza ValueError. Solo admite
    regenerar el vector raíz de FAQ y políticas o reparar vectores operativos que
    faltaban o eran inválidos. El resultado local debe contener vectores válidos.
    """
    if set(origen) != set(_COLECCIONES) or set(destino) != set(_COLECCIONES):
        raise ValueError("La conciliación requiere las seis colecciones de Wellmart.")
    informe = {}
    for nombre in _COLECCIONES:
        antes = _indexar(origen[nombre])
        despues = _indexar(destino[nombre])
        if antes.keys() != despues.keys():
            raise ValueError(f"Los identificadores de {nombre} difieren.")
        if any(not _equivalentes(nombre, doc, despues[clave]) for clave, doc in antes.items()):
            raise ValueError(f"El contenido o los tipos BSON de {nombre} difieren.")
        informe[nombre] = len(antes)
    _LOG.info("Conciliación completa de %d documentos.", sum(informe.values()))
    return informe
