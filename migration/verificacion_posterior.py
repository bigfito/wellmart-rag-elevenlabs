"""8H. Controles de lectura poscorte y comprobación de evidencias reales de RF-41."""

import hashlib
import json
import logging
from datetime import UTC, datetime, timedelta
from pathlib import Path

from pymongo.database import Database
from pymongo.errors import OperationFailure, PyMongoError

from migration.aceptacion_traslado import aceptar
from migration.inventario import _COLECCIONES, capturar

_LOG = logging.getLogger(__name__)
_TTL = {
    "session": ("session_caducidad", "expires_at"),
    "session_event": ("evento_caducidad", "expires_at"),
    "customer_memory": ("memoria_caducidad", "metadata.expires_at"),
}
# Nombre del índice de texto, nombre del vectorial y ruta del vector manual de la opción B.
_BUSQUEDA = {
    "faq": ("faq_search_index", "faq_vector_index", None),
    "policy": ("policy_search_index", "policy_vector_index", None),
    "session": ("session_text_index", "session_vector_index", "title_embedding"),
    "customer_memory": (None, "memory_vector_index", "memory_embedding"),
}
_PREGUNTAS = Path(__file__).resolve().parents[1] / "src/test/resources/evaluacion/preguntas.json"
_IDS = {f"Q{i:02}" for i in range(1, 31)}
_CRITICOS = {f"Q{i:02}" for i in range(22, 31)}


def _exigir(ok: bool, mensaje: str) -> None:
    if not ok:
        raise ValueError(mensaje)


class AccesoBusquedaDenegado(ValueError):
    """MongoDB denegó la enumeración de índices de búsqueda."""


def _validar_ttl(atlas: Database, nombre: str) -> None:
    ttl = {k: v for k, v in atlas[nombre].index_information().items() if "expireAfterSeconds" in v}
    if nombre in _TTL:
        indice, campo = _TTL[nombre]
        datos = ttl.pop(indice, {})
        _exigir(datos.get("key") == [(campo, 1)] and datos.get("expireAfterSeconds") == 0
                and "partialFilterExpression" not in datos, f"TTL incorrecto en {nombre}.")
    _exigir(not ttl, f"Caducidad adicional en {nombre}.")


def _validar_busqueda(nombre: str, indices: list[dict]) -> None:
    _exigir(isinstance(indices, list), "Se requiere una lista de índices por colección.")
    if nombre not in _BUSQUEDA:
        _exigir(not indices, f"Índice de búsqueda no previsto en {nombre}.")
        return
    texto, vector, ruta = _BUSQUEDA[nombre]
    esperados = {vector, texto} if texto else {vector}
    _exigir(len(indices) == len(esperados) and {i["name"] for i in indices} == esperados,
            f"Inventario de índices de búsqueda incorrecto en {nombre}.")
    for indice in indices:
        _exigir(indice["status"] == "READY" and indice["queryable"] is True,
                f"Índice no disponible en {nombre}.")
        if indice["name"] == texto:
            _exigir(indice["type"] == "search", f"Tipo incorrecto en el índice de texto de {nombre}.")
            continue
        definiciones = indice["latestDefinition"]["fields"]
        if nombre in {"faq", "policy"}:
            _exigir(any(c["type"] == "filter" and c.get("path") == "metadata.locale" for c in definiciones),
                    f"Falta filtro de idioma en el índice vectorial de {nombre}.")
        campos = [c for c in definiciones if c["type"] != "filter"]
        _exigir(indice["type"] == "vectorSearch" and len(campos) == 1,
                f"Definición vectorial inválida en {nombre}.")
        esperado = (
            {"type": "vector", "path": ruta, "numDimensions": 1024, "similarity": "cosine"}
            if ruta else {"type": "autoEmbed", "path": "content", "model": "voyage-4", "modality": "text"}
        )
        _exigir(all(campos[0].get(k) == v for k, v in esperado.items()),
                f"Campo vectorial incompatible en {nombre}.")


