#!/usr/bin/env python3
"""
Extracción y parseo de los PDF de FAQs y de políticas de Wellmart ROC usando Apache PDFBox.

IMPORTANTE:
- Los parsers de campos se comparten con los TXT bilingües de fuentes/ y fuentes-en/.
- La extracción histórica de PDF sigue disponible para contrastar los originales ES.
- Une todas las páginas de cada PDF antes de separar bloques o secciones.
- Une valores multilínea con un solo espacio y elimina espacios sobrantes.
"""

from __future__ import annotations

import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

CARGA_DIR = Path(__file__).resolve().parent
KB_DIR = CARGA_DIR.parent
PROJECT_ROOT = KB_DIR.parent

if str(KB_DIR) not in sys.path:
    sys.path.insert(0, str(KB_DIR))

from generar_pdfs import (  # noqa: E402
    CLASSES_DIR,
    OUT_FAQS_DIR,
    OUT_POLICIES_DIR,
    PDFBOX_JAR,
    ensure_pdfbox_and_helper,
)

FAQ_PRE_ANSWER_TAGS = [
    "ID",
    "Categoría",
    "Subcategoría",
    "Intención",
    "Ámbito",
    "Producto",
    "Pregunta",
    "Preguntas alternativas",
    "Respuesta",
]

FAQ_CATEGORY_PROPIOS_TAGS = [
    "Detalles",
    "Pasos",
    "Elegibilidad",
    "Exclusiones",
    "Vigencia",
    "Requisitos",
    "Funcionamiento",
    "Procedimiento",
    "Restricciones",
    "Excepciones",
]

FAQ_POST_PROPIOS_TAGS = [
    "Condiciones",
    "Palabras clave",
    "Fuente",
    "Sensible al tiempo",
    "Última verificación",
    "Estado",
]

ALL_FAQ_BLOCK_TAGS = FAQ_PRE_ANSWER_TAGS + FAQ_CATEGORY_PROPIOS_TAGS + FAQ_POST_PROPIOS_TAGS

POLICY_HEADER_TAGS = [
    "ID de política",
    "Nombre",
    "Tipo",
    "Categoría",
    "Subcategoría",
    "Mercado",
    "Idioma",
    "Canal",
    "Tipo de cliente",
    "Origen de la compra",
    "Categoría de producto",
    "Vigente desde",
    "Vigente hasta",
    "Última verificación",
    "Versión",
    "Sustituye a",
    "Fuente",
    "Tipo de fuente",
    "Nivel de autoridad",
    "Sensible al tiempo",
    "Requiere escalamiento",
    "Políticas relacionadas",
    "Estado",
]

FAQ_MANDATORY_TAGS = [
    "ID",
    "Categoría",
    "Subcategoría",
    "Intención",
    "Ámbito",
    "Pregunta",
    "Respuesta",
    "Palabras clave",
    "Fuente",
    "Sensible al tiempo",
    "Última verificación",
    "Estado",
]

POLICY_MANDATORY_TAGS = [
    "ID de política",
    "Nombre",
    "Tipo",
    "Categoría",
    "Mercado",
    "Idioma",
    "Última verificación",
    "Versión",
    "Fuente",
    "Tipo de fuente",
    "Nivel de autoridad",
    "Sensible al tiempo",
    "Requiere escalamiento",
    "Estado",
]

SECTION_HEADING_RE = re.compile(r"^Sección\s+(\d+)\.\s+(.+)$")
POLICY_SOURCE_REF_RE = re.compile(r"^(POL-[A-Z]{3,4}-\d{3}),\s*sección\s+(\d+)$")
PRODUCT_SOURCE_REF_RE = re.compile(r"^Ficha de producto\s+(WM-[A-Z0-9-]+)$")
FAQ_ID_RE = re.compile(r"^FAQ-(PROD|COMP|DEVO|DESC|FIDE)-\d{3}$")
POLICY_ID_RE = re.compile(r"^POL-[A-Z]{3,4}-\d{3}$")
ISO_DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")


def clean_ws(value: str) -> str:
    """Colapsa saltos de línea y espacios múltiples en un solo espacio y recorta extremos."""
    return re.sub(r"\s+", " ", value).strip()


