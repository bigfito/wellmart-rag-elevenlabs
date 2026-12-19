#!/usr/bin/env python3
"""
Verificador integral del corpus PDF de Wellmart ROC.

IMPORTANTE: Este script NO lee knowledge-base/fuentes/. Extrae el texto y los
metadatos directamente de cada archivo PDF en src/main/resources/policies/ y
src/main/resources/faqs/ utilizando Apache PDFBox 3.0.4 (PDFTextStripper), el
mismo extractor empleado por la aplicación Spring Boot.
"""

from __future__ import annotations

import argparse
import datetime as dt
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

from generar_pdfs import (
    CLASSES_DIR,
    KB_DIR,
    OUT_FAQS_DIR,
    OUT_POLICIES_DIR,
    PDFBOX_JAR,
    PROJECT_ROOT,
    ensure_pdfbox_and_helper,
)

HECHOS_PATH = KB_DIR / "hechos-wellmart.md"
SQL_DATOS_PATH = PROJECT_ROOT / "data-models" / "postgresql-model" / "02-datos-sinteticos.sql"

ALLOWED_LIBRE_FONTS = ("LiberationSans", "NotoSans", "DejaVuSans")
FORBIDDEN_PROPRIETARY_FONTS = ("Arial", "Calibri", "Segoe", "TimesNewRoman", "Tahoma", "Verdana")


def load_reference_date(override: str | None = None) -> tuple[str, dt.date]:
    """Obtiene la fecha única de referencia desde knowledge-base/hechos-wellmart.md."""
    if override:
        return override, dt.date.fromisoformat(override)
    content = HECHOS_PATH.read_text(encoding="utf-8")
    m = re.search(
        r"Fecha de referencia y última verificación del corpus:\s*`(\d{4}-\d{2}-\d{2})`",
        content,
    )
    if not m:
        raise RuntimeError(
            f"No se encontró 'Fecha de referencia y última verificación del corpus: `AAAA-MM-DD`' en {HECHOS_PATH}"
        )
    ref_str = m.group(1)
    return ref_str, dt.date.fromisoformat(ref_str)

POLICY_HEADER_FIELDS: list[tuple[str, bool]] = [
    ("ID de política", True),
    ("Nombre", True),
    ("Tipo", True),
    ("Categoría", True),
    ("Subcategoría", False),
    ("Mercado", True),
    ("Idioma", True),
    ("Canal", False),
    ("Tipo de cliente", False),
    ("Origen de la compra", False),
    ("Categoría de producto", False),
    ("Vigente desde", False),
    ("Vigente hasta", False),
    ("Última verificación", True),
    ("Versión", True),
    ("Sustituye a", False),
    ("Fuente", True),
    ("Tipo de fuente", True),
    ("Nivel de autoridad", True),
    ("Sensible al tiempo", True),
    ("Requiere escalamiento", True),
    ("Políticas relacionadas", False),
    ("Estado", True),
]

POLICY_TAG_ORDER = [name for name, _ in POLICY_HEADER_FIELDS]
POLICY_MANDATORY_TAGS = {name for name, req in POLICY_HEADER_FIELDS if req}

POLICY_PREFIX_TO_CATEGORY = {
    "POL-DEVO": "returns",
    "POL-ENVI": "shipping",
    "POL-PEDI": "orders",
    "POL-PAGO": "payments",
    "POL-PROM": "discounts",
    "POL-FIDE": "loyalty",
    "POL-TARJ": "gift_cards",
    "POL-USO": "product_safety",
    "POL-INGR": "product_ingredients",
    "POL-DISP": "product_availability",
    "POL-ATEN": "customer_care",
    "POL-PRIV": "privacy",
    "POL-SEGU": "security",
    "POL-TERM": "terms",
    "POL-ACCE": "accessibility",
}

POLICY_TYPE_TO_AUTHORITY = {
    "policy": "1",
    "terms": "2",
    "promotion": "3",
    "operational": "4",
}

CATALOG_52_POLICIES: dict[str, str] = {
    "POL-DEVO-001": "Política general de devoluciones",
    "POL-DEVO-002": "Devolución de compras en línea",
    "POL-DEVO-003": "Devolución de compras en tienda",
    "POL-DEVO-004": "Devolución de compras a vendedores autorizados",
    "POL-DEVO-005": "Devoluciones con recibo, con recibo de regalo y sin recibo",
    "POL-DEVO-006": "Cambios de producto y de fragancia",
    "POL-DEVO-007": "Productos defectuosos, dañados o incorrectos",
    "POL-DEVO-008": "Reembolsos y métodos de reembolso",
    "POL-DEVO-009": "Ajustes de precio",
    "POL-DEVO-010": "Descuentos, promociones y artículos gratuitos en un reembolso",
    "POL-ENVI-001": "Opciones, destinos y costos de envío",
    "POL-ENVI-002": "Preparación, estado y seguimiento del pedido",
    "POL-ENVI-003": "Cambio de dirección de entrega",
    "POL-ENVI-004": "Incidencias de entrega",
    "POL-ENVI-005": "Recogida en tienda",
    "POL-PEDI-001": "Creación y confirmación del pedido",
    "POL-PEDI-002": "Modificación y cancelación de pedidos",
    "POL-PEDI-003": "Disponibilidad e incidencias al realizar un pedido",
    "POL-PAGO-001": "Métodos de pago aceptados y su combinación",
    "POL-PAGO-002": "Autorización, rechazo y cobro del pago",
    "POL-PAGO-003": "Incidencias de facturación y cobro",
    "POL-PROM-001": "Reglas generales de promociones y descuentos",
    "POL-PROM-002": "Códigos promocionales y cupones",
    "POL-PROM-003": "Promociones por cantidad y artículos gratuitos",
    "POL-PROM-004": "Combinación, exclusiones y restricciones de promociones",
    "POL-PROM-005": "Promociones exclusivas para miembros",
    "POL-FIDE-001": "Términos y condiciones del programa de fidelidad",
    "POL-FIDE-002": "Inscripción, elegibilidad y gestión de la cuenta",
    "POL-FIDE-003": "Acumulación de puntos",
    "POL-FIDE-004": "Recompensas y canje",
    "POL-FIDE-005": "Efecto de cancelaciones y devoluciones en los puntos",
    "POL-FIDE-006": "Suspensión y cancelación de cuentas, y cambios al programa",
    "POL-TARJ-001": "Compra y uso de tarjetas de regalo",
    "POL-TARJ-002": "Saldo, pérdida y robo de tarjetas de regalo",
    "POL-TARJ-003": "Reembolsos de compras pagadas con tarjeta de regalo",
    "POL-USO-001": "Uso, precauciones y advertencias de los productos",
    "POL-USO-002": "Almacenamiento y exposición al calor o al frío",
    "POL-INGR-001": "Ingredientes y formulación",
    "POL-INGR-002": "Declaraciones sobre pruebas, ingredientes excluidos y sensibilidad",
    "POL-DISP-001": "Disponibilidad en línea y en tienda",
    "POL-DISP-002": "Productos de temporada, agotados y descontinuados",
    "POL-ATEN-001": "Canales de atención y autoservicio",
    "POL-ATEN-002": "Rutas de escalamiento",
    "POL-PRIV-001": "Aviso de privacidad y uso de datos personales",
    "POL-PRIV-002": "Cookies y preferencias de comunicación",
    "POL-PRIV-003": "Derechos sobre los datos personales",
    "POL-SEGU-001": "Protección de cuentas y credenciales",
    "POL-SEGU-002": "Fraude en pagos y en tarjetas de regalo",
    "POL-SEGU-003": "Reporte de incidentes de seguridad",
    "POL-TERM-001": "Términos de uso del sitio y de las aplicaciones",
    "POL-TERM-002": "Cuentas, contenido de usuarios y propiedad intelectual",
    "POL-ACCE-001": "Accesibilidad y canales de asistencia",
}

