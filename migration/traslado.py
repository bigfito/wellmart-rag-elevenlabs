"""Operaciones RF-64. Solo el modo aplicar con confirmación permite insertar en Atlas."""

import argparse
import json
import os
import re
import sys
from contextlib import ExitStack

from pymongo import MongoClient
from pymongo.database import Database
from pymongo.errors import PyMongoError

from migration.preparacion_traslado import _COLECCIONES, _OPERATIVAS
from migration.sincronizacion_atlas import sincronizar
from migration.verificacion_posterior import (
    AccesoBusquedaDenegado,
    verificar,
    verificar_indices,
    verificar_indices_conector,
)

_HOST = re.compile(r"(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+mongodb\.net")
_IDENTIDAD = "wellmart_migracion"
_LOCAL = "wellmart_app"


def _variable(nombre: str) -> str:
    valor = os.environ.get(nombre)
    if not valor or not valor.strip():
        raise ValueError(f"Falta {nombre}.")
    return valor


def _destinos() -> tuple[str, int]:
    host = _variable("WELLMART_ATLAS_HOST")
    if not host.isascii():
        raise ValueError("El host debe coincidir con el nombre DNS proporcionado por Atlas.")
    host = host.lower()
    puerto = int(os.environ.get("MONGO_PORT", "27017"))
    if len(host) > 253 or not _HOST.fullmatch(host) or not 1 <= puerto <= 65535:
        raise ValueError("Revisa el host SRV y el puerto local.")
    return host, puerto


def _conectar(pila: ExitStack, host: str, puerto: int) -> tuple[Database, Database]:
    comunes = dict(authSource="admin", tz_aware=True, retryWrites=False, serverSelectionTimeoutMS=10000)
    local = pila.enter_context(MongoClient(
        "127.0.0.1", puerto, directConnection=True, username=_LOCAL,
        password=_variable("WELLMART_LOCAL_PASSWORD"), **comunes
    ))
    remoto = pila.enter_context(MongoClient(
        f"mongodb+srv://{host}/wellmart", tls=True, username=_IDENTIDAD,
        password=_variable("WELLMART_MIGRACION_PASSWORD"), **comunes
    ))
    return local["wellmart"], remoto["wellmart"]


def _permisos(info: dict) -> None:
    # Una segunda asignación de roles podría ampliar el acceso de la cuenta temporal.
    esperados = {n: {"find", "listIndexes", "listSearchIndexes"} for n in _COLECCIONES}
    for nombre in _OPERATIVAS:
        esperados[nombre].add("insert")
    efectivos = {n: set() for n in _COLECCIONES}
    for linea in info.get("authenticatedUserPrivileges", []):
        recurso = linea["resource"]
        nombre = recurso.get("collection")
        if nombre not in efectivos or recurso != {"db": "wellmart", "collection": nombre}:
            raise ValueError("El alcance de la cuenta de migración excede las colecciones previstas.")
        efectivos[nombre].update(linea["actions"])
    if efectivos != esperados:
        raise ValueError("Los privilegios de la cuenta de migración no coinciden con el plan.")


def _identidades(local: Database, atlas: Database) -> None:
    for base, usuario in ((local, _LOCAL), (atlas, _IDENTIDAD)):
        info = base.command("connectionStatus", showPrivileges=base is atlas)["authInfo"]
        if info.get("authenticatedUsers") != [{"user": usuario, "db": "admin"}]:
            raise ValueError("Identidad de conexión distinta de la prevista.")
        if base is atlas:
            _permisos(info)
    if local.command("hello").get("setName") != "rs0":
        raise ValueError("Réplica de origen incorrecta.")


def ejecutar(modo: str, *, confirmar: bool = False, indices_atlas: dict | None = None) -> dict[str, int]:
    """Solo devuelve recuentos. Mantener las escrituras suspendidas al aplicar y verificar."""
    if modo not in ("plan", "aplicar", "verificar"):
        raise ValueError("Modo de operación incorrecto.")
    if type(confirmar) is not bool or (modo == "aplicar") != confirmar:
        raise ValueError("Confirmación de corte ausente o fuera de contexto.")
    host, puerto = _destinos()
    with ExitStack() as pila:
        origen, destino = _conectar(pila, host, puerto)
        _identidades(origen, destino)
        if modo == "verificar":
            return verificar(origen, destino, host=host, indices_atlas=indices_atlas)
        if indices_atlas is None:
            verificar_indices(destino)
            return sincronizar(origen, destino, aplicar=modo == "aplicar")

        inicio = verificar_indices_conector(destino, host, indices_atlas)
        return sincronizar(origen, destino, aplicar=modo == "aplicar", inicio_indices=inicio)


def _sin_duplicados(pares: list[tuple]) -> dict:
    datos = dict(pares)
    if len(datos) != len(pares):
        raise ValueError("Clave duplicada en la lectura de Atlas.")
    return datos


def main(argv: list[str] | None = None) -> int:
    """Lee la configuración del proceso. Las credenciales nunca son argumentos."""
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("modo", choices=("plan", "aplicar", "verificar"), nargs="?", default="plan")
    parser.add_argument("--confirmar-corte", action="store_true", help="Solo con el corte ya autorizado.")
    parser.add_argument("--indices-atlas-stdin", action="store_true",
                        help="Usa una lectura JSON nueva del conector de Atlas por entrada estándar.")
    args = parser.parse_args(argv)
    if args.confirmar_corte != (args.modo == "aplicar"):
        parser.error("El modo aplicar exige --confirmar-corte. Ningún otro modo admite esa opción.")
    try:
        if args.indices_atlas_stdin:
            try:
                lectura = json.load(sys.stdin, object_pairs_hook=_sin_duplicados)
                if not isinstance(lectura, dict):
                    raise ValueError
            except (ValueError, RecursionError):
                print("Lectura JSON de índices inválida.", file=sys.stderr)
                return 1
            totales = ejecutar(args.modo, confirmar=args.confirmar_corte, indices_atlas=lectura)
        else:
            totales = ejecutar(args.modo, confirmar=args.confirmar_corte)
    except AccesoBusquedaDenegado:
        print("MongoDB denegó $listSearchIndexes (13). Operación detenida.", file=sys.stderr)
        print("Usa --indices-atlas-stdin con una lectura actual del conector de Atlas.", file=sys.stderr)
        return 1
    except (ValueError, OSError, KeyError, TypeError, RuntimeError, PyMongoError):
        # Los errores nativos pueden incluir URI, rutas privadas o documentos completos.
        print(f"Control de {args.modo} fallido. Revisa configuración, permisos, índices y capturas.", file=sys.stderr)
        if args.modo == "aplicar":
            print("Mantén las escrituras detenidas. Concilia ambas bases antes de reintentar.", file=sys.stderr)
        return 1
    resultado = {"modo": args.modo, "conteos": totales}
    if args.indices_atlas_stdin:
        resultado["indicesBusqueda"] = "conector-atlas"
    print(json.dumps(resultado, sort_keys=True))
    return 0


if __name__ == "__main__":
    sys.exit(main())