def parse_yes_no_bool(raw: str, label: str, field_name: str) -> bool:
    val = clean_ws(raw)
    if val == "sí":
        return True
    if val == "no":
        return False
    raise ValueError(f"[{label}] Valor booleano inválido en '{field_name}': '{raw}' (esperado 'sí' o 'no').")


def derive_source_refs(source_raw: str, label: str) -> list[str]:
    """
    Convierte el campo Fuente en arreglo source_refs:
    - 'POL-DEVO-002, sección 3' -> 'POL-DEVO-002#3'
    - 'Ficha de producto WM-CC-2401' -> 'WM-CC-2401'
    Separadas por punto y coma.
    """
    refs: list[str] = []
    parts = [clean_ws(p) for p in source_raw.split(";") if clean_ws(p)]
    if not parts:
        raise ValueError(f"[{label}] Campo 'Fuente' vacío.")

    for part in parts:
        m_pol = POLICY_SOURCE_REF_RE.match(part)
        if m_pol:
            ref = f"{m_pol.group(1)}#{int(m_pol.group(2))}"
            refs.append(ref)
            continue
        m_prod = PRODUCT_SOURCE_REF_RE.match(part)
        if m_prod:
            refs.append(m_prod.group(1))
            continue
        raise ValueError(f"[{label}] Formato de referencia desconocido en Fuente: '{part}'")
    return refs


def extract_pdf_texts(pdf_paths: list[Path]) -> dict[Path, str]:
    """
    Extrae el texto completo (todas las páginas unidas en orden) de cada PDF
    mediante Apache PDFBox 3.0.4 (PdfBoxHelper extract-batch).
    """
    ensure_pdfbox_and_helper()
    if not pdf_paths:
        return {}

    cp = f"{PDFBOX_JAR}{os.pathsep}{CLASSES_DIR}"
    temp_dir = Path(tempfile.mkdtemp(prefix="wellmart_carga_pdfbox_"))
    manifest_path = temp_dir / "manifest.tsv"
    mapping: list[tuple[Path, Path, Path]] = []

    with manifest_path.open("w", encoding="utf-8") as mf:
        for idx, pdf in enumerate(pdf_paths):
            txt_out = temp_dir / f"{idx}.txt"
            meta_out = temp_dir / f"{idx}.meta"
            mapping.append((pdf, txt_out, meta_out))
            mf.write(f"{pdf}\t{txt_out}\t{meta_out}\n")

    try:
        cmd = ["java", "-cp", cp, "PdfBoxHelper", "extract-batch", str(manifest_path)]
        res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
        if res.returncode != 0:
            raise RuntimeError(f"Error al extraer PDF con Apache PDFBox:\n{res.stderr}")
        return {pdf: txt_out.read_text(encoding="utf-8") for pdf, txt_out, _ in mapping}
    finally:
        for _, txt_out, meta_out in mapping:
            txt_out.unlink(missing_ok=True)
            meta_out.unlink(missing_ok=True)
        manifest_path.unlink(missing_ok=True)
        try:
            temp_dir.rmdir()
        except OSError:
            pass


def _match_tag(line: str, candidate_tags: list[str]) -> str | None:
    # Ordenar por longitud descendente para evitar prefijos ambiguos (p.ej. 'Tipo de fuente' vs 'Tipo').
    for tag in sorted(candidate_tags, key=len, reverse=True):
        if line == f"{tag}:" or line.startswith(f"{tag}: "):
            return tag
    return None


ETIQUETAS_EN = {
    "Detalles": "Details", "Pasos": "Steps", "Elegibilidad": "Eligibility",
    "Exclusiones": "Exclusions", "Vigencia": "Validity", "Requisitos": "Requirements",
    "Funcionamiento": "How it works", "Procedimiento": "Procedure",
    "Restricciones": "Restrictions", "Excepciones": "Exceptions",
}


def id_fisico(identificador: str, idioma: str) -> str:
    if idioma not in ("es", "en"):
        raise ValueError(f"Idioma no admitido: {idioma}")
    return identificador + ("@en" if idioma == "en" else "")


