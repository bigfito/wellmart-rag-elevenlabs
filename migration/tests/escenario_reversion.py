"""Escenario sintético de 8F sobre una copia local del conocimiento de Atlas."""

from copy import deepcopy
from datetime import UTC, datetime, timedelta
from secrets import token_hex

from bson import Int64, ObjectId
from pymongo.database import Database

from migration.ensayo_reversion import RechazoDeEsquema, ensayar
from migration.inventario import capturar, conciliar

_TESTIGO = token_hex(16)
_COLECCIONES = ("faq", "policy", "USUARIO", "session", "session_event", "customer_memory")


def preparar(origen: Database, corpus: dict[str, list[dict]]) -> None:
    """Inicializa exclusivamente una wellmart_prueba local y desechable."""
    if (origen.name != "wellmart_prueba" or not origen.client.options.direct_connection
            or origen.client.address[0] != "127.0.0.1" or origen.client.address[1] == 27017
            or origen.list_collection_names()):
        raise ValueError("Se requiere la base desechable vacía de la réplica del ensayo.")
    if set(corpus) != {"faq", "policy"} or any(not corpus[n] for n in corpus):
        raise ValueError("Falta el corpus del ensayo.")
    for nombre in _COLECCIONES:
        origen.create_collection(nombre)
    for nombre, documentos in corpus.items():
        origen[nombre].insert_many(deepcopy(documentos))
    # Documento transitorio que deberá desaparecer de la captura final.
    temporal = deepcopy(corpus["faq"][0])
    temporal["_id"] = temporal["metadata"]["faq_id"] = "FAQ-DEVO-999"
    temporal["testigo"] = _TESTIGO
    origen.faq.insert_one(temporal)


def cambiar(origen: Database) -> None:
    """Aplica altas, una baja y cambios tras la primera copia del ensayo."""
    if (origen.name != "wellmart_prueba" or not origen.client.options.direct_connection
            or origen.client.address[0] != "127.0.0.1" or origen.client.address[1] == 27017):
        raise ValueError("Solo se permite modificar la copia desechable.")
    if origen.faq.delete_one({"_id": "FAQ-DEVO-999", "testigo": _TESTIGO}).deleted_count != 1:
        raise ValueError("Falta el testigo de borrado.")
    for nombre, clave in (("faq", "FAQ-DEVO-001"), ("policy", "POL-DEVO-001#1")):
        cambio = origen[nombre].update_one(
            {"_id": clave}, [{"$set": {"content": {"$concat": ["$content", " Control de retorno ocho efe."]}}}]
        )
        if cambio.modified_count != 1:
            raise ValueError("No se pudo editar el documento de control.")
    ahora = datetime.now(UTC) - timedelta(minutes=10)
    vence = ahora + timedelta(days=30)
    operador = "prueba.retorno"
    origen.USUARIO.insert_one({
        "_id": ObjectId(), "username": operador, "displayName": "Prueba de retorno", "testigo": _TESTIGO,
        "passwordHash": "$2b$12$" + token_hex(27)[:53],
    })
    origen.session.insert_one({
        "_id": "sesion-8f", "created_at": ahora, "expires_at": vence,
        "event_version": Int64(1), "last_seq": Int64(2),
        "metadata": {"principal_name": operador, "customer_id": Int64(1), "title": "Consulta de devolución"},
    })
    origen.session_event.insert_many([
        {"_id": f"evento-{n}", "session_id": "sesion-8f", "seq": Int64(n),
         "timestamp": ahora + timedelta(seconds=n), "event_type": "MESSAGE",
         "message_type": tipo, "payload": {}, "metadata": {}, "expires_at": vence}
        for n, tipo in enumerate(("USER", "ASSISTANT"), 1)
    ])
    origen.customer_memory.insert_one({
        "_id": "memoria-8f", "content": "Prefiere respuestas breves.",
        "metadata": {"customer_id": Int64(1), "kind": "fact", "key": "estilo", "session_id": "sesion-8f",
                     "approved_by": operador, "approved_at": ahora, "last_used_at": ahora,
                     "expires_at": ahora + timedelta(days=365)},
    })


def probar(origen: Database, destino: Database, *, puerto: int) -> dict[str, int]:
    """Comprueba que un rechazo del validador aborta el lote y que el reintento conserva el estado vivo."""
    if origen.name != "wellmart_prueba" or origen.client is not destino.client:
        raise ValueError("Las bases deben pertenecer al mismo laboratorio.")
    control = {"username": "prueba.retorno", "testigo": _TESTIGO}
    if origen.USUARIO.update_one(control, {"$unset": {"displayName": "", "testigo": ""}}).modified_count != 1:
        raise ValueError("Falta el operador de control.")
    try:
        ensayar(origen, destino, puerto=puerto)
    except RechazoDeEsquema:
        if any(capturar(destino).values()):
            raise AssertionError("Una escritura parcial sobrevivió al rechazo.") from None
    else:
        raise AssertionError("Se aceptó un operador sin nombre.")
    origen.USUARIO.update_one({"username": "prueba.retorno"}, {"$set": {"displayName": "Prueba de retorno"}})
    totales = ensayar(origen, destino, puerto=puerto)
    if destino.faq.find_one({"_id": "FAQ-DEVO-999"}) is not None:
        raise AssertionError("Se reintrodujo la baja.")
    conciliar(capturar(origen), capturar(destino))
    return totales
