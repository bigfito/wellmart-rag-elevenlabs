package cloud.bigfito.rag.model.catalogo;

import java.util.Locale;
import java.util.Map;

/** Etiquetas visibles de políticas, alineadas con la maqueta. */
public final class TextosPolitica {

    public static final Map<String, String> CATEGORIAS = Map.ofEntries(
            Map.entry("returns", "Devoluciones"),
            Map.entry("shipping", "Envíos y recogida"),
            Map.entry("orders", "Pedidos"),
            Map.entry("payments", "Pagos"),
            Map.entry("gift_cards", "Tarjetas de regalo"),
            Map.entry("discounts", "Descuentos y promociones"),
            Map.entry("loyalty", "Círculo Aura"),
            Map.entry("product_ingredients", "Ingredientes"),
            Map.entry("product_safety", "Seguridad de producto"),
            Map.entry("product_availability", "Disponibilidad"),
            Map.entry("customer_care", "Atención al cliente"),
            Map.entry("privacy", "Privacidad"),
            Map.entry("security", "Seguridad"),
            Map.entry("terms", "Términos de uso"),
            Map.entry("accessibility", "Accesibilidad")
    );
    public static final Map<String, String> TIPOS = Map.of(
            "policy", "Política", "terms", "Términos", "promotion", "Promoción", "operational", "Procedimiento operativo"
    );
    public static final Map<String, String> ESTADOS = Map.of(
            "active", "Vigente", "under_review", "En revisión", "expired", "Obsoleta",
            "superseded", "Obsoleta", "archived", "Obsoleta"
    );
    public static final Map<String, String> CANALES = Map.of("all", "Todos", "online", "En línea", "store", "Tienda física");
    public static final Map<String, String> ORIGENES = Map.of(
            "online", "En línea", "store", "Tienda física", "authorized_seller", "Vendedor autorizado"
    );

    private TextosPolitica() {
    }

    public static String categoria(String codigo, String subcategoria) {
        String etiqueta = codigo == null || codigo.isBlank() ? "" : CATEGORIAS.getOrDefault(codigo, codigo);
        String sub = subcategoria == null ? "" : subcategoria.trim();
        if (etiqueta.isEmpty() && sub.isEmpty()) {
            return "";
        }
        return (etiqueta + " " + sub).trim();
    }

    public static String tipo(String codigo) {
        return codigo == null ? "" : TIPOS.getOrDefault(codigo, codigo);
    }

    public static String estado(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return "";
        }
        return ESTADOS.getOrDefault(codigo, codigo);
    }

    /** Etiqueta visible: estado documental y fechas inclusivas frente a hoy. */
    public static String etiquetaVigencia(String estado, String desde, String hasta, java.time.LocalDate hoy) {
        if (vigente(estado, desde, hasta, hoy)) {
            return "Vigente";
        }
        if ("active".equals(estado)) {
            return "No vigente";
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
        return switch (etiqueta == null ? "" : etiqueta) {
            case "Vigente" -> "badge badge-success";
            case "En revisión" -> "badge badge-warning";
            default -> "badge badge-neutral";
        };
    }

    public static String canal(String codigo) {
        return codigo == null || codigo.isBlank() ? null : CANALES.getOrDefault(codigo, codigo);
    }

    public static String motivoNoVigente(String estado) {
        if (estado == null || "active".equals(estado)) {
            return null;
        }
        String motivo = switch (estado) {
            case "under_review" -> "está en revisión";
            case "expired" -> "venció";
            case "superseded" -> "fue sustituida por otra";
            case "archived" -> "está archivada";
            default -> "no está vigente";
        };
        return "Este documento no está vigente: " + motivo + ". No sirve para responder.";
    }

    public static String motivoFechas() {
        return "Este documento no está vigente: está fuera de sus fechas. No sirve para responder.";
    }

    public static String etiqueta(Map<String, String> mapa, String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return mapa.getOrDefault(codigo, codigo);
    }

    public static String locale(String codigo) {
        return "es".equals(codigo) ? "Español" : codigo;
    }

    static String normalizar(String valor) {
        return valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
    }
}