def parse_faq_pdf(pdf_path: Path, full_text: str) -> tuple[list[dict], int]:
    """
    Parsea un PDF completo de FAQs (con páginas ya unidas) y devuelve:
    (lista de documentos faq sin faq_embedding, conteo de FAQs en este PDF).
    """
    label = pdf_path.name
    lines = [clean_ws(ln) for ln in full_text.splitlines() if clean_ws(ln)]
    if len(lines) < 3:
        raise ValueError(f"[{label}] Texto extraído insuficiente.")

    if not lines[0].startswith("Preguntas frecuentes:"):
        raise ValueError(f"[{label}] Encabezado inválido en línea 1: '{lines[0]}'")

    if not (lines[1] == "Idioma:" or lines[1].startswith("Idioma: ")):
        raise ValueError(f"[{label}] Falta línea 'Idioma:' en línea 2: '{lines[1]}'")
    locale = clean_ws(lines[1][len("Idioma:") :])
    if not locale:
        raise ValueError(f"[{label}] Valor de 'Idioma' vacío.")

    # Separar bloques: cada FAQ empieza en una línea "ID:" y termina donde empieza la siguiente.
    blocks: list[list[str]] = []
    current_block: list[str] = []
    for ln in lines[2:]:
        if ln == "ID:" or ln.startswith("ID: "):
            if current_block:
                blocks.append(current_block)
            current_block = [ln]
        else:
            if not current_block:
                raise ValueError(f"[{label}] Línea fuera de bloque FAQ antes del primer 'ID:': '{ln}'")
            current_block.append(ln)
    if current_block:
        blocks.append(current_block)

    docs: list[dict] = []
    for b_idx, block_lines in enumerate(blocks, start=1):
        entries: list[tuple[str, str]] = []
        for ln in block_lines:
            tag = _match_tag(ln, ALL_FAQ_BLOCK_TAGS)
            if tag is not None:
                val = clean_ws(ln[len(tag) + 1 :])
                entries.append((tag, val))
            else:
                if not entries:
                    raise ValueError(f"[{label} bloque #{b_idx}] Línea sin etiqueta inicial: '{ln}'")
                prev_tag, prev_val = entries[-1]
                entries[-1] = (prev_tag, clean_ws(f"{prev_val} {ln}"))

        field_map = dict(entries)
        faq_id = field_map.get("ID", "")
        if not faq_id:
            raise ValueError(f"[{label} bloque #{b_idx}] FAQ sin ID.")

        faq_label = f"{label}:{faq_id}"
        for req_tag in FAQ_MANDATORY_TAGS:
            if not field_map.get(req_tag, ""):
                raise ValueError(f"[{faq_label}] Campo obligatorio ausente o vacío: '{req_tag}'.")
        if not FAQ_ID_RE.match(faq_id):
            raise ValueError(f"[{faq_label}] Formato de ID inválido: '{faq_id}'.")
        if not ISO_DATE_RE.match(field_map["Última verificación"]):
            raise ValueError(
                f"[{faq_label}] Formato de fecha inválido en 'Última verificación': '{field_map['Última verificación']}'."
            )

        question = field_map["Pregunta"]
        base_answer = field_map["Respuesta"]

        # Campos propios de categoría presentes, respetando el orden exacto del PDF.
        propios_lines: list[str] = []
        for tag, val in entries:
            if tag in FAQ_CATEGORY_PROPIOS_TAGS and val:
                etiqueta = ETIQUETAS_EN[tag] if locale == "en" else tag
                propios_lines.append(f"{etiqueta}: {val}")

        full_answer = "\n".join([base_answer] + propios_lines)

        alt_raw = field_map.get("Preguntas alternativas", "")
        alt_questions = [clean_ws(q) for q in alt_raw.split(" | ") if clean_ws(q)] if alt_raw else []

        # content: pregunta, preguntas alternativas y respuesta (incluidos campos propios), una por línea.
        content_lines = [question] + alt_questions + [full_answer]
        content = "\n".join(content_lines)

        keywords_raw = field_map.get("Palabras clave", "")
        keywords = [clean_ws(k) for k in keywords_raw.split(",") if clean_ws(k)]
        if not keywords:
            raise ValueError(f"[{faq_label}] 'Palabras clave' vacío.")

        source = field_map["Fuente"]
        source_refs = derive_source_refs(source, faq_label)

        metadata: dict[str, object] = {
            "faq_id": faq_id,
            "category": field_map["Categoría"],
            "subcategory": field_map["Subcategoría"],
            "intent": field_map["Intención"],
            "scope": field_map["Ámbito"],
        }

        product_name = field_map.get("Producto", "")
        if product_name:
            metadata["product_name"] = product_name

        metadata["question"] = question
        if alt_questions:
            metadata["alt_questions"] = alt_questions

        metadata["answer"] = full_answer

        conditions = field_map.get("Condiciones", "")
        if conditions:
            metadata["conditions"] = conditions

        metadata["keywords"] = keywords
        metadata["source"] = source
        if source_refs:
            metadata["source_refs"] = source_refs

        metadata["locale"] = locale
        metadata["is_time_sensitive"] = parse_yes_no_bool(
            field_map["Sensible al tiempo"], faq_label, "Sensible al tiempo"
        )
        metadata["last_verified"] = field_map["Última verificación"]
        metadata["status"] = field_map["Estado"]

        docs.append(
            {
                "_id": id_fisico(faq_id, locale),
                "content": content,
                "metadata": metadata,
            }
        )

    if not docs:
        raise ValueError(f"[{label}] No se extrajo ninguna FAQ del PDF.")

    return docs, len(docs)


