#!/usr/bin/env python3
"""
Lee las fuentes ES y EN de FAQs y políticas, calcula los vectores y
escribe los archivos intermedios en knowledge-base/.carga/.

CARGA_EMBEDDINGS selecciona cómo se generarán los vectores:

  local (por omisión)  voyage-4-nano en el contenedor embeddings (127.0.0.1:8082).
                       El prefijo de documento o de pregunta se antepone aquí, el
                       servidor entrega 2048 dimensiones y aquí se recortan a 1024.
  voyage               voyage-4-large por la API de Voyage AI. La API antepone el
                       prefijo según input_type y entrega 1024 dimensiones con
                       output_dimension. Aquí NO se antepone ningún prefijo.

  atlas_autoembed      Atlas indexa content con voyage-4. No se calculan vectores aquí.

Utiliza únicamente la biblioteca estándar de Python 3.13.
"""

from __future__ import annotations

import json
import math
import time
import unicodedata
import urllib.error
import urllib.request
import os
from pathlib import Path

from extractor_pdf import KB_DIR, extraer_fuentes

# El puerto es el de EMBEDDINGS_PORT en .env. Si no es 8082, se indica aquí la URL
# completa. Solo se admite el servicio local: 127.0.0.1.
EMBEDDINGS_URL = os.environ.get("CARGA_EMBEDDINGS_URL", "http://127.0.0.1:8082/v1/embeddings")
VOYAGE_URL = "https://api.voyageai.com/v1/embeddings"
VOYAGE_MODEL = "voyage-4-large"
MAX_BATCH_SIZE = 16
EXPECTED_RAW_DIMS = 2048
TARGET_DIMS = 1024

DOC_PREFIX = "Represent the document for retrieval: "
QUERY_PREFIX = "Represent the query for retrieving supporting documents: "

INTERMEDIATE_DIR = KB_DIR / ".carga"


def normalize_and_truncate_vector(raw_vec: list[float]) -> list[float]:
    """Recorta las primeras 1024 dimensiones de las 2048 devueltas y normaliza a norma L2 = 1."""
    if len(raw_vec) != EXPECTED_RAW_DIMS:
        raise RuntimeError(
            f"El servicio de embeddings devolvió {len(raw_vec)} dimensiones (se esperaban {EXPECTED_RAW_DIMS})."
        )
    vec_1024 = [float(x) for x in raw_vec[:TARGET_DIMS]]
    norm = math.sqrt(sum(x * x for x in vec_1024))
    if norm <= 0.0:
        raise RuntimeError("El vector truncado a 1024 dimensiones tiene norma 0.")
    return [float(x / norm) for x in vec_1024]


def proveedor_de_vectores() -> str:
    """Modo de generación de vectores para carga y consultas."""
    valor = os.environ.get("CARGA_EMBEDDINGS", "local").strip().lower()
    if valor not in ("local", "voyage", "atlas_autoembed"):
        raise ValueError("CARGA_EMBEDDINGS debe ser local, voyage o atlas_autoembed.")
    return valor


def _renormalizar(vec: list[float]) -> list[float]:
    if len(vec) != TARGET_DIMS:
        raise RuntimeError(f"Se esperaban {TARGET_DIMS} dimensiones y llegaron {len(vec)}.")
    norm = math.sqrt(sum(float(x) * float(x) for x in vec))
    if norm <= 0.0:
        raise RuntimeError("El vector tiene norma 0.")
    return [float(x) / norm for x in vec]


