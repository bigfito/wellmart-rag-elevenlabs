package cloud.bigfito.rag.model.conversacion.rastro;

import cloud.bigfito.rag.model.Mensajes;

/**
 * Estado visible de un paso del rastro (RF-10). El código coincide con el modelo de memoria.
 */
public enum EstadoPaso {

    OK("ok", "paso.ok", "circle-check", "trail-ok"),
    VACIO("empty", "paso.vacio", "info-circle", "trail-empty"),
    ERROR("error", "paso.error", "alert-circle", "trail-error");

    private final String codigo;
    private final String etiqueta;
    private final String icono;
    private final String clase;

    EstadoPaso(String codigo, String etiqueta, String icono, String clase) {
        this.codigo = codigo;
        this.etiqueta = etiqueta;
        this.icono = icono;
        this.clase = clase;
    }

    public String codigo() {
        return codigo;
    }

    public String etiqueta() {
        return Mensajes.texto(etiqueta);
    }

    public String icono() {
        return icono;
    }

    public String clase() {
        return clase;
    }
}
