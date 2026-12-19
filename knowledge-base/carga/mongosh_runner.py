#!/usr/bin/env python3
"""
Dónde se ejecuta mongosh durante la carga y la verificación.

- Por omisión, dentro del contenedor `mongod` del proyecto, con su usuario
  administrador. No lee `.env`: usa las variables que el contenedor ya tiene.
- Si la variable de entorno CARGA_MONGODB_URI está definida, contra ese servidor,
  desde un contenedor desechable con la misma imagen.
  La cadena de conexión pasa por variable de entorno: no se escribe en ningún
  archivo ni aparece en la línea de comandos.

Solo usa la biblioteca estándar de Python 3.13.
"""

from __future__ import annotations

import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path
from urllib.parse import parse_qsl, unquote, urlsplit

from extractor_pdf import PROJECT_ROOT
from preparar_documentos import proveedor_de_vectores

VARIABLE_URI = "CARGA_MONGODB_URI"
IMAGEN_MONGOSH = "mongodb/mongodb-community-server:" + os.environ.get("MONGODB_VERSION", "9.0.8") + "-ubi9"


def destino() -> str:
    """Texto corto para los mensajes: a dónde se conecta mongosh."""
    return "el clúster de CARGA_MONGODB_URI" if os.environ.get(VARIABLE_URI) else "el contenedor mongod del proyecto"


def _validar_opciones_atlas(query: str) -> None:
    """Valida cada aparición, incluso si otra opción posterior contradice su valor."""
    exigir_true = {
        "tls", "tlsvalidate", "tlsverify", "tlsverifycertificate", "tlsverifyidentity",
        "tlscheckhostname", "rejectunauthorized",
    }
    exigir_false = {
        "directconnection", "tlsinsecure", "tlsallowinvalidcertificates", "tlsallowinvalidhostnames",
        "tlsinvalidhostnameallowed", "tlsdisablecertificaterevocationcheck", "tlsdisableocspendpointcheck",
    }
    for clave, valor in parse_qsl(query.replace(";", "&"), keep_blank_values=True):
        nombre = clave.strip().lower().replace("_", "").replace("-", "")
        if nombre.startswith("ssl"):
            nombre = "tls" + nombre[3:]
        if (
            (nombre in exigir_true and valor.lower() != "true")
            or (nombre in exigir_false and valor.lower() != "false")
            or (nombre == "tlscertreqs" and valor.upper() != "CERT_REQUIRED")
        ):
            raise ValueError("Atlas requiere TLS verificado y conexión por SRV sin conexión directa.")


def validar_destino() -> str:
    """Impide que un error de configuración cambie de modo, servidor o base."""
    base = os.environ.get("WELLMART_DB", "wellmart")
    if base not in ("wellmart", "wellmart_prueba"):
        raise ValueError("WELLMART_DB debe ser wellmart o wellmart_prueba.")
    atlas = proveedor_de_vectores() == "atlas_autoembed"
    modo = "atlas_autoembed" if atlas else "local"
    if os.environ.get("WELLMART_VECTOR_MODE", modo) != modo:
        raise ValueError("WELLMART_VECTOR_MODE no corresponde a CARGA_EMBEDDINGS.")
    uri = os.environ.get(VARIABLE_URI, "")
    if not uri and not atlas:
        return base
    try:
        destino_uri = urlsplit(uri)
    except ValueError:
        raise ValueError("CARGA_MONGODB_URI inválida.") from None
    hosts = destino_uri.netloc.rsplit("@", 1)[-1].lower()
    if atlas:
        if os.environ.get("WELLMART_AUTOEMBED_MODEL", "voyage-4") != "voyage-4":
            raise ValueError("El piloto requiere WELLMART_AUTOEMBED_MODEL=voyage-4.")
        if (
            destino_uri.scheme != "mongodb+srv"
            or not re.fullmatch(r"(?:[a-z0-9-]+\.)+mongodb\.net", hosts)
            or destino_uri.fragment
            or any(c.isspace() for c in uri)
        ):
            raise ValueError("atlas_autoembed requiere CARGA_MONGODB_URI de Atlas (mongodb+srv).")
        _validar_opciones_atlas(destino_uri.query)
        if destino_uri.path not in ("", "/", "/" + base):
            raise ValueError("La base de CARGA_MONGODB_URI no coincide con WELLMART_DB.")
        if base == "wellmart" and unquote(destino_uri.username or "") == "wellmart_pruebas":
            raise ValueError("wellmart_pruebas solo puede usar wellmart_prueba.")
    elif ".mongodb.net" in hosts:
        raise ValueError("El destino de Atlas requiere CARGA_EMBEDDINGS=atlas_autoembed.")
    return base


