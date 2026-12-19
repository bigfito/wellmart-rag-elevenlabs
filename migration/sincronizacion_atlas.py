"""RF-64. Sincroniza altas operativas con los escritores detenidos en ambos extremos."""

import logging
from datetime import UTC, datetime

from bson.errors import BSONError
from pymongo.database import Database
from pymongo.errors import PyMongoError
from pymongo.read_concern import ReadConcern
from pymongo.write_concern import WriteConcern

from migration.aceptacion_traslado import aceptar
from migration.preparacion_traslado import Instantanea, _COLECCIONES, _OPERATIVAS, planificar
from migration.inventario import _contenido, capturar
from migration.verificacion_posterior import exigir_vigencia

_LOG = logging.getLogger(__name__)


def _validar_host_remoto(destino: Database) -> None:
    """Comprueba los nodos descubiertos tras autenticar la conexión."""
    cliente = destino.client
    nodos = cliente.nodes
    if (cliente.options.direct_connection or cliente.options.pool_options.tls_allow_invalid_hostnames
            or not nodos or any(not host.lower().endswith(".mongodb.net") for host, _ in nodos)):
        raise ValueError("El cliente de destino no corresponde a Atlas.")


def _verificar_identidad(destino: Database) -> None:
    estado = destino.command("connectionStatus")
    usuarios = estado.get("authInfo", {}).get("authenticatedUsers")
    if usuarios != [{"user": "wellmart_migracion", "db": "admin"}]:
        raise ValueError("Se requiere exclusivamente la identidad temporal de migración.")
    _validar_host_remoto(destino)


def _comprobar(actual: Instantanea, inicial: Instantanea) -> None:
    if _contenido(actual) != _contenido(inicial):
        raise ValueError("El inventario cambió durante la sincronización.")


def _insertar(
    origen: Database, destino: Database, local: Instantanea, atlas: Instantanea, altas: Instantanea,
    inicio_indices: datetime | None,
) -> None:
    with destino.client.start_session() as sesion, sesion.start_transaction(
        read_concern=ReadConcern("snapshot"), write_concern=WriteConcern("majority")
    ):
        previo = {n: list(destino[n].find({}, session=sesion)) for n in _COLECCIONES}
        _comprobar(previo, atlas)
        if inicio_indices is not None:
            exigir_vigencia(inicio_indices)
        for nombre in _OPERATIVAS:
            if altas[nombre]:
                destino[nombre].insert_many(altas[nombre], ordered=True, session=sesion)
        posterior = {n: list(destino[n].find({}, session=sesion)) for n in _COLECCIONES}
        # La sesión de Atlas no incluye la réplica local. Comprobar también su estado antes de confirmar.
        _comprobar(capturar(origen), local)
        aceptar(local, posterior, datetime.now(UTC))
        # Si la lectura caducó durante el lote, salir con error antes de confirmar.
        if inicio_indices is not None:
            exigir_vigencia(inicio_indices)


def sincronizar(
    origen: Database,
    destino: Database,
    *,
    aplicar: bool = False,
    inicio_indices: datetime | None = None,
) -> dict[str, int]:
    """Devuelve altas por colección. Solo aplica el lote con autorización explícita del llamador.

    El llamador verifica el M10, la URI SRV con TLS, los permisos y las identidades.
    Si usa el conector, pasa el inicio de la lectura validada para controlar su vigencia.
    Las lecturas estables permanecen en memoria durante esta ejecución.
    Mantener ambos extremos sin otros escritores hasta finalizar la aceptación. Si falla la
    confirmación o el cotejo posterior, conciliar el estado efectivo antes de cualquier reintento.
    """
    if type(aplicar) is not bool:
        raise ValueError("La opción de aplicación debe ser booleana.")
    if origen.name != "wellmart" or destino.name != "wellmart" or origen.client is destino.client:
        raise ValueError("Se requieren dos clientes distintos para las bases wellmart.")

    fase = "preparación"
    try:
        if aplicar:
            _verificar_identidad(destino)
        local = capturar(origen)
        atlas = capturar(destino)
        altas = planificar(local, atlas, datetime.now(UTC))
        conteos = {nombre: len(altas[nombre]) for nombre in _OPERATIVAS}
        if inicio_indices is not None:
            exigir_vigencia(inicio_indices)
        if aplicar and any(conteos.values()):
            fase = "transacción o confirmación"
            _insertar(origen, destino, local, atlas, altas, inicio_indices)
            fase = "aceptación posterior"
            _comprobar(capturar(origen), local)
            aceptar(local, capturar(destino), datetime.now(UTC))
    except PyMongoError:
        raise RuntimeError(f"Fallo de MongoDB en {fase}. Conciliar ambos extremos antes de reintentar.") from None
    except (BSONError, ValueError, KeyError, TypeError, AttributeError, OverflowError, RecursionError):
        raise ValueError(f"Control fallido en {fase}. Revisar identidad e inventarios.") from None

    _LOG.info("RF-64. %s con %d altas operativas.", "Sincronización" if aplicar else "Plan", sum(conteos.values()))
    return conteos
