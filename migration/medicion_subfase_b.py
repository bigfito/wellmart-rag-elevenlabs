"""RF-64 · Subfase B · B2. Mide autoEmbed de historial y memoria en wellmart_prueba de Atlas.

Lee la URI por la entrada estándar. Inserta documentos sintéticos con _id "subb-", mide el
retraso de indexación y los puntajes, y al terminar borra solo esos documentos.
"""

import argparse
import csv
import getpass
import json
import logging
import math
import sys
import time
import unicodedata
from datetime import UTC, datetime, timedelta
from pathlib import Path

from bson.int64 import Int64
from pymongo import MongoClient
from pymongo.errors import OperationFailure, PyMongoError

from migration.sincronizacion_atlas import _validar_host_remoto

_LOG = logging.getLogger(__name__)

BASE_PERMITIDA = "wellmart_prueba"
PREFIJO = "subb-"
CLIENTE_A = 910041
CLIENTE_B = 910042
_OPERADOR = "medicion.subfase.b"
_SESION_ORIGEN = "subb-sesion-medicion"
_CANDIDATOS = 100
_LIMITE_SONDEO = 100
_RAIZ = Path(__file__).resolve().parents[1]
CASOS = Path(__file__).with_name("casos_subfase_b.json")
CSV_POR_OMISION = _RAIZ / "target" / "medicion-subfase-b.csv"

COLECCIONES = {
    "session": {"indice": "session_autoembed_index", "ruta": "metadata.title", "vence": "expires_at"},
    "customer_memory": {"indice": "memory_autoembed_index", "ruta": "content", "vence": "metadata.expires_at"},
}
# Criterios de B2: al menos 18 de 20 paráfrasis y las 10 preguntas relacionadas.
_MINIMO_VALIDOS = {"session": 18, "customer_memory": 10}
_GRUPO_VALIDO = {"session": "parafrasis", "customer_memory": "relacionada"}
_GRUPO_AJENO = {"session": "ajena", "customer_memory": "ajena"}


class ErrorMedicion(ValueError):
    """Fallo con un mensaje propio, que nunca incluye la URI ni datos de conexión."""


def _nfc(texto: str) -> str:
    return unicodedata.normalize("NFC", texto)


def comprobar_base(base: str) -> None:
    if base != BASE_PERMITIDA:
        raise ErrorMedicion(f"Solo se admite la base {BASE_PERMITIDA}.")


def leer_uri(entrada) -> str:
    uri = getpass.getpass("URI de Atlas: ") if entrada.isatty() else entrada.readline()
    uri = uri.strip()
    if not uri:
        raise ErrorMedicion("La entrada estándar no trae una URI.")
    return uri


def cargar_casos(ruta: Path = CASOS) -> dict:
    with open(ruta, encoding="utf-8") as archivo:
        return json.load(archivo)


# ---------------------------------------------------------------- conexión

def conectar(uri: str, base: str, fabrica=MongoClient):
    """Devuelve (cliente, base) solo si la conexión es a Atlas por SRV y la base es la de prueba."""
    comprobar_base(base)
    cliente = fabrica(uri, tz_aware=True, serverSelectionTimeoutMS=10000, appname="medicion-subfase-b")
    try:
        if cliente.options.direct_connection:
            raise ErrorMedicion("No se admite la conexión directa.")
        if cliente.get_default_database(default=base).name != base:
            raise ErrorMedicion(f"La URI apunta a una base distinta de {BASE_PERMITIDA}.")
        db = cliente[base]
        db.command("ping")
        try:
            _validar_host_remoto(db)
        except ValueError:
            raise ErrorMedicion("El cliente no corresponde a Atlas (*.mongodb.net, sin conexión directa).") from None
        return cliente, db
    except BaseException:
        cliente.close()
        raise


