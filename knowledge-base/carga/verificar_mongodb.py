#!/usr/bin/env python3
"""
Verificador integral de la base de conocimiento de Wellmart ROC en MongoDB.

IMPORTANTE:
- Lee los datos almacenados directamente desde MongoDB (base wellmart, colecciones faq y policy).
- NUNCA lee los archivos intermedios de knowledge-base/.carga/.
- Vuelve a leer los TXT originales de fuentes/ y fuentes-en/ por separado.
- Carga data-models/mongodb-model/02-consultas-busqueda.js en mongosh y usa sus funciones
  busquedaTexto, busquedaSemantica y busquedaHibrida sin reescribir ninguna consulta.
- Ejecuta las comprobaciones obligatorias de la a) a la k) y termina con código != 0 si alguna falla.
"""

from __future__ import annotations

import argparse
import json
import sys
import tempfile
import unicodedata
from pathlib import Path

from cargar_base_conocimiento import ejecutar_carga_completa
from extractor_pdf import CARGA_DIR, PROJECT_ROOT, extraer_fuentes, id_fisico
from mongosh_runner import ejecutar_mongosh, validar_destino
from preparar_documentos import embed_queries, proveedor_de_vectores

SCRIPT_BUSQUEDAS_JS = PROJECT_ROOT / "data-models" / "mongodb-model" / "02-consultas-busqueda.js"
SCRIPT_VERIF_JS = CARGA_DIR / "verificar_mongodb.js"
CONTAINER_VERIF_DIR = "/tmp/wellmart_verif"

FAQ_ARCHIVO_CATEGORIA = {
    "faq-producto.txt": "product",
    "faq-proceso-de-compra.txt": "purchase",
    "faq-devoluciones.txt": "returns",
    "faq-descuentos.txt": "discounts",
    "faq-programa-de-fidelidad.txt": "loyalty",
}

PREGUNTAS_PRUEBA: list[tuple[int, str, list[str]]] = [
    (1, "¿cuántos días tengo para regresar algo que ya no quiero?", ["FAQ-DEVO-001", "POL-DEVO-001"]),
    (2, "me cobraron el flete, ¿me lo regresan si mando de vuelta el paquete?", ["FAQ-DEVO-009"]),
    (3, "quiero pagar una parte con mi monedero de regalo y lo demás con mi plástico", ["FAQ-COMP-006", "POL-PAGO-001"]),
    (4, "la mensajería marca que ya me lo dejaron pero yo no tengo nada", ["POL-ENVI-004"]),
    (5, "tengo un cupón de bienvenida, ¿en qué artículos me sirve?", ["FAQ-DESC-002", "POL-PROM-002"]),
    (6, "¿qué aroma tiene la crema de flor de naranjo?", ["FAQ-PROD-003"]),
    (7, "quiero que borren toda mi información personal de sus sistemas", ["POL-PRIV-003"]),
    (8, "si compro tres lociones, ¿una me sale gratis?", ["POL-PROM-003", "FAQ-DESC"]),
    (9, "the courier lost my parcel, what are my options?", ["POL-ENVI-004"]),
    (10, "¿puedo cancelar mi compra si ya la están empacando?", ["POL-PEDI-002", "FAQ-COMP"]),
]

PREGUNTAS_EN = [
    "How many days do I have to return something I no longer want?",
    "Do I get my shipping fee back if I send the package back?",
    "Can I pay with a gift card and put the rest on my credit card?",
    "The carrier says delivered but I haven’t received anything.",
    "Which products qualify for my welcome coupon?",
    "What does the orange blossom cream smell like?",
    "I want all my personal data deleted.",
    "If I buy three lotions, do I get one free?",
    "The courier lost my parcel. What are my options?",
    "Can I cancel an order that’s already being packed?",
]

MUESTRAS_FIDELIDAD_FAQ = [
    ("FAQ-PROD-003", "product"),
    ("FAQ-COMP-006", "purchase"),
    ("FAQ-DEVO-009", "returns"),
    ("FAQ-DESC-002", "discounts"),
    ("FAQ-FIDE-004", "loyalty"),
]

MUESTRAS_FIDELIDAD_POLICY = [
    ("POL-DEVO-002#5", "returns"),
    ("POL-ENVI-001#3", "shipping"),
    ("POL-PAGO-001#4", "payments"),
    ("POL-PROM-002#2", "discounts"),
    ("POL-PRIV-003#2", "privacy"),
]

