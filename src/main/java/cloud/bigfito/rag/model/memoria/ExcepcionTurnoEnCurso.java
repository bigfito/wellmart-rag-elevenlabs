package cloud.bigfito.rag.model.memoria;

/**
 * Se lanza cuando una conversación ya tiene un turno en ejecución y recibe otra consulta
 * concurrente; se traduce en HTTP 409 sin escribir en MongoDB (RF-03).
 */
public class ExcepcionTurnoEnCurso extends RuntimeException {

    public static final String CODIGO_ERROR = "MEM-409";
    public static final String MENSAJE_OPERADOR =
            "Ya hay una consulta en curso en esta conversación. Espera a que termine antes de enviar otra.";

    private final String conversacionId;

    public ExcepcionTurnoEnCurso(String conversacionId) {
        super(MENSAJE_OPERADOR);
        this.conversacionId = conversacionId;
    }

    public String conversacionId() {
        return conversacionId;
    }

    public String codigoError() {
        return CODIGO_ERROR;
    }
}