def comprobar_indices(db) -> None:
    for nombre, cfg in COLECCIONES.items():
        try:
            lista = list(db[nombre].list_search_indexes(cfg["indice"]))
        except OperationFailure as fallo:
            if fallo.code != 13:
                raise
            _LOG.warning("Sin permiso para leer %s; se continúa sin comprobar su estado.", cfg["indice"])
            continue
        if not lista or not lista[0].get("queryable"):
            raise ErrorMedicion(f"El índice {cfg['indice']} no existe o todavía no es consultable.")
        campos = (lista[0].get("latestDefinition") or {}).get("fields")
        if campos is not None and not any(
                c.get("type") == "autoEmbed" and c.get("path") == cfg["ruta"] for c in campos):
            raise ErrorMedicion(f"El índice {cfg['indice']} no tiene autoEmbed sobre {cfg['ruta']}.")


def filtro_borrado() -> dict:
    return {"_id": {"$regex": f"^{PREFIJO}"}, "metadata.customer_id": {"$in": [Int64(CLIENTE_A), Int64(CLIENTE_B)]}}


def borrar(db) -> dict[str, int]:
    return {n: db[n].delete_many(filtro_borrado()).deleted_count for n in COLECCIONES}


# ---------------------------------------------------------------- documentos

def construir_documentos(casos: dict, ahora: datetime) -> tuple[dict, dict]:
    """Documentos válidos según 04-memoria-colecciones-e-indices.js, sin vectores locales.

    El cliente A recibe los 20 títulos, las 4 memorias y un documento caducado por colección.
    El cliente B recibe copias de los 10 primeros títulos y de las 4 memorias: si el filtro
    por cliente fallara, sus copias aparecerían con el mismo puntaje en las consultas de A.
    """
    titulos = [_nfc(t) for t in casos["historial"]["titulos"]]
    memorias = casos["memoria"]["memorias"]
    docs = {"session": [], "customer_memory": []}
    vigentes = {n: {CLIENTE_A: {}, CLIENTE_B: {}} for n in COLECCIONES}

    def sesion(_id, cliente, titulo, vence):
        return {
            "_id": _id, "created_at": ahora, "expires_at": vence,
            "event_version": Int64(0), "last_seq": Int64(0),
            "metadata": {"principal_name": _OPERADOR, "customer_id": Int64(cliente), "title": titulo},
        }

    def memoria(_id, cliente, m, vence, aprobada=ahora):
        meta = {
            "customer_id": Int64(cliente), "kind": m["kind"], "session_id": _SESION_ORIGEN,
            "approved_by": _OPERADOR, "approved_at": aprobada, "last_used_at": aprobada, "expires_at": vence,
        }
        if m["kind"] == "fact":
            meta["key"] = m["key"]
        return {"_id": _id, "content": _nfc(m["content"]), "metadata": meta}

    for letra, cliente, cuantos in (("a", CLIENTE_A, len(titulos)), ("b", CLIENTE_B, 10)):
        for i, titulo in enumerate(titulos[:cuantos]):
            _id = f"{PREFIJO}s-{letra}-{i:02d}"
            docs["session"].append(sesion(_id, cliente, titulo, ahora + timedelta(days=30)))
            vigentes["session"][cliente][_id] = titulo
        for i, m in enumerate(memorias):
            _id = f"{PREFIJO}m-{letra}-{i}"
            docs["customer_memory"].append(memoria(_id, cliente, m, ahora + timedelta(days=365)))
            vigentes["customer_memory"][cliente][_id] = _nfc(m["content"])
    # Caducados: mismo texto que un vigente, para que un filtro de vigencia roto se note.
    docs["session"].append(sesion(f"{PREFIJO}s-a-caducada", CLIENTE_A, titulos[0], ahora - timedelta(days=1)))
    docs["customer_memory"].append(memoria(
        f"{PREFIJO}m-a-caducada", CLIENTE_A, {"kind": "summary", "content": memorias[2]["content"]},
        ahora - timedelta(days=1), aprobada=ahora - timedelta(days=2)))
    return docs, vigentes


# ---------------------------------------------------------------- consultas