def _argumentos_mongosh(script: str, base: str, modo: str, remoto: bool) -> list[str]:
    """Comprueba la propagación antes de conectar y lee las credenciales dentro de mongosh."""
    if remoto:
        conexion = "if (!process.env.CARGA_MONGODB_URI) quit(13); db = connect(process.env.CARGA_MONGODB_URI);"
    else:
        conexion = (
            'db = connect("mongodb://127.0.0.1:27017/admin", '
            'process.env.MONGO_ROOT_USERNAME, process.env.MONGO_ROOT_PASSWORD);'
        )
    inicio = (
        f'if (process.env.WELLMART_DB !== "{base}" || process.env.WELLMART_VECTOR_MODE !== "{modo}") quit(11);'
        f'try {{ {conexion} }} catch (_) {{ quit(13); }}'
    )
    if modo == "atlas_autoembed" and base == "wellmart" and script == "01-colecciones-e-indices.js":
        # Antes de modificar validadores o índices. La transacción vuelve a comprobarlo.
        inicio += (
            'if (db.getSiblingDB("wellmart").faq.findOne({}, {_id: 1}) || '
            'db.getSiblingDB("wellmart").policy.findOne({}, {_id: 1})) quit(12);'
        )
    return ["--nodb", "--norc", "--quiet", "--eval", inicio + f'load("./{script}"); void 0;']


def _run(cmd: list[str], descripcion: str) -> str:
    res = subprocess.run(
        cmd,
        cwd=str(PROJECT_ROOT),
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if res.returncode != 0:
        # Un fallo de conexión puede incluir credenciales en stdout o stderr.
        motivo = {
            2: "Comprueba si ya se insertaron los datos y si los índices están sincronizados.",
            11: "El contenedor no recibió la base y el modo previstos.",
            12: "Hay datos en wellmart.faq o wellmart.policy. Carga inicial cancelada.",
            13: "No se pudo establecer la conexión de mongosh. Comprueba la URI y la autenticación.",
        }.get(res.returncode, "Comprueba el destino, los permisos y el estado de MongoDB.")
        raise RuntimeError(f"Fallo en '{descripcion}' (código {res.returncode}). {motivo}")
    salida = res.stdout.strip()
    uri = os.environ.get(VARIABLE_URI)
    if uri:
        salida = salida.replace(uri, "[URI omitida]")
        datos = urlsplit(uri)
        for valor in (datos.username, datos.password):
            if valor:
                salida = salida.replace(valor, "[omitido]").replace(unquote(valor), "[omitido]")
    return salida


def ejecutar_mongosh(
    archivos: list[Path],
    script: str,
    carpeta: str,
    descripcion: str,
    recuperar: dict[str, Path] | None = None,
) -> str:
    """
    Copia `archivos` a `carpeta` (ruta dentro del contenedor), ejecuta ahí `script`
    con mongosh y devuelve su salida. `recuperar` indica qué archivos escritos por el
    script hay que traer de vuelta: nombre en la carpeta -> ruta local de destino.
    """
    base = validar_destino()
    modo = "atlas_autoembed" if proveedor_de_vectores() == "atlas_autoembed" else "local"
    entorno = ["-e", f"WELLMART_DB={base}", "-e", f"WELLMART_VECTOR_MODE={modo}"]
    remoto = bool(os.environ.get(VARIABLE_URI))
    args = _argumentos_mongosh(script, base, modo, remoto)
    if remoto:
        return _en_contenedor_desechable(archivos, carpeta, descripcion, recuperar or {}, entorno, args)
    return _en_mongod_del_proyecto(archivos, carpeta, descripcion, recuperar or {}, entorno, args)


def _en_mongod_del_proyecto(archivos, carpeta, descripcion, recuperar, entorno, args) -> str:
    try:
        _run(
            ["docker", "compose", "exec", "-T", "mongod", "sh", "-c", f"rm -rf {carpeta} && mkdir -p {carpeta}"],
            "preparar la carpeta temporal en mongod",
        )
        for archivo in archivos:
            _run(
                ["docker", "compose", "cp", str(archivo), f"mongod:{carpeta}/{archivo.name}"],
                f"copiar {archivo.name} a mongod",
            )
        salida = _run(
            [
                "docker", "compose", "exec", "-T", *entorno, "-w", carpeta, "mongod", "mongosh", *args,
            ],
            descripcion,
        )
        for nombre, local in recuperar.items():
            _run(["docker", "compose", "cp", f"mongod:{carpeta}/{nombre}", str(local)], f"recuperar {nombre}")
        return salida
    finally:
        subprocess.run(
            ["docker", "compose", "exec", "-T", "mongod", "sh", "-c", f"rm -rf {carpeta}"],
            cwd=str(PROJECT_ROOT),
            capture_output=True,
        )


def _en_contenedor_desechable(archivos, carpeta, descripcion, recuperar, entorno, args) -> str:
    temporal = Path(tempfile.mkdtemp(prefix="wellmart_mongosh_"))
    try:
        for archivo in archivos:
            shutil.copy2(archivo, temporal / archivo.name)
        salida = _run(
            [
                "docker", "run", "--rm",
                "-e", VARIABLE_URI, *entorno,
                "-v", f"{temporal}:{carpeta}", "-w", carpeta,
                "--entrypoint", "mongosh", IMAGEN_MONGOSH, *args,
            ],
            descripcion,
        )
        for nombre, local in recuperar.items():
            shutil.copy2(temporal / nombre, local)
        return salida
    finally:
        for resto in temporal.iterdir():
            resto.unlink(missing_ok=True)
        try:
            temporal.rmdir()
        except OSError:
            pass