TEST_3_POLICIES: dict[str, str] = {
    "POL-DEVO-011": "superseded",
    "POL-PROM-006": "expired",
    "POL-ENVI-006": "under_review",
}

FAQ_FILES_SPEC: dict[str, tuple[str, str]] = {
    "faq-producto.pdf": ("product", "FAQ-PROD"),
    "faq-proceso-de-compra.pdf": ("purchase", "FAQ-COMP"),
    "faq-devoluciones.pdf": ("returns", "FAQ-DEVO"),
    "faq-descuentos.pdf": ("discounts", "FAQ-DESC"),
    "faq-programa-de-fidelidad.pdf": ("loyalty", "FAQ-FIDE"),
}

FAQ_ALLOWED_POLICY_PREFIXES: dict[str, set[str]] = {
    "returns": {"POL-DEVO"},
    "purchase": {"POL-PEDI", "POL-ENVI", "POL-PAGO", "POL-TARJ"},
    "discounts": {"POL-PROM"},
    "loyalty": {"POL-FIDE"},
    "product": {"POL-USO", "POL-INGR"},
}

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

FAQ_OPTIONAL_CATEGORY_TAGS = [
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

FAQ_ALLOWED_OPTIONAL_BY_CATEGORY: dict[str, set[str]] = {
    "product": {"Detalles"},
    "purchase": {"Pasos"},
    "returns": {"Procedimiento", "Excepciones"},
    "discounts": {"Elegibilidad", "Exclusiones", "Vigencia"},
    "loyalty": {"Requisitos", "Funcionamiento", "Restricciones"},
}

FAQ_POST_OPTIONAL_TAGS = [
    "Condiciones",
    "Palabras clave",
    "Fuente",
    "Sensible al tiempo",
    "Última verificación",
    "Estado",
]

FAQ_MANDATORY_NONEMPTY = {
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
}

ALL_KNOWN_TAGS = sorted(
    set(POLICY_TAG_ORDER)
    | set(FAQ_PRE_ANSWER_TAGS)
    | set(FAQ_OPTIONAL_CATEGORY_TAGS)
    | set(FAQ_POST_OPTIONAL_TAGS)
    | {"Idioma"},
    key=len,
    reverse=True,
)

LIGATURE_RE = re.compile(r"[\ufb00-\ufb06]")
SOFT_HYPHEN_RE = re.compile(r"\u00ad")
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")

# Marcas reales prohibidas (PayPal es la única excepción permitida por el esquema).
FORBIDDEN_BRANDS = [
    "Visa",
    "Mastercard",
    "American Express",
    "Amex",
    "Diners Club",
    "Discover",
    "Oxxo",
    "Mercado Pago",
    "MercadoPago",
    "Mercado Libre",
    "Stripe",
    "Apple Pay",
    "Google Pay",
    "Bizum",
    "Klarna",
    "Afterpay",
    "FedEx",
    "DHL",
    "UPS",
    "Estafeta",
    "Servientrega",
    "Andreani",
    "Correos de México",
    "Bath & Body Works",
    "Bath and Body Works",
    "Victoria's Secret",
    "Sephora",
    "Ulta",
    "Lush",
    "Natura",
    "L'Occitane",
    "Loccitane",
    "Jo Malone",
    "Yankee Candle",
    "Diptyque",
    "Aesop",
    "The Body Shop",
    "Body Shop",
    "Zara Home",
    "Rituals",
    "Le Labo",
    "WhatsApp",
    "Instagram",
    "Facebook",
    "TikTok",
    "Twitter",
    "YouTube",
    "Gmail",
    "Hotmail",
    "Outlook",
    "Yahoo",
    "Amazon",
    "Shopify",
    "Walmart",
    "Liverpool",
    "Falabella",
    "El Corte Inglés",
]

FORBIDDEN_BRAND_PATTERNS = [
    (brand, re.compile(rf"(?<!\w){re.escape(brand)}(?!\w)", re.IGNORECASE))
    for brand in FORBIDDEN_BRANDS
]

FORBIDDEN_BACKREFS = [
    re.compile(r"\blo anterior\b", re.IGNORECASE),
    re.compile(r"\bcomo se indic[oó]\b", re.IGNORECASE),
    re.compile(r"\bmencionad[oa]s? anteriormente\b", re.IGNORECASE),
    re.compile(r"\bsecci[oó]n anterior\b", re.IGNORECASE),
    re.compile(r"\bpunto anterior\b", re.IGNORECASE),
]

URL_RE = re.compile(r"https?://([A-Za-z0-9.-]+)(?:[:/][^\s,;)>\"]*)?", re.IGNORECASE)
WWW_RE = re.compile(r"\bwww\.([A-Za-z0-9.-]+\.[A-Za-z]{2,})\b", re.IGNORECASE)
EMAIL_RE = re.compile(r"[A-Za-z0-9._%+-]+@([A-Za-z0-9.-]+\.[A-Za-z]{2,})")
BARE_DOMAIN_RE = re.compile(
    r"\b([A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.(?:com|net|org|io|mx|co|pe|cl|ar|es|pt|edu|gov|shop|store|example))\b",
    re.IGNORECASE,
)
SKU_TOKEN_RE = re.compile(r"\bWM-[A-Z0-9-]+\b")
VALID_STORE_CODES = {"WM-MX-REF", "WM-CO-CHA", "WM-PE-MIR", "WM-CL-PRO", "WM-ES-SAL"}
VALID_ORDER_RE = re.compile(r"^WM-(?:\d{4}|XXXX)$")


def load_sql_catalog() -> dict[str, dict[str, str]]:
    """Extrae los productos válidos (SKU -> {nombre, linea, tamano, categoria}) de 02-datos-sinteticos.sql."""
    sql_text = SQL_DATOS_PATH.read_text(encoding="utf-8")
    row_re = re.compile(
        r"categoria\s+WHERE\s+nombre\s*=\s*'([^']+)'\),\s*'([^']+)',\s*'([^']+)',\s*'([^']+)',\s*'([^']+)'"
    )
    catalog: dict[str, dict[str, str]] = {}
    for m in row_re.finditer(sql_text):
        cat, sku, nombre, linea, tamano = m.groups()
        catalog[sku] = {
            "categoria": cat,
            "nombre": nombre,
            "linea": linea,
            "tamano": tamano,
        }
    if not catalog:
        raise RuntimeError(f"No se pudieron leer productos desde {SQL_DATOS_PATH}")
    return catalog


def extract_pdfs_with_pdfbox(pdf_paths: list[Path]) -> dict[Path, tuple[str, dict[str, str]]]:
    ensure_pdfbox_and_helper()
    if not pdf_paths:
        return {}

    cp = f"{PDFBOX_JAR}{os.pathsep}{CLASSES_DIR}"
    temp_dir = Path(tempfile.mkdtemp(prefix="wellmart_pdfbox_"))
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
        res = subprocess.run(cmd, capture_output=True, text=True)
        if res.returncode != 0:
            raise RuntimeError("Fallo al extraer PDF con Apache PDFBox:\n" + res.stderr)

        results: dict[Path, tuple[str, dict[str, str]]] = {}
        for pdf, txt_out, meta_out in mapping:
            text = txt_out.read_text(encoding="utf-8")
            meta: dict[str, str] = {}
            for line in meta_out.read_text(encoding="utf-8").splitlines():
                if "=" in line:
                    k, v = line.split("=", 1)
                    meta[k] = v
            results[pdf] = (text, meta)
        return results
    finally:
        for _, t, m in mapping:
            t.unlink(missing_ok=True)
            m.unlink(missing_ok=True)
        manifest_path.unlink(missing_ok=True)
        try:
            temp_dir.rmdir()
        except OSError:
            pass


def is_valid_iso_date(val: str) -> dt.date | None:
    if not DATE_RE.match(val):
        return None
    try:
        return dt.date.fromisoformat(val)
    except ValueError:
        return None


def match_any_known_tag(line: str) -> str | None:
    for tag in ALL_KNOWN_TAGS:
        if line == f"{tag}:" or line.startswith(f"{tag}: "):
            return tag
        if line.lower().startswith(f"{tag.lower()}:"):
            return tag
    return None


def check_text_hygiene(
    doc_label: str,
    text: str,
    meta: dict[str, str],
    sql_catalog: dict[str, dict[str, str]],
    errors: list[str],
) -> None:
    # 1b. Fuente Unicode incrustada y de licencia libre
    fonts_str = meta.get("Fonts", "")
    all_emb = meta.get("AllEmbedded", "false")
    if not fonts_str or all_emb != "true":
        errors.append(
            f"[{doc_label}] Fuente no incrustada correctamente (Fonts='{fonts_str}', AllEmbedded='{all_emb}')."
        )
    else:
        for fn in [x.strip() for x in fonts_str.split(",") if x.strip()]:
            if any(prop.lower() in fn.lower() for prop in FORBIDDEN_PROPRIETARY_FONTS):
                errors.append(
                    f"[{doc_label}] Usa tipografía propietaria prohibida: '{fn}'."
                )
            if not any(lib.lower() in fn.lower() for lib in ALLOWED_LIBRE_FONTS):
                errors.append(
                    f"[{doc_label}] La tipografía '{fn}' no pertenece a la lista de fuentes libres verificadas {ALLOWED_LIBRE_FONTS}."
                )
    current_user = os.environ.get("USERNAME") or os.environ.get("USER") or ""
    meta_blob = " | ".join(f"{k}={v}" for k, v in meta.items())
    if re.search(r"[A-Za-z]:\\|/Users/|/home/|mongodb-cluster", meta_blob, re.IGNORECASE):
        errors.append(f"[{doc_label}] Metadatos PDF contienen rutas locales: {meta_blob}")
    if current_user and len(current_user) >= 3 and current_user.lower() in meta_blob.lower():
        errors.append(f"[{doc_label}] Metadatos PDF contienen el usuario local '{current_user}': {meta_blob}")

    # 2. Ligaduras tipográficas
    lig_match = LIGATURE_RE.search(text)
    if lig_match:
        errors.append(f"[{doc_label}] Contiene ligadura tipográfica '{lig_match.group(0)}'.")

    # 3. División silábica (soft hyphen o línea que termina en guion)
    if SOFT_HYPHEN_RE.search(text):
        errors.append(f"[{doc_label}] Contiene guion blando (U+00AD).")
    for idx, line in enumerate(text.splitlines(), start=1):
        if line.rstrip().endswith("-"):
            errors.append(
                f"[{doc_label}] Línea {idx} termina en guion (posible división silábica): '{line}'"
            )

    # 4. Dominios y URLs fuera de wellmart.example
    domains_found: list[str] = []
    domains_found.extend(URL_RE.findall(text))
    domains_found.extend(WWW_RE.findall(text))
    domains_found.extend(EMAIL_RE.findall(text))
    domains_found.extend(BARE_DOMAIN_RE.findall(text))
    for dom in domains_found:
        d = dom.lower().rstrip(".")
        if d != "wellmart.example" and not d.endswith(".wellmart.example"):
            errors.append(f"[{doc_label}] Dominio o URL fuera de wellmart.example: '{dom}'")

    # 5. Marcas reales prohibidas
    for brand, pat in FORBIDDEN_BRAND_PATTERNS:
        if pat.search(text):
            errors.append(f"[{doc_label}] Menciona marca real prohibida: '{brand}'")

    # 6. Cualquier código WM-* citado (que no sea tienda ni folio de pedido) debe ser un SKU de 02-datos-sinteticos.sql
    for token in SKU_TOKEN_RE.findall(text):
        if token in VALID_STORE_CODES or VALID_ORDER_RE.match(token):
            continue
        if token not in sql_catalog:
            errors.append(f"[{doc_label}] Cita SKU o código '{token}' inexistente en 02-datos-sinteticos.sql.")


def parse_and_validate_policy(
    pdf_path: Path,
    text: str,
    meta: dict[str, str],
    sql_catalog: dict[str, dict[str, str]],
    ref_str: str,
    ref_date: dt.date,
    errors: list[str],
) -> dict | None:
    label = pdf_path.name
    check_text_hygiene(label, text, meta, sql_catalog, errors)

    lines = [ln.strip() for ln in text.splitlines() if ln.strip() != ""]
    if not lines:
        errors.append(f"[{label}] El texto extraído está vacío.")
        return None

    # Separar encabezado y secciones (la primera sección debe empezar con 'Sección 1. ')
    first_sec_idx = None
    sec_heading_re = re.compile(r"^Sección\s+(\d+)\.\s+(.+)$")
    any_sec_start_re = re.compile(r"^Secci[oó]n\s+\d", re.IGNORECASE)

    for i, ln in enumerate(lines):
        if any_sec_start_re.match(ln):
            first_sec_idx = i
            break

    if first_sec_idx is None:
        errors.append(f"[{label}] No contiene ninguna línea 'Sección N. Título'.")
        return None

    header_lines = lines[:first_sec_idx]
    body_lines = lines[first_sec_idx:]

    # Parsear encabezado respetando continuación multilínea
    header_entries: list[tuple[str, str]] = []
    for ln in header_lines:
        matched_tag = None
        for tag in POLICY_TAG_ORDER:
            if ln == f"{tag}:" or ln.startswith(f"{tag}: "):
                matched_tag = tag
                break
        if matched_tag is not None:
            val = ln[len(matched_tag) + 1 :].strip()
            header_entries.append((matched_tag, val))
        else:
            other_tag = match_any_known_tag(ln)
            if other_tag is not None:
                errors.append(f"[{label}] Etiqueta inesperada o mal escrita en encabezado: '{ln}'")
            elif not header_entries:
                errors.append(f"[{label}] Línea antes de la primera etiqueta del encabezado: '{ln}'")
            else:
                prev_tag, prev_val = header_entries[-1]
                header_entries[-1] = (prev_tag, f"{prev_val} {ln}".strip())

    seen_tags = [t for t, _ in header_entries]
    if len(seen_tags) != len(set(seen_tags)):
        dups = sorted({t for t in seen_tags if seen_tags.count(t) > 1})
        errors.append(f"[{label}] Etiquetas repetidas en el encabezado: {dups}")

    if seen_tags != POLICY_TAG_ORDER:
        missing = [t for t in POLICY_TAG_ORDER if t not in seen_tags]
        extra = [t for t in seen_tags if t not in POLICY_TAG_ORDER]
        if missing:
            errors.append(f"[{label}] Faltan campos en el encabezado: {missing}")
        if extra:
            errors.append(f"[{label}] Campos desconocidos en el encabezado: {extra}")
        if not missing and not extra:
            errors.append(
                f"[{label}] Campos del encabezado fuera de orden. Esperado={POLICY_TAG_ORDER}, actual={seen_tags}"
            )

    fields = dict(header_entries)
    for req_tag in POLICY_MANDATORY_TAGS:
        if not fields.get(req_tag, "").strip():
            errors.append(f"[{label}] Campo obligatorio vacío: '{req_tag}'")

    pol_id = fields.get("ID de política", "")
    if not re.match(r"^POL-[A-Z]{3,4}-\d{3}$", pol_id):
        errors.append(f"[{label}] 'ID de política' inválido: '{pol_id}'")
    else:
        expected_filename = f"{pol_id.lower()}.pdf"
        if pdf_path.name != expected_filename:
            errors.append(
                f"[{label}] El nombre de archivo no coincide con ID '{pol_id}' (esperado '{expected_filename}')."
            )
        prefix = pol_id.rsplit("-", 1)[0]
        expected_cat = POLICY_PREFIX_TO_CATEGORY.get(prefix)
        if expected_cat is None:
            errors.append(f"[{label}] Prefijo de política desconocido: '{prefix}'")
        elif fields.get("Categoría") != expected_cat:
            errors.append(
                f"[{label}] Categoría '{fields.get('Categoría')}' no corresponde al prefijo '{prefix}' ('{expected_cat}')."
            )

    if pol_id in CATALOG_52_POLICIES:
        expected_name = CATALOG_52_POLICIES[pol_id]
        if fields.get("Nombre") != expected_name:
            errors.append(
                f"[{label}] Nombre '{fields.get('Nombre')}' no coincide con el catálogo ('{expected_name}')."
            )

    tipo = fields.get("Tipo", "")
    if tipo not in POLICY_TYPE_TO_AUTHORITY:
        errors.append(f"[{label}] 'Tipo' inválido: '{tipo}'")
    else:
        expected_auth = POLICY_TYPE_TO_AUTHORITY[tipo]
        if fields.get("Nivel de autoridad") != expected_auth:
            errors.append(
                f"[{label}] 'Nivel de autoridad'='{fields.get('Nivel de autoridad')}' no corresponde a Tipo='{tipo}' (esperado '{expected_auth}')."
            )

    if fields.get("Mercado") != "global":
        errors.append(f"[{label}] 'Mercado' debe ser 'global', encontrado '{fields.get('Mercado')}'.")
    if fields.get("Idioma") != "es":
        errors.append(f"[{label}] 'Idioma' debe ser 'es', encontrado '{fields.get('Idioma')}'.")
    if fields.get("Canal", "") not in {"", "online", "store", "all"}:
        errors.append(f"[{label}] 'Canal' inválido: '{fields.get('Canal')}'.")
    if fields.get("Origen de la compra", "") not in {"", "online", "store", "authorized_seller"}:
        errors.append(
            f"[{label}] 'Origen de la compra' inválido: '{fields.get('Origen de la compra')}'."
        )
    if fields.get("Categoría de producto", "") not in {"", "Cuidado corporal", "Fragancia", "Hogar"}:
        errors.append(
            f"[{label}] 'Categoría de producto' inválida: '{fields.get('Categoría de producto')}'."
        )
    if fields.get("Tipo de fuente") != "official_policy":
        errors.append(f"[{label}] 'Tipo de fuente' debe ser 'official_policy'.")
    if not re.match(r"^[1-9]\d*$", fields.get("Versión", "")):
        errors.append(f"[{label}] 'Versión' inválida: '{fields.get('Versión')}'.")
    for yn_field in ("Sensible al tiempo", "Requiere escalamiento"):
        if fields.get(yn_field) not in {"sí", "no"}:
            errors.append(f"[{label}] '{yn_field}' debe ser 'sí' o 'no', encontrado '{fields.get(yn_field)}'.")

    estado = fields.get("Estado", "")
    if estado not in {"active", "under_review", "expired", "superseded", "archived"}:
        errors.append(f"[{label}] 'Estado' inválido: '{estado}'.")

    # Fechas
    eff_str = fields.get("Vigente desde", "")
    exp_str = fields.get("Vigente hasta", "")
    ver_str = fields.get("Última verificación", "")

    ver_date = is_valid_iso_date(ver_str)
    if ver_date is None:
        errors.append(f"[{label}] 'Última verificación' inválida (formato AAAA-MM-DD): '{ver_str}'.")
    elif ver_str != ref_str:
        errors.append(f"[{label}] 'Última verificación' debe coincidir con la fecha de referencia ({ref_str}), encontrado '{ver_str}'.")

    eff_date = None
    if not eff_str:
        errors.append(f"[{label}] 'Vigente desde' está vacío (debe ser una fecha pasada).")
    else:
        eff_date = is_valid_iso_date(eff_str)
        if eff_date is None:
            errors.append(f"[{label}] 'Vigente desde' inválida: '{eff_str}'.")
        elif eff_date >= ref_date:
            errors.append(f"[{label}] 'Vigente desde' ({eff_str}) debe ser una fecha pasada (< {ref_str}).")

    exp_date = None
    if exp_str:
        exp_date = is_valid_iso_date(exp_str)
        if exp_date is None:
            errors.append(f"[{label}] 'Vigente hasta' inválida: '{exp_str}'.")
        elif eff_date and exp_date < eff_date:
            errors.append(f"[{label}] 'Vigente hasta' ({exp_str}) es anterior a 'Vigente desde' ({eff_str}).")

    if tipo == "promotion":
        if not eff_str or not exp_str:
            errors.append(f"[{label}] Las políticas de tipo 'promotion' deben tener fecha de inicio y de fin.")
        elif estado == "active" and exp_date and (exp_date - ref_date).days < 90:
            errors.append(f"[{label}] Promoción activa con vigencia corta ('{exp_str}').")
        if fields.get("Sensible al tiempo") != "sí":
            errors.append(f"[{label}] Las promociones deben tener 'Sensible al tiempo: sí'.")

    if estado == "expired":
        if not exp_date or exp_date >= ref_date:
            errors.append(f"[{label}] Política 'expired' debe tener 'Vigente hasta' pasada (< {ref_str}), encontrado '{exp_str}'.")

    # Secciones
    sections: dict[int, tuple[str, list[str]]] = {}
    current_num: int | None = None
    current_title = ""
    current_body: list[str] = []

    for ln in body_lines:
        m = sec_heading_re.match(ln)
        if m:
            if current_num is not None:
                sections[current_num] = (current_title, current_body)
            sec_num = int(m.group(1))
            if sec_num in sections:
                errors.append(f"[{label}] Número de sección repetido: Sección {sec_num}.")
            current_num = sec_num
            current_title = m.group(2).strip()
            current_body = []
        else:
            if any_sec_start_re.match(ln):
                errors.append(
                    f"[{label}] Línea comienza con 'Sección' seguida de número sin formato de encabezado válido: '{ln}'"
                )
            bad_tag = match_any_known_tag(ln)
            if bad_tag is not None:
                errors.append(
                    f"[{label}] Línea de contenido comienza con etiqueta '{bad_tag}:': '{ln}'"
                )
            if current_num is None:
                errors.append(f"[{label}] Texto fuera de sección: '{ln}'")
            else:
                current_body.append(ln)

    if current_num is not None:
        sections[current_num] = (current_title, current_body)

    ordered_nums = list(sections.keys())
    expected_nums = list(range(1, len(sections) + 1))
    if ordered_nums != expected_nums:
        errors.append(
            f"[{label}] Secciones no consecutivas desde 1: encontradas {ordered_nums}."
        )
    if not (4 <= len(sections) <= 8):
        errors.append(
            f"[{label}] Número de secciones fuera de rango (4 a 8): tiene {len(sections)}."
        )

    for s_num, (s_title, s_lines) in sections.items():
        body_text = " ".join(s_lines).strip()
        word_count = len(body_text.split()) if body_text else 0
        if not (60 <= word_count <= 150):
            errors.append(
                f"[{label}] Sección {s_num} ('{s_title}') tiene {word_count} palabras (debe tener entre 60 y 150)."
            )
        for pat in FORBIDDEN_BACKREFS:
            if pat.search(body_text):
                errors.append(
                    f"[{label}] Sección {s_num} contiene referencia dependiente prohibida ('{pat.pattern}')."
                )

    return {
        "id": pol_id,
        "file": pdf_path.name,
        "fields": fields,
        "sections": set(sections.keys()),
    }


def parse_and_validate_faq_doc(
    pdf_path: Path,
    text: str,
    meta: dict[str, str],
    sql_catalog: dict[str, dict[str, str]],
    ref_str: str,
    checkpoint: bool,
    errors: list[str],
) -> list[dict]:
    label = pdf_path.name
    check_text_hygiene(label, text, meta, sql_catalog, errors)

    if label not in FAQ_FILES_SPEC:
        errors.append(f"[{label}] Nombre de archivo FAQ inválido.")
        return []

    expected_category, expected_prefix = FAQ_FILES_SPEC[label]
    lines = [ln.strip() for ln in text.splitlines() if ln.strip() != ""]
    if len(lines) < 3:
        errors.append(f"[{label}] Documento FAQ incompleto o vacío.")
        return []

    if not lines[0].startswith("Preguntas frecuentes:"):
        errors.append(
            f"[{label}] La primera línea debe ser el título ('Preguntas frecuentes: ...'), encontrado: '{lines[0]}'"
        )
    if lines[1] != "Idioma: es":
        errors.append(
            f"[{label}] La segunda línea debe ser 'Idioma: es', encontrado: '{lines[1]}'"
        )

    # Dividir bloques por 'ID:'
    blocks: list[list[str]] = []
    current_block: list[str] = []
    for ln in lines[2:]:
        if ln == "ID:" or ln.startswith("ID: "):
            if current_block:
                blocks.append(current_block)
            current_block = [ln]
        else:
            if not current_block:
                errors.append(f"[{label}] Línea antes del primer 'ID:': '{ln}'")
            else:
                current_block.append(ln)
    if current_block:
        blocks.append(current_block)

    if len(blocks) > 20:
        errors.append(f"[{label}] Tiene {len(blocks)} FAQs (máximo permitido: 20).")
    if checkpoint:
        if not (5 <= len(blocks) <= 20):
            errors.append(
                f"[{label}] En el punto de control debe tener entre 5 y 20 FAQs, tiene {len(blocks)}."
            )
    else:
        if not (15 <= len(blocks) <= 20):
            errors.append(
                f"[{label}] Debe tener entre 15 y 20 FAQs, tiene {len(blocks)}."
            )

    allowed_faq_tags = (
        FAQ_PRE_ANSWER_TAGS + FAQ_OPTIONAL_CATEGORY_TAGS + FAQ_POST_OPTIONAL_TAGS
    )
    tag_rank = {t: idx for idx, t in enumerate(allowed_faq_tags)}
    any_sec_start_re = re.compile(r"^Secci[oó]n\s+\d", re.IGNORECASE)
    product_names_to_sku = {v["nombre"]: k for k, v in sql_catalog.items()}

    parsed_faqs: list[dict] = []
    seen_intents: set[tuple[str, str]] = set()

    for b_idx, b_lines in enumerate(blocks, start=1):
        entries: list[tuple[str, str]] = []
        for ln in b_lines:
            if any_sec_start_re.match(ln):
                errors.append(
                    f"[{label} bloque #{b_idx}] Línea de contenido comienza con 'Sección N': '{ln}'"
                )
            matched_tag = None
            for tag in sorted(allowed_faq_tags, key=len, reverse=True):
                if ln == f"{tag}:" or ln.startswith(f"{tag}: "):
                    matched_tag = tag
                    break
            if matched_tag is not None:
                val = ln[len(matched_tag) + 1 :].strip()
                entries.append((matched_tag, val))
            else:
                other_known = match_any_known_tag(ln)
                if other_known is not None:
                    errors.append(
                        f"[{label} bloque #{b_idx}] Línea comienza con etiqueta no permitida o mal formateada '{other_known}:': '{ln}'"
                    )
                elif not entries:
                    errors.append(f"[{label} bloque #{b_idx}] Línea sin etiqueta inicial: '{ln}'")
                else:
                    prev_t, prev_v = entries[-1]
                    entries[-1] = (prev_t, f"{prev_v} {ln}".strip())

        tags_in_block = [t for t, _ in entries]
        if len(tags_in_block) != len(set(tags_in_block)):
            dups = sorted({t for t in tags_in_block if tags_in_block.count(t) > 1})
            errors.append(f"[{label} bloque #{b_idx}] Etiquetas duplicadas en bloque FAQ: {dups}")

        # Verificar presencia de las 15 etiquetas fijas
        required_presence = FAQ_PRE_ANSWER_TAGS + FAQ_POST_OPTIONAL_TAGS
        missing_tags = [t for t in required_presence if t not in tags_in_block]
        if missing_tags:
            errors.append(f"[{label} bloque #{b_idx}] Faltan etiquetas obligatorias: {missing_tags}")

        # Verificar orden estricto según plantilla maestra
        ranks = [tag_rank[t] for t in tags_in_block if t in tag_rank]
        if ranks != sorted(ranks):
            errors.append(
                f"[{label} bloque #{b_idx}] Etiquetas fuera de orden: {tags_in_block}"
            )

        fields = dict(entries)
        faq_id = fields.get("ID", "")
        faq_ref = faq_id or f"{label}#bloque-{b_idx}"

        # Campos opcionales de categoría: solo aparecen cuando tienen valor y pertenecen a la categoría
        allowed_opt_for_cat = FAQ_ALLOWED_OPTIONAL_BY_CATEGORY.get(expected_category, set())
        for opt_t in FAQ_OPTIONAL_CATEGORY_TAGS:
            if opt_t in fields:
                if not fields[opt_t].strip():
                    errors.append(
                        f"[{faq_ref}] El campo opcional de categoría '{opt_t}' aparece vacío (solo debe incluirse cuando se usa)."
                    )
                if opt_t not in allowed_opt_for_cat:
                    errors.append(
                        f"[{faq_ref}] El campo opcional '{opt_t}' no pertenece a la categoría '{expected_category}' (permitidos: {sorted(allowed_opt_for_cat)})."
                    )

        for req_nonempty in FAQ_MANDATORY_NONEMPTY:
            if not fields.get(req_nonempty, "").strip():
                errors.append(f"[{faq_ref}] Campo obligatorio vacío: '{req_nonempty}'.")

        if not re.match(rf"^{re.escape(expected_prefix)}-\d{{3}}$", faq_id):
            errors.append(
                f"[{faq_ref}] ID '{faq_id}' no corresponde al prefijo esperado '{expected_prefix}-NNN'."
            )

        cat = fields.get("Categoría", "")
        if cat != expected_category:
            errors.append(
                f"[{faq_ref}] Categoría '{cat}' no corresponde al documento '{label}' ('{expected_category}')."
            )

        ambito = fields.get("Ámbito", "")
        if ambito not in {"general", "categoría", "producto"}:
            errors.append(f"[{faq_ref}] 'Ámbito' inválido: '{ambito}'.")

        prod_name = fields.get("Producto", "")
        if ambito == "producto":
            if not prod_name:
                errors.append(f"[{faq_ref}] 'Producto' es obligatorio cuando Ámbito='producto'.")
            elif prod_name not in product_names_to_sku:
                errors.append(
                    f"[{faq_ref}] Producto '{prod_name}' no existe en 02-datos-sinteticos.sql."
                )
        else:
            if prod_name:
                errors.append(
                    f"[{faq_ref}] 'Producto' debe estar vacío cuando Ámbito='{ambito}', encontrado '{prod_name}'."
                )

        # Unicidad de intención dentro del documento
        intent = fields.get("Intención", "")
        intent_key = (prod_name if expected_category == "product" else "", intent)
        if intent and intent_key in seen_intents:
            errors.append(f"[{faq_ref}] Intención repetida en el mismo documento: {intent_key}.")
        seen_intents.add(intent_key)

        # Preguntas alternativas: entre 2 y 4 separadas por ' | '
        alt_q = fields.get("Preguntas alternativas", "")
        if not alt_q:
            errors.append(f"[{faq_ref}] Debe incluir entre 2 y 4 preguntas alternativas.")
        else:
            parts = [p.strip() for p in alt_q.split("|") if p.strip()]
            if not (2 <= len(parts) <= 4):
                errors.append(
                    f"[{faq_ref}] Debe tener entre 2 y 4 preguntas alternativas, tiene {len(parts)}."
                )

        # Prohibición de precios en FAQs de producto
        if expected_category == "product":
            full_faq_blob = " ".join(fields.values())
            if re.search(r"\b(?:MXN|COP|PEN|CLP|ARS|EUR)\b|\$\s*\d", full_faq_blob):
                errors.append(
                    f"[{faq_ref}] Las FAQs de producto no deben incluir precios ni monedas."
                )

        if fields.get("Sensible al tiempo") not in {"sí", "no"}:
            errors.append(f"[{faq_ref}] 'Sensible al tiempo' inválido: '{fields.get('Sensible al tiempo')}'.")

        ver_str = fields.get("Última verificación", "")
        if is_valid_iso_date(ver_str) is None or ver_str != ref_str:
            errors.append(
                f"[{faq_ref}] 'Última verificación' inválida o distinta de {ref_str}: '{ver_str}'."
            )

        estado = fields.get("Estado", "")
        if estado not in {"activo", "revisión", "obsoleto"}:
            errors.append(f"[{faq_ref}] 'Estado' inválido: '{estado}'.")

        parsed_faqs.append(
            {
                "id": faq_id,
                "file": label,
                "category": expected_category,
                "product": prod_name,
                "fields": fields,
            }
        )

    return parsed_faqs


def validate_cross_references(
    policies: dict[str, dict],
    faqs: list[dict],
    sql_catalog: dict[str, dict[str, str]],
    checkpoint: bool,
    errors: list[str],
) -> None:
    # 1. Referencias entre políticas ('Sustituye a' y 'Políticas relacionadas')
    for pol_id, pol in policies.items():
        f = pol["fields"]
        sup = f.get("Sustituye a", "").strip()
        if sup:
            for ref in [x.strip() for x in sup.split(",") if x.strip()]:
                if ref == pol_id:
                    errors.append(f"[{pol_id}] 'Sustituye a' no puede apuntar a sí misma.")
                elif ref not in policies:
                    errors.append(f"[{pol_id}] 'Sustituye a' apunta a política inexistente: '{ref}'.")

        rel = f.get("Políticas relacionadas", "").strip()
        if rel:
            for ref in [x.strip() for x in rel.split(",") if x.strip()]:
                if ref == pol_id:
                    errors.append(f"[{pol_id}] 'Políticas relacionadas' no puede apuntar a sí misma.")
                elif ref not in policies:
                    errors.append(
                        f"[{pol_id}] 'Políticas relacionadas' apunta a política inexistente: '{ref}'."
                    )

    # 2. Fuentes de FAQs
    pol_cite_re = re.compile(r"^(POL-[A-Z]{3,4}-\d{3}),\s*sección\s+(\d+)$")
    ficha_cite_re = re.compile(r"^Ficha de producto\s+(WM-[A-Z]{2}-\d{4})$")

    for faq in faqs:
        faq_id = faq["id"]
        cat = faq["category"]
        fuente_raw = faq["fields"].get("Fuente", "")
        citations = [c.strip() for c in fuente_raw.split(";") if c.strip()]
        if not citations:
            errors.append(f"[{faq_id}] Campo 'Fuente' sin referencias válidas.")
            continue

        has_ficha = False
        for cite in citations:
            m_pol = pol_cite_re.match(cite)
            m_fic = ficha_cite_re.match(cite)
            if m_pol:
                ref_pol_id, ref_sec_str = m_pol.group(1), m_pol.group(2)
                ref_sec = int(ref_sec_str)
                prefix = ref_pol_id.rsplit("-", 1)[0]
                allowed_prefixes = FAQ_ALLOWED_POLICY_PREFIXES.get(cat, set())
                if prefix not in allowed_prefixes:
                    errors.append(
                        f"[{faq_id}] Cita '{ref_pol_id}' fuera de los prefijos permitidos para '{cat}' ({sorted(allowed_prefixes)})."
                    )
                if ref_pol_id not in policies:
                    errors.append(f"[{faq_id}] Fuente cita política inexistente: '{ref_pol_id}'.")
                else:
                    target_pol = policies[ref_pol_id]
                    target_status = target_pol["fields"].get("Estado")
                    if target_status != "active":
                        errors.append(
                            f"[{faq_id}] Fuente cita política '{ref_pol_id}' en estado '{target_status}' (debe ser 'active')."
                        )
                    if ref_sec not in target_pol["sections"]:
                        errors.append(
                            f"[{faq_id}] Fuente cita sección {ref_sec} inexistente en '{ref_pol_id}' (secciones disponibles: {sorted(target_pol['sections'])})."
                        )
            elif m_fic:
                has_ficha = True
                sku = m_fic.group(1)
                if cat != "product":
                    errors.append(
                        f"[{faq_id}] Solo las FAQs de producto pueden citar 'Ficha de producto', encontrado en '{cat}'."
                    )
                if sku not in sql_catalog:
                    errors.append(
                        f"[{faq_id}] Fuente cita SKU '{sku}' inexistente en 02-datos-sinteticos.sql."
                    )
                elif faq["product"] and sql_catalog[sku]["nombre"] != faq["product"]:
                    errors.append(
                        f"[{faq_id}] La ficha '{sku}' corresponde a '{sql_catalog[sku]['nombre']}', pero el campo Producto dice '{faq['product']}'."
                    )
            else:
                errors.append(
                    f"[{faq_id}] Formato inválido en 'Fuente': '{cite}'. Use 'POL-XXXX-NNN, sección N' o 'Ficha de producto WM-XX-NNNN'."
                )

        if cat == "product" and not has_ficha:
            errors.append(f"[{faq_id}] Toda FAQ de producto debe citar su 'Ficha de producto <SKU>'.")

    # 3. Reglas globales de estados cuando NO estamos en modo punto de control
    if not checkpoint:
        for cat_id in CATALOG_52_POLICIES:
            if cat_id not in policies:
                errors.append(f"Falta política del catálogo: {cat_id}.")
            elif policies[cat_id]["fields"].get("Estado") != "active":
                errors.append(
                    f"La política del catálogo {cat_id} debe estar en estado 'active', tiene '{policies[cat_id]['fields'].get('Estado')}'."
                )

        for test_id, expected_state in TEST_3_POLICIES.items():
            if test_id not in policies:
                errors.append(f"Falta política de prueba: {test_id}.")
            elif policies[test_id]["fields"].get("Estado") != expected_state:
                errors.append(
                    f"La política de prueba {test_id} debe tener estado '{expected_state}', tiene '{policies[test_id]['fields'].get('Estado')}'."
                )

        if "POL-DEVO-001" in policies:
            sup_001 = policies["POL-DEVO-001"]["fields"].get("Sustituye a", "")
            if sup_001 != "POL-DEVO-011":
                errors.append(
                    f"[POL-DEVO-001] Debe indicar 'Sustituye a: POL-DEVO-011', encontrado '{sup_001}'."
                )

        obsolete_faqs = [f["id"] for f in faqs if f["fields"].get("Estado") == "obsoleto"]
        review_faqs = [f["id"] for f in faqs if f["fields"].get("Estado") == "revisión"]
        if len(obsolete_faqs) != 1:
            errors.append(
                f"Debe haber exactamente 1 FAQ en estado 'obsoleto'; encontradas {len(obsolete_faqs)}: {obsolete_faqs}"
            )
        if len(review_faqs) != 1:
            errors.append(
                f"Debe haber exactamente 1 FAQ en estado 'revisión'; encontradas {len(review_faqs)}: {review_faqs}"
            )


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Verifica los archivos PDF generados en src/main/resources/ usando Apache PDFBox."
    )
    parser.add_argument(
        "--checkpoint",
        action="store_true",
        help="Valida el subconjunto del punto de control (pol-devo-001.pdf, pol-devo-002.pdf y faq-devoluciones.pdf con 5 FAQs).",
    )
    parser.add_argument(
        "--print-extracted",
        nargs="*",
        default=[],
        metavar="PDF_PATH",
        help="Imprime el texto íntegro extraído por Apache PDFBox para los PDF indicados.",
    )
    parser.add_argument(
        "--reference-date",
        default=None,
        metavar="AAAA-MM-DD",
        help="Sobrescribe opcionalmente la fecha de referencia tomada de hechos-wellmart.md.",
    )
    args = parser.parse_args()

    ref_str, ref_date = load_reference_date(args.reference_date)
    sql_catalog = load_sql_catalog()

    pol_pdfs = sorted(OUT_POLICIES_DIR.glob("*.pdf")) if OUT_POLICIES_DIR.is_dir() else []
    faq_pdfs = sorted(OUT_FAQS_DIR.glob("*.pdf")) if OUT_FAQS_DIR.is_dir() else []

    errors: list[str] = []

    if args.checkpoint:
        expected_pol_names = {"pol-devo-001.pdf", "pol-devo-002.pdf"}
        expected_faq_names = {"faq-devoluciones.pdf"}
        actual_pol_names = {p.name for p in pol_pdfs}
        actual_faq_names = {p.name for p in faq_pdfs}
        if actual_pol_names != expected_pol_names:
            errors.append(
                f"En punto de control se esperaban políticas {sorted(expected_pol_names)}, encontradas {sorted(actual_pol_names)}."
            )
        if actual_faq_names != expected_faq_names:
            errors.append(
                f"En punto de control se esperaban FAQs {sorted(expected_faq_names)}, encontradas {sorted(actual_faq_names)}."
            )
    else:
        expected_pol_names = {
            f"{pid.lower()}.pdf"
            for pid in (list(CATALOG_52_POLICIES.keys()) + list(TEST_3_POLICIES.keys()))
        }
        expected_faq_names = set(FAQ_FILES_SPEC.keys())
        actual_pol_names = {p.name for p in pol_pdfs}
        actual_faq_names = {p.name for p in faq_pdfs}
        if len(pol_pdfs) != 55 or actual_pol_names != expected_pol_names:
            missing_p = sorted(expected_pol_names - actual_pol_names)
            extra_p = sorted(actual_pol_names - expected_pol_names)
            errors.append(
                f"Deben existir exactamente 55 PDF de políticas (encontrados {len(pol_pdfs)}). Faltantes={missing_p}, sobrantes={extra_p}."
            )
        if len(faq_pdfs) != 5 or actual_faq_names != expected_faq_names:
            missing_f = sorted(expected_faq_names - actual_faq_names)
            extra_f = sorted(actual_faq_names - expected_faq_names)
            errors.append(
                f"Deben existir exactamente 5 PDF de FAQs (encontrados {len(faq_pdfs)}). Faltantes={missing_f}, sobrantes={extra_f}."
            )

    all_pdfs = pol_pdfs + faq_pdfs
    extracted = extract_pdfs_with_pdfbox(all_pdfs)

    for req_print in args.print_extracted:
        target = Path(req_print).resolve()
        if target in extracted:
            print(f"=== TEXTO EXTRAÍDO POR APACHE PDFBOX: {target.name} ===")
            print(extracted[target][0], end="")
            print(f"=== FIN TEXTO EXTRAÍDO: {target.name} ===\n")
        else:
            print(f"Aviso: {req_print} no forma parte de los PDF extraídos.", file=sys.stderr)

    policies_by_id: dict[str, dict] = {}
    for pdf in pol_pdfs:
        text, meta = extracted[pdf]
        parsed = parse_and_validate_policy(
            pdf, text, meta, sql_catalog, ref_str, ref_date, errors
        )
        if parsed:
            pid = parsed["id"]
            if pid in policies_by_id:
                errors.append(f"ID de política duplicado: '{pid}' en {pdf.name} y {policies_by_id[pid]['file']}.")
            else:
                policies_by_id[pid] = parsed

    all_faqs: list[dict] = []
    seen_faq_ids: dict[str, str] = {}
    for pdf in faq_pdfs:
        text, meta = extracted[pdf]
        doc_faqs = parse_and_validate_faq_doc(
            pdf, text, meta, sql_catalog, ref_str, args.checkpoint, errors
        )
        for fq in doc_faqs:
            fid = fq["id"]
            if fid in seen_faq_ids:
                errors.append(f"ID de FAQ duplicado: '{fid}' en {pdf.name} y {seen_faq_ids[fid]}.")
            else:
                seen_faq_ids[fid] = pdf.name
            all_faqs.append(fq)

    validate_cross_references(policies_by_id, all_faqs, sql_catalog, args.checkpoint, errors)

    mode_str = "PUNTO DE CONTROL" if args.checkpoint else "CORPUS COMPLETO"
    fonts_used = sorted(
        {
            re.sub(r"^[A-Z]{6}\+", "", fn.strip())
            for _, meta in extracted.values()
            for fn in meta.get("Fonts", "").split(",")
            if fn.strip()
        }
    )
    print(f"Extractor utilizado: Apache PDFBox 3.0.4 (org.apache.pdfbox.text.PDFTextStripper)")
    print(f"Fecha de referencia (desde hechos-wellmart.md): {ref_str}")
    print(f"Tipografías incrustadas detectadas: {fonts_used}")
    print(f"Modo de verificación: {mode_str}")
    print(
        f"Archivos PDF analizados: {len(pol_pdfs)} políticas, {len(faq_pdfs)} documentos de FAQs ({len(all_faqs)} preguntas individuales)."
    )

    if errors:
        print(f"\nVERIFICACIÓN FALLIDA — {len(errors)} error(es) encontrado(s):")
        for i, err in enumerate(errors, start=1):
            print(f"  {i}. {err}")
        return 1

    print("\nVERIFICACIÓN EXITOSA — 0 errores encontrados. Todos los controles superados.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
