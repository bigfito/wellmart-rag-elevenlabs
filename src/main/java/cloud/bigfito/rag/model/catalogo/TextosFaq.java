package cloud.bigfito.rag.model.catalogo;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;

import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;

/** Textos visibles del catálogo de FAQs. No inventa datos que el documento no trae. */
public final class TextosFaq {

    public static final String AVISO_CONSULTA_VACIA = "Escribe una consulta para buscar.";
    public static final String AVISO_VECTORES =
            "No pude usar la búsqueda de vectores. La búsqueda de texto completo sigue disponible. No cambié el tipo que elegiste.";
    public static final String ERROR_LISTA = "No pudimos consultar las preguntas frecuentes. Inténtalo de nuevo.";
    public static final String ERROR_DETALLE = "No pudimos consultar el documento. Inténtalo de nuevo.";
    public static final String ERROR_ID = "El identificador no es válido.";
    public static final String ERROR_AUSENTE = "No encontramos ese documento.";
    public static final String NOTA_TIEMPO = "Información que cambia con el tiempo";

    private static final String[] MESES = {
            "ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"
    };
    private static final Map<String, String> CATEGORIAS = Map.of(
            "product", "Productos",
            "purchase", "Compras y pagos",
            "returns", "Devoluciones",
            "discounts", "Descuentos y promociones",
            "loyalty", "Círculo Aura"
    );
    private static final Map<String, String> ESTADOS = Map.of(
            "activo", "Vigente",
            "revisión", "En revisión",
            "obsoleto", "Obsoleta"
    );

    private TextosFaq() {
    }

    public record Estado(String texto, String clase, String icono) {
    }

    public static Estado estado(String codigo) {
        String visible = ESTADOS.get(codigo);
        if (visible != null) {
            return switch (codigo) {
                case "activo" -> new Estado(visible, "badge badge-success", "circle-check");
                case "revisión" -> new Estado(visible, "badge badge-warning", "eye");
                case "obsoleto" -> new Estado(visible, "badge badge-neutral", "archive");
                default -> new Estado(visible, "badge badge-neutral", "info-circle");
            };
        }
        return new Estado(codigo == null || codigo.isBlank() ? "Sin estado" : codigo, "badge badge-neutral", "info-circle");
    }

    public static Map<String, String> categorias() {
        return CATEGORIAS;
    }

    public static Map<String, String> estadosVisibles() {
        return ESTADOS;
    }

    /** Etiqueta visible más subcategoría, como ordena la maqueta. Vacío si no hay ninguna. */
    public static String claveCategoria(String codigo, String subcategoria) {
        String etiqueta = codigo == null || codigo.isBlank() ? "" : CATEGORIAS.getOrDefault(codigo, codigo);
        String sub = subcategoria == null ? "" : subcategoria.trim();
        if (etiqueta.isEmpty() && sub.isEmpty()) {
            return "";
        }
        return etiqueta + " " + sub;
    }

    /** Explicación para un documento que no está vigente. Nulo si el estado es {@code activo}. */
    public static String motivoNoVigente(String estado) {
        if ("activo".equals(estado)) {
            return null;
        }
        String motivo = switch (estado == null ? "" : estado) {
            case "revisión" -> "está en revisión";
            case "obsoleto" -> "está obsoleto";
            default -> "no está vigente";
        };
        return "Este documento no está vigente: " + motivo + ". No sirve para responder.";
    }

    public static String categoria(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return CATEGORIAS.getOrDefault(codigo, codigo);
    }

    public static String alcance(String scope, String producto) {
        if (producto != null && !producto.isBlank()) {
            return "Producto";
        }
        if ("general".equals(scope)) {
            return "General";
        }
        if ("categoría".equals(scope)) {
            return "Categoría";
        }
        return texto(scope);
    }

    public static String fecha(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            LocalDate fecha = LocalDate.parse(iso.trim());
            return fecha.getDayOfMonth() + " " + MESES[fecha.getMonthValue() - 1] + " " + fecha.getYear();
        } catch (DateTimeParseException ex) {
            return iso.trim();
        }
    }

    public static String caracteres(int tamano) {
        return NumberFormat.getIntegerInstance(Locale.of("es", "MX")).format(tamano);
    }

    /**
     * Posiciones de la híbrida. Un cero es una pata ausente y no se muestra:
     * no se inventa un rango que la fusión no trajo.
     */
    public static String origenHibrido(OrigenHibrido origen) {
        if (origen == null) {
            return null;
        }
        boolean texto = origen.posicionTexto() > 0;
        boolean semantica = origen.posicionSemantica() > 0;
        if (texto && semantica) {
            return "Texto: " + origen.posicionTexto() + ".º · Semántica: " + origen.posicionSemantica() + ".º";
        }
        if (texto) {
            return "Texto: " + origen.posicionTexto() + ".º";
        }
        if (semantica) {
            return "Semántica: " + origen.posicionSemantica() + ".º";
        }
        return null;
    }

    public static String ayuda(TipoBusqueda tipo) {
        return switch (tipo) {
            case TEXTO -> "Busca las palabras que escribes. Es la mejor para códigos e identificadores, como BIENVENIDA.";
            case SEMANTICA -> "Busca por significado, aunque el documento use otras palabras.";
            case HIBRIDA -> "Combina las dos: palabras y significado.";
        };
    }

    public static String nombreBusqueda(TipoBusqueda tipo) {
        return switch (tipo) {
            case TEXTO -> "texto completo";
            case SEMANTICA -> "semántica";
            case HIBRIDA -> "híbrida";
        };
    }

    public static String idioma(String locale) {
        if (locale == null || locale.isBlank()) {
            return null;
        }
        return "es".equals(locale) ? "Español" : locale;
    }

    public static String siNo(Boolean valor) {
        if (valor == null) {
            return null;
        }
        return valor ? "Sí" : "No";
    }

    public static String texto(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }

    public static String claveTitulo(String pregunta) {
        if (pregunta == null) {
            return "";
        }
        int inicio = 0;
        while (inicio < pregunta.length() && (pregunta.charAt(inicio) == '¿' || pregunta.charAt(inicio) == '¡')) {
            inicio++;
        }
        return pregunta.substring(inicio);
    }
}