def parse_policy_pdf(pdf_path: Path, full_text: str) -> tuple[list[dict], str, int]:
    """
    Parsea un PDF completo de política (con páginas ya unidas) y devuelve:
    (lista de documentos policy por sección sin policy_embedding ni related_faq_ids,
     policy_id,
     número de secciones en este PDF).
    """
    label = pdf_path.name
    lines = [clean_ws(ln) for ln in full_text.splitlines() if clean_ws(ln)]
    if not lines:
        raise ValueError(f"[{label}] Texto extraído vacío.")

    first_sec_idx: int | None = None
    for idx, ln in enumerate(lines):
        if SECTION_HEADING_RE.match(ln):
            first_sec_idx = idx
            break
    if first_sec_idx is None:
        raise ValueError(f"[{label}] No se encontró ninguna línea 'Sección N. Título'.")

    header_lines = lines[:first_sec_idx]
    body_lines = lines[first_sec_idx:]

    header_entries: list[tuple[str, str]] = []
    for ln in header_lines:
        tag = _match_tag(ln, POLICY_HEADER_TAGS)
        if tag is not None:
            val = clean_ws(ln[len(tag) + 1 :])
            header_entries.append((tag, val))
        else:
            if not header_entries:
                raise ValueError(f"[{label}] Línea de encabezado sin etiqueta inicial: '{ln}'")
            prev_tag, prev_val = header_entries[-1]
            header_entries[-1] = (prev_tag, clean_ws(f"{prev_val} {ln}"))

    fields = dict(header_entries)
    for req_tag in POLICY_MANDATORY_TAGS:
        if not fields.get(req_tag, ""):
            raise ValueError(f"[{label}] Campo obligatorio ausente o vacío en encabezado: '{req_tag}'.")

    policy_id = fields["ID de política"]
    if not POLICY_ID_RE.match(policy_id):
        raise ValueError(f"[{label}] Formato de 'ID de política' inválido: '{policy_id}'.")
    for date_tag in ("Vigente desde", "Vigente hasta", "Última verificación"):
        dval = fields.get(date_tag, "")
        if dval and not ISO_DATE_RE.match(dval):
            raise ValueError(f"[{label}] Formato de fecha inválido en '{date_tag}': '{dval}'.")

    policy_name = fields["Nombre"]

    try:
        version = int(fields["Versión"])
        authority_level = int(fields["Nivel de autoridad"])
    except ValueError as exc:
        raise ValueError(f"[{label}] 'Versión' y 'Nivel de autoridad' deben ser enteros.") from exc
    is_time_sensitive = parse_yes_no_bool(fields["Sensible al tiempo"], label, "Sensible al tiempo")
    requires_escalation = parse_yes_no_bool(
        fields["Requiere escalamiento"], label, "Requiere escalamiento"
    )

    rel_pols_raw = fields.get("Políticas relacionadas", "")
    related_policy_ids = (
        [clean_ws(p) for p in rel_pols_raw.split(",") if clean_ws(p)] if rel_pols_raw else []
    )

    # Separar secciones: cada sección empieza en "Sección N. Título" y termina donde empieza la siguiente.
    raw_sections: list[tuple[int, str, list[str]]] = []
    curr_num: int | None = None
    curr_title = ""
    curr_lines: list[str] = []

    for ln in body_lines:
        m = SECTION_HEADING_RE.match(ln)
        if m:
            if curr_num is not None:
                raw_sections.append((curr_num, curr_title, curr_lines))
            curr_num = int(m.group(1))
            curr_title = clean_ws(m.group(2))
            curr_lines = []
        else:
            if curr_num is None:
                raise ValueError(f"[{label}] Texto antes de la primera sección: '{ln}'")
            curr_lines.append(ln)

    if curr_num is not None:
        raw_sections.append((curr_num, curr_title, curr_lines))

    docs: list[dict] = []
    for sec_num, sec_title, sec_lines in raw_sections:
        sec_text = clean_ws(" ".join(sec_lines))
        if not sec_text:
            raise ValueError(f"[{label}] Sección {sec_num} vacía.")

        sec_id = f"{policy_id}#{sec_num}"
        content = f"{policy_name}\n{sec_title}\n{sec_text}"

        metadata: dict[str, object] = {
            "policy_id": policy_id,
            "policy_name": policy_name,
            "policy_type": fields["Tipo"],
            "category": fields["Categoría"],
        }

        if fields.get("Subcategoría"):
            metadata["subcategory"] = fields["Subcategoría"]

        metadata["market"] = fields["Mercado"]
        metadata["locale"] = fields["Idioma"]

        if fields.get("Canal"):
            metadata["channel"] = fields["Canal"]
        if fields.get("Tipo de cliente"):
            metadata["customer_type"] = fields["Tipo de cliente"]
        if fields.get("Origen de la compra"):
            metadata["purchase_origin"] = fields["Origen de la compra"]
        if fields.get("Categoría de producto"):
            metadata["product_category"] = fields["Categoría de producto"]
        if fields.get("Vigente desde"):
            metadata["effective_date"] = fields["Vigente desde"]
        if fields.get("Vigente hasta"):
            metadata["expiration_date"] = fields["Vigente hasta"]

        metadata["last_verified"] = fields["Última verificación"]
        metadata["version"] = version

        if fields.get("Sustituye a"):
            metadata["supersedes"] = fields["Sustituye a"]

        metadata["source"] = fields["Fuente"]
        metadata["source_type"] = fields["Tipo de fuente"]
        metadata["authority_level"] = authority_level
        metadata["is_time_sensitive"] = is_time_sensitive
        metadata["requires_human_escalation"] = requires_escalation

        if related_policy_ids:
            metadata["related_policy_ids"] = list(related_policy_ids)

        metadata["status"] = fields["Estado"]
        metadata["section_number"] = sec_num
        metadata["section_title"] = sec_title

        docs.append(
            {
                "_id": id_fisico(sec_id, fields["Idioma"]),
                "content": content,
                "metadata": metadata,
            }
        )

    if not docs:
        raise ValueError(f"[{label}] No se extrajo ninguna sección del PDF.")

    return docs, policy_id, len(docs)


