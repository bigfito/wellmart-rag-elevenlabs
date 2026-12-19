package cloud.bigfito.rag.model.memoria;

/**
 * Se lanza cuando un operador intenta continuar o leer una conversación cuyo titular
 * ({@code metadata.principal_name}) pertenece a otro operador (RF-03 y RF-44).
 */
public class ExcepcionConversacionAjena extends RuntimeException {

    public static final String CODIGO_ERROR = "MEM-403";

    private final String conversacionId;

    public ExcepcionConversacionAjena(String conversacionId) {
        super("El operador actual no tiene permiso para continuar la conversación solicitada.");
        this.conversacionId = conversacionId;
    }

    public String conversacionId() {
        return conversacionId;
    }

    public String codigoError() {
        return CODIGO_ERROR;
    }
}