NO_VIGENTES_FAQS_ESPERADAS = {
    "FAQ-DESC-016": "obsoleto",
    "FAQ-FIDE-016": "revisión",
}

NO_VIGENTES_POLICIES_ESPERADAS = {
    "POL-DEVO-011": "superseded",
    "POL-ENVI-006": "under_review",
    "POL-PROM-006": "expired",
}


def consultar_estado_mongodb(entrada_payload: dict) -> dict:
    """Ejecuta verificar_mongodb.js dentro del contenedor mongod y devuelve su JSON de salida."""
    temp_dir = Path(tempfile.mkdtemp(prefix="wellmart_verif_host_"))
    entrada_local = temp_dir / "entrada_verificacion.json"
    salida_local = temp_dir / "salida_verificacion.json"
    entrada_local.write_text(json.dumps(entrada_payload, ensure_ascii=False), encoding="utf-8")

    try:
        out = ejecutar_mongosh(
            [SCRIPT_BUSQUEDAS_JS, SCRIPT_VERIF_JS, entrada_local],
            "verificar_mongodb.js",
            CONTAINER_VERIF_DIR,
            "ejecutar verificar_mongodb.js",
            recuperar={"salida_verificacion.json": salida_local},
        )
        if "OK_VERIFICACION_MONGOSH" not in out:
            raise RuntimeError(f"verificar_mongodb.js no finalizó correctamente:\n{out}")
        estado = json.loads(salida_local.read_text(encoding="utf-8"))
        modo = "atlas_autoembed" if proveedor_de_vectores() == "atlas_autoembed" else "local"
        if estado["database"] != validar_destino() or estado["vector_mode"] != modo:
            raise RuntimeError("La verificación devolvió otra base o modo vectorial.")
        if estado.get("locale") != entrada_payload["locale"]:
            raise RuntimeError("La verificación devolvió otro idioma.")
        return estado
    finally:
        entrada_local.unlink(missing_ok=True)
        salida_local.unlink(missing_ok=True)
        try:
            temp_dir.rmdir()
        except OSError:
            pass


def _es_acierto(resultados_col: dict[str, list[dict]], prefijos_esperados: list[str]) -> bool:
    ids = [r["_id"] for r in resultados_col.get("faq", [])] + [
        r["_id"] for r in resultados_col.get("policy", [])
    ]
    return any(any(doc_id.startswith(pref) for pref in prefijos_esperados) for doc_id in ids)


def preparar_sondas(fuente_faq_by_id: dict, fuente_policies: list[dict], atlas: bool, idioma: str = "es") -> tuple[dict, float]:
    """Prepara consultas sin prefijos ni vectores locales cuando Atlas gestiona el índice."""
    sondas_def: list[tuple[str, str, str]] = []
    for fid in sorted(NO_VIGENTES_FAQS_ESPERADAS):
        sondas_def.append((id_fisico(fid, idioma), "faq", str(fuente_faq_by_id[fid]["content"])))
    for pid in sorted(NO_VIGENTES_POLICIES_ESPERADAS):
        secciones_pol = [d for d in fuente_policies if d["metadata"]["policy_id"] == pid]
        for sdoc in secciones_pol:
            sondas_def.append((str(sdoc["_id"]), "policy", str(sdoc["content"])))

    preguntas = [
        {"numero": num, "pregunta": unicodedata.normalize("NFC", PREGUNTAS_EN[num - 1] if idioma == "en" else preg), "esperados": esp}
        for num, preg, esp in PREGUNTAS_PRUEBA
    ]
    sondas = [
        {"objetivo": obj, "coleccion": col, "consulta": unicodedata.normalize("NFC", cons)}
        for obj, col, cons in sondas_def
    ]
    segundos = 0.0
    if not atlas:
        textos = [p["pregunta"] for p in preguntas] + [s["consulta"] for s in sondas]
        vectores, segundos = embed_queries(textos)
        for item, vector in zip(preguntas + sondas, vectores, strict=True):
            item["vector"] = vector
    return {"locale": idioma, "preguntas": preguntas, "sondas_no_vigentes": sondas}, segundos