def embed_texts_voyage(texts: list[str], input_type: str, batch_size: int = MAX_BATCH_SIZE) -> tuple[list[list[float]], float]:
    """
    Vectoriza con voyage-4-large por la API de Voyage AI. input_type es "document" o
    "query": la API antepone el prefijo que corresponde, así que aquí no se agrega.
    """
    llave = os.environ.get("VOYAGE_API_KEY", "").strip()
    if not llave:
        raise RuntimeError("CARGA_EMBEDDINGS=voyage necesita la variable de entorno VOYAGE_API_KEY.")
    if input_type not in ("document", "query"):
        raise ValueError(f"input_type debe ser 'document' o 'query', recibido '{input_type}'.")
    prepared = [unicodedata.normalize("NFC", t) for t in texts]
    all_vectors: list[list[float]] = []
    t0 = time.perf_counter()
    for start in range(0, len(prepared), batch_size):
        batch = prepared[start : start + batch_size]
        payload = json.dumps(
            {"input": batch, "model": VOYAGE_MODEL, "input_type": input_type, "output_dimension": TARGET_DIMS},
            ensure_ascii=False,
        ).encode("utf-8")
        req = urllib.request.Request(
            VOYAGE_URL,
            data=payload,
            headers={"Content-Type": "application/json", "Authorization": "Bearer " + llave},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=120) as resp:
                parsed = json.loads(resp.read().decode("utf-8"))
        except urllib.error.URLError as exc:
            raise RuntimeError(f"No se pudo obtener vectores de la API de Voyage AI: {exc}") from exc
        data_items = parsed.get("data")
        if not isinstance(data_items, list) or len(data_items) != len(batch):
            raise RuntimeError(f"Respuesta inesperada de Voyage AI: se esperaban {len(batch)} vectores en 'data'.")
        ordered: list[list[float] | None] = [None] * len(batch)
        for item in data_items:
            ordered[item["index"]] = _renormalizar(item["embedding"])
        for idx, vec in enumerate(ordered):
            if vec is None:
                raise RuntimeError(f"Falta el índice {idx} en la respuesta de Voyage AI.")
            all_vectors.append(vec)
    return all_vectors, time.perf_counter() - t0


def embed_documents(texts: list[str]) -> tuple[list[list[float]], float]:
    """Vectoriza documentos con el modelo elegido en CARGA_EMBEDDINGS."""
    modo = proveedor_de_vectores()
    if modo == "atlas_autoembed":
        raise ValueError("Atlas gestiona los vectores a partir del texto.")
    if modo == "voyage":
        return embed_texts_voyage(texts, "document")
    return embed_texts(texts, prefix=DOC_PREFIX)


def embed_texts(
    texts: list[str],
    prefix: str,
    endpoint: str = EMBEDDINGS_URL,
    batch_size: int = MAX_BATCH_SIZE,
) -> tuple[list[list[float]], float]:
    """
    Vectoriza una lista de textos contra el servicio local voyage-4-nano:
    1) Normaliza cada texto a Unicode NFC.
    2) Antepone el prefijo indicado (documento o pregunta) sin modificar el texto original.
    3) Envía lotes de máximo 16 textos a http://127.0.0.1:8082/v1/embeddings.
    4) Quédate con las primeras 1024 dimensiones y renormaliza a norma 1.
    Devuelve (lista_de_vectores_1024, segundos_transcurridos).
    """
    if not (1 <= batch_size <= MAX_BATCH_SIZE):
        raise ValueError(f"batch_size debe estar entre 1 y {MAX_BATCH_SIZE}, recibido {batch_size}.")
    if not endpoint.startswith("http://127.0.0.1:"):
        raise ValueError(f"Solo se permite el servicio local en 127.0.0.1, recibido '{endpoint}'.")

    prepared = [prefix + unicodedata.normalize("NFC", t) for t in texts]
    all_vectors: list[list[float]] = []

    t0 = time.perf_counter()
    for start in range(0, len(prepared), batch_size):
        batch = prepared[start : start + batch_size]
        payload = json.dumps({"input": batch}, ensure_ascii=False).encode("utf-8")
        req = urllib.request.Request(
            endpoint,
            data=payload,
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=120) as resp:
                raw_body = resp.read().decode("utf-8")
        except urllib.error.URLError as exc:
            raise RuntimeError(
                f"No se pudo conectar con el servicio local de embeddings en {endpoint}: {exc}"
            ) from exc

        parsed = json.loads(raw_body)
        data_items = parsed.get("data")
        if not isinstance(data_items, list) or len(data_items) != len(batch):
            raise RuntimeError(
                f"Respuesta inesperada de {endpoint}: se esperaban {len(batch)} vectores en 'data'."
            )

        ordered_batch: list[list[float] | None] = [None] * len(batch)
        for item in data_items:
            idx = item["index"]
            ordered_batch[idx] = normalize_and_truncate_vector(item["embedding"])

        for idx, vec in enumerate(ordered_batch):
            if vec is None:
                raise RuntimeError(f"Falta el índice {idx} en la respuesta de embeddings.")
            all_vectors.append(vec)

    elapsed = time.perf_counter() - t0
    return all_vectors, elapsed


