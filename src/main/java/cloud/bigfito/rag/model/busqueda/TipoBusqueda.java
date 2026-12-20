package cloud.bigfito.rag.model.busqueda;

import java.util.Locale;

import cloud.bigfito.rag.model.Mensajes;

/**
 * Modalidades de recuperación sobre la base de conocimiento (RF-05 y RF-23).
 */
public enum TipoBusqueda {

    TEXTO("texto", "buscar.simple", false),
    SEMANTICA("semantica", "buscar.semantica", true),
    HIBRIDA("hibrida", "buscar.hibrida", true);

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
        return Mensajes.texto(etiqueta);
    }

    public boolean coincide(String valor) {
        return codigo.equals(valor) || Mensajes.es(etiqueta).equals(valor)
                || Mensajes.fuente().getMessage(etiqueta, null, Locale.ENGLISH).equals(valor);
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