def auditar_vectores(estado1: dict, atlas: bool) -> list[str]:
    """Comprueba el contrato vectorial manual o administrado de ambas colecciones."""
    errores = []
    for col in ("faq", "policy"):
        if not any(
            i["name"] == f"{col}_vector_index" and i["collection"] == col
            and any(f.get("type") == "filter" and f.get("path") == "metadata.locale" for f in i.get("fields", []))
            for i in estado1["indices"]
        ):
            errores.append(f"[b] Falta filtro vectorial metadata.locale en {col}.")
    if atlas:
        for col in ("faq", "policy"):
            if estado1["vectores"][col]["vectores_manuales"] != 0:
                errores.append(f"[b] Hay vectores manuales en {col}.")
            nombre = f"{col}_vector_index"
            if not any(
                i["collection"] == col and i["name"] == nombre and i["type"] == "vectorSearch"
                and i["status"] == "READY" and i["queryable"] is True
                and any(
                    campo.get("type") == "autoEmbed" and campo.get("path") == "content"
                    and campo.get("model") == "voyage-4" and campo.get("modality") == "text"
                    for campo in i.get("fields", [])
                )
                for i in estado1["indices"]
            ):
                errores.append(f"[b] {nombre} requiere autoEmbed de texto sobre content con voyage-4 y estado consultable.")
        print(f"[b] Sin vectores manuales e índices autoEmbed de Atlas -> {'FALLO' if errores else 'OK'}")
        return errores

    vf = estado1["vectores"]["faq"]
    vp = estado1["vectores"]["policy"]
    if vf["errores_tipo_o_tamano"] or vf["fuera_de_norma"]:
        errores.append(f"[b] Vectores inválidos en faq: {vf}")
    if vp["errores_tipo_o_tamano"] or vp["fuera_de_norma"]:
        errores.append(f"[b] Vectores inválidos en policy: {vp}")

    print(
        f"[b] Vectores (1024 BSON double): "
        f"faq norma=[{vf['min_norma']:.6f}, {vf['max_norma']:.6f}], "
        f"policy norma=[{vp['min_norma']:.6f}, {vp['max_norma']:.6f}] -> "
        f"{'OK' if not (vf['errores_tipo_o_tamano'] or vf['fuera_de_norma'] or vp['errores_tipo_o_tamano'] or vp['fuera_de_norma']) else 'FALLO'}"
    )
    return errores


def por_id_publico(docs: list[dict], idioma: str) -> dict:
    """Valida la clave física antes de contrastar referencias sin sufijo."""
    salida = {}
    for doc in docs:
        m = doc["metadata"]
        clave = m["faq_id"] if "faq_id" in m else f"{m['policy_id']}#{m['section_number']}"
        if m["locale"] != idioma or doc["_id"] != id_fisico(clave, idioma) or clave in salida:
            raise ValueError(f"Documento duplicado o incompatible con {idioma}: {doc['_id']}")
        salida[clave] = doc
    return salida


def main() -> int:
    parser = argparse.ArgumentParser(description="Verifica la carga de Wellmart ROC en MongoDB.")
    parser.add_argument(
        "--skip-repeat",
        action="store_true",
        help="Omite la segunda ejecución de carga de la comprobación j).",
    )
    parser.add_argument(
        "--json-report",
        type=Path,
        default=None,
        help="Ruta opcional donde guardar el reporte detallado en JSON.",
    )
    args = parser.parse_args()
    try:
        base = validar_destino()
    except ValueError as exc:
        parser.error(str(exc))
    atlas = proveedor_de_vectores() == "atlas_autoembed"
    if atlas and base != "wellmart_prueba" and not args.skip_repeat:
        parser.error("Usa --skip-repeat en wellmart. Atlas solo permite [j] en wellmart_prueba.")

    informes = {}
    estados = {}
    errores = []
    for idioma in ("es", "en"):
        informe, estado, entrada = verificar_idioma(base, idioma, atlas)
        informes[idioma] = informe
        estados[idioma] = (estado, entrada)
        errores.extend(f"[{idioma}] {error}" for error in informe["errores"])

    # Una única recarga bilingüe, solo después de validar ambas mitades.
    repetir = not args.skip_repeat and not errores
    if repetir:
        ejecutar_carga_completa(verbose=False)
        for idioma, (antes, entrada) in estados.items():
            despues = consultar_estado_mongodb(entrada)
            errores.extend(auditar_vectores(despues, atlas))
            for campo in ("totales", "conteos", "documentos"):
                if antes[campo] != despues[campo]:
                    errores.append(f"[j] La recarga modificó {campo} en {idioma}.")
        print("[j] Repetibilidad de los 628 documentos:", "FALLO" if errores else "OK")
    else:
        print("[j] Repetibilidad omitida por opción explícita o error previo.")

    if args.json_report:
        args.json_report.parent.mkdir(parents=True, exist_ok=True)
        reporte = {
            "database": base, "vector_mode": estados["es"][0]["vector_mode"],
            "totales": estados["es"][0]["totales"], "por_idioma": informes,
            "repetibilidad": {"ejecutada": repetir, "ok": not errores if repetir else None},
            "errores": errores,
        }
        args.json_report.write_text(json.dumps(reporte, ensure_ascii=False, indent=2) + "\n",
                                    encoding="utf-8", newline="\n")
    for error in errores:
        print(f"  - {error}")
    print("RESULTADO FINAL:", "FALLÓ" if errores else "TODAS LAS COMPROBACIONES OBLIGATORIAS SUPERADAS.")
    return int(bool(errores))


