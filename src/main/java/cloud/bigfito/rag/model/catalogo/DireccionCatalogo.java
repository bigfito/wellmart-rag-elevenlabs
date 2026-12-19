package cloud.bigfito.rag.model.catalogo;

import java.util.Locale;

/** Dirección de orden del catálogo. Cualquier valor distinto de {@code desc} es ascendente. */
public enum DireccionCatalogo {

    ASC("asc"),
    DESC("desc");

    private final String codigo;

    DireccionCatalogo(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    public static DireccionCatalogo interpretar(String codigo) {
        if (codigo != null && DESC.codigo.equals(codigo.trim().toLowerCase(Locale.ROOT))) {
            return DESC;
        }
        return ASC;
    }
}
