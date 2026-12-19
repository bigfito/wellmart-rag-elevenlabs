package cloud.bigfito.rag.model.memoriacliente;

/**
 * Tipo de una memoria del cliente, con el valor exacto que exige el validador de
 * {@code customer_memory} (RF-04).
 */
public enum TipoMemoria {

    /** Dato o preferencia con clave única por cliente. */
    DATO("fact", "Dato o preferencia"),
    /** Resumen de una conversación terminada. No lleva clave. */
    RESUMEN("summary", "Resumen de conversación");

    private final String codigo;
    private final String etiqueta;

    TipoMemoria(String codigo, String etiqueta) {
        this.codigo = codigo;
        this.etiqueta = etiqueta;
    }

    public String codigo() {
        return codigo;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Convierte el valor guardado en MongoDB; un valor desconocido se trata como dato. */
    public static TipoMemoria desdeCodigo(String codigo) {
        return RESUMEN.codigo.equals(codigo) ? RESUMEN : DATO;
    }
}
