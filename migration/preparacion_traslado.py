"""RF-64, opción B. Plan en memoria y ensayo transaccional en una réplica desechable."""

import logging
from datetime import UTC, datetime

from pymongo.database import Database
from pymongo.errors import PyMongoError

from migration.aceptacion_traslado import aceptar
from migration.inventario import _contenido, _indexar, capturar

_LOG = logging.getLogger(__name__)
_OPERATIVAS = ("usuario", "session", "session_event", "customer_memory")
_COLECCIONES = ("faq", "policy", *_OPERATIVAS)
Instantanea = dict[str, list[dict]]


def planificar(local: Instantanea, atlas: Instantanea, ahora: datetime) -> Instantanea:
    """Calcula solo altas pendientes. Rechaza cambios, bajas y diferencias de conocimiento.

    El resultado contiene datos privados. En los informes se usan únicamente recuentos.
    Los documentos no se modifican. Se preservan los vectores operativos de la opción B.
    """
    if set(local) != set(_COLECCIONES) or set(atlas) != set(_COLECCIONES):
        raise ValueError("Se requieren las seis colecciones en ambas instantáneas.")
    altas = {}
    previsto = dict(atlas)
    for nombre in _OPERATIVAS:
        existentes = _indexar(atlas[nombre])
        altas[nombre] = [
            doc for clave, doc in _indexar(local[nombre]).items() if clave not in existentes
        ]
        previsto[nombre] = atlas[nombre] + altas[nombre]
    # Una fila con el mismo id pero otro valor, o una baja no conciliada, detiene todo el plan.
    aceptar(local, previsto, ahora)
    return altas


def _validar_laboratorio(destino: Database) -> None:
    cliente = destino.client
    if destino.name != "wellmart_prueba" or not cliente.options.direct_connection:
        raise ValueError("Solo se admite una conexión directa a wellmart_prueba.")
    host, puerto = cliente.address
    if host != "127.0.0.1" or puerto == 27017:
        raise ValueError("Se requiere el laboratorio local en un puerto alternativo.")
    if destino.command("hello").get("setName") != "rs0":
        raise ValueError("Réplica de ensayo incorrecta.")


def ensayar_altas(destino: Database, *, local: Instantanea, atlas: Instantanea) -> dict[str, int]:
    """Ensaya las altas con inventarios en memoria y un destino local desechable.

    El laboratorio debe tener los validadores y el inventario del piloto, sin otros escritores.
    """
    try:
        _validar_laboratorio(destino)
        altas = planificar(local, atlas, datetime.now(UTC))
        with destino.client.start_session() as sesion, sesion.start_transaction():
            actual = {n: list(destino[n].find({}, session=sesion)) for n in _COLECCIONES}
            if _contenido(actual) != _contenido(atlas):
                raise ValueError("El laboratorio difiere del inventario de destino.")
            for nombre, filas in altas.items():
                if filas:
                    destino[nombre].insert_many(filas, ordered=True, session=sesion)
            final = {n: list(destino[n].find({}, session=sesion)) for n in _COLECCIONES}
            aceptar(local, final, datetime.now(UTC))
        aceptar(local, capturar(destino), datetime.now(UTC))
    except PyMongoError:
        raise RuntimeError("Verifica el estado del laboratorio antes de reintentar el ensayo.") from None
    totales = {nombre: len(filas) for nombre, filas in altas.items()}
    _LOG.info("Ensayo 8G verificado con %d altas.", sum(totales.values()))
    return totales