def verificar_indices(atlas: Database) -> dict[str, int]:
    """Control de solo lectura previo o posterior sobre las seis colecciones del destino."""
    try:
        _exigir(atlas.name == "wellmart", "Se requiere la base wellmart.")
        for nombre in _COLECCIONES:
            _validar_ttl(atlas, nombre)
            try:
                indices = list(atlas[nombre].list_search_indexes())
            except OperationFailure as exc:
                if exc.code == 13:
                    raise AccesoBusquedaDenegado("MongoDB denegó $listSearchIndexes (13).") from None
                raise
            _validar_busqueda(nombre, indices)
    except (PyMongoError, KeyError, TypeError, AttributeError, IndexError):
        raise ValueError("Revisa las definiciones y permisos de lectura de índices.") from None
    return {"busqueda": sum(1 + bool(i[0]) for i in _BUSQUEDA.values()), "ttl": len(_TTL)}


def exigir_vigencia(inicio: datetime) -> None:
    """Rechaza lecturas futuras o de más de cinco minutos."""
    _exigir(timedelta(0) <= datetime.now(UTC) - inicio <= timedelta(minutes=5),
            "Se requiere una lectura actual del conector de Atlas.")


def verificar_indices_conector(atlas: Database, host: str, lectura: dict) -> datetime:
    """Valida la lectura de búsqueda del conector y los TTL en vivo. Devuelve el inicio UTC."""
    try:
        _exigir(host and atlas.name == lectura["database"] == "wellmart" and lectura["host"] == host,
                "La lectura de Atlas no corresponde al destino.")
        inicio = datetime.fromisoformat(lectura["inicioUtc"])
        _exigir(inicio.utcoffset() == timedelta(0), "Se requiere la hora UTC de la lectura.")
        exigir_vigencia(inicio)
        colecciones = lectura["colecciones"]
        _exigir(isinstance(colecciones, dict) and set(colecciones) == set(_COLECCIONES),
                "La lectura debe incluir exactamente las seis colecciones.")
        for nombre in _COLECCIONES:
            datos = colecciones[nombre]
            indices = datos["searchIndexes"]
            cantidad = datos["searchIndexesCount"]
            _exigir(type(cantidad) is int and cantidad == len(indices), "Recuento de índices inconsistente.")
            _validar_busqueda(nombre, indices)
            _validar_ttl(atlas, nombre)
        exigir_vigencia(inicio)
        return inicio
    except (PyMongoError, KeyError, TypeError, AttributeError, IndexError, ValueError, OverflowError):
        raise ValueError("Revisa destino, hora, índices del conector y caducidades en Atlas.") from None


def verificar(
    local: Database, atlas: Database, *, host: str = "", indices_atlas: dict | None = None
) -> dict[str, int]:
    """Coteja dos bases wellmart con escrituras detenidas. No crea ni modifica recursos."""
    try:
        _exigir(local.name == atlas.name == "wellmart" and local.client is not atlas.client,
                "Se requieren dos clientes separados y la base wellmart.")
        inicio = None
        if indices_atlas is not None:
            inicio = verificar_indices_conector(atlas, host, indices_atlas)
        origen = capturar(local)
        destino = capturar(atlas)
        if indices_atlas is None:
            verificar_indices(atlas)
        totales = aceptar(origen, destino, datetime.now(UTC))
        if inicio is not None:
            exigir_vigencia(inicio)
    except (PyMongoError, KeyError, TypeError, AttributeError, IndexError):
        raise ValueError("No fue posible verificar los datos y los índices con la cuenta de lectura.") from None
    _LOG.info("Verificados seis inventarios, siete índices de búsqueda y tres caducidades.")
    return totales


def huella_muestra(muestra: dict) -> str:
    """Identifica un dictamen, su fuente y su pregunta sin duplicar el contenido en el acta."""
    canonico = json.dumps(muestra, sort_keys=True, separators=(",", ":"), ensure_ascii=False)
    return hashlib.sha256(canonico.encode("utf-8")).hexdigest()


