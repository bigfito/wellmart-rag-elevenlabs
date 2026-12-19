#!/usr/bin/env python3
"""
Orquestador completo de la carga de la base de conocimiento de Wellmart ROC en MongoDB:
1) Ejecuta data-models/mongodb-model/01-colecciones-e-indices.js sobre la base wellmart.
2) Extrae los 5 PDF de FAQs y los 55 PDF de políticas con Apache PDFBox y calcula los vectores
   solo para los modos local y voyage.
3) Ejecuta cargar_mongodb.js: carga transaccional y espera de los cuatro índices de búsqueda.

Variables de entorno para el destino y el modelo:

  CARGA_MONGODB_URI   Sin definir: el contenedor mongod del proyecto, con las variables
                      que ya tiene (no abre .env). Definida: ese servidor,
                      con un usuario que pueda crear colecciones e índices.
  CARGA_EMBEDDINGS    "local" (por omisión): voyage-4-nano en http://127.0.0.1:8082.
                      "voyage": voyage-4-large por la API de Voyage AI; necesita
                      VOYAGE_API_KEY en el entorno.
                      "atlas_autoembed": voyage-4 sobre content en Atlas. Requiere URI.
  WELLMART_DB         wellmart (omisión) o wellmart_prueba. En Atlas, la primera
                      solo admite carga inicial de faq y policy vacías.

La aplicación debe vectorizar las preguntas con el mismo modelo que cargó la base.
"""

from __future__ import annotations

import sys

from extractor_pdf import CARGA_DIR, PROJECT_ROOT
from mongosh_runner import destino, ejecutar_mongosh, validar_destino
from preparar_documentos import INTERMEDIATE_DIR, preparar_documentos, proveedor_de_vectores

SCRIPT_INDICES = PROJECT_ROOT / "data-models" / "mongodb-model" / "01-colecciones-e-indices.js"
SCRIPT_CARGA_JS = CARGA_DIR / "cargar_mongodb.js"
CONTAINER_DIR = "/tmp/wellmart_carga"


def ejecutar_carga_completa(verbose: bool = True) -> dict[str, object]:
    """Inicializa colecciones, prepara el corpus y ejecuta la carga transaccional."""
    base = validar_destino()
    if not SCRIPT_INDICES.is_file():
        raise FileNotFoundError(f"No existe el script de índices: {SCRIPT_INDICES}")

    # 1. Colecciones, validadores e índices
    out_indices = ejecutar_mongosh(
        [SCRIPT_INDICES], "01-colecciones-e-indices.js", CONTAINER_DIR, "ejecutar 01-colecciones-e-indices.js"
    )
    if verbose:
        print(f"Destino: {destino()}. Vectores: {proveedor_de_vectores()}.")
        print("=== Inicialización de colecciones e índices ===")
        print(out_indices)

    # 2. Extraer los PDF con Apache PDFBox y calcular los vectores
    metrics = preparar_documentos()
    if verbose:
        print("\n=== Extracción PDFBox y vectorización ===")
        print(
            f"FAQs extraídas: {metrics['faq_count']} ({metrics['faq_pdf_count']} PDF) | "
            f"Secciones de política extraídas: {metrics['policy_section_count']} ({metrics['policy_pdf_count']} PDF)"
        )
        print(
            f"Tiempo extracción PDFBox: {metrics['extract_seconds']:.2f} s | "
            f"Tiempo cálculo de vectores ({metrics['total_documents_embedded']} documentos en "
            f"{metrics['embedding_batches']} peticiones de <= {metrics['max_batch_size']}): "
            f"{metrics['vector_seconds']:.2f} s"
        )

    # Una carga inicial incompleta en Atlas impediría volver a intentarla sin intervención.
    if proveedor_de_vectores() == "atlas_autoembed" and (
        metrics["faq_pdf_count"] != 5 or metrics["policy_pdf_count"] != 55
        or metrics["faq_count"] != 87 or metrics["policy_section_count"] != 227
    ):
        raise RuntimeError("Carga cancelada. Se requieren 60 PDF con 87 FAQs y 227 secciones de política.")

    # 3. Escribir en MongoDB y esperar a que los índices de búsqueda queden al día
    out_carga = ejecutar_mongosh(
        [SCRIPT_CARGA_JS, INTERMEDIATE_DIR / "faqs.json", INTERMEDIATE_DIR / "policies.json"],
        "cargar_mongodb.js",
        CONTAINER_DIR,
        "ejecutar cargar_mongodb.js",
    )
    if verbose:
        print(f"\n=== Escritura en MongoDB (base {base}) ===")
        print(out_carga)

    return {"metrics": metrics, "mongo_output": out_carga, "indices_output": out_indices}


def main() -> int:
    try:
        ejecutar_carga_completa(verbose=True)
        return 0
    except Exception as exc:
        print(f"ERROR EN LA CARGA: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
