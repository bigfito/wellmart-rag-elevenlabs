package cloud.bigfito.rag.model.memoria;

/**
 * Motivos normalizados de fallo del modelo de lenguaje registrados en {@code payload.reason}
 * de un evento {@code TURN_FAILED} en {@code session_event} (RF-03).
 */
public enum MotivoFalloTurno {

    MODEL_ERROR("model_error", "El modelo de lenguaje no pudo completar la respuesta"),
    REFUSAL("refusal", "El modelo rechazó responder la consulta"),
    TRUNCATED("truncated", "La respuesta del modelo quedó truncada por límite de tokens"),
    TIMEOUT("timeout", "El copiloto no respondió a tiempo");

    private final String codigo;
    private final String detalleOperador;

    MotivoFalloTurno(String codigo, String detalleOperador) {
        this.codigo = codigo;
        this.detalleOperador = detalleOperador;
    }

    public String codigo() {
        return codigo;
    }

    public String detalleOperador() {
        return detalleOperador;
    }
}
