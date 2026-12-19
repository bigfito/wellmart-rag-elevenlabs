package cloud.bigfito.rag.model.busqueda;

import java.util.Locale;

/**
 * Modalidades de recuperación sobre la base de conocimiento (RF-05 y RF-23).
 */
public enum TipoBusqueda {

    TEXTO("texto", "Texto", false),
    SEMANTICA("semantica", "Semántica", true),
    HIBRIDA("hibrida", "Híbrida", true);

    private final String codigo;
    private final String etiqueta;
    private final boolean requiereVector;

    TipoBusqueda(String codigo, String etiqueta, boolean requiereVector) {
        this.codigo = codigo;
        this.etiqueta = etiqueta;
        this.requiereVector = requiereVector;
    }

    public String codigo() {
        return codigo;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public boolean requiereVector() {
        return requiereVector;
    }

    /** La búsqueda híbrida es la opción por omisión (RF-23). */
    public static TipoBusqueda porOmision() {
        return HIBRIDA;
    }

    /**
     * Convierte un código textual ({@code texto}, {@code semantica}, {@code hibrida})
     * a su modalidad. Si es nulo o vacío, devuelve {@link #HIBRIDA}.
     */
    public static TipoBusqueda desdeCodigo(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return porOmision();
        }
        String limpio = codigo.trim().toLowerCase(Locale.ROOT)
                .replace('á', 'a')
                .replace('í', 'i');
        for (TipoBusqueda tipo : values()) {
            if (tipo.codigo.equals(limpio)) {
                return tipo;
            }
        }
        throw new IllegalArgumentException("Tipo de búsqueda no soportado: " + codigo);
    }
}