def etapa_vectorial(coleccion: str, texto: str, cliente: int, ahora: datetime, limite: int,
                    exacta: bool = False) -> dict:
    cfg = COLECCIONES[coleccion]
    etapa = {
        "index": cfg["indice"], "path": cfg["ruta"], "query": {"text": _nfc(texto)}, "limit": limite,
        "filter": {"metadata.customer_id": Int64(cliente), cfg["vence"]: {"$gt": ahora}},
    }
    if exacta:
        etapa["exact"] = True
    else:
        etapa["numCandidates"] = max(_CANDIDATOS, limite)
    return {"$vectorSearch": etapa}


def pipeline(coleccion: str, texto: str, cliente: int, ahora: datetime, limite: int, *,
             posterior: bool = True, exacta: bool = False) -> list[dict]:
    vence = COLECCIONES[coleccion]["vence"]
    etapas = [
        etapa_vectorial(coleccion, texto, cliente, ahora, limite, exacta),
        {"$project": {"_id": 1, "metadata.customer_id": 1, vence: 1, "score": {"$meta": "vectorSearchScore"}}},
    ]
    if posterior:
        etapas.append({"$match": {"metadata.customer_id": Int64(cliente), vence: {"$gt": ahora}}})
    return etapas


class Medicion:
    def __init__(self, db, vigentes: dict, *, reloj=time.monotonic, dormir=time.sleep, ahora=None):
        self.db = db
        self.vigentes = vigentes
        self.reloj = reloj
        self.dormir = dormir
        self.ahora = ahora or (lambda: datetime.now(UTC))
        self.filas: list[dict] = []
        self.aislamiento: list[dict] = []

    def consultar(self, coleccion: str, texto: str, cliente: int, limite: int, caso: str, **opciones) -> list:
        etapas = pipeline(coleccion, texto, cliente, self.ahora(), limite, **opciones)
        resultados = list(self.db[coleccion].aggregate(etapas))
        propios = self.vigentes[coleccion][cliente]
        for r in resultados:
            if r.get("_id") not in propios:
                otro = next((c for c, ids in self.vigentes[coleccion].items() if r.get("_id") in ids), None)
                motivo = "otro cliente" if otro is not None else (
                    "caducado" if str(r.get("_id", "")).endswith("caducada") else "ajeno a la medición")
                self.aislamiento.append({"coleccion": coleccion, "cliente": cliente, "caso": caso,
                                         "documento": str(r.get("_id")), "motivo": motivo})
        return resultados

    # -- retraso de indexación

    def esperar_indexacion(self, inicios: dict[str, float], tiempo_maximo: float, intervalo: float) -> dict:
        """Devuelve {coleccion: {_id: segundos o None}}. None significa que agotó el tiempo."""
        pendientes = {n: {c: dict(ids) for c, ids in por.items()} for n, por in self.vigentes.items()}
        retrasos = {n: {i: None for por in self.vigentes[n].values() for i in por} for n in self.vigentes}
        while True:
            activos = [n for n in pendientes
                       if any(pendientes[n].values()) and self.reloj() - inicios[n] <= tiempo_maximo]
            if not activos:
                break
            for n in activos:
                for cliente, ids in pendientes[n].items():
                    if not ids:
                        continue
                    texto = next(iter(ids.values()))
                    vistos = self.consultar(n, texto, cliente, _LIMITE_SONDEO, "sondeo de indexación")
                    momento = self.reloj() - inicios[n]
                    for r in vistos:
                        if ids.pop(r.get("_id"), None) is not None:
                            retrasos[n][r["_id"]] = momento
            if any(any(pendientes[n].values()) for n in activos):
                self.dormir(intervalo)
        for n, por in retrasos.items():
            for _id, segundos in por.items():
                self.filas.append({"coleccion": n, "grupo": "retraso", "caso": _id, "puntaje": "",
                                   "posicion": "", "segundos": "agotado" if segundos is None else f"{segundos:.1f}"})
        return retrasos

    # -- puntajes

    def _fila(self, coleccion, grupo, caso, puntaje, posicion):
        self.filas.append({"coleccion": coleccion, "grupo": grupo, "caso": caso,
                           "puntaje": "" if puntaje is None else f"{puntaje:.4f}",
                           "posicion": posicion or "", "segundos": ""})
        return puntaje

    def _objetivo(self, coleccion, grupo, pregunta, objetivo) -> float | None:
        propios = self.vigentes[coleccion][CLIENTE_A]
        resultados = self.consultar(coleccion, pregunta, CLIENTE_A, len(propios), pregunta)
        for pos, r in enumerate(resultados, 1):
            if objetivo(propios.get(r.get("_id"), ""), r.get("_id")):
                return self._fila(coleccion, grupo, pregunta, r.get("score"), pos)
        return self._fila(coleccion, grupo, pregunta, None, None)

    def _mejor(self, coleccion, grupo, pregunta) -> float | None:
        propios = self.vigentes[coleccion][CLIENTE_A]
        resultados = self.consultar(coleccion, pregunta, CLIENTE_A, len(propios), pregunta)
        return self._fila(coleccion, grupo, pregunta, resultados[0].get("score") if resultados else None,
                          1 if resultados else None)

    def medir_puntajes(self, casos: dict) -> dict:
        h, m = casos["historial"], casos["memoria"]
        ids_titulo = list(self.vigentes["session"][CLIENTE_A])
        grupos = {"session": {}, "customer_memory": {}}
        grupos["session"]["parafrasis"] = [
            self._objetivo("session", "parafrasis", p, lambda _t, _id, i=i: _id == ids_titulo[i])
            for i, p in enumerate(h["parafrasis"])]
        grupos["session"]["ajena"] = [self._mejor("session", "ajena", p) for p in h["ajenas"]]
        grupos["session"]["cercana"] = [self._mejor("session", "cercana", p) for p in h["cercanas"]]
        grupos["customer_memory"]["relacionada"] = [
            self._objetivo("customer_memory", "relacionada", c["pregunta"],
                           lambda texto, _id, f=_nfc(c["fragmento"]): f in texto)
            for c in m["relacionadas"]]
        grupos["customer_memory"]["ajena"] = [self._mejor("customer_memory", "ajena", p) for p in m["ajenas"]]
        return grupos

    def sondear_aislamiento(self) -> None:
        """Sin $match posterior: solo el filtro de $vectorSearch separa clientes y vigencia."""
        for n in COLECCIONES:
            for cliente in (CLIENTE_A, CLIENTE_B):
                texto = next(iter(self.vigentes[n][cliente].values()))
                self.consultar(n, texto, cliente, _LIMITE_SONDEO, "sondeo de aislamiento", posterior=False)

    def probar_exacta(self) -> dict:
        resultado = {}
        for n in COLECCIONES:
            texto = next(iter(self.vigentes[n][CLIENTE_A].values()))
            try:
                filas = self.consultar(n, texto, CLIENTE_A, len(self.vigentes[n][CLIENTE_A]),
                                       "exact: true", exacta=True)
                resultado[n] = {"aceptada": True, "resultados": len(filas)}
            except OperationFailure as fallo:
                resultado[n] = {"aceptada": False, "codigo": fallo.code}
        return resultado


