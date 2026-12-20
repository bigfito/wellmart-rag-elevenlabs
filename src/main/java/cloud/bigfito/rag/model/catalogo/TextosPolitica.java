package cloud.bigfito.rag.model.catalogo;

import java.util.Locale;
import java.util.Map;

import cloud.bigfito.rag.model.Mensajes;

/** Etiquetas visibles de políticas, alineadas con la maqueta. */
public final class TextosPolitica {

    private static final Map<String, String> CATEGORIAS = Map.ofEntries(
            Map.entry("returns", "pedido.devoluciones"),
            Map.entry("shipping", "categoria.shipping"),
            Map.entry("orders", "nav.pedidos"),
            Map.entry("payments", "pedido.pagos"),
            Map.entry("gift_cards", "categoria.giftCards"),
            Map.entry("discounts", "categoria.discounts"),
            Map.entry("loyalty", "categoria.loyalty"),
            Map.entry("product_ingredients", "categoria.ingredients"),
            Map.entry("product_safety", "categoria.safety"),
            Map.entry("product_availability", "categoria.availability"),
            Map.entry("customer_care", "categoria.care"),
            Map.entry("privacy", "categoria.privacy"),
            Map.entry("security", "categoria.security"),
            Map.entry("terms", "categoria.terms"),
            Map.entry("accessibility", "categoria.accessibility")
    );
    private static final Map<String, String> TIPOS = Map.of(
            "policy", "campo.politica", "terms", "politica.terminos", "promotion", "pedido.promocion", "operational", "politica.procedimiento"
    );
    private static final Map<String, String> ESTADOS = Map.of(
            "active", "vigencia.activo", "under_review", "vigencia.revision", "expired", "vigencia.obsoleto",
            "superseded", "vigencia.obsoleto", "archived", "vigencia.obsoleto"
    );
    private static final Map<String, String> CANALES = Map.of("all", "canal.todos", "online", "canal.online", "store", "canal.tienda");
    private static final Map<String, String> ORIGENES = Map.of(
            "online", "canal.online", "store", "canal.tienda", "authorized_seller", "canal.vendedor"
    );

    private TextosPolitica() {
    }

    public static Map<String, String> categorias() {
        return TextosFaq.etiquetas(CATEGORIAS);
    }

    public static Map<String, String> tipos() {
        return TextosFaq.etiquetas(TIPOS);
    }

    public static Map<String, String> estados() {
        return TextosFaq.etiquetas(ESTADOS);
    }

    public static String categoria(String codigo) {
        return TextosFaq.etiqueta(CATEGORIAS, codigo);
    }

    public static String categoria(String codigo, String subcategoria) {
        String etiqueta = codigo == null || codigo.isBlank() ? "" : TextosFaq.etiqueta(CATEGORIAS, codigo);
        String sub = subcategoria == null ? "" : subcategoria.trim();
        if (etiqueta.isEmpty() && sub.isEmpty()) {
            return "";
        }
        return (etiqueta + " " + sub).trim();
    }

    public static String tipo(String codigo) {
        return codigo == null ? "" : TextosFaq.etiqueta(TIPOS, codigo);
    }

    public static String estado(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return "";
        }
        return TextosFaq.etiqueta(ESTADOS, codigo);
    }

    /** Etiqueta visible: estado documental y fechas inclusivas frente a hoy. */
    public static String etiquetaVigencia(String estado, String desde, String hasta, java.time.LocalDate hoy) {
        if (vigente(estado, desde, hasta, hoy)) {
            return Mensajes.texto("vigencia.activo");
        }
        if ("active".equals(estado)) {
            return Mensajes.texto("vigencia.noVigente");
        }
        return estado(estado);
    }

    public static boolean vigente(String estado, String desde, String hasta, java.time.LocalDate hoy) {
        if (!"active".equals(estado) || hoy == null) {
            return false;
        }
        try {
            if (desde != null && !desde.isBlank() && hoy.isBefore(java.time.LocalDate.parse(desde.trim()))) {
                return false;
            }
            if (hasta != null && !hasta.isBlank() && hoy.isAfter(java.time.LocalDate.parse(hasta.trim()))) {
                return false;
            }
        } catch (java.time.format.DateTimeParseException ex) {
            return false;
        }
        return true;
    }

    public static String claseEtiqueta(String etiqueta) {
        if (Mensajes.texto("vigencia.activo").equals(etiqueta)) {
            return "badge badge-success";
        }
        return Mensajes.texto("vigencia.revision").equals(etiqueta) ? "badge badge-warning" : "badge badge-neutral";
    }

    public static String canal(String codigo) {
        return codigo == null || codigo.isBlank() ? null : TextosFaq.etiqueta(CANALES, codigo);
    }

    public static String motivoNoVigente(String estado) {
        if (estado == null || "active".equals(estado)) {
            return null;
        }
        String motivo = switch (estado) {
            case "under_review" -> Mensajes.texto("vigencia.enRevision");
            case "expired" -> Mensajes.texto("vigencia.vencida");
            case "superseded" -> Mensajes.texto("vigencia.sustituida");
            case "archived" -> Mensajes.texto("vigencia.archivada");
            default -> Mensajes.texto("vigencia.inactivo");
        };
        return Mensajes.texto("vigencia.motivo", motivo);
    }

    public static String motivoFechas() {
        return Mensajes.texto("vigencia.fechas");
    }

    public static String origen(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return TextosFaq.etiqueta(ORIGENES, codigo);
    }

    public static String locale(String codigo) {
        return TextosFaq.idioma(codigo);
    }

    static String normalizar(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
    }
}