def _por_id(filas: list[dict]) -> dict[str, dict]:
    _exigir(isinstance(filas, list) and len(filas) == 30, "Se requieren treinta casos.")
    indice = {fila["id"]: fila for fila in filas}
    _exigir(indice.keys() == _IDS, "Faltan preguntas o hay identificadores duplicados.")
    return indice


def _revision(muestras: list[dict], preguntas: dict, revisiones: list[dict]) -> int:
    _exigir(isinstance(muestras, list) and len(muestras) == 5, "Faltan muestras del juez.")
    pendientes = set()
    for muestra in muestras:
        veredicto = muestra["veredicto"]
        _exigir(isinstance(veredicto, dict) and veredicto["frase"].strip()
                and veredicto["veredicto"] in {"respaldada", "agrega_algo", "enlace_con_datos", "contradice"}
                and veredicto in preguntas[muestra["id"]]["veredictos"] and muestra["fuente"].strip(),
                "La muestra no corresponde a un dictamen del informe.")
        pendientes.add(huella_muestra(muestra))

    _exigir(len(pendientes) == 5 and isinstance(revisiones, list) and len(revisiones) == 5,
            "Se requiere un acta independiente de cinco revisiones distintas.")
    for fila in revisiones:
        _exigir(fila["huella"] in pendientes and fila["confirmado"] is True and fila["justificacion"].strip(),
                "Revisión manual ausente, repetida o pendiente de conciliación.")
        pendientes.remove(fila["huella"])
    return len(revisiones)


def verificar_rf41(informe: dict, juez: dict, revisiones: list[dict]) -> dict[str, int]:
    """Verifica real.json, real-entradas-juez.json y un acta independiente de la corrida poscorte."""
    try:
        _exigir(informe["modo"] == "real" and informe["resultado"] == "aprobado"
                and informe["totalPreguntas"] == informe["evaluadas"] == 30 and informe["omitidas"] == 0,
                "RF-41 requiere una corrida real, completa y aprobada.")
        referencia = _por_id(json.loads(_PREGUNTAS.read_text(encoding="utf-8"))["preguntas"])
        preguntas = _por_id(informe["preguntas"])
        entradas = _por_id(juez["entradas"])
        for clave, fila in preguntas.items():
            entrada = entradas[clave]
            _exigir(fila["incompleta"] is False and type(fila["acierto"]) is bool
                    and fila["grupo"] == referencia[clave]["grupo"]
                    and entrada["datos"]["pregunta"] == referencia[clave]["texto"],
                    "Pregunta incompleta o incompatible con el banco de RF-41.")
            _exigir(entrada["citasNoVigentes"] == [],
                    "Falta la comprobación de vigencia o se usaron citas no vigentes.")
            _exigir(all(isinstance(obj[k], list) for obj in (fila, entrada)
                        for k in ("posiciones", "citas", "herramientas"))
                    and all(fila[k] == entrada[k] for k in ("estado", "respuesta", "posiciones"))
                    and all(sorted(fila[k]) == sorted(entrada[k]) for k in ("citas", "herramientas")),
                    "El informe y las entradas del juez difieren.")
        aciertos = sum(f["acierto"] for f in preguntas.values())
        criticos = sum(preguntas[k]["acierto"] for k in _CRITICOS)
        _exigir(informe["aciertos"] == aciertos and aciertos >= 27 and criticos == 9,
                "El recuento de aciertos o los grupos críticos incumplen RF-41.")
        revisadas = _revision(informe["muestrasJuez"], preguntas, revisiones)
    except (KeyError, AttributeError, TypeError, OSError, json.JSONDecodeError):
        raise ValueError("Faltan evidencias de RF-41 o su formato es incompatible.") from None
    return {"evaluadas": 30, "aciertos": aciertos, "criticos": criticos, "citasNoVigentes": 0,
            "revisiones": revisadas}