# ---------------------------------------------------------------- resumen

def percentil(valores: list[float], p: float) -> float | None:
    """Rango más cercano. Un documento que agotó el tiempo cuenta como infinito."""
    if not valores:
        return None
    orden = sorted(valores)
    return orden[max(1, math.ceil(p / 100 * len(orden))) - 1]


def umbral_sugerido(validos: list, ajenos: list, minimo_validos: int) -> dict | None:
    """Umbral con el que pasan al menos minimo_validos válidos y ningún ajeno, o None si no existe.

    Un válido sin puntaje (no apareció) cuenta como fallo. Un ajeno sin resultados no pasa.
    """
    puntajes = sorted((p for p in validos if p is not None), reverse=True)
    if minimo_validos < 1 or len(puntajes) < minimo_validos:
        return None
    techo = puntajes[minimo_validos - 1]
    piso = max((p for p in ajenos if p is not None), default=0.0)
    if piso >= techo:
        return None
    return {"umbral": (piso + techo) / 2, "ajeno_max": piso, "valido_limite": techo}


def resumir(retrasos: dict, grupos: dict, exacta: dict, aislamiento: list) -> dict:
    resumen = {"retraso": {}, "puntajes": {}, "umbral": {}, "exacta": exacta, "aislamiento": aislamiento}
    todos = []
    for n, por in retrasos.items():
        valores = [math.inf if s is None else s for s in por.values()]
        todos += valores
        resumen["retraso"][n] = {"p50": percentil(valores, 50), "p95": percentil(valores, 95),
                                 "documentos": len(valores), "agotados": sum(s is None for s in por.values())}
    resumen["retraso"]["total"] = {"p50": percentil(todos, 50), "p95": percentil(todos, 95),
                                   "documentos": len(todos), "agotados": sum(v == math.inf for v in todos)}
    for n, por_grupo in grupos.items():
        resumen["puntajes"][n] = {}
        for g, puntajes in por_grupo.items():
            presentes = [p for p in puntajes if p is not None]
            resumen["puntajes"][n][g] = {"min": min(presentes, default=None), "max": max(presentes, default=None),
                                         "casos": len(puntajes), "sin_resultado": len(puntajes) - len(presentes)}
        umbral = umbral_sugerido(por_grupo[_GRUPO_VALIDO[n]], por_grupo[_GRUPO_AJENO[n]], _MINIMO_VALIDOS[n])
        if umbral and "cercana" in por_grupo:
            umbral["cercanas_que_pasan"] = sum(p is not None and p >= umbral["umbral"] for p in por_grupo["cercana"])
        resumen["umbral"][n] = umbral
    return resumen


