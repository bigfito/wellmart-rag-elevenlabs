package cloud.bigfito.rag.model.fuentes;

import java.util.Locale;

/**
 * Cómo se ordena una lista de fuentes en la página de resultados (RF-31).
 * La relevancia es la propia del tipo de búsqueda y siempre va de mayor a menor.
 */
public enum CriterioOrden {

    RELEVANCIA("relevancia"),
    IDENTIFICADOR_ASC("identificador-asc"),
    IDENTIFICADOR_DESC("identificador-desc");

    private final String codigo;

    CriterioOrden(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    /** Vacío o nulo significa relevancia. Un código desconocido no se acepta. */
    public static CriterioOrden desdeCodigo(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return RELEVANCIA;
        }
        String limpio = codigo.trim().toLowerCase(Locale.ROOT);
        for (CriterioOrden criterio : values()) {
            if (criterio.codigo.equals(limpio)) {
                return criterio;
            }
        }
        throw new IllegalArgumentException("Orden de resultados no soportado: " + codigo);
    }
}
