"""8F. Ensayo de retorno a una réplica local vacía, con las escrituras detenidas."""

import logging
from datetime import UTC, datetime

from pymongo.database import Database
from pymongo.errors import BulkWriteError, PyMongoError

from migration.integridad import validar
from migration.rehidratar_locales import rehidratar
from migration.inventario import capturar, conciliar

_LOG = logging.getLogger(__name__)
_INDICES = {
    "faq": {"faq_search_index", "faq_vector_index"},
    "policy": {"policy_search_index", "policy_vector_index"},
    "session": {"session_text_index", "session_vector_index"},
    "customer_memory": {"memory_vector_index"},
}


class RechazoDeEsquema(RuntimeError):
    """MongoDB rechazó un documento de la transacción por su esquema."""


def _destino_local(destino: Database) -> None:
    cliente = destino.client
    if destino.name != "wellmart" or not cliente.options.direct_connection:
        raise ValueError("Se requiere una conexión directa a la base local del ensayo.")
    host, puerto = cliente.address
    if host != "127.0.0.1" or puerto == 27017 or destino.command("hello").get("setName") != "rs0":
        raise ValueError("El destino debe ser la réplica local aislada en un puerto alternativo.")
    if any(capturar(destino).values()):
        raise ValueError("Se requiere un destino vacío. No se sobrescribe una restauración previa.")


def comprobar_indices(destino: Database) -> int:
    """Comprueba los siete índices requeridos antes de permitir las pruebas de lectura."""
    for nombre, esperados in _INDICES.items():
        listos = {
            indice["name"] for indice in destino[nombre].list_search_indexes()
            if indice.get("status") == "READY" and indice.get("queryable") is True
        }
        if not esperados <= listos:
            raise ValueError(f"Índices de búsqueda de {nombre} aún no disponibles.")
    return sum(map(len, _INDICES.values()))


def ensayar(origen: Database, destino: Database, *, puerto: int = 8082) -> dict[str, int]:
    """Copia la instantánea vigente y la concilia. No toca el origen ni borra datos.

    Se requieren dos bases aisladas, sin otros escritores, con fechas UTC conscientes.
    Si falla un control posterior a la confirmación, mantener el destino aislado.
    """
    try:
        _destino_local(destino)
        comprobar_indices(destino)
        vivos = capturar(origen)
        if not vivos["faq"] or not vivos["policy"]:
            raise ValueError("Falta el corpus de conocimiento.")
        locales = rehidratar(vivos, puerto=puerto)
        validar(locales, datetime.now(UTC))
        conciliar(vivos, locales)
        # La generación de vectores puede tardar. Detectar cambios y bajas durante ese intervalo.
        conciliar(capturar(origen), locales)
        with destino.client.start_session() as sesion, sesion.start_transaction():
            for nombre in locales:
                if destino[nombre].find_one({}, {"_id": 1}, session=sesion) is not None:
                    raise ValueError("El destino recibió escrituras durante la preparación.")
            for nombre, documentos in locales.items():
                if documentos:
                    destino[nombre].insert_many(documentos, ordered=True, session=sesion)
        vuelta = capturar(destino)
        validar(vuelta, datetime.now(UTC))
        totales = conciliar(vivos, vuelta)
        comprobar_indices(destino)
        _LOG.info("Ensayo verificado en %d colecciones.", len(totales))
        return totales
    except BulkWriteError as error:
        if any(e.get("code") == 121 for e in (error.details or {}).get("writeErrors", [])):
            raise RechazoDeEsquema("El validador rechazó el lote de retorno.") from None
        raise RuntimeError("Escritura rechazada. Verifica la réplica aislada.") from None
    except PyMongoError:
        raise RuntimeError(
            "Falló el ensayo MongoDB. Mantén la réplica aislada y verifica el estado de la transacción."
        ) from None
