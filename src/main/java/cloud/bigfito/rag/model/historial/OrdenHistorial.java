package cloud.bigfito.rag.model.historial;

/**
 * Orden de la lista de conversaciones por fecha de creación (RF-30).
 * Un código desconocido usa el descendente, que es el de omisión.
 */
public enum OrdenHistorial {

    FECHA_DESC("fecha-desc"),
    FECHA_ASC("fecha-asc");

    private final String codigo;

    OrdenHistorial(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    public boolean ascendente() {
        return this == FECHA_ASC;
    }

    public static OrdenHistorial desdeCodigo(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return FECHA_DESC;
        }
        String limpio = codigo.trim();
        for (OrdenHistorial orden : values()) {
            if (orden.codigo.equals(limpio)) {
                return orden;
            }
        }
        return FECHA_DESC;
    }
}
