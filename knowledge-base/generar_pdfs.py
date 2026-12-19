#!/usr/bin/env python3
"""
Generador determinista de archivos PDF para el corpus sintético de Wellmart ROC.

Lee los archivos fuente editables en:
  - knowledge-base/fuentes/policies/*.txt -> src/main/resources/policies/*.pdf
  - knowledge-base/fuentes/faqs/*.txt     -> src/main/resources/faqs/*.pdf

Utiliza Apache PDFBox 3.0.4 (mediante Java 25 y knowledge-base/tools/PdfBoxHelper.java)
para incrustar una fuente TrueType Unicode sin ligaduras tipográficas, sin división
silábica, en una sola columna y sin rutas locales ni nombres de usuario en los metadatos.
"""

from __future__ import annotations

import argparse
import os
import subprocess
import sys
import tempfile
import urllib.request
from pathlib import Path

PDFBOX_VERSION = "3.0.4"
PDFBOX_URL = (
    f"https://repo1.maven.org/maven2/org/apache/pdfbox/pdfbox-app/"
    f"{PDFBOX_VERSION}/pdfbox-app-{PDFBOX_VERSION}.jar"
)

KB_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = KB_DIR.parent
TOOLS_DIR = KB_DIR / ".tools"
PDFBOX_JAR = TOOLS_DIR / "pdfbox-app.jar"
CLASSES_DIR = TOOLS_DIR / "classes"
JAVA_HELPER = KB_DIR / "tools" / "PdfBoxHelper.java"

FUENTES_POLICIES_DIR = KB_DIR / "fuentes" / "policies"
FUENTES_FAQS_DIR = KB_DIR / "fuentes" / "faqs"
OUT_POLICIES_DIR = PROJECT_ROOT / "src" / "main" / "resources" / "policies"
OUT_FAQS_DIR = PROJECT_ROOT / "src" / "main" / "resources" / "faqs"


def ensure_pdfbox_and_helper() -> None:
    TOOLS_DIR.mkdir(parents=True, exist_ok=True)
    if not PDFBOX_JAR.is_file():
        print(f"Descargando Apache PDFBox {PDFBOX_VERSION} en {PDFBOX_JAR}...")
        urllib.request.urlretrieve(PDFBOX_URL, PDFBOX_JAR)

    CLASSES_DIR.mkdir(parents=True, exist_ok=True)
    class_file = CLASSES_DIR / "PdfBoxHelper.class"
    if (
        not class_file.is_file()
        or JAVA_HELPER.stat().st_mtime > class_file.stat().st_mtime
    ):
        cmd = [
            "javac",
            "-encoding",
            "UTF-8",
            "-cp",
            str(PDFBOX_JAR),
            "-d",
            str(CLASSES_DIR),
            str(JAVA_HELPER),
        ]
        res = subprocess.run(cmd, capture_output=True, text=True)
        if res.returncode != 0:
            sys.stderr.write("Error al compilar PdfBoxHelper.java:\n" + res.stderr)
            sys.exit(1)


def collect_jobs(clean: bool) -> list[tuple[Path, Path, str]]:
    jobs: list[tuple[Path, Path, str]] = []
    OUT_POLICIES_DIR.mkdir(parents=True, exist_ok=True)
    OUT_FAQS_DIR.mkdir(parents=True, exist_ok=True)

    policy_sources = sorted(FUENTES_POLICIES_DIR.glob("*.txt")) if FUENTES_POLICIES_DIR.is_dir() else []
    faq_sources = sorted(FUENTES_FAQS_DIR.glob("*.txt")) if FUENTES_FAQS_DIR.is_dir() else []

    if clean:
        expected_pol_pdfs = {f"{p.stem.lower()}.pdf" for p in policy_sources}
        for existing in OUT_POLICIES_DIR.glob("*.pdf"):
            if existing.name not in expected_pol_pdfs:
                existing.unlink()
        expected_faq_pdfs = {f"{p.stem.lower()}.pdf" for p in faq_sources}
        for existing in OUT_FAQS_DIR.glob("*.pdf"):
            if existing.name not in expected_faq_pdfs:
                existing.unlink()

    for src in policy_sources:
        stem = src.stem.lower()
        out_pdf = OUT_POLICIES_DIR / f"{stem}.pdf"
        jobs.append((src, out_pdf, stem.upper()))

    for src in faq_sources:
        stem = src.stem.lower()
        out_pdf = OUT_FAQS_DIR / f"{stem}.pdf"
        jobs.append((src, out_pdf, stem))

    return jobs


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Genera los PDF de políticas y FAQs de Wellmart ROC a partir de knowledge-base/fuentes/."
    )
    parser.add_argument(
        "--no-clean",
        action="store_true",
        help="No eliminar PDF huérfanos que ya no tengan archivo fuente en knowledge-base/fuentes/.",
    )
    args = parser.parse_args()

    ensure_pdfbox_and_helper()
    jobs = collect_jobs(clean=not args.no_clean)
    if not jobs:
        print("No se encontraron archivos fuente (.txt) en knowledge-base/fuentes/.")
        return 1

    cp = f"{PDFBOX_JAR}{os.pathsep}{CLASSES_DIR}"
    with tempfile.NamedTemporaryFile(
        mode="w", encoding="utf-8", suffix=".tsv", delete=False
    ) as mf:
        manifest_path = Path(mf.name)
        for src, out_pdf, title in jobs:
            mf.write(f"{src}\t{out_pdf}\t{title}\n")

    try:
        cmd = ["java", "-cp", cp, "PdfBoxHelper", "render-batch", str(manifest_path)]
        res = subprocess.run(cmd, capture_output=True, text=True)
        if res.returncode != 0:
            sys.stderr.write("Error durante la generación de PDF:\n" + res.stderr)
            return res.returncode
    finally:
        manifest_path.unlink(missing_ok=True)

    pol_count = sum(1 for _, out, _ in jobs if out.parent == OUT_POLICIES_DIR)
    faq_count = sum(1 for _, out, _ in jobs if out.parent == OUT_FAQS_DIR)
    print(f"PDF generados correctamente: {pol_count} políticas y {faq_count} documentos de FAQs.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