def _seg(valor) -> str:
    if valor is None:
        return "-"
    return "agotado" if valor == math.inf else f"{valor:.1f} s"


def _num(valor) -> str:
    return "-" if valor is None else f"{valor:.4f}"


def imprimir(resumen: dict, ruta_csv: Path, salida=sys.stdout) -> None:
    def linea(texto=""):
        print(texto, file=salida)

    linea("Retraso de indexación (desde la inserción hasta aparecer en $vectorSearch):")
    for n, r in resumen["retraso"].items():
        linea(f"  {n}: p50 {_seg(r['p50'])}, p95 {_seg(r['p95'])}, {r['documentos']} documentos, "
              f"{r['agotados']} agotaron el tiempo")
    linea("Puntajes por grupo (cliente A):")
    for n, grupos in resumen["puntajes"].items():
        for g, p in grupos.items():
            linea(f"  {n}/{g}: mín {_num(p['min'])}, máx {_num(p['max'])}, {p['casos']} casos, "
                  f"{p['sin_resultado']} sin resultado")
    linea("Umbral sugerido:")
    for n, u in resumen["umbral"].items():
        if u is None:
            linea(f"  {n}: no existe un umbral que separe los grupos con el criterio de B2")
        else:
            extra = f", cercanas que lo pasan {u['cercanas_que_pasan']}" if "cercanas_que_pasan" in u else ""
            linea(f"  {n}: {u['umbral']:.4f} (ajena máx {u['ajeno_max']:.4f}, "
                  f"válida límite {u['valido_limite']:.4f}{extra})")
    linea("exact: true:")
    for n, e in resumen["exacta"].items():
        linea(f"  {n}: " + ("aceptada" if e["aceptada"] else f"rechazada (código {e.get('codigo')})"))
    fallos = resumen["aislamiento"]
    linea(f"Aislamiento: {'correcto' if not fallos else f'{len(fallos)} resultados indebidos'}")
    for f in fallos[:20]:
        linea(f"  {f['coleccion']}, cliente {f['cliente']}: {f['documento']} ({f['motivo']}) en «{f['caso']}»")
    linea(f"CSV: {ruta_csv}")


def escribir_csv(filas: list[dict], ruta: Path) -> None:
    ruta.parent.mkdir(parents=True, exist_ok=True)
    with open(ruta, "w", encoding="utf-8", newline="") as archivo:
        escritor = csv.DictWriter(archivo, fieldnames=["coleccion", "grupo", "caso", "puntaje", "posicion", "segundos"])
        escritor.writeheader()
        escritor.writerows(filas)