def extract_all_corpus_from_pdfs() -> tuple[list[dict], list[dict], dict[str, int], dict[str, int]]:
    """
    Extrae todos los PDF de FAQs y de políticas presentes en src/main/resources/,
    calcula related_faq_ids sobre cada sección de política después de leer todas las FAQs,
    y devuelve:
    (faq_docs, policy_docs, faq_counts_by_pdf_name, policy_section_counts_by_policy_id).
    """
    faq_pdfs = sorted(OUT_FAQS_DIR.glob("*.pdf"))
    policy_pdfs = sorted(OUT_POLICIES_DIR.glob("*.pdf"))

    if not faq_pdfs:
        raise RuntimeError(f"No se encontró ningún PDF de FAQs en {OUT_FAQS_DIR}.")
    if not policy_pdfs:
        raise RuntimeError(f"No se encontró ningún PDF de políticas en {OUT_POLICIES_DIR}.")

    return _parsear_corpus(faq_pdfs, policy_pdfs, extract_pdf_texts(faq_pdfs + policy_pdfs), "es")


def extraer_fuentes(idioma: str) -> tuple[list[dict], list[dict], dict[str, int], dict[str, int]]:
    """Lee el corpus editorial de un idioma sin depender de PDF generados previamente."""
    raiz = KB_DIR / {"es": "fuentes", "en": "fuentes-en"}[idioma]
    faqs = sorted((raiz / "faqs").glob("*.txt"))
    politicas = sorted((raiz / "policies").glob("*.txt"))
    textos = {p: p.read_text(encoding="utf-8") for p in faqs + politicas}
    return _parsear_corpus(faqs, politicas, textos, idioma)