def verificar_idioma(base: str, idioma: str, atlas: bool) -> tuple[dict, dict, dict]:
    errores: list[str] = []
    fuente_faqs, fuente_policies, faq_counts_por_archivo, policy_counts_by_id = extraer_fuentes(idioma)
    fuente_faq_by_id = por_id_publico(fuente_faqs, idioma)
    fuente_pol_by_id = por_id_publico(fuente_policies, idioma)
    if len(faq_counts_por_archivo) != 5 or len(policy_counts_by_id) != 55:
        errores.append(f"Corpus incompleto en {idioma}")

    # 2. Preparar las preguntas y las sondas de documentos no vigentes.
    entrada_payload, t_vec_queries = preparar_sondas(fuente_faq_by_id, fuente_policies, atlas, idioma)

    # 3. Consultar MongoDB
    estado1 = consultar_estado_mongodb(entrada_payload)

    print("======================================================================")
    print(f"VERIFICACIÓN DE LA BASE DE CONOCIMIENTO EN MONGODB (base: {base}, idioma: {idioma})")
    print("======================================================================")

    # ------------------------------------------------------------------
    # a) Conteos
    # ------------------------------------------------------------------
    if estado1["totales"] != {"faq": 174, "policy": 454}:
        errores.append(f"[a] Conteos bilingües incorrectos: {estado1['totales']}")
    c = estado1["conteos"]
    total_faq = c["total_faq"]
    total_pol = c["total_policy"]
    activos_faq = c["estados_faq"].get("activo", 0)
    activos_pol = c["estados_policy"].get("active", 0)

    if total_faq != 87:
        errores.append(f"[a] Se esperaban 87 documentos en faq, encontrados {total_faq}.")
    if total_pol != 227:
        errores.append(f"[a] Se esperaban 227 documentos en policy, encontrados {total_pol}.")
    if activos_faq != 85:
        errores.append(f"[a] Se esperaban 85 FAQs en estado 'activo', encontradas {activos_faq}.")
    if activos_pol != 215:
        errores.append(f"[a] Se esperaban 215 secciones en estado 'active', encontradas {activos_pol}.")

    expected_faq_by_cat = {
        FAQ_ARCHIVO_CATEGORIA[fuente_name]: cnt for fuente_name, cnt in faq_counts_por_archivo.items()
    }
    if c["faq_por_categoria"] != expected_faq_by_cat:
        errores.append(
            f"[a] Conteo de FAQs por TXT/categoría no coincide con los TXT: "
            f"MongoDB={c['faq_por_categoria']} vs TXT={expected_faq_by_cat}"
        )
    if c["secciones_por_politica"] != policy_counts_by_id:
        errores.append(
            "[a] Conteo de secciones por política en MongoDB no coincide con los 55 TXT."
        )

    print(
        f"[a] Conteos: faq={total_faq} (estados={c['estados_faq']}), "
        f"policy={total_pol} de {len(c['secciones_por_politica'])} políticas (estados={c['estados_policy']}). "
        f"Coincidencia con 5 TXT de FAQs y 55 TXT de políticas: "
        f"{'OK' if c['faq_por_categoria'] == expected_faq_by_cat and c['secciones_por_politica'] == policy_counts_by_id else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # b) Vectores
    # ------------------------------------------------------------------
    errores.extend(auditar_vectores(estado1, atlas))

    # ------------------------------------------------------------------
    # c) Tipos y ausencia de opcionales vacíos o null
    # ------------------------------------------------------------------
    tc = estado1["tipos_y_campos"]
    if (
        tc["errores_bson_faq"]
        or tc["errores_bson_policy"]
        or tc["problemas_campos_faq"]
        or tc["problemas_campos_policy"]
    ):
        errores.append(f"[c] Errores de tipos BSON o campos vacíos/extra: {tc}")

    print(
        f"[c] Tipos BSON (NumberInt en version/authority_level/section_number, bool en sí/no) y "
        f"ausencia de opcionales vacíos/null/[]: "
        f"errores_faq={len(tc['errores_bson_faq']) + len(tc['problemas_campos_faq'])}, "
        f"errores_policy={len(tc['errores_bson_policy']) + len(tc['problemas_campos_policy'])} -> "
        f"{'OK' if not any(tc.values()) else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # d) Relaciones bidireccionales source_refs <-> related_faq_ids
    # ------------------------------------------------------------------
    mongo_faqs = por_id_publico(estado1["documentos"]["faq"], idioma)
    mongo_pols = por_id_publico(estado1["documentos"]["policy"], idioma)

    total_refs_politica = 0
    inversa_esperada: dict[str, list[str]] = {}
    errores_rel: list[str] = []

    for fid, fdoc in mongo_faqs.items():
        for ref in fdoc["metadata"].get("source_refs", []):
            if "#" in ref:
                total_refs_politica += 1
                if ref not in mongo_pols:
                    errores_rel.append(f"FAQ {fid} cita sección inexistente en policy: {ref}")
                inversa_esperada.setdefault(ref, []).append(fid)

    secciones_con_related = 0
    total_related_links = 0
    for pid, pdoc in mongo_pols.items():
        actual_rel = pdoc["metadata"].get("related_faq_ids", [])
        if "related_faq_ids" in pdoc["metadata"]:
            secciones_con_related += 1
            total_related_links += len(actual_rel)
            for fid in actual_rel:
                if fid not in mongo_faqs:
                    errores_rel.append(f"Policy {pid} referencia FAQ inexistente en related_faq_ids: {fid}")
        esperado_rel = sorted(set(inversa_esperada.get(pid, [])))
        if actual_rel != esperado_rel:
            errores_rel.append(
                f"Desajuste bidireccional en {pid}: MongoDB related_faq_ids={actual_rel} vs esperado={esperado_rel}"
            )

    if errores_rel:
        errores.extend(f"[d] {e}" for e in errores_rel)

    print(
        f"[d] Relaciones: {total_refs_politica} citas con '#' verificadas hacia policy; "
        f"{secciones_con_related}/227 secciones con related_faq_ids ({total_related_links} vínculos inversos); "
        f"simetría bidireccional: {'OK' if not errores_rel else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # e) Fidelidad frente a los TXT (5 FAQs y 5 secciones de categorías distintas + corpus completo)
    # ------------------------------------------------------------------
    errores_fid: list[str] = []
    cats_faq_vistas: set[str] = set()
    for fid, expected_cat in MUESTRAS_FIDELIDAD_FAQ:
        cats_faq_vistas.add(expected_cat)
        m_doc = mongo_faqs.get(fid)
        p_doc = fuente_faq_by_id.get(fid)
        if not m_doc or not p_doc:
            errores_fid.append(f"Muestra FAQ {fid} ausente.")
            continue
        if m_doc["metadata"].get("category") != expected_cat:
            errores_fid.append(f"Muestra FAQ {fid} no pertenece a categoría {expected_cat}.")
        if m_doc["content"] != p_doc["content"] or m_doc["metadata"] != p_doc["metadata"]:
            errores_fid.append(f"Muestra FAQ {fid} difiere del texto/metadatos extraídos del TXT.")

    cats_pol_vistas: set[str] = set()
    for pid, expected_cat in MUESTRAS_FIDELIDAD_POLICY:
        cats_pol_vistas.add(expected_cat)
        m_doc = mongo_pols.get(pid)
        p_doc = fuente_pol_by_id.get(pid)
        if not m_doc or not p_doc:
            errores_fid.append(f"Muestra Policy {pid} ausente.")
            continue
        if m_doc["metadata"].get("category") != expected_cat:
            errores_fid.append(f"Muestra Policy {pid} no pertenece a categoría {expected_cat}.")
        if m_doc["content"] != p_doc["content"] or m_doc["metadata"] != p_doc["metadata"]:
            errores_fid.append(f"Muestra Policy {pid} difiere del texto/metadatos extraídos del TXT.")

    if len(cats_faq_vistas) != 5 or len(cats_pol_vistas) != 5:
        errores_fid.append("Las muestras de fidelidad deben cubrir 5 categorías distintas en faq y 5 en policy.")

    # Verificación adicional exhaustiva sobre los 87 + 227 documentos
    for fid, p_doc in fuente_faq_by_id.items():
        m_doc = mongo_faqs.get(fid)
        if not m_doc or m_doc["content"] != p_doc["content"] or m_doc["metadata"] != p_doc["metadata"]:
            errores_fid.append(f"Diferencia frente al TXT en FAQ {fid}.")
    for pid, p_doc in fuente_pol_by_id.items():
        m_doc = mongo_pols.get(pid)
        if not m_doc or m_doc["content"] != p_doc["content"] or m_doc["metadata"] != p_doc["metadata"]:
            errores_fid.append(f"Diferencia frente al TXT en sección {pid}.")

    if errores_fid:
        errores.extend(f"[e] {e}" for e in errores_fid)

    print(
        f"[e] Fidelidad TXT -> MongoDB: 5 FAQs ({', '.join(x[0] for x in MUESTRAS_FIDELIDAD_FAQ)}) y "
        f"5 secciones ({', '.join(x[0] for x in MUESTRAS_FIDELIDAD_POLICY)}) de categorías distintas "
        f"(más verificación íntegra de 87/87 FAQs y 227/227 secciones): {'OK' if not errores_fid else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # f) Índices de búsqueda
    # ------------------------------------------------------------------
    indices = estado1["indices"]
    nombres_esperados = {
        ("faq", "faq_vector_index", "vectorSearch"),
        ("faq", "faq_search_index", "search"),
        ("policy", "policy_vector_index", "vectorSearch"),
        ("policy", "policy_search_index", "search"),
    }
    encontrados_listos = {
        (i["collection"], i["name"], i["type"])
        for i in indices
        if i["queryable"] is True and i["status"] == "READY"
    }
    for indice in indices:
        col = indice["collection"]
        if indice["name"] != f"{col}_search_index":
            continue
        campos = (indice.get("mappings") or {}).get("fields", {})
        meta = campos.get("metadata", {}).get("fields", {})
        if meta.get("locale", {}).get("type") != "token":
            errores.append(f"[f] {col} sin token de idioma.")
        rutas = ("question", "alt_questions", "answer", "keywords", "conditions") if col == "faq" else (
            "policy_name", "section_title")
        for ruta in ("content", *rutas):
            campo = (campos if ruta == "content" else meta).get(ruta, {})
            if (campo.get("analyzer") != "lucene.spanish"
                    or campo.get("multi", {}).get("en", {}).get("analyzer") != "lucene.english"):
                errores.append(f"[f] Analizadores incompletos en {col}.{ruta}.")
    if not nombres_esperados.issubset(encontrados_listos):
        errores.append(
            f"[f] Los 4 índices de búsqueda no están todos READY y queryable: {indices}"
        )

    print(
        f"[f] Índices de búsqueda consultables (READY & queryable=true): "
        f"{len(encontrados_listos)}/4 -> {'OK' if nombres_esperados.issubset(encontrados_listos) else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # g) Las 10 preguntas de prueba
    # ------------------------------------------------------------------
    aciertos_texto = 0
    aciertos_semantica = 0
    aciertos_hibrida = 0

    print("\n--- Detalle de las 10 preguntas de prueba (top 3 en faq y en policy) ---")
    for r in estado1["busquedas_10"]:
        ok_txt = _es_acierto(r["texto"], r["esperados"])
        ok_sem = _es_acierto(r["semantica"], r["esperados"])
        ok_hib = _es_acierto(r["hibrida"], r["esperados"])
        aciertos_texto += int(ok_txt)
        aciertos_semantica += int(ok_sem)
        aciertos_hibrida += int(ok_hib)
        r["acierto_texto"] = ok_txt
        r["acierto_semantica"] = ok_sem
        r["acierto_hibrida"] = ok_hib

        fmt_side = lambda d: f"faq={[x['_id'] for x in d['faq']]} | policy={[x['_id'] for x in d['policy']]}"
        print(f"  Q{r['numero']:02d} (esperado {r['esperados']}): {r['pregunta']}")
        print(f"      Texto     [{'ACIERTO' if ok_txt else 'FALLO  '}]: {fmt_side(r['texto'])}")
        print(f"      Semántica [{'ACIERTO' if ok_sem else 'FALLO  '}]: {fmt_side(r['semantica'])}")
        print(f"      Híbrida   [{'ACIERTO' if ok_hib else 'FALLO  '}]: {fmt_side(r['hibrida'])}")

    if aciertos_semantica < 9:
        errores.append(
            f"[g] Búsqueda semántica obtuvo {aciertos_semantica}/10 aciertos (mínimo requerido: 9/10)."
        )
    if aciertos_hibrida < 9:
        errores.append(
            f"[g] Búsqueda híbrida obtuvo {aciertos_hibrida}/10 aciertos (mínimo requerido: 9/10)."
        )

    print(
        f"\n[g] Búsqueda (10 preguntas): Texto={aciertos_texto}/10 (sin umbral), "
        f"Semántica={aciertos_semantica}/10 (umbral >=9), "
        f"Híbrida={aciertos_hibrida}/10 (umbral >=9) -> "
        f"{'OK' if aciertos_semantica >= 9 and aciertos_hibrida >= 9 else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # h) Búsqueda exacta
    # ------------------------------------------------------------------
    ex_bienvenida = estado1["busqueda_exacta"]["bienvenida_faq"]
    ex_pol_devo = estado1["busqueda_exacta"]["pol_devo_002_policy"]

    ids_bienvenida = [x["_id"] for x in ex_bienvenida]
    ids_pol_devo = [x["_id"] for x in ex_pol_devo]

    ok_h1 = id_fisico("FAQ-DESC-002", idioma) in ids_bienvenida[:3]
    ok_h2 = len(ids_pol_devo) > 0 and ids_pol_devo[0].startswith("POL-DEVO-002#")
    if not ok_h1:
        errores.append(
            f"[h] busquedaTexto('BIENVENIDA') en faq no devolvió FAQ-DESC-002 en el top 3: {ids_bienvenida}"
        )
    if not ok_h2:
        errores.append(
            f"[h] busquedaTexto('POL-DEVO-002') en policy no devolvió una sección de POL-DEVO-002 en 1er lugar: {ids_pol_devo}"
        )

    print(
        f"[h] Búsqueda exacta: 'BIENVENIDA' top3 faq={ids_bienvenida} | "
        f"'POL-DEVO-002' top3 policy={ids_pol_devo} -> {'OK' if ok_h1 and ok_h2 else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # i) Vigencia
    # ------------------------------------------------------------------
    errores_vig: list[str] = []

    # 1) Ningún resultado de g) ni de h) puede ser no vigente
    for r in estado1["busquedas_10"]:
        for modo in ("texto", "semantica", "hibrida"):
            for x in r[modo]["faq"]:
                if x["status"] != "activo":
                    errores_vig.append(f"Q{r['numero']} ({modo} faq) devolvió no vigente: {x}")
            for x in r[modo]["policy"]:
                if x["status"] != "active":
                    errores_vig.append(f"Q{r['numero']} ({modo} policy) devolvió no vigente: {x}")

    for x in ex_bienvenida:
        if x["status"] != "activo":
            errores_vig.append(f"Búsqueda exacta BIENVENIDA devolvió FAQ no vigente: {x}")
    for x in ex_pol_devo:
        if x["status"] != "active":
            errores_vig.append(f"Búsqueda exacta POL-DEVO-002 devolvió política no vigente: {x}")

    # 2) Los documentos no vigentes deben existir cargados en MongoDB con su estado esperado
    for fid, st_esp in NO_VIGENTES_FAQS_ESPERADAS.items():
        doc = mongo_faqs.get(fid)
        if not doc:
            errores_vig.append(f"FAQ no vigente {fid} NO está cargada en MongoDB.")
        elif doc["metadata"].get("status") != st_esp:
            errores_vig.append(
                f"FAQ {fid} tiene estado '{doc['metadata'].get('status')}', esperado '{st_esp}'."
            )

    conteo_secciones_no_vig: dict[str, int] = {}
    for pid, st_esp in NO_VIGENTES_POLICIES_ESPERADAS.items():
        secs = [d for d in mongo_pols.values() if d["metadata"].get("policy_id") == pid]
        conteo_secciones_no_vig[pid] = len(secs)
        if not secs:
            errores_vig.append(f"Política no vigente {pid} NO tiene secciones cargadas en MongoDB.")
        for s in secs:
            if s["metadata"].get("status") != st_esp:
                errores_vig.append(
                    f"Sección {s['_id']} tiene estado '{s['metadata'].get('status')}', esperado '{st_esp}'."
                )

    # 3) Ninguna sonda por contenido exacto de los 14 documentos no vigentes puede devolverlos
    ids_prohibidos = set(NO_VIGENTES_FAQS_ESPERADAS.keys()) | {
        d_id
        for d_id, d in mongo_pols.items()
        if d["metadata"].get("policy_id") in NO_VIGENTES_POLICIES_ESPERADAS
    }
    for sonda in estado1["sondas_no_vigentes"]:
        col = sonda["coleccion"]
        st_vig = "activo" if col == "faq" else "active"
        for modo in ("texto", "semantica", "hibrida"):
            for hit in sonda[modo]:
                if hit["_id"].removesuffix("@en") in ids_prohibidos or hit["status"] != st_vig:
                    errores_vig.append(
                        f"Sonda sobre {sonda['objetivo']} ({modo}) devolvió documento no vigente: {hit}"
                    )

    if errores_vig:
        errores.extend(f"[i] {e}" for e in errores_vig)

    print(
        f"[i] Vigencia: 0 no vigentes en g) y h); cargados en MongoDB: "
        f"FAQ-DESC-016 (obsoleto), FAQ-FIDE-016 (revisión) y secciones {conteo_secciones_no_vig}; "
        f"0 apariciones en {len(estado1['sondas_no_vigentes']) * 3} búsquedas por su contenido -> "
        f"{'OK' if not errores_vig else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    # k) Rendimiento y efectividad de filtros sobre el corpus real (MDB-04)
    # ------------------------------------------------------------------
    rend = estado1["rendimiento_busqueda"]
    lat = rend["latencia_par_faq_policy_ms"]
    errores_filtros: list[str] = []

    for pf in estado1["pruebas_filtros_reales"]:
        nombre_pf = pf["nombre"]
        for modo in ("texto", "semantica", "hibrida"):
            docs_modo = pf[modo]
            if not docs_modo:
                errores_filtros.append(f"{nombre_pf} ({modo}) no devolvió resultados.")
                continue
            for d in docs_modo:
                if pf["coleccion"] == "faq" and d["status"] != "activo":
                    errores_filtros.append(f"{nombre_pf} ({modo}) devolvió FAQ no vigente: {d}")
                if pf["coleccion"] == "policy" and d["status"] != "active":
                    errores_filtros.append(f"{nombre_pf} ({modo}) devolvió sección no vigente: {d}")
                if nombre_pf == "faq_category_returns" and d["category"] != "returns":
                    errores_filtros.append(f"{nombre_pf} ({modo}) filtró mal categoría: {d}")
                elif nombre_pf == "faq_product_luna_azahar" and d["product_name"] != "Luna de Azahar":
                    errores_filtros.append(f"{nombre_pf} ({modo}) filtró mal producto: {d}")
                elif nombre_pf == "policy_channel_online" and d["channel"] not in (None, "online", "all"):
                    errores_filtros.append(f"{nombre_pf} ({modo}) dejó pasar canal exclusivo tienda: {d}")
                elif nombre_pf == "policy_channel_store" and d["channel"] not in (None, "store", "all"):
                    errores_filtros.append(f"{nombre_pf} ({modo}) dejó pasar canal exclusivo online: {d}")
                elif nombre_pf == "policy_origin_online" and d["purchase_origin"] not in (None, "online"):
                    errores_filtros.append(f"{nombre_pf} ({modo}) dejó pasar origen distinto de online: {d}")
                elif nombre_pf == "policy_product_category_cuidado" and d["product_category"] not in (
                    None,
                    "Cuidado corporal",
                ):
                    errores_filtros.append(f"{nombre_pf} ({modo}) dejó pasar otra categoría de producto: {d}")

    if errores_filtros:
        errores.extend(f"[k] {e}" for e in errores_filtros)

    print(
        f"[k] Índices y filtros en corpus real (numCandidates={rend['num_candidates_vector']}, "
        f"porBusquedaHibrida={rend['por_busqueda_hibrida']}): "
        f"latencia media faq+policy texto={lat['texto']['promedio_ms']} ms (máx {lat['texto']['max_ms']} ms), "
        f"semántica={lat['semantica']['promedio_ms']} ms (máx {lat['semantica']['max_ms']} ms), "
        f"híbrida={lat['hibrida']['promedio_ms']} ms (máx {lat['hibrida']['max_ms']} ms); "
        f"18 consultas con filtros verificadas -> {'OK' if not errores_filtros else 'FALLO'}"
    )

    # ------------------------------------------------------------------
    informe = {k: valor for k, valor in estado1.items() if k != "documentos"}
    informe.update({
        "aciertos": {"texto": aciertos_texto, "semantica": aciertos_semantica, "hibrida": aciertos_hibrida},
        "vigencia_secciones_cargadas": conteo_secciones_no_vig,
        "query_embedding_seconds": round(t_vec_queries, 3),
        "errores": errores,
    })
    return informe, estado1, entrada_payload


if __name__ == "__main__":
    raise SystemExit(main())
