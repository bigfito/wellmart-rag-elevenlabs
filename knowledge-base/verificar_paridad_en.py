#!/usr/bin/env python3
"""
Verifica la paridad 1:1 de FAQs y políticas entre los corpus en español e inglés.

Cobertura:
  1. FAQs: 87 entradas en 5 archivos homólogos por idioma, con identidad de
     faq_id, metadatos, etiquetas, cifras, monedas, referencias y tokens WM-*.
  2. Políticas: 55 documentos y 227 secciones por idioma, con los mismos nombres
     de archivo, policy_id, secciones, metadatos canónicos y estados de vigencia.
  3. Ambos corpus: estructura de parser, campos no vacíos, UTF-8 sin BOM con LF,
     salto final exigido a archivos nuevos/modificados y ausencia de español
     residual en contenido traducible, incluidas subcategorías y títulos.

Utiliza únicamente la biblioteca estándar de Python 3.13.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

KB_DIR = Path(__file__).resolve().parent
ES_DIR = KB_DIR / "fuentes" / "faqs"
EN_DIR = KB_DIR / "fuentes-en" / "faqs"

EXPECTED_FAQS = 87
EXPECTED_FILES = [
    "faq-producto.txt",
    "faq-devoluciones.txt",
    "faq-proceso-de-compra.txt",
    "faq-descuentos.txt",
    "faq-programa-de-fidelidad.txt",
]

FAQ_TAGS = [
    "ID",
    "Categoría",
    "Subcategoría",
    "Intención",
    "Ámbito",
    "Producto",
    "Pregunta",
    "Preguntas alternativas",
    "Respuesta",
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
    "Condiciones",
    "Palabras clave",
    "Fuente",
    "Sensible al tiempo",
    "Última verificación",
    "Estado",
]
TAG_RE = re.compile(r"^(" + "|".join(re.escape(t) for t in sorted(FAQ_TAGS, key=len, reverse=True)) + r"):(?: (.*))?$")

MANDATORY_NONEMPTY = [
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
IDENTITY_TAGS = [
    "ID",
    "Categoría",
    "Intención",
    "Ámbito",
    "Producto",
    "Sensible al tiempo",
    "Última verificación",
    "Estado",
    "Fuente",
]
TRANSLATED_TAGS = [
    "Subcategoría",
    "Pregunta",
    "Preguntas alternativas",
    "Respuesta",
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
    "Condiciones",
    "Palabras clave",
]
OPTIONAL_TAGS = [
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

NUMBER_RE = re.compile(r"\d+(?:\.\d+)?")
CURRENCY_RE = re.compile(r"\b(?:MXN|USD|EUR|COP|CLP|PEN|BRL|ARS)\b")

# Términos protegidos: nombres propios, marcas, códigos y dominios que la
# terminología aprobada (hechos-wellmart.md EN y messages_en.properties)
# conserva en español dentro del texto inglés.
PROTECTED_TERMS = [
    "Verano Botánico",
    "Bálsamo",
    "Lino Limpio",
    "Doble Puntaje de Temporada en Hogar",
    "Doble Puntaje de Temporada",
    "Cuidado corporal",
    "Crema Corporal Seda",
    "Seda",
    "Trío Aromático 3x2",
    "Bruma Perfumada",
    "Difusor de Ambiente",
    "Sachet de Cajón",
    "Vela de Hogar",
    "Gel de Ducha",
    "Loción de Manos",
    "Centro Envíos",
    "Andes Express",
    "Rio Guía",
    "Círculo Aura",
    "Puntos Aura",
    "Punto Aura",
    "Bonos Aura",
    "Bono Aura",
    "Nivel Brisa",
    "Nivel Esencia",
    "Ámbar de Mercado",
    "Luna de Azahar",
    "Marea Salada",
    "Vainilla de Nube",
    "Wellmart Reforma",
    "Wellmart Chapinero",
    "Wellmart Miraflores",
    "Wellmart Providencia",
    "Wellmart Salamanca",
    "Bogotá",
    "BIENVENIDA",
    "NUBES15",
    "TRIO3X2",
    "Fragancia",
    "Hogar",
]
PROTECTED_RE = re.compile(
    r"(?:\S+@wellmart\.example|\S+\.wellmart\.example|WM-[A-Z0-9]+(?:-[A-Z0-9]+)*|POL-[A-Z]+-\d+|FAQ-[A-Z]+-\d+|"
    + "|".join(re.escape(t) for t in sorted(PROTECTED_TERMS, key=len, reverse=True))
    + r")"
)
SPANISH_WORD_RE = re.compile(
    r"\b(?:qué|cuál|cuáles|cómo|cuándo|dónde|puedo|puede|pueden|días|día|naturales|hábiles|año|años|mes|meses|"
    r"devolución|devoluciones|reembolso|reembolsos|tarjeta|tarjetas|regalo|regalos|envío|envíos|gratuito|gratis|"
    r"descuento|descuentos|promocional|promociones|promoción|tienda|tiendas|física|físicas|pedido|pedidos|"
    r"compra|compras|producto|productos|plazo|plazos|sección|Ficha|Condiciones|Respuesta|Pregunta|Detalles|"
    r"Requisitos|Restricciones|Funcionamiento|Procedimiento|Excepciones|Exclusiones|Elegibilidad|Vigencia|"
    r"Pasos|Sensible|Última|verificación|Estado|activo|revisión|obsoleto|Ámbito|Categoría|Subcategoría|"
    r"Intención|Fuente|Palabras|clave|envase|contenido|mostrador|sucursal|sucursales|recoger|recogida|"
    r"preparación|tránsito|entregada|entregado|pagado|pagada|recibido|recibida|enviado|enviada|lista|listo|"
    r"correo|electrónico|teléfono|dirección|país|países|moneda|monedas|fecha|fechas|entrega|entregas|"
    r"cliente|clientes|cuenta|cuentas|membresía|programa|puntos|bono|bonos|nivel|niveles|precio|precios|"
    r"lista|importe|importes|monto|montos|costo|costos|coste|unidad|unidades|artículo|artículos|pieza|piezas|"
    r"línea|líneas|fragancia|crema|bruma|vela|difusor|mecha|cera|piel|baño|ducha|aroma|aromas|"
    r"fragancias|humectante|hidratación|ingredientes|beneficios|descripción|presentación|tamaño|gramaje|"
    r"aplicar|aplica|aplicación|usar|uso|utilizar|comprar|pagar|pago|pagos|cancelar|cancelación|cambiar|"
    r"cambio|cambios|devolver|regresar|solicitar|solicitud|recibir|recibo|comprobante|identificación|"
    r"oficial|vigente|vence|vencimiento|caduca|caducidad|acredita|acreditación|acumular|acumulación|"
    r"canjear|canje|emitir|emisión|reintegrar|restitución|escalar|escalamiento|soporte|atención|operador|"
    r"operadores|guía|prepagada|prepagado|paquetería|domicilio|nacional|extranjero|extranjera|entre|"
    r"desde|hasta|dentro|fuera|antes|después|sobre|bajo|tras|mediante|según|con|sin|por|para|que|como|"
    r"más|menos|muy|ya|entre|cada|todo|toda|todos|todas|otro|otra|otros|otras|mismo|misma|mismos|mismas|"
    r"este|esta|estos|estas|ese|esa|esos|esas|aquel|aquella|cual|cuales|quien|quienes|cuyo|cuya|cuyos|"
    r"cuyas|donde|cuando|mientras|porque|pues|sino|también|tampoco|siempre|nunca|jamás|aquí|allí|ahí|"
    r"ayer|hoy|mañana|ahora|luego|entonces|así|bien|mal|mejor|peor|mayor|menor|nuevo|nueva|nuevos|"
    r"nuevas|viejo|vieja|grande|pequeño|pequeña|largo|larga|corto|corta|alto|alta|bajo|baja|lleno|"
    r"llena|vacío|vacía|abierto|abierta|cerrado|cerrada|limpio|limpia|sucio|sucia|seco|seca|húmedo|"
    r"húmeda|caliente|frío|fría|tibio|tibia|claro|clara|oscuro|oscura|fuerte|débil|rápido|rápida|"
    r"lento|lenta|fácil|difícil|posible|imposible|necesario|necesaria|obligatorio|obligatoria|"
    r"opcional|permitido|permitida|prohibido|prohibida|elegible|excluido|excluida|incluido|incluida|"
    r"único|única|primer|primera|segundo|segunda|tercer|tercera|último|última|siguiente|anterior|"
    r"presente|pasado|futura|futuro|diario|diaria|semanal|mensual|anual|continuo|continua|"
    r"consecutivo|consecutiva|adicional|doble|triple|mitad|parte|partes|resto|restante|"
    r"saldo|saldos|valor|valores|valor|equivalencia|equivalente|tasa|tasas|redondeo|"
    r"redondear|entero|entera|inferior|superior|mínimo|máximo|mínima|máxima|tope|límite|límites|"
    r"umbral|umbrales|tarifa|tarifas|cargo|cargos|cobro|cobros|abono|abonos|retención|retenido|"
    r"retenida|liberación|liberar|preautorización|preautorizado|preautorizada|captura|capturado|"
    r"capturada|autorizado|autorizada|pendiente|rechazado|rechazada|aprobado|aprobada|resuelto|"
    r"resuelta|resolución|investigación|reclamo|reclamación|reporte|reportar|aviso|avisar|notifica|"
    r"notificación|correo|mensaje|mensajes|línea|extensión|horario|horarios|hora|horas|minuto|"
    r"minutos|segundo|segundos|lunes|martes|miércoles|jueves|viernes|sábado|domingo|enero|febrero|"
    r"marzo|abril|mayo|junio|julio|agosto|septiembre|octubre|noviembre|diciembre|primavera|verano|"
    r"otoño|invierno|temporada|colección|colecciones|lanzamiento|lanzamientos|campaña|campañas|"
    r"oferta|ofertas|rebaja|rebajas|liquidación|liquidaciones|descatalogado|agotado|agotada|"
    r"inventario|existencias|disponibilidad|disponible|reservar|reserva|apartar|preventa|"
    r"preventas|vale|vales|cupón|cupones|código|códigos|clave|claves|campo|campos|carrito|cesta|"
    r"perfil|perfiles|registro|registrar|registrado|registrada|inscripción|inscribir|"
    r"alta|baja|cancelar|cancelación|suspender|suspensión|suspensión|cerrar|cierre|eliminar|"
    r"eliminación|borrar|borrado|modificar|modificación|editar|edición|actualizar|actualización|"
    r"corregir|corrección|errores|fallo|fallos|defecto|defectos|defectuoso|defectuosa|"
    r"equivocado|equivocada|daño|daños|dañado|dañada|roto|rota|derramado|derramada|golpe|golpes|"
    r"arañazo|arañazos|mancha|manchas|olor|olores|fuga|fugas|sellado|sellada|precinto|precintos|"
    r"etiqueta|etiquetas|empaque|empaques|embalaje|embalajes|caja|cajas|bolsa|bolsas|sobre|sobres|"
    r"frasco|frascos|botella|botellas|tubo|tubos|lata|latas|bote|botes|tarro|tarros|pote|potes|"
    r"envase|envases|recipiente|recipientes|contenedor|contenedores|vidrio|plástico|cartón|"
    r"aluminio|papel|tela|tejido|madera|cerámica|porcelana|cristal|silicona|goma|caucho|"
    r"algodón|lana|seda|lino|yute|cuero|piel|sintético|sintética|orgánico|orgánica|"
    r"vegetal|químico|química|cosmético|cosmética|dermatológico|dermatológica|"
    r"hipoalergénico|hipoalergénica|alérgeno|alérgenos|alergia|alergias|reacción|reacciones|"
    r"irritación|irritaciones|enrojecimiento|molestia|molestias|picor|picazón|ardor|escozor|"
    r"sarpullido|erupción|inflamación|hinchazón|dolor|dolores|quemadura|quemaduras|herida|"
    r"heridas|lesión|lesiones|corte|cortes|rasguño|rasguños|moretón|moretones|sangrado|"
    r"sangre|pus|infección|infecciones|bacteria|bacterias|virus|hongo|hongos|parásito|"
    r"parásitos|microbio|microbios|gérmen|gérmenes|contaminación|contaminado|contaminada|"
    r"tóxico|tóxica|veneno|venenos|venenoso|venenosa|peligro|peligros|peligroso|peligrosa|"
    r"riesgo|riesgos|seguridad|inseguridad|seguro|segura|inseguro|insegura|protección|"
    r"proteger|protegido|protegida|prevención|prevenir|evitar|evitar|impedir|impedir|"
    r"bloquear|bloqueo|bloqueado|bloqueada|desbloquear|desbloqueo|desbloqueado|desbloqueada|"
    r"mercado|autoridad|empresa|persona|personas|comercial|departamento|miembro|miembros|recompensa|recompensas|"
    r"marca|usuario|usuarios|privacidad|datos|personales|fraude|incidente|acceso|accesibilidad)\b",
    re.IGNORECASE,
)


def fail(errors: list[str], msg: str) -> None:
    errors.append(msg)


def read_clean(path: Path, errors: list[str], require_final_lf: bool = False) -> str:
    raw = path.read_bytes()
    if raw.startswith(b"\xef\xbb\xbf"):
        fail(errors, f"[{path.name}] contiene BOM UTF-8.")
    if b"\r" in raw:
        fail(errors, f"[{path.name}] contiene CR (se exige LF).")
    if require_final_lf and raw and not raw.endswith(b"\n"):
        fail(errors, f"[{path.name}] no termina con salto de línea LF.")
    try:
        return raw.decode("utf-8", errors="strict")
    except UnicodeDecodeError as exc:
        fail(errors, f"[{path.name}] no es UTF-8 válido: {exc}")
        return ""


def parse_file(text: str, lang: str, label: str, errors: list[str]) -> list[dict[str, str]]:
    lines = text.split("\n")
    if lines and lines[-1] == "":
        lines.pop()
    if not lines or not lines[0].startswith("Preguntas frecuentes:"):
        fail(errors, f"[{label}] primera línea inválida: {lines[0] if lines else '(vacío)'}")
    if len(lines) < 2 or lines[1] != f"Idioma: {lang}":
        fail(errors, f"[{label}] segunda línea debe ser 'Idioma: {lang}', encontrado: {lines[1] if len(lines) > 1 else '(vacío)'}")
    blocks: list[list[str]] = []
    current: list[str] = []
    for line in lines[2:]:
        if line.strip() == "":
            if current:
                blocks.append(current)
                current = []
        else:
            current.append(line)
    if current:
        blocks.append(current)
    faqs: list[dict[str, str]] = []
    for block in blocks:
        fields: dict[str, str] = {}
        for line in block:
            m = TAG_RE.match(line)
            if not m:
                fail(errors, f"[{label}] línea sin etiqueta conocida: '{line}'")
                continue
            tag, value = m.group(1), m.group(2) or ""
            if tag in fields:
                fail(errors, f"[{label}] etiqueta duplicada '{tag}' en bloque {fields.get('ID', '?')}")
            fields[tag] = value
        faqs.append(fields)
    return faqs


def strip_protected(text: str) -> str:
    return PROTECTED_RE.sub(" ", text)


def check_spanish_residue(fields: dict[str, str], label: str, errors: list[str]) -> None:
    for tag in TRANSLATED_TAGS:
        value = fields.get(tag)
        if value is None or value == "":
            continue
        cleaned = strip_protected(value)
        if re.search(r"[¿¡áéíóúÁÉÍÓÚñÑ]", cleaned):
            fail(errors, f"[{label}] {tag}: caracteres españoles residuales fuera de términos protegidos: '{value}'")
        m = SPANISH_WORD_RE.search(cleaned)
        if m:
            fail(errors, f"[{label}] {tag}: palabra española residual '{m.group(0)}' en: '{value}'")


def verify_faqs(errors: list[str]) -> tuple[int, int]:
    es_files = sorted(p.name for p in ES_DIR.glob("*.txt")) if ES_DIR.is_dir() else []
    en_files = sorted(p.name for p in EN_DIR.glob("*.txt")) if EN_DIR.is_dir() else []
    if es_files != sorted(EXPECTED_FILES):
        fail(errors, f"Archivos ES inesperados: {es_files}")
    if en_files != sorted(EXPECTED_FILES):
        fail(errors, f"Archivos EN inesperados: {en_files}")

    total_es = total_en = 0
    per_file: list[str] = []
    for name in EXPECTED_FILES:
        es_path, en_path = ES_DIR / name, EN_DIR / name
        if not es_path.is_file() or not en_path.is_file():
            fail(errors, f"Falta par de archivos para {name}")
            continue
        es_text = read_clean(es_path, errors)
        en_text = read_clean(en_path, errors)
        check_faq_title(en_text, f"EN:{name}", errors)
        es_faqs = parse_file(es_text, "es", f"ES:{name}", errors)
        en_faqs = parse_file(en_text, "en", f"EN:{name}", errors)
        compare_multisets(es_text, en_text, f"EN:{name}", errors)
        total_es += len(es_faqs)
        total_en += len(en_faqs)
        per_file.append(f"  {name}: ES={len(es_faqs)} EN={len(en_faqs)}")
        if len(es_faqs) != len(en_faqs):
            fail(errors, f"[{name}] conteo distinto: ES={len(es_faqs)} EN={len(en_faqs)}")
            continue
        for es, en in zip(es_faqs, en_faqs):
            fid = es.get("ID", "?")
            label = f"EN:{name}:{fid}"
            if es.get("ID") != en.get("ID"):
                fail(errors, f"[{name}] orden/ID distinto: ES={es.get('ID')} EN={en.get('ID')}")
                continue
            for tag in IDENTITY_TAGS:
                if es.get(tag, "") != en.get(tag, ""):
                    fail(errors, f"[{label}] {tag} difiere: ES='{es.get(tag, '')}' EN='{en.get(tag, '')}'")
            for tag in MANDATORY_NONEMPTY:
                if not en.get(tag, "").strip():
                    fail(errors, f"[{label}] campo obligatorio vacío: {tag}")
            es_optional = [t for t in OPTIONAL_TAGS if t in es]
            en_optional = [t for t in OPTIONAL_TAGS if t in en]
            if es_optional != en_optional:
                fail(errors, f"[{label}] etiquetas opcionales distintas: ES={es_optional} EN={en_optional}")
            if ("Condiciones" in es) != ("Condiciones" in en):
                fail(errors, f"[{label}] presencia de 'Condiciones' distinta")
            elif "Condiciones" in es and (es["Condiciones"] == "") != (en["Condiciones"] == ""):
                fail(errors, f"[{label}] 'Condiciones' vacío en un solo idioma")
            for tag in OPTIONAL_TAGS:
                if tag in es and tag in en and (es[tag] == "") != (en[tag] == ""):
                    fail(errors, f"[{label}] '{tag}' vacío en un solo idioma")
            es_nums = sorted(NUMBER_RE.findall(" ".join(es.get(t, "") for t in TRANSLATED_TAGS)))
            en_nums = sorted(NUMBER_RE.findall(" ".join(en.get(t, "") for t in TRANSLATED_TAGS)))
            if es_nums != en_nums:
                fail(errors, f"[{label}] cifras distintas: ES={es_nums} EN={en_nums}")
            es_cur = sorted(CURRENCY_RE.findall(" ".join(es.get(t, "") for t in TRANSLATED_TAGS)))
            en_cur = sorted(CURRENCY_RE.findall(" ".join(en.get(t, "") for t in TRANSLATED_TAGS)))
            if es_cur != en_cur:
                fail(errors, f"[{label}] monedas distintas: ES={es_cur} EN={en_cur}")
            check_spanish_residue(en, label, errors)

    if total_es != EXPECTED_FAQS:
        fail(errors, f"Total ES {total_es} != {EXPECTED_FAQS}")
    if total_en != EXPECTED_FAQS:
        fail(errors, f"Total EN {total_en} != {EXPECTED_FAQS}")

    print("Paridad ES↔EN de FAQs (87 esperadas por idioma):")
    for line in per_file:
        print(line)
    print(f"Totales: ES={total_es} EN={total_en}")
    return total_es, total_en

POLICIES_ES_DIR = KB_DIR / "fuentes" / "policies"
POLICIES_EN_DIR = KB_DIR / "fuentes-en" / "policies"
EXPECTED_POLICIES = 55
EXPECTED_POLICY_SECTIONS = 227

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
POLICY_TAG_RE = re.compile(
    r"^(" + "|".join(re.escape(t) for t in sorted(POLICY_HEADER_TAGS, key=len, reverse=True)) + r"):(?: (.*))?$"
)
POLICY_SECTION_RE = re.compile(r"^Sección\s+(\d+)\.\s+(.+)$")
POLICY_REQUIRED = [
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
POLICY_IDENTITY = [
    "ID de política",
    "Tipo",
    "Categoría",
    "Mercado",
    "Canal",
    "Origen de la compra",
    "Categoría de producto",
    "Vigente desde",
    "Vigente hasta",
    "Última verificación",
    "Versión",
    "Sustituye a",
    "Tipo de fuente",
    "Nivel de autoridad",
    "Sensible al tiempo",
    "Requiere escalamiento",
    "Políticas relacionadas",
    "Estado",
]
POLICY_TRANSLATED_HEADERS = ["Nombre", "Subcategoría", "Fuente", "Tipo de cliente"]
WM_TOKEN_RE = re.compile(r"\bWM-[A-Z0-9]+(?:-[A-Z0-9]+)*\b")
CORPUS_REF_RE = re.compile(r"\b(?:POL|FAQ)-[A-Z]{3,4}-\d{3}\b")


def check_spanish_text(value: str, label: str, errors: list[str]) -> None:
    cleaned = strip_protected(value)
    if re.search(r"[¿¡áéíóúÁÉÍÓÚñÑ]", cleaned):
        fail(errors, f"[{label}] caracteres españoles residuales fuera de términos protegidos: '{value}'")
    match = SPANISH_WORD_RE.search(cleaned)
    if match:
        fail(errors, f"[{label}] palabra española residual '{match.group(0)}' en: '{value}'")


def check_faq_title(text: str, label: str, errors: list[str]) -> None:
    first_line = text.split("\n", 1)[0] if text else ""
    if ":" not in first_line:
        return
    title = first_line.split(":", 1)[1].strip()
    if title:
        check_spanish_text(title, f"{label} línea de título", errors)


def parse_policy(text: str, lang: str, label: str, errors: list[str]) -> dict[str, object]:
    lines = text.split("\n")
    if lines and lines[-1] == "":
        lines.pop()
    headers: dict[str, str] = {}
    sections: list[dict[str, object]] = []
    current: dict[str, object] | None = None
    for line in lines:
        section_match = POLICY_SECTION_RE.match(line)
        if section_match:
            current = {
                "number": int(section_match.group(1)),
                "title": section_match.group(2).strip(),
                "lines": [],
            }
            sections.append(current)
            continue
        if current is None:
            if not line.strip():
                continue
            tag_match = POLICY_TAG_RE.match(line)
            if not tag_match:
                fail(errors, f"[{label}] línea de encabezado sin etiqueta conocida: '{line}'")
                continue
            tag, value = tag_match.group(1), tag_match.group(2) or ""
            if tag in headers:
                fail(errors, f"[{label}] etiqueta duplicada: {tag}")
            headers[tag] = value
        elif line.strip():
            current["lines"].append(line.strip())
    if headers.get("Idioma") != lang:
        fail(errors, f"[{label}] encabezado 'Idioma' debe ser '{lang}'")
    for tag in POLICY_REQUIRED:
        if not headers.get(tag, "").strip():
            fail(errors, f"[{label}] campo obligatorio vacío o ausente: {tag}")
    for section in sections:
        section["text"] = " ".join(section["lines"]).strip()
        if not section["text"]:
            fail(errors, f"[{label}] sección {section['number']} vacía")
    return {"headers": headers, "sections": sections}


def compare_multisets(es_text: str, en_text: str, label: str, errors: list[str]) -> None:
    checks = [
        ("cifras", NUMBER_RE),
        ("monedas", CURRENCY_RE),
        ("referencias POL/FAQ", CORPUS_REF_RE),
        ("tokens WM", WM_TOKEN_RE),
    ]
    for description, pattern in checks:
        es_values = sorted(pattern.findall(es_text))
        en_values = sorted(pattern.findall(en_text))
        if es_values != en_values:
            fail(errors, f"[{label}] {description} distintas: ES={es_values} EN={en_values}")


def check_policy_spanish_residue(policy: dict[str, object], label: str, errors: list[str]) -> None:
    headers = policy["headers"]
    for tag in POLICY_TRANSLATED_HEADERS:
        value = headers.get(tag, "")
        if value:
            check_spanish_text(value, f"{label} {tag}", errors)
    for section in policy["sections"]:
        check_spanish_text(section["title"], f"{label} sección {section['number']} título", errors)
        check_spanish_text(section["text"], f"{label} sección {section['number']} contenido", errors)


def verify_policies(errors: list[str]) -> tuple[int, int, int, int]:
    es_files = sorted(p.name for p in POLICIES_ES_DIR.glob("pol-*.txt")) if POLICIES_ES_DIR.is_dir() else []
    en_files = sorted(p.name for p in POLICIES_EN_DIR.glob("pol-*.txt")) if POLICIES_EN_DIR.is_dir() else []
    if len(es_files) != EXPECTED_POLICIES:
        fail(errors, f"Conteo de archivos ES {len(es_files)} != {EXPECTED_POLICIES}")
    if len(en_files) != EXPECTED_POLICIES:
        fail(errors, f"Conteo de archivos EN {len(en_files)} != {EXPECTED_POLICIES}")
    if es_files != en_files:
        fail(errors, f"Nombres de archivo distintos: solo ES={sorted(set(es_files) - set(en_files))}; solo EN={sorted(set(en_files) - set(es_files))}")

    total_es = total_en = sections_es = sections_en = 0
    per_file: list[str] = []
    for name in es_files:
        if name not in en_files:
            continue
        es_path, en_path = POLICIES_ES_DIR / name, POLICIES_EN_DIR / name
        es_text = read_clean(es_path, errors, require_final_lf=True)
        en_text = read_clean(en_path, errors, require_final_lf=True)
        es_policy = parse_policy(es_text, "es", f"ES:{name}", errors)
        en_policy = parse_policy(en_text, "en", f"EN:{name}", errors)
        es_headers, en_headers = es_policy["headers"], en_policy["headers"]
        es_sections, en_sections = es_policy["sections"], en_policy["sections"]
        policy_id = es_headers.get("ID de política", "?")
        label = f"EN:{name}:{policy_id}"
        total_es += 1
        total_en += 1
        sections_es += len(es_sections)
        sections_en += len(en_sections)
        per_file.append(f"  {name}: ES={len(es_sections)} EN={len(en_sections)}")

        if list(es_headers) != list(en_headers):
            fail(errors, f"[{label}] etiquetas u orden distintos: ES={list(es_headers)} EN={list(en_headers)}")
        for tag in POLICY_IDENTITY:
            if es_headers.get(tag, "") != en_headers.get(tag, ""):
                fail(errors, f"[{label}] {tag} difiere: ES='{es_headers.get(tag, '')}' EN='{en_headers.get(tag, '')}'")
        es_numbers = [section["number"] for section in es_sections]
        en_numbers = [section["number"] for section in en_sections]
        if es_numbers != en_numbers:
            fail(errors, f"[{label}] secciones distintas: ES={es_numbers} EN={en_numbers}")
        compare_multisets(es_text, en_text, label, errors)
        check_policy_spanish_residue(en_policy, label, errors)

    if sections_es != EXPECTED_POLICY_SECTIONS:
        fail(errors, f"Secciones ES {sections_es} != {EXPECTED_POLICY_SECTIONS}")
    if sections_en != EXPECTED_POLICY_SECTIONS:
        fail(errors, f"Secciones EN {sections_en} != {EXPECTED_POLICY_SECTIONS}")

    print("\nParidad ES↔EN de políticas (55 documentos y 227 secciones esperados por idioma):")
    for line in per_file:
        print(line)
    print(f"Políticas: ES={total_es} EN={total_en}; secciones: ES={sections_es} EN={sections_en}")
    return total_es, total_en, sections_es, sections_en


def main() -> int:
    errors: list[str] = []
    faqs_es, faqs_en = verify_faqs(errors)
    policies_es, policies_en, sections_es, sections_en = verify_policies(errors)
    if errors:
        print(f"\n{len(errors)} errores:")
        for error in errors:
            print(f"  - {error}")
        return 1
    print(
        f"\n{faqs_es}/{faqs_en} FAQs OK; {policies_es}/{policies_en} políticas y "
        f"{sections_es}/{sections_en} secciones OK, 0 errores."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