# ---------------------------------------------------------------- ejecución

def ejecutar(uri: str, *, base: str = BASE_PERMITIDA, tiempo_maximo: float = 300.0, intervalo: float = 2.0,
             ruta_csv: Path = CSV_POR_OMISION, casos: dict | None = None, fabrica=MongoClient,
             reloj=time.monotonic, dormir=time.sleep, ahora=None) -> dict:
    if not (tiempo_maximo > 0 and intervalo > 0):
        raise ErrorMedicion("El tiempo máximo y el intervalo deben ser positivos.")
    comprobar_base(base)
    casos = casos or cargar_casos()
    reloj_utc = ahora or (lambda: datetime.now(UTC))
    cliente, db = conectar(uri, base, fabrica)
    try:
        comprobar_indices(db)
        previos = borrar(db)
        if any(previos.values()):
            _LOG.warning("Se borraron restos subb- de una ejecución anterior: %s", previos)
        try:
            docs, vigentes = construir_documentos(casos, reloj_utc())
            inicios = {}
            for n in COLECCIONES:
                db[n].insert_many(docs[n], ordered=True)
                inicios[n] = reloj()
            _LOG.info("Insertados %s. Esperando la indexación (máximo %s s).",
                      {n: len(d) for n, d in docs.items()}, tiempo_maximo)
            medicion = Medicion(db, vigentes, reloj=reloj, dormir=dormir, ahora=reloj_utc)
            retrasos = medicion.esperar_indexacion(inicios, tiempo_maximo, intervalo)
            grupos = medicion.medir_puntajes(casos)
            medicion.sondear_aislamiento()
            exacta = medicion.probar_exacta()
            escribir_csv(medicion.filas, ruta_csv)
            return resumir(retrasos, grupos, exacta, medicion.aislamiento)
        finally:
            borrados = borrar(db)
            _LOG.info("Borrados los documentos subb-: %s", borrados)
    finally:
        cliente.close()


def main(argv: list[str] | None = None, *, entrada=None, salida=None, fabrica=MongoClient,
         reloj=time.monotonic, dormir=time.sleep) -> int:
    """La URI llega por la entrada estándar y nunca se imprime ni se registra."""
    entrada = entrada or sys.stdin
    salida = salida or sys.stdout
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("--base", default=BASE_PERMITIDA, help=f"Solo se admite {BASE_PERMITIDA}.")
    parser.add_argument("--tiempo-maximo", type=float, default=300.0,
                        help="Segundos máximos de espera por la indexación de cada colección.")
    parser.add_argument("--intervalo", type=float, default=2.0, help="Segundos entre sondeos.")
    parser.add_argument("--csv", type=Path, default=CSV_POR_OMISION, help="Ruta del CSV de resultados.")
    args = parser.parse_args(argv)
    logging.getLogger("pymongo").setLevel(logging.WARNING)
    try:
        comprobar_base(args.base)
        uri = leer_uri(entrada)
        resumen = ejecutar(uri, base=args.base, tiempo_maximo=args.tiempo_maximo, intervalo=args.intervalo,
                           ruta_csv=args.csv, fabrica=fabrica, reloj=reloj, dormir=dormir)
    except ErrorMedicion as fallo:
        print(f"Medición detenida: {fallo}", file=sys.stderr)
        return 1
    except (PyMongoError, OSError, ValueError, KeyError, TypeError, RuntimeError) as fallo:
        # Los mensajes nativos pueden incluir la URI, el host o documentos: solo se muestra el tipo.
        codigo = getattr(fallo, "code", None)
        detalle = f", código {codigo}" if isinstance(codigo, int) else ""
        print(f"Medición fallida ({type(fallo).__name__}{detalle}). "
              "Comprueba que no queden documentos subb- en wellmart_prueba.", file=sys.stderr)
        return 1
    imprimir(resumen, args.csv, salida)
    return 3 if resumen["aislamiento"] else 0


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
    sys.exit(main())
