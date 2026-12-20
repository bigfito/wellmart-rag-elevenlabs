package cloud.bigfito.rag.model.catalogo;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;

import cloud.bigfito.rag.model.Mensajes;
import cloud.bigfito.rag.model.busqueda.OrigenHibrido;
import cloud.bigfito.rag.model.busqueda.TipoBusqueda;
import cloud.bigfito.rag.model.conversacion.FormateadorMarcaWellmart;

/** Textos visibles del catálogo de FAQs. No inventa datos que el documento no trae. */
public final class TextosFaq {

    public static final String AVISO_CONSULTA_VACIA = Mensajes.es("buscar.requerida");
    public static final String AVISO_VECTORES =
            Mensajes.es("faq.errorVectores");
    public static final String ERROR_LISTA = Mensajes.es("faq.error");
    public static final String ERROR_DETALLE = Mensajes.es("catalogo.errorDetalle");
    public static final String ERROR_ID = Mensajes.es("catalogo.errorId");
    public static final String ERROR_AUSENTE = Mensajes.es("catalogo.errorAusente");
    public static final String NOTA_TIEMPO = Mensajes.es("faq.nota");

    private static final Map<String, String> CATEGORIAS = Map.of(
            "product", "pedido.productos",
            "purchase", "categoria.purchase",
            "returns", "pedido.devoluciones",
            "discounts", "categoria.discounts",
            "loyalty", "categoria.loyalty"
    );
    private static final Map<String, String> ESTADOS = Map.of(
            "activo", "vigencia.activo",
            "revisión", "vigencia.revision",
            "obsoleto", "vigencia.obsoleto"
    );

    private TextosFaq() {
    }

    public record Estado(String texto, String clase, String icono) {
    }

    public static Estado estado(String codigo) {
        String visible = codigo != null && ESTADOS.containsKey(codigo) ? etiqueta(ESTADOS, codigo) : null;
        if (visible != null) {
            return switch (codigo) {
                case "activo" -> new Estado(visible, "badge badge-success", "circle-check");
                case "revisión" -> new Estado(visible, "badge badge-warning", "eye");
                case "obsoleto" -> new Estado(visible, "badge badge-neutral", "archive");
                default -> new Estado(visible, "badge badge-neutral", "info-circle");
            };
        }
        return new Estado(codigo == null || codigo.isBlank() ? Mensajes.texto("vigencia.sinEstado") : codigo, "badge badge-neutral", "info-circle");
    }

    static String etiqueta(Map<String, String> claves, String codigo) {
        String clave = codigo == null ? null : claves.get(codigo);
        return clave == null ? codigo : Mensajes.texto(clave);
    }

    static Map<String, String> etiquetas(Map<String, String> claves) {
        var resultado = new java.util.LinkedHashMap<String, String>();
        claves.forEach((codigo, clave) -> resultado.put(codigo, Mensajes.texto(clave)));
        return java.util.Collections.unmodifiableMap(resultado);
    }

    public static Map<String, String> categorias() {
        return etiquetas(CATEGORIAS);
    }

    public static Map<String, String> estadosVisibles() {
        return etiquetas(ESTADOS);
    }

    /** Etiqueta visible más subcategoría, como ordena la maqueta. Vacío si no hay ninguna. */
    public static String claveCategoria(String codigo, String subcategoria) {
        String etiqueta = codigo == null || codigo.isBlank() ? "" : etiqueta(CATEGORIAS, codigo);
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
            case "revisión" -> Mensajes.texto("vigencia.enRevision");
            case "obsoleto" -> Mensajes.texto("vigencia.estaObsoleto");
            default -> Mensajes.texto("vigencia.inactivo");
        };
        return Mensajes.texto("vigencia.motivo", motivo);
    }

    public static String categoria(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return etiqueta(CATEGORIAS, codigo);
    }

    public static String alcance(String scope, String producto) {
        if (producto != null && !producto.isBlank()) {
            return Mensajes.texto("campo.producto");
        }
        if ("general".equals(scope)) {
            return Mensajes.texto("campo.general");
        }
        if ("categoría".equals(scope)) {
            return Mensajes.texto("campo.categoria");
        }
        return texto(scope);
    }

    public static String fecha(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            LocalDate fecha = LocalDate.parse(iso.trim());
            return FormateadorMarcaWellmart.formatearFecha(fecha);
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
        String literal = texto ? Mensajes.texto("origen.textoPos", origen.posicionTexto()) : null;
        String vector = semantica ? Mensajes.texto("origen.semanticaPos", origen.posicionSemantica()) : null;
        return texto && semantica ? literal + " · " + vector : texto ? literal : vector;
    }

    public static String ayuda(TipoBusqueda tipo) {
        return switch (tipo) {
            case TEXTO -> Mensajes.texto("buscar.texto.ayuda");
            case SEMANTICA -> Mensajes.texto("buscar.semantica.ayuda");
            case HIBRIDA -> Mensajes.texto("buscar.hibrida.ayuda");
        };
    }

    public static String nombreBusqueda(TipoBusqueda tipo) {
        return switch (tipo) {
            case TEXTO -> Mensajes.texto("buscar.nombre.texto");
            case SEMANTICA -> Mensajes.texto("buscar.nombre.semantica");
            case HIBRIDA -> Mensajes.texto("buscar.nombre.hibrida");
        };
    }

    public static String idioma(String locale) {
        if (locale == null || locale.isBlank()) {
            return null;
        }
        return "es".equals(locale) ? Mensajes.texto("idioma.es") : "en".equals(locale) ? Mensajes.texto("idioma.en") : locale;
    }

    public static String siNo(Boolean valor) {
        if (valor == null) {
            return null;
        }
        return valor ? Mensajes.texto("campo.si") : Mensajes.texto("campo.no");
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
