package cloud.bigfito.rag.model.embeddings;

/**
 * Excepción de dominio para fallos al calcular vectores en el servicio local de embeddings (RF-34).
 */
public class ExcepcionEmbeddings extends RuntimeException {

    public enum Codigo {
        TEXTO_VACIO,
        SERVICIO_NO_DISPONIBLE,
        TIEMPO_AGOTADO,
        RESPUESTA_INVALIDA,
        VECTOR_INVALIDO
    }

    private final Codigo codigo;

    public ExcepcionEmbeddings(Codigo codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public ExcepcionEmbeddings(Codigo codigo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.codigo = codigo;
    }

    public Codigo codigo() {
        return codigo;
    }
}