def embed_queries(queries: list[str], endpoint: str = EMBEDDINGS_URL) -> tuple[list[list[float]], float]:
    """Vectoriza preguntas de búsqueda con el mismo modelo que los documentos."""
    modo = proveedor_de_vectores()
    if modo == "atlas_autoembed":
        raise ValueError("Atlas gestiona los vectores a partir del texto.")
    if modo == "voyage":
        return embed_texts_voyage(queries, "query")
    return embed_texts(queries, prefix=QUERY_PREFIX, endpoint=endpoint, batch_size=MAX_BATCH_SIZE)


def corpus_bilingue() -> tuple[list[dict], list[dict], dict]:
    """Rechaza corpus parciales o desalineados antes de vectorizar o reemplazar datos."""
    faqs, secciones, conteos = [], [], {}
    ids_es = None
    for idioma in ("es", "en"):
        docs_f, docs_p, archivos, politicas = extraer_fuentes(idioma)
        if (len(archivos), len(politicas), len(docs_f), len(docs_p)) != (5, 55, 87, 227):
            raise RuntimeError(f"Corpus {idioma} incompleto: se requieren 5 archivos de FAQs y 55 políticas, "
                               "con 87 preguntas y 227 secciones.")
        ids = {d["_id"].removesuffix("@en") for d in docs_f + docs_p}
        if len(ids) != 314 or (ids_es is not None and ids != ids_es):
            raise RuntimeError("Las FAQs y secciones de ambos idiomas deben coincidir 1:1.")
        ids_es = ids
        faqs.extend(docs_f)
        secciones.extend(docs_p)
        conteos[idioma] = {"faq": len(docs_f), "policy": len(docs_p), "politicas": len(politicas)}
    return faqs, secciones, conteos


def preparar_documentos() -> dict[str, object]:
    """
    Lee ambos corpus de FAQs y políticas, calcula los vectores de
    content y guarda los archivos intermedios en knowledge-base/.carga/.
    """
    t_extract_start = time.perf_counter()
    faq_docs, policy_docs, conteos = corpus_bilingue()
    extract_seconds = time.perf_counter() - t_extract_start

    documentos = faq_docs + policy_docs
    total_vectorizados = 0
    vector_seconds = 0.0
    if proveedor_de_vectores() != "atlas_autoembed":
        vectores, vector_seconds = embed_documents([str(d["content"]) for d in documentos])
        total_vectorizados = len(vectores)
        for doc, vec in zip(faq_docs, vectores[:len(faq_docs)], strict=True):
            doc["faq_embedding"] = vec
        for doc, vec in zip(policy_docs, vectores[len(faq_docs):], strict=True):
            doc["policy_embedding"] = vec

    INTERMEDIATE_DIR.mkdir(parents=True, exist_ok=True)
    faqs_out = INTERMEDIATE_DIR / "faqs.json"
    policies_out = INTERMEDIATE_DIR / "policies.json"
    metrics_out = INTERMEDIATE_DIR / "metricas_carga.json"

    faqs_out.write_text(json.dumps(faq_docs, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
    policies_out.write_text(json.dumps(policy_docs, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")

    num_batches = math.ceil(total_vectorizados / MAX_BATCH_SIZE)
    metrics = {
        "faq_count": len(faq_docs),
        "policy_section_count": len(policy_docs),
        "por_idioma": conteos,
        "total_documents_embedded": total_vectorizados,
        "embedding_batches": num_batches,
        "max_batch_size": MAX_BATCH_SIZE,
        "extract_seconds": round(extract_seconds, 3),
        "vector_seconds": round(vector_seconds, 3),
    }
    metrics_out.write_text(json.dumps(metrics, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")
    return metrics


def main() -> int:
    metrics = preparar_documentos()
    print(
        f"Documentos preparados en {INTERMEDIATE_DIR}: "
        f"{metrics['faq_count']} FAQs y {metrics['policy_section_count']} secciones de política."
    )
    print(
        f"Tiempo de lectura: {metrics['extract_seconds']:.2f} s | "
        f"Tiempo de cálculo de vectores ({metrics['total_documents_embedded']} docs en "
        f"{metrics['embedding_batches']} peticiones): {metrics['vector_seconds']:.2f} s"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