def _parsear_corpus(faq_pdfs, policy_pdfs, extracted, idioma):

    faq_docs: list[dict] = []
    faq_counts_by_pdf: dict[str, int] = {}
    seen_faq_ids: set[str] = set()
    for pdf in faq_pdfs:
        raw_text = extracted.get(pdf, "")
        if not raw_text.strip():
            raise ValueError(f"[{pdf.name}] El documento está vacío.")
        docs, count = parse_faq_pdf(pdf, raw_text)
        for d in docs:
            fid = str(d["_id"])
            if fid in seen_faq_ids:
                raise ValueError(f"[{pdf.name}] ID de FAQ duplicado en el corpus: '{fid}'.")
            seen_faq_ids.add(fid)
        faq_docs.extend(docs)
        faq_counts_by_pdf[pdf.name] = count

    policy_docs: list[dict] = []
    policy_counts_by_id: dict[str, int] = {}
    seen_section_ids: set[str] = set()
    for pdf in policy_pdfs:
        raw_text = extracted.get(pdf, "")
        if not raw_text.strip():
            raise ValueError(f"[{pdf.name}] El documento está vacío.")
        docs, pol_id, count = parse_policy_pdf(pdf, raw_text)
        if pol_id in policy_counts_by_id:
            raise ValueError(f"[{pdf.name}] ID de política duplicado en el corpus: '{pol_id}'.")
        for d in docs:
            sid = str(d["_id"])
            if sid in seen_section_ids:
                raise ValueError(f"[{pdf.name}] Sección duplicada en el corpus: '{sid}'.")
            seen_section_ids.add(sid)
        policy_docs.extend(docs)
        policy_counts_by_id[pol_id] = count

    if any(d["metadata"]["locale"] != idioma for d in faq_docs + policy_docs):
        raise ValueError(f"Hay documentos con idioma distinto de {idioma} en el corpus.")
    # Calcular related_faq_ids después de leer todas las FAQs (vigentes o no).
    citations_by_section: dict[str, list[str]] = {}
    for fdoc in faq_docs:
        fid = fdoc["metadata"]["faq_id"]
        for ref in fdoc["metadata"].get("source_refs", []):
            if "#" in ref:
                citations_by_section.setdefault(ref, []).append(fid)

    for pdoc in policy_docs:
        meta = pdoc["metadata"]
        sec_id = f"{meta['policy_id']}#{meta['section_number']}"
        citing_faqs = sorted(set(citations_by_section.get(sec_id, [])))
        if citing_faqs:
            pdoc["metadata"]["related_faq_ids"] = citing_faqs

    faltantes = {id_fisico(ref, idioma) for ref in citations_by_section} - seen_section_ids
    if faltantes:
        raise ValueError(f"Secciones citadas inexistentes: {sorted(faltantes)}")
    return faq_docs, policy_docs, faq_counts_by_pdf, policy_counts_by_id
