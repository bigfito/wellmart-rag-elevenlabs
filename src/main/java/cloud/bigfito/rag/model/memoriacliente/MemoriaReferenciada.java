package cloud.bigfito.rag.model.memoriacliente;

/**
 * Una memoria entregada al modelo en un turno, con su referencia corta (M1, M2…). El modelo
 * nunca ve el identificador real de la memoria (RF-04 y RF-20).
 *
 * @param referencia referencia corta, por ejemplo {@code M1}
 * @param memoria    la memoria vigente del cliente
 */
public record MemoriaReferenciada(String referencia, MemoriaCliente memoria) {

    /** Prefijo del {@code fuenteId} de una frase de tipo MEMORIA. */
    public static final String PREFIJO_FUENTE = "memoria:";

    /** El {@code fuenteId} con que el modelo cita esta memoria, por ejemplo {@code memoria:M1}. */
    public String fuenteId() {
        return PREFIJO_FUENTE + referencia;
    }
}
