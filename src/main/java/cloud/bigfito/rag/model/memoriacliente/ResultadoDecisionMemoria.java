package cloud.bigfito.rag.model.memoriacliente;

/**
 * Resultado de la decisión del operador sobre una propuesta de memoria (RF-04).
 *
 * @param decision        la decisión que quedó registrada en la conversación
 * @param yaEstabaDecidida {@code true} si la petición se repitió: no se escribió nada nuevo
 * @param contenido       la frase de la propuesta, leída de MongoDB
 */
public record ResultadoDecisionMemoria(DecisionMemoria decision, boolean yaEstabaDecidida, String contenido) {

    /** Mensaje para el operador. */
    public String mensajeOperador() {
        if (yaEstabaDecidida) {
            return ExcepcionMemoriaCliente.Codigo.PROPUESTA_YA_DECIDIDA.mensajeOperador();
        }
        return decision == DecisionMemoria.APROBADA
                ? "Memoria guardada con tu aprobación."
                : "Propuesta descartada. No se guardó ningún dato en la memoria del cliente.";
    }
}
