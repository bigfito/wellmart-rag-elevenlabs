package cloud.bigfito.rag.model.memoriacliente;

import cloud.bigfito.rag.model.Mensajes;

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
                ? Mensajes.texto("memoria.guardada")
                : Mensajes.texto("memoria.descartadaAviso");
    }
}
