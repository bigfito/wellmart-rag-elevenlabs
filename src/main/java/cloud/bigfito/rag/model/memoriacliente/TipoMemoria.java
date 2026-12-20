package cloud.bigfito.rag.model.memoriacliente;

import cloud.bigfito.rag.model.Mensajes;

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
        if (java.util.Locale.ENGLISH.equals(Mensajes.idioma())) {
            return Mensajes.texto(this == DATO ? "memoria.tipoPreferencia" : "memoria.tipoResumen");
        }
        return etiqueta;
    }

    /** Convierte el valor guardado en MongoDB; un valor desconocido se trata como dato. */
    public static TipoMemoria desdeCodigo(String codigo) {
        return RESUMEN.codigo.equals(codigo) ? RESUMEN : DATO;
    }
}
